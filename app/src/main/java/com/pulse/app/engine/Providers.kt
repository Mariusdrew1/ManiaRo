package com.pulse.app.engine

import android.content.Context
import com.pulse.app.util.Pulse
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.util.Collections

/**
 * CloudStream-style provider registry.
 * Built-ins: Internet Archive (keyless) and TMDB (optional user key).
 * Extensible at runtime via CSX JSON files in filesDir/providers.
 */
object Providers {

    private class Catalog(val id: String, val title: String, val query: String, val kind: String)

    private val IA_CATALOGS = listOf(
        Catalog("ia-featured", "Filme clasice", "collection:(feature_films) AND mediatype:(movies)", "movies"),
        Catalog("ia-scifi", "Sci-Fi & Horror", "collection:(SciFi_Horror) AND mediatype:(movies)", "movies"),
        Catalog("ia-animation", "Animație", "collection:(animationandcartoons) AND mediatype:(movies)", "movies"),
        Catalog("ia-noir", "Film Noir", "collection:(Film_Noir) AND mediatype:(movies)", "movies"),
        Catalog("ia-tv", "Seriale clasice", "collection:(classic_tv) AND mediatype:(movies)", "series"),
        Catalog("ia-live", "Concerte live", "collection:(etree) AND mediatype:(audio)", "music"),
        Catalog("ia-books", "Cărți & texte", "collection:(gutenberg) AND mediatype:(texts)", "book")
    )

    // ---------- public API ----------

    fun home(context: Context): String {
        val shelves = JSONArray()
        // TMDB trending first if a key is configured
        val key = tmdbKey(context)
        if (key.isNotEmpty()) {
            val tm = tmdbRequest(
                "https://api.themoviedb.org/3/trending/all/week?api_key=$key"
            )
            if (tm.length() > 0) {
                shelves.put(shelf("tmdb-week", "Trending săptămâna asta", "tmdb", "mixed", tm))
            }
        }
        // IA catalogs in parallel
        val cats = IA_CATALOGS.take(5)
        val results = Collections.synchronizedList(ArrayList<JSONObject>())
        val threads = ArrayList<Thread>()
        for (cat in cats) {
            val t = Thread {
                val items = iaQuery(cat.query, 12, 1)
                if (items.length() > 0) {
                    results.add(shelf(cat.id, cat.title, "ia", cat.kind, items))
                }
            }
            t.start()
            threads.add(t)
        }
        for (t in threads) {
            try { t.join(8000) } catch (_: InterruptedException) {}
        }
        for (cat in cats) {
            results.firstOrNull { it.optString("id") == cat.id }?.let { shelves.put(it) }
        }
        return JSONObject().put("shelves", shelves).toString()
    }

    private fun shelf(id: String, title: String, provider: String, kind: String, items: JSONArray): JSONObject =
        JSONObject()
            .put("id", id)
            .put("title", title)
            .put("provider", provider)
            .put("kind", kind)
            .put("items", items)

    fun browse(context: Context, provider: String, catalog: String, page: Int): String {
        val p = if (page < 1) 1 else page
        return when (provider) {
            "ia" -> {
                val cat = IA_CATALOGS.firstOrNull { it.id == catalog }
                val query = cat?.query ?: "mediatype:(movies)"
                JSONObject()
                    .put("items", iaQuery(query, 36, p))
                    .put("hasMore", true)
                    .toString()
            }
            "tmdb" -> tmdbBrowse(context, catalog, p)
            else -> csxBrowse(context, provider, catalog, p)
        }
    }

    fun search(context: Context, query: String): String {
        val q = query.trim().replace("\"", "")
        if (q.isEmpty()) return JSONObject().put("items", JSONArray()).toString()
        val items = JSONArray()
        val ia = iaQuery("(\"$q\") AND (mediatype:(movies) OR mediatype:(audio) OR mediatype:(texts))", 24, 1)
        for (i in 0 until ia.length()) items.put(ia.optJSONObject(i))
        val key = tmdbKey(context)
        if (key.isNotEmpty()) {
            val tm = tmdbSearch(key, q)
            for (i in 0 until tm.length()) items.put(tm.optJSONObject(i))
        }
        for (ext in csxProviders(context)) {
            try {
                val res = csxSearch(context, ext, q)
                for (i in 0 until res.length()) items.put(res.optJSONObject(i))
            } catch (_: Exception) {
            }
        }
        return JSONObject().put("items", items).toString()
    }

