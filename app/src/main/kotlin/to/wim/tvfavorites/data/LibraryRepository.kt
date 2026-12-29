package to.wim.tvfavorites.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import to.wim.tvfavorites.logic.CarryOver
import to.wim.tvfavorites.logic.Draft
import to.wim.tvfavorites.logic.FavoriteLimits
import to.wim.tvfavorites.logic.Household
import to.wim.tvfavorites.logic.Joining
import to.wim.tvfavorites.logic.Ordering
import to.wim.tvfavorites.logic.Pairing
import to.wim.tvfavorites.logic.SyncException
import to.wim.tvfavorites.logic.SyncProblem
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

/** How long to wait, in milliseconds. Shorter in the tests. */
data class SyncTiming(
    /** For the server to confirm a step of pairing. Without a connection it never does. */
    val network: Long = 20_000,
    /** For a list to load before the screens say it can't be reached. */
    val load: Long = 10_000,
    val firstRetry: Long = 2_000,
    /** How long reading must go well after an error before the error is over. */
    val recovered: Long = 3_000,
    val lastRetry: Long = 300_000,
) {
    fun retryDelay(failures: Int): Long = (firstRetry shl failures.coerceAtMost(16)).coerceAtMost(lastRetry)
}

/**
 * The favorites the screens show, and every change to them. Uses the shared cloud list once
 * this device belongs to a household, the local file otherwise.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LibraryRepository(
    private val scope: CoroutineScope,
    private val device: DeviceHousehold,
    private val local: LocalLibraryStore,
    private val shared: () -> SharedLists?,
    private val timing: SyncTiming = SyncTiming(),
    private val log: (String, Throwable) -> Unit = { _, _ -> },
) {
    private class ActiveStore(val household: Household?, val store: LibraryStore)

    /** The list of [household] (null: this device's own); [library] is null while it loads. */
    private data class Loaded(val household: Household?, val library: Library?)

    private val _problem = MutableStateFlow<SyncProblem?>(null)

    /** Why the list can't be read now, or null. The list read before stays in [library]. */
    val problem: StateFlow<SyncProblem?> = _problem.asStateFlow()

    private val _changeFailed = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** A change that was refused: the list shows the old value again. */
    val changeFailed: SharedFlow<Unit> = _changeFailed.asSharedFlow()

    private val retryNow = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** Pairing, switching TVs and disconnecting never run at the same time. */
    private val switching = Mutex()

    /** A household whose creation stopped halfway: the next try goes on with it. */
    private var unfinished: Household? = null

    val connection: StateFlow<Connection> =
        device.household
            .map { household ->
                when {
                    shared() == null -> Connection.Unavailable
                    household != null -> Connection.Shared(household)
                    else -> Connection.Local
                }
            }.distinctUntilChanged()
            .stateIn(scope, SharingStarted.Eagerly, Connection.Local)

    /**
     * Where the list lives. Null until the stored settings have said whether this device shares
     * a list: [connection] starts as "local" before that, and the local list of a paired device
     * is empty, which must never be shown or acted on as if it were the real list.
     */
    private val active: StateFlow<ActiveStore?> =
        device.household
            .distinctUntilChanged()
            .map { household ->
                val lists = shared()
                if (household != null && lists != null) ActiveStore(household, lists.store(household)) else ActiveStore(null, local)
            }.stateIn(scope, SharingStarted.Eagerly, null)

    private val loaded: StateFlow<Loaded?> =
        active
            .filterNotNull()
            .flatMapLatest(::read)
            .stateIn(scope, SharingStarted.Eagerly, null)

    /**
     * Null until the list has loaded, and again while another list is loading: after pairing,
     * switching TVs or disconnecting, nothing of the list before is shown or acted on.
     */
    val library: StateFlow<Library?> = loaded.map { it?.library }.stateIn(scope, SharingStarted.Eagerly, null)

    /** Follows a list, and starts again after an error for as long as the list is in use. */
    private fun read(from: ActiveStore): Flow<Loaded> =
        channelFlow {
            _problem.value = null
            send(Loaded(from.household, null))
            val slow =
                launch {
                    delay(timing.load)
                    if (_problem.value == null) _problem.value = SyncProblem.Offline
                }
            var failures = 0
            var recovering: Job? = null
            from.store.library
                .onEach {
                    slow.cancel()
                    if (failures == 0) {
                        _problem.value = null
                    } else if (recovering?.isActive != true) {
                        // The device's own copy of the list comes first, also when the server is about to refuse again.
                        recovering =
                            launch {
                                delay(timing.recovered)
                                failures = 0
                                _problem.value = null
                            }
                    }
                }.retryWhen { e, _ ->
                    slow.cancel()
                    recovering?.cancel()
                    log("List could not be read", e)
                    val problem = problemOf(e)
                    _problem.value = problem
                    // The device's sign-in or its member record got lost: the stored key lets it in again.
                    if (problem == SyncProblem.NoAccess) from.household?.let { h -> attempt("Joining again") { online { shared()?.join(h) } } }
                    withTimeoutOrNull(timing.retryDelay(failures++)) { retryNow.first() }
                    true
                }.collect { send(Loaded(from.household, it)) }
        }

    private fun problemOf(e: Throwable): SyncProblem = (e as? SyncException)?.problem ?: shared()?.problemOf(e) ?: SyncProblem.Failed

    private fun current(): List<Favorite> = library.value?.favorites.orEmpty()

    private fun launchChange(block: suspend LibraryStore.() -> Unit) {
        scope.launch {
            if (!attempt("Change") { active.filterNotNull().first().store.block() }) _changeFailed.tryEmit(Unit)
        }
    }

    /**
     * Adds a favorite. False when its link is in the list already: the one there stays as it is.
     * Runs in the app's scope, so leaving the screen right after Save doesn't lose the favorite.
     */
    suspend fun add(draft: Draft): Boolean =
        scope
            .async {
                // A link shared to an app that just started is saved before the list was read.
                val existing = withTimeoutOrNull(timing.load) { library.filterNotNull().first() }?.favorites.orEmpty()
                val item =
                    Favorite(
                        id = Pairing.randomId(length = 20),
                        title = draft.title.trim(),
                        url = draft.url.trim(),
                        serviceId = draft.serviceId,
                        description = draft.description.trim(),
                        imageUrl = draft.imageUrl.trim(),
                        position = Ordering.positionForNew(existing),
                        addedAt = System.currentTimeMillis(),
                    )
                val new = Ordering.withoutDuplicates(existing, listOf(item)).isNotEmpty()
                if (new) launchChange { add(listOf(item)) }
                new
            }.await()

    fun update(item: Favorite) = launchChange { update(item) }

    fun delete(id: String) = launchChange { delete(id) }

    /** Deletes every favorite in the list as this device knows it, for every device that shares it. */
    fun deleteAll() {
        val ids = current().map { it.id }
        if (ids.isEmpty()) return
        // Apart from each other: offline, a deletion only returns once the server has it, and an
        // order chosen meanwhile must not be cleared afterwards.
        launchChange { setGroupOrder(emptyList()) }
        launchChange { deleteAll(ids) }
    }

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
     * moving the local list into it) the first time. Null in a build without Firebase.
     */
    suspend fun ensureHousehold(): Household? =
        exclusive {
            device.household.first()?.let { return@exclusive it }
            val lists = shared() ?: return@exclusive null
            val household = unfinished ?: Pairing.newHousehold().also { unfinished = it }
            online { lists.create(household) }
            moveLocalInto(household, lists, theirs = Library())
            unfinished = null
            household
        }

    /**
     * On the phone: joins the TV's household from its QR code. Favorites that were on this phone
     * only are added to the TV's list, without duplicates. A phone that was sharing another TV's
     * list brings nothing along: that list belongs to the other TV's household and stays there.
     * Scanning the code of the same TV again repairs a lost connection. Throws [SyncException];
     * the phone's own list, or the list it shared, is then as it was.
     *
     * With [takeListAlong], a phone that shares another TV's list adds a copy of it to this one.
     */
    suspend fun join(household: Household, takeListAlong: Boolean = false) =
        exclusive {
            val lists = shared() ?: throw SyncException(SyncProblem.Failed)
            val previous = device.household.first()
            val along = if (takeListAlong && previous != null && previous != household) sharedList(previous) ?: throw SyncException(SyncProblem.Offline) else null
            online { lists.join(household) }
            when (previous) {
                household -> retryNow.tryEmit(Unit)
                // Without the TV's list, its settings and duplicates can't be told from the phone's.
                null -> moveLocalInto(household, lists, theirs = online { lists.read(household) })
                else -> {
                    // The old list is only let go once the copy is in the new one.
                    along?.let {
                        val target = lists.store(household)
                        val carry = Joining.carryOver(ownList = it, theirs = online { lists.read(household) })
                        copyInto(target, carry)
                        val changed = sharedList(previous) ?: it
                        if (changed != it) online { target.addChanges(it, changed, copied = carry.favorites.map { f -> f.id }.toSet()) }
                    }
                    device.setHousehold(household)
                    leaveLater(lists, previous)
                }
            }
            Unit
        }

    /**
     * Stops sharing: the current list is kept on this device only. Throws [SyncException], and
     * stays connected, when the list isn't known: its copy here would be empty.
     */
    suspend fun leave() =
        exclusive {
            val household = device.household.first() ?: return@exclusive
            val mine =
                sharedList(household)
                    // Without access there is no list to keep, and staying connected would not bring it back.
                    ?: if (_problem.value == SyncProblem.NoAccess) Library() else throw SyncException(SyncProblem.Offline)
            local.replace(mine)
            device.setHousehold(null)
            shared()?.let { leaveLater(it, household) }
            Unit
        }

    /** Not waited for: without a connection the server hears it later. */
    private fun leaveLater(lists: SharedLists, household: Household) {
        scope.launch { attempt("Leaving") { lists.leave(household) } }
    }

    /** The list of [household], the one in use, or null when it can't be read in time. */
    private suspend fun sharedList(household: Household): Library? =
        withTimeoutOrNull(timing.load) { loaded.first { it?.household == household && it.library != null } }?.library

    private suspend fun copyInto(target: LibraryStore, carry: CarryOver) =
        online {
            target.add(carry.favorites)
            carry.overrides.forEach { (k, v) -> target.setOverride(k, v) }
            carry.groupOrder?.let { target.setGroupOrder(it) }
        }

    private suspend fun moveLocalInto(household: Household, lists: SharedLists, theirs: Library) {
        val target = lists.store(household)
        val own = local.library.value
        val carry = Joining.carryOver(ownList = own, theirs = theirs)
        copyInto(target, carry)
        // Switch first, empty the local list after: an emptied list is never shown as the list.
        device.setHousehold(household)
        val changed = local.library.value
        if (changed != own) attempt("Copying") { online { target.addChanges(own, changed, copied = carry.favorites.map { it.id }.toSet()) } }
        local.clear()
    }

    /** What changed on this phone while its list ([before]) was being copied. */
    private suspend fun LibraryStore.addChanges(before: Library, after: Library, copied: Set<String>) {
        val old = before.favorites.associateBy { it.id }
        val kept = after.favorites.map { it.id }.toSet()
        add(FavoriteLimits.fitting(after.favorites.filter { it.id !in old }))
        FavoriteLimits.fitting(after.favorites.filter { it.id in copied && it != old[it.id] }).forEach { update(it) }
        (copied - kept).forEach { delete(it) }
        after.overrides.filter { (service, value) -> before.overrides[service] != value }.forEach { (service, value) -> setOverride(service, value) }
        if (after.groupOrder != before.groupOrder) setGroupOrder(after.groupOrder)
    }

    /** Runs in the app's scope, so leaving the screen doesn't stop it halfway. */
    private suspend fun <T> exclusive(block: suspend () -> T): T =
        scope
            .async {
                switching.withLock {
                    try {
                        block()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        log("Pairing failed", e)
                        throw e as? SyncException ?: SyncException(problemOf(e), e)
                    }
                }
            }.await()

    private class Answer<T>(val value: T)

    private suspend fun <T> online(block: suspend () -> T): T =
        (withTimeoutOrNull(timing.network) { Answer(block()) } ?: throw SyncException(SyncProblem.Offline)).value

    private suspend fun attempt(what: String, block: suspend () -> Unit): Boolean =
        try {
            block()
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log("$what failed", e)
            false
        }
}
