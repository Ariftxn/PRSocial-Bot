package com.prsocial.bot

import android.app.AlertDialog
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.WindowManager
import android.webkit.WebView
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONObject

class MainActivity : AppCompatActivity(), BridgeListener {

    private enum class Tab { HOME, PR, IG, MAX, X }

    private lateinit var config: BotConfig
    private lateinit var queue: TaskQueueManager
    private lateinit var bridge: AndroidBridge
    private val mainHandler = Handler(Looper.getMainLooper())

    private lateinit var wvPr: WebView
    private lateinit var wvIg: WebView
    private lateinit var wvMax: WebView
    private lateinit var wvX: WebView

    private lateinit var homeView: View
    private lateinit var webContainer: FrameLayout
    private lateinit var statusPill: TextView
    private lateinit var activeRouteText: TextView
    private lateinit var logView: TextView
    private lateinit var btnStartPause: Button

    private val tabButtons = mutableMapOf<Tab, TextView>()
    private val cardRefs = mutableMapOf<Platform, Triple<TextView, TextView, ProgressBar>>()
    private var currentTab = Tab.HOME
    private var pendingTaskId: String = ""
    private var pendingPlatform: Platform? = null
    private var cooldownRunnable: Runnable? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_main)

        config = BotConfig(this)
        queue = TaskQueueManager(config)
        bridge = AndroidBridge(this)

        bindViews()
        initWebViews()
        switchTab(Tab.HOME)
        renderDashboard()
    }

    private fun bindViews() {
        homeView = findViewById(R.id.homeScroll)
        webContainer = findViewById(R.id.webContainer)
        statusPill = findViewById(R.id.tvStatusPill)
        activeRouteText = findViewById(R.id.tvActiveRoute)
        logView = findViewById(R.id.tvLogs)
        btnStartPause = findViewById(R.id.btnStartPause)

        btnStartPause.setOnClickListener { toggleBot() }
        findViewById<Button>(R.id.btnNextPlatform).setOnClickListener { manualNextPlatform() }
        findViewById<Button>(R.id.btnGlobalSettings).setOnClickListener { showGlobalSettings() }

        tabButtons[Tab.HOME] = findViewById(R.id.tabHome)
        tabButtons[Tab.PR] = findViewById(R.id.tabPr)
        tabButtons[Tab.IG] = findViewById(R.id.tabIg)
        tabButtons[Tab.MAX] = findViewById(R.id.tabMax)
        tabButtons[Tab.X] = findViewById(R.id.tabX)
        tabButtons.forEach { (tab, view) -> view.setOnClickListener { switchTab(tab) } }

        bindPlatformCard(Platform.IG, R.id.cardIg, R.id.tvIgMeta, R.id.tvIgCount, R.id.pbIg, R.id.btnIgCfg)
        bindPlatformCard(Platform.MAX, R.id.cardMax, R.id.tvMaxMeta, R.id.tvMaxCount, R.id.pbMax, R.id.btnMaxCfg)
        bindPlatformCard(Platform.X, R.id.cardX, R.id.tvXMeta, R.id.tvXCount, R.id.pbX, R.id.btnXCfg)
    }

    private fun bindPlatformCard(
        p: Platform,
        cardId: Int,
        metaId: Int,
        countId: Int,
        pbId: Int,
        cfgId: Int
    ) {
        val card = findViewById<LinearLayout>(cardId)
        val meta = findViewById<TextView>(metaId)
        val count = findViewById<TextView>(countId)
        val pb = findViewById<ProgressBar>(pbId)
        cardRefs[p] = Triple(meta, count, pb)

        card.setOnClickListener { switchTab(platformToTab(p)) }
        findViewById<Button>(cfgId).setOnClickListener { showPlatformDialog(p) }
    }

    private fun initWebViews() {
        wvPr = WebViewFactory.create(this, bridge, "bots/prsocial_bot.js") { _, _ ->
            if (queue.isRunning) triggerPrScan()
        }
        wvIg = WebViewFactory.create(this, bridge, "bots/ig_bot.js") { _, _ ->
            if (queue.isRunning && pendingPlatform == Platform.IG) runPlatformWorker(Platform.IG)
        }
        wvMax = WebViewFactory.create(this, bridge, "bots/max_bot.js") { _, _ ->
            if (queue.isRunning && pendingPlatform == Platform.MAX) runPlatformWorker(Platform.MAX)
        }
        wvX = WebViewFactory.create(this, bridge, "bots/x_bot.js") { _, _ ->
            if (queue.isRunning && pendingPlatform == Platform.X) runPlatformWorker(Platform.X)
        }

        listOf(wvPr, wvIg, wvMax, wvX).forEach { wv ->
            webContainer.addView(wv, FrameLayout.LayoutParams(-1, -1))
            wv.visibility = View.GONE
        }

        wvPr.loadUrl(BotConfig.PR_URL)
        wvIg.loadUrl(Platform.IG.targetUrl)
        wvMax.loadUrl(Platform.MAX.targetUrl)
        wvX.loadUrl(Platform.X.targetUrl)
    }

    private fun toggleBot() {
        cancelCooldown()
        if (queue.isRunning) {
            queue.pause()
        } else {
            queue.start()
            triggerPrScan()
        }
        renderDashboard()
    }

    private fun manualNextPlatform() {
        cancelCooldown()
        val dec = queue.rotateFrom(queue.activePlatform, "rotasi manual")
        if (dec is RotationDecision.SwitchTo && queue.isRunning) {
            triggerPrScan()
        }
        renderDashboard()
    }

    private fun switchTab(tab: Tab) {
        currentTab = tab
        homeView.visibility = if (tab == Tab.HOME) View.VISIBLE else View.GONE
        webContainer.visibility = if (tab == Tab.HOME) View.GONE else View.VISIBLE

        wvPr.visibility = if (tab == Tab.PR) View.VISIBLE else View.GONE
        wvIg.visibility = if (tab == Tab.IG) View.VISIBLE else View.GONE
        wvMax.visibility = if (tab == Tab.MAX) View.VISIBLE else View.GONE
        wvX.visibility = if (tab == Tab.X) View.VISIBLE else View.GONE

        tabButtons.forEach { (t, btn) ->
            btn.setTextColor(if (t == tab) getColor(R.color.text_primary) else getColor(R.color.text_muted))
            btn.setBackgroundResource(if (t == tab) R.drawable.bg_pill else android.R.color.transparent)
        }
    }

    private fun triggerPrScan() {
        if (!queue.isRunning) return
        val p = queue.activePlatform
        val filter = config.getPlatformSettings(p).filter
        val js = "window.__NEXIE_PR__ && window.__NEXIE_PR__.scan(${JSONObject.quote(p.code)}, ${JSONObject.quote(filter)});"
        wvPr.evaluateJavascript(js, null)
    }

    private fun runPlatformWorker(p: Platform) {
        val filter = config.getPlatformSettings(p).filter
        val js = "window.__NEXIE_WORKER__ && window.__NEXIE_WORKER__.execute(${JSONObject.quote(pendingTaskId)}, ${JSONObject.quote(filter)});"
        webViewFor(p).evaluateJavascript(js, null)
    }

    private fun webViewFor(p: Platform): WebView = when (p) {
        Platform.IG -> wvIg
        Platform.MAX -> wvMax
        Platform.X -> wvX
    }

    private fun platformToTab(p: Platform): Tab = when (p) {
        Platform.IG -> Tab.IG
        Platform.MAX -> Tab.MAX
        Platform.X -> Tab.X
    }

    private fun handleRotation(dec: RotationDecision) {
        when (dec) {
            is RotationDecision.SwitchTo -> {
                mainHandler.postDelayed({ triggerPrScan() }, 1800L)
            }
            is RotationDecision.CooldownAllEmpty -> {
                cancelCooldown()
                val r = Runnable {
                    queue.resetEmptyCounters()
                    if (queue.isRunning) triggerPrScan()
                }
                cooldownRunnable = r
                mainHandler.postDelayed(r, dec.seconds * 1000L)
            }
            is RotationDecision.Stay -> Unit
        }
        renderDashboard()
    }

    private fun cancelCooldown() {
        cooldownRunnable?.let { mainHandler.removeCallbacks(it) }
        cooldownRunnable = null
    }

    // --- BridgeListener ---

    override fun getConfigJson(): String = config.toJson(queue.activePlatform, queue.isRunning)

    override fun onTaskListScanned(platform: Platform, count: Int, filter: String) {
        if (!queue.isRunning || platform != queue.activePlatform) return
        queue.addLog(platform.code, "Scan filter '$filter': $count tugas")
        handleRotation(queue.recordScanResult(platform, count))
    }

    override fun onOpenTargetTask(platform: Platform, taskId: String, targetUrl: String, actionType: String) {
        if (!queue.isRunning) return
        pendingTaskId = taskId
        pendingPlatform = platform
        queue.addLog(platform.code, "Buka tugas #$taskId ($actionType)")
        webViewFor(platform).loadUrl(targetUrl)
        renderDashboard()
    }

    override fun onPlatformActionDone(platform: Platform, taskId: String, needScreenshot: Boolean, detail: String) {
        if (taskId != pendingTaskId) return
        queue.addLog(platform.code, "Aksi selesai: $detail")

        if (needScreenshot && platform.requiresScreenshot) {
            ScreenshotHelper.captureWebViewBase64(this, webViewFor(platform)) { b64 ->
                val safeB64 = JSONObject.quote(b64 ?: "")
                val js = "window.__NEXIE_PR__ && window.__NEXIE_PR__.verify(${JSONObject.quote(platform.code)}, ${JSONObject.quote(taskId)}, $safeB64);"
                wvPr.evaluateJavascript(js, null)
            }
        } else {
            val js = "window.__NEXIE_PR__ && window.__NEXIE_PR__.verify(${JSONObject.quote(platform.code)}, ${JSONObject.quote(taskId)}, '');"
            wvPr.evaluateJavascript(js, null)
        }
    }

    override fun onTaskVerified(platform: Platform, taskId: String, success: Boolean, detail: String) {
        pendingPlatform = null
        pendingTaskId = ""
        val dec = queue.recordTaskVerified(platform, success, detail)
        if (dec is RotationDecision.Stay && queue.isRunning) {
            val delayMs = (config.minDelaySec..config.maxDelaySec).random() * 1000L
            mainHandler.postDelayed({ triggerPrScan() }, delayMs)
        } else {
            handleRotation(dec)
        }
        renderDashboard()
    }

    override fun onRotateRequest(fromPlatform: Platform, reason: String) {
        if (!queue.isRunning || fromPlatform != queue.activePlatform) return
        handleRotation(queue.rotateFrom(fromPlatform, reason))
    }

    override fun onLog(tag: String, message: String) {
        queue.addLog(tag, message)
        renderDashboard()
    }

    // --- UI Render & Dialogs ---

    private fun renderDashboard() {
        statusPill.text = if (queue.isRunning) "RUNNING • ${queue.activePlatform.code}" else "IDLE"
        statusPill.setTextColor(getColor(if (queue.isRunning) R.color.accent_green else R.color.text_muted))
        btnStartPause.text = if (queue.isRunning) "PAUSE" else "START"

        val chain = Platform.ROTATION_ORDER
            .filter { config.getPlatformSettings(it).enabled }
            .joinToString(" -> ") { "${it.code}(${config.getPlatformSettings(it).filter})" }
        activeRouteText.text = if (chain.isEmpty()) "Semua platform nonaktif" else "Rotasi: $chain"

        for (p in Platform.ROTATION_ORDER) {
            val (meta, count, pb) = cardRefs[p] ?: continue
            val s = config.getPlatformSettings(p)
            val st = queue.stats(p)
            val activeTag = if (queue.isRunning && queue.activePlatform == p) " • AKTIF" else ""
            val stateTag = if (s.enabled) "ON" else "OFF"
            meta.text = "[$stateTag]$activeTag • Filter: ${s.filter.uppercase()}"
            count.text = "${st.doneToday}/${s.dailyLimit}"
            pb.max = s.dailyLimit.coerceAtLeast(1)
            pb.progress = st.doneToday.coerceAtMost(s.dailyLimit)
        }

        val logs = queue.recentLogs()
        logView.text = if (logs.isBlank()) "Siap dijalankan. Login dulu di tab PR, IG, MAX, dan X." else logs
    }

    private fun showPlatformDialog(p: Platform) {
        val s = config.getPlatformSettings(p)
        val options = arrayOf(
            "Status: ${if (s.enabled) "AKTIF (tap untuk OFF)" else "NONAKTIF (tap untuk ON)"}",
            "Ganti Filter (saat ini: ${s.filter})",
            "Batas Harian (saat ini: ${s.dailyLimit})",
            "Jadikan Platform Aktif Sekarang"
        )
        AlertDialog.Builder(this)
            .setTitle("Pengaturan ${p.label}")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> config.setEnabled(p, !s.enabled)
                    1 -> pickFilterDialog(p)
                    2 -> pickLimitDialog(p)
                    3 -> {
                        queue.setActivePlatform(p, "dipilih manual")
                        if (queue.isRunning) triggerPrScan()
                    }
                }
                renderDashboard()
            }
            .show()
    }

    private fun pickFilterDialog(p: Platform) {
        val arr = p.filterOptions.toTypedArray()
        val idx = arr.indexOf(config.getPlatformSettings(p).filter).coerceAtLeast(0)
        AlertDialog.Builder(this)
            .setTitle("Filter Tugas ${p.label}")
            .setSingleChoiceItems(arr, idx) { dlg, which ->
                config.setFilter(p, arr[which])
                queue.addLog(p.code, "Filter diubah ke '${arr[which]}'")
                renderDashboard()
                dlg.dismiss()
            }
            .show()
    }

    private fun pickLimitDialog(p: Platform) {
        val limits = arrayOf("20", "40", "60", "100", "150", "250")
        AlertDialog.Builder(this)
            .setTitle("Batas Harian ${p.label}")
            .setItems(limits) { _, which ->
                config.setDailyLimit(p, limits[which].toInt())
                renderDashboard()
            }
            .show()
    }

    private fun showGlobalSettings() {
        val options = arrayOf(
            "Auto-Rotasi 0 Tugas: ${if (config.autoRotate) "ON" else "OFF"}",
            "Ambang Scan Kosong: ${config.emptyThreshold}x",
            "Jeda Antar Tugas: ${config.minDelaySec}-${config.maxDelaySec} dtk",
            "Cooldown Jika Semua Kosong: ${config.allEmptyCooldownSec} dtk"
        )
        AlertDialog.Builder(this)
            .setTitle("Pengaturan Rotasi Nexie")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> config.autoRotate = !config.autoRotate
                    1 -> config.emptyThreshold = if (config.emptyThreshold >= 3) 1 else config.emptyThreshold + 1
                    2 -> {
                        if (config.minDelaySec == 3) {
                            config.minDelaySec = 5; config.maxDelaySec = 12
                        } else {
                            config.minDelaySec = 3; config.maxDelaySec = 7
                        }
                    }
                    3 -> config.allEmptyCooldownSec = if (config.allEmptyCooldownSec == 45) 90 else 45
                }
                renderDashboard()
            }
            .show()
    }

    override fun onDestroy() {
        cancelCooldown()
        listOf(wvPr, wvIg, wvMax, wvX).forEach { wv ->
            wv.stopLoading()
            wv.destroy()
        }
        super.onDestroy()
    }
}
