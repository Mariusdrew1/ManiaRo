package com.pulse.app.web

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Size
import android.webkit.WebResourceResponse
import com.pulse.app.reader.BookLibrary
import com.pulse.app.reader.BookSources
import com.pulse.app.util.Pulse
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipFile

/**
 * Serves resources from the local pulse host to the WebView:
 *  /art/album/{id}      embedded album artwork
 *  /art/video/{id}      video thumbnail
 *  /book/{id}/cover     book cover (first page / epub cover image)
 *  /book/{id}/page/{n}  rendered page (CBZ / PDF / folder)
 *  /book/{id}/chapter/{n}  epub chapter HTML (image refs rewritten)
 *  /book/{id}/res/{path}   epub resource (images, fonts, css)
 *  /proxy?u={url}       remote image proxy (no CORS, proper UA)
 */
object PulseResources {

    private class Entry(val mime: String, val data: ByteArray)

    private val cache = LinkedHashMap<String, Entry>()
    private var cacheBytes = 0L
    private val MAX_CACHE = 32L * 1024 * 1024
    private val MAX_ENTRY = 8L * 1024 * 1024

    private val placeholderPng: ByteArray by lazy {
        val bmp = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        bmp.recycle()
        out.toByteArray()
    }

    @Synchronized
    private fun cachePut(key: String, mime: String, data: ByteArray) {
        if (data.size > MAX_ENTRY) return
        if (cache.containsKey(key)) return
        cache[key] = Entry(mime, data)
        cacheBytes += data.size
        while (cacheBytes > MAX_CACHE && cache.isNotEmpty()) {
            val it = cache.entries.iterator()
            val eldest = it.next()
            cacheBytes -= eldest.value.data.size
            it.remove()
        }
    }

    @Synchronized
    private fun cacheGet(key: String): Entry? = cache[key]

    fun clear() {
        synchronized(this) {
            cache.clear()
            cacheBytes = 0
        }
    }

    fun handle(context: Context, url: Uri): WebResourceResponse {
        val rawPath = url.encodedPath ?: return notFound()
        if (rawPath == "/proxy") return proxy(url)
        val seg = rawPath.split("/").filter { it.isNotEmpty() }
        if (seg.isEmpty()) return notFound()
        val w = url.getQueryParameter("w")?.toIntOrNull() ?: 720
        return try {
            when {
                seg[0] == "art" && seg.size >= 3 && seg[1] == "album" ->
                    albumArt(context, seg[2].toLongOrNull() ?: -1L)
                seg[0] == "art" && seg.size >= 3 && seg[1] == "video" ->
                    videoThumb(context, seg[2].toLongOrNull() ?: -1L)
                seg[0] == "book" && seg.size >= 3 ->
                    book(seg, w)
                else -> notFound()
            }
        } catch (t: Throwable) {
            notFound()
        }
    }

    // ---------- album art ----------

    private fun albumArt(context: Context, albumId: Long): WebResourceResponse {
        val key = "album:$albumId"
        cacheGet(key)?.let { return bytes(it) }
        if (albumId >= 0) {
            try {
                val uri = ContentUris.withAppendedId(
                    Uri.parse("content://media/external/audio/albumart"), albumId
                )
                val raw = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                if (raw != null && raw.isNotEmpty()) {
                    val jpg = maybeRecompress(raw, 512)
                    cachePut(key, "image/jpeg", jpg)
                    return bytes("image/jpeg", jpg)
                }
            } catch (_: Exception) {
            }
        }
        try {
            val trackUri = findAlbumTrackUri(context, albumId) ?: return placeholder()
            val mmr = MediaMetadataRetriever()
            try {
                mmr.setDataSource(context, trackUri)
                val pic = mmr.embeddedPicture
                if (pic != null && pic.isNotEmpty()) {
                    val bmp = BookSources.decodeSampled(pic, 512)
                    if (bmp != null) {
                        val jpg = BookSources.bitmapToJpeg(bmp, 512)
                        cachePut(key, "image/jpeg", jpg)
                        return bytes("image/jpeg", jpg)
                    }
                }
            } finally {
                try { mmr.release() } catch (_: Exception) {}
            }
        } catch (_: Exception) {
        }
        return placeholder()
    }

    private fun maybeRecompress(raw: ByteArray, target: Int): ByteArray {
        val bmp = BookSources.decodeSampled(raw, target) ?: return raw
        return BookSources.bitmapToJpeg(bmp, target)
    }

