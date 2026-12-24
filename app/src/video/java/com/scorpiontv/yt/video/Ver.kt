package com.scorpiontv.yt.video

import android.app.Activity
import android.content.pm.ActivityInfo
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.automirrored.outlined.PlaylistAddCheck
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.ClosedCaption
import androidx.compose.material.icons.outlined.HighQuality
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.DownloadForOffline
import androidx.compose.material.icons.outlined.Downloading
import androidx.compose.material.icons.filled.DownloadDone
import com.scorpiontv.yt.motor.DescargasVideo
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.scorpiontv.yt.*
import com.scorpiontv.yt.motor.YtClient
import com.scorpiontv.yt.motor.YtItem
import com.scorpiontv.yt.motor.YtMedia
import com.scorpiontv.yt.motor.YtStore
import kotlinx.coroutines.delay

@Composable
fun Ver(nav: Nav) {
    val tele = LocalTele.current
    val r = nav.repro
    val act = LocalContext.current as? Activity
    val tablet = LocalConfiguration.current.smallestScreenWidthDp >= 600
    var pedida by remember { mutableStateOf(false) }
    val completa = tele || pedida || (!tablet && acostado()) || Ventana.flotando
    BarrasDelSistema(completa)
    if (!tele) {
        // El celular acompaña: acostado = pantalla completa.
        LaunchedEffect(pedida) { if (pedida) act?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE }
        DisposableEffect(Unit) { onDispose { act?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED } }
    }
    val achicar = { pedida = false; act?.requestedOrientation = if (tablet) ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
    var opciones by remember { mutableStateOf(false) }

    if (tele) { VerTele(nav) { opciones = true }; if (opciones) Opciones(nav) { opciones = false }; return }

    BackHandler { if (completa) achicar() else nav.mini = true }
    Column(Modifier.fillMaxSize().background(if (completa) Color.Black else Col.fondo)) {
        Box(if (completa) Modifier.fillMaxSize() else Modifier.fillMaxWidth().background(Color.Black).statusBarsPadding().aspectRatio(16 / 9f)) {
            PantallaVideo(r, Modifier.fillMaxSize())
            if (!Ventana.flotando) Controles(nav, completa, { if (completa) achicar() else pedida = true }, { opciones = true })
        }
        if (!completa) Detalles(nav)
    }
    if (opciones) Opciones(nav) { opciones = false }
    if (!completa) nav.menu?.let { MenuVideo(nav, it) }
}

@Composable
private fun BarrasDelSistema(ocultas: Boolean) {
    val act = LocalContext.current as? Activity ?: return
    DisposableEffect(ocultas) {
        val w = WindowCompat.getInsetsController(act.window, act.window.decorView)
        w.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (ocultas) w.hide(WindowInsetsCompat.Type.systemBars()) else { w.show(WindowInsetsCompat.Type.systemBars()); w.isAppearanceLightStatusBars = false }
        onDispose { w.show(WindowInsetsCompat.Type.systemBars()); w.isAppearanceLightStatusBars = !Col.oscuro }
    }
}

/* ---------------------------------------------------------------- celular */

@Composable
private fun BoxScope.Controles(nav: Nav, completa: Boolean, agrandar: () -> Unit, opciones: () -> Unit) {
    val r = nav.repro
    var ver by remember { mutableStateOf(true) }
    var toque by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    var mover by remember { mutableStateOf<Long?>(null) }
    var salto by remember { mutableIntStateOf(0) }
    LaunchedEffect(ver, r.andando, toque, mover) { if (ver && r.andando && mover == null) { delay(3500); ver = false } }
    LaunchedEffect(salto) { if (salto != 0) { delay(650); salto = 0 } }
    Box(
        Modifier.fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures(onTap = { ver = !ver; toque = SystemClock.elapsedRealtime() }, onDoubleTap = { o ->
                    val atras = o.x < size.width / 2
                    r.irA(r.exo.currentPosition + if (atras) -10_000 else 10_000); salto = if (atras) -1 else 1
                })
            }
            .pointerInput(completa) {
                var va = 0f
                detectVerticalDragGestures(onDragStart = { va = 0f }, onDragEnd = { if (va > 90.dp.toPx()) { if (completa) agrandar() else nav.mini = true } else if (va < -70.dp.toPx() && !completa) agrandar() }) { _, d -> va += d }
            }
    )
    if (salto != 0) T(if (salto < 0) "⏪ 10 s" else "10 s ⏩", 17.sp, Color.White, FontWeight.Bold, Modifier.align(if (salto < 0) Alignment.CenterStart else Alignment.CenterEnd).padding(horizontal = 46.dp))
    Estado(r)
    val visible = ver || !r.andando
    AnimatedVisibility(visible && r.error == null, Modifier.matchParentSize(), enter = fadeIn(), exit = fadeOut()) {
        Box(Modifier.fillMaxSize().background(Color(0x73000000))) {
            Row(Modifier.align(Alignment.TopStart).fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                BotonIcono(Icons.Filled.KeyboardArrowDown, "Achicar", 30.dp, Color.White) { if (completa) agrandar() else nav.mini = true }
                T(if (completa) r.datos?.title ?: r.item?.title.orEmpty() else "", 16.sp, Color.White, FontWeight.SemiBold, Modifier.weight(1f), 1)
                BotonIcono(Icons.Filled.Settings, "Opciones", 23.dp, Color.White, alTocar = opciones)
            }
            if (!r.cargando || r.andando) Row(Modifier.align(Alignment.Center), Arrangement.spacedBy(if (completa) 56.dp else 34.dp), Alignment.CenterVertically) {
                BotonIcono(Icons.Filled.SkipPrevious, "Anterior", 34.dp, Color.White) { toque = SystemClock.elapsedRealtime(); r.volverAlAnterior() }
                BotonIcono(if (r.andando) Icons.Filled.Pause else Icons.Filled.PlayArrow, "Pausa", 52.dp, Color.White) { toque = SystemClock.elapsedRealtime(); r.alternar() }
                BotonIcono(Icons.Filled.SkipNext, "Siguiente", 34.dp, if (r.siguiente != null) Color.White else Color.Gray) { r.siguiente?.let { r.abrir(it) } }
            }
            Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = if (completa) 22.dp else 12.dp).padding(bottom = if (completa) 16.dp else 0.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    T(if (r.vivo) "● EN VIVO" else "${tiempo(mover ?: r.pos)} / ${tiempo(r.dura)}", 13.sp, Color.White, FontWeight.Bold, Modifier.weight(1f))
                    r.datos?.let { s -> YtMedia.pickHeight(s, r.calidad) }?.let { T("${it}p", 13.sp, Color.White, FontWeight.Bold, Modifier.clickable(onClick = opciones).padding(8.dp)) }
                    BotonIcono(if (completa) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen, "Pantalla completa", 25.dp, Color.White, alTocar = agrandar)
                }
                if (!r.vivo) BarraTiempo(r, mover, { mover = it }) { mover?.let { r.irA(it) }; mover = null; toque = SystemClock.elapsedRealtime() }
            }
        }
    }
    Siguiente(nav, Modifier.align(Alignment.Center))
}

