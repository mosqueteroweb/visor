package com.visor.archivos.libros

import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.unit.sp
import androidx.annotation.StringRes
import androidx.compose.ui.res.stringResource
import com.visor.archivos.R
import com.visor.archivos.ui.Lang

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.text.TextUtils
import android.view.GestureDetector
import android.view.ActionMode
import android.view.KeyEvent
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.graphics.Rect
import android.view.accessibility.AccessibilityManager
import android.webkit.RenderProcessGoneDetail
import android.view.MotionEvent
import android.view.View
import android.webkit.MimeTypeMap
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilledTonalIconButton
import android.view.WindowManager
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.doOnLayout
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.visor.archivos.core.Epub
import com.visor.archivos.core.EpubFile
import com.visor.archivos.core.TocEntry
import com.visor.archivos.ui.VisorTheme
import com.visor.archivos.viewers.CenteredMessage
import java.io.ByteArrayInputStream
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** Lector de ePub: por páginas (una o dos por pantalla) o en vertical continuo, un capítulo cada vez. */
class ReaderActivity : ComponentActivity() {
    /** Recibe (tecla, pulsada) y dice si la tecla es suya; lo instala el lector para pasar página. */
    var onKey: ((Int, Boolean) -> Boolean)? = null

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (onKey?.invoke(event.keyCode, event.action == KeyEvent.ACTION_DOWN) == true) return true
        return super.dispatchKeyEvent(event)
    }

    /**
     * El lector es único (va en su propia tarea): tocar la notificación de la lectura lo trae
     * delante sin abrir otro. Si llega otro libro, se cambia a ese.
     */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val id = intent.getStringExtra(EXTRA_BOOK) ?: return
        if (id != this.intent.getStringExtra(EXTRA_BOOK)) {
            setIntent(intent)
            recreate()
        }
    }

    override fun attachBaseContext(base: Context) = super.attachBaseContext(Lang.wrap(base))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Library.init(this)
        val id = intent.getStringExtra(EXTRA_BOOK)
        setContent { VisorTheme { ReaderScreen(id, onBack = ::finish) } }
    }

    companion object {
        private const val EXTRA_BOOK = "libro"

        fun intent(context: Context, id: String): Intent = Intent(context, ReaderActivity::class.java).putExtra(EXTRA_BOOK, id)

        fun start(context: Context, id: String) {
            context.startActivity(intent(context, id))
        }
    }
}

private const val HOST = "libro.visor"

/** Ruta reservada para los recursos de la app (tipos de letra), fuera del contenido del libro. */
private const val OWN_PREFIX = "__visor/"
private const val TWO_PAGES_MIN_DP = 600
private const val SCROLL_IDLE_MS = 600L
private const val NOTE_ITEM = 0x6e6f7461
private val htmlExtensions = setOf("html", "htm", "xhtml")

/** La app necesita JavaScript para paginar, pero el del libro no se ejecuta nunca, ni sus formularios. */
private val bookPolicy = mapOf("Content-Security-Policy" to "script-src 'none'; object-src 'none'; frame-src 'none'; form-action 'none'")

/** Únicos enlaces externos que un libro puede ofrecer; nada de llamadas ni enlaces a otras apps. */
private val externalSchemes = setOf("http", "https", "mailto")

// En HTML, <a id="x"/> o <title/> no se cierran solos y se tragan el resto del capítulo
private val selfClosing = Regex(
    "<(?!(?:area|base|br|col|embed|hr|img|input|link|meta|param|source|track|wbr)\\b)([A-Za-z][\\w:.\\-]*)((?:\"[^\"]*\"|'[^']*'|[^'\">])*?)/>",
    RegexOption.IGNORE_CASE,
)
private val headOpen = Regex("<head(?:\\s[^>]*)?>", RegexOption.IGNORE_CASE)
private val bodyClose = Regex("</body\\s*>", RegexOption.IGNORE_CASE)

/** Tiempo que la selección debe llevar quieta para volver a mostrar su menú si sigue oculto. */
private const val MENU_REST_MS = 600L

/**
 * Paginación. El capítulo se maqueta en columnas del ancho de la pantalla y se pasa de página
 * desplazando el cuerpo. Solo lo ejecuta la app: el código del propio libro está bloqueado.
 */
private const val PAGER_SCRIPT = """
(function(){
  if (window.__v) return;
  var b = document.body;
  function measure(){
    b.style.transition = 'none';
    b.style.transform = 'none';
    document.documentElement.scrollLeft = 0; b.scrollLeft = 0; window.scrollTo(0, 0);
    // El paso entre pantallas es el ancho que la app dio al cuerpo, no el de la ventana
    ['width', 'column-width', 'column-count'].forEach(function(p){ b.style.removeProperty(p); });
    var cs = getComputedStyle(b);
    var V = parseFloat(cs.width) || window.innerWidth;
    var side = parseFloat(cs.paddingLeft) || 0;
    var perPage = Math.max(1, Math.round(V / ((parseFloat(cs.columnWidth) || V) + 2 * side)));
    var end = document.getElementById('visor-fin');
    var left = end ? end.getBoundingClientRect().left : 0;
    var pages = Math.max(1, Math.floor((left + 1) / V) + 1);
    // La caja del cuerpo abarca todas las páginas. Si solo ocupa la primera, el resto del texto se
    // desborda y, al llevar el tirador de la selección a un margen o un hueco en blanco, el motor
    // salta al principio del capítulo. Las columnas miden lo mismo que antes.
    b.style.setProperty('width', (pages * V) + 'px', 'important');
    b.style.setProperty('column-width', 'auto', 'important');
    b.style.setProperty('column-count', String(pages * perPage), 'important');
    return { V: V, pages: pages };
  }
  function show(v, k, animate){
    b.style.transition = animate ? 'transform .18s ease-out' : 'none';
    b.style.transform = 'translateX(' + (-k * v.V) + 'px)';
  }
  window.__v = {
    page: 0, pages: 1, V: 1,
    layout: function(fraction, anchor){
      var m = measure();
      var k = Math.round(fraction * (m.pages - 1));
      if (anchor) {
        var e = document.getElementById(anchor) || document.getElementsByName(anchor)[0];
        if (e) k = Math.floor((e.getBoundingClientRect().left + 1) / m.V);
      }
      k = Math.max(0, Math.min(m.pages - 1, k));
      this.page = k; this.pages = m.pages; this.V = m.V;
      show(this, k, false);
      return this.pages + ',' + this.page;
    },
    turn: function(delta){
      var m = measure();
      this.pages = m.pages; this.V = m.V;
      this.page = Math.min(this.page, m.pages - 1);
      show(this, this.page, false);
      var k = this.page + delta;
      if (k < 0) return 'prev';
      if (k >= this.pages) return 'next';
      // La selección no se lleva a otra página: «Nota» guardaría un texto que ya no se ve
      if (delta) { var s = window.getSelection(); if (s) s.removeAllRanges(); }
      b.getBoundingClientRect();
      this.page = k;
      show(this, k, true);
      return this.pages + ',' + this.page;
    }
  };
})();
"""

private fun pathUrl(path: String) = "https://$HOST/" + path.split('/').joinToString("/") { Uri.encode(it) }

enum class ReaderTheme(val label: Int) { SYSTEM(R.string.theme_system), LIGHT(R.string.theme_light), SEPIA(R.string.theme_sepia), DARK(R.string.theme_dark) }

/** [display]: nombre propio de la letra; sin él, se usa el texto [label] traducido. */
enum class ReaderFont(val display: String?, val label: Int, val css: String?) {
    SANS("Sans", 0, "sans-serif"),
    SERIF("Serif", 0, "serif"),
    ATKINSON("Atkinson", 0, "'Atkinson Hyperlegible',sans-serif"),
    BOOK(null, R.string.font_book, null),
}

