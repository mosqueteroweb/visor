package com.visor.archivos.libros

import com.visor.archivos.R

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.webkit.WebView
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import java.util.Locale
import org.json.JSONObject

/**
 * Frases del capítulo y resaltado de la que se lee. Recorre el texto visible del capítulo, lo parte
 * en frases y guarda dónde empieza y acaba cada una para resaltarla y llevar la página hasta ella.
 * Como la paginación, solo lo ejecuta la app: el código del libro está bloqueado.
 */
private const val SPEECH_SCRIPT = """
(function(){
  if (window.__t) return;
  var b = document.body;
  var st = document.createElement('style');
  // Azul suave: el amarillo es el de las notas. El tono lo ajusta el lector según el tema (--visor-voz)
  st.textContent = '::highlight(visor-voz){background-color:var(--visor-voz,rgba(66,133,244,.26))}';
  (document.head || document.documentElement).appendChild(st);
  var SKIP = {SCRIPT:1, STYLE:1, NOSCRIPT:1, RT:1, RP:1, svg:1, SVG:1, TITLE:1};
  var INLINE = /^(inline|contents|ruby)/;
  var CLOSE = /[»"”’)\]]/;
  // Abreviaturas frecuentes: su punto no acaba la frase (sin él, la voz hace una pausa en «Sr. García»)
  var ABBR = {};
  ('sr sra srta sres sras dr dra dres dras d dña ud uds vd vds lic ing arq prof profa sto sta pág págs pp cap caps vol vols núm nº art fig ej aprox av avda cía col dpto ed admón atte etc ss mr mrs ms st vs p.ej e.g i.e a.c d.c s.a').split(' ').forEach(function(w){ ABBR[w] = 1; });
  function abbreviation(text){
    // El texto acaba en el punto: se mira la palabra que lo precede
    if (/^\d+\.$/.test(text)) return true;
    var m = /([\p{L}.º]+)\.$/u.exec(text);
    if (!m) return false;
    var w = m[1].toLowerCase();
    return w.length === 1 || ABBR[w] === 1;
  }
  var blocks = new Map();
  function skipped(n){
    for (var p = n.parentNode; p && p !== b; p = p.parentNode) {
      if (SKIP[p.nodeName] || p.id === 'visor-fin' || (p.classList && (p.classList.contains('visor-siguiente') || p.classList.contains('visor-fin')))) return true;
    }
    return false;
  }
  function block(n){
    var e = n.parentNode;
    if (blocks.has(e)) return blocks.get(e);
    var r = b;
    for (var p = e; p && p !== b; p = p.parentNode) {
      if (!INLINE.test(getComputedStyle(p).display)) { r = p; break; }
    }
    blocks.set(e, r);
    return r;
  }
  // Posición horizontal en el capítulo entero, sin el desplazamiento de página (aunque esté a medio animar)
  function absLeft(rc){
    var t = getComputedStyle(b).transform;
    var dx = (t && t !== 'none') ? new DOMMatrix(t).m41 : 0;
    return rc.left - dx;
  }
  function range(x){ var r = document.createRange(); r.setStart(x.sn, x.so); r.setEnd(x.en, x.eo); return r; }
  function firstRect(x){
    var r = document.createRange(); r.setStart(x.sn, x.so); r.setEnd(x.sn, Math.min(x.so + 1, x.sn.length));
    var rs = r.getClientRects();
    return rs.length ? rs[0] : r.getBoundingClientRect();
  }
  window.__t = {
    s: [],
    collect: function(fromView){
      blocks = new Map();
      var out = [], cur = null, last = null, n;
      function flush(){
        if (cur) {
          var t = cur.text.replace(/\s+/g, ' ').trim();
          if (/[\p{L}\p{N}]/u.test(t)) { cur.text = t; out.push(cur); }
        }
        cur = null;
      }
      var w = document.createTreeWalker(b, NodeFilter.SHOW_TEXT);
      while ((n = w.nextNode())) {
        if (skipped(n)) continue;
        var bl = block(n);
        if (bl !== last) { flush(); last = bl; }
        var s = n.data;
        for (var i = 0; i < s.length; i++) {
          var c = s[i];
          if (!cur) {
            if (/\s/.test(c)) continue;
            cur = { text: '', sn: n, so: i, en: n, eo: i };
          }
          cur.text += c; cur.en = n; cur.eo = i + 1;
          var next = s[i + 1];
          var end = '.!?…'.indexOf(c) >= 0 && (next === undefined || /\s/.test(next) || CLOSE.test(next));
          if (end && c === '.' && next !== undefined && abbreviation(cur.text)) end = false;
          if (end) {
            while (i + 1 < s.length && CLOSE.test(s[i + 1])) { i++; cur.text += s[i]; cur.eo = i + 1; }
            flush();
          } else if (cur.text.length > 280 && /\s/.test(c) && /[,;:]\s$/.test(cur.text.slice(-2) + c)) {
            flush();
          } else if (cur.text.length > 420 && /\s/.test(c)) {
            flush();
          } else if (cur.text.length >= 1000) {
            // Texto sin espacios (tablas, enlaces): el motor no acepta frases demasiado largas
            flush();
          }
        }
      }
      flush();
      this.s = out;
      var start = 0;
      if (fromView) {
        var paged = !!window.__v && getComputedStyle(b).columnWidth !== 'auto';
        start = out.length;
        for (var k = 0; k < out.length; k++) {
          var rc = firstRect(out[k]);
          if (paged ? absLeft(rc) >= window.__v.page * window.__v.V - 2 : rc.bottom >= 0) { start = k; break; }
        }
        if (start >= out.length) start = 0;
      }
      var lang = document.documentElement.getAttribute('lang') || document.documentElement.getAttribute('xml:lang') || b.getAttribute('lang') || '';
      return { s: out.map(function(x){ return x.text; }), i: start, lang: lang };
    },
    mark: function(k, follow){
      var x = this.s[k];
      if (!x) return '';
      if (window.CSS && CSS.highlights && window.Highlight) CSS.highlights.set('visor-voz', new Highlight(range(x)));
      if (!follow) return '';
      var rc = firstRect(x);
      var v = window.__v;
      if (v && getComputedStyle(b).columnWidth !== 'auto') {
        var target = Math.floor((absLeft(rc) + 1) / v.V);
        target = Math.max(0, Math.min(v.pages - 1, target));
        if (target === v.page) return '';
        v.page = target;
        b.style.transition = 'transform .18s ease-out';
        b.style.transform = 'translateX(' + (-target * v.V) + 'px)';
        return v.pages + ',' + v.page;
      }
      var h = window.innerHeight;
      if (rc.top < h * 0.15 || rc.bottom > h * 0.8) window.scrollBy({ top: rc.top - h * 0.3, behavior: 'smooth' });
      return '';
    },
    clear: function(){ if (window.CSS && CSS.highlights) CSS.highlights.delete('visor-voz'); }
  };
})();
"""

