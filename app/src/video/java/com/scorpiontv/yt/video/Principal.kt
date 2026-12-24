package com.scorpiontv.yt.video

import android.content.Context
import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Subscriptions
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleStartEffect
import com.scorpiontv.yt.*
import com.scorpiontv.yt.motor.YtClient
import com.scorpiontv.yt.motor.YtHomeFeed
import com.scorpiontv.yt.motor.YtItem
import com.scorpiontv.yt.motor.YtList
import com.scorpiontv.yt.motor.YtStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** Una pantalla que se abre encima de las del menú. */
sealed class Pagina(val clave: String) {
    class Buscar : Pagina("buscar")
    class Resultados(val texto: String) : Pagina("r:$texto")
    class Tema(val nombre: String, val busqueda: String) : Pagina("t:$nombre")
    class Canal(val url: String, val nombre: String) : Pagina("c:$url")
    class Lista(val cual: String, val titulo: String) : Pagina("l:$cual")
    class Ajustes : Pagina("ajustes")
    class Pro : Pagina("pro")
}

/** Una lista de videos que se va trayendo de a partes. */
class Fuente(private val alcance: CoroutineScope, private val primera: suspend () -> YtList, private val otra: suspend (String) -> YtList, private val sirve: (YtItem) -> Boolean) {
    var items by mutableStateOf<List<YtItem>>(emptyList()); private set
    var cargando by mutableStateOf(false); private set
    var error by mutableStateOf<String?>(null); private set
    private var sigue: String? = null
    private var empezo = false
    val termino get() = empezo && sigue == null && !cargando

    fun empezar() { if (!empezo && !cargando) traer(true) }
    fun mas() { if (empezo && sigue != null && !cargando && error == null) traer(false) }
    fun reintentar() = traer(!empezo)
    fun recargar() { if (!cargando) { empezo = false; traer(true) } }

    private fun traer(desdeCero: Boolean) {
        cargando = true; error = null
        alcance.launch {
            try {
                val r = if (desdeCero) primera() else otra(sigue!!)
                items = ((if (desdeCero) emptyList() else items) + r.items.filter(sirve)).distinctBy { it.url }
                sigue = r.next; empezo = true
            } catch (e: CancellationException) { throw e } catch (e: Exception) { error = e.message ?: "No se pudo cargar." }
            cargando = false
        }
    }
}

/** Por dónde anda el usuario y lo que ya se cargó, para no volver a pedirlo. */
class Nav(private val c: Context, private val alcance: CoroutineScope, val repro: Repro) {
    val guardado = YtStore(c)
    var sitio by mutableStateOf("inicio")
    val pila = mutableStateListOf<Pagina>()
    var tema by mutableStateOf("Todos")
    /** El video está achicado abajo (celular). */
    var mini by mutableStateOf(false)
    var menu by mutableStateOf<YtItem?>(null)

    private val fuentes = HashMap<String, Fuente>()
    private val focos = HashMap<String, Foco>()
    fun foco(clave: String) = focos.getOrPut(clave) { Foco() }

    private var vueltas = 0
    private fun fuente(clave: String, sirve: (YtItem) -> Boolean = { it.isVideo }, primera: suspend () -> YtList) =
        fuentes.getOrPut(clave) { Fuente(alcance, primera, { if (YtHomeFeed.isToken(it)) YtHomeFeed.more(c, it) else YtClient.more(c, it) }, sirve) }

    fun inicio() = fuente("inicio") { YtHomeFeed.first(c, vueltas++) }
    fun tema(nombre: String, busqueda: String) = fuente("t:$nombre") { YtClient.search(c, busqueda) }
    fun resultados(q: String) = fuente("r:$q", { true }) { YtClient.search(c, q) }

    /** Lo último de los canales que sigue. */
    fun novedades(): Fuente = guardado.channels().let { canales ->
        fuente("n:" + canales.hashCode()) {
            coroutineScope {
                val listas = canales.take(20).map { k -> async { runCatching { YtClient.channel(c, k.url).list.items.filter { it.isVideo }.take(6).map { if (it.avatar.isBlank()) it.copy(avatar = k.thumb, channel = it.channel.ifBlank { k.title }) else it } } } }.awaitAll()
                if (canales.isNotEmpty() && listas.all { it.isFailure }) throw listas.first().exceptionOrNull()!!
                val bien = listas.mapNotNull { it.getOrNull() }
                YtList((0 until 6).flatMap { i -> bien.mapNotNull { it.getOrNull(i) } }, null)
            }
        }
    }