enum class PageColumns(val label: Int) { AUTO(R.string.columns_auto), ONE(R.string.columns_one), TWO(R.string.columns_two) }

private fun isDark(color: Int) = androidx.core.graphics.ColorUtils.calculateLuminance(color) < 0.5

private class ReaderStyle(val background: Int, val foreground: Int, val link: String, val css: String)

/** [top] y [bottom]: alto de las barras del sistema, en las mismas unidades que usa la página. */
private fun readerStyle(
    theme: ReaderTheme,
    systemDark: Boolean,
    font: ReaderFont,
    paged: Boolean,
    columns: Int,
    top: Int,
    bottom: Int,
    pageWidth: Float,
    pageHeight: Float,
): ReaderStyle {
    val resolved = if (theme == ReaderTheme.SYSTEM) (if (systemDark) ReaderTheme.DARK else ReaderTheme.LIGHT) else theme
    val (bg, fg, link) = when (resolved) {
        ReaderTheme.SEPIA -> Triple("#F4ECD8", "#3B2F21", "#8A4B12")
        ReaderTheme.DARK -> Triple("#121212", "#DADADA", "#8AB4F8")
        else -> Triple("#FFFFFF", "#1C1B1F", "#1F5FA8")
    }
    val colors = "html,body{background:$bg !important;color:$fg !important}" +
        "body *{color:inherit !important;background-color:transparent !important}" +
        "a,a *{color:$link !important}"

    val fontCss = if (font.css == null) {
        ""
    } else {
        val faces = if (font != ReaderFont.ATKINSON) {
            ""
        } else {
            listOf("Regular" to "normal;font-weight:400", "Bold" to "normal;font-weight:700", "Italic" to "italic;font-weight:400", "BoldItalic" to "italic;font-weight:700")
                .joinToString("") { (file, style) ->
                    "@font-face{font-family:'Atkinson Hyperlegible';font-style:$style;src:url('https://$HOST/${OWN_PREFIX}AtkinsonHyperlegible-$file.ttf')}"
                }
        }
        // El código y los ejemplos conservan su letra de ancho fijo
        faces + "body,body *:not(pre):not(code):not(kbd):not(samp):not(tt){font-family:${font.css} !important}"
    }

    val layout = if (paged) {
        val side = if (columns == 2) 30 else 22
        val padTop = top + 20
        val padBottom = bottom + 40
        // Medidas en píxeles dadas por la app: las unidades vw/vh del WebView no son fiables aquí
        fun px(v: Float) = String.format(java.util.Locale.US, "%.2fpx", v)
        val columnWidth = (pageWidth - 2 * side * columns) / columns
        "html{height:100% !important;margin:0 !important;padding:0 !important;overflow:hidden !important}" +
            "body{box-sizing:border-box !important;margin:0 !important;width:${px(pageWidth)} !important;max-width:none !important;" +
            "min-width:0 !important;height:${px(pageHeight)} !important;padding:${padTop}px ${side}px ${padBottom}px !important;" +
            "column-width:${px(columnWidth)} !important;column-count:auto !important;column-gap:${2 * side}px !important;" +
            "column-fill:auto !important;overflow:visible !important;line-height:1.6;overflow-wrap:break-word}" +
            "img,svg,video{max-width:100% !important;max-height:${px(pageHeight - padTop - padBottom - 24)} !important;" +
            "height:auto !important;object-fit:contain;break-inside:avoid}" +
            "h1,h2,h3,h4,h5,h6{break-after:avoid}table{max-width:100%}"
    } else {
        // Hueco para que las barras no tapen el principio ni el final; scroll-padding deja las anclas a la vista
        val padTop = top + 72
        "html{scroll-padding-top:${padTop}px}" +
            "body{margin:0 auto !important;padding:${padTop}px 1.25em ${bottom + 88}px !important;max-width:40em;line-height:1.6;overflow-wrap:break-word}" +
            "img,svg,video{max-width:100% !important;height:auto !important}" +
            ".visor-siguiente{margin:3em 0 1em;text-align:center}" +
            ".visor-siguiente a{display:inline-block;padding:.8em 1.4em;border:1px solid $link;border-radius:2em;text-decoration:none;font-family:sans-serif;font-size:.95em}" +
            ".visor-fin{margin:3em 0;text-align:center;font-family:sans-serif;opacity:.6}"
    }
    val css = "html{-webkit-text-size-adjust:100%}pre{white-space:pre-wrap}" + colors + fontCss + layout
    return ReaderStyle(android.graphics.Color.parseColor(bg), android.graphics.Color.parseColor(fg), link, css)
}

private class ReaderPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("lector", Context.MODE_PRIVATE)

    /** 125 %: tamaño cómodo con presbicia leve sin llegar a cortar demasiado las líneas. */
    var zoom: Int
        get() = prefs.getInt("zoom", 125)
        set(value) = prefs.edit().putInt("zoom", value).apply()
    var theme: ReaderTheme
        get() = enumPref("tema", ReaderTheme.SYSTEM)
        set(value) = prefs.edit().putString("tema", value.name).apply()
    var font: ReaderFont
        get() = enumPref("letra", ReaderFont.SANS)
        set(value) = prefs.edit().putString("letra", value.name).apply()
    var columns: PageColumns
        get() = enumPref("paginas", PageColumns.AUTO)
        set(value) = prefs.edit().putString("paginas", value.name).apply()
    var paged: Boolean
        get() = prefs.getBoolean("paginado", true)
        set(value) = prefs.edit().putBoolean("paginado", value).apply()
    var volumeKeys: Boolean
        get() = prefs.getBoolean("teclasVolumen", true)
        set(value) = prefs.edit().putBoolean("teclasVolumen", value).apply()
    var hintSeen: Boolean
        get() = prefs.getBoolean("ayudaVista", false)
        set(value) = prefs.edit().putBoolean("ayudaVista", value).apply()

    private inline fun <reified T : Enum<T>> enumPref(key: String, default: T): T =
        prefs.getString(key, null)?.let { name -> enumValues<T>().firstOrNull { it.name == name } } ?: default
}

@SuppressLint("ViewConstructor")
private class ReaderWebView(context: Context) : WebView(context) {
    var onResize: () -> Unit = {}

    /** El lector ha elegido «Nota» en el menú de la selección; [finish] cierra el menú. */
    var onNote: (finish: () -> Unit) -> Unit = {}

    /** Hay texto seleccionado (menú de selección abierto): un toque lo suelta, no pasa página. */
    var selecting = false
        private set

    override fun startActionMode(callback: ActionMode.Callback?, type: Int): ActionMode? =
        super.startActionMode(callback?.let(::NoteActionCallback), type)?.let(::SelectionMode)

    override fun startActionMode(callback: ActionMode.Callback?): ActionMode? =
        super.startActionMode(callback?.let(::NoteActionCallback))

