package com.pulse.app

import android.app.Activity
import android.webkit.JavascriptInterface
import org.json.JSONArray
import org.json.JSONObject

class PulseNativeBridge(private val activity: Activity) {
    @JavascriptInterface
    fun getAppInfo(): String = JSONObject().apply {
        put("name", "PULSE")
        put("platform", "Android")
        put("hybrid", true)
    }.toString()

    @JavascriptInterface
    fun getMediaCapabilities(): String = JSONObject().apply {
        put("music", true)
        put("movies", true)
        put("anime", true)
        put("reader", true)
        put("downloads", true)
        put("playback", "Media3")
    }.toString()

    @JavascriptInterface
    fun openDrawer(): String = JSONArray().apply { put("drawer") }.toString()

    @JavascriptInterface
    fun setStatus(message: String) {
        activity.runOnUiThread {
            android.widget.Toast.makeText(activity, message, android.widget.Toast.LENGTH_SHORT).show()
        }
    }
}
