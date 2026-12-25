package com.visor.archivos.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class TextFileTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun `propone el principio de la primera línea con texto`() {
        assertEquals("Lista de la compra", TextFile.suggestName("\n---\n# Lista de la compra\nPan", "x"))
        assertEquals("Una frase bastante larga que no cabe", TextFile.suggestName("Una frase bastante larga que no cabe entera en el nombre", "x"))
        assertEquals("a b", TextFile.suggestName("a/b", "x"))
        assertEquals("x", TextFile.suggestName(" \n***\n", "x"))
        assertEquals("Mi página", TextFile.suggestName("<!DOCTYPE html>\n<html>\n<h1 class=\"a\">Mi página</h1><p>Hola</p>".replace("</h1>", "</h1>\n"), "x"))
        assertEquals("a b y c", TextFile.suggestName("a < b y c", "x"))
        assertEquals(40, TextFile.suggestName("a".repeat(500_000), "x").length)
    }

    @Test
    fun `nombre y extensión siempre válidos`() {
        assertEquals("notas.md", TextFile.fileName("notas", "md"))
        assertEquals("notas.md", TextFile.fileName("notas.MD", "md"))
        assertEquals("notas.py.txt", TextFile.fileName("notas.py", "txt"))
        assertEquals("a b.xml", TextFile.fileName(" a/b ", " .xml "))
        assertEquals("oculto.txt", TextFile.fileName("..oculto", "txt"))
        assertEquals("datos.tar.gz", TextFile.fileName("datos", "tar.gz"))
        assertNull(TextFile.fileName("  ", "txt"))
        assertNull(TextFile.fileName("notas", "./"))
        assertEquals("txt.txt", TextFile.fileName(".txt.txt", "txt"))
    }

    @Test
    fun `una sola línea enorme no se puede editar, muchos párrafos sí`() {
        assertTrue(TextFile.editable(("a".repeat(99) + "\n").repeat(3000)))
        assertFalse(TextFile.editable(("a".repeat(99) + "\n").repeat(3001)))
        assertTrue(TextFile.editable("x\n" + "a".repeat(20_000)))
        assertFalse(TextFile.editable("x\n" + "a".repeat(20_001) + "\ny"))
        assertEquals(0, TextFile.longestLine(""))
        assertEquals(3, TextFile.longestLine("a\nbcd\n"))
    }

    @Test
    fun `el corte no deja medio emoji`() {
        val name = TextFile.fileName("a" + "😀".repeat(60), "txt")!!
        assertFalse(name.removeSuffix(".txt").last().isHighSurrogate())
    }

    @Test
    fun `el borrador se guarda, avisa del cambio y se borra del todo`() {
        val draft = Draft(folder.root)
        assertFalse(draft.exists())
        val first = draft.write("uno")
        val second = draft.write("dos\nlíneas 😀")
        assertNotEquals(first, second)
        assertEquals(second, Draft.version)
        assertEquals("dos\nlíneas 😀", Draft(folder.root).read())
        assertTrue(draft.exists())
        draft.write("  \n")
        assertFalse(draft.exists())
        assertEquals("", draft.read())
        assertEquals(emptyList<File>(), folder.root.listFiles()!!.toList())
    }
}
