package to.wim.tvfavorites.logic

import to.wim.tvfavorites.model.Favorite

/**
 * A favorite as it is stored in the shared list. Every device that has the code can write there,
 * so a field may be missing or hold something else than expected: that favorite is read as far
 * as it goes or left out, and never stops the list from loading.
 */
object FavoriteDocument {
    fun read(id: String, data: Map<String, Any?>): Favorite? {
        val title = data["title"] as? String ?: return null
        val url = data["url"] as? String ?: return null
        return Favorite(
            id = id,
            title = title,
            url = url,
            serviceId = ServiceCatalog.storedId(data["serviceId"] as? String),
            description = data["description"] as? String ?: "",
            // Favorites saved by 0.1.x may only have a (TMDB) poster.
            imageUrl = listOf(data["imageUrl"], data["posterUrl"]).firstNotNullOfOrNull { (it as? String)?.takeIf(DeepLinks::isWebLink) }.orEmpty(),
            position = (data["position"] as? Number)?.toLong() ?: 0,
            addedAt = (data["addedAt"] as? Number)?.toLong() ?: 0,
        )
    }
}
