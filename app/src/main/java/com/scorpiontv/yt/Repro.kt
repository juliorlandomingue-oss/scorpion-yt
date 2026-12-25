package com.scorpiontv.yt

import android.content.Context
import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.scorpiontv.yt.motor.YtClient
import com.scorpiontv.yt.motor.YtItem
import com.scorpiontv.yt.motor.YtMedia
import com.scorpiontv.yt.motor.YtStore
import com.scorpiontv.yt.motor.YtStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Donde se ve el video. */
@OptIn(UnstableApi::class)
@Composable
fun PantallaVideo(r: Repro, m: Modifier) = AndroidView(
    { c -> PlayerView(c).apply { useController = false; isFocusable = false; isFocusableInTouchMode = false; setShutterBackgroundColor(android.graphics.Color.BLACK) } },
    m, update = { it.player = r.exo; it.keepScreenOn = r.andando }, onRelease = { it.player = null }
)

/** El reproductor de video. Sobrevive a los cambios de pantalla: grande, en la página o achicado abajo. */
@OptIn(UnstableApi::class)
class Repro(private val c: Context, private val alcance: CoroutineScope, private val conHistorial: Boolean = true) {
    val exo: ExoPlayer = ExoPlayer.Builder(c, DefaultRenderersFactory(c).setEnableDecoderFallback(true))
        // Arranca con 1,5 s cargados y junta hasta 2 minutos por delante: un corte corto de internet no se nota.
        .setLoadControl(androidx.media3.exoplayer.DefaultLoadControl.Builder().setBufferDurationsMs(30_000, 120_000, 1_500, 3_000).build())
        .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), true)
        .setHandleAudioBecomingNoisy(true).build()
    private val guardado = YtStore(c)

    var item by mutableStateOf<YtItem?>(null); private set
    var datos by mutableStateOf<YtStream?>(null); private set
    var error by mutableStateOf<String?>(null); private set
    var andando by mutableStateOf(false); private set
    var cargando by mutableStateOf(false); private set
    var reconectando by mutableStateOf(false); private set
    var pos by mutableLongStateOf(0L); private set
    var dura by mutableLongStateOf(0L); private set
    var calidad by mutableIntStateOf(guardado.quality); private set
    var subtitulo by mutableStateOf<YtStream.Sub?>(null); private set
    /** Idioma del audio elegido ("" = automático: español primero, si no el original). Se reinicia en cada video. */
    var audioIdioma by mutableStateOf(""); private set
    /** Cuenta atrás para el próximo video; -1 = no hay. */
    var siguienteEn by mutableIntStateOf(-1)
    var alTerminar: (() -> Unit)? = null
    /** Los que se fueron viendo, para volver al anterior. */
    private val anteriores = ArrayDeque<YtItem>()

    private var pedido: Job? = null
    private var fallos = 0
    private var muxed = false   // plan C: tras varios cortes, cae al stream combinado (más estable)
    private var sanoDesde = 0L

    val siguiente get() = datos?.related?.firstOrNull { it.isVideo && !it.live && anteriores.none { a -> a.url == it.url } } ?: datos?.related?.firstOrNull { it.isVideo }
    val hayAnterior get() = anteriores.isNotEmpty()
    val vivo get() = datos?.live == true

    init {
        exo.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(p: Boolean) {
                andando = p
                Ventana.puedeFlotar = p && conHistorial
                if (p) {
                    reconectando = false; sanoDesde = System.currentTimeMillis()
                    // El que sigue (reproducción automática) se deja preparado mientras se mira este.
                    if (conHistorial && guardado.autoplay) siguiente?.let { YtClient.precargar(c, it.url, 15_000) }
                } else guardar()
            }
            override fun onPlaybackStateChanged(e: Int) {
                cargando = e == Player.STATE_BUFFERING
                // "Terminó" mucho antes del final: el video se cortó. Se pide de nuevo y sigue ahí, sin pasar al siguiente.
                val total = (datos?.duration ?: 0L) * 1000L
                if (e == Player.STATE_ENDED && !vivo && total > 0 && exo.currentPosition < total - 8_000 && fallos < 3) {
                    fallos++; reconectando = true; pedir(exo.currentPosition.coerceAtLeast(0L)); return
                }
                if (e == Player.STATE_ENDED) { guardar(); if (guardado.autoplay && siguiente != null && conHistorial) siguienteEn = 5; alTerminar?.invoke() }
            }
            override fun onPlayerError(e: PlaybackException) {
                // YouTube corta los enlaces (403): se pide el video de nuevo y sigue en el mismo segundo.
                if (System.currentTimeMillis() - sanoDesde > 30_000 && sanoDesde > 0) { fallos = 0; muxed = false }
                // Desde el segundo corte seguido se arma una credencial nueva (la de antes pudo quedar marcada).
                if (fallos >= 1) com.scorpiontv.yt.motor.Credencial.olvidar()
                if (fallos >= 2) muxed = true   // plan C
                if (fallos < 4) { fallos++; reconectando = true; pedir(if (vivo) 0L else exo.currentPosition.coerceAtLeast(0L)) }
                else { reconectando = false; error = "No se pudo reproducir este video." }
            }
        })
        alcance.launch {
            var n = 0
            while (true) {
                if (item != null) {
                    pos = exo.currentPosition
                    dura = exo.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: ((datos?.duration ?: item?.duration ?: 0L) * 1000L)
                    if (++n % 20 == 0 && andando) guardar()
                }
                delay(500)
            }
        }
        alcance.launch {
            while (true) {
                delay(1000)
                if (siguienteEn > 0) { siguienteEn--; if (siguienteEn == 0) { siguienteEn = -1; siguiente?.let { abrir(it) } } }
            }
        }
    }

    fun abrir(v: YtItem, desde: Long? = null, volviendo: Boolean = false) {
        guardar()
        item?.takeIf { !volviendo && it.url != v.url }?.let { anteriores.addLast(it); if (anteriores.size > 30) anteriores.removeFirst() }
        item = v; datos = null; subtitulo = null; audioIdioma = ""; fallos = 0; muxed = false; sanoDesde = 0; siguienteEn = -1; pos = 0; dura = v.duration * 1000; reconectando = false
        if (conHistorial) guardado.visto(v)
        pedir(desde ?: if (conHistorial) guardado.position(v.url) else 0L)
    }

    fun volverAlAnterior() {
        if (exo.currentPosition > 5_000 || anteriores.isEmpty()) irA(0) else abrir(anteriores.removeLast(), volviendo = true)
    }

    private fun pedir(desde: Long) {
        val v = item ?: return
        pedido?.cancel()
        exo.stop()
        error = null; cargando = true
        pedido = alcance.launch {
            // Si el video está descargado, se ve del equipo, sin conexión (y sin gastar datos). Atado a la licencia.
            com.scorpiontv.yt.motor.Descargas.archivoListo(v.id)?.let { local ->
                if (Licencia.estado == Licencia.Estado.VENCIDA) { cargando = false; error = "Se te venció la prueba. Renová para ver tus descargas."; return@launch }
                val g = com.scorpiontv.yt.motor.Descargas.item(v.id)
                datos = YtStream(g?.titulo ?: v.title, g?.autor ?: v.channel, "", "", -1, g?.duracion ?: v.duration, false, v.thumb, "", "", emptyList(), emptyList(), emptyList(), emptyList(), emptyList())
                try { exo.setMediaSource(YtMedia.localSource(local), desde); exo.prepare(); exo.play() }
                catch (e: Exception) { cargando = false; error = "No se pudo abrir la descarga." }
                return@launch
            }
            while (true) {
                try {
                    val s = YtClient.stream(c, v.url, usarListo = fallos == 0)
                    datos = s
                    exo.setMediaSource(YtMedia.source(s, calidad, subtitulo, audioIdioma, muxed), if (s.live) C.TIME_UNSET else desde)
                    exo.prepare(); exo.play()
                    return@launch
                } catch (e: CancellationException) { throw e } catch (e: Exception) {
                    if (fallos < 3) { fallos++; reconectando = true; delay(1500L * fallos) }
                    else { reconectando = false; cargando = false; error = e.message ?: "No se pudo reproducir."; return@launch }
                }
            }
        }
    }

    fun reintentar() { fallos = 0; muxed = false; com.scorpiontv.yt.motor.Credencial.olvidar(); pedir(if (vivo) 0L else pos) }

    /** Cambia la calidad o el subtítulo sin perder el lugar. */
    fun elegir(calidad: Int = this.calidad, sub: YtStream.Sub? = subtitulo, audio: String = this.audioIdioma) {
        this.calidad = calidad; subtitulo = sub; audioIdioma = audio; guardado.quality = calidad
        val s = datos ?: return
        val en = exo.currentPosition
        try { exo.setMediaSource(YtMedia.source(s, calidad, sub, audio, muxed), if (s.live) C.TIME_UNSET else en); exo.prepare() } catch (e: Exception) { error = e.message }
    }

    fun alternar() {
        if (error != null) reintentar()
        else if (exo.isPlaying) exo.pause()
        else { siguienteEn = -1; if (exo.playbackState == Player.STATE_ENDED) exo.seekTo(0); exo.play() }
    }
    fun irA(ms: Long) { if (!vivo) { siguienteEn = -1; exo.seekTo(ms.coerceIn(0L, (dura - 500).coerceAtLeast(0L))); pos = exo.currentPosition } }
    fun pausar() = exo.pause()

    private fun guardar() {
        val v = item ?: return
        if (datos != null && !vivo && conHistorial && exo.currentPosition > 0) guardado.save(v, exo.currentPosition, exo.duration.coerceAtLeast(0))
    }

    fun cerrar() {
        guardar(); pedido?.cancel(); exo.stop(); exo.clearMediaItems()
        item = null; datos = null; error = null; siguienteEn = -1; anteriores.clear(); Ventana.puedeFlotar = false; YtStore.cambios.intValue++
    }

    fun soltar() { cerrar(); exo.release() }
}
