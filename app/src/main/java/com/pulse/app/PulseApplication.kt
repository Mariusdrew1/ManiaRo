package com.pulse.app

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager

class PulseApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        val channel = NotificationChannel(
            "pulse_downloads",
            "PULSE downloads",
            NotificationManager.IMPORTANCE_LOW
        ).apply { description = "Media download progress" }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)

        val playbackChannel = NotificationChannel(
            "pulse_playback",
            "PULSE playback",
            NotificationManager.IMPORTANCE_LOW
        ).apply { description = "Background playback" }
        getSystemService(NotificationManager::class.java).createNotificationChannel(playbackChannel)
    }
}
