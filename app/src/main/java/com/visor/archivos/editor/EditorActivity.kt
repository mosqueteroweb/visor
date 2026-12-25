package com.visor.archivos.editor

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.TypedValue
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.inputmethod.InputMethodManager
import android.widget.ScrollView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.lifecycleScope
import com.visor.archivos.R
import com.visor.archivos.core.DecodedText
import com.visor.archivos.core.Syntax
import com.visor.archivos.core.TextDoc
import com.visor.archivos.ui.Lang
import com.visor.archivos.ui.ScaledContent
import com.visor.archivos.ui.VisorTheme
import com.visor.archivos.viewers.SearchState
import com.visor.archivos.viewers.TextViewer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * Escribir o pegar un texto y guardarlo como archivo nuevo. No abre ni cambia archivos que ya existan.
 * Lo escrito es siempre el borrador ([Draft]): salir no lo pierde.
 */
class EditorActivity : ComponentActivity() {
    private val draft by lazy { Draft(filesDir) }
    private var text = ""

    /** Versión del borrador que corresponde a [text]; si no es la última, otra pantalla lo ha cambiado. */
    private var version = -1
    private var pending: Job? = null
    private var hasText by mutableStateOf(false)

    /** false: demasiado largo para el cuadro de escribir; se ve y se puede guardar. */
    private var editable by mutableStateOf(true)

    /** Cambia cuando hay que volver a crear el cuadro con otro texto. */
    private var loads by mutableIntStateOf(0)
    private var editor: PlainTextView? = null

    override fun attachBaseContext(base: Context) = super.attachBaseContext(Lang.wrap(base))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        load()
        setContent { VisorTheme { EditorScreen() } }
    }

    override fun onStart() {
        super.onStart()
        if (version != Draft.version) load()
    }

    override fun onStop() {
        // Aquí se espera a que termine: después de esto Android puede cerrar la app en cualquier momento
        if (pending != null) store()
        super.onStop()
    }

    private fun load() {
        pending?.cancel()
        pending = null
        text = draft.read()
        version = Draft.version
        hasText = text.isNotBlank()
        editable = TextFile.editable(text)
        loads++
    }

    private fun changed(new: String) {
        text = new
        hasText = new.isNotBlank()
        pending?.cancel()
        pending = lifecycleScope.launch {
            delay(1000)
            try {
                version = withContext(Dispatchers.IO) { draft.write(new) }
            } catch (e: IOException) {
                toast(R.string.draft_failed)
            }
            pending = null
        }
    }

    private fun store() {
        pending?.cancel()
        pending = null
        try {
            version = draft.write(text)
        } catch (e: IOException) {
            toast(R.string.draft_failed)
        }
    }

    private fun discard() {
        text = ""
        store()
        load()
    }

    /** [whole]: el texto como quedaría con lo pegado. Si no había nada antes, se queda para guardarlo sin editar. */
    private fun tooLong(whole: String) {
        if (hasText) {
            toast(R.string.text_too_long)
            return
        }
        // Se llama a mitad del cambio: el cuadro se sustituye cuando haya terminado
        editor?.post {
            text = whole
            store()
            load()
        }
    }

    private fun toast(message: Int) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()

    private fun leave() {
        if (hasText) toast(R.string.draft_kept)
        finish()
    }

    private fun paste() {
        if (editor?.pasteText() != true) toast(R.string.nothing_to_paste)
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun EditorScreen() {
        var askDiscard by remember { mutableStateOf(false) }
        val save = rememberTextSaver(text = { text }) { uri ->
            text = ""
            store()
            openSaved(this, uri)
            finish()
        }
        BackHandler { leave() }

        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(R.string.new_text), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    navigationIcon = { IconButton(onClick = ::leave) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
                    actions = {
                        IconButton(onClick = { askDiscard = true }, enabled = hasText) { Icon(Icons.Filled.Delete, stringResource(R.string.discard)) }
                    },
                )
            },
            modifier = Modifier.imePadding(),
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding)) {
                key(loads) {
                    val fill = Modifier.weight(1f).fillMaxWidth()
                    if (editable) TextBox(fill) else LongText(fill)
                }
                // Abajo, junto al teclado: es donde están los dedos
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                ) {
                    if (editable) OutlinedButton(onClick = ::paste) { Text(stringResource(R.string.paste)) }
                    Button(onClick = save, enabled = hasText) { Text(stringResource(R.string.save_as)) }
                }
            }
        }

        if (askDiscard) {
            AlertDialog(
                onDismissRequest = { askDiscard = false },
                title = { Text(stringResource(R.string.discard_q)) },
                text = { Text(stringResource(R.string.discard_detail)) },
                confirmButton = {
                    TextButton(onClick = {
                        askDiscard = false
                        discard()
                    }) { Text(stringResource(R.string.discard)) }
                },
                dismissButton = { TextButton(onClick = { askDiscard = false }) { Text(stringResource(R.string.cancel)) } },
            )
        }
    }

    private val textScale by lazy { getSharedPreferences("visor", Context.MODE_PRIVATE).getInt("escalaTexto", 115) / 100f }

    @Composable
    private fun LongText(modifier: Modifier) {
        val doc by produceState<TextDoc?>(null) {
            value = withContext(Dispatchers.Default) { TextDoc.build(DecodedText(text, "UTF-8"), Syntax.NONE, false) }
        }
        val keyboard = LocalSoftwareKeyboardController.current
        LaunchedEffect(Unit) { keyboard?.hide() }
        Column(modifier) {
            Surface(color = MaterialTheme.colorScheme.tertiaryContainer, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.long_text_notice), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            }
            doc?.let {
                ScaledContent(textScale) { TextViewer(it, wrap = true, remember { SearchState() }, rememberLazyListState(), PaddingValues(bottom = 8.dp), Modifier.weight(1f)) }
            }
        }
    }

    @Composable
    private fun TextBox(modifier: Modifier) {
        val hint = stringResource(R.string.editor_hint)
        val colors = MaterialTheme.colorScheme
        AndroidView(
            factory = { context ->
                val margin = (16 * resources.displayMetrics.density).toInt()
                val view = PlainTextView(context, text, onTooLong = ::tooLong, onChange = ::changed)
                view.setPadding(margin, margin / 2, margin, margin)
                view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16 * textScale)
                view.setLineSpacing(0f, 1.2f)
                view.hint = hint
                editor = view
                view.post {
                    view.requestFocus()
                    // Con un borrador ya escrito, el teclado taparía la mitad: sale al tocar el texto
                    if (text.isEmpty()) getSystemService(InputMethodManager::class.java).showSoftInput(view, 0)
                }
                // El cuadro por sí solo no se desliza con inercia
                ScrollView(context).apply {
                    isFillViewport = true
                    addView(view, MATCH_PARENT, WRAP_CONTENT)
                }
            },
            update = {
                editor?.setTextColor(colors.onSurface.toArgb())
                editor?.setHintTextColor(colors.onSurfaceVariant.toArgb())
                if (Build.VERSION.SDK_INT >= 29) editor?.textCursorDrawable?.setTint(colors.primary.toArgb())
                editor?.highlightColor = colors.primary.copy(alpha = 0.3f).toArgb()
            },
            modifier = modifier,
        )
    }

    companion object {
        fun start(context: Context) = context.startActivity(Intent(context, EditorActivity::class.java))
    }
}
