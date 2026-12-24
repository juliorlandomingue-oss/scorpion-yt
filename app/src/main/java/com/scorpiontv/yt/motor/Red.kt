package com.scorpiontv.yt.motor

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

/** ¿Hay internet ahora? Para abrir directo las Descargas cuando no hay conexión. */
object Red {
    fun hay(c: Context): Boolean {
        val cm = c.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        val red = cm.activeNetwork ?: return false
        val cap = cm.getNetworkCapabilities(red) ?: return false
        return cap.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}
