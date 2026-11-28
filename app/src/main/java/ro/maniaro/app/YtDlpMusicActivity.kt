package ro.maniaro.app

import android.content.ContentValues
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.view.ViewGroup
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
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
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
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
                var query by remember { mutableStateOf("") }
                var tracks by remember { mutableStateOf(emptyList<Track>()) }
                var recents by remember { mutableStateOf(listOf<String>()) }
                var selectedTrack by remember { mutableStateOf<Track?>(null) }
                var status by remember { mutableStateOf("Caută o melodie sau un artist.") }
                var busy by remember { mutableStateOf(false) }
                var progress by remember { mutableFloatStateOf(0f) }
                var isPlaying by remember { mutableStateOf(false) }
                var errorDialog by remember { mutableStateOf<String?>(null) }

                fun searchMusic(term: String) {
                    val cleaned = term.trim()
                    if (cleaned.isEmpty() || busy) return
                    query = cleaned
                    busy = true
                    status = "Caută în YouTube…"
                    worker.execute {
                        try {
                            val request = YoutubeDLRequest("ytsearch15:$cleaned").apply {
                                addOption("--flat-playlist")
                                addOption("--dump-single-json")
                                addOption("--no-warnings")
                                addOption("--no-playlist")
                            }
                            val raw = YoutubeDL.getInstance().execute(request).out
                            val root = JSONObject(raw)
                            val entries = root.optJSONArray("entries")
                            val found = buildList {
                                if (entries != null) {
                                    for (index in 0 until entries.length()) {
                                        val item = entries.optJSONObject(index) ?: continue
                                        val id = item.optString("id").takeIf { it.isNotBlank() } ?: continue
                                        val webpage = item.optString("webpage_url").takeIf { it.startsWith("http") }
                                        val rawUrl = item.optString("url").takeIf { it.startsWith("http") }
                                        val mediaUrl = webpage ?: rawUrl ?: "https://www.youtube.com/watch?v=$id"
                                        val durationSeconds = item.optInt("duration", 0)
                                        val duration = if (durationSeconds > 0) {
                                            "%d:%02d".format(durationSeconds / 60, durationSeconds % 60)
                                        } else ""
                                        add(
                                            Track(
                                                id = id,
                                                title = item.optString("title", "Titlu necunoscut"),
                                                artist = item.optString("channel", item.optString("uploader", "YouTube")),
                                                url = mediaUrl,
                                                thumbnail = item.optString("thumbnail").takeIf { it.startsWith("http") },
                                                duration = duration
                                            )
                                        )
                                    }
                                }
                            }
                            runOnUiThread {
                                tracks = found
                                recents = (listOf(cleaned) + recents.filterNot { it.equals(cleaned, true) }).take(8)
                                status = if (found.isEmpty()) "Nu s-au găsit rezultate. Încearcă altă căutare." else "${found.size} rezultate"
                                busy = false
                            }
                        } catch (error: Exception) {
                            runOnUiThread {
                                status = error.localizedMessage ?: "Căutarea a eșuat."
                                tracks = emptyList()
                                busy = false
                            }
                        }
                    }
                }

                fun playTrack(track: Track) {
                    busy = true
                    status = "Se pregătește redarea…"
                    worker.execute {
                        try {
                            val request = YoutubeDLRequest(track.url).apply { addOption("-f", "bestaudio/best") }
                            val info = YoutubeDL.getInstance().getInfo(request)
                            val streamUrl = info.url ?: throw IllegalStateException("Fluxul audio nu este disponibil")
                            runOnUiThread {
                                player.setMediaItem(MediaItem.fromUri(streamUrl))
                                player.prepare()
                                player.play()
                                selectedTrack = track.copy(title = info.title?.takeIf { it.isNotBlank() } ?: track.title)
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
                    if (busy) return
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
                                progress = (value / 100f).coerceIn(0f, 1f)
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
                                val destination = File(directory, safeFileName(track.title) + ".mp3")
                                FileInputStream(output).use { source -> destination.outputStream().use(source::copyTo) }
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
                                    Text("Căutare și redare cu yt-dlp", color = MusicMuted, fontSize = 12.sp)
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
                                Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Filled.MusicNote, null, tint = MusicRed, modifier = Modifier.size(28.dp))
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
                            }
                        }
                    }
                ) { insets ->
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(insets),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            OutlinedTextField(
                                value = query,
                                onValueChange = { query = it },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                label = { Text("Caută melodii sau artiști") },
                                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                                trailingIcon = {
                                    IconButton(onClick = { searchMusic(query) }, enabled = !busy) {
                                        Icon(Icons.Filled.Search, contentDescription = "Caută", tint = MusicRed)
                                    }
                                },
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { searchMusic(query) })
                            )
                        }
                        if (busy) item { LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth()) }
                        item { Text(status, color = MusicMuted, fontSize = 13.sp) }

                        if (tracks.isEmpty()) {
                            if (recents.isNotEmpty()) {
                                item { MusicSectionTitle("Căutări recente") }
                                items(recents) { recent ->
                                    Text(
                                        text = "◷   $recent",
                                        color = Color.White,
                                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { searchMusic(recent) }.padding(12.dp)
                                    )
                                }
                            }
                            item { MusicSectionTitle("Descoperă") }
                            item {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf("Pop", "Rock", "Lo-fi", "Jazz").forEach { tag ->
                                        Surface(color = MusicPanel, shape = CircleShape, modifier = Modifier.clickable { searchMusic(tag) }) {
                                            Text(tag, color = Color.White, modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp), fontSize = 13.sp)
                                        }
                                    }
                                }
                            }
                            item { MusicSectionTitle("Recomandate") }
                            items(listOf("lofi hip hop mix", "Romanian pop hits", "jazz classics", "rock anthems")) { recommendation ->
                                TrackRow(
                                    track = Track(recommendation, recommendation.replaceFirstChar { it.uppercase() }, "Caută pe YouTube", "", null, ""),
                                    onPlay = { searchMusic(recommendation) },
                                    onDownload = { searchMusic(recommendation) }
                                )
                            }
                        } else {
                            item { MusicSectionTitle("Rezultate din YouTube") }
                            items(tracks, key = { it.id }) { track ->
                                TrackRow(track, onPlay = { playTrack(track) }, onDownload = { downloadTrack(track) })
                            }
                        }
                    }
                }

                errorDialog?.let { message ->
                    AlertDialog(
                        onDismissRequest = { errorDialog = null },
                        title = { Text("Eroare") },
                        text = { Text(message) },
                        confirmButton = { TextButton(onClick = { errorDialog = null }) { Text("Închide") } }
                    )
                }
            }
        }
    }

    private fun safeFileName(value: String): String = value
        .replace(Regex("[\\\\/:*?\"<>|]"), "_")
        .trim()
        .take(100)
        .ifBlank { "ManiaRo-audio" }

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
    Text(title, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp, bottom = 2.dp))
}

@androidx.compose.runtime.Composable
private fun TrackRow(track: Track, onPlay: () -> Unit, onDownload: () -> Unit) {
    Surface(color = MusicPanel, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.size(52.dp).clip(RoundedCornerShape(10.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFF35233E), Color(0xFF164C54)))),
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Filled.MusicNote, null, tint = Color.White) }
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f).clickable(onClick = onPlay)) {
                Text(track.title, color = Color.White, maxLines = 2, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Text(
                    listOf(track.artist, track.duration).filter { it.isNotBlank() }.joinToString(" · "),
                    color = MusicMuted,
                    maxLines = 1,
                    fontSize = 12.sp
                )
            }
            IconButton(onClick = onPlay) { Icon(Icons.Filled.PlayArrow, "Redă", tint = Color.White) }
            IconButton(onClick = onDownload) { Icon(Icons.Filled.Download, "Descarcă", tint = MusicRed) }
        }
    }
}
