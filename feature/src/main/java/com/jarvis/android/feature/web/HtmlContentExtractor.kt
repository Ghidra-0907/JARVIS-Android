package com.jarvis.android.feature.web

/**
 * Clean HTML-to-text parser for extracting titles and readable body content from web pages
 * without executing scripts or loading external trackers.
 */
object HtmlContentExtractor {

    data class ExtractedWebPage(
        val title: String,
        val plainText: String,
        val wordCount: Int
    )

    private val scriptStyleRegex = Regex("(?is)<(script|style|noscript|svg|header|footer|nav)[^>]*>.*?</\\1>")
    private val titleRegex = Regex("(?is)<title[^>]*>(.*?)</title>")
    private val blockTagRegex = Regex("(?i)</?(p|div|br|li|h[1-6]|tr|article|section)[^>]*>")
    private val anyTagRegex = Regex("(?s)<[^>]+>")
    private val multiSpaceRegex = Regex("[ \\t\\x0B\\f\\r]+")
    private val multiNewlineRegex = Regex("\\n{3,}")

    fun extract(html: String, maxChars: Int = 8000): ExtractedWebPage {
        val rawTitle = titleRegex.find(html)?.groupValues?.getOrNull(1).orEmpty()
        val title = decodeEntities(anyTagRegex.replace(rawTitle, "")).trim().ifBlank { "Trang web" }

        val withoutScripts = scriptStyleRegex.replace(html, " ")
        val withLineBreaks = blockTagRegex.replace(withoutScripts, "\n")
        val stripped = anyTagRegex.replace(withLineBreaks, " ")
        val decoded = decodeEntities(stripped)
            .lines()
            .map { multiSpaceRegex.replace(it, " ").trim() }
            .filter { it.length >= 2 }
            .joinToString("\n")
            .let { multiNewlineRegex.replace(it, "\n\n") }
            .take(maxChars)

        val words = if (decoded.isBlank()) 0 else decoded.split(Regex("\\s+")).size
        return ExtractedWebPage(
            title = title,
            plainText = decoded,
            wordCount = words
        )
    }

    private fun decodeEntities(text: String): String {
        return text
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace(Regex("&#(\\d+);")) { match ->
                val code = match.groupValues[1].toIntOrNull()
                if (code != null && code in 32..0x10FFFF) String(Character.toChars(code)) else ""
            }
    }
}
