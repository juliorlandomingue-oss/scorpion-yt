package com.scorpiontv.yt.motor

import android.content.Context
import java.io.File

/**
 * Prepara la descarga de un video de YouTube S. Pide el video al motor (con la credencial), baja la imagen y el
 * sonido y los junta en un solo MP4 ([Muxer]). Dos calidades: "normal" (ocupa poco) y "alta".
 */
object DescargasVideo {
    const val NORMAL = "normal"
    const val ALTA = "alta"

    /** Los videos descargados, como YtItem (con la miniatura del equipo), para la pantalla de Descargas. */
    fun items(): List<YtItem> = Descargas.lista("video").map {
        YtItem("video", "https://www.youtube.com/watch?v=${it.id}", it.titulo,
            it.thumb.takeIf { p -> p.isNotBlank() }?.let { p -> "file://$p" } ?: "", it.autor, "", it.duracion)
    }

    fun bajar(c: Context, v: YtItem, calidad: String) {
        val id = v.id
        Descargas.encolar(c, Descargas.Pedido(
            id = id, tipo = "video", titulo = v.title, autor = v.channel,
            duracion = v.duration, thumbUrl = v.thumb, calidad = calidad
        ) { onProgreso ->
            val s = YtClient.stream(c.applicationContext, v.url)
            if (s.live) throw YtException("Las transmisiones en vivo no se pueden descargar.")
            armar(c, id, s, calidad, onProgreso)
        })
    }

    private fun esAvc(v: YtStream.Video) = v.mime.contains("mp4") && v.codec.startsWith("avc")

    private suspend fun armar(c: Context, id: String, s: YtStream, calidad: String, onProgreso: (Float) -> Unit): File {
        val salida = Descargas.archivo(c, id, "mp4")
        val tope = if (calidad == ALTA) 720 else 360

        // Si YouTube ya trae un archivo entero (video + audio juntos) de la calidad justa, es el camino más simple.
        val entero = s.muxed.filter { it.mime.contains("mp4") && it.height in 1..tope }.maxByOrNull { it.height }
            ?: s.muxed.firstOrNull { it.mime.contains("mp4") }
        if (entero != null && (calidad == NORMAL || s.video.none { esAvc(it) })) {
            Descargas.bajarArchivo(entero.url, salida, onProgreso)
            return salida
        }

        // Si no, se bajan la imagen y el sonido por separado y se juntan.
        val video = s.video.filter { esAvc(it) }.filter { it.height in 1..tope }.maxByOrNull { it.height }
            ?: s.video.filter { esAvc(it) }.minByOrNull { it.height }
            ?: run {
                if (entero != null) { Descargas.bajarArchivo(entero.url, salida, onProgreso); return salida }
                throw YtException("Este video no tiene una calidad que se pueda descargar.")
            }
        val audio = (s.audio.filter { it.mime.contains("mp4") || it.mime.contains("m4a") }.let { a ->
            a.filter { it.lang.startsWith("es") }.ifEmpty { a.filter { it.original } }.ifEmpty { a }
        }).maxByOrNull { it.bitrate } ?: s.audio.maxByOrNull { it.bitrate }
        ?: throw YtException("Este video no tiene audio para descargar.")

        val vf = Descargas.archivo(c, id, "v.tmp")
        val af = Descargas.archivo(c, id, "a.tmp")
        try {
            Descargas.bajarArchivo(video.url, vf, onProgreso, base = 0f, peso = 0.8f)
            Descargas.bajarArchivo(audio.url, af, onProgreso, base = 0.8f, peso = 0.2f)
            Muxer.combinar(vf, af, salida)
        } finally {
            runCatching { vf.delete() }; runCatching { af.delete() }
        }
        return salida
    }
}
