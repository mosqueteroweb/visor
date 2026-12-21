package com.visor.archivos.libros

import androidx.compose.ui.res.stringResource
import com.visor.archivos.R
import com.visor.archivos.core.SafeFile
import com.visor.archivos.ui.Lang

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject

/**
 * Nota de un libro: un fragmento subrayado y, si se quiere, un comentario.
 * - [start]/[end]: posición del fragmento en el texto del capítulo, en caracteres.
 * - [quote]: el fragmento tal como se seleccionó; si el libro cambia, se busca por él.
 * - [progress]: proporción del libro en la que cae, para ordenar y para la exportación.
 */
data class Note(
    val id: String,
    val chapter: Int,
    val chapterTitle: String?,
    val start: Int,
    val end: Int,
    val quote: String,
    val comment: String,
    val progress: Float,
    val createdAt: Long,
)

/**
 * Notas de los libros, un archivo por libro en `filesDir/notas`. La clave sale del título y la autoría,
 * no del archivo: si se quita un libro de la estantería y se vuelve a añadir, sus notas siguen ahí.
 */
object Notes {
    private lateinit var dir: File
    private val lock = Any()

    /** Número de notas de cada libro (por clave), para la estantería. */
    private val _counts = MutableStateFlow<Map<String, Int>>(emptyMap())
    val counts: StateFlow<Map<String, Int>> = _counts.asStateFlow()

    @Synchronized
    fun init(context: Context) {
        if (::dir.isInitialized) return
        dir = File(context.applicationContext.filesDir, "notas").apply { mkdirs() }
        _counts.value = dir.listFiles().orEmpty().map { File(dir, it.name.substringBefore(".json") + ".json") }.distinct().associate { f ->
            f.nameWithoutExtension to (SafeFile(f).peek { JSONArray(it).length() } ?: 0)
        }.filterValues { it > 0 }
    }

