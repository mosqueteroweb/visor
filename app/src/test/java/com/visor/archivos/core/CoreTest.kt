package com.visor.archivos.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Test

class CoreTest {
    private fun bytes(vararg v: Int) = ByteArray(v.size) { v[it].toByte() }

    @Test fun `el contenido manda sobre la extension`() {
        assertEquals(FileKind.PDF, TypeDetector.detect("%PDF-1.7\n".toByteArray(), "informe.txt", "text/plain"))
        assertEquals(FileKind.IMAGE, TypeDetector.detect(bytes(0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A), "foto.bin", null))
        assertEquals(FileKind.IMAGE, TypeDetector.detect(bytes(0xFF, 0xD8, 0xFF, 0xE0), null, "application/octet-stream"))
        assertEquals(FileKind.IMAGE, TypeDetector.detect("RIFF\u0001\u0002\u0003\u0004WEBPVP8 ".toByteArray(Charsets.ISO_8859_1), null, null))
        assertEquals(FileKind.IMAGE, TypeDetector.detect("\u0000\u0000\u0000\u0018ftypheic".toByteArray(Charsets.ISO_8859_1), null, null))
    }

    @Test fun `un video mp4 no pasa por imagen`() {
        assertEquals(FileKind.BINARY, TypeDetector.detect("\u0000\u0000\u0000\u0018ftypisom".toByteArray(Charsets.ISO_8859_1), "v.mp4", "video/mp4"))
    }

    @Test fun `texto markdown y svg`() {
        assertEquals(FileKind.TEXT, TypeDetector.detect("hola\nmundo".toByteArray(), "notas.log", "application/octet-stream"))
        assertEquals(FileKind.MARKDOWN, TypeDetector.detect("# Título".toByteArray(), "LEEME.MD", null))
        assertEquals(FileKind.IMAGE, TypeDetector.detect("<?xml version=\"1.0\"?><svg xmlns=\"x\"/>".toByteArray(), "dibujo", null))
        assertEquals(FileKind.TEXT, TypeDetector.detect(ByteArray(0), "vacio", null))
        assertEquals(FileKind.BINARY, TypeDetector.detect(bytes(0x50, 0x4B, 0x03, 0x04, 0x00, 0x00, 0x08), "a.zip", null))
    }

    @Test fun `codificaciones`() {
        assertEquals(DecodedText("año", "UTF-8"), TextDecoder.decode("año".toByteArray(Charsets.UTF_8)))
        assertEquals(DecodedText("año", "Windows-1252"), TextDecoder.decode(bytes(0x61, 0xF1, 0x6F)))
        assertEquals(DecodedText("hi", "UTF-16 LE"), TextDecoder.decode(bytes(0xFF, 0xFE, 0x68, 0x00, 0x69, 0x00)))
        // Un carácter cortado al final por el límite de lectura no debe hacer caer a Windows-1252
        val cut = "añ".toByteArray(Charsets.UTF_8).copyOf(2)
        assertEquals(DecodedText("a", "UTF-8"), TextDecoder.decode(cut, truncated = true))
    }

    @Test fun `filas y busqueda`() {
        val long = "x".repeat(TextDoc.MAX_ROW_CHARS + 5)
        val doc = TextDoc.build(DecodedText("uno\r\ndos Uno\n$long\nfin", "UTF-8"), Syntax.NONE, false)
        assertEquals(4, doc.lineCount)
        assertEquals(listOf(1, 2, 3, null, 4), doc.rows.map { it.number })
        assertEquals("uno", doc.text.substring(doc.rows[0].start, doc.rows[0].end))
        assertEquals(listOf(0, 1), doc.search("UNO"))
        assertEquals(listOf(4), doc.search("fin"))
        assertTrue(doc.search("nada").isEmpty())
    }

