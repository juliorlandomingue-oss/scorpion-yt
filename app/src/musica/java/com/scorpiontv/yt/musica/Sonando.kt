package com.scorpiontv.yt.musica

import android.graphics.drawable.BitmapDrawable
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.media3.common.Player
import coil.imageLoader
import coil.request.ImageRequest
import com.scorpiontv.yt.*
import com.scorpiontv.yt.motor.YtItem
import kotlinx.coroutines.delay

/* ---------------------------------------------------------------- lo común */

/** El fondo toma el color de la tapa, como en YT Music. */
@Composable
fun fondoSonando(): Brush {
    val c = LocalContext.current
    val tapa = MusicHub.current?.thumb.orEmpty()
    var color by remember { mutableStateOf(Color(0xFF6B2A5E)) }
    LaunchedEffect(tapa) {
        if (tapa.isBlank()) return@LaunchedEffect
        val b = (c.imageLoader.execute(ImageRequest.Builder(c).data(tapa).size(32).allowHardware(false).build()).drawable as? BitmapDrawable)?.bitmap ?: return@LaunchedEffect
        // El color más vivo de la tapa; si es gris, queda gris.
        var r = 0f; var g = 0f; var a = 0f; var peso = 0.01f
        val hsv = FloatArray(3)
        for (x in 0 until b.width step 2) for (y in 0 until b.height step 2) {
            val p = b.getPixel(x, y)
            android.graphics.Color.colorToHSV(p, hsv)
            val w = .05f + hsv[1] * hsv[2]
            r += android.graphics.Color.red(p) * w; g += android.graphics.Color.green(p) * w; a += android.graphics.Color.blue(p) * w; peso += w
        }
        android.graphics.Color.RGBToHSV((r / peso).toInt().coerceIn(0, 255), (g / peso).toInt().coerceIn(0, 255), (a / peso).toInt().coerceIn(0, 255), hsv)
        color = Color.hsv(hsv[0].coerceIn(0f, 360f), hsv[1].coerceIn(0f, .75f), .48f)
    }
    val v by animateColorAsState(if (Col.oscuro) color else lerp(color, Color.White, .62f), tween(700), label = "tapa")
    return if (LocalTele.current) Brush.horizontalGradient(listOf(v, lerp(v, Col.fondo, .85f), Col.fondo)) else Brush.verticalGradient(0f to v, .75f to lerp(v, Col.fondo, .85f), 1f to Col.fondo)
}

/** El segundo que va, para la barra y la letra. */
@Composable
fun momento(): Long {
    var ms by remember { mutableLongStateOf(MusicHub.position()) }
    LaunchedEffect(MusicHub.playing, MusicHub.current?.id) { while (true) { ms = MusicHub.position(); delay(300) } }
    return ms
}

private fun reloj(ms: Long) = MusicApi.duration(ms / 1000).ifEmpty { "0:00" }

/** Lo que suena, siempre a mano abajo. */
@Composable
fun Barrita(nav: Nav) {
    val s = MusicHub.current ?: return
    val tele = LocalTele.current
    val ms = momento()
    val dura = MusicHub.duration()
    Column(Modifier.fillMaxWidth().background(Col.panel)) {
        Box(Modifier.fillMaxWidth().height(2.dp).background(Col.borde)) { Box(Modifier.fillMaxWidth(if (dura > 0) (ms.toFloat() / dura).coerceIn(0f, 1f) else 0f).fillMaxHeight().background(Marca.color)) }
        Row(Modifier.height(62.dp).padding(end = if (tele) 24.dp else 5.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).fillMaxHeight().tocable(RoundedCornerShape(8.dp)) { nav.sonando = true }.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Foto(s.thumb, Modifier.size(46.dp), RoundedCornerShape(5.dp))
                Column(Modifier.padding(start = 12.dp)) { T(s.title, 15.sp, peso = FontWeight.SemiBold, lineas = 1); T(s.artist, 13.sp, Col.gris, lineas = 1) }
            }
            BotonIcono(if (MusicHub.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, "Pausa", 28.dp) { MusicHub.toggle() }
            BotonIcono(Icons.Filled.SkipNext, "Siguiente", 27.dp) { MusicHub.next() }
            BotonIcono(Icons.Filled.Close, "Cerrar", 21.dp, Col.gris) { MusicHub.close() }
        }
    }
}

