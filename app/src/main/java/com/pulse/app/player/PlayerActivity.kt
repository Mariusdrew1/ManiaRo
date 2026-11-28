package com.pulse.app.player

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ProgressBar
import android.widget.SeekBar
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import com.pulse.app.Events
import com.pulse.app.R
import org.json.JSONArray
import org.json.JSONObject

/**
 * Immersive Media3 video player for local and streamed content.
 * Quality switching preserves position; resume info is emitted to the web UI.
 */
@androidx.annotation.OptIn(UnstableApi::class)
class PlayerActivity : AppCompatActivity() {

    companion object {
        private const val EXTRA_URL = "url"
        private const val EXTRA_TITLE = "title"
        private const val EXTRA_HEADERS = "headers"
        private const val EXTRA_FORMATS = "formats"
        private const val EXTRA_SUB = "sub"

        fun start(
            context: Context,
            url: String,
            title: String,
            headersJson: String,
            formatsJson: String,
            subUrl: String
        ) {
            val i = Intent(context, PlayerActivity::class.java)
            i.putExtra(EXTRA_URL, url)
            i.putExtra(EXTRA_TITLE, title)
            i.putExtra(EXTRA_HEADERS, headersJson)
            i.putExtra(EXTRA_FORMATS, formatsJson)
            i.putExtra(EXTRA_SUB, subUrl)
            context.startActivity(i)
        }
    }

    private lateinit var player: ExoPlayer
    private lateinit var playerView: PlayerView
    private lateinit var titleView: TextView
    private lateinit var qualityLabel: TextView
    private lateinit var posText: TextView
    private lateinit var durText: TextView
    private lateinit var seekBar: SeekBar
    private lateinit var playButton: ImageButton
    private lateinit var controls: FrameLayout
    private lateinit var buffering: ProgressBar
    private lateinit var tapHint: TextView
    private lateinit var errorText: TextView

    private var url: String = ""
    private var title: String = ""
    private var subUrl: String = ""
    private var headers: Map<String, String> = emptyMap()
    private val formats = ArrayList<Pair<String, String>>() // label -> url
    private var ended = false
    private var seekDragging = false
    private var controlsVisible = true

