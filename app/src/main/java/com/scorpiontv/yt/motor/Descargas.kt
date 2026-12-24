package com.scorpiontv.yt.motor

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.scorpiontv.yt.Licencia
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Descargar canciones y videos adentro de la app, para escuchar o ver sin conexión. No son archivos sueltos: quedan
 * en una carpeta privada de la app (no aparecen en la galería ni se pueden copiar afuera) y solo se reproducen acá.
 *
 * Las bajadas están atadas a la licencia: si al cliente se le vence la prueba o el código, dejan de reproducirse.
 * Cada tipo (música, video) arma su propio "trabajo" (resuelve el enlace con el motor y escribe el archivo); este
 * objeto pone la cola, la barra de progreso, el guardado y el borrado, iguales para los dos.
 */
object Descargas {
    private const val UA = YtMedia.NAVEGADOR
    private val http by lazy { OkHttpClient.Builder().connectTimeout(20, TimeUnit.SECONDS).readTimeout(40, TimeUnit.SECONDS).build() }
    private val alcance = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val candadoCola = Mutex()

    /** Una descarga terminada. `thumb` es la ruta del archivo local de la miniatura (se ve sin conexión). */
    data class Item(
        val id: String, val tipo: String, val titulo: String, val autor: String,
        val duracion: Long, val thumb: String, val tam: Long, val calidad: String, val fecha: Long,
        val archivo: String, val extra: String
    ) {
        fun json(): JSONObject = JSONObject().put("id", id).put("tipo", tipo).put("titulo", titulo).put("autor", autor)
            .put("duracion", duracion).put("thumb", thumb).put("tam", tam).put("calidad", calidad).put("fecha", fecha)
            .put("archivo", archivo).put("extra", extra)
        companion object {
            fun from(o: JSONObject) = Item(o.optString("id"), o.optString("tipo"), o.optString("titulo"), o.optString("autor"),
                o.optLong("duracion"), o.optString("thumb"), o.optLong("tam"), o.optString("calidad"), o.optLong("fecha"),
                o.optString("archivo"), o.optString("extra"))
        }
    }

    // Lo terminado (lo lee la pantalla de Descargas) y lo que está en la cola / bajando (progreso 0..1).
    val listos = mutableStateListOf<Item>()
    val progreso = mutableStateMapOf<String, Float>()
    val errores = mutableStateMapOf<String, String>()
    private val cola = mutableStateListOf<String>()
    private var cargado = false

    // ---------- carpetas ----------
    private fun dir(c: Context) = File(c.applicationContext.filesDir, "descargas").apply { mkdirs() }
    private fun indice(c: Context) = File(dir(c), "indice.json")
    fun archivo(c: Context, id: String, ext: String) = File(dir(c), "$id.$ext")
    private fun thumbFile(c: Context, id: String) = File(dir(c), "$id.jpg")

    // ---------- índice ----------
    private fun cargar(c: Context) {
        if (cargado) return
        cargado = true
        runCatching {
            val f = indice(c)
            if (f.exists()) {
                val a = JSONArray(f.readText())
                for (i in 0 until a.length()) a.optJSONObject(i)?.let { listos.add(Item.from(it)) }
            }
        }
    }

    private fun guardarIndice(c: Context) {
        runCatching { indice(c).writeText(JSONArray(listos.map { it.json() }).toString()) }
    }

    /** La pantalla de Descargas llama a esto una vez para leer lo guardado. */
    fun iniciar(c: Context) = cargar(c.applicationContext)

    fun lista(tipo: String): List<Item> { return listos.filter { it.tipo == tipo }.sortedByDescending { it.fecha } }
    fun item(id: String): Item? = listos.firstOrNull { it.id == id }
    fun estaListo(id: String): Boolean = listos.any { it.id == id }
    fun archivoListo(id: String): File? = item(id)?.archivo?.let { File(it) }?.takeIf { it.exists() }
    fun thumbListo(id: String): String? = item(id)?.thumb?.takeIf { it.isNotBlank() && File(it).exists() }

    /** NO (no está) · EN_COLA · BAJANDO · LISTO · ERROR. */
    enum class Fase { NO, EN_COLA, BAJANDO, LISTO, ERROR }
    fun fase(id: String): Fase = when {
        estaListo(id) -> Fase.LISTO
        errores.containsKey(id) -> Fase.ERROR
        progreso[id] != null && progreso[id]!! > 0f -> Fase.BAJANDO
        cola.contains(id) || progreso.containsKey(id) -> Fase.EN_COLA
        else -> Fase.NO
    }

    fun espacioTotal(): Long = listos.sumOf { it.tam }

    // ---------- lo que arma cada tipo ----------
    /** Datos de lo que se va a bajar; `trabajo` resuelve el enlace y escribe el archivo, devolviendo el File final. */
    class Pedido(
        val id: String, val tipo: String, val titulo: String, val autor: String,
        val duracion: Long, val thumbUrl: String, val calidad: String,
        val extra: String = "",
        val trabajo: suspend (onProgreso: (Float) -> Unit) -> File
    )

