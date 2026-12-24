package com.scorpiontv.yt.motor

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

/** Un video o un canal de una lista de YouTube. */
data class YtItem(
    val type: String,          // "video" | "channel"
    val url: String,
    val title: String,
    val thumb: String,
    val channel: String = "",
    val channelUrl: String = "",
    val duration: Long = 0,
    val views: Long = -1,
    val date: String = "",
    val live: Boolean = false,
    val subscribers: Long = -1,
    val avatar: String = ""
) {
    val isVideo get() = type == "video"
    val id: String get() = Regex("[?&]v=([^&]+)").find(url)?.groupValues?.get(1) ?: url
}

data class YtList(val items: List<YtItem>, val next: String?)

data class YtChannel(val name: String, val avatar: String, val banner: String, val subscribers: Long, val list: YtList)

/** Un video listo para reproducir: sus enlaces por calidad, audio y subtítulos. */
data class YtStream(
    val title: String, val channel: String, val channelUrl: String, val channelAvatar: String,
    val views: Long, val duration: Long, val live: Boolean, val thumb: String, val description: String,
    val hls: String, val muxed: List<Video>, val video: List<Video>, val audio: List<Audio>, val subs: List<Sub>,
    val related: List<YtItem>
) {
    data class Video(val url: String, val height: Int, val fps: Int, val mime: String, val codec: String, val bitrate: Int)
    data class Audio(val url: String, val bitrate: Int, val mime: String, val lang: String, val original: Boolean)
    data class Sub(val url: String, val lang: String, val name: String, val auto: Boolean, val mime: String)
}

class YtException(message: String) : Exception(message)

/** Pide al motor propio (YouTube.js en QuickJS, [YtJs]) y convierte lo que devuelve. */
object YtClient {
    /** El motor tal cual: {ok, data|error}. */
    suspend fun motor(c: Context, method: String, arg: String? = null): JSONObject {
        val o = try { JSONObject(YtJs.call(c, method, arg)) } catch (_: kotlinx.coroutines.TimeoutCancellationException) {
            throw YtException("YouTube tardó demasiado en responder (timeout).")
        }
        if (!o.optBoolean("ok")) throw YtException(o.optString("error"))
        return o.optJSONObject("data") ?: JSONObject()
    }