    fun detail(context: Context, provider: String, id: String): String {
        return when (provider) {
            "ia" -> iaDetail(id)
            "tmdb" -> tmdbDetail(context, id)
            else -> csxDetail(context, provider, id)
        }
    }

    fun list(context: Context): String {
        val arr = JSONArray()
        arr.put(JSONObject().put("id", "ia").put("name", "Internet Archive").put("builtin", true))
        if (tmdbKey(context).isNotEmpty()) {
            arr.put(JSONObject().put("id", "tmdb").put("name", "TMDB").put("builtin", true))
        }
        for (ext in csxProviders(context)) {
            arr.put(
                JSONObject()
                    .put("id", ext.optString("id"))
                    .put("name", ext.optString("name", ext.optString("id")))
                    .put("builtin", false)
            )
        }
        return JSONObject().put("items", arr).toString()
    }

    fun installProvider(context: Context, json: String): String {
        return try {
            val o = JSONObject(json)
            val id = o.optString("id")
            if (id.isEmpty() || !id.matches(Regex("[a-z0-9_-]{1,32}"))) {
                return err("Extensia trebuie să aibă un id valid")
            }
            val dir = File(context.filesDir, "providers")
            dir.mkdirs()
            File(dir, "$id.json").writeText(o.toString())
            ok()
        } catch (t: Throwable) {
            err("JSON invalid: " + (t.message ?: ""))
        }
    }

    fun removeProvider(context: Context, id: String): String {
        try {
            File(context.filesDir, "providers/$id.json").delete()
        } catch (_: Exception) {
        }
        return ok()
    }

    // ---------- settings ----------

    private fun tmdbKey(context: Context): String =
        context.getSharedPreferences("pulse", Context.MODE_PRIVATE)
            .getString("tmdb_key", "") ?: ""

    // ---------- Internet Archive ----------

    private fun encPath(s: String): String =
        URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    private fun iaQuery(query: String, rows: Int, page: Int): JSONArray {
        return try {
            val url = "https://archive.org/advancedsearch.php?q=" +
                URLEncoder.encode(query, "UTF-8") +
                "&fl[]=identifier&fl[]=title&fl[]=year&fl[]=creator&fl[]=downloads&fl[]=mediatype" +
                "&rows=$rows&page=$page&output=json&sort%5B%5D=downloads+desc"
            val (code, body) = Pulse.httpGet(url)
            if (code != 200) return JSONArray()
            val docs = JSONObject(body)
                .optJSONObject("response")
                ?.optJSONArray("docs") ?: return JSONArray()
            val items = JSONArray()
            for (i in 0 until docs.length()) {
                val d = docs.optJSONObject(i) ?: continue
                if (d.optString("identifier").isEmpty()) continue
                items.put(iaItem(d))
            }
            items
        } catch (_: Exception) {
            JSONArray()
        }
    }

    private fun iaItem(d: JSONObject): JSONObject = JSONObject()
        .put("id", d.optString("identifier"))
        .put("provider", "ia")
        .put("title", d.optString("title", d.optString("identifier")))
        .put("year", d.optString("year", ""))
        .put("creator", d.optString("creator", ""))
        .put("downloads", d.optLong("downloads"))
        .put("mediatype", d.optString("mediatype"))
        .put("poster", "https://archive.org/services/img/" + d.optString("identifier"))

