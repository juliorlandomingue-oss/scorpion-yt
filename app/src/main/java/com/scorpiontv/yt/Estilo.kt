package com.scorpiontv.yt

import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import androidx.compose.animation.core.animateFloat

/** Los colores de la app, en oscuro y en claro. */
object Col {
    var oscuro by mutableStateOf(true); private set
    fun cargar(c: Context) { oscuro = c.getSharedPreferences("pantalla", 0).getBoolean("oscuro", true) }
    fun cambiar(c: Context, v: Boolean) { oscuro = v; c.getSharedPreferences("pantalla", 0).edit().putBoolean("oscuro", v).apply() }

    private fun d(o: Long, c: Long) = Color(if (oscuro) o else c)
    val fondo get() = d(Marca.fondo, 0xFFFFFFFF)
    val texto get() = d(0xFFF1F1F1, 0xFF0F0F0F)
    val gris get() = d(0xFFAAAAAA, 0xFF606060)
    val ficha get() = d(Marca.ficha, 0xFFF0F0F0)
    val borde get() = d(0xFF2B2B2B, 0xFFE2E2E2)
    val panel get() = d(Marca.panel, 0xFFFFFFFF)
    val error get() = d(0xFFFF8A80, 0xFFC62828)
}

val LocalTele = staticCompositionLocalOf { false }
val Titulos = FontFamily(Font(R.font.archivo_black, FontWeight.Black))

@Composable
fun Tema(tele: Boolean, dentro: @Composable () -> Unit) {
    val c = if (Col.oscuro) darkColorScheme(primary = Marca.color, background = Col.fondo, surface = Col.fondo, onSurface = Col.texto, onBackground = Col.texto, onPrimary = Color.White)
    else lightColorScheme(primary = Marca.color, background = Col.fondo, surface = Col.fondo, onSurface = Col.texto, onBackground = Col.texto, onPrimary = Color.White)
    val actividad = androidx.compose.ui.platform.LocalContext.current as? android.app.Activity
    LaunchedEffect(Col.oscuro) {
        val w = actividad?.window ?: return@LaunchedEffect
        androidx.core.view.WindowCompat.getInsetsController(w, w.decorView).run { isAppearanceLightStatusBars = !Col.oscuro; isAppearanceLightNavigationBars = !Col.oscuro }
        @Suppress("DEPRECATION") if (android.os.Build.VERSION.SDK_INT >= 26) w.navigationBarColor = if (Col.oscuro) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
    }
    MaterialTheme(c) { CompositionLocalProvider(LocalTele provides tele, LocalContentColor provides Col.texto) { Box(Modifier.fillMaxSize().background(Col.fondo)) { dentro() } } }
}

/** Se toca con el dedo y se elige con el control: en la tele, lo elegido lleva un aro y crece apenas. */
@Composable
fun Modifier.tocable(forma: Shape = RoundedCornerShape(10.dp), crece: Float = 1f, aro: Boolean = true, alTocar: () -> Unit): Modifier {
    val i = remember { MutableInteractionSource() }
    val con by i.collectIsFocusedAsState()
    val marcado = con && LocalTele.current
    return this.then(if (crece != 1f && marcado) Modifier.graphicsLayer { scaleX = crece; scaleY = crece } else Modifier)
        .then(if (marcado && aro) Modifier.border(3.dp, Col.texto, forma) else Modifier)
        .clip(forma).clickable(i, ripple(), onClick = alTocar)
}

/** Tocar con el dedo sin quedarse con el foco del control remoto. */
fun Modifier.toque(alTocar: () -> Unit) = pointerInput(Unit) { detectTapGestures { alTocar() } }

/** ¿Es la pantalla de tele usada con el dedo (un celular o tablet en modo TV)? Entonces van botones para tocar. */
@Composable
fun conDedo(): Boolean {
    val c = androidx.compose.ui.platform.LocalContext.current
    return LocalTele.current && remember {
        val modo = c.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_TYPE_MASK
        modo != android.content.res.Configuration.UI_MODE_TYPE_TELEVISION && !c.packageManager.hasSystemFeature("android.software.leanback") &&
            c.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_TOUCHSCREEN)
    }
}