    @Test fun `resaltado`() {
        val json = "{\"a\": \"b\", \"n\": 12, \"t\": true}"
        val tokens = Highlighter.highlight(json, Syntax.JSON).map { json.substring(it.start, it.end) to it.token }
        assertEquals(
            listOf("\"a\"" to Token.KEY, "\"b\"" to Token.STRING, "\"n\"" to Token.KEY, "12" to Token.NUMBER, "\"t\"" to Token.KEY, "true" to Token.KEYWORD),
            tokens,
        )
        val kt = "val x = 1 // nota\nfun f() = \"s\""
        val k = Highlighter.highlight(kt, Syntax.C_LIKE).map { kt.substring(it.start, it.end) to it.token }
        assertEquals(
            listOf("val" to Token.KEYWORD, "1" to Token.NUMBER, "// nota" to Token.COMMENT, "fun" to Token.KEYWORD, "\"s\"" to Token.STRING),
            k,
        )
        val doc = TextDoc.build(DecodedText(kt, "UTF-8"), Syntax.C_LIKE, false)
        assertEquals(2, doc.spansFor(doc.rows[1]).size)
    }
}

class PgnTest {
    private val two = """
        [Event "Torneo"]
        [White "Ana"]
        [Black "Luis"]
        [Result "1-0"]

        1. e4 e5 {apertura abierta} 2. Nf3 1-0

        [Event "?"]
        [White "?"]
        [Black "Eva"]
        [Result "*"]

        1. d4 *
    """.trimIndent()

    @Test fun `parte el archivo en partidas`() {
        val games = Pgn.games(two)
        assertEquals(2, games.size)
        assertEquals("Ana – Luis", games[0].title)
        assertEquals("1-0 · Torneo", games[0].detail)
        assertEquals("? – Eva", games[1].title)
        assertTrue(games[1].text.startsWith("[Event \"?\"]") && games[1].text.endsWith("1. d4 *"))
        assertEquals(listOf<Pair<String?, Int>>(null to 1), Pgn.games("1. e4 e5 2. Nf3").map { it.title to it.number })
    }

    @Test fun `enlace de analisis y sintaxis`() {
        assertEquals("https://www.chess.com/analysis?tab=analysis&pgn=1.%20e4%20e5%20%7Bx%7D", Pgn.analysisUrl("1. e4 e5 {x}"))
        assertEquals(Syntax.PGN, TypeDetector.syntaxFor("Partida.PGN", null))
        assertEquals(Syntax.PGN, TypeDetector.syntaxFor("sin-extension", "application/x-chess-pgn"))
        val line = "[White \"Ana\"]\n1. e4 {bien} 1-0"
        assertEquals(
            listOf("White" to Token.KEY, "\"Ana\"" to Token.STRING, "1." to Token.NUMBER, "{bien}" to Token.COMMENT, "1-0" to Token.KEYWORD),
            Highlighter.highlight(line, Syntax.PGN).map { line.substring(it.start, it.end) to it.token },
        )
    }
}

class DataTest {
    @Test fun `csv con comillas y separador detectado`() {
        val t = Csv.parse("nombre;nota;comentario\r\nAna;9,5;\"dijo \"\"hola\"\"; y se fue\"\r\n\r\nLuis;7;\"dos\nlíneas\"\n")
        assertEquals(listOf("nombre", "nota", "comentario"), t.header)
        assertEquals(listOf(listOf("Ana", "9,5", "dijo \"hola\"; y se fue"), listOf("Luis", "7", "dos\nlíneas")), t.rows)
        assertEquals(3, t.columns)
        assertEquals('\t', Csv.detectDelimiter("a\tb\tc\n1\t2,5\t3"))
        assertEquals(',', Csv.detectDelimiter("sin separadores"))
        assertTrue(Csv.isCsv("datos.CSV", null) && Csv.isCsv("x", "text/tab-separated-values") && !Csv.isCsv("x.txt", "text/plain"))
    }

    @Test fun `json formateado sin alterar el contenido`() {
        val src = "{\"a\":[1,2.50,{}],\"b\":\"x,y:{\\\"\",\"c\":[]}"
        assertEquals(
            "{\n  \"a\": [\n    1,\n    2.50,\n    {}\n  ],\n  \"b\": \"x,y:{\\\"\",\n  \"c\": []\n}",
            JsonFormat.pretty(src),
        )
        assertEquals("{\n  \"a\": 1\n}\n{\n  \"a\": 2\n}", JsonFormat.pretty("{\"a\":1}\n{\"a\":2}\n"))
        assertTrue(JsonFormat.looksMinified("{" + "\"k\":1,".repeat(100) + "}"))
        assertTrue(!JsonFormat.looksMinified("{\n  \"a\": 1\n}"))
        assertEquals("https://lichess.org/analysis/pgn/1.%20e4%20e5", Pgn.lichessUrl("1. e4 e5"))
    }
}

