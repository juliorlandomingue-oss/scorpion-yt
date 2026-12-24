package com.scorpiontv.yt

import android.view.KeyEvent.*
import androidx.compose.runtime.MutableState
import com.scorpiontv.yt.musica.*
import com.scorpiontv.yt.motor.YtJs
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assume
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** Usa respuestas reales guardadas en el archivo MUSICA_JSON. */
@RunWith(RobolectricTestRunner::class)
class MusicaTest : Base() {
    private lateinit var d: JSONObject
    private val top get() = Song.list(d.getJSONObject("msongs|lo mas escuchado Paraguay 2026").getJSONObject("data").getJSONArray("songs"))

    @Before fun datos() {
        val f = System.getenv("MUSICA_JSON"); Assume.assumeTrue(f != null)
        d = JSONObject(File(f).readText())
        // En la PC no hay servicio de música al que conectarse.
        MusicHub::class.java.getDeclaredField("connecting").apply { isAccessible = true }.set(MusicHub, true)
        YtJs.paraPruebas = { m, a -> (d.optJSONObject("$m|${a.orEmpty()}") ?: d.keys().asSequence().firstOrNull { it.startsWith("$m|") }?.let { d.getJSONObject(it) } ?: JSONObject().put("ok", false).put("error", "sin dato")).toString() }
    }

    @Suppress("UNCHECKED_CAST")
    private fun poner(campo: String, v: Any?) = (MusicHub::class.java.getDeclaredField("$campo\$delegate").apply { isAccessible = true }.get(MusicHub) as MutableState<Any?>).let { it.value = v }
    private fun suena() { poner("current", top[0]); poner("playing", true); poner("queue", top); correr(500) }

    @Test fun letras() {
        val l = Letras.leer("[00:10.50]Hola\n[00:12.00][00:20.00]Coro\n[01:02.10]Fin")
        assertEquals(listOf(10500L, 12000L, 20000L, 62100L), l.map { it.en })
        assertEquals(-1, Letras.actual(l, 5000)); assertEquals(1, Letras.actual(l, 13000)); assertEquals(3, Letras.actual(l, 99000))
    }

    @Test @Config(qualifiers = CELU) fun celular() {
        MusicStore(app).apply { toggleLike(top[1]); createList("Para el auto", top[2]); createList("Asado", top[3]) }
        abrir(false, 3)
        esperar("inicio") { hay("Selección rápida") && hay("Mixes") }; imagenes(); foto("01-inicio")
        suena(); imagenes(800); foto("02-con-barrita")
        tocar("Biblioteca"); imagenes(900); foto("03-biblioteca"); tocar("Me gusta"); imagenes(700); foto("04-gusta")
        tocar("Explorar"); imagenes(900); foto("05-explorar"); tocar("Reggaet"); imagenes(1500); foto("06-resultados")
        tocar(top[0].title, 0); correr(600)
        if (!hay("A continuación")) r.onAllNodes(androidx.compose.ui.test.hasText(top[0].title, true), true).fetchSemanticsNodes().lastIndex.let { tocar(top[0].title, it) }
        imagenes(2000); foto("07-sonando")
        tocar("Letra"); esperar("letra", 25) { r.onAllNodes(androidx.compose.ui.test.hasText("♪", true), true).fetchSemanticsNodes().isNotEmpty() || !hay("cargando") }; imagenes(2500); foto("08-letra")
        tocar("A continuación"); imagenes(800); foto("09-cola"); tocar("Similares"); imagenes(900); foto("10-similares")
    }

    @Test @Config(qualifiers = TELE) fun tele() {
        abrir(true)
        esperar("inicio") { hay("Selección rápida") }; imagenes(); println("FOCO 1 " + foco())
        tecla(KEYCODE_DPAD_DOWN); tecla(KEYCODE_DPAD_DOWN); println("FOCO 2 " + foco()); foto("11-tele-inicio")
        suena(); imagenes(500); foto("12-tele-barrita")
        repeat(4) { tecla(KEYCODE_DPAD_LEFT) }; println("FOCO menú " + foco())
        icono("Sonando"); imagenes(3000); println("FOCO sonando " + foco()); foto("13-tele-sonando")
        poner("current", Song("ca48oMV59LU", "PROVENZA", "KAROL G", duration = 210, thumb = top[4].thumb)); esperar("letra con tiempos") { hay("Baby, ¿qué más?") }; imagenes(600); foto("16-tele-letra")
        tecla(KEYCODE_DPAD_UP); println("FOCO barra " + foco()); foto("14-tele-barra"); tecla(KEYCODE_BACK); imagenes(500); foto("15-tele-volver")
    }
}
