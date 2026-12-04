package to.wim.tvfavorites.logic

import kotlin.coroutines.cancellation.CancellationException

object Membership {
    /**
     * Joins a household by writing this device's member record with [write]. The record can be
     * written only once, so a device that is a member already (a join that stopped halfway) is
     * refused: when [refused] says the error is such a refusal and [isMember] finds the record,
     * the join counts as done. Any other error, and a refusal for a device that is no member
     * (a wrong or old code), is thrown as it came.
     */
    suspend fun join(
        write: suspend () -> Unit,
        refused: (Throwable) -> Boolean,
        isMember: suspend () -> Boolean,
    ) {
        try {
            write()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!refused(e) || !memberAlready(isMember)) throw e
        }
    }

    private suspend fun memberAlready(isMember: suspend () -> Boolean): Boolean =
        try {
            isMember()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Someone who is no member may not read the record either.
            false
        }
}