fun tiempo(ms: Long) = YtClient.duration(ms / 1000).ifEmpty { "0:00" }

@Composable
private fun BarraTiempo(r: Repro, mover: Long?, alMover: (Long) -> Unit, alSoltar: () -> Unit) = Box(
    Modifier.fillMaxWidth().height(26.dp)
        .pointerInput(r.dura) { detectTapGestures { o -> r.irA((r.dura * (o.x / size.width)).toLong()) } }
        .pointerInput(r.dura) { detectHorizontalDragGestures(onDragEnd = alSoltar, onDragCancel = alSoltar) { ch, _ -> ch.consume(); alMover((r.dura * (ch.position.x / size.width).coerceIn(0f, 1f)).toLong()) } },
    Alignment.CenterStart
) { Linea(if (r.dura > 0) ((mover ?: r.pos).toFloat() / r.dura) else 0f, mover != null) }

@Composable
private fun Linea(f: Float, gruesa: Boolean) = Box(Modifier.fillMaxWidth().height(16.dp), Alignment.CenterStart) {
    Box(Modifier.fillMaxWidth().height(if (gruesa) 6.dp else 4.dp).clip(CircleShape).background(Color(0x66FFFFFF)))
    Box(Modifier.fillMaxWidth(f.coerceIn(0f, 1f)), Alignment.CenterStart) {
        Box(Modifier.fillMaxWidth().height(if (gruesa) 6.dp else 4.dp).clip(CircleShape).background(Marca.color))
        Box(Modifier.align(Alignment.CenterEnd).size(if (gruesa) 16.dp else 12.dp).clip(CircleShape).background(Marca.color))
    }
}

