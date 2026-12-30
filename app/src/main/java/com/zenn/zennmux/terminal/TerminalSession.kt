package com.zenn.zennmux.terminal

import android.content.Context
import java.io.BufferedWriter
import java.io.File
import java.io.OutputStreamWriter
import java.util.concurrent.atomic.AtomicBoolean

internal class TerminalSession(
    context: Context,
    private val onOutput: (String) -> Unit,
    private val onExit: () -> Unit,
) {
    private val filesDir = context.filesDir
    private val home = File(filesDir, "home").apply { mkdirs() }
    private val closed = AtomicBoolean(false)
    private var writer: BufferedWriter? = null
    private var process: Process? = null

    fun start() {
        check(!closed.get()) { "Session has already been closed" }
        val prefix = File(filesDir, "usr")
        val bash = File(prefix, "bin/bash")
        val executable = if (bash.canExecute()) bash.absolutePath else "/system/bin/sh"
        val environment = mapOf(
            "HOME" to home.absolutePath,
            "PREFIX" to prefix.absolutePath,
            "TMPDIR" to File(filesDir, "tmp").apply { mkdirs() }.absolutePath,
            "PATH" to "${prefix.absolutePath}/bin:/system/bin:/system/xbin",
            "LD_LIBRARY_PATH" to "${prefix.absolutePath}/lib",
            "LANG" to "en_US.UTF-8",
            "TERM" to "xterm-256color",
            "SHELL" to executable,
        )
        val started = ProcessBuilder(executable)
            .directory(home)
            .redirectErrorStream(true)
            .apply { environment().putAll(environment) }
            .start()
        if (closed.get()) {
            started.destroy()
            return
        }
        process = started
        writer = BufferedWriter(OutputStreamWriter(started.outputStream, Charsets.UTF_8))
        Thread({
            val reader = started.inputStream.bufferedReader(Charsets.UTF_8)
            val buffer = CharArray(2048)
            try {
                while (!closed.get()) {
                    val count = reader.read(buffer)
                    if (count < 0) break
                    onOutput(String(buffer, 0, count))
                }
            } catch (exception: Exception) {
                if (!closed.get()) onOutput("\n[terminal] ${exception.message ?: "read error"}\n")
            } finally {
                runCatching { reader.close() }
                onExit()
            }
        }, "zennmux-terminal-output").apply {
            isDaemon = true
            start()
        }
    }

    @Synchronized
    fun send(text: String) {
        val activeWriter = writer ?: return
        activeWriter.write(text)
        activeWriter.flush()
    }

    fun close() {
        if (!closed.compareAndSet(false, true)) return
        runCatching { writer?.close() }
        process?.destroy()
        process = null
    }
}