    private fun iaDetail(id: String): String {
        val (code, body) = Pulse.httpGet("https://archive.org/metadata/" + encPath(id))
        if (code != 200) return err("Detaliile nu au putut fi încărcate")
        return try {
            val root = JSONObject(body)
            val meta = root.optJSONObject("metadata") ?: JSONObject()
            val files = root.optJSONArray("files") ?: JSONArray()
            val streams = JSONArray()
            val trackList = ArrayList<JSONObject>()
            val downloadList = ArrayList<JSONObject>()
            for (i in 0 until files.length()) {
                val f = files.optJSONObject(i) ?: continue
                val name = f.optString("name", "")
                if (name.isEmpty()) continue
                val format = f.optString("format", "")
                val size = f.optLong("size", 0L)
                val ext = name.substringAfterLast('.', "").lowercase()
                val url = "https://archive.org/download/" + encPath(id) + "/" + encPath(name)
                when (ext) {
                    "mp4", "m4v" -> streams.put(
                        JSONObject()
                            .put("label", (if (format.isNotEmpty()) format else "MP4") + " · " + Pulse.humanSize(size))
                            .put("url", url)
                            .put("kind", "direct")
                            .put("size", size)
                    )
                    "mp3", "m4a", "flac", "ogg" -> trackList.add(
                        JSONObject()
                            .put("title", name.substringBeforeLast('.'))
                            .put("url", url)
                            .put("duration", f.optDouble("length", 0.0))
                            .put("track", f.optInt("track", i))
                            .put("size", size)
                    )
                    "epub", "pdf" -> downloadList.add(
                        JSONObject()
                            .put("label", ext.uppercase() + " · " + Pulse.humanSize(size))
                            .put("url", url)
                            .put("kind", "book")
                            .put("ext", ext)
                            .put("size", size)
                    )
                }
            }
            val tracks = JSONArray()
            trackList.sortedBy { it.optInt("track", 0) }.forEach { tracks.put(it) }
            val downloads = JSONArray()
            downloadList.forEach { downloads.put(it) }
            val tags = JSONArray()
            val subj = meta.opt("subject")
            if (subj is JSONArray) {
                for (i in 0 until subj.length()) tags.put(subj.opt(i))
            } else if (subj is String && subj.isNotEmpty()) {
                tags.put(subj)
            }
            JSONObject()
                .put("provider", "ia")
                .put("id", id)
                .put("title", meta.optString("title", id))
                .put("year", meta.optString("year", meta.optString("date", "")))
                .put("creator", meta.optString("creator", ""))
                .put("overview", stripHtml(meta.optString("description", "")))
                .put("poster", "https://archive.org/services/img/$id")
                .put("tags", tags)
                .put("streams", streams)
                .put("tracks", tracks)
                .put("downloads", downloads)
                .toString()
        } catch (t: Throwable) {
            err(t.message ?: "eroare de parsare")
        }
    }

    private fun stripHtml(s: String): String {
        return try {
            @Suppress("DEPRECATION")
            android.text.Html.fromHtml(s).toString().trim().take(2000)
        } catch (_: Exception) {
            s.replace(Regex("<[^>]*>"), " ").trim().take(2000)
        }
    }

    // ---------- TMDB ----------

    private fun tmdbRequest(url: String): JSONArray {
        return try {
            val (code, body) = Pulse.httpGet(url)
            if (code != 200) return JSONArray()
            JSONObject(body).optJSONArray("results") ?: JSONArray()
        } catch (_: Exception) {
            JSONArray()
        }
    }

    private fun tmdbItem(o: JSONObject): JSONObject {
        val mt = if (o.has("media_type")) o.optString("media_type")
        else if (o.has("title")) "movie" else "tv"
        val pid = (if (mt == "tv") "t" else "m") + o.optLong("id")
        val poster = o.optString("poster_path", "")
        val backdrop = o.optString("backdrop_path", "")
        return JSONObject()
            .put("id", pid)
            .put("provider", "tmdb")
            .put("title", o.optString("title", o.optString("name", "Necunoscut")))
            .put(
                "year",
                o.optString("release_date", o.optString("first_air_date", "")).substringBefore('-')
            )
            .put("creator", "")
            .put("poster", if (poster.isNotEmpty()) "https://image.tmdb.org/t/p/w500$poster" else "")
            .put("backdrop", if (backdrop.isNotEmpty()) "https://image.tmdb.org/t/p/w780$backdrop" else "")
            .put("rating", o.optDouble("vote_average", 0.0))
            .put("overview", o.optString("overview", ""))
    }

    private fun tmdbBrowse(context: Context, catalog: String, page: Int): String {
        val key = tmdbKey(context)
        if (key.isEmpty()) {
            return JSONObject().put("items", JSONArray()).put("hasMore", false).toString()
        }
        val url = when (catalog) {
            "tmdb-tv" -> "https://api.themoviedb.org/3/tv/popular?api_key=$key&page=$page"
            "tmdb-week" -> "https://api.themoviedb.org/3/trending/all/week?api_key=$key&page=$page"
            else -> "https://api.themoviedb.org/3/movie/popular?api_key=$key&page=$page"
        }
        val res = tmdbRequest(url)
        val items = JSONArray()
        for (i in 0 until res.length()) {
            res.optJSONObject(i)?.let { items.put(tmdbItem(it)) }
        }
        return JSONObject().put("items", items).put("hasMore", true).toString()
    }