/** Lo que la lectura en voz alta necesita del lector, sin depender de cómo está hecho. */
class ReaderHooks(
    val bookId: String,
    val bookTitle: String,
    /** Portada guardada en la estantería, para la tarjeta de la pantalla de bloqueo. */
    val cover: String?,
    val chapterTitle: () -> String,
    val web: () -> WebView,
    val chapter: () -> Int,
    val isLastChapter: () -> Boolean,
    val nextChapter: () -> Unit,
    /** Resultado «páginas,página» de la paginación cuando la frase obliga a pasar de página. */
    val onPage: (String) -> Unit,
    /** La pantalla se mantiene encendida mientras se lee. */
    val keepScreenOn: (Boolean) -> Unit,
)

/**
 * Lectura en voz alta con la voz del sistema (TextToSpeech): sin internet, sin permisos y sin
 * bibliotecas. El motor solo se arranca cuando el lector lo pide, así abrir un libro sigue igual de rápido.
 */
class ReadAloud(private val context: Context, private val hooks: ReaderHooks) {
    /** Hay lectura en marcha (sonando o en pausa): se ven los controles. */
    var active by mutableStateOf(false)
        private set
    var playing by mutableStateOf(false)
        private set
    var preparing by mutableStateOf(false)
        private set
    var rate by mutableFloatStateOf(prefs().getFloat(RATE_KEY, 1f))
        private set

