package com.scorpiontv.yt.musica

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.util.Log
import com.whl.quickjs.android.QuickJSLoader
import com.whl.quickjs.wrapper.JSCallFunction
import com.whl.quickjs.wrapper.JSFunction
import com.whl.quickjs.wrapper.QuickJSContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeout
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * Motor de YouTube integrado: corre YouTube.js (assets/ytcore.js) en QuickJS, un motor de JavaScript chico que va
 * dentro de Play Pro. Así funciona igual en cualquier equipo, sin depender del navegador del TV box.
 * Todo lo de QuickJS pasa en un solo hilo propio; los pedidos web los hace OkHttp y vuelven a ese hilo.
 * Devuelve el mismo JSON que la app ayudante.
 */
object YtJs {
    private const val TAG = "YtJs"
    private var handler: Handler? = null
    private var ctx: QuickJSContext? = null
    private val waiting = ConcurrentHashMap<Int, CompletableDeferred<String>>()
    private val ids = AtomicInteger()

    private val http by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    /** Hilo propio con pila grande (las respuestas de YouTube son JSON muy anidados). */
    @Synchronized
    private fun handler(): Handler {
        handler?.let { return it }
        val ready = java.util.concurrent.CountDownLatch(1)
        var h: Handler? = null
        Thread(null, {
            Looper.prepare()
            h = Handler(Looper.myLooper()!!)
            ready.countDown()
            Looper.loop()
        }, "yt-js", 16L * 1024 * 1024).apply { isDaemon = true; start() }
        ready.await()
        handler = h
        return h!!
    }

    /** Respuestas guardadas: en la PC no está la biblioteca nativa de QuickJS. */
    internal var paraPruebas: ((String, String?) -> String)? = null

    /** Pide algo al núcleo (home, search, more, channel, stream) y devuelve {ok, data|error} como texto. */
    suspend fun call(c: Context, method: String, arg: String?): String {
        paraPruebas?.let { return it(method, arg) }
        busy(c, +1)
        val id = ids.incrementAndGet()
        val done = CompletableDeferred<String>()
        waiting[id] = done
        handler().post {
            try {
                val q = ensure(c.applicationContext)
                q.evaluate("__yt(${ascii(JSONObject.quote(method))}, ${ascii(JSONObject.quote(arg ?: ""))}, function (s) { __done($id, s); });", "call.js")
            } catch (e: Throwable) {
                Log.w(TAG, "call $method", e)
                waiting.remove(id)?.complete(JSONObject().put("ok", false).put("error", e.message ?: e.toString()).toString())
            }
        }
        return try {
            withTimeout(45_000) { done.await() }
        } finally {
            waiting.remove(id)
            busy(c, -1)
        }
    }

    // ---------- protección: si la app se cierra con el motor trabajando, la próxima vez se usa la ayudante ----------
    private var working = 0
    private const val FLAG = "yt_js_working"

    @Synchronized
    private fun busy(c: Context, d: Int) {
        val was = working
        working = (working + d).coerceAtLeast(0)
        if ((was == 0) != (working == 0)) {
            // commit (no apply): tiene que quedar escrito aunque la app se cierre enseguida.
            c.applicationContext.getSharedPreferences("youtube", Context.MODE_PRIVATE).edit().putBoolean(FLAG, working > 0).commit()
        }
    }

    /** true si la vez anterior la app se cerró mientras el motor integrado trabajaba (y borra la marca). */
    fun crashedLastTime(c: Context): Boolean {
        val p = c.applicationContext.getSharedPreferences("youtube", Context.MODE_PRIVATE)
        if (working > 0 || !p.getBoolean(FLAG, false)) return false
        p.edit().putBoolean(FLAG, false).apply()
        return true
    }

    // ---------- armado del motor (en el hilo yt-js) ----------
    private fun ensure(app: Context): QuickJSContext {
        ctx?.let { return it }
        val t0 = System.currentTimeMillis()
        QuickJSLoader.init()
        val q = QuickJSContext.create()
        q.setMaxStackSize(4 * 1024 * 1024)   // el hilo tiene 16 MB: queda margen
        val g = q.globalObject
        g.setProperty("__log", JSCallFunction { a -> Log.d(TAG, a.joinToString(" ")); null })
        g.setProperty("__done", JSCallFunction { a ->
            val id = (a.getOrNull(0) as? Number)?.toInt() ?: -1
            waiting.remove(id)?.complete(a.getOrNull(1) as? String ?: "{\"ok\":false,\"error\":\"vacío\"}")
            null
        })
        g.setProperty("__timer", JSCallFunction { a ->
            val ms = (a.getOrNull(0) as? Number)?.toLong() ?: 0L
            val cb = a.getOrNull(1) as? JSFunction   // ya viene con su referencia: se suelta en runCb
            handler().postDelayed({ runCb(cb) }, ms)
            null
        })
        g.setProperty("__http", JSCallFunction { a ->
            val req = a.getOrNull(0) as? String
            val cb = a.getOrNull(1) as? JSFunction
            try { request(req, cb) } catch (e: Throwable) {
                // Nunca dejar un error suelto dentro del motor: se responde como pedido fallido.
                handler().post { runCb(cb, 0, "{}", "", "", e.message ?: "error", null) }
            }
            null
        })
        // Ojo: el objeto global NO se suelta (release): el motor lo guarda y lo sigue usando.
        loadCore(app, q)
        Log.i(TAG, "motor listo en ${System.currentTimeMillis() - t0} ms")
        ctx = q
        return q
    }

