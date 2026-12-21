package com.scorpiontv.yt.motor

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import kotlin.math.min

/**
 * YouTube frena las descargas largas (un video de un tirón baja a ~1 Mbps). Pedido de a partes de 1 MB con
 * "&range=" baja a toda velocidad, como hace NewPipe. Esto lo hace solo para los enlaces de googlevideo.com.
 */
@OptIn(UnstableApi::class)
private class ChunkedDataSource(private val upstream: DataSource.Factory, private val chunk: Long = 1_000_000L) : BaseDataSource(true) {
    private var spec: DataSpec? = null
    private var current: DataSource? = null
    private var pos = 0L
    private var end = -1L          // exclusivo; -1 = no se sabe
    private var chunkLeft = 0L
    private var opened = false

    override fun open(dataSpec: DataSpec): Long {
        transferInitializing(dataSpec)
        spec = dataSpec
        pos = dataSpec.position
        val clen = dataSpec.uri.getQueryParameter("clen")?.toLongOrNull()
        end = when {
            dataSpec.length != C.LENGTH_UNSET.toLong() -> pos + dataSpec.length
            clen != null -> clen
            else -> -1L
        }
        openChunk()
        opened = true
        transferStarted(dataSpec)
        return if (end > 0) end - pos else C.LENGTH_UNSET.toLong()
    }

    private fun openChunk() {
        current?.close()
        val s = spec!!
        val to = (if (end > 0) min(pos + chunk, end) else pos + chunk) - 1
        val uri = s.uri.buildUpon().appendQueryParameter("range", "$pos-$to").build()
        val ds = upstream.createDataSource()
        ds.open(DataSpec.Builder().setUri(uri).setHttpRequestHeaders(s.httpRequestHeaders).build())
        current = ds
        chunkLeft = to - pos + 1
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (end in 1..pos) return C.RESULT_END_OF_INPUT
        if (chunkLeft <= 0) openChunk()
        val n = current!!.read(buffer, offset, min(length.toLong(), chunkLeft).toInt())
        if (n == C.RESULT_END_OF_INPUT) {
            // La parte vino más corta de lo pedido: si no sabíamos el largo, se terminó el archivo.
            if (end < 0) return C.RESULT_END_OF_INPUT
            chunkLeft = 0
            return if (pos >= end) C.RESULT_END_OF_INPUT else read(buffer, offset, length)
        }
        pos += n
        chunkLeft -= n
        bytesTransferred(n)
        return n
    }

    override fun getUri(): Uri? = spec?.uri

    override fun close() {
        try { current?.close() } finally {
            current = null
            if (opened) { opened = false; transferEnded() }
        }
    }
}

@OptIn(UnstableApi::class)
object YtMedia {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()
    private val http = OkHttpDataSource.Factory(client)

    /** googlevideo.com en partes; lo demás (subtítulos, HLS de vivos), normal. */
    val factory = DataSource.Factory { RoutingDataSource(http.createDataSource(), ChunkedDataSource(http)) }

    private class RoutingDataSource(private val plain: DataSource, private val chunked: DataSource) : DataSource by plain {
        private var active: DataSource = plain
        override fun addTransferListener(transferListener: androidx.media3.datasource.TransferListener) {
            plain.addTransferListener(transferListener); chunked.addTransferListener(transferListener)
        }
        override fun open(dataSpec: DataSpec): Long {
            active = if (dataSpec.uri.host?.endsWith("googlevideo.com") == true) chunked else plain
            return active.open(dataSpec)
        }
        override fun read(buffer: ByteArray, offset: Int, length: Int) = active.read(buffer, offset, length)
        override fun getUri(): Uri? = active.uri
        override fun getResponseHeaders(): Map<String, List<String>> = active.responseHeaders
        override fun close() = active.close()
    }

    /** Las calidades que se pueden elegir (alto en píxeles), de mayor a menor. */
    fun qualities(s: YtStream): List<Int> = s.video.filter { playableVideo(it) }.map { it.height }.distinct().sortedDescending()

    /** MP4 (H.264): lo decodifica cualquier TV Box. VP9/AV1 no siempre. */
    private fun playableVideo(v: YtStream.Video) = v.mime.contains("mp4") && v.codec.startsWith("avc")

    /** Alto que se va a usar: el elegido, o en automático hasta 1080p. */
    fun pickHeight(s: YtStream, wanted: Int): Int? {
        val q = qualities(s)
        if (q.isEmpty()) return null
        val limit = if (wanted <= 0) 1080 else wanted
        return q.firstOrNull { it <= limit } ?: q.last()
    }

    /** Lo que suena: video + audio por separado (como manda YouTube), o el vivo por HLS. */
    fun source(s: YtStream, wantedHeight: Int, subtitle: YtStream.Sub?): MediaSource {
        if (s.live && s.hls.isNotBlank()) {
            return HlsMediaSource.Factory(http).createMediaSource(MediaItem.fromUri(s.hls))
        }
        val subs = listOfNotNull(subtitle?.let {
            MediaItem.SubtitleConfiguration.Builder(Uri.parse(it.url))
                .setMimeType(subMime(it))
                .setLanguage(it.lang)
                .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                .build()
        })
        val mf = DefaultMediaSourceFactory(factory)
        val h = pickHeight(s, wantedHeight)
        val video = s.video.filter { playableVideo(it) && it.height == h }.maxByOrNull { it.bitrate }
        val audio = s.audio.filter { it.mime.contains("mp4") || it.mime.contains("m4a") }.let { a ->
            a.filter { it.original }.ifEmpty { a.filter { it.lang.startsWith("es") } }.ifEmpty { a }
        }.maxByOrNull { it.bitrate } ?: s.audio.maxByOrNull { it.bitrate }
        if (video == null || audio == null) {
            val muxed = s.muxed.maxByOrNull { it.height } ?: throw YtException("Este video no tiene una calidad que se pueda ver en el equipo.")
            return mf.createMediaSource(MediaItem.Builder().setUri(muxed.url).setSubtitleConfigurations(subs).build())
        }
        val v = mf.createMediaSource(MediaItem.Builder().setUri(video.url).setMimeType(MimeTypes.VIDEO_MP4).setSubtitleConfigurations(subs).build())
        val a = mf.createMediaSource(MediaItem.Builder().setUri(audio.url).setMimeType(MimeTypes.AUDIO_MP4).build())
        return MergingMediaSource(true, v, a)
    }

    private fun subMime(s: YtStream.Sub): String = when {
        s.mime.contains("vtt") -> MimeTypes.TEXT_VTT
        s.mime.contains("ttml") || s.mime.contains("xml") -> MimeTypes.APPLICATION_TTML
        else -> MimeTypes.TEXT_VTT
    }

    /** Los subtítulos que conviene ofrecer: uno por idioma, prefiriendo los escritos a mano y en formato VTT. */
    fun subtitleOptions(s: YtStream): List<YtStream.Sub> =
        s.subs.groupBy { it.lang + it.auto }.values.map { g -> g.firstOrNull { it.mime.contains("vtt") } ?: g.first() }
            .sortedWith(compareBy({ it.auto }, { !it.lang.startsWith("es") }))
}
