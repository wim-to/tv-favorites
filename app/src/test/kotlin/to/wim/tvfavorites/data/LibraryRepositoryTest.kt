package to.wim.tvfavorites.data

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import to.wim.tvfavorites.logic.Draft
import to.wim.tvfavorites.logic.Household
import to.wim.tvfavorites.logic.SyncException
import to.wim.tvfavorites.logic.SyncProblem
import to.wim.tvfavorites.model.Favorite
import to.wim.tvfavorites.model.Library
import to.wim.tvfavorites.model.ServiceOverride
import java.io.File
import java.nio.file.Files

class LibraryRepositoryTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val local = LocalLibraryStore(File(Files.createTempDirectory("repo").toFile(), "favorites.json"))
    private val device = FakeDevice()
    private val cloud = FakeLists()
    private val tv = Household("tv", "key")
    private val other = Household("other", "key2")

    private fun repository() =
        LibraryRepository(scope, device, local, { cloud }, SyncTiming(network = 300, load = 300, firstRetry = 20, recovered = 60, lastRetry = 40))

    private fun fav(id: String, position: Long = 0) = Favorite(id = id, title = "T$id", url = "https://x.org/$id", serviceId = "x.org", position = position)

    private fun test(block: suspend CoroutineScope.() -> Unit) = runBlocking { withTimeout(10_000, block) }

    private suspend fun LibraryRepository.titles(): List<String> = library.filterNotNull().first().favorites.map { it.id }

    private suspend fun expect(problem: SyncProblem, block: suspend () -> Unit) {
        try {
            block()
        } catch (e: SyncException) {
            assertEquals(problem, e.problem)
            return
        }
        fail("Expected $problem")
    }

    @After
    fun stop() = scope.cancel()

    @Test
    fun `deleting all favorites empties the shared list and its row order, and keeps the app choices`() =
        test {
            device.household.value = tv
            val choice = ServiceOverride("app", "")
            cloud.list(tv).value = Library(listOf(fav("a"), fav("b")), overrides = mapOf("x.org" to choice), groupOrder = listOf("x.org"))
            val repository = repository()
            assertEquals(listOf("a", "b"), repository.titles())
            repository.deleteAll()
            withTimeout(2_000) { cloud.list(tv).first { it.favorites.isEmpty() && it.groupOrder.isEmpty() } }
            assertEquals(mapOf("x.org" to choice), cloud.list(tv).value.overrides)
        }

    @Test
    fun `deleting all favorites on a phone that isn't connected empties its own list`() =
        test {
            local.add(listOf(fav("a"), fav("b")))
            val repository = repository()
            assertEquals(listOf("a", "b"), repository.titles())
            repository.deleteAll()
            withTimeout(2_000) { local.library.first { it.favorites.isEmpty() } }
        }

    @Test
    fun `disconnecting while the list can't be read keeps the connection and loses nothing`() =
        test {
            device.household.value = tv
            cloud.list(tv).value = Library(listOf(fav("a")))
            cloud.silent = true
            expect(SyncProblem.Offline) { repository().leave() }
            assertEquals(tv, device.household.value)
        }

    @Test
    fun `disconnecting offline works at once and keeps the list on the phone`() =
        test {
            device.household.value = tv
            cloud.list(tv).value = Library(listOf(fav("a")), groupOrder = listOf("x.org"))
            val repository = repository()
            repository.titles()
            cloud.answers = false
            repository.leave()
            assertNull(device.household.value)
            assertEquals(cloud.list(tv).value, local.library.value)
            assertEquals(listOf("a"), repository.titles())
        }

    @Test
    fun `a phone without access can still disconnect`() =
        test {
            device.household.value = tv
            cloud.readError = SyncException(SyncProblem.NoAccess)
            cloud.joinError = SyncException(SyncProblem.NoAccess)
            val repository = repository()
            repository.problem.first { it == SyncProblem.NoAccess }
            repository.leave()
            assertNull(device.household.value)
        }

    @Test
    fun `joining stops when the TV's list can't be read, and the phone's list stays`() =
        test {
            local.add(listOf(fav("mine")))
            cloud.list(tv).value = Library(listOf(fav("theirs")))
            cloud.serverReadError = SyncException(SyncProblem.Offline)
            expect(SyncProblem.Offline) { repository().join(tv) }
            assertNull(device.household.value)
            assertEquals(listOf("mine"), local.library.value.favorites.map { it.id })
            assertEquals(listOf("theirs"), cloud.list(tv).value.favorites.map { it.id })
        }

    @Test
    fun `joining without an answer gives up instead of waiting forever`() =
        test {
            cloud.answers = false
            expect(SyncProblem.Offline) { repository().join(tv) }
            assertNull(device.household.value)
        }

    @Test
    fun `joining adds the phone's favorites and keeps the TV's settings`() =
        test {
            local.add(listOf(fav("mine"), fav("same").copy(url = "https://x.org/theirs/")))
            local.setOverride("x.org", ServiceOverride(packageName = "phone"))
            cloud.list(tv).value = Library(listOf(fav("theirs")), mapOf("x.org" to ServiceOverride(packageName = "tv")))
            repository().join(tv)
            assertEquals(setOf("mine", "theirs"), cloud.list(tv).value.favorites.map { it.id }.toSet())
            assertEquals("tv", cloud.list(tv).value.overrides["x.org"]?.packageName)
            assertEquals(Library(), local.library.value)
        }

    @Test
    fun `a favorite saved while the phone connects goes along`() =
        test {
            local.add(listOf(fav("before")))
            val reading = CompletableDeferred<Unit>()
            val go = CompletableDeferred<Unit>()
            cloud.beforeAdd = {
                reading.complete(Unit)
                go.await()
            }
            val joining = launch { repository().join(tv) }
            reading.await()
            local.add(listOf(fav("during")))
            go.complete(Unit)
            joining.join()
            assertEquals(setOf("before", "during"), cloud.list(tv).value.favorites.map { it.id }.toSet())
        }

    @Test
    fun `a favorite edited or deleted while the phone connects arrives that way`() =
        test {
            local.add(listOf(fav("edited"), fav("deleted", 1)))
            val copying = CompletableDeferred<Unit>()
            val go = CompletableDeferred<Unit>()
            cloud.beforeAdd = {
                copying.complete(Unit)
                go.await()
            }
            val joining = launch { repository().join(tv) }
            copying.await()
            local.update(fav("edited").copy(title = "New"))
            local.delete("deleted")
            local.setOverride("x.org", ServiceOverride(packageName = "p"))
            go.complete(Unit)
            joining.join()
            assertEquals(listOf("New"), cloud.list(tv).value.favorites.map { it.title })
            assertEquals("p", cloud.list(tv).value.overrides["x.org"]?.packageName)
        }

    @Test
    fun `switching TVs carries nothing of the old list to the new one`() =
        test {
            device.household.value = tv
            cloud.list(tv).value = Library(listOf(fav("secret")), mapOf("x.org" to ServiceOverride(packageName = "p")), listOf("x.org"))
            val repository = repository()
            repository.titles()
            repository.join(other)
            assertEquals(Library(), cloud.list(other).value)
            assertEquals(Library(), local.library.value)
            assertEquals(Library(), repository.library.filterNotNull().first { it.favorites.isEmpty() })
            cloud.left.first { tv in it }
        }

    @Test
    fun `switching TVs with the list taken along copies it, and leaves the old one as it was`() =
        test {
            device.household.value = tv
            cloud.list(tv).value = Library(listOf(fav("a"), fav("b")))
            cloud.list(other).value = Library(listOf(fav("theirs")))
            val repository = repository()
            repository.titles()
            repository.join(other, takeListAlong = true)
            assertEquals(other, device.household.value)
            assertEquals(setOf("a", "b", "theirs"), cloud.list(other).value.favorites.map { it.id }.toSet())
            assertEquals(listOf("a", "b"), cloud.list(tv).value.favorites.map { it.id })
            assertEquals(Library(), local.library.value)
        }

    @Test
    fun `what changes while a shared list is being copied goes along too`() =
        test {
            device.household.value = tv
            cloud.list(tv).value = Library(listOf(fav("edited"), fav("deleted")))
            val repository = repository()
            repository.titles()
            val copying = CompletableDeferred<Unit>()
            val go = CompletableDeferred<Unit>()
            cloud.beforeAdd = {
                copying.complete(Unit)
                go.await()
            }
            val joining = launch { repository.join(other, takeListAlong = true) }
            copying.await()
            cloud.list(tv).value = Library(listOf(fav("edited").copy(title = "New"), fav("added")))
            repository.library.first { lib -> lib?.favorites?.any { it.title == "New" } == true }
            go.complete(Unit)
            joining.join()
            assertEquals(mapOf("edited" to "New", "added" to fav("added").title), cloud.list(other).value.favorites.associate { it.id to it.title })
        }

    @Test
    fun `a refused code or a copy that fails keeps the phone in its old list`() =
        test {
            device.household.value = tv
            cloud.list(tv).value = Library(listOf(fav("a")))
            val repository = repository()
            repository.titles()
            cloud.joinError = IllegalStateException("refused")
            assertTrue(runCatching { repository.join(other, takeListAlong = true) }.isFailure)
            cloud.joinError = null
            cloud.beforeAdd = { error("no connection") }
            assertTrue(runCatching { repository.join(other, takeListAlong = true) }.isFailure)
            assertEquals(tv, device.household.value)
            assertEquals(emptySet<Household>(), cloud.left.value)
        }

    @Test
    fun `disconnecting right after joining keeps the TV's list, not the emptied own one`() =
        test {
            cloud.list(tv).value = Library(listOf(fav("theirs")))
            val repository = repository()
            repository.join(tv)
            repository.leave()
            assertEquals(listOf("theirs"), local.library.value.favorites.map { it.id })
        }

    @Test
    fun `reading starts again after an error, with the last list kept meanwhile`() =
        test {
            device.household.value = tv
            cloud.list(tv).value = Library(listOf(fav("a")))
            val repository = repository()
            repository.titles()
            cloud.breakReading()
            repository.problem.first { it != null }
            assertEquals(listOf("a"), repository.titles())
            cloud.list(tv).value = Library(listOf(fav("a"), fav("b")))
            cloud.readError = null
            repository.library.first { it?.favorites?.size == 2 }
            repository.problem.first { it == null }
        }

    @Test
    fun `the device's own copy of a refused list doesn't hide the problem`() =
        test {
            device.household.value = tv
            cloud.list(tv).value = Library(listOf(fav("a")))
            cloud.copyFirst = true
            cloud.readError = SyncException(SyncProblem.NoAccess)
            cloud.joinError = SyncException(SyncProblem.NoAccess)
            val repository = repository()
            repository.problem.first { it == SyncProblem.NoAccess }
            val shown = mutableListOf<SyncProblem?>()
            val watching = launch { repository.problem.collect { shown += it } }
            delay(300)
            watching.cancel()
            assertEquals(listOf<SyncProblem?>(SyncProblem.NoAccess), shown)
            assertEquals(listOf("a"), repository.titles())
        }

    @Test
    fun `a lost membership is repaired with the stored key`() =
        test {
            device.household.value = tv
            cloud.list(tv).value = Library(listOf(fav("a")))
            cloud.readError = SyncException(SyncProblem.NoAccess)
            cloud.onJoin = { cloud.readError = null }
            assertEquals(listOf("a"), repository().titles())
        }

    @Test
    fun `a list that never loads is reported instead of shown as empty`() =
        test {
            device.household.value = tv
            cloud.silent = true
            val repository = repository()
            repository.problem.first { it == SyncProblem.Offline }
            assertNull(repository.library.value)
        }

    @Test
    fun `setting up the TV goes on with the same household after a failure`() =
        test {
            local.add(listOf(fav("a")))
            cloud.beforeAdd = { throw SyncException(SyncProblem.Failed) }
            val repository = repository()
            expect(SyncProblem.Failed) { repository.ensureHousehold() }
            cloud.beforeAdd = {}
            val household = repository.ensureHousehold()
            assertEquals(setOf(household), cloud.created.toSet())
            assertEquals(household, device.household.value)
            assertEquals(listOf("a"), cloud.list(household!!).value.favorites.map { it.id })
        }

    @Test
    fun `the same link is added once`() =
        test {
            val repository = repository()
            val draft = Draft("https://x.org/a", "x.org", "A", "", "")
            assertTrue(repository.add(draft))
            repository.library.first { it?.favorites?.size == 1 }
            assertFalse(repository.add(draft.copy(url = "https://x.org/a/")))
        }

    @Test
    fun `a favorite is saved when the screen closes before the list has loaded`() =
        test {
            device.household.value = tv
            cloud.silent = true
            val repository = repository()
            val saving = launch { repository.add(Draft("https://x.org/a", "x.org", "A", "", "")) }
            delay(50)
            saving.cancel()
            cloud.list(tv).first { it.favorites.size == 1 }
        }

    @Test
    fun `retries slow down`() {
        val timing = SyncTiming()
        assertEquals(listOf(2_000L, 4_000L, 8_000L), (0..2).map(timing::retryDelay))
        assertEquals(300_000L, timing.retryDelay(1_000))
    }

    private class FakeDevice : DeviceHousehold {
        override val household = MutableStateFlow<Household?>(null)

        override suspend fun setHousehold(value: Household?) {
            household.value = value
        }
    }

    /** The cloud. [answers] false: writes and reads wait forever, as Firestore does offline. */
    private class FakeLists : SharedLists {
        private val lists = java.util.concurrent.ConcurrentHashMap<Household, MutableStateFlow<Library>>()
        private val broken = MutableStateFlow(0)
        val created = java.util.concurrent.CopyOnWriteArrayList<Household>()
        val left = MutableStateFlow(emptySet<Household>())

        @Volatile var answers = true

        @Volatile var silent = false

        /** The list on the device comes before the server's refusal, as with Firestore. */
        @Volatile var copyFirst = false

        @Volatile var readError: Exception? = null

        @Volatile var serverReadError: Exception? = null

        @Volatile var joinError: Exception? = null

        @Volatile var onJoin: () -> Unit = {}

        @Volatile var beforeAdd: suspend () -> Unit = {}

        fun list(household: Household) = lists.getOrPut(household) { MutableStateFlow(Library()) }

        fun breakReading() {
            readError = IllegalStateException("broken")
            broken.value++
        }

        private suspend fun answer() {
            if (!answers) awaitCancellation()
        }

        override fun store(household: Household): LibraryStore =
            object : LibraryStore {
                private val list = list(household)

                override val library: Flow<Library> =
                    flow {
                        if (silent) awaitCancellation()
                        if (copyFirst) emit(list.value)
                        kotlinx.coroutines.flow.combine(list, broken) { l, _ -> l }.collect { l ->
                            readError?.let { throw it }
                            emit(l)
                        }
                    }

                override suspend fun add(items: List<Favorite>) {
                    beforeAdd()
                    answer()
                    list.value = list.value.let { it.copy(favorites = it.favorites + items) }
                }

                override suspend fun update(item: Favorite) {
                    list.value = list.value.let { l -> l.copy(favorites = l.favorites.map { if (it.id == item.id) item else it }) }
                }

                override suspend fun updatePositions(items: List<Favorite>) = Unit

                override suspend fun delete(id: String) {
                    list.value = list.value.let { l -> l.copy(favorites = l.favorites.filterNot { it.id == id }) }
                }

                override suspend fun deleteAll(ids: List<String>) {
                    list.value = list.value.let { l -> l.copy(favorites = l.favorites.filterNot { it.id in ids }) }
                }

                override suspend fun setOverride(serviceId: String, value: ServiceOverride) {
                    list.value = list.value.let { it.copy(overrides = it.overrides + (serviceId to value)) }
                }

                override suspend fun setGroupOrder(order: List<String>) {
                    list.value = list.value.copy(groupOrder = order)
                }
            }

        override suspend fun create(household: Household) {
            answer()
            created += household
        }

        override suspend fun join(household: Household) {
            answer()
            joinError?.let { throw it }
            onJoin()
        }

        override suspend fun leave(household: Household) {
            answer()
            left.value += household
        }

        override suspend fun read(household: Household): Library {
            answer()
            serverReadError?.let { throw it }
            return list(household).value
        }

        override fun problemOf(error: Throwable) = SyncProblem.Failed
    }
}