/** Pide el foco apenas se pueda (lo que se dibuja tarda un instante en existir). */
@Composable
fun PedirFoco(f: FocusRequester, vararg claves: Any?) {
    if (!LocalTele.current) return
    LaunchedEffect(*claves) { repeat(12) { delay(90); if (runCatching { f.requestFocus() }.isSuccess) return@LaunchedEffect } }
}

@Composable
fun T(t: String, tam: TextUnit = 14.sp, color: Color = Col.texto, peso: FontWeight = FontWeight.Normal, m: Modifier = Modifier, lineas: Int = Int.MAX_VALUE, centro: Boolean = false, alto: TextUnit = TextUnit.Unspecified) =
    Text(t, m, color, tam, fontWeight = peso, fontFamily = if (peso == FontWeight.Black) Titulos else null, maxLines = lineas, overflow = TextOverflow.Ellipsis, textAlign = if (centro) TextAlign.Center else null, lineHeight = alto, letterSpacing = 0.sp)

@Composable
fun Logo(alto: Dp) = Image(painterResource(R.drawable.logo), null, Modifier.height(alto))

@Composable
fun Nombre(tam: TextUnit) = Row(verticalAlignment = Alignment.CenterVertically) {
    T(Marca.nombre + " ", tam, peso = FontWeight.Black, lineas = 1)
    T("S", tam, Marca.color, FontWeight.Black)
}

@Composable
fun Foto(url: String, m: Modifier, forma: Shape = RoundedCornerShape(0.dp), recorte: ContentScale = ContentScale.Crop) =
    AsyncImage(url.ifBlank { null }, null, m.clip(forma).background(Col.ficha), contentScale = recorte)

@Composable
fun BotonIcono(i: ImageVector, que: String, tam: Dp = 25.dp, color: Color = Col.texto, m: Modifier = Modifier, alTocar: () -> Unit) =
    Box(m.size(tam + 20.dp).tocable(CircleShape, alTocar = alTocar), Alignment.Center) { Icon(i, que, Modifier.size(tam), tint = color) }

/** Pastilla: "Me gusta", "Guardar", los temas de arriba... */
@Composable
fun Pastilla(t: String, icono: ImageVector? = null, activa: Boolean = false, m: Modifier = Modifier, fondo: Color = Col.ficha, alTocar: () -> Unit) {
    val tele = LocalTele.current
    val i = remember { MutableInteractionSource() }
    val con by i.collectIsFocusedAsState()
    val clara = activa || (con && tele)
    Row(
        m.then(if (con && tele && activa) Modifier.border(3.dp, Marca.color, CircleShape) else Modifier).height(if (tele) 42.dp else 36.dp)
            .clip(CircleShape).background(if (clara) Col.texto else fondo).clickable(i, ripple(), onClick = alTocar).padding(horizontal = if (tele) 18.dp else 14.dp),
        Arrangement.Center, Alignment.CenterVertically
    ) {
        if (icono != null) { Icon(icono, null, Modifier.size(19.dp), tint = if (clara) Col.fondo else Col.texto); Spacer(Modifier.width(7.dp)) }
        T(t, if (tele) 16.sp else 14.sp, if (clara) Col.fondo else Col.texto, FontWeight.SemiBold, lineas = 1)
    }
}

@Composable
fun Boton(t: String, m: Modifier = Modifier, principal: Boolean = true, alTocar: () -> Unit) {
    val i = remember { MutableInteractionSource() }
    val con by i.collectIsFocusedAsState()
    val aro = con && LocalTele.current
    Box(
        m.height(54.dp).then(if (aro) Modifier.border(3.dp, Col.texto, CircleShape).padding(6.dp) else Modifier).clip(CircleShape)
            .then(if (principal) Modifier.background(Marca.relleno) else Modifier.border(2.dp, Col.gris.copy(.5f), CircleShape))
            .clickable(i, ripple(), onClick = alTocar).padding(horizontal = 24.dp), Alignment.Center
    ) { T(t, 17.sp, if (principal) Color.White else Col.texto, FontWeight.Black, lineas = 1) }
}

@Composable
fun Cargando(m: Modifier = Modifier) = Box(m.fillMaxWidth().padding(40.dp), Alignment.Center) { CircularProgressIndicator(color = Marca.color, strokeWidth = 4.dp) }

