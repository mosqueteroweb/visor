package com.visor.archivos.libros

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ShelfTest {
    private fun book(id: String, folder: String? = "c", progress: Float = 0.5f, opened: Long = 9) = Book(
        id = id, uri = "u/$id", title = "Libro $id", author = "Ana", cover = null, size = 10, folder = folder, copy = false,
        chapter = 3, fraction = 0.25f, progress = progress, addedAt = 1, openedAt = opened,
    )

    @Test fun `lo guardado se lee igual`() {
        val data = ShelfData(
            listOf(book("1"), book("2", folder = null).copy(author = null, copy = true)),
            listOf(Folder("c", "Novelas", setOf("u/x"))),
            mapOf("clave" to Position(2, 0.5f, 0.75f, 7)),
        )
        assertEquals(data, ShelfData.parse(data.toJson()))
    }

    @Test fun `lee el formato de las versiones anteriores y rechaza lo danado`() {
        val old = """{"books":[{"id":"1","uri":"u","title":"T"},{"sin":"id"}],"folders":[{"uri":"c","name":"C","excluded":[]},{}]}"""
        val data = ShelfData.parse(old)
        assertEquals(listOf("T"), data.books.map { it.title })
        assertEquals(listOf("C"), data.folders.map { it.name })
        assertTrue(data.positions.isEmpty())
        assertThrows(Exception::class.java) { ShelfData.parse(old.dropLast(20)) }
        assertThrows(Exception::class.java) { ShelfData.parse("") }
    }

    @Test fun `una carpeta que no se lee entera no quita libros`() {
        val books = listOf(book("1"), book("2"), book("3", folder = "otra"))
        assertEquals(emptyList<Book>(), ShelfRules.gone(books, "c", emptySet(), complete = false))
        assertEquals(listOf("2"), ShelfRules.gone(books, "c", setOf("u/1"), complete = true).map { it.id })
    }

    @Test fun `un libro que sale y vuelve sigue por donde se iba`() {
        val positions = ShelfRules.remember(emptyMap(), listOf(book("1"), book("sin abrir", opened = 0)))
        assertEquals(1, positions.size)
        val fresh = book("1").copy(id = "nuevo", uri = "otro/sitio", chapter = 0, fraction = 0f, progress = 0f, openedAt = 0)
        val back = ShelfRules.resume(fresh, positions)
        assertEquals(Position(3, 0.25f, 0.5f, 9), Position(back.chapter, back.fraction, back.progress, back.openedAt))
        assertEquals("otro/sitio", back.uri)
        assertEquals(0f, ShelfRules.resume(fresh.copy(title = "Otro"), positions).progress)
    }
}
