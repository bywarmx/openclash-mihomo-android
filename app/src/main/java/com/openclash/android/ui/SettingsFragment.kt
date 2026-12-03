package com.openclash.android.ui

import android.app.AlertDialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.fragment.app.Fragment
import com.openclash.android.OpenClashApp
import com.openclash.android.databinding.FragmentSettingsBinding
import com.openclash.android.service.OpenClashVpnService

class SettingsFragment : Fragment() {

    private var _binding: FragmentSettingsBinding? = null
    private val binding get() = _binding!!

    private val opModes = listOf("vpn" to "VPN TUN + Mihomo", "proxy_only" to "Solo Proxy Local")
    private val dashboards = listOf("yacd", "metacubexd", "zashboard")
    private val logLevels = listOf("info", "warning", "error", "debug", "silent")

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentSettingsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.spinnerOpMode.adapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_spinner_dropdown_item,
            opModes.map { it.second }
        )
        binding.spinnerDefaultDash.adapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_spinner_dropdown_item,
            dashboards
        )
        binding.spinnerLogLevel.adapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_spinner_dropdown_item,
            logLevels
        )

        loadFields()

        binding.btnSaveSettings.setOnClickListener {
            saveFields()
        }

        binding.btnResetIpk.setOnClickListener {
            AlertDialog.Builder(requireContext())
                .setTitle("Restaurar IPK 0.47.110")
                .setMessage("Esto sobrescribirá configs, rule_provider y proxy_provider con los archivos originales del paquete .ipk.")
                .setPositiveButton("Restaurar") { _, _ ->
                    OpenClashApp.instance.repo.ensureInitialized(forceReset = true)
                    Toast.makeText(requireContext(), "Archivos del IPK restaurados", Toast.LENGTH_SHORT).show()
                }
                .setNegativeButton("Cancelar", null)
                .show()
        }
    }

    private fun loadFields() {
        val s = OpenClashApp.instance.settings
        binding.spinnerOpMode.setSelection(opModes.indexOfFirst { it.first == s.operationMode }.coerceAtLeast(0))
        binding.spinnerDefaultDash.setSelection(dashboards.indexOf(s.defaultDashboard).coerceAtLeast(0))
        binding.spinnerLogLevel.setSelection(logLevels.indexOf(s.logLevel).coerceAtLeast(0))

        binding.etSecret.setText(s.secret)
        binding.etHttpPort.setText(s.httpPort.toString())
        binding.etSocksPort.setText(s.socksPort.toString())
        binding.etMixedPort.setText(s.mixedPort.toString())
        binding.etDnsPort.setText(s.dnsPort.toString())
        binding.etControllerPort.setText(s.controllerPort.toString())
        binding.etDashPort.setText(s.dashboardPort.toString())

        binding.swSniffer.isChecked = s.enableSniffer
        binding.swCustomDns.isChecked = s.enableCustomDns
        binding.swUnifiedDelay.isChecked = s.enableUnifiedDelay
        binding.swTcpConcurrent.isChecked = s.enableTcpConcurrent
        binding.swIpv6.isChecked = s.ipv6Enable
        binding.swAllowLan.isChecked = s.allowLan
    }

    private fun saveFields() {
        val app = OpenClashApp.instance
        val s = app.settings

        s.operationMode = opModes.getOrElse(binding.spinnerOpMode.selectedItemPosition) { opModes.first() }.first
        s.defaultDashboard = dashboards.getOrElse(binding.spinnerDefaultDash.selectedItemPosition) { "yacd" }
        s.logLevel = logLevels.getOrElse(binding.spinnerLogLevel.selectedItemPosition) { "info" }
        s.secret = binding.etSecret.text?.toString()?.trim().orEmpty()

        s.httpPort = binding.etHttpPort.text?.toString()?.toIntOrNull() ?: 7890
        s.socksPort = binding.etSocksPort.text?.toString()?.toIntOrNull() ?: 7891
        s.mixedPort = binding.etMixedPort.text?.toString()?.toIntOrNull() ?: 7893
        s.dnsPort = binding.etDnsPort.text?.toString()?.toIntOrNull() ?: 7874
        s.controllerPort = binding.etControllerPort.text?.toString()?.toIntOrNull() ?: 9090
        val newDashPort = binding.etDashPort.text?.toString()?.toIntOrNull() ?: 9091
        val dashPortChanged = newDashPort != s.dashboardPort
        s.dashboardPort = newDashPort

        s.enableSniffer = binding.swSniffer.isChecked
        s.enableCustomDns = binding.swCustomDns.isChecked
        s.enableUnifiedDelay = binding.swUnifiedDelay.isChecked
        s.enableTcpConcurrent = binding.swTcpConcurrent.isChecked
        s.ipv6Enable = binding.swIpv6.isChecked
        s.allowLan = binding.swAllowLan.isChecked

        if (dashPortChanged) {
            app.dashboardServer.stop()
            app.dashboardServer.start()
        }

        if (OpenClashVpnService.state.value.running) {
            OpenClashVpnService.restart(requireContext())
            Toast.makeText(requireContext(), "Ajustes guardados. Reiniciando núcleo...", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(requireContext(), "Ajustes guardados", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