    fun keyFor(book: Book): String {
        val text = "notas|" + book.title.trim().lowercase(Locale.ROOT) + "|" + book.author.orEmpty().trim().lowercase(Locale.ROOT)
        return MessageDigest.getInstance("SHA-1").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }.take(16)
    }

    fun count(book: Book): Int = _counts.value[keyFor(book)] ?: 0

    /** Notas leídas y en qué estado estaba su archivo. */
    class Loaded(val notes: List<Note>, val state: SafeFile.State)

    private fun store(book: Book) = SafeFile(File(dir, keyFor(book) + ".json"))

    fun load(book: Book): Loaded = synchronized(lock) {
        val read = store(book).read { text ->
            val array = JSONArray(text)
            (0 until array.length()).mapNotNull { runCatching { noteOf(array.getJSONObject(it)) }.getOrNull() }.sortedWith(order)
        }
        Loaded(read.value.orEmpty(), read.state)
    }

    /** Avisa si el archivo de notas estaba dañado. */
    fun tellDamage(context: Context, loaded: Loaded) {
        val message = when (loaded.state) {
            SafeFile.State.RECOVERED -> R.string.notes_recovered
            SafeFile.State.LOST -> R.string.notes_lost
            else -> return
        }
        Toast.makeText(context, context.getString(message), Toast.LENGTH_LONG).show()
    }

    /** Devuelve false si no se han podido guardar (sin espacio). */
    fun save(book: Book, notes: List<Note>): Boolean = synchronized(lock) {
        val key = keyFor(book)
        if (notes.isEmpty()) {
            store(book).delete()
        } else {
            try {
                store(book).write(JSONArray().apply { notes.forEach { put(it.toJson()) } }.toString())
            } catch (e: IOException) {
                return false
            }
        }
        _counts.update { if (notes.isEmpty()) it - key else it + (key to notes.size) }
        true
    }

    val order = compareBy<Note>({ it.chapter }, { it.start })

    /** Textos del documento exportado, en el idioma de la app. */
    class Labels(
        val title: (String) -> String,
        val author: String,
        val count: String,
        val exported: String,
        val exportedWith: (String) -> String,
        val chapter: (Int) -> String,
        val around: (Int) -> String,
        val datePattern: String,
        val locale: Locale,
        val file: (String) -> String,
        val book: String,
    ) {
        companion object {
            fun from(context: Context): Labels {
                val c = Lang.strings(context)
                return Labels(
                    title = { c.getString(R.string.md_title, it) },
                    author = c.getString(R.string.md_author),
                    count = c.getString(R.string.md_notes),
                    exported = c.getString(R.string.md_exported),
                    exportedWith = { c.getString(R.string.md_with, it) },
                    chapter = { c.getString(R.string.chapter_n, it) },
                    around = { c.getString(R.string.md_around, it) },
                    datePattern = c.getString(R.string.md_date_pattern),
                    locale = c.resources.configuration.locales[0],
                    file = { c.getString(R.string.md_file, it) },
                    book = c.getString(R.string.md_book),
                )
            }
        }
    }

    /** Documento Markdown con las notas, pensado para leerlo o dárselo a otra herramienta. */
    fun markdown(book: Book, notes: List<Note>, labels: Labels): String = buildString {
        val date = SimpleDateFormat(labels.datePattern, labels.locale).format(Date())
        append("# ").append(labels.title(book.title)).append("\n\n")
        book.author?.let { append("**").append(labels.author).append(":** ").append(it).append("  \n") }
        append("**").append(labels.count).append(":** ").append(notes.size).append("  \n")
        append("**").append(labels.exported).append(":** ").append(labels.exportedWith(date)).append("\n")
        var lastChapter = -1
        notes.sortedWith(order).forEach { note ->
            if (note.chapter != lastChapter) {
                lastChapter = note.chapter
                append("\n## ").append(note.chapterTitle ?: labels.chapter(note.chapter + 1)).append("\n")
            }
            append("\n")
            note.quote.trim().lines().forEach { line -> append("> ").append(line.trim()).append("\n") }
            if (note.comment.isNotBlank()) {
                append("\n").append(note.comment.trim()).append("\n")
            }
            append("\n*").append(labels.around((note.progress * 100).roundToInt())).append("*\n")
        }
    }

    /** Comparte el documento como archivo .md (y también como texto, para las apps que solo aceptan texto). */
    fun share(context: Context, book: Book, notes: List<Note>) {
        val labels = Labels.from(context)
        val text = markdown(book, notes, labels)
        val shared = File(context.cacheDir, "compartido").apply { mkdirs() }
        val file = File(shared, fileName(book, labels))
        try {
            file.writeText(text)
        } catch (e: IOException) {
            Toast.makeText(context, context.getString(R.string.no_space), Toast.LENGTH_LONG).show()
            return
        }
        val uri = FileProvider.getUriForFile(context, context.packageName + ".archivos", file)
        val intent = Intent(Intent.ACTION_SEND)
            .setType("text/markdown")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra(Intent.EXTRA_TEXT, text)
            .putExtra(Intent.EXTRA_SUBJECT, labels.title(book.title))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        intent.clipData = ClipData.newRawUri(file.name, uri)
        runCatching { context.startActivity(Intent.createChooser(intent, Lang.strings(context).getString(R.string.export_notes))) }
    }

    fun fileName(book: Book, labels: Labels): String {
        val clean = book.title.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), " ").replace(Regex("\\s+"), " ").trim().take(80)
        return labels.file(clean.ifEmpty { labels.book })
    }

    private fun Note.toJson() = JSONObject()
        .put("id", id)
        .put("chapter", chapter)
        .put("chapterTitle", chapterTitle.orEmpty())
        .put("start", start)
        .put("end", end)
        .put("quote", quote)
        .put("comment", comment)
        .put("progress", progress.toDouble())
        .put("created", createdAt)

    private fun noteOf(o: JSONObject) = Note(
        id = o.getString("id"),
        chapter = o.getInt("chapter"),
        chapterTitle = o.optString("chapterTitle").ifEmpty { null },
        start = o.getInt("start"),
        end = o.getInt("end"),
        quote = o.getString("quote"),
        comment = o.optString("comment"),
        progress = o.optDouble("progress", 0.0).toFloat(),
        createdAt = o.optLong("created"),
    )
}

