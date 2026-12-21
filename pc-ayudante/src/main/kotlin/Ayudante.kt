package com.scorpiontv.ythelper

import org.json.JSONObject
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import java.io.PrintStream
import java.util.concurrent.Executors
import kotlin.system.exitProcess

/**
 * El extractor pide siempre todo en inglés y YouTube le contesta los títulos traducidos. Las listas (búsqueda, inicio,
 * canal y recomendados) se piden en español, así salen los títulos de verdad.
 */
private object EnEspanol : Downloader() {
    private val listas = Regex("/youtubei/v1/(search|browse|next)")
    private val cantidad = Regex("(\\d+(?:[.,]\\d+)?)[ \u00a0]?(mil|K|k|M|mill\\.|millones)[ \u00a0](?:de[ \u00a0])?(vista|visualiz|suscrip)")
    override fun execute(r: Request): Response {
        val d = r.dataToSend(); if (d == null || !listas.containsMatchIn(r.url())) return YtDownloader.execute(r)
        val x = YtDownloader.execute(Request(r.httpMethod(), r.url(), r.headers(), String(d).replace("\"hl\":\"en-GB\"", "\"hl\":\"es-419\"").toByteArray(), r.localization(), false))
        // "14 mil vistas" y "1,2 M de suscriptores" → 14K y 1.2M, que es lo que entiende el extractor.
        val texto = x.responseBody().replace(cantidad) { m -> m.groupValues[1].replace(',', '.') + (if (m.groupValues[2] == "mil" || m.groupValues[2] .uppercase() == "K") "K" else "M") + " " + m.groupValues[3] }
        return Response(x.responseCode(), x.responseMessage(), x.responseHeaders(), texto, x.latestUrl())
    }
}

/**
 * Lee un pedido por renglón ({"n":1,"method":"search","arg":"..."}) y contesta otro renglón ({"n":1,"ok":true,"data":...}).
 * Son los mismos pedidos que atiende la app de Android. Se cierra sola cuando se cierra Play Pro.
 */
fun main() {
    val salida = PrintStream(java.io.FileOutputStream(java.io.FileDescriptor.out), true, "UTF-8")
    System.setOut(System.err)
    NewPipe.init(EnEspanol, Localization("es", "419"), ContentCountry("PY"))
    val hilos = Executors.newFixedThreadPool(4) { Thread(it).apply { isDaemon = true } }
    System.`in`.bufferedReader(Charsets.UTF_8).forEachLine { l ->
        val p = JSONObject(l)
        hilos.execute {
            val r = JSONObject().put("n", p.optInt("n"))
            try {
                val a = p.optString("arg")
                r.put("data", when (val m = p.optString("method")) {
                    "home" -> Yt.home(); "search" -> Yt.search(a); "more" -> Yt.more(a); "channel" -> Yt.channel(a); "stream" -> Yt.stream(a)
                    else -> throw IllegalArgumentException("Pedido desconocido: $m")
                }).put("ok", true)
            } catch (e: Throwable) { r.remove("data"); r.put("ok", false).put("error", (e.message ?: e.javaClass.simpleName).take(300)) }
            val t = r.toString(); synchronized(salida) { salida.println(t) }
        }
    }
    exitProcess(0)
}
