package com.visor.archivos.core

import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Test

class OfficeTextsTest {
    private val en = OfficeTexts({ "Slide $it" }, { "Sheet $it" }, "(No text)", "TRUE", "FALSE", '.')

    private fun zip(vararg entries: Pair<String, String>) = ByteArrayOutputStream().also { out ->
        ZipOutputStream(out).use { z -> entries.forEach { (n, v) -> z.putNextEntry(ZipEntry(n)); z.write(v.toByteArray()); z.closeEntry() } }
    }.toByteArray().inputStream()

    @Test fun `lo que anade la app sale en su idioma`() {
        val sheet = "<worksheet><sheetData><row><c><v>1234.5</v></c><c t=\"b\"><v>0</v></c><c t=\"b\"><v>1</v></c></row></sheetData></worksheet>"
        fun header(texts: OfficeTexts) =
            (Office.parse(zip("xl/workbook.xml" to "<workbook/>", "xl/worksheets/sheet1.xml" to sheet), texts) as OfficeDoc.Spreadsheet).sheets.single()
        assertEquals(listOf("1234.5", "FALSE", "TRUE"), header(en).table.header)
        assertEquals("Sheet 1", header(en).name)
        assertEquals(listOf("1234,5", "FALSO", "VERDADERO"), header(es).table.header)
        assertEquals("Hoja 1", header(es).name)

        val slides = Office.parse(zip("ppt/presentation.xml" to "<presentation/>", "ppt/slides/slide1.xml" to "<sld/>"), en) as OfficeDoc.Document
        assertEquals("Slide 1\n\n(No text)", slides.plainText)
    }

    companion object {
        val es = OfficeTexts({ "Diapositiva $it" }, { "Hoja $it" }, "(Sin texto)", "VERDADERO", "FALSO", ',')
    }
}
