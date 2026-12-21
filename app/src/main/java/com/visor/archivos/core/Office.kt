package com.visor.archivos.core

import android.content.Context
import androidx.annotation.StringRes
import com.visor.archivos.R
import com.visor.archivos.ui.Lang

import java.io.ByteArrayInputStream
import java.io.InputStream
import java.io.StringReader
import java.text.DecimalFormatSymbols
import java.time.LocalDate
import java.util.Locale
import java.util.zip.ZipException
import java.util.zip.ZipInputStream
import javax.xml.parsers.SAXParserFactory
import kotlin.math.floor
import kotlin.math.roundToInt
import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.helpers.DefaultHandler

enum class OfficeFormat(@StringRes val label: Int) {
    DOCX(R.string.format_docx),
    XLSX(R.string.format_xlsx),
    PPTX(R.string.format_pptx),
    ODT(R.string.format_odt),
    ODS(R.string.format_ods),
    ODP(R.string.format_odp),
}

data class OfficeSheet(val name: String, val table: Table)

sealed class OfficeDoc {
    abstract val format: OfficeFormat
    abstract val truncated: Boolean

    /** Documento o presentación extraído a Markdown ligero y texto plano. */
    data class Document(
        override val format: OfficeFormat,
        val markdown: String,
        val plainText: String,
        override val truncated: Boolean = false,
    ) : OfficeDoc()

    /** Hoja de cálculo con una o más pestañas. */
    data class Spreadsheet(
        override val format: OfficeFormat,
        val sheets: List<OfficeSheet>,
        override val truncated: Boolean = false,
    ) : OfficeDoc()
}

/** Lo que la app añade o traduce al mostrar un documento, en su idioma. [decimal]: separador de los números. */
class OfficeTexts(
    val slide: (Int) -> String,
    val sheet: (Int) -> String,
    val noText: String,
    val yes: String,
    val no: String,
    val decimal: Char,
) {
    companion object {
        fun from(context: Context): OfficeTexts {
            val c = Lang.strings(context)
            return OfficeTexts(
                slide = { c.getString(R.string.slide_n, it) },
                sheet = { c.getString(R.string.sheet_n, it) },
                noText = c.getString(R.string.slide_no_text),
                yes = c.getString(R.string.cell_true),
                no = c.getString(R.string.cell_false),
                decimal = DecimalFormatSymbols.getInstance(c.resources.configuration.locales[0]).decimalSeparator,
            )
        }
    }
}

/** [textRes]: el texto que se enseña, en el idioma de la app. */
class OfficeException(@StringRes val textRes: Int, val protectedByPassword: Boolean = false) : Exception("office: $textRes")

/**
 * Lector ligero de documentos ofimáticos modernos (OOXML y OpenDocument) basado solo en ZIP + SAX.
 * Extrae contenido estructurado (texto, títulos, listas, tablas y hojas de cálculo) sin dependencias externas.
 */
object Office {
    private const val MAX_ZIP_ENTRIES = 5_000
    private const val MAX_ENTRY_BYTES = 24 shl 20
    private const val MAX_TOTAL_XML_BYTES = 48 shl 20
    private const val MAX_OUTPUT_CHARS = 1_500_000
    private const val MAX_ROWS = 20_000
    private const val MAX_COLS = 256
    private const val PEEK_ENTRIES = 128

    private const val MIME_ODT = "application/vnd.oasis.opendocument.text"
    private const val MIME_ODS = "application/vnd.oasis.opendocument.spreadsheet"
    private const val MIME_ODP = "application/vnd.oasis.opendocument.presentation"

    /**
     * Comprueba rápidamente si un ZIP contiene un documento ofimático leyendo solo cabeceras de entrada
     * (y la entrada `mimetype` si existe). Sirve cuando el archivo llega sin extensión ni MIME fiable.
     */
    fun isOfficeZip(input: InputStream): Boolean = runCatching {
        val zip = ZipInputStream(input)
        var count = 0
        while (count++ < PEEK_ENTRIES) {
            val entry = zip.nextEntry ?: break
            val path = normalizePath(entry.name)
            when (path) {
                "word/document.xml", "xl/workbook.xml", "ppt/presentation.xml" -> return true
                "mimetype" -> {
                    val text = Streams.readLimited(zip, 256)?.toString(Charsets.UTF_8)?.trim()
                    if (text == MIME_ODT || text == MIME_ODS || text == MIME_ODP) return true
                }
            }
        }
        false
    }.getOrDefault(false)

    /** Extrae el contenido de un documento OOXML o OpenDocument desde su flujo ZIP. */
    fun parse(input: InputStream, texts: OfficeTexts, name: String? = null, mime: String? = null): OfficeDoc {
        val entries = HashMap<String, ByteArray>()
        var totalBytes = 0
        var count = 0
        var truncated = false
        try {
            val zip = ZipInputStream(input)
            while (true) {
                val entry = zip.nextEntry ?: break
                if (++count > MAX_ZIP_ENTRIES) {
                    truncated = true
                    break
                }
                if (entry.isDirectory) continue
                val path = normalizePath(entry.name)
                if (!shouldRead(path)) continue
                val remaining = MAX_TOTAL_XML_BYTES - totalBytes
                if (remaining <= 0) {
                    truncated = true
                    continue
                }
                val bytes = Streams.readLimited(zip, minOf(MAX_ENTRY_BYTES, remaining))
                if (bytes == null) {
                    truncated = true
                    continue
                }
                totalBytes += bytes.size
                entries[path] = bytes
            }
        } catch (e: ZipException) {
            throw OfficeException(R.string.office_invalid)
        }

        val manifest = entries["meta-inf/manifest.xml"]?.toString(Charsets.UTF_8)
        if (manifest != null && manifest.contains("encryption-data", ignoreCase = true)) {
            throw OfficeException(R.string.office_password, protectedByPassword = true)
        }

        return when {
            "word/document.xml" in entries -> parseDocx(entries, truncated)
            "xl/workbook.xml" in entries -> parseXlsx(entries, texts, truncated)
            "ppt/presentation.xml" in entries -> parsePptx(entries, texts, truncated)
            "content.xml" in entries -> parseOdf(entries, texts, name, mime, truncated)
            else -> throw OfficeException(R.string.office_unsupported)
        }
    }

    /** Convierte una tabla a texto separado por tabuladores para copiarla al portapapeles. */
    fun tableToTsv(table: Table): String = buildString {
        if (table.header.isNotEmpty()) {
            append(table.header.joinToString("\t") { it.replace('\t', ' ').replace('\n', ' ') })
        }
        for (row in table.rows) {
            if (isNotEmpty()) append('\n')
            append(row.joinToString("\t") { it.replace('\t', ' ').replace('\n', ' ') })
        }
    }