    /**
     * El menú de la selección, sin quedarse escondido. Mientras se arrastra un tirador, el WebView lo
     * oculta y al soltar lo abre de nuevo; pero si la selección toca un párrafo que viene de la página
     * anterior, ese segundo paso no llega y lo sigue ocultando sin fin. Aquí, si la selección lleva un
     * momento quieta y el menú continúa oculto, se muestra; si vuelve a moverse, se oculta otra vez.
     */
    private inner class SelectionMode(private val mode: ActionMode) : ActionMode() {
        private var hidden = false
        private var forced = false
        private val lastRect = Rect()
        private val show = Runnable {
            if (hidden && selecting) {
                forced = true
                mode.hide(0)
                mode.invalidateContentRect()
            }
        }

        override fun hide(duration: Long) {
            val hide = duration != 0L
            if (hide && forced) return
            if (hide && !hidden) waitForRest()
            if (!hide) stopWaiting()
            hidden = hide
            mode.hide(duration)
        }

        override fun invalidateContentRect() {
            mode.invalidateContentRect()
            if (contentRect == lastRect) return
            lastRect.set(contentRect)
            if (!hidden) return
            if (forced) {
                forced = false
                mode.hide(DEFAULT_HIDE_DURATION.toLong())
            }
            waitForRest()
        }

        private fun waitForRest() {
            removeCallbacks(show)
            postDelayed(show, MENU_REST_MS)
        }

        private fun stopWaiting() {
            removeCallbacks(show)
            forced = false
        }

        override fun finish() {
            stopWaiting()
            mode.finish()
        }

        override fun setTitle(title: CharSequence?) { mode.title = title }
        override fun setTitle(resId: Int) = mode.setTitle(resId)
        override fun setSubtitle(subtitle: CharSequence?) { mode.subtitle = subtitle }
        override fun setSubtitle(resId: Int) = mode.setSubtitle(resId)
        override fun setCustomView(view: View?) { mode.customView = view }
        override fun setType(type: Int) { mode.type = type }
        override fun getType(): Int = mode.type
        override fun invalidate() = mode.invalidate()
        override fun getMenu(): Menu = mode.menu
        override fun getTitle(): CharSequence? = mode.title
        override fun getSubtitle(): CharSequence? = mode.subtitle
        override fun getCustomView(): View? = mode.customView
        override fun getMenuInflater(): MenuInflater = mode.menuInflater
        override fun onWindowFocusChanged(hasWindowFocus: Boolean) = mode.onWindowFocusChanged(hasWindowFocus)
    }

    /** Dónde está la selección, según el último aviso del WebView. */
    private val contentRect = Rect()

    /** Añade «Nota» al principio del menú que Android muestra al seleccionar texto. */
    private inner class NoteActionCallback(private val inner: ActionMode.Callback) : ActionMode.Callback2() {
        private fun addItem(menu: Menu) {
            if (menu.findItem(NOTE_ITEM) == null) {
                menu.add(Menu.NONE, NOTE_ITEM, 0, context.getString(R.string.note)).setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS)
            }
        }

        override fun onCreateActionMode(mode: ActionMode, menu: Menu): Boolean {
            val created = inner.onCreateActionMode(mode, menu)
            if (created) {
                selecting = true
                addItem(menu)
            }
            return created
        }

        override fun onPrepareActionMode(mode: ActionMode, menu: Menu): Boolean {
            val changed = inner.onPrepareActionMode(mode, menu)
            addItem(menu)
            return changed
        }

        override fun onActionItemClicked(mode: ActionMode, item: MenuItem): Boolean {
            if (item.itemId != NOTE_ITEM) return inner.onActionItemClicked(mode, item)
            // El menú se cierra después de leer la selección: al cerrarse, la selección se pierde
            onNote { mode.finish() }
            return true
        }

        override fun onDestroyActionMode(mode: ActionMode) {
            selecting = false
            inner.onDestroyActionMode(mode)
        }

        override fun onGetContentRect(mode: ActionMode, view: View, outRect: Rect) {
            if (inner is ActionMode.Callback2) inner.onGetContentRect(mode, view, outRect) else super.onGetContentRect(mode, view, outRect)
            contentRect.set(outRect)
        }
    }

    fun maxScroll() = computeVerticalScrollRange() - computeVerticalScrollExtent()

    fun scrollFraction(): Float {
        val max = maxScroll()
        return if (max <= 0) 0f else (scrollY.toFloat() / max).coerceIn(0f, 1f)
    }

    fun scrollToFraction(f: Float) {
        scrollTo(0, (maxScroll() * f).roundToInt().coerceAtLeast(0))
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        // Al plegar, desplegar o girar cambia el tamaño y el texto se recoloca
        if (oldw != 0 && oldh != 0 && (w != oldw || h != oldh)) onResize()
    }
}

/** Estado de la lectura y puente entre el WebView y el libro. */
private class ReaderController(private val context: Context, val epub: EpubFile, startChapter: Int, startFraction: Float, startProgress: Float) {
    val spine = epub.pkg.spine
    var chapter by mutableIntStateOf(startChapter.coerceIn(0, spine.lastIndex))
        private set

    /** Proporción leída del capítulo (0–1), común a los dos modos de lectura. */
    var fraction by mutableFloatStateOf(startFraction.coerceIn(0f, 1f))
        private set
    var page by mutableIntStateOf(0)
        private set
    var pageCount by mutableIntStateOf(1)
        private set

    /** El capítulo cabe entero en la pantalla: su principio es también su final. */
    private var wholeChapter by mutableStateOf(ShelfRules.atEnd(startProgress))

    var paged = true
    @Volatile var css = ""
    lateinit var web: ReaderWebView

    /** Se llama al cambiar de capítulo o de página y al dejar de desplazarse: guarda la posición. */
    var onPositionChange: () -> Unit = {}

    /** Al pasar página se recogen las barras, que si no tapan el principio y el final del texto. */
    var onTurn: () -> Unit = {}

    /** Un enlace hacia fuera del libro que el lector ha tocado: se pregunta antes de abrirlo. */
    var onExternalLink: (Uri) -> Unit = {}

    /** El capítulo ya está colocado (tras cargarlo, recolocarlo o pasar página): la voz lo necesita. */
    var onLaidOut: () -> Unit = {}

    /** El lector ha movido el texto a mano: la lectura en voz alta seguirá desde lo que se ve. */
    var onUserMove: () -> Unit = {}

    /** En vertical continuo, el lector empieza (true) o acaba (false) de desplazar el texto con el dedo. */
    var onUserScroll: (Boolean) -> Unit = {}

    /** Hay un dedo sobre el texto: los desplazamientos de ahora son del lector, no de la voz. */
    var touching = false
        set(value) {
            field = value
            if (!value && userScrolling) {
                web.removeCallbacks(endUserScroll)
                web.postDelayed(endUserScroll, SCROLL_IDLE_MS)
            }
        }
    private var userScrolling = false
    private val endUserScroll = Runnable {
        if (touching) return@Runnable
        userScrolling = false
        onUserScroll(false)
    }
    var onRendererGone: () -> Unit = {}

    /** Notas del libro (todas); se marcan las del capítulo que se muestra. */
    var notes: () -> List<Note> = { emptyList() }

    /** Color de las marcas de nota: el de los enlaces del tema. */
    @Volatile var noteColor = "#1F5FA8"

    /** Fondo oscuro: el resaltado de las notas y de la voz se atenúa para no quitar contraste. */
    @Volatile var darkPage = false

    /** Nota a la que se va desde la lista: en vertical continuo se desplaza hasta ella al cargar. */
    private var pendingNote: String? = null
    private var pending: Float? = null
    private var pendingAnchor: String? = null
    private var restoring = false

    private val sizes = spine.map { epub.size(it).toDouble() }
    private val before = sizes.runningFold(0.0) { a, b -> a + b }
    val progress: Float
        get() = when {
            wholeChapter && chapter == spine.lastIndex -> 1f
            else -> ((before[chapter] + fraction * sizes[chapter]) / before.last()).toFloat().coerceIn(0f, 1f)
        }

    /** Título de cada capítulo según el índice; si no figura, el del anterior que sí figure. */
    val chapterTitles: List<String?> = run {
        var last: String? = null
        spine.map { path -> epub.toc.firstOrNull { it.path.equals(path, true) }?.title?.also { last = it } ?: last }
    }

    private val reveal = Runnable { web.alpha = 1f }
    private val saveWhenIdle = Runnable { onPositionChange() }

