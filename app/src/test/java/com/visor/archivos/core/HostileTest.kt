package com.visor.archivos.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Archivos dañados o hechos a mala idea: el análisis tiene que acabar enseguida. */
class HostileTest {
    private val n = 1_000_000

    @Test(timeout = 10_000) fun `aperturas sin cerrar`() {
        assertEquals(n * 4, MiniXml.clean("<!--".repeat(n)).length)
        assertTrue(MiniXml.tags("<a ".repeat(n)).isEmpty())
        assertTrue(MiniXml.tags("<" + "a".repeat(n * 4)).isEmpty())
        MiniXml.innerText("<![CDATA[".repeat(n), 0, n * 9)
        MiniXml.innerText("<".repeat(n), 0, n)
    }

    @Test(timeout = 10_000) fun `atributos larguisimos sin valor`() {
        assertEquals("a", MiniXml.tags("<a " + "b".repeat(n) + ">").single().name)
    }

    @Test(timeout = 10_000) fun `indice con enlaces sin cerrar`() {
        assertTrue(Epub.parseToc("<nav type=\"toc\"><ol>" + "<a href=\"x\">".repeat(200_000), "a", true).isEmpty())
        assertTrue(Epub.parseToc("<navMap><navPoint>" + "<text>".repeat(200_000), "a", false).isEmpty())
    }

    @Test fun `comentarios cdata y atributos siguen leyendose igual`() {
        assertEquals("a" + " ".repeat(10) + "b", MiniXml.clean("a<!-- x -->b"))
        val text = "uno <![CDATA[&lt;dos&gt;]]><b>tres</b>"
        assertEquals("uno <dos> tres", MiniXml.innerText(text, 0, text.length))
        val tag = MiniXml.tags("< x <item id='a'media-type=\"b c\" n=1 vacio/>fin").single()
        assertEquals(mapOf("id" to "a", "media-type" to "b c", "n" to "1"), tag.attrs)
        assertTrue(tag.selfClosing)
        assertEquals(4, tag.start)
    }

    @Test(timeout = 10_000) fun `tabla con demasiadas columnas`() {
        val table = Csv.parse("a,b\n" + ",".repeat(n) + "\nx,y", ',')
        assertEquals(Csv.MAX_COLUMNS, table.columns)
        assertEquals(n + 1, table.totalColumns)
        assertEquals(listOf("x", "y"), table.rows.last())
        assertEquals(2, Csv.parse("a,b\n1,2", ',').totalColumns)
    }
}