    private fun shouldRead(path: String): Boolean = when {
        path == "mimetype" || path == "content.xml" || path == "meta-inf/manifest.xml" -> true
        path == "word/document.xml" || path == "word/styles.xml" -> true
        path == "xl/workbook.xml" || path == "xl/_rels/workbook.xml.rels" || path == "xl/sharedstrings.xml" || path == "xl/styles.xml" -> true
        path.startsWith("xl/") && path.endsWith(".xml") &&
            !path.startsWith("xl/theme/") && !path.startsWith("xl/drawings/") &&
            !path.startsWith("xl/charts/") && path != "xl/calcchain.xml" && "/_rels/" !in path -> true
        path == "ppt/presentation.xml" || path == "ppt/_rels/presentation.xml.rels" -> true
        path.startsWith("ppt/slides/") && path.endsWith(".xml") && "/_rels/" !in path -> true
        else -> false
    }

    private fun normalizePath(raw: String): String =
        raw.replace('\\', '/').trimStart('/').lowercase(Locale.ROOT)

    private fun resolvePath(baseFile: String, target: String): String {
        val clean = target.replace('\\', '/')
        val joined = if (clean.startsWith("/")) {
            clean.trimStart('/')
        } else {
            val dir = baseFile.substringBeforeLast('/', "")
            if (dir.isEmpty()) clean else "$dir/$clean"
        }
        val parts = ArrayDeque<String>()
        for (part in joined.split('/')) {
            when (part) {
                "", "." -> Unit
                ".." -> parts.removeLastOrNull()
                else -> parts.addLast(part)
            }
        }
        return parts.joinToString("/").lowercase(Locale.ROOT)
    }

    // -------------------------------------------------------------------------
    // DOCX
    // -------------------------------------------------------------------------

    private fun parseDocx(entries: Map<String, ByteArray>, zipTruncated: Boolean): OfficeDoc.Document {
        val styles = entries["word/styles.xml"]?.let(::parseDocxStyles) ?: DocxStyles(emptyMap(), emptyMap(), emptyMap())
        val out = DocBuilder(zipTruncated)
        val docBytes = entries["word/document.xml"]!!

        data class Run(val text: String, val bold: Boolean, val italic: Boolean)

        parseXml(docBytes, object : DefaultHandler() {
            var inBody = false
            var skipDepth = 0
            var tableDepth = 0
            var inRow = false
            var inCell = false
            val currentTable = ArrayList<List<String>>()
            var currentRow = ArrayList<String>()
            val currentCell = StringBuilder()

            var inParagraph = false
            var inPPr = false
            var inNumPr = false
            var headingLevel = 0
            var isListItem = false
            var listLevel = 0

            var inRun = false
            var inRPr = false
            var inText = false
            var runBold = false
            var runItalic = false
            val runText = StringBuilder()
            val runs = ArrayList<Run>()

            fun flushRun() {
                if (runText.isNotEmpty()) {
                    runs.add(Run(runText.toString(), runBold, runItalic))
                    runText.setLength(0)
                }
            }

            override fun startElement(uri: String?, localName: String?, qName: String?, attributes: Attributes) {
                val tag = tagName(localName, qName)
                if (tag == "body") { inBody = true; return }
                if (!inBody) return
                if (skipDepth > 0) { skipDepth++; return }
                if (tag == "del" || tag == "instrtext" || tag == "fallback") { skipDepth = 1; return }

                when (tag) {
                    "tbl" -> {
                        if (tableDepth == 0) currentTable.clear()
                        tableDepth++
                    }
                    "tr" -> if (tableDepth == 1) {
                        inRow = true
                        currentRow = ArrayList()
                    }
                    "tc" -> if (tableDepth == 1 && inRow) {
                        inCell = true
                        currentCell.setLength(0)
                    }
                    "p" -> {
                        inParagraph = true
                        headingLevel = 0
                        isListItem = false
                        listLevel = 0
                        runs.clear()
                    }
                    "ppr" -> if (inParagraph) inPPr = true
                    "pstyle" -> if (inPPr) {
                        val styleId = attributes.attr("val")
                        if (styleId != null) {
                            headingLevel = styles.heading(styleId).takeIf { it > 0 } ?: headingLevelFromName(styleId)
                            // Lista por estilo: la numeración va en el estilo, no en el párrafo
                            styles.listLevel(styleId)?.let { lvl ->
                                if (!isListItem) {
                                    isListItem = true
                                    listLevel = lvl
                                }
                            }
                        }
                    }
                    "outlinelvl" -> if (inPPr && headingLevel == 0) {
                        val lvl = attributes.attr("val")?.toIntOrNull()
                        if (lvl != null && lvl in 0..5) headingLevel = lvl + 1
                    }
                    "numpr" -> if (inPPr) {
                        inNumPr = true
                        isListItem = true
                    }
                    "ilvl" -> if (inNumPr) {
                        listLevel = attributes.attr("val")?.toIntOrNull()?.coerceIn(0, 5) ?: 0
                    }
                    // numId="0" en el párrafo anula la numeración que traiga su estilo
                    "numid" -> if (inNumPr && attributes.attr("val") == "0") isListItem = false
                    "r" -> if (inParagraph) {
                        inRun = true
                        runBold = false
                        runItalic = false
                        runText.setLength(0)
                    }
                    "rpr" -> if (inRun) inRPr = true
                    "b" -> if (inRPr) runBold = isToggleOn(attributes.attr("val"))
                    "i" -> if (inRPr) runItalic = isToggleOn(attributes.attr("val"))
                    "t" -> if (inRun) inText = true
                    "tab" -> if (inRun) runText.append(if (inCell) " " else "\t")
                    "br", "cr" -> if (inRun) runText.append('\n')
                }
            }

            override fun characters(ch: CharArray, start: Int, length: Int) {
                if (inBody && skipDepth == 0 && inText) runText.append(ch, start, length)
            }

            override fun endElement(uri: String?, localName: String?, qName: String?) {
                val tag = tagName(localName, qName)
                if (tag == "body") { inBody = false; return }
                if (!inBody) return
                if (skipDepth > 0) { skipDepth--; return }

                when (tag) {
                    "t" -> inText = false
                    "rpr" -> inRPr = false
                    "r" -> {
                        flushRun()
                        inRun = false
                    }
                    "numpr" -> inNumPr = false
                    "ppr" -> inPPr = false
                    "p" -> {
                        inParagraph = false
                        val plain = runs.joinToString("") { it.text }.trim()
                        if (inCell) {
                            if (plain.isNotEmpty()) {
                                if (currentCell.isNotEmpty()) currentCell.append(' ')
                                currentCell.append(plain)
                            }
                        } else if (plain.isNotEmpty()) {
                            when {
                                headingLevel in 1..6 -> out.heading(headingLevel, plain)
                                isListItem -> {
                                    val md = formatRunsMarkdown(runs.map { Triple(it.text, it.bold, it.italic) })
                                    val indent = "  ".repeat(listLevel)
                                    out.paragraph("$indent- $md", "$indent- $plain", isListItem = true)
                                }
                                else -> {
                                    val md = formatRunsMarkdown(runs.map { Triple(it.text, it.bold, it.italic) })
                                    out.paragraph(md, plain)
                                }
                            }
                        }
                        runs.clear()
                    }
                    "tc" -> if (tableDepth == 1 && inCell) {
                        currentRow.add(currentCell.toString().trim())
                        inCell = false
                    }
                    "tr" -> if (tableDepth == 1 && inRow) {
                        if (currentRow.any { it.isNotEmpty() }) currentTable.add(currentRow)
                        inRow = false
                    }
                    "tbl" -> {
                        tableDepth = (tableDepth - 1).coerceAtLeast(0)
                        if (tableDepth == 0 && currentTable.isNotEmpty()) {
                            out.table(currentTable)
                            currentTable.clear()
                        }
                    }
                }
            }
        })
        return out.build(OfficeFormat.DOCX)
    }

