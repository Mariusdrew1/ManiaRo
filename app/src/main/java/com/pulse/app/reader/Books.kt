package com.pulse.app.reader

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.pulse.app.util.Pulse
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipFile

private val IMAGE_EXT = setOf("jpg", "jpeg", "png", "webp", "bmp", "gif", "avif")

/**
 * Scans device book folders (CBZ / PDF / EPUB / image folders),
 * keeps a persisted index and reading progress.
 */
object BookLibrary {
    private var indexFile: File? = null
    private var progressFile: File? = null
    private val books = LinkedHashMap<String, JSONObject>()
    @Volatile
    private var lastScan = 0L

    fun init(context: Context) {
        if (indexFile != null) return
        synchronized(this) {
            if (indexFile != null) return
            indexFile = File(context.filesDir, "books-index.json")
            progressFile = File(context.filesDir, "reader-progress.json")
            try {
                if (indexFile!!.exists()) {
                    val arr = JSONArray(indexFile!!.readText())
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        books[o.optString("id")] = o
                    }
                }
            } catch (_: Exception) {
            }
        }
    }

    fun importedDir(context: Context): File {
        val d = File(context.filesDir, "books/imported")
        if (!d.exists()) d.mkdirs()
        return d
    }

    @Synchronized
    fun scan(context: Context, force: Boolean): String {
        init(context)
        if (!force && books.isNotEmpty() && System.currentTimeMillis() - lastScan < 30000) {
            return listJson()
        }
        lastScan = System.currentTimeMillis()
        val found = LinkedHashMap<String, JSONObject>()
        val roots = Pulse.booksDirs(context)
        for (root in roots) {
            if (!root.exists() || !root.canRead()) continue
            walk(root, 0, found)
        }
        books.clear()
        books.putAll(found)
        try {
            val arr = JSONArray()
            books.values.forEach { arr.put(it) }
            indexFile?.writeText(arr.toString())
        } catch (_: Exception) {
        }
        return listJson()
    }

    private fun walk(dir: File, depth: Int, out: MutableMap<String, JSONObject>) {
        if (depth > 3 || out.size > 2000) return
        val files = dir.listFiles() ?: return
        for (f in files) {
            if (out.size > 2000) return
            val name = f.name
            if (name.startsWith(".")) continue
            if (f.isDirectory) {
                val images = f.listFiles()
                    ?.count { it.isFile && it.extension.lowercase() in IMAGE_EXT } ?: 0
                if (images >= 3) {
                    putBook(out, f, "folder", images, f.lastModified())
                } else {
                    walk(f, depth + 1, out)
                }
            } else {
                val ext = f.extension.lowercase()
                val type = when (ext) {
                    "cbz", "zip" -> "cbz"
                    "pdf" -> "pdf"
                    "epub" -> "epub"
                    else -> null
                } ?: continue
                putBook(out, f, type, -1, f.lastModified())
            }
        }
    }

    private fun putBook(
        out: MutableMap<String, JSONObject>,
        file: File,
        type: String,
        pages: Int,
        modified: Long
    ) {
        val id = Pulse.sha(file.absolutePath + ":" + file.length() + ":" + modified)
        val known = books[id]
        val title = if (file.isDirectory) file.name else file.nameWithoutExtension
        out[id] = JSONObject()
            .put("id", id)
            .put("path", file.absolutePath)
            .put("title", title)
            .put("type", type)
            .put("pages", known?.optInt("pages", -1) ?: pages)
            .put("size", if (file.isDirectory) 0L else file.length())
            .put("added", known?.optLong("added", 0L) ?: System.currentTimeMillis())
            .put("modified", modified)
    }

    private fun listJson(): String {
        val arr = JSONArray()
        books.values.sortedByDescending { it.optLong("added", 0L) }.forEach { arr.put(it) }
        return JSONObject().put("items", arr).toString()
    }

    fun get(bookId: String): JSONObject? = books[bookId]

    @Synchronized
    fun saveProgress(context: Context, bookId: String, json: String): String {
        init(context)
        try {
            val o = JSONObject(json)
            val all = loadProgressAll()
            all.put(bookId, o)
            progressFile?.writeText(all.toString())
        } catch (_: Exception) {
        }
        return JSONObject().put("ok", true).toString()
    }

    fun progress(context: Context, bookId: String): JSONObject? {
        init(context)
        return try {
            loadProgressAll().optJSONObject(bookId)
        } catch (_: Exception) {
            null
        }
    }

    private fun loadProgressAll(): JSONObject {
        return try {
            if (progressFile?.exists() == true) JSONObject(progressFile!!.readText()) else JSONObject()
        } catch (_: Exception) {
            JSONObject()
        }
    }
}

