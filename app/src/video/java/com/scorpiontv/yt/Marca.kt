package com.scorpiontv.yt

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

object Marca {
    const val nombre = "YouTube"
    val color = Color(0xFFFF3B45)
    val relleno = Brush.horizontalGradient(listOf(Color(0xFFF0182D), Color(0xFFB8062A)))
    const val fondo = 0xFF0F0F0F
    const val ficha = 0xFF272727
    const val panel = 0xFF212121
}

@Composable
fun Contenido() = com.scorpiontv.yt.video.Principal()

/** Se terminaron los días: la pantalla se fue y con ella el reproductor. */
@Suppress("UNUSED_PARAMETER")
fun alVencer(c: Context) {}
