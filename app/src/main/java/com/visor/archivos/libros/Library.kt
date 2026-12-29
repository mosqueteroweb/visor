package com.visor.archivos.libros

import com.visor.archivos.R
import com.visor.archivos.ui.Lang

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import com.visor.archivos.core.Epub
import com.visor.archivos.core.EpubException
import com.visor.archivos.core.EpubFile
import com.visor.archivos.core.EpubMeta
import com.visor.archivos.core.EpubScanner
import com.visor.archivos.core.SafeFile
import com.visor.archivos.core.Streams
import com.visor.archivos.core.TooLargeException
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.security.MessageDigest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Libro de la estantería.
 * - [uri]: documento original (con permiso duradero) o, si [copy], la copia guardada dentro de la app.
 * - [folder]: carpeta analizada de la que procede, si es el caso.
 * - [chapter]/[fraction]: por dónde se iba; [progress]: proporción leída del libro entero.
 * - [read]: leído, porque se llegó al final o porque se marcó a mano.
 */
data class Book(
    val id: String,
    val uri: String,
    val title: String,
    val author: String?,
    val cover: String?,
    val size: Long,
    val folder: String?,
    val copy: Boolean,
    val chapter: Int = 0,
    val fraction: Float = 0f,
    val progress: Float = 0f,
    val addedAt: Long,
    val openedAt: Long = 0,
    val read: Boolean = false,
    val favorite: Boolean = false,
)

/** Carpeta analizada. [excluded]: libros que se quitaron a mano y no deben volver al reanalizar. */
data class Folder(val uri: String, val name: String, val excluded: Set<String> = emptySet())

data class ScanState(val folder: String, val done: Int, val total: Int)

class AddResult(val book: Book, val isNew: Boolean)

object Library {
    private lateinit var app: Context
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val addLock = Mutex()
    private val scanLock = Mutex()
    private val saveLock = Any()

    private val _books = MutableStateFlow<List<Book>>(emptyList())
    val books: StateFlow<List<Book>> = _books.asStateFlow()
    private val _folders = MutableStateFlow<List<Folder>>(emptyList())
    val folders: StateFlow<List<Folder>> = _folders.asStateFlow()
    private val _scan = MutableStateFlow<ScanState?>(null)
    val scan: StateFlow<ScanState?> = _scan.asStateFlow()
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages

    /** Aviso importante que espera a que haya una pantalla para enseñarlo (datos dañados o sin guardar). */
    private val _notice = MutableStateFlow<String?>(null)
    val notice: StateFlow<String?> = _notice.asStateFlow()

    /** Punto de lectura de los libros que han salido de la estantería, por si vuelven. */
    private val positions = MutableStateFlow<Map<String, Position>>(emptyMap())

    private val store by lazy { SafeFile(File(app.filesDir, "biblioteca.json")) }
    private var saveFailed = false
    private val copiesDir get() = File(app.filesDir, "libros").apply { mkdirs() }
    private val coversDir get() = File(app.filesDir, "portadas").apply { mkdirs() }
    private val readingDir get() = File(app.cacheDir, "lectura").apply { mkdirs() }

    @Synchronized
    fun init(context: Context) {
        if (::app.isInitialized) return
        app = context.applicationContext
        Notes.init(app)
        val readable = load()
        scope.launch { runCatching { if (readable) deleteOrphans() else rescueCopies() } }
    }

    fun noticeShown() {
        _notice.value = null
    }

    fun get(id: String): Book? = _books.value.firstOrNull { it.id == id }

    /** Mensaje para el usuario a partir de un error al añadir o abrir un libro. */
    fun describe(e: Throwable): String = text(
        when (e) {
            is EpubException -> e.textRes
            is TooLargeException -> R.string.book_too_large
            is SecurityException -> R.string.book_no_permission
            is FileNotFoundException -> R.string.err_not_found
            is OutOfMemoryError -> R.string.book_out_of_memory
            else -> R.string.book_damaged
        },
    )

    /** Texto en el idioma de la app (la biblioteca no tiene una pantalla a mano). */
    private fun text(id: Int, vararg args: Any): String = Lang.strings(app).getString(id, *args)

