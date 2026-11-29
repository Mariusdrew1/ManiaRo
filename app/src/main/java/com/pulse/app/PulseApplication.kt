package com.pulse.app

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import com.pulse.app.engine.Ytdlp

class PulseApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(
                "pulse_downloads",
                "PULSE downloads",
                NotificationManager.IMPORTANCE_LOW
            ).apply { description = "Progresul descărcărilor media" }
        )
        nm.createNotificationChannel(
            NotificationChannel(
                "pulse_playback",
                "PULSE playback",
                NotificationManager.IMPORTANCE_LOW
            ).apply { description = "Redare în fundal" }
        )
        // yt-dlp extracts its bundled Python runtime on first launch (~2s).
        // The ffmpeg binary from the :ffmpeg artifact is picked up
        // automatically for merging and audio extraction.
        Ytdlp.initAsync(this)
    }
}
