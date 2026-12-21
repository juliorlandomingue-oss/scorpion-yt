package com.scorpiontv.yt.musica

import android.content.ComponentName
import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.MoreExecutors

/**
 * Lo que usan las pantallas de Música: qué suena, la cola y los botones. Habla con [MusicService] (que es el que
 * suena, también con la app cerrada).
 */
object MusicHub {
    private var controller: MediaController? = null
    private var connecting = false
    private val pending = mutableListOf<(MediaController) -> Unit>()
    private val main = Handler(Looper.getMainLooper())

    // ---- Estado para las pantallas ----
    var current by mutableStateOf<Song?>(null); private set
    var playing by mutableStateOf(false); private set
    var buffering by mutableStateOf(false); private set
    var queue by mutableStateOf<List<Song>>(emptyList()); private set
    var index by mutableIntStateOf(0); private set
    var shuffle by mutableStateOf(false); private set
    /** Player.REPEAT_MODE_OFF / ALL / ONE */
    var repeat by mutableIntStateOf(Player.REPEAT_MODE_OFF); private set
    /** De dónde sale lo que suena ("Mix Karol G", "Me gusta"...). */
    var source by mutableStateOf(""); private set
    /** Sube cada vez que cambia "Me gusta" desde la notificación. */
    val likeTick = mutableIntStateOf(0)
    /** true = radio sin fin (al acabarse se suman canciones parecidas). */
    @Volatile var radio = false

    // ---- Temporizador para dormir ----
    var sleepAt by mutableLongStateOf(0L); private set
    @Volatile var stopAtEndOfSong = false
    var sleepEndOfSong by mutableStateOf(false); private set
    private val sleepRun = Runnable { controller?.pause(); sleepAt = 0L }

    val hasMusic get() = current != null

    /** Ajustes de Música (Configuración → Personalización). */
    var fixedBar by mutableStateOf(true)
    var autoContinue by mutableStateOf(true)
    private var settingsLoaded = false
    fun loadSettings(c: Context) {
        if (settingsLoaded) return
        settingsLoaded = true
        val st = MusicStore(c); fixedBar = st.fixedBar; autoContinue = st.autoContinue
    }
    fun setFixedBar(c: Context, v: Boolean) { fixedBar = v; MusicStore(c).fixedBar = v }
    fun setAutoContinue(c: Context, v: Boolean) { autoContinue = v; MusicStore(c).autoContinue = v }

    /** Abrir el reproductor grande al entrar a Música (desde la barrita de otras secciones o la notificación). */
    var openPlayer by mutableStateOf(false)
    /** La notificación pidió abrir Música (celular). */
    var openMusicTab by mutableStateOf(false)

    fun connect(c: Context, then: ((MediaController) -> Unit)? = null) {
        loadSettings(c)
        controller?.let { if (it.isConnected) { then?.invoke(it); return } }
        then?.let { pending.add(it) }
        if (connecting) return
        connecting = true
        val app = c.applicationContext
        val token = SessionToken(app, ComponentName(app, MusicService::class.java))
        val f = MediaController.Builder(app, token).buildAsync()
        f.addListener({
            connecting = false
            val mc = try { f.get() } catch (_: Exception) { null } ?: return@addListener
            controller = mc
            mc.addListener(object : Player.Listener {
                override fun onEvents(player: Player, events: Player.Events) = sync(player)
            })
            sync(mc)
            val run = pending.toList(); pending.clear()
            run.forEach { it(mc) }
        }, MoreExecutors.directExecutor())
    }

    private fun sync(p: Player) {
        current = MusicItems.song(p.currentMediaItem)
        playing = p.isPlaying || (p.playWhenReady && p.playbackState == Player.STATE_BUFFERING)
        buffering = p.playbackState == Player.STATE_BUFFERING
        queue = (0 until p.mediaItemCount).mapNotNull { MusicItems.song(p.getMediaItemAt(it)) }
        index = p.currentMediaItemIndex
        shuffle = p.shuffleModeEnabled
        repeat = p.repeatMode
        sleepEndOfSong = stopAtEndOfSong
    }

