package com.pulse.app

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.webkit.JavascriptInterface
import android.widget.Toast
import com.pulse.app.engine.Downloads
import com.pulse.app.engine.Providers
import com.pulse.app.engine.Ytdlp
import com.pulse.app.library.MediaStoreLib
import com.pulse.app.playback.PlaybackHost
import com.pulse.app.player.PlayerActivity
import com.pulse.app.reader.BookLibrary
import com.pulse.app.reader.BookSources
import com.pulse.app.util.Pulse
import com.pulse.app.web.PulseResources
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * The single JS-facing API surface of the native shell.
 * Registered in the WebView as window.PulseNative.
 */
class PulseNativeBridge(private val activity: MainActivity) {

    // ---------- info ----------

    @JavascriptInterface
    fun appInfo(): String = JSONObject()
        .put("name", "PULSE")
        .put("version", "1.0.0")
        .put("platform", "android")
        .put("hybrid", true)
        .put("allFiles", Pulse.allFilesGranted())
        .put("ytdlpReady", Ytdlp.ready)
        .put("ytdlpVersion", Ytdlp.version)
        .put("downloadDir", Pulse.downloadRoot(activity).absolutePath)
        .toString()

    // ---------- local media ----------

    @JavascriptInterface
    fun scanMusic(): String = MediaStoreLib.scanMusic(activity)

    @JavascriptInterface
    fun scanVideos(): String = MediaStoreLib.scanVideos(activity)

    @JavascriptInterface
    fun scanBooks(force: Boolean): String {
        BookLibrary.init(activity)
        return BookLibrary.scan(activity, force)
    }

    // ---------- music player (Media3) ----------

    @JavascriptInterface
    fun playerLoad(tracksJson: String, startIndex: Int): String {
        PlaybackHost.loadQueue(activity, tracksJson, startIndex)
        return ok()
    }

    @JavascriptInterface
    fun playerCommand(cmd: String, arg: String): String {
        PlaybackHost.command(activity, cmd, arg)
        return ok()
    }

    @JavascriptInterface
    fun playerState(): String = PlaybackHost.snapshot

    // ---------- video ----------

    @JavascriptInterface
    fun playVideo(json: String): String {
        return try {
            val o = JSONObject(json)
            PlayerActivity.start(
                activity,
                o.optString("url", ""),
                o.optString("title", "Redare"),
                o.optString("headers", ""),
                o.optString("formats", ""),
                o.optString("sub", "")
            )
            ok()
        } catch (t: Throwable) {
            err(t.message)
        }
    }

    // ---------- reader ----------

    @JavascriptInterface
    fun readerMeta(bookId: String): String {
        BookLibrary.init(activity)
        val book = BookLibrary.get(bookId)
            ?: return JSONObject().put("error", "Cartea nu a fost găsită").toString()
        val type = book.optString("type")
        val progress = BookLibrary.progress(activity, bookId) ?: JSONObject()
        val meta = JSONObject()
            .put("id", bookId)
            .put("title", book.optString("title"))
            .put("type", type)
            .put("progress", progress)
        try {
            when (type) {
                "epub" -> {
                    val src = BookSources.sourceFor(book)
                    val arr = JSONArray()
                    (src?.chapters() ?: emptyList()).forEach { arr.put(it) }
                    meta.put("chapters", arr)
                }
                else -> {
                    val src = BookSources.sourceFor(book)
                    val pages = src?.pageCount() ?: -1
                    meta.put("pages", pages)
                }
            }
        } catch (_: Exception) {
            meta.put("pages", -1)
        }
        return meta.toString()
    }

    @JavascriptInterface
    fun readerProgress(bookId: String, json: String): String =
        BookLibrary.saveProgress(activity, bookId, json)

    @JavascriptInterface
    fun epubChapter(bookId: String, chapter: Int): String {
        BookLibrary.init(activity)
        val book = BookLibrary.get(bookId)
            ?: return JSONObject().put("error", "Cartea nu a fost găsită").toString()
        val src = BookSources.sourceFor(book)
            ?: return JSONObject().put("error", "Format nesuportat").toString()
        val html = src.chapterHtml(chapter, bookId)
            ?: return JSONObject().put("error", "Capitolul nu a putut fi încărcat").toString()
        return JSONObject().put("html", html).toString()
    }

    // ---------- generic HTTP (CORS-free) ----------

