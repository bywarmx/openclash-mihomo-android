package com.openclash.android.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.openclash.android.OpenClashApp
import com.openclash.android.R
import com.openclash.android.databinding.ActivityMainBinding
import com.openclash.android.service.OpenClashVpnService

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val fragments = mutableMapOf<Int, Fragment>()
    private var activeTabId: Int = R.id.nav_status

    private val vpnPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            OpenClashVpnService.start(this)
        }
    }

    private val notifPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ -> }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        requestNotificationPermissionIfNeeded()

        if (savedInstanceState == null) {
            switchTab(R.id.nav_status)
        } else {
            activeTabId = savedInstanceState.getInt("active_tab", R.id.nav_status)
        }

        binding.bottomNav.setOnItemSelectedListener { item ->
            switchTab(item.itemId)
            true
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt("active_tab", activeTabId)
        super.onSaveInstanceState(outState)
    }

    fun startOpenClashRequested() {
        val settings = OpenClashApp.instance.settings
        if (settings.operationMode == "vpn") {
            val prepIntent: Intent? = VpnService.prepare(this)
            if (prepIntent != null) {
                vpnPermissionLauncher.launch(prepIntent)
                return
            }
        }
        OpenClashVpnService.start(this)
    }

    private fun switchTab(tabId: Int) {
        activeTabId = tabId
        val tag = "tab_$tabId"
        val fm = supportFragmentManager
        val tx = fm.beginTransaction()

        for (existing in fm.fragments) {
            if (existing.isVisible) {
                tx.hide(existing)
            }
        }

        var target = fm.findFragmentByTag(tag)
        if (target == null) {
            target = createFragment(tabId)
            fragments[tabId] = target
            tx.add(R.id.fragmentContainer, target, tag)
        } else {
            tx.show(target)
        }
        tx.commit()
    }

    private fun createFragment(tabId: Int): Fragment {
        return when (tabId) {
            R.id.nav_status -> StatusFragment()
            R.id.nav_dashboard -> DashboardFragment()
            R.id.nav_files -> FilesFragment()
            R.id.nav_settings -> SettingsFragment()
            R.id.nav_logs -> LogsFragment()
            else -> StatusFragment()
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}
