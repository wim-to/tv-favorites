package to.wim.tvfavorites.logic

/** Why the shared list can't be read or changed, as far as the user can do something about it. */
enum class SyncProblem {
    /** No answer from the server. */
    Offline,

    /** This device is no member of the list's household, or the code is wrong. */
    NoAccess,

    Failed,
}

class SyncException(val problem: SyncProblem, cause: Throwable? = null) : Exception(problem.name, cause)