class EpubTest {
    private val container = """<?xml version="1.0"?><container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container"><rootfiles><rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/></rootfiles></container>"""

    private val opf3 = """<?xml version="1.0" encoding="UTF-8"?>
<package xmlns="http://www.idpf.org/2007/opf" version="3.0">
<metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:title>El Quijote &amp; más</dc:title><dc:creator id="a">Miguel de Cervantes</dc:creator><!-- <dc:title>Falso</dc:title> --></metadata>
<manifest>
<item id="nav" href="nav.xhtml" media-type="application/xhtml+xml" properties="nav"/>
<item id="c1" href="Text/cap%201.xhtml" media-type="application/xhtml+xml"/>
<item id="c2" href="Text/cap2.xhtml" media-type="application/xhtml+xml"/>
<item id="img" href="Images/portada.jpg" media-type="image/jpeg" properties="cover-image"/>
</manifest>
<spine><itemref idref="c1"/><itemref idref="c2"/></spine></package>"""

    private val nav = """<html xmlns:epub="http://www.idpf.org/2007/ops"><body>
<nav epub:type="landmarks"><ol><li><a href="Text/cap2.xhtml">Marca</a></li></ol></nav>
<nav epub:type="toc"><h1>Índice</h1><ol>
<li><a href="Text/cap%201.xhtml">Primera <b>parte</b></a><ol><li><a href="Text/cap%201.xhtml#s2">Sección&nbsp;2</a></li></ol></li>
<li><a href="Text/cap2.xhtml">Segunda</a></li></ol></nav></body></html>"""