    fun indexOf(path: String) = spine.indexOfFirst { it.equals(path, ignoreCase = true) }

    fun go(index: Int, fragment: String? = null, at: Float = 0f) {
        if (index !in spine.indices) return
        if (index != chapter) wholeChapter = false
        chapter = index
        fraction = if (fragment == null) at else 0f
        if (paged) {
            pending = fraction
            pendingAnchor = fragment
            page = 0
            pageCount = 1
            // Oculto hasta colocarse en su página, para no enseñar antes la primera
            web.alpha = 0f
            web.removeCallbacks(reveal)
            web.postDelayed(reveal, 1500)
            web.loadUrl(pathUrl(spine[index]))
        } else {
            web.alpha = 1f
            pending = if (fragment == null) at else null
            restoring = fragment == null
            web.loadUrl(pathUrl(spine[index]) + (fragment?.let { "#" + Uri.encode(it) } ?: ""))
        }
        onPositionChange()
    }

    fun reload() = go(chapter, null, fraction)

    /** Tras cambiar el tamaño de letra o el ancho, recupera la misma proporción del capítulo. */
    fun keepPosition() {
        if (paged) {
            web.postDelayed({ layout() }, 120)
        } else {
            pending = fraction
            restoring = true
            applyPendingScroll()
        }
    }

    /** Programa que pone las marcas de las notas del capítulo actual. */
    private fun notesScript(): String {
        val list = JSONArray()
        notes().filter { it.chapter == chapter }.forEach { n ->
            list.put(JSONObject().put("id", n.id).put("start", n.start).put("end", n.end).put("quote", n.quote))
        }
        return "$NOTES_SCRIPT __n.apply($list, ${JSONObject.quote(noteColor)}, $darkPage);"
    }

    /** Vuelve a poner las marcas tras guardar o borrar una nota, sin moverse de la página. */
    fun refreshNotes() {
        if (paged) {
            web.evaluateJavascript("${notesScript()} window.__v ? __v.turn(0) : ''") { raw -> applyPages(raw?.trim('"')) }
        } else {
            web.evaluateJavascript(notesScript(), null)
        }
    }

    /** Lleva a una nota guardada. */
    fun goToNote(note: Note) {
        onUserMove()
        pendingNote = note.id
        go(note.chapter, "visor-nota-${note.id}")
    }

    /** Lee el texto seleccionado; [onResult] recibe null si no había selección válida. */
    fun captureSelection(onResult: (Note?) -> Unit) {
        val at = chapter
        web.evaluateJavascript("$NOTES_SCRIPT __n.capture()") { raw ->
            val json = runCatching { JSONArray("[$raw]").getString(0) }.getOrNull()
            val o = json?.takeIf { it.startsWith("{") }?.let { runCatching { JSONObject(it) }.getOrNull() }
            if (o == null || at != chapter) {
                onResult(null)
                return@evaluateJavascript
            }
            val start = o.getInt("start")
            val total = o.optInt("total", 0).coerceAtLeast(1)
            val chapterFraction = (start.toFloat() / total).coerceIn(0f, 1f)
            onResult(
                Note(
                    id = java.lang.Long.toString(System.currentTimeMillis(), 36) + (0..999).random(),
                    chapter = at,
                    chapterTitle = chapterTitles[at],
                    start = start,
                    end = o.getInt("end"),
                    quote = o.getString("text"),
                    comment = "",
                    progress = ((before[at] + chapterFraction * sizes[at]) / before.last()).toFloat().coerceIn(0f, 1f),
                    createdAt = System.currentTimeMillis(),
                ),
            )
        }
    }

    fun onPageFinished() {
        if (!paged) {
            // Con las imágenes ya colocadas, que pueden alargar el capítulo
            val shown = chapter
            web.postDelayed({ if (!paged && chapter == shown && web.contentHeight > 0) updateWholeChapter(web.maxScroll() <= 0) }, 500)
            web.evaluateJavascript(notesScript(), null)
            pendingNote?.let { id -> web.evaluateJavascript("window.__n && __n.reveal(${JSONObject.quote(id)})", null) }
            pendingNote = null
        }
        when {
            paged -> layout()
            pending == null -> {
                restoring = false
                onLaidOut()
            }
            else -> {
                applyPendingScroll()
                onLaidOut()
            }
        }
    }

    /** Pone la página que pide la lectura en voz alta para que se vea la frase que suena. */
    fun showPage(result: String) {
        if (applyPages(result)) {
            web.removeCallbacks(saveWhenIdle)
            web.postDelayed(saveWhenIdle, 800)
        }
    }

    fun onScrolled() {
        if (paged || restoring) return
        fraction = web.scrollFraction()
        if (touching || userScrolling) {
            if (!userScrolling) {
                userScrolling = true
                onUserScroll(true)
            }
            // Acaba cuando el texto deja de moverse, también tras el impulso del dedo
            web.removeCallbacks(endUserScroll)
            web.postDelayed(endUserScroll, SCROLL_IDLE_MS)
        }
        // Guarda el punto de lectura cuando se deja de desplazar, por si el sistema cierra la app
        web.removeCallbacks(saveWhenIdle)
        web.postDelayed(saveWhenIdle, 1500)
    }

    /** Pasa página; al salirse del capítulo continúa en el siguiente o en el final del anterior. */
    fun turn(delta: Int, byGesture: Boolean = true) {
        if (!paged) return
        if (byGesture) onTurn()
        onUserMove()
        web.evaluateJavascript("window.__v ? __v.turn($delta) : ''") { raw ->
            when (val result = raw?.trim('"')) {
                "prev" -> if (chapter > 0) go(chapter - 1, at = 1f)
                "next" -> if (chapter < spine.lastIndex) go(chapter + 1)
                else -> if (applyPages(result)) {
                    web.removeCallbacks(saveWhenIdle)
                    web.postDelayed(saveWhenIdle, 800)
                    onLaidOut()
                }
            }
        }
    }

    /** Capítulo en el que cae una proporción del libro entero. */
    fun chapterAt(progress: Float): Int {
        val target = progress.coerceIn(0f, 1f) * before.last()
        return spine.indices.firstOrNull { target < before[it + 1] } ?: spine.lastIndex
    }

    /** Salta a una proporción del libro entero (barra de progreso). */
    fun seek(progress: Float) {
        onUserMove()
        val index = chapterAt(progress)
        val target = progress.coerceIn(0f, 1f) * before.last()
        go(index, at = ((target - before[index]) / sizes[index]).toFloat().coerceIn(0f, 1f))
    }

    private fun layout() {
        val target = pending ?: fraction
        val anchor = pendingAnchor?.let { JSONObject.quote(it) } ?: "null"
        pending = null
        pendingAnchor = null
        pendingNote = null
        web.evaluateJavascript("$PAGER_SCRIPT ${notesScript()} __v.layout($target, $anchor)") { raw ->
            applyPages(raw?.trim('"'))
            web.removeCallbacks(reveal)
            web.alpha = 1f
            onLaidOut()
        }
    }

    private fun applyPages(result: String?): Boolean {
        val parts = result?.split(',')?.mapNotNull { it.toIntOrNull() } ?: return false
        if (parts.size != 2) return false
        pageCount = parts[0].coerceAtLeast(1)
        page = parts[1].coerceIn(0, pageCount - 1)
        fraction = if (pageCount > 1) page.toFloat() / (pageCount - 1) else 0f
        updateWholeChapter(pageCount == 1)
        return true
    }

    private fun updateWholeChapter(whole: Boolean) {
        if (whole == wholeChapter) return
        wholeChapter = whole
        web.removeCallbacks(saveWhenIdle)
        web.postDelayed(saveWhenIdle, 800)
    }