    /** Carga ytcore.js tal cual (lo mismo que se probó en la PC). */
    private fun loadCore(app: Context, q: QuickJSContext) {
        app.cacheDir.listFiles { f -> f.name.startsWith("ytcore-") }?.forEach { it.delete() }   // restos de 2.4.0
        val src = app.assets.open("ytcore.js").bufferedReader().use { it.readText() }
        q.evaluate(src, "ytcore.js")
    }

    /** Deja solo caracteres simples (los demás como \uXXXX): el puente con QuickJS no maneja bien los emojis. */
    private fun ascii(s: String): String {
        if (s.all { it.code < 0x7f }) return s
        val b = StringBuilder(s.length + 64)
        for (ch in s) if (ch.code < 0x7f) b.append(ch) else b.append("\\u").append(String.format(java.util.Locale.US, "%04x", ch.code))
        return b.toString()
    }

    private fun runCb(cb: JSFunction?, vararg args: Any?) {
        if (cb == null) return
        try { cb.call(*args) } catch (e: Throwable) { Log.w(TAG, "callback", e) }
        finally { runCatching { cb.release() } }
    }

    // ---------- pedidos web ----------
    private fun request(reqJson: String?, cb: JSFunction?) {
        val r = try { JSONObject(reqJson ?: "{}") } catch (_: Exception) { JSONObject() }
        val url = r.optString("url")
        val method = r.optString("method", "GET").uppercase()
        val b = Request.Builder()
        try { b.url(url) } catch (e: Exception) {
            handler().post { runCb(cb, 0, "{}", "", url, "URL inválida", null) }
            return
        }
        r.optJSONObject("headers")?.let { h -> h.keys().forEach { k -> runCatching { b.header(k, h.optString(k)) } } }
        val body = if (r.isNull("body")) null else r.optString("body").takeIf { it.isNotEmpty() }
        if (method != "GET" && method != "HEAD") {
            val bytes = body?.let { Base64.decode(it, Base64.NO_WRAP) } ?: ByteArray(0)
            b.method(method, bytes.toRequestBody(r.optJSONObject("headers")?.optString("content-type")?.toMediaTypeOrNull()))
        }
        http.newCall(b.build()).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                handler().post { runCb(cb, 0, "{}", "", url, e.message ?: "sin conexión", null) }
            }

            override fun onResponse(call: Call, response: Response) {
                try { answer(response) } catch (e: Throwable) {
                    handler().post { runCb(cb, 0, "{}", "", url, e.message ?: "error", null) }
                }
            }

            private fun answer(response: Response) {
                response.use { res ->
                    val headers = JSONObject()
                    res.headers.names().forEach { n -> headers.put(n.lowercase(), res.headers(n).joinToString(", ")) }
                    val type = res.header("content-type") ?: ""
                    val isText = type.contains("json") || type.contains("text") || type.contains("javascript") || type.contains("xml")
                    val bytes = try { res.body?.bytes() ?: ByteArray(0) } catch (e: IOException) {
                        handler().post { runCb(cb, 0, "{}", "", url, e.message ?: "corte", null) }
                        return
                    }
                    // Texto: pasa directo (JSON con los caracteres especiales como \uXXXX). Lo demás, en base64.
                    val raw = if (isText) String(bytes, Charsets.UTF_8) else null
                    val text = when {
                        raw == null -> null
                        raw.all { it.code < 0x7f } -> raw
                        type.contains("json") -> ascii(raw)
                        else -> null
                    }
                    val b64 = if (text != null) "" else Base64.encodeToString(bytes, Base64.NO_WRAP)
                    val status = res.code
                    val finalUrl = res.request.url.toString()
                    handler().post { runCb(cb, status, ascii(headers.toString()), b64, ascii(finalUrl), null, text) }
                }
            }
        })
    }
}
