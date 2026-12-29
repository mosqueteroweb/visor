package com.visor.archivos.libros

import org.json.JSONArray
import org.json.JSONObject

/** Por dónde se iba en un libro y cómo estaba marcado. */
data class Position(
    val chapter: Int,
    val fraction: Float,
    val progress: Float,
    val openedAt: Long,
    val read: Boolean = false,
    val favorite: Boolean = false,
)

/**
 * Lo que se guarda de la estantería. [positions]: punto de lectura de los libros que ya no están en
 * ella, por la misma clave que sus notas (título y autoría), para seguir donde se iba si vuelven.
 */
data class ShelfData(
    val books: List<Book> = emptyList(),
    val folders: List<Folder> = emptyList(),
    val positions: Map<String, Position> = emptyMap(),
) {
    fun toJson(): String = JSONObject()
        .put("books", JSONArray().apply { books.forEach { put(it.toJson()) } })
        .put(
            "folders",
            JSONArray().apply {
                folders.forEach { f ->
                    put(JSONObject().put("uri", f.uri).put("name", f.name).put("excluded", JSONArray(f.excluded.toList())))
                }
            },
        )
        .put(
            "positions",
            JSONObject().apply {
                positions.forEach { (key, p) ->
                    put(
                        key,
                        JSONObject()
                            .put("chapter", p.chapter)
                            .put("fraction", p.fraction.toDouble())
                            .put("progress", p.progress.toDouble())
                            .put("opened", p.openedAt)
                            .put("read", p.read)
                            .put("favorite", p.favorite),
                    )
                }
            },
        )
        .toString()

    companion object {
        /** Falla si el texto no es JSON; un libro o una carpeta sueltos que no se entiendan se omiten. */
        fun parse(text: String): ShelfData {
            val root = JSONObject(text)
            val books = root.optJSONArray("books") ?: JSONArray()
            val folders = root.optJSONArray("folders") ?: JSONArray()
            val positions = root.optJSONObject("positions") ?: JSONObject()
            return ShelfData(
                books = (0 until books.length()).mapNotNull { runCatching { bookOf(books.getJSONObject(it)) }.getOrNull() },
                folders = (0 until folders.length()).mapNotNull { runCatching { folderOf(folders.getJSONObject(it)) }.getOrNull() },
                positions = positions.keys().asSequence().toList().mapNotNull { key ->
                    positions.optJSONObject(key)?.let { key to positionOf(it) }
                }.toMap(),
            )
        }

        private fun folderOf(o: JSONObject): Folder {
            val excluded = o.optJSONArray("excluded") ?: JSONArray()
            val uri = o.getString("uri")
            return Folder(uri, o.optString("name").ifEmpty { uri }, (0 until excluded.length()).map { excluded.getString(it) }.toSet())
        }

        private fun positionOf(o: JSONObject) = Position(
            chapter = o.optInt("chapter"),
            fraction = o.optDouble("fraction", 0.0).toFloat(),
            progress = o.optDouble("progress", 0.0).toFloat(),
            openedAt = o.optLong("opened"),
            read = readOf(o),
            favorite = o.optBoolean("favorite"),
        )

        /** Hasta la 2.1.0 no se guardaba: estaba leído el que había llegado al final. */
        private fun readOf(o: JSONObject) = o.optBoolean("read", ShelfRules.atEnd(o.optDouble("progress", 0.0).toFloat()))

        private fun bookOf(o: JSONObject) = Book(
            id = o.getString("id"),
            uri = o.getString("uri"),
            title = o.getString("title"),
            author = o.optString("author").ifEmpty { null },
            cover = o.optString("cover").ifEmpty { null },
            size = o.optLong("size", -1),
            folder = o.optString("folder").ifEmpty { null },
            copy = o.optBoolean("copy"),
            chapter = o.optInt("chapter"),
            fraction = o.optDouble("fraction", 0.0).toFloat(),
            progress = o.optDouble("progress", 0.0).toFloat(),
            addedAt = o.optLong("added"),
            openedAt = o.optLong("opened"),
            read = readOf(o),
            favorite = o.optBoolean("favorite"),
        )
    }
}