/**
 * Lo que necesitan las notas dentro del capítulo: leer la selección y poner una pequeña marca al
 * final de cada fragmento anotado. Las posiciones se cuentan sobre el texto del cuerpo, igual que
 * `Range.toString()`; las marcas no tienen texto, así que no las alteran. Como el resto, solo lo
 * ejecuta la app.
 */
const val NOTES_SCRIPT = """
(function(){
  if (window.__n) return;
  var b = document.body;
  var st = document.createElement('style');
  // El tema quita el fondo a todo («body *»): esta regla es más específica para ganarle
  st.textContent = 'html body span.visor-nota{display:inline-block;width:.72em;height:.72em;margin:0 .1em 0 .12em;vertical-align:super;' +
    'background-color:var(--visor-nota,#1F5FA8) !important;opacity:.8;-webkit-user-select:none;user-select:none;' +
    '-webkit-mask:url("data:image/svg+xml,%3Csvg xmlns=%27http://www.w3.org/2000/svg%27 viewBox=%270 0 24 24%27%3E%3Cpath d=%27M3 17.25V21h3.75L17.81 9.94l-3.75-3.75L3 17.25zM20.71 7.04a1 1 0 0 0 0-1.41l-2.34-2.34a1 1 0 0 0-1.41 0l-1.83 1.83 3.75 3.75 1.83-1.83z%27/%3E%3C/svg%3E") center/contain no-repeat;' +
    'mask:url("data:image/svg+xml,%3Csvg xmlns=%27http://www.w3.org/2000/svg%27 viewBox=%270 0 24 24%27%3E%3Cpath d=%27M3 17.25V21h3.75L17.81 9.94l-3.75-3.75L3 17.25zM20.71 7.04a1 1 0 0 0 0-1.41l-2.34-2.34a1 1 0 0 0-1.41 0l-1.83 1.83 3.75 3.75 1.83-1.83z%27/%3E%3C/svg%3E") center/contain no-repeat}' +
    // Resaltado amarillo translúcido: no toca el texto ni el color de la letra, así que no cambia la paginación
    '::highlight(visor-nota){background-color:var(--visor-resalte,rgba(255,214,0,.45))}';
  (document.head || document.documentElement).appendChild(st);
  function full(){ var r = document.createRange(); r.selectNodeContents(b); return r.toString(); }
  function offset(node, off){ var r = document.createRange(); r.setStart(b, 0); r.setEnd(node, off); return r.toString().length; }
  // Nodo de texto y desplazamiento en él para una posición del texto del cuerpo
  function locate(pos){
    var w = document.createTreeWalker(b, NodeFilter.SHOW_TEXT), n, acc = 0, last = null;
    while ((n = w.nextNode())) {
      if (pos <= acc + n.data.length) return { n: n, o: pos - acc };
      acc += n.data.length; last = n;
    }
    return last ? { n: last, o: last.data.length } : null;
  }
  window.__n = {
    capture: function(){
      var s = window.getSelection();
      if (!s || s.rangeCount === 0 || s.isCollapsed) return '';
      var r = s.getRangeAt(0);
      if (!b.contains(r.commonAncestorContainer)) return '';
      var text = s.toString().replace(/[ \t ]+/g, ' ').replace(/\s*\n\s*/g, '\n').trim();
      if (!text) return '';
      var start = offset(r.startContainer, r.startOffset), end = offset(r.endContainer, r.endOffset);
      var total = full().length;
      s.removeAllRanges();
      return JSON.stringify({ text: text, start: start, end: end, total: total });
    },
    clear: function(){ var s = window.getSelection(); if (s) s.removeAllRanges(); },
    // notes: [{id, start, end, quote}]; color: el de los enlaces del tema; dark: página de fondo oscuro
    apply: function(notes, color, dark){
      var root = document.documentElement.style;
      root.setProperty('--visor-nota', color);
      // En oscuro, amarillo más tenue: con letra clara, un fondo vivo le quitaría contraste
      root.setProperty('--visor-resalte', dark ? 'rgba(255,200,0,.28)' : 'rgba(255,214,0,.45)');
      root.setProperty('--visor-voz', dark ? 'rgba(138,180,248,.30)' : 'rgba(66,133,244,.26)');
      Array.prototype.slice.call(document.querySelectorAll('.visor-nota')).forEach(function(e){ e.remove(); });
      var text = full(), squash = function(t){ return t.replace(/\s+/g, ''); };
      var spans = [];
      notes.forEach(function(x){
        var start = x.start, end = x.end;
        // Si el libro ha cambiado, se busca el fragmento por su texto
        if (squash(text.slice(x.start, x.end)) !== squash(x.quote)) {
          var first = x.quote.split('\n')[0];
          var k = text.indexOf(first);
          if (k < 0) return;
          start = k;
          end = k + first.length;
        }
        spans.push([start, end]);
        // La marca va tras la puntuación que cierra el fragmento, no entre la palabra y el punto
        while (end < text.length && /[.,;:!?…»"”’)\]]/.test(text[end])) end++;
        var at = locate(end);
        if (!at) return;
        var m = document.createElement('span');
        m.className = 'visor-nota';
        m.id = 'visor-nota-' + x.id;
        m.setAttribute('aria-label', 'Nota');
        var rest = at.n.splitText(at.o);
        at.n.parentNode.insertBefore(m, rest);
      });
      // Las marcas están vacías, así que las posiciones del texto siguen valiendo
      if (window.CSS && CSS.highlights && window.Highlight) {
        var h = new Highlight();
        spans.forEach(function(p){
          var a = locate(p[0]), z = locate(p[1]);
          if (!a || !z) return;
          var r = document.createRange();
          try { r.setStart(a.n, a.o); r.setEnd(z.n, z.o); h.add(r); } catch (e) {}
        });
        CSS.highlights.set('visor-nota', h);
      }
      return document.querySelectorAll('.visor-nota').length;
    },
    // Marca bajo el dedo (coordenadas CSS), con margen para que sea fácil acertar
    hit: function(x, y){
      var ms = document.querySelectorAll('.visor-nota'), best = '', dist = 22;
      for (var i = 0; i < ms.length; i++) {
        var rc = ms[i].getBoundingClientRect();
        var dx = Math.max(rc.left - x, 0, x - rc.right), dy = Math.max(rc.top - y, 0, y - rc.bottom);
        var d = Math.max(dx, dy);
        if (d < dist) { dist = d; best = ms[i].id.replace('visor-nota-', ''); }
      }
      return best;
    },
    // En vertical continuo, deja la marca a la vista
    reveal: function(id){
      var e = document.getElementById('visor-nota-' + id);
      if (!e) return;
      var rc = e.getBoundingClientRect();
      window.scrollBy(0, rc.top - window.innerHeight * 0.35);
    }
  };
})();
"""

