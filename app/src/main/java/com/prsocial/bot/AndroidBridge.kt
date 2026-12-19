package com.prsocial.bot

import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface

interface BridgeListener {
    fun getConfigJson(): String
    fun onTaskListScanned(platform: Platform, count: Int, filter: String)
    fun onOpenTargetTask(platform: Platform, taskId: String, targetUrl: String, actionType: String)
    fun onPlatformActionDone(platform: Platform, taskId: String, needScreenshot: Boolean, detail: String)
    fun onTaskVerified(platform: Platform, taskId: String, success: Boolean, detail: String)
    fun onRotateRequest(fromPlatform: Platform, reason: String)
    fun onLog(tag: String, message: String)
}

class AndroidBridge(private val listener: BridgeListener) {
    private val mainHandler = Handler(Looper.getMainLooper())

    @JavascriptInterface
    fun getConfig(): String = listener.getConfigJson()

    @JavascriptInterface
    fun onTaskListScanned(platformCode: String, count: Int, filter: String) {
        val p = Platform.fromCode(platformCode) ?: return
        mainHandler.post { listener.onTaskListScanned(p, count, filter) }
    }

    @JavascriptInterface
    fun onOpenTargetTask(platformCode: String, taskId: String, targetUrl: String, actionType: String) {
        val p = Platform.fromCode(platformCode) ?: return
        mainHandler.post { listener.onOpenTargetTask(p, taskId, targetUrl, actionType) }
    }

    @JavascriptInterface
    fun onPlatformActionDone(platformCode: String, taskId: String, needScreenshot: Boolean, detail: String) {
        val p = Platform.fromCode(platformCode) ?: return
        mainHandler.post { listener.onPlatformActionDone(p, taskId, needScreenshot, detail) }
    }

    @JavascriptInterface
    fun onTaskVerified(platformCode: String, taskId: String, success: Boolean, detail: String) {
        val p = Platform.fromCode(platformCode) ?: return
        mainHandler.post { listener.onTaskVerified(p, taskId, success, detail) }
    }

    @JavascriptInterface
    fun onRotateRequest(fromPlatformCode: String, reason: String) {
        val p = Platform.fromCode(fromPlatformCode) ?: return
        mainHandler.post { listener.onRotateRequest(p, reason) }
    }

    @JavascriptInterface
    fun log(tag: String, message: String) {
        mainHandler.post { listener.onLog(tag, message) }
    }
}
