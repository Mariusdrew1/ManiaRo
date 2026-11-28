package com.pulse.app

import android.os.Handler
import android.os.Looper
import android.webkit.WebView
import org.json.JSONObject

/**
 * Bridges native events into the WebView UI layer.
 * The web app registers window.__pulseEvent(name, payloadJsonString).
 */
object Events {
    @Volatile
    private var view: WebView? = null

    private val main = Handler(Looper.getMainLooper())

    fun attach(v: WebView) {
        view = v
    }

    fun emit(name: String, json: String) {
        val v = view ?: return
        val payload = if (json.isEmpty() || json == "null") "{}" else json
        val script = "window.__pulseEvent('" + name + "', " + JSONObject.quote(payload) + ")"
        main.post {
            try {
                v.evaluateJavascript(script, null)
            } catch (_: Exception) {
            }
        }
    }
}
