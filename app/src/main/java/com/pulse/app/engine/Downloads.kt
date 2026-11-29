package com.pulse.app.engine

import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import com.pulse.app.Events
import com.pulse.app.R
import com.pulse.app.util.Pulse
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors

/**
 * yt-dlp based download manager with progress events, persistent history
 * and system notifications.
 */
object Downloads {

    class Rec(
        val id: String,
        val url: String,
        val kind: String,
        title0: String,
        format0: String,
        ext0: String
    ) {
        @Volatile var title = title0
        @Volatile var format = format0
        @Volatile var ext = ext0
        @Volatile var status = "queued"
        @Volatile var progress = 0.0
        @Volatile var speed = ""
        @Volatile var eta = 0L
        @Volatile var size = 0L
        @Volatile var path = ""
        @Volatile var error = ""
        val dateAdded = System.currentTimeMillis()

        fun json(): JSONObject = JSONObject()
            .put("id", id)
            .put("url", url)
            .put("kind", kind)
            .put("title", title)
            .put("status", status)
            .put("progress", progress)
            .put("speed", speed)
            .put("eta", eta)
            .put("size", size)
            .put("path", path)
            .put("format", format)
            .put("error", error)
            .put("dateAdded", dateAdded)
    }

    private val pool = Executors.newFixedThreadPool(2)
    private val records = CopyOnWriteArrayList<Rec>()
    @Volatile private var loaded = false
    private var ctx: Context? = null

