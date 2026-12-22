package to.wim.tvfavorites.ui.theme

import androidx.annotation.StringRes
import to.wim.tvfavorites.R
import to.wim.tvfavorites.logic.SyncException
import to.wim.tvfavorites.logic.SyncProblem

/** What the screens say when the list can't be read. */
@StringRes
fun syncText(problem: SyncProblem, onTv: Boolean): Int =
    when (problem) {
        SyncProblem.Offline -> R.string.sync_offline
        SyncProblem.NoAccess -> if (onTv) R.string.tv_sync_no_access else R.string.sync_no_access
        SyncProblem.Failed -> R.string.sync_failed
    }

/** Why connecting to a TV failed. */
@StringRes
fun pairText(error: Throwable): Int =
    when ((error as? SyncException)?.problem) {
        SyncProblem.Offline -> R.string.pair_offline
        SyncProblem.NoAccess -> R.string.pair_code_refused
        else -> R.string.pair_failed
    }
