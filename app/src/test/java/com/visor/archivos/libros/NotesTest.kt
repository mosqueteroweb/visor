package com.visor.archivos.libros

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NotesTest {
    private val book = Book(id = "x", uri = "u", title = "El faro", author = "Ana Ruiz", cover = null, size = 1, folder = null, copy = false, addedAt = 0)

    private fun note(id: String, chapter: Int, start: Int, quote: String, comment: String = "", chapterTitle: String? = null) =
        Note(id, chapter, chapterTitle, start, start + quote.length, quote, comment, 0.5f, 0)

    private val es = Notes.Labels(
        title = { "Notas de «$it»" }, author = "Autoría", count = "Notas", exported = "Exportado",
        exportedWith = { "$it con Visor" }, chapter = { "Capítulo $it" }, around = { "Hacia el $it % del libro" },
        datePattern = "d 'de' MMMM 'de' yyyy", locale = java.util.Locale.forLanguageTag("es"),
        file = { "Notas - $it.md" }, book = "libro",
    )

    @Test fun `la exportacion agrupa por capitulo y en orden`() {
        val md = Notes.markdown(
            book,
            listOf(
                note("b", 1, 10, "segunda", chapterTitle = "Dos"),
                note("a", 0, 50, "primera\nen dos líneas", "Mi comentario", "Uno"),
            ),
            es,
        )
        assertTrue(md.startsWith("# Notas de «El faro»\n"))
        assertTrue("**Autoría:** Ana Ruiz" in md)
        assertTrue("**Notas:** 2" in md)
        assertTrue(md.indexOf("## Uno") < md.indexOf("## Dos"))
        assertTrue("> primera\n> en dos líneas\n\nMi comentario\n" in md)
        assertTrue("## Capítulo" !in md)
    }

    @Test fun `la clave no depende del archivo sino del libro`() {
        assertEquals(Notes.keyFor(book), Notes.keyFor(book.copy(id = "otro", uri = "otra")))
        assertEquals(Notes.keyFor(book), Notes.keyFor(book.copy(title = " el FARO ")))
        assertNotEquals(Notes.keyFor(book), Notes.keyFor(book.copy(author = "Otra persona")))
    }

    @Test fun `el nombre del archivo es seguro`() {
        assertEquals("Notas - a b c.md", Notes.fileName(book.copy(title = "a/b:c"), es))
    }
}
