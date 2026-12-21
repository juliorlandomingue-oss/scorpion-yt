package com.scorpiontv.yt

import android.view.KeyEvent.*
import com.scorpiontv.yt.motor.YtItem
import com.scorpiontv.yt.motor.YtStore
import androidx.compose.ui.test.performClick
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

@RunWith(RobolectricTestRunner::class)
@LooperMode(LooperMode.Mode.PAUSED)
class VideoTest : Base() {
    private val enLista get() = hay("vistas")

    @Test @Config(qualifiers = CELU) fun celular() {
        org.schabi.newpipe.extractor.services.youtube.extractors.YoutubeStreamExtractor.setPoTokenProvider(null)
        abrir(false, 3)
        esperar("inicio") { enLista }; imagenes(); foto("01-inicio")
        r.onAllNodes(androidx.compose.ui.test.hasText("vistas", true), true)[0].let { it.performClickSafe() }
        esperar("ficha del video") { hay("Compartir") && hay("Suscribirme") }
        esperar("parecidos") { r.onAllNodesWithCount("vistas") > 2 }; imagenes(); foto("02-ver")
        tocar("Suscribirme"); tocar("Me gusta"); tocar("Guardar"); println("SUSCRIPTO ${hay("Suscripto")} GUARDADO ${hay("Guardado")}")
        icono("Achicar"); imagenes(800); foto("03-mini")
        tocar("Explorar"); foto("04-explorar")
        tocar("Suscripciones"); esperar("novedades") { enLista }; imagenes(1500); foto("05-suscripciones")
        icono("Cerrar"); tocar("Tú"); imagenes(900); foto("06-tu")
        tocar("Ajustes", 0); foto("07-ajustes"); tocar("Modo oscuro"); tocar("Inicio"); imagenes(900); foto("08-claro")
    }

    @Test @Config(qualifiers = TELE) fun tele() {
        org.schabi.newpipe.extractor.services.youtube.extractors.YoutubeStreamExtractor.setPoTokenProvider(null)
        YtStore(app).save(YtItem("video", "https://www.youtube.com/watch?v=dQw4w9WgXcQ", "Video a medio ver", "https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg", "Canal de prueba", duration = 212, views = 1000), 90_000, 212_000)
        abrir(true, 2)
        esperar("inicio") { enLista }; imagenes(); println("FOCO 1 " + foco()); foto("11-tele-inicio")
        tecla(KEYCODE_DPAD_RIGHT); tecla(KEYCODE_DPAD_DOWN); println("FOCO 2 " + foco()); tecla(KEYCODE_DPAD_UP); println("FOCO 3 " + foco())
        tecla(KEYCODE_DPAD_CENTER); esperar("video abierto") { hay("Más videos") }; imagenes(3500); foto("12-tele-ver")
        tecla(KEYCODE_DPAD_DOWN); imagenes(1500); println("FOCO parecidos " + foco()); foto("13-tele-parecidos")
        tecla(KEYCODE_BACK); tecla(KEYCODE_DPAD_UP); imagenes(900); foto("14-tele-opciones"); tecla(KEYCODE_BACK)
        tecla(KEYCODE_BACK); imagenes(900); println("FOCO al volver " + foco()); foto("15-tele-volver")
        repeat(3) { tecla(KEYCODE_DPAD_LEFT) }; println("FOCO menú " + foco()); foto("16-tele-menu")
    }

    @Test fun motorEnEspanol() {
        org.schabi.newpipe.extractor.services.youtube.extractors.YoutubeStreamExtractor.setPoTokenProvider(null)
        val b = com.scorpiontv.yt.motor.Yt.search("noticias Paraguay hoy")
        val l = com.scorpiontv.yt.motor.YtClient.items(b.getJSONArray("items")); l.take(6).forEach { println("BUSCA ${it.title} | ${it.channel} | ${it.views} | ${it.date} | ${it.duration} | ${it.live}") }
        println("MAS " + com.scorpiontv.yt.motor.Yt.more(b.getString("next")).getJSONArray("items").length())
        val canal = com.scorpiontv.yt.motor.Yt.channel(l.first { it.isVideo }.channelUrl)
        com.scorpiontv.yt.motor.YtClient.items(canal.getJSONArray("items")).take(3).forEach { println("CANAL ${canal.getString("name")} ${canal.getLong("subscribers")} ${it.title} | ${it.views} | ${it.date} | ${it.duration}") }
        val v = com.scorpiontv.yt.motor.Yt.stream(l.first { it.isVideo && !it.live }.url)
        com.scorpiontv.yt.motor.YtClient.items(v.getJSONArray("related")).take(4).forEach { println("PARECIDO ${it.title} | ${it.channel} | ${it.views} | ${it.date} | ${it.duration} | ${it.live}") }
        println("ENLACES video=${v.getJSONArray("video").length()} audio=${v.getJSONArray("audio").length()}")
    }

    @Test @Config(qualifiers = CELU) fun entrada() {
        dedo(); r.mainClock.autoAdvance = false
        Licencia.estado = Licencia.Estado.SIN_CODIGO
        r.setContent { Tema(false) { Puerta { } } }
        correr(600); foto("21-codigo")
        app.getSharedPreferences("licencia", 0).edit().putString("codigo", "SCORPION").putLong("vence", 1L).commit()
        Licencia.vence = 1; Licencia.estado = Licencia.Estado.VENCIDA; correr(800); foto("22-vencida")
        tocar("Tengo un código"); foto("23-especial")
    }

    @Test @Config(qualifiers = TELE) fun entradaTele() {
        r.mainClock.autoAdvance = false
        Licencia.estado = Licencia.Estado.SIN_CODIGO
        r.setContent { Tema(true) { Puerta { } } }
        correr(600); foto("24-tele-codigo")
        app.getSharedPreferences("licencia", 0).edit().putString("codigo", "SCORPION").putString("whatsapp", "595000000000").putLong("vence", 1L).commit()
        Licencia.vence = 1; Licencia.estado = Licencia.Estado.VENCIDA; correr(800); foto("25-tele-vencida")
    }

    private fun androidx.compose.ui.test.SemanticsNodeInteraction.performClickSafe() { performClick1(); correr(700) }
    private fun androidx.compose.ui.test.SemanticsNodeInteraction.performClick1() = performClick()
    private fun androidx.compose.ui.test.junit4.ComposeTestRule.onAllNodesWithCount(t: String) = onAllNodes(androidx.compose.ui.test.hasText(t, true), true).fetchSemanticsNodes().size
}
