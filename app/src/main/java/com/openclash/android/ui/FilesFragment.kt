package com.openclash.android.ui

import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.openclash.android.OpenClashApp
import com.openclash.android.R
import com.openclash.android.databinding.FragmentFilesBinding
import com.openclash.android.databinding.ItemOcFileBinding
import com.openclash.android.service.OpenClashVpnService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

class FilesFragment : Fragment() {

    private var _binding: FragmentFilesBinding? = null
    private val binding get() = _binding!!
    private var currentCategory = "config"
    private lateinit var adapter: FileListAdapter

    private val importLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            importFromUri(uri)
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentFilesBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        adapter = FileListAdapter(
            onActivate = { file ->
                OpenClashApp.instance.settings.activeConfig = file.name
                Toast.makeText(requireContext(), "Perfil activo: ${file.name}", Toast.LENGTH_SHORT).show()
                if (OpenClashVpnService.state.value.running) {
                    OpenClashVpnService.restart(requireContext())
                }
                refreshList()
            },
            onEdit = { file ->
                startActivity(
                    Intent(requireContext(), FileEditorActivity::class.java)
                        .putExtra(FileEditorActivity.EXTRA_FILE_PATH, file.absolutePath)
                )
            },
            onDelete = { file ->
                AlertDialog.Builder(requireContext())
                    .setTitle("Eliminar ${file.name}")
                    .setMessage("¿Deseas eliminar este archivo?")
                    .setPositiveButton("Eliminar") { _, _ ->
                        file.delete()
                        refreshList()
                    }
                    .setNegativeButton("Cancelar", null)
                    .show()
            }
        )

        binding.recyclerFiles.layoutManager = LinearLayoutManager(requireContext())
        binding.recyclerFiles.adapter = adapter

        binding.chipGroupCat.setOnCheckedStateChangeListener { _, checkedIds ->
            val id = checkedIds.firstOrNull() ?: R.id.chipConfig
            currentCategory = when (id) {
                R.id.chipProxyProvider -> "proxy_provider"
                R.id.chipRuleProvider -> "rule_provider"
                R.id.chipCustom -> "custom"
                else -> "config"
            }
            refreshList()
        }

        binding.btnNewFile.setOnClickListener { promptNewFile() }
        binding.btnImportFile.setOnClickListener { importLauncher.launch(arrayOf("*/*")) }
        binding.btnSubUrl.setOnClickListener { promptSubscriptionDownload() }