    private suspend fun call(c: Context, method: String, arg: String? = null): JSONObject = try { motor(c, method, arg) }
        catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Throwable) { throw YtException(friendly(e.message ?: e.javaClass.simpleName)) }

    /**
     * Pedido de un video o canción con la credencial ([Credencial]). Si YouTube marca la sesión como robot, se arma
     * otra (hasta 3 veces). Si la credencial no se puede armar (equipo sin WebView), se pide sin ella.
     */
    suspend fun conCredencial(c: Context, method: String, id: String, ref: String): JSONObject {
        var ultimo: Throwable? = null
        for (intento in 0 until 3) {
            val pot = try {
                Credencial.preparar(c) { m, a -> motor(c, m, a) }
                Credencial.firmar(id)
            } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Throwable) {
                android.util.Log.w("YtClient", "sin credencial: ${e.message}"); null
            }
            try {
                return motor(c, method, if (pot == null) ref else JSONObject().put("url", ref).put("id", id).put("pot", pot).toString())
            } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Throwable) {
                ultimo = e
                if (e.message?.startsWith("ROBOT") == true) { Credencial.olvidar(); continue }
                break
            }
        }
        throw YtException(friendly(ultimo?.message ?: "error"))
    }

    private fun friendly(e: String): String = when {
        e.startsWith("ROBOT") -> "YouTube pidió confirmar que no sos un robot. Probá de nuevo en un rato."
        e.contains("Sign in", true) || e.contains("age", true) -> "Este video pide iniciar sesión (edad o privado)."
        e.contains("unavailable", true) || e.contains("not available", true) -> "Este video no está disponible."
        e.contains("reCaptcha", true) -> "YouTube está frenando los pedidos. Esperá un rato y probá de nuevo."
        e.contains("Unable to resolve host", true) || e.contains("timeout", true) || e.contains("fetch failed", true) -> "Sin conexión a internet."
        else -> "No se pudo cargar. ${e.take(120)}"
    }

    suspend fun home(c: Context) = list(call(c, "home"))
    suspend fun search(c: Context, q: String) = list(call(c, "search", q))
    suspend fun more(c: Context, token: String) = list(call(c, "more", token))

    suspend fun channel(c: Context, url: String): YtChannel {
        val o = call(c, "channel", url)
        return YtChannel(o.optString("name"), o.optString("avatar"), o.optString("banner"), o.optLong("subscribers", -1), list(o))
    }

    // ---------- Precarga: el video marcado en la lista se prepara de antemano, así al apretarlo arranca enseguida ----------
    private val listos = java.util.concurrent.ConcurrentHashMap<String, Pair<YtStream, Long>>()
    private val alcance = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO)
    private var precarga: kotlinx.coroutines.Job? = null

    /** Se llama al marcar un video (o con el siguiente que va a sonar). Espera un poquito por si se sigue moviendo. */
    fun precargar(c: Context, url: String, espera: Long = 700) {
        val k = url
        listos[k]?.let { if (System.currentTimeMillis() - it.second < 20 * 60_000L) return }
        precarga?.cancel()
        val app = c.applicationContext
        precarga = alcance.launch {
            kotlinx.coroutines.delay(espera)
            try {
                listos[k] = stream(app, url, usarListo = false) to System.currentTimeMillis()
                if (listos.size > 12) listos.entries.minByOrNull { it.value.second }?.let { listos.remove(it.key) }
            } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Throwable) { }
        }
    }

    /** `usarListo`: si ya se precargó (hace menos de 20 min), se usa eso. En los reintentos se pide de nuevo. */
    suspend fun stream(c: Context, url: String, usarListo: Boolean = false): YtStream {
        if (usarListo) listos.remove(url)?.let { (s, at) -> if (System.currentTimeMillis() - at < 20 * 60_000L) return s }
        val id = Regex("[?&]v=([\\w-]{6,})").find(url)?.groupValues?.get(1) ?: Regex("/(?:shorts|live|embed)/([\\w-]{6,})").find(url)?.groupValues?.get(1) ?: url
        val o = conCredencial(c, "stream", id, url)
        fun <T> arr(name: String, f: (JSONObject) -> T): List<T> = o.optJSONArray(name)?.let { a -> (0 until a.length()).map { f(a.getJSONObject(it)) } } ?: emptyList()
        return YtStream(
            o.optString("title"), o.optString("channel"), o.optString("channelUrl"), o.optString("channelAvatar"),
            o.optLong("views", -1), o.optLong("duration"), o.optBoolean("live"), o.optString("thumb"), o.optString("description"),
            o.optString("hls"),
            arr("muxed") { YtStream.Video(it.optString("url"), it.optInt("height"), 30, it.optString("mime"), "", 0) },
            arr("video") { YtStream.Video(it.optString("url"), it.optInt("height"), it.optInt("fps"), it.optString("mime"), it.optString("codec"), it.optInt("bitrate")) },
            arr("audio") { YtStream.Audio(it.optString("url"), it.optInt("bitrate"), it.optString("mime"), it.optString("lang"), it.optBoolean("original")) },
            arr("subs") { YtStream.Sub(it.optString("url"), it.optString("lang"), it.optString("name"), it.optBoolean("auto"), it.optString("mime")) },
            items(o.optJSONArray("related"))
        )
    }

    private fun list(o: JSONObject) = YtList(items(o.optJSONArray("items")), o.optString("next").takeIf { !o.isNull("next") && it.isNotBlank() })

    fun items(a: JSONArray?): List<YtItem> = if (a == null) emptyList() else (0 until a.length()).mapNotNull { i ->
        val j = a.optJSONObject(i) ?: return@mapNotNull null
        YtItem(
            j.optString("type"), j.optString("url"), j.optString("title"), j.optString("thumb"),
            j.optString("channel").trim(), j.optString("channelUrl"), j.optLong("duration"), j.optLong("views", -1),
            j.optString("date"), j.optBoolean("live"), j.optLong("subscribers", -1), j.optString("avatar")
        )
    }.filter { it.url.isNotBlank() && !(it.isVideo && it.url.contains("/shorts/")) }

    fun toJson(i: YtItem): JSONObject = JSONObject().put("type", i.type).put("url", i.url).put("title", i.title).put("thumb", i.thumb)
        .put("channel", i.channel).put("channelUrl", i.channelUrl).put("duration", i.duration).put("views", i.views)
        .put("date", i.date).put("live", i.live).put("subscribers", i.subscribers).put("avatar", i.avatar)

    // ---- Textos ----
    fun views(v: Long): String = when {
        v < 0 -> ""
        v >= 1_000_000 -> String.format(java.util.Locale.US, "%.1f M vistas", v / 1_000_000.0).replace('.', ',').replace(",0 M", " M")
        v >= 1_000 -> "${v / 1000} mil vistas"
        else -> "$v vistas"
    }

    fun duration(s: Long): String = if (s <= 0) "" else {
        val h = s / 3600; val m = s / 60 % 60; val sec = s % 60
        if (h > 0) String.format(java.util.Locale.US, "%d:%02d:%02d", h, m, sec) else String.format(java.util.Locale.US, "%d:%02d", m, sec)
    }

    fun subscribers(v: Long): String = when {
        v < 0 -> ""
        v >= 1_000_000 -> String.format(java.util.Locale.US, "%.1f M suscriptores", v / 1_000_000.0).replace('.', ',')
        v >= 1_000 -> "${v / 1000} mil suscriptores"
        else -> "$v suscriptores"
    }
}

