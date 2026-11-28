package ro.maniaro.app

import android.app.Application
import android.util.Log
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLException

class ManiaRoApplication : Application() {
    @Volatile
    var ytDlpReady: Boolean = false
        private set

    @Volatile
    var ytDlpInitError: String? = null
        private set

    override fun onCreate() {
        super.onCreate()
        try {
            YoutubeDL.getInstance().init(this)
            ytDlpReady = true
        } catch (error: YoutubeDLException) {
            ytDlpInitError = error.localizedMessage ?: "yt-dlp initialization failed"
            Log.e("ManiaRo", "Could not initialize yt-dlp", error)
        }
    }
}
