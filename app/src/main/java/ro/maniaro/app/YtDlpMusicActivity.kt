package ro.maniaro.app

import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import java.io.File
import java.util.concurrent.Executors

class YtDlpMusicActivity : ComponentActivity() {
    private val worker = Executors.newSingleThreadExecutor()
    private lateinit var player: ExoPlayer

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        player = ExoPlayer.Builder(this).build()
        window.statusBarColor = android.graphics.Color.rgb(9, 10, 16)
        window.navigationBarColor = android.graphics.Color.rgb(9, 10, 16)

        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                primary = Color(0xFFE52E45),
                background = Color(0xFF090A10),
                surface = Color(0xFF191B25)
            )) {
                var input by remember { mutableStateOf("") }
                var title by remember { mutableStateOf("ManiaRo Music") }
                var status by remember { mutableStateOf("Introdu un link pentru redare sau descărcare audio.") }
                var isLoading by remember { mutableStateOf(false) }
                var showAbout by remember { mutableStateOf(false) }

                Surface(Modifier.fillMaxSize(), color = Color(0xFF090A10)) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text("ManiaRo Music", style = MaterialTheme.typography.headlineMedium, color = Color.White)
                        Text("yt-dlp · redare și descărcare audio", color = Color(0xFF9A9CAA))
                        OutlinedTextField(
                            value = input,
                            onValueChange = { input = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("URL media") },
                            placeholder = { Text("https://…") },
                            singleLine = true
                        )
                        Button(
                            onClick = {
                                val target = input.trim()
                                if (!isHttpUrl(target)) {
                                    status = "Introdu un URL http/https valid."
                                } else {
                                    isLoading = true
                                    status = "Se obține fluxul audio…"
                                    worker.execute {
                                        try {
                                            val request = YoutubeDLRequest(target).apply {
                                                addOption("-f", "bestaudio/best")
                                                addOption("--no-playlist")
                                            }
                                            val info = YoutubeDL.getInstance().getInfo(request)
                                            val streamUrl = info.url
                                            val streamTitle = info.title?.takeIf { it.isNotBlank() } ?: "Audio"
                                            runOnUiThread {
                                                isLoading = false
                                                if (streamUrl.isNullOrBlank()) {
                                                    status = "Nu s-a găsit fluxul audio."
                                                } else {
                                                    title = streamTitle
                                                    status = "Flux pregătit. Apasă Redă în player."
                                                    player.setMediaItem(MediaItem.fromUri(streamUrl))
                                                    player.prepare()
                                                }
                                            }
                                        } catch (error: Exception) {
                                            runOnUiThread {
                                                isLoading = false
                                                status = error.localizedMessage ?: "Nu s-a putut obține fluxul audio."
                                            }
                                        }
                                    }
                                }
                            },
                            enabled = !isLoading,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (isLoading) CircularProgressIndicator(modifier = Modifier.height(20.dp), color = Color.White)
                            else Text("Redă audio")
                        }
                        Button(
                            onClick = {
                                val target = input.trim()
                                if (!isHttpUrl(target)) {
                                    status = "Introdu un URL http/https valid."
                                } else {
                                    isLoading = true
                                    status = "Se descarcă audio în folderul Music/ManiaRo…"
                                    worker.execute {
                                        try {
                                            val musicDir = getExternalFilesDir(Environment.DIRECTORY_MUSIC)
                                                ?: throw IllegalStateException("Folderul Music nu este disponibil")
                                            val outputDir = File(musicDir, "ManiaRo").apply { mkdirs() }
                                            val request = YoutubeDLRequest(target).apply {
                                                addOption("-f", "bestaudio/best")
                                                addOption("--no-playlist")
                                                addOption("-x")
                                                addOption("--audio-format", "mp3")
                                                addOption("-o", File(outputDir, "%(title)s.%(ext)s").absolutePath)
                                            }
                                            YoutubeDL.getInstance().execute(request, "ManiaRoAudioDownload")
                                            runOnUiThread {
                                                isLoading = false
                                                status = "Descărcare terminată: ${outputDir.absolutePath}"
                                            }
                                        } catch (error: Exception) {
                                            runOnUiThread {
                                                isLoading = false
                                                status = error.localizedMessage ?: "Descărcarea nu a reușit."
                                            }
                                        }
                                    }
                                }
                            },
                            enabled = !isLoading,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (isLoading) CircularProgressIndicator(modifier = Modifier.height(20.dp), color = Color.White)
                            else Text("Descarcă MP3")
                        }
                        Text(status, color = Color(0xFFB7B9C5), style = MaterialTheme.typography.bodyMedium)
                        Text(title, color = Color.White, style = MaterialTheme.typography.titleLarge)
                        AndroidView(
                            modifier = Modifier.fillMaxWidth().height(220.dp),
                            factory = { viewContext ->
                                PlayerView(viewContext).apply {
                                    layoutParams = ViewGroup.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT
                                    )
                                    useController = true
                                    player = this@YtDlpMusicActivity.player
                                }
                            },
                            update = { it.player = player }
                        )
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = { showAbout = true }) { Text("Despre componente") }
                    }
                }

                if (showAbout) {
                    AlertDialog(
                        onDismissRequest = { showAbout = false },
                        title = { Text("Componente") },
                        text = { Text("yt-dlp prin youtubedl-android · Media3 ExoPlayer") },
                        confirmButton = { TextButton(onClick = { showAbout = false }) { Text("Închide") } }
                    )
                }
            }
        }
    }

    private fun isHttpUrl(value: String): Boolean {
        val uri = runCatching { Uri.parse(value) }.getOrNull() ?: return false
        return uri.scheme in listOf("http", "https") && !uri.host.isNullOrBlank()
    }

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
