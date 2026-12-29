package to.wim.tvfavorites.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import to.wim.tvfavorites.BuildConfig
import to.wim.tvfavorites.logic.Draft
import to.wim.tvfavorites.logic.ConsentGate
import to.wim.tvfavorites.logic.DraftBuilder
import to.wim.tvfavorites.logic.PageMetadata
import to.wim.tvfavorites.logic.PageMetadataParser
import to.wim.tvfavorites.logic.ServiceCatalog
import to.wim.tvfavorites.logic.SharedLink
import to.wim.tvfavorites.logic.Titles
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Looks up a shared link: the title, description and picture the service's own page gives
 * (its preview tags).
 */
class DetailsFetcher(private val http: OkHttpClient) {
    suspend fun fetch(link: SharedLink): Draft =
        withContext(Dispatchers.IO) {
            val (finalUrl, page) = readPage(link.url)
            DraftBuilder.build(link, finalUrl, page)
        }

    /** What the page says now, or null when it couldn't be read or says nothing about the show: the favorite then stays as it is. */
    suspend fun refresh(link: SharedLink): Draft? =
        withContext(Dispatchers.IO) {
            val (finalUrl, page) = readPage(link.url)
            page?.takeIf { DraftBuilder.isUseful(link, finalUrl, it) }?.let { DraftBuilder.build(link, finalUrl, it) }
        }

    /**
     * The page after redirects, and what it says about itself (null when it couldn't be read, or
     * only a cookie or privacy wall answered). Link-preview bots are asked first: sites fill in
     * their preview tags for them (that is what the tags are for) and usually let them past their
     * consent walls. The app never accepts consent itself; past a wall it only tries the page the
     * wall would return to.
     */
    private fun readPage(url: String): Pair<String, PageMetadata?> {
        // One limit for the whole lookup: a slow site doesn't keep the Add screen waiting on each try in turn.
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(MAX_SECONDS)
        val preview = "facebookexternalhit/1.1 (compatible; TV Favorites/${BuildConfig.VERSION_NAME})"
        val browser = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0 Mobile Safari/537.36"
        var best: Pair<String, PageMetadata?> = url to null
        for (agent in listOf(preview, browser)) {
            val (finalUrl, page) = readOne(url, agent, deadline) ?: continue
            val usable =
                if (ConsentGate.isGate(finalUrl, page)) {
                    ConsentGate.returnUrl(finalUrl, url)?.let { back -> readOne(back, agent, deadline) }?.takeUnless { (f, p) -> ConsentGate.isGate(f, p) }
                } else {
                    finalUrl to page
                } ?: continue
            best = usable
            val (usableUrl, usablePage) = usable
            val serviceName = ServiceCatalog.match(usableUrl)?.name ?: ServiceCatalog.nameOf(ServiceCatalog.serviceIdFor(usableUrl))
            if (usablePage != null && !Titles.isGeneric(Titles.clean(usablePage.title, serviceName, usablePage.siteName), serviceName, usablePage.siteName)) break
        }
        return best
    }

    private fun readOne(url: String, agent: String, deadline: Long): Pair<String, PageMetadata?>? {
        val (finalUrl, html) = runCatching { get(url, agent, deadline) }.getOrNull() ?: return null
        return finalUrl to PageMetadataParser.parse(html, finalUrl)
    }

    private fun get(url: String, agent: String, deadline: Long): Pair<String, String>? {
        val left = deadline - System.nanoTime()
        if (left <= 0) return null
        val request =
            Request
                .Builder()
                .url(url)
                .header("User-Agent", agent)
                .header("Accept", "text/html,application/xhtml+xml")
                .header("Accept-Language", Locale.getDefault().toLanguageTag() + ",en;q=0.5")
                .build()
        val call = http.newCall(request)
        // Not all of it for one request: a site that keeps the first one waiting leaves time for the next.
        call.timeout().timeout(minOf(left, TimeUnit.SECONDS.toNanos(MAX_SECONDS_EACH)), TimeUnit.NANOSECONDS)
        call.execute().use { response ->
            if (!response.isSuccessful) return null
            val body = response.body.source()
            body.request(MAX_PAGE_BYTES)
            val bytes = body.buffer.readByteArray(minOf(body.buffer.size, MAX_PAGE_BYTES))
            val charset = PageMetadataParser.charsetOf(response.body.contentType()?.charset()?.name(), bytes)
            return response.request.url.toString() to String(bytes, charset)
        }
    }

    companion object {
        private const val MAX_PAGE_BYTES = 1_500_000L
        private const val MAX_SECONDS = 25L
        private const val MAX_SECONDS_EACH = 12L
    }
}
