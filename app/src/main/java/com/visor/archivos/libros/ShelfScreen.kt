package com.visor.archivos.libros

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.visor.archivos.R
import com.visor.archivos.ui.largeTextFactor
import com.visor.archivos.viewers.CenteredMessage
import java.io.File
import kotlin.math.roundToInt

enum class ShelfSort(val label: Int) { ADDED(R.string.sort_added), RECENT(R.string.sort_recent), TITLE(R.string.sort_title), AUTHOR(R.string.sort_author) }

/** Búsqueda y orden de la estantería, compartidos entre la barra superior y la lista. */
@Stable
class ShelfUi(context: Context) {
    private val prefs = context.getSharedPreferences("inicio", Context.MODE_PRIVATE)
    var searching by mutableStateOf(false)
    var query by mutableStateOf("")
    var sort by mutableStateOf(ShelfSort.entries.firstOrNull { it.name == prefs.getString("ordenLibros", null) } ?: ShelfSort.ADDED)
        private set

    fun sortBy(value: ShelfSort) {
        sort = value
        prefs.edit().putString("ordenLibros", value.name).apply()
    }

    fun closeSearch() {
        searching = false
        query = ""
    }
}

/** Estantería: los libros abiertos y los de las carpetas añadidas. [onRemoved] y [onFavorite] permiten ofrecer «Deshacer». */
@Composable
fun ShelfContent(padding: PaddingValues, ui: ShelfUi, onRemoved: (Book) -> Unit, onFavorite: (Book) -> Unit) {
    val context = LocalContext.current
    val books by Library.books.collectAsState()
    val scan by Library.scan.collectAsState()
    val noteCounts by Notes.counts.collectAsState()
    val sorted = remember(books, ui.sort, ui.query) {
        val query = ui.query.trim()
        val shown = if (query.isEmpty()) books else books.filter { it.title.contains(query, true) || it.author?.contains(query, true) == true }
        ShelfRules.sorted(shown, ui.sort)
    }

    val reading = remember(books) { ShelfRules.reading(books) }
    fun exportNotes(book: Book) {
        val loaded = Notes.load(book)
        Notes.tellDamage(context, loaded)
        if (loaded.notes.isNotEmpty()) Notes.share(context, book, loaded.notes)
    }

    Column(Modifier.fillMaxSize().padding(padding)) {
        if (ui.searching) {
            val focus = remember { FocusRequester() }
            LaunchedEffect(Unit) { focus.requestFocus() }
            OutlinedTextField(
                value = ui.query,
                onValueChange = { ui.query = it },
                placeholder = { Text(stringResource(R.string.shelf_search_hint)) },
                singleLine = true,
                trailingIcon = { IconButton(onClick = ui::closeSearch) { Icon(Icons.Filled.Close, stringResource(R.string.close_search)) } },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp).focusRequester(focus),
            )
        }
        scan?.let { s ->
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text(
                    if (s.total > 0) stringResource(R.string.scan_progress, s.folder, s.done, s.total) else stringResource(R.string.scan_searching, s.folder),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (s.total > 0) {
                    LinearProgressIndicator(progress = { s.done.toFloat() / s.total }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
                } else {
                    LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 6.dp))
                }
            }
        }
        if (sorted.isEmpty() && books.isNotEmpty()) {
            CenteredMessage(stringResource(R.string.shelf_no_match), stringResource(R.string.shelf_no_match_detail))
        } else if (sorted.isEmpty()) {
            if (scan == null) {
                CenteredMessage(
                    title = stringResource(R.string.shelf_empty),
                    detail = stringResource(R.string.shelf_empty_detail),
                )
            }
        } else {
            val grid = rememberLazyGridState()
            val shownOrder = remember { arrayOf(sorted) }
            SideEffect {
                val old = shownOrder[0]
                shownOrder[0] = sorted
                if (old !== sorted) Snapshot.withoutReadObservation {
                    // La cuadrícula sigue al libro que tenía arriba. Estando al principio, un favorito nuevo quedaría
                    // escondido encima; y si el que cambia de sitio es ese mismo, se iría detrás de él
                    val index = grid.firstVisibleItemIndex
                    val offset = grid.firstVisibleItemScrollOffset
                    val first = grid.layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }?.key
                    val moved = old.firstOrNull { it.id == first }?.favorite != sorted.firstOrNull { it.id == first }?.favorite
                    if (moved || (index == 0 && offset == 0)) grid.requestScrollToItem(index, offset)
                }
            }
            LazyVerticalGrid(
                state = grid,
                columns = GridCells.Adaptive(minSize = 112.dp * largeTextFactor()),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 96.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                // Al buscar solo se ven los que coinciden
                if (reading != null && ui.query.isBlank()) {
                    item(key = "seguir", span = { GridItemSpan(maxLineSpan) }) {
                        ReadingCard(
                            reading,
                            noteCounts[Notes.keyFor(reading)] ?: 0,
                            onExportNotes = { exportNotes(reading) },
                            onOpen = { ReaderActivity.start(context, reading.id) },
                            onFavorite = { onFavorite(reading) },
                            onRemove = { Library.remove(reading.id)?.let(onRemoved) },
                        )
                    }
                }
                items(sorted, key = { it.id }) { book ->
                    val notes = noteCounts[Notes.keyFor(book)] ?: 0
                    BookCard(
                        book,
                        notes,
                        onExportNotes = { exportNotes(book) },
                        onOpen = { ReaderActivity.start(context, book.id) },
                        onFavorite = { onFavorite(book) },
                        onRemove = { Library.remove(book.id)?.let(onRemoved) },
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        }
    }
}