    private fun write(entries: List<Pair<String, String>>): File {
        val file = File.createTempFile("prueba", ".epub")
        file.deleteOnExit()
        ZipOutputStream(file.outputStream()).use { zip ->
            for ((name, content) in entries) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray())
                zip.closeEntry()
            }
        }
        return file
    }

    private fun epub3(extra: List<Pair<String, String>> = emptyList()) = write(
        listOf(
            "mimetype" to "application/epub+zip",
            "META-INF/container.xml" to container,
        ) + extra + listOf(
            "OEBPS/content.opf" to opf3,
            "OEBPS/nav.xhtml" to nav,
            "OEBPS/Text/cap 1.xhtml" to "<html><body><p>Uno</p></body></html>",
            "OEBPS/Text/cap2.xhtml" to "<html><body><p>Dos</p></body></html>",
            "OEBPS/Images/portada.jpg" to "JPEG",
        ),
    )

    @Test fun `paquete e indice epub 3`() {
        EpubFile.open(epub3()).use { book ->
            assertEquals("El Quijote & más", book.pkg.title)
            assertEquals("Miguel de Cervantes", book.pkg.author)
            assertEquals(listOf("OEBPS/Text/cap 1.xhtml", "OEBPS/Text/cap2.xhtml"), book.pkg.spine)
            assertEquals("OEBPS/Images/portada.jpg", book.pkg.coverPath)
            assertEquals(
                listOf(
                    TocEntry("Primera parte", "OEBPS/Text/cap 1.xhtml", 0),
                    TocEntry("Sección 2", "OEBPS/Text/cap 1.xhtml#s2", 1),
                    TocEntry("Segunda", "OEBPS/Text/cap2.xhtml", 0),
                ),
                book.toc,
            )
            assertEquals("Uno", Regex("<p>(.*)</p>").find(book.text("OEBPS/Text/cap 1.xhtml")!!)!!.groupValues[1])
            assertTrue(!book.drm)
        }
    }

    @Test fun `lectura en flujo para la estanteria`() {
        val file = epub3()
        val meta = EpubScanner.read { file.inputStream() }
        assertEquals("El Quijote & más", meta.pkg.title)
        assertEquals("JPEG", String(meta.cover!!))
        assertTrue(!meta.drm)
    }

    @Test fun `indice ncx de epub 2 y portada por meta`() {
        val opf2 = """<package version="2.0"><metadata><dc:title>Libro</dc:title><meta name="cover" content="cov"/></metadata>
<manifest><item id="ncx" href="toc.ncx" media-type="application/x-dtbncx+xml"/><item id="a" href="a.html" media-type="application/xhtml+xml"/>
<item id="cov" href="img/c.png" media-type="image/png"/></manifest><spine toc="ncx"><itemref idref="a"/></spine></package>"""
        val ncx = """<ncx><docTitle><text>Libro</text></docTitle><navMap>
<navPoint id="n1"><navLabel><text>Uno</text></navLabel><content src="a.html"/>
<navPoint id="n2"><navLabel><text>Uno.1</text></navLabel><content src="a.html#x"/></navPoint></navPoint>
</navMap><pageList><pageTarget><navLabel><text>1</text></navLabel><content src="a.html#p1"/></pageTarget></pageList></ncx>"""
        val file = write(listOf("META-INF/container.xml" to container, "OEBPS/content.opf" to opf2, "OEBPS/toc.ncx" to ncx, "OEBPS/a.html" to "<p>a</p>"))
        EpubFile.open(file).use { book ->
            assertEquals("Libro", book.pkg.title)
            assertEquals(null, book.pkg.author)
            assertEquals("OEBPS/img/c.png", book.pkg.coverPath)
            assertEquals(listOf(TocEntry("Uno", "OEBPS/a.html", 0), TocEntry("Uno.1", "OEBPS/a.html#x", 1)), book.toc)
        }
    }

    @Test fun `rutas relativas`() {
        assertEquals("OEBPS/Images/x y.png#f", Epub.resolve("OEBPS/Text/a.xhtml", "../Images/x%20y.png#f"))
        assertEquals("OEBPS/a.xhtml#n", Epub.resolve("OEBPS/a.xhtml", "#n"))
        assertEquals("b.html", Epub.resolve("a.html", "./b.html"))
        assertEquals("https://example.com/x", Epub.resolve("OEBPS/a.xhtml", "https://example.com/x"))
    }

    @Test fun `drm`() {
        val font = """<encryption><EncryptedData><CipherData><CipherReference URI="OEBPS/fonts/a.otf"/></CipherData></EncryptedData></encryption>"""
        val text = """<encryption><EncryptedData><CipherData><CipherReference URI="OEBPS/Text/cap1.xhtml"/></CipherData></EncryptedData></encryption>"""
        assertTrue(!Epub.isDrm(font, false))
        assertTrue(Epub.isDrm(text, false))
        assertTrue(Epub.isDrm(null, true))
        assertTrue(EpubFile.open(epub3(listOf("META-INF/encryption.xml" to text))).use { it.drm })
    }

    @Test fun `deteccion de epub`() {
        val head = "PK\u0003\u0004".toByteArray(Charsets.ISO_8859_1) + ByteArray(26) + "mimetypeapplication/epub+zip".toByteArray()
        assertEquals(FileKind.EPUB, TypeDetector.detect(head, "libro.bin", null))
        assertEquals(FileKind.BINARY, TypeDetector.detect("PK\u0003\u0004\u0000\u0000".toByteArray(Charsets.ISO_8859_1), "a.zip", null))
    }
}

class LimitsTest {
    @Test fun `lecturas y copias con tope`() {
        val data = ByteArray(1000) { 7 }
        assertEquals(1000, Streams.readLimited(data.inputStream(), 1000)!!.size)
        assertEquals(null, Streams.readLimited(data.inputStream(), 999))
        val out = java.io.ByteArrayOutputStream()
        Streams.copyLimited(data.inputStream(), out, 1000)
        assertEquals(1000, out.size())
        assertTrue(runCatching { Streams.copyLimited(data.inputStream(), java.io.ByteArrayOutputStream(), 999) }.exceptionOrNull() is TooLargeException)
    }

    @Test fun `un capitulo desmesurado no se carga`() {
        val file = File.createTempFile("grande", ".epub").apply { deleteOnExit() }
        ZipOutputStream(file.outputStream()).use { zip ->
            fun add(name: String, content: ByteArray) { zip.putNextEntry(ZipEntry(name)); zip.write(content); zip.closeEntry() }
            add("META-INF/container.xml", "<container><rootfiles><rootfile full-path=\"c.opf\"/></rootfiles></container>".toByteArray())
            add("c.opf", "<package><manifest><item id=\"a\" href=\"a.html\" media-type=\"application/xhtml+xml\"/></manifest><spine><itemref idref=\"a\"/></spine></package>".toByteArray())
            add("a.html", ByteArray(EpubFile.MAX_ENTRY_BYTES + 1) { 'x'.code.toByte() })
        }
        EpubFile.open(file).use { book ->
            assertEquals(null, book.text("a.html"))
            assertTrue(book.tooLarge("a.html") && !book.tooLarge("no-existe.html"))
        }
    }
}

