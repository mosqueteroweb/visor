package com.visor.archivos

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.core.content.IntentCompat
import com.mikepenz.markdown.m3.Markdown
import com.mikepenz.markdown.m3.markdownTypography
import com.visor.archivos.core.Csv
import com.visor.archivos.core.DecodedText
import com.visor.archivos.core.DocInfo
import com.visor.archivos.core.Docs
import com.visor.archivos.core.FileKind
import com.visor.archivos.core.JsonFormat
import com.visor.archivos.core.Office
import com.visor.archivos.core.OfficeDoc
import com.visor.archivos.core.OfficeException
import com.visor.archivos.core.OfficeTexts
import com.visor.archivos.core.Pgn
import com.visor.archivos.core.PgnGame
import com.visor.archivos.core.Syntax
import com.visor.archivos.core.RecentsStore
import com.visor.archivos.core.TextDecoder
import com.visor.archivos.core.TextDoc
import com.visor.archivos.core.TypeDetector
import com.visor.archivos.editor.Draft
import com.visor.archivos.editor.EditorActivity
import com.visor.archivos.editor.TextFile
import com.visor.archivos.editor.openSaved
import com.visor.archivos.editor.rememberTextSaver
import com.visor.archivos.libros.Library
import com.visor.archivos.libros.ReaderActivity
import com.visor.archivos.ui.ScaledContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.visor.archivos.ui.VisorTheme
import com.visor.archivos.ui.kindLabel
import com.visor.archivos.ui.sizeLabel
import com.visor.archivos.viewers.CenteredMessage
import com.visor.archivos.viewers.HexViewer
import com.visor.archivos.viewers.ImageViewer
import com.visor.archivos.viewers.PdfViewer
import com.visor.archivos.viewers.Printer
import com.visor.archivos.viewers.SearchState
import com.visor.archivos.viewers.SpreadsheetViewer
import com.visor.archivos.viewers.TableViewer
import com.visor.archivos.viewers.TextViewer
import com.visor.archivos.viewers.extractPdfText
import com.visor.archivos.viewers.pdfTextSupported
import java.io.File
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.res.stringResource
import com.visor.archivos.ui.Lang
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val MAX_TEXT_BYTES = 4 * 1024 * 1024
private const val MAX_HEX_BYTES = 8 * 1024 * 1024

/** Recibe los archivos de «Abrir con» y «Compartir» y los muestra. */
class ViewerActivity : ComponentActivity() {
    override fun attachBaseContext(base: Context) = super.attachBaseContext(Lang.wrap(base))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Library.init(this)
        val uri = resolveUri(intent)
        val mime = intent.type
        setContent {
            VisorTheme {
                if (uri == null) {
                    Scaffold { padding ->
                        CenteredMessage(
                            stringResource(R.string.nothing_to_show),
                            stringResource(R.string.share_no_file),
                            Modifier.padding(padding),
                        )
                    }
                } else {
                    ViewerScreen(uri, mime, received = sharedText, onBack = ::finish)
                }
            }
        }
    }

    private var sharedText: File? = null

    private fun resolveUri(intent: Intent): Uri? = when (intent.action) {
        Intent.ACTION_SEND ->
            IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)?.takeIf(::isForeign)
                ?: intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()?.let(::sharedTextFile)
        else -> intent.data?.takeIf(::isForeign)
    }

    /** Otra app no puede pedir a Visor que le enseñe sus propios archivos internos. */
    private fun isForeign(uri: Uri): Boolean = when (uri.scheme) {
        // Android acepta «usuario@autoridad» como la misma dirección
        "content" -> uri.authority?.substringAfterLast('@') != "$packageName.archivos"
        "file" -> {
            val path = runCatching { File(uri.path.orEmpty()).canonicalPath }.getOrNull()
            val own = listOfNotNull(dataDir, cacheDir, filesDir, externalCacheDir).map { it.canonicalPath }
            path != null && own.none { path == it || path.startsWith("$it/") }
        }
        else -> false
    }

    override fun onDestroy() {
        // El texto recibido por «Compartir» no se queda guardado al cerrar
        if (isFinishing) sharedText?.delete()
        super.onDestroy()
    }

    /** El texto compartido sin archivo se guarda en la caché para tratarlo como cualquier otro. */
    private fun sharedTextFile(text: String): Uri? {
        val dir = File(cacheDir, "compartido").apply { mkdirs() }
        val file = File(dir, getString(R.string.shared_text_file))
        try {
            file.writeText(text)
        } catch (e: java.io.IOException) {
            toast(this, getString(R.string.no_space))
            return null
        }
        sharedText = file
        // A través del proveedor propio, para poder reenviarlo después a otras apps
        return FileProvider.getUriForFile(this, "$packageName.archivos", file)
    }
}

private enum class ViewMode { TEXT, MARKDOWN, TABLE, OFFICE, IMAGE, PDF, HEX }

private sealed interface Load<out T> {
    data object Loading : Load<Nothing>
    data class Ready<T>(val value: T) : Load<T>
    data class Failed(val message: String) : Load<Nothing>
}

