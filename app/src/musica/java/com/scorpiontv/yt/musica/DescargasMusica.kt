package com.scorpiontv.yt.musica

import android.content.Context
import com.scorpiontv.yt.motor.Descargas
import com.scorpiontv.yt.motor.YtException

/** Prepara la descarga de una canción de YT Music S: resuelve el audio con el motor y lo guarda en el equipo. */
object DescargasMusica {
    fun bajar(c: Context, s: Song) {
        Descargas.encolar(c, Descargas.Pedido(
            id = s.id, tipo = "musica", titulo = s.title, autor = s.artist,
            duracion = s.duration, thumbUrl = s.thumb, calidad = "", extra = s.toJson().toString()
        ) { onProgreso ->
            val list = MusicApi.audio(c.applicationContext, s.id)
            val mp4 = list.firstOrNull { it.mime.contains("mp4") || it.mime.contains("m4a") } ?: list.firstOrNull()
            ?: throw YtException("Esta canción no se puede descargar.")
            val f = Descargas.archivo(c, s.id, "m4a")
            Descargas.bajarArchivo(mp4.url, f, onProgreso)
            f
        })
    }

    /** Un álbum o una lista entera: se bajan una tras otra (la cola de Descargas las ordena). */
    fun bajarVarias(c: Context, songs: List<Song>) = songs.forEach { bajar(c, it) }

    /** Las canciones descargadas, como objetos Song (guardados en la descarga), para reproducirlas sin conexión. */
    fun canciones(): List<Song> = Descargas.lista("musica").mapNotNull { runCatching { Song.from(org.json.JSONObject(it.extra)) }.getOrNull() }
}
