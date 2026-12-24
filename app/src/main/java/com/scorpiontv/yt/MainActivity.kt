package com.scorpiontv.yt

import android.app.PictureInPictureParams
import android.app.UiModeManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat

/** Lo que las pantallas necesitan saber de la ventana. */
object Ventana {
    /** Achicada en una ventanita sobre otras apps. */
    var flotando by mutableStateOf(false)
    /** Hay un video andando: al salir de la app sigue en la ventanita. */
    var puedeFlotar = false
    /** Lo que pidió quien abrió la app (por ejemplo, la notificación de música). */
    var pedido by mutableStateOf<Intent?>(null)
}

fun esTele(c: Context): Boolean =
    (c.getSystemService(Context.UI_MODE_SERVICE) as UiModeManager).currentModeType == Configuration.UI_MODE_TYPE_TELEVISION ||
        c.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK) || !c.packageManager.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        Col.cargar(this)
        Ventana.pedido = intent
        val tele = esTele(this)
        com.scorpiontv.yt.motor.Credencial.calentar(this)
        setContent { Tema(tele) { Puerta { Preparando { Contenido() } }; AvisoNueva() } }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); Ventana.pedido = intent }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Ventana.puedeFlotar && Build.VERSION.SDK_INT >= 26 && packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE))
            runCatching { enterPictureInPictureMode(PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9)).build()) }
    }

    override fun onPictureInPictureModeChanged(enPip: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(enPip, newConfig)
        Ventana.flotando = enPip
    }
}