    /** Idioma del libro que no tiene ningún motor de voz instalado: el lector pregunta qué hacer. */
    var missingVoice by mutableStateOf<String?>(null)
        private set

    /** ¿Está instalado el motor de Google? Si no, se ofrece instalarlo. */
    var googleVoiceInstalled = true
        private set

    private val main = Handler(Looper.getMainLooper())
    private val audio = context.getSystemService(AudioManager::class.java)
    private var tts: TextToSpeech? = null
    private var ready = false
    private var sentences: List<String> = emptyList()
    private var index = 0
    private var sentencesChapter = -1
    private var language: String? = null

    /** Cada tanda de frases lleva su número: los avisos del motor de una tanda anterior se descartan. */
    private var batch = 0

    /** Igual para las peticiones de frases al WebView: solo cuenta la última. */
    private var collectToken = 0
    private var waitingNextChapter = false
    private var userMoved = false
    private var pausedByFocus = false

    /** Última frase entregada al motor: se le dan unas pocas por delante, no el capítulo entero. */
    private var queued = -1

    /** Mientras el lector desplaza el texto a mano, la voz no lo mueve. */
    private var following = true

    /** Motor en uso (null: el predeterminado del sistema) y si tiene el idioma del libro. */
    private var enginePackage: String? = null
    private var languageOk = true
    private val triedEngines = HashSet<String>()

