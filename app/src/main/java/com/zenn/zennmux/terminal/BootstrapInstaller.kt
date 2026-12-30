package com.zenn.zennmux.terminal

import android.system.Os
import android.system.OsConstants
import android.util.JsonReader
import android.util.Log
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.zip.ZipInputStream

internal data class BootstrapProgress(val percent: Int, val message: String)

internal class BootstrapInstaller(private val filesDir: File) {
    private val prefix = File(filesDir, "usr")
    private val maximumArchiveBytes = 512L * 1024 * 1024

    fun isInstalled(): Boolean =
        File(prefix, "bin/bash").canExecute() && File(prefix, "bin/apt").exists()

    fun install(onProgress: (BootstrapProgress) -> Unit) {
        val archive = File(filesDir, "bootstrap.zip")
        val staging = File(filesDir, "bootstrap-staging")
        try {
            onProgress(BootstrapProgress(1, "Mencari bootstrap resmi Termux…"))
            downloadBootstrap(archive) { percent ->
                onProgress(BootstrapProgress(percent, "Mengunduh bootstrap…"))
            }
            onProgress(BootstrapProgress(76, "Memeriksa dan mengekstrak…"))
            if (staging.exists() && !staging.deleteRecursively()) {
                error("Tidak dapat membersihkan direktori staging")
            }
            if (!staging.mkdirs()) error("Tidak dapat membuat direktori staging")
            extractSafely(archive, staging) { extracted, total ->
                val percent = if (total > 0) 76 + (extracted * 18 / total).toInt() else 76
                onProgress(BootstrapProgress(percent.coerceIn(76, 94), "Mengekstrak bootstrap…"))
            }

            val stagedPrefix = File(staging, "usr")
            check(File(stagedPrefix, "bin/bash").exists()) { "Bootstrap tidak berisi bash" }
            check(File(stagedPrefix, "bin/apt").exists()) { "Bootstrap tidak berisi apt" }
            configureRepositories(stagedPrefix)
            onProgress(BootstrapProgress(96, "Menyiapkan prefix Linux…"))
            replacePrefix(stagedPrefix)
            onProgress(BootstrapProgress(100, "Bootstrap siap"))
        } finally {
            archive.delete()
            staging.deleteRecursively()
        }
    }

    private fun downloadBootstrap(destination: File, progress: (Int) -> Unit) {
        val abi = bootstrapAbi()
        val urls = mutableListOf<String>()
        try {
            val api = URL("https://api.github.com/repos/termux/termux-packages/releases?per_page=8")
            val connection = api.openConnection() as HttpURLConnection
            connection.connectTimeout = 12_000
            connection.readTimeout = 20_000
            connection.setRequestProperty("User-Agent", "Zennmux")
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            try {
                JsonReader(InputStreamReader(connection.inputStream, StandardCharsets.UTF_8)).use { reader ->
                    reader.beginArray()
                    while (reader.hasNext()) {
                        var assetUrl: String? = null
                        reader.beginObject()
                        while (reader.hasNext()) {
                            when (reader.nextName()) {
                                "assets" -> {
                                    reader.beginArray()
                                    while (reader.hasNext()) {
                                        reader.beginObject()
                                        var name = ""
                                        var browserUrl = ""
                                        while (reader.hasNext()) {
                                            when (reader.nextName()) {
                                                "name" -> name = reader.nextString()
                                                "browser_download_url" -> browserUrl = reader.nextString()
                                                else -> reader.skipValue()
                                            }
                                        }
                                        reader.endObject()
                                        if (name == "bootstrap-$abi.zip" && browserUrl.isNotBlank()) {
                                            assetUrl = browserUrl
                                        }
                                    }
                                    reader.endArray()
                                }
                                else -> reader.skipValue()
                            }
                        }
                        reader.endObject()
                        assetUrl?.let(urls::add)
                    }
                    reader.endArray()
                }
            } finally {
                connection.disconnect()
            }
        } catch (exception: Exception) {
            Log.w(TAG, "Could not read the official release list; trying the package mirror", exception)
        }
        urls += "https://packages.termux.dev/bootstrap/bootstrap-$abi.zip"

        var lastFailure: Exception? = null
        for (url in urls.distinct()) {
            try {
                download(url, destination, progress)
                return
            } catch (exception: Exception) {
                destination.delete()
                lastFailure = exception
                Log.w(TAG, "Bootstrap source failed: $url", exception)
            }
        }
        throw IllegalStateException(
            "Bootstrap tidak dapat diunduh. Periksa koneksi atau coba lagi.",
            lastFailure,
        )
    }

