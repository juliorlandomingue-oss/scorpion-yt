package com.scorpiontv.yt

import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Versión publicada en el Gist (BuildConfig.AVISO: versionCode, versionName, downloadUrl, changelog, forceUpdate). */
data class Nueva(val code: Int, val nombre: String, val url: String, val notas: String, val obligatoria: Boolean)

object Actualizador {
    private val AVISO = "https://gist.githubusercontent.com/juliorlandomingue-oss/99afbef8c539d8884da048bd8a0cfabe/raw/" + BuildConfig.AVISO
    var nueva by mutableStateOf<Nueva?>(null)
    /** "Más tarde" calla el aviso de esa versión hasta que se vuelva a abrir la app. */
    private var callada = 0
    private var ultima = 0L

    fun leer(texto: String, instalada: Int): Nueva? = JSONObject(texto).let {
        Nueva(it.getInt("versionCode"), it.getString("versionName"), it.getString("downloadUrl"), it.optString("changelog"), it.optBoolean("forceUpdate"))
    }.takeIf { it.code > instalada && it.url.startsWith("https://") }

    @Suppress("DEPRECATION")
    private fun instalada(c: Context) = c.packageManager.getPackageInfo(c.packageName, 0).versionCode

    /** Al abrir y al volver a la app, como mucho cada 5 minutos. */
    suspend fun buscar(c: Context) {
        val ahora = System.currentTimeMillis()
        if (nueva != null || ahora - ultima < 5 * 60_000L) return
        ultima = ahora
        val r = withContext(Dispatchers.IO) { runCatching { leer(bajar("$AVISO?t=$ahora") { e -> e.readBytes().decodeToString() }, instalada(c)) } }
        if (r.isFailure) ultima = 0L
        r.getOrNull()?.let { if (it.code != callada) nueva = it }
    }

    fun masTarde() { callada = nueva?.code ?: 0; nueva = null }

    private fun <T> bajar(url: String, usar: HttpURLConnection.(java.io.InputStream) -> T): T {
        val con = URL(url).openConnection() as HttpURLConnection
        try {
            con.connectTimeout = 15_000; con.readTimeout = 30_000; con.useCaches = false
            if (con.responseCode != 200) throw IOException("Respondió ${con.responseCode}")
            return con.inputStream.use { con.usar(it) }
        } finally { con.disconnect() }
    }

    /** Baja el APK entero y recién ahí abre el instalador de Android, que exige la misma firma. */
    suspend fun instalar(c: Context, n: Nueva, avance: (Float) -> Unit) {
        val apk = withContext(Dispatchers.IO) {
            val carpeta = File(c.cacheDir, "actualizacion").apply { deleteRecursively(); mkdirs() }
            val f = File(carpeta, "nueva.v${n.code}.apk")
            bajar(n.url) { entrada ->
                val total = contentLength.toLong()
                var van = 0L
                f.outputStream().use { salida ->
                    val b = ByteArray(64 * 1024)
                    while (true) { val k = entrada.read(b); if (k < 0) break; salida.write(b, 0, k); van += k; if (total > 0) avance(van.toFloat() / total) }
                }
                if (total > 0 && van != total) throw IOException("Descarga cortada")
            }
            f
        }
        c.startActivity(Intent(Intent.ACTION_VIEW)
            .setDataAndType(FileProvider.getUriForFile(c, "${c.packageName}.archivos", apk), "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

@Composable
fun AvisoNueva() {
    val c = LocalContext.current
    val alcance = rememberCoroutineScope()
    LifecycleResumeEffect(Unit) { alcance.launch { Actualizador.buscar(c) }; onPauseOrDispose { } }
    val n = Actualizador.nueva ?: return
    if (Ventana.flotando) return
    var avance by remember { mutableStateOf<Float?>(null) }
    var error by remember { mutableStateOf(false) }
    BackHandler { if (avance == null && !n.obligatoria) Actualizador.masTarde() }
    Box(Modifier.fillMaxSize().background(Color(0xD9000000)).clickable(remember { MutableInteractionSource() }, null) {}.safeDrawingPadding().padding(26.dp), Alignment.Center) {
        Column(Modifier.widthIn(max = 420.dp).clip(RoundedCornerShape(24.dp)).background(Col.panel).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Filled.SystemUpdate, null, Modifier.size(52.dp), tint = Marca.color)
            Text("Hay una versión nueva", color = Col.texto, fontSize = 22.sp, fontWeight = FontWeight.Black, modifier = Modifier.padding(top = 12.dp))
            Text("Versión ${n.nombre}", color = Marca.color, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
            if (n.notas.isNotBlank()) Text(n.notas, color = Col.gris, fontSize = 15.sp, lineHeight = 21.sp, modifier = Modifier.padding(top = 16.dp).fillMaxWidth().heightIn(max = 240.dp).verticalScroll(rememberScrollState()))
            if (error) Text("No se pudo descargar. Revisá tu conexión y probá de nuevo.", color = Color(0xFFFF8A7A), fontSize = 14.sp, modifier = Modifier.padding(top = 14.dp))
            val a = avance
            if (a != null) {
                LinearProgressIndicator({ a }, Modifier.padding(top = 24.dp).fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)), Marca.color, Col.ficha)
                Text("Descargando… ${(a * 100).toInt()} %", color = Col.gris, fontSize = 14.sp, modifier = Modifier.padding(top = 10.dp))
            } else {
                val foco = remember { androidx.compose.ui.focus.FocusRequester() }
                PedirFoco(foco, n)
                Boton("Actualizar ahora", Modifier.padding(top = 22.dp).fillMaxWidth().focusRequester(foco)) {
                    avance = 0f; error = false
                    alcance.launch { error = runCatching { Actualizador.instalar(c, n) { avance = it } }.isFailure; avance = null }
                }
                if (!n.obligatoria) Boton("Más tarde", Modifier.padding(top = 10.dp).fillMaxWidth(), false) { Actualizador.masTarde() }
            }
        }
    }
}
