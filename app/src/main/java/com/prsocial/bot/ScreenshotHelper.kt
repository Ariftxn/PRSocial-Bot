package com.prsocial.bot

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.view.PixelCopy
import android.webkit.WebView
import java.io.ByteArrayOutputStream

object ScreenshotHelper {

    fun captureWebViewBase64(
        activity: Activity,
        webView: WebView,
        onResult: (base64: String?) -> Unit
    ) {
        val w = webView.width
        val h = webView.height
        if (w <= 0 || h <= 0) {
            onResult(null)
            return
        }

        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activity.window != null) {
            val location = IntArray(2)
            webView.getLocationInWindow(location)
            val rect = android.graphics.Rect(
                location[0],
                location[1],
                location[0] + w,
                location[1] + h
            )
            try {
                PixelCopy.request(
                    activity.window,
                    rect,
                    bitmap,
                    { status ->
                        if (status == PixelCopy.SUCCESS) {
                            onResult(encodeBitmap(bitmap))
                        } else {
                            bitmap.recycle()
                            onResult(canvasFallback(webView))
                        }
                    },
                    Handler(Looper.getMainLooper())
                )
            } catch (_: Throwable) {
                bitmap.recycle()
                onResult(canvasFallback(webView))
            }
        } else {
            bitmap.recycle()
            onResult(canvasFallback(webView))
        }
    }

    private fun canvasFallback(webView: WebView): String? = try {
        val bmp = Bitmap.createBitmap(webView.width, webView.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        webView.draw(canvas)
        encodeBitmap(bmp)
    } catch (_: Throwable) {
        null
    }

    private fun encodeBitmap(bitmap: Bitmap): String {
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 82, out)
        bitmap.recycle()
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }
}
