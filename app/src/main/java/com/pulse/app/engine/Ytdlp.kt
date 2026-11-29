package com.pulse.app.engine

import android.content.Context
import com.pulse.app.Events
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicLong

/**
 * Thin wrapper over the bundled yt-dlp engine.
 * Extracts stream formats (-J), runs fast searches and self-updates.
 */
object Ytdlp {

    @Volatile
    var ready = false
        private set

    @Volatile
    var failed = false
        private set

    @Volatile
    var version = ""
        private set

    private val counter = AtomicLong()

    fun initAsync(appContext: Context) {
        Thread {
            try {
                YoutubeDL.getInstance().init(appContext)
                ready = true
                version = YoutubeDL.getInstance().version(appContext) ?: ""
                Events.emit(
                    "ytdlp",
                    JSONObject().put("ready", true).put("version", version).toString()
                )
            } catch (t: Throwable) {
                failed = true
                Events.emit(
                    "ytdlp",
                    JSONObject().put("ready", false).put("error", safe(t.message ?: "init failed")).toString()
                )
            }
        }.start()
    }

    fun status(): String = JSONObject()
        .put("ready", ready)
        .put("failed", failed)
        .put("version", version)
        .toString()

    fun awaitReady(timeoutMs: Long = 25000): Boolean {
        val t0 = System.currentTimeMillis()
        while (!ready && !failed && System.currentTimeMillis() - t0 < timeoutMs) {
            try {
                Thread.sleep(250)
            } catch (_: InterruptedException) {
                return false
            }
        }
        return ready
    }

    /** Dumps full JSON info for a URL and maps formats for the web UI. */
    fun probe(url: String): String {
        if (!awaitReady()) return err("Motorul yt-dlp nu este inițializat")
        return try {
            val req = YoutubeDLRequest(url)
            req.addOption("-J")
            req.addOption("--no-playlist")
            req.addOption("--no-warnings")
            val res = YoutubeDL.getInstance().execute(req, "probe" + counter.incrementAndGet())
            val info = JSONObject(res.out)
            val formats = JSONArray()
            val fs = info.optJSONArray("formats")
            if (fs != null) {
                for (i in 0 until fs.length()) {
                    val f = fs.optJSONObject(i) ?: continue
                    val vc = f.optString("vcodec", "none")
                    val ac = f.optString("acodec", "none")
                    val hasV = vc.isNotEmpty() && vc != "none" && vc != "null"
                    val hasA = ac.isNotEmpty() && ac != "none" && ac != "null"
                    if (!hasV && !hasA) continue
                    val u = f.optString("url", "")
                    if (u.isEmpty()) continue
                    formats.put(
                        JSONObject()
                            .put("id", f.optString("format_id"))
                            .put("ext", f.optString("ext"))
                            .put("height", if (f.isNull("height")) 0 else f.optInt("height"))
                            .put("fps", if (f.isNull("fps")) 0.0 else f.optDouble("fps"))
                            .put("vcodec", vc)
                            .put("acodec", ac)
                            .put("tbr", if (f.isNull("tbr")) 0.0 else f.optDouble("tbr"))
                            .put(
                                "filesize",
                                when {
                                    !f.isNull("filesize") -> f.optLong("filesize")
                                    !f.isNull("filesize_approx") -> f.optLong("filesize_approx")
                                    else -> 0L
                                }
                            )
                            .put("url", u)
                            .put("hasVideo", hasV)
                            .put("hasAudio", hasA)
                            .put("label", labelFor(f, hasV, hasA))
                    )
                }
            }
            JSONObject()
                .put("title", info.optString("title"))
                .put("duration", info.optLong("duration"))
                .put("uploader", info.optString("uploader"))
                .put("thumbnail", info.optString("thumbnail"))
                .put("formats", formats)
                .put("live", info.optBoolean("is_live"))
                .toString()
        } catch (t: Throwable) {
            err(t.message ?: "resolve failed")
        }
    }

    /** Fast flat search across YouTube via ytsearch. */
    fun search(query: String): String {
        if (!awaitReady()) return err("Motorul yt-dlp nu este inițializat")
        return try {
            val req = YoutubeDLRequest("ytsearch20:" + query)
            req.addOption("-J")
            req.addOption("--flat-playlist")
            req.addOption("--no-warnings")
            val res = YoutubeDL.getInstance().execute(req, "search" + counter.incrementAndGet())
            val info = JSONObject(res.out)
            val entries = info.optJSONArray("entries") ?: JSONArray()
            val items = JSONArray()
            for (i in 0 until entries.length()) {
                val e = entries.optJSONObject(i) ?: continue
                val id = e.optString("id")
                if (id.isEmpty()) continue
                var thumb = ""
                val thumbs = e.optJSONArray("thumbnails")
                if (thumbs != null) {
                    for (ti in thumbs.length() - 1 downTo 0) {
                        val u = thumbs.optJSONObject(ti)?.optString("url", "") ?: ""
                        if (u.isNotEmpty()) {
                            thumb = u
                            break
                        }
                    }
                }
                if (thumb.isEmpty()) thumb = "https://i.ytimg.com/vi/$id/hqdefault.jpg"
                items.put(
                    JSONObject()
                        .put("id", id)
                        .put("title", e.optString("title", "Fără titlu"))
                        .put("url", e.optString("url", "https://www.youtube.com/watch?v=$id"))
                        .put("duration", e.optLong("duration"))
                        .put("uploader", e.optString("uploader", e.optString("channel", "")))
                        .put("thumbnail", thumb)
                        .put("live", e.optBoolean("is_live"))
                )
            }
            JSONObject().put("items", items).toString()
        } catch (t: Throwable) {
            err(t.message ?: "search failed")
        }
    }

    fun updateAsync(appContext: Context) {
        Thread {
            try {
                val status = YoutubeDL.getInstance().updateYoutubeDL(appContext)
                version = YoutubeDL.getInstance().version(appContext) ?: version
                Events.emit(
                    "ytdlp",
                    JSONObject()
                        .put("ready", true)
                        .put("updated", status?.toString() ?: "DONE")
                        .put("version", version)
                        .toString()
                )
            } catch (t: Throwable) {
                Events.emit(
                    "ytdlp",
                    JSONObject()
                        .put("ready", ready)
                        .put("updateError", safe(t.message ?: "update failed"))
                        .toString()
                )
            }
        }.start()
    }

    private fun labelFor(f: JSONObject, hasV: Boolean, hasA: Boolean): String {
        val protocol = f.optString("protocol", "")
        if (protocol.contains("m3u8")) return "HLS"
        val h = if (f.isNull("height")) 0 else f.optInt("height")
        val ext = f.optString("ext", "")
        val tbr = if (f.isNull("tbr")) 0 else f.optInt("tbr")
        return when {
            hasV && hasA ->
                (if (h > 0) "${h}p" else "video") + (if (tbr > 0) " · ${tbr}k" else "")
            hasV ->
                (if (h > 0) "${h}p" else "video") + " (fără audio)"
            else ->
                "Audio $ext" + (if (tbr > 0) " · ${tbr}k" else "")
        }
    }

    private fun err(msg: String): String = JSONObject().put("error", safe(msg)).toString()

    private fun safe(s: String): String =
        s.replace("\"", "'").replace("\n", " ").take(300)
}