object BookSources {

    fun open(file: File): BookSource? {
        if (!file.exists()) return null
        val name = file.name.lowercase()
        return when {
            file.isDirectory -> FolderSource(file)
            name.endsWith(".pdf") -> PdfSource(file)
            name.endsWith(".epub") -> EpubSource(file)
            name.endsWith(".cbz") || name.endsWith(".zip") -> ZipSource(file)
            else -> null
        }
    }

    fun sourceFor(book: JSONObject?): BookSource? {
        if (book == null) return null
        return try {
            open(File(book.optString("path")))
        } catch (_: Exception) {
            null
        }
    }

    /** Natural ordering so page2 < page10. */
    fun compareNatural(a: String, b: String): Int {
        var i = 0
        var j = 0
        while (i < a.length && j < b.length) {
            val ca = a[i]
            val cb = b[j]
            if (ca.isDigit() && cb.isDigit()) {
                var ai = i
                var bj = j
                while (ai < a.length && a[ai].isDigit()) ai++
                while (bj < b.length && b[bj].isDigit()) bj++
                val na = a.substring(i, ai).trimStart('0')
                val nb = b.substring(j, bj).trimStart('0')
                if (na.length != nb.length) return na.length - nb.length
                val c = na.compareTo(nb)
                if (c != 0) return c
                i = ai
                j = bj
            } else {
                if (ca != cb) return ca - cb
                i++
                j++
            }
        }
        return (a.length - i) - (b.length - j)
    }

    fun bitmapToJpeg(bmp: Bitmap, maxW: Int, quality: Int = 84): ByteArray {
        val scaled = if (bmp.width > maxW) {
            val scale = maxW.toFloat() / bmp.width
            Bitmap.createScaledBitmap(bmp, maxW, (bmp.height * scale).toInt().coerceAtLeast(1), true)
        } else bmp
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
        return out.toByteArray()
    }

    fun decodeSampled(bytes: ByteArray, targetWidth: Int): Bitmap? {
        return try {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            if (opts.outWidth <= 0) return null
            var sample = 1
            while (opts.outWidth / (sample * 2) >= targetWidth) sample *= 2
            val opts2 = BitmapFactory.Options().apply { inSampleSize = sample }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts2)
        } catch (_: Exception) {
            null
        }
    }
}

abstract class BookSource(protected val file: File) {
    abstract fun pageCount(): Int
    abstract fun page(index: Int, targetWidth: Int): Bitmap?
    open fun chapters(): List<String> = emptyList()
    open fun chapterHtml(index: Int, bookId: String): String? = null
    open fun resource(path: String): Pair<String, ByteArray>? = null
}

/** Folder of images, ordered naturally. */
class FolderSource(private val dir: File) : BookSource(dir) {

    private fun pages(): List<File> {
        val files = dir.listFiles()
            ?.filter { it.isFile && it.extension.lowercase() in IMAGE_EXT }
            ?: emptyList()
        return files.sortedWith { a, b ->
            BookSources.compareNatural(a.name.lowercase(), b.name.lowercase())
        }
    }

    override fun pageCount(): Int = pages().size

    override fun page(index: Int, targetWidth: Int): Bitmap? {
        val list = pages()
        if (index < 0 || index >= list.size) return null
        return try {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(list[index].absolutePath, opts)
            var sample = 1
            while (opts.outWidth / (sample * 2) >= targetWidth) sample *= 2
            BitmapFactory.decodeFile(
                list[index].absolutePath,
                BitmapFactory.Options().apply { inSampleSize = sample }
            )
        } catch (_: Exception) {
            null
        }
    }
}

/** CBZ / plain ZIP archive of images. */
class ZipSource(file: File) : BookSource(file) {