    /**
     * Estilo de párrafo de Word: nivel de título (0 si no lo es) y nivel de lista si el propio
     * estilo lleva numeración (como «List Bullet» o «Lista con viñetas 2»).
     */
    internal class DocxStyles(
        private val headings: Map<String, Int>,
        private val lists: Map<String, Int>,
        private val basedOn: Map<String, String>,
    ) {
        fun heading(id: String): Int = resolve(id) { headings[it] } ?: 0
        // NO_LIST (numId="0") corta la herencia: el estilo quita la lista que traiga su padre
        fun listLevel(id: String): Int? = resolve(id) { lists[it] }?.takeIf { it != NO_LIST }

        // Sigue la cadena basedOn (con tope, por si hay ciclos) hasta encontrar el dato.
        private fun <T> resolve(id: String, get: (String) -> T?): T? {
            var current: String? = id.lowercase(Locale.ROOT)
            repeat(10) {
                val c = current ?: return null
                get(c)?.let { return it }
                current = basedOn[c]
            }
            return null
        }

        companion object {
            const val NO_LIST = -1
        }
    }

    private fun parseDocxStyles(bytes: ByteArray): DocxStyles {
        val headings = HashMap<String, Int>()
        val lists = HashMap<String, Int>()
        val basedOn = HashMap<String, String>()
        runCatching {
            parseXml(bytes, object : DefaultHandler() {
                var styleId: String? = null
                var level = 0
                var inNumPr = false
                var hasNum = false
                var noNum = false
                var listLevel = 0

                override fun startElement(uri: String?, localName: String?, qName: String?, attributes: Attributes) {
                    when (tagName(localName, qName)) {
                        "style" -> {
                            styleId = attributes.attr("styleid")?.lowercase(Locale.ROOT)
                            level = 0
                            hasNum = false
                            noNum = false
                            listLevel = 0
                        }
                        "name" -> if (styleId != null && level == 0) {
                            level = headingLevelFromName(attributes.attr("val").orEmpty())
                        }
                        "basedon" -> {
                            val id = styleId
                            val parent = attributes.attr("val")?.lowercase(Locale.ROOT)
                            if (id != null && parent != null) basedOn[id] = parent
                        }
                        "outlinelvl" -> if (styleId != null && level == 0) {
                            val lvl = attributes.attr("val")?.toIntOrNull()
                            if (lvl != null && lvl in 0..5) level = lvl + 1
                        }
                        "numpr" -> if (styleId != null) inNumPr = true
                        // numId="0" quita la numeración heredada
                        "numid" -> if (inNumPr) {
                            hasNum = attributes.attr("val") != "0"
                            noNum = !hasNum
                        }
                        "ilvl" -> if (inNumPr) listLevel = attributes.attr("val")?.toIntOrNull()?.coerceIn(0, 5) ?: 0
                    }
                }

                override fun endElement(uri: String?, localName: String?, qName: String?) {
                    when (tagName(localName, qName)) {
                        "numpr" -> inNumPr = false
                        "style" -> {
                            val id = styleId
                            if (id != null && level in 1..6) headings[id] = level
                            if (id != null && hasNum) lists[id] = listLevel
                            if (id != null && noNum) lists[id] = DocxStyles.NO_LIST
                            styleId = null
                        }
                    }
                }
            })
        }
        return DocxStyles(headings, lists, basedOn)
    }

    private fun headingLevelFromName(raw: String): Int {
        val s = raw.lowercase(Locale.ROOT).trim()
        if (s == "title" || s == "título" || s == "titulo") return 1
        if (s == "subtitle" || s == "subtítulo" || s == "subtitulo") return 2
        val m = Regex("^(?:heading|t[ií]?tulo)\\s*([1-6])$").find(s)
        return m?.groupValues?.get(1)?.toIntOrNull() ?: 0
    }

    private fun isToggleOn(value: String?): Boolean =
        value == null || (!value.equals("0", ignoreCase = true) && !value.equals("false", ignoreCase = true))

    // -------------------------------------------------------------------------
    // PPTX
    // -------------------------------------------------------------------------

    private fun parsePptx(entries: Map<String, ByteArray>, texts: OfficeTexts, zipTruncated: Boolean): OfficeDoc.Document {
        val rels = entries["ppt/_rels/presentation.xml.rels"]?.let { parseRels(it, "ppt/presentation.xml") }.orEmpty()
        val slidePaths = ArrayList<String>()
        entries["ppt/presentation.xml"]?.let { presBytes ->
            parseXml(presBytes, object : DefaultHandler() {
                override fun startElement(uri: String?, localName: String?, qName: String?, attributes: Attributes) {
                    if (tagName(localName, qName) == "sldid") {
                        val rId = attributes.relId()
                        val target = rId?.let(rels::get)
                        if (target != null && target in entries) slidePaths.add(target)
                    }
                }
            })
        }
        if (slidePaths.isEmpty()) {
            slidePaths.addAll(
                entries.keys
                    .filter { it.startsWith("ppt/slides/slide") && it.endsWith(".xml") }
                    .sortedBy { Regex("(\\d+)\\.xml$").find(it)?.groupValues?.get(1)?.toIntOrNull() ?: Int.MAX_VALUE },
            )
        }

        val out = DocBuilder(zipTruncated)
        slidePaths.forEachIndexed { index, path ->
            val bytes = entries[path] ?: return@forEachIndexed
            if (index > 0) out.rule()
            out.heading(2, texts.slide(index + 1))
            val before = out.length
            parsePptxSlide(bytes, out)
            if (out.length == before) out.paragraph("*${texts.noText}*", texts.noText)
        }
        return out.build(OfficeFormat.PPTX)
    }

