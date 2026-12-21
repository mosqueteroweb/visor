package com.visor.archivos.libros

import org.json.JSONArray
import org.json.JSONObject

/** Por dónde se iba en un libro. */
data class Position(val chapter: Int, val fraction: Float, val progress: Float, val openedAt: Long)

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
                            .put("opened", p.openedAt),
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
        )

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

/** Reglas de la estantería que deciden qué se conserva. Sin Android, para poder probarlas. */
object ShelfRules {
    private const val MAX_POSITIONS = 1000

    /** Apunta por dónde se iba en los libros que salen de la estantería. */
    fun remember(positions: Map<String, Position>, leaving: List<Book>): Map<String, Position> {
        val read = leaving.filter { it.openedAt > 0 }
        if (read.isEmpty()) return positions
        val all = positions + read.associate { Notes.keyFor(it) to Position(it.chapter, it.fraction, it.progress, it.openedAt) }
        if (all.size <= MAX_POSITIONS) return all
        return all.entries.sortedByDescending { it.value.openedAt }.take(MAX_POSITIONS).associate { it.key to it.value }
    }

    /** Un libro que vuelve sigue por donde se iba. */
    fun resume(book: Book, positions: Map<String, Position>): Book {
        val p = positions[Notes.keyFor(book)] ?: return book
        return book.copy(chapter = p.chapter, fraction = p.fraction, progress = p.progress, openedAt = p.openedAt)
    }

    /**
     * Libros de la carpeta que ya no están en ella. Si no se ha podido leer entera, ninguno: no
     * encontrar un libro no significa que se haya borrado.
     */
    fun gone(books: List<Book>, folder: String, present: Set<String>, complete: Boolean): List<Book> =
        if (!complete) emptyList() else books.filter { it.folder == folder && it.uri !in present }
}