@Composable
private fun BotonPlay(andando: Boolean, cargando: Boolean, tam: Dp, m: Modifier = Modifier, alTocar: () -> Unit) =
    Box(m.size(tam + 10.dp).tocable(CircleShape, 1.05f, alTocar = alTocar).padding(5.dp).clip(CircleShape).background(Col.texto), Alignment.Center) {
        if (cargando) CircularProgressIndicator(Modifier.size(tam * .45f), Col.fondo, 4.dp) else Icon(if (andando) Icons.Filled.Pause else Icons.Filled.PlayArrow, "Pausa", Modifier.size(tam * .56f), tint = Col.fondo)
    }

@Composable
private fun Mandos(grande: Boolean, andando: Boolean, cargando: Boolean, playM: Modifier = Modifier, play: () -> Unit) {
    val rep = MusicHub.repeat
    BotonIcono(Icons.Filled.Shuffle, "Mezclar", 25.dp, if (MusicHub.shuffle) Marca.color else Col.texto) { MusicHub.toggleShuffle() }
    BotonIcono(Icons.Filled.SkipPrevious, "Anterior", if (grande) 42.dp else 38.dp) { MusicHub.previous() }
    BotonPlay(andando, cargando, if (grande) 76.dp else 70.dp, playM, play)
    BotonIcono(Icons.Filled.SkipNext, "Siguiente", if (grande) 42.dp else 38.dp) { MusicHub.next() }
    BotonIcono(if (rep == Player.REPEAT_MODE_ONE) Icons.Filled.RepeatOne else Icons.Filled.Repeat, "Repetir", 25.dp, if (rep == Player.REPEAT_MODE_OFF) Col.texto else Marca.color) { MusicHub.cycleRepeat() }
}

/** Barra de tiempo: se toca y se arrastra; en la tele, ◀ ▶ con la barra elegida. */
@Composable
private fun BarraTiempo(ms: Long, dura: Long, m: Modifier = Modifier, ir: (Long) -> Unit) {
    val tele = LocalTele.current
    var mover by remember { mutableStateOf<Long?>(null) }
    var con by remember { mutableStateOf(false) }
    if (tele) LaunchedEffect(mover) { mover?.let { delay(500); ir(it); mover = null } }
    val f = if (dura > 0) ((mover ?: ms).toFloat() / dura).coerceIn(0f, 1f) else 0f
    Column(m) {
        Box(
            Modifier.fillMaxWidth().height(28.dp).onFocusChanged { con = it.isFocused }
                .pointerInput(dura) { detectTapGestures { o -> ir((dura * (o.x / size.width)).toLong()) } }
                    .pointerInput(dura) { detectHorizontalDragGestures(onDragEnd = { mover?.let(ir); mover = null }, onDragCancel = { mover = null }) { ch, _ -> ch.consume(); mover = (dura * (ch.position.x / size.width).coerceIn(0f, 1f)).toLong() } }
                .then(if (!tele) Modifier else Modifier.onKeyEvent { e ->
                    val paso = when (e.key) { Key.DirectionRight -> 10_000L; Key.DirectionLeft -> -10_000L; else -> return@onKeyEvent false }
                    if (e.type == KeyEventType.KeyDown) mover = ((mover ?: ms) + paso).coerceIn(0L, (dura - 1000).coerceAtLeast(0L))
                    true
                }.focusable()), Alignment.CenterStart
        ) {
            val grueso = if (con || mover != null) 7.dp else 4.dp
            Box(Modifier.fillMaxWidth().height(grueso).clip(CircleShape).background(Col.texto.copy(.25f)))
            Box(Modifier.fillMaxWidth(f), Alignment.CenterStart) {
                Box(Modifier.fillMaxWidth().height(grueso).clip(CircleShape).background(Col.texto))
                Box(Modifier.align(Alignment.CenterEnd).size(if (con || mover != null) 20.dp else 13.dp).clip(CircleShape).background(Col.texto))
            }
        }
        Row { T(reloj(mover ?: ms), 13.sp, Col.gris); Spacer(Modifier.weight(1f)); T(reloj(dura), 13.sp, Col.gris) }
    }
}