    private fun parsePptxSlide(bytes: ByteArray, out: DocBuilder) {
        parseXml(bytes, object : DefaultHandler() {
            var inShape = false
            var isTitleShape = false
            // Marcador de contenido de la plantilla (cuerpo): sus párrafos llevan viñeta por defecto
            var isBodyShape = false
            var inTable = false
            var inRow = false
            var inCell = false
            val table = ArrayList<List<String>>()
            var row = ArrayList<String>()
            val cell = StringBuilder()

            var inParagraph = false
            var level = 0
            var bullet: Boolean? = null   // null: lo decide el tipo de cuadro
            var inPPr = false
            var inText = false
            val paragraph = StringBuilder()

            override fun startElement(uri: String?, localName: String?, qName: String?, attributes: Attributes) {
                when (tagName(localName, qName)) {
                    "sp" -> { inShape = true; isTitleShape = false; isBodyShape = false }
                    "ph" -> if (inShape) {
                        val type = attributes.attr("type")?.lowercase(Locale.ROOT)
                        if (type == "title" || type == "ctrtitle") isTitleShape = true
                        if (type == null || type == "body" || type == "obj") isBodyShape = true
                    }
                    "tbl" -> { inTable = true; table.clear() }
                    "tr" -> if (inTable) { inRow = true; row = ArrayList() }
                    "tc" -> if (inRow) { inCell = true; cell.setLength(0) }
                    "p" -> {
                        inParagraph = true
                        level = 0
                        bullet = null
                        paragraph.setLength(0)
                    }
                    "ppr" -> if (inParagraph) {
                        inPPr = true
                        val lvl = attributes.attr("lvl")?.toIntOrNull()
                        if (lvl != null) level = lvl.coerceIn(0, 5)
                    }
                    "bunone" -> if (inPPr) bullet = false
                    "buchar", "buautonum", "bublip" -> if (inPPr) bullet = true
                    "t" -> if (inParagraph) inText = true
                    "br" -> if (inParagraph) paragraph.append('\n')
                }
            }

            override fun characters(ch: CharArray, start: Int, length: Int) {
                if (inText) paragraph.append(ch, start, length)
            }

            override fun endElement(uri: String?, localName: String?, qName: String?) {
                when (tagName(localName, qName)) {
                    "t" -> inText = false
                    "ppr" -> inPPr = false
                    "p" -> {
                        inParagraph = false
                        val text = paragraph.toString().trim()
                        if (text.isNotEmpty()) {
                            when {
                                inCell -> {
                                    if (cell.isNotEmpty()) cell.append(' ')
                                    cell.append(text)
                                }
                                isTitleShape -> out.heading(3, text)
                                bullet ?: (isBodyShape && !inTable) -> {
                                    val indent = "  ".repeat(level)
                                    out.paragraph("$indent- $text", "$indent- $text", isListItem = true)
                                }
                                else -> out.paragraph(text, text)
                            }
                        }
                    }
                    "tc" -> if (inCell) { row.add(cell.toString().trim()); inCell = false }
                    "tr" -> if (inRow) {
                        if (row.any { it.isNotEmpty() }) table.add(row)
                        inRow = false
                    }
                    "tbl" -> {
                        if (table.isNotEmpty()) out.table(table)
                        table.clear()
                        inTable = false
                    }
                    "sp" -> { inShape = false; isTitleShape = false; isBodyShape = false }
                }
            }
        })
    }

    // -------------------------------------------------------------------------
    // XLSX
    // -------------------------------------------------------------------------

    private fun parseXlsx(entries: Map<String, ByteArray>, texts: OfficeTexts, zipTruncated: Boolean): OfficeDoc.Spreadsheet {
        val sharedStrings = entries["xl/sharedstrings.xml"]?.let(::parseSharedStrings).orEmpty()
        val dateStyles = entries["xl/styles.xml"]?.let(::parseXlsxDateStyles) ?: BooleanArray(0)
        val rels = entries["xl/_rels/workbook.xml.rels"]?.let { parseRels(it, "xl/workbook.xml") }.orEmpty()

        val sheetDefs = ArrayList<Pair<String, String>>()
        var date1904 = false
        entries["xl/workbook.xml"]?.let { wbBytes ->
            parseXml(wbBytes, object : DefaultHandler() {
                override fun startElement(uri: String?, localName: String?, qName: String?, attributes: Attributes) {
                    when (tagName(localName, qName)) {
                        "workbookpr" -> if (attributes.attr("date1904") == "1" || attributes.attr("date1904").equals("true", true)) {
                            date1904 = true
                        }
                        "sheet" -> {
                            val name = attributes.attr("name").orEmpty().ifBlank { texts.sheet(sheetDefs.size + 1) }
                            val rId = attributes.relId()
                            val target = rId?.let(rels::get)
                            if (target != null && target in entries) sheetDefs.add(name to target)
                        }
                    }
                }
            })
        }
        if (sheetDefs.isEmpty()) {
            entries.keys
                .filter { it.startsWith("xl/worksheets/sheet") && it.endsWith(".xml") }
                .sortedBy { Regex("(\\d+)\\.xml$").find(it)?.groupValues?.get(1)?.toIntOrNull() ?: Int.MAX_VALUE }
                .forEachIndexed { idx, path -> sheetDefs.add(texts.sheet(idx + 1) to path) }
        }

        var truncated = zipTruncated
        val sheets = ArrayList<OfficeSheet>()
        for ((sheetName, path) in sheetDefs) {
            val bytes = entries[path] ?: continue
            val (table, sheetTruncated) = parseXlsxSheet(bytes, texts, sharedStrings, dateStyles, date1904)
            if (sheetTruncated) truncated = true
            sheets.add(OfficeSheet(sheetName, table))
        }
        return OfficeDoc.Spreadsheet(OfficeFormat.XLSX, sheets, truncated)
    }

    private fun parseSharedStrings(bytes: ByteArray): List<String> {
        val list = ArrayList<String>()
        parseXml(bytes, object : DefaultHandler() {
            var inSi = false
            var inT = false
            var skipDepth = 0
            val buf = StringBuilder()

            override fun startElement(uri: String?, localName: String?, qName: String?, attributes: Attributes) {
                val tag = tagName(localName, qName)
                if (skipDepth > 0) { skipDepth++; return }
                when (tag) {
                    "rph" -> skipDepth = 1
                    "si" -> { inSi = true; buf.setLength(0) }
                    "t" -> if (inSi) inT = true
                }
            }

            override fun characters(ch: CharArray, start: Int, length: Int) {
                if (inT && skipDepth == 0) buf.append(ch, start, length)
            }

            override fun endElement(uri: String?, localName: String?, qName: String?) {
                val tag = tagName(localName, qName)
                if (skipDepth > 0) { skipDepth--; return }
                when (tag) {
                    "t" -> inT = false
                    "si" -> { list.add(buf.toString()); inSi = false }
                }
            }
        })
        return list
    }

    private fun parseXlsxDateStyles(bytes: ByteArray): BooleanArray {
        val customFormats = HashMap<Int, String>()
        val cellXfs = ArrayList<Boolean>()
        runCatching {
            parseXml(bytes, object : DefaultHandler() {
                var inCellXfs = false

                override fun startElement(uri: String?, localName: String?, qName: String?, attributes: Attributes) {
                    when (tagName(localName, qName)) {
                        "numfmt" -> {
                            val id = attributes.attr("numfmtid")?.toIntOrNull()
                            val code = attributes.attr("formatcode")
                            if (id != null && code != null) customFormats[id] = code
                        }
                        "cellxfs" -> inCellXfs = true
                        "xf" -> if (inCellXfs) {
                            val fmtId = attributes.attr("numfmtid")?.toIntOrNull() ?: 0
                            cellXfs.add(isExcelDateFormat(fmtId, customFormats[fmtId]))
                        }
                    }
                }

                override fun endElement(uri: String?, localName: String?, qName: String?) {
                    if (tagName(localName, qName) == "cellxfs") inCellXfs = false
                }
            })
        }
        return BooleanArray(cellXfs.size) { cellXfs[it] }
    }

