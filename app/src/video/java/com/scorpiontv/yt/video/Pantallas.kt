package com.scorpiontv.yt.video

import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.automirrored.outlined.PlaylistAddCheck
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material.icons.outlined.DownloadForOffline
import androidx.compose.material.icons.outlined.Downloading
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DownloadDone
import com.scorpiontv.yt.motor.Descargas
import com.scorpiontv.yt.motor.DescargasVideo
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scorpiontv.yt.*
import com.scorpiontv.yt.motor.YtChannel
import com.scorpiontv.yt.motor.YtClient
import com.scorpiontv.yt.motor.YtItem
import com.scorpiontv.yt.motor.YtMedia
import com.scorpiontv.yt.motor.YtStore

private val TEMAS = listOf(
    "Música" to "música video oficial estreno", "Fútbol" to "resumen fútbol goles español", "Noticias" to "noticias Paraguay hoy", "Cocina" to "recetas de cocina fáciles",
    "Películas" to "tráiler oficial español latino", "Juegos" to "gameplay en español", "Humor" to "humor en español", "Tecnología" to "tecnología novedades español"
)

private class Rubro(val nombre: String, val busqueda: String, val icono: ImageVector, val color: Color)

private val RUBROS = listOf(
    Rubro("Música", TEMAS[0].second, Icons.Outlined.MusicNote, Color(0xFFC2185B)), Rubro("Fútbol", TEMAS[1].second, Icons.Outlined.SportsSoccer, Color(0xFF2E7D32)),
    Rubro("En vivo", "en vivo ahora español", Icons.Outlined.Sensors, Color(0xFFD32F2F)), Rubro("Noticias", TEMAS[2].second, Icons.Outlined.Newspaper, Color(0xFF1565C0)),
    Rubro("Juegos", TEMAS[5].second, Icons.Outlined.SportsEsports, Color(0xFF6A1B9A)), Rubro("Cocina", TEMAS[3].second, Icons.Outlined.Restaurant, Color(0xFFD84315)),
    Rubro("Tráilers", TEMAS[4].second, Icons.Outlined.Movie, Color(0xFF37474F)), Rubro("Para chicos", "dibujos animados infantiles en español", Icons.Outlined.ChildCare, Color(0xFFEF6C00)),
    Rubro("Documentales", "documental completo en español", Icons.Outlined.Public, Color(0xFF00695C)), Rubro("Humor", TEMAS[6].second, Icons.Outlined.TheaterComedy, Color(0xFF9E9D24)),
    Rubro("Tecnología", TEMAS[7].second, Icons.Outlined.Memory, Color(0xFF283593)), Rubro("Aprender", "tutorial paso a paso español", Icons.Outlined.School, Color(0xFF00838F)),
    Rubro("Autos y motos", "autos y motos en español", Icons.Outlined.DirectionsCar, Color(0xFF4E342E)), Rubro("Entrevistas", "podcast entrevista en español", Icons.Outlined.Mic, Color(0xFFAD1457))
)

private val ORILLA_TELE = 30.dp

private fun detalle(v: YtItem, conCanal: Boolean = true) = listOf(if (conCanal) v.channel else "", if (v.live) "" else YtClient.views(v.views), v.date).filter { it.isNotBlank() }.joinToString(" · ")

/* ---------------------------------------------------------------- tarjetas */

@Composable
fun Portada(v: YtItem, m: Modifier, forma: RoundedCornerShape) {
    val ctx = LocalContext.current
    val avance = remember(v.url, YtStore.cambios.intValue) { YtStore(ctx).progress(v.url) }
    Box(m.aspectRatio(16 / 9f).clip(forma)) {
        Foto(v.thumb, Modifier.fillMaxSize())
        val etiqueta = if (v.live) "EN VIVO" else YtClient.duration(v.duration)
        if (etiqueta.isNotEmpty()) T(
            etiqueta, 12.sp, Color.White, FontWeight.Bold,
            Modifier.align(Alignment.BottomEnd).padding(7.dp).clip(RoundedCornerShape(5.dp)).background(if (v.live) Marca.color else Color(0xCC000000)).padding(horizontal = 5.dp, vertical = 2.dp)
        )
        if (avance > 0f) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp).background(Color(0x80FFFFFF))) { Box(Modifier.fillMaxWidth(avance.coerceIn(.02f, 1f)).fillMaxHeight().background(Marca.color)) }
    }
}