    /** El lector ha aceptado oírlo con una voz de otro idioma. */
    private var anyVoice = false

    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        main.post {
            when (change) {
                AudioManager.AUDIOFOCUS_LOSS -> pause()
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT, AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> if (playing) {
                    // Antes de pausar: así se conserva el foco y se sigue al acabar la llamada o el aviso
                    pausedByFocus = true
                    pause()
                }
                AudioManager.AUDIOFOCUS_GAIN -> if (pausedByFocus && active) play()
            }
        }
    }
    private val focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(attributes)
        .setOnAudioFocusChangeListener(focusListener, main)
        .build()

    /** Al quitar los auriculares se pausa, para no seguir leyendo en voz alta por el altavoz. */
    private val noisy = object : BroadcastReceiver() {
        override fun onReceive(c: Context, intent: Intent) {
            if (intent.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) pause()
        }
    }
    private var noisyRegistered = false

    fun start() {
        if (active) return
        active = true
        ReadingService.claim(this)
        showNotification()
        if (tts == null) {
            preparing = true
            tts = TextToSpeech(context.applicationContext) { status -> main.post { onEngine(status) } }
        } else {
            collect(fromView = true, speak = true)
        }
    }

    fun toggle() = if (playing) pause() else play()

    fun play() {
        if (!active) return start()
        pausedByFocus = false
        if (!ready) return
        if (sentences.isEmpty() || sentencesChapter != hooks.chapter()) collect(fromView = true, speak = true) else speakFrom(index)
    }

    fun pause() {
        if (!playing) return
        batch++
        collectToken++
        tts?.stop()
        updatePlaying(false)
    }

    fun stop() {
        missingVoice = null
        batch++
        collectToken++
        pausedByFocus = false
        tts?.stop()
        updatePlaying(false)
        active = false
        preparing = false
        waitingNextChapter = false
        sentences = emptyList()
        sentencesChapter = -1
        ReadingService.release(this)
        runCatching { hooks.web().evaluateJavascript("window.__t && __t.clear()", null) }
    }

    fun changeRate(value: Float) {
        rate = value
        prefs().edit().putFloat(RATE_KEY, value).apply()
        tts?.setSpeechRate(value)
        if (playing) speakFrom(index)
    }

    /** El lector ha movido el texto a mano (página, índice, barra): se seguirá leyendo desde lo que se ve. */
    fun userMoved() {
        if (active) userMoved = true
    }

    /**
     * En vertical continuo, el lector desplaza el texto con el dedo: mientras lo hace la voz no lo
     * mueve, y al soltarlo sigue leyendo desde lo que se ve.
     */
    fun userScrolling(on: Boolean) {
        if (!active) return
        following = !on
        if (!on && ready) collect(fromView = true, speak = playing)
    }

    /** El capítulo está maquetado: tras cargar uno nuevo, cambiar la letra o pasar página a mano. */
    fun laidOut() {
        if (!active || !ready) return
        when {
            waitingNextChapter -> {
                waitingNextChapter = false
                userMoved = false
                collect(fromView = false, speak = true)
            }
            userMoved || sentencesChapter != hooks.chapter() -> {
                userMoved = false
                collect(fromView = true, speak = playing)
            }
            // Mismo capítulo con otro aspecto: las frases son las mismas, solo se vuelve a marcar la actual
            else -> collect(fromView = false, speak = false, keepIndex = true)
        }
    }

    fun release() {
        stop()
        resetEngine()
    }

    private fun onEngine(status: Int) {
        preparing = false
        val engine = tts ?: return
        if (status != TextToSpeech.SUCCESS) {
            Toast.makeText(context, context.getString(R.string.no_voice_installed), Toast.LENGTH_LONG).show()
            tts = null
            engine.shutdown()
            // Quita también la notificación, que se puso al empezar
            stop()
            return
        }
        ready = true
        configure(engine)
        if (active) collect(fromView = true, speak = true)
    }

    private fun configure(engine: TextToSpeech) {
        engine.setAudioAttributes(attributes)
        engine.setSpeechRate(rate)
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String) {
                main.post { onSentenceStart(id) }
            }

            override fun onDone(id: String) {
                main.post { onSentenceDone(id) }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(id: String) {
                main.post { onSentenceDone(id) }
            }
        })
    }

    private fun collect(fromView: Boolean, speak: Boolean, keepIndex: Boolean = false) {
        val web = runCatching { hooks.web() }.getOrNull() ?: return
        val chapter = hooks.chapter()
        val token = ++collectToken
        if (speak) {
            batch++
            tts?.stop()
        }
        web.evaluateJavascript("$SPEECH_SCRIPT __t.collect(${if (fromView) "true" else "false"})") { raw ->
            if (token != collectToken || !active) return@evaluateJavascript
            val json = runCatching { JSONObject(raw ?: "") }.getOrNull()
            val list = json?.optJSONArray("s")
            val found = if (list == null) emptyList() else List(list.length()) { list.optString(it) }
            val sameText = keepIndex && found == sentences
            if (chapter != sentencesChapter) {
                sentencesChapter = chapter
                showNotification()
            }
            sentences = found
            index = if (sameText) index.coerceIn(0, maxOf(0, found.lastIndex)) else json?.optInt("i", 0) ?: 0
            if (!setLanguage(json?.optString("lang")) && !anyVoice && found.isNotEmpty() && (speak || playing)) {
                // Este motor no tiene el idioma del libro: se busca otro antes de leerlo con una voz equivocada
                if (playing) {
                    batch++
                    tts?.stop()
                    updatePlaying(false)
                }
                lookForVoice()
                return@evaluateJavascript
            }
            when {
                found.isEmpty() -> if (speak || playing) nextChapterOrEnd() else Unit
                speak -> speakFrom(index)
                else -> mark(index, follow = sameText)
            }
        }
    }

    /** Pone el idioma del libro (o el del móvil si no lo dice) y responde si este motor lo tiene. */
    private fun setLanguage(tag: String?): Boolean {
        val engine = tts ?: return false
        val clean = tag?.trim()?.ifEmpty { null }
        if (clean == language) return languageOk
        language = clean
        languageOk = available(engine.setLanguage(localeOf(clean)))
        return languageOk
    }

    private fun localeOf(tag: String?): Locale = tag?.let { Locale.forLanguageTag(it) }?.takeIf { it.language.isNotEmpty() } ?: Locale.getDefault()

    private fun available(result: Int) = result >= TextToSpeech.LANG_AVAILABLE

    /**
     * Muchos móviles traen un motor de voz con pocos idiomas (solo inglés y chino, por ejemplo). Si el
     * del sistema no tiene el idioma del libro, se prueba con los demás motores instalados.
     */
    private fun lookForVoice() {
        val engine = tts ?: return
        val locale = localeOf(language)
        val engines = runCatching { engine.engines.map { it.name } }.getOrDefault(emptyList())
        googleVoiceInstalled = GOOGLE_TTS in engines
        triedEngines += enginePackage ?: runCatching { engine.defaultEngine }.getOrNull().orEmpty()
        preparing = true
        tryEngines(engines.filter { it !in triedEngines }, locale)
    }

    private fun tryEngines(candidates: List<String>, locale: Locale) {
        if (!active) {
            preparing = false
            return
        }
        val name = candidates.firstOrNull()
        if (name == null) {
            preparing = false
            missingVoice = locale.getDisplayLanguage(Locale.getDefault()).ifEmpty { locale.toLanguageTag() }
            return
        }
        triedEngines += name
        var probe: TextToSpeech? = null
        probe = TextToSpeech(context.applicationContext, { status ->
            main.post {
                val other = probe ?: return@post
                if (status == TextToSpeech.SUCCESS && active && available(other.setLanguage(locale))) {
                    tts?.shutdown()
                    tts = other
                    enginePackage = name
                    languageOk = true
                    preparing = false
                    configure(other)
                    speakFrom(index)
                } else {
                    other.shutdown()
                    tryEngines(candidates.drop(1), locale)
                }
            }
        }, name)
    }

    /** El lector prefiere oírlo con la voz que hay, aunque sea de otro idioma. */
    fun readAnyway() {
        missingVoice = null
        anyVoice = true
        if (active && ready) speakFrom(index)
    }

    /**
     * Va a instalar una voz o a cambiar el motor: se deja de leer y se suelta el motor, así al volver
     * y pulsar de nuevo se arranca con el motor y las voces nuevas.
     */
    fun changeVoice() {
        missingVoice = null
        stop()
        resetEngine()
    }

    fun dismissMissingVoice() {
        missingVoice = null
        stop()
    }

    private fun resetEngine() {
        tts?.shutdown()
        tts = null
        ready = false
        language = null
        languageOk = true
        enginePackage = null
        triedEngines.clear()
        anyVoice = false
    }

    private fun speakFrom(start: Int) {
        val engine = tts ?: return
        if (start !in sentences.indices) return nextChapterOrEnd()
        if (!requestFocus()) {
            Toast.makeText(context, context.getString(R.string.audio_busy), Toast.LENGTH_SHORT).show()
            updatePlaying(false)
            return
        }
        val myBatch = ++batch
        index = start
        engine.stop()
        engine.speak(sentences[start], TextToSpeech.QUEUE_FLUSH, Bundle(), "$myBatch:$start")
        queued = start
        queueAhead(start)
        updatePlaying(true)
        mark(start, follow = true)
    }

    /**
     * Mantiene unas frases en cola por delante de la que suena: sin huecos entre frases y sin dar al
     * motor miles de golpe en un capítulo largo, que bloquearía la app un momento.
     */
    private fun queueAhead(current: Int) {
        val engine = tts ?: return
        val until = minOf(current + AHEAD, sentences.lastIndex)
        while (queued < until) {
            queued++
            engine.speak(sentences[queued], TextToSpeech.QUEUE_ADD, Bundle(), "$batch:$queued")
        }
    }

    private fun onSentenceStart(id: String) {
        val (b, i) = parse(id) ?: return
        if (b != batch) return
        index = i
        queueAhead(i)
        mark(i, follow = true)
        ReadingService.stillReading(this)
    }

    private fun onSentenceDone(id: String) {
        val (b, i) = parse(id) ?: return
        if (b != batch || !playing) return
        if (i >= sentences.lastIndex) nextChapterOrEnd()
    }

    private fun nextChapterOrEnd() {
        if (hooks.isLastChapter()) {
            Toast.makeText(context, context.getString(R.string.end_of_book), Toast.LENGTH_SHORT).show()
            stop()
            return
        }
        waitingNextChapter = true
        updatePlaying(true)
        hooks.nextChapter()
    }

    private fun mark(i: Int, follow: Boolean) {
        runCatching {
            hooks.web().evaluateJavascript("window.__t ? __t.mark($i, ${follow && following}) : ''") { raw ->
                val result = raw?.trim('"').orEmpty()
                if (result.isNotEmpty()) hooks.onPage(result)
            }
        }
    }

    private fun parse(id: String): Pair<Int, Int>? {
        val parts = id.split(':')
        if (parts.size != 2) return null
        val b = parts[0].toIntOrNull() ?: return null
        val i = parts[1].toIntOrNull() ?: return null
        return b to i
    }

    /** Notificación y controles de la pantalla de bloqueo: con ellos se sigue leyendo con la pantalla apagada. */
    private fun showNotification() {
        if (!active) return
        ReadingService.update(
            context.applicationContext,
            this,
            ReadingService.State(hooks.bookId, hooks.bookTitle, hooks.chapterTitle(), playing, hooks.cover),
        )
    }

    private fun updatePlaying(value: Boolean) {
        val changed = playing != value
        playing = value
        if (changed) showNotification()
        hooks.keepScreenOn(value)
        if (value && !noisyRegistered) {
            ContextCompat.registerReceiver(context, noisy, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY), ContextCompat.RECEIVER_NOT_EXPORTED)
            noisyRegistered = true
        } else if (!value) {
            if (noisyRegistered) runCatching { context.unregisterReceiver(noisy) }
            noisyRegistered = false
            if (!pausedByFocus) audio?.abandonAudioFocusRequest(focusRequest)
        }
    }

    private fun requestFocus() = audio?.requestAudioFocus(focusRequest) != AudioManager.AUDIOFOCUS_REQUEST_FAILED

    private fun prefs() = context.getSharedPreferences("lector", Context.MODE_PRIVATE)

    companion object {
        private const val RATE_KEY = "velocidadVoz"
        private const val AHEAD = 4
        const val GOOGLE_TTS = "com.google.android.tts"
        val rates = listOf(0.75f, 1f, 1.25f, 1.5f, 2f)
    }
}

internal fun icon(name: String, path: String) = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
    .addPath(addPathNodes(path), fill = SolidColor(Color.Black))
    .build()

/** Iconos propios: los básicos de Compose no traen estos y la biblioteca completa pesa demasiado. */
object VoiceIcons {
    val Pause = icon("Pausa", "M6,19h4V5H6v14zM14,5v14h4V5h-4z")
    val Headphones = icon(
        "Auriculares",
        "M12,3C7.03,3 3,7.03 3,12v7c0,1.1 0.9,2 2,2h3v-8H5v-1c0,-3.87 3.13,-7 7,-7s7,3.13 7,7v1h-3v8h3c1.1,0 2,-0.9 2,-2v-7c0,-4.97 -4.03,-9 -9,-9z",
    )
}
