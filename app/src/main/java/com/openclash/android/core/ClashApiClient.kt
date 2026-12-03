package com.openclash.android.core

import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

object ClashApiClient {
    fun patchMode(settings: OpenClashSettings, mode: String): Boolean {
        return try {
            val conn = (URL("http://127.0.0.1:${settings.controllerPort}/configs").openConnection() as HttpURLConnection).apply {
                requestMethod = "PATCH"
                connectTimeout = 2000
                readTimeout = 2000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                if (settings.secret.isNotBlank()) {
                    setRequestProperty("Authorization", "Bearer ${settings.secret}")
                }
            }
            OutputStreamWriter(conn.outputStream).use {
                it.write(JSONObject().put("mode", mode).toString())
            }
            val ok = conn.responseCode in 200..299
            conn.disconnect()
            ok
        } catch (_: Exception) {
            false
        }
    }

    fun flushFakeIp(settings: OpenClashSettings): Boolean {
        return try {
            val conn = (URL("http://127.0.0.1:${settings.controllerPort}/cache/fakeip/flush").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 2000
                readTimeout = 2000
                if (settings.secret.isNotBlank()) {
                    setRequestProperty("Authorization", "Bearer ${settings.secret}")
                }
            }
            val ok = conn.responseCode in 200..299
            conn.disconnect()
            ok
        } catch (_: Exception) {
            false
        }
    }

    fun fetchVersion(settings: OpenClashSettings): String? {
        return try {
            val conn = (URL("http://127.0.0.1:${settings.controllerPort}/version").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 1500
                readTimeout = 1500
                if (settings.secret.isNotBlank()) {
                    setRequestProperty("Authorization", "Bearer ${settings.secret}")
                }
            }
            if (conn.responseCode in 200..299) {
                val txt = conn.inputStream.bufferedReader().readText()
                conn.disconnect()
                JSONObject(txt).optString("version").ifBlank { null }
            } else {
                conn.disconnect()
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    fun fetchMemoryMb(settings: OpenClashSettings): Double? {
        return try {
            val conn = (URL("http://127.0.0.1:${settings.controllerPort}/memory").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 1000
                readTimeout = 1000
                if (settings.secret.isNotBlank()) {
                    setRequestProperty("Authorization", "Bearer ${settings.secret}")
                }
            }
            val line = conn.inputStream.bufferedReader().readLine()
            conn.disconnect()
            if (line.isNullOrBlank()) null else JSONObject(line).optLong("inuse", 0L) / (1024.0 * 1024.0)
        } catch (_: Exception) {
            null
        }
    }
}