    @JavascriptInterface
    fun httpGet(url: String, headersJson: String): String {
        return try {
            val headers = HashMap<String, String>()
            if (headersJson.isNotEmpty()) {
                val o = JSONObject(headersJson)
                o.keys().forEach { k -> o.optString(k)?.let { v -> headers[k] = v } }
            }
            val (code, body) = Pulse.httpGet(url, headers)
            JSONObject()
                .put("status", code)
                .put("body", body)
                .toString()
        } catch (t: Throwable) {
            JSONObject().put("status", -1).put("body", t.message ?: "error").toString()
        }
    }

    // ---------- provider engine ----------

    @JavascriptInterface
    fun engineHome(): String = Providers.home(activity)

    @JavascriptInterface
    fun engineBrowse(provider: String, catalog: String, page: Int): String =
        Providers.browse(activity, provider, catalog, page)

    @JavascriptInterface
    fun engineSearch(query: String): String = Providers.search(activity, query)

    @JavascriptInterface
    fun engineDetail(provider: String, id: String): String =
        Providers.detail(activity, provider, id)

    @JavascriptInterface
    fun engineProviders(): String = Providers.list(activity)

    @JavascriptInterface
    fun engineInstallProvider(json: String): String = Providers.installProvider(activity, json)

    @JavascriptInterface
    fun engineRemoveProvider(id: String): String = Providers.removeProvider(activity, id)

    // ---------- yt-dlp ----------

    @JavascriptInterface
    fun ytdlpStatus(): String = Ytdlp.status()

    @JavascriptInterface
    fun ytdlpResolve(url: String): String = Ytdlp.probe(url)

    @JavascriptInterface
    fun ytdlpSearch(query: String): String = Ytdlp.search(query)

    @JavascriptInterface
    fun ytdlpUpdate(): String {
        Ytdlp.updateAsync(activity)
        return ok()
    }

    // ---------- downloads ----------

    @JavascriptInterface
    fun downloadStart(json: String): String = Downloads.start(activity, json)

    @JavascriptInterface
    fun downloadList(): String = Downloads.listJson()

    @JavascriptInterface
    fun downloadCancel(id: String): String = Downloads.cancel(activity, id)

    @JavascriptInterface
    fun downloadRemove(id: String, deleteFile: Boolean): String =
        Downloads.remove(activity, id, deleteFile)

    // ---------- settings & misc ----------

    @JavascriptInterface
    fun setSetting(key: String, value: String) {
        activity.getSharedPreferences("pulse", Activity.MODE_PRIVATE)
            .edit().putString(key, value).apply()
    }

    @JavascriptInterface
    fun getSetting(key: String): String =
        activity.getSharedPreferences("pulse", Activity.MODE_PRIVATE)
            .getString(key, "") ?: ""

    @JavascriptInterface
    fun clearArtCache(): String {
        PulseResources.clear()
        return ok()
    }

    @JavascriptInterface
    fun requestAllFiles() {
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            try {
                val i = Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION)
                i.data = Uri.parse("package:" + activity.packageName)
                activity.startActivity(i)
            } catch (_: Exception) {
            }
        }
    }

    @JavascriptInterface
    fun pickBook() {
        activity.pickBookFile()
    }

    @JavascriptInterface
    fun toast(msg: String) {
        activity.runOnUiThread {
            Toast.makeText(activity, msg, Toast.LENGTH_SHORT).show()
        }
    }

    @JavascriptInterface
    fun vibrate(ms: Int) {
        activity.runOnUiThread {
            try {
                val v = activity.getSystemService(android.os.Vibrator::class.java)
                    ?: return@runOnUiThread
                if (android.os.Build.VERSION.SDK_INT >= 26) {
                    v.vibrate(
                        android.os.VibrationEffect.createOneShot(
                            ms.toLong(),
                            android.os.VibrationEffect.DEFAULT_AMPLITUDE
                        )
                    )
                } else {
                    @Suppress("DEPRECATION")
                    v.vibrate(ms.toLong())
                }
            } catch (_: Exception) {
            }
        }
    }

    @JavascriptInterface
    fun rescanMedia(path: String) {
        Pulse.scanToMediaStore(activity, path)
    }

    @JavascriptInterface
    fun deleteBook(bookId: String): String {
        BookLibrary.init(activity)
        val book = BookLibrary.get(bookId) ?: return err("negăsit")
        return try {
            val f = File(book.optString("path"))
            if (f.exists()) {
                if (f.isDirectory) f.deleteRecursively() else f.delete()
            }
            ok()
        } catch (_: Exception) {
            err("nu a putut fi șters")
        }
    }

    private fun ok(): String = JSONObject().put("ok", true).toString()

    private fun err(msg: String?): String =
        JSONObject().put("ok", false).put("error", msg ?: "error").toString()
}