    private fun isExcelDateFormat(numFmtId: Int, code: String?): Boolean {
        if (numFmtId in 14..22 || numFmtId in 45..47) return true
        if (code == null) return false
        // Quita textos entre comillas y corchetes ([Red], [$-es-ES]) antes de buscar marcas de fecha/hora
        val stripped = code
            .replace(Regex("\"[^\"]*\""), "")
            .replace(Regex("\\[[^\\]]*]"), "")
            .replace(Regex("\\\\."), "")
            .lowercase(Locale.ROOT)
        return stripped.any { it == 'y' || it == 'd' || it == 'h' }
    }

    internal fun formatExcelDate(serial: Double, date1904: Boolean): String {
        val wholeDays = floor(serial).toLong()
        val base = if (date1904) {
            LocalDate.of(1904, 1, 1).plusDays(wholeDays)
        } else {
            // Excel hereda el error de Lotus 1-2-3 (1900 bisiesto): a partir del día 60 sobra 1 día
            val adjusted = if (wholeDays >= 60) wholeDays - 1 else wholeDays
            LocalDate.of(1899, 12, 31).plusDays(adjusted)
        }
        val fraction = serial - wholeDays
        if (fraction > 1e-6) {
            val totalMinutes = (fraction * 24 * 60).roundToInt().coerceIn(0, 24 * 60 - 1)
            val hh = totalMinutes / 60
            val mm = totalMinutes % 60
            return String.format(Locale.ROOT, "%s %02d:%02d", base.toString(), hh, mm)
        }
        return base.toString()
    }

    private fun parseXlsxSheet(
        bytes: ByteArray,
        texts: OfficeTexts,
        sharedStrings: List<String>,
        dateStyles: BooleanArray,
        date1904: Boolean,
    ): Pair<Table, Boolean> {
        val rows = ArrayList<List<String>>()
        var truncated = false

        parseXml(bytes, object : DefaultHandler() {
            var inSheetData = false
            var inRow = false
            var inCell = false
            var inValue = false
            var inInlineText = false
            var cellType = ""
            var cellStyle = -1
            var cellCol = 0
            var nextCol = 0
            val valueBuf = StringBuilder()
            var currentRow = ArrayList<String>()

            override fun startElement(uri: String?, localName: String?, qName: String?, attributes: Attributes) {
                val tag = tagName(localName, qName)
                if (tag == "sheetdata") { inSheetData = true; return }
                if (!inSheetData) return
                when (tag) {
                    "row" -> {
                        if (rows.size >= MAX_ROWS) {
                            truncated = true
                            inRow = false
                        } else {
                            inRow = true
                            currentRow = ArrayList()
                            nextCol = 0
                        }
                    }
                    "c" -> if (inRow) {
                        inCell = true
                        cellType = attributes.attr("t").orEmpty()
                        cellStyle = attributes.attr("s")?.toIntOrNull() ?: -1
                        cellCol = attributes.attr("r")?.let(::parseCellColumn) ?: nextCol
                        nextCol = cellCol + 1
                        valueBuf.setLength(0)
                    }
                    "v" -> if (inCell) inValue = true
                    "t" -> if (inCell && cellType == "inlineStr") inInlineText = true
                }
            }

            override fun characters(ch: CharArray, start: Int, length: Int) {
                if (inValue || inInlineText) valueBuf.append(ch, start, length)
            }

            override fun endElement(uri: String?, localName: String?, qName: String?) {
                val tag = tagName(localName, qName)
                if (tag == "sheetdata") { inSheetData = false; return }
                if (!inSheetData) return
                when (tag) {
                    "v" -> inValue = false
                    "t" -> inInlineText = false
                    "c" -> if (inCell) {
                        inCell = false
                        if (cellCol < MAX_COLS) {
                            val raw = valueBuf.toString()
                            val text = when (cellType) {
                                "s" -> raw.toIntOrNull()?.let { sharedStrings.getOrNull(it) }.orEmpty()
                                "inlineStr", "str", "e" -> raw
                                "b" -> if (raw == "1") texts.yes else texts.no
                                else -> {
                                    val num = raw.toDoubleOrNull()
                                    if (num != null && cellStyle in dateStyles.indices && dateStyles[cellStyle] && num in 0.0..2_958_465.0) {
                                        formatExcelDate(num, date1904)
                                    } else {
                                        formatGeneralNumber(raw, texts.decimal)
                                    }
                                }
                            }
                            if (text.isNotEmpty()) {
                                while (currentRow.size < cellCol) currentRow.add("")
                                currentRow.add(text)
                            }
                        } else {
                            truncated = true
                        }
                    }
                    "row" -> if (inRow) {
                        inRow = false
                        trimTrailingEmpty(currentRow)
                        if (currentRow.isNotEmpty()) rows.add(currentRow)
                    }
                }
            }
        })

        return rowsToTable(rows) to truncated
    }

    /**
     * Número como lo muestra Excel en formato «General»: como mucho 15 cifras significativas
     * (67.29000000000001 → 67,29) y el separador decimal del idioma. Si no es un número, se deja tal cual.
     */
    internal fun formatGeneralNumber(raw: String, decimal: Char): String {
        val num = raw.trim().toDoubleOrNull() ?: return raw
        if (num.isNaN() || num.isInfinite()) return raw
        if (num == 0.0) return "0"
        val abs = kotlin.math.abs(num)
        if (abs >= 1e15 || abs < 1e-9) return raw
        val plain = java.math.BigDecimal(num)
            .round(java.math.MathContext(15))
            .stripTrailingZeros()
            .toPlainString()
        return plain.replace('.', decimal)
    }

    internal fun parseCellColumn(ref: String): Int? {
        var col = 0
        var seen = false
        for (c in ref) {
            if (c in 'A'..'Z') {
                col = col * 26 + (c - 'A' + 1)
                seen = true
            } else if (c in 'a'..'z') {
                col = col * 26 + (c - 'a' + 1)
                seen = true
            } else {
                break
            }
        }
        return if (seen) col - 1 else null
    }

    private fun parseRels(bytes: ByteArray, baseFile: String): Map<String, String> {
        val map = HashMap<String, String>()
        runCatching {
            parseXml(bytes, object : DefaultHandler() {
                override fun startElement(uri: String?, localName: String?, qName: String?, attributes: Attributes) {
                    if (tagName(localName, qName) == "relationship") {
                        val id = attributes.attr("id")
                        val target = attributes.attr("target")
                        if (id != null && target != null) map[id] = resolvePath(baseFile, target)
                    }
                }
            })
        }
        return map
    }

    // -------------------------------------------------------------------------
    // OpenDocument (ODT / ODS / ODP)
    // -------------------------------------------------------------------------