    private fun tmdbSearch(key: String, q: String): JSONArray {
        val res = tmdbRequest(
            "https://api.themoviedb.org/3/search/multi?api_key=$key&query=" +
                URLEncoder.encode(q, "UTF-8")
        )
        val items = JSONArray()
        for (i in 0 until res.length()) {
            res.optJSONObject(i)?.let { items.put(tmdbItem(it)) }
        }
        return items
    }

    private fun tmdbDetail(context: Context, id: String): String {
        val key = tmdbKey(context)
        if (key.isEmpty()) return err("Cheie TMDB lipsă")
        val isTv = id.startsWith("t")
        val numId = id.drop(1)
        val (code, body) = Pulse.httpGet(
            "https://api.themoviedb.org/3/" + (if (isTv) "tv" else "movie") +
                "/$numId?api_key=$key&append_to_response=credits"
        )
        if (code != 200) return err("Detaliile nu au putut fi încărcate")
        return try {
            val o = JSONObject(body)
            val cast = JSONArray()
            val castArr = o.optJSONObject("credits")?.optJSONArray("cast")
            if (castArr != null) {
                for (i in 0 until minOf(castArr.length(), 12)) {
                    castArr.optJSONObject(i)?.let { cast.put(it.optString("name")) }
                }
            }
            val genres = JSONArray()
            val gArr = o.optJSONArray("genres")
            if (gArr != null) {
                for (i in 0 until gArr.length()) {
                    gArr.optJSONObject(i)?.let { genres.put(it.optString("name", "")) }
                }
            }
            val poster = o.optString("poster_path", "")
            val backdrop = o.optString("backdrop_path", "")
            JSONObject()
                .put("provider", "tmdb")
                .put("id", id)
                .put("title", o.optString("title", o.optString("name", "Necunoscut")))
                .put("year", o.optString("release_date", o.optString("first_air_date", "")).substringBefore('-'))
                .put("creator", "")
                .put("overview", o.optString("overview", ""))
                .put("poster", if (poster.isNotEmpty()) "https://image.tmdb.org/t/p/w500$poster" else "")
                .put("backdrop", if (backdrop.isNotEmpty()) "https://image.tmdb.org/t/p/w780$backdrop" else "")
                .put("rating", o.optDouble("vote_average", 0.0))
                .put("runtime", o.optInt("runtime", 0))
                .put("genres", genres)
                .put("cast", cast)
                .put("streams", JSONArray())
                .put("tracks", JSONArray())
                .put("downloads", JSONArray())
                .put("findQuery", o.optString("title", o.optString("name", "")))
                .toString()
        } catch (t: Throwable) {
            err(t.message ?: "eroare de parsare")
        }
    }

    // ---------- CSX extensions ----------

    private fun csxProviders(context: Context): List<JSONObject> {
        val out = ArrayList<JSONObject>()
        try {
            val dir = File(context.filesDir, "providers")
            val files = dir.listFiles { f -> f.extension.lowercase() == "json" } ?: return out
            for (f in files) {
                try {
                    val o = JSONObject(f.readText())
                    if (o.optString("id").isNotEmpty() && o.has("catalogs")) out.add(o)
                } catch (_: Exception) {
                }
            }
        } catch (_: Exception) {
        }
        return out
    }

    /** Minimal dot-path JSON evaluator used by CSX mappings. */
    private fun path(root: Any?, p: String): Any? {
        var cur: Any? = root
        for (seg in p.split(".")) {
            if (seg.isEmpty()) continue
            cur = when (cur) {
                is JSONObject -> cur.opt(seg)
                is JSONArray -> {
                    val array = cur
                    seg.toIntOrNull()?.let { i ->
                        if (i >= 0 && i < array.length()) array.opt(i) else null
                    }
                }
                else -> null
            } ?: return null
        }
        return cur
    }