    fun ir(p: Pagina) { if (p is Pagina.Pro) repro.pausar(); if (!tele && !mini && repro.item != null) mini = true; pila.add(p) }
    fun elegir(id: String) {
        when (id) {
            "buscar" -> { pila.clear(); pila.add(Pagina.Buscar()) }
            "ajustes" -> { pila.clear(); pila.add(Pagina.Ajustes()) }
            else -> { if (id == sitio && pila.isEmpty() && id == "inicio") { tema = "Todos"; inicio().recargar() }; pila.clear(); sitio = id }
        }
    }
    fun ver(v: YtItem) { if (v.isVideo) { mini = false; repro.abrir(v) } else ir(Pagina.Canal(v.url, v.title)) }
    val tele = esTele(c)
}

val LocalNav = staticCompositionLocalOf<Nav> { error("sin nav") }

private val SITIOS = listOf(
    Sitio("buscar", "Buscar", Icons.Outlined.Search, Icons.Filled.Search, true),
    Sitio("inicio", "Inicio", Icons.Outlined.Home, Icons.Filled.Home),
    Sitio("explorar", "Explorar", Icons.Outlined.Explore, Icons.Filled.Explore),
    Sitio("suscripciones", "Suscripciones", Icons.Outlined.Subscriptions, Icons.Filled.Subscriptions),
    Sitio("tu", "Tú", Icons.Outlined.AccountCircle, Icons.Filled.AccountCircle),
    Sitio("ajustes", "Ajustes", Icons.Outlined.Settings, Icons.Filled.Settings, true)
)

@Composable
fun Principal() {
    val c = LocalContext.current.applicationContext
    val alcance = rememberCoroutineScope()
    val nav = remember { Nav(c, alcance, Repro(c, alcance)) }
    LaunchedEffect(Unit) {
        com.scorpiontv.yt.motor.Descargas.iniciar(c)
        // Sin internet: abre directo las descargas (si hay).
        if (!com.scorpiontv.yt.motor.Red.hay(c) && com.scorpiontv.yt.motor.Descargas.lista("video").isNotEmpty()) { nav.sitio = "tu"; nav.ir(Pagina.Lista("descargas", "Descargas")) }
    }
    DisposableEffect(Unit) { onDispose { nav.repro.soltar() } }
    // Al irse de la app se pausa (en la ventanita sigue, porque todavía se ve).
    LifecycleStartEffect(Unit) { onStopOrDispose { nav.repro.pausar() } }
    CompositionLocalProvider(LocalNav provides nav) { Marco(nav) }
}

@Composable
private fun Marco(nav: Nav) {
    val tele = LocalTele.current
    val guarda = rememberSaveableStateHolder()
    val conVideo = nav.repro.item != null
    val grande = conVideo && (!nav.mini || Ventana.flotando)

    BackHandler(nav.pila.isNotEmpty() || nav.sitio != "inicio" || nav.tema != "Todos") {
        if (nav.pila.isNotEmpty()) nav.pila.removeAt(nav.pila.lastIndex) else if (nav.sitio != "inicio") nav.sitio = "inicio" else nav.tema = "Todos"
    }

    val pagina = nav.pila.lastOrNull()
    if (pagina is Pagina.Pro) { PasarseAPro { nav.pila.remove(pagina) }; return }
    if (grande) { Ver(nav); return }

    val clave = pagina?.clave ?: (nav.sitio + if (nav.sitio == "inicio") nav.tema else "")
    val marcado = when (pagina) { is Pagina.Buscar, is Pagina.Resultados -> "buscar"; is Pagina.Ajustes -> "ajustes"; else -> nav.sitio }
    val centro = @Composable { m: Modifier ->
        Box(m) {
            guarda.SaveableStateProvider(clave) {
                ConFoco(nav.foco(clave)) {
                    when (pagina) {
                        null -> when (nav.sitio) { "explorar" -> Explorar(nav); "suscripciones" -> Suscripciones(nav); "tu" -> Tu(nav); else -> Inicio(nav) }
                        is Pagina.Buscar -> Buscar(nav)
                        is Pagina.Resultados -> Resultados(nav, pagina.texto)
                        is Pagina.Tema -> Grilla(nav, nav.tema(pagina.nombre, pagina.busqueda), pagina.nombre)
                        is Pagina.Canal -> Canal(nav, pagina)
                        is Pagina.Lista -> ListaPropia(nav, pagina)
                        is Pagina.Ajustes -> Ajustes(nav)
                        is Pagina.Pro -> {}
                    }
                }
            }
        }
    }
    if (tele) Row(Modifier.fillMaxSize().background(Col.fondo)) { MenuTele(SITIOS, marcado) { nav.elegir(it) }; centro(Modifier.weight(1f).fillMaxHeight()) }
    else Column(Modifier.fillMaxSize().background(Col.fondo)) {
        centro(Modifier.weight(1f).fillMaxWidth())
        if (conVideo) Mini(nav)
        MenuAbajo(SITIOS, if (pagina == null) nav.sitio else "") { nav.elegir(it) }
    }
    nav.menu?.let { MenuVideo(nav, it) }
}

@Composable
fun acostado() = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