    private fun applyPendingScroll() {
        val target = pending ?: return
        web.postDelayed({ web.scrollToFraction(target) }, 60)
        // Segundo intento: las imágenes pueden alargar el capítulo después de cargar
        web.postDelayed({
            if (pending == target) {
                web.scrollToFraction(target)
                pending = null
                restoring = false
            }
        }, 450)
    }

    fun serve(url: Uri): WebResourceResponse {
        if (url.host != HOST) return empty(403, "Forbidden")
        val path = url.path.orEmpty().removePrefix("/")
        if (path.startsWith(OWN_PREFIX)) {
            val name = path.removePrefix(OWN_PREFIX)
            if ('/' in name || !name.endsWith(".ttf")) return empty(404, "Not Found")
            return runCatching { WebResourceResponse("font/ttf", null, context.assets.open("fuentes/$name")) }
                .getOrElse { empty(404, "Not Found") }
        }
        val entry = epub.entry(path) ?: return empty(404, "Not Found")
        val ext = path.substringAfterLast('.', "").lowercase()
        return try {
            // Los enlaces no distinguen mayúsculas: un capítulo lo es también con su ruta mal escrita
            if (ext in htmlExtensions || indexOf(path) >= 0) {
                // Un capítulo desmesurado (bomba de compresión) no se carga: agotaría la memoria
                val source = epub.text(path)
                    ?: "<html><head></head><body><p>${TextUtils.htmlEncode(context.getString(R.string.chapter_too_large))}</p></body></html>"
                val html = decorate(path, source)
                WebResourceResponse("text/html", "utf-8", 200, "OK", bookPolicy, ByteArrayInputStream(html.toByteArray()))
            } else {
                // La misma política en todo lo demás: un SVG o un XML del libro también pueden llevar código
                WebResourceResponse(mimeFor(ext), null, 200, "OK", bookPolicy, epub.open(entry))
            }
        } catch (e: Throwable) {
            empty(500, "Error")
        }
    }

    fun navigate(url: Uri, byUser: Boolean): Boolean {
        // Solo se navega cuando el lector toca un enlace: un libro no puede saltar ni abrir nada por su cuenta
        if (!byUser) return true
        if (url.host == HOST) {
            onUserMove()
            val path = url.path.orEmpty().removePrefix("/")
            if (path.equals(spine[chapter], ignoreCase = true)) {
                // Ancla dentro del mismo capítulo: en vertical la resuelve el WebView; por páginas, se salta a la suya
                if (!paged) return false
                pendingAnchor = url.fragment
                layout()
                return true
            }
            val index = indexOf(path)
            if (index >= 0) go(index, url.fragment)
            return true
        }
        if (url.scheme in externalSchemes) onExternalLink(url)
        return true
    }

    private fun decorate(path: String, html: String): String {
        val head = "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1, minimum-scale=1, maximum-scale=1, user-scalable=no\"/><style>$css</style>"
        val fixed = selfClosing.replace(html) { m -> "<${m.groupValues[1]}${m.groupValues[2]}></${m.groupValues[1]}>" }
        val headMatch = headOpen.find(fixed)
        val withHead = if (headMatch != null) {
            fixed.substring(0, headMatch.range.last + 1) + head + fixed.substring(headMatch.range.last + 1)
        } else {
            head + fixed
        }
        val index = indexOf(path)
        if (index < 0) return withHead
        val footer = when {
            // Marca del final del texto: con ella se cuentan las páginas
            paged -> "<span id=\"visor-fin\"></span>"
            index < spine.lastIndex -> {
                val next = chapterTitles[index + 1]?.takeIf { it != chapterTitles[index] } ?: context.getString(R.string.next_chapter)
                "<div class=\"visor-siguiente\"><a href=\"${TextUtils.htmlEncode(pathUrl(spine[index + 1]))}\">${TextUtils.htmlEncode(next)} →</a></div>"
            }
            else -> "<div class=\"visor-fin\">${TextUtils.htmlEncode(context.getString(R.string.the_end))}</div>"
        }
        val close = bodyClose.findAll(withHead).lastOrNull()
        return if (close != null) withHead.substring(0, close.range.first) + footer + withHead.substring(close.range.first) else withHead + footer
    }

    private fun mimeFor(ext: String) = when (ext) {
        "css" -> "text/css"
        "svg" -> "image/svg+xml"
        "ttf" -> "font/ttf"
        "otf" -> "font/otf"
        "woff" -> "font/woff"
        "woff2" -> "font/woff2"
        else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
    }

    private fun empty(code: Int, reason: String) =
        WebResourceResponse("text/plain", "utf-8", code, reason, emptyMap(), ByteArrayInputStream(ByteArray(0)))
}

@SuppressLint("ClickableViewAccessibility", "SetJavaScriptEnabled")
private fun createWebView(
    context: Context,
    controller: ReaderController,
    textZoom: Int,
    background: Int,
    onNoteTap: (String) -> Unit,
    onTap: () -> Unit,
): ReaderWebView {
    val web = ReaderWebView(context)
    // JavaScript solo para la paginación propia: cada capítulo se sirve con una política que bloquea
    // el código del libro, y toda petición que no sea al propio libro se rechaza.
    web.settings.javaScriptEnabled = true
    web.settings.allowFileAccess = false
    web.settings.allowContentAccess = false
    web.settings.textZoom = textZoom
    // Sin esto, el WebView aleja la página al ver que el capítulo paginado es más ancho que la pantalla
    web.settings.useWideViewPort = false
    web.settings.loadWithOverviewMode = false
    web.overScrollMode = View.OVER_SCROLL_NEVER
    web.setBackgroundColor(background)
    web.webViewClient = object : WebViewClient() {
        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse =
            controller.serve(request.url)

        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
            controller.navigate(request.url, request.hasGesture())

        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
            // Sin esto, un libro que tumbe el motor de dibujo cerraría la app entera
            controller.onRendererGone()
            return true
        }

        override fun onPageFinished(view: WebView, url: String?) = controller.onPageFinished()
    }
    web.setOnScrollChangeListener { _, _, _, _, _ -> controller.onScrolled() }

    val swipeMin = 48 * context.resources.displayMetrics.density
    val gestures = GestureDetector(
        context,
        object : GestureDetector.SimpleOnGestureListener() {
            override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                // Un toque sobre un enlace es del enlace, no un paso de página
                val hit = web.hitTestResult.type
                if (hit == WebView.HitTestResult.SRC_ANCHOR_TYPE || hit == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE) return false
                // Con texto seleccionado, el toque solo suelta la selección
                if (web.selecting) return false
                val x = if (web.width > 0) e.x / web.width else 0.5f
                val density = context.resources.displayMetrics.density
                val js = "window.__n ? __n.hit(${e.x / density}, ${e.y / density}) : ''"
                // Primero se mira si el toque cae en la marca de una nota
                web.evaluateJavascript(js) { raw ->
                    val id = raw?.trim('"').orEmpty()
                    when {
                        id.isNotEmpty() -> onNoteTap(id)
                        !controller.paged -> onTap()
                        x < 0.3f -> controller.turn(-1)
                        x > 0.7f -> controller.turn(1)
                        else -> onTap()
                    }
                }
                return false
            }

            override fun onFling(e1: MotionEvent?, e2: MotionEvent, velocityX: Float, velocityY: Float): Boolean {
                if (!controller.paged || e1 == null) return false
                val dx = e2.x - e1.x
                val dy = e2.y - e1.y
                if (abs(dx) < swipeMin || abs(dx) < abs(dy) * 1.5f) return false
                controller.turn(if (dx < 0) 1 else -1)
                return true
            }
        },
    )
    web.setOnTouchListener { _, event ->
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> controller.touching = true
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> controller.touching = false
        }
        gestures.onTouchEvent(event)
        false
    }
    return web
}

