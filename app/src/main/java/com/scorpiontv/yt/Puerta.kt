package com.scorpiontv.yt

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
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
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Deja pasar a la app mientras dure la prueba (o si está abierta con un código). */
@Composable
fun Puerta(dentro: @Composable () -> Unit) {
    val c = LocalContext.current
    val alcance = rememberCoroutineScope()
    LifecycleResumeEffect(Unit) { alcance.launch { Licencia.revisar(c) }; onPauseOrDispose { } }
    when (Licencia.estado) {
        Licencia.Estado.CARGANDO -> Box(Modifier.fillMaxSize(), Alignment.Center) { Logo(130.dp) }
        Licencia.Estado.SIN_CODIGO -> PonerCodigo("Ingresá tu código", "Te lo da tu revendedor.\nSe pide una sola vez.", "Entrar") { Licencia.entrar(c, it) }
        Licencia.Estado.SIN_RED -> Box(Modifier.fillMaxSize(), Alignment.Center) { Falla("No hay conexión. Revisá tu internet y probá de nuevo.") { alcance.launch { Licencia.revisar(c, true) } } }
        Licencia.Estado.ACTIVA -> {
            // Si los días se terminan con la app abierta, se cierra en ese momento.
            LaunchedEffect(Licencia.vence, Licencia.abierta) {
                while (!Licencia.abierta) { delay(Licencia.falta.coerceIn(1_000L, 60_000L)); if (Licencia.falta <= 0) { Licencia.revisar(c); break } }
            }
            dentro()
        }
        Licencia.Estado.VENCIDA -> { LaunchedEffect(Unit) { alVencer(c) }; PasarseAPro(null) }
    }
}

/** `revisar` falla con [Licencia.Error] si el código no sirve. */
@Composable
private fun PonerCodigo(titulo: String, texto: String, boton: String, volver: (() -> Unit)? = null, revisar: suspend (String) -> Unit) {
    val foco = LocalFocusManager.current
    val alcance = rememberCoroutineScope()
    var codigo by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var revisando by remember { mutableStateOf(false) }
    val campoF = remember { FocusRequester() }
    var enCampo by remember { mutableStateOf(false) }
    if (volver != null) BackHandler { volver() }
    PedirFoco(campoF, Unit)
    val entrar: () -> Unit = {
        foco.clearFocus()
        if (!revisando) {
            if (codigo.length < 4) error = "Escribí el código completo."
            else {
                revisando = true; error = ""
                alcance.launch { try { revisar(codigo) } catch (e: Licencia.Error) { error = e.message.orEmpty() }; revisando = false }
            }
        }
    }
    Portico {
        DosPartes({ Logo(if (LocalTele.current) 230.dp else 150.dp) }) { m ->
            Column(m, horizontalAlignment = Alignment.CenterHorizontally) {
                T(titulo, 29.sp, peso = FontWeight.Black, centro = true, alto = 33.sp)
                T(texto, 16.sp, Col.gris, centro = true, alto = 23.sp, m = Modifier.padding(top = 8.dp, bottom = 24.dp))
                BasicTextField(
                    codigo, { if (!revisando) { codigo = Licencia.limpiar(it); error = "" } }, Modifier.fillMaxWidth().focusRequester(campoF).onFocusChanged { enCampo = it.isFocused }.campoDeTele(), singleLine = true,
                    cursorBrush = SolidColor(Marca.color), textStyle = TextStyle(Col.texto, 25.sp, FontWeight.Black, letterSpacing = .16.em, textAlign = TextAlign.Center),
                    keyboardOptions = KeyboardOptions(KeyboardCapitalization.Characters, false, KeyboardType.Password, ImeAction.Go), keyboardActions = KeyboardActions(onGo = { entrar() }),
                    decorationBox = { campo ->
                        Box(Modifier.fillMaxWidth().height(62.dp).background(Col.ficha, RoundedCornerShape(15.dp)).border(if (enCampo) 3.dp else 2.dp, Marca.color, RoundedCornerShape(15.dp)), Alignment.Center) {
                            if (codigo.isEmpty()) T("CÓDIGO", 22.sp, Col.gris.copy(.6f), FontWeight.Black)
                            campo()
                        }
                    }
                )
                T(error.ifEmpty { if (revisando) "Revisando el código…" else "" }, 15.sp, if (error.isEmpty()) Col.gris else Col.error, centro = true, alto = 20.sp, m = Modifier.padding(vertical = 12.dp).heightIn(min = 22.dp))
                Boton(boton, Modifier.fillMaxWidth(), alTocar = entrar)
                if (volver != null) Boton("Volver", Modifier.padding(top = 12.dp).fillMaxWidth(), false, volver)
            }
        }
    }
}

/** El degradado con el color de la app. */
@Composable
private fun Portico(dentro: @Composable BoxScope.() -> Unit) =
    Box(Modifier.fillMaxSize().background(Col.fondo).background(Brush.verticalGradient(0f to Marca.color.copy(.30f), .55f to Color.Transparent)).systemBarsPadding().imePadding(), Alignment.Center, content = dentro)

