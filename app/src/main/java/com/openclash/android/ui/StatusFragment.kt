package com.openclash.android.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.openclash.android.OpenClashApp
import com.openclash.android.R
import com.openclash.android.core.ClashApiClient
import com.openclash.android.core.ConfigCompiler
import com.openclash.android.core.MihomoProcess
import com.openclash.android.databinding.FragmentStatusBinding
import com.openclash.android.service.OpenClashVpnService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

class StatusFragment : Fragment() {

    private var _binding: FragmentStatusBinding? = null
    private val binding get() = _binding!!
    private var suppressSpinnerEvent = false
    private var resolvedCoreVersion: String = "Mihomo"

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentStatusBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val app = OpenClashApp.instance
        val settings = app.settings

        setupModeToggle()
        refreshPortsAndBadge()
        viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
            val ver = MihomoProcess(requireContext(), app.repo).getVersion()
            withContext(Dispatchers.Main) {
                if (_binding != null) {
                    resolvedCoreVersion = ver
                    if (!OpenClashVpnService.state.value.running) {
                        binding.tvCoreVersion.text = ver
                    }
                    refreshPortsAndBadge()
                }
            }
        }

        binding.btnToggleVpn.setOnClickListener {
            if (OpenClashVpnService.state.value.running) {
                OpenClashVpnService.stop(requireContext())
            } else {
                (activity as? MainActivity)?.startOpenClashRequested()
            }
        }

        binding.btnRestart.setOnClickListener {
            if (OpenClashVpnService.state.value.running) {
                OpenClashVpnService.restart(requireContext())
                Toast.makeText(requireContext(), "Reiniciando OpenClash...", Toast.LENGTH_SHORT).show()
            } else {
                (activity as? MainActivity)?.startOpenClashRequested()
            }
        }

        binding.btnFlushFakeIp.setOnClickListener {
            viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
                val ok = ClashApiClient.flushFakeIp(settings)
                withContext(Dispatchers.Main) {
                    Toast.makeText(
                        requireContext(),
                        if (ok) "Caché Fake-IP limpiada" else "API no disponible (inicia el núcleo primero)",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }

        binding.btnVerifyConfig.setOnClickListener {
            viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
                val compiled = ConfigCompiler.compile(app.repo, settings)
                val (ok, msg) = MihomoProcess(requireContext(), app.repo).testConfig(compiled)
                withContext(Dispatchers.Main) {
                    android.app.AlertDialog.Builder(requireContext())
                        .setTitle(if (ok) "YAML válido" else "Error en configuración")
                        .setMessage(msg)
                        .setPositiveButton("OK", null)
                        .show()
                }
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                OpenClashVpnService.state.collect { snap ->
                    if (snap.running) {
                        binding.tvServiceStatus.text = "Conectado"
                        binding.tvServiceStatus.setTextColor(ContextCompat.getColor(requireContext(), R.color.oc_accent))
                        binding.btnToggleVpn.text = "Detener OpenClash"
                        binding.btnToggleVpn.setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.oc_danger))
                        if (snap.coreVersion.isNotBlank()) resolvedCoreVersion = snap.coreVersion
                        binding.tvCoreVersion.text = resolvedCoreVersion
                    } else {
                        binding.tvServiceStatus.text = "Detenido"
                        binding.tvServiceStatus.setTextColor(ContextCompat.getColor(requireContext(), R.color.oc_text_primary))
                        binding.btnToggleVpn.text = "Iniciar OpenClash"
                        binding.btnToggleVpn.setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.oc_primary))
                        binding.tvCoreVersion.text = resolvedCoreVersion
                    }
                    binding.tvTraffic.text = "↑ ${formatBytes(snap.txBytes)}   ↓ ${formatBytes(snap.rxBytes)}"
                    refreshPortsAndBadge()
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshConfigSpinner()
        refreshPortsAndBadge()
    }

    override fun onHiddenChanged(hidden: Boolean) {
        super.onHiddenChanged(hidden)
        if (!hidden) {
            refreshConfigSpinner()
            refreshPortsAndBadge()
        }
    }

    private fun refreshPortsAndBadge() {
        val app = OpenClashApp.instance
        val s = app.settings
        val snap = OpenClashVpnService.state.value
        val abi = android.os.Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a"
        val rawVer = snap.coreVersion.takeIf { snap.running && it.isNotBlank() } ?: resolvedCoreVersion
        val shortVer = Regex("""v\d+\.\d+\.\d+""").find(rawVer)?.value
        val coreLabel = if (shortVer != null) "Mihomo $shortVer" else rawVer.substringBefore(" android").trim()
        val hasGeo = java.io.File(app.repo.rootDir, "GeoSite.dat").exists() &&
            java.io.File(app.repo.rootDir, "Country.mmdb").exists()

        val shortAbi = abi.substringBefore("-")
        binding.tvOpBadge.text = if (s.operationMode == "vpn") "VPN TUN" else "SOLO PROXY"
        binding.tvPortsInfo.text = "HTTP: ${s.httpPort} | SOCKS: ${s.socksPort} | Mixed: ${s.mixedPort}\nDNS: ${s.dnsPort} | API: 127.0.0.1:${s.controllerPort} | WebUI: ${s.dashboardPort}"
        binding.tvCoreEngineVal.text = coreLabel
        binding.tvCoreTunVal.text = if (s.operationMode == "vpn") "hev-tun · $shortAbi" else "Proxy · $shortAbi"
        binding.tvCoreDnsVal.text = "Fake-IP · Sniffer ${if (s.enableSniffer) "ON" else "OFF"}"
        binding.tvCoreProtoVal.text = if (hasGeo) "VLESS · Geo OK" else "VLESS · Trojan"
    }

    private fun refreshConfigSpinner() {
        val app = OpenClashApp.instance
        val configs = app.repo.listConfigs().map { it.name }
        if (configs.isEmpty()) return

        suppressSpinnerEvent = true
        val adapter = ArrayAdapter(requireContext(), android.R.layout.simple_spinner_item, configs)
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        binding.spinnerConfig.adapter = adapter
        val idx = configs.indexOf(app.settings.activeConfig).coerceAtLeast(0)
        binding.spinnerConfig.setSelection(idx, false)
        suppressSpinnerEvent = false

        binding.spinnerConfig.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (suppressSpinnerEvent) return
                val selected = configs[position]
                if (app.settings.activeConfig != selected) {
                    app.settings.activeConfig = selected
                    Toast.makeText(requireContext(), "Perfil activo: $selected", Toast.LENGTH_SHORT).show()
                    if (OpenClashVpnService.state.value.running) {
                        OpenClashVpnService.restart(requireContext())
                    }
                }
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
    }

    private fun setupModeToggle() {
        val settings = OpenClashApp.instance.settings
        val checkedId = when (settings.proxyMode.lowercase(Locale.US)) {
            "global" -> R.id.btnModeGlobal
            "direct" -> R.id.btnModeDirect
            else -> R.id.btnModeRule
        }
        binding.toggleMode.check(checkedId)
        binding.toggleMode.addOnButtonCheckedListener { _, btnId, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            val mode = when (btnId) {
                R.id.btnModeGlobal -> "global"
                R.id.btnModeDirect -> "direct"
                else -> "rule"
            }
            if (settings.proxyMode != mode) {
                settings.proxyMode = mode
                if (OpenClashVpnService.state.value.running) {
                    viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
                        ClashApiClient.patchMode(settings, mode)
                    }
                }
            }
        }
    }

    private fun formatBytes(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024.0) return String.format(Locale.US, "%.2f MB", mb)
        return String.format(Locale.US, "%.2f GB", mb / 1024.0)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