    private fun parseOdf(entries: Map<String, ByteArray>, texts: OfficeTexts, name: String?, mime: String?, zipTruncated: Boolean): OfficeDoc {
        val contentBytes = entries["content.xml"]!!
        val declaredMime = entries["mimetype"]?.toString(Charsets.UTF_8)?.trim()
        val format = when (declaredMime) {
            MIME_ODT -> OfficeFormat.ODT
            MIME_ODS -> OfficeFormat.ODS
            MIME_ODP -> OfficeFormat.ODP
            else -> detectOdfFormat(contentBytes, name, mime)
        }
        return when (format) {
            OfficeFormat.ODT -> parseOdt(contentBytes, zipTruncated)
            OfficeFormat.ODS -> parseOds(contentBytes, texts, zipTruncated)
            OfficeFormat.ODP -> parseOdp(contentBytes, texts, zipTruncated)
            else -> throw OfficeException(R.string.office_od_unsupported)
        }
    }

    private fun detectOdfFormat(contentBytes: ByteArray, name: String?, mime: String?): OfficeFormat {
        val head = contentBytes.copyOfRange(0, minOf(contentBytes.size, 8192)).toString(Charsets.UTF_8)
        return when {
            "<office:spreadsheet" in head -> OfficeFormat.ODS
            "<office:presentation" in head -> OfficeFormat.ODP
            "<office:text" in head -> OfficeFormat.ODT
            TypeDetector.extensionOf(name) == "ods" || mime?.contains("spreadsheet") == true -> OfficeFormat.ODS
            TypeDetector.extensionOf(name) == "odp" || mime?.contains("presentation") == true -> OfficeFormat.ODP
            else -> OfficeFormat.ODT
        }
    }

    private fun parseOdt(contentBytes: ByteArray, zipTruncated: Boolean): OfficeDoc.Document {
        val out = DocBuilder(zipTruncated)
        parseXml(contentBytes, object : DefaultHandler() {
            var inBody = false
            var skipDepth = 0
            var listDepth = 0
            var tableDepth = 0
            var inRow = false
            var inCell = false
            var cellRepeat = 1
            val currentTable = ArrayList<List<String>>()
            var currentRow = ArrayList<String>()
            var pendingEmptyCols = 0
            val currentCell = StringBuilder()

            var inPara = false
            var headingLevel = 0
            val paraBuf = StringBuilder()

            override fun startElement(uri: String?, localName: String?, qName: String?, attributes: Attributes) {
                val tag = tagName(localName, qName)
                if (tag == "text" && (uri?.contains("opendocument:xmlns:office") == true || qName?.startsWith("office:", ignoreCase = true) == true)) {
                    inBody = true
                    return
                }
                if (!inBody) return
                if (skipDepth > 0) { skipDepth++; return }
                if (tag == "tracked-changes" || tag == "annotation") { skipDepth = 1; return }

                when (tag) {
                    "list" -> listDepth++
                    "table" -> {
                        if (tableDepth == 0) currentTable.clear()
                        tableDepth++
                    }
                    "table-row" -> if (tableDepth == 1) {
                        inRow = true
                        currentRow = ArrayList()
                        pendingEmptyCols = 0
                    }
                    "table-cell", "covered-table-cell" -> if (tableDepth == 1 && inRow) {
                        inCell = true
                        cellRepeat = (attributes.attr("number-columns-repeated")?.toIntOrNull() ?: 1).coerceAtLeast(1)
                        currentCell.setLength(0)
                    }
                    "h" -> {
                        inPara = true
                        headingLevel = (attributes.attr("outline-level")?.toIntOrNull() ?: 1).coerceIn(1, 6)
                        paraBuf.setLength(0)
                    }
                    "p" -> {
                        inPara = true
                        headingLevel = 0
                        paraBuf.setLength(0)
                    }
                    "s" -> if (inPara) {
                        val spaces = (attributes.attr("c")?.toIntOrNull() ?: 1).coerceIn(1, 32)
                        repeat(spaces) { paraBuf.append(' ') }
                    }
                    "tab" -> if (inPara) paraBuf.append(if (inCell) " " else "\t")
                    "line-break" -> if (inPara) paraBuf.append('\n')
                }
            }

            override fun characters(ch: CharArray, start: Int, length: Int) {
                if (inBody && skipDepth == 0 && inPara) paraBuf.append(ch, start, length)
            }

            override fun endElement(uri: String?, localName: String?, qName: String?) {
                val tag = tagName(localName, qName)
                if (tag == "text" && (uri?.contains("opendocument:xmlns:office") == true || qName?.startsWith("office:", ignoreCase = true) == true)) {
                    inBody = false
                    return
                }
                if (!inBody) return
                if (skipDepth > 0) { skipDepth--; return }

                when (tag) {
                    "list" -> listDepth = (listDepth - 1).coerceAtLeast(0)
                    "h", "p" -> if (inPara) {
                        inPara = false
                        val text = paraBuf.toString().trim()
                        if (inCell) {
                            if (text.isNotEmpty()) {
                                if (currentCell.isNotEmpty()) currentCell.append(' ')
                                currentCell.append(text)
                            }
                        } else if (text.isNotEmpty()) {
                            when {
                                headingLevel in 1..6 -> out.heading(headingLevel, text)
                                listDepth > 0 -> {
                                    val indent = "  ".repeat((listDepth - 1).coerceAtMost(5))
                                    out.paragraph("$indent- $text", "$indent- $text", isListItem = true)
                                }
                                else -> out.paragraph(text, text)
                            }
                        }
                    }
                    "table-cell", "covered-table-cell" -> if (tableDepth == 1 && inCell) {
                        inCell = false
                        val text = currentCell.toString().trim()
                        if (text.isEmpty()) {
                            pendingEmptyCols += cellRepeat
                        } else {
                            val pad = minOf(pendingEmptyCols, MAX_COLS - currentRow.size)
                            repeat(pad) { currentRow.add("") }
                            pendingEmptyCols = 0
                            val reps = minOf(cellRepeat, MAX_COLS - currentRow.size)
                            repeat(reps) { currentRow.add(text) }
                        }
                    }
                    "table-row" -> if (tableDepth == 1 && inRow) {
                        inRow = false
                        if (currentRow.any { it.isNotEmpty() }) currentTable.add(currentRow)
                    }
                    "table" -> {
                        tableDepth = (tableDepth - 1).coerceAtLeast(0)
                        if (tableDepth == 0 && currentTable.isNotEmpty()) {
                            out.table(currentTable)
                            currentTable.clear()
                        }
                    }
                }
            }
        })
        return out.build(OfficeFormat.ODT)
    }

