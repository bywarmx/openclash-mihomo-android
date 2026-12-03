package com.openclash.android.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.core.app.NotificationCompat
import com.openclash.android.OpenClashApp
import com.openclash.android.R
import com.openclash.android.TProxyService
import com.openclash.android.core.ConfigCompiler
import com.openclash.android.core.LogStore
import com.openclash.android.core.MihomoProcess
import com.openclash.android.ui.MainActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.InetSocketAddress
import java.net.Socket
import kotlin.concurrent.thread

data class ServiceSnapshot(
    val running: Boolean = false,
    val vpnActive: Boolean = false,
    val activeConfig: String = "",
    val proxyMode: String = "rule",
    val coreVersion: String = "Mihomo",
    val txBytes: Long = 0L,
    val rxBytes: Long = 0L
)

class OpenClashVpnService : VpnService() {

    private var vpnInterface: ParcelFileDescriptor? = null
    private var mihomo: MihomoProcess? = null
    private var statsThread: Thread? = null

    @Volatile
    private var stopping = false

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopAll()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_RESTART -> {
                thread(start = true, isDaemon = true) {
                    stopAll()
                    startAll()
                }
                return START_STICKY
            }
            ACTION_START, null -> {
                startForegroundCompat("Iniciando OpenClash...")
                thread(start = true, isDaemon = true) {
                    startAll()
                }
                return START_STICKY
            }
        }
        return START_NOT_STICKY
    }

    override fun onRevoke() {
        LogStore.warn("VPN", "Permiso VPN revocado por el sistema")
        stopAll()
        stopSelf()
        super.onRevoke()
    }

    override fun onDestroy() {
        stopAll()
        super.onDestroy()
    }

    @Synchronized
    private fun startAll() {
        if (_state.value.running) return
        stopping = false

        val app = OpenClashApp.instance
        val repo = app.repo
        val settings = app.settings
        repo.ensureInitialized()

        val compiledConfig = try {
            ConfigCompiler.compile(repo, settings)
        } catch (e: Exception) {
            LogStore.error("Config", "Error compilando YAML: ${e.message}")
            stopAll()
            stopSelf()
            return
        }

        val proc = MihomoProcess(this, repo)
        mihomo = proc
        val version = proc.getVersion()

        val started = proc.start(compiledConfig) {
            if (!stopping) {
                LogStore.error("Service", "El núcleo Mihomo se detuvo inesperadamente")
                stopAll()
                stopSelf()
            }
        }
        if (!started) {
            stopAll()
            stopSelf()
            return
        }

        val ready = waitForPort(settings.socksPort, 4000)
        if (!ready) {
            LogStore.warn("Core", "El puerto SOCKS ${settings.socksPort} tardó en responder; continuando...")
        }

        var vpnOk = false
        if (settings.operationMode == "vpn") {
            try {
                val builder = Builder()
                    .setSession("OpenClash (${settings.activeConfig})")
                    .setMtu(8500)
                    .addAddress("172.19.0.1", 30)
                    .addRoute("0.0.0.0", 0)
                    .addDnsServer("172.19.0.2")
                    .addDisallowedApplication(packageName)

                if (settings.ipv6Enable) {
                    builder.addAddress("fc00::1", 126)
                    builder.addRoute("::", 0)
                }

                val pfd = builder.establish()
                if (pfd == null) {
                    LogStore.error("VPN", "VpnService.Builder.establish() devolvió null (falta permiso VPN)")
                    stopAll()
                    stopSelf()
                    return
                }
                vpnInterface = pfd
                val tproxyStarted = TProxyService.TProxyStartService(
                    repo.tunnelConfigFile.absolutePath,
                    pfd.fd
                )
                if (!tproxyStarted) {
                    LogStore.error("VPN", "TProxyStartService falló")
                    stopAll()
                    stopSelf()
                    return
                }
                vpnOk = true
                LogStore.info("VPN", "Túnel TUN activo (fd=${pfd.fd}) -> 127.0.0.1:${settings.socksPort}")
            } catch (e: Exception) {
                LogStore.error("VPN", "Error iniciando túnel VPN: ${e.message}")
                stopAll()
                stopSelf()
                return
            }
        } else {
            LogStore.info("Service", "Modo Solo Proxy activo en HTTP:${settings.httpPort} SOCKS:${settings.socksPort} Mixed:${settings.mixedPort}")
        }

        _state.value = ServiceSnapshot(
            running = true,
            vpnActive = vpnOk,
            activeConfig = settings.activeConfig,
            proxyMode = settings.proxyMode,
            coreVersion = version
        )
        startForegroundCompat(
            if (vpnOk) "VPN activa · ${settings.activeConfig}" else "Proxy activo · :${settings.mixedPort}"
        )
        startStatsLoop()
    }

    @Synchronized
    private fun stopAll() {
        stopping = true
        statsThread?.interrupt()
        statsThread = null

        try {
            if (TProxyService.TProxyIsRunning()) {
                TProxyService.TProxyStopService()
            }
        } catch (e: Throwable) {
            LogStore.warn("VPN", "Error deteniendo TProxy: ${e.message}")
        }

        try {
            vpnInterface?.close()
        } catch (_: Exception) {
        }
        vpnInterface = null

        mihomo?.stop()
        mihomo = null

        _state.value = _state.value.copy(
            running = false,
            vpnActive = false,
            txBytes = 0L,
            rxBytes = 0L
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
    }

    private fun startStatsLoop() {
        statsThread?.interrupt()
        statsThread = thread(start = true, isDaemon = true, name = "vpn-stats-loop") {
            while (!stopping && _state.value.running) {
                try {
                    val stats = if (_state.value.vpnActive && TProxyService.TProxyIsRunning()) {
                        TProxyService.TProxyGetStats()
                    } else {
                        longArrayOf(0L, 0L, 0L, 0L)
                    }
                    _state.value = _state.value.copy(
                        txBytes = stats.getOrElse(1) { 0L },
                        rxBytes = stats.getOrElse(3) { 0L }
                    )
                    Thread.sleep(1000)
                } catch (_: InterruptedException) {
                    break
                } catch (_: Throwable) {
                    break
                }
            }
        }
    }

    private fun waitForPort(port: Int, timeoutMs: Long): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            try {
                Socket().use { s ->
                    s.connect(InetSocketAddress("127.0.0.1", port), 150)
                    return true
                }
            } catch (_: Exception) {
                try {
                    Thread.sleep(100)
                } catch (_: InterruptedException) {
                    return false
                }
            }
        }
        return false
    }

    private fun startForegroundCompat(contentText: String) {
        ensureNotificationChannel()
        val notification = buildNotification(contentText)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, notification)
        }
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val ch = NotificationChannel(
                    CHANNEL_ID,
                    "OpenClash Servicio VPN",
                    NotificationManager.IMPORTANCE_LOW
                )
                nm.createNotificationChannel(ch)
            }
        }
    }

    private fun buildNotification(text: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, OpenClashVpnService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.openclash_logo)
            .setContentTitle("OpenClash 0.47.110")
            .setContentText(text)
            .setOngoing(true)
            .setContentIntent(openIntent)
            .addAction(android.R.drawable.ic_media_pause, "Detener", stopIntent)
            .build()
    }

    companion object {
        const val ACTION_START = "com.openclash.android.START"
        const val ACTION_STOP = "com.openclash.android.STOP"
        const val ACTION_RESTART = "com.openclash.android.RESTART"
        private const val CHANNEL_ID = "openclash_vpn_channel"
        private const val NOTIF_ID = 1047

        private val _state = MutableStateFlow(ServiceSnapshot())
        val state: StateFlow<ServiceSnapshot> = _state.asStateFlow()

        fun start(context: Context) {
            val intent = Intent(context, OpenClashVpnService::class.java).setAction(ACTION_START)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, OpenClashVpnService::class.java).setAction(ACTION_STOP)
            context.startService(intent)
        }

        fun restart(context: Context) {
            val intent = Intent(context, OpenClashVpnService::class.java).setAction(ACTION_RESTART)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }
}
