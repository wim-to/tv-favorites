package to.wim.tvfavorites.logic

import org.junit.Test
import org.junit.Assert.assertEquals
import to.wim.tvfavorites.model.ServiceOverride

class ServiceSummaryTest {
    @Test
    fun noOverridesIsZero() {
        assertEquals(0, ServiceSummary.customCount(emptyMap()))
    }

    @Test
    fun emptyOverridesDoNotCount() {
        assertEquals(0, ServiceSummary.customCount(mapOf("vtmgo" to ServiceOverride())))
    }

    @Test
    fun packageOrTemplateCounts() {
        val overrides =
            mapOf(
                "vtmgo" to ServiceOverride(packageName = "com.example.app"),
                "vrtmax" to ServiceOverride(linkTemplate = "https://x/{id}"),
                "netflix" to ServiceOverride(),
            )
        assertEquals(2, ServiceSummary.customCount(overrides))
    }
}
