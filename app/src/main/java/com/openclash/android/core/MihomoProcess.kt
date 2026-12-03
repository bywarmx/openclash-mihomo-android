package com.openclash.android.core

import android.content.Context
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import kotlin.concurrent.thread

class MihomoProcess(
    private val context: Context,
    private val repo: OpenClashRepo
) {
    @Volatile
    private var process: Process? = null
    private var readerThread: Thread? = null

    private fun binaryFile(): File {
        return File(context.applicationInfo.nativeLibraryDir, "libmihomo.so")
    }

    fun isRunning(): Boolean {
        val p = process ?: return false
        return try {
            p.exitValue()
            false
        } catch (_: IllegalThreadStateException) {
            true
        }
    }

    fun start(configFile: File, onUnexpectedExit: ((Int) -> Unit)? = null): Boolean {
        stop()
        val bin = binaryFile()
        if (!bin.exists()) {
            LogStore.error("Core", "No se encontró binario libmihomo.so en ${bin.absolutePath}")
            return false
        }
        if (!bin.canExecute()) {
            bin.setExecutable(true, false)
        }

        LogStore.info("Core", "Iniciando Mihomo: ${bin.name} -d ${repo.rootDir.name} -f ${configFile.name}")
        val pb = ProcessBuilder(
            bin.absolutePath,
            "-d", repo.rootDir.absolutePath,
            "-f", configFile.absolutePath
        )
        pb.directory(repo.rootDir)
        pb.redirectErrorStream(true)
        pb.environment()["SAFE_PATHS"] = repo.rootDir.absolutePath

        val proc = pb.start()
        process = proc

        readerThread = thread(start = true, isDaemon = true, name = "mihomo-log-reader") {
            try {
                BufferedReader(InputStreamReader(proc.inputStream)).use { reader ->
                    var line: String?
                    while (reader.readLine().also { line = it } != null) {
                        val text = line ?: continue
                        val lvl = when {
                            text.contains("level=error", true) || text.contains("fatal", true) -> "ERROR"
                            text.contains("level=warn", true) -> "WARN"
                            else -> "INFO"
                        }
                        LogStore.append(lvl, "Mihomo", text)
                    }
                }
            } catch (e: Exception) {
                if (process === proc) {
                    LogStore.warn("Core", "Stream de logs cerrado: ${e.message}")
                }
            }
            val exitCode = try {
                proc.waitFor()
            } catch (_: InterruptedException) {
                -1
            }
            if (process === proc) {
                process = null
                LogStore.warn("Core", "Mihomo finalizó con código $exitCode")
                onUnexpectedExit?.invoke(exitCode)
            }
        }
        return true
    }

    fun stop() {
        val proc = process ?: return
        process = null
        try {
            proc.destroy()
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                if (!proc.waitFor(2, java.util.concurrent.TimeUnit.SECONDS)) {
                    proc.destroyForcibly()
                }
            }
        } catch (e: Exception) {
            LogStore.warn("Core", "Error deteniendo Mihomo: ${e.message}")
        }
        readerThread?.interrupt()
        readerThread = null
        LogStore.info("Core", "Mihomo detenido")
    }

    fun testConfig(configFile: File): Pair<Boolean, String> {
        val bin = binaryFile()
        if (!bin.exists()) return false to "Binario libmihomo.so no encontrado"
        return try {
            val pb = ProcessBuilder(
                bin.absolutePath,
                "-d", repo.rootDir.absolutePath,
                "-t",
                "-f", configFile.absolutePath
            )
            pb.directory(repo.rootDir)
            pb.redirectErrorStream(true)
            pb.environment()["SAFE_PATHS"] = repo.rootDir.absolutePath
            val proc = pb.start()
            val out = proc.inputStream.bufferedReader().readText()
            val code = proc.waitFor()
            (code == 0) to out.ifBlank { if (code == 0) "Sintaxis válida" else "Error código $code" }
        } catch (e: Exception) {
            false to "Error ejecutando prueba: ${e.message}"
        }
    }

    fun getVersion(): String {
        val bin = binaryFile()
        if (!bin.exists()) return "Desconocido"
        return try {
            val proc = ProcessBuilder(bin.absolutePath, "-v").redirectErrorStream(true).start()
            val out = proc.inputStream.bufferedReader().readText().trim()
            proc.waitFor()
            val firstLine = out.lineSequence().firstOrNull().orEmpty()
            val shortVer = firstLine.substringBefore(" with ").trim()
            shortVer.ifBlank { "Mihomo" }
        } catch (_: Exception) {
            "Mihomo"
        }
    }
}
