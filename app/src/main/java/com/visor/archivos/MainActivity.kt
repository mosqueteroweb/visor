package com.visor.archivos

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.text.format.DateUtils
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import android.app.Activity
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.collectAsState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.foundation.layout.Box as MenuBox
import com.visor.archivos.ui.Lang
import com.visor.archivos.ui.largeTextFactor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.visor.archivos.core.FileKind
import com.visor.archivos.core.Recent
import com.visor.archivos.core.RecentsStore
import com.visor.archivos.editor.Draft
import com.visor.archivos.editor.EditorActivity
import com.visor.archivos.libros.Book
import com.visor.archivos.libros.Library
import com.visor.archivos.libros.ResumeReading
import com.visor.archivos.libros.ShelfActions
import com.visor.archivos.libros.ShelfAddButton
import com.visor.archivos.libros.ShelfContent
import com.visor.archivos.libros.ShelfUi
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import com.visor.archivos.ui.AuthorshipDialog
import com.visor.archivos.ui.VisorTheme
import com.visor.archivos.ui.sizeLabel
import com.visor.archivos.viewers.CenteredMessage

class MainActivity : ComponentActivity() {
    override fun attachBaseContext(base: Context) = super.attachBaseContext(Lang.wrap(base))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Library.init(this)
        cold = savedInstanceState == null
        setContent { VisorTheme { HomeScreen() } }
    }

    private var cold = false

    override fun onStart() {
        val book = ResumeReading.bookToOpen(this, cold)
        cold = false
        super.onStart()
        book?.let { ResumeReading.open(this, it) }
    }
}