private fun Book.toJson() = JSONObject()
    .put("id", id)
    .put("uri", uri)
    .put("title", title)
    .put("author", author.orEmpty())
    .put("cover", cover.orEmpty())
    .put("size", size)
    .put("folder", folder.orEmpty())
    .put("copy", copy)
    .put("chapter", chapter)
    .put("fraction", fraction.toDouble())
    .put("progress", progress.toDouble())
    .put("added", addedAt)
    .put("opened", openedAt)
    .put("read", read)
    .put("favorite", favorite)

/** Reglas de la estantería que deciden qué se conserva. Sin Android, para poder probarlas. */
object ShelfRules {
    private const val MAX_POSITIONS = 1000

    fun atEnd(progress: Float) = progress >= 0.995f

    /**
     * Nuevo punto de lectura. Al llegar al final el libro queda leído, y sigue estándolo aunque se
     * vuelva atrás; si se desmarca a mano en la última página, no se vuelve a marcar solo.
     */
    fun moveTo(book: Book, chapter: Int, fraction: Float, progress: Float, now: Long): Book = book.copy(
        chapter = chapter, fraction = fraction, progress = progress, openedAt = now,
        read = book.read || (atEnd(progress) && !atEnd(book.progress)),
    )

    /** El libro que se está leyendo: el último abierto de los que no están leídos. */
    fun reading(books: List<Book>): Book? = books.filter { it.openedAt > 0 && !it.read }.maxByOrNull { it.openedAt }

    /**
     * ¿Se va directo al libro al abrir la app? Sí, si se dejó leyendo; y si se dejó en la estantería,
     * al abrirla de nuevo o tras un rato fuera ([away], en ms): al momento se encuentra como estaba.
     */
    fun opensBook(leftReading: Boolean, booksTab: Boolean, cold: Boolean, away: Long): Boolean =
        leftReading || (booksTab && (cold || away >= 10 * 60 * 1000))

    /** Los favoritos van siempre delante, y cada grupo en el orden elegido. */
    fun sorted(books: List<Book>, sort: ShelfSort): List<Book> = books.sortedWith(
        compareByDescending<Book> { it.favorite }.then(
            when (sort) {
                ShelfSort.ADDED -> compareByDescending { it.addedAt }
                ShelfSort.RECENT -> compareByDescending<Book> { it.openedAt }.thenByDescending { it.addedAt }
                ShelfSort.TITLE -> compareBy { it.title.lowercase() }
                ShelfSort.AUTHOR -> compareBy<Book> { it.author == null }.thenBy { it.author?.lowercase() }.thenBy { it.title.lowercase() }
            },
        ),
    )

    /** Apunta por dónde se iba, y las marcas, en los libros que salen de la estantería. */
    fun remember(positions: Map<String, Position>, leaving: List<Book>): Map<String, Position> {
        val known = leaving.filter { it.openedAt > 0 || it.read || it.favorite }
        if (known.isEmpty()) return positions
        val all = positions + known.associate { Notes.keyFor(it) to Position(it.chapter, it.fraction, it.progress, it.openedAt, it.read, it.favorite) }
        if (all.size <= MAX_POSITIONS) return all
        return all.entries.sortedByDescending { it.value.openedAt }.take(MAX_POSITIONS).associate { it.key to it.value }
    }

    /** Un libro que vuelve sigue por donde se iba. */
    fun resume(book: Book, positions: Map<String, Position>): Book {
        val p = positions[Notes.keyFor(book)] ?: return book
        return book.copy(chapter = p.chapter, fraction = p.fraction, progress = p.progress, openedAt = p.openedAt, read = p.read, favorite = p.favorite)
    }

    /**
     * Libros de la carpeta que ya no están en ella. Si no se ha podido leer entera, ninguno: no
     * encontrar un libro no significa que se haya borrado.
     */
    fun gone(books: List<Book>, folder: String, present: Set<String>, complete: Boolean): List<Book> =
        if (!complete) emptyList() else books.filter { it.folder == folder && it.uri !in present }
}
