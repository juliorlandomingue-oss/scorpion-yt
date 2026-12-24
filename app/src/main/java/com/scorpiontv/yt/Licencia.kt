package com.scorpiontv.yt

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec

/** El revendedor que trajo a este cliente: a él van los pedidos de Play Pro. */
data class Revendedor(val codigo: String, val nombre: String, val whatsapp: String)

/**
 * La entrada a la app: el código del revendedor (los mismos del panel que usan GO y Scorpion Drama), los 15 días que
 * cuenta el servidor para este equipo y el código especial, que la deja abierta sin límite.
 */
object Licencia {
    enum class Estado { CARGANDO, SIN_CODIGO, SIN_RED, ACTIVA, VENCIDA }
    class Error(mensaje: String) : Exception(mensaje)

    private const val SERVIDOR = "https://southamerica-east1-scorpion-tv-licencias.cloudfunctions.net/"
    private const val DIA = 24 * 3600_000L
    // Llave pública: con esto la app comprueba que la respuesta de la licencia la firmó nuestro servidor y no es inventada.
    private const val PUB = "MIIBIjANBgkqhkiG9w0BAQEFAAOCAQ8AMIIBCgKCAQEAnBxLWWgSbH+Zck521mewFmMkVPmG+ipdTmFGPjPjL1RJ10mEp5AHt/8cln3v3a9WyHta/bsiDadpWyHK1jBR6zDua27orbwJUxjdRwkvC1MVOzF8mOM/NCfZRjQoL+juosXdzwWySY4xZoCja/1DAChPFKcPuj4hQsID2eBWsmc9xQMSf6u2N9gGQ5qVBK+PTrNeE4nTwpgRMOY78TPAAdcdzGHS7Tjr7NS8DW9JIOqmjg7NNs8ttVQ/ePzjyW+njJBygZk3TxWOTdgHTU4baH+v5n7yMxel43Oo61yqZzr/uIfkhJjz7Q3gfzpL3HA7f9TZJomxuRQjNgFE1FoqXwIDAQAB"
    private val llave by lazy { KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(Base64.decode(PUB, Base64.DEFAULT))) }
    private fun firmaOk(msg: String, firma: String): Boolean = runCatching {
        firma.isNotBlank() && Signature.getInstance("SHA256withRSA").run { initVerify(llave); update(msg.toByteArray()); verify(Base64.decode(firma, Base64.DEFAULT)) }
    }.getOrDefault(false)

    var estado by mutableStateOf(Estado.CARGANDO)
    /** Cuándo se termina la prueba, en la hora de este equipo. */
    var vence by mutableStateOf(0L)
    var abierta by mutableStateOf(false)
    private var revisada = 0L

    val falta get() = (vence - System.currentTimeMillis()).coerceAtLeast(0L)
    /** Días que quedan, contando el que está corriendo. */
    val dias get() = ((falta + DIA - 1) / DIA).toInt()

    private fun prefs(c: Context) = c.getSharedPreferences("licencia", 0)

    fun revendedor(c: Context): Revendedor? = prefs(c).run {
        getString("codigo", "").orEmpty().ifEmpty { null }?.let { Revendedor(it, getString("nombre", "").orEmpty(), getString("whatsapp", "").orEmpty()) }
    }

    fun limpiar(s: String) = s.uppercase().filter { it in 'A'..'Z' || it in '0'..'9' }.take(12)

    /** Número anónimo del equipo, igual que en GO y Scorpion Drama: no cambia al reinstalar. */
    fun equipo(c: Context): String {
        val id = runCatching { Settings.Secure.getString(c.contentResolver, Settings.Secure.ANDROID_ID) }.getOrNull() ?: "sin"
        return MessageDigest.getInstance("SHA-256").digest("go:$id:${Build.MODEL}".toByteArray()).joinToString("") { "%02x".format(it) }.take(32)
    }

    private suspend fun pedir(funcion: String, datos: JSONObject): JSONObject = withContext(Dispatchers.IO) {
        val r = try {
            val con = URL(SERVIDOR + funcion).openConnection() as HttpURLConnection
            try {
                con.connectTimeout = 15_000; con.readTimeout = 20_000; con.doOutput = true
                con.setRequestProperty("Content-Type", "application/json")
                con.outputStream.use { it.write(JSONObject().put("data", datos).toString().toByteArray()) }
                JSONObject((if (con.responseCode < 400) con.inputStream else con.errorStream).bufferedReader().use { it.readText() })
            } finally { con.disconnect() }
        } catch (_: Exception) { throw Error("No hay conexión. Revisá tu internet y probá de nuevo.") }
        r.optJSONObject("result") ?: run {
            val e = r.optJSONObject("error")
            val propio = e?.optString("status") in setOf("NOT_FOUND", "RESOURCE_EXHAUSTED", "FAILED_PRECONDITION")
            throw Error(e?.optString("message")?.takeIf { propio && it.contains(' ') } ?: "No se pudo revisar. Probá de nuevo en un rato.")
        }
    }

    private suspend fun prueba(c: Context) {
        val eq = equipo(c)
        val r = pedir("pruebaScorpion", JSONObject().put("app", BuildConfig.APP).put("equipo", eq))
        val ab = r.optBoolean("abierto")
        val falta = r.optLong("falta")
        val ahora = r.optLong("ahora")
        // La respuesta tiene que venir firmada por nuestro servidor; si no, no la creemos.
        if (!firmaOk("${BuildConfig.APP}|$eq|${if (ab) 1 else 0}|$falta|$ahora", r.optString("firma")))
            throw Error("No se pudo verificar la licencia. Probá de nuevo en un rato.")
        val appOk = Firma.valida(c) // y la app tiene que ser la nuestra, sin modificar
        abierta = ab && appOk
        vence = if (appOk) System.currentTimeMillis() + falta else 0L
        revisada = System.currentTimeMillis()
        prefs(c).edit().putBoolean("abierta", abierta).putLong("vence", vence).apply()
        decidir()
    }

    private fun decidir() { estado = if (abierta || falta > 0) Estado.ACTIVA else Estado.VENCIDA }

    /** Al abrir y al volver a la app. Sin conexión vale lo último que dijo el servidor. */
    suspend fun revisar(c: Context, forzar: Boolean = false) {
        if (!Firma.valida(c)) { abierta = false; vence = 0L; estado = Estado.VENCIDA; return }
        if (revendedor(c) == null) { estado = Estado.SIN_CODIGO; return }
        val p = prefs(c)
        if (estado == Estado.CARGANDO && p.contains("vence")) { abierta = p.getBoolean("abierta", false); vence = p.getLong("vence", 0L); decidir() }
        if (estado == Estado.ACTIVA && !abierta && falta <= 0) decidir()
        if (!forzar && System.currentTimeMillis() - revisada < 30 * 60_000L) return
        try { prueba(c) } catch (_: Error) { if (!p.contains("vence")) estado = Estado.SIN_RED }
    }

    /** Primera vez: guarda de qué revendedor es y arranca los 15 días. */
    suspend fun entrar(c: Context, codigo: String) {
        val r = pedir("canjearCodigoGo", JSONObject().put("codigo", codigo).put("equipo", equipo(c)).put("tele", esTele(c)))
        prefs(c).edit().putString("codigo", r.optString("codigo").ifEmpty { codigo }).putString("nombre", r.optString("nombre")).putString("whatsapp", r.optString("whatsapp")).apply()
        try { prueba(c) } catch (_: Error) { estado = Estado.SIN_RED }
    }

    /** Código especial: deja la app abierta en este equipo. El revendedor sigue siendo el mismo. */
    suspend fun abrir(c: Context, codigo: String) {
        pedir("canjearCodigoGo", JSONObject().put("codigo", codigo).put("equipo", equipo(c)).put("tele", esTele(c)))
        prueba(c)
        if (!abierta) throw Error("Ese código es para entrar, no para sacar el límite. Pedile el pase a Pro a tu revendedor.")
    }

    fun enlacePro(c: Context): String {
        val r = revendedor(c)
        val texto = "${if (r?.nombre.isNullOrBlank()) "Hola" else "Hola ${r?.nombre}"}! Uso ${BuildConfig.NOMBRE} (código ${r?.codigo.orEmpty()}) y quiero pasarme a Play Pro"
        return "https://wa.me/${r?.whatsapp.orEmpty()}?text=" + Uri.encode(texto)
    }

    fun abrirWhatsApp(c: Context) {
        try { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(enlacePro(c))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        catch (_: Exception) { c.avisar("Escribile por WhatsApp al +${revendedor(c)?.whatsapp}") }
    }
}
