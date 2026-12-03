package com.openclash.android.core

import android.content.Context
import android.content.res.AssetManager
import java.io.File
import java.io.FileOutputStream

class OpenClashRepo(private val context: Context) {
    val rootDir: File = File(context.filesDir, "openclash")
    val configDir: File = File(rootDir, "config")
    val proxyProviderDir: File = File(rootDir, "proxy_provider")
    val ruleProviderDir: File = File(rootDir, "rule_provider")
    val customDir: File = File(rootDir, "custom")
    val overwriteDir: File = File(rootDir, "overwrite")
    val runtimeConfigFile: File = File(rootDir, "runtime_config.yaml")
    val tunnelConfigFile: File = File(rootDir, "tproxy.yml")

    fun ensureInitialized(forceReset: Boolean = false) {
        val settings = OpenClashSettings(context)
        if (!forceReset && settings.initialized && configDir.exists() && File(rootDir, "Country.mmdb").exists()) {
            return
        }
        LogStore.info("Repo", if (forceReset) "Restaurando archivos base del IPK..." else "Extrayendo archivos base de OpenClash 0.47.110...")
        rootDir.mkdirs()
        copyAssetDir(context.assets, "openclash", rootDir, overwriteExisting = forceReset)
        settings.initialized = true
        if (!File(configDir, settings.activeConfig).exists()) {
            settings.activeConfig = listConfigs().firstOrNull()?.name ?: "reyre-k.yaml"
        }
        LogStore.info("Repo", "Archivos listos en ${rootDir.absolutePath}")
    }

    private fun copyAssetDir(
        assets: AssetManager,
        assetPath: String,
        targetDir: File,
        overwriteExisting: Boolean
    ) {
        val entries = assets.list(assetPath) ?: return
        if (entries.isEmpty()) {
            if (!targetDir.exists() || overwriteExisting) {
                targetDir.parentFile?.mkdirs()
                assets.open(assetPath).use { input ->
                    FileOutputStream(targetDir).use { output ->
                        input.copyTo(output)
                    }
                }
            }
            return
        }
        targetDir.mkdirs()
        for (entry in entries) {
            copyAssetDir(assets, "$assetPath/$entry", File(targetDir, entry), overwriteExisting)
        }
    }

    fun listConfigs(): List<File> {
        return configDir.listFiles { f -> f.isFile && (f.name.endsWith(".yaml") || f.name.endsWith(".yml")) }
            ?.sortedBy { it.name.lowercase() }
            ?: emptyList()
    }

    fun listFilesInCategory(category: String): List<File> {
        val dir = when (category) {
            "config" -> configDir
            "proxy_provider" -> proxyProviderDir
            "rule_provider" -> ruleProviderDir
            "custom" -> customDir
            "overwrite" -> overwriteDir
            else -> rootDir
        }
        return dir.listFiles { f -> f.isFile }?.sortedBy { it.name.lowercase() } ?: emptyList()
    }

    fun activeConfigFile(settings: OpenClashSettings): File {
        val candidate = File(configDir, settings.activeConfig)
        if (candidate.exists()) return candidate
        return listConfigs().firstOrNull() ?: candidate
    }
}
