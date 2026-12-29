package to.wim.tvfavorites.logic

import java.net.URI
import java.util.Locale

/** What a web page says about itself in its `<head>` (Open Graph, Twitter cards, `<title>`). */
data class PageMetadata(
    val title: String = "",
    val description: String = "",
    val imageUrl: String = "",
    val siteName: String = "",
    /**
     * The page's own link to itself, as it declares it for apps (`al:android:url`) or sharing
     * (`og:url`, `<link rel="canonical">`), or empty.
     */
    val canonicalUrl: String = "",
)

object PageMetadataParser {
    // A name is read once from its start (possessive, not inside another name): a tag that is one long word stays quick.
    private val attribute = Regex("""(?<![a-zA-Z:_-])([a-zA-Z:_-]++)\s*=\s*("([^"]*)"|'([^']*)')""")
    private val titleOpen = Regex("""<title[^>]{0,200}>""", RegexOption.IGNORE_CASE)

    /** The longest description kept; a preview is a few sentences. */
    const val MAX_DESCRIPTION = 1000
    const val MAX_SITE_NAME = 100

    private val metaCharset = Regex("""<meta[^>]{0,200}charset\s*=\s*["']?([A-Za-z0-9_.:-]{2,40})""", RegexOption.IGNORE_CASE)

    /**
     * How a page's bytes are written: by its byte-order mark, else as the server says ([header]),
     * else as the page itself says near its start, else UTF-8. An unknown name is UTF-8 too.
     */
    fun charsetOf(header: String?, bytes: ByteArray): java.nio.charset.Charset {
        fun startsWith(vararg mark: Int) = bytes.size >= mark.size && mark.indices.all { bytes[it] == mark[it].toByte() }
        if (startsWith(0xEF, 0xBB, 0xBF)) return Charsets.UTF_8
        if (startsWith(0xFE, 0xFF) || startsWith(0xFF, 0xFE)) return Charsets.UTF_16
        val start = String(bytes, 0, minOf(bytes.size, 4096), Charsets.ISO_8859_1)
        // A tag that could be read byte by byte is not in UTF-16 or UTF-32, whatever it says (browsers read it as UTF-8).
        val inPage = metaCharset.find(start)?.groupValues?.get(1)?.takeUnless { it.startsWith("utf-16", ignoreCase = true) || it.startsWith("utf-32", ignoreCase = true) }
        val name = header ?: inPage
        return name?.let { runCatching { java.nio.charset.Charset.forName(it) }.getOrNull() } ?: Charsets.UTF_8
    }

    /** Reads the page's own description of itself. Relative image links are made absolute with [pageUrl]. */
    fun parse(html: String, pageUrl: String): PageMetadata {
        val head = html.substringBefore("</head>", html)
        val meta = mutableMapOf<String, String>()
        for (attrs in tags(head, "meta")) {
            val key = (attrs["property"] ?: attrs["name"] ?: attrs["itemprop"])?.lowercase(Locale.ROOT) ?: continue
            val content = attrs["content"] ?: continue
            if (content.isNotBlank()) meta.putIfAbsent(key, decodeEntities(content).trim())
        }
        val title =
            meta["og:title"] ?: meta["twitter:title"] ?: meta["title"]
                ?: between(head, titleOpen, "</title>").firstOrNull()?.let { decodeEntities(it).trim() }
                ?: ""
        val canonical = tags(head, "link").firstOrNull { it["rel"].equals("canonical", ignoreCase = true) }?.get("href")?.takeIf { it.isNotBlank() }
        val description = meta["og:description"] ?: meta["twitter:description"] ?: meta["description"] ?: ""
        // Landscape first (the cards and home screen tiles are 16:9), else whatever picture there is.
        val pictures = pictures(head, html, pageUrl)
        val image = pictures.firstOrNull { it.portrait == false } ?: pictures.firstOrNull { it.portrait == null } ?: pictures.firstOrNull()
        return PageMetadata(
            title = title.collapseSpaces().take(FavoriteLimits.TITLE).trimEnd(),
            description = description.collapseSpaces().take(MAX_DESCRIPTION).trimEnd(),
            imageUrl = image?.url.orEmpty(),
            siteName = meta["og:site_name"].orEmpty().collapseSpaces().take(MAX_SITE_NAME).trimEnd(),
            canonicalUrl =
                listOfNotNull(meta["al:android:url"], meta["al:web:url"], meta["og:url"], canonical)
                    .map { absolute(decodeEntities(it), pageUrl) }
                    .firstOrNull { it.startsWith("https://") && !FavoriteLimits.linkTooLong(it) }
                    .orEmpty(),
        )
    }

