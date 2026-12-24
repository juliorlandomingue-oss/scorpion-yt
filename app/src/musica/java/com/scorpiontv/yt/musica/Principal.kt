package com.scorpiontv.yt.musica

import android.Manifest
import android.content.Context
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.scorpiontv.yt.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

sealed class Pagina(val clave: String) {
    class Buscar : Pagina("buscar")
    class Resultados(val texto: String, val titulo: String = texto) : Pagina("r:$texto")
    class Album(val t: MCard) : Pagina("a:${t.id}")
    class Lista(val t: MCard) : Pagina("l:${t.id}")
    class Artista(val t: MCard) : Pagina("ar:${t.id}")
    /** "gusta", "historial" o el número de una lista propia. */
    class Mia(val id: String) : Pagina("m:$id")
    class Ajustes : Pagina("ajustes")
    class Pro : Pagina("pro")
}

/** Algo que se trae una vez y queda en memoria, con su error para reintentar. */
class Carga<T>(private val alcance: CoroutineScope, private val traer: suspend () -> T) {
    var dato by mutableStateOf<T?>(null); private set
    var error by mutableStateOf<String?>(null); private set
    private var cargando = false
    fun empezar() {
        if (dato != null || cargando) return
        cargando = true; error = null
        alcance.launch {
            try { dato = traer() } catch (e: CancellationException) { throw e } catch (e: Exception) { error = e.message ?: "No se pudo cargar." }
            cargando = false
        }
    }
}

/** Una búsqueda: lo primero que aparece y las canciones que siguen. */
class Busqueda(private val c: Context, private val alcance: CoroutineScope, val texto: String) {
    var dato by mutableStateOf<MSearch?>(null); private set
    var canciones by mutableStateOf<List<Song>>(emptyList()); private set
    var error by mutableStateOf<String?>(null); private set
    var sigue by mutableStateOf<String?>(null); private set
    private var cargando = false
    fun empezar() = pedir { if (dato == null) MusicApi.search(c, texto).let { dato = it; canciones = it.songs.distinctBy { s -> s.id }; sigue = it.next } }
    fun mas() = pedir { sigue?.let { t -> MusicApi.more(c, t).let { canciones = (canciones + it.songs).distinctBy { s -> s.id }; sigue = it.next } } }
    private fun pedir(que: suspend () -> Unit) {
        if (cargando) return
        cargando = true; error = null
        alcance.launch { try { que() } catch (e: CancellationException) { throw e } catch (e: Exception) { error = e.message ?: "No se pudo cargar." }; cargando = false }
    }
}

class Nav(private val c: Context, private val alcance: CoroutineScope) {
    val tele = esTele(c)
    val guardado = MusicStore(c)
    var sitio by mutableStateOf("inicio")
    var animo by mutableStateOf<String?>(null)
    val pila = mutableStateListOf<Pagina>()
    /** El reproductor ocupa toda la pantalla. */
    var sonando by mutableStateOf(false)
    var menu by mutableStateOf<Song?>(null)
    /** Lista propia desde la que se abrió el menú, para poder quitar la canción. */
    var menuLista: String? = null
    var agregar by mutableStateOf<Song?>(null)

    private val cargas = HashMap<String, Any>()
    private val focos = HashMap<String, Foco>()
    fun foco(clave: String) = focos.getOrPut(clave) { Foco() }

    @Suppress("UNCHECKED_CAST")
    private fun <T> carga(clave: String, traer: suspend () -> T) = cargas.getOrPut(clave) { Carga(alcance, traer) } as Carga<T>

    /** Parecidas a lo último que escuchó; si es nuevo, lo más escuchado del país. */
    val rapida = carga("rapida") {
        val ultimas = guardado.history()
        (if (ultimas.isEmpty()) emptyList() else MusicApi.radio(c, ultimas.take(5).random().id).drop(1)).ifEmpty { MusicApi.songs(c, MAS_ESCUCHADO).songs }.let(::sueltas).take(20)
    }
    val mezclas = carga("mezclas") {
        val artista = guardado.artists().firstOrNull()?.title ?: guardado.history().firstOrNull()?.artist?.split(",", "&")?.first()?.trim()
        MusicApi.search(c, "mix " + (artista ?: "cumbia cachaca")).playlists
    }
    val estantes = carga("estantes") { MusicApi.home(c) }
    val ranking = carga("ranking") { MusicApi.songs(c, MAS_ESCUCHADO).songs.let(::sueltas) }
    fun album(id: String) = carga("a:$id") { MusicApi.album(c, id) }
    fun lista(id: String) = carga("l:$id") { MusicApi.playlist(c, id) }
    fun artista(id: String) = carga("ar:$id") { MusicApi.artist(c, id) }
    fun buscar(q: String) = cargas.getOrPut("b:$q") { Busqueda(c, alcance, q) } as Busqueda

    fun ir(p: Pagina) { sonando = false; pila.add(p) }
    fun volver() { if (pila.isNotEmpty()) pila.removeAt(pila.lastIndex) }
    fun abrir(t: MCard) = ir(when (t.type) { "artist" -> Pagina.Artista(t); "album" -> Pagina.Album(t); else -> Pagina.Lista(t) })
    fun elegir(id: String) {
        sonando = id == "sonando"
        when (id) {
            "sonando" -> {}
            "buscar" -> { pila.clear(); pila.add(Pagina.Buscar()) }
            "ajustes" -> { pila.clear(); pila.add(Pagina.Ajustes()) }
            else -> { if (id == "inicio" && sitio == id && pila.isEmpty()) animo = null; pila.clear(); sitio = id }
        }
    }
    fun tocar(l: List<Song>, i: Int, de: String) = MusicHub.play(c, l, i, de)