/** Guardado en el equipo, sin cuenta de Google: canales que sigue y videos empezados ("Seguir viendo"). */
class YtStore(c: Context) {
    private val app = c.applicationContext
    private val p = app.getSharedPreferences("youtube", Context.MODE_PRIVATE)

    fun channels(): List<YtItem> = YtClient.items(JSONArray(p.getString("channels", "[]")))
    fun isFollowing(url: String) = channels().any { it.url == url }
    fun toggleChannel(item: YtItem): Boolean {
        val list = channels().toMutableList()
        val had = list.removeAll { it.url == item.url }
        if (!had) list.add(0, item)
        p.edit().putString("channels", JSONArray(list.take(100).map(YtClient::toJson)).toString()).apply(); cambios.intValue++
        return !had
    }

    fun history(): List<YtItem> = YtClient.items(JSONArray(p.getString("history", "[]")))
    fun position(url: String): Long = p.getLong("pos_" + url.hashCode(), 0L)
    fun progress(url: String): Float = p.getFloat("prog_" + url.hashCode(), 0f)

    fun save(item: YtItem, positionMs: Long, durationMs: Long) {
        if (item.live) return
        val done = durationMs > 0 && positionMs > durationMs - 30_000
        val list = history().filter { it.url != item.url }.toMutableList()
        if (!done && positionMs > 10_000) list.add(0, item)
        p.edit()
            .putString("history", JSONArray(list.take(40).map(YtClient::toJson)).toString())
            .putLong("pos_" + item.url.hashCode(), if (done) 0L else positionMs)
            .putFloat("prog_" + item.url.hashCode(), if (durationMs > 0 && !done) positionMs.toFloat() / durationMs else 0f)
            .apply()
    }

    // ---- Listas propias: "gusta", "despues" y "vistos" ----
    fun lista(cual: String): List<YtItem> = YtClient.items(JSONArray(p.getString("l_$cual", "[]")))
    fun esta(cual: String, url: String) = lista(cual).any { it.url == url }
    private fun poner(cual: String, l: List<YtItem>, tope: Int) {
        p.edit().putString("l_$cual", JSONArray(l.take(tope).map(YtClient::toJson)).toString()).apply(); cambios.intValue++
    }
    fun alternar(cual: String, item: YtItem): Boolean {
        val l = lista(cual); val habia = l.any { it.url == item.url }
        poner(cual, if (habia) l.filter { it.url != item.url } else listOf(item) + l, 300)
        return !habia
    }
    fun visto(item: YtItem) = poner("vistos", listOf(item) + lista("vistos").filter { it.url != item.url }, 150)
    fun borrarVistos() {
        p.edit().putString("history", "[]").apply(); poner("vistos", emptyList(), 1)
    }

    // ---- Búsquedas recientes ----
    fun busquedas(): List<String> = JSONArray(p.getString("busquedas", "[]")).let { a -> (0 until a.length()).map { a.optString(it) } }
    fun buscado(q: String) = p.edit().putString("busquedas", JSONArray((listOf(q) + busquedas().filter { !it.equals(q, true) }).take(12)).toString()).apply()

    /** Calidad elegida: 0 = automática; si no, el alto máximo (1080, 720, 480...). */
    var quality: Int
        get() = p.getInt("quality", 0)
        set(v) { p.edit().putInt("quality", v).apply() }

    var autoplay: Boolean
        get() = p.getBoolean("autoplay", true)
        set(v) { p.edit().putBoolean("autoplay", v).apply() }

    companion object {
        /** Cambia cada vez que se guarda algo, para que las pantallas se vuelvan a leer. */
        val cambios = androidx.compose.runtime.mutableIntStateOf(0)
    }
}
