package com.scorpiontv.yt

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import java.security.MessageDigest

/**
 * La app comprueba su propia firma: si alguien la abre, le cambia algo y la vuelve a firmar con otra llave
 * (como hicieron con la versión vieja), el certificado ya no coincide y la app no se desbloquea.
 */
object Firma {
    // SHA-256 del certificado con el que firmamos YouTube S y YT Music S.
    private const val ESPERADO = "5AD9806A8FEB794558257C118444C195AEA0453D95F7E3F23718056497BE900C"

    fun valida(c: Context): Boolean = runCatching {
        val pm = c.packageManager
        @Suppress("DEPRECATION")
        val firmas = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pm.getPackageInfo(c.packageName, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo?.apkContentsSigners
        } else {
            pm.getPackageInfo(c.packageName, PackageManager.GET_SIGNATURES).signatures
        } ?: return false
        val md = MessageDigest.getInstance("SHA-256")
        firmas.any {
            md.digest(it.toByteArray()).joinToString("") { b -> "%02x".format(b) }.equals(ESPERADO, true)
        }
    }.getOrDefault(false)
}
