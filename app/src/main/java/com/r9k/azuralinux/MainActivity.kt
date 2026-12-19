package com.r9k.azuralinux

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.webkit.JavascriptInterface
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import java.util.concurrent.Future

class MainActivity : Activity() {

    private enum class State { BOOT, CONNECT, OFFLINE, DASHBOARD }

    private lateinit var webView: WebView
    private val mainHandler = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor()

    @Volatile
    private var state = State.BOOT

    @Volatile
    private var generation = 0

    @Volatile
    private var pendingCheck: Future<*>? = null

    private val bootUrl = "file:///android_asset/boot.html"
    private val connectUrl = "file:///android_asset/connect.html"
    private val offlineUrl = "file:///android_asset/offline.html"
    private val dashboardUrl = "http://127.0.0.1:5000/"
    private val healthUrls = listOf(
        "http://127.0.0.1:5000/",
        "http://127.0.0.1:7681/"
    )

    companion object {
        private const val RETRY_COUNT = 3
        private const val RETRY_DELAY_MS = 1200L
        private const val HTTP_TIMEOUT_MS = 1500
        private const val BOOT_DELAY_MS = 900L
    }

    @SuppressLint("SetJavaScriptEnabled", "AddJavascriptInterface")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        webView = WebView(this)
        setContentView(webView)
        enterImmersiveMode()

        webView.setBackgroundColor(Color.parseColor("#04070A"))
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = true
            allowContentAccess = true
            loadsImagesAutomatically = true
            mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
            mediaPlaybackRequiresUserGesture = false
            cacheMode = WebSettings.LOAD_DEFAULT
        }

        webView.addJavascriptInterface(AndroidBridge(), "AndroidBridge")
        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?
            ): Boolean {
                val url = request?.url?.toString() ?: return false
                return handleCustomUrl(url)
            }

            @Deprecated("Deprecated in Java")
            override fun shouldOverrideUrlLoading(view: WebView?, url: String?): Boolean {
                return url != null && handleCustomUrl(url)
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?
            ) {
                val url = request?.url?.toString() ?: return
                if (request.isForMainFrame && isLocalServiceUrl(url)) {
                    runOnUi {
                        if (state == State.DASHBOARD) goOffline()
                    }
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onReceivedError(
                view: WebView?,
                errorCode: Int,
                description: String?,
                failingUrl: String?
            ) {
                if (failingUrl != null && isLocalServiceUrl(failingUrl)) {
                    runOnUi {
                        if (state == State.DASHBOARD) goOffline()
                    }
                }
            }
        }

        goBoot()
    }

    inner class AndroidBridge {
        @JavascriptInterface
        fun openTermux() {
            this@MainActivity.openTermux()
        }

        @JavascriptInterface
        fun retry() {
            this@MainActivity.retryConnection()
        }
    }

    private fun runOnUi(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    // State: BOOT -> CONNECT -> DASHBOARD / OFFLINE
    private fun goBoot() {
        runOnUi {
            cancelPendingCheck()
            state = State.BOOT
            val token = ++generation
            webView.loadUrl(bootUrl)
            mainHandler.postDelayed({
                if (token == generation && state == State.BOOT) {
                    goConnect()
                }
            }, BOOT_DELAY_MS)
        }
    }

    private fun goConnect() {
        runOnUi {
            cancelPendingCheck()
            state = State.CONNECT
            val token = ++generation
            webView.loadUrl(connectUrl)
            pendingCheck = executor.submit {
                val reachable = waitForServer(token)
                runOnUi {
                    if (token != generation || state != State.CONNECT) return@runOnUi
                    if (reachable) {
                        goDashboard()
                    } else {
                        goOffline()
                    }
                }
            }
        }
    }

    private fun goOffline() {
        runOnUi {
            cancelPendingCheck()
            generation++
            state = State.OFFLINE
            webView.loadUrl(offlineUrl)
        }
    }

    private fun goDashboard() {
        runOnUi {
            cancelPendingCheck()
            generation++
            state = State.DASHBOARD
            webView.loadUrl(dashboardUrl)
        }
    }

    private fun retryConnection() {
        runOnUi {
            if (state == State.DASHBOARD) {
                webView.reload()
            } else {
                goConnect()
            }
        }
    }

    private fun waitForServer(token: Int): Boolean {
        val attempts = RETRY_COUNT + 1
        for (attempt in 1..attempts) {
            if (token != generation || Thread.currentThread().isInterrupted) return false
            updateConnectStatus("Memeriksa layanan lokal... percobaan $attempt/$attempts")
            if (isServerReachable()) return true
            if (attempt < attempts) {
                try {
                    Thread.sleep(RETRY_DELAY_MS)
                } catch (e: InterruptedException) {
                    Thread.currentThread().interrupt()
                    return false
                }
            }
        }
        return false
    }

    private fun isServerReachable(): Boolean {
        return healthUrls.all { url -> checkHttp(url) }
    }

    private fun checkHttp(urlString: String): Boolean {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = HTTP_TIMEOUT_MS
                readTimeout = HTTP_TIMEOUT_MS
                instanceFollowRedirects = false
                useCaches = false
            }
            connection.responseCode in 200..399
        } catch (e: Exception) {
            false
        } finally {
            connection?.disconnect()
        }
    }

    private fun updateConnectStatus(message: String) {
        runOnUi {
            if (state != State.CONNECT) return@runOnUi
            val escaped = message.replace("\\", "\\\\").replace("'", "\\'")
            webView.evaluateJavascript(
                "window.setConnectStatus && window.setConnectStatus('$escaped');",
                null
            )
        }
    }

    private fun cancelPendingCheck() {
        pendingCheck?.cancel(true)
        pendingCheck = null
    }

    private fun handleCustomUrl(url: String): Boolean {
        return when {
            url.startsWith("azura://open-termux") -> {
                openTermux()
                true
            }
            url.startsWith("azura://retry") -> {
                retryConnection()
                true
            }
            else -> false
        }
    }

    private fun isLocalServiceUrl(url: String): Boolean {
        val uri = Uri.parse(url)
        val host = uri.host?.lowercase()
        return (host == "127.0.0.1" || host == "localhost") &&
            (uri.port == 5000 || uri.port == 7681)
    }

    private fun openTermux() {
        runOnUi {
            val intent = packageManager.getLaunchIntentForPackage("com.termux")
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(intent)
            } else {
                Toast.makeText(this@MainActivity, "Termux belum terpasang", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun enterImmersiveMode() {
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_FULLSCREEN
                or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            )
    }

    override fun onResume() {
        super.onResume()
        enterImmersiveMode()
        if (::webView.isInitialized && state == State.OFFLINE) {
            goConnect()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (state == State.DASHBOARD && ::webView.isInitialized && webView.canGoBack()) {
            webView.goBack()
        } else {
            super.onBackPressed()
        }
    }

    override fun onDestroy() {
        cancelPendingCheck()
        executor.shutdownNow()
        if (::webView.isInitialized) {
            webView.removeJavascriptInterface("AndroidBridge")
            webView.destroy()
        }
        super.onDestroy()
    }
}