    /** A picture the page offers; [portrait] is null when its size isn't given. */
    private data class Picture(val url: String, val portrait: Boolean?)

    private val jsonLdOpen = Regex("""<script[^>]{0,500}type=["']application/ld\+json["'][^>]{0,500}>""", RegexOption.IGNORE_CASE)
    private val jsonImage = Regex(""""(?:image|thumbnailUrl|contentUrl)"\s*:\s*(?:\[\s*)?(?:\{[^}]{0,2000}?"url"\s*:\s*)?"([^"]{1,2000})"""")

    /**
     * The attributes of every `<name …>` tag in [text], names in lower case. Each character is
     * looked at once, however many tags are opened and never closed.
     */
    private fun tags(text: String, name: String): Sequence<Map<String, String>> =
        sequence {
            var from = 0
            while (true) {
                val start = text.indexOf("<$name", from, ignoreCase = true)
                if (start < 0) break
                val end = text.indexOf('>', start)
                if (end < 0) break
                from = end + 1
                val inside = text.substring(start + name.length + 1, end)
                // "<meta …>", not "<metadata>".
                if (inside.firstOrNull()?.isLetterOrDigit() == true) continue
                yield(
                    attribute.findAll(inside).associate { m ->
                        m.groupValues[1].lowercase(Locale.ROOT) to (m.groups[3]?.value ?: m.groups[4]?.value.orEmpty())
                    },
                )
            }
        }

    /** What stands between each [open] tag and the [close] after it. Stops at an opening tag that is never closed. */
    private fun between(text: String, open: Regex, close: String): Sequence<String> =
        sequence {
            var from = 0
            while (true) {
                val start = open.find(text, from) ?: break
                val end = text.indexOf(close, start.range.last + 1, ignoreCase = true)
                if (end < 0) break
                yield(text.substring(start.range.last + 1, end))
                from = end + close.length
            }
        }

    /**
     * Every picture in the page's preview tags (each og:image with the width and height after
     * it, Twitter cards) and its schema.org data, in that order, without duplicates.
     */
    private fun pictures(head: String, html: String, pageUrl: String): List<Picture> {
        val found = mutableListOf<Picture>()
        var current: String? = null
        var width: Int? = null
        var height: Int? = null

        fun flush() {
            current?.let { url ->
                found += Picture(url, if (width != null && height != null) height!! > width!! else null)
            }
            current = null
            width = null
            height = null
        }
        for (attrs in tags(head, "meta")) {
            val key = (attrs["property"] ?: attrs["name"] ?: attrs["itemprop"])?.lowercase(Locale.ROOT) ?: continue
            val content = attrs["content"]?.let(::decodeEntities)?.trim().orEmpty()
            if (content.isEmpty()) continue
            when (key) {
                "og:image", "og:image:url", "og:image:secure_url", "twitter:image", "twitter:image:src", "image", "thumbnailurl" -> {
                    // og:image:url and og:image:secure_url right after an og:image name the same picture.
                    val sameAsBefore = current != null && width == null && (key == "og:image:url" || key == "og:image:secure_url")
                    if (!sameAsBefore) {
                        flush()
                        current = absolute(content, pageUrl)
                    }
                }
                "og:image:width" -> width = content.toIntOrNull()
                "og:image:height" -> height = content.toIntOrNull()
            }
        }
        flush()
        for (block in between(html, jsonLdOpen, "</script>")) {
            jsonImage.findAll(block).forEach { m ->
                found += Picture(absolute(m.groupValues[1].replace("\\/", "/"), pageUrl), null)
            }
        }
        // Only pictures on the web: never a file or another app's data on the device.
        return found.filter { DeepLinks.isWebLink(it.url) && it.url.length <= FavoriteLimits.LINK }.distinctBy { it.url }
    }

    private fun absolute(link: String, base: String): String {
        if (link.isBlank()) return ""
        if (link.startsWith("//")) return "https:$link"
        return runCatching { URI(base).resolve(link.replace(" ", "%20")).toString() }.getOrDefault(link)
    }

    fun decodeEntities(text: String): String =
        Regex("""&(#x?[0-9a-fA-F]+|[a-zA-Z]+);""").replace(text) { m ->
            val code = m.groupValues[1]
            when {
                code.startsWith("#x", ignoreCase = true) -> code.drop(2).toIntOrNull(16)?.takeIf(Character::isValidCodePoint)?.let { String(Character.toChars(it)) }
                code.startsWith("#") -> code.drop(1).toIntOrNull()?.takeIf(Character::isValidCodePoint)?.let { String(Character.toChars(it)) }
                else -> namedEntities[code]
            } ?: m.value
        }

    private val namedEntities =
        mapOf(
            "amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to " ",
            "eacute" to "é", "egrave" to "è", "ecirc" to "ê", "euml" to "ë", "aacute" to "á", "agrave" to "à",
            "acirc" to "â", "auml" to "ä", "iuml" to "ï", "ouml" to "ö", "uuml" to "ü", "ccedil" to "ç",
            "ntilde" to "ñ", "oacute" to "ó", "uacute" to "ú", "iacute" to "í", "szlig" to "ß",
            "hellip" to "…", "ndash" to "–", "mdash" to "—", "rsquo" to "’", "lsquo" to "‘",
            "rdquo" to "”", "ldquo" to "“", "laquo" to "«", "raquo" to "»",
        )

    private fun String.collapseSpaces() = replace(Regex("""\s+"""), " ").trim()
}

object Titles {
    private val season = Regex("""(seizoen|season|saison|staffel|temporada|stagione|serie|series|reeks)\s*\d+""", RegexOption.IGNORE_CASE)