    /** Desde el selector de la estantería: añade y avisa del resultado. */
    fun addBook(uri: Uri) {
        scope.launch {
            try {
                val result = addDocument(uri, null)
                _messages.tryEmit(text(if (result.isNew) R.string.book_added else R.string.book_already, result.book.title))
            } catch (e: Exception) {
                _messages.tryEmit(describe(e))
            }
        }
    }

    /**
     * Añade un libro suelto. Si Android deja conservar el permiso de lectura, se guarda la referencia;
     * si no (lo normal al abrir desde otra app), se guarda una copia dentro de la app.
     */
    suspend fun addDocument(uri: Uri, name: String?): AddResult = withContext(Dispatchers.IO) {
        _books.value.firstOrNull { it.uri == uri.toString() }?.let { return@withContext AddResult(it, false) }
        val resolver = app.contentResolver
        if (uri.scheme == "content") {
            runCatching { resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        }
        val persisted = resolver.persistedUriPermissions.any { it.uri == uri && it.isReadPermission }

        if (persisted) {
            val meta = try {
                readMeta(uri)
            } catch (e: Exception) {
                release(uri)
                throw e
            }
            if (meta.drm) {
                release(uri)
                throw EpubException(Epub.DRM_MESSAGE)
            }
            val size = querySize(uri)
            addLock.withLock {
                duplicateOf(meta, size)?.let {
                    release(uri)
                    return@withLock AddResult(it, false)
                }
                val book = newBook(hash(uri.toString()), uri.toString(), meta, size, null, false, name ?: queryName(uri))
                append(book)
                AddResult(book, true)
            }
        } else {
            val incoming = File(copiesDir, "entrando-${System.nanoTime()}.epub")
            try {
                (resolver.openInputStream(uri) ?: throw FileNotFoundException()).use { Streams.copyToFile(it, incoming) }
                val meta = EpubFile.open(incoming).use { it.meta() }
                if (meta.drm) throw EpubException(Epub.DRM_MESSAGE)
                val size = incoming.length()
                addLock.withLock {
                    duplicateOf(meta, size)?.let { return@withLock AddResult(it, false) }
                    val id = hash("copia|${meta.pkg.title}|${meta.pkg.author}|$size")
                    val target = File(copiesDir, "$id.epub")
                    target.delete()
                    if (!incoming.renameTo(target)) throw FileNotFoundException()
                    val book = newBook(id, Uri.fromFile(target).toString(), meta, size, null, true, name)
                    append(book)
                    AddResult(book, true)
                }
            } finally {
                incoming.delete()
            }
        }
    }

    fun addFolder(tree: Uri) {
        scope.launch {
            runCatching { app.contentResolver.takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            val existing = _folders.value.firstOrNull { it.uri == tree.toString() }
            val folder = existing ?: Folder(tree.toString(), folderName(tree)).also { f ->
                _folders.update { it + f }
                save()
            }
            scanFolder(folder.uri)
        }
    }

    fun rescanAll() {
        scope.launch { _folders.value.map { it.uri }.forEach { scanFolder(it) } }
    }

    // Libros quitados que todavía se pueden recuperar con «Deshacer»
    private val removed = HashMap<String, Book>()

    /**
     * Quita el libro de la estantería, pero conserva sus archivos hasta [confirmRemoval] por si se deshace.
     * Nunca borra el archivo original; al confirmar sí la copia propia y la portada.
     */
    fun remove(id: String): Book? {
        val book = get(id) ?: return null
        synchronized(removed) { removed[id] = book }
        positions.update { ShelfRules.remember(it, listOf(book)) }
        _books.update { list -> list.filterNot { it.id == id } }
        if (book.folder != null) {
            _folders.update { list -> list.map { if (it.uri == book.folder) it.copy(excluded = it.excluded + book.uri) else it } }
        }
        scope.launch { save() }
        return book
    }

    fun undoRemove(id: String) {
        val book = synchronized(removed) { removed.remove(id) } ?: return
        if (book.folder != null) {
            _folders.update { list -> list.map { if (it.uri == book.folder) it.copy(excluded = it.excluded - book.uri) else it } }
        }
        _books.update { list -> if (list.any { it.id == id }) list else list + book }
        scope.launch { save() }
    }

    fun confirmRemoval(id: String) {
        val book = synchronized(removed) { removed.remove(id) } ?: return
        if (book.folder == null && !book.copy) release(Uri.parse(book.uri))
        deleteFiles(book)
    }

    /** Con la estantería perdida, vuelve a poner en ella los libros guardados dentro de la app. */
    private suspend fun rescueCopies() {
        copiesDir.listFiles { f -> f.extension == "epub" && !f.name.startsWith("entrando-") }.orEmpty().forEach { file ->
            runCatching {
                val meta = EpubFile.open(file).use { it.meta() }
                addLock.withLock {
                    val id = file.nameWithoutExtension
                    if (get(id) == null) append(newBook(id, Uri.fromFile(file).toString(), meta, file.length(), null, true, null))
                }
            }
        }
    }

    /** Borra copias y portadas que ya no pertenecen a ningún libro (p. ej. si la app se cerró antes de confirmar). */
    private fun deleteOrphans() {
        val keep = _books.value.flatMap { b -> listOfNotNull(b.cover, if (b.copy) Uri.parse(b.uri).path else null) }.toHashSet()
        // Solo lo que lleva un rato sin tocarse: lo reciente puede ser un libro que se está añadiendo ahora
        val old = System.currentTimeMillis() - 10 * 60 * 1000
        (copiesDir.listFiles()?.toList().orEmpty() + coversDir.listFiles()?.toList().orEmpty())
            .forEach { if (it.absolutePath !in keep && it.lastModified() < old) it.delete() }
    }

    /**
     * Quita la carpeta y todos sus libros de la estantería (los archivos se quedan donde están).
     * Se recuerda por dónde se iba en cada uno, por si se vuelve a añadir.
     */
    fun removeFolder(uri: String) {
        val gone = _books.value.filter { it.folder == uri }
        positions.update { ShelfRules.remember(it, gone) }
        gone.forEach(::deleteFiles)
        _books.update { list -> list.filterNot { it.folder == uri } }
        _folders.update { list -> list.filterNot { it.uri == uri } }
        release(Uri.parse(uri))
        scope.launch { save() }
    }

    fun savePosition(id: String, chapter: Int, fraction: Float, progress: Float) {
        val now = System.currentTimeMillis()
        _books.update { list ->
            list.map { if (it.id == id) ShelfRules.moveTo(it, chapter, fraction, progress, now) else it }
        }
        scope.launch { save() }
    }

    fun setRead(id: String, read: Boolean) = change(id) { it.copy(read = read) }

    fun setFavorite(id: String, favorite: Boolean) = change(id) { it.copy(favorite = favorite) }

    private fun change(id: String, edit: (Book) -> Book) {
        _books.update { list -> list.map { if (it.id == id) edit(it) else it } }
        scope.launch { save() }
    }

    /** Archivo local con acceso aleatorio para leer el libro. Solo se guarda en caché el último abierto. */
    suspend fun localFile(book: Book): File = withContext(Dispatchers.IO) {
        val uri = Uri.parse(book.uri)
        if (book.copy) {
            val file = File(uri.path ?: throw FileNotFoundException())
            if (!file.exists()) throw FileNotFoundException()
            return@withContext file
        }
        val target = File(readingDir, "${book.id}.epub")
        if (!(target.exists() && book.size > 0 && target.length() == book.size)) {
            val partial = File(readingDir, "${book.id}.parcial")
            (app.contentResolver.openInputStream(uri) ?: throw FileNotFoundException()).use { Streams.copyToFile(it, partial) }
            target.delete()
            partial.renameTo(target)
        }
        readingDir.listFiles()?.filter { it != target }?.forEach { it.delete() }
        target
    }

    private suspend fun scanFolder(folderUri: String) = scanLock.withLock {
        val folder = _folders.value.firstOrNull { it.uri == folderUri } ?: return@withLock
        val tree = Uri.parse(folder.uri)
        _scan.value = ScanState(folder.name, 0, 0)
        try {
            val listing = listEpubs(tree)
            if (listing == null) {
                _messages.tryEmit(text(R.string.scan_unavailable, folder.name))
                return@withLock
            }
            // De más antiguo a más reciente: el último en entrar es el primero de «Últimos añadidos»
            val found = listing.items.sortedBy { it.modified }
            // Antes de añadir: un libro cambiado de sitio sale con la dirección vieja y entra con la nueva
            val gone = ShelfRules.gone(_books.value, folder.uri, found.map { it.uri.toString() }.toHashSet(), listing.complete)
            if (gone.isNotEmpty()) {
                positions.update { ShelfRules.remember(it, gone) }
                gone.forEach(::deleteFiles)
                val ids = gone.map { it.id }.toHashSet()
                _books.update { list -> list.filterNot { it.id in ids } }
                save()
            }
            var added = 0
            var drm = 0
            var failed = 0
            found.forEachIndexed { i, item ->
                _scan.value = ScanState(folder.name, i, found.size)
                val key = item.uri.toString()
                val excluded = _folders.value.firstOrNull { it.uri == folder.uri }?.excluded.orEmpty()
                if (key in excluded || _books.value.any { it.uri == key }) return@forEachIndexed
                try {
                    val meta = readMeta(item.uri)
                    if (meta.drm) {
                        drm++
                        return@forEachIndexed
                    }
                    addLock.withLock {
                        if (duplicateOf(meta, item.size) == null) {
                            append(newBook(hash(key), key, meta, item.size, folder.uri, false, item.name))
                            added++
                        }
                    }
                } catch (e: Exception) {
                    failed++
                }
            }
            val parts = buildList {
                val res = Lang.strings(app).resources
                add(if (added == 0) text(R.string.scan_no_new) else res.getQuantityString(R.plurals.scan_new, added, added))
                if (drm > 0) add(text(R.string.scan_drm, drm))
                if (failed > 0) add(text(R.string.scan_failed, failed))
                if (gone.isNotEmpty()) add(text(R.string.scan_gone, gone.size))
                if (!listing.complete) add(text(R.string.scan_incomplete))
            }
            _messages.tryEmit(text(R.string.scan_result, folder.name, parts.joinToString(", ")))
        } catch (e: SecurityException) {
            _messages.tryEmit(text(R.string.scan_no_permission, folder.name))
        } catch (e: Exception) {
            _messages.tryEmit(text(R.string.scan_error, folder.name))
        } finally {
            _scan.value = null
        }
    }

    private class Found(val uri: Uri, val name: String, val size: Long, val modified: Long)

    /** [complete]: se han podido leer todas las subcarpetas. */
    private class Listing(val items: List<Found>, val complete: Boolean)

    /** ¿Está ahí la carpeta? Puede faltar un rato: tarjeta sin montar, disco USB, nube sin conexión. */
    private fun isAvailable(tree: Uri): Boolean = try {
        val root = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        app.contentResolver.query(root, arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID), null, null, null)
            ?.use { it.moveToFirst() } == true
    } catch (e: SecurityException) {
        throw e
    } catch (e: Exception) {
        false
    }

    /** Todos los .epub de la carpeta y sus subcarpetas (salvo las ocultas); null si no está disponible. */
    private fun listEpubs(tree: Uri): Listing? {
        if (!isAvailable(tree)) return null
        val out = ArrayList<Found>()
        var complete = true
        val pending = ArrayDeque<Pair<String, Int>>()
        pending.add(DocumentsContract.getTreeDocumentId(tree) to 0)
        val columns = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
        )
        while (pending.isNotEmpty()) {
            val (docId, depth) = pending.removeFirst()
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, docId)
            val cursor = app.contentResolver.query(children, columns, null, null, null)
            if (cursor == null) complete = false
            cursor?.use { c ->
                // Los almacenes en la nube entregan primero lo que tienen y siguen cargando
                val extras = c.extras
                if (extras != null && (extras.getBoolean(DocumentsContract.EXTRA_LOADING) || extras.getString(DocumentsContract.EXTRA_ERROR) != null)) {
                    complete = false
                }
                while (c.moveToNext()) {
                    val id = c.getString(0) ?: continue
                    val name = c.getString(1).orEmpty()
                    val mime = c.getString(2).orEmpty()
                    val size = if (c.isNull(3)) -1L else c.getLong(3)
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                        if (depth < 8 && !name.startsWith(".")) pending.add(id to depth + 1)
                    } else if (name.endsWith(".epub", ignoreCase = true) || mime == "application/epub+zip") {
                        out += Found(DocumentsContract.buildDocumentUriUsingTree(tree, id), name, size, if (c.isNull(4)) 0 else c.getLong(4))
                    }
                }
            }
        }
        // Pudo desaparecer mientras se leía
        return if (isAvailable(tree)) Listing(out, complete) else null
    }

    private fun readMeta(uri: Uri): EpubMeta = try {
        EpubScanner.read { app.contentResolver.openInputStream(uri) ?: throw FileNotFoundException() }
    } catch (e: SecurityException) {
        throw e
    } catch (e: FileNotFoundException) {
        throw e
    } catch (e: Exception) {
        // Algunos ZIP no se pueden leer en flujo: se copian y se abren con acceso aleatorio
        val temp = File.createTempFile("analisis", ".epub", app.cacheDir)
        try {
            (app.contentResolver.openInputStream(uri) ?: throw FileNotFoundException()).use { Streams.copyToFile(it, temp) }
            EpubFile.open(temp).use { it.meta() }
        } finally {
            temp.delete()
        }
    }

    private fun duplicateOf(meta: EpubMeta, size: Long): Book? {
        if (size <= 0) return null
        val title = meta.pkg.title ?: return null
        return _books.value.firstOrNull { it.size == size && it.title == title && it.author == meta.pkg.author }
    }

    private fun newBook(id: String, uri: String, meta: EpubMeta, size: Long, folder: String?, copy: Boolean, name: String?): Book =
        Book(
            id = id,
            uri = uri,
            title = meta.pkg.title?.takeIf { it.isNotBlank() }
                ?: name?.substringBeforeLast('.')?.takeIf { it.isNotBlank() }
                ?: text(R.string.untitled),
            author = meta.pkg.author?.takeIf { it.isNotBlank() },
            cover = saveCover(id, meta.cover),
            size = size,
            folder = folder,
            copy = copy,
            addedAt = System.currentTimeMillis(),
        ).let { ShelfRules.resume(it, positions.value) }

    private fun append(book: Book) {
        _books.update { it + book }
        positions.update { it - Notes.keyFor(book) }
        save()
    }

    /** Miniatura de la portada, reducida para no cargar imágenes enormes en la estantería. */
    private fun saveCover(id: String, bytes: ByteArray?): String? {
        bytes ?: return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0) return null
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= 360) sample *= 2
            val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
                ?: return null
            val file = File(coversDir, "$id.jpg")
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) }
            bitmap.recycle()
            file.absolutePath
        }.getOrNull()
    }

    private fun deleteFiles(book: Book) {
        book.cover?.let { File(it).delete() }
        if (book.copy) Uri.parse(book.uri).path?.let { File(it).delete() }
        File(readingDir, "${book.id}.epub").delete()
    }

    private fun release(uri: Uri) {
        runCatching { app.contentResolver.releasePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
    }

    private fun querySize(uri: Uri): Long = runCatching {
        app.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else -1L
        }
    }.getOrNull() ?: -1L

    private fun queryName(uri: Uri): String? = runCatching {
        app.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()

    private fun folderName(tree: Uri): String = runCatching {
        val doc = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        app.contentResolver.query(doc, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull() ?: tree.lastPathSegment?.substringAfterLast(':')?.ifEmpty { null } ?: text(R.string.folder)

    private fun hash(text: String): String =
        MessageDigest.getInstance("SHA-1").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }.take(16)

    /** Si no se puede escribir (sin espacio), la app sigue y lo avisa: se reintenta en el siguiente cambio. */
    private fun save() = synchronized(saveLock) {
        try {
            store.write(ShelfData(_books.value, _folders.value, positions.value).toJson())
            saveFailed = false
        } catch (e: IOException) {
            if (!saveFailed) _notice.value = text(R.string.shelf_save_failed)
            saveFailed = true
        }
    }

    /** Devuelve false si había una estantería y no se ha podido leer ni la copia. */
    private fun load(): Boolean {
        val read = store.read(ShelfData::parse)
        read.value?.let {
            _books.value = it.books
            _folders.value = it.folders
            positions.value = it.positions
        }
        when (read.state) {
            SafeFile.State.RECOVERED -> _notice.value = text(R.string.shelf_recovered)
            SafeFile.State.LOST -> _notice.value = text(R.string.shelf_lost)
            else -> Unit
        }
        return read.state != SafeFile.State.LOST
    }
}