private sealed interface Opening {
    data object Loading : Opening
    class Ready(val epub: EpubFile) : Opening
    class Failed(@StringRes val res: Int = 0, val text: String = "") : Opening
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReaderScreen(id: String?, onBack: () -> Unit) {
    val book = remember(id) { id?.let(Library::get) }
    val opening by produceState<Opening>(Opening.Loading, book?.id) {
        if (book == null) {
            value = Opening.Failed(R.string.book_gone)
            return@produceState
        }
        value = try {
            val file = Library.localFile(book)
            val epub = withContext(Dispatchers.IO) { EpubFile.open(file) }
            if (epub.drm) {
                epub.close()
                Opening.Failed(Epub.DRM_MESSAGE)
            } else {
                Opening.Ready(epub)
            }
        } catch (e: Throwable) {
            Opening.Failed(text = Library.describe(e))
        }
    }

    when (val o = opening) {
        is Opening.Ready -> {
            DisposableEffect(o.epub) { onDispose { o.epub.close() } }
            Reader(book!!, o.epub, onBack)
        }
        else -> Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(book?.title.orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
                )
            },
        ) { padding ->
            if (o is Opening.Failed) {
                CenteredMessage(stringResource(R.string.cannot_open_book), if (o.res != 0) stringResource(o.res) else o.text, Modifier.padding(padding))
            } else {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Reader(book: Book, epub: EpubFile, onBack: () -> Unit) {
    val context = LocalContext.current
    val activity = context as Activity
    val density = LocalDensity.current
    val prefs = remember { ReaderPrefs(context) }
    var zoom by remember { mutableIntStateOf(prefs.zoom) }
    var theme by remember { mutableStateOf(prefs.theme) }
    var font by remember { mutableStateOf(prefs.font) }
    var paged by remember { mutableStateOf(prefs.paged) }
    var columnsPref by remember { mutableStateOf(prefs.columns) }
    val systemDark = isSystemInDarkTheme()
    var barsVisible by rememberSaveable { mutableStateOf(true) }
    var showToc by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var externalLink by remember { mutableStateOf<Uri?>(null) }
    var volumeKeys by remember { mutableStateOf(prefs.volumeKeys) }
    var showHint by remember { mutableStateOf(!prefs.hintSeen) }
    var seeking by remember { mutableStateOf<Float?>(null) }
    val loadedNotes = remember { Notes.load(book) }
    LaunchedEffect(loadedNotes) { Notes.tellDamage(context, loadedNotes) }
    var notes by remember { mutableStateOf(loadedNotes.notes) }
    var noteDraft by remember { mutableStateOf<NoteDraft?>(null) }
    var showNotes by remember { mutableStateOf(false) }
    var deletedNote by remember { mutableStateOf<Note?>(null) }

    // Alto de las barras del sistema, medido una vez (luego se ocultan y valdría cero)
    val statusInset = WindowInsets.statusBars.getTop(density)
    val navInset = WindowInsets.navigationBars.getBottom(density)
    val insets = remember { with(density) { statusInset.toDp().value.roundToInt() to navInset.toDp().value.roundToInt() } }
    var widthDp by remember { mutableIntStateOf(0) }
    val screenWidthDp = LocalConfiguration.current.screenWidthDp

    fun columnsFor(width: Int) = when (columnsPref) {
        PageColumns.ONE -> 1
        PageColumns.TWO -> 2
        PageColumns.AUTO -> if (width >= TWO_PAGES_MIN_DP) 2 else 1
    }
    var columns by remember { mutableIntStateOf(columnsFor(screenWidthDp)) }
    var pageSize by remember { mutableStateOf(0f to 0f) }
    fun style() = readerStyle(theme, systemDark, font, paged, columns, insets.first, insets.second, pageSize.first, pageSize.second)
    var colors by remember { mutableStateOf(style()) }

    // El tamaño elegido se suma al tamaño de letra configurado en Android
    val fontScale = LocalConfiguration.current.fontScale
    fun textZoom(z: Int) = (z * fontScale).roundToInt()

    val controller = remember(epub) { ReaderController(context, epub, book.chapter, book.fraction, book.progress) }
    fun save() = Library.savePosition(book.id, controller.chapter, controller.fraction, controller.progress)
    /** Aunque no se puedan guardar, siguen en pantalla: se reintenta con el siguiente cambio. */
    fun storeNotes(list: List<Note>): Boolean {
        notes = list.sortedWith(Notes.order)
        val saved = Notes.save(book, notes)
        if (!saved) Toast.makeText(context, context.getString(R.string.notes_save_failed), Toast.LENGTH_LONG).show()
        controller.refreshNotes()
        return saved
    }
    val web = remember(controller) {
        controller.css = colors.css
        controller.paged = paged
        createWebView(
            context,
            controller,
            textZoom(zoom),
            colors.background,
            onNoteTap = { id -> notes.firstOrNull { it.id == id }?.let { noteDraft = NoteDraft(it, isNew = false) } },
        ) { barsVisible = !barsVisible }.also {
            controller.web = it
            controller.notes = { notes }
            controller.noteColor = colors.link
            controller.darkPage = isDark(colors.background)
            it.onNote = { finish ->
                controller.captureSelection { note ->
                    finish()
                    if (note == null) {
                        Toast.makeText(context, context.getString(R.string.selection_failed), Toast.LENGTH_SHORT).show()
                    } else {
                        noteDraft = NoteDraft(note, isNew = true)
                    }
                }
            }
            controller.onPositionChange = { save() }
            // Con TalkBack las barras se quedan: en ellas están los botones de pasar página
            val accessibility = context.getSystemService(AccessibilityManager::class.java)
            controller.onTurn = { if (accessibility?.isTouchExplorationEnabled != true) barsVisible = false }
            controller.onExternalLink = { externalLink = it }
            controller.onRendererGone = {
                Toast.makeText(context, context.getString(R.string.book_cannot_show), Toast.LENGTH_LONG).show()
                onBack()
            }
        }
    }

    /** Aplica los ajustes actuales. Recarga el capítulo, que es lo que lleva los estilos. */
    fun restyle() {
        pageSize = web.width / density.density to web.height / density.density
        val s = style()
        colors = s
        controller.css = s.css
        controller.noteColor = s.link
        controller.darkPage = isDark(s.background)
        controller.paged = paged
        web.setBackgroundColor(s.background)
        controller.reload()
    }

    web.onResize = {
        widthDp = (web.width / density.density).roundToInt()
        if (paged) {
            // Las páginas dependen del tamaño exacto de la pantalla: se vuelven a maquetar
            columns = columnsFor(widthDp)
            restyle()
        } else {
            controller.keepPosition()
        }
    }

    // La primera carga espera a que el lector tenga tamaño, que es lo que mide las páginas
    LaunchedEffect(controller) {
        web.doOnLayout {
            widthDp = (web.width / density.density).roundToInt()
            columns = columnsFor(widthDp)
            restyle()
        }
    }
    var laidOut by remember(controller) { mutableStateOf(false) }
    val voice = remember(controller) {
        ReadAloud(
            context,
            ReaderHooks(
                bookId = book.id,
                bookTitle = book.title,
                cover = book.cover,
                chapterTitle = { controller.chapterTitles[controller.chapter] ?: context.getString(R.string.chapter_n, controller.chapter + 1) },
                web = { web },
                chapter = { controller.chapter },
                isLastChapter = { controller.chapter >= controller.spine.lastIndex },
                nextChapter = { controller.go(controller.chapter + 1) },
                onPage = controller::showPage,
                keepScreenOn = { on ->
                    if (on) activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    else activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                },
            ),
        ).also { voice ->
            controller.onLaidOut = {
                laidOut = true
                ResumeReading.shown(context)
                voice.laidOut()
            }
            controller.onUserMove = voice::userMoved
            controller.onUserScroll = voice::userScrolling
        }
    }
    var showSpeed by remember { mutableStateOf(false) }

    DisposableEffect(web) { onDispose { web.destroy() } }
    DisposableEffect(voice) { onDispose { voice.release() } }
    // La lectura en voz alta sigue al salir de la app o apagar la pantalla (ReadingService)
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { save() }
    // Al volver a un libro que ya estaba abierto no se vuelve a colocar
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { if (laidOut) ResumeReading.shown(context) }

    // Teclado y botones de volumen: otra forma de pasar página, también con lector de pantalla
    DisposableEffect(controller) {
        val reader = activity as? ReaderActivity
        reader?.onKey = { code, down ->
            // Mientras suena la voz, los botones de volumen son para el volumen
            val volume = volumeKeys && !voice.playing
            val delta = when (code) {
                KeyEvent.KEYCODE_VOLUME_DOWN -> if (volume) 1 else 0
                KeyEvent.KEYCODE_VOLUME_UP -> if (volume) -1 else 0
                KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_PAGE_DOWN, KeyEvent.KEYCODE_SPACE -> 1
                KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_PAGE_UP -> -1
                else -> 0
            }
            if (delta != 0 && controller.paged) {
                if (down) controller.turn(delta)
                true
            } else {
                false
            }
        }
        onDispose { reader?.onKey = null }
    }

    LaunchedEffect(barsVisible) {
        val bars = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
        bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (barsVisible) bars.show(WindowInsetsCompat.Type.systemBars()) else bars.hide(WindowInsetsCompat.Type.systemBars())
    }

    val percent = (controller.progress * 100).roundToInt()
    val positionLabel = stringResource(R.string.book_position)

    Box(Modifier.fillMaxSize().background(Color(colors.background))) {
        AndroidView(factory = { web }, modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.displayCutout))

        // Con las barras ocultas queda un indicador discreto de por dónde se va
        if (paged && !barsVisible) {
            StatusLine(
                stringResource(R.string.page_status_short, controller.page + 1, controller.pageCount, controller.chapter + 1, percent),
                color = Color(colors.foreground).copy(alpha = 0.8f),
                // Margen ancho solo con la voz en marcha, para no quedar bajo su botón de pausa
                modifier = Modifier.align(Alignment.BottomCenter)
                    .padding(horizontal = if (voice.active) 64.dp else 16.dp)
                    .padding(bottom = (insets.second + 12).dp),
            )
        }

        AnimatedVisibility(barsVisible, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.TopCenter)) {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
                title = {
                    Column {
                        Text(book.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                        controller.chapterTitles[controller.chapter]?.let {
                            Text(
                                it,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                actions = {
                    if (!voice.active) {
                        IconButton(onClick = voice::start) { Icon(VoiceIcons.Headphones, stringResource(R.string.read_aloud)) }
                    }
                    IconButton(onClick = {
                        deletedNote = null
                        showNotes = true
                    }) { Icon(NoteIcon, stringResource(R.string.notes)) }
                    IconButton(onClick = { showToc = true }) { Icon(Icons.Filled.Menu, stringResource(R.string.toc)) }
                    TextButton(onClick = { showSettings = true }) { Text("Aa", style = MaterialTheme.typography.titleMedium) }
                },
            )
        }

        AnimatedVisibility(barsVisible, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.BottomCenter)) {
            Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
              Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
                if (voice.active) {
                    VoicePlayer(voice, onSpeed = { showSpeed = true }, modifier = Modifier.padding(horizontal = 8.dp).padding(top = 4.dp))
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
                ) {
                    if (paged) {
                        IconButton(onClick = { controller.turn(-1, byGesture = false) }) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, stringResource(R.string.prev_page))
                        }
                    }
                    Column(Modifier.weight(1f).padding(horizontal = if (paged) 4.dp else 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        val target = seeking
                        // El mismo formato que el pie con las barras ocultas
                        StatusLine(
                            when {
                                target != null -> stringResource(R.string.go_to_percent, (target * 100).roundToInt(), controller.chapterAt(target) + 1)
                                paged -> stringResource(R.string.page_status_short, controller.page + 1, controller.pageCount, controller.chapter + 1, percent)
                                else -> stringResource(R.string.chapter_status, controller.chapter + 1, percent)
                            },
                            color = LocalContentColor.current,
                        )
                        // Arrastrando se salta a cualquier punto del libro
                        Slider(
                            value = target ?: controller.progress,
                            onValueChange = { seeking = it },
                            onValueChangeFinished = {
                                seeking?.let(controller::seek)
                                seeking = null
                            },
                            modifier = Modifier.fillMaxWidth().semantics { contentDescription = positionLabel },
                        )
                    }
                    if (paged) {
                        IconButton(onClick = { controller.turn(1, byGesture = false) }) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(R.string.next_page))
                        }
                    }
                }
              }
            }
        }