@Composable
fun ShelfAddButton() {
    var menu by remember { mutableStateOf(false) }
    val bookPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) Library.addBook(uri)
    }
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) Library.addFolder(uri)
    }
    Box {
        ExtendedFloatingActionButton(
            onClick = { menu = true },
            icon = { Icon(Icons.Filled.Add, stringResource(R.string.add)) },
            text = { Text(stringResource(R.string.add)) },
        )
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.add_book)) },
                onClick = {
                    menu = false
                    // Algunos gestores de archivos no marcan los ePub con su tipo y saldrían en gris
                    bookPicker.launch(arrayOf("application/epub+zip", "application/octet-stream", "application/zip"))
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.add_folder)) },
                onClick = {
                    menu = false
                    folderPicker.launch(null)
                },
            )
        }
    }
}

/** Acciones de la barra superior en la pestaña de libros. */
@Composable
fun ShelfActions(ui: ShelfUi) {
    val folders by Library.folders.collectAsState()
    val books by Library.books.collectAsState()
    var menu by remember { mutableStateOf(false) }
    var showFolders by remember { mutableStateOf(false) }
    if (books.isEmpty() && folders.isEmpty()) return

    IconButton(onClick = { ui.searching = true }) { Icon(Icons.Filled.Search, stringResource(R.string.search_books)) }
    IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, stringResource(R.string.more_options)) }
    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
        ShelfSort.entries.forEach { option ->
            DropdownMenuItem(
                text = { Text((if (ui.sort == option) "✓ " else "     ") + stringResource(R.string.sort_by, stringResource(option.label))) },
                onClick = {
                    menu = false
                    ui.sortBy(option)
                },
            )
        }
        if (folders.isNotEmpty()) HorizontalDivider()
        if (folders.isNotEmpty()) DropdownMenuItem(
            text = { Text(stringResource(R.string.rescan_folders)) },
            onClick = {
                menu = false
                Library.rescanAll()
            },
        )
        if (folders.isNotEmpty()) DropdownMenuItem(
            text = { Text(stringResource(R.string.folders_menu)) },
            onClick = {
                menu = false
                showFolders = true
            },
        )
    }
    if (showFolders) FoldersDialog(folders, onDismiss = { showFolders = false })
}

