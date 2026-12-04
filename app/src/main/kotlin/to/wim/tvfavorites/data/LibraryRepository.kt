package to.wim.tvfavorites.data

import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import to.wim.tvfavorites.logic.Draft
import to.wim.tvfavorites.logic.FavoriteLimits
import to.wim.tvfavorites.logic.Household
import to.wim.tvfavorites.logic.Joining
import to.wim.tvfavorites.logic.Ordering
import to.wim.tvfavorites.logic.Pairing
import to.wim.tvfavorites.model.Favorite
import to.wim.tvfavorites.model.Library
import to.wim.tvfavorites.model.ServiceOverride

/** Whether this device shares its list with paired devices. */
sealed interface Connection {
    /** The build has no Firebase key: the list stays on this device. */
    data object Unavailable : Connection

    /** Not paired: the list is on this device only. */
    data object Local : Connection

    data class Shared(val household: Household) : Connection
}

/** The paired list stopped working (the TV left, or the data was removed). */
class SyncProblem(message: String) : Exception(message)

/**
 * The favorites the screens show, and every change to them. Uses the shared cloud list once
 * this device belongs to a household, the local file otherwise.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LibraryRepository(
    private val scope: CoroutineScope,
    private val settings: SettingsStore,
    private val local: LocalLibraryStore,
    private val firestore: () -> FirebaseFirestore?,
    private val auth: () -> FirebaseAuth?,
) {
    private val _problem = MutableStateFlow<String?>(null)

    /** A sync error worth showing, or null. */
    val problem: StateFlow<String?> = _problem.asStateFlow()

    val connection: StateFlow<Connection> =
        settings.device
            .map { d ->
                when {
                    firestore() == null -> Connection.Unavailable
                    d.household != null -> Connection.Shared(d.household)
                    else -> Connection.Local
                }
            }.distinctUntilChanged()
            .stateIn(scope, SharingStarted.Eagerly, Connection.Local)

    /**
     * Where the list lives. Null until the stored settings have said whether this device shares
     * a list: [connection] starts as "local" before that, and the local list of a paired device
     * is empty, which must never be shown or acted on as if it were the real list.
     */
    private val store: StateFlow<LibraryStore?> =
        settings.device
            .map { d -> if (firestore() != null && d.household != null) Connection.Shared(d.household) else Connection.Local }
            .distinctUntilChanged()
            .map { c -> storeFor(c) }
            .stateIn(scope, SharingStarted.Eagerly, null)

    /**
     * Null until the list has loaded, and again while another list is loading: after pairing,
     * switching TVs or disconnecting, nothing of the list before is shown or acted on.
     */
    val library: StateFlow<Library?> =
        store
            .filterNotNull()
            .flatMapLatest { s ->
                // The last list that was really read from this store, shown again when reading fails later.
                var lastRead: Library? = null
                s.library
                    .map<Library, Library?> { it }
                    .onEach {
                        _problem.value = null
                        lastRead = it
                    }.onStart {
                        _problem.value = null
                        emit(null)
                    }.catch { e ->
                        Log.w(TAG, "List could not be read", e)
                        _problem.value = e.message ?: e.javaClass.simpleName
                        emit(lastRead ?: Library())
                    }
            }.stateIn(scope, SharingStarted.Eagerly, null)

    private fun storeFor(c: Connection): LibraryStore {
        val db = firestore()
        return if (c is Connection.Shared && db != null) CloudLibraryStore(db, c.household) else local
    }

    private fun current(): List<Favorite> = library.value?.favorites.orEmpty()

    private fun launchChange(block: suspend LibraryStore.() -> Unit) {
        scope.launch {
            runCatching { store.filterNotNull().first().block() }.onFailure { e ->
                Log.w(TAG, "Change failed", e)
                _problem.value = e.message ?: e.javaClass.simpleName
            }
        }
    }

    fun add(draft: Draft): Favorite {
        val item =
            Favorite(
                id = Pairing.randomId(length = 20),
                title = draft.title.trim(),
                url = draft.url.trim(),
                serviceId = draft.serviceId,
                description = draft.description.trim(),
                imageUrl = draft.imageUrl.trim(),
                position = Ordering.positionForNew(current()),
                addedAt = System.currentTimeMillis(),
            )
        launchChange { add(listOf(item)) }
        return item
    }

    fun update(item: Favorite) = launchChange { update(item) }

    fun delete(id: String) = launchChange { delete(id) }

    /** Restores a deleted favorite (Undo). */
    fun restore(item: Favorite) = launchChange { add(listOf(item)) }

    fun move(from: Int, to: Int) {
        val changed = Ordering.move(current(), from, to)
        if (changed.isNotEmpty()) launchChange { updatePositions(changed) }
    }

    fun moveWithin(serviceId: String, from: Int, to: Int) {
        val changed = Ordering.moveWithin(current(), serviceId, from, to)
        if (changed.isNotEmpty()) launchChange { updatePositions(changed) }
    }

    fun setOverride(serviceId: String, value: ServiceOverride) = launchChange { setOverride(serviceId, value) }

    /** Moves the service group (and TV row) at [from] to [to], as they are shown now. */
    fun moveGroup(from: Int, to: Int) {
        val lib = library.value ?: return
        val shown = Ordering.groups(lib.favorites, order = lib.groupOrder).map { it.serviceId }
        val next = Ordering.moveGroup(shown, lib.groupOrder, from, to)
        if (next != lib.groupOrder) launchChange { setGroupOrder(next) }
    }

    /**
     * On the TV: makes sure there is a household to show in the QR code, creating one (and
     * moving the local list into it) the first time. Null without network or Firebase.
     */
    suspend fun ensureHousehold(): Household? {
        settings.currentDevice().household?.let { return it }
        val db = firestore() ?: return null
        val auth = auth() ?: return null
        val household = Pairing.newHousehold()
        CloudLibraryStore.create(db, auth, household)
        copyLocalInto(CloudLibraryStore(db, household))
        // Switch first, empty the local list after: an emptied list is never shown as the list.
        settings.setHousehold(household)
        local.clear()
        return household
    }

    /**
     * On the phone: joins the TV's household from its QR code. Favorites that were on this phone
     * only are added to the TV's list, without duplicates. A phone that was sharing another TV's
     * list brings nothing along: that list belongs to the other TV's household and stays there.
     * A join that stopped halfway before (this phone is a member already) is finished here.
     */
    suspend fun join(household: Household) {
        val db = firestore() ?: throw SyncProblem("Sync is not available in this build")
        val auth = auth() ?: throw SyncProblem("Sync is not available in this build")
        val previous = settings.currentDevice().household
        if (previous == household) return
        CloudLibraryStore.join(db, auth, household)
        val target = CloudLibraryStore(db, household)
        if (previous == null) {
            val theirs = withTimeoutOrNull(15_000) { target.library.first() } ?: Library()
            val carry = Joining.carryOver(ownList = local.library.value, theirs = theirs)
            target.add(carry.favorites)
            carry.overrides.forEach { (k, v) -> target.setOverride(k, v) }
            carry.groupOrder?.let { target.setGroupOrder(it) }
            settings.setHousehold(household)
            local.clear()
        } else {
            settings.setHousehold(household)
            runCatching { CloudLibraryStore.leave(db, auth, previous) }
        }
    }

    /** Stops sharing: the current list is kept on this device only. */
    suspend fun leave() {
        val household = settings.currentDevice().household ?: return
        // The shared list as it is now; never a list that is still loading.
        val mine = withTimeoutOrNull(5_000) { library.filterNotNull().first() } ?: Library()
        local.clear()
        local.add(mine.favorites)
        mine.overrides.forEach { (k, v) -> local.setOverride(k, v) }
        local.setGroupOrder(mine.groupOrder)
        val db = firestore()
        val auth = auth()
        if (db != null && auth != null) runCatching { CloudLibraryStore.leave(db, auth, household) }
        settings.setHousehold(null)
    }

    private suspend fun copyLocalInto(target: CloudLibraryStore) {
        val mine = local.library.value
        if (mine.favorites.isEmpty() && mine.overrides.isEmpty() && mine.groupOrder.isEmpty()) return
        // One favorite the shared list refuses would stop the whole copy: it is left out.
        target.add(FavoriteLimits.fitting(mine.favorites))
        mine.overrides.forEach { (k, v) -> target.setOverride(k, v) }
        if (mine.groupOrder.isNotEmpty()) target.setGroupOrder(mine.groupOrder)
    }

    companion object {
        private const val TAG = "LibraryRepository"
    }
}
