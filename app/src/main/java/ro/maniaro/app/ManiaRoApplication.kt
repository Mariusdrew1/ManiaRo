package ro.maniaro.app

import android.app.Application
import android.util.Log
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLException
import java.util.concurrent.Executors

class ManiaRoApplication : Application() {
    @Volatile
    var mediaToolsReady: Boolean = false
        private set

    @Volatile
    var mediaToolsError: String? = null
        private set

    private val initializer = Executors.newSingleThreadExecutor()

    override fun onCreate() {
        super.onCreate()
        // Extracting the bundled Python/FFmpeg runtime is expensive; never block app startup.
        initializer.execute {
            try {
                YoutubeDL.getInstance().init(this)
                FFmpeg.getInstance().init(this)
                mediaToolsReady = true
            } catch (error: YoutubeDLException) {
                mediaToolsError = error.localizedMessage ?: "Media runtime initialization failed"
                Log.e("ManiaRo", "Media runtime initialization failed", error)
            }
        }
    }
}
