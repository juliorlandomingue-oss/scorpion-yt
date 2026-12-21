package com.scorpiontv.yt

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.scorpiontv.yt.musica.MusicHub

object Marca {
    const val nombre = "YT Music"
    val color = Color(0xFFFF4D8D)
    val relleno = Brush.horizontalGradient(listOf(Color(0xFFF0234F), Color(0xFF8E1BD0)))
    const val fondo = 0xFF0B0510
    const val ficha = 0xFF2E2234
    const val panel = 0xFF211627
}

@Composable
fun Contenido() = com.scorpiontv.yt.musica.Principal()

/** Se terminaron los días: la música también para. */
fun alVencer(c: Context) = MusicHub.connect(c) { MusicHub.stop() }
