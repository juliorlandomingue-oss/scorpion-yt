package com.scorpiontv.yt

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.ripple
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/** Un botón del menú: el de abajo en el celular o el de la izquierda en la tele. */
class Sitio(val id: String, val nombre: String, val vacio: ImageVector, val lleno: ImageVector, val soloTele: Boolean = false)

@Composable
fun MenuAbajo(sitios: List<Sitio>, actual: String, fondo: Color = Col.fondo, elegir: (String) -> Unit) = Column(Modifier.fillMaxWidth().background(fondo)) {
    Box(Modifier.fillMaxWidth().height(1.dp).background(Col.borde))
    Row(Modifier.fillMaxWidth().navigationBarsPadding().height(58.dp)) {
        sitios.filter { !it.soloTele }.forEach { s ->
            val va = s.id == actual
            Column(Modifier.weight(1f).fillMaxHeight().clickable(remember { MutableInteractionSource() }, ripple(false)) { elegir(s.id) }, Arrangement.Center, Alignment.CenterHorizontally) {
                Icon(if (va) s.lleno else s.vacio, null, Modifier.size(25.dp), tint = Col.texto)
                T(s.nombre, 11.sp, peso = if (va) FontWeight.Bold else FontWeight.Normal, lineas = 1, m = Modifier.padding(top = 2.dp))
            }
        }
    }
}

@Composable
fun MenuTele(sitios: List<Sitio>, actual: String, elegir: (String) -> Unit) =
    Column(Modifier.width(92.dp).fillMaxHeight().background(Color.Black.copy(if (Col.oscuro) .25f else .04f)).focusGroup().verticalScroll(rememberScrollState()).padding(vertical = 20.dp), Arrangement.spacedBy(7.dp), Alignment.CenterHorizontally) {
        Logo(50.dp)
        Spacer(Modifier.height(8.dp))
        sitios.forEach { s ->
            val i = remember { MutableInteractionSource() }
            val con by i.collectIsFocusedAsState()
            Column(Modifier.width(84.dp).clickable(i, null) { elegir(s.id) }, horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(46.dp).clip(CircleShape).background(if (con) Col.texto else if (s.id == actual) Col.ficha else Color.Transparent), Alignment.Center) {
                    Icon(if (s.id == actual) s.lleno else s.vacio, s.nombre, Modifier.size(25.dp), tint = if (con) Col.fondo else if (s.id == actual) Col.texto else Col.gris)
                }
                if (con) T(s.nombre, 11.sp, lineas = 1)
            }
        }
    }

/** Dónde estaba el control en cada pantalla, para volver al mismo lugar. */
class Foco {
    var ultimo: String? = null
    var pedir = true
    var vuelta by mutableIntStateOf(0)
}

val LocalFoco = compositionLocalOf { Foco() }

/** Recuerda el foco de este elemento; `primero` = el que se elige al entrar por primera vez. */
@Composable
fun Modifier.recuerda(clave: String, primero: Boolean = false): Modifier {
    if (!LocalTele.current) return this
    val foco = LocalFoco.current
    val f = remember { FocusRequester() }
    LaunchedEffect(foco, foco.vuelta) {
        if (!foco.pedir || !(foco.ultimo == clave || (foco.ultimo == null && primero))) return@LaunchedEffect
        repeat(8) { delay(60); if (foco.pedir && runCatching { f.requestFocus() }.isSuccess) { foco.pedir = false; return@LaunchedEffect } }
    }
    return this.focusRequester(f).onFocusChanged { if (it.hasFocus) { foco.ultimo = clave; foco.pedir = false } }
}

/** Una pantalla con su foco. Si lo que estaba elegido ya no existe, va al primero. */
@Composable
fun ConFoco(foco: Foco, dentro: @Composable () -> Unit) {
    remember(foco) { foco.pedir = true; 0 }
    LaunchedEffect(foco) { delay(2500); if (foco.pedir) { foco.ultimo = null; foco.vuelta++ } }
    CompositionLocalProvider(LocalFoco provides foco, content = dentro)
}

@Composable
fun FilaPastillas(nombres: List<String>, activa: String?, orilla: androidx.compose.ui.unit.Dp, m: Modifier = Modifier, elegir: (String) -> Unit) =
    LazyRow(m.fillMaxWidth().focusGroup(), contentPadding = PaddingValues(horizontal = orilla), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        items(nombres) { n -> Pastilla(n, activa = n == activa) { elegir(n) } }
    }

/** En la tele, ▲ y ▼ salen del campo y OK abre el teclado. */
@Composable
fun Modifier.campoDeTele(): Modifier {
    if (!LocalTele.current) return this
    val foco = LocalFocusManager.current
    val teclado = LocalSoftwareKeyboardController.current
    return onPreviewKeyEvent { e ->
        if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
        when (e.key) {
            Key.DirectionDown -> { foco.moveFocus(FocusDirection.Down); true }
            Key.DirectionUp -> { foco.moveFocus(FocusDirection.Up); true }
            Key.DirectionCenter -> { teclado?.show(); true }
            else -> false
        }
    }
}

@Composable
fun CampoBuscar(texto: String, pista: String, m: Modifier = Modifier, pedirFoco: Boolean = true, cambia: (String) -> Unit, buscar: () -> Unit) {
    val teclado = LocalSoftwareKeyboardController.current
    val manager = LocalFocusManager.current
    val f = remember { FocusRequester() }
    var con by remember { mutableStateOf(false) }
    if (pedirFoco) LaunchedEffect(Unit) { delay(150); runCatching { f.requestFocus() }; teclado?.show() }
    BasicTextField(
        texto, cambia, m.focusRequester(f).onFocusChanged { con = it.isFocused }.campoDeTele(), singleLine = true, cursorBrush = SolidColor(Marca.color), textStyle = TextStyle(Col.texto, 17.sp),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { teclado?.hide(); if (texto.isNotBlank()) { manager.clearFocus(); buscar() } }),
        decorationBox = { campo ->
            Row(Modifier.fillMaxWidth().height(46.dp).clip(CircleShape).background(Col.ficha).then(if (con && LocalTele.current) Modifier.border(3.dp, Col.texto, CircleShape) else Modifier).padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Search, null, Modifier.size(22.dp), tint = Col.gris)
                Box(Modifier.weight(1f).padding(horizontal = 11.dp), Alignment.CenterStart) { if (texto.isEmpty()) T(pista, 17.sp, Col.gris, lineas = 1); campo() }
                if (texto.isNotEmpty() && !LocalTele.current) BotonIcono(Icons.Filled.Close, "Borrar", 19.dp) { cambia(""); runCatching { f.requestFocus() } }
            }
        }
    )
}