@Composable
private fun FoldersDialog(folders: List<Folder>, onDismiss: () -> Unit) {
    val books by Library.books.collectAsState()
    // Sin carpetas esta ventana desaparece: hay que cerrarla ya, o volvería sola al añadir otra
    fun remove(folder: Folder) {
        if (folders.size <= 1) onDismiss()
        Library.removeFolder(folder.uri)
    }
    // Salen varios libros de golpe: se pregunta antes
    var removing by remember { mutableStateOf<Folder?>(null) }
    removing?.let { folder ->
        val count = books.count { it.folder == folder.uri }
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text(stringResource(R.string.remove_folder_q, folder.name)) },
            text = { Text(pluralStringResource(R.plurals.remove_folder_detail, count, count)) },
            confirmButton = {
                TextButton(onClick = {
                    removing = null
                    remove(folder)
                }) { Text(stringResource(R.string.remove_folder)) }
            },
            dismissButton = { TextButton(onClick = { removing = null }) { Text(stringResource(R.string.cancel)) } },
        )
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.folders)) },
        text = {
            Column {
                Text(
                    stringResource(R.string.folders_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                folders.forEach { folder ->
                    val count = books.count { it.folder == folder.uri }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(folder.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                pluralStringResource(R.plurals.books_count, count, count),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { if (books.any { it.folder == folder.uri }) removing = folder else remove(folder) }) { Icon(Icons.Filled.Close, stringResource(R.string.remove_item, folder.name)) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
    )
}

/** El libro que se está leyendo, siempre a mano al principio de la estantería sea cual sea su orden. */
@Composable
private fun ReadingCard(book: Book, notes: Int, onExportNotes: () -> Unit, onOpen: () -> Unit, onFavorite: () -> Unit, onRemove: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .combinedClickable(onClick = onOpen, onLongClick = { menu = true }, onLongClickLabel = stringResource(R.string.options))
            .padding(start = 12.dp, top = 12.dp, bottom = 12.dp),
    ) {
        if (book.cover != null) {
            AsyncImage(
                model = File(book.cover),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.padding(end = 12.dp).size(width = 56.dp, height = 84.dp).clip(RoundedCornerShape(6.dp)),
            )
        }
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.continue_reading), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            Text(book.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            book.author?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                LinearProgressIndicator(
                    progress = { book.progress },
                    gapSize = 0.dp,
                    drawStopIndicator = {},
                    modifier = Modifier.weight(1f).height(4.dp),
                )
                Text(
                    progressLabel(book).orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, stringResource(R.string.options_of, book.title)) }
            BookMenu(book, notes, menu, onDismiss = { menu = false }, onExportNotes, onRemove, onFavorite)
        }
    }
}

@Composable
private fun BookCard(
    book: Book,
    notes: Int,
    onExportNotes: () -> Unit,
    onOpen: () -> Unit,
    onFavorite: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var menu by remember { mutableStateOf(false) }
    Box(modifier) {
        Column(
            Modifier
                .clip(RoundedCornerShape(12.dp))
                .combinedClickable(onClick = onOpen, onLongClick = { menu = true }, onLongClickLabel = stringResource(R.string.options))
                .padding(4.dp),
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(2f / 3f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.secondaryContainer),
            ) {
                if (book.cover != null) {
                    AsyncImage(
                        model = File(book.cover),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    // Empieza por debajo del corazón y del botón de opciones y acaba por encima de la marca de leído
                    Text(
                        book.title,
                        style = MaterialTheme.typography.titleSmall.copy(hyphens = Hyphens.Auto, lineBreak = LineBreak.Paragraph),
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        maxLines = 6,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 10.dp, end = 10.dp, top = 40.dp, bottom = if (book.read) 40.dp else 10.dp),
                    )
                }
                // Opciones a la vista, además de la pulsación larga
                IconButton(
                    onClick = { menu = true },
                    colors = IconButtonDefaults.iconButtonColors(containerColor = Color.Black.copy(alpha = 0.45f), contentColor = Color.White),
                    modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(32.dp),
                ) {
                    Icon(Icons.Filled.MoreVert, stringResource(R.string.options_of, book.title), modifier = Modifier.size(18.dp))
                }
                // Sin marcar es tan discreto como el botón de opciones; marcado, destaca
                IconToggleButton(
                    checked = book.favorite,
                    onCheckedChange = { onFavorite() },
                    colors = IconButtonDefaults.iconToggleButtonColors(
                        containerColor = Color.Black.copy(alpha = 0.45f),
                        contentColor = Color.White,
                        checkedContainerColor = Color.White,
                        checkedContentColor = FavoriteRed,
                    ),
                    modifier = Modifier.align(Alignment.TopStart).padding(4.dp).size(32.dp),
                ) {
                    Icon(
                        if (book.favorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                        stringResource(R.string.favorite_of, book.title),
                        modifier = Modifier.size(if (book.favorite) 20.dp else 18.dp),
                    )
                }
                // El texto de debajo ya dice «Leído»
                if (book.read) {
                    ReadBadge(Modifier.align(Alignment.BottomEnd))
                } else if (book.progress > 0f) {
                    LinearProgressIndicator(
                        progress = { book.progress },
                        trackColor = Color.Black.copy(alpha = 0.25f),
                        gapSize = 0.dp,
                        drawStopIndicator = {},
                        modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(4.dp),
                    )
                }
            }
            Text(
                book.title,
                style = MaterialTheme.typography.bodyMedium.copy(hyphens = Hyphens.Auto, lineBreak = LineBreak.Paragraph),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 6.dp),
            )
            book.author?.let { author ->
                Text(
                    author,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            // Lo leído va aparte de la autoría: un nombre largo ya no lo esconde. Si no caben juntos, las notas bajan de línea
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 2.dp)) {
                progressLabel(book)?.let { label ->
                    Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                notesLabel(notes)?.let { label ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(NoteIcon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(12.dp))
                        Text(
                            label,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 4.dp),
                        )
                    }
                }
            }
        }
        BookMenu(book, notes, menu, onDismiss = { menu = false }, onExportNotes, onRemove)
    }
}

