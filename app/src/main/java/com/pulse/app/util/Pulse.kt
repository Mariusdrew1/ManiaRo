package com.pulse.app.util

import android.content.Context
import android.media.MediaScannerConnection
import android.os.Environment
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale

/**
 * Shared filesystem + network helpers for the PULSE hybrid core.
 */
object Pulse {

    const val UA = "Mozilla/5.0 (Linux; Android 14) PULSE/1.0"

    fun sanitize(name: String): String =
        name.replace(Regex("[^A-Za-z0-9 ._()-]"), "_").trim().take(90).ifEmpty { "pulse_media" }

    fun sha(s: String): String =
        MessageDigest.getInstance("SHA-256").digest(s.toByteArray())
            .joinToString("") { String.format(Locale.US, "%02x", it) }
            .take(12)

    fun allFilesGranted(): Boolean = Environment.isExternalStorageManager()

    @Suppress("DEPRECATION")
    fun downloadRoot(context: Context): File {
        return if (allFilesGranted()) {
            File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                "PULSE"
            )
        } else {
            File(context.getExternalFilesDir(null) ?: context.filesDir, "PULSE")
        }
    }

    fun dirFor(context: Context, kind: String): File {
        val dir = File(downloadRoot(context), kind)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    @Suppress("DEPRECATION")
    fun booksDirs(context: Context): List<File> {
        val dirs = mutableListOf(
            File(context.filesDir, "books"),
            File(context.getExternalFilesDir(null) ?: context.filesDir, "books")
        )
        if (allFilesGranted()) {
            dirs.add(File(downloadRoot(context), "books"))
            dirs.add(
                File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                    "Books"
                )
            )
        }
        return dirs.distinctBy { it.absolutePath }
    }

    fun scanToMediaStore(context: Context, path: String) {
        try {
            MediaScannerConnection.scanFile(context, arrayOf(path), null, null)
        } catch (_: Exception) {
        }
    }

    fun httpGet(
        url: String,
        headers: Map<String, String> = emptyMap(),
        timeoutMs: Int = 15000
    ): Pair<Int, String> {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", UA)
                setRequestProperty("Accept", "*/*")
                headers.forEach { (k, v) -> setRequestProperty(k, v) }
            }
            val code = conn.responseCode
            val stream = if (code in 200..399) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() } ?: ""
            Pair(code, body)
        } catch (t: Throwable) {
            Pair(-1, t.message ?: "network error")
        } finally {
            conn?.disconnect()
        }
    }

    fun httpGetBytes(
        url: String,
        headers: Map<String, String> = emptyMap(),
        timeoutMs: Int = 20000
    ): Pair<String, ByteArray>? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", UA)
                headers.forEach { (k, v) -> setRequestProperty(k, v) }
            }
            val code = conn.responseCode
            if (code !in 200..399) return null
            val mime = conn.contentType ?: "application/octet-stream"
            val bytes = conn.inputStream?.use { it.readBytes() } ?: return null
            Pair(mime, bytes)
        } catch (t: Throwable) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    fun humanSize(bytes: Long): String {
        if (bytes <= 0) return "0 B"
        val units = listOf("B", "KB", "MB", "GB", "TB")
        var v = bytes.toDouble()
        var i = 0
        while (v >= 1024 && i < units.size - 1) {
            v /= 1024
            i++
        }
        return if (v >= 100 || i == 0) {
            String.format(Locale.US, "%.0f %s", v, units[i])
        } else {
            String.format(Locale.US, "%.1f %s", v, units[i])
        }
    }
}
