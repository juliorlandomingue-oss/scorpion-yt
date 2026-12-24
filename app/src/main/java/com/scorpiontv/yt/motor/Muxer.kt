package com.scorpiontv.yt.motor

import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.File
import java.nio.ByteBuffer

/**
 * Junta el video y el audio (que YouTube manda por separado) en un solo archivo MP4, sin volver a comprimir: copia
 * los cuadros tal cual, así es rápido y no pierde calidad. Se usa cuando se descarga un video en calidad alta.
 */
object Muxer {
    fun combinar(video: File, audio: File, salida: File) {
        val mux = MediaMuxer(salida.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        val fuentes = ArrayList<Triple<MediaExtractor, Int, Int>>() // extractor, pista origen, pista destino
        try {
            for (f in listOf(video, audio)) {
                val ex = MediaExtractor()
                ex.setDataSource(f.absolutePath)
                var pista = -1
                for (i in 0 until ex.trackCount) {
                    val fmt = ex.getTrackFormat(i)
                    val tipo = fmt.getString(MediaFormat.KEY_MIME) ?: ""
                    val quiero = if (f == video) tipo.startsWith("video/") else tipo.startsWith("audio/")
                    if (quiero) { pista = i; ex.selectTrack(i); fuentes.add(Triple(ex, i, mux.addTrack(fmt))); break }
                }
                if (pista < 0) { ex.release(); throw YtException("El archivo bajado no tiene ${if (f == video) "video" else "audio"}.") }
            }
            mux.start()
            val buf = ByteBuffer.allocate(1 shl 20)
            val info = android.media.MediaCodec.BufferInfo()
            for ((ex, _, destino) in fuentes) {
                while (true) {
                    buf.clear()
                    val n = ex.readSampleData(buf, 0)
                    if (n < 0) break
                    info.offset = 0; info.size = n; info.presentationTimeUs = ex.sampleTime
                    info.flags = if (ex.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) android.media.MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
                    mux.writeSampleData(destino, buf, info)
                    ex.advance()
                }
            }
            mux.stop()
        } finally {
            runCatching { mux.release() }
            fuentes.forEach { runCatching { it.first.release() } }
        }
    }
}