    private fun findAlbumTrackUri(context: Context, albumId: Long): Uri? {
        if (albumId < 0) return null
        return try {
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Audio.Media._ID),
                "${MediaStore.Audio.Media.ALBUM_ID}=?",
                arrayOf(albumId.toString()),
                null
            )?.use { c ->
                if (c.moveToFirst()) {
                    ContentUris.withAppendedId(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, c.getLong(0)
                    )
                } else null
            }
        } catch (_: Exception) {
            null
        }
    }

    // ---------- video thumbnails ----------

    private fun videoThumb(context: Context, videoId: Long): WebResourceResponse {
        val key = "vthumb:$videoId"
        cacheGet(key)?.let { return bytes(it) }
        if (videoId < 0) return placeholder()
        val uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, videoId)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val bmp = context.contentResolver.loadThumbnail(uri, Size(480, 270), null)
                val jpg = BookSources.bitmapToJpeg(bmp, 480)
                cachePut(key, "image/jpeg", jpg)
                return bytes("image/jpeg", jpg)
            } else {
                val path = queryVideoPath(context, videoId)
                if (path != null) {
                    @Suppress("DEPRECATION")
                    val bmp = android.media.ThumbnailUtils.createVideoThumbnail(
                        path, MediaStore.Images.Thumbnails.MINI_KIND
                    )
                    if (bmp != null) {
                        val jpg = BookSources.bitmapToJpeg(bmp, 480)
                        cachePut(key, "image/jpeg", jpg)
                        return bytes("image/jpeg", jpg)
                    }
                }
            }
        } catch (_: Exception) {
        }
        return placeholder()
    }

    @Suppress("DEPRECATION")
    private fun queryVideoPath(context: Context, videoId: Long): String? {
        return try {
            context.contentResolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Video.Media.DATA),
                "${MediaStore.Video.Media._ID}=?",
                arrayOf(videoId.toString()),
                null
            )?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        } catch (_: Exception) {
            null
        }
    }

    // ---------- books ----------

    private fun book(seg: List<String>, w: Int): WebResourceResponse {
        val id = Uri.decode(seg[1])
        val book = BookLibrary.get(id) ?: return notFound()
        return when {
            seg[2] == "cover" -> bookCover(book, w)
            seg[2] == "page" && seg.size >= 4 -> bookPage(book, seg[3].toIntOrNull() ?: 0, w)
            seg[2] == "chapter" && seg.size >= 4 -> bookChapter(book, seg[3].toIntOrNull() ?: 0, id)
            seg[2] == "res" && seg.size >= 4 ->
                bookRes(book, Uri.decode(seg.subList(3, seg.size).joinToString("/")))
            else -> notFound()
        }
    }

    private fun bookCover(book: JSONObject, w: Int): WebResourceResponse {
        val key = "bcover:${book.optString("id")}:$w"
        cacheGet(key)?.let { return bytes(it) }
        val type = book.optString("type")
        val path = book.optString("path")
        val bmp: Bitmap? = when (type) {
            "epub" -> epubCover(path)
            else -> BookSources.sourceFor(book)?.page(0, w)
        }
        if (bmp == null) return placeholder()
        val jpg = BookSources.bitmapToJpeg(bmp, w)
        cachePut(key, "image/jpeg", jpg)
        return bytes("image/jpeg", jpg)
    }

    private fun epubCover(path: String): Bitmap? {
        return try {
            ZipFile(File(path)).use { zf ->
                val images = ArrayList<String>()
                val e = zf.entries()
                while (e.hasMoreElements()) {
                    val ze = e.nextElement()
                    if (!ze.isDirectory) {
                        val ext = ze.name.substringAfterLast('.', "").lowercase()
                        if (ext == "jpg" || ext == "jpeg" || ext == "png" || ext == "webp") {
                            images.add(ze.name)
                        }
                    }
                }
                val cover = images.firstOrNull { it.contains("cover", ignoreCase = true) }
                    ?: images.sortedWith { a, b ->
                        BookSources.compareNatural(a.lowercase(), b.lowercase())
                    }.firstOrNull()
                    ?: return null
                val entry = zf.getEntry(cover) ?: return null
                val bytes = zf.getInputStream(entry).use { it.readBytes() }
                BookSources.decodeSampled(bytes, 512)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun bookPage(book: JSONObject, index: Int, w: Int): WebResourceResponse {
        val key = "bpage:${book.optString("id")}:$index:$w"
        cacheGet(key)?.let { return bytes(it) }
        val src = BookSources.sourceFor(book) ?: return notFound()
        val bmp = src.page(index, w) ?: return notFound()
        val jpg = BookSources.bitmapToJpeg(bmp, w)
        cachePut(key, "image/jpeg", jpg)
        return bytes("image/jpeg", jpg)
    }

    private fun bookChapter(book: JSONObject, index: Int, id: String): WebResourceResponse {
        val src = BookSources.sourceFor(book) ?: return notFound()
        val html = src.chapterHtml(index, id) ?: return notFound()
        return bytes("text/html", html.toByteArray(Charsets.UTF_8))
    }

    private fun bookRes(book: JSONObject, path: String): WebResourceResponse {
        val src = BookSources.sourceFor(book) ?: return notFound()
        val pair = src.resource(path) ?: return notFound()
        return bytes(pair.first, pair.second)
    }

    // ---------- remote proxy ----------

    private fun proxy(url: Uri): WebResourceResponse {
        val target = url.getQueryParameter("u") ?: return notFound()
        if (!target.startsWith("http://") && !target.startsWith("https://")) return notFound()
        val key = "px:$target"
        cacheGet(key)?.let { return bytes(it) }
        val pair = Pulse.httpGetBytes(target) ?: return notFound()
        cachePut(key, pair.first, pair.second)
        return bytes(pair.first, pair.second)
    }

    // ---------- helpers ----------

    private fun bytes(e: Entry): WebResourceResponse =
        WebResourceResponse(e.mime, null, ByteArrayInputStream(e.data))

    private fun bytes(mime: String, data: ByteArray): WebResourceResponse =
        WebResourceResponse(mime, null, ByteArrayInputStream(data))

    private fun notFound(): WebResourceResponse =
        WebResourceResponse(
            "text/plain", "utf-8", 404, "Not Found",
            mapOf(), ByteArrayInputStream(ByteArray(0))
        )

    private fun placeholder(): WebResourceResponse =
        bytes("image/png", placeholderPng)
}
