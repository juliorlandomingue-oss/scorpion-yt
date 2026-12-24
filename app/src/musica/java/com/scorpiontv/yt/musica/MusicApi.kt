package com.scorpiontv.yt.musica

import android.content.Context
import com.scorpiontv.yt.motor.YtException
import com.scorpiontv.yt.motor.YtJs
import com.scorpiontv.yt.motor.YtClient
import kotlinx.coroutines.TimeoutCancellationException
import org.json.JSONArray
import org.json.JSONObject

/** Una canción de YouTube Music. */
data class Song(
    val id: String, val title: String, val artist: String, val artistId: String = "",
    val album: String = "", val albumId: String = "", val duration: Long = 0, val thumb: String = ""
) {
    fun toJson(): JSONObject = JSONObject().put("id", id).put("title", title).put("artist", artist).put("artistId", artistId)
        .put("album", album).put("albumId", albumId).put("duration", duration).put("thumb", thumb)

    companion object {
        fun from(j: JSONObject) = Song(
            j.optString("id"), j.optString("title"), j.optString("artist"), j.optString("artistId"),
            j.optString("album"), j.optString("albumId"), j.optLong("duration"), j.optString("thumb")
        )
        fun list(a: JSONArray?): List<Song> = if (a == null) emptyList() else
            (0 until a.length()).mapNotNull { a.optJSONObject(it)?.let(::from) }.filter { it.id.isNotBlank() }
        fun toArray(l: List<Song>) = JSONArray(l.map { it.toJson() })
    }
}

/** Álbum, lista o artista (tarjeta para abrir). */
data class MCard(val type: String, val id: String, val title: String, val subtitle: String, val thumb: String) {
    fun toJson(): JSONObject = JSONObject().put("type", type).put("id", id).put("title", title).put("subtitle", subtitle).put("thumb", thumb)

    companion object {
        fun from(j: JSONObject) = MCard(j.optString("type"), j.optString("id"), j.optString("title"), j.optString("subtitle"), j.optString("thumb"))
        fun list(a: JSONArray?): List<MCard> = if (a == null) emptyList() else
            (0 until a.length()).mapNotNull { a.optJSONObject(it)?.let(::from) }.filter { it.id.isNotBlank() }
    }
}

data class MShelf(val title: String, val songs: List<Song>, val cards: List<MCard>)
data class MSongs(val songs: List<Song>, val next: String?)
data class MSearch(val songs: List<Song>, val next: String?, val artists: List<MCard>, val albums: List<MCard>, val playlists: List<MCard>)
data class MCollection(val title: String, val subtitle: String, val thumb: String, val songs: List<Song>)
data class MArtist(val name: String, val thumb: String, val subtitle: String, val songs: List<Song>, val allSongs: String?, val shelves: List<MShelf>)
data class MAudio(val url: String, val bitrate: Int, val mime: String)

/** Música con el motor integrado (YouTube Music dentro de Play Pro). No depende de la app ayudante. */
object MusicApi {
    private suspend fun call(c: Context, method: String, arg: String? = null): JSONObject {
        val json = try { JSONObject(YtJs.call(c, method, arg)) } catch (_: TimeoutCancellationException) {
            throw YtException("YouTube Music tardó demasiado en responder. Probá de nuevo.")
        }
        if (!json.optBoolean("ok")) {
            val e = json.optString("error")
            throw YtException(
                when {
                    e.contains("Unable to resolve host", true) || e.contains("timeout", true) || e.contains("fetch failed", true) -> "Sin conexión a internet."
                    e.contains("unavailable", true) || e.contains("not available", true) -> "Esta canción no está disponible."
                    else -> "No se pudo cargar. ${e.take(120)}"
                }
            )
        }
        return json.optJSONObject("data") ?: JSONObject()
    }

    private fun next(o: JSONObject) = o.optString("next").takeIf { !o.isNull("next") && it.isNotBlank() }
    private fun shelves(a: JSONArray?): List<MShelf> = if (a == null) emptyList() else (0 until a.length()).mapNotNull { i ->
        val s = a.optJSONObject(i) ?: return@mapNotNull null
        MShelf(s.optString("title"), Song.list(s.optJSONArray("songs")), MCard.list(s.optJSONArray("items")))
    }.filter { it.songs.isNotEmpty() || it.cards.isNotEmpty() }

