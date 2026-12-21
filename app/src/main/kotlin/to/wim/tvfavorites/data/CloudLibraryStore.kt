package to.wim.tvfavorites.data

import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.suspendCancellableCoroutine
import to.wim.tvfavorites.logic.Household
import to.wim.tvfavorites.logic.Membership
import to.wim.tvfavorites.logic.SyncProblem
import to.wim.tvfavorites.model.Favorite
import to.wim.tvfavorites.model.Library
import to.wim.tvfavorites.model.ServiceOverride
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * The list shared by a TV and its paired phones, in Firestore under `households/<id>`
 * (see `firebase/firestore.rules`). Firestore keeps a copy on the device, so the list shows
 * and changes offline too and catches up later.
 */
class CloudLibraryStore(
    private val db: FirebaseFirestore,
    private val household: Household,
) : LibraryStore {
    private val root get() = db.collection("households").document(household.id)
    private val favorites get() = root.collection("favorites")
    private val services get() = root.collection("settings").document("services")
    private val groups get() = root.collection("settings").document("groups")

    override val library: Flow<Library> =
        combine(favoritesFlow(), overridesFlow(), groupOrderFlow()) { items, overrides, order -> Library(items, overrides, order) }
            .distinctUntilChanged()

    suspend fun readFromServer(): Library =
        Library(
            favorites = favorites.get(Source.SERVER).await().documents.mapNotNull(::toFavorite),
            overrides = toOverrides(services.get(Source.SERVER).await()),
            groupOrder = toOrder(groups.get(Source.SERVER).await()),
        )

    private fun groupOrderFlow(): Flow<List<String>> =
        callbackFlow {
            val registration =
                groups.addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        close(error)
                        return@addSnapshotListener
                    }
                    trySend(toOrder(snapshot))
                }
            awaitClose { registration.remove() }
        }

    override suspend fun setGroupOrder(order: List<String>) {
        groups.set(mapOf("order" to order)).await()
    }

    private fun favoritesFlow(): Flow<List<Favorite>> =
        callbackFlow {
            var known = false
            // With metadata changes: the server confirming an empty list changes only the metadata.
            val registration =
                favorites.addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                    if (error != null) {
                        close(error)
                        return@addSnapshotListener
                    }
                    // Without a connection, a list this device never read looks like an empty list.
                    if (!known && snapshot != null && snapshot.isEmpty && snapshot.metadata.isFromCache) return@addSnapshotListener
                    known = true
                    trySend(snapshot?.documents.orEmpty().mapNotNull(::toFavorite))
                }
            awaitClose { registration.remove() }
        }

    private fun overridesFlow(): Flow<Map<String, ServiceOverride>> =
        callbackFlow {
            val registration =
                services.addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        close(error)
                        return@addSnapshotListener
                    }
                    trySend(toOverrides(snapshot))
                }
            awaitClose { registration.remove() }
        }

    override suspend fun add(items: List<Favorite>) {
        if (items.isEmpty()) return
        items.chunked(400).forEach { chunk ->
            val batch = db.batch()
            chunk.forEach { batch.set(favorites.document(it.id), fromFavorite(it)) }
            batch.commit().await()
        }
    }

    override suspend fun update(item: Favorite) {
        // Only what was edited: the position may have changed on another device since.
        val edited = fromFavorite(item) - setOf("position", "addedAt") + ("posterUrl" to FieldValue.delete())
        ignoringDeleted { favorites.document(item.id).update(edited).await() }
    }

    override suspend fun updatePositions(items: List<Favorite>) {
        items.chunked(400).forEach { chunk ->
            val batch = db.batch()
            chunk.forEach { batch.update(favorites.document(it.id), "position", it.position) }
            try {
                batch.commit().await()
            } catch (e: FirebaseFirestoreException) {
                if (!deletedElsewhere(e)) throw e
                // One favorite was deleted on another device, which refuses the whole batch: the others one by one.
                val refused =
                    chunk.count {
                        try {
                            favorites.document(it.id).update("position", it.position).await()
                            false
                        } catch (one: FirebaseFirestoreException) {
                            if (!deletedElsewhere(one)) throw one
                            true
                        }
                    }
                if (refused == chunk.size) throw e
            }
        }
    }

    override suspend fun delete(id: String) {
        favorites.document(id).delete().await()
    }

    override suspend fun setOverride(serviceId: String, value: ServiceOverride) {
        val entry: Any = if (value.isEmpty) FieldValue.delete() else mapOf("packageName" to value.packageName, "linkTemplate" to value.linkTemplate)
        services.set(mapOf(serviceId to entry), SetOptions.merge()).await()
    }

    /** A change to a favorite that was deleted on another device: it stays deleted. */
    private suspend fun ignoringDeleted(change: suspend () -> Unit) =
        try {
            change()
        } catch (e: FirebaseFirestoreException) {
            if (e.code != FirebaseFirestoreException.Code.NOT_FOUND) throw e
            Unit
        }

    /** The rules check the title of the result, so a position without a favorite is refused rather than not found. */
    private fun deletedElsewhere(e: FirebaseFirestoreException) =
        e.code == FirebaseFirestoreException.Code.NOT_FOUND || e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED

    companion object {
        private fun toOrder(doc: DocumentSnapshot?): List<String> = (doc?.get("order") as? List<*>)?.filterIsInstance<String>().orEmpty()

        fun toFavorite(doc: DocumentSnapshot): Favorite? {
            val title = doc.getString("title") ?: return null
            val url = doc.getString("url") ?: return null
            return Favorite(
                id = doc.id,
                title = title,
                url = url,
                serviceId = doc.getString("serviceId").orEmpty().ifEmpty { "other" },
                description = doc.getString("description").orEmpty(),
                // Favorites saved by 0.1.x may only have a (TMDB) poster.
                imageUrl = doc.getString("imageUrl").orEmpty().ifEmpty { doc.getString("posterUrl").orEmpty() },
                position = doc.getLong("position") ?: 0,
                addedAt = doc.getLong("addedAt") ?: 0,
            )
        }

        fun fromFavorite(f: Favorite): Map<String, Any> =
            mapOf(
                "title" to f.title,
                "url" to f.url,
                "serviceId" to f.serviceId,
                "description" to f.description,
                "imageUrl" to f.imageUrl,
                "position" to f.position,
                "addedAt" to f.addedAt,
            )

        private fun toOverrides(doc: DocumentSnapshot?): Map<String, ServiceOverride> {
            val data = doc?.data ?: return emptyMap()
            return data.mapNotNull { (key, value) ->
                val map = value as? Map<*, *> ?: return@mapNotNull null
                key to ServiceOverride(map["packageName"] as? String ?: "", map["linkTemplate"] as? String ?: "")
            }.toMap()
        }
    }
}