class OfficeTest {
    private fun zipBytes(vararg entries: Pair<String, String>): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            for ((name, content) in entries) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    @Test fun `deteccion de ofimatica por cabecera y por zip`() {
        val odtHead = "PK\u0003\u0004".toByteArray(Charsets.ISO_8859_1) + ByteArray(26) +
            "mimetypeapplication/vnd.oasis.opendocument.text".toByteArray(Charsets.ISO_8859_1)
        assertEquals(FileKind.OFFICE, TypeDetector.detect(odtHead, "archivo.bin", null))

        val docxZip = zipBytes("word/document.xml" to "<w:document><w:body/></w:document>")
        assertEquals(FileKind.OFFICE, TypeDetector.detect(docxZip, "informe.docx", null))
        assertTrue(Office.isOfficeZip(docxZip.inputStream()))

        val plainZip = zipBytes("hola.txt" to "mundo")
        assertTrue(!Office.isOfficeZip(plainZip.inputStream()))
        assertEquals(FileKind.BINARY, TypeDetector.detect(plainZip, "archivo.zip", null))
    }

    @Test fun `docx con titulos estilos listas tablas y cambios borrados`() {
        val styles = """<?xml version="1.0"?>
            <w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
              <w:style w:type="paragraph" w:styleId="Ttulo1"><w:name w:val="heading 1"/></w:style>
            </w:styles>"""
        val doc = """<?xml version="1.0"?>
            <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
              <w:body>
                <w:p><w:pPr><w:pStyle w:val="Ttulo1"/></w:pPr><w:r><w:t>Resumen</w:t></w:r></w:p>
                <w:p>
                  <w:r><w:t xml:space="preserve">Texto </w:t></w:r>
                  <w:r><w:rPr><w:b/></w:rPr><w:t>en negrita</w:t></w:r>
                  <w:r><w:t xml:space="preserve"> y </w:t></w:r>
                  <w:r><w:rPr><w:i/></w:rPr><w:t>cursiva</w:t></w:r>
                  <w:del><w:r><w:delText> borrado</w:delText></w:r></w:del>
                </w:p>
                <w:p><w:pPr><w:numPr><w:ilvl w:val="0"/></w:numPr></w:pPr><w:r><w:t>Primero</w:t></w:r></w:p>
                <w:p><w:pPr><w:numPr><w:ilvl w:val="1"/></w:numPr></w:pPr><w:r><w:t>Subpunto</w:t></w:r></w:p>
                <w:tbl>
                  <w:tr><w:tc><w:p><w:r><w:t>A</w:t></w:r></w:p></w:tc><w:tc><w:p><w:r><w:t>B</w:t></w:r></w:p></w:tc></w:tr>
                  <w:tr><w:tc><w:p><w:r><w:t>1</w:t></w:r></w:p></w:tc><w:tc><w:p><w:r><w:t>2|3</w:t></w:r></w:p></w:tc></w:tr>
                </w:tbl>
              </w:body>
            </w:document>"""
        val parsed = Office.parse(zipBytes("word/styles.xml" to styles, "word/document.xml" to doc).inputStream(), OfficeTextsTest.es) as OfficeDoc.Document
        assertEquals(OfficeFormat.DOCX, parsed.format)
        assertTrue("# Resumen" in parsed.markdown)
        assertTrue("Texto **en negrita** y *cursiva*" in parsed.markdown)
        assertTrue("borrado" !in parsed.plainText)
        assertTrue("- Primero\n  - Subpunto" in parsed.markdown)
        assertTrue("| A | B |\n| --- | --- |\n| 1 | 2\\|3 |" in parsed.markdown)
    }