/** La letra de lo que suena: null = buscando. */
@Composable
private fun letra(s: Song): List<Linea>? {
    val c = LocalContext.current
    var l by remember(s.id) { mutableStateOf<List<Linea>?>(null) }
    LaunchedEffect(s.id) { l = try { Letras.de(c, s, MusicHub.duration()) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { emptyList() } }
    return l
}

/** La línea que se canta queda a la vista y más clara. */
@Composable
private fun Letra(s: Song, ms: Long, tam: Int, m: Modifier = Modifier, alto: Dp = 60.dp) {
    val l = letra(s)
    if (l == null) { Cargando(m); return }
    if (l.isEmpty()) { T("Esta canción no tiene letra.", (tam - 3).sp, Col.gris, m = m.padding(vertical = 20.dp)); return }
    val va = Letras.actual(l, ms)
    val conTiempos = l[0].en >= 0
    val lista = rememberLazyListState()
    LaunchedEffect(va) { if (va >= 0) lista.animateScrollToItem((va - 1).coerceAtLeast(0)) }
    LazyColumn(m, lista, contentPadding = PaddingValues(bottom = alto)) {
        itemsIndexed(l) { i, x ->
            T(x.texto.ifBlank { "♪" }, tam.sp, if (!conTiempos || i == va) Col.texto else Col.texto.copy(.42f), FontWeight.Bold, alto = (tam * 1.35f).sp,
                m = Modifier.fillMaxWidth().then(if (!conTiempos) Modifier else if (LocalTele.current) Modifier.pointerInput(x.en) { detectTapGestures { MusicHub.seekTo(x.en) } } else Modifier.clickable { MusicHub.seekTo(x.en) }).padding(vertical = 7.dp))
        }
    }
}

@Composable
private fun Cola(m: Modifier = Modifier, alto: Dp = 20.dp) {
    val tele = LocalTele.current
    val q = MusicHub.queue
    val va = MusicHub.index
    val lista = rememberLazyListState((va - 1).coerceAtLeast(0))
    val f = remember { FocusRequester() }
    PedirFoco(f, Unit)
    LazyColumn(m, lista, contentPadding = PaddingValues(bottom = alto)) {
        itemsIndexed(q, key = { i, s -> "$i${s.id}" }) { i, s ->
            Row(Modifier.fillMaxWidth().then(if (i == va) Modifier.focusRequester(f) else Modifier).tocable(RoundedCornerShape(10.dp)) { MusicHub.jumpTo(i) }.background(if (i == va) Col.texto.copy(.12f) else Color.Transparent).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Foto(s.thumb, Modifier.size(46.dp), RoundedCornerShape(5.dp))
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) { T(s.title, 15.sp, peso = FontWeight.SemiBold, lineas = 1); T(s.artist, 13.sp, Col.gris, lineas = 1) }
                if (!tele && i != va) BotonIcono(Icons.Filled.Close, "Sacar", 18.dp, Col.gris) { MusicHub.removeAt(i) }
            }
        }
    }
}

@Composable
private fun Similares(nav: Nav, s: Song, m: Modifier = Modifier) {
    val c = LocalContext.current
    var l by remember(s.id) { mutableStateOf<List<Song>?>(null) }
    var error by remember(s.id) { mutableStateOf(false) }
    LaunchedEffect(s.id, error) { if (!error) l = try { MusicApi.radio(c, s.id).filter { it.id != s.id } } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { error = true; null } }
    when {
        error -> Falla("No se pudo cargar.", m) { error = false }
        l == null -> Cargando(m)
        else -> LazyColumn(m) { itemsIndexed(l!!, key = { i, x -> "$i${x.id}" }) { i, x -> FilaCancion(nav, x) { nav.tocar(l!!, i, "Parecidas a ${s.title}") } } }
    }
}

/* ---------------------------------------------------------------- celular */