@Composable
fun Falla(mensaje: String, m: Modifier = Modifier, otra: () -> Unit) = Column(m.fillMaxWidth().padding(32.dp), Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally) {
    T(mensaje, 15.sp, Col.gris, centro = true)
    Pastilla("Probar de nuevo", alTocar = otra)
}

@Composable
fun Vacio(titulo: String, texto: String) = Column(Modifier.fillMaxWidth().padding(horizontal = 40.dp, vertical = 70.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
    T(titulo, 20.sp, peso = FontWeight.Black, centro = true)
    T(texto, 15.sp, Col.gris, centro = true, alto = 21.sp)
}

/** Renglón de un menú o de los ajustes. */
@Composable
fun Renglon(t: String, sub: String = "", icono: ImageVector? = null, marcado: Boolean? = null, m: Modifier = Modifier, alTocar: () -> Unit) =
    Row(m.fillMaxWidth().heightIn(min = 54.dp).tocable(RoundedCornerShape(12.dp), alTocar = alTocar).padding(horizontal = 14.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icono != null) { Icon(icono, null, Modifier.size(25.dp), tint = Col.texto); Spacer(Modifier.width(18.dp)) }
        Column(Modifier.weight(1f)) {
            T(t, 16.sp, peso = if (marcado == true) FontWeight.Bold else FontWeight.Normal, lineas = 2)
            if (sub.isNotEmpty()) T(sub, 13.sp, Col.gris, lineas = 3)
        }
        if (marcado != null) RadioButton(marcado, null, colors = RadioButtonDefaults.colors(Marca.color, Col.gris))
    }

/** Ventana de opciones: de abajo en el celular, a la derecha en la tele. */
@Composable
fun Hoja(titulo: String, cerrar: () -> Unit, dentro: @Composable ColumnScope.() -> Unit) {
    val tele = LocalTele.current
    val alCerrar by rememberUpdatedState(cerrar)
    androidx.compose.ui.window.Dialog(cerrar, androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().toque { alCerrar() }, if (tele) Alignment.CenterEnd else Alignment.BottomCenter) {
            Column(
                (if (tele) Modifier.width(400.dp).fillMaxHeight() else Modifier.widthIn(max = 560.dp).fillMaxWidth().heightIn(max = 560.dp).clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)))
                    .background(Col.panel).toque {}.navigationBarsPadding().padding(horizontal = 12.dp, vertical = 18.dp)
            ) {
                T(titulo, 19.sp, peso = FontWeight.Black, lineas = 2, m = Modifier.padding(start = 12.dp, bottom = 10.dp))
                dentro()
            }
        }
    }
}

fun Context.avisar(t: String) = android.widget.Toast.makeText(this, t, android.widget.Toast.LENGTH_SHORT).show()

fun Context.compartir(titulo: String, enlace: String) {
    val i = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, "$titulo\n$enlace")
    runCatching { startActivity(android.content.Intent.createChooser(i, "Compartir").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

/**
 * La primera vez que abre, mientras de fondo se arma la credencial de YouTube: logo con una animación de carga.
 * Cuando está lista (o tarda demasiado), muestra la app y recién ahí carga las miniaturas.
 */
@Composable
fun Preparando(dentro: @Composable () -> Unit) {
    var paso by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(Unit) { kotlinx.coroutines.delay(40_000); paso = true }
    if (!com.scorpiontv.yt.motor.Credencial.preparando || paso) { dentro(); return }
    val giro = androidx.compose.animation.core.rememberInfiniteTransition(label = "carga")
    val latido by giro.animateFloat(0.9f, 1.08f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(700), androidx.compose.animation.core.RepeatMode.Reverse), label = "latido")
    Box(Modifier.fillMaxSize().background(Col.fondo), Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(22.dp)) {
            Box(Modifier.graphicsLayer { scaleX = latido; scaleY = latido }) { Logo(92.dp) }
            CircularProgressIndicator(color = Marca.color, strokeWidth = 4.dp, modifier = Modifier.size(38.dp))
            T("Preparando ${BuildConfig.NOMBRE}…", 16.sp, Col.gris)
        }
    }
}
