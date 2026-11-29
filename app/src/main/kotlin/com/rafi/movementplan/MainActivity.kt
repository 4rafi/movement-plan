package com.rafi.movementplan

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.SystemBarStyle
import androidx.activity.addCallback
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import org.json.JSONObject
import kotlin.math.roundToInt

class MainActivity : AppCompatActivity() {
    private lateinit var webView: WebView
    private var pageReady = false
    private var insetTop = 0
    private var insetRight = 0
    private var insetBottom = 0
    private var insetLeft = 0
    private val midnightHandler = Handler(Looper.getMainLooper())
    private val midnightTick = Runnable {
        refreshWidgetDay()
        scheduleMidnightTick()
    }
    private val timeChangeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            MidnightAlarm.schedule(this@MainActivity)
            scheduleMidnightTick()
            refreshWidgetDay()
        }
    }

    private fun publishInsets() {
        if (!pageReady || !::webView.isInitialized) return
        webView.evaluateJavascript(
            "window.__movementInsets&&window.__movementInsets($insetTop,$insetRight,$insetBottom,$insetLeft)",
            null,
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(SCRIM, SCRIM),
            navigationBarStyle = SystemBarStyle.light(SCRIM, SCRIM),
        )
        setContentView(R.layout.activity_main)
        webView = findViewById(R.id.webView)
        // WebView sizes the document to the full view, so View padding never moves
        // position:fixed chrome. Hand the insets to the page as CSS pixels instead.
        ViewCompat.setOnApplyWindowInsetsListener(webView) { _, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or
                    WindowInsetsCompat.Type.displayCutout(),
            )
            val density = resources.displayMetrics.density.coerceAtLeast(1f)
            insetTop = (bars.top / density).roundToInt()
            insetRight = (bars.right / density).roundToInt()
            insetBottom = (bars.bottom / density).roundToInt()
            insetLeft = (bars.left / density).roundToInt()
            publishInsets()
            insets
        }
        if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
            WebView.setWebContentsDebuggingEnabled(true)
        }
        webView.setBackgroundColor(SCRIM)
        webView.webChromeClient = WebChromeClient()
        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                pageReady = true
                val section = consumeSection()
                val open = if (section == null) {
                    ""
                } else {
                    "window.__movementOpenSection&&window.__movementOpenSection(${JSONObject.quote(section)});"
                }
                view?.evaluateJavascript(BACK_STACK_SCRIPT + open, null)
                publishInsets()
                refreshWidgetDay()
            }

            override fun shouldOverrideUrlLoading(
                view: WebView,
                request: WebResourceRequest,
            ): Boolean {
                return request.url.scheme != "file"
            }
        }
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = true
            allowContentAccess = false
            builtInZoomControls = false
            displayZoomControls = false
            setSupportZoom(false)
            loadWithOverviewMode = true
            useWideViewPort = true
            mediaPlaybackRequiresUserGesture = true
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            webView.settings.isAlgorithmicDarkeningAllowed = false
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            @Suppress("DEPRECATION")
            webView.settings.forceDark = WebSettings.FORCE_DARK_OFF
        }
        webView.addJavascriptInterface(WidgetBridge(applicationContext), JS_BRIDGE)
        val restored = savedInstanceState?.let { webView.restoreState(it) } != null
        if (!restored) {
            webView.loadUrl(ASSET_URL)
        }
        onBackPressedDispatcher.addCallback(this) {
            if (!pageReady) {
                finish()
                return@addCallback
            }
            webView.evaluateJavascript(BACK_QUERY) { raw ->
                if (raw != "true") finish()
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        webView.saveState(outState)
        super.onSaveInstanceState(outState)
    }

    override fun onStart() {
        super.onStart()
        ContextCompat.registerReceiver(
            this,
            timeChangeReceiver,
            IntentFilter().apply {
                addAction(Intent.ACTION_TIME_CHANGED)
                addAction(Intent.ACTION_TIMEZONE_CHANGED)
                addAction(Intent.ACTION_DATE_CHANGED)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        scheduleMidnightTick()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (!pageReady) return
        openSection(consumeSection())
    }

    override fun onPause() {
        webView.onPause()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        webView.onResume()
        refreshWidgetDay()
    }

    override fun onStop() {
        midnightHandler.removeCallbacks(midnightTick)
        unregisterReceiver(timeChangeReceiver)
        super.onStop()
    }

    private fun scheduleMidnightTick() {
        midnightHandler.removeCallbacks(midnightTick)
        val delay = MidnightAlarm.nextTriggerMillis() - System.currentTimeMillis()
        midnightHandler.postDelayed(midnightTick, delay.coerceAtLeast(1_000L))
    }

    private fun refreshWidgetDay() {
        if (!pageReady || !::webView.isInitialized) return
        webView.evaluateJavascript(
            "window.__movementRefreshDay&&window.__movementRefreshDay()",
            null,
        )
    }

    private fun openSection(section: String?) {
        if (section.isNullOrEmpty() || !pageReady || !::webView.isInitialized) return
        webView.evaluateJavascript(
            "window.__movementOpenSection&&window.__movementOpenSection(${JSONObject.quote(section)})",
            null,
        )
    }

    private fun consumeSection(): String? {
        val section = intent?.getStringExtra(EXTRA_SECTION) ?: return null
        intent?.removeExtra(EXTRA_SECTION)
        return section.takeIf {
            it == SECTION_LOG || it == SECTION_FAST || it == SECTION_TRAIN || it == SECTION_WALK
        }
    }

    override fun onDestroy() {
        if (::webView.isInitialized) {
            (webView.parent as? ViewGroup)?.removeView(webView)
            webView.destroy()
        }
        super.onDestroy()
    }

    companion object {
        const val EXTRA_SECTION = "com.rafi.movementplan.extra.SECTION"
        const val SECTION_LOG = "log"
        const val SECTION_FAST = "fast"
        const val SECTION_TRAIN = "train"
        const val SECTION_WALK = "walk"

        private const val JS_BRIDGE = "MovementPlan"
        private const val SCRIM = 0xFFF4F1EB.toInt()
        private const val ASSET_URL = "file:///android_asset/movement_plan.html"
        private const val BACK_STACK_SCRIPT = """
            (function () {
              if (window.__movementBack) return;
              var stack = ['home'];
              var applying = false;
              var nav = document.getElementById('nav');
              if (!nav) {
                window.__movementBack = function () { return false; };
                return;
              }
              nav.addEventListener('click', function (e) {
                var tab = e.target && e.target.dataset && e.target.dataset.tab;
                if (!tab || applying) return;
                if (stack[stack.length - 1] !== tab) stack.push(tab);
                if (stack.length > 32) stack.shift();
              }, true);
              window.__movementBack = function () {
                if (stack.length <= 1) return false;
                stack.pop();
                var prev = stack[stack.length - 1];
                var btn = document.querySelector('nav button[data-tab="' + prev + '"]');
                if (!btn) return false;
                applying = true;
                try { btn.click(); } finally { applying = false; }
                return true;
              };
            })();
        """
        private const val BACK_QUERY =
            "(function(){try{return !!(window.__movementBack&&window.__movementBack());}catch(e){return false;}})()"
    }
}
