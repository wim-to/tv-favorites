package to.wim.tvfavorites.logic

import to.wim.tvfavorites.model.ServiceOverride

/** The state shown under Settings › Streaming apps: how many services have a TV app or link of their own. */
object ServiceSummary {
    fun customCount(overrides: Map<String, ServiceOverride>): Int = overrides.values.count { !it.isEmpty }
}
