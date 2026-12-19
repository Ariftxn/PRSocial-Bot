package com.prsocial.bot

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient

object WebViewFactory {

    private const val MOBILE_UA =
        "Mozilla/5.0 (Linux; Android 13; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

    @SuppressLint("SetJavaScriptEnabled")
    fun create(
        context: Context,
        bridge: AndroidBridge,
        scriptAsset: String,
        onPageReady: (WebView, String) -> Unit
    ): WebView {
        val wv = WebView(context)
        wv.setBackgroundColor(Color.parseColor("#0B0F17"))
        wv.isVerticalScrollBarEnabled = false

        val cm = CookieManager.getInstance()
        cm.setAcceptCookie(true)
        cm.setAcceptThirdPartyCookies(wv, true)

        wv.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            loadsImagesAutomatically = true
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            cacheMode = WebSettings.LOAD_DEFAULT
            useWideViewPort = true
            loadWithOverviewMode = true
            setSupportMultipleWindows(false)
            userAgentString = MOBILE_UA
        }

        wv.addJavascriptInterface(bridge, "AndroidBridge")
        wv.webChromeClient = WebChromeClient()
        wv.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val url = request?.url?.toString() ?: return false
                return !(url.startsWith("http://") || url.startsWith("https://"))
            }

            override fun onPageFinished(view: WebView, url: String) {
                super.onPageFinished(view, url)
                injectAsset(context, view, scriptAsset)
                onPageReady(view, url)
            }
        }
        return wv
    }

    fun injectAsset(context: Context, webView: WebView, assetPath: String) {
        try {
            val js = context.assets.open(assetPath).bufferedReader().use { it.readText() }
            webView.evaluateJavascript(js, null)
        } catch (_: Throwable) {
            // Asset belum tersedia; abaikan tanpa crash
        }
    }
}
