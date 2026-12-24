package com.scorpiontv.yt.musica

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.scorpiontv.yt.motor.YtMedia
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.util.concurrent.ConcurrentHashMap

/** Una canción como elemento del reproductor: "ytm://song/ID" se cambia por el enlace del audio recién al sonar. */
object MusicItems {
    fun item(s: Song): MediaItem = MediaItem.Builder()
        .setMediaId(s.id)
        .setUri("ytm://song/${s.id}")
        .setMimeType(MimeTypes.AUDIO_MP4)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(s.title).setArtist(s.artist).setAlbumTitle(s.album.ifBlank { null })
                .setArtworkUri(s.thumb.takeIf { it.isNotBlank() }?.let(Uri::parse))
                .setDurationMs(if (s.duration > 0) s.duration * 1000 else null)
                .setIsPlayable(true).setIsBrowsable(false)
                .setExtras(Bundle().apply { putString("song", s.toJson().toString()) })
                .build()
        ).build()

    fun song(m: MediaItem?): Song? {
        if (m == null) return null
        m.mediaMetadata.extras?.getString("song")?.let { runCatching { return Song.from(org.json.JSONObject(it)) } }
        val md = m.mediaMetadata
        return Song(m.mediaId, md.title?.toString().orEmpty(), md.artist?.toString().orEmpty(), thumb = md.artworkUri?.toString().orEmpty())
    }

    /** Lo que llega desde la pantalla (el enlace no viaja): se vuelve a armar con el id. */
    fun rebuild(m: MediaItem): MediaItem = song(m)?.let { item(it) } ?: m
}

/** De "ytm://song/ID" al enlace del audio de YouTube (se guarda 4 horas; los enlaces duran unas 6). */
@OptIn(UnstableApi::class)
object MusicSource {
    private val cache = ConcurrentHashMap<String, Pair<String, Long>>()

    fun forget(id: String) { cache.remove(id) }

    /** La que sigue se deja con su enlace listo mientras suena esta: el cambio de canción no tiene pausa. */
    fun preparar(c: Context, id: String) {
        if (id.isBlank() || cache.containsKey(id)) return
        val app = c.applicationContext
        Thread { runCatching { resolve(app, id) } }.start()
    }

    private fun resolve(c: Context, id: String): String {
        // Descargada: suena del equipo, sin conexión ni datos. Atada a la licencia.
        com.scorpiontv.yt.motor.Descargas.archivoListo(id)?.let {
            if (com.scorpiontv.yt.Licencia.estado != com.scorpiontv.yt.Licencia.Estado.VENCIDA) return Uri.fromFile(it).toString()
        }
        cache[id]?.let { (url, at) -> if (System.currentTimeMillis() - at < 4 * 3600_000L) return url }
        val list = runBlocking { MusicApi.audio(c, id) }
        val hq = MusicStore(c).highQuality
        val pick = (if (hq) list.firstOrNull() else list.lastOrNull { it.bitrate >= 40_000 } ?: list.lastOrNull())
            ?: throw java.io.IOException("Sin audio")
        cache[id] = pick.url to System.currentTimeMillis()
        return pick.url
    }

    // Las descargadas salen como "file://": esas las lee FileDataSource; las de internet, el de siempre (googlevideo por partes).
    private val base = DataSource.Factory {
        val archivo = androidx.media3.datasource.FileDataSource(); val red = YtMedia.factory.createDataSource()
        object : DataSource {
            private var act: DataSource = red
            override fun open(d: androidx.media3.datasource.DataSpec): Long { act = if (d.uri.scheme == "file") archivo else red; return act.open(d) }
            override fun read(b: ByteArray, o: Int, l: Int) = act.read(b, o, l)
            override fun addTransferListener(t: androidx.media3.datasource.TransferListener) { archivo.addTransferListener(t); red.addTransferListener(t) }
            override fun getUri() = act.uri
            override fun getResponseHeaders() = act.responseHeaders
            override fun close() = act.close()
        }
    }

    fun factory(c: Context): DataSource.Factory = ResolvingDataSource.Factory(base) { spec ->
        if (spec.uri.scheme != "ytm") spec
        else spec.withUri(Uri.parse(resolve(c.applicationContext, spec.uri.lastPathSegment.orEmpty())))
    }
}

/**
 * La música: suena aunque la app esté cerrada, con controles en la notificación, la pantalla bloqueada,
 * los auriculares Bluetooth y el control remoto. Si empieza un video (en vivo, película, YouTube), la música se pausa
 * sola (el video pide el audio).
 */
