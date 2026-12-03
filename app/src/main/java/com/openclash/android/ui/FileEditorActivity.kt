package com.openclash.android.ui

import android.app.AlertDialog
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.openclash.android.OpenClashApp
import com.openclash.android.core.ConfigCompiler
import com.openclash.android.core.MihomoProcess
import com.openclash.android.databinding.ActivityFileEditorBinding
import com.openclash.android.service.OpenClashVpnService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class FileEditorActivity : AppCompatActivity() {

    private lateinit var binding: ActivityFileEditorBinding
    private lateinit var targetFile: File

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityFileEditorBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val path = intent.getStringExtra(EXTRA_FILE_PATH)
        if (path.isNullOrBlank()) {
            finish()
            return
        }
        targetFile = File(path)
        binding.editorToolbar.title = targetFile.name
        binding.editorToolbar.subtitle = targetFile.parentFile?.name ?: "openclash"
        binding.editorToolbar.setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material)
        binding.editorToolbar.setNavigationOnClickListener { finish() }

        if (targetFile.exists()) {
            binding.etContent.setText(targetFile.readText())
        }

        binding.btnSave.setOnClickListener {
            saveFile()
        }

        binding.btnSaveRestart.setOnClickListener {
            saveFile()
            if (OpenClashVpnService.state.value.running) {
                OpenClashVpnService.restart(this)
                Toast.makeText(this, "Guardado y reiniciando núcleo...", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "Archivo guardado", Toast.LENGTH_SHORT).show()
            }
        }

        binding.btnValidate.setOnClickListener {
            val app = OpenClashApp.instance
            val tempFile = File(cacheDir, "validate_tmp.yaml")
            tempFile.writeText(binding.etContent.text.toString())
            lifecycleScope.launch(Dispatchers.IO) {
                val fileToCheck = if (targetFile.parentFile?.name == "config") {
                    tempFile
                } else {
                    ConfigCompiler.compile(app.repo, app.settings)
                }
                val (ok, output) = MihomoProcess(this@FileEditorActivity, app.repo).testConfig(fileToCheck)
                tempFile.delete()
                withContext(Dispatchers.Main) {
                    AlertDialog.Builder(this@FileEditorActivity)
                        .setTitle(if (ok) "Validación Exitosa" else "Error de Validación")
                        .setMessage(output)
                        .setPositiveButton("OK", null)
                        .show()
                }
            }
        }
    }

    private fun saveFile() {
        targetFile.parentFile?.mkdirs()
        targetFile.writeText(binding.etContent.text.toString())
        Toast.makeText(this, "Guardado: ${targetFile.name}", Toast.LENGTH_SHORT).show()
    }

    companion object {
        const val EXTRA_FILE_PATH = "file_path"
    }
}