/** En la tele van una al lado de la otra; en el celular, una abajo de la otra. */
@Composable
private fun DosPartes(una: @Composable () -> Unit, otra: @Composable (Modifier) -> Unit) {
    if (LocalTele.current) Row(Modifier.fillMaxSize().padding(horizontal = 60.dp), Arrangement.spacedBy(70.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) { una(); otra(Modifier.width(430.dp)) }
    else Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp, vertical = 30.dp), Arrangement.spacedBy(24.dp), Alignment.CenterHorizontally) { una(); otra(Modifier.widthIn(max = 420.dp).fillMaxWidth()) }
}

/** Se terminaron los días (`volver` = null) o la abrieron desde la app para ver qué trae Pro. */
@Composable
fun PasarseAPro(volver: (() -> Unit)?) {
    val c = LocalContext.current
    val tele = LocalTele.current
    var conCodigo by remember { mutableStateOf(false) }
    if (conCodigo) {
        PonerCodigo("Usar un código", "Escribí tu código especial y ${BuildConfig.NOMBRE} queda abierta en este equipo.", "Abrir", { conCodigo = false }) { Licencia.abrir(c, it); c.avisar("¡Listo! Ya no tiene límite"); volver?.invoke() }
        return
    }
    if (volver != null) BackHandler { volver() }
    val f = remember { FocusRequester() }
    PedirFoco(f, Unit)
    Portico {
        DosPartes({
            if (tele) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Qr(Licencia.enlacePro(c), Modifier.size(250.dp).clip(RoundedCornerShape(16.dp)))
                T("Apuntá la cámara del celular\ny escribile a tu revendedor", 16.sp, Col.gris, centro = true, alto = 22.sp, m = Modifier.padding(top = 14.dp))
            } else Logo(112.dp)
        }) { m ->
            Column(m, horizontalAlignment = Alignment.CenterHorizontally) {
                T(if (volver == null) "Terminaron tus 15 días gratis" else "Pasate a Play Pro", 27.sp, peso = FontWeight.Black, centro = true, alto = 31.sp)
                T(
                    if (volver == null) "Pasate a Play Pro y seguí, con mucho más:" else if (Licencia.abierta) "Todo esto en una sola app:"
                    else "Te ${if (Licencia.dias == 1) "queda 1 día" else "quedan ${Licencia.dias} días"} gratis. En Play Pro tenés todo esto, sin límite:",
                    16.sp, Col.gris, centro = true, alto = 22.sp, m = Modifier.padding(top = 8.dp)
                )
                Column(Modifier.padding(vertical = if (tele) 18.dp else 24.dp), Arrangement.spacedBy(if (tele) 9.dp else 13.dp)) {
                    listOf("YouTube y música sin anuncios", "Canales en vivo", "Películas, series y anime", "Dramas con todos los capítulos").forEach {
                        Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Filled.Check, null, Modifier.size(24.dp), tint = Marca.color); Spacer(Modifier.width(12.dp)); T(it, 17.sp, peso = FontWeight.SemiBold) }
                    }
                }
                if (!tele) Boton("Pasarme a Pro", Modifier.fillMaxWidth()) { Licencia.abrirWhatsApp(c) }
                if (!Licencia.abierta) Boton("Tengo un código", Modifier.padding(top = 12.dp).fillMaxWidth().focusRequester(f), tele) { conCodigo = true }
                if (volver != null) Boton("Volver", Modifier.padding(top = 12.dp).fillMaxWidth().then(if (Licencia.abierta) Modifier.focusRequester(f) else Modifier), false, volver)
            }
        }
    }
}

/** Los últimos 3 días, arriba del inicio. */
@Composable
fun AvisoDias(m: Modifier = Modifier, verPro: () -> Unit) {
    if (Licencia.abierta || Licencia.dias > 3) return
    Row(m.fillMaxWidth().clip(RoundedCornerShape(13.dp)).background(Marca.color.copy(.16f)).border(1.dp, Marca.color.copy(.4f), RoundedCornerShape(13.dp)).padding(start = 15.dp, end = 10.dp, top = 9.dp, bottom = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            T(if (Licencia.dias == 1) "Te queda 1 día gratis" else "Te quedan ${Licencia.dias} días gratis", 15.sp, peso = FontWeight.Bold)
            T("Con Pro seguís sin límite", 13.sp, Col.gris)
        }
        Pastilla("Ver Pro", fondo = Col.fondo.copy(.6f), alTocar = verPro)
    }
}

/** QR dibujado en el equipo, con su borde blanco para que cualquier cámara lo lea. */
@Composable
private fun Qr(texto: String, m: Modifier) {
    val imagen = remember(texto) {
        val q = QRCodeWriter().encode(texto, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.MARGIN to 3, EncodeHintType.CHARACTER_SET to "UTF-8"))
        val px = IntArray(q.width * q.height) { if (q[it % q.width, it / q.width]) 0xFF000000.toInt() else 0xFFFFFFFF.toInt() }
        Bitmap.createBitmap(px, q.width, q.height, Bitmap.Config.ARGB_8888).asImageBitmap()
    }
    Image(imagen, "Código para escribirle a tu revendedor", m, filterQuality = FilterQuality.None)
}