    fun position(): Long = controller?.currentPosition ?: 0L
    fun duration(): Long = controller?.duration?.takeIf { it != C.TIME_UNSET && it > 0 } ?: ((current?.duration ?: 0) * 1000)

    // ---- Reproducir ----
    /** Suena la lista desde [start]. */
    fun play(c: Context, songs: List<Song>, start: Int = 0, from: String = "", asRadio: Boolean = false, shuffled: Boolean = false) {
        if (songs.isEmpty()) return
        radio = asRadio
        source = from
        connect(c) { mc ->
            mc.shuffleModeEnabled = shuffled
            mc.setMediaItems(songs.map(MusicItems::item), if (shuffled) (songs.indices).random() else start.coerceIn(0, songs.lastIndex), 0L)
            mc.prepare(); mc.play()
        }
    }

    /** Radio de una canción: empieza con ella y sigue con parecidas, sin fin. */
    fun radio(c: Context, s: Song) = play(c, listOf(s), 0, "Radio de ${s.title}", asRadio = true)

    fun playNext(c: Context, s: Song) = connect(c) { mc ->
        if (mc.mediaItemCount == 0) { play(c, listOf(s)); return@connect }
        mc.addMediaItem((mc.currentMediaItemIndex + 1).coerceAtMost(mc.mediaItemCount), MusicItems.item(s))
    }

    fun addToQueue(c: Context, s: Song) = connect(c) { mc ->
        if (mc.mediaItemCount == 0) { play(c, listOf(s)); return@connect }
        mc.addMediaItem(MusicItems.item(s))
    }

    fun toggle() { controller?.let { if (it.isPlaying || (it.playWhenReady && it.playbackState == Player.STATE_BUFFERING)) it.pause() else { if (it.playbackState == Player.STATE_IDLE) it.prepare(); it.play() } } }
    fun next() { controller?.let { if (it.hasNextMediaItem()) it.seekToNextMediaItem() } }
    /** Al principio de la canción va a la anterior; más adelante, vuelve a empezar la misma. */
    fun previous() { controller?.seekToPrevious() }
    fun seekTo(ms: Long) { controller?.seekTo(ms) }
    fun seekBy(ms: Long) { controller?.let { it.seekTo((it.currentPosition + ms).coerceIn(0, duration().coerceAtLeast(0))) } }
    fun jumpTo(i: Int) { controller?.let { if (i in 0 until it.mediaItemCount) { it.seekTo(i, 0L); it.play() } } }
    fun removeAt(i: Int) { controller?.let { if (i in 0 until it.mediaItemCount && i != it.currentMediaItemIndex) it.removeMediaItem(i) } }
    fun move(from: Int, to: Int) { controller?.let { if (from in 0 until it.mediaItemCount && to in 0 until it.mediaItemCount) it.moveMediaItem(from, to) } }
    fun toggleShuffle() { controller?.let { it.shuffleModeEnabled = !it.shuffleModeEnabled } }
    fun cycleRepeat() {
        controller?.let {
            it.repeatMode = when (it.repeatMode) { Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL; Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE; else -> Player.REPEAT_MODE_OFF }
        }
    }

    /** Música achicada a una burbujita (sigue sonando). */
    var minimized by mutableStateOf(false)

    /** ✕ de la barra: para la música y saca el reproductor de la pantalla. */
    fun close() { minimized = false; stop() }

    /** Cierra la música (se va la notificación). */
    fun stop() {
        cancelSleep()
        controller?.let { it.stop(); it.clearMediaItems() }
        radio = false; source = ""
    }

    fun toggleLike(c: Context, s: Song): Boolean {
        val r = MusicStore(c).toggleLike(s)
        MusicService.refreshLikeButton()
        return r
    }

    // ---- Dormir ----
    fun sleepIn(minutes: Int) {
        cancelSleep()
        sleepAt = System.currentTimeMillis() + minutes * 60_000L
        main.postDelayed(sleepRun, minutes * 60_000L)
    }

    fun sleepAtEndOfSong() { cancelSleep(); stopAtEndOfSong = true; sleepEndOfSong = true }

    fun cancelSleep() {
        main.removeCallbacks(sleepRun)
        sleepAt = 0L; stopAtEndOfSong = false; sleepEndOfSong = false
    }

}