    private val handler = Handler(Looper.getMainLooper())
    private val hideControls = Runnable { hideControlsNow() }
    private val ticker = object : Runnable {
        override fun run() {
            updateProgress()
            handler.postDelayed(this, 500)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        hideBars()
        setContentView(R.layout.activity_player)
        bindViews()
        parseIntent()
        buildPlayer()
        playCurrent(0L)
        showControls()
    }

    private fun bindViews() {
        playerView = findViewById(R.id.player_view)
        titleView = findViewById(R.id.player_title)
        qualityLabel = findViewById(R.id.player_quality_label)
        posText = findViewById(R.id.pos_text)
        durText = findViewById(R.id.dur_text)
        seekBar = findViewById(R.id.seek_bar)
        playButton = findViewById(R.id.btn_play)
        controls = findViewById(R.id.controls)
        buffering = findViewById(R.id.buffering)
        tapHint = findViewById(R.id.tap_hint)
        errorText = findViewById(R.id.error_text)

        setupZone(findViewById(R.id.tap_zone_left), -1)
        setupZone(findViewById(R.id.tap_zone_right), 1)

        findViewById<ImageButton>(R.id.btn_back).setOnClickListener { finish() }
        findViewById<ImageButton>(R.id.btn_skip_back).setOnClickListener { skip(-1) }
        findViewById<ImageButton>(R.id.btn_skip_fwd).setOnClickListener { skip(1) }

        playButton.setOnClickListener {
            if (player.isPlaying) {
                player.pause()
            } else {
                if (player.playbackState == Player.STATE_ENDED) player.seekTo(0)
                player.play()
            }
            updatePlayIcon()
            showControls()
        }

        findViewById<ImageButton>(R.id.btn_quality).setOnClickListener { showQualityDialog() }

        seekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar, progress: Int, fromUser: Boolean) {
                if (fromUser) posText.text = formatTime(progress * 1000L)
            }

            override fun onStartTrackingTouch(sb: SeekBar) {
                seekDragging = true
                handler.removeCallbacks(hideControls)
            }

            override fun onStopTrackingTouch(sb: SeekBar) {
                seekDragging = false
                player.seekTo(sb.progress * 1000L)
                showControls()
            }
        })
    }

    private fun parseIntent() {
        url = intent.getStringExtra(EXTRA_URL) ?: ""
        title = intent.getStringExtra(EXTRA_TITLE) ?: "Redare"
        subUrl = intent.getStringExtra(EXTRA_SUB) ?: ""
        titleView.text = title
        try {
            val hj = intent.getStringExtra(EXTRA_HEADERS) ?: ""
            if (hj.isNotEmpty()) {
                val o = JSONObject(hj)
                val map = HashMap<String, String>()
                o.keys().forEach { k -> o.optString(k)?.let { v -> map[k] = v } }
                headers = map
            }
        } catch (_: Exception) {
        }
        try {
            val fj = intent.getStringExtra(EXTRA_FORMATS) ?: ""
            if (fj.isNotEmpty()) {
                val arr = JSONArray(fj)
                for (i in 0 until arr.length()) {
                    val f = arr.optJSONObject(i) ?: continue
                    val label = f.optString("label", "Calitate ${i + 1}")
                    val u = f.optString("url", "")
                    if (u.isNotEmpty()) formats.add(Pair(label, u))
                }
            }
        } catch (_: Exception) {
        }
        val currentLabel = formats.firstOrNull { it.second == url }?.first ?: ""
        qualityLabel.text = currentLabel
        findViewById<View>(R.id.btn_quality).visibility =
            if (formats.size > 1) View.VISIBLE else View.GONE
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupZone(zone: View, dir: Int) {
        val gd = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                toggleControls()
                return true
            }

            override fun onDoubleTap(e: MotionEvent): Boolean {
                skip(dir)
                return true
            }
        })
        zone.setOnTouchListener { _, ev -> gd.onTouchEvent(ev) }
    }

    private fun buildPlayer() {
        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent("Mozilla/5.0 (Linux; Android 14) PULSE/1.0")
            .setAllowCrossProtocolRedirects(true)
        if (headers.isNotEmpty()) {
            httpFactory.setDefaultRequestProperties(headers)
        }
        val dataSourceFactory = DefaultDataSource.Factory(this, httpFactory)
        player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .build()
        playerView.player = player

        player.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                buffering.visibility =
                    if (state == Player.STATE_BUFFERING) View.VISIBLE else View.GONE
                if (state == Player.STATE_ENDED) {
                    ended = true
                    showControls()
                    handler.removeCallbacks(hideControls)
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                updatePlayIcon()
                if (isPlaying) scheduleHide() else handler.removeCallbacks(hideControls)
            }

            override fun onPlayerError(error: PlaybackException) {
                showError(error.message ?: "Eroare de redare")
            }
        })

        handler.post(ticker)
        updatePlayIcon()
    }

    private fun playCurrent(startMs: Long) {
        if (url.isEmpty()) {
            showError("URL lipsă")
            return
        }
        val builder = MediaItem.Builder().setUri(Uri.parse(url))
        if (subUrl.isNotEmpty()) {
            builder.setSubtitleConfigurations(
                listOf(
                    MediaItem.SubtitleConfiguration.Builder(Uri.parse(subUrl))
                        .setMimeType(MimeTypes.TEXT_VTT)
                        .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                        .build()
                )
            )
        }
        player.setMediaItem(builder.build(), startMs)
        player.prepare()
        player.playWhenReady = true
        ended = false
    }

    private fun skip(dir: Int) {
        val dur = player.duration
        val target = player.currentPosition + dir * 10000L
        player.seekTo(target.coerceIn(0L, if (dur > 0) dur else Long.MAX_VALUE))
        tapHint.text = if (dir > 0) "+10s" else "-10s"
        tapHint.animate().alpha(1f).setDuration(120).start()
        tapHint.postDelayed({
            tapHint.animate().alpha(0f).setDuration(250).start()
        }, 450)
        showControls()
    }

    private fun showQualityDialog() {
        if (formats.size < 2) return
        val labels = formats.map { it.first }.toTypedArray()
        val sel = formats.indexOfFirst { it.second == url }.coerceAtLeast(0)
        AlertDialog.Builder(this)
            .setTitle(R.string.player_quality)
            .setSingleChoiceItems(labels, sel) { d, which ->
                d.dismiss()
                val chosen = formats[which]
                if (chosen.second != url) {
                    url = chosen.second
                    qualityLabel.text = chosen.first
                    val keep = player.currentPosition
                    playCurrent(keep)
                }
            }
            .show()
    }

    private fun updateProgress() {
        if (seekDragging) return
        val pos = player.currentPosition.coerceAtLeast(0L)
        val dur = player.duration
        posText.text = formatTime(pos)
        durText.text = if (dur > 0) formatTime(dur) else "--:--"
        if (dur > 0) {
            val totalSec = (dur / 1000).toInt()
            if (seekBar.max != totalSec) seekBar.max = totalSec
            seekBar.progress = (pos / 1000).toInt()
        }
    }

    private fun formatTime(ms: Long): String {
        val totalSec = ms / 1000
        val h = totalSec / 3600
        val m = (totalSec % 3600) / 60
        val s = totalSec % 60
        return if (h > 0) String.format("%d:%02d:%02d", h, m, s)
        else String.format("%d:%02d", m, s)
    }

    private fun toggleControls() {
        if (controlsVisible) hideControlsNow() else showControls()
    }

    private fun showControls() {
        controlsVisible = true
        controls.visibility = View.VISIBLE
        controls.alpha = 1f
        scheduleHide()
    }

    private fun scheduleHide() {
        handler.removeCallbacks(hideControls)
        if (player.isPlaying) {
            handler.postDelayed(hideControls, 3500)
        }
    }

    private fun hideControlsNow() {
        controlsVisible = false
        controls.animate().alpha(0f).setDuration(220).withEndAction {
            controls.visibility = View.GONE
        }.start()
        hideBars()
    }

    private fun hideBars() {
        val c = WindowCompat.getInsetsController(window, window.decorView)
        c.hide(WindowInsetsCompat.Type.systemBars())
        c.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }

    private fun showError(msg: String) {
        errorText.text = msg
        errorText.visibility = View.VISIBLE
        buffering.visibility = View.GONE
        tapHint.postDelayed({ finish() }, 2200)
    }

    private fun updatePlayIcon() {
        playButton.setImageResource(
            if (player.isPlaying) R.drawable.ic_pause else R.drawable.ic_play
        )
    }

    override fun onStop() {
        runCatching { player.playWhenReady = false }
        super.onStop()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        runCatching {
            val pos = player.currentPosition
            val dur = player.duration
            val nearEnd = dur > 0 && pos > dur * 95 / 100
            Events.emit(
                "video",
                JSONObject()
                    .put("title", title)
                    .put("url", intent.getStringExtra(EXTRA_URL) ?: "")
                    .put("position", pos)
                    .put("duration", dur)
                    .put("ended", ended || nearEnd)
                    .toString()
            )
        }
        runCatching { player.release() }
        super.onDestroy()
    }
}
