package com.focuscalc.dof

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.os.Build
import android.os.Bundle
import org.json.JSONObject
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient

class MainActivity : Activity() {
    private lateinit var webView: WebView

    // exposed to the page as window.AndroidApp — its presence is also how
    // the page knows it's running inside this app (vs. a normal browser)
    // and should show the in-scene "Close" button at all
    private inner class AppBridge {
        @JavascriptInterface
        fun close() {
            runOnUiThread { finish() }
        }

        // Lens-list update: the user picks a downloaded file (system file
        // picker, so no storage permission) or pastes it from the clipboard;
        // either way the text goes back to the page, which validates it.
        @JavascriptInterface
        fun pickLensFile() {
            runOnUiThread {
                val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "*/*"
                }
                try {
                    @Suppress("DEPRECATION")
                    startActivityForResult(intent, REQUEST_LENS_FILE)
                } catch (_: ActivityNotFoundException) {
                }
            }
        }

        @JavascriptInterface
        fun readClipboard() {
            runOnUiThread {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                val text = cm.primaryClip
                    ?.takeIf { it.itemCount > 0 }
                    ?.getItemAt(0)
                    ?.coerceToText(this@MainActivity)
                    ?.toString()
                    .orEmpty()
                sendLensInput(text, null)
            }
        }
    }

    private fun sendLensInput(text: String, problem: String?) {
        val arg2 = if (problem == null) "null" else JSONObject.quote(problem)
        webView.evaluateJavascript(
            "window.photosimLensInput && window.photosimLensInput(" +
                "${JSONObject.quote(text)}, $arg2)",
            null,
        )
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQUEST_LENS_FILE || resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        val bytes = try {
            contentResolver.openInputStream(uri)?.use { stream ->
                // a lens list is a few tens of KB; read one byte past the
                // limit so an oversized file is detected without loading it
                stream.readNBytesCompat(MAX_LENS_FILE_BYTES + 1)
            }
        } catch (_: Exception) {
            null
        }
        when {
            bytes == null -> sendLensInput("", "read")
            bytes.size > MAX_LENS_FILE_BYTES -> sendLensInput("", "big")
            else -> sendLensInput(String(bytes, Charsets.UTF_8), null)
        }
    }

    private fun java.io.InputStream.readNBytesCompat(limit: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (total < limit) {
            val n = read(buf, 0, minOf(buf.size, limit - total))
            if (n < 0) break
            out.write(buf, 0, n)
            total += n
        }
        return out.toByteArray()
    }

    companion object {
        private const val REQUEST_LENS_FILE = 1
        private const val MAX_LENS_FILE_BYTES = 512 * 1024
    }

    @Suppress("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        setUpFullscreen()

        webView = WebView(this).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            // the page is loaded from the app's own assets, which stay
            // reachable with these off; nothing else on disk should be
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            @Suppress("DEPRECATION")
            settings.allowFileAccessFromFileURLs = false
            @Suppress("DEPRECATION")
            settings.allowUniversalAccessFromFileURLs = false
            webViewClient = object : WebViewClient() {
                // The page (and the AppBridge exposed to it) must never
                // navigate to anything but the bundled assets: links such
                // as the author's Telegram open in the user's browser.
                override fun shouldOverrideUrlLoading(
                    view: WebView,
                    request: WebResourceRequest,
                ): Boolean {
                    val uri = request.url
                    if (uri.scheme == "file" &&
                        uri.path?.startsWith("/android_asset/") == true
                    ) {
                        return false
                    }
                    try {
                        startActivity(Intent(Intent.ACTION_VIEW, uri))
                    } catch (_: ActivityNotFoundException) {
                    }
                    return true
                }
            }
            webChromeClient = WebChromeClient()
            addJavascriptInterface(AppBridge(), "AndroidApp")
            // keep the page out from under a display cutout (notch)
            setOnApplyWindowInsetsListener { v, insets ->
                var left = 0
                var top = 0
                var right = 0
                var bottom = 0
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    insets.displayCutout?.let {
                        left = it.safeInsetLeft
                        top = it.safeInsetTop
                        right = it.safeInsetRight
                        bottom = it.safeInsetBottom
                    }
                }
                v.setPadding(left, top, right, bottom)
                insets
            }
        }
        setContentView(webView)
        webView.loadUrl("file:///android_asset/index.html")
    }

    // The scene fills the whole screen: draw edge to edge, under the cutout,
    // with the system bars hidden (a swipe from the edge brings them back).
    private fun setUpFullscreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.setDecorFitsSystemWindows(false)
        }
    }

    private fun hideSystemBars() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.insetsController?.let {
                it.hide(WindowInsets.Type.systemBars())
                it.systemBarsBehavior =
                    WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility =
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                    View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
                    View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                    View.SYSTEM_UI_FLAG_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    override fun onDestroy() {
        if (::webView.isInitialized) webView.destroy()
        super.onDestroy()
    }
}
