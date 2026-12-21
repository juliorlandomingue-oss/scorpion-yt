package com.scorpiontv.yt

import com.scorpiontv.yt.motor.Yt
import org.json.JSONObject
import org.junit.Assume
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/** Guarda respuestas reales de YouTube en el archivo VIDEO_JSON, para las pruebas de pantalla de Play Pro. */
@RunWith(RobolectricTestRunner::class)
class GuardarRespuestas {
    @Test fun guardar() {
        val f = System.getenv("VIDEO_JSON"); Assume.assumeTrue(f != null)
        org.schabi.newpipe.extractor.services.youtube.extractors.YoutubeStreamExtractor.setPoTokenProvider(null)
        val d = JSONObject()
        listOf("música paraguaya", "noticias Paraguay hoy", "recetas fáciles", "goles de la fecha").forEach { d.put("search|$it", Yt.search(it)) }
        val v = d.getJSONObject("search|noticias Paraguay hoy").getJSONArray("items").let { a -> (0 until a.length()).map { a.getJSONObject(it) } }.first { it.getString("type") == "video" && !it.optBoolean("live") }
        d.put("stream|", Yt.stream(v.getString("url")))
        d.put("channel|", Yt.channel(v.getString("channelUrl")))
        File(f).writeText(d.toString())
    }
}