/** Cargando o error, encima del video. */
@Composable
private fun BoxScope.Estado(r: Repro) {
    if (r.error != null) Column(Modifier.matchParentSize().background(Color(0xCC000000)).padding(20.dp), Arrangement.spacedBy(14.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        T(r.error!!, 15.sp, Color.White, centro = true)
        if (LocalTele.current && !conDedo()) T("OK: probar de nuevo  ·  Atrás: volver", 15.sp, Color.White, FontWeight.Bold) else Pastilla("Probar de nuevo") { r.reintentar() }
    }
    else if (r.cargando || r.reconectando) Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
        CircularProgressIndicator(Modifier.size(50.dp), Color.White, 4.dp)
        if (r.reconectando) T("Reconectando…", 14.sp, Color.White, FontWeight.Bold, Modifier.padding(top = 10.dp))
    }
}

@Composable
private fun Siguiente(nav: Nav, m: Modifier) {
    val r = nav.repro
    val v = r.siguiente
    if (r.siguienteEn <= 0 || v == null || Ventana.flotando) return
    Column(m.width(290.dp).clip(RoundedCornerShape(15.dp)).background(Color(0xF0181818)).padding(14.dp)) {
        T("Siguiente en ${r.siguienteEn}", 14.sp, Color.White, FontWeight.Bold)
        T(v.title, 14.sp, Color(0xFFCCCCCC), lineas = 2, m = Modifier.padding(vertical = 5.dp))
        if (LocalTele.current && !conDedo()) T("OK: ver ahora  ·  Atrás: cancelar", 13.sp, Color.White, FontWeight.Bold)
        else Row(Modifier.padding(top = 5.dp), Arrangement.spacedBy(8.dp)) { Pastilla("Ver ahora", activa = true) { r.abrir(v) }; Pastilla("Cancelar") { r.siguienteEn = -1 } }
    }
}

