package com.prsocial.bot

import android.annotation.SuppressLint
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.webkit.*
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    private lateinit var webPrSocial: WebView
    private lateinit var webInstagram: WebView
    private lateinit var statusText: TextView
    private lateinit var counterText: TextView
    private lateinit var toggleBtn: Button
    private lateinit var tabPrBtn: Button
    private lateinit var tabIgBtn: Button

    private var isRunning = false
    private var completedCount = 0
    private var autoFollowPending = false

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Aktifkan penyimpanan cookie persisten agar login tersimpan permanen
        val cookieManager = CookieManager.getInstance()
        cookieManager.setAcceptCookie(true)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#121214"))
        }

        // Top Bar: Switcher Tab PR.SOCIAL & Instagram (untuk login awal & pantau)
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(16, 12, 16, 12)
            setBackgroundColor(Color.parseColor("#1E1E24"))
        }

        tabPrBtn = Button(this).apply {
            text = "1. PR.SOCIAL"
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#F97316"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = 8
            }
            setOnClickListener { switchTab(showPrSocial = true) }
        }

        tabIgBtn = Button(this).apply {
            text = "2. INSTAGRAM"
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#3F3F46"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = 8
            }
            setOnClickListener { switchTab(showPrSocial = false) }
        }

        topBar.addView(tabPrBtn)
        topBar.addView(tabIgBtn)

        // Container Dual WebView
        val webContainer = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }

        webPrSocial = createConfiguredWebView(isInstagram = false)
        webInstagram = createConfiguredWebView(isInstagram = true).apply {
            visibility = View.GONE
        }

        webContainer.addView(webPrSocial)
        webContainer.addView(webInstagram)

        // Bottom Control Bar
        val bottomBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(20, 14, 20, 14)
            setBackgroundColor(Color.parseColor("#1E1E24"))
        }

        val infoCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        statusText = TextView(this).apply {
            text = "Status: Siap (Login kedua tab dulu)"
            setTextColor(Color.parseColor("#E4E4E7"))
            textSize = 13f
        }

        counterText = TextView(this).apply {
            text = "Selesai: 0 tugas"
            setTextColor(Color.parseColor("#4ADE80"))
            textSize = 12f
        }

        infoCol.addView(statusText)
        infoCol.addView(counterText)

        toggleBtn = Button(this).apply {
            text = "MULAI BOT"
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#16A34A"))
            setOnClickListener {
                isRunning = !isRunning
                if (isRunning) {
                    text = "STOP BOT"
                    setBackgroundColor(Color.parseColor("#DC2626"))
                    switchTab(showPrSocial = true)
                    webPrSocial.evaluateJavascript("window.setBotState(true);", null)
                } else {
                    text = "MULAI BOT"
                    setBackgroundColor(Color.parseColor("#16A34A"))
                    autoFollowPending = false
                    webPrSocial.evaluateJavascript("window.setBotState(false);", null)
                }
            }
        }

        bottomBar.addView(infoCol)
        bottomBar.addView(toggleBtn)

        root.addView(topBar)
        root.addView(webContainer)
        root.addView(bottomBar)
        setContentView(root)

        webPrSocial.loadUrl("https://pr.social/tasks")
        webInstagram.loadUrl("https://www.instagram.com/")
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createConfiguredWebView(isInstagram: Boolean): WebView {
        return WebView(this).apply {
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = true
                useWideViewPort = true
                loadWithOverviewMode = true
                // Gunakan User-Agent Chrome Android standar agar tidak diblokir WebView
                userAgentString = settings.userAgentString.replace("; wv", "")
            }
            addJavascriptInterface(BotJsBridge(), "AndroidBridge")
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView, url: String) {
                    super.onPageFinished(view, url)
                    CookieManager.getInstance().flush()
                    if (!isInstagram) {
                        val js = assets.open("prsocial_bot.js").bufferedReader().use { it.readText() }
                        view.evaluateJavascript(js, null)
                        if (isRunning) {
                            view.evaluateJavascript("window.setBotState(true);", null)
                        }
                    } else {
                        val js = assets.open("instagram_bot.js").bufferedReader().use { it.readText() }
                        view.evaluateJavascript(js, null)
                        if (autoFollowPending && isRunning) {
                            autoFollowPending = false
                            view.evaluateJavascript("window.executeInstagramFollow();", null)
                        }
                    }
                }
            }
        }
    }

    private fun switchTab(showPrSocial: Boolean) {
        if (showPrSocial) {
            webPrSocial.visibility = View.VISIBLE
            webInstagram.visibility = View.GONE
            tabPrBtn.setBackgroundColor(Color.parseColor("#F97316"))
            tabIgBtn.setBackgroundColor(Color.parseColor("#3F3F46"))
        } else {
            webPrSocial.visibility = View.GONE
            webInstagram.visibility = View.VISIBLE
            tabPrBtn.setBackgroundColor(Color.parseColor("#3F3F46"))
            tabIgBtn.setBackgroundColor(Color.parseColor("#E1306C"))
        }
    }

    inner class BotJsBridge {
        @JavascriptInterface
        fun logStatus(msg: String) {
            runOnUiThread { statusText.text = "Status: $msg" }
        }

        @JavascriptInterface
        fun incrementCompleted() {
            runOnUiThread {
                completedCount++
                counterText.text = "Selesai: $completedCount tugas"
            }
        }

        @JavascriptInterface
        fun openInstagramUrl(url: String) {
            runOnUiThread {
                if (!isRunning) return@runOnUiThread
                autoFollowPending = true
                switchTab(showPrSocial = false)
                webInstagram.loadUrl(url)
            }
        }

        @JavascriptInterface
        fun onFollowDone(success: Boolean) {
            runOnUiThread {
                switchTab(showPrSocial = true)
                webPrSocial.evaluateJavascript("window.onInstagramFinished($success);", null)
            }
        }
    }

    override fun onBackPressed() {
        if (webPrSocial.visibility == View.VISIBLE && webPrSocial.canGoBack()) {
            webPrSocial.goBack()
        } else if (webInstagram.visibility == View.VISIBLE && webInstagram.canGoBack()) {
            webInstagram.goBack()
        } else {
            super.onBackPressed()
        }
    }
}
