package com.scorpiontv.yt

import android.content.pm.PackageManager
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Rule
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import java.io.File

const val CELU = "w412dp-h900dp-port-notnight-xhdpi"
const val TELE = "w960dp-h540dp-land-television-xhdpi"

/** Dibuja las pantallas de verdad en la PC y les saca fotos. */
@OptIn(ExperimentalTestApi::class, androidx.compose.ui.ExperimentalComposeUiApi::class)
abstract class Base {
    @get:Rule val r = createAndroidComposeRule<ComponentActivity>()
    protected val app get() = RuntimeEnvironment.getApplication()
    private var modo: androidx.compose.ui.input.InputModeManager? = null

    fun dedo() = Shadows.shadowOf(app.packageManager).setSystemFeature(PackageManager.FEATURE_TOUCHSCREEN, true)

    fun abrir(tele: Boolean, dias: Int = 15) {
        if (!tele) dedo()
        app.getSharedPreferences("licencia", 0).edit().putString("codigo", "SCORPION").putString("nombre", "Prueba").putString("whatsapp", "595000000000").commit()
        Licencia.estado = Licencia.Estado.ACTIVA
        Licencia.abierta = false
        Licencia.vence = System.currentTimeMillis() + dias * 86_400_000L - 1000
        r.mainClock.autoAdvance = false
        r.setContent { modo = androidx.compose.ui.platform.LocalInputModeManager.current; Tema(tele) { Puerta { Contenido() } } }
        if (tele) { r.activity.runOnUiThread { modo!!.requestInputMode(androidx.compose.ui.input.InputMode.Keyboard) } }
        correr(600)
    }

    fun correr(ms: Long) { repeat((ms / 100).toInt().coerceAtLeast(1)) { r.mainClock.advanceTimeBy(100); Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); } }
    /** Espera de verdad (red e imágenes) hasta que se cumpla. */
    fun esperar(que: String, seg: Int = 40, ok: () -> Boolean) {
        val t = System.currentTimeMillis()
        while (System.currentTimeMillis() - t < seg * 1000) { correr(200); if (ok()) { println("LISTO $que en ${System.currentTimeMillis() - t} ms"); return }; Thread.sleep(80) }
        foto("falla-" + que.replace(" ", "-")); throw AssertionError("No apareció: $que")
    }
    fun imagenes(ms: Long = 2500) { val t = System.currentTimeMillis(); while (System.currentTimeMillis() - t < ms) { correr(200); Thread.sleep(60) } }
    fun hay(t: String) = r.onAllNodesWithText(t, substring = true, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    fun tocar(t: String, i: Int = 0) { r.onAllNodesWithText(t, substring = true, useUnmergedTree = true)[i].performClick(); correr(700) }
    fun icono(t: String, i: Int = 0) { r.onAllNodesWithContentDescription(t, useUnmergedTree = true)[i].performClick(); correr(700) }
    fun tecla(k: Int) {
        r.activity.runOnUiThread { for (a in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) r.activity.window.decorView.let { d -> val e = KeyEvent(a, k); if (k == KeyEvent.KEYCODE_BACK) r.activity.dispatchKeyEvent(e) else d.dispatchKeyEvent(e) } }
        correr(500)
    }
    fun foco() = r.onAllNodes(isFocused(), true).fetchSemanticsNodes().joinToString { it.config.toString().take(60) + " " + it.boundsInRoot }
    fun foto(n: String) { File("../build/fotos").mkdirs(); captureScreenRoboImage("../build/fotos/${BuildConfig.APP}-$n.png") }
}