    suspend fun home(c: Context): List<MShelf> = shelves(call(c, "mhome").optJSONArray("sections"))

    suspend fun search(c: Context, q: String): MSearch {
        val o = call(c, "msearch", q)
        return MSearch(Song.list(o.optJSONArray("songs")), next(o), MCard.list(o.optJSONArray("artists")),
            MCard.list(o.optJSONArray("albums")), MCard.list(o.optJSONArray("playlists")))
    }

    suspend fun songs(c: Context, q: String): MSongs { val o = call(c, "msongs", q); return MSongs(Song.list(o.optJSONArray("songs")), next(o)) }
    suspend fun more(c: Context, token: String): MSongs { val o = call(c, "mmore", token); return MSongs(Song.list(o.optJSONArray("songs")), next(o)) }
    suspend fun radio(c: Context, id: String): List<Song> = Song.list(call(c, "mradio", id).optJSONArray("songs"))

    private fun coll(o: JSONObject) = MCollection(o.optString("title"), o.optString("subtitle"), o.optString("thumb"), Song.list(o.optJSONArray("songs")))
    suspend fun playlist(c: Context, id: String) = coll(call(c, "mplaylist", id))
    suspend fun album(c: Context, id: String) = coll(call(c, "malbum", id))

    suspend fun artist(c: Context, id: String): MArtist {
        val o = call(c, "martist", id)
        return MArtist(o.optString("name"), o.optString("thumb"), o.optString("subtitle"), Song.list(o.optJSONArray("songs")),
            o.optString("allSongs").takeIf { it.isNotBlank() }, shelves(o.optJSONArray("sections")))
    }

    suspend fun lyrics(c: Context, id: String): Pair<String, String> {
        val o = call(c, "mlyrics", id)
        return o.optString("text") to o.optString("source")
    }

    /** Los audios de la canción, de mejor a peor calidad. Si el motor principal falla, el de música. */
    suspend fun audio(c: Context, id: String): List<MAudio> {
        try {
            val a = YtClient.conCredencial(c, "maudio", id, id).optJSONArray("audio") ?: JSONArray()
            val l = (0 until a.length()).mapNotNull { a.optJSONObject(it) }.map { MAudio(it.optString("url"), it.optInt("bitrate"), it.optString("mime")) }
            if (l.isNotEmpty()) return l
        } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) {
            android.util.Log.w("MusicApi", "maudio $id: ${e.message}")
        }
        try {
            val all = com.scorpiontv.yt.motor.YtClient.stream(c, "https://www.youtube.com/watch?v=$id").audio.filter { it.url.isNotBlank() }
            val mp4 = all.filter { it.mime.contains("mp4") || it.mime.contains("m4a") }
            val pick = (mp4.ifEmpty { all }).let { l -> l.filter { it.original }.ifEmpty { l } }.sortedByDescending { it.bitrate }
            if (pick.isNotEmpty()) return pick.map { MAudio(it.url, it.bitrate, it.mime) }
        } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) {
            android.util.Log.w("MusicApi", "sin audio para $id: ${e.message}")
        }
        throw YtException("Esta canción no se puede escuchar ahora. Probá de nuevo.")
    }

    fun duration(s: Long): String = if (s <= 0) "" else String.format(java.util.Locale.US, "%d:%02d", s / 60, s % 60)
}

/** Lo que se guarda en el equipo, sin cuenta de Google: me gusta, listas propias, artistas, historial y búsquedas. */
class MusicStore(c: Context) {
    private val app = c.applicationContext
    private val p = app.getSharedPreferences("musica", Context.MODE_PRIVATE)

    private fun songs(key: String) = Song.list(JSONArray(p.getString(key, "[]")))
    private fun putSongs(key: String, l: List<Song>) = p.edit().putString(key, Song.toArray(l).toString()).apply()