    private fun csxApplyList(list: JSONArray?, provider: String, map: JSONObject): JSONArray {
        val out = JSONArray()
        if (list == null) return out
        for (i in 0 until list.length()) {
            val it = list.optJSONObject(i) ?: continue
            val idp = path(it, map.optString("id", "id")) ?: continue
            out.put(
                JSONObject()
                    .put("id", idp.toString())
                    .put("provider", provider)
                    .put(
                        "title",
                        path(it, map.optString("title", "title"))?.toString() ?: "Necunoscut"
                    )
                    .put("poster", path(it, map.optString("poster", "poster"))?.toString() ?: "")
                    .put("year", path(it, map.optString("year", "year"))?.toString() ?: "")
            )
        }
        return out
    }

    private fun csxBrowse(context: Context, provider: String, catalog: String, page: Int): String {
        val empty = JSONObject().put("items", JSONArray()).put("hasMore", false).toString()
        val ext = csxProviders(context).firstOrNull { it.optString("id") == provider }
            ?: return empty
        val map = ext.optJSONObject("map") ?: JSONObject()
        val cats = ext.optJSONArray("catalogs") ?: return empty
        var cat: JSONObject? = null
        for (i in 0 until cats.length()) {
            val c = cats.optJSONObject(i) ?: continue
            if (c.optString("id") == catalog) {
                cat = c
                break
            }
        }
        val url = cat?.optString("url", "")?.replace("{page}", page.toString()) ?: ""
        if (url.isEmpty()) return empty
        val (code, body) = Pulse.httpGet(url)
        if (code != 200) return empty
        return try {
            val root = JSONObject(body)
            val items = path(root, map.optString("items", "results")) as? JSONArray
            JSONObject()
                .put("items", csxApplyList(items, provider, map))
                .put("hasMore", true)
                .toString()
        } catch (_: Exception) {
            empty
        }
    }

    private fun csxSearch(context: Context, ext: JSONObject, q: String): JSONArray {
        val map = ext.optJSONObject("map") ?: JSONObject()
        val url = ext.optString("search", "")
        if (url.isEmpty()) return JSONArray()
        val full = url.replace("{query}", URLEncoder.encode(q, "UTF-8"))
        val (code, body) = Pulse.httpGet(full)
        if (code != 200) return JSONArray()
        return try {
            val root = JSONObject(body)
            val items = path(root, map.optString("items", "results")) as? JSONArray
            csxApplyList(items, ext.optString("id"), map)
        } catch (_: Exception) {
            JSONArray()
        }
    }

    private fun csxDetail(context: Context, provider: String, id: String): String {
        val ext = csxProviders(context).firstOrNull { it.optString("id") == provider }
            ?: return err("Provider necunoscut")
        val map = ext.optJSONObject("map") ?: JSONObject()
        val url = ext.optString("detail", "").replace("{id}", URLEncoder.encode(id, "UTF-8"))
        if (url.isEmpty()) return err("Extensia nu definește un endpoint detail")
        val (code, body) = Pulse.httpGet(url)
        if (code != 200) return err("Eroare de rețea")
        return try {
            val root = JSONObject(body)
            val streams = JSONArray()
            val sArr = path(root, map.optString("streams", "streams")) as? JSONArray
            if (sArr != null) {
                for (i in 0 until sArr.length()) {
                    val s = sArr.optJSONObject(i) ?: continue
                    val u = path(s, map.optString("stream.url", "url"))?.toString() ?: continue
                    streams.put(
                        JSONObject()
                            .put(
                                "label",
                                path(s, map.optString("stream.label", "label"))?.toString() ?: "Sursă"
                            )
                            .put("url", u)
                            .put("kind", "direct")
                    )
                }
            }
            JSONObject()
                .put("provider", provider)
                .put("id", id)
                .put("title", path(root, map.optString("title", "title"))?.toString() ?: "Necunoscut")
                .put("overview", path(root, map.optString("overview", "overview"))?.toString() ?: "")
                .put("poster", path(root, map.optString("poster", "poster"))?.toString() ?: "")
                .put("streams", streams)
                .put("tracks", JSONArray())
                .put("downloads", JSONArray())
                .toString()
        } catch (t: Throwable) {
            err(t.message ?: "eroare de parsare")
        }
    }

    // ---------- helpers ----------

    private fun ok(): String = JSONObject().put("ok", true).toString()

    private fun err(msg: String): String =
        JSONObject().put("error", msg.replace('"', '\'').replace('\n', ' ').take(300)).toString()
}
