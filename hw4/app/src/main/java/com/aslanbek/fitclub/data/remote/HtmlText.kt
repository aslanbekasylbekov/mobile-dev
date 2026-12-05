package com.aslanbek.fitclub.data.remote

object HtmlText {
    private val lineBreak = Regex("(?i)<br\\s*/?>")
    private val blockEnd = Regex("(?i)</(p|div|h[1-6]|ul|ol)>")
    private val listItem = Regex("(?i)<li[^>]*>")
    private val anyTag = Regex("<[^>]+>")
    private val numericEntity = Regex("&#(x?[0-9a-fA-F]+);")
    private val spaces = Regex("[ \\t\\u00A0]+")
    private val manyNewLines = Regex("\\n{3,}")

    private val namedEntities = mapOf(
        "&nbsp;" to " ",
        "&lt;" to "<",
        "&gt;" to ">",
        "&quot;" to "\"",
        "&#39;" to "'",
        "&apos;" to "'",
        "&ndash;" to "–",
        "&mdash;" to "—",
        "&deg;" to "°"
    )

    fun toPlainText(html: String): String {
        if (html.isBlank()) return ""
        var text = html
            .replace("\r", "")
            .replace("\n", " ")
            .replace(lineBreak, "\n")
            .replace(listItem, "\n• ")
            .replace(blockEnd, "\n")
            .replace(anyTag, "")
        namedEntities.forEach { (entity, value) -> text = text.replace(entity, value) }
        text = text.replace(numericEntity) { match ->
            val raw = match.groupValues[1]
            val code = if (raw.startsWith("x") || raw.startsWith("X")) raw.drop(1).toIntOrNull(16) else raw.toIntOrNull()
            code?.let { String(Character.toChars(it)) } ?: match.value
        }
        text = text.replace("&amp;", "&")

        return text.lines()
            .joinToString("\n") { it.replace(spaces, " ").trim() }
            .replace(manyNewLines, "\n\n")
            .trim()
    }
}