/** Opciones de un libro, en su tarjeta y en «Seguir leyendo». [onFavorite]: solo donde no hay corazón a la vista. */
@Composable
private fun BookMenu(book: Book, notes: Int, expanded: Boolean, onDismiss: () -> Unit, onExportNotes: () -> Unit, onRemove: () -> Unit, onFavorite: (() -> Unit)? = null) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        if (onFavorite != null) DropdownMenuItem(
            text = { Text(stringResource(if (book.favorite) R.string.favorite_remove else R.string.favorite_add)) },
            leadingIcon = { Icon(if (book.favorite) Icons.Outlined.FavoriteBorder else Icons.Filled.Favorite, null) },
            onClick = {
                onDismiss()
                onFavorite()
            },
        )
        DropdownMenuItem(
            text = { Text(stringResource(if (book.read) R.string.mark_unread else R.string.mark_read)) },
            leadingIcon = { Icon(if (book.read) Icons.Filled.Clear else Icons.Filled.Check, null) },
            onClick = {
                onDismiss()
                Library.setRead(book.id, !book.read)
            },
        )
        HorizontalDivider()
        if (notes > 0) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.export_notes_md)) },
                onClick = {
                    onDismiss()
                    onExportNotes()
                },
            )
        }
        DropdownMenuItem(
            text = { Text(stringResource(R.string.remove_from_shelf)) },
            onClick = {
                onDismiss()
                onRemove()
            },
        )
    }
}

private val ReadGreen = Color(0xFF2E7D32)
private val FavoriteRed = Color(0xFFD32F2F)

/** Marca de leído, con borde blanco para que se vea en portadas de cualquier color. */
@Composable
private fun ReadBadge(modifier: Modifier) {
    Box(
        modifier.padding(4.dp).size(32.dp).clip(CircleShape).background(Color.White).padding(2.dp).clip(CircleShape).background(ReadGreen),
        contentAlignment = Alignment.Center,
    ) { Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size(20.dp)) }
}

@Composable
private fun notesLabel(notes: Int): String? = if (notes == 0) null else pluralStringResource(R.plurals.notes_count, notes, notes)

@Composable
private fun progressLabel(book: Book): String? = when {
    book.read -> stringResource(R.string.finished)
    book.openedAt > 0 -> stringResource(R.string.percent, (book.progress * 100).roundToInt())
    else -> null
}