@Composable
fun Sonando(nav: Nav) {
    val s = MusicHub.current ?: return
    val c = LocalContext.current
    val alcance = rememberCoroutineScope()
    var parte by remember { mutableStateOf("") }
    var conVideo by remember { mutableStateOf(false) }
    var dormir by remember { mutableStateOf(false) }
    val ms = momento()
    MusicStore.version.intValue; MusicHub.likeTick.intValue
    val gusta = nav.guardado.isLiked(s.id)

    // En "Video" suena el video y la música queda en pausa; al volver a "Canción" sigue en el mismo segundo.
    val video = if (conVideo) remember { Repro(c.applicationContext, alcance, false).apply { alTerminar = { MusicHub.next() } } } else null
    if (video != null) {
        LaunchedEffect(s.id) {
            val desde = MusicHub.position()
            if (MusicHub.playing) MusicHub.toggle()
            video.abrir(YtItem("video", "https://www.youtube.com/watch?v=${s.id}", s.title, s.thumb, s.artist, duration = s.duration), desde)
        }
        DisposableEffect(Unit) { onDispose { val en = video.exo.currentPosition; val sigue = video.andando; video.soltar(); if (en > 0) MusicHub.seekTo(en); if (sigue && !MusicHub.playing) MusicHub.toggle() } }
        LifecycleStartEffect(Unit) { onStopOrDispose { conVideo = false } }
    }
    BackHandler { if (parte.isNotEmpty()) parte = "" else nav.sonando = false }

    Column(Modifier.fillMaxSize().background(Col.fondo).background(fondoSonando()).pointerInput(Unit) {}.systemBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            BotonIcono(Icons.Filled.KeyboardArrowDown, "Achicar", 30.dp) { if (parte.isNotEmpty()) parte = "" else nav.sonando = false }
            Spacer(Modifier.weight(1f))
            Row(Modifier.clip(CircleShape).background(Col.texto.copy(.13f)).padding(3.dp)) {
                listOf("Canción" to false, "Video" to true).forEach { (t, v) ->
                    Box(Modifier.clip(CircleShape).background(if (conVideo == v) Col.texto.copy(.22f) else Color.Transparent).clickable { conVideo = v; parte = "" }.padding(horizontal = 18.dp, vertical = 7.dp)) { T(t, 14.sp, peso = FontWeight.SemiBold) }
                }
            }
            Spacer(Modifier.weight(1f))
            BotonIcono(Icons.Filled.MoreVert, "Opciones", 24.dp) { nav.menuLista = null; nav.menu = s }
        }
        if (parte.isEmpty()) BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().pointerInput(Unit) {
            var va = 0f
            detectVerticalDragGestures(onDragStart = { va = 0f }, onDragEnd = { if (va > 90.dp.toPx()) nav.sonando = false else if (va < -90.dp.toPx()) parte = "cola" }) { _, d -> va += d }
        }) {
            val acostado = maxWidth > maxHeight
            val lado = if (acostado) maxHeight - 20.dp else minOf(maxWidth - 46.dp, maxHeight - 330.dp).coerceAtLeast(120.dp)
            val tapa = @Composable {
                if (video != null) Box(Modifier.then(if (acostado) Modifier.fillMaxWidth(.48f) else Modifier.fillMaxWidth().padding(horizontal = 12.dp)).aspectRatio(16 / 9f).clip(RoundedCornerShape(12.dp)).background(Color.Black), Alignment.Center) {
                    PantallaVideo(video, Modifier.fillMaxSize())
                    if (video.error != null) T(video.error!!, 14.sp, Color.White, centro = true, m = Modifier.padding(20.dp)) else if (video.cargando) CircularProgressIndicator(color = Color.White)
                } else Foto(agrandar(s.thumb), Modifier.size(lado), RoundedCornerShape(13.dp))
            }
            val resto = @Composable { m: Modifier ->
                Column(m.padding(horizontal = 22.dp)) {
                    T(s.title, 26.sp, peso = FontWeight.Black, lineas = 1, m = Modifier.basicMarquee())
                    T(s.artist, 17.sp, Col.gris, lineas = 1, m = Modifier.padding(top = 3.dp).clickable(s.artistId.isNotBlank()) { nav.ir(Pagina.Artista(MCard("artist", s.artistId, s.artist, "", ""))) })
                    Row(Modifier.padding(vertical = 14.dp), Arrangement.spacedBy(9.dp)) {
                        val f = Col.texto.copy(.13f)
                        Pastilla("Me gusta", if (gusta) Icons.Filled.ThumbUp else Icons.Outlined.ThumbUp, fondo = f) { MusicHub.toggleLike(c, s) }
                        Pastilla("Guardar", Icons.AutoMirrored.Outlined.PlaylistAdd, fondo = f) { nav.agregar = s }
                        Pastilla("Enviar", Icons.Outlined.Share, fondo = f) { c.compartir("${s.title} · ${s.artist}", "https://music.youtube.com/watch?v=${s.id}") }
                    }
                    if (video != null) BarraTiempo(video.pos, video.dura) { video.irA(it) } else BarraTiempo(ms, MusicHub.duration()) { MusicHub.seekTo(it) }
                    Row(Modifier.fillMaxWidth().padding(top = 4.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                        if (video != null) Mandos(false, video.andando, video.cargando) { video.alternar() } else Mandos(false, MusicHub.playing, MusicHub.buffering) { MusicHub.toggle() }
                    }
                }
            }
            if (acostado) Row(Modifier.fillMaxSize().padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) { tapa(); resto(Modifier.weight(1f)) }
            else Column(Modifier.fillMaxSize(), Arrangement.SpaceEvenly, Alignment.CenterHorizontally) { tapa(); resto(Modifier.fillMaxWidth()) }
        } else {
            Row(Modifier.fillMaxWidth().padding(16.dp, 4.dp, 8.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Foto(s.thumb, Modifier.size(50.dp), RoundedCornerShape(6.dp))
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) { T(s.title, 16.sp, peso = FontWeight.Bold, lineas = 1); T(s.artist, 14.sp, Col.gris, lineas = 1) }
                if (parte == "cola") BotonIcono(Icons.Outlined.Bedtime, "Apagar sola", 22.dp, if (textoDormir() == "No") Col.texto else Marca.color) { dormir = true }
                BotonIcono(if (video?.andando ?: MusicHub.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, "Pausa", 29.dp) { if (video != null) video.alternar() else MusicHub.toggle() }
            }
            when (parte) {
                "cola" -> Cola(Modifier.weight(1f).padding(horizontal = 8.dp))
                "letra" -> Letra(s, video?.pos ?: ms, 24, Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp), 220.dp)
                else -> Similares(nav, s, Modifier.weight(1f))
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)) {
            listOf("cola" to "A continuación", "letra" to "Letra", "similares" to "Similares").forEach { (id, t) ->
                Column(Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).clickable { parte = if (parte == id) "" else id }.padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    T(t, 14.sp, if (parte.isEmpty() || parte == id) Col.texto else Col.gris, FontWeight.Bold, lineas = 1)
                    Box(Modifier.padding(top = 5.dp).width(34.dp).height(3.dp).clip(CircleShape).background(if (parte == id) Col.texto else Color.Transparent))
                }
            }
        }
    }
    if (dormir) Dormir { dormir = false }
}