private fun openViewer(context: Context, uri: Uri, mime: String?) {
    context.startActivity(
        Intent(context, ViewerActivity::class.java)
            .setAction(Intent.ACTION_VIEW)
            .setDataAndType(uri, mime)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeScreen() {
    val context = LocalContext.current
    val store = remember { RecentsStore(context) }
    var recents by remember { mutableStateOf(store.list()) }
    val draft = remember { Draft(context.filesDir) }
    var hasDraft by remember { mutableStateOf(draft.exists()) }
    val prefs = remember { context.getSharedPreferences("inicio", Context.MODE_PRIVATE) }
    var tab by remember { mutableIntStateOf(prefs.getInt("pestaña", 0)) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val shelf = remember { ShelfUi(context) }
    // «Atrás» en la estantería cierra Visor del todo: la próxima vez se abre por el libro
    BackHandler(enabled = tab == 1) { (context as? Activity)?.finish() }
    BackHandler(enabled = tab == 1 && shelf.searching) { shelf.closeSearch() }
    var showAuthorship by remember { mutableStateOf(false) }
    if (showAuthorship) AuthorshipDialog { showAuthorship = false }
    LaunchedEffect(Unit) { Library.messages.collect { snackbar.showSnackbar(it) } }
    // Lo que se vació antes de cerrar la app ya no se puede deshacer
    LaunchedEffect(Unit) { store.forgetCleared() }
    val notice by Library.notice.collectAsState()
    notice?.let { text ->
        AlertDialog(
            onDismissRequest = Library::noticeShown,
            text = { Text(text) },
            confirmButton = { TextButton(onClick = Library::noticeShown) { Text(stringResource(R.string.got_it)) } },
        )
    }
    // Al volver del visor la lista puede haber cambiado
    LifecycleResumeEffect(Unit) {
        recents = store.list()
        hasDraft = draft.exists()
        onPauseOrDispose { }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) openViewer(context, uri, null)
    }

    fun selectTab(index: Int) {
        tab = index
        prefs.edit().putInt("pestaña", index).apply()
    }

    /** El libro cambia de sitio: se dice qué ha pasado y se puede deshacer. Solo se avisa del último. */
    var favoriteNotice by remember { mutableStateOf<Job?>(null) }
    fun toggleFavorite(book: Book) {
        val favorite = !book.favorite
        Library.setFavorite(book.id, favorite)
        favoriteNotice?.cancel()
        favoriteNotice = scope.launch {
            val result = snackbar.showSnackbar(
                context.getString(if (favorite) R.string.favorite_added else R.string.favorite_removed, book.title),
                actionLabel = context.getString(R.string.undo),
                duration = SnackbarDuration.Long,
            )
            if (result == SnackbarResult.ActionPerformed) Library.setFavorite(book.id, !favorite)
        }
    }

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = { Text("Visor") },
                    actions = {
                        if (tab == 0 && recents.isNotEmpty()) {
                            TextButton(onClick = {
                                // Se borra ya: si se cierra la app con el aviso a la vista, borrado queda
                                store.clear()
                                recents = emptyList()
                                scope.launch {
                                    val result = snackbar.showSnackbar(
                                        context.getString(R.string.recents_cleared),
                                        actionLabel = context.getString(R.string.undo),
                                        duration = SnackbarDuration.Long,
                                    )
                                    if (result == SnackbarResult.ActionPerformed) {
                                        store.undoClear()
                                        recents = store.list()
                                    } else {
                                        store.forgetCleared()
                                    }
                                }
                            }) { Text(stringResource(R.string.action_clear)) }
                        }
                        if (tab == 1) ShelfActions(shelf)
                        LanguageButton()
                        IconButton(onClick = { showAuthorship = true }) { Icon(Icons.Filled.Info, stringResource(R.string.about)) }
                    },
                )
                PrimaryTabRow(selectedTabIndex = tab) {
                    Tab(selected = tab == 0, onClick = { selectTab(0) }, text = { Text(stringResource(R.string.tab_files)) })
                    Tab(selected = tab == 1, onClick = { selectTab(1) }, text = { Text(stringResource(R.string.tab_books)) })
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            if (tab == 0) {
                val draftLabel = stringResource(if (hasDraft) R.string.continue_draft else R.string.new_text)
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    // El nombre va en el icono: estos botones no leen su texto a los lectores de pantalla
                    ExtendedFloatingActionButton(
                        onClick = { EditorActivity.start(context) },
                        icon = { Icon(Icons.Filled.Edit, draftLabel) },
                        text = { Text(draftLabel) },
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    )
                    ExtendedFloatingActionButton(
                        onClick = { picker.launch(arrayOf("*/*")) },
                        icon = { Icon(Icons.Filled.Add, stringResource(R.string.open_file)) },
                        text = { Text(stringResource(R.string.open_file)) },
                    )
                }
            } else {
                ShelfAddButton()
            }
        },
    ) { padding ->
        if (tab == 1) {
            ShelfContent(padding, shelf, onFavorite = ::toggleFavorite, onRemoved = { book ->
                scope.launch {
                    val result = snackbar.showSnackbar(
                        context.getString(R.string.book_removed, book.title),
                        actionLabel = context.getString(R.string.undo),
                        duration = SnackbarDuration.Long,
                    )
                    if (result == SnackbarResult.ActionPerformed) Library.undoRemove(book.id) else Library.confirmRemoval(book.id)
                }
            })
        } else if (recents.isEmpty()) {
            CenteredMessage(
                title = stringResource(R.string.home_empty_title),
                detail = stringResource(R.string.home_empty_detail),
                modifier = Modifier.padding(padding),
            )
        } else {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
                // Una columna en el móvil plegado; dos o más al desplegar
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 320.dp),
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 164.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.widthIn(max = 1000.dp).fillMaxSize(),
                ) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Column(Modifier.padding(horizontal = 8.dp, vertical = 8.dp)) {
                            Text(stringResource(R.string.recents), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                stringResource(R.string.recents_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    items(recents, key = { it.uri.toString() }) { recent ->
                        RecentRow(
                            recent,
                            onOpen = { openViewer(context, recent.uri, recent.mime) },
                            onRemove = { store.remove(recent.uri); recents = store.list() },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RecentRow(recent: Recent, onOpen: () -> Unit, onRemove: () -> Unit) {
    val (badge, color) = when (recent.kind) {
        FileKind.PDF -> "PDF" to MaterialTheme.colorScheme.errorContainer
        FileKind.IMAGE -> "IMG" to MaterialTheme.colorScheme.tertiaryContainer
        FileKind.MARKDOWN -> "MD" to MaterialTheme.colorScheme.secondaryContainer
        FileKind.TEXT -> "TXT" to MaterialTheme.colorScheme.primaryContainer
        FileKind.EPUB -> "EPUB" to MaterialTheme.colorScheme.secondaryContainer
        FileKind.OFFICE -> {
            val ext = recent.name.substringAfterLast('.', "").uppercase().takeIf { it.length in 2..4 } ?: "DOC"
            ext to MaterialTheme.colorScheme.primaryContainer
        }
        FileKind.BINARY -> "BIN" to MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val whenOpened = DateUtils.getRelativeTimeSpanString(recent.openedAt, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString()

    val factor = largeTextFactor()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onOpen)
            .padding(start = 8.dp, top = 6.dp, bottom = 6.dp),
    ) {
        Box(
            Modifier.size(44.dp * factor).clip(RoundedCornerShape(12.dp)).background(color),
            contentAlignment = Alignment.Center,
        ) {
            // Siempre en una línea: con la letra muy grande se reduce en vez de cortarse
            BasicText(
                badge,
                modifier = Modifier.padding(horizontal = 4.dp),
                style = LocalTextStyle.current.copy(color = LocalContentColor.current, fontWeight = FontWeight.Bold),
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(minFontSize = 6.sp, maxFontSize = 12.sp, stepSize = 0.5.sp),
            )
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(recent.name, maxLines = if (factor > 1f) 2 else 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
            Text(
                listOfNotNull(sizeLabel(recent.size), whenOpened).joinToString(" · "),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = onRemove) {
            Icon(Icons.Filled.Close, stringResource(R.string.remove_recent), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Bandera del idioma que se ve; al tocarla se elige entre el del móvil, español o inglés. */
@Composable
private fun LanguageButton() {
    val context = LocalContext.current
    val activity = context as Activity
    val current = remember { Lang.choice(context) }
    val shown = remember { Lang.effective(context) }
    var open by remember { mutableStateOf(false) }
    MenuBox {
        TextButton(onClick = { open = true }) {
            Text(
                if (shown == Lang.Choice.ES) "🇪🇸" else "🇬🇧",
                fontSize = 20.sp,
                modifier = Modifier.semantics { contentDescription = context.getString(R.string.language) },
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            listOf(
                Lang.Choice.AUTO to R.string.language_auto,
                Lang.Choice.ES to R.string.language_es,
                Lang.Choice.EN to R.string.language_en,
            ).forEach { (choice, label) ->
                val flag = when (choice) {
                    Lang.Choice.ES -> "🇪🇸  "
                    Lang.Choice.EN -> "🇬🇧  "
                    Lang.Choice.AUTO -> "📱  "
                }
                DropdownMenuItem(
                    text = { Text(flag + stringResource(label), fontWeight = if (choice == current) FontWeight.Bold else FontWeight.Normal) },
                    onClick = {
                        open = false
                        if (choice != current) Lang.choose(activity, choice)
                    },
                )
            }
        }
    }
}
