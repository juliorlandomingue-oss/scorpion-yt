package com.scorpiontv.yt.musica

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.automirrored.outlined.PlaylistPlay
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.outlined.DownloadForOffline
import androidx.compose.material.icons.outlined.Downloading
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DeleteSweep
import com.scorpiontv.yt.motor.Descargas
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scorpiontv.yt.*

private val ANIMOS = listOf(
    "Para bailar" to "cumbia reggaeton para bailar", "Entrenar" to "música para entrenar gym", "Relajarse" to "música relajante", "Concentrarse" to "música para concentrarse lofi",
    "Fiesta" to "fiesta cachaca cumbia", "Romance" to "baladas románticas en español", "Viajar" to "música para viajar en ruta", "Dormir" to "música para dormir"
)

private val GENEROS = listOf(
    Triple("Música paraguaya", "polca paraguaya guarania", Color(0xFFC62828)), Triple("Cumbia", "cumbia éxitos", Color(0xFFEF6C00)), Triple("Cachaca", "cachaca éxitos", Color(0xFF6A1B9A)),
    Triple("Reggaetón", "reggaeton éxitos", Color(0xFFAD1457)), Triple("Rock en español", "rock en español clásicos", Color(0xFF37474F)), Triple("Románticas", "baladas románticas en español", Color(0xFFD81B60)),
    Triple("Pop latino", "pop latino éxitos", Color(0xFF1565C0)), Triple("Sertanejo", "sertanejo sucessos", Color(0xFF2E7D32)), Triple("Electrónica", "electronic dance hits", Color(0xFF283593)),
    Triple("Trap", "trap latino", Color(0xFF4E342E)), Triple("Salsa", "salsa éxitos", Color(0xFFE64A19)), Triple("Bachata", "bachata éxitos", Color(0xFF8E24AA)),
    Triple("Rock clásico", "classic rock hits", Color(0xFF455A64)), Triple("Folklore", "folklore argentino chamamé", Color(0xFF558B2F)), Triple("Cristiana", "música cristiana", Color(0xFF00838F)), Triple("Para chicos", "canciones infantiles", Color(0xFFF9A825))
)

private val orilla: Dp @Composable get() = if (LocalTele.current) 30.dp else 16.dp

fun cantidad(n: Int) = if (n == 1) "1 canción" else "$n canciones"

/* ---------------------------------------------------------------- piezas */

@Composable
private fun TituloFila(t: String, accion: String? = null, alTocar: () -> Unit = {}) = Row(Modifier.fillMaxWidth().padding(start = orilla, end = orilla, top = 20.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
    T(t, if (LocalTele.current) 23.sp else 21.sp, peso = FontWeight.Black, lineas = 2, alto = 26.sp, m = Modifier.weight(1f).padding(end = 10.dp))
    if (accion != null) Box(Modifier.border(1.dp, Col.gris.copy(.5f), CircleShape)) { Pastilla(accion, fondo = Color.Transparent, alTocar = alTocar) }
}

@Composable
fun FilaCancion(nav: Nav, s: Song, m: Modifier = Modifier, numero: Int? = null, lista: String? = null, primero: Boolean = false, alTocar: () -> Unit) {
    val suena = MusicHub.current?.id == s.id
    Row(m.fillMaxWidth().padding(start = orilla - 8.dp, end = if (LocalTele.current) 12.dp else 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).recuerda("s:" + s.id + (numero ?: ""), primero).tocable(RoundedCornerShape(10.dp), alTocar = alTocar).padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (numero != null) T("$numero", 15.sp, Col.gris, FontWeight.Bold, Modifier.width(30.dp))
            Box {
                Foto(s.thumb, Modifier.size(50.dp), RoundedCornerShape(5.dp))
                if (suena) Box(Modifier.size(50.dp).clip(RoundedCornerShape(5.dp)).background(Color(0x99000000)), Alignment.Center) { Icon(Icons.Filled.Equalizer, "Sonando", tint = Color.White) }
            }
            Column(Modifier.weight(1f).padding(start = 13.dp)) {
                T(s.title, 16.sp, if (suena) Marca.color else Col.texto, FontWeight.SemiBold, lineas = 1)
                T(listOf(s.artist, MusicApi.duration(s.duration)).filter { it.isNotBlank() }.joinToString(" · "), 13.sp, Col.gris, lineas = 1)
            }
        }
        val prog = Descargas.progreso[s.id]
        when {
            Descargas.estaListo(s.id) -> Icon(Icons.Filled.DownloadDone, "Descargada", Modifier.size(18.dp).padding(end = 2.dp), tint = Col.gris)
            prog != null -> CircularProgressIndicator(progress = { prog.coerceIn(0.03f, 1f) }, modifier = Modifier.size(18.dp), color = Marca.color, strokeWidth = 2.dp)
        }
        BotonIcono(Icons.Filled.MoreVert, "Opciones", 20.dp) { nav.menuLista = lista; nav.menu = s }
    }
}