    // ---- Me gusta ----
    fun liked(): List<Song> = songs("liked")
    /** Rápido: no vuelve a leer los (hasta 2000) Me gusta cada vez; solo cuando cambió lo guardado. */
    fun isLiked(id: String): Boolean {
        val raw = p.getString("liked", "[]") ?: "[]"
        val c = likedCache
        if (c != null && c.first == raw) return id in c.second
        val a = JSONArray(raw)
        val ids = HashSet<String>(a.length() * 2)
        for (i in 0 until a.length()) a.optJSONObject(i)?.optString("id")?.let { ids.add(it) }
        likedCache = raw to ids
        return id in ids
    }
    fun toggleLike(s: Song): Boolean {
        val l = liked().toMutableList()
        val had = l.removeAll { it.id == s.id }
        if (!had) l.add(0, s)
        putSongs("liked", l.take(2000))
        bump()
        return !had
    }

    // ---- Historial ----
    fun history(): List<Song> = songs("history")
    fun addHistory(s: Song) { putSongs("history", (listOf(s) + history().filter { it.id != s.id }).take(100)); bump() }
    fun clearHistory() { putSongs("history", emptyList()); bump() }

    // ---- Artistas que sigue ----
    fun artists(): List<MCard> = MCard.list(JSONArray(p.getString("artists", "[]")))
    fun follows(id: String) = artists().any { it.id == id }
    fun toggleArtist(a: MCard): Boolean {
        val l = artists().toMutableList()
        val had = l.removeAll { it.id == a.id }
        if (!had) l.add(0, a)
        p.edit().putString("artists", JSONArray(l.take(200).map { it.toJson() }).toString()).apply()
        bump()
        return !had
    }

    // ---- Listas propias ----
    data class MyList(val id: String, val name: String, val songs: List<Song>)
    fun lists(): List<MyList> {
        val a = JSONArray(p.getString("lists", "[]"))
        return (0 until a.length()).mapNotNull { a.optJSONObject(it) }.map { MyList(it.optString("id"), it.optString("name"), Song.list(it.optJSONArray("songs"))) }
    }
    private fun saveLists(l: List<MyList>) {
        p.edit().putString("lists", JSONArray(l.map { JSONObject().put("id", it.id).put("name", it.name).put("songs", Song.toArray(it.songs)) }).toString()).apply()
        bump()
    }
    fun createList(name: String, first: Song? = null): MyList {
        val n = MyList("l" + System.currentTimeMillis(), name.trim().ifEmpty { "Mi lista" }, listOfNotNull(first))
        saveLists(listOf(n) + lists())
        return n
    }
    fun addToList(listId: String, s: Song) = saveLists(lists().map { if (it.id == listId) it.copy(songs = it.songs.filter { x -> x.id != s.id } + s) else it })
    fun removeFromList(listId: String, songId: String) = saveLists(lists().map { if (it.id == listId) it.copy(songs = it.songs.filter { x -> x.id != songId }) else it })
    fun renameList(listId: String, name: String) = saveLists(lists().map { if (it.id == listId) it.copy(name = name.trim().ifEmpty { it.name }) else it })
    fun deleteList(listId: String) = saveLists(lists().filter { it.id != listId })

    // ---- Búsquedas recientes ----
    fun searches(): List<String> { val a = JSONArray(p.getString("searches", "[]")); return (0 until a.length()).map { a.optString(it) } }
    fun addSearch(q: String) {
        val t = q.trim(); if (t.isEmpty()) return
        p.edit().putString("searches", JSONArray((listOf(t) + searches().filter { !it.equals(t, true) }).take(12)).toString()).apply()
    }

    // ---- Ajustes ----
    /** true = calidad alta (unos 128 kbps); false = normal (unos 48 kbps, gasta poco). */
    var highQuality: Boolean
        get() = p.getBoolean("hq", true)
        set(v) { p.edit().putBoolean("hq", v).apply() }

    /** true = barra fija con controles abajo; false = barrita simple que abre el reproductor. */
    var fixedBar: Boolean
        get() = p.getBoolean("barra_fija", true)
        set(v) { p.edit().putBoolean("barra_fija", v).apply() }

    /** true = al terminar lo elegido sigue con música parecida; false = se para. */
    var autoContinue: Boolean
        get() = p.getBoolean("seguir", true)
        set(v) { p.edit().putBoolean("seguir", v).apply() }

    /** Cambia cada vez que se guarda algo, para que las pantallas se vuelvan a leer. */
    private fun bump() {
        version.intValue++
    }

    companion object {
        val version = androidx.compose.runtime.mutableIntStateOf(0)
        @Volatile private var likedCache: Pair<String, Set<String>>? = null
    }
}
