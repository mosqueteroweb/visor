package com.visor.archivos.libros

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
            listOf(book("1"), book("2", folder = null).copy(author = null, copy = true, read = true, favorite = true)),
            listOf(Folder("c", "Novelas", setOf("u/x"))),
            mapOf("clave" to Position(2, 0.5f, 0.75f, 7, read = true, favorite = true)),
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

    @Test fun `lo terminado en versiones anteriores sale como leido`() {
        val old = """{"books":[{"id":"1","uri":"u","title":"A","progress":1.0},{"id":"2","uri":"v","title":"B","progress":0.6},{"id":"3","uri":"w","title":"C","progress":1.0,"read":false}]}"""
        assertEquals(listOf(true, false, false), ShelfData.parse(old).books.map { it.read })
    }

    @Test fun `al llegar al final queda leido y volver atras no lo cambia`() {
        val end = ShelfRules.moveTo(book("1"), 9, 1f, 1f, 20)
        assertTrue(end.read)
        assertTrue(ShelfRules.moveTo(end, 0, 0f, 0f, 30).read)
        // Desmarcado a mano en la última página: abrirlo otra vez no lo marca, terminarlo de nuevo sí
        val unmarked = end.copy(read = false)
        assertFalse(ShelfRules.moveTo(unmarked, 9, 1f, 1f, 40).read)
        assertTrue(ShelfRules.moveTo(ShelfRules.moveTo(unmarked, 0, 0f, 0f, 40), 9, 1f, 1f, 50).read)
    }

    @Test fun `los favoritos van delante en cualquier orden`() {
        val books = listOf(
            book("b", opened = 1).copy(addedAt = 1, favorite = true), book("a", opened = 5).copy(addedAt = 2),
            book("d", opened = 3).copy(addedAt = 3), book("c", opened = 2).copy(addedAt = 4, favorite = true),
        )
        fun order(sort: ShelfSort) = ShelfRules.sorted(books, sort).joinToString("") { it.id }
        assertEquals("cbda", order(ShelfSort.ADDED))
        assertEquals("cbad", order(ShelfSort.RECENT))
        assertEquals("bcad", order(ShelfSort.TITLE))
        assertEquals("bcad", order(ShelfSort.AUTHOR))
    }

    @Test fun `se sigue con el ultimo abierto que no este leido`() {
        val books = listOf(book("viejo", opened = 5), book("leido", opened = 9).copy(read = true), book("sin abrir", opened = 0))
        assertEquals("viejo", ShelfRules.reading(books)?.id)
        assertEquals(null, ShelfRules.reading(books.drop(1)))
    }

    @Test fun `cuando se abre la app por el libro`() {
        val hour = 3_600_000L
        assertTrue(ShelfRules.opensBook(leftReading = true, booksTab = false, cold = false, away = 0))
        assertTrue(ShelfRules.opensBook(leftReading = false, booksTab = true, cold = true, away = 0))
        assertTrue(ShelfRules.opensBook(leftReading = false, booksTab = true, cold = false, away = hour))
        assertFalse(ShelfRules.opensBook(leftReading = false, booksTab = true, cold = false, away = 1000))
        assertFalse(ShelfRules.opensBook(leftReading = false, booksTab = false, cold = true, away = hour))
    }

    @Test fun `las marcas se conservan si el libro sale y vuelve`() {
        val marked = book("1", progress = 0f, opened = 0).copy(read = true, favorite = true)
        val back = ShelfRules.resume(marked.copy(read = false, favorite = false), ShelfRules.remember(emptyMap(), listOf(marked)))
        assertTrue(back.read && back.favorite)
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
