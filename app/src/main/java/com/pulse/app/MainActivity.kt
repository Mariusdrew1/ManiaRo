package com.pulse.app

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.pulse.app.engine.Downloads
import com.pulse.app.reader.BookLibrary
import com.pulse.app.util.Pulse
import com.pulse.app.web.PulseResources
import java.io.File

/**
 * Hybrid shell: a single WebView renders the PULSE UI (assets/pulse),
 * while media scanning, playback and the yt-dlp engine run natively.
 */
class MainActivity : AppCompatActivity() {
    private lateinit var webView: WebView

    private val permissions =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { }

    private val bookPicker =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) importPicked(uri)
            else Events.emit("picked", "{\"ok\":false}")
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        webView = findViewById(R.id.webview)

        configureWebView()
        requestInitialPermissions()

        webView.addJavascriptInterface(PulseNativeBridge(this), "PulseNative")
        Events.attach(webView)
        BookLibrary.init(this)
        Downloads.load(this)

        webView.loadUrl("file:///android_asset/pulse/index.html")
    }

    private fun configureWebView() {
        webView.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(
                view: WebView,
                request: WebResourceRequest
            ): WebResourceResponse? {
                val url = request.url
                return if (url.host == "pulse.local") {
                    PulseResources.handle(applicationContext, url)
                } else null
            }
        }
        webView.webChromeClient = WebChromeClient()
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            allowFileAccess = true
            allowContentAccess = true
            mediaPlaybackRequiresUserGesture = false
            mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
            cacheMode = WebSettings.LOAD_DEFAULT
            textZoom = 100
            @Suppress("DEPRECATION")
            setRenderPriority(WebSettings.RenderPriority.HIGH)
        }
        WebView.setWebContentsDebuggingEnabled(BuildConfig.DEBUG)
    }

    private fun requestInitialPermissions() {
        val requested = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= 33) {
            requested += listOf(
                Manifest.permission.READ_MEDIA_AUDIO,
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_IMAGES
            )
            requested += Manifest.permission.POST_NOTIFICATIONS
        } else {
            requested += Manifest.permission.READ_EXTERNAL_STORAGE
        }
        val notGranted = requested.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (notGranted.isNotEmpty()) permissions.launch(notGranted.toTypedArray())
    }

    // ---------- SAF book import ----------

    fun pickBookFile() {
        runCatching { bookPicker.launch(arrayOf("*/*")) }
    }

    private fun importPicked(uri: Uri) {
        Thread {
            var ok = false
            try {
                val name = queryDisplayName(uri) ?: "carte_${System.currentTimeMillis()}"
                val dir = BookLibrary.importedDir(this)
                val ext = name.substringAfterLast('.', "bin")
                val safe = Pulse.sanitize(name.substringBeforeLast('.', name)) + "." + ext
                val dest = File(dir, safe)
                contentResolver.openInputStream(uri)?.use { input ->
                    dest.outputStream().use { input.copyTo(it) }
                } ?: throw IllegalStateException("no stream")
                BookLibrary.scan(this, true)
                ok = true
            } catch (_: Exception) {
            }
            Events.emit("picked", if (ok) "{\"ok\":true}" else "{\"ok\":false}")
        }.start()
    }

    private fun queryDisplayName(uri: Uri): String? = try {
        contentResolver.query(
            uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null
        )?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    } catch (_: Exception) {
        null
    }

    // ---------- back / lifecycle ----------

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (webView.canGoBack()) webView.goBack() else super.onBackPressed()
    }

    override fun onDestroy() {
        webView.destroy()
        super.onDestroy()
    }
}
