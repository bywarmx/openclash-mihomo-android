package com.openclash.android.core

import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class LogEntry(
    val timestamp: String,
    val level: String,
    val source: String,
    val message: String
)

object LogStore {
    private const val MAX_ENTRIES = 1500
    private val buffer = ArrayDeque<LogEntry>(MAX_ENTRIES)
    private val dateFmt = SimpleDateFormat("HH:mm:ss", Locale.US)

    private val _logs = MutableStateFlow<List<LogEntry>>(emptyList())
    val logs: StateFlow<List<LogEntry>> = _logs.asStateFlow()

    @Synchronized
    fun append(level: String, source: String, message: String) {
        if (message.isBlank()) return
        val lvl = level.uppercase(Locale.US)
        val trimmed = message.trimEnd()
        when (lvl) {
            "ERROR" -> Log.e("OpenClash", "[$source] $trimmed")
            "WARN" -> Log.w("OpenClash", "[$source] $trimmed")
            else -> Log.i("OpenClash", "[$source] $trimmed")
        }
        val ts = dateFmt.format(Date())
        if (buffer.size >= MAX_ENTRIES) {
            buffer.removeFirst()
        }
        buffer.addLast(LogEntry(ts, lvl, source, trimmed))
        _logs.value = buffer.toList()
    }

    fun info(source: String, msg: String) = append("INFO", source, msg)
    fun warn(source: String, msg: String) = append("WARN", source, msg)
    fun error(source: String, msg: String) = append("ERROR", source, msg)

    @Synchronized
    fun clear() {
        buffer.clear()
        _logs.value = emptyList()
    }
}