@Composable
private fun Tarjeta(t: String, sub: String, foto: String, redonda: Boolean, clave: String, abrir: () -> Unit) {
    val lado = if (LocalTele.current) 156.dp else 142.dp
    Column(Modifier.width(lado + 10.dp).recuerda(clave).tocable(RoundedCornerShape(12.dp), 1.03f, alTocar = abrir).padding(5.dp), horizontalAlignment = if (redonda) Alignment.CenterHorizontally else Alignment.Start) {
        Foto(foto, Modifier.size(lado), if (redonda) CircleShape else RoundedCornerShape(8.dp))
        T(t, 15.sp, peso = FontWeight.SemiBold, lineas = 2, alto = 19.sp, centro = redonda, m = Modifier.padding(top = 8.dp))
        if (sub.isNotBlank()) T(sub, 13.sp, Col.gris, lineas = 1)
    }
}

@Composable
private fun FilaTarjetas(nav: Nav, titulo: String, l: List<MCard>) {
    if (l.isEmpty()) return
    TituloFila(titulo)
    LazyRow(Modifier.focusGroup(), contentPadding = PaddingValues(horizontal = orilla - 5.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        itemsIndexed(l, key = { i, t -> "$i${t.id}" }) { _, t -> Tarjeta(t.title, t.subtitle, t.thumb, t.type == "artist", "$titulo${t.id}") { nav.abrir(t) } }
    }
}

@Composable
private fun FilaCanciones(nav: Nav, titulo: String, l: List<Song>) {
    if (l.isEmpty()) return
    TituloFila(titulo, "Reproducir todo") { nav.tocar(l, 0, titulo) }
    LazyRow(Modifier.focusGroup(), contentPadding = PaddingValues(horizontal = orilla - 5.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        itemsIndexed(l, key = { i, s -> "$i${s.id}" }) { i, s -> Tarjeta(s.title, s.artist, s.thumb, false, "$titulo${s.id}") { nav.tocar(l, i, titulo) } }
    }
}

/** En la tele las canciones van en dos columnas. */
private fun LazyListScope.canciones(nav: Nav, l: List<Song>, de: String, tele: Boolean, numeros: Boolean = false, lista: String? = null, alLlegar: () -> Unit = {}) {
    val columnas = if (tele) 2 else 1
    itemsIndexed(l.chunked(columnas), key = { i, f -> "c$de$i${f.first().id}" }) { i, f ->
        if ((i + 4) * columnas >= l.size) LaunchedEffect(l.size) { alLlegar() }
        Row { f.forEachIndexed { k, s -> val n = i * columnas + k; FilaCancion(nav, s, Modifier.weight(1f), if (numeros) n + 1 else null, lista, n == 0) { nav.tocar(l, n, de) } }; repeat(columnas - f.size) { Spacer(Modifier.weight(1f)) } }
    }
}

@Composable
private fun Encabezado(nav: Nav, titulo: String, volver: Boolean = true, acciones: @Composable RowScope.() -> Unit = {}) {
    val tele = LocalTele.current
    Row(Modifier.fillMaxWidth().then(if (tele) Modifier.padding(start = 30.dp, end = 30.dp, top = 24.dp, bottom = 8.dp) else Modifier.statusBarsPadding().heightIn(min = 56.dp).padding(horizontal = 4.dp)), verticalAlignment = Alignment.CenterVertically) {
        if (!tele && volver) BotonIcono(Icons.AutoMirrored.Filled.ArrowBack, "Volver", 24.dp) { nav.volver() }
        T(titulo, if (tele) 28.sp else 21.sp, peso = FontWeight.Black, lineas = 1, m = Modifier.weight(1f).padding(start = if (!tele && volver) 4.dp else if (tele) 0.dp else 12.dp))
        acciones()
    }
}

/* ---------------------------------------------------------------- inicio */

@Composable
fun Inicio(nav: Nav) {
    val tele = LocalTele.current
    Column(Modifier.fillMaxSize().then(if (tele) Modifier.padding(top = 22.dp) else Modifier.statusBarsPadding())) {
        if (!tele) Row(Modifier.fillMaxWidth().height(56.dp).padding(start = 14.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Logo(34.dp); Spacer(Modifier.width(8.dp)); Nombre(21.sp); Spacer(Modifier.weight(1f))
            BotonIcono(Icons.Outlined.Search, "Buscar") { nav.ir(Pagina.Buscar()) }
            BotonIcono(Icons.Outlined.AccountCircle, "Ajustes") { nav.ir(Pagina.Ajustes()) }
        }
        FilaPastillas(ANIMOS.map { it.first }, nav.animo, orilla, Modifier.padding(bottom = 6.dp)) { nav.animo = if (nav.animo == it) null else it }
        AvisoDias(Modifier.padding(horizontal = orilla, vertical = 6.dp)) { nav.ir(Pagina.Pro()) }
        val animo = ANIMOS.firstOrNull { it.first == nav.animo }
        if (animo != null) ListaBusqueda(nav, nav.buscar(animo.second), animo.first) else ParaVos(nav)
    }
}

@Composable
private fun ParaVos(nav: Nav) {
    val tele = LocalTele.current
    LaunchedEffect(Unit) { nav.rapida.empezar(); nav.mezclas.empezar(); nav.estantes.empezar(); nav.ranking.empezar() }
    val rapida = nav.rapida.dato
    val recientes = remember(MusicStore.version.intValue) { nav.guardado.history().take(20) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        if (rapida != null) {
            item("tr") { TituloFila("Selección rápida", "Reproducir todo") { nav.tocar(rapida, 0, "Selección rápida") } }
            canciones(nav, rapida.take(if (tele) 8 else 5), "Selección rápida", tele)
        } else item("cr") { if (nav.rapida.error != null) Falla(nav.rapida.error!!) { nav.rapida.empezar(); nav.mezclas.empezar(); nav.estantes.empezar(); nav.ranking.empezar() } else Cargando() }
        item("mz") { Column { FilaTarjetas(nav, "Mixes para vos", nav.mezclas.dato.orEmpty()) } }
        if (recientes.isNotEmpty()) item("re") { Column { FilaCanciones(nav, "Volver a escuchar", recientes) } }
        if (rapida != null) item("rk") { Column { FilaCanciones(nav, "Lo más escuchado en Paraguay", nav.ranking.dato.orEmpty()) } }
        nav.estantes.dato?.let { l -> itemsIndexed(l, key = { i, e -> "e$i${e.title}" }) { _, e -> Column { FilaCanciones(nav, e.title, e.songs); FilaTarjetas(nav, e.title, e.cards) } } }
    }
}

/* ---------------------------------------------------------------- explorar y buscar */

@Composable
fun Explorar(nav: Nav) {
    val tele = LocalTele.current
    LaunchedEffect(Unit) { nav.ranking.empezar() }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item { Encabezado(nav, "Explorar", false) { if (!tele) BotonIcono(Icons.Outlined.Search, "Buscar") { nav.ir(Pagina.Buscar()) } } }
        items(GENEROS.chunked(if (tele) 4 else 2)) { f ->
            Row(Modifier.padding(horizontal = orilla, vertical = 5.dp), Arrangement.spacedBy(10.dp)) {
                f.forEach { (n, q, color) ->
                    Row(Modifier.weight(1f).recuerda(n, n == GENEROS[0].first).height(if (tele) 70.dp else 62.dp).tocable(RoundedCornerShape(10.dp), 1.03f) { nav.ir(Pagina.Resultados(q, n)) }.background(Col.ficha), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.width(7.dp).fillMaxHeight().background(color))
                        T(n, 16.sp, peso = FontWeight.Bold, lineas = 2, m = Modifier.padding(horizontal = 13.dp))
                    }
                }
            }
        }
        item { TituloFila("Lo más escuchado en Paraguay", nav.ranking.dato?.let { "Reproducir todo" }) { nav.tocar(nav.ranking.dato!!, 0, "Lo más escuchado en Paraguay") } }
        val r = nav.ranking
        if (r.dato != null) canciones(nav, r.dato!!, "Lo más escuchado en Paraguay", tele, true) else item { if (r.error != null) Falla(r.error!!) { r.empezar() } else Cargando() }
    }
}

@Composable
fun Buscar(nav: Nav) {
    val tele = LocalTele.current
    var texto by remember { mutableStateOf("") }
    val recientes = remember { nav.guardado.searches() }
    val buscar = { q: String -> val t = q.trim(); if (t.isNotEmpty()) { nav.guardado.addSearch(t); nav.ir(Pagina.Resultados(t)) } }
    Column(Modifier.fillMaxSize().then(if (tele) Modifier.padding(horizontal = 30.dp, vertical = 24.dp) else Modifier.statusBarsPadding())) {
        Row(Modifier.fillMaxWidth().padding(end = 12.dp, bottom = 8.dp, top = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            if (!tele) BotonIcono(Icons.AutoMirrored.Filled.ArrowBack, "Volver", 24.dp) { nav.volver() }
            CampoBuscar(texto, "Canciones, artistas, álbumes", Modifier.weight(1f), cambia = { texto = it }) { buscar(texto) }
        }
        LazyColumn(Modifier.weight(1f).imePadding()) { items(recientes.ifEmpty { listOf("cumbia", "música paraguaya", "reggaetón", "rock en español") }) { q -> Renglon(q, icono = if (recientes.isEmpty()) Icons.Outlined.Search else Icons.Outlined.History) { buscar(q) } } }
    }
}

@Composable
fun Resultados(nav: Nav, p: Pagina.Resultados) = Column(Modifier.fillMaxSize()) { Encabezado(nav, p.titulo); ListaBusqueda(nav, nav.buscar(p.texto), p.titulo) }

@Composable
private fun ListaBusqueda(nav: Nav, b: Busqueda, titulo: String) {
    val tele = LocalTele.current
    LaunchedEffect(b) { if (b.dato == null) b.empezar() }
    val d = b.dato
    if (d == null) { if (b.error != null) Falla(b.error!!) { b.empezar() } else Cargando(); return }
    if (b.canciones.isEmpty() && d.artists.isEmpty() && d.albums.isEmpty() && d.playlists.isEmpty()) { Vacio("No encontramos nada", "Probá con otras palabras."); return }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        val antes = if (tele) 8 else 5
        if (b.canciones.isNotEmpty()) item("tc") { TituloFila("Canciones", "Reproducir todo") { nav.tocar(b.canciones, 0, titulo) } }
        canciones(nav, b.canciones.take(antes), titulo, tele)
        item("ar") { Column { FilaTarjetas(nav, "Artistas", d.artists) } }
        item("li") { Column { FilaTarjetas(nav, "Listas", d.playlists) } }
        item("al") { Column { FilaTarjetas(nav, "Álbumes", d.albums) } }
        val resto = b.canciones.drop(antes)
        if (resto.isNotEmpty()) item("tm") { TituloFila("Más canciones") }
        canciones(nav, resto, "$titulo ", tele) { b.mas() }
        if (b.sigue != null) item("mas") { LaunchedEffect(b.canciones.size) { b.mas() }; if (b.error != null) Falla(b.error!!) { b.mas() } else Cargando() }
    }
}

/* ---------------------------------------------------------------- álbum, lista y artista */

private val ROSA = Brush.linearGradient(listOf(Color(0xFFFF5FA2), Color(0xFF8E1BD0)))
private val AZUL = Brush.linearGradient(listOf(Color(0xFF4F8BFF), Color(0xFF1B2A6B)))
private val VERDE = Brush.linearGradient(listOf(Color(0xFF17C27B), Color(0xFF0C6B46)))

@Composable
private fun TapaPropia(id: String, foto: String, lado: Dp, forma: Dp) {
    if (foto.isNotBlank()) Foto(agrandar(foto), Modifier.size(lado), RoundedCornerShape(forma))
    else Box(Modifier.size(lado).clip(RoundedCornerShape(forma)).background(when (id) { "historial" -> AZUL; "descargas" -> VERDE; else -> ROSA }), Alignment.Center) {
        Icon(when (id) { "gusta" -> Icons.Filled.Favorite; "historial" -> Icons.Filled.History; "descargas" -> Icons.Filled.DownloadDone; else -> Icons.Filled.MusicNote }, null, Modifier.size(lado * .45f), tint = Color.White)
    }
}

/** Las tapas de YT Music vienen chicas: el tamaño va en el enlace. */
fun agrandar(u: String) = u.replace(Regex("=w\\d+-h\\d+"), "=w600-h600").replace(Regex("=s\\d+"), "=s600")

@Composable
fun Coleccion(nav: Nav, p: Pagina) {
    val tele = LocalTele.current
    val c = LocalContext.current
    val mia = (p as? Pagina.Mia)?.id
    val carga = when (p) { is Pagina.Album -> nav.album(p.t.id); is Pagina.Lista -> nav.lista(p.t.id); else -> null }
    LaunchedEffect(carga) { carga?.empezar() }
    val ficha = (p as? Pagina.Album)?.t ?: (p as? Pagina.Lista)?.t
    val v = MusicStore.version.intValue
    val d: MCollection? = if (mia == null) carga?.dato else remember(v, mia, Descargas.listos.size) {
        when (mia) {
            "gusta" -> MCollection("Me gusta", "Tus canciones favoritas", "", nav.guardado.liked())
            "historial" -> MCollection("Historial", "Lo último que escuchaste", "", nav.guardado.history())
            "descargas" -> MCollection("Descargas", "Lo que guardaste sin conexión", "", DescargasMusica.canciones())
            else -> nav.guardado.lists().firstOrNull { it.id == mia }?.let { MCollection(it.name, "Tu lista", it.songs.firstOrNull()?.thumb.orEmpty(), it.songs) }
        }
    }
    var nombrar by remember { mutableStateOf(false) }
    var borrar by remember { mutableStateOf(false) }
    val titulo = d?.title?.ifBlank { null } ?: ficha?.title.orEmpty()
    val canciones = d?.songs.orEmpty()
    val propia = mia != null && mia != "gusta" && mia != "historial"
    val botones = @Composable {
        Row(Modifier.padding(top = 14.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) {
            if (canciones.isNotEmpty()) {
                Pastilla("Reproducir", Icons.Filled.PlayArrow, true, Modifier.recuerda("play", true)) { nav.tocar(canciones, 0, titulo) }
                Pastilla("Mezclar", Icons.Filled.Shuffle) { MusicHub.play(c, canciones, 0, titulo, shuffled = true) }
            }
            if (propia) { BotonIcono(Icons.Outlined.Edit, "Cambiar nombre", 21.dp) { nombrar = true }; BotonIcono(Icons.Outlined.DeleteOutline, "Borrar lista", 22.dp) { borrar = true } }
            if (mia == "historial" && canciones.isNotEmpty()) BotonIcono(Icons.Outlined.DeleteOutline, "Borrar historial", 22.dp) { borrar = true }
            if (canciones.isNotEmpty()) {
                if (mia == "descargas") BotonIcono(Icons.Outlined.DeleteSweep, "Borrar todas las descargas", 22.dp) { Descargas.listos.filter { it.tipo == "musica" }.forEach { Descargas.borrar(c, it.id) } }
                else {
                    val faltan = canciones.any { !Descargas.estaListo(it.id) }
                    if (faltan) BotonIcono(Icons.Outlined.DownloadForOffline, "Descargar todo", 23.dp) { DescargasMusica.bajarVarias(c, canciones); c.avisar("Descargando ${canciones.size}…") }
                }
            }
        }
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item("cabeza") {
            val foto = d?.thumb?.ifBlank { null } ?: ficha?.thumb.orEmpty()
            val sub = listOf(d?.subtitle?.ifBlank { null } ?: ficha?.subtitle.orEmpty(), if (d != null) cantidad(canciones.size) else "").filter { it.isNotBlank() }.joinToString(" · ")
            if (tele) Row(Modifier.padding(30.dp, 26.dp, 30.dp, 14.dp), verticalAlignment = Alignment.CenterVertically) {
                TapaPropia(mia.orEmpty(), foto, 170.dp, 12.dp)
                Column(Modifier.padding(start = 26.dp)) { T(titulo, 30.sp, peso = FontWeight.Black, lineas = 2); T(sub, 16.sp, Col.gris, lineas = 2, m = Modifier.padding(top = 5.dp)); botones() }
            } else Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Encabezado(nav, "")
                TapaPropia(mia.orEmpty(), foto, 210.dp, 12.dp)
                T(titulo, 25.sp, peso = FontWeight.Black, lineas = 2, centro = true, m = Modifier.padding(16.dp, 16.dp, 16.dp, 0.dp))
                T(sub, 14.sp, Col.gris, lineas = 2, centro = true, m = Modifier.padding(horizontal = 20.dp, vertical = 5.dp))
                botones()
                Spacer(Modifier.height(16.dp))
            }
        }
        if (d == null) item("cargando") { if (carga?.error != null) Falla(carga.error!!) { carga.empezar() } else if (carga != null) Cargando() }
        else if (canciones.isEmpty()) item("vacio") { Vacio("No hay canciones", when { mia == "gusta" -> "Tocá Me gusta en una canción y queda guardada acá."; mia == "historial" -> "Lo que escuches va a aparecer acá."; mia == "descargas" -> "Tocá los tres puntitos de una canción y elegí Descargar. Acá quedan para escuchar sin internet."; propia -> "Agregá canciones desde los tres puntitos de cada una."; else -> "Esta lista está vacía." }) }
        else canciones(nav, canciones, titulo, tele, p is Pagina.Album, if (propia) mia else null)
    }
    if (nombrar && mia != null) PedirNombre("Cambiar nombre", titulo, { nombrar = false }) { nav.guardado.renameList(mia, it); nombrar = false }
    if (borrar && mia != null) Hoja(if (propia) "¿Borrar la lista $titulo?" else "¿Borrar el historial?", { borrar = false }) {
        val f = remember { FocusRequester() }
        PedirFoco(f, Unit)
        Renglon("Borrar", icono = Icons.Outlined.DeleteOutline) { borrar = false; if (propia) { nav.volver(); nav.guardado.deleteList(mia) } else nav.guardado.clearHistory() }
        Renglon("Cancelar", icono = Icons.Outlined.Close, m = Modifier.focusRequester(f)) { borrar = false }
    }
}

@Composable
fun Artista(nav: Nav, t: MCard) {
    val tele = LocalTele.current
    val carga = nav.artista(t.id)
    LaunchedEffect(carga) { carga.empezar() }
    val a = carga.dato
    val nombre = a?.name?.ifBlank { null } ?: t.title
    val sigue = remember(MusicStore.version.intValue) { nav.guardado.follows(t.id) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item("cabeza") {
            Column {
                if (!tele) Encabezado(nav, "")
                Row(Modifier.padding(start = orilla, end = orilla, top = if (tele) 26.dp else 0.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Foto(agrandar(a?.thumb?.ifBlank { null } ?: t.thumb), Modifier.size(if (tele) 160.dp else 108.dp), CircleShape)
                    Column(Modifier.padding(start = 20.dp)) {
                        T(nombre, if (tele) 32.sp else 25.sp, peso = FontWeight.Black, lineas = 2)
                        T(a?.subtitle.orEmpty(), 14.sp, Col.gris, lineas = 1, m = Modifier.padding(top = 3.dp, bottom = 11.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                            if (!a?.songs.isNullOrEmpty()) Pastilla("Reproducir", Icons.Filled.PlayArrow, true, Modifier.recuerda("play", true)) { nav.tocar(a!!.songs, 0, nombre) }
                            Pastilla(if (sigue) "Siguiendo" else "Seguir") { nav.guardado.toggleArtist(MCard("artist", t.id, nombre, "", a?.thumb?.ifBlank { null } ?: t.thumb)) }
                        }
                    }
                }
            }
        }
        if (a == null) item("cargando") { if (carga.error != null) Falla(carga.error!!) { carga.empezar() } else Cargando() }
        else {
            if (a.songs.isNotEmpty()) item("tc") { TituloFila("Canciones", a.allSongs?.let { "Ver todas" }) { nav.ir(Pagina.Lista(MCard("playlist", a.allSongs!!, "Canciones de $nombre", "", a.thumb))) } }
            canciones(nav, a.songs.take(if (tele) 8 else 5), nombre, tele)
            itemsIndexed(a.shelves, key = { i, e -> "e$i${e.title}" }) { _, e -> Column { FilaCanciones(nav, e.title, e.songs); FilaTarjetas(nav, e.title, e.cards) } }
        }
    }
}

/* ---------------------------------------------------------------- biblioteca */

@Composable
fun Biblioteca(nav: Nav) {
    val tele = LocalTele.current
    val v = MusicStore.version.intValue
    val gusta = remember(v) { nav.guardado.liked().size }
    val listas = remember(v) { nav.guardado.lists() }
    val artistas = remember(v) { nav.guardado.artists() }
    var nueva by remember { mutableStateOf(false) }
    @Composable
    fun fila(id: String, t: String, sub: String, foto: String, abrir: () -> Unit) = Row(Modifier.fillMaxWidth().padding(horizontal = orilla - 8.dp).recuerda(id, id == "gusta").tocable(RoundedCornerShape(12.dp), alTocar = abrir).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
        TapaPropia(id, foto, 58.dp, 8.dp)
        Column(Modifier.padding(start = 15.dp)) { T(t, 17.sp, peso = FontWeight.SemiBold, lineas = 1); T(sub, 14.sp, Col.gris, lineas = 1) }
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item { Encabezado(nav, "Biblioteca", false) { Pastilla("Nueva lista", Icons.Outlined.Add) { nueva = true }; if (!tele) BotonIcono(Icons.Outlined.Settings, "Ajustes") { nav.ir(Pagina.Ajustes()) } } }
        item { fila("gusta", "Me gusta", cantidad(gusta), "") { nav.ir(Pagina.Mia("gusta")) } }
        item { fila("historial", "Historial", "Lo último que escuchaste", "") { nav.ir(Pagina.Mia("historial")) } }
        item { fila("descargas", "Descargas", "Para escuchar sin internet", "") { nav.ir(Pagina.Mia("descargas")) } }
        items(listas, key = { it.id }) { l -> fila(l.id, l.name, "Lista · " + cantidad(l.songs.size), l.songs.firstOrNull()?.thumb.orEmpty()) { nav.ir(Pagina.Mia(l.id)) } }
        item { Column { FilaTarjetas(nav, "Artistas que seguís", artistas) } }
    }
    if (nueva) PedirNombre("Nueva lista", "", { nueva = false }) { nav.guardado.createList(it); nueva = false }
}

@Composable
fun PedirNombre(titulo: String, inicial: String, cerrar: () -> Unit, listo: (String) -> Unit) = Hoja(titulo, cerrar) {
    var t by remember { mutableStateOf(inicial) }
    val f = remember { FocusRequester() }
    LaunchedEffect(Unit) { kotlinx.coroutines.delay(200); runCatching { f.requestFocus() } }
    val guardar = { if (t.isNotBlank()) listo(t.trim()) }
    BasicTextField(t, { t = it.take(40) }, Modifier.fillMaxWidth().padding(12.dp).focusRequester(f).campoDeTele(), singleLine = true, cursorBrush = SolidColor(Marca.color), textStyle = TextStyle(Col.texto, 18.sp),
        keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { guardar() }),
        decorationBox = { campo -> Box(Modifier.fillMaxWidth().height(54.dp).clip(RoundedCornerShape(12.dp)).background(Col.ficha).padding(horizontal = 16.dp), Alignment.CenterStart) { if (t.isEmpty()) T("Nombre de la lista", 18.sp, Col.gris); campo() } })
    Boton("Guardar", Modifier.padding(12.dp).fillMaxWidth(), alTocar = guardar)
}

/* ---------------------------------------------------------------- menús y ajustes */

@Composable
fun MenuCancion(nav: Nav, s: Song) {
    val c = LocalContext.current
    val cerrar = { nav.menu = null }
    val gusta = nav.guardado.isLiked(s.id)
    val f = remember { FocusRequester() }
    PedirFoco(f, Unit)
    Hoja(s.title, cerrar) {
        LazyColumn {
            item { Renglon("Escuchar después de esta", icono = Icons.AutoMirrored.Outlined.PlaylistPlay, m = Modifier.focusRequester(f)) { MusicHub.playNext(c, s); c.avisar("Va después de la que suena"); cerrar() } }
            item { Renglon("Agregar a la cola", icono = Icons.AutoMirrored.Outlined.QueueMusic) { MusicHub.addToQueue(c, s); c.avisar("Agregada al final"); cerrar() } }
            item { Renglon("Radio de esta canción", "Música parecida, sin fin", Icons.Outlined.Radio) { MusicHub.radio(c, s); cerrar() } }
            item {
                when (Descargas.fase(s.id)) {
                    Descargas.Fase.LISTO -> Renglon("Quitar descarga", "Ya la tenés sin conexión", Icons.Outlined.DeleteOutline) { Descargas.borrar(c, s.id); cerrar() }
                    Descargas.Fase.BAJANDO, Descargas.Fase.EN_COLA -> Renglon("Descargando…", icono = Icons.Outlined.Downloading) {}
                    else -> Renglon("Descargar", "Para escuchar sin conexión", Icons.Outlined.DownloadForOffline) { DescargasMusica.bajar(c, s); c.avisar("Descargando…"); cerrar() }
                }
            }
            item { Renglon(if (gusta) "Quitar Me gusta" else "Me gusta", icono = if (gusta) Icons.Filled.ThumbUp else Icons.Outlined.ThumbUp) { MusicHub.toggleLike(c, s); cerrar() } }
            item { Renglon("Guardar en una lista", icono = Icons.AutoMirrored.Outlined.PlaylistAdd) { cerrar(); nav.agregar = s } }
            nav.menuLista?.let { l -> item { Renglon("Quitar de esta lista", icono = Icons.Outlined.DeleteOutline) { nav.guardado.removeFromList(l, s.id); cerrar() } } }
            if (s.artistId.isNotBlank()) item { Renglon("Ir al artista", s.artist, Icons.Outlined.Person) { cerrar(); nav.ir(Pagina.Artista(MCard("artist", s.artistId, s.artist, "", ""))) } }
            if (s.albumId.isNotBlank()) item { Renglon("Ir al álbum", s.album, Icons.Outlined.Album) { cerrar(); nav.ir(Pagina.Album(MCard("album", s.albumId, s.album, s.artist, s.thumb))) } }
            item { Renglon("Compartir", icono = Icons.Outlined.Share) { cerrar(); c.compartir("${s.title} · ${s.artist}", "https://music.youtube.com/watch?v=${s.id}") } }
        }
    }
}

@Composable
fun AgregarALista(nav: Nav, s: Song) {
    val c = LocalContext.current
    var nueva by remember { mutableStateOf(false) }
    val cerrar = { nav.agregar = null }
    if (nueva) { PedirNombre("Nueva lista", "", cerrar) { nav.guardado.createList(it, s); c.avisar("Guardada en $it"); cerrar() }; return }
    val f = remember { FocusRequester() }
    PedirFoco(f, Unit)
    Hoja("Guardar en una lista", cerrar) {
        LazyColumn {
            item { Renglon("Nueva lista", icono = Icons.Outlined.Add, m = Modifier.focusRequester(f)) { nueva = true } }
            items(nav.guardado.lists()) { l -> Renglon(l.name, cantidad(l.songs.size), Icons.AutoMirrored.Outlined.QueueMusic) { nav.guardado.addToList(l.id, s); c.avisar("Guardada en ${l.name}"); cerrar() } }
        }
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
    var alta by remember { mutableStateOf(nav.guardado.highQuality) }
    var dormir by remember { mutableStateOf(false) }
    LazyColumn(Modifier.fillMaxSize()) {
        item { Encabezado(nav, "Ajustes") }
        item {
            Column(Modifier.padding(horizontal = if (tele) 18.dp else 6.dp).widthIn(max = 760.dp)) {
                Interruptor("Modo oscuro", if (Col.oscuro) "Activado" else "Apagado: pantalla clara", if (Col.oscuro) Icons.Outlined.DarkMode else Icons.Outlined.LightMode, Col.oscuro, Modifier.recuerda("o", true)) { Col.cambiar(c, it) }
                Interruptor("Calidad alta", if (alta) "Suena mejor" else "Gasta menos datos", Icons.Outlined.HighQuality, alta) { alta = it; nav.guardado.highQuality = it }
                Interruptor("Seguir con música parecida", "Al terminar la lista no se corta", Icons.Outlined.AllInclusive, MusicHub.autoContinue) { MusicHub.setAutoContinue(c, it) }
                Renglon("Apagar sola", textoDormir(), Icons.Outlined.Bedtime) { dormir = true }
                Renglon("Pasarme a Play Pro", if (Licencia.abierta) "Sin límite en este equipo" else if (Licencia.dias == 1) "Te queda 1 día gratis" else "Te quedan ${Licencia.dias} días gratis", Icons.Outlined.WorkspacePremium) { nav.ir(Pagina.Pro()) }
                T("${BuildConfig.NOMBRE} ${BuildConfig.VERSION_NAME} · código ${Licencia.revendedor(c)?.codigo.orEmpty()}", 13.sp, Col.gris, m = Modifier.padding(14.dp))
                T("Motor propio de Scorpion TV. Usa YouTube.js, BgUtils y las letras de LRCLIB.", 12.sp, Col.gris, m = Modifier.padding(horizontal = 14.dp))
            }
        }
    }
    if (dormir) Dormir { dormir = false }
}

fun textoDormir() = when {
    MusicHub.sleepEndOfSong -> "Al terminar esta canción"
    MusicHub.sleepAt > 0 -> "En ${((MusicHub.sleepAt - System.currentTimeMillis()) / 60_000 + 1).coerceAtLeast(1)} min"
    else -> "No"
}

@Composable
fun Dormir(cerrar: () -> Unit) = Hoja("Apagar la música", cerrar) {
    val f = remember { FocusRequester() }
    PedirFoco(f, Unit)
    LazyColumn {
        item { Renglon("No apagar", marcado = MusicHub.sleepAt == 0L && !MusicHub.sleepEndOfSong, m = Modifier.focusRequester(f)) { MusicHub.cancelSleep(); cerrar() } }
        items(listOf(15, 30, 45, 60, 90)) { m -> Renglon("En $m minutos", marcado = false) { MusicHub.sleepIn(m); cerrar() } }
        item { Renglon("Al terminar esta canción", marcado = MusicHub.sleepEndOfSong) { MusicHub.sleepAtEndOfSong(); cerrar() } }
    }
}
