package com.visor.archivos.editor

import com.visor.archivos.core.SafeFile
import java.io.File
import java.io.IOException

/** Nombre y extensión de los textos que se guardan como archivo. */
object TextFile {
    /** Las que se ofrecen con un toque; cualquier otra se puede escribir. */
    val extensions = listOf("txt", "md", "html", "json", "csv", "pgn")

    /**
     * Hasta aquí el cuadro de escribir va fluido. Una sola línea larguísima (HTML o JSON sin saltos) le
     * cuesta mucho más que muchos párrafos: con 100.000 letras tarda más de un segundo por tecla.
     */
    const val MAX_EDIT = 300_000
    const val MAX_LINE = 20_000

    private const val MAX_NAME = 80
    private const val SUGGESTED = 40
    private val tag = Regex("<[A-Za-z/!?][^>]*(?:>|$)")
    private val forbidden = Regex("""[\\/:*?"<>|\p{Cntrl}]+""")

    /** Lo que no se puede editar se puede guardar igual. */
    fun editable(text: String): Boolean = text.length <= MAX_EDIT && longestLine(text) <= MAX_LINE

    fun longestLine(text: String): Int {
        var longest = 0
        var start = 0
        while (true) {
            val end = text.indexOf('\n', start)
            if (end < 0) return maxOf(longest, text.length - start)
            longest = maxOf(longest, end - start)
            start = end + 1
        }
    }

    /** Nombre propuesto: el principio de la primera línea con letras o números, cortado por palabras. */
    fun suggestName(text: String, fallback: String): String {
        // Una línea puede medir medio millón de letras: basta con el principio. Sin las etiquetas de un HTML
        val line = text.lineSequence().map { it.trimStart().take(400).replace(tag, " ") }.firstOrNull { it.any(Char::isLetterOrDigit) } ?: return fallback
        val clean = cleanName(line).trim('#', '-', '=', '_', ' ', '.')
        if (clean.length <= SUGGESTED) return clean.ifEmpty { fallback }
        val cut = clean.take(SUGGESTED + 1).substringBeforeLast(' ', "")
        return cut.ifEmpty { cutAt(clean, SUGGESTED) }.trim()
    }

    fun cleanExtension(raw: String): String = raw.trim().trimStart('.').filter { it.isLetterOrDigit() || it == '.' || it == '-' || it == '_' }.take(12).trimEnd('.')

    /** Nombre completo, o null si falta el nombre o la extensión. No repite la extensión si ya está escrita. */
    fun fileName(name: String, extension: String): String? {
        val ext = cleanExtension(extension)
        val base = cleanName(name).trimStart('.')
        if (ext.isEmpty() || base.isEmpty()) return null
        val stem = if (base.endsWith(".$ext", ignoreCase = true)) base.dropLast(ext.length + 1) else base
        return cutAt(stem, MAX_NAME).trimEnd('.', ' ').ifEmpty { return null } + "." + ext
    }

    private fun cleanName(raw: String) = raw.replace(forbidden, " ").replace(Regex("\\s+"), " ").trim()

    /** Corta sin dejar medio emoji al final. */
    private fun cutAt(text: String, max: Int): String {
        val cut = text.take(max)
        return if (cut.isNotEmpty() && cut.last().isHighSurrogate()) cut.dropLast(1) else cut
    }
}

/**
 * El texto que se está escribiendo. Solo hay uno, y sigue en el móvil hasta que se guarda como archivo
 * o se descarta. [version] cambia con cada escritura, para saber si otra pantalla lo ha tocado.
 */
class Draft(dir: File) {
    private val store = SafeFile(File(dir, "borrador.txt"))

    fun read(): String = synchronized(lock) { store.read { it }.value.orEmpty() }

    fun exists(): Boolean = synchronized(lock) { store.peek { it }?.isNotBlank() == true }

    /** Devuelve la versión escrita. */
    @Throws(IOException::class)
    fun write(text: String): Int = synchronized(lock) {
        if (text.isBlank()) store.delete() else store.write(text)
        ++version
    }

    companion object {
        private val lock = Any()

        @Volatile
        var version = 0
            private set
    }
}
