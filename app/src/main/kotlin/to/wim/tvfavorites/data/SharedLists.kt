package to.wim.tvfavorites.data

import kotlinx.coroutines.flow.Flow
import to.wim.tvfavorites.logic.Household
import to.wim.tvfavorites.logic.SyncProblem
import to.wim.tvfavorites.model.Library

/** The lists shared through the cloud ([FirebaseSharedLists]); a fake in the tests. */
interface SharedLists {
    fun store(household: Household): LibraryStore

    /** Creates [household] with this device as a member. Can be repeated after it stopped halfway. */
    suspend fun create(household: Household)

    /** Makes this device a member. Can be repeated. */
    suspend fun join(household: Household)

    suspend fun leave(household: Household)

    /** The list as the server has it, never this device's own copy. Fails without a connection. */
    suspend fun read(household: Household): Library

    fun problemOf(error: Throwable): SyncProblem
}

/** Remembers which household this device belongs to ([SettingsStore]). */
interface DeviceHousehold {
    val household: Flow<Household?>

    suspend fun setHousehold(value: Household?)
}
