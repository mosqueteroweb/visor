package com.visor.archivos.editor

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.visor.archivos.R
import com.visor.archivos.ViewerActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.LocalDate

/** «Guardar como…» de Android para un archivo de texto nuevo. Se le pasa el nombre completo. */
private class CreateTextFile : ActivityResultContract<String, Uri?>() {
    override fun createIntent(context: Context, input: String): Intent = Intent(Intent.ACTION_CREATE_DOCUMENT)
        .addCategory(Intent.CATEGORY_OPENABLE)
        .setType(mimeFor(input))
        .putExtra(Intent.EXTRA_TITLE, input)

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? = intent?.data

    // Si el tipo no es el que Android asocia a la extensión, le añade otra detrás («notas.md.txt»)
    private fun mimeFor(name: String) =
        MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substringAfterLast('.').lowercase()) ?: "application/octet-stream"
}

/**
 * Prepara el guardado de [text] como archivo nuevo. Devuelve la función que lo empieza: pide nombre y
 * extensión, abre la ventana de Android para elegir carpeta y, ya guardado, llama a [onSaved].
 */
@Composable
fun rememberTextSaver(text: () -> String, onSaved: (Uri) -> Unit): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val currentText by rememberUpdatedState(text)
    val currentOnSaved by rememberUpdatedState(onSaved)
    var asking by rememberSaveable { mutableStateOf(false) }

    val launcher = rememberLauncherForActivityResult(CreateTextFile()) { uri ->
        if (uri != null) {
            val content = currentText()
            scope.launch {
                if (withContext(Dispatchers.IO) { writeText(context, uri, content) }) {
                    // Solo lectura: Visor no vuelve a escribir en el archivo
                    runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                    currentOnSaved(uri)
                } else {
                    Toast.makeText(context, R.string.save_failed, Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    if (asking) {
        val fallback = stringResource(R.string.default_text_name, LocalDate.now().toString())
        SaveDialog(
            suggested = remember { TextFile.suggestName(text(), fallback) },
            onDismiss = { asking = false },
            onAccept = { name ->
                asking = false
                try {
                    launcher.launch(name)
                } catch (e: ActivityNotFoundException) {
                    Toast.makeText(context, R.string.save_no_picker, Toast.LENGTH_LONG).show()
                }
            },
        )
    }
    return { asking = true }
}

private fun writeText(context: Context, uri: Uri, text: String): Boolean = try {
    // «wt» vacía antes el archivo, por si se ha elegido sustituir uno que ya existía
    val stream = context.contentResolver.openOutputStream(uri, "wt") ?: throw IOException()
    stream.use { it.write(text.toByteArray()) }
    true
} catch (e: Exception) {
    // Cada proveedor (memoria, tarjeta, nube) falla con su propia excepción
    false
}

/** Enseña el archivo recién guardado, con sus colores o su formato. */
fun openSaved(context: Context, uri: Uri) {
    context.startActivity(
        Intent(context, ViewerActivity::class.java)
            .setAction(Intent.ACTION_VIEW)
            .setData(uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
    )
}

@Composable
private fun SaveDialog(suggested: String, onDismiss: () -> Unit, onAccept: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf(suggested) }
    // null: otra extensión, escrita a mano
    var chosen by rememberSaveable { mutableStateOf<String?>(TextFile.extensions.first()) }
    var other by rememberSaveable { mutableStateOf("") }
    val fileName = TextFile.fileName(name, chosen ?: other)
    // Con la letra grande el teclado tapa el botón: su ✓ también acepta
    val accept = KeyboardActions(onDone = { fileName?.let(onAccept) })
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.save_as)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.file_name)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                    keyboardActions = accept,
                    modifier = Modifier.fillMaxWidth(),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextFile.extensions.forEach { ext ->
                        FilterChip(selected = chosen == ext, onClick = { chosen = ext }, label = { Text(".$ext") })
                    }
                    FilterChip(selected = chosen == null, onClick = { chosen = null }, label = { Text(stringResource(R.string.other_extension)) })
                }
                if (chosen == null) {
                    val focus = remember { FocusRequester() }
                    LaunchedEffect(Unit) { focus.requestFocus() }
                    OutlinedTextField(
                        value = other,
                        onValueChange = { other = it },
                        label = { Text(stringResource(R.string.extension)) },
                        placeholder = { Text("xml") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, autoCorrectEnabled = false, imeAction = ImeAction.Done),
                        keyboardActions = accept,
                        modifier = Modifier.fillMaxWidth().focusRequester(focus),
                    )
                }
                Text(
                    if (fileName != null) stringResource(R.string.will_be_saved_as, fileName) else stringResource(R.string.name_missing),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = { TextButton(onClick = { fileName?.let(onAccept) }, enabled = fileName != null) { Text(stringResource(R.string.choose_folder)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