    private fun download(url: String, destination: File, progress: (Int) -> Unit) {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 30_000
        connection.instanceFollowRedirects = true
        connection.setRequestProperty("User-Agent", "Zennmux")
        try {
            connection.connect()
            check(connection.responseCode in 200..299) { "HTTP ${connection.responseCode}" }
            val length = connection.contentLengthLong
            var read = 0L
            BufferedInputStream(connection.inputStream).use { input ->
                FileOutputStream(destination).use { output ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        read += count
                        check(read <= maximumArchiveBytes) { "Bootstrap terlalu besar" }
                        output.write(buffer, 0, count)
                        if (length > 0) progress((read * 74 / length).toInt().coerceIn(1, 74))
                    }
                }
            }
            check(destination.length() > 0) { "Bootstrap kosong" }
        } finally {
            connection.disconnect()
        }
    }

    private fun extractSafely(
        archive: File,
        target: File,
        progress: (Long, Long) -> Unit,
    ) {
        val root = target.canonicalFile
        val unixModes = readUnixModes(archive)
        val total = archive.length()
        var extracted = 0L
        var expanded = 0L
        ZipInputStream(BufferedInputStream(FileInputStream(archive))).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val output = File(root, entry.name).canonicalFile
                check(isWithin(root, output)) { "Invalid bootstrap archive path" }
                if (entry.isDirectory) {
                    check(output.mkdirs() || output.isDirectory) { "Cannot create ${entry.name}" }
                } else {
                    check(output.parentFile?.mkdirs() != false) { "Cannot create parent for ${entry.name}" }
                    val mode = unixModes[entry.name] ?: 0
                    if (mode and OsConstants.S_IFMT == OsConstants.S_IFLNK) {
                        val linkTarget = zip.readBytes().toString(StandardCharsets.UTF_8)
                        check(linkTarget.isNotBlank() && !File(linkTarget).isAbsolute) {
                            "Invalid absolute symlink in bootstrap"
                        }
                        val resolved = File(output.parentFile, linkTarget).canonicalFile
                        check(isWithin(root, resolved)) { "Bootstrap symlink escapes prefix" }
                        Os.symlink(linkTarget, output.path)
                    } else {
                        FileOutputStream(output).use { file ->
                            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                            while (true) {
                                val count = zip.read(buffer)
                                if (count < 0) break
                                expanded += count
                                check(expanded <= maximumArchiveBytes) { "Bootstrap expanded beyond its limit" }
                                file.write(buffer, 0, count)
                            }
                        }
                        if (mode and 0b001001001 != 0) output.setExecutable(true, false)
                        output.setReadable(true, false)
                    }
                }
                zip.closeEntry()
                extracted += entry.compressedSize.coerceAtLeast(0)
                progress(extracted.coerceAtMost(total), total)
            }
        }
    }

    private fun readUnixModes(archive: File): Map<String, Int> {
        val result = mutableMapOf<String, Int>()
        java.io.RandomAccessFile(archive, "r").use { file ->
            val scanStart = (file.length() - 65_557).coerceAtLeast(0)
            var endRecord = -1L
            var position = file.length() - 22
            while (position >= scanStart) {
                file.seek(position)
                if (readLittleEndianInt(file) == 0x06054b50) {
                    endRecord = position
                    break
                }
                position--
            }
            check(endRecord >= 0) { "Invalid bootstrap ZIP" }
            file.seek(endRecord + 16)
            var centralOffset = readLittleEndianInt(file).toLong() and 0xffffffffL
            while (centralOffset + 46 <= file.length()) {
                file.seek(centralOffset)
                val header = ByteArray(46)
                file.readFully(header)
                if (littleEndianInt(header, 0) != 0x02014b50) break
                val nameLength = littleEndianShort(header, 28)
                val extraLength = littleEndianShort(header, 30)
                val commentLength = littleEndianShort(header, 32)
                val externalAttributes = littleEndianInt(header, 38).toLong() and 0xffffffffL
                val hostSystem = header[5].toInt() and 0xff
                val nameBytes = ByteArray(nameLength)
                file.readFully(nameBytes)
                val entryName = String(nameBytes, StandardCharsets.UTF_8)
                val mode = (externalAttributes ushr 16).toInt()
                if (hostSystem == 3) result[entryName] = mode
                centralOffset += 46L + nameLength + extraLength + commentLength
            }
        }
        return result
    }

    private fun configureRepositories(stagedPrefix: File) {
        val apt = File(stagedPrefix, "etc/apt")
        if (!apt.exists() && !apt.mkdirs()) error("Tidak dapat membuat konfigurasi apt")
        File(apt, "sources.list").writeText(
            "deb https://packages.termux.dev/apt/termux-main stable main\n" +
                "deb https://packages-cf.termux.dev/apt/termux-main stable main\n",
        )
    }

    private fun replacePrefix(stagedPrefix: File) {
        val backup = File(filesDir, "usr-backup")
        if (backup.exists() && !backup.deleteRecursively()) error("Tidak dapat membersihkan backup prefix")
        if (prefix.exists() && !prefix.renameTo(backup)) error("Tidak dapat memindahkan prefix lama")
        if (!stagedPrefix.renameTo(prefix)) {
            if (backup.exists()) backup.renameTo(prefix)
            error("Tidak dapat memasang prefix bootstrap")
        }
        backup.deleteRecursively()
    }

    private fun bootstrapAbi(): String = when (android.os.Build.SUPPORTED_ABIS.firstOrNull()) {
        "arm64-v8a" -> "aarch64"
        "armeabi-v7a", "armeabi" -> "arm"
        "x86" -> "i686"
        "x86_64" -> "x86_64"
        else -> error("ABI Android tidak didukung")
    }

    private fun isWithin(root: File, child: File): Boolean =
        child.path == root.path || child.path.startsWith(root.path + File.separator)

    private fun readLittleEndianInt(file: java.io.RandomAccessFile): Int {
        val a = file.read()
        val b = file.read()
        val c = file.read()
        val d = file.read()
        check(d >= 0) { "Unexpected end of ZIP" }
        return a or (b shl 8) or (c shl 16) or (d shl 24)
    }

    private fun littleEndianInt(bytes: ByteArray, offset: Int): Int =
        (bytes[offset].toInt() and 0xff) or
            ((bytes[offset + 1].toInt() and 0xff) shl 8) or
            ((bytes[offset + 2].toInt() and 0xff) shl 16) or
            ((bytes[offset + 3].toInt() and 0xff) shl 24)

    private fun littleEndianShort(bytes: ByteArray, offset: Int): Int =
        (bytes[offset].toInt() and 0xff) or ((bytes[offset + 1].toInt() and 0xff) shl 8)

    private companion object {
        const val TAG = "BootstrapInstaller"
    }
}
