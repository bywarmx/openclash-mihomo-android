package com.openclash.android.core

import android.content.Context
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class LocalDashboardServer(
    private val context: Context,
    private val settings: OpenClashSettings
) {
    @Volatile
    private var running = false
    private var serverSocket: ServerSocket? = null
    private var acceptThread: Thread? = null
    private val pool: ExecutorService = Executors.newCachedThreadPool()

    fun start() {
        if (running) return
        running = true
        acceptThread = Thread({
            try {
                val ss = ServerSocket(settings.dashboardPort, 50, InetAddress.getByName("127.0.0.1"))
                serverSocket = ss
                LogStore.info("WebUI", "Servidor dashboard en http://127.0.0.1:${settings.dashboardPort}")
                while (running) {
                    val client = ss.accept()
                    pool.execute { handleClient(client) }
                }
            } catch (e: IOException) {
                if (running) {
                    LogStore.warn("WebUI", "Servidor dashboard detenido: ${e.message}")
                }
            }
        }, "local-dashboard-http")
        acceptThread?.isDaemon = true
        acceptThread?.start()
    }

    fun stop() {
        running = false
        try {
            serverSocket?.close()
        } catch (_: Exception) {
        }
        serverSocket = null
    }

    private fun handleClient(socket: Socket) {
        socket.use { s ->
            try {
                s.soTimeout = 10000
                val input = BufferedInputStream(s.getInputStream())
                val requestLine = readLine(input) ?: return
                val parts = requestLine.split(" ")
                if (parts.size < 2) return
                val rawTarget = parts[1]

                // Drain remaining headers
                while (true) {
                    val hdr = readLine(input) ?: break
                    if (hdr.isEmpty()) break
                }

                val pathOnly = rawTarget.substringBefore("?").substringBefore("#")
                val decodedPath = URLDecoder.decode(pathOnly, "UTF-8")
                    .replace("..", "")
                    .trimStart('/')

                val knownDashes = listOf("yacd", "metacubexd", "zashboard")
                val firstSeg = decodedPath.substringBefore("/")
                val (dash, subPath) = if (firstSeg in knownDashes) {
                    firstSeg to decodedPath.substringAfter("/", "")
                } else {
                    val d = settings.defaultDashboard.let { if (it in knownDashes) it else "yacd" }
                    d to decodedPath
                }

                val relPath = if (subPath.isEmpty()) "index.html" else subPath

                // Neutralize PWA Service Workers so switching Yacd / MetaXD / Zash never serves stale cached UI
                if (relPath == "sw.js" || relPath.endsWith("/sw.js")) {
                    val killSw = ("self.addEventListener('install',()=>self.skipWaiting());" +
                        "self.addEventListener('activate',e=>e.waitUntil(" +
                        "caches.keys().then(ks=>Promise.all(ks.map(k=>caches.delete(k))))" +
                        ".then(()=>self.registration.unregister())));").toByteArray()
                    writeResponse(s, 200, "application/javascript; charset=utf-8", killSw)
                    return
                }
                if (relPath == "registerSW.js" || relPath.endsWith("/registerSW.js")) {
                    val noSw = ("if('serviceWorker' in navigator){navigator.serviceWorker.getRegistrations().then(rs=>rs.forEach(r=>r.unregister()));}" +
                        "if(window.caches){caches.keys().then(ks=>ks.forEach(k=>caches.delete(k)));}").toByteArray()
                    writeResponse(s, 200, "application/javascript; charset=utf-8", noSw)
                    return
                }

                if (dash == "metacubexd" && relPath == "config.js") {
                    val js = "window.__METACUBEXD_CONFIG__ = { defaultBackendURL: 'http://127.0.0.1:${settings.controllerPort}' };\n"
                    writeResponse(s, 200, "application/javascript; charset=utf-8", js.toByteArray())
                    return
                }

                val assetBytes = readAsset("ui/$dash/$relPath")
                    ?: if (!relPath.contains('.')) readAsset("ui/$dash/index.html") else null

                if (assetBytes == null) {
                    writeResponse(s, 404, "text/plain; charset=utf-8", "404 Not Found".toByteArray())
                } else {
                    val effectiveName = if (relPath.contains('.')) relPath else "index.html"
                    writeResponse(s, 200, guessMime(effectiveName), assetBytes)
                }
            } catch (_: Exception) {
            }
        }
    }

    private fun readAsset(assetPath: String): ByteArray? {
        return try {
            context.assets.open(assetPath).use { it.readBytes() }
        } catch (_: IOException) {
            null
        }
    }

    private fun writeResponse(socket: Socket, code: Int, mime: String, body: ByteArray) {
        val statusText = if (code == 200) "OK" else "Not Found"
        val headers = buildString {
            append("HTTP/1.1 $code $statusText\r\n")
            append("Content-Type: $mime\r\n")
            append("Content-Length: ${body.size}\r\n")
            append("Cache-Control: no-cache\r\n")
            append("Access-Control-Allow-Origin: *\r\n")
            append("Connection: close\r\n\r\n")
        }
        val out = socket.getOutputStream()
        out.write(headers.toByteArray(Charsets.US_ASCII))
        out.write(body)
        out.flush()
    }

    private fun readLine(input: BufferedInputStream): String? {
        val buf = ByteArrayOutputStream()
        var prev = -1
        while (true) {
            val b = input.read()
            if (b == -1) return if (buf.size() == 0) null else buf.toString("UTF-8")
            if (b == '\n'.code) {
                val bytes = buf.toByteArray()
                val len = if (prev == '\r'.code && bytes.isNotEmpty()) bytes.size - 1 else bytes.size
                return String(bytes, 0, len, Charsets.UTF_8)
            }
            buf.write(b)
            prev = b
        }
    }

    private fun guessMime(path: String): String {
        val lower = path.lowercase()
        return when {
            lower.endsWith(".html") -> "text/html; charset=utf-8"
            lower.endsWith(".js") || lower.endsWith(".mjs") -> "application/javascript; charset=utf-8"
            lower.endsWith(".css") -> "text/css; charset=utf-8"
            lower.endsWith(".json") || lower.endsWith(".webmanifest") -> "application/json; charset=utf-8"
            lower.endsWith(".svg") -> "image/svg+xml"
            lower.endsWith(".png") -> "image/png"
            lower.endsWith(".ico") -> "image/x-icon"
            lower.endsWith(".ttf") -> "font/ttf"
            lower.endsWith(".woff2") -> "font/woff2"
            lower.endsWith(".woff") -> "font/woff"
            else -> "application/octet-stream"
        }
    }
}