/** Icono de nota (lápiz), dibujado como los de la voz para no cargar la biblioteca completa. */
val NoteIcon = icon(
    "Notas",
    "M3,17.25V21h3.75L17.81,9.94l-3.75,-3.75L3,17.25zM20.71,7.04c0.39,-0.39 0.39,-1.02 0,-1.41l-2.34,-2.34c-0.39,-0.39 -1.02,-0.39 -1.41,0l-1.83,1.83 3.75,3.75 1.83,-1.83z",
)

/** Nota recién seleccionada o que se está editando. */
class NoteDraft(val note: Note, val isNew: Boolean)

/** Diálogo para guardar una nota nueva o cambiar el comentario de una existente. */
@Composable
fun NoteDialog(draft: NoteDraft, onSave: (Note) -> Unit, onDelete: (Note) -> Unit, onDismiss: () -> Unit) {
    var comment by remember(draft) { mutableStateOf(draft.note.comment) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (draft.isNew) R.string.save_note else R.string.note)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    stringResource(R.string.quoted, draft.note.quote),
                    style = MaterialTheme.typography.bodyMedium,
                    fontStyle = FontStyle.Italic,
                    maxLines = 8,
                    overflow = TextOverflow.Ellipsis,
                )
                OutlinedTextField(
                    value = comment,
                    onValueChange = { comment = it },
                    label = { Text(stringResource(R.string.comment_optional)) },
                    minLines = 2,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                )
            }
        },
        confirmButton = { TextButton(onClick = { onSave(draft.note.copy(comment = comment.trim())) }) { Text(stringResource(R.string.save)) } },
        dismissButton = {
            Row {
                if (!draft.isNew) TextButton(onClick = { onDelete(draft.note) }) { Text(stringResource(R.string.delete)) }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
            }
        },
    )
}