    @Test fun `xlsx con varias hojas cadenas compartidas y fechas`() {
        val wb = """<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
            <sheets><sheet name="Ventas" sheetId="1" r:id="rId1"/><sheet name="Notas" sheetId="2" r:id="rId2"/></sheets></workbook>"""
        val rels = """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
            <Relationship Id="rId1" Target="worksheets/sheet1.xml"/>
            <Relationship Id="rId2" Target="/xl/worksheets/sheet2.xml"/></Relationships>"""
        val ss = """<sst><si><t>Producto</t></si><si><t>Manzana</t></si></sst>"""
        val styles = """<styleSheet><cellXfs><xf numFmtId="0"/><xf numFmtId="14"/></cellXfs></styleSheet>"""
        val sheet1 = """<worksheet><sheetData>
            <row r="1"><c r="A1" t="s"><v>0</v></c><c r="C1" t="inlineStr"><is><t>Fecha</t></is></c></row>
            <row r="2"><c r="A2" t="s"><v>1</v></c><c r="B2" t="b"><v>1</v></c><c r="C2" s="1"><v>45321</v></c></row>
        </sheetData></worksheet>"""
        val sheet2 = """<worksheet><sheetData><row r="1"><c r="A1" t="inlineStr"><is><t>OK</t></is></c></row></sheetData></worksheet>"""

        val data = zipBytes(
            "xl/workbook.xml" to wb,
            "xl/_rels/workbook.xml.rels" to rels,
            "xl/sharedStrings.xml" to ss,
            "xl/styles.xml" to styles,
            "xl/worksheets/sheet1.xml" to sheet1,
            "xl/worksheets/sheet2.xml" to sheet2,
        )
        val parsed = Office.parse(data.inputStream(), OfficeTextsTest.es) as OfficeDoc.Spreadsheet
        assertEquals(OfficeFormat.XLSX, parsed.format)
        assertEquals(listOf("Ventas", "Notas"), parsed.sheets.map { it.name })
        assertEquals(listOf("Producto", "", "Fecha"), parsed.sheets[0].table.header)
        assertEquals(listOf(listOf("Manzana", "VERDADERO", "2024-01-30")), parsed.sheets[0].table.rows)
        assertEquals("Producto\t\tFecha\nManzana\tVERDADERO\t2024-01-30", Office.tableToTsv(parsed.sheets[0].table))
        assertEquals(26, Office.parseCellColumn("AA1"))
    }

    @Test fun `pptx respeta orden de diapositivas por r_id`() {
        val pres = """<p:presentation xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
            <p:sldIdLst><p:sldId id="256" r:id="rId2"/><p:sldId id="257" r:id="rId1"/></p:sldIdLst></p:presentation>"""
        val rels = """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
            <Relationship Id="rId1" Target="slides/slide1.xml"/>
            <Relationship Id="rId2" Target="slides/slide2.xml"/></Relationships>"""
        val s1 = """<p:sld xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main" xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main">
            <p:cSld><p:spTree><p:sp><p:txBody><a:p><a:r><a:t>Segunda en orden</a:t></a:r></a:p></p:txBody></p:sp></p:spTree></p:cSld></p:sld>"""
        val s2 = """<p:sld xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main" xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main">
            <p:cSld><p:spTree><p:sp><p:nvSpPr><p:nvPr><p:ph type="title"/></p:nvPr></p:nvSpPr><p:txBody><a:p><a:r><a:t>Portada</a:t></a:r></a:p></p:txBody></p:sp></p:spTree></p:cSld></p:sld>"""

        val parsed = Office.parse(
            zipBytes(
                "ppt/presentation.xml" to pres,
                "ppt/_rels/presentation.xml.rels" to rels,
                "ppt/slides/slide1.xml" to s1,
                "ppt/slides/slide2.xml" to s2,
            ).inputStream(),
            OfficeTextsTest.es,
        ) as OfficeDoc.Document
        assertEquals(OfficeFormat.PPTX, parsed.format)
        assertTrue(parsed.markdown.indexOf("### Portada") < parsed.markdown.indexOf("Segunda en orden"))
    }

    @Test fun `numeros de excel como en formato general`() {
        assertEquals("67,29", Office.formatGeneralNumber("67.29000000000001", ','))
        assertEquals("10", Office.formatGeneralNumber("10", ','))
        assertEquals("0,1", Office.formatGeneralNumber("0.1", ','))
        assertEquals("-1234,5", Office.formatGeneralNumber("-1234.5", ','))
        assertEquals("0", Office.formatGeneralNumber("0", ','))
        assertEquals("1E+20", Office.formatGeneralNumber("1E+20", ','))
        assertEquals("texto", Office.formatGeneralNumber("texto", ','))
    }