    private fun parseOdp(contentBytes: ByteArray, texts: OfficeTexts, zipTruncated: Boolean): OfficeDoc.Document {
        val out = DocBuilder(zipTruncated)
        parseXml(contentBytes, object : DefaultHandler() {
            var inPresentation = false
            var inPage = false
            var slideIndex = 0
            var slideStartLength = 0
            var listDepth = 0
            var inTable = false
            var inRow = false
            var inCell = false
            val table = ArrayList<List<String>>()
            var row = ArrayList<String>()
            val cell = StringBuilder()

            var inPara = false
            var headingLevel = 0
            val paraBuf = StringBuilder()

            override fun startElement(uri: String?, localName: String?, qName: String?, attributes: Attributes) {
                val tag = tagName(localName, qName)
                if (tag == "presentation") { inPresentation = true; return }
                if (!inPresentation) return
                when (tag) {
                    "page" -> {
                        inPage = true
                        slideIndex++
                        if (slideIndex > 1) out.rule()
                        val pageName = attributes.attr("name")?.takeIf {
                            it.isNotBlank() && !it.matches(Regex("page\\d+", RegexOption.IGNORE_CASE))
                        }
                        out.heading(2, if (pageName != null) "${texts.slide(slideIndex)} — $pageName" else texts.slide(slideIndex))
                        slideStartLength = out.length
                    }
                    "list" -> if (inPage) listDepth++
                    "table" -> if (inPage) { inTable = true; table.clear() }
                    "table-row" -> if (inTable) { inRow = true; row = ArrayList() }
                    "table-cell" -> if (inRow) { inCell = true; cell.setLength(0) }
                    "h" -> if (inPage) {
                        inPara = true
                        headingLevel = (attributes.attr("outline-level")?.toIntOrNull() ?: 3).coerceIn(3, 6)
                        paraBuf.setLength(0)
                    }
                    "p" -> if (inPage) {
                        inPara = true
                        headingLevel = 0
                        paraBuf.setLength(0)
                    }
                    "s" -> if (inPara) repeat((attributes.attr("c")?.toIntOrNull() ?: 1).coerceIn(1, 32)) { paraBuf.append(' ') }
                    "tab" -> if (inPara) paraBuf.append(' ')
                    "line-break" -> if (inPara) paraBuf.append('\n')
                }
            }

            override fun characters(ch: CharArray, start: Int, length: Int) {
                if (inPara) paraBuf.append(ch, start, length)
            }

            override fun endElement(uri: String?, localName: String?, qName: String?) {
                val tag = tagName(localName, qName)
                if (tag == "presentation") { inPresentation = false; return }
                if (!inPresentation) return
                when (tag) {
                    "list" -> listDepth = (listDepth - 1).coerceAtLeast(0)
                    "h", "p" -> if (inPara) {
                        inPara = false
                        val text = paraBuf.toString().trim()
                        if (text.isNotEmpty()) {
                            when {
                                inCell -> {
                                    if (cell.isNotEmpty()) cell.append(' ')
                                    cell.append(text)
                                }
                                headingLevel in 1..6 -> out.heading(headingLevel, text)
                                listDepth > 0 -> {
                                    val indent = "  ".repeat((listDepth - 1).coerceAtMost(5))
                                    out.paragraph("$indent- $text", "$indent- $text", isListItem = true)
                                }
                                else -> out.paragraph(text, text)
                            }
                        }
                    }
                    "table-cell" -> if (inCell) { row.add(cell.toString().trim()); inCell = false }
                    "table-row" -> if (inRow) {
                        if (row.any { it.isNotEmpty() }) table.add(row)
                        inRow = false
                    }
                    "table" -> if (inTable) {
                        if (table.isNotEmpty()) out.table(table)
                        table.clear()
                        inTable = false
                    }
                    "page" -> {
                        if (out.length == slideStartLength) out.paragraph("*${texts.noText}*", texts.noText)
                        inPage = false
                    }
                }
            }
        })
        return out.build(OfficeFormat.ODP)
    }

    private fun parseOds(contentBytes: ByteArray, texts: OfficeTexts, zipTruncated: Boolean): OfficeDoc.Spreadsheet {
        val sheets = ArrayList<OfficeSheet>()
        var truncated = zipTruncated

        parseXml(contentBytes, object : DefaultHandler() {
            var inSpreadsheet = false
            var inTable = false
            var sheetName = ""
            val rows = ArrayList<List<String>>()
            var inRow = false
            var rowRepeat = 1
            var currentRow = ArrayList<String>()
            var pendingEmptyCols = 0
            var inCell = false
            var cellRepeat = 1
            var cellFallbackValue: String? = null
            val cellBuf = StringBuilder()
            var inPara = false
            val paraBuf = StringBuilder()

            override fun startElement(uri: String?, localName: String?, qName: String?, attributes: Attributes) {
                val tag = tagName(localName, qName)
                if (tag == "spreadsheet") { inSpreadsheet = true; return }
                if (!inSpreadsheet) return
                when (tag) {
                    "table" -> {
                        inTable = true
                        sheetName = attributes.attr("name").orEmpty().ifBlank { texts.sheet(sheets.size + 1) }
                        rows.clear()
                    }
                    "table-row" -> if (inTable) {
                        inRow = true
                        rowRepeat = (attributes.attr("number-rows-repeated")?.toIntOrNull() ?: 1).coerceAtLeast(1)
                        currentRow = ArrayList()
                        pendingEmptyCols = 0
                    }
                    "table-cell", "covered-table-cell" -> if (inRow) {
                        inCell = true
                        cellRepeat = (attributes.attr("number-columns-repeated")?.toIntOrNull() ?: 1).coerceAtLeast(1)
                        cellFallbackValue = attributes.attr("date-value")
                            ?: attributes.attr("time-value")
                            ?: attributes.attr("value")
                        cellBuf.setLength(0)
                    }
                    "p" -> if (inCell) {
                        inPara = true
                        paraBuf.setLength(0)
                    }
                    "s" -> if (inPara) repeat((attributes.attr("c")?.toIntOrNull() ?: 1).coerceIn(1, 32)) { paraBuf.append(' ') }
                    "tab" -> if (inPara) paraBuf.append('\t')
                    "line-break" -> if (inPara) paraBuf.append('\n')
                }
            }

            override fun characters(ch: CharArray, start: Int, length: Int) {
                if (inPara) paraBuf.append(ch, start, length)
            }

            override fun endElement(uri: String?, localName: String?, qName: String?) {
                val tag = tagName(localName, qName)
                if (tag == "spreadsheet") { inSpreadsheet = false; return }
                if (!inSpreadsheet) return
                when (tag) {
                    "p" -> if (inPara) {
                        inPara = false
                        if (cellBuf.isNotEmpty()) cellBuf.append('\n')
                        cellBuf.append(paraBuf)
                    }
                    "table-cell", "covered-table-cell" -> if (inCell) {
                        inCell = false
                        val text = cellBuf.toString().ifEmpty { cellFallbackValue.orEmpty() }
                        if (text.isEmpty()) {
                            pendingEmptyCols += cellRepeat
                        } else {
                            if (currentRow.size + pendingEmptyCols >= MAX_COLS) {
                                truncated = true
                            } else {
                                repeat(pendingEmptyCols) { currentRow.add("") }
                                pendingEmptyCols = 0
                                val reps = minOf(cellRepeat, MAX_COLS - currentRow.size)
                                if (reps < cellRepeat) truncated = true
                                repeat(reps) { currentRow.add(text) }
                            }
                        }
                    }
                    "table-row" -> if (inRow) {
                        inRow = false
                        trimTrailingEmpty(currentRow)
                        if (currentRow.isNotEmpty()) {
                            val remaining = MAX_ROWS - rows.size
                            if (remaining <= 0) {
                                truncated = true
                            } else {
                                val reps = minOf(rowRepeat, remaining)
                                if (reps < rowRepeat) truncated = true
                                repeat(reps) { rows.add(currentRow) }
                            }
                        }
                    }
                    "table" -> if (inTable) {
                        inTable = false
                        sheets.add(OfficeSheet(sheetName, rowsToTable(rows)))
                        rows.clear()
                    }
                }
            }
        })
        return OfficeDoc.Spreadsheet(OfficeFormat.ODS, sheets, truncated)
    }

