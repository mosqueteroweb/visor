package com.visor.archivos.core

/** Etiqueta encontrada en un texto XML/HTML. [name] y las claves de [attrs] van en minúsculas y sin prefijo. */
class XmlTag(
    val name: String,
    val closing: Boolean,
    val selfClosing: Boolean,
    val attrs: Map<String, String>,
    val start: Int,
    val end: Int,
) {
    fun attr(key: String): String? = attrs[key]
}

/**
 * Lector de etiquetas tolerante. Los ePub suelen traer XML mal formado (entidades HTML,
 * etiquetas sin cerrar) que un analizador estricto rechaza; aquí basta con encontrar etiquetas y texto.
 */
object MiniXml {
    private val tag = Regex("<(/?)([A-Za-z_][\\w:.\\-]*)([^<>]*?)(/?)>")
    // Solo se intenta al principio de cada palabra: si no, un texto largo sin «=» costaría su cuadrado
    private val attr = Regex("(?<![^\\s=/>\"'])([^\\s=/>\"']+)\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s\"'>]+))")
    private val spaces = Regex("\\s+")
    private val entity = Regex("&(#[xX][0-9a-fA-F]+|#\\d+|[a-zA-Z]+);")
    private val named = mapOf(
        "amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to "\u00A0",
        "mdash" to "—", "ndash" to "–", "hellip" to "…", "laquo" to "«", "raquo" to "»",
        "iexcl" to "¡", "iquest" to "¿", "lsquo" to "‘", "rsquo" to "’", "ldquo" to "“", "rdquo" to "”",
    )

    /** Borra los comentarios con espacios, para que no cuenten como etiquetas y no se muevan las posiciones. */
    fun clean(text: String): String = replaceBetween(text, "<!--", "-->") { from, to -> repeat(to - from) { append(' ') } }

    /**
     * Sustituye cada tramo de [open] a [close], ambos incluidos. Recorre el texto una sola vez: con
     * una expresión regular, un archivo lleno de aperturas sin cerrar bloqueaba el análisis minutos.
     */
    private inline fun replaceBetween(text: String, open: String, close: String, with: StringBuilder.(Int, Int) -> Unit): String {
        var start = text.indexOf(open)
        if (start < 0) return text
        val out = StringBuilder(text.length)
        var from = 0
        while (start >= 0) {
            val end = text.indexOf(close, start + open.length)
            if (end < 0) break
            out.append(text, from, start)
            out.with(start, end + close.length)
            from = end + close.length
            start = text.indexOf(open, from)
        }
        return out.append(text, from, text.length).toString()
    }

    /** Tramos «<…>» sin otro «<» dentro, los únicos que pueden ser una etiqueta. */
    private fun candidates(text: String): Sequence<Pair<Int, Int>> = sequence {
        var i = text.indexOf('<')
        while (i >= 0) {
            var j = i + 1
            while (j < text.length && text[j] != '<' && text[j] != '>') j++
            if (j >= text.length) break
            if (text[j] == '>') yield(i to j + 1)
            i = if (text[j] == '<') j else text.indexOf('<', j)
        }
    }

    fun tags(text: String): List<XmlTag> = candidates(text).mapNotNull { (from, to) ->
        val m = tag.matchEntire(text.substring(from, to)) ?: return@mapNotNull null
        val attrs = HashMap<String, String>()
        for (a in attr.findAll(m.groupValues[3])) {
            val key = a.groupValues[1].lowercase()
            val value = decode(a.groups[2]?.value ?: a.groups[3]?.value ?: a.groupValues[4])
            attrs[key] = value
            attrs.putIfAbsent(key.substringAfter(':'), value)
        }
        XmlTag(
            name = m.groupValues[2].substringAfter(':').lowercase(),
            closing = m.groupValues[1] == "/",
            selfClosing = m.groupValues[4] == "/",
            attrs = attrs,
            start = from,
            end = from + m.value.length,
        )
    }.toList()

    /** Texto visible entre dos posiciones, sin etiquetas y con los espacios normalizados. */
    fun innerText(text: String, from: Int, to: Int): String {
        val part = text.substring(from, to)
        val raw = replaceBetween(part, "<![CDATA[", "]]>") { a, b -> append(part, a + 9, b - 3) }
        return decode(replaceBetween(raw, "<", ">") { _, _ -> append(' ') }).replace(spaces, " ").trim()
    }

    fun decode(s: String): String = if ('&' !in s) s else entity.replace(s) { m ->
        val e = m.groupValues[1]
        val code = when {
            e.startsWith("#x") || e.startsWith("#X") -> e.substring(2).toIntOrNull(16)
            e.startsWith("#") -> e.substring(1).toIntOrNull()
            else -> null
        }
        when {
            code != null && Character.isValidCodePoint(code) -> String(Character.toChars(code))
            code == null -> named[e] ?: m.value
            else -> m.value
        }
    }
}