/* ---------------------------------------------------------------- tele */

@Composable
fun SonandoTele(nav: Nav, m: Modifier) {
    val s = MusicHub.current ?: return
    val c = LocalContext.current
    val ms = momento()
    var cola by remember { mutableStateOf(false) }
    MusicStore.version.intValue; MusicHub.likeTick.intValue
    val gusta = nav.guardado.isLiked(s.id)
    val f = remember { FocusRequester() }
    PedirFoco(f, Unit)
    BackHandler { if (cola) cola = false else nav.sonando = false }
    BoxWithConstraints(m.fillMaxHeight()) {
        val lado = (maxHeight - 210.dp).coerceIn(160.dp, 380.dp)
        Column(Modifier.fillMaxSize().padding(start = 34.dp, end = 44.dp, top = 30.dp, bottom = 18.dp)) {
            Row(Modifier.weight(1f)) {
                Foto(agrandar(s.thumb), Modifier.size(lado), RoundedCornerShape(14.dp))
                Column(Modifier.weight(1f).padding(start = 38.dp)) {
                    T("Sonando ahora", 15.sp, Col.gris)
                    T(s.title, 33.sp, peso = FontWeight.Black, lineas = 2, alto = 38.sp, m = Modifier.padding(top = 4.dp))
                    T(s.artist, 19.sp, Col.gris, lineas = 1, m = Modifier.padding(top = 4.dp, bottom = 18.dp))
                    if (cola) Cola(Modifier.weight(1f)) else Letra(s, ms, 22, Modifier.weight(1f), 160.dp)
                }
            }
            BarraTiempo(ms, MusicHub.duration(), Modifier.padding(top = 10.dp)) { MusicHub.seekTo(it) }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f)) { BotonTele(if (gusta) Icons.Filled.ThumbUp else Icons.Outlined.ThumbUp, "Me gusta") { MusicHub.toggleLike(c, s) } }
                Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) { Mandos(true, MusicHub.playing, MusicHub.buffering, Modifier.focusRequester(f)) { MusicHub.toggle() } }
                Row(Modifier.weight(1f), Arrangement.End) {
                    BotonTele(Icons.AutoMirrored.Outlined.QueueMusic, "A continuación", cola) { cola = !cola }
                    BotonTele(Icons.Filled.MoreVert, "Opciones") { nav.menuLista = null; nav.menu = s }
                }
            }
        }
    }
}

@Composable
private fun BotonTele(i: ImageVector, que: String, activo: Boolean = false, alTocar: () -> Unit) = BotonIcono(i, que, 26.dp, if (activo) Marca.color else Col.texto, alTocar = alTocar)