@Composable
fun Avatar(url: String, nombre: String, tam: Dp) {
    if (url.isNotBlank()) Foto(url, Modifier.size(tam), CircleShape)
    else Box(Modifier.size(tam).clip(CircleShape).background(Color.hsv(((nombre.hashCode() % 360) + 360) % 360f, .65f, .65f)), Alignment.Center) { T(nombre.take(1).uppercase(), (tam.value * .42f).sp, Color.White, FontWeight.Black) }
}

/** La tarjeta grande del celular: portada de lado a lado, canal y título. */
@Composable
private fun TarjetaGrande(nav: Nav, v: YtItem, conAvatar: Boolean = true) = Column(Modifier.fillMaxWidth().tocable(RoundedCornerShape(0.dp)) { nav.ver(v) }) {
    Portada(v, Modifier.fillMaxWidth(), RoundedCornerShape(0.dp))
    Row(Modifier.padding(start = 14.dp, top = 11.dp, bottom = 18.dp)) {
        if (conAvatar) Box(Modifier.clip(CircleShape).tocable(CircleShape) { if (v.channelUrl.isNotBlank()) nav.ir(Pagina.Canal(v.channelUrl, v.channel)) }) { Avatar(v.avatar, v.channel, 38.dp) }
        Column(Modifier.weight(1f).padding(start = if (conAvatar) 12.dp else 0.dp)) {
            T(v.title, 16.sp, peso = FontWeight.SemiBold, lineas = 2, alto = 21.sp)
            T(detalle(v, conAvatar), 13.sp, Col.gris, lineas = 2, alto = 18.sp, m = Modifier.padding(top = 2.dp))
        }
        BotonIcono(Icons.Filled.MoreVert, "Opciones", 20.dp) { nav.menu = v }
    }
}

/** La tarjeta de la tele. */
@Composable
fun TarjetaTele(nav: Nav, v: YtItem, m: Modifier = Modifier, primero: Boolean = false, clave: String = v.url, abrir: (YtItem) -> Unit = nav::ver) = Column(m) {
    val forma = RoundedCornerShape(14.dp)
    val ctx = androidx.compose.ui.platform.LocalContext.current
    Box(Modifier.recuerda(clave, primero).onFocusChanged { if (it.isFocused && v.isVideo && !v.live) YtClient.precargar(ctx, v.url) }.tocable(forma, 1.03f) { abrir(v) }.padding(5.dp)) { Portada(v, Modifier.fillMaxWidth(), RoundedCornerShape(10.dp)) }
    val alTocar by rememberUpdatedState { abrir(v) }
    Column(Modifier.fillMaxWidth().toque { alTocar() }) {
        T(v.title, 16.sp, peso = FontWeight.SemiBold, lineas = 2, alto = 20.sp, m = Modifier.padding(start = 7.dp, top = 6.dp, end = 7.dp))
        T(detalle(v), 13.sp, Col.gris, lineas = 1, m = Modifier.padding(start = 7.dp, top = 3.dp))
    }
}

/** Renglón: portada chica a la izquierda (resultados, relacionados, listas). */
@Composable
fun RenglonVideo(nav: Nav, v: YtItem) = Row(Modifier.fillMaxWidth().tocable(RoundedCornerShape(0.dp)) { nav.ver(v) }.padding(start = 14.dp, top = 6.dp, bottom = 6.dp)) {
    Portada(v, Modifier.width(158.dp), RoundedCornerShape(9.dp))
    Column(Modifier.weight(1f).padding(start = 12.dp)) {
        T(v.title, 15.sp, peso = FontWeight.SemiBold, lineas = 2, alto = 19.sp)
        T(v.channel, 13.sp, Col.gris, lineas = 1, m = Modifier.padding(top = 4.dp))
        T(detalle(v, false), 13.sp, Col.gris, lineas = 1)
    }
    BotonIcono(Icons.Filled.MoreVert, "Opciones", 19.dp) { nav.menu = v }
}

