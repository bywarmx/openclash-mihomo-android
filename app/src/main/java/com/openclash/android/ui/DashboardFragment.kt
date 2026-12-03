package com.openclash.android.ui

import android.annotation.SuppressLint
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.webkit.ServiceWorkerClient
import android.webkit.ServiceWorkerController
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.fragment.app.Fragment
import java.io.ByteArrayInputStream
import com.openclash.android.OpenClashApp
import com.openclash.android.R
import com.openclash.android.databinding.FragmentDashboardBinding

class DashboardFragment : Fragment() {

    private var _binding: FragmentDashboardBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentDashboardBinding.inflate(inflater, container, false)
        return binding.root
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        runCatching {
            val swCtrl = ServiceWorkerController.getInstance()
            swCtrl.serviceWorkerWebSettings.blockNetworkLoads = true
            swCtrl.setServiceWorkerClient(object : ServiceWorkerClient() {
                override fun shouldInterceptRequest(request: WebResourceRequest?): WebResourceResponse {
                    return WebResourceResponse("text/plain", "utf-8", 404, "Disabled", emptyMap(), ByteArrayInputStream(ByteArray(0)))
                }
            })
        }

        binding.webDashboard.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            cacheMode = WebSettings.LOAD_NO_CACHE
            allowFileAccess = true
            mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
        }
        binding.webDashboard.webViewClient = WebViewClient()
        binding.webDashboard.webChromeClient = WebChromeClient()

        val settings = OpenClashApp.instance.settings
        val initialBtn = when (settings.defaultDashboard) {
            "metacubexd" -> R.id.btnDashMeta
            "zashboard" -> R.id.btnDashZash
            else -> R.id.btnDashYacd
        }
        binding.toggleDash.check(initialBtn)

        binding.toggleDash.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            val dash = when (checkedId) {
                R.id.btnDashMeta -> "metacubexd"
                R.id.btnDashZash -> "zashboard"
                else -> "yacd"
            }
            if (settings.defaultDashboard != dash) {
                settings.defaultDashboard = dash
                loadDashboard()
            }
        }

        binding.btnReloadWeb.setOnClickListener {
            loadDashboard()
        }

        loadDashboard()
    }

    private fun loadDashboard() {
        val s = OpenClashApp.instance.settings
        val secretParam = Uri.encode(s.secret)
        val dash = s.defaultDashboard.let {
            if (it in listOf("yacd", "metacubexd", "zashboard")) it else "yacd"
        }
        val url = when (dash) {
            "metacubexd" -> "http://127.0.0.1:${s.dashboardPort}/metacubexd/#/setup?hostname=127.0.0.1&port=${s.controllerPort}&secret=$secretParam&http=true"
            "zashboard" -> "http://127.0.0.1:${s.dashboardPort}/zashboard/#/setup?hostname=127.0.0.1&port=${s.controllerPort}&secret=$secretParam&http=true"
            else -> "http://127.0.0.1:${s.dashboardPort}/yacd/?hostname=127.0.0.1&port=${s.controllerPort}&secret=$secretParam&http=true"
        }
        binding.webDashboard.clearCache(true)
        binding.webDashboard.evaluateJavascript(
            "if('serviceWorker' in navigator){navigator.serviceWorker.getRegistrations().then(rs=>rs.forEach(r=>r.unregister()));}" +
                "if(window.caches){caches.keys().then(ks=>ks.forEach(k=>caches.delete(k)));}",
            null
        )
        binding.webDashboard.loadUrl(url)
    }

    override fun onDestroyView() {
        binding.webDashboard.destroy()
        super.onDestroyView()
        _binding = null
    }
}
