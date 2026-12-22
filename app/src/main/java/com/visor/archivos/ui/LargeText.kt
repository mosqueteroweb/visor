package com.visor.archivos.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalDensity

/** A partir de este tamaño de letra del sistema, las tarjetas y las filas se reorganizan para que quepa el texto. */
private const val LARGE_FROM = 1.3f

/** Cuánto ensanchar lo que contiene texto: 1 hasta el 130 %, y como mucho 1,4 (con el 182 % o más). */
@Composable
@ReadOnlyComposable
fun largeTextFactor(): Float = (LocalDensity.current.fontScale / LARGE_FROM).coerceIn(1f, 1.4f)
