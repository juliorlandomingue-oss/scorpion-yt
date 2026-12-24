package com.scorpiontv.yt.musica

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

/** Una línea de la letra y cuándo se canta; -1 = no se sabe el momento. */
data class Linea(val en: Long, val texto: String)

/** La letra: con tiempos si está en LRCLIB (para que acompañe la canción); si no, la de YouTube Music, quieta. */
object Letras {
    private val http by lazy { okhttp3.OkHttpClient.Builder().connectTimeout(15, java.util.concurrent.TimeUnit.SECONDS).readTimeout(20, java.util.concurrent.TimeUnit.SECONDS).build() }
    private val guardadas = ConcurrentHashMap<String, List<Linea>>()
    private val marca = Regex("\\[(\\d+):(\\d+(?:\\.\\d+)?)]")

    suspend fun de(c: Context, s: Song, duraMs: Long): List<Linea> {
        guardadas[s.id]?.let { return it }
        val l = try { conTiempos(s, duraMs) } catch (e: CancellationException) { throw e } catch (_: Exception) { emptyList() }
            .ifEmpty { MusicApi.lyrics(c, s.id).first.trim().let { t -> if (t.isEmpty()) emptyList() else t.lines().map { Linea(-1, it.trim()) } } }
        if (guardadas.size > 100) guardadas.clear()
        guardadas[s.id] = l
        return l
    }

    private suspend fun conTiempos(s: Song, duraMs: Long): List<Linea> = withContext(Dispatchers.IO) {
        val titulo = s.title.replace(Regex("\\s*[(\\[].*?[)\\]]"), "").trim()
        val artista = s.artist.split(",", "&", " y ", "•").first().trim()
        val u = Uri.parse("https://lrclib.net/api/search").buildUpon().appendQueryParameter("track_name", titulo).appendQueryParameter("artist_name", artista).build()
        val a = http.newCall(Request.Builder().url(u.toString()).header("User-Agent", "Android").build()).execute().use { if (it.isSuccessful) JSONArray(it.body!!.string()) else JSONArray() }
        val dura = duraMs / 1000.0
        (0 until a.length()).map { a.getJSONObject(it) }
            .filter { !it.isNull("syncedLyrics") && (dura <= 0 || abs(it.optDouble("duration") - dura) <= 4) }
            .minByOrNull { abs(it.optDouble("duration") - dura) }
            ?.optString("syncedLyrics")?.let(::leer).orEmpty()
    }

    fun leer(lrc: String): List<Linea> = lrc.lines().flatMap { r ->
        val texto = r.replace(marca, "").trim()
        marca.findAll(r).map { m -> Linea((m.groupValues[1].toLong() * 60_000 + m.groupValues[2].toDouble() * 1000).toLong(), texto) }
    }.sortedBy { it.en }

    /** Qué línea va en ese momento; -1 = todavía ninguna o la letra no tiene tiempos. */
    fun actual(l: List<Linea>, ms: Long): Int = if (l.isEmpty() || l[0].en < 0) -1 else l.indexOfLast { it.en <= ms + 250 }
}
