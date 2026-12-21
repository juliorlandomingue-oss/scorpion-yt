package com.scorpiontv.yt.motor

import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import java.util.concurrent.TimeUnit

/** Hace los pedidos de NewPipe Extractor por OkHttp. */
object YtDownloader : Downloader() {
    const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0"

    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    /** NewPipe pide todo en inglés y YouTube traduce los títulos: las listas se piden en español. */
    private val LISTAS = Regex("/youtubei/v1/(search|browse|next)")
    private val IDIOMA = Regex("\"hl\"\\s*:\\s*\"[^\"]+\"")
    /** "44 mil vistas" → "44 K vistas": NewPipe solo entiende K y M. */
    private val MIL = Regex("(\\d)[\\s\u00a0]+mil[\\s\u00a0]+(?=(?:de[\\s\u00a0]+)?(?:vistas|visualizaciones|suscriptores))")
    /** "44 k" con espacio duro → "44k". */
    private val CORTO = Regex("(\\d)\u00a0([kKM])(?=[\\s\u00a0\"])")
    private fun enEspanol(b: ByteArray) = String(b, Charsets.UTF_8).replace(IDIOMA, "\"hl\":\"es-419\"").toByteArray()

    override fun execute(request: Request): Response {
        val body = (if (LISTAS.containsMatchIn(request.url())) request.dataToSend()?.let(::enEspanol) else request.dataToSend())?.toRequestBody()
        val b = okhttp3.Request.Builder().method(request.httpMethod(), body).url(request.url())
            .addHeader("User-Agent", USER_AGENT)
        request.headers().forEach { (name, values) ->
            b.removeHeader(name)
            values.forEach { b.addHeader(name, it) }
        }
        client.newCall(b.build()).execute().use { r ->
            if (r.code == 429) throw ReCaptchaException("reCaptcha Challenge requested", request.url())
            val text = r.body?.string()?.let { if (LISTAS.containsMatchIn(request.url())) it.replace(MIL, "$1 K ").replace(CORTO, "$1$2") else it }
            return Response(r.code, r.message, r.headers.toMultimap(), text, r.request.url.toString())
        }
    }
}