    fun load(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            ctx = context.applicationContext
            try {
                val f = File(context.filesDir, "downloads.json")
                if (f.exists()) {
                    val arr = JSONArray(f.readText())
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        val rec = Rec(
                            o.optString("id"),
                            o.optString("url"),
                            o.optString("kind", "video"),
                            o.optString("title", "PULSE"),
                            o.optString("format", ""),
                            o.optString("ext", "mp4")
                        )
                        val savedStatus = o.optString("status")
                        rec.status = if (savedStatus == "running" || savedStatus == "queued") {
                            "error"
                        } else {
                            savedStatus
                        }
                        rec.progress = if (rec.status == "done") 100.0 else o.optDouble("progress", 0.0)
                        rec.speed = o.optString("speed", "")
                        rec.eta = o.optLong("eta", 0L)
                        rec.size = o.optLong("size", 0L)
                        rec.path = o.optString("path", "")
                        rec.error = o.optString("error", if (rec.status == "error") "întrerupt" else "")
                        records.add(rec)
                    }
                }
            } catch (_: Exception) {
            }
            loaded = true
        }
    }

    fun listJson(): String {
        val arr = JSONArray()
        records.sortedByDescending { it.dateAdded }.forEach { arr.put(it.json()) }
        return JSONObject().put("items", arr).toString()
    }

    fun start(context: Context, json: String): String {
        load(context)
        return try {
            val o = JSONObject(json)
            val url = o.optString("url")
            if (url.isEmpty()) return err("URL lipsă")
            val id = System.currentTimeMillis().toString(36)
            val rec = Rec(
                id,
                url,
                o.optString("kind", "video"),
                o.optString("title", "PULSE media"),
                o.optString("formatId", ""),
                o.optString("ext", "mp4")
            )
            records.add(0, rec)
            save()
            emit(rec)
            pool.execute { run(context.applicationContext, rec) }
            JSONObject().put("id", id).toString()
        } catch (t: Throwable) {
            err(t.message ?: "argument invalid")
        }
    }

    private fun run(context: Context, rec: Rec) {
        try {
            val dir = Pulse.dirFor(
                context,
                when (rec.kind) {
                    "book" -> "books"
                    "audio" -> "music"
                    else -> "video"
                }
            )
            val safe = Pulse.sanitize(rec.title)
            val req = YoutubeDLRequest(rec.url)
            when (rec.kind) {
                "audio" -> {
                    req.addOption("-f", rec.format.ifEmpty { "bestaudio/best" })
                    req.addOption("-x")
                    req.addOption("--audio-format", if (rec.ext == "opus") "opus" else "m4a")
                    req.addOption("--embed-metadata")
                    req.addOption("-o", File(dir, "$safe.%(ext)s").absolutePath)
                }
                "book" -> {
                    req.addOption("-o", File(dir, "$safe.${rec.ext}").absolutePath)
                }
                else -> {
                    req.addOption("-f", rec.format.ifEmpty { "bv*+ba/b" })
                    req.addOption("--merge-output-format", "mp4")
                    req.addOption("-o", File(dir, "$safe.%(ext)s").absolutePath)
                }
            }
            req.addOption("--no-mtime")
            req.addOption("--no-playlist")
            req.addOption("--concurrent-fragments", "4")
            req.addOption("--restrict-filenames")

            rec.status = "running"
            emit(rec)
            notifyProgress(context, rec)

            var lastEmit = 0L
            YoutubeDL.getInstance().execute(req, rec.id) { p, eta, line ->
                rec.progress = p.toDouble()
                rec.eta = eta
                parseLine(line, rec)
                val now = System.currentTimeMillis()
                if (now - lastEmit > 400) {
                    lastEmit = now
                    emit(rec)
                    notifyProgress(context, rec)
                }
            }

            rec.status = "done"
            rec.progress = 100.0
            rec.path = findFile(dir, safe, rec.ext, rec.kind)
            if (rec.path.isNotEmpty()) {
                Pulse.scanToMediaStore(context, rec.path)
            }
        } catch (t: Throwable) {
            rec.status = if (t.javaClass.simpleName == "CanceledException") "canceled" else "error"
            rec.error = (t.message ?: "").take(300)
        }
        save()
        emit(rec)
        if (rec.status == "done") {
            Events.emit("download_done", rec.json().toString())
            notifyDone(rec)
        } else {
            cancelNotification(rec)
        }
    }

    private fun parseLine(line: String, rec: Rec) {
        try {
            val m = Regex(
                "\\[download\\]\\s+([\\d.]+)%\\s+of\\s+~?\\s*([\\d.]+)(\\w+)iB\\s+at\\s+([\\d.]+)(\\w+)iB/s"
            ).find(line)
            if (m != null) {
                rec.speed = m.groupValues[4] + m.groupValues[5] + "iB/s"
                val v = m.groupValues[2].toDouble()
                val mult = when (m.groupValues[3].lowercase()) {
                    "k" -> 1024.0
                    "m" -> 1024.0 * 1024.0
                    "g" -> 1024.0 * 1024.0 * 1024.0
                    else -> 1.0
                }
                rec.size = (v * mult).toLong()
            }
        } catch (_: Exception) {
        }
    }

    private fun findFile(dir: File, safe: String, ext: String, kind: String): String {
        try {
            val exact = File(dir, "$safe.${if (kind == "audio") "m4a" else ext}")
            if (exact.exists()) return exact.absolutePath
            val names = dir.list() ?: return ""
            for (n in names) {
                if (n == "$safe.$ext") return File(dir, n).absolutePath
            }
            var best: File? = null
            var bestTime = 0L
            for (n in names) {
                if (n.startsWith(safe)) {
                    val f = File(dir, n)
                    if (f.lastModified() > bestTime) {
                        bestTime = f.lastModified()
                        best = f
                    }
                }
            }
            return best?.absolutePath ?: ""
        } catch (_: Exception) {
            return ""
        }
    }

    fun cancel(context: Context, id: String): String {
        load(context)
        val rec = records.firstOrNull { it.id == id }
        if (rec != null && (rec.status == "running" || rec.status == "queued")) {
            try {
                YoutubeDL.getInstance().destroyProcessById(id)
            } catch (_: Exception) {
            }
        }
        return ok()
    }

    fun remove(context: Context, id: String, deleteFile: Boolean): String {
        load(context)
        val rec = records.firstOrNull { it.id == id } ?: return err("negăsit")
        try {
            YoutubeDL.getInstance().destroyProcessById(id)
        } catch (_: Exception) {
        }
        if (deleteFile && rec.path.isNotEmpty()) {
            try {
                File(rec.path).delete()
            } catch (_: Exception) {
            }
        }
        records.remove(rec)
        save()
        return ok()
    }

    // ---------- persistence ----------

    private fun save() {
        val c = ctx ?: return
        try {
            val arr = JSONArray()
            records.forEach { arr.put(it.json()) }
            File(c.filesDir, "downloads.json").writeText(arr.toString())
        } catch (_: Exception) {
        }
    }

    // ---------- events & notifications ----------

    private fun emit(rec: Rec) {
        Events.emit("download", rec.json().toString())
    }

    private fun canNotify(context: Context): Boolean {
        return Build.VERSION.SDK_INT < 33 ||
            context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
    }

    private fun notifyProgress(context: Context, rec: Rec) {
        if (!canNotify(context)) return
        try {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val n = NotificationCompat.Builder(context, "pulse_downloads")
                .setSmallIcon(R.drawable.ic_stat_pulse)
                .setContentTitle(rec.title)
                .setContentText(
                    if (rec.speed.isNotEmpty()) "${rec.speed} · ETA ${fmtEta(rec.eta)}"
                    else "Se descarcă…"
                )
                .setProgress(100, rec.progress.toInt(), rec.progress <= 0.0)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .build()
            nm.notify(rec.id.hashCode(), n)
        } catch (_: Exception) {
        }
    }

    private fun notifyDone(rec: Rec) {
        val c = ctx ?: return
        if (!canNotify(c)) return
        try {
            val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val n = NotificationCompat.Builder(c, "pulse_downloads")
                .setSmallIcon(R.drawable.ic_stat_pulse)
                .setContentTitle(rec.title)
                .setContentText("Descărcare finalizată")
                .setAutoCancel(true)
                .build()
            nm.notify(rec.id.hashCode(), n)
        } catch (_: Exception) {
        }
    }

    private fun cancelNotification(rec: Rec) {
        try {
            val c = ctx ?: return
            val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.cancel(rec.id.hashCode())
        } catch (_: Exception) {
        }
    }

    private fun fmtEta(sec: Long): String {
        if (sec <= 0) return "—"
        return String.format("%d:%02d", sec / 60, sec % 60)
    }

    private fun ok(): String = JSONObject().put("ok", true).toString()

    private fun err(msg: String): String =
        JSONObject().put("ok", false).put("error", msg.replace('"', '\'')).toString()
}
