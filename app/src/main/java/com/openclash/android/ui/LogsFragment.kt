package com.openclash.android.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.openclash.android.core.LogEntry
import com.openclash.android.core.LogStore
import com.openclash.android.databinding.FragmentLogsBinding
import kotlinx.coroutines.launch

class LogsFragment : Fragment() {

    private var _binding: FragmentLogsBinding? = null
    private val binding get() = _binding!!
    private val filters = listOf("ALL", "INFO", "WARN", "ERROR")
    private var selectedFilter = "ALL"
    private var lastEntries: List<LogEntry> = emptyList()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentLogsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.spinnerLogFilter.adapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_spinner_dropdown_item,
            filters
        )
        binding.spinnerLogFilter.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, pos: Int, id: Long) {
                selectedFilter = filters[pos]
                renderLogs(lastEntries)
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        binding.btnClearLogs.setOnClickListener {
            LogStore.clear()
        }

        binding.btnCopyLogs.setOnClickListener {
            val cm = requireContext().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("OpenClash Logs", binding.tvLogs.text))
            Toast.makeText(requireContext(), "Logs copiados", Toast.LENGTH_SHORT).show()
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                LogStore.logs.collect { entries ->
                    lastEntries = entries
                    renderLogs(entries)
                }
            }
        }
    }

    private fun renderLogs(entries: List<LogEntry>) {
        val filtered = if (selectedFilter == "ALL") {
            entries
        } else {
            entries.filter { it.level == selectedFilter }
        }
        val text = filtered.joinToString("\n") { "[${it.timestamp}][${it.level}][${it.source}] ${it.message}" }
        binding.tvLogs.text = text
        binding.scrollLogs.post {
            _binding?.scrollLogs?.fullScroll(View.FOCUS_DOWN)
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
