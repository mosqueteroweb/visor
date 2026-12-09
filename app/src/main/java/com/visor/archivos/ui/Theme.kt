package com.visor.archivos.ui

import android.content.Context
import com.visor.archivos.R

import android.os.Build
import android.text.format.Formatter
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.visor.archivos.core.FileKind
import com.visor.archivos.core.Token

private val Light = lightColorScheme(primary = Color(0xFF1F5FA8), secondary = Color(0xFF52607A))
private val Dark = darkColorScheme(primary = Color(0xFFA6C8FF), secondary = Color(0xFFBAC7E4))

@Composable
fun VisorTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val context = LocalContext.current
    val scheme = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> Dark
        else -> Light
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

/** Colores del resaltado de sintaxis, con contraste suficiente en claro y en oscuro. */
fun tokenColor(token: Token, dark: Boolean): Color = when (token) {
    Token.COMMENT -> if (dark) Color(0xFF8B949E) else Color(0xFF6A737D)
    Token.STRING -> if (dark) Color(0xFF9ECE6A) else Color(0xFF1A7F37)
    Token.NUMBER -> if (dark) Color(0xFFFFA657) else Color(0xFFB35900)
    Token.KEYWORD -> if (dark) Color(0xFFD2A8FF) else Color(0xFF8250DF)
    Token.KEY -> if (dark) Color(0xFF79C0FF) else Color(0xFF0550AE)
}

fun kindLabel(context: Context, kind: FileKind, name: String): String {
    val ext = name.substringAfterLast('.', "").uppercase().takeIf { it.length in 1..5 }
    fun withExt(plain: Int, withExt: Int) = if (ext != null) context.getString(withExt, ext) else context.getString(plain)
    return when (kind) {
        FileKind.PDF -> "PDF"
        FileKind.EPUB -> context.getString(R.string.kind_epub)
        FileKind.OFFICE -> when (ext) {
            "DOCX" -> context.getString(R.string.kind_docx)
            "XLSX" -> context.getString(R.string.kind_xlsx)
            "PPTX" -> context.getString(R.string.kind_pptx)
            "ODT" -> context.getString(R.string.kind_odt)
            "ODS" -> context.getString(R.string.kind_ods)
            "ODP" -> context.getString(R.string.kind_odp)
            else -> withExt(R.string.kind_office, R.string.kind_office_ext)
        }
        FileKind.MARKDOWN -> "Markdown"
        FileKind.IMAGE -> withExt(R.string.kind_image, R.string.kind_image_ext)
        FileKind.TEXT -> withExt(R.string.kind_text, R.string.kind_text_ext)
        FileKind.BINARY -> withExt(R.string.kind_binary, R.string.kind_binary_ext)
    }
}

@Composable
fun sizeLabel(size: Long): String? =
    if (size >= 0) Formatter.formatShortFileSize(LocalContext.current, size) else null

/** Escala de letra de los visores (1 = tamaño normal); la usan para ensanchar márgenes y columnas a juego. */
val LocalTextScale = compositionLocalOf { 1f }

/** Agranda o reduce toda la letra de [content] sin tocar el resto de medidas. */
@Composable
fun ScaledContent(scale: Float, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    CompositionLocalProvider(
        LocalDensity provides Density(density.density, density.fontScale * scale),
        LocalTextScale provides scale,
        content = content,
    )
}