    // -------------------------------------------------------------------------
    // Utilidades compartidas
    // -------------------------------------------------------------------------

    private fun trimTrailingEmpty(row: MutableList<String>) {
        while (row.isNotEmpty() && row.last().isEmpty()) row.removeAt(row.lastIndex)
    }

    private fun rowsToTable(rows: List<List<String>>): Table {
        if (rows.isEmpty()) return Table(emptyList(), emptyList())
        return Table(rows.first(), rows.drop(1))
    }

    private fun formatRunsMarkdown(runs: List<Triple<String, Boolean, Boolean>>): String {
        if (runs.isEmpty()) return ""
        val merged = ArrayList<Triple<String, Boolean, Boolean>>()
        for ((text, b, i) in runs) {
            if (text.isEmpty()) continue
            val last = merged.lastOrNull()
            if (last != null && last.second == b && last.third == i) {
                merged[merged.lastIndex] = Triple(last.first + text, b, i)
            } else {
                merged.add(Triple(text, b, i))
            }
        }
        return buildString {
            for ((text, bold, italic) in merged) {
                if (!bold && !italic) {
                    append(text.replace("\n", "  \n"))
                } else {
                    val marker = when {
                        bold && italic -> "***"
                        bold -> "**"
                        else -> "*"
                    }
                    val lines = text.split('\n')
                    lines.forEachIndexed { idx, part ->
                        if (idx > 0) append("  \n")
                        val core = part.trim()
                        if (core.isEmpty()) {
                            append(part)
                        } else {
                            val lead = part.takeWhile { it.isWhitespace() }
                            val trail = part.takeLastWhile { it.isWhitespace() }
                            append(lead).append(marker).append(core).append(marker).append(trail)
                        }
                    }
                }
            }
        }.trim()
    }

    private class DocBuilder(initialTruncated: Boolean) {
        private val md = StringBuilder()
        private val plain = StringBuilder()
        private var lastWasList = false
        var truncated: Boolean = initialTruncated
            private set

        val length: Int get() = plain.length

        private fun checkCap(addLen: Int): Boolean {
            if (plain.length + addLen > MAX_OUTPUT_CHARS) {
                truncated = true
                return false
            }
            return true
        }

        private fun separate(isList: Boolean) {
            if (md.isEmpty()) return
            if (isList && lastWasList) {
                md.append('\n')
                plain.append('\n')
            } else {
                md.append("\n\n")
                plain.append("\n\n")
            }
        }

        fun heading(level: Int, text: String) {
            val clean = text.replace('\n', ' ').trim()
            if (clean.isEmpty() || !checkCap(clean.length)) return
            separate(false)
            md.append("#".repeat(level.coerceIn(1, 6))).append(' ').append(clean)
            plain.append(clean)
            lastWasList = false
        }

        fun paragraph(mdText: String, plainText: String, isListItem: Boolean = false) {
            if (plainText.isBlank() || !checkCap(plainText.length)) return
            separate(isListItem)
            md.append(mdText)
            plain.append(plainText)
            lastWasList = isListItem
        }

        fun rule() {
            if (md.isEmpty() || truncated) return
            separate(false)
            md.append("---")
            plain.append("---")
            lastWasList = false
        }

        fun table(rows: List<List<String>>) {
            if (rows.isEmpty() || truncated) return
            val cols = rows.maxOf { it.size }.coerceAtMost(MAX_COLS)
            if (cols == 0) return
            val est = rows.sumOf { r -> r.sumOf { it.length + 3 } }
            if (!checkCap(est)) return
            separate(false)

            fun escapeCell(s: String) = s.replace("|", "\\|").replace("\r\n", " ").replace('\n', ' ').trim()
            fun mdRow(r: List<String>) = (0 until cols).joinToString(" | ", "| ", " |") { escapeCell(r.getOrNull(it).orEmpty()) }

            md.append(mdRow(rows.first())).append('\n')
            md.append((0 until cols).joinToString(" | ", "| ", " |") { "---" })
            for (r in rows.drop(1)) md.append('\n').append(mdRow(r))

            rows.forEachIndexed { i, r ->
                if (i > 0) plain.append('\n')
                plain.append((0 until cols).joinToString("\t") { r.getOrNull(it).orEmpty().replace('\n', ' ') })
            }
            lastWasList = false
        }

        fun build(format: OfficeFormat) = OfficeDoc.Document(
            format = format,
            markdown = md.toString(),
            plainText = plain.toString(),
            truncated = truncated,
        )
    }

    private fun parseXml(bytes: ByteArray, handler: DefaultHandler) {
        val factory = SAXParserFactory.newInstance().apply {
            isNamespaceAware = true
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
            runCatching { setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false) }
        }
        val parser = factory.newSAXParser()
        parser.parse(ByteArrayInputStream(bytes), object : DefaultHandler() {
            override fun resolveEntity(publicId: String?, systemId: String?): InputSource =
                InputSource(StringReader(""))

            override fun startElement(uri: String?, localName: String?, qName: String?, attributes: Attributes) =
                handler.startElement(uri, localName, qName, attributes)

            override fun endElement(uri: String?, localName: String?, qName: String?) =
                handler.endElement(uri, localName, qName)

            override fun characters(ch: CharArray, start: Int, length: Int) =
                handler.characters(ch, start, length)
        })
    }

    private fun tagName(localName: String?, qName: String?): String =
        (localName?.takeIf { it.isNotEmpty() } ?: qName.orEmpty().substringAfter(':')).lowercase(Locale.ROOT)

    private fun Attributes.attr(name: String): String? {
        for (i in 0 until length) {
            val ln = getLocalName(i).takeIf { it.isNotEmpty() } ?: getQName(i).substringAfter(':')
            if (ln.equals(name, ignoreCase = true)) return getValue(i)
        }
        return null
    }

    /** Atributo `r:id` de relaciones OOXML (evita confundirse con el `id` numérico de `<p:sldId>`). */
    private fun Attributes.relId(): String? {
        for (i in 0 until length) {
            val q = getQName(i)
            val ln = getLocalName(i).takeIf { it.isNotEmpty() } ?: q.substringAfter(':')
            if (ln.equals("id", ignoreCase = true) && (q.startsWith("r:", ignoreCase = true) || getURI(i).contains("relationships"))) {
                return getValue(i)
            }
        }
        return attr("id")
    }
}