private fun errorMessage(context: Context, e: Throwable): String = context.getString(
    when (e) {
        is SecurityException -> R.string.err_no_permission
        is java.io.FileNotFoundException -> R.string.err_not_found
        is OutOfMemoryError -> R.string.err_out_of_memory
        else -> R.string.err_read
    },
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ViewerScreen(uri: Uri, hintMime: String?, received: File?, onBack: () -> Unit) {
    val context = LocalContext.current
    val info by produceState<Load<DocInfo>>(Load.Loading, uri) {
        value = try {
            val doc = Docs.inspect(context, uri, hintMime)
            // Los libros van a la estantería, no a recientes
            if (doc.kind != FileKind.EPUB) withContext(Dispatchers.IO) { RecentsStore(context).remember(doc) }
            Load.Ready(doc)
        } catch (e: Exception) {
            Load.Failed(errorMessage(context, e))
        }
    }

    var forced by rememberSaveable { mutableStateOf<ViewMode?>(null) }
    var wrap by rememberSaveable { mutableStateOf(true) }
    var showSource by rememberSaveable { mutableStateOf(false) }
    // true si se pasó a texto plano solo para buscar: al cerrar la búsqueda se vuelve al formato
    var sourceForSearch by rememberSaveable { mutableStateOf(false) }
    var showInfo by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var loadedDoc by remember { mutableStateOf<TextDoc?>(null) }
    var loadedOffice by remember { mutableStateOf<OfficeDoc?>(null) }
    var officeTextDoc by remember { mutableStateOf<TextDoc?>(null) }
    var selectedSheet by rememberSaveable(uri) { mutableIntStateOf(0) }
    val loadedText = loadedDoc?.text
    // null = automático: se formatea solo si el JSON viene en líneas larguísimas
    var formatJson by rememberSaveable { mutableStateOf<Boolean?>(null) }
    var jsonFormatted by remember { mutableStateOf(false) }
    var showGoTo by remember { mutableStateOf(false) }
    var showCopyLines by remember { mutableStateOf(false) }
    var showTextSize by remember { mutableStateOf(false) }
    val viewerPrefs = remember { context.getSharedPreferences("visor", Context.MODE_PRIVATE) }
    // 115 %: un punto más grande que el tamaño estándar, cómodo con presbicia leve
    var textScale by remember { mutableStateOf(viewerPrefs.getInt("escalaTexto", 115)) }
    var pdfDark by remember { mutableStateOf(viewerPrefs.getBoolean("pdfOscuro", false)) }
    var pgnChoices by remember { mutableStateOf<Pair<ChessSite, List<PgnGame>>?>(null) }
    val search = remember { SearchState() }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    val doc = (info as? Load.Ready)?.value
    if (doc?.kind == FileKind.EPUB) {
        EpubHandoff(doc, onBack)
        return
    }
    val natural = when (doc?.kind) {
        FileKind.TEXT -> if (Csv.isCsv(doc.name, doc.mime)) ViewMode.TABLE else ViewMode.TEXT
        FileKind.MARKDOWN -> ViewMode.MARKDOWN
        FileKind.OFFICE -> ViewMode.OFFICE
        FileKind.IMAGE -> ViewMode.IMAGE
        FileKind.PDF -> ViewMode.PDF
        FileKind.BINARY, FileKind.EPUB -> ViewMode.HEX
        null -> null
    }
    val mode = forced ?: natural
    val officeDoc = loadedOffice as? OfficeDoc.Document
    val officeSpreadsheet = loadedOffice as? OfficeDoc.Spreadsheet
    val officeSheet = officeSpreadsheet?.let { s -> s.sheets.getOrNull(selectedSheet.coerceIn(0, s.sheets.lastIndex.coerceAtLeast(0))) }
    val officeAsRows = mode == ViewMode.OFFICE && officeDoc != null && showSource
    val officeAsTable = mode == ViewMode.OFFICE && officeSpreadsheet != null
    val showsRows = mode == ViewMode.TEXT || (mode == ViewMode.MARKDOWN && showSource) || officeAsRows
    val showsTable = mode == ViewMode.TABLE || officeAsTable

    val pdfAsText = doc?.kind == FileKind.PDF && mode == ViewMode.TEXT && pdfTextSupported
    val canSearch = showsRows || showsTable || (mode == ViewMode.PDF && pdfTextSupported) || (mode == ViewMode.OFFICE && officeDoc != null)
    val hasText = showsRows || mode == ViewMode.MARKDOWN || showsTable || (mode == ViewMode.OFFICE && officeDoc != null) || (mode == ViewMode.PDF && pdfTextSupported)
    val isJson = doc != null && mode == ViewMode.TEXT && !pdfAsText && TypeDetector.syntaxFor(doc.name, doc.mime) == Syntax.JSON
    val activity = context as? android.app.Activity
    val isPgn = doc != null && mode == ViewMode.TEXT && natural == ViewMode.TEXT && TypeDetector.isPgn(doc.name, doc.mime)
    val activeTextDoc = if (officeAsRows) officeTextDoc else loadedDoc

    BackHandler(enabled = search.open) { search.close() }
    // Proporción del documento por la que se iba al salir de la búsqueda, para volver al mismo sitio con formato
    var returnFraction by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(search.open) {
        if (!search.open && sourceForSearch) {
            // Como en la vista con formato, la proporción es la del principio de la pantalla sobre lo
            // que se puede desplazar: el total menos las líneas que caben a la vez
            val info = listState.layoutInfo
            val scrollable = info.totalItemsCount - info.visibleItemsInfo.size
            returnFraction = if (scrollable > 0) (listState.firstVisibleItemIndex.toFloat() / scrollable).coerceIn(0f, 1f) else 0f
            sourceForSearch = false
            showSource = false
        }
    }
    LaunchedEffect(mode) {
        search.close()
        if (mode != ViewMode.TEXT && mode != ViewMode.MARKDOWN && mode != ViewMode.TABLE) loadedDoc = null
        if (mode != ViewMode.OFFICE) {
            loadedOffice = null
            officeTextDoc = null
        }
    }

    fun print() {
        val name = doc?.name ?: return
        val text = loadedText
        if (activity == null) return
        when (mode) {
            ViewMode.PDF -> Printer.pdf(activity, uri, name)
            ViewMode.IMAGE -> Printer.image(activity, uri, name)
            ViewMode.MARKDOWN -> if (text != null) { if (showSource) Printer.text(activity, text, name) else Printer.markdown(activity, text, name) }
            ViewMode.TABLE -> if (text != null) Printer.table(activity, Csv.parse(text), name)
            ViewMode.OFFICE -> when {
                officeDoc != null -> if (showSource) Printer.text(activity, officeDoc.plainText, name) else Printer.markdown(activity, officeDoc.markdown, name)
                officeSheet != null -> Printer.table(activity, officeSheet.table, "$name — ${officeSheet.name}")
            }
            ViewMode.TEXT -> if (text != null) Printer.text(activity, text, name)
            ViewMode.HEX, null -> Unit
        }
    }

    fun copyAll() {
        val text = loadedText
        when {
            mode == ViewMode.PDF -> scope.launch {
                val extracted = runCatching { extractPdfText(context, uri) }.getOrDefault("")
                if (extracted.isBlank()) toast(context, context.getString(R.string.pdf_no_text_to_copy)) else copyText(context, extracted)
            }
            mode == ViewMode.OFFICE && officeDoc != null -> copyText(context, officeDoc.plainText)
            mode == ViewMode.OFFICE && officeSheet != null -> {
                val tsv = Office.tableToTsv(officeSheet.table)
                if (tsv.isBlank()) toast(context, context.getString(R.string.sheet_empty_copy)) else copyText(context, tsv)
            }
            text != null -> copyText(context, text)
        }
    }

    // PDF en modo oscuro: también la barra de arriba y la de estado, para no deslumbrar de noche
    val systemDark = isSystemInDarkTheme()
    val darkChrome = systemDark || (mode == ViewMode.PDF && pdfDark)
    val view = LocalView.current
    SideEffect {
        activity?.window?.let { WindowCompat.getInsetsController(it, view).isAppearanceLightStatusBars = !darkChrome }
    }
    VisorTheme(dark = darkChrome) {
        Scaffold(
            topBar = {
                if (search.open) {
                    SearchBar(search, hint = stringResource(R.string.search_min_letters).takeIf { mode == ViewMode.PDF && search.query.trim().length == 1 })
                } else {
                    TopAppBar(
                        navigationIcon = {
                            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
                        },
                        title = {
                            Column {
                                Text(doc?.name ?: stringResource(R.string.opening), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                                if (doc != null) {
                                    Text(
                                        listOfNotNull(
                                            loadedOffice?.format?.let { stringResource(it.label) } ?: kindLabel(context, doc.kind, doc.name),
                                            sizeLabel(doc.size),
                                            // Avisa de que las líneas ya no son las del archivo original
                                            stringResource(R.string.formatted).takeIf { isJson && jsonFormatted },
                                        ).joinToString(" · "),
                                        maxLines = 1,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        },
                        actions = {
                            if (canSearch) {
                                IconButton(onClick = {
                                    if (mode == ViewMode.OFFICE && officeDoc != null && !showSource) {
                                        showSource = true
                                        sourceForSearch = true
                                    }
                                    search.open = true
                                }) { Icon(Icons.Filled.Search, stringResource(R.string.search)) }
                            }
                            if (doc != null) {
                                IconButton(onClick = { openElsewhere(context, doc, Intent.ACTION_SEND, isPgn) }) { Icon(Icons.Filled.Share, stringResource(R.string.share)) }
                                IconButton(onClick = { menuOpen = true }) { Icon(Icons.Filled.MoreVert, stringResource(R.string.more_options)) }
                                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                    @Composable
                                    fun entry(label: Int, action: () -> Unit) =
                                        DropdownMenuItem(text = { Text(stringResource(label)) }, onClick = { menuOpen = false; action() })

                                    if (mode == ViewMode.PDF) {
                                        entry(if (pdfDark) R.string.light_mode else R.string.dark_mode) {
                                            pdfDark = !pdfDark
                                            viewerPrefs.edit().putBoolean("pdfOscuro", pdfDark).apply()
                                        }
                                    }
                                    if (mode == ViewMode.MARKDOWN) {
                                        entry(if (showSource) R.string.view_formatted else R.string.view_source) {
                                            search.close()
                                            showSource = !showSource
                                        }
                                    }
                                    if (mode == ViewMode.OFFICE && officeDoc != null) {
                                        entry(if (showSource) R.string.view_formatted else R.string.view_plain) {
                                            sourceForSearch = false
                                            // La vuelta de una búsqueda anterior ya no vale
                                            returnFraction = 0f
                                            search.close()
                                            showSource = !showSource
                                        }
                                    }
                                    if (showsRows) entry(if (wrap) R.string.no_wrap else R.string.wrap) { wrap = !wrap }
                                    if (isJson) entry(if (jsonFormatted) R.string.json_original else R.string.json_format) { formatJson = !jsonFormatted }
                                    if (mode != ViewMode.IMAGE && mode != ViewMode.PDF) entry(R.string.text_size_menu) { showTextSize = true }
                                    if (showsRows) entry(R.string.go_to_line_menu) { showGoTo = true }
                                    if (showsRows) entry(R.string.copy_lines_menu) { showCopyLines = true }
                                    if (showsTable) entry(R.string.go_to_row_menu) { showGoTo = true }
                                    if (hasText) entry(R.string.copy_all) { copyAll() }
                                    if (hasText) HorizontalDivider()
                                    if (forced != null) entry(R.string.original_view) { forced = null }
                                    if (mode != ViewMode.TEXT && natural != ViewMode.TEXT && natural != ViewMode.MARKDOWN && natural != ViewMode.OFFICE) {
                                        entry(if (natural == ViewMode.PDF && pdfTextSupported) R.string.view_pdf_text else R.string.view_as_text) { forced = ViewMode.TEXT }
                                    }
                                    if (mode != ViewMode.HEX) entry(R.string.view_hex) { forced = ViewMode.HEX }
                                    HorizontalDivider()
                                    entry(R.string.info) { showInfo = true }
                                    if (mode != ViewMode.HEX) entry(R.string.print) { print() }
                                    entry(R.string.open_with) { openElsewhere(context, doc, Intent.ACTION_VIEW, isPgn) }
                                }
                            }
                        },
                    )
                }
            },
            floatingActionButton = {
                val text = loadedText
                if (isPgn && text != null && !search.open) {
                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        for (site in ChessSite.entries) {
                            val label = stringResource(R.string.analyze_on, site.label)
                            ExtendedFloatingActionButton(
                                onClick = {
                                    val games = Pgn.games(text)
                                    if (games.size > 1) pgnChoices = site to games else analyze(context, site, games.firstOrNull()?.text ?: text)
                                },
                                icon = { Text(site.icon, fontSize = 22.sp, modifier = Modifier.clearAndSetSemantics { contentDescription = label }) },
                                text = { Text(label) },
                            )
                        }
                    }
                } else if (received != null && text != null && !search.open) {
                    ReceivedTextActions(text = { received.readText() }, onDone = onBack)
                }
            },
        ) { padding ->
            // Los visores ocupan toda la pantalla y reciben el hueco inferior como relleno del contenido
            val topOnly = Modifier.padding(top = padding.calculateTopPadding())
            // Con botones flotantes, hueco extra para que no tapen las últimas líneas
            val bottom = PaddingValues(bottom = padding.calculateBottomPadding() + if (isPgn || received != null) 168.dp else 8.dp)

            ScaledContent(textScale / 100f) {
            when (val state = info) {
                Load.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                is Load.Failed -> CenteredMessage(stringResource(R.string.cannot_open), state.message, Modifier.padding(padding))
                is Load.Ready -> when (mode) {
                    ViewMode.IMAGE -> ImageViewer(uri, state.value.name, onViewAsHex = { forced = ViewMode.HEX }, modifier = Modifier.padding(padding))
                    ViewMode.PDF -> PdfViewer(uri, bottom, search, darkMode = pdfDark, onViewAsHex = { forced = ViewMode.HEX }, modifier = topOnly)
                    ViewMode.OFFICE -> {
                        val officeState by produceState<Load<Pair<OfficeDoc, TextDoc?>>>(Load.Loading, uri) {
                            value = try {
                                withContext(Dispatchers.IO) {
                                    val parsed = Docs.open(context, uri).use { Office.parse(it, OfficeTexts.from(context), state.value.name, state.value.mime) }
                                    val textDoc = (parsed as? OfficeDoc.Document)?.let {
                                        withContext(Dispatchers.Default) {
                                            TextDoc.build(DecodedText(it.plainText, "UTF-8"), Syntax.NONE, it.truncated)
                                        }
                                    }
                                    Load.Ready(parsed to textDoc)
                                }
                            } catch (e: OfficeException) {
                                Load.Failed(context.getString(e.textRes))
                            } catch (e: Throwable) {
                                Load.Failed(errorMessage(context, e))
                            }
                        }
                        LaunchedEffect(officeState) {
                            val ready = (officeState as? Load.Ready)?.value
                            loadedOffice = ready?.first
                            officeTextDoc = ready?.second
                        }
                        when (val o = officeState) {
                            Load.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                            is Load.Failed -> CenteredMessage(
                                title = stringResource(R.string.cannot_open_document),
                                detail = o.message,
                                modifier = Modifier.padding(padding),
                                action = { TextButton(onClick = { forced = ViewMode.HEX }) { Text(stringResource(R.string.view_hex)) } },
                            )
                            is Load.Ready -> {
                                val (office, plainDoc) = o.value
                                WithNotice(stringResource(R.string.office_cut_notice).takeIf { office.truncated }, topOnly) {
                                    val fill = Modifier.weight(1f)
                                    when (office) {
                                        is OfficeDoc.Document -> when {
                                            office.plainText.isEmpty() -> CenteredMessage(stringResource(R.string.empty_document), stringResource(R.string.no_visible_text), fill)
                                            showSource && plainDoc != null -> TextViewer(plainDoc, wrap, search, listState, bottom, fill)
                                            else -> MarkdownView(office.markdown, bottom, fill, startFraction = returnFraction)
                                        }
                                        is OfficeDoc.Spreadsheet -> SpreadsheetViewer(
                                            sheets = office.sheets,
                                            selectedSheet = selectedSheet,
                                            onSelectSheet = { selectedSheet = it },
                                            search = search,
                                            listState = listState,
                                            contentPadding = bottom,
                                            modifier = fill,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    ViewMode.HEX -> {
                        val bytes by produceState<Load<Pair<ByteArray, Boolean>>>(Load.Loading, uri) {
                            value = try {
                                Load.Ready(Docs.readLimited(context, uri, MAX_HEX_BYTES))
                            } catch (e: Throwable) {
                                Load.Failed(errorMessage(context, e))
                            }
                        }
                        when (val b = bytes) {
                            Load.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                            is Load.Failed -> CenteredMessage(stringResource(R.string.cannot_open), b.message, Modifier.padding(padding))
                            is Load.Ready -> WithNotice(stringResource(R.string.hex_cut_notice).takeIf { b.value.second }, topOnly) {
                                HexViewer(b.value.first, b.value.second, bottom, Modifier.weight(1f))
                            }
                        }
                    }
                    ViewMode.TEXT, ViewMode.MARKDOWN, ViewMode.TABLE, null -> {
                        val text by produceState<Load<TextDoc>>(Load.Loading, uri, pdfAsText, formatJson, isJson) {
                            value = try {
                                if (pdfAsText) {
                                    val extracted = extractPdfText(context, uri)
                                    withContext(Dispatchers.Default) {
                                        Load.Ready(TextDoc.build(DecodedText(extracted, "UTF-8"), Syntax.NONE, false))
                                    }
                                } else {
                                    val (bytes, truncated) = Docs.readLimited(context, uri, MAX_TEXT_BYTES)
                                    withContext(Dispatchers.Default) {
                                        val syntax = TypeDetector.syntaxFor(state.value.name, state.value.mime)
                                        val decoded = TextDecoder.decode(bytes, truncated)
                                        // Un JSON cortado por el límite de tamaño no se puede sangrar con garantías
                                        val pretty = isJson && !truncated && (formatJson ?: JsonFormat.looksMinified(decoded.text))
                                        jsonFormatted = pretty
                                        val shown = if (pretty) DecodedText(JsonFormat.pretty(decoded.text), decoded.charset) else decoded
                                        Load.Ready(TextDoc.build(shown, syntax, truncated))
                                    }
                                }
                            } catch (e: Throwable) {
                                Load.Failed(errorMessage(context, e))
                            }
                        }
                        LaunchedEffect(text) { loadedDoc = (text as? Load.Ready)?.value }
                        when (val t = text) {
                            Load.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                            is Load.Failed -> CenteredMessage(stringResource(R.string.cannot_open), t.message, Modifier.padding(padding))
                            is Load.Ready -> when {
                                t.value.text.isEmpty() && pdfAsText -> CenteredMessage(stringResource(R.string.pdf_no_text), stringResource(R.string.pdf_no_text_detail), Modifier.padding(padding))
                                t.value.text.isEmpty() -> CenteredMessage(stringResource(R.string.empty_file), stringResource(R.string.no_text), Modifier.padding(padding))
                                else -> WithNotice(stringResource(R.string.text_cut_notice).takeIf { t.value.truncated }, topOnly) {
                                    val fill = Modifier.weight(1f)
                                    when {
                                        mode == ViewMode.TABLE -> TableViewer(t.value.text, search, listState, bottom, fill)
                                        showsRows -> TextViewer(t.value, wrap, search, listState, bottom, fill)
                                        else -> MarkdownView(t.value.text, bottom, fill)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            }
        }
    }

    if (showTextSize) {
        AlertDialog(
            onDismissRequest = { showTextSize = false },
            title = { Text(stringResource(R.string.text_size)) },
            text = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    fun set(value: Int) {
                        textScale = value
                        viewerPrefs.edit().putInt("escalaTexto", value).apply()
                    }
                    OutlinedButton(onClick = { set(textScale - 10) }, enabled = textScale > 70) { Text("A−") }
                    Text("$textScale %", textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                    OutlinedButton(onClick = { set(textScale + 10) }, enabled = textScale < 250) { Text("A+") }
                }
            },
            confirmButton = { TextButton(onClick = { showTextSize = false }) { Text(stringResource(R.string.close)) } },
        )
    }

    val textDoc = activeTextDoc
    if (showCopyLines && textDoc != null) {
        // Propone las líneas que hay ahora en pantalla
        fun lineAt(index: Int) = (index.coerceIn(0, textDoc.rows.lastIndex) downTo 0).firstNotNullOfOrNull { textDoc.rows[it].number } ?: 1
        val visible = listState.layoutInfo.visibleItemsInfo
        CopyLinesDialog(
            first = lineAt(visible.firstOrNull()?.index ?: 0),
            last = lineAt(visible.lastOrNull()?.index ?: 0),
            max = textDoc.lineCount,
            onDismiss = { showCopyLines = false },
            onCopy = { from, to ->
                showCopyLines = false
                val rows = textDoc.rows
                val firstRow = rows.indexOfFirst { it.number == from }
                // La línea final puede ocupar varias filas si es muy larga
                var lastRow = rows.indexOfFirst { it.number == to }
                while (lastRow in 0 until rows.lastIndex && rows[lastRow + 1].number == null) lastRow++
                if (firstRow >= 0 && lastRow >= firstRow) copyText(context, textDoc.text.substring(rows[firstRow].start, rows[lastRow].end))
            },
        )
    }

    if (showGoTo) {
        val table = showsTable
        GoToDialog(
            label = stringResource(if (table) R.string.row_number else R.string.line_number),
            max = if (table) null else activeTextDoc?.lineCount,
            onDismiss = { showGoTo = false },
            onGo = { number ->
                showGoTo = false
                // En la tabla la cabecera ocupa la posición 0, así que la fila N está en N
                val index = if (table) number else activeTextDoc?.rows?.indexOfFirst { it.number == number } ?: -1
                if (index >= 0) scope.launch { listState.scrollToItem(index) }
            },
        )
    }

    pgnChoices?.let { (site, games) ->
        AlertDialog(
            onDismissRequest = { pgnChoices = null },
            confirmButton = { TextButton(onClick = { pgnChoices = null }) { Text(stringResource(R.string.cancel)) } },
            title = { Text(stringResource(R.string.which_game)) },
            text = {
                LazyColumn {
                    items(games) { game ->
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clickable {
                                    pgnChoices = null
                                    analyze(context, site, game.text)
                                }
                                .padding(vertical = 10.dp),
                        ) {
                            Text(game.title ?: stringResource(R.string.game_number, game.number), style = MaterialTheme.typography.bodyLarge)
                            if (game.detail.isNotEmpty()) {
                                Text(game.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            },
        )
    }

    if (showInfo && doc != null) {
        ModalBottomSheet(onDismissRequest = { showInfo = false }) { InfoSheet(doc) }
    }
}

/** Un texto que llega por «Compartir» no es un archivo: se puede guardar tal cual o pasar antes por el editor. */
@Composable
private fun ReceivedTextActions(text: () -> String, onDone: () -> Unit) {
    val context = LocalContext.current
    // El texto recibido, a la espera de decidir qué se hace con el borrador que ya había
    var waiting by remember { mutableStateOf<String?>(null) }
    val draft = remember { Draft(context.filesDir) }

    fun edit(content: String) {
        try {
            draft.write(content)
        } catch (e: java.io.IOException) {
            toast(context, context.getString(R.string.draft_failed))
            return
        }
        EditorActivity.start(context)
        onDone()
    }

    val save = rememberTextSaver(text) { saved ->
        openSaved(context, saved)
        onDone()
    }
    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ExtendedFloatingActionButton(
            onClick = { if (draft.exists()) waiting = text() else edit(text()) },
            icon = { Icon(Icons.Filled.Edit, stringResource(R.string.edit)) },
            text = { Text(stringResource(R.string.edit)) },
        )
        ExtendedFloatingActionButton(
            onClick = save,
            icon = { Icon(Icons.Filled.Check, stringResource(R.string.save_as)) },
            text = { Text(stringResource(R.string.save_as)) },
        )
    }

    waiting?.let { content ->
        AlertDialog(
            onDismissRequest = { waiting = null },
            title = { Text(stringResource(R.string.draft_there)) },
            text = { Text(stringResource(R.string.draft_there_detail)) },
            confirmButton = {
                TextButton(onClick = {
                    waiting = null
                    val whole = draft.read().trimEnd() + "\n\n" + content
                    // Juntos podrían dejar el borrador sin poder editarse
                    if (TextFile.editable(whole)) edit(whole) else toast(context, context.getString(R.string.text_too_long))
                }) { Text(stringResource(R.string.draft_append)) }
            },
            dismissButton = {
                TextButton(onClick = {
                    waiting = null
                    edit(content)
                }) { Text(stringResource(R.string.draft_replace)) }
            },
        )
    }
}

/** Un ePub se añade a la estantería y se abre en el lector. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EpubHandoff(doc: DocInfo, onDone: () -> Unit) {
    val context = LocalContext.current
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(doc.uri) {
        try {
            val result = Library.addDocument(doc.uri, doc.name)
            ReaderActivity.start(context, result.book.id)
            onDone()
        } catch (e: Exception) {
            error = Library.describe(e)
        }
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(doc.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { IconButton(onClick = onDone) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
            )
        },
    ) { padding ->
        val message = error
        if (message == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        } else {
            CenteredMessage(stringResource(R.string.cannot_open_book), message, Modifier.padding(padding))
        }
    }
}


/** Contenido con un aviso fijo encima, a la vista desde el primer momento. */
@Composable
private fun WithNotice(notice: String?, modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxSize()) {
        if (notice != null) {
            Surface(color = MaterialTheme.colorScheme.tertiaryContainer, modifier = Modifier.fillMaxWidth()) {
                Text(notice, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            }
        }
        content()
    }
}

/** Copiar un tramo por números de línea: la selección con el dedo no pasa de lo que cabe en pantalla. */
@Composable
private fun CopyLinesDialog(first: Int, last: Int, max: Int, onDismiss: () -> Unit, onCopy: (Int, Int) -> Unit) {
    var from by remember { mutableStateOf(first.toString()) }
    var to by remember { mutableStateOf(last.toString()) }
    val a = from.toIntOrNull()?.takeIf { it in 1..max }
    val b = to.toIntOrNull()?.takeIf { it in 1..max }
    val valid = a != null && b != null && a <= b
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.copy_lines_title, max)) },
        text = {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                @Composable
                fun field(label: String, value: String, onChange: (String) -> Unit) = OutlinedTextField(
                    value = value,
                    onValueChange = { new -> onChange(new.filter(Char::isDigit).take(9)) },
                    label = { Text(label) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                )
                field(stringResource(R.string.from), from) { from = it }
                field(stringResource(R.string.to), to) { to = it }
            }
        },
        confirmButton = { TextButton(onClick = { if (valid) onCopy(a!!, b!!) }, enabled = valid) { Text(stringResource(R.string.copy)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun GoToDialog(label: String, max: Int?, onDismiss: () -> Unit, onGo: (Int) -> Unit) {
    var value by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val number = value.toIntOrNull()?.takeIf { it >= 1 }?.let { if (max != null) it.coerceAtMost(max) else it }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (max != null) stringResource(R.string.range_title, label, max) else label) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { new -> value = new.filter(Char::isDigit).take(9) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { number?.let(onGo) }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        },
        confirmButton = { TextButton(onClick = { number?.let(onGo) }, enabled = number != null) { Text(stringResource(R.string.go)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun MarkdownView(text: String, contentPadding: PaddingValues, modifier: Modifier, startFraction: Float = 0f) {
    val scroll = rememberScrollState()
    // Punto de lectura como proporción del documento: al plegar o desplegar el texto se recoloca y
    // cambia de altura, así que se vuelve a la misma proporción en cuanto se conoce la nueva altura
    var fraction by remember { mutableFloatStateOf(startFraction.coerceIn(0f, 1f)) }
    var target by remember { mutableStateOf(startFraction.takeIf { it > 0f }?.coerceIn(0f, 1f)) }
    var width by remember { mutableIntStateOf(0) }
    LaunchedEffect(scroll.maxValue, target) {
        val t = target ?: return@LaunchedEffect
        if (scroll.maxValue > 0) scroll.scrollTo((scroll.maxValue * t).toInt())
    }
    LaunchedEffect(scroll) {
        snapshotFlow { scroll.isScrollInProgress to scroll.value }.collect { (moving, value) ->
            // Solo cuenta lo que mueve el lector, no los saltos del texto al recolocarse
            if (moving && scroll.maxValue > 0) {
                target = null
                fraction = value.toFloat() / scroll.maxValue
            }
        }
    }
    // Columna de lectura centrada: en pantallas anchas las líneas no se hacen interminables
    Box(
        modifier
            .fillMaxSize()
            .onSizeChanged {
                if (width != 0 && it.width != width) target = fraction
                width = it.width
            }
            .verticalScroll(scroll),
        contentAlignment = Alignment.TopCenter,
    ) {
        SelectionContainer {
            Markdown(
                content = text,
                // Los títulos por defecto son enormes para la pantalla de un móvil
                typography = markdownTypography(
                    h1 = MaterialTheme.typography.headlineMedium,
                    h2 = MaterialTheme.typography.headlineSmall,
                    h3 = MaterialTheme.typography.titleLarge,
                    h4 = MaterialTheme.typography.titleMedium,
                    h5 = MaterialTheme.typography.titleSmall,
                    h6 = MaterialTheme.typography.labelLarge,
                ),
                modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp).padding(contentPadding),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchBar(search: SearchState, hint: String? = null) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    TopAppBar(
        navigationIcon = { IconButton(onClick = search::close) { Icon(Icons.Filled.Close, stringResource(R.string.close_search)) } },
        title = {
            TextField(
                value = search.query,
                onValueChange = { search.query = it },
                placeholder = { Text(stringResource(R.string.search_in_file)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { search.next() }),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
                textStyle = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        },
        actions = {
            if (search.query.isNotEmpty()) {
                Text(
                    hint ?: if (search.matches.isEmpty()) "0" else "${search.current + 1}/${search.matches.size}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = search::previous, enabled = search.matches.isNotEmpty()) { Icon(Icons.Filled.KeyboardArrowUp, stringResource(R.string.previous)) }
            IconButton(onClick = search::next, enabled = search.matches.isNotEmpty()) { Icon(Icons.Filled.KeyboardArrowDown, stringResource(R.string.next)) }
        },
    )
}

@Composable
private fun InfoSheet(doc: DocInfo) {
    val context = LocalContext.current
    val rows = listOfNotNull(
        context.getString(R.string.info_name) to doc.name,
        context.getString(R.string.info_detected) to kindLabel(context, doc.kind, doc.name),
        doc.mime?.let { context.getString(R.string.info_declared) to it },
        sizeLabel(doc.size)?.let {
            context.getString(R.string.info_size) to
                if (doc.size >= 1024) context.getString(R.string.info_bytes, it, "%,d".format(doc.size)) else it
        },
        (doc.uri.authority ?: doc.uri.scheme)?.let { context.getString(R.string.info_origin) to it },
    )
    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp).padding(bottom = 24.dp)) {
        Text(stringResource(R.string.info), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(bottom = 12.dp))
        SelectionContainer {
            Column {
                rows.forEach { (label, value) ->
                    Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 10.dp))
                    Text(value, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
}

private fun openElsewhere(context: Context, doc: DocInfo, action: String, pgn: Boolean = false) {
    // Con su tipo propio, las apps de ajedrez (Lichess entre ellas) se ofrecen para abrir la partida
    val type = if (pgn) "application/x-chess-pgn" else doc.mime ?: "*/*"
    val intent = Intent(action).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    if (action == Intent.ACTION_SEND) {
        intent.setType(type).putExtra(Intent.EXTRA_STREAM, doc.uri)
        intent.clipData = android.content.ClipData.newRawUri(doc.name, doc.uri)
    } else {
        intent.setDataAndType(doc.uri, type)
    }
    runCatching { context.startActivity(Intent.createChooser(intent, null)) }
        .onFailure { toast(context, context.getString(R.string.no_app_to_open)) }
}

private fun toast(context: Context, message: String) =
    android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_LONG).show()

/** El portapapeles de Android no admite textos enormes: por encima del límite falla la app entera. */
private const val MAX_CLIPBOARD_CHARS = 400_000

private fun copyText(context: Context, text: String): Boolean {
    if (text.length > MAX_CLIPBOARD_CHARS) {
        toast(context, context.getString(R.string.clipboard_too_much))
        return false
    }
    val clipboard = context.getSystemService(android.content.ClipboardManager::class.java)
    clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Visor", text))
    // Desde Android 13 el propio sistema avisa de que se ha copiado
    if (android.os.Build.VERSION.SDK_INT < 33) toast(context, context.getString(R.string.text_copied))
    return true
}

private enum class ChessSite(val label: String, val icon: String, val pasteUrl: String, val url: (String) -> String) {
    CHESS_COM("chess.com", "♞", "https://www.chess.com/analysis?tab=analysis", Pgn::analysisUrl),
    LICHESS("Lichess", "♘", "https://lichess.org/paste", Pgn::lichessUrl),
}

/** Abre la partida en el tablero de análisis del sitio (su app, si captura el enlace; si no, el navegador). */
private fun analyze(context: Context, site: ChessSite, game: String) {
    val url = site.url(game)
    val target = if (url.length <= Pgn.MAX_URL_CHARS) {
        url
    } else {
        // Demasiado larga para viajar en el enlace: se lleva en el portapapeles
        if (!copyText(context, game)) return
        toast(context, context.getString(R.string.game_copied, site.label))
        site.pasteUrl
    }
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(target))) }
        .onFailure { toast(context, context.getString(R.string.no_browser_for, site.label)) }
}