@Composable
private fun FilaCanal(nav: Nav, v: YtItem, m: Modifier = Modifier) = Row(m.fillMaxWidth().tocable(RoundedCornerShape(12.dp)) { nav.ver(v) }.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
    Avatar(v.thumb, v.title, 60.dp)
    Column(Modifier.weight(1f).padding(horizontal = 14.dp)) { T(v.title, 17.sp, peso = FontWeight.SemiBold, lineas = 1); T(listOf("Canal", YtClient.subscribers(v.subscribers)).filter { it.isNotEmpty() }.joinToString(" · "), 13.sp, Col.gris) }
}

@Composable
fun Encabezado(titulo: String, volver: (() -> Unit)?, acciones: @Composable RowScope.() -> Unit = {}) {
    val tele = LocalTele.current
    Row(Modifier.fillMaxWidth().then(if (tele) Modifier.padding(start = ORILLA_TELE, end = ORILLA_TELE, top = 24.dp, bottom = 10.dp) else Modifier.statusBarsPadding().heightIn(min = 56.dp).padding(horizontal = 4.dp)), verticalAlignment = Alignment.CenterVertically) {
        if (!tele && volver != null) BotonIcono(Icons.AutoMirrored.Filled.ArrowBack, "Volver", 24.dp) { volver() }
        T(titulo, if (tele) 28.sp else 20.sp, peso = FontWeight.Black, lineas = 1, m = Modifier.weight(1f).padding(start = if (tele || volver != null) 4.dp else 12.dp))
        acciones()
    }
}

/* ---------------------------------------------------------------- listas que siguen */

private fun LazyGridScope.ancho(clave: String, dentro: @Composable () -> Unit) = item(clave, { GridItemSpan(maxLineSpan) }) { dentro() }

/** Los videos de una fuente, con su "cargando", su error y la parte que sigue. */
private fun LazyGridScope.videos(nav: Nav, f: Fuente, tele: Boolean, lista: Boolean, items: List<YtItem> = f.items, vacio: String = "No hay videos para mostrar.", avatar: Boolean = true) {
    itemsIndexed(items, key = { _, v -> v.url }, span = { _, v -> GridItemSpan(if (!v.isVideo) maxLineSpan else 1) }) { i, v ->
        if (i >= items.size - 8) LaunchedEffect(items.size) { f.mas() }
        if (!v.isVideo) FilaCanal(nav, v, Modifier.recuerda(v.url, i == 0))
        else if (tele) TarjetaTele(nav, v, primero = i == 0)
        else if (lista) RenglonVideo(nav, v) else TarjetaGrande(nav, v, avatar)
    }
    if (f.error != null) ancho("error") { Falla(f.error!!) { f.reintentar() } }
    else if (f.cargando || !f.termino) ancho("cargando") { LaunchedEffect(f.items.size) { f.mas() }; Cargando() }
    else if (items.isEmpty()) ancho("vacio") { Vacio("Nada por acá", vacio) }
}

@Composable
private fun Cuadros(tele: Boolean, lista: Boolean = false, dentro: LazyGridScope.() -> Unit) = LazyVerticalGrid(
    if (tele) GridCells.Fixed(3) else GridCells.Adaptive(if (lista) 340.dp else 330.dp), Modifier.fillMaxSize().focusGroup(),
    contentPadding = if (tele) PaddingValues(ORILLA_TELE - 5.dp, 4.dp, ORILLA_TELE, 40.dp) else PaddingValues(bottom = 16.dp),
    horizontalArrangement = Arrangement.spacedBy(if (tele) 12.dp else 0.dp), verticalArrangement = Arrangement.spacedBy(if (tele) 18.dp else 0.dp), content = dentro
)

@Composable
fun Grilla(nav: Nav, f: Fuente, titulo: String) {
    LaunchedEffect(f) { f.empezar() }
    val tele = LocalTele.current
    Column(Modifier.fillMaxSize()) { Encabezado(titulo, { nav.pila.removeAt(nav.pila.lastIndex) }); Cuadros(tele) { videos(nav, f, tele, false) } }
}

