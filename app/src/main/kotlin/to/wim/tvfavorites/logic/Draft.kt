package to.wim.tvfavorites.logic

/** The details of a new favorite, before the user saves it. */
data class Draft(
    val url: String,
    val serviceId: String,
    val title: String,
    val description: String,
    val imageUrl: String,
)

object DraftBuilder {
    /**
     * Whether [page] says something about the show. A page whose title is only the site's name (a
     * sign-in wall or a landing page) has the site's general description and picture too.
     */
    fun isUseful(link: SharedLink, finalUrl: String, page: PageMetadata): Boolean {
        val sharedName = ServiceCatalog.match(link.url)?.name ?: ServiceCatalog.nameOf(ServiceCatalog.serviceIdFor(link.url))
        // Asked with the name of the shared link's service and of the page that answered: they can differ.
        val names = listOfNotNull(sharedName, ServiceCatalog.match(finalUrl)?.name).distinct()
        return names.none { Titles.isGeneric(Titles.clean(page.title, it, page.siteName), it, page.siteName) }
    }

    /** What a new lookup found ([fresh]) put on the form as it is [now]: what was typed since [asked] stays. */
    fun refreshed(asked: Draft, now: Draft, fresh: Draft): Draft {
        fun pick(before: String, typed: String, found: String) = if (typed != before || found.isBlank()) typed else found
        return now.copy(
            title = pick(asked.title, now.title, fresh.title),
            description = pick(asked.description, now.description, fresh.description),
            imageUrl = pick(asked.imageUrl, now.imageUrl, fresh.imageUrl),
        )
    }

    /**
     * Combines what is known about a shared link: the page's own title, description and
     * picture first, then the title in the shared text, then the link's path.
     */
    fun build(link: SharedLink, finalUrl: String, page: PageMetadata?): Draft {
        val sharedService = ServiceCatalog.match(link.url)
        val usefulPage = page?.takeIf { isUseful(link, finalUrl, it) }
        // Never a consent wall's or a sign-in page's address: the page's own link or the shared one.
        val url = ConsentGate.chooseLink(link.url, finalUrl.ifBlank { link.url }, page?.canonicalUrl.orEmpty(), pageSaysNothing = page != null && usefulPage == null)
        val service = ServiceCatalog.match(url) ?: sharedService
        val serviceId = service?.id ?: ServiceCatalog.serviceIdFor(url)
        val serviceName = service?.name ?: ServiceCatalog.nameOf(serviceId)
        return Draft(
            url = url,
            serviceId = serviceId,
            title = titleFor(link, url, page, serviceName),
            description = usefulPage?.description.orEmpty(),
            imageUrl = usefulPage?.imageUrl.orEmpty(),
        )
    }

    /** The show's title: the page's, else the one in the shared text, else the link's path. */
    fun titleFor(link: SharedLink, url: String, page: PageMetadata?, serviceName: String): String {
        val fromPage = page?.let { Titles.clean(it.title, serviceName, it.siteName) }.orEmpty()
        if (!Titles.isGeneric(fromPage, serviceName, page?.siteName.orEmpty())) return fromPage
        val fromShare = Titles.clean(link.titleHint, serviceName)
        if (!Titles.isGeneric(fromShare, serviceName)) return fromShare
        return SharedText.titleFromPath(url)
    }
}
