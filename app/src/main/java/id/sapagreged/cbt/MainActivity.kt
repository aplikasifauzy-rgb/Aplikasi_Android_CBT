package id.sapagreged.cbt

import android.annotation.SuppressLint
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private lateinit var cm: ConnectivityManager
    private var isExamLocked = false
    private var teacherPin = "123456"

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) { notifyWebNetwork() }
        override fun onLost(network: Network) { notifyWebNetwork() }
        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) { notifyWebNetwork() }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Anti-Screenshot & Anti-Screen-Record + Layar Tetap Menyala
        window.setFlags(
            WindowManager.LayoutParams.FLAG_SECURE,
            WindowManager.LayoutParams.FLAG_SECURE
        )
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        cm.registerDefaultNetworkCallback(networkCallback)

        webView = WebView(this)
        setContentView(webView)

        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            allowFileAccess = false
            cacheMode = if (checkIsOffline()) WebSettings.LOAD_CACHE_ELSE_NETWORK else WebSettings.LOAD_DEFAULT
        }
        webView.webChromeClient = WebChromeClient()
        webView.webViewClient = WebViewClient()
        webView.addJavascriptInterface(AndroidCBTBridge(), "AndroidCBT")
        webView.loadUrl(BuildConfig.CBT_URL)

        // Blokir tombol Back selama ujian terkunci
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (isExamLocked) {
                    Toast.makeText(
                        this@MainActivity,
                        "Ujian terkunci! Selesaikan ujian atau gunakan PIN Pengawas.",
                        Toast.LENGTH_SHORT
                    ).show()
                } else if (webView.canGoBack()) {
                    webView.goBack()
                } else {
                    finish()
                }
            }
        })
    }

    private fun checkIsOffline(): Boolean {
        val net = cm.activeNetwork ?: return true
        val caps = cm.getNetworkCapabilities(net) ?: return true
        val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        return !hasInternet
    }

    private fun notifyWebNetwork() {
        val offline = checkIsOffline()
        runOnUiThread {
            webView.settings.cacheMode = if (offline) WebSettings.LOAD_CACHE_ELSE_NETWORK else WebSettings.LOAD_DEFAULT
            webView.evaluateJavascript(
                "window.onNativeNetworkChange && window.onNativeNetworkChange($offline);",
                null
            )
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (isExamLocked) {
            webView.evaluateJavascript(
                "window.onNativeViolation && window.onNativeViolation('Mencoba menekan Home / berpindah aplikasi');",
                null
            )
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && isExamLocked) {
            enableImmersiveFullscreen()
        }
    }

    @Suppress("DEPRECATION")
    private fun enableImmersiveFullscreen() {
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_FULLSCREEN
        )
    }

    override fun onDestroy() {
        super.onDestroy()
        try { cm.unregisterNetworkCallback(networkCallback) } catch (_: Exception) {}
    }

    inner class AndroidCBTBridge {
        @JavascriptInterface
        fun isOffline(): Boolean = checkIsOffline()

        @JavascriptInterface
        fun startExamLock(pin: String) {
            teacherPin = pin
            isExamLocked = true
            runOnUiThread {
                try { startLockTask() } catch (_: Exception) {}
                enableImmersiveFullscreen()
            }
        }

        @JavascriptInterface
        fun stopExamLock() {
            isExamLocked = false
            runOnUiThread {
                try { stopLockTask() } catch (_: Exception) {}
            }
        }
    }
}
