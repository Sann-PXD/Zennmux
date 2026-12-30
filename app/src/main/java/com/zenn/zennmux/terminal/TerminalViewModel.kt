package com.zenn.zennmux.terminal

import android.app.Application
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

internal class TerminalTab(
    val id: String = UUID.randomUUID().toString(),
    val label: String,
) {
    val outputLock = Any()
    val pendingOutput = StringBuilder()
    var outputFlushPosted = false
    var output by mutableStateOf("")
    var isRunning by mutableStateOf(true)
    var session: TerminalSession? = null
}

internal class TerminalViewModel(application: Application) : AndroidViewModel(application) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val installer = BootstrapInstaller(application.filesDir)
    val tabs = mutableStateListOf<TerminalTab>()
    var selectedTabId by mutableStateOf("")
        private set
    var bootstrapProgress by mutableStateOf<BootstrapProgress?>(null)
        private set
    var bootstrapError by mutableStateOf<String?>(null)
        private set
    var bootstrapInstalled by mutableStateOf(installer.isInstalled())
        private set
    var extraKeysVisible by mutableStateOf(true)

    init {
        openTab()
        if (!bootstrapInstalled) installBootstrap()
    }

    val selectedTab: TerminalTab?
        get() = tabs.firstOrNull { it.id == selectedTabId }

    fun openTab() {
        val tab = TerminalTab(label = "shell ${tabs.size + 1}")
        tabs += tab
        selectedTabId = tab.id
        startSession(tab)
    }

    fun selectTab(id: String) {
        if (tabs.any { it.id == id }) selectedTabId = id
    }

    fun closeTab(id: String) {
        val index = tabs.indexOfFirst { it.id == id }
        if (index < 0) return
        tabs[index].session?.close()
        tabs.removeAt(index)
        if (selectedTabId == id) {
            if (tabs.isEmpty()) openTab()
            else selectedTabId = tabs[index.coerceAtMost(tabs.lastIndex)].id
        }
    }

    fun sendCommand(command: String) {
        val tab = selectedTab ?: return
        tab.output = appendOutput(tab.output, "$command\n")
        try {
            tab.session?.send("$command\n")
        } catch (exception: Exception) {
            tab.output = appendOutput(tab.output, "[write error] ${exception.message}\n")
        }
    }

    fun sendKey(key: String) {
        val tab = selectedTab ?: return
        val value = when (key) {
            "ESC" -> "\u001b"
            "CTRL" -> "\u0001"
            "ALT" -> "\u001b"
            "TAB" -> "\t"
            "↑" -> "\u001b[A"
            "↓" -> "\u001b[B"
            "→" -> "\u001b[C"
            "←" -> "\u001b[D"
            "HOME" -> "\u001b[H"
            "END" -> "\u001b[F"
            else -> key
        }
        try {
            tab.session?.send(value)
        } catch (exception: Exception) {
            tab.output = appendOutput(tab.output, "\n[write error] ${exception.message}\n")
        }
    }

    fun clearOutput() {
        selectedTab?.output = ""
    }

    fun installBootstrap() {
        if (bootstrapProgress != null) return
        bootstrapError = null
        bootstrapProgress = BootstrapProgress(0, "Menyiapkan…")
        viewModelScope.launch(Dispatchers.IO) {
            try {
                installer.install { progress ->
                    mainHandler.post { bootstrapProgress = progress }
                }
                mainHandler.post {
                    bootstrapInstalled = true
                    bootstrapProgress = null
                    tabs.forEach { tab ->
                        tab.session?.close()
                        tab.output = ""
                        startSession(tab)
                    }
                }
            } catch (exception: Exception) {
                mainHandler.post {
                    bootstrapProgress = null
                    bootstrapError = exception.message ?: "Bootstrap gagal"
                }
            }
        }
    }

    fun toggleExtraKeys() {
        extraKeysVisible = !extraKeysVisible
    }

    private fun startSession(tab: TerminalTab) {
        val session = TerminalSession(
            getApplication(),
            onOutput = { chunk ->
                synchronized(tab.outputLock) {
                    tab.pendingOutput.append(chunk)
                    if (!tab.outputFlushPosted) {
                        tab.outputFlushPosted = true
                        mainHandler.postDelayed({ flushOutput(tab) }, OUTPUT_BATCH_MILLIS)
                    }
                }
            },
            onExit = {
                mainHandler.post {
                    flushOutput(tab)
                    tab.isRunning = false
                }
            },
        )
        tab.session = session
        viewModelScope.launch(Dispatchers.IO) {
            try {
                session.start()
            } catch (exception: Exception) {
                mainHandler.post {
                    tab.isRunning = false
                    tab.output = appendOutput(tab.output, "[shell error] ${exception.message}\n")
                }
            }
        }
    }

    override fun onCleared() {
        tabs.forEach { it.session?.close() }
        super.onCleared()
    }

    private fun appendOutput(current: String, addition: String): String {
        val combined = current + addition
        return if (combined.length > MAX_OUTPUT_CHARS) {
            combined.takeLast(MAX_OUTPUT_CHARS)
        } else {
            combined
        }
    }

    private fun flushOutput(tab: TerminalTab) {
        val chunk = synchronized(tab.outputLock) {
            val text = tab.pendingOutput.toString()
            tab.pendingOutput.setLength(0)
            tab.outputFlushPosted = false
            text
        }
        if (chunk.isNotEmpty()) tab.output = appendOutput(tab.output, chunk)
    }

    private companion object {
        const val MAX_OUTPUT_CHARS = 200_000
        const val OUTPUT_BATCH_MILLIS = 16L
    }
}