    @Test fun `docx con listas definidas en el estilo`() {
        val styles = """<?xml version="1.0"?>
            <w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
              <w:style w:type="paragraph" w:styleId="ListBullet"><w:name w:val="List Bullet"/><w:pPr><w:numPr><w:numId w:val="1"/></w:numPr></w:pPr></w:style>
              <w:style w:type="paragraph" w:styleId="ListBullet2"><w:name w:val="List Bullet 2"/><w:pPr><w:numPr><w:ilvl w:val="1"/><w:numId w:val="2"/></w:numPr></w:pPr></w:style>
              <w:style w:type="paragraph" w:styleId="MiLista"><w:name w:val="Mi lista"/><w:basedOn w:val="ListBullet"/></w:style>
              <w:style w:type="paragraph" w:styleId="SinLista"><w:name w:val="Sin lista"/><w:basedOn w:val="ListBullet"/><w:pPr><w:numPr><w:numId w:val="0"/></w:numPr></w:pPr></w:style>
            </w:styles>"""
        val doc = """<?xml version="1.0"?>
            <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
              <w:body>
                <w:p><w:pPr><w:pStyle w:val="ListBullet"/></w:pPr><w:r><w:t>Uno</w:t></w:r></w:p>
                <w:p><w:pPr><w:pStyle w:val="ListBullet2"/></w:pPr><w:r><w:t>Anidado</w:t></w:r></w:p>
                <w:p><w:pPr><w:pStyle w:val="MiLista"/></w:pPr><w:r><w:t>Heredado</w:t></w:r></w:p>
                <w:p><w:pPr><w:pStyle w:val="ListBullet"/><w:numPr><w:numId w:val="0"/></w:numPr></w:pPr><w:r><w:t>Sin vineta</w:t></w:r></w:p>
                <w:p><w:pPr><w:pStyle w:val="SinLista"/></w:pPr><w:r><w:t>Estilo sin lista</w:t></w:r></w:p>
              </w:body>
            </w:document>"""
        val parsed = Office.parse(zipBytes("word/styles.xml" to styles, "word/document.xml" to doc).inputStream(), OfficeTextsTest.es) as OfficeDoc.Document
        assertTrue(parsed.markdown, "- Uno\n  - Anidado\n- Heredado" in parsed.markdown)
        assertTrue(parsed.markdown, "- Sin vineta" !in parsed.markdown)
        assertTrue(parsed.markdown, "Sin vineta" in parsed.markdown)
        assertTrue(parsed.markdown, "- Estilo sin lista" !in parsed.markdown)
        assertTrue(parsed.markdown, "Estilo sin lista" in parsed.markdown)
    }

    @Test fun `pptx vinetas por defecto en el cuerpo y no en cuadros de texto`() {
        val slide = """<p:sld xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main" xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main">
            <p:cSld><p:spTree>
              <p:sp><p:nvSpPr><p:nvPr><p:ph type="title"/></p:nvPr></p:nvSpPr><p:txBody><a:p><a:r><a:t>Titulo</a:t></a:r></a:p></p:txBody></p:sp>
              <p:sp><p:nvSpPr><p:nvPr><p:ph idx="1"/></p:nvPr></p:nvSpPr><p:txBody>
                <a:p><a:r><a:t>Principal</a:t></a:r></a:p>
                <a:p><a:pPr lvl="1"/><a:r><a:t>Segundo nivel</a:t></a:r></a:p>
                <a:p><a:pPr><a:buNone/></a:pPr><a:r><a:t>Sin vineta</a:t></a:r></a:p>
              </p:txBody></p:sp>
              <p:sp><p:nvSpPr><p:nvPr/></p:nvSpPr><p:txBody>
                <a:p><a:pPr lvl="1"/><a:r><a:t>Cuadro suelto</a:t></a:r></a:p>
                <a:p><a:pPr><a:buChar char="•"/></a:pPr><a:r><a:t>Con vineta propia</a:t></a:r></a:p>
              </p:txBody></p:sp>
            </p:spTree></p:cSld></p:sld>"""
        val parsed = Office.parse(zipBytes("ppt/presentation.xml" to "<p:presentation xmlns:p=\"http://schemas.openxmlformats.org/presentationml/2006/main\"/>", "ppt/slides/slide1.xml" to slide).inputStream(), OfficeTextsTest.es) as OfficeDoc.Document
        val md = parsed.markdown
        assertTrue(md, "- Principal\n  - Segundo nivel" in md)
        assertTrue(md, "- Sin vineta" !in md && "Sin vineta" in md)
        assertTrue(md, "- Cuadro suelto" !in md && "Cuadro suelto" in md)
        assertTrue(md, "- Con vineta propia" in md)
    }