        // Con las barras ocultas, la voz se puede pausar sin sacar el menú
        AnimatedVisibility(
            voice.active && !barsVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = (insets.second + 4).dp),
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.92f),
                shadowElevation = 3.dp,
            ) {
                IconButton(onClick = voice::toggle, enabled = !voice.preparing) {
                    if (voice.playing) Icon(VoiceIcons.Pause, stringResource(R.string.pause_reading)) else Icon(Icons.Filled.PlayArrow, stringResource(R.string.resume_reading))
                }
            }
        }
    }

    // Primera vez: dónde tocar para pasar página
    if (paged && showHint) {
        fun dismiss() {
            showHint = false
            prefs.hintSeen = true
        }
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.9f)).clickable(onClickLabel = stringResource(R.string.got_it)) { dismiss() }) {
            Row(Modifier.fillMaxSize()) {
                @Composable
                fun zone(weight: Float, text: String) = Box(Modifier.weight(weight).fillMaxSize().padding(8.dp), contentAlignment = Alignment.Center) {
                    Text(text, color = Color.White, textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium.copy(hyphens = Hyphens.Auto))
                }
                zone(0.3f, stringResource(R.string.hint_prev))
                zone(0.4f, stringResource(R.string.hint_center))
                zone(0.3f, stringResource(R.string.hint_next))
            }
            Button(onClick = { dismiss() }, modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 48.dp)) {
                Text(stringResource(R.string.got_it))
            }
        }
    }

    externalLink?.let { link ->
        AlertDialog(
            onDismissRequest = { externalLink = null },
            title = { Text(stringResource(R.string.open_link_q)) },
            text = { Text(stringResource(R.string.open_link_detail, link.toString())) },
            confirmButton = {
                TextButton(onClick = {
                    externalLink = null
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, link)) }
                }) { Text(stringResource(R.string.open)) }
            },
            dismissButton = { TextButton(onClick = { externalLink = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }

    voice.missingVoice?.let { language ->
        AlertDialog(
            onDismissRequest = voice::dismissMissingVoice,
            title = { Text(stringResource(R.string.missing_voice, language)) },
            text = {
                Text(
                    stringResource(if (voice.googleVoiceInstalled) R.string.missing_voice_google else R.string.missing_voice_install, language),
                )
            },
            confirmButton = {
                Row {
                    if (!voice.googleVoiceInstalled) {
                        TextButton(onClick = {
                            voice.changeVoice()
                            openVoiceStore(context)
                        }) { Text(stringResource(R.string.install)) }
                    }
                    TextButton(onClick = {
                        voice.changeVoice()
                        openVoiceSettings(context)
                    }) { Text(stringResource(R.string.voice_settings)) }
                }
            },
            dismissButton = { TextButton(onClick = voice::readAnyway) { Text(stringResource(R.string.read_anyway)) } },
        )
    }

    if (showSpeed) {
        AlertDialog(
            onDismissRequest = { showSpeed = false },
            title = { Text(stringResource(R.string.voice_speed)) },
            text = {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ReadAloud.rates.forEach { r ->
                        FilterChip(selected = r == voice.rate, onClick = { voice.changeRate(r) }, label = { Text(rateLabel(r)) })
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showSpeed = false }) { Text(stringResource(R.string.done)) } },
        )
    }

    noteDraft?.let { draft ->
        NoteDialog(
            draft,
            onSave = { note ->
                noteDraft = null
                val saved = storeNotes(if (draft.isNew) notes + note else notes.map { if (it.id == note.id) note else it })
                if (saved && draft.isNew) Toast.makeText(context, context.getString(R.string.note_saved), Toast.LENGTH_SHORT).show()
            },
            onDelete = { note ->
                noteDraft = null
                deletedNote = note
                if (storeNotes(notes.filterNot { it.id == note.id })) Toast.makeText(context, context.getString(R.string.note_deleted), Toast.LENGTH_SHORT).show()
            },
            onDismiss = { noteDraft = null },
        )
    }

    if (showNotes) {
        ModalBottomSheet(onDismissRequest = { showNotes = false }) {
            NotesList(
                notes,
                deletedNote,
                onOpen = { note ->
                    showNotes = false
                    controller.goToNote(note)
                },
                onEdit = { noteDraft = NoteDraft(it, isNew = false) },
                onDelete = { note ->
                    deletedNote = note
                    storeNotes(notes.filterNot { it.id == note.id })
                },
                onUndo = {
                    deletedNote?.let { storeNotes(notes + it) }
                    deletedNote = null
                },
                onExport = { Notes.share(context, book, notes) },
            )
        }
    }

    if (showToc) {
        ModalBottomSheet(onDismissRequest = { showToc = false }) {
            TocList(controller) { entry ->
                showToc = false
                voice.userMoved()
                val index = controller.indexOf(entry.path)
                if (index >= 0) controller.go(index, entry.fragment)
            }
        }
    }

    if (showSettings) {
        ModalBottomSheet(onDismissRequest = { showSettings = false }) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 24.dp),
            ) {
                Text(stringResource(R.string.text_size), style = MaterialTheme.typography.labelLarge)
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 8.dp)) {
                    fun setZoom(z: Int) {
                        zoom = z
                        prefs.zoom = z
                        web.settings.textZoom = textZoom(z)
                        controller.keepPosition()
                    }
                    OutlinedButton(onClick = { setZoom(zoom - 5) }, enabled = zoom > 60) { Text("A−") }
                    Text("$zoom %", textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                    OutlinedButton(onClick = { setZoom(zoom + 5) }, enabled = zoom < 300) { Text("A+") }
                }

                @Composable
                fun <T> choice(title: String, options: List<T>, selected: T, label: @Composable (T) -> String, onSelect: (T) -> Unit) {
                    Text(title, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 16.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                        options.forEach { option ->
                            FilterChip(selected = option == selected, onClick = { onSelect(option) }, label = { Text(label(option)) })
                        }
                    }
                }

                choice(stringResource(R.string.font_type), ReaderFont.entries, font, { it.display ?: stringResource(it.label) }) {
                    font = it
                    prefs.font = it
                    restyle()
                }
                choice(stringResource(R.string.theme), ReaderTheme.entries, theme, { stringResource(it.label) }) {
                    theme = it
                    prefs.theme = it
                    restyle()
                }
                choice(stringResource(R.string.page_turn), listOf(true, false), paged, { stringResource(if (it) R.string.horizontal else R.string.vertical_scroll) }) {
                    paged = it
                    prefs.paged = it
                    restyle()
                }
                if (paged) {
                    choice(stringResource(R.string.pages_per_screen), PageColumns.entries, columnsPref, { stringResource(it.label) }) {
                        columnsPref = it
                        prefs.columns = it
                        columns = columnsFor(if (widthDp > 0) widthDp else screenWidthDp)
                        restyle()
                    }
                    choice(stringResource(R.string.volume_keys), listOf(true, false), volumeKeys, { stringResource(if (it) R.string.yes else R.string.no) }) {
                        volumeKeys = it
                        prefs.volumeKeys = it
                    }
                }
            }
        }
    }
}

