package com.scorpiontv.yt

import android.app.Application
import android.webkit.CookieManager
import com.scorpiontv.yt.motor.YtDownloader
import com.scorpiontv.yt.motor.potoken.PoTokenProviderImpl
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.services.youtube.extractors.YoutubeStreamExtractor

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        instance = this
        NewPipe.init(YtDownloader, Localization("es", "PY"), ContentCountry("PY"))
        YoutubeStreamExtractor.setPoTokenProvider(PoTokenProviderImpl)
    }

    companion object {
        lateinit var instance: App
            private set

        fun supportsWebView(): Boolean = try { CookieManager.getInstance(); true } catch (_: Throwable) { false }
    }
}
