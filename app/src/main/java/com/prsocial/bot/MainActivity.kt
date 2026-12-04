package com.prsocial.bot

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.webkit.*
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var homeScroll: ScrollView
    private lateinit var webPrSocial: WebView
    private lateinit var webInstagram: WebView

    private lateinit var statusText: TextView
    private lateinit var counterText: TextView
    private lateinit var toggleBtn: Button
    private lateinit var tabHomeBtn: Button
    private lateinit var tabPrBtn: Button
    private lateinit var tabIgBtn: Button

    private lateinit var limitInput: EditText
    private lateinit var warningBox: TextView
    private lateinit var dailyStatsText: TextView

    private var isRunning = false
    private var autoFollowPending = false

    private var selectedPlatform = "Instagram"
    private var selectedTaskType = "Follow"
    private var selectedSortBy = "Bayaran tertinggi"
    private var maxDailyLimit = 150
    private var todayCompletedCount = 0

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        loadDailyStats()
        CookieManager.getInstance().setAcceptCookie(true)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#121214"))
        }

        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(14, 12, 14, 12)
            setBackgroundColor(Color.parseColor("#1E1E24"))
        }

        tabHomeBtn = createTabButton("HOME", "#2563EB", marginEnd = 6) { switchTab(0) }
        tabPrBtn = createTabButton("PR.SOCIAL", "#3F3F46", marginStart = 4, marginEnd = 4) { switchTab(1) }
        tabIgBtn = createTabButton("INSTAGRAM", "#3F3F46", marginStart = 6) { switchTab(2) }

        topBar.addView(tabHomeBtn)
        topBar.addView(tabPrBtn)
        topBar.addView(tabIgBtn)

        val contentContainer = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        }

        homeScroll = buildHomeDashboard()
        webPrSocial = createConfiguredWebView(isInstagram = false).apply { visibility = View.GONE }
        webInstagram = createConfiguredWebView(isInstagram = true).apply { visibility = View.GONE }

        contentContainer.addView(homeScroll)
        contentContainer.addView(webPrSocial)
        contentContainer.addView(webInstagram)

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
            text = "Status: Siap (Atur filter di HOME & login akun)"
            setTextColor(Color.parseColor("#E4E4E7"))
            textSize = 12.5f
        }

        counterText = TextView(this).apply {
            text = "Hari ini: $todayCompletedCount / $maxDailyLimit tugas"
            setTextColor(Color.parseColor("#4ADE80"))
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
        }

        infoCol.addView(statusText)
        infoCol.addView(counterText)

        toggleBtn = Button(this).apply {
            text = "MULAI BOT"
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#16A34A"))
            setOnClickListener {
                if (!isRunning) {
                    if (todayCompletedCount >= maxDailyLimit) {
                        statusText.text = "Status: Limit harian ($maxDailyLimit) tercapai!"
                        return@setOnClickListener
                    }
                    isRunning = true
                    text = "STOP BOT"
                    setBackgroundColor(Color.parseColor("#DC2626"))
                    switchTab(1)
                    pushConfigToWebView()
                    webPrSocial.evaluateJavascript("window.setBotState(true);", null)
                } else {
                    stopBotManually("Bot dihentikan pengguna.")
                }
            }
        }

        bottomBar.addView(infoCol)
        bottomBar.addView(toggleBtn)

        root.addView(topBar)
        root.addView(contentContainer)
        root.addView(bottomBar)
        setContentView(root)

        webPrSocial.loadUrl("https://pr.social/tasks")
        webInstagram.loadUrl("https://www.instagram.com/accounts/login/")
    }

    private fun buildHomeDashboard(): ScrollView {
        val scroll = ScrollView(this).apply { setBackgroundColor(Color.parseColor("#121214")) }
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 20, 24, 32)
        }

        container.addView(TextView(this).apply {
            text = "Pengaturan Otomatisasi PR.SOCIAL"
            setTextColor(Color.WHITE)
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
        })

        container.addView(TextView(this).apply {
            text = "Mode Cepat (X11 Speed) • Atur filter platform, jenis tugas, dan batas harian Anda."
            setTextColor(Color.parseColor("#A1A1AA"))
            textSize = 12.5f
            setPadding(0, 4, 0, 18)
        })

        container.addView(createSectionLabel("1. Pilih Platform Target"))
        val platformGroup = RadioGroup(this).apply {
            orientation = RadioGroup.VERTICAL
            background = createCardDrawable("#1E1E24")
            setPadding(20, 14, 20, 14)
        }
        val rbIg = createRadio("Instagram (Aktif)", selectedPlatform == "Instagram", true)
        val rbTiktok = createRadio("TikTok (Segera di v1.1.0)", false, false)
        val rbX = createRadio("X / Twitter (Segera di v1.1.0)", false, false)
        platformGroup.addView(rbIg)
        platformGroup.addView(rbTiktok)
        platformGroup.addView(rbX)
        platformGroup.setOnCheckedChangeListener { _, checkedId ->
            if (checkedId == rbIg.id) selectedPlatform = "Instagram"
            savePrefs()
        }
        container.addView(platformGroup)

        container.addView(createSectionLabel("2. Jenis Tugas"))
        val typeGroup = RadioGroup(this).apply {
            orientation = RadioGroup.HORIZONTAL
            background = createCardDrawable("#1E1E24")
            setPadding(20, 14, 20, 14)
        }
        val rbFollow = createRadio("Follow", selectedTaskType == "Follow", true).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val rbAllType = createRadio("Semua Jenis", selectedTaskType == "Semua jenis", true).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        typeGroup.addView(rbFollow)
        typeGroup.addView(rbAllType)
        typeGroup.setOnCheckedChangeListener { _, checkedId ->
            selectedTaskType = if (checkedId == rbFollow.id) "Follow" else "Semua jenis"
            savePrefs()
        }
        container.addView(typeGroup)

        container.addView(createSectionLabel("3. Urutan Pengambilan Tugas"))
        val sortGroup = RadioGroup(this).apply {
            orientation = RadioGroup.HORIZONTAL
            background = createCardDrawable("#1E1E24")
            setPadding(20, 14, 20, 14)
        }
        val rbHighest = createRadio("Bayaran tertinggi", selectedSortBy == "Bayaran tertinggi", true).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val rbNewest = createRadio("Terbaru", selectedSortBy == "Terbaru", true).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        sortGroup.addView(rbHighest)
        sortGroup.addView(rbNewest)
        sortGroup.setOnCheckedChangeListener { _, checkedId ->
            selectedSortBy = if (checkedId == rbHighest.id) "Bayaran tertinggi" else "Terbaru"
            savePrefs()
        }
        container.addView(sortGroup)

        container.addView(createSectionLabel("4. Batas Maksimal Follow per Hari (Max Daily Limit)"))
        val limitCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = createCardDrawable("#1E1E24")
            setPadding(20, 16, 20, 16)
        }

        dailyStatsText = TextView(this).apply {
            text = "Progres Hari Ini: $todayCompletedCount dari $maxDailyLimit tugas"
            setTextColor(Color.parseColor("#4ADE80"))
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 0, 0, 10)
        }
        limitCard.addView(dailyStatsText)

        limitInput = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            setText(maxDailyLimit.toString())
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#71717A"))
            hint = "Contoh: 150"
            setBackgroundColor(Color.parseColor("#27272A"))
            setPadding(20, 16, 20, 16)
        }
        limitCard.addView(limitInput)

        val presetRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 12, 0, 12)
        }
        val presets = listOf("80 (Akun Baru)" to 80, "150 (Aman)" to 150, "200 (Maks)" to 200)
        for ((label, value) in presets) {
            val btn = Button(this).apply {
                text = label
                textSize = 11f
                setTextColor(Color.WHITE)
                setBackgroundColor(Color.parseColor("#3F3F46"))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = 6 }
                setOnClickListener { limitInput.setText(value.toString()) }
            }
            presetRow.addView(btn)
        }
        limitCard.addView(presetRow)

        warningBox = TextView(this).apply {
            textSize = 12f
            setPadding(16, 14, 16, 14)
        }
        updateWarningBanner(maxDailyLimit)
        limitCard.addView(warningBox)

        limitInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val parsed = s?.toString()?.toIntOrNull() ?: 150
                maxDailyLimit = if (parsed > 0) parsed else 1
                savePrefs()
                updateCounterUI()
                updateWarningBanner(maxDailyLimit)
            }
        })

        container.addView(limitCard)

        container.addView(TextView(this).apply {
            text = "Roadmap Update: Dukungan Auto-Like & Follow untuk X (Twitter) dan TikTok akan hadir pada pembaruan berikutnya."
            setTextColor(Color.parseColor("#93C5FD"))
            textSize = 12f
            setPadding(4, 18, 4, 0)
        })

        scroll.addView(container)
        return scroll
    }

    private fun updateWarningBanner(limit: Int) {
        if (limit > 200) {
            warningBox.background = createCardDrawable("#451A1A")
            warningBox.setTextColor(Color.parseColor("#FCA5A5"))
            warningBox.text = "⚠️ PERINGATAN RISIKO TINGGI ($limit/hari):\n" +
                    "Batas di atas rekomendasi aman (150–200/hari) atau kecepatan >20 follow/jam berisiko memicu Action Block sementara hingga pembatasan akun Instagram (maks total following 7.500). Tetap boleh dilanjutkan atas risiko sendiri."
        } else {
            warningBox.background = createCardDrawable("#1E293B")
            warningBox.setTextColor(Color.parseColor("#CBD5E1"))
            warningBox.text = "ℹ️ Panduan Batas Aman Instagram:\n" +
                    "• Akun lama aktif: 150–200 follow/hari | Akun baru: 50–100 follow/hari\n" +
                    "• Batas per jam: ±10–20 follow/jam & total following maksimal 7.500 akun.\n" +
                    "• Anda tetap bebas mengisi angka di atas 200 jika ingin memaksimalkan tugas."
        }
    }

    private fun createSectionLabel(text: String): TextView = TextView(this).apply {
        this.text = text
        setTextColor(Color.parseColor("#F4F4F5"))
        textSize = 14f
        setTypeface(null, Typeface.BOLD)
        setPadding(4, 16, 4, 8)
    }

    private fun createRadio(label: String, checked: Boolean, enabled: Boolean): RadioButton = RadioButton(this).apply {
        text = label
        isChecked = checked
        isEnabled = enabled
        setTextColor(if (enabled) Color.WHITE else Color.parseColor("#71717A"))
        textSize = 13f
    }

    private fun createCardDrawable(hexColor: String): GradientDrawable = GradientDrawable().apply {
        setColor(Color.parseColor(hexColor))
        cornerRadius = 18f
    }

    private fun createTabButton(label: String, bgHex: String, marginStart: Int = 0, marginEnd: Int = 0, onClick: () -> Unit): Button = Button(this).apply {
        text = label
        textSize = 12f
        setTextColor(Color.WHITE)
        setBackgroundColor(Color.parseColor(bgHex))
        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            this.marginStart = marginStart
            this.marginEnd = marginEnd
        }
        setOnClickListener { onClick() }
    }

    private fun switchTab(index: Int) {
        homeScroll.visibility = if (index == 0) View.VISIBLE else View.GONE
        webPrSocial.visibility = if (index == 1) View.VISIBLE else View.GONE
        webInstagram.visibility = if (index == 2) View.VISIBLE else View.GONE

        tabHomeBtn.setBackgroundColor(Color.parseColor(if (index == 0) "#2563EB" else "#3F3F46"))
        tabPrBtn.setBackgroundColor(Color.parseColor(if (index == 1) "#F97316" else "#3F3F46"))
        tabIgBtn.setBackgroundColor(Color.parseColor(if (index == 2) "#E1306C" else "#3F3F46"))
    }

    private fun pushConfigToWebView() {
        val jsConfig = "window.setBotConfig({ platform: '$selectedPlatform', taskType: '$selectedTaskType', sortBy: '$selectedSortBy' });"
        webPrSocial.evaluateJavascript(jsConfig, null)
    }

    private fun stopBotManually(reason: String) {
        isRunning = false
        autoFollowPending = false
        toggleBtn.text = "MULAI BOT"
        toggleBtn.setBackgroundColor(Color.parseColor("#16A34A"))
        statusText.text = "Status: $reason"
        webPrSocial.evaluateJavascript("window.setBotState(false);", null)
    }

    private fun loadDailyStats() {
        val prefs = getSharedPreferences("prsocial_prefs", Context.MODE_PRIVATE)
        val todayKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val savedDate = prefs.getString("last_date", todayKey)

        selectedPlatform = prefs.getString("platform", "Instagram") ?: "Instagram"
        selectedTaskType = prefs.getString("task_type", "Follow") ?: "Follow"
        selectedSortBy = prefs.getString("sort_by", "Bayaran tertinggi") ?: "Bayaran tertinggi"
        maxDailyLimit = prefs.getInt("max_daily_limit", 150)
        todayCompletedCount = if (savedDate == todayKey) prefs.getInt("today_count", 0) else 0
        savePrefs()
    }

    private fun savePrefs() {
        val prefs = getSharedPreferences("prsocial_prefs", Context.MODE_PRIVATE)
        val todayKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        prefs.edit()
            .putString("last_date", todayKey)
            .putString("platform", selectedPlatform)
            .putString("task_type", selectedTaskType)
            .putString("sort_by", selectedSortBy)
            .putInt("max_daily_limit", maxDailyLimit)
            .putInt("today_count", todayCompletedCount)
            .apply()
    }

    private fun updateCounterUI() {
        counterText.text = "Hari ini: $todayCompletedCount / $maxDailyLimit tugas"
        if (::dailyStatsText.isInitialized) {
            dailyStatsText.text = "Progres Hari Ini: $todayCompletedCount dari $maxDailyLimit tugas"
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createConfiguredWebView(isInstagram: Boolean): WebView = WebView(this).apply {
        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
        settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            useWideViewPort = true
            loadWithOverviewMode = true
            userAgentString = if (isInstagram) {
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"
            } else {
                settings.userAgentString.replace("; wv", "")
            }
        }
        addJavascriptInterface(BotJsBridge(), "AndroidBridge")
        webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val url = request.url.toString()
                if (!url.startsWith("http://") && !url.startsWith("https://")) return true
                if (url.contains("applink.instagram.com")) return true
                return false
            }

            override fun onPageFinished(view: WebView, url: String) {
                super.onPageFinished(view, url)
                CookieManager.getInstance().flush()
                if (!isInstagram) {
                    val js = assets.open("prsocial_bot.js").bufferedReader().use { it.readText() }
                    view.evaluateJavascript(js, null)
                    pushConfigToWebView()
                    if (isRunning) view.evaluateJavascript("window.setBotState(true);", null)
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

    inner class BotJsBridge {
        @JavascriptInterface
        fun logStatus(msg: String) {
            runOnUiThread { statusText.text = "Status: $msg" }
        }

        @JavascriptInterface
        fun incrementCompleted() {
            runOnUiThread {
                todayCompletedCount++
                savePrefs()
                updateCounterUI()
                if (todayCompletedCount >= maxDailyLimit) {
                    stopBotManually("Target harian ($maxDailyLimit) tercapai!")
                }
            }
        }

        @JavascriptInterface
        fun openInstagramUrl(url: String) {
            runOnUiThread {
                if (!isRunning) return@runOnUiThread
                autoFollowPending = true
                switchTab(2)
                webInstagram.loadUrl(url)
            }
        }

        @JavascriptInterface
        fun onFollowDone(success: Boolean) {
            runOnUiThread {
                switchTab(1)
                webPrSocial.evaluateJavascript("window.onInstagramFinished($success);", null)
            }
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (webPrSocial.visibility == View.VISIBLE && webPrSocial.canGoBack()) {
            webPrSocial.goBack()
        } else if (webInstagram.visibility == View.VISIBLE && webInstagram.canGoBack()) {
            webInstagram.goBack()
        } else if (homeScroll.visibility != View.VISIBLE) {
            switchTab(0)
        } else {
            super.onBackPressed()
        }
    }
}