/** Lista de notas del libro, dentro de la hoja inferior del lector. */
@Composable
fun NotesList(
    notes: List<Note>,
    deleted: Note?,
    onOpen: (Note) -> Unit,
    onEdit: (Note) -> Unit,
    onDelete: (Note) -> Unit,
    onUndo: () -> Unit,
    onExport: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, bottom = 4.dp)) {
        Text(stringResource(R.string.notes), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        if (notes.isNotEmpty()) {
            OutlinedButton(onClick = onExport) {
                Icon(Icons.Filled.Share, null, modifier = Modifier.padding(end = 8.dp).width(18.dp))
                Text(stringResource(R.string.export_md))
            }
        }
    }
    if (deleted != null) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
            Text(stringResource(R.string.note_deleted), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = onUndo) { Text(stringResource(R.string.undo)) }
        }
    }
    if (notes.isEmpty()) {
        Text(
            stringResource(R.string.no_notes),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp).navigationBarsPadding(),
        )
        return
    }
    LazyColumn(Modifier.navigationBarsPadding()) {
        itemsIndexed(notes, key = { _, it -> it.id }) { i, note ->
            val header = i == 0 || notes[i - 1].chapter != note.chapter
            Column {
                if (header) {
                    HorizontalDivider()
                    Text(
                        note.chapterTitle ?: stringResource(R.string.chapter_n, note.chapter + 1),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 12.dp),
                    )
                }
                NoteRow(note, onOpen = { onOpen(note) }, onEdit = { onEdit(note) }, onDelete = { onDelete(note) })
            }
        }
    }
}

@Composable
private fun NoteRow(note: Note, onOpen: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().clickable(onClickLabel = stringResource(R.string.go_to_note), onClick = onOpen).padding(start = 24.dp, top = 8.dp, bottom = 8.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.quoted, note.quote), style = MaterialTheme.typography.bodyMedium, fontStyle = FontStyle.Italic, maxLines = 4, overflow = TextOverflow.Ellipsis)
            if (note.comment.isNotBlank()) {
                Text(note.comment, style = MaterialTheme.typography.bodyMedium, maxLines = 4, overflow = TextOverflow.Ellipsis)
            }
            Text(
                stringResource(R.string.percent_of_book, (note.progress * 100).roundToInt()),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, stringResource(R.string.note_options)) }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text(stringResource(if (note.comment.isBlank()) R.string.add_comment else R.string.edit_comment)) }, onClick = {
                    menu = false
                    onEdit()
                })
                DropdownMenuItem(text = { Text(stringResource(R.string.delete)) }, onClick = {
                    menu = false
                    onDelete()
                })
            }
        }
    }
}
