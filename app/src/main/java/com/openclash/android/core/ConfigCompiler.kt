package com.openclash.android.core

import org.yaml.snakeyaml.DumperOptions
import org.yaml.snakeyaml.LoaderOptions
import org.yaml.snakeyaml.Yaml
import org.yaml.snakeyaml.constructor.SafeConstructor
import org.yaml.snakeyaml.representer.Representer
import java.io.File

object ConfigCompiler {
    fun compile(repo: OpenClashRepo, settings: OpenClashSettings): File {
        val srcFile = repo.activeConfigFile(settings)
        val yaml = createYaml()
        val rawContent = if (srcFile.exists()) srcFile.readText() else ""

        @Suppress("UNCHECKED_CAST")
        val root: MutableMap<String, Any?> = if (rawContent.isBlank()) {
            linkedMapOf()
        } else {
            val loaded = yaml.load<Any?>(rawContent)
            if (loaded is Map<*, *>) {
                loaded.entries.associateTo(linkedMapOf()) { (k, v) -> k.toString() to v }
            } else {
                linkedMapOf()
            }
        }

        root["port"] = settings.httpPort
        root["socks-port"] = settings.socksPort
        root["mixed-port"] = settings.mixedPort
        root["allow-lan"] = settings.allowLan
        root["bind-address"] = if (settings.allowLan) "*" else "127.0.0.1"
        root["mode"] = settings.proxyMode
        root["log-level"] = settings.logLevel
        root["ipv6"] = settings.ipv6Enable
        root["unified-delay"] = settings.enableUnifiedDelay
        root["tcp-concurrent"] = settings.enableTcpConcurrent
        root["external-controller"] = "127.0.0.1:${settings.controllerPort}"
        if (settings.secret.isNotBlank()) {
            root["secret"] = settings.secret
        }
        root["find-process-mode"] = "off"
        root["geodata-mode"] = true
        root["geodata-loader"] = "memconservative"

        val profileMap = (root["profile"] as? Map<*, *>)
            ?.entries
            ?.associateTo(linkedMapOf<String, Any?>()) { (k, v) -> k.toString() to v }
            ?: linkedMapOf()
        if (!profileMap.containsKey("store-selected")) {
            profileMap["store-selected"] = true
        }
        root["profile"] = profileMap

        if (settings.enableCustomDns || !root.containsKey("dns")) {
            val dnsMap = linkedMapOf<String, Any?>(
                "enable" to true,
                "listen" to "127.0.0.1:${settings.dnsPort}",
                "ipv6" to settings.ipv6Enable,
                "enhanced-mode" to "fake-ip",
                "fake-ip-range" to "198.18.0.1/16",
                "nameserver" to listOf("8.8.8.8", "8.8.4.4", "1.1.1.1"),
                "fallback" to listOf("1.1.1.1", "1.0.0.1"),
                "fallback-filter" to linkedMapOf(
                    "geoip" to false,
                    "ipcidr" to listOf("240.0.0.0/4")
                )
            )
            root["dns"] = dnsMap
        }

        if (settings.enableSniffer) {
            val snifferMap = linkedMapOf<String, Any?>(
                "enable" to true,
                "parse-pure-ip" to true,
                "sniff" to linkedMapOf(
                    "HTTP" to linkedMapOf("ports" to listOf(80, "8080-8880"), "override-destination" to true),
                    "TLS" to linkedMapOf("ports" to listOf(443, 8443)),
                    "QUIC" to linkedMapOf("ports" to listOf(443, 8443))
                )
            )
            root["sniffer"] = snifferMap
        }

        val dumped = yaml.dump(root)
        repo.runtimeConfigFile.writeText(dumped)

        val tunnelYaml = buildString {
            appendLine("tunnel:")
            appendLine("  mtu: 8500")
            appendLine("  ipv4: 172.19.0.1")
            if (settings.ipv6Enable) {
                appendLine("  ipv6: 'fc00::1'")
            }
            appendLine("socks5:")
            appendLine("  port: ${settings.socksPort}")
            appendLine("  address: 127.0.0.1")
            appendLine("  udp: 'udp'")
            appendLine("mapdns:")
            appendLine("  address: 172.19.0.2")
            appendLine("  port: 53")
            appendLine("  network: 198.18.0.0")
            appendLine("  netmask: 255.254.0.0")
            appendLine("  cache-size: 10000")
            appendLine("misc:")
            appendLine("  log-level: warn")
        }
        repo.tunnelConfigFile.writeText(tunnelYaml)

        LogStore.info("Config", "Compilado ${srcFile.name} -> runtime_config.yaml")
        return repo.runtimeConfigFile
    }

    private fun createYaml(): Yaml {
        val dumper = DumperOptions().apply {
            defaultFlowStyle = DumperOptions.FlowStyle.BLOCK
            isPrettyFlow = true
            indent = 2
            indicatorIndent = 0
            isAllowUnicode = true
        }
        val loader = LoaderOptions()
        return Yaml(SafeConstructor(loader), Representer(dumper), dumper, loader)
    }
}