/** Debajo del video: título, canal, botones y parecidos. */
@Composable
private fun Detalles(nav: Nav) {
    val c = LocalContext.current
    val r = nav.repro
    val v = r.item ?: return
    val s = r.datos
    val cambios = YtStore.cambios.intValue
    var elegirCalidad by remember(v.url) { mutableStateOf(false) }
    val descFase = com.scorpiontv.yt.motor.Descargas.fase(v.id)
    val canal = s?.channelUrl?.ifBlank { null } ?: v.channelUrl
    val sigue = remember(canal, cambios) { nav.guardado.isFollowing(canal) }
    val gusta = remember(v.url, cambios) { nav.guardado.esta("gusta", v.url) }
    val guardado = remember(v.url, cambios) { nav.guardado.esta("despues", v.url) }
    var abierta by remember(v.url) { mutableStateOf(false) }
    LazyColumn(Modifier.fillMaxSize().navigationBarsPadding(), contentPadding = PaddingValues(bottom = 20.dp)) {
        item("datos") {
            Column(Modifier.fillMaxWidth().clickable { abierta = !abierta }.padding(14.dp, 14.dp, 14.dp, 10.dp)) {
                T(s?.title?.ifBlank { null } ?: v.title, 19.sp, peso = FontWeight.Bold, lineas = if (abierta) 8 else 2, alto = 25.sp)
                T(listOf(YtClient.views(s?.views ?: v.views), v.date, if (abierta) "" else "más").filter { it.isNotBlank() }.joinToString(" · "), 13.sp, Col.gris, m = Modifier.padding(top = 4.dp))
                if (abierta && !s?.description.isNullOrBlank()) T(limpia(s!!.description), 14.sp, alto = 20.sp, m = Modifier.padding(top = 10.dp))
            }
        }
        item("canal") {
            val nombre = s?.channel?.ifBlank { null } ?: v.channel
            Row(Modifier.fillMaxWidth().clickable { if (canal.isNotBlank()) nav.ir(Pagina.Canal(canal, nombre)) }.padding(horizontal = 14.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                Avatar(s?.channelAvatar?.ifBlank { null } ?: v.avatar, nombre, 40.dp)
                T(nombre, 16.sp, peso = FontWeight.SemiBold, lineas = 1, m = Modifier.weight(1f).padding(horizontal = 12.dp))
                Pastilla(if (sigue) "Suscripto" else "Suscribirme", activa = !sigue) { if (canal.isNotBlank()) nav.guardado.toggleChannel(YtItem("channel", canal, nombre, s?.channelAvatar?.ifBlank { null } ?: v.avatar)) }
            }
        }
        item("botones") {
            LazyRow(contentPadding = PaddingValues(14.dp, 9.dp, 14.dp, 14.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                item { Pastilla("Me gusta", if (gusta) Icons.Filled.ThumbUp else Icons.Outlined.ThumbUp) { nav.guardado.alternar("gusta", completo(v, nav)) } }
                item { Pastilla(if (guardado) "Guardado" else "Guardar", if (guardado) Icons.AutoMirrored.Outlined.PlaylistAddCheck else Icons.AutoMirrored.Outlined.PlaylistAdd) { nav.guardado.alternar("despues", completo(v, nav)) } }
                item { Pastilla("Compartir", Icons.Outlined.Share) { c.compartir(s?.title ?: v.title, v.url) } }
                if (!v.live) item {
                    when (descFase) {
                        com.scorpiontv.yt.motor.Descargas.Fase.LISTO -> Pastilla("Descargado", Icons.Filled.DownloadDone, activa = true) { com.scorpiontv.yt.motor.Descargas.borrar(c, v.id); c.avisar("Quitado de descargas") }
                        com.scorpiontv.yt.motor.Descargas.Fase.BAJANDO, com.scorpiontv.yt.motor.Descargas.Fase.EN_COLA -> Pastilla("Descargando…", Icons.Outlined.Downloading) {}
                        else -> Pastilla("Descargar", Icons.Outlined.DownloadForOffline) { elegirCalidad = true }
                    }
                }
            }
        }
        val otros = s?.related.orEmpty().filter { it.isVideo }
        items(otros, key = { it.url }) { RenglonVideo(nav, it) }
        if (s == null && r.error == null) item("cargando") { Cargando() }
    }
    if (elegirCalidad) Hoja("Descargar video", { elegirCalidad = false }) {
        val f = remember { FocusRequester() }
        PedirFoco(f, Unit)
        Renglon("Calidad normal", "Ocupa poco · para ver sin internet", Icons.Outlined.DownloadForOffline, m = Modifier.focusRequester(f)) { elegirCalidad = false; DescargasVideo.bajar(c, completo(v, nav), DescargasVideo.NORMAL); c.avisar("Descargando…") }
        Renglon("Calidad alta", "Se ve mejor, ocupa más espacio", Icons.Outlined.DownloadForOffline) { elegirCalidad = false; DescargasVideo.bajar(c, completo(v, nav), DescargasVideo.ALTA); c.avisar("Descargando…") }
    }
}

private fun completo(v: YtItem, nav: Nav) = nav.repro.datos?.let { v.copy(title = it.title.ifBlank { v.title }, channel = it.channel.ifBlank { v.channel }, channelUrl = it.channelUrl.ifBlank { v.channelUrl }, avatar = it.channelAvatar.ifBlank { v.avatar }) } ?: v

private fun limpia(html: String) = androidx.core.text.HtmlCompat.fromHtml(html, androidx.core.text.HtmlCompat.FROM_HTML_MODE_LEGACY).toString().trim()

/** El video achicado, arriba del menú: sigue sonando mientras se busca otra cosa. */
@Composable
fun Mini(nav: Nav) {
    val r = nav.repro
    val v = r.item ?: return
    Column(Modifier.fillMaxWidth().background(Col.panel).clickable { nav.mini = false }) {
        Row(Modifier.height(62.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.fillMaxHeight().aspectRatio(16 / 9f).background(Color.Black)) { PantallaVideo(r, Modifier.fillMaxSize()) }
            Column(Modifier.weight(1f).padding(horizontal = 11.dp)) { T(v.title, 14.sp, peso = FontWeight.SemiBold, lineas = 1); T(v.channel, 12.sp, Col.gris, lineas = 1) }
            BotonIcono(if (r.andando) Icons.Filled.Pause else Icons.Filled.PlayArrow, "Pausa", 27.dp) { r.alternar() }
            BotonIcono(Icons.Filled.Close, "Cerrar", 24.dp) { r.cerrar(); nav.mini = false }
        }
        Box(Modifier.fillMaxWidth(if (r.dura > 0) (r.pos.toFloat() / r.dura).coerceIn(0f, 1f) else 0f).height(2.dp).background(Marca.color))
    }
}

/* ---------------------------------------------------------------- tele */

@Composable
private fun VerTele(nav: Nav, opciones: () -> Unit) {
    val r = nav.repro
    val dedo = conDedo()
    val foco = remember { FocusRequester() }
    var toque by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    var ver by remember { mutableStateOf(true) }
    var parecidos by remember { mutableStateOf(false) }
    var mover by remember { mutableStateOf<Long?>(null) }
    val tocar = { ver = true; toque = SystemClock.elapsedRealtime() }
    LaunchedEffect(toque, r.andando) { if (r.andando) { delay(4500); ver = false } }
    LaunchedEffect(r.item?.url) { parecidos = false; tocar() }
    // Mientras se mantiene ◀ ▶ solo se mueve la marca; el video salta una vez, al soltar.
    LaunchedEffect(mover) { mover?.let { delay(600); r.irA(it); mover = null } }
    PedirFoco(foco, parecidos)
    BackHandler { if (parecidos) parecidos = false else if (r.siguienteEn > 0) r.siguienteEn = -1 else r.cerrar() }
    Box(
        Modifier.fillMaxSize().background(Color.Black)
            // Con el dedo: tocar muestra u oculta, doble toque adelanta o atrasa, deslizar hacia arriba trae más videos.
            // Va en el marco (no en una capa aparte) para que deslizar ande también si se empieza sobre un botón.
            .pointerInput(Unit) {
                detectTapGestures(onTap = { if (parecidos) parecidos = false else if (ver && r.andando) ver = false else tocar() }, onDoubleTap = { o ->
                    if (!r.vivo) r.irA(r.exo.currentPosition + if (o.x < size.width / 2) -10_000 else 10_000); tocar()
                })
            }
            .pointerInput(Unit) {
                var va = 0f
                detectVerticalDragGestures(onDragStart = { va = 0f }, onDragEnd = { if (va < -60.dp.toPx()) { if (r.datos?.related.orEmpty().any { it.isVideo }) parecidos = true } else if (va > 60.dp.toPx()) parecidos = false }) { _, d -> va += d }
            }
            .then(if (parecidos) Modifier else Modifier.focusRequester(foco)).onKeyEvent { e ->
            if (e.type != KeyEventType.KeyDown || parecidos) return@onKeyEvent false
            when (e.key) {
                Key.DirectionCenter, Key.Enter, Key.NumPadEnter, Key.MediaPlayPause, Key.Spacebar -> { if (e.nativeKeyEvent.repeatCount == 0) { if (r.siguienteEn > 0) r.siguiente?.let { r.abrir(it) } else r.alternar() }; tocar(); true }
                Key.MediaPlay -> { r.exo.play(); true }
                Key.MediaPause -> { r.pausar(); true }
                Key.MediaNext -> { r.siguiente?.let { r.abrir(it) }; true }
                Key.MediaPrevious -> { r.volverAlAnterior(); true }
                Key.DirectionLeft, Key.MediaRewind, Key.DirectionRight, Key.MediaFastForward -> {
                    if (!r.vivo) {
                        val mas = e.key == Key.DirectionRight || e.key == Key.MediaFastForward
                        val n = e.nativeKeyEvent.repeatCount
                        val paso = when { n >= 20 -> 60_000L; n >= 8 -> 30_000L; else -> 10_000L }
                        mover = ((mover ?: r.pos) + if (mas) paso else -paso).coerceIn(0L, (r.dura - 1000).coerceAtLeast(0L))
                    }
                    tocar(); true
                }
                Key.DirectionUp, Key.Menu -> { opciones(); tocar(); true }
                Key.DirectionDown -> { if (r.datos?.related.orEmpty().any { it.isVideo }) parecidos = true; true }
                else -> false
            }
        }.focusable(!parecidos)
    ) {
        PantallaVideo(r, Modifier.fillMaxSize())
        Estado(r)
        if (dedo && (ver || !r.andando || r.error != null) && !parecidos) {
            Box(Modifier.align(Alignment.TopStart).padding(16.dp).clip(CircleShape).background(Color(0x80000000))) { BotonIcono(Icons.Filled.Close, "Cerrar", 30.dp, Color.White) { r.cerrar() } }
            if (r.error == null && !r.cargando && !r.reconectando) Row(Modifier.align(Alignment.Center), Arrangement.spacedBy(60.dp), Alignment.CenterVertically) {
                BotonIcono(Icons.Filled.SkipPrevious, "Anterior", 44.dp, Color.White) { tocar(); r.volverAlAnterior() }
                BotonIcono(if (r.andando) Icons.Filled.Pause else Icons.Filled.PlayArrow, "Pausa", 66.dp, Color.White) { tocar(); r.alternar() }
                BotonIcono(Icons.Filled.SkipNext, "Siguiente", 44.dp, if (r.siguiente != null) Color.White else Color.Gray) { r.siguiente?.let { r.abrir(it) } }
            }
        }
        AnimatedVisibility((ver || !r.andando) && !parecidos && r.error == null, Modifier.align(Alignment.BottomCenter), enter = fadeIn(), exit = fadeOut()) {
            Column(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xE6000000)))).padding(start = 44.dp, end = 44.dp, top = 70.dp, bottom = 26.dp)) {
                T(r.datos?.title?.ifBlank { null } ?: r.item?.title.orEmpty(), 25.sp, Color.White, FontWeight.Black, lineas = 2)
                T(listOf(r.datos?.channel ?: r.item?.channel.orEmpty(), YtClient.views(r.datos?.views ?: -1)).filter { it.isNotBlank() }.joinToString(" · "), 15.sp, Color(0xFFCCCCCC), m = Modifier.padding(top = 4.dp, bottom = 12.dp))
                if (!r.vivo) BarraTiempo(r, mover, { mover = it; tocar() }) { mover?.let { r.irA(it) }; mover = null; tocar() }
                Row(Modifier.padding(top = 6.dp), Arrangement.spacedBy(22.dp), Alignment.CenterVertically) {
                    T(if (r.vivo) "● EN VIVO" else "${tiempo(mover ?: r.pos)} / ${tiempo(r.dura)}", 15.sp, Color.White, FontWeight.Bold)
                    Spacer(Modifier.weight(1f))
                    if (dedo) { Pastilla("Más videos", Icons.Filled.KeyboardArrowUp) { if (r.datos?.related.orEmpty().any { it.isVideo }) parecidos = true }; Pastilla("Opciones", Icons.Filled.Settings) { opciones(); tocar() } }
                    else { Tecla("OK", if (r.andando) "Pausa" else "Reproducir"); Tecla("◀ ▶", "Adelantar"); Tecla("▲", "Opciones"); Tecla("▼", "Más videos") }
                }
            }
        }
        if (parecidos) Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xF2000000)))).padding(top = 50.dp, bottom = 20.dp)) {
            T("A continuación", 21.sp, Color.White, FontWeight.Black, Modifier.padding(start = 44.dp, bottom = 6.dp))
            val f = remember(r.item?.url) { Foco() }
            ConFoco(f) {
                LazyRow(Modifier.focusGroup(), contentPadding = PaddingValues(horizontal = 38.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(r.datos?.related.orEmpty().filter { it.isVideo }, key = { _, v -> v.url }) { i, v -> TarjetaTele(nav, v, Modifier.width(240.dp), i == 0) }
                }
            }
        }
        Siguiente(nav, Modifier.align(Alignment.BottomEnd).padding(40.dp))
    }
}