/** Línea de posición: siempre en una línea; si no cabe, la letra se reduce un poco antes de cortarse. */
@Composable
private fun StatusLine(text: String, color: Color, modifier: Modifier = Modifier) {
    val style = MaterialTheme.typography.labelMedium
    androidx.compose.foundation.text.BasicText(
        text,
        modifier = modifier,
        style = style.copy(color = color, textAlign = TextAlign.Center),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = style.fontSize, stepSize = 0.5.sp),
    )
}

private fun rateLabel(r: Float) = (if (r % 1f == 0f) r.toInt().toString() else r.toString().replace('.', ',')) + "×"

/** Controles de la lectura en voz alta, encima de la barra de progreso. */
@Composable
private fun VoicePlayer(voice: ReadAloud, onSpeed: () -> Unit, modifier: Modifier = Modifier) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier.fillMaxWidth()) {
        Icon(VoiceIcons.Headphones, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 8.dp))
        Text(
            when {
                voice.preparing -> stringResource(R.string.voice_preparing)
                voice.playing -> stringResource(R.string.voice_reading)
                else -> stringResource(R.string.voice_paused)
            },
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onSpeed) { Text(rateLabel(voice.rate)) }
        FilledTonalIconButton(onClick = voice::toggle, enabled = !voice.preparing) {
            if (voice.playing) Icon(VoiceIcons.Pause, stringResource(R.string.pause_reading)) else Icon(Icons.Filled.PlayArrow, stringResource(R.string.resume_reading))
        }
        IconButton(onClick = voice::stop) { Icon(Icons.Filled.Close, stringResource(R.string.stop_reading)) }
    }
}

@Composable
private fun TocList(controller: ReaderController, onSelect: (TocEntry) -> Unit) {
    val context = LocalContext.current
    val entries = remember(controller) {
        controller.epub.toc.ifEmpty { controller.spine.mapIndexed { i, path -> TocEntry(context.getString(R.string.chapter_n, i + 1), path, 0) } }
    }
    val current = remember(entries, controller.chapter) {
        val chapters = entries.map { controller.indexOf(it.path) }
        chapters.indexOfFirst { it == controller.chapter }.takeIf { it >= 0 }
            ?: chapters.indexOfLast { it in 0 until controller.chapter }
    }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = maxOf(0, current - 2))
    Text(stringResource(R.string.toc), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
    LazyColumn(state = listState, modifier = Modifier.navigationBarsPadding()) {
        itemsIndexed(entries) { i, entry ->
            Text(
                entry.title,
                style = if (entry.depth == 0) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.bodyMedium,
                color = if (i == current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                fontWeight = if (i == current) FontWeight.SemiBold else FontWeight.Normal,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelect(entry) }
                    .padding(start = (24 + 16 * entry.depth).dp, end = 24.dp, top = 12.dp, bottom = 12.dp),
            )
        }
    }
}

/** Ajustes de salida de texto a voz del sistema; si la capa del fabricante no los tiene, los generales. */
private fun openVoiceSettings(context: Context) {
    val tts = Intent("com.android.settings.TTS_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(tts) }.onFailure {
        runCatching { context.startActivity(Intent(android.provider.Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}

/** Ficha de las voces de Google en la tienda (o en la web, si no hay tienda). */
private fun openVoiceStore(context: Context) {
    val id = ReadAloud.GOOGLE_TTS
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$id")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.onFailure {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$id")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}