        refreshList()
    }

    override fun onResume() {
        super.onResume()
        refreshList()
    }

    private fun targetDir(): File {
        val repo = OpenClashApp.instance.repo
        return when (currentCategory) {
            "proxy_provider" -> repo.proxyProviderDir
            "rule_provider" -> repo.ruleProviderDir
            "custom" -> repo.customDir
            else -> repo.configDir
        }
    }

    private fun refreshList() {
        val repo = OpenClashApp.instance.repo
        val activeName = OpenClashApp.instance.settings.activeConfig
        val files = repo.listFilesInCategory(currentCategory)
        adapter.submit(files, currentCategory == "config", activeName)
    }

    private fun promptNewFile() {
        val et = EditText(requireContext()).apply {
            hint = if (currentCategory == "config") "mi-perfil.yaml" else "archivo.yaml"
        }
        AlertDialog.Builder(requireContext())
            .setTitle("Nuevo archivo en $currentCategory")
            .setView(et)
            .setPositiveButton("Crear") { _, _ ->
                val name = et.text.toString().trim()
                if (name.isEmpty()) return@setPositiveButton
                val dest = File(targetDir(), name)
                dest.parentFile?.mkdirs()
                if (!dest.exists()) {
                    dest.writeText("# $name\n")
                }
                refreshList()
                startActivity(
                    Intent(requireContext(), FileEditorActivity::class.java)
                        .putExtra(FileEditorActivity.EXTRA_FILE_PATH, dest.absolutePath)
                )
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun importFromUri(uri: Uri) {
        val name = queryFileName(uri) ?: "imported_${System.currentTimeMillis()}.yaml"
        val dest = File(targetDir(), name)
        try {
            requireContext().contentResolver.openInputStream(uri)?.use { input ->
                dest.outputStream().use { output -> input.copyTo(output) }
            }
            Toast.makeText(requireContext(), "Importado: $name", Toast.LENGTH_SHORT).show()
            refreshList()
        } catch (e: Exception) {
            Toast.makeText(requireContext(), "Error importando: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun queryFileName(uri: Uri): String? {
        requireContext().contentResolver.query(uri, null, null, null, null)?.use { c ->
            val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && c.moveToFirst()) return c.getString(idx)
        }
        return uri.lastPathSegment
    }

    private fun promptSubscriptionDownload() {
        val layout = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 20, 40, 10)
        }
        val etName = EditText(requireContext()).apply { hint = "Nombre (ej. sub-1.yaml)" }
        val etUrl = EditText(requireContext()).apply { hint = "https://..." }
        layout.addView(etName)
        layout.addView(etUrl)

        AlertDialog.Builder(requireContext())
            .setTitle("Descargar Suscripción")
            .setView(layout)
            .setPositiveButton("Descargar") { _, _ ->
                val rawName = etName.text.toString().trim().ifEmpty { "sub-${System.currentTimeMillis()}.yaml" }
                val fileName = if (rawName.endsWith(".yaml") || rawName.endsWith(".yml")) rawName else "$rawName.yaml"
                val urlStr = etUrl.text.toString().trim()
                if (!urlStr.startsWith("http")) {
                    Toast.makeText(requireContext(), "URL inválida", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
                    val result = runCatching {
                        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                            connectTimeout = 10000
                            readTimeout = 15000
                            setRequestProperty("User-Agent", "ClashMetaForAndroid/2.11.0 OpenClash/0.47.110")
                        }
                        val bytes = conn.inputStream.use { it.readBytes() }
                        conn.disconnect()
                        val dest = File(targetDir(), fileName)
                        dest.parentFile?.mkdirs()
                        dest.writeBytes(bytes)
                        fileName
                    }
                    withContext(Dispatchers.Main) {
                        result.onSuccess {
                            Toast.makeText(requireContext(), "Descargado: $it", Toast.LENGTH_SHORT).show()
                            refreshList()
                        }.onFailure {
                            Toast.makeText(requireContext(), "Error: ${it.message}", Toast.LENGTH_LONG).show()
                        }
                    }
                }
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private class FileListAdapter(
        private val onActivate: (File) -> Unit,
        private val onEdit: (File) -> Unit,
        private val onDelete: (File) -> Unit
    ) : RecyclerView.Adapter<FileListAdapter.VH>() {

        private var items: List<File> = emptyList()
        private var isConfigCategory: Boolean = true
        private var activeName: String = ""

        fun submit(files: List<File>, isConfig: Boolean, active: String) {
            items = files
            isConfigCategory = isConfig
            activeName = active
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val b = ItemOcFileBinding.inflate(LayoutInflater.from(parent.context), parent, false)
            return VH(b)
        }

        override fun getItemCount(): Int = items.size

        override fun onBindViewHolder(holder: VH, position: Int) {
            val file = items[position]
            val isActive = isConfigCategory && file.name == activeName
            holder.b.tvFileName.text = if (isActive) "${file.name}  [ACTIVO]" else file.name
            holder.b.tvFileMeta.text = String.format(Locale.US, "%.1f KB", file.length() / 1024.0)
            holder.b.btnActivate.visibility = if (isConfigCategory && !isActive) View.VISIBLE else View.GONE
            holder.b.btnActivate.setOnClickListener { onActivate(file) }
            holder.b.btnEdit.setOnClickListener { onEdit(file) }
            holder.b.btnDelete.setOnClickListener { onDelete(file) }
        }

        class VH(val b: ItemOcFileBinding) : RecyclerView.ViewHolder(b.root)
    }
}