    /** Words around a title that streaming sites add to their page titles. */
    private val prefixes =
        listOf(
            "watch ", "kijk ", "bekijk ", "regarder ", "ansehen: ", "guarda ", "ver ", "mira ",
        )

    /**
     * Strips the site's own name and filler from a page title: "Watch Dark | Netflix Official
     * Site" gives "Dark", "De Mol - VRT MAX" gives "De Mol".
     */
    fun clean(title: String, serviceName: String, siteName: String = ""): String {
        var t = title.trim()
        val names = listOf(serviceName, siteName).filter { it.isNotBlank() }
        for (separator in listOf(" | ", " - ", " – ", " — ", " · ", " :: ")) {
            val parts = t.split(separator)
            if (parts.size > 1) {
                val kept = parts.filterNot { part -> names.any { hasWords(part, it) } }
                t = (kept.ifEmpty { parts.take(1) }).joinToString(separator)
            }
        }
        for (name in names) {
            for (suffix in listOf(" on $name", " op $name", " sur $name", " auf $name", " su $name", " en $name")) {
                if (t.endsWith(suffix, ignoreCase = true)) t = t.dropLast(suffix.length)
            }
        }
        // "Mijn Restaurant - Seizoen 2" is a favorite of the show, not of one season.
        for (separator in listOf(" | ", " - ", " – ", " — ", " · ", ": ")) {
            val parts = t.split(separator)
            if (parts.size > 1) t = parts.filterNot { season.matches(it.trim()) }.ifEmpty { parts.take(1) }.joinToString(separator)
        }
        prefixes.firstOrNull { t.startsWith(it, ignoreCase = true) }?.let { t = t.drop(it.length) }
        t = t.trim().trim('"', '“', '”', '\'', '‘', '’').trim()
        return t
    }

    /** True when [name]'s words stand in [part] as whole words: "ARTE" is in "ARTE Concert", not in "Carte blanche". */
    private fun hasWords(part: String, name: String): Boolean {
        val words = normalize(name)
        return words.isNotEmpty() && " ${normalize(part)} ".contains(" $words ")
    }

    /** True when [title] says nothing about the show (the page title is just the site's name). */
    fun isGeneric(title: String, serviceName: String, siteName: String = ""): Boolean {
        val n = normalize(title)
        if (n.isEmpty()) return true
        return listOf(serviceName, siteName).filter { it.isNotBlank() }.any { normalize(it) == n } ||
            n in setOf("home", "homepage", "startpagina", "accueil", "startseite", "inicio", "404", "not found", "page not found")
    }

    /** Lower case, accents and punctuation removed, for comparing titles. */
    fun normalize(text: String): String =
        java.text.Normalizer
            .normalize(text, java.text.Normalizer.Form.NFD)
            .replace(Regex("""\p{M}+"""), "")
            .lowercase(Locale.ROOT)
            .replace("&", "and")
            .replace(Regex("""[^\p{L}\p{N}]+"""), " ")
            .trim()
}