    /** Canciones de verdad: sin los enganchados de media hora (salvo que no haya otra cosa). */
    private fun sueltas(l: List<Song>) = l.distinctBy { it.id }.let { t -> t.filter { it.duration in 1..600 }.ifEmpty { t } }

    companion object { const val MAS_ESCUCHADO = "lo mas escuchado Paraguay 2026" }
}

private val SITIOS = listOf(
    Sitio("buscar", "Buscar", Icons.Outlined.Search, Icons.Filled.Search, true),
    Sitio("inicio", "Inicio", Icons.Outlined.Home, Icons.Filled.Home),
    Sitio("explorar", "Explorar", Icons.Outlined.Explore, Icons.Filled.Explore),
    Sitio("biblioteca", "Biblioteca", Icons.Outlined.LibraryMusic, Icons.Filled.LibraryMusic),
    Sitio("sonando", "Sonando", Icons.Outlined.Album, Icons.Filled.Album, true),
    Sitio("ajustes", "Ajustes", Icons.Outlined.Settings, Icons.Filled.Settings, true)
)

@Composable
fun Principal() {
    val c = LocalContext.current
    val app = c.applicationContext
    val alcance = rememberCoroutineScope()
    val nav = remember { Nav(app, alcance) }
    LaunchedEffect(Unit) {
        MusicHub.connect(app)
        com.scorpiontv.yt.motor.Descargas.iniciar(app)
        // Sin internet: abre directo las descargas (si hay).
        if (!com.scorpiontv.yt.motor.Red.hay(app) && com.scorpiontv.yt.motor.Descargas.lista("musica").isNotEmpty()) { nav.sitio = "biblioteca"; nav.pila.clear(); nav.pila.add(Pagina.Mia("descargas")) }
    }
    LaunchedEffect(Ventana.pedido) { if (Ventana.pedido?.getBooleanExtra(MusicService.EXTRA_OPEN_MUSIC, false) == true) { nav.sonando = true; Ventana.pedido = null } }
    // Para ver los controles en la notificación y con la pantalla bloqueada.
    val permiso = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(MusicHub.hasMusic) {
        if (MusicHub.hasMusic && !nav.tele && Build.VERSION.SDK_INT >= 33 && c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) permiso.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    Marco(nav)
}

/** El degradado de arriba, como en YT Music. */
val Cielo: Brush
    @Composable get() = Brush.verticalGradient(0f to if (Col.oscuro) Color(0xFF4A1440) else Color(0xFFFFD3E4), .42f to Color.Transparent)

@Composable
private fun Marco(nav: Nav) {
    val tele = LocalTele.current
    val guarda = rememberSaveableStateHolder()
    val hay = MusicHub.hasMusic
    BackHandler(nav.pila.isNotEmpty() || nav.sitio != "inicio" || nav.animo != null) { if (nav.pila.isNotEmpty()) nav.volver() else if (nav.sitio != "inicio") nav.sitio = "inicio" else nav.animo = null }
    val pagina = nav.pila.lastOrNull()
    if (pagina is Pagina.Pro) { PasarseAPro { nav.volver() }; return }
    val sonando = nav.sonando && hay
    val clave = pagina?.clave ?: (nav.sitio + if (nav.sitio == "inicio") nav.animo.orEmpty() else "")
    val centro = @Composable { m: Modifier ->
        Box(m) {
            guarda.SaveableStateProvider(clave) {
                ConFoco(nav.foco(clave)) {
                    when (pagina) {
                        null -> when (nav.sitio) { "explorar" -> Explorar(nav); "biblioteca" -> Biblioteca(nav); else -> Inicio(nav) }
                        is Pagina.Buscar -> Buscar(nav)
                        is Pagina.Resultados -> Resultados(nav, pagina)
                        is Pagina.Album, is Pagina.Lista, is Pagina.Mia -> Coleccion(nav, pagina)
                        is Pagina.Artista -> Artista(nav, pagina.t)
                        is Pagina.Ajustes -> Ajustes(nav)
                        is Pagina.Pro -> {}
                    }
                }
            }
        }
    }
    if (tele) Row(Modifier.fillMaxSize().background(Col.fondo).background(if (sonando) fondoSonando() else Cielo)) {
        val marcado = when { sonando -> "sonando"; pagina is Pagina.Buscar || pagina is Pagina.Resultados -> "buscar"; pagina is Pagina.Ajustes -> "ajustes"; else -> nav.sitio }
        MenuTele(SITIOS.filter { it.id != "sonando" || hay }, marcado) { nav.elegir(it) }
        if (sonando) SonandoTele(nav, Modifier.weight(1f)) else Column(Modifier.weight(1f)) { centro(Modifier.weight(1f).fillMaxWidth()); if (hay) Barrita(nav) }
    } else Box(Modifier.fillMaxSize()) {
        if (!sonando) Column(Modifier.fillMaxSize().background(Col.fondo).background(Cielo)) {
            centro(Modifier.weight(1f).fillMaxWidth())
            if (hay) Barrita(nav)
            MenuAbajo(SITIOS, if (pagina == null) nav.sitio else "") { nav.elegir(it) }
        }
        AnimatedVisibility(sonando, enter = slideInVertically { it }, exit = slideOutVertically { it }) { Sonando(nav) }
    }
    nav.menu?.let { MenuCancion(nav, it) }
    nav.agregar?.let { AgregarALista(nav, it) }
}