    /**
     * Encola una descarga. No empieza si la licencia no está activa (no se puede bajar con la prueba vencida).
     * Si ya está lista o en la cola, no hace nada. Las descargas van de a una, para no saturar la conexión.
     */
    fun encolar(c: Context, p: Pedido) {
        val app = c.applicationContext
        cargar(app)
        if (estaListo(p.id) || cola.contains(p.id) || progreso.containsKey(p.id)) return
        if (Licencia.estado == Licencia.Estado.VENCIDA || Licencia.estado == Licencia.Estado.SIN_CODIGO) {
            errores[p.id] = "Tu prueba terminó. Renová para descargar."
            return
        }
        errores.remove(p.id)
        progreso[p.id] = 0f
        cola.add(p.id)
        alcance.launch { correr(app, p) }
    }

    private suspend fun correr(c: Context, p: Pedido) = candadoCola.withLock {
        if (estaListo(p.id)) { cola.remove(p.id); progreso.remove(p.id); return }
        try {
            val thumb = runCatching { bajarThumb(c, p.id, p.thumbUrl) }.getOrDefault("")
            val f = p.trabajo { prog -> progreso[p.id] = prog.coerceIn(0.01f, 0.99f) }
            withContext(Dispatchers.Main) {
                listos.removeAll { it.id == p.id }
                listos.add(Item(p.id, p.tipo, p.titulo, p.autor, p.duracion, thumb, f.length(), p.calidad, System.currentTimeMillis(), f.absolutePath, p.extra))
            }
            guardarIndice(c)
        } catch (e: CancellationException) {
            limpiarArchivos(c, p.id); throw e
        } catch (e: Throwable) {
            limpiarArchivos(c, p.id)
            errores[p.id] = amable(e.message ?: "No se pudo descargar.")
        } finally {
            cola.remove(p.id); progreso.remove(p.id)
        }
    }

    private fun amable(e: String) = when {
        e.contains("ENOSPC", true) || e.contains("space", true) -> "No hay espacio en el equipo. Borrá algo e intentá de nuevo."
        e.contains("Sign in", true) || e.startsWith("ROBOT") -> "YouTube frenó la descarga. Probá de nuevo en un rato."
        e.contains("conexión", true) || e.contains("host", true) || e.contains("timeout", true) -> "Se cortó la conexión. Probá de nuevo."
        else -> "No se pudo descargar. ${e.take(90)}"
    }

    /** Borra una descarga (archivos y de la lista). */
    fun borrar(c: Context, id: String) {
        val app = c.applicationContext
        cola.remove(id); progreso.remove(id); errores.remove(id)
        limpiarArchivos(app, id)
        if (listos.removeAll { it.id == id }) guardarIndice(app)
    }

    fun borrarTodo(c: Context, tipo: String) { lista(tipo).forEach { borrar(c, it.id) } }

    fun reintentar(c: Context, p: Pedido) { errores.remove(p.id); encolar(c, p) }

    private fun limpiarArchivos(c: Context, id: String) {
        dir(c).listFiles()?.forEach { if (it.name == "$id.jpg" || it.name.startsWith("$id.") || it.name.startsWith("$id-")) runCatching { it.delete() } }
    }

    // ---------- bajar bytes ----------
    /** El `clen` del enlace de googlevideo = el tamaño total en bytes. Sirve para la barra de progreso. */
    private fun clen(url: String): Long = Regex("[?&]clen=(\\d+)").find(url)?.groupValues?.get(1)?.toLongOrNull() ?: -1L

    /**
     * Baja un enlace de googlevideo por partes (como el reproductor), con User-Agent de navegador: así no lo cortan.
     * Escribe directo al archivo. `peso` = cuánto de la barra ocupa esta parte (para videos que bajan video + audio).
     */
    suspend fun bajarArchivo(url: String, destino: File, onProgreso: (Float) -> Unit, base: Float = 0f, peso: Float = 1f) = withContext(Dispatchers.IO) {
        val total = clen(url)
        val trozo = 3_000_000L
        var desde = 0L
        destino.outputStream().use { out ->
            while (true) {
                val hasta = if (total > 0) minOf(desde + trozo - 1, total - 1) else desde + trozo - 1
                val req = Request.Builder().url(url).header("User-Agent", UA).header("Range", "bytes=$desde-$hasta").build()
                val leido = http.newCall(req).execute().use { r ->
                    if (r.code == 416) return@use -1L
                    if (!r.isSuccessful && r.code != 206 && r.code != 200) throw YtException("Descarga: respuesta ${r.code}")
                    val body = r.body ?: return@use -1L
                    var n = 0L
                    body.byteStream().use { input ->
                        val buf = ByteArray(64 * 1024)
                        while (true) { val k = input.read(buf); if (k < 0) break; out.write(buf, 0, k); n += k }
                    }
                    n
                }
                if (leido <= 0L) break
                desde += leido
                if (total > 0) onProgreso(base + peso * (desde.toFloat() / total).coerceIn(0f, 1f))
                if (total > 0 && desde >= total) break
                if (total <= 0 && leido < trozo) break
            }
        }
        if (destino.length() == 0L) throw YtException("La descarga quedó vacía.")
    }

    private suspend fun bajarThumb(c: Context, id: String, url: String): String = withContext(Dispatchers.IO) {
        if (url.isBlank()) return@withContext ""
        val f = thumbFile(c, id)
        http.newCall(Request.Builder().url(url).header("User-Agent", UA).build()).execute().use { r ->
            val b = r.body ?: return@withContext ""
            if (!r.isSuccessful) return@withContext ""
            f.outputStream().use { it.write(b.bytes()) }
        }
        f.absolutePath
    }
}
