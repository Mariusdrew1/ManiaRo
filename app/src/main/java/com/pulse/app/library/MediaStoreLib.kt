package com.pulse.app.library

import android.content.ContentUris
import android.content.Context
import android.os.Build
import android.provider.MediaStore
import org.json.JSONArray
import org.json.JSONObject

/**
 * Scans the device MediaStore for local music and videos.
 * Videos are categorized (movies / series / anime / downloads) by folder hints.
 */
@Suppress("DEPRECATION")
object MediaStoreLib {

    fun scanMusic(context: Context): String {
        val items = JSONArray()
        val cr = context.contentResolver
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.YEAR,
            MediaStore.Audio.Media.SIZE
        )
        try {
            cr.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                "${MediaStore.Audio.Media.DURATION} >= 15000",
                null,
                "${MediaStore.Audio.Media.DATE_ADDED} DESC"
            )?.use { c ->
                val iId = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val iTitle = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val iArtist = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val iAlbum = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val iAlbumId = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val iDur = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val iYear = c.getColumnIndexOrThrow(MediaStore.Audio.Media.YEAR)
                val iSize = c.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
                var n = 0
                while (c.moveToNext() && n < 8000) {
                    val id = c.getLong(iId)
                    items.put(
                        JSONObject()
                            .put("id", id.toString())
                            .put(
                                "uri",
                                ContentUris.withAppendedId(
                                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id
                                ).toString()
                            )
                            .put("title", cleanTitle(c.getString(iTitle)))
                            .put("artist", cleanArtist(c.getString(iArtist)))
                            .put("album", c.getString(iAlbum)?.takeIf { it.isNotBlank() } ?: "Necunoscut")
                            .put("albumId", c.getLong(iAlbumId).toString())
                            .put("duration", c.getLong(iDur))
                            .put("year", c.getInt(iYear))
                            .put("size", c.getLong(iSize))
                    )
                    n++
                }
            }
        } catch (_: Exception) {
        }
        return JSONObject().put("items", items).toString()
    }

    fun scanVideos(context: Context): String {
        val items = JSONArray()
        val cr = context.contentResolver
        val hasQ = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
        val projection = mutableListOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.TITLE,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.DATE_MODIFIED,
            MediaStore.Video.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.DATA
        )
        if (hasQ) {
            projection.add(MediaStore.Video.Media.RELATIVE_PATH)
            projection.add(MediaStore.Video.Media.WIDTH)
            projection.add(MediaStore.Video.Media.HEIGHT)
        }
        try {
            cr.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                projection.toTypedArray(),
                null,
                null,
                "${MediaStore.Video.Media.DATE_ADDED} DESC"
            )?.use { c ->
                val iId = c.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val iTitle = c.getColumnIndexOrThrow(MediaStore.Video.Media.TITLE)
                val iName = c.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val iDur = c.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                val iDate = c.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_MODIFIED)
                val iBucket = c.getColumnIndexOrThrow(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
                val iSize = c.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                val iData = c.getColumnIndex(MediaStore.Video.Media.DATA)
                val iRel = if (hasQ) c.getColumnIndex(MediaStore.Video.Media.RELATIVE_PATH) else -1
                val iW = if (hasQ) c.getColumnIndex(MediaStore.Video.Media.WIDTH) else -1
                val iH = if (hasQ) c.getColumnIndex(MediaStore.Video.Media.HEIGHT) else -1
                var n = 0
                while (c.moveToNext() && n < 4000) {
                    val id = c.getLong(iId)
                    val display = c.getString(iName) ?: ""
                    val title = c.getString(iTitle)?.takeIf { it.isNotBlank() } ?: display
                    val rel = if (iRel >= 0) (c.getString(iRel) ?: "") else ""
                    val bucket = c.getString(iBucket) ?: ""
                    val data = if (iData >= 0) (c.getString(iData) ?: "") else ""
                    val hay = "$rel/$bucket/$display/$data"
                    items.put(
                        JSONObject()
                            .put("id", id.toString())
                            .put(
                                "uri",
                                ContentUris.withAppendedId(
                                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id
                                ).toString()
                            )
                            .put("title", if (title.isBlank()) "Necunoscut" else title)
                            .put("duration", c.getLong(iDur))
                            .put("dateModified", c.getLong(iDate))
                            .put("bucket", bucket)
                            .put("category", categoryOf(hay))
                            .put("size", c.getLong(iSize))
                            .put("width", if (iW >= 0) c.getInt(iW) else 0)
                            .put("height", if (iH >= 0) c.getInt(iH) else 0)
                    )
                    n++
                }
            }
        } catch (_: Exception) {
        }
        return JSONObject().put("items", items).toString()
    }

    fun categoryOf(hay: String?): String {
        val s = hay?.lowercase() ?: return "movies"
        return when {
            s.contains("anime") -> "anime"
            s.contains("seriale") || s.contains("series") || s.contains("season") ||
                s.contains("/tv/") || s.contains("tv shows") || s.contains("ep.") || s.contains("s0") || s.contains("s1") -> "series"
            s.contains("download") -> "downloads"
            else -> "movies"
        }
    }

    private fun cleanTitle(t: String?): String {
        val v = t?.trim().orEmpty()
        return if (v.isEmpty()) "Necunoscut" else v
    }

    private fun cleanArtist(a: String?): String {
        val v = a?.trim().orEmpty()
        return if (v.isEmpty() || v == "<unknown>") "Artist necunoscut" else v
    }
}