/* ---------------------------------------------------------------- inicio */

@Composable
fun Inicio(nav: Nav) {
    val tele = LocalTele.current
    val todos = nav.tema == "Todos"
    val f = if (todos) nav.inicio() else nav.tema(nav.tema, TEMAS.first { it.first == nav.tema }.second)
    LaunchedEffect(f) { f.empezar() }
    val nombres = listOf("Todos") + TEMAS.map { it.first }
    if (tele) {
        Column(Modifier.fillMaxSize().padding(top = 22.dp)) {
            FilaPastillas(nombres, nav.tema, ORILLA_TELE, Modifier.padding(bottom = 8.dp)) { nav.tema = it }
            AvisoDias(Modifier.padding(horizontal = ORILLA_TELE, vertical = 6.dp)) { nav.ir(Pagina.Pro()) }
            if (todos) InicioTele(nav, f) else Cuadros(true) { videos(nav, f, true, false) }
        }
        return
    }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().height(56.dp).padding(start = 14.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Logo(33.dp); Spacer(Modifier.width(9.dp)); Nombre(21.sp); Spacer(Modifier.weight(1f))
            BotonIcono(Icons.Outlined.Notifications, "Novedades de tus canales") { nav.elegir("suscripciones") }
            BotonIcono(Icons.Outlined.Search, "Buscar") { nav.ir(Pagina.Buscar()) }
        }
        FilaPastillas(nombres, nav.tema, 14.dp, Modifier.padding(bottom = 10.dp)) { nav.tema = it }
        Cuadros(false) {
            ancho("aviso") { AvisoDias(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 12.dp)) { nav.ir(Pagina.Pro()) } }
            videos(nav, f, false, false)
        }
    }
}