    private fun entries(): List<String> {
        return try {
            ZipFile(file).use { zf ->
                val names = ArrayList<String>()
                val e = zf.entries()
                while (e.hasMoreElements()) {
                    val ze = e.nextElement()
                    if (!ze.isDirectory) {
                        val ext = ze.name.substringAfterLast('.', "").lowercase()
                        if (ext in IMAGE_EXT) names.add(ze.name)
                    }
                }
                names.sortWith { a, b -> BookSources.compareNatural(a.lowercase(), b.lowercase()) }
                names
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    override fun pageCount(): Int = entries().size

    override fun page(index: Int, targetWidth: Int): Bitmap? {
        return try {
            val list = entries()
            if (index < 0 || index >= list.size) return null
            ZipFile(file).use { zf ->
                val ze = zf.getEntry(list[index]) ?: return null
                val bytes = zf.getInputStream(ze).use { it.readBytes() }
                BookSources.decodeSampled(bytes, targetWidth)
            }
        } catch (_: Exception) {
            null
        }
    }
}

/** PDF rendered page by page with the system PdfRenderer. */
class PdfSource(file: File) : BookSource(file) {

    override fun pageCount(): Int {
        var pfd: ParcelFileDescriptor? = null
        var renderer: PdfRenderer? = null
        return try {
            pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            renderer = PdfRenderer(pfd)
            renderer.pageCount
        } catch (_: Exception) {
            -1
        } finally {
            try { renderer?.close() } catch (_: Exception) {}
            try { pfd?.close() } catch (_: Exception) {}
        }
    }

    override fun page(index: Int, targetWidth: Int): Bitmap? {
        var pfd: ParcelFileDescriptor? = null
        var renderer: PdfRenderer? = null
        var page: PdfRenderer.Page? = null
        try {
            pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            renderer = PdfRenderer(pfd)
            if (index < 0 || index >= renderer.pageCount) return null
            page = renderer.openPage(index)
            val pw = page.width
            val ph = page.height
            if (pw <= 0 || ph <= 0) return null
            val scale = targetWidth.toFloat() / pw
            val w = (pw * scale).toInt().coerceAtLeast(1)
            val h = (ph * scale).toInt().coerceAtLeast(1)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            bmp.eraseColor(-1)
            val matrix = Matrix().apply { setScale(scale, scale) }
            page.render(bmp, null, matrix, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            return bmp
        } catch (_: Exception) {
            return null
        } finally {
            try { page?.close() } catch (_: Exception) {}
            try { renderer?.close() } catch (_: Exception) {}
            try { pfd?.close() } catch (_: Exception) {}
        }
    }
}

/** EPUB: container.xml -> OPF -> spine; chapters served as sanitized HTML. */
class EpubSource(file: File) : BookSource(file) {
    override fun pageCount(): Int = chapters().size

    override fun page(index: Int, targetWidth: Int): Bitmap? = null
    private var parsed = false
    private var opfPath = ""
    private val manifest = LinkedHashMap<String, Pair<String, String>>() // id -> (href, mediaType)
    private val spine = ArrayList<String>()
    private val tocTitles = LinkedHashMap<String, String>()

    @Synchronized
    private fun parse() {
        if (parsed) return
        parsed = true
        try {
            ZipFile(file).use { zf ->
                val container = zf.getEntry("META-INF/container.xml") ?: return
                val xml = zf.getInputStream(container)?.bufferedReader()?.readText() ?: return
                opfPath = Regex("full-path=\"([^\"]+)\"").find(xml)?.groupValues?.get(1) ?: return
                val opfEntry = zf.getEntry(opfPath) ?: return
                val opf = zf.getInputStream(opfEntry)?.bufferedReader()?.readText() ?: return
                val base = opfPath.substringBeforeLast('/', "")
                Regex("<item\\s+[^>]*>").findAll(opf).forEach { m ->
                    val tag = m.value
                    val id = Regex("id=\"([^\"]+)\"").find(tag)?.groupValues?.get(1) ?: return@forEach
                    val href = Regex("href=\"([^\"]+)\"").find(tag)?.groupValues?.get(1) ?: return@forEach
                    val mt = Regex("media-type=\"([^\"]+)\"").find(tag)?.groupValues?.get(1) ?: ""
                    manifest[id] = Pair(resolve(base, href), mt)
                }
                Regex("<itemref\\s+[^>]*>").findAll(opf).forEach { m ->
                    val idref = Regex("idref=\"([^\"]+)\"").find(m.value)?.groupValues?.get(1) ?: return@forEach
                    spine.add(idref)
                }
                val tocEntry = manifest.values.firstOrNull { it.first.endsWith("toc.ncx") }?.first
                if (tocEntry != null) {
                    val ncx = zf.getEntry(tocEntry)
                        ?.let { zf.getInputStream(it)?.bufferedReader()?.readText() } ?: return
                    Regex("<navPoint\\s+[\\s\\S]*?</navPoint>").findAll(ncx).forEach { np ->
                        val src = Regex("src=\"([^\"]+)\"").find(np.value)?.groupValues?.get(1) ?: return@forEach
                        val title = Regex("<text>([\\s\\S]*?)</text>").find(np.value)?.groupValues?.get(1)?.trim()
                        title?.let {
                            tocTitles[resolve(tocEntry.substringBeforeLast('/', ""), src.substringBefore('#'))] = it
                        }
                    }
                }
            }
        } catch (_: Exception) {
        }
    }

    private fun resolve(base: String, href: String): String {
        if (href.startsWith("/")) return href.removePrefix("/")
        val parts = (if (base.isEmpty()) href else "$base/$href").split("/")
        val stack = ArrayList<String>()
        for (p in parts) {
            when (p) {
                "", "." -> {}
                ".." -> if (stack.isNotEmpty()) stack.removeAt(stack.size - 1)
                else -> stack.add(p)
            }
        }
        return stack.joinToString("/")
    }

    override fun chapters(): List<String> {
        parse()
        return spine.mapIndexed { i, idref ->
            val href = manifest[idref]?.first ?: ""
            tocTitles[href] ?: "Capitol ${i + 1}"
        }
    }

    override fun chapterHtml(index: Int, bookId: String): String? {
        parse()
        if (index < 0 || index >= spine.size) return null
        val entry = manifest[spine[index]] ?: return null
        val okExt = entry.first.endsWith(".xhtml") || entry.first.endsWith(".html") || entry.first.endsWith(".htm")
        if (!okExt && !entry.second.contains("html")) return null
        return try {
            ZipFile(file).use { zf ->
                val ze = zf.getEntry(entry.first) ?: return null
                val html = zf.getInputStream(ze)?.bufferedReader()?.readText() ?: return null
                rewriteHtml(html, entry.first.substringBeforeLast('/', ""), bookId)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun rewriteHtml(html: String, base: String, bookId: String): String {
        var out = html.replace(Regex("<script[\\s\\S]*?</script>", RegexOption.IGNORE_CASE), "")
        out = out.replace(Regex("<link\\s[^>]*>", RegexOption.IGNORE_CASE), "")
        out = Regex("(src|href|xlink:href)=\"([^\"]+)\"").replace(out) { m ->
            val attr = m.groupValues[1]
            val v = m.groupValues[2]
            if (v.startsWith("http") || v.startsWith("#") || v.startsWith("data:")) {
                "${attr}=\"${v}\""
            } else {
                val abs = resolve(base, v.substringBefore('#'))
                "${attr}=\"/book/${bookId}/res/${Uri.encode(abs)}"
            }
        }
        val body = Regex("<body[^>]*>([\\s\\S]*?)</body>", RegexOption.IGNORE_CASE)
            .find(out)?.groupValues?.get(1) ?: out
        return "<!DOCTYPE html><html><head><meta charset=\"utf-8\">" +
            "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">" +
            "<style>" +
            "body{background:#0d0f16;color:#e6e8f0;font-family:Georgia,'Times New Roman',serif;" +
            "line-height:1.7;padding:22px 18px 64px;margin:0 auto;max-width:720px}" +
            "img{max-width:100%;height:auto;border-radius:10px;display:block;margin:12px auto}" +
            "a{color:#8b7cff}h1,h2,h3{color:#fff;font-weight:700}" +
            "table{max-width:100%;border-collapse:collapse}td,th{border:1px solid #2a2e40;padding:6px}" +
            "</style></head><body>" + body + "</body></html>"
    }

    override fun resource(path: String): Pair<String, ByteArray>? {
        parse()
        return try {
            ZipFile(file).use { zf ->
                val entry = zf.getEntry(path) ?: return null
                val bytes = zf.getInputStream(entry)?.use { it.readBytes() } ?: return null
                val ext = path.substringAfterLast('.', "").lowercase()
                val mime = when (ext) {
                    "jpg", "jpeg" -> "image/jpeg"
                    "png" -> "image/png"
                    "gif" -> "image/gif"
                    "svg" -> "image/svg+xml"
                    "webp" -> "image/webp"
                    "css" -> "text/css"
                    "ttf" -> "font/ttf"
                    "otf" -> "font/otf"
                    "woff" -> "font/woff"
                    "woff2" -> "font/woff2"
                    else -> "application/octet-stream"
                }
                Pair(mime, bytes)
            }
        } catch (_: Exception) {
            null
        }
    }
}