/** Households in Firestore; each device signs in anonymously. */
class FirebaseSharedLists(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth,
) : SharedLists {
    override fun store(household: Household) = CloudLibraryStore(db, household)

    override suspend fun create(household: Household) {
        signIn()
        askServer(root(household))
        try {
            root(household).set(mapOf("joinKey" to household.joinKey, "createdAt" to FieldValue.serverTimestamp())).await()
        } catch (e: FirebaseFirestoreException) {
            // Refused because it exists: created by a try that stopped halfway. Joining checks the key.
            if (!refused(e)) throw e
        }
        join(household)
    }

    override suspend fun join(household: Household) {
        val member = root(household).collection("members").document(signIn())
        askServer(member)
        // The rules let a member record be written once. After a join that stopped halfway
        // this device is a member already, and writing the record again is refused.
        Membership.join(
            write = { member.set(mapOf("key" to household.joinKey)).await() },
            refused = ::refused,
            // Asked from the server: the copy on the device may still hold the refused write.
            isMember = { member.get(Source.SERVER).await().exists() },
        )
    }

    override suspend fun leave(household: Household) {
        val uid = auth.currentUser?.uid ?: return
        root(household).collection("members").document(uid).delete().await()
    }

    override suspend fun read(household: Household): Library = CloudLibraryStore(db, household).readFromServer()

    override fun problemOf(error: Throwable): SyncProblem =
        when {
            error is FirebaseNetworkException -> SyncProblem.Offline
            error !is FirebaseFirestoreException -> SyncProblem.Failed
            error.code == FirebaseFirestoreException.Code.UNAVAILABLE || error.code == FirebaseFirestoreException.Code.DEADLINE_EXCEEDED -> SyncProblem.Offline
            refused(error) || error.code == FirebaseFirestoreException.Code.UNAUTHENTICATED -> SyncProblem.NoAccess
            else -> SyncProblem.Failed
        }

    private fun root(household: Household) = db.collection("households").document(household.id)

    /**
     * Fails without a connection. Firestore would keep a write and send it much later, after the
     * screen said that connecting failed, and every new try would add another one.
     */
    private suspend fun askServer(document: DocumentReference) {
        try {
            document.get(Source.SERVER).await()
        } catch (e: FirebaseFirestoreException) {
            // Refused is an answer too: this device isn't a member yet.
            if (!refused(e)) throw e
        }
    }

    private fun refused(e: Throwable) = (e as? FirebaseFirestoreException)?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED

    private suspend fun signIn(): String =
        auth.currentUser?.uid ?: auth.signInAnonymously().await().user?.uid ?: error("Anonymous sign-in returned no user")
}

/** Waits for a Play services [Task] without blocking a thread. */
suspend fun <T> Task<T>.await(): T =
    suspendCancellableCoroutine { cont ->
        addOnCompleteListener { task ->
            val error = task.exception
            when {
                error != null -> cont.resumeWithException(error)
                task.isCanceled -> cont.cancel()
                else -> cont.resume(task.result)
            }
        }
    }