@Composable
private fun Tecla(t: String, que: String) = Row(verticalAlignment = Alignment.CenterVertically) {
    T(t, 13.sp, Color.White, FontWeight.Bold, Modifier.clip(RoundedCornerShape(6.dp)).background(Color(0x40FFFFFF)).padding(horizontal = 8.dp, vertical = 3.dp))
    T(que, 14.sp, Color(0xFFCCCCCC), m = Modifier.padding(start = 7.dp))
}

/* ---------------------------------------------------------------- opciones */

@Composable
private fun Opciones(nav: Nav, cerrar: () -> Unit) {
    val tele = LocalTele.current
    val r = nav.repro
    val c = LocalContext.current
    val v = r.item ?: return
    val s = r.datos
    var parte by remember { mutableStateOf("") }
    val f = remember { FocusRequester() }
    PedirFoco(f, parte)
    val cambios = YtStore.cambios.intValue
    Hoja(when (parte) { "calidad" -> "Calidad"; "subs" -> "Subtítulos"; "audio" -> "Idioma del audio"; "descargar" -> "Descargar video"; else -> "Opciones" }, { if (parte.isEmpty()) cerrar() else parte = "" }) {
        LazyColumn {
            when (parte) {
                "calidad" -> {
                    val auto = s?.let { YtMedia.pickHeight(it, 0) }
                    item { Renglon("Automática", if (auto != null) "Ahora: ${auto}p" else "", marcado = r.calidad == 0, m = Modifier.focusRequester(f)) { r.elegir(0); cerrar() } }
                    items(s?.let { YtMedia.qualities(it) }.orEmpty()) { q -> Renglon(nombreCalidad(q), marcado = r.calidad == q) { r.elegir(q); cerrar() } }
                }
                "subs" -> {
                    item { Renglon("Sin subtítulos", marcado = r.subtitulo == null, m = Modifier.focusRequester(f)) { r.elegir(sub = null); cerrar() } }
                    items(s?.let { YtMedia.subtitleOptions(it) }.orEmpty()) { t -> Renglon(t.name + if (t.auto) " (automáticos)" else "", marcado = r.subtitulo == t) { r.elegir(sub = t); cerrar() } }
                }
                "audio" -> {
                    item { Renglon("Automático", marcado = r.audioIdioma.isBlank(), m = Modifier.focusRequester(f)) { r.elegir(audio = ""); cerrar() } }
                    items(s?.let { YtMedia.audioIdiomas(it) }.orEmpty()) { a -> Renglon(a.nombre + if (a.original) " (original)" else "", marcado = r.audioIdioma == a.lang) { r.elegir(audio = a.lang); cerrar() } }
                }
                "descargar" -> {
                    item { Renglon("Calidad normal", "Ocupa poco · para ver sin internet", Icons.Outlined.DownloadForOffline, m = Modifier.focusRequester(f)) { DescargasVideo.bajar(c, completo(v, nav), DescargasVideo.NORMAL); c.avisar("Descargando…"); cerrar() } }
                    item { Renglon("Calidad alta", "Se ve mejor, ocupa más espacio", Icons.Outlined.DownloadForOffline) { DescargasVideo.bajar(c, completo(v, nav), DescargasVideo.ALTA); c.avisar("Descargando…"); cerrar() } }
                }
                else -> {
                    if (tele) {
                        item { val g = remember(cambios) { nav.guardado.esta("gusta", v.url) }; Renglon(if (g) "Te gusta" else "Me gusta", icono = if (g) Icons.Filled.ThumbUp else Icons.Outlined.ThumbUp, m = Modifier.focusRequester(f)) { nav.guardado.alternar("gusta", completo(v, nav)) } }
                        item { val g = remember(cambios) { nav.guardado.esta("despues", v.url) }; Renglon(if (g) "Guardado en Ver después" else "Ver después", icono = if (g) Icons.AutoMirrored.Outlined.PlaylistAddCheck else Icons.AutoMirrored.Outlined.PlaylistAdd) { nav.guardado.alternar("despues", completo(v, nav)) } }
                        if (s != null && s.channelUrl.isNotBlank()) {
                            item { val g = remember(cambios) { nav.guardado.isFollowing(s.channelUrl) }; Renglon(if (g) "Suscripto" else "Suscribirme", s.channel, if (g) Icons.Filled.Check else Icons.Filled.Add) { nav.guardado.toggleChannel(YtItem("channel", s.channelUrl, s.channel, s.channelAvatar)) } }
                            item { Renglon("Ver el canal", s.channel, Icons.Filled.AccountCircle) { cerrar(); r.cerrar(); nav.ir(Pagina.Canal(s.channelUrl, s.channel)) } }
                        }
                    }
                    if (s != null && !s.live) {
                        item { Renglon("Calidad", nombreCalidad(r.calidad), Icons.Outlined.HighQuality, m = if (tele) Modifier else Modifier.focusRequester(f)) { parte = "calidad" } }
                        if (s.subs.isNotEmpty()) item { Renglon("Subtítulos", r.subtitulo?.name ?: "Apagados", Icons.Outlined.ClosedCaption) { parte = "subs" } }
                        val idiomas = YtMedia.audioIdiomas(s)
                        if (idiomas.isNotEmpty()) item { Renglon("Idioma del audio", idiomas.firstOrNull { it.lang == r.audioIdioma }?.nombre ?: "Automático", Icons.Outlined.Translate) { parte = "audio" } }
                        item {
                            when (com.scorpiontv.yt.motor.Descargas.fase(v.id)) {
                                com.scorpiontv.yt.motor.Descargas.Fase.LISTO -> Renglon("Quitar descarga", "Ya lo tenés sin internet", Icons.Filled.DownloadDone) { com.scorpiontv.yt.motor.Descargas.borrar(c, v.id); c.avisar("Quitado de descargas"); cerrar() }
                                com.scorpiontv.yt.motor.Descargas.Fase.BAJANDO, com.scorpiontv.yt.motor.Descargas.Fase.EN_COLA -> Renglon("Descargando…", "Esperá un momento", Icons.Outlined.Downloading) {}
                                else -> Renglon("Descargar", "Para ver sin internet", Icons.Outlined.DownloadForOffline) { parte = "descargar" }
                            }
                        }
                    }
                }
            }
        }
    }
}
