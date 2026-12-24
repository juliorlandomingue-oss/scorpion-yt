package com.scorpiontv.yt.motor

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.webkit.JavascriptInterface
import android.webkit.WebView
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.launch
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * La credencial que YouTube pide para no cortar los videos (PoToken). Se arma con BgUtils (MIT) en un WebView
 * escondido: el motor pide un visitante y su desafío, el WebView corre BotGuard, Google devuelve el permiso
 * (dura unas horas) y con él se firma cada video. Si YouTube marca la sesión como robot, se arma otra.
 */
object Credencial {
    private const val TAG = "Credencial"
    private const val CLAVE = "O43z0dpjhgX20SCx4KAo"
    private const val API = "AIzaSyDyT5W0Jh49F30Pqqtyfdf7pDLFKLJoAnw"
    private const val UA = YtMedia.NAVEGADOR

    private val http by lazy { OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(25, TimeUnit.SECONDS).build() }
    private val main = Handler(Looper.getMainLooper())
    private val candado = Mutex()

    @SuppressLint("StaticFieldLeak") private var web: WebView? = null
    private var vence = 0L
    private val datos = ConcurrentHashMap<String, String>()
    private var paso: CompletableDeferred<Pair<String, String>>? = null
    private val firmas = ConcurrentHashMap<Int, CompletableDeferred<String>>()
    private val n = AtomicInteger()

    /** Cuántas sesiones se armaron (para el aviso de la versión de prueba). */
    var sesiones = 0; private set

    /** Deja lista la sesión con credencial (si ya hay una vigente, no hace nada). */
    suspend fun preparar(c: Context, motor: suspend (String, String?) -> JSONObject) = candado.withLock {
        if (web != null && System.currentTimeMillis() < vence) return@withLock
        val t0 = System.currentTimeMillis()
        val v = motor("visitor", null)
        val visitante = v.getString("visitor")
        val interprete = withContext(Dispatchers.IO) { texto(Request.Builder().url(v.getString("url")).header("User-Agent", UA).build()) }
        datos["interprete"] = interprete; datos["programa"] = v.getString("program"); datos["global"] = v.getString("globalName")
        val snap = enWeb(c) { it.evaluateJavascript("__bgIniciar()", null) }
        datos.remove("interprete")
        val it = withContext(Dispatchers.IO) {
            JSONArray(texto(Request.Builder().url("https://jnn-pa.googleapis.com/\$rpc/google.internal.waa.v1.Waa/GenerateIT")
                .header("x-goog-api-key", API).header("x-user-agent", "grpc-web-javascript/0.1").header("User-Agent", UA)
                .post(JSONArray().put(CLAVE).put(snap).toString().toRequestBody("application/json+protobuf".toMediaType())).build()))
        }
        val token = it.getString(0)
        val dura = it.optLong(1, 3600).coerceIn(600, 43200)
        enWeb(c) { w -> w.evaluateJavascript("__bgMinter(${JSONObject.quote(token)})", null) }
        vence = System.currentTimeMillis() + (dura - 300) * 1000
        motor("sesion", JSONObject().put("visitor", visitante).put("po", firmarSinCandado(visitante)).toString())
        sesiones++
        Log.i(TAG, "credencial lista en ${System.currentTimeMillis() - t0} ms, dura $dura s")
    }

    /** La credencial de un video (o de un visitante). */
    suspend fun firmar(id: String): String = candado.withLock { firmarSinCandado(id) }

    private suspend fun firmarSinCandado(id: String): String {
        val k = n.incrementAndGet()
        val d = CompletableDeferred<String>()
        firmas[k] = d
        main.post { web?.evaluateJavascript("__bgMint($k, ${JSONObject.quote(id)})", null) ?: d.completeExceptionally(YtException("Credencial sin preparar")) }
        return try { withTimeout(15_000) { d.await() } } finally { firmas.remove(k) }
    }

    /** YouTube marcó la sesión: la próxima vez se arma todo de nuevo. */
    fun olvidar() { vence = 0L }

    /** Para la pantalla de "Preparando": true mientras se arma la primera vez. */
    var preparando by androidx.compose.runtime.mutableStateOf(true); private set
    private var calentando = false

    /**
     * Apenas abre la app: arma la credencial de fondo (con reintentos) y la mantiene vigente, así cuando se elige
     * un video ya está lista y no hay que esperar ni salir y volver a entrar.
     */
    fun calentar(c: Context) {
        if (calentando) return
        calentando = true
        val app = c.applicationContext
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.Default).launch {
            var intento = 0
            while (true) {
                val ok = try { preparar(app) { m, a -> YtClient.motor(app, m, a) }; true }
                    catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Throwable) { Log.w(TAG, "calentar: ${e.message}"); false }
                if (ok) { intento = 0; preparando = false }
                else if (++intento >= 2) preparando = false  // no se traba la app: sigue y se reintenta de fondo
                // Vigente: se revisa cada 10 min (renueva antes de vencer). Falló: otra vez en unos segundos.
                kotlinx.coroutines.delay(if (ok) 10 * 60_000L else (5_000L * intento).coerceAtMost(60_000L))
            }
        }
    }

    // Una sola vez: el WebView se crea una vez y queda (antes se cambiaba al crearlo y el primer pedido esperaba
    // al viejo, que nunca terminaba: por eso la primera vez no andaba y la segunda sí).
    private val cargada = CompletableDeferred<Unit>()

    /** Corre algo en el WebView (ya cargado) y espera la respuesta "snap" o "minter". */
    private suspend fun enWeb(c: Context, accion: (WebView) -> Unit): String {
        main.post { if (web == null) crear(c) }
        withTimeout(30_000) { cargada.await() }
        val d = CompletableDeferred<Pair<String, String>>()
        paso = d
        main.post { try { accion(web!!) } catch (e: Throwable) { d.completeExceptionally(e) } }
        val (tipo, valor) = withTimeout(45_000) { d.await() }
        if (tipo == "error") throw YtException("No se pudo armar la credencial: $valor")
        return valor
    }

    @SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
    private fun crear(c: Context) {
        val w = WebView(c.applicationContext)
        w.settings.javaScriptEnabled = true
        w.settings.userAgentString = UA
        w.addJavascriptInterface(Puente, "Puente")
        w.webViewClient = object : android.webkit.WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) { cargada.complete(Unit) }
        }
        val js = c.applicationContext.assets.open("credencial.js").bufferedReader().use { it.readText() }
        // La página se carga "como" youtube.com: BotGuard revisa dónde corre.
        w.loadDataWithBaseURL("https://www.youtube.com/", "<!DOCTYPE html><html><head></head><body><script>$js</script></body></html>", "text/html", "utf-8", null)
        web = w
    }

    private fun texto(r: Request): String = http.newCall(r).execute().use { res ->
        val b = res.body?.string().orEmpty()
        if (!res.isSuccessful) throw YtException("Credencial: Google respondió ${res.code}")
        b
    }

    private object Puente {
        @JavascriptInterface fun dato(nombre: String): String = datos[nombre].orEmpty()
        @JavascriptInterface fun respuesta(tipo: String, valor: String) { paso?.complete(tipo to valor) }
        @JavascriptInterface fun mint(k: Int, token: String, error: String) {
            val d = firmas[k] ?: return
            if (error.isEmpty()) d.complete(token) else d.completeExceptionally(YtException("Credencial: $error"))
        }
    }
}
