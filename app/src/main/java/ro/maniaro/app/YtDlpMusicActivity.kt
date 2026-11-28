package ro.maniaro.app

import android.content.ContentValues
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.delay
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.util.concurrent.Executors

private val MusicBg = Color(0xFF090A10)
private val MusicPanel = Color(0xFF191B25)
private val MusicMuted = Color(0xFF9A9CAA)
private val MusicRed = Color(0xFFE52E45)

private data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val url: String,
    val thumbnail: String?,
    val duration: String
)

class YtDlpMusicActivity : ComponentActivity() {
    private val worker = Executors.newSingleThreadExecutor()
    private lateinit var player: ExoPlayer

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        player = ExoPlayer.Builder(this).build()
        window.statusBarColor = android.graphics.Color.rgb(9, 10, 16)
        window.navigationBarColor = android.graphics.Color.rgb(9, 10, 16)

        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = MusicRed, background = MusicBg, surface = MusicPanel)) {
                val app = application as ManiaRoApplication
                var toolsReady by remember { mutableStateOf(app.mediaToolsReady) }
                var query by remember { mutableStateOf("") }
                var tracks by remember { mutableStateOf(emptyList<Track>()) }
                var recentQueries by remember { mutableStateOf(loadRecentQueries()) }
                var recentTracks by remember { mutableStateOf(loadRecentTracks()) }
                var selectedTrack by remember { mutableStateOf<Track?>(null) }
                var status by remember { mutableStateOf("Caută melodii, artiști sau albume") }
                var busy by remember { mutableStateOf(false) }
                var progress by remember { mutableFloatStateOf(0f) }
                var isPlaying by remember { mutableStateOf(false) }

                LaunchedEffect(Unit) {
                    while (!toolsReady && app.mediaToolsError == null) {
                        delay(350)
                        toolsReady = app.mediaToolsReady
                    }
                    if (!toolsReady) status = app.mediaToolsError ?: "Inițializarea motorului media a eșuat."
                }

                fun saveRecentQuery(term: String) {
                    recentQueries = (listOf(term) + recentQueries.filterNot { it.equals(term, true) }).take(8)
                    getSharedPreferences("music", MODE_PRIVATE).edit()
                        .putString("recent_queries", recentQueries.joinToString("\n")).apply()
                }

                fun saveRecentTrack(track: Track) {
                    recentTracks = (listOf(track) + recentTracks.filterNot { it.id == track.id }).take(12)
                    val json = JSONObject().put("tracks", org.json.JSONArray().apply {
                        recentTracks.forEach { item ->
                            put(JSONObject().put("id", item.id).put("title", item.title).put("artist", item.artist)
                                .put("url", item.url).put("thumbnail", item.thumbnail).put("duration", item.duration))
                        }
                    })
                    getSharedPreferences("music", MODE_PRIVATE).edit().putString("recent_tracks", json.toString()).apply()
                }

                fun searchMusic(term: String) {
                    val cleaned = term.trim()
                    if (cleaned.isEmpty() || busy || !toolsReady) return
                    query = cleaned
                    busy = true
                    progress = 0f
                    tracks = emptyList()
                    status = "Caută în YouTube…"
                    saveRecentQuery(cleaned)
                    worker.execute {
                        try {
                            val request = YoutubeDLRequest("ytsearch15:$cleaned").apply {
                                addOption("--flat-playlist")
                                addOption("--dump-single-json")
                                addOption("--no-warnings")
                            }
                            val raw = YoutubeDL.getInstance().execute(request).out
                            val root = JSONObject(raw)
                            val entries = root.optJSONArray("entries")
                            val found = buildList {
                                if (entries != null) {
                                    for (index in 0 until entries.length()) {
                                        val item = entries.optJSONObject(index) ?: continue
                                        val id = item.optString("id").takeIf { it.isNotBlank() } ?: continue
                                        val mediaUrl = item.optString("webpage_url").takeIf { it.startsWith("http") }
                                            ?: "https://www.youtube.com/watch?v=$id"
                                        val seconds = item.optDouble("duration", 0.0).toInt()
                                        add(
                                            Track(
                                                id = id,
                                                title = item.optString("title", "Titlu necunoscut"),
                                                artist = item.optString("channel", item.optString("uploader", "YouTube")),
                                                url = mediaUrl,
                                                thumbnail = item.optString("thumbnail").takeIf { it.startsWith("http") },
                                                duration = if (seconds > 0) "%d:%02d".format(seconds / 60, seconds % 60) else ""
                                            )
                                        )
                                    }
                                }
                            }
                            runOnUiThread {
                                tracks = found
                                status = if (found.isEmpty()) "Nu s-au găsit rezultate. Încearcă altă căutare." else "${found.size} melodii găsite"
                                busy = false
                            }
                        } catch (error: Exception) {
                            runOnUiThread {
                                status = error.localizedMessage ?: "Căutarea a eșuat."
                                busy = false
                            }
                        }
                    }
                }

                fun playTrack(track: Track) {
                    if (busy || !toolsReady) return
                    busy = true
                    status = "Se pregătește redarea…"
                    worker.execute {
                        try {
                            val request = YoutubeDLRequest(track.url).apply { addOption("-f", "bestaudio/best") }
                            val info = YoutubeDL.getInstance().getInfo(request)
                            val streamUrl = info.url ?: throw IllegalStateException("yt-dlp nu a returnat un flux audio")
                            val headers = info.httpHeaders ?: emptyMap()
                            val httpFactory = DefaultHttpDataSource.Factory()
                                .setAllowCrossProtocolRedirects(true)
                                .setDefaultRequestProperties(headers)
                            val dataSourceFactory = DefaultDataSource.Factory(this, httpFactory)
                            val mediaSource = DefaultMediaSourceFactory(dataSourceFactory)
                                .createMediaSource(MediaItem.fromUri(streamUrl))
                            val playing = track.copy(title = info.title?.takeIf { it.isNotBlank() } ?: track.title)
                            runOnUiThread {
                                player.setMediaSource(mediaSource)
                                player.prepare()
                                player.play()
                                selectedTrack = playing
                                saveRecentTrack(playing)
                                isPlaying = true
                                status = "Redare"
                                busy = false
                            }
                        } catch (error: Exception) {
                            runOnUiThread {
                                status = error.localizedMessage ?: "Nu s-a putut porni redarea."
                                busy = false
                            }
                        }
                    }
                }

                fun downloadTrack(track: Track) {
                    if (busy || !toolsReady) return
                    busy = true
                    progress = 0f
                    status = "Se descarcă ${track.title}…"
                    worker.execute {
                        var pendingUri: Uri? = null
                        try {
                            val tempDir = File(cacheDir, "music-downloads").apply { mkdirs() }
                            tempDir.listFiles()?.forEach { it.delete() }
                            val request = YoutubeDLRequest(track.url).apply {
                                addOption("--no-playlist")
                                addOption("-x")
                                addOption("--audio-format", "mp3")
                                addOption("--output", File(tempDir, "%(id)s.%(ext)s").absolutePath)
                            }
                            YoutubeDL.getInstance().execute(request, "ManiaRoMusicDownload", { value, _, _ ->
                                runOnUiThread { progress = (value / 100f).coerceIn(0f, 1f) }
                            })
                            val output = tempDir.listFiles()?.firstOrNull { it.extension.equals("mp3", true) }
                                ?: throw IllegalStateException("yt-dlp nu a produs un fișier MP3")

                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                val values = ContentValues().apply {
                                    put(MediaStore.Audio.Media.DISPLAY_NAME, safeFileName(track.title) + ".mp3")
                                    put(MediaStore.Audio.Media.MIME_TYPE, "audio/mpeg")
                                    put(MediaStore.Audio.Media.RELATIVE_PATH, "Music/ManiaRo")
                                    put(MediaStore.Audio.Media.IS_PENDING, 1)
                                }
                                val uri = contentResolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
                                    ?: throw IllegalStateException("Nu s-a putut crea fișierul în Music/ManiaRo")
                                pendingUri = uri
                                contentResolver.openOutputStream(uri)?.use { destination ->
                                    FileInputStream(output).use { source -> source.copyTo(destination) }
                                } ?: throw IllegalStateException("Nu s-a putut salva fișierul audio")
                                val complete = ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }
                                contentResolver.update(uri, complete, null, null)
                            } else {
                                val directory = getExternalFilesDir(Environment.DIRECTORY_MUSIC)
                                    ?: throw IllegalStateException("Folderul Music nu este disponibil")
                                FileInputStream(output).use { source ->
                                    File(directory, safeFileName(track.title) + ".mp3").outputStream().use(source::copyTo)
                                }
                            }
                            runOnUiThread {
                                busy = false
                                progress = 1f
                                status = "Descărcat: ${safeFileName(track.title)}.mp3 · Music/ManiaRo"
                            }
                        } catch (error: Exception) {
                            pendingUri?.let { runCatching { contentResolver.delete(it, null, null) } }
                            runOnUiThread {
                                busy = false
                                status = error.localizedMessage ?: "Descărcarea a eșuat."
                            }
                        }
                    }
                }

                Scaffold(
                    containerColor = MusicBg,
                    topBar = {
                        TopAppBar(
                            title = {
                                Column {
                                    Text("Pulse Music", color = Color.White, fontWeight = FontWeight.Bold)
                                    Text("Căutare · recente · recomandări", color = MusicMuted, fontSize = 12.sp)
                                }
                            },
                            navigationIcon = {
                                IconButton(onClick = { finish() }) {
                                    Icon(Icons.Filled.ArrowBack, contentDescription = "Înapoi", tint = Color.White)
                                }
                            }
                        )
                    },
                    bottomBar = {
                        selectedTrack?.let { track ->
                            Surface(color = MusicPanel, modifier = Modifier.fillMaxWidth()) {
                                Column {
                                    Row(Modifier.padding(horizontal = 14.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                                        AsyncImage(model = track.thumbnail, contentDescription = null, modifier = Modifier.size(46.dp).clip(RoundedCornerShape(8.dp)))
                                        Spacer(Modifier.width(10.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(track.title, color = Color.White, maxLines = 1, fontWeight = FontWeight.SemiBold)
                                            Text(track.artist, color = MusicMuted, maxLines = 1, fontSize = 12.sp)
                                        }
                                        IconButton(onClick = {
                                            if (player.isPlaying) { player.pause(); isPlaying = false }
                                            else { player.play(); isPlaying = true }
                                        }) {
                                            Icon(if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow, contentDescription = "Redare", tint = Color.White)
                                        }
                                    }
                                    AndroidView(
                                        modifier = Modifier.fillMaxWidth().height(1.dp),
                                        factory = { PlayerView(it).apply { player = this@YtDlpMusicActivity.player; useController = false } }
                                    )
                                }
                            }
                        }
                    }
                ) { insets ->
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(insets),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 22.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            OutlinedTextField(
                                value = query,
                                onValueChange = { query = it },
                                modifier = Modifier.fillMaxWidth(),
                                enabled = toolsReady && !busy,
                                singleLine = true,
                                label = { Text("Caută melodii, artiști, albume") },
                                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                                trailingIcon = {
                                    IconButton(onClick = { searchMusic(query) }, enabled = toolsReady && !busy) {
                                        Icon(Icons.Filled.Search, contentDescription = "Caută", tint = MusicRed)
                                    }
                                },
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { searchMusic(query) })
                            )
                        }
                        item {
                            if (!toolsReady && app.mediaToolsError == null) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MusicRed)
                                    Text("Se pornește motorul muzical…", color = MusicMuted, fontSize = 13.sp)
                                }
                            } else if (app.mediaToolsError != null) {
                                Text("Eroare yt-dlp: ${app.mediaToolsError}", color = MusicRed, fontSize = 13.sp)
                            } else {
                                Text(status, color = MusicMuted, fontSize = 13.sp)
                            }
                        }
                        if (busy) item { LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth()) }

                        if (tracks.isNotEmpty()) {
                            item { MusicSectionTitle("Rezultate") }
                            items(tracks, key = { it.id }) { track ->
                                TrackRow(track, onPlay = { playTrack(track) }, onDownload = { downloadTrack(track) }, enabled = !busy)
                            }
                        } else {
                            if (recentTracks.isNotEmpty()) {
                                item { MusicSectionTitle("Redate recent") }
                                items(recentTracks, key = { "recent-${it.id}" }) { track ->
                                    TrackRow(track, onPlay = { playTrack(track) }, onDownload = { downloadTrack(track) }, enabled = !busy)
                                }
                            }
                            if (recentQueries.isNotEmpty()) {
                                item { MusicSectionTitle("Căutări recente") }
                                items(recentQueries) { term ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                            .background(MusicPanel).clickable(enabled = !busy) { searchMusic(term) }.padding(13.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Filled.Search, null, tint = MusicMuted, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(10.dp))
                                        Text(term, color = Color.White)
                                    }
                                }
                            }
                            item { MusicSectionTitle("Descoperă genuri") }
                            item {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(listOf("Pop", "Hip-hop", "Rock"), listOf("Lo-fi", "Electronic", "Jazz")).forEach { row ->
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            row.forEach { genre ->
                                                Surface(
                                                    color = MusicPanel,
                                                    shape = CircleShape,
                                                    modifier = Modifier.clickable(enabled = toolsReady && !busy) { searchMusic(genre) }
                                                ) {
                                                    Text(genre, color = Color.White, modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp), fontSize = 13.sp)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            item { MusicSectionTitle("Recomandări de căutare") }
                            items(listOf("lofi hip hop", "Romanian pop", "jazz classics", "indie rock", "electronic mix")) { term ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                                        .background(MusicPanel).clickable(enabled = toolsReady && !busy) { searchMusic(term) }
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(Modifier.size(42.dp).clip(RoundedCornerShape(10.dp)).background(Brush.linearGradient(listOf(Color(0xFF35233E), Color(0xFF164C54)))), contentAlignment = Alignment.Center) {
                                        Icon(Icons.Filled.MusicNote, null, tint = Color.White)
                                    }
                                    Spacer(Modifier.width(11.dp))
                                    Column {
                                        Text(term.replaceFirstChar { it.uppercase() }, color = Color.White, fontWeight = FontWeight.SemiBold)
                                        Text("Caută acum", color = MusicMuted, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun loadRecentQueries(): List<String> = getSharedPreferences("music", MODE_PRIVATE)
        .getString("recent_queries", "").orEmpty().lines().filter { it.isNotBlank() }.take(8)

    private fun loadRecentTracks(): List<Track> = runCatching {
        val raw = getSharedPreferences("music", MODE_PRIVATE).getString("recent_tracks", null) ?: return emptyList()
        val array = JSONObject(raw).optJSONArray("tracks") ?: return emptyList()
        buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                add(Track(item.optString("id"), item.optString("title"), item.optString("artist"), item.optString("url"), item.optString("thumbnail").takeIf { it.startsWith("http") }, item.optString("duration")))
            }
        }
    }.getOrDefault(emptyList())

    private fun saveRecentQuery(term: String, current: List<String>): List<String> {
        val updated = (listOf(term) + current.filterNot { it.equals(term, true) }).take(8)
        getSharedPreferences("music", MODE_PRIVATE).edit().putString("recent_queries", updated.joinToString("\n")).apply()
        return updated
    }

    private fun saveRecentTrack(track: Track, current: List<Track>): List<Track> {
        val updated = (listOf(track) + current.filterNot { it.id == track.id }).take(12)
        val array = org.json.JSONArray()
        updated.forEach { item ->
            array.put(JSONObject().put("id", item.id).put("title", item.title).put("artist", item.artist).put("url", item.url).put("thumbnail", item.thumbnail).put("duration", item.duration))
        }
        getSharedPreferences("music", MODE_PRIVATE).edit().putString("recent_tracks", JSONObject().put("tracks", array).toString()).apply()
        return updated
    }

    private fun searchMusic(term: String) { /* wired from the Compose content */ }

    private fun safeFileName(value: String): String = value
        .replace(Regex("[\\\\/:*?\"<>|]"), "_")
        .trim().take(100).ifBlank { "ManiaRo-audio" }

    override fun onStop() {
        if (::player.isInitialized) player.pause()
        super.onStop()
    }

    override fun onDestroy() {
        if (::player.isInitialized) player.release()
        worker.shutdownNow()
        super.onDestroy()
    }
}

@androidx.compose.runtime.Composable
private fun MusicSectionTitle(title: String) {
    Text(title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp, bottom = 2.dp))
}

@androidx.compose.runtime.Composable
private fun TrackRow(track: Track, onPlay: () -> Unit, onDownload: () -> Unit, enabled: Boolean) {
    Surface(color = MusicPanel, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.padding(horizontal = 9.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            AsyncImage(
                model = track.thumbnail,
                contentDescription = null,
                modifier = Modifier.size(54.dp).clip(RoundedCornerShape(10.dp)).background(Brush.linearGradient(listOf(Color(0xFF35233E), Color(0xFF164C54))))
            )
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f).clickable(enabled = enabled, onClick = onPlay)) {
                Text(track.title, color = Color.White, maxLines = 2, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Text(listOf(track.artist, track.duration).filter { it.isNotBlank() }.joinToString(" · "), color = MusicMuted, maxLines = 1, fontSize = 12.sp)
            }
            IconButton(onClick = onPlay, enabled = enabled) { Icon(Icons.Filled.PlayArrow, "Redă", tint = Color.White) }
            IconButton(onClick = onDownload, enabled = enabled) { Icon(Icons.Filled.Download, "Descarcă", tint = MusicRed) }
        }
    }
}
