package ro.maniaro.app

import android.net.Uri
import android.os.Bundle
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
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
                var title by remember { mutableStateOf("yt-dlp Music") }
                var status by remember { mutableStateOf("Lipește un link audio/video pentru a obține fluxul audio.") }
                var isLoading by remember { mutableStateOf(false) }
                var showAbout by remember { mutableStateOf(false) }

                Surface(Modifier.fillMaxSize(), color = Color(0xFF090A10)) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text("ManiaRo Music", style = MaterialTheme.typography.headlineMedium, color = Color.White)
                        Text("yt-dlp · audio stream", color = Color(0xFF9A9CAA))
                        OutlinedTextField(
                            value = input,
                            onValueChange = { input = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Link") },
                            placeholder = { Text("https://…") },
                            singleLine = true
                        )
                        Button(
                            onClick = {
                                val target = input.trim()
                                val uri = runCatching { Uri.parse(target) }.getOrNull()
                                if (uri == null || uri.scheme !in listOf("http", "https") || uri.host.isNullOrBlank()) {
                                    status = "Introdu un link web valid."
                                } else {
                                    isLoading = true
                                    status = "Se caută fluxul audio…"
                                    worker.execute {
                                        try {
                                            val request = YoutubeDLRequest(target).apply {
                                                addOption("-f", "bestaudio/best")
                                            }
                                            val info = YoutubeDL.getInstance().getInfo(request)
                                            val audioUrl = info.url
                                            val audioTitle = info.title?.takeIf { it.isNotBlank() } ?: "Audio"
                                            runOnUiThread {
                                                isLoading = false
                                                if (audioUrl.isNullOrBlank()) {
                                                    status = "Nu s-a găsit un flux audio pentru acest link."
                                                } else {
                                                    title = audioTitle
                                                    status = "Flux audio pregătit. Apasă Redă pentru a începe."
                                                    player.setMediaItem(MediaItem.fromUri(audioUrl))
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
                            else Text("Obține fluxul audio")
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
                                    this.player = this@YtDlpMusicActivity.player
                                }
                            },
                            update = { it.player = player }
                        )
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = { showAbout = true }) { Text("Despre yt-dlp și licențe") }
                    }
                }

                if (showAbout) {
                    AlertDialog(
                        onDismissRequest = { showAbout = false },
                        title = { Text("Componente open source") },
                        text = {
                            Text("ManiaRo folosește yt-dlp prin youtubedl-android. Wrapper: GPL-3.0. yt-dlp: Unlicense. Codul și notificările licențelor sunt disponibile în repository.")
                        },
                        confirmButton = { TextButton(onClick = { showAbout = false }) { Text("Închide") } }
                    )
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        if (::player.isInitialized) player.playWhenReady = false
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
