package com.pulse.app.playback

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import org.json.JSONArray
import org.json.JSONObject

/**
 * Background music playback with a Media3 session (notification controls,
 * audio focus, becoming-noisy handling).
 */
class PulsePlaybackService : MediaSessionService() {
    private var mediaSession: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                true
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
        PlaybackHost.attach(player)
        mediaSession = MediaSession.Builder(this, player).build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val p = PlaybackHost.player
        if (p == null || !p.playWhenReady || p.mediaItemCount == 0) {
            stopSelf()
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        PlaybackHost.detach()
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        super.onDestroy()
    }
}

/**
 * Same-process handle to the service player, plus a cached JSON snapshot
 * the JS bridge can poll cheaply.
 */
object PlaybackHost {

    @Volatile
    var player: ExoPlayer? = null
        private set

    @Volatile
    var snapshot: String = "{\"playing\":false,\"queue\":[]}"
        private set

    private val main = Handler(Looper.getMainLooper())

    fun attach(p: ExoPlayer) {
        if (player === p) return
        player?.removeListener(listener)
        player = p
        p.addListener(listener)
        refresh()
        startTicker()
    }

    fun detach() {
        player?.removeListener(listener)
        player = null
        stopTicker()
    }

    /** Runs the block on the main thread once the player is available. */
    fun withPlayer(context: Context, block: (ExoPlayer) -> Unit) {
        main.post {
            val p = player
            if (p != null) {
                block(p)
                return@post
            }
            try {
                context.startService(Intent(context, PulsePlaybackService::class.java))
            } catch (_: Exception) {
            }
            var attempts = 0
            val r = object : Runnable {
                override fun run() {
                    val pp = player
                    if (pp != null) block(pp)
                    else if (++attempts < 50) main.postDelayed(this, 100)
                }
            }
            main.postDelayed(r, 50)
        }
    }

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            refresh()
        }
    }

    fun refresh() {
        val p = player ?: return
        main.post {
            runCatching { snapshot = snapshotOf(p) }
        }
    }

    private var tickerOn = false
    private val ticker = object : Runnable {
        override fun run() {
            val p = player
            if (p != null && p.isPlaying) {
                runCatching { snapshot = snapshotOf(p) }
            }
            if (tickerOn) main.postDelayed(this, 500)
        }
    }

    @Synchronized
    private fun startTicker() {
        if (tickerOn) return
        tickerOn = true
        main.post(ticker)
    }

    @Synchronized
    private fun stopTicker() {
        tickerOn = false
        main.removeCallbacks(ticker)
    }

    private fun snapshotOf(p: ExoPlayer): String {
        val queue = JSONArray()
        val count = p.mediaItemCount
        for (i in 0 until count) {
            val item = p.getMediaItemAt(i)
            val md = item.mediaMetadata
            val extras = md.extras
            queue.put(
                JSONObject()
                    .put("id", item.mediaId)
                    .put("title", md.title ?: "")
                    .put("artist", md.artist ?: "")
                    .put("album", md.albumTitle ?: "")
                    .put("duration", extras?.getLong("durationMs") ?: 0L)
                    .put(
                        "art",
                        extras?.getString("albumId")?.takeIf { it.isNotEmpty() }
                            ?.let { "/art/album/$it" } ?: ""
                    )
            )
        }
        val duration = p.duration
        return JSONObject()
            .put("playing", p.isPlaying)
            .put("playWhenReady", p.playWhenReady)
            .put("position", p.currentPosition)
            .put("duration", if (duration < 0) 0L else duration)
            .put("buffered", p.bufferedPosition)
            .put("shuffle", p.shuffleModeEnabled)
            .put("repeat", p.repeatMode)
            .put("index", p.currentMediaItemIndex)
            .put("queue", queue)
            .toString()
    }

    fun command(context: Context, cmd: String, arg: String) {
        withPlayer(context) { p ->
            when (cmd) {
                "play" -> p.play()
                "pause" -> p.pause()
                "toggle" -> if (p.isPlaying) p.pause() else p.play()
                "next" -> if (p.hasNextMediaItem()) p.seekToNextMediaItem()
                "prev" -> if (p.hasPreviousMediaItem()) p.seekToPreviousMediaItem()
                "seekTo" -> p.seekTo(arg.toLongOrNull() ?: 0L)
                "shuffle" -> p.shuffleModeEnabled = arg == "true"
                "repeat" -> p.repeatMode = (arg.toIntOrNull() ?: 0).coerceIn(0, 2)
                "playIndex" -> {
                    val i = arg.toIntOrNull() ?: 0
                    if (i in 0 until p.mediaItemCount) {
                        p.seekTo(i, 0L)
                        p.play()
                    }
                }
                "stop" -> {
                    p.stop()
                    p.clearMediaItems()
                }
            }
            refresh()
        }
    }

    fun loadQueue(context: Context, tracksJson: String, startIndex: Int) {
        withPlayer(context) { p ->
            try {
                val arr = JSONArray(tracksJson)
                val items = ArrayList<MediaItem>(arr.length())
                for (i in 0 until arr.length()) {
                    val t = arr.getJSONObject(i)
                    val extras = Bundle().apply {
                        putString("albumId", t.optString("albumId", ""))
                        putLong("durationMs", t.optLong("duration", 0L))
                    }
                    val md = MediaMetadata.Builder()
                        .setTitle(t.optString("title", ""))
                        .setArtist(t.optString("artist", ""))
                        .setAlbumTitle(t.optString("album", ""))
                        .setExtras(extras)
                    val albumId = t.optString("albumId", "")
                    if (albumId.isNotEmpty()) {
                        md.setArtworkUri(
                            Uri.parse("content://media/external/audio/albumart/$albumId")
                        )
                    }
                    items.add(
                        MediaItem.Builder()
                            .setMediaId(t.optString("id", "i$i"))
                            .setUri(Uri.parse(t.optString("uri", "")))
                            .setMediaMetadata(md.build())
                            .build()
                    )
                }
                if (items.isNotEmpty()) {
                    val idx = startIndex.coerceIn(0, items.size - 1)
                    p.setMediaItems(items, idx, 0L)
                    p.prepare()
                    p.play()
                }
            } catch (_: Exception) {
            }
            refresh()
        }
    }
}