@Composable
private fun InicioTele(nav: Nav, f: Fuente) {
    val sin = remember(YtStore.cambios.intValue) { nav.guardado.history().take(15) }
    val tarjeta = Modifier.width(272.dp)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        item("vos") {
            T("Para vos", 22.sp, peso = FontWeight.Black, m = Modifier.padding(start = ORILLA_TELE, top = 8.dp, bottom = 6.dp))
            if (f.items.isEmpty()) { if (f.error != null) Falla(f.error!!) { f.reintentar() } else Cargando() }
            else LazyRow(Modifier.focusGroup(), contentPadding = PaddingValues(horizontal = ORILLA_TELE - 5.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                itemsIndexed(f.items.take(12), key = { _, v -> v.url }) { i, v -> TarjetaTele(nav, v, tarjeta, i == 0) }
            }
        }
        if (sin.isNotEmpty()) item("seguir") {
            T("Seguir viendo", 22.sp, peso = FontWeight.Black, m = Modifier.padding(start = ORILLA_TELE, bottom = 6.dp))
            LazyRow(Modifier.focusGroup(), contentPadding = PaddingValues(horizontal = ORILLA_TELE - 5.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(sin, key = { it.url }) { v -> TarjetaTele(nav, v, tarjeta, clave = "s" + v.url) }
            }
        }
        val mas = f.items.drop(12).chunked(3)
        if (mas.isNotEmpty()) item("mas") { T("Más videos", 22.sp, peso = FontWeight.Black, m = Modifier.padding(start = ORILLA_TELE)) }
        itemsIndexed(mas, key = { _, l -> l.first().url }) { i, l ->
            if (i >= mas.size - 2) LaunchedEffect(f.items.size) { f.mas() }
            Row(Modifier.padding(start = ORILLA_TELE - 5.dp, end = ORILLA_TELE), Arrangement.spacedBy(12.dp)) { l.forEach { TarjetaTele(nav, it, Modifier.weight(1f)) }; repeat(3 - l.size) { Spacer(Modifier.weight(1f)) } }
        }
        if (f.items.isNotEmpty() && !f.termino) item("cargando") { LaunchedEffect(f.items.size) { f.mas() }; if (f.error != null) Falla(f.error!!) { f.reintentar() } else Cargando() }
    }
}

/* ---------------------------------------------------------------- explorar, suscripciones y tú */

@Composable
fun Explorar(nav: Nav) {
    val tele = LocalTele.current
    Column(Modifier.fillMaxSize()) {
        Encabezado("Explorar", null) { if (!tele) BotonIcono(Icons.Outlined.Search, "Buscar") { nav.ir(Pagina.Buscar()) } }
        LazyVerticalGrid(if (tele) GridCells.Fixed(4) else GridCells.Adaptive(160.dp), Modifier.fillMaxSize(), contentPadding = PaddingValues(if (tele) ORILLA_TELE else 14.dp, 8.dp, if (tele) ORILLA_TELE else 14.dp, 24.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            itemsIndexed(RUBROS) { i, r ->
                Row(
                    Modifier.recuerda(r.nombre, i == 0).height(if (tele) 92.dp else 76.dp).tocable(RoundedCornerShape(13.dp), 1.04f) { nav.ir(Pagina.Tema(r.nombre, r.busqueda)) }
                        .background(Brush.linearGradient(listOf(r.color, r.color.copy(red = r.color.red * .6f, green = r.color.green * .6f, blue = r.color.blue * .6f)))).padding(horizontal = 15.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(r.icono, null, Modifier.size(28.dp), tint = Color.White)
                    T(r.nombre, 16.sp, Color.White, FontWeight.Bold, Modifier.padding(start = 12.dp), 2)
                }
            }
        }
    }
}

@Composable
fun Suscripciones(nav: Nav) {
    val tele = LocalTele.current
    val canales = remember(YtStore.cambios.intValue) { nav.guardado.channels() }
    val f = remember(canales) { nav.novedades() }
    LaunchedEffect(f) { if (canales.isNotEmpty()) f.empezar() }
    Column(Modifier.fillMaxSize()) {
        Encabezado("Suscripciones", null) { if (!tele) BotonIcono(Icons.Outlined.Search, "Buscar") { nav.ir(Pagina.Buscar()) } }
        if (canales.isEmpty()) { Vacio("Todavía no seguís canales", "Tocá Suscribirme en un video o en un canal y acá vas a ver lo nuevo de cada uno. No hace falta cuenta de Google."); return@Column }
        Cuadros(tele) {
            ancho("canales") {
                LazyRow(Modifier.focusGroup(), contentPadding = PaddingValues(if (tele) 0.dp else 10.dp, 4.dp, 10.dp, 14.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(canales, key = { it.url }) { k ->
                        Column(Modifier.width(80.dp).recuerda("k" + k.url).tocable(RoundedCornerShape(12.dp)) { nav.ver(k) }.padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Avatar(k.thumb, k.title, 58.dp); T(k.title, 12.sp, Col.gris, lineas = 1, centro = true, m = Modifier.padding(top = 5.dp))
                        }
                    }
                }
            }
            videos(nav, f, tele, false)
        }
    }
}

@Composable
fun Tu(nav: Nav) {
    val tele = LocalTele.current
    val orilla = if (tele) ORILLA_TELE else 6.dp
    val v = YtStore.cambios.intValue
    val vistos = remember(v) { nav.guardado.lista("vistos") }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item { Encabezado("Tú", null) { if (!tele) BotonIcono(Icons.Outlined.Settings, "Ajustes") { nav.ir(Pagina.Ajustes()) } } }
        if (vistos.isNotEmpty()) item {
            T("Historial", 18.sp, peso = FontWeight.Black, m = Modifier.padding(start = orilla + 8.dp, top = 6.dp, bottom = 6.dp))
            LazyRow(Modifier.focusGroup(), contentPadding = PaddingValues(horizontal = orilla + 3.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                itemsIndexed(vistos.take(20), key = { _, i -> i.url }) { i, x -> TarjetaTele(nav, x, Modifier.width(if (tele) 240.dp else 172.dp), i == 0) }
            }
        }
        item {
            Column(Modifier.padding(horizontal = orilla, vertical = 12.dp)) {
                fun cuantos(l: String) = nav.guardado.lista(l).size.let { if (it == 1) "1 video" else "$it videos" }
                Renglon("Historial", if (vistos.isEmpty()) "Todavía no viste nada" else "Todo lo que viste", Icons.Outlined.History, m = Modifier.recuerda("h", vistos.isEmpty())) { nav.ir(Pagina.Lista("vistos", "Historial")) }
                Renglon("Ver después", cuantos("despues"), Icons.Outlined.WatchLater, m = Modifier.recuerda("d")) { nav.ir(Pagina.Lista("despues", "Ver después")) }
                Renglon("Videos que me gustan", cuantos("gusta"), Icons.Outlined.ThumbUp, m = Modifier.recuerda("g")) { nav.ir(Pagina.Lista("gusta", "Videos que me gustan")) }
                Renglon("Descargas", Descargas.lista("video").size.let { if (it == 1) "1 video sin internet" else "$it videos sin internet" }, Icons.Outlined.DownloadDone, m = Modifier.recuerda("desc")) { nav.ir(Pagina.Lista("descargas", "Descargas")) }
                Renglon("Ajustes", "Calidad, modo claro y más", Icons.Outlined.Settings, m = Modifier.recuerda("a")) { nav.ir(Pagina.Ajustes()) }
                RenglonPro(Modifier.recuerda("p")) { nav.ir(Pagina.Pro()) }
            }
        }
    }
}

@Composable
private fun RenglonPro(m: Modifier, ver: () -> Unit) = Renglon("Pasarme a Play Pro", if (Licencia.abierta) "Sin límite en este equipo" else if (Licencia.dias == 1) "Te queda 1 día gratis" else "Te quedan ${Licencia.dias} días gratis", Icons.Outlined.WorkspacePremium, m = m, alTocar = ver)

@Composable
fun ListaPropia(nav: Nav, p: Pagina.Lista) {
    val tele = LocalTele.current
    val c = LocalContext.current
    val esDesc = p.cual == "descargas"
    val l = remember(YtStore.cambios.intValue, Descargas.listos.size) { if (esDesc) DescargasVideo.items() else nav.guardado.lista(p.cual) }
    Column(Modifier.fillMaxSize()) {
        Encabezado(p.titulo, { nav.pila.remove(p) }) {
            if (p.cual == "vistos" && l.isNotEmpty()) Pastilla("Borrar todo") { nav.guardado.borrarVistos() }
            if (esDesc && l.isNotEmpty()) Pastilla("Borrar todo") { Descargas.borrarTodo(c, "video") }
        }
        if (l.isEmpty()) Vacio(if (esDesc) "No hay descargas" else "La lista está vacía",
            if (esDesc) "Tocá los tres puntitos de un video y elegí Descargar. Acá quedan para ver sin internet."
            else "Los videos que ${when (p.cual) { "vistos" -> "mires"; "gusta" -> "te gusten"; else -> "guardes" }} van a aparecer acá.")
        else Cuadros(tele, true) { itemsIndexed(l, key = { _, v -> v.url }) { i, v -> if (tele) TarjetaTele(nav, v, primero = i == 0) else RenglonVideo(nav, v) } }
    }
}

/* ---------------------------------------------------------------- buscar */

@Composable
fun Buscar(nav: Nav) {
    val tele = LocalTele.current
    var texto by remember { mutableStateOf("") }
    val recientes = remember { nav.guardado.busquedas() }
    val buscar = { q: String -> val t = q.trim(); if (t.isNotEmpty()) { nav.guardado.buscado(t); nav.ir(Pagina.Resultados(t)) } }
    Column(Modifier.fillMaxSize().then(if (tele) Modifier.padding(horizontal = ORILLA_TELE, vertical = 24.dp) else Modifier.statusBarsPadding())) {
        Row(Modifier.fillMaxWidth().padding(end = 12.dp, bottom = 8.dp, top = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            if (!tele) BotonIcono(Icons.AutoMirrored.Filled.ArrowBack, "Volver", 24.dp) { nav.pila.removeAt(nav.pila.lastIndex) }
            CampoBuscar(texto, "Buscar en YouTube", Modifier.weight(1f), cambia = { texto = it }) { buscar(texto) }
        }
        LazyColumn(Modifier.weight(1f).imePadding()) {
            items(recientes) { q -> Renglon(q, icono = Icons.Outlined.History) { buscar(q) } }
            if (recientes.isEmpty()) items(listOf("música paraguaya", "fútbol en vivo", "recetas fáciles", "películas completas en español")) { q -> Renglon(q, icono = Icons.Outlined.Search) { buscar(q) } }
        }
    }
}

@Composable
fun Resultados(nav: Nav, q: String) {
    val tele = LocalTele.current
    val f = nav.resultados(q)
    LaunchedEffect(f) { f.empezar() }
    Column(Modifier.fillMaxSize()) {
        Encabezado(q, { nav.pila.removeAt(nav.pila.lastIndex) }) { if (!tele) BotonIcono(Icons.Outlined.Search, "Buscar otra cosa") { nav.pila.removeAt(nav.pila.lastIndex); if (nav.pila.lastOrNull() !is Pagina.Buscar) nav.ir(Pagina.Buscar()) } }
        Cuadros(tele) { videos(nav, f, tele, false, vacio = "No encontramos nada con \"$q\".") }
    }
}

/* ---------------------------------------------------------------- canal */

private val canales = HashMap<String, YtChannel>()

@Composable
fun Canal(nav: Nav, p: Pagina.Canal) {
    val tele = LocalTele.current
    val ctx = LocalContext.current
    val alcance = rememberCoroutineScope()
    var canal by remember(p.url) { mutableStateOf(canales[p.url]) }
    val f = remember(p.url) { Fuente(alcance, { YtClient.channel(ctx, p.url).let { canal = it; canales[p.url] = it; it.list } }, { YtClient.more(ctx, it) }) { it.isVideo } }
    LaunchedEffect(f) { f.empezar() }
    val k = canal
    val sigue = remember(YtStore.cambios.intValue, k) { nav.guardado.isFollowing(p.url) }
    Column(Modifier.fillMaxSize()) {
        Encabezado(if (tele) "Canal" else k?.name ?: p.nombre, { nav.pila.remove(p) })
        Cuadros(tele) {
            ancho("cabeza") {
                Column {
                    if (!k?.banner.isNullOrBlank() && !tele) Foto(k!!.banner, Modifier.fillMaxWidth().aspectRatio(6.2f))
                    Row(Modifier.padding(horizontal = if (tele) 5.dp else 14.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Avatar(k?.avatar.orEmpty(), k?.name ?: p.nombre, if (tele) 92.dp else 70.dp)
                        Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
                            T(k?.name ?: p.nombre, if (tele) 26.sp else 21.sp, peso = FontWeight.Black, lineas = 2)
                            T(YtClient.subscribers(k?.subscribers ?: -1), 14.sp, Col.gris)
                        }
                        Pastilla(if (sigue) "Suscripto" else "Suscribirme", activa = !sigue, m = Modifier.recuerda("sus", true)) { nav.guardado.toggleChannel(YtItem("channel", p.url, k?.name ?: p.nombre, k?.avatar.orEmpty())) }
                    }
                }
            }
            videos(nav, f, tele, false, f.items.map { it.copy(channel = k?.name ?: it.channel, avatar = k?.avatar.orEmpty()) }, "Este canal no tiene videos.")
        }
    }
}

/* ---------------------------------------------------------------- menú de un video y ajustes */

@Composable
fun MenuVideo(nav: Nav, v: YtItem) {
    val c = LocalContext.current
    val cerrar = { nav.menu = null }
    Hoja(v.title, cerrar) {
        val despues = nav.guardado.esta("despues", v.url)
        val gusta = nav.guardado.esta("gusta", v.url)
        Renglon(if (despues) "Quitar de Ver después" else "Guardar en Ver después", icono = if (despues) Icons.AutoMirrored.Outlined.PlaylistAddCheck else Icons.AutoMirrored.Outlined.PlaylistAdd) { c.avisar(if (nav.guardado.alternar("despues", v)) "Guardado en Ver después" else "Quitado"); cerrar() }
        Renglon(if (gusta) "Quitar Me gusta" else "Me gusta", icono = if (gusta) Icons.Filled.ThumbUp else Icons.Outlined.ThumbUp) { nav.guardado.alternar("gusta", v); cerrar() }
        if (v.channelUrl.isNotBlank()) Renglon("Ir al canal", v.channel, Icons.Outlined.AccountCircle) { cerrar(); nav.ir(Pagina.Canal(v.channelUrl, v.channel)) }
        when (Descargas.fase(v.id)) {
            Descargas.Fase.LISTO -> Renglon("Quitar descarga", "Ya lo tenés sin conexión", Icons.Outlined.DeleteOutline) { Descargas.borrar(c, v.id); cerrar() }
            Descargas.Fase.BAJANDO, Descargas.Fase.EN_COLA -> Renglon("Descargando…", "Esperá un momento", Icons.Outlined.Downloading) {}
            else -> if (!v.live) {
                Renglon("Descargar", "Ocupa poco · para ver sin internet", Icons.Outlined.DownloadForOffline) { DescargasVideo.bajar(c, v, DescargasVideo.NORMAL); c.avisar("Descargando…"); cerrar() }
                Renglon("Descargar en alta calidad", "Se ve mejor, ocupa más", Icons.Outlined.DownloadForOffline) { DescargasVideo.bajar(c, v, DescargasVideo.ALTA); c.avisar("Descargando…"); cerrar() }
            }
        }
        Renglon("Compartir", icono = Icons.Outlined.Share) { cerrar(); c.compartir(v.title, v.url) }
    }
}

@Composable
private fun Interruptor(t: String, sub: String, icono: ImageVector, v: Boolean, m: Modifier = Modifier, cambia: (Boolean) -> Unit) = Box(contentAlignment = Alignment.CenterEnd) {
    Renglon(t, sub, icono, m = m) { cambia(!v) }
    Switch(v, null, Modifier.padding(end = 14.dp), colors = SwitchDefaults.colors(checkedTrackColor = Marca.color, checkedThumbColor = Color.White))
}

@Composable
fun Ajustes(nav: Nav) {
    val tele = LocalTele.current
    val c = LocalContext.current
    var calidades by remember { mutableStateOf(false) }
    var sigue by remember { mutableStateOf(nav.guardado.autoplay) }
    LazyColumn(Modifier.fillMaxSize()) {
        item { Encabezado("Ajustes", { nav.pila.removeAt(nav.pila.lastIndex) }) }
        item {
            Column(Modifier.padding(horizontal = if (tele) ORILLA_TELE else 6.dp).widthIn(max = 760.dp)) {
                Interruptor("Modo oscuro", if (Col.oscuro) "Activado" else "Apagado: pantalla clara", if (Col.oscuro) Icons.Outlined.DarkMode else Icons.Outlined.LightMode, Col.oscuro, Modifier.recuerda("o", true)) { Col.cambiar(c, it) }
                Interruptor("Seguir con otro video", "Al terminar uno, empieza el siguiente", Icons.Outlined.SkipNext, sigue) { sigue = it; nav.guardado.autoplay = it }
                Renglon("Calidad de los videos", nombreCalidad(nav.repro.calidad), Icons.Outlined.HighQuality) { calidades = true }
                Renglon("Borrar el historial", "Lo visto y los videos a medio ver", Icons.Outlined.DeleteOutline) { nav.guardado.borrarVistos(); c.avisar("Historial borrado") }
                RenglonPro(Modifier) { nav.ir(Pagina.Pro()) }
                T("${BuildConfig.NOMBRE} ${BuildConfig.VERSION_NAME} · código ${Licencia.revendedor(c)?.codigo.orEmpty()}", 13.sp, Col.gris, m = Modifier.padding(14.dp))
                T("Motor propio de Scorpion TV. Usa YouTube.js y BgUtils.", 12.sp, Col.gris, m = Modifier.padding(horizontal = 14.dp))
            }
        }
    }
    if (calidades) Hoja("Calidad de los videos", { calidades = false }) {
        LazyColumn { items(listOf(0, 1080, 720, 480, 360, 240)) { q -> Renglon(nombreCalidad(q), marcado = q == nav.repro.calidad) { nav.repro.elegir(q); calidades = false } } }
    }
}

fun nombreCalidad(q: Int) = if (q == 0) "Automática" else "${q}p" + if (q <= 480) " (ahorra datos)" else ""
