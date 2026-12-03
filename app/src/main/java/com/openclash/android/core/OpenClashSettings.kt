package com.openclash.android.core

import android.content.Context
import android.content.SharedPreferences

class OpenClashSettings(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("openclash_settings", Context.MODE_PRIVATE)

    var initialized: Boolean
        get() = prefs.getBoolean("initialized", false)
        set(v) = prefs.edit().putBoolean("initialized", v).apply()

    var activeConfig: String
        get() = prefs.getString("active_config", "reyre-k.yaml") ?: "reyre-k.yaml"
        set(v) = prefs.edit().putString("active_config", v).apply()

    var httpPort: Int
        get() = prefs.getInt("http_port", 7890)
        set(v) = prefs.edit().putInt("http_port", v).apply()

    var socksPort: Int
        get() = prefs.getInt("socks_port", 7891)
        set(v) = prefs.edit().putInt("socks_port", v).apply()

    var mixedPort: Int
        get() = prefs.getInt("mixed_port", 7893)
        set(v) = prefs.edit().putInt("mixed_port", v).apply()

    var dnsPort: Int
        get() = prefs.getInt("dns_port", 7874)
        set(v) = prefs.edit().putInt("dns_port", v).apply()

    var controllerPort: Int
        get() = prefs.getInt("cn_port", 9090)
        set(v) = prefs.edit().putInt("cn_port", v).apply()

    var dashboardPort: Int
        get() = prefs.getInt("dash_port", 9091)
        set(v) = prefs.edit().putInt("dash_port", v).apply()

    var secret: String
        get() = prefs.getString("dashboard_password", "reyre") ?: "reyre"
        set(v) = prefs.edit().putString("dashboard_password", v).apply()

    var proxyMode: String
        get() = prefs.getString("proxy_mode", "rule") ?: "rule"
        set(v) = prefs.edit().putString("proxy_mode", v).apply()

    var defaultDashboard: String
        get() = prefs.getString("default_dashboard", "yacd") ?: "yacd"
        set(v) = prefs.edit().putString("default_dashboard", v).apply()

    var operationMode: String
        get() = prefs.getString("operation_mode", "vpn") ?: "vpn"
        set(v) = prefs.edit().putString("operation_mode", v).apply()

    var logLevel: String
        get() = prefs.getString("log_level", "info") ?: "info"
        set(v) = prefs.edit().putString("log_level", v).apply()

    var ipv6Enable: Boolean
        get() = prefs.getBoolean("ipv6_enable", false)
        set(v) = prefs.edit().putBoolean("ipv6_enable", v).apply()

    var enableSniffer: Boolean
        get() = prefs.getBoolean("enable_meta_sniffer", true)
        set(v) = prefs.edit().putBoolean("enable_meta_sniffer", v).apply()

    var enableUnifiedDelay: Boolean
        get() = prefs.getBoolean("enable_unified_delay", true)
        set(v) = prefs.edit().putBoolean("enable_unified_delay", v).apply()

    var enableTcpConcurrent: Boolean
        get() = prefs.getBoolean("enable_tcp_concurrent", true)
        set(v) = prefs.edit().putBoolean("enable_tcp_concurrent", v).apply()

    var enableCustomDns: Boolean
        get() = prefs.getBoolean("enable_custom_dns", true)
        set(v) = prefs.edit().putBoolean("enable_custom_dns", v).apply()

    var allowLan: Boolean
        get() = prefs.getBoolean("intranet_allowed", false)
        set(v) = prefs.edit().putBoolean("intranet_allowed", v).apply()
}