@OptIn(UnstableApi::class)
class MusicService : MediaSessionService() {
    private var session: MediaSession? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var fetchingRadio = false
    private var retries = 0
    private var sanoDesde = 0L

    // Por dónde va la canción, para darse cuenta si "terminó" antes de tiempo.
    private var vaId = ""
    private var vaPos = 0L
    private var vaDura = 0L
    private val cortes = HashMap<String, Int>()

    override fun onCreate() {
        super.onCreate()
        val player = ExoPlayer.Builder(this)
            // La canción entera se baja por delante (hasta 10 min, ~10 MB): un corte de internet no frena la música.
            // Arranca con 1,5 s; si se vació, espera 4 s antes de seguir para no cortar de nuevo enseguida.
            .setLoadControl(androidx.media3.exoplayer.DefaultLoadControl.Builder().setBufferDurationsMs(90_000, 600_000, 1_500, 4_000)
                .setPrioritizeTimeOverSizeThresholds(true).build())
            .setMediaSourceFactory(DefaultMediaSourceFactory(MusicSource.factory(this)))
            .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        player.addListener(listener(player))
        val open = PendingIntent.getActivity(
            this, 7, Intent(this, com.scorpiontv.yt.MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP).putExtra(EXTRA_OPEN_MUSIC, true),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        session = MediaSession.Builder(this, player).setSessionActivity(open).setCallback(callback).build()
        instance = this
        exo = player
        scope.launch {
            while (true) {
                player.currentMediaItem?.let { if (player.isPlaying) anotar(player, it) }
                delay(1000)
            }
        }
    }

    private fun anotar(player: ExoPlayer, m: MediaItem) {
        vaId = m.mediaId; vaPos = player.currentPosition
        vaDura = player.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: ((MusicItems.song(m)?.duration ?: 0L) * 1000L)
    }

    /** El audio se cortó sin avisar y el reproductor lo tomó como terminado: vuelve a pedirlo y sigue donde iba. */
    private fun seCorto(player: ExoPlayer): Boolean {
        val id = vaId; val pos = vaPos
        if (id.isEmpty() || vaDura <= 0 || pos >= vaDura - 8_000) return false
        val i = (0 until player.mediaItemCount).firstOrNull { player.getMediaItemAt(it).mediaId == id } ?: return false
        val n = (cortes[id] ?: 0) + 1
        if (n > 3) return false
        cortes[id] = n
        MusicSource.forget(id)
        player.stop(); player.seekTo(i, pos); player.prepare(); player.play()
        return true
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    /** Al cerrar la app desde "recientes": si estaba en pausa, se termina; si suena, sigue. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        val p = session?.player
        if (p == null || !p.playWhenReady || p.mediaItemCount == 0) { p?.stop(); stopSelf() }
    }

    override fun onDestroy() {
        scope.cancel()
        session?.run { player.release(); release() }
        session = null
        instance = null
        exo = null
        super.onDestroy()
    }

    // ---- Me gusta en la notificación ----
    private fun likeButton(liked: Boolean): CommandButton =
        CommandButton.Builder(if (liked) CommandButton.ICON_HEART_FILLED else CommandButton.ICON_HEART_UNFILLED)
            .setDisplayName(if (liked) "Quitar de Me gusta" else "Me gusta")
            .setSessionCommand(LIKE)
            .build()

    private fun refreshLike() {
        val s = session ?: return
        val song = MusicItems.song(s.player.currentMediaItem)
        @Suppress("DEPRECATION")
        s.setCustomLayout(listOf(likeButton(song != null && MusicStore(this).isLiked(song.id))))
    }

    private val callback = object : MediaSession.Callback {
        override fun onConnect(session: MediaSession, controller: MediaSession.ControllerInfo): MediaSession.ConnectionResult {
            val song = MusicItems.song(session.player.currentMediaItem)
            @Suppress("DEPRECATION")
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon().add(LIKE).build())
                .setCustomLayout(listOf(likeButton(song != null && MusicStore(this@MusicService).isLiked(song.id))))
                .build()
        }

        override fun onCustomCommand(session: MediaSession, controller: MediaSession.ControllerInfo, customCommand: SessionCommand, args: Bundle): ListenableFuture<SessionResult> {
            if (customCommand.customAction == LIKE.customAction) {
                MusicItems.song(session.player.currentMediaItem)?.let { MusicStore(this@MusicService).toggleLike(it) }
                refreshLike()
                MusicHub.likeTick.intValue++
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }

        override fun onAddMediaItems(mediaSession: MediaSession, controller: MediaSession.ControllerInfo, mediaItems: MutableList<MediaItem>): ListenableFuture<MutableList<MediaItem>> =
            Futures.immediateFuture(mediaItems.map(MusicItems::rebuild).toMutableList())
    }

    private fun listener(player: ExoPlayer) = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO && seCorto(player)) return
            retries = 0; sanoDesde = 0
            vaId = ""
            refreshLike()
            MusicItems.song(mediaItem)?.let { MusicStore(this@MusicService).addHistory(it) }
            // "Al terminar la canción" del temporizador.
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO && MusicHub.stopAtEndOfSong) {
                MusicHub.stopAtEndOfSong = false
                player.pause()
            }
            topUpRadio(player)
            prepararSiguiente(player)
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) { if (isPlaying) sanoDesde = System.currentTimeMillis() }

        override fun onPlaybackStateChanged(state: Int) { if (state == Player.STATE_ENDED) seCorto(player) }

        // Si se adelantó a mano, ese es el lugar nuevo.
        override fun onPositionDiscontinuity(old: Player.PositionInfo, new: Player.PositionInfo, reason: Int) {
            if (reason == Player.DISCONTINUITY_REASON_SEEK && new.mediaItem?.mediaId == vaId) vaPos = new.positionMs
        }

        override fun onPlayerError(error: PlaybackException) {
            val id = player.currentMediaItem?.mediaId ?: return
            MusicSource.forget(id)
            // Venía sonando bien: es un corte nuevo, no el mismo que se repite.
            if (sanoDesde > 0 && System.currentTimeMillis() - sanoDesde > 20_000) retries = 0
            sanoDesde = 0
            val pos = player.currentPosition
            val sinRed = error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED || error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ||
                generateSequence<Throwable>(error) { it.cause }.any { it.message?.contains("Sin conexión") == true }
            // Una canción empezada, o sin internet, no se saltea: se insiste. Solo se pasa de largo la que nunca arrancó.
            val insistir = pos > 3_000 || sinRed
            if (retries < (if (insistir) 10 else 3)) {
                // El enlace venció o la red se cortó: se pide de nuevo desde donde estaba, cada vez con más espera.
                val espera = (retries * 1500L).coerceAtMost(8_000L)
                // Desde el segundo corte seguido, credencial nueva (la de antes pudo quedar marcada).
                if (retries >= 1) com.scorpiontv.yt.motor.Credencial.olvidar()
                retries++
                scope.launch {
                    delay(espera)
                    if (player.currentMediaItem?.mediaId == id && player.playbackState == Player.STATE_IDLE && player.playWhenReady) {
                        player.seekTo(player.currentMediaItemIndex, pos)
                        player.prepare()
                    }
                }
            } else if (!insistir && player.hasNextMediaItem()) {
                retries = 0
                player.seekToNextMediaItem(); player.prepare(); player.play()
            }
        }
    }

    private fun prepararSiguiente(player: ExoPlayer) {
        val i = player.nextMediaItemIndex
        if (i != C.INDEX_UNSET && i < player.mediaItemCount) MusicSource.preparar(this, player.getMediaItemAt(i).mediaId)
    }

    /** Radio sin fin: si se escucha una radio y quedan pocas canciones, se suman más parecidas. */
    private fun topUpRadio(player: ExoPlayer) {
        // Radio pedida, o "seguir con música parecida" (Ajustes) mientras no esté repitiendo la lista.
        val keepGoing = MusicHub.radio || (MusicStore(this).autoContinue && player.repeatMode == Player.REPEAT_MODE_OFF)
        if (!keepGoing || fetchingRadio || player.mediaItemCount == 0) return
        if (player.currentMediaItemIndex < player.mediaItemCount - 3) return
        val last = player.getMediaItemAt(player.mediaItemCount - 1).mediaId
        fetchingRadio = true
        scope.launch {
            try {
                val more = MusicApi.radio(this@MusicService, last)
                val have = (0 until player.mediaItemCount).map { player.getMediaItemAt(it).mediaId }.toHashSet()
                val add = more.filter { it.id !in have }
                if (add.isNotEmpty()) player.addMediaItems(add.map(MusicItems::item))
            } catch (_: Exception) { }
            fetchingRadio = false
        }
    }

    companion object {
        const val EXTRA_OPEN_MUSIC = "abrir_musica"
        val LIKE = SessionCommand("MEGUSTA", Bundle.EMPTY)
        @Volatile var instance: MusicService? = null
        /** El reproductor (mismo proceso): para lo que el control de la pantalla no tiene. */
        @Volatile var exo: ExoPlayer? = null

        fun refreshLikeButton() { instance?.refreshLike() }
    }
}