    @Test fun `odt ods y odp con repeticiones y cifrado`() {
        val odtContent = """<office:document-content xmlns:office="urn:oasis:names:tc:opendocument:xmlns:office:1.0" xmlns:text="urn:oasis:names:tc:opendocument:xmlns:text:1.0">
            <office:body><office:text><text:h text:outline-level="1">Acta</text:h><text:p>Hola<text:s text:c="2"/>mundo</text:p></office:text></office:body></office:document-content>"""
        val odt = Office.parse(zipBytes("mimetype" to "application/vnd.oasis.opendocument.text", "content.xml" to odtContent).inputStream(), OfficeTextsTest.es) as OfficeDoc.Document
        assertEquals(OfficeFormat.ODT, odt.format)
        assertEquals("# Acta\n\nHola  mundo", odt.markdown)

        val odsContent = """<office:document-content xmlns:office="urn:oasis:names:tc:opendocument:xmlns:office:1.0" xmlns:table="urn:oasis:names:tc:opendocument:xmlns:table:1.0" xmlns:text="urn:oasis:names:tc:opendocument:xmlns:text:1.0">
            <office:body><office:spreadsheet><table:table table:name="Datos">
              <table:table-row><table:table-cell><text:p>Col1</text:p></table:table-cell><table:table-cell table:number-columns-repeated="2"/><table:table-cell><text:p>Col4</text:p></table:table-cell><table:table-cell table:number-columns-repeated="1024"/></table:table-row>
              <table:table-row table:number-rows-repeated="100000"><table:table-cell table:number-columns-repeated="1024"/></table:table-row>
            </table:table></office:spreadsheet></office:body></office:document-content>"""
        val ods = Office.parse(zipBytes("mimetype" to "application/vnd.oasis.opendocument.spreadsheet", "content.xml" to odsContent).inputStream(), OfficeTextsTest.es) as OfficeDoc.Spreadsheet
        assertEquals(OfficeFormat.ODS, ods.format)
        assertEquals(listOf("Col1", "", "", "Col4"), ods.sheets.single().table.header)
        assertTrue(ods.sheets.single().table.rows.isEmpty())

        val odpContent = """<office:document-content xmlns:office="urn:oasis:names:tc:opendocument:xmlns:office:1.0" xmlns:draw="urn:oasis:names:tc:opendocument:xmlns:drawing:1.0" xmlns:text="urn:oasis:names:tc:opendocument:xmlns:text:1.0">
            <office:body><office:presentation><draw:page draw:name="Intro"><draw:frame><draw:text-box><text:p>Bienvenida</text:p></draw:text-box></draw:frame></draw:page></office:presentation></office:body></office:document-content>"""
        val odp = Office.parse(zipBytes("mimetype" to "application/vnd.oasis.opendocument.presentation", "content.xml" to odpContent).inputStream(), OfficeTextsTest.es) as OfficeDoc.Document
        assertEquals(OfficeFormat.ODP, odp.format)
        assertTrue("## Diapositiva 1 — Intro" in odp.markdown && "Bienvenida" in odp.markdown)

        val encrypted = zipBytes(
            "mimetype" to "application/vnd.oasis.opendocument.text",
            "META-INF/manifest.xml" to "<manifest><file-entry><encryption-data/></file-entry></manifest>",
            "content.xml" to "cifrado",
        )
        val err = runCatching { Office.parse(encrypted.inputStream(), OfficeTextsTest.es) }.exceptionOrNull()
        assertTrue(err is OfficeException && err.protectedByPassword)
    }
}
