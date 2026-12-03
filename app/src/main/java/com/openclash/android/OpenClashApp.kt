package com.openclash.android

import android.app.Application
import com.openclash.android.core.LocalDashboardServer
import com.openclash.android.core.OpenClashRepo
import com.openclash.android.core.OpenClashSettings
import java.io.File

class OpenClashApp : Application() {
    lateinit var repo: OpenClashRepo
        private set
    lateinit var settings: OpenClashSettings
        private set
    lateinit var dashboardServer: LocalDashboardServer
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        // Purge cached WebView Service Workers (e.g. Zashboard/Yacd PWA) before WebView boots
        runCatching {
            val wv = File(applicationInfo.dataDir, "app_webview")
            File(wv, "Default/Service Worker").deleteRecursively()
            File(wv, "Service Worker").deleteRecursively()
        }
        settings = OpenClashSettings(this)
        repo = OpenClashRepo(this)
        repo.ensureInitialized()
        dashboardServer = LocalDashboardServer(this, settings)
        dashboardServer.start()
    }

    companion object {
        lateinit var instance: OpenClashApp
            private set
    }
}
