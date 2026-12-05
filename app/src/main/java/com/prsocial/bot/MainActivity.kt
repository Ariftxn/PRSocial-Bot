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
    private lateinit var webTikTok: WebView
    private lateinit var webX: WebView

    private lateinit var statusText: TextView
    private lateinit var counterText: TextView
    private lateinit var toggleBtn: Button
    private lateinit var tabHomeBtn: Button
    private lateinit var tabPrBtn: Button
    private lateinit var tabIgBtn: Button
    private lateinit var tabTtBtn: Button
    private lateinit var tabXBtn: Button

    private lateinit var limitInput: EditText
    private lateinit var warningBox: TextView
    private lateinit var dailyStatsText: TextView

    private var isRunning = false
    private var pendingPlatform = ""
    private var pendingActionType = "follow"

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
            setPadding(8, 10, 8, 10)
            setBackgroundColor(Color.parseColor("#1E1E24"))
        }

        tabHomeBtn = createTabButton("HOME", "#2563EB") { switchTab(0) }
        tabPrBtn = createTabButton("PR", "#3F3F46") { switchTab(1) }
        tabIgBtn = createTabButton("IG", "#3F3F46") { switchTab(2) }
        tabTtBtn = createTabButton("TIKTOK", "#3F3F46") { switchTab(3) }
        tabXBtn = createTabButton("X", "#3F3F46") { switchTab(4) }

        topBar.addView(tabHomeBtn)
        topBar.addView(tabPrBtn)
        topBar.addView(tabIgBtn)
        topBar.addView(tabTtBtn)
        topBar.addView(tabXBtn)

        val contentContainer = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        }

        homeScroll = buildHomeDashboard()
        webPrSocial = createConfiguredWebView("pr").apply { visibility = View.GONE }
        webInstagram = createConfiguredWebView("instagram").apply { visibility = View.GONE }
        webTikTok = createConfiguredWebView("tiktok").apply { visibility = View.GONE }
        webX = createConfiguredWebView("x").apply { visibility = View.GONE }

        contentContainer.addView(homeScroll)
        contentContainer.addView(webPrSocial)
        contentContainer.addView(webInstagram)
        contentContainer.addView(webTikTok)
        contentContainer.addView(webX)

        val bottomBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(18, 12, 18, 12)
            setBackgroundColor(Color.parseColor("#1E1E24"))
        }

        val infoCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        statusText = TextView(this).apply {
            text = "Status: Siap (Login IG, TikTok & X di tab atas)"
            setTextColor(Color.parseColor("#E4E4E7"))
            textSize = 12f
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
        webTikTok.loadUrl("https://www.tiktok.com/login")
        webX.loadUrl("https://x.com/i/flow/login")
    }

    private fun buildHomeDashboard(): ScrollView {
        val scroll = ScrollView(this).apply { setBackgroundColor(Color.parseColor("#121214")) }
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 20, 24, 32)
        }

        container.addView(TextView(this).apply {
            text = "PR.SOCIAL Bot v1.1.0 — Multi-Platform"
            setTextColor(Color.WHITE)
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
        })

        container.addView(TextView(this).apply {
            text = "Login akun di tab IG, TIKTOK, dan X terlebih dahulu sebelum memulai otomatisasi."
            setTextColor(Color.parseColor("#A1A1AA"))
            textSize = 12.5f
            setPadding(0, 4, 0, 14)
        })

        container.addView(createSectionLabel("1. Pilih Platform Target"))
        val platformGroup = RadioGroup(this).apply {
            orientation = RadioGroup.HORIZONTAL
            background = createCardDrawable("#1E1E24")
            setPadding(16, 14, 16, 14)
        }
        val rbIg = createRadio("Instagram", selectedPlatform == "Instagram").apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val rbTt = createRadio("TikTok", selectedPlatform == "TikTok").apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val rbX = createRadio("X", selectedPlatform == "X").apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.8f)
        }
        platformGroup.addView(rbIg)
        platformGroup.addView(rbTt)
        platformGroup.addView(rbX)
        platformGroup.setOnCheckedChangeListener { _, checkedId ->
            selectedPlatform = when (checkedId) {
                rbTt.id -> "TikTok"
                rbX.id -> "X"
                else -> "Instagram"
            }
            savePrefs()
        }
        container.addView(platformGroup)

        container.addView(createSectionLabel("2. Jenis Tugas (Follow / Like)"))
        val typeGroup = RadioGroup(this).apply {
            orientation = RadioGroup.HORIZONTAL
            background = createCardDrawable("#1E1E24")
            setPadding(16, 14, 16, 14)
        }
        val rbFollow = createRadio("Follow", selectedTaskType == "Follow").apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val rbLike = createRadio("Like (Suka)", selectedTaskType == "Like").apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val rbAllType = createRadio("Semua", selectedTaskType == "Semua jenis").apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.9f)
        }
        typeGroup.addView(rbFollow)
        typeGroup.addView(rbLike)
        typeGroup.addView(rbAllType)
        typeGroup.setOnCheckedChangeListener { _, checkedId ->
            selectedTaskType = when (checkedId) {
                rbLike.id -> "Like"
                rbAllType.id -> "Semua jenis"
                else -> "Follow"
            }
            savePrefs()
        }
        container.addView(typeGroup)

        container.addView(createSectionLabel("3. Urutan Pengambilan Tugas"))
        val sortGroup = RadioGroup(this).apply {
            orientation = RadioGroup.HORIZONTAL
            background = createCardDrawable("#1E1E24")
            setPadding(16, 14, 16, 14)
        }
        val rbHighest = createRadio("Bayaran tertinggi", selectedSortBy == "Bayaran tertinggi").apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val rbNewest = createRadio("Terbaru", selectedSortBy == "Terbaru").apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        sortGroup.addView(rbHighest)
        sortGroup.addView(rbNewest)
        sortGroup.setOnCheckedChangeListener { _, checkedId ->
            selectedSortBy = if (checkedId == rbHighest.id) "Bayaran tertinggi" else "Terbaru"
            savePrefs()
        }
        container.addView(sortGroup)

        container.addView(createSectionLabel("4. Batas Maksimal Tugas per Hari (Max Daily Limit)"))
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
        scroll.addView(container)
        return scroll
    }

    private fun updateWarningBanner(limit: Int) {
        if (limit > 200) {
            warningBox.background = createCardDrawable("#451A1A")
            warningBox.setTextColor(Color.parseColor("#FCA5A5"))
            warningBox.text = "⚠️ PERINGATAN RISIKO TINGGI ($limit/hari):\n" +
                    "Melampaui batas aman harian (150–200/hari) atau kecepatan >20 aksi/jam berisiko memicu Action Block sementara hingga pembatasan akun. Tetap boleh dilanjutkan atas risiko sendiri."
        } else {
            warningBox.background = createCardDrawable("#1E293B")
            warningBox.setTextColor(Color.parseColor("#CBD5E1"))
            warningBox.text = "ℹ️ Panduan Batas Aman:\n" +
                    "• Akun lama aktif: 150–200 aksi/hari | Akun baru: 50–100 aksi/hari\n" +
                    "• Kecepatan disarankan ±10–20 aksi/jam (total following IG maks 7.500).\n" +
                    "• Anda tetap bebas mengisi angka lebih tinggi jika ingin memaksimalkan tugas."
        }
    }

    private fun createSectionLabel(text: String): TextView = TextView(this).apply {
        this.text = text
        setTextColor(Color.parseColor("#F4F4F5"))
        textSize = 14f
        setTypeface(null, Typeface.BOLD)
        setPadding(4, 16, 4, 8)
    }

    private fun createRadio(label: String, checked: Boolean): RadioButton = RadioButton(this).apply {
        text = label
        isChecked = checked
        setTextColor(Color.WHITE)
        textSize = 12.5f
    }

    private fun createCardDrawable(hexColor: String): GradientDrawable = GradientDrawable().apply {
        setColor(Color.parseColor(hexColor))
        cornerRadius = 18f
    }

    private fun createTabButton(label: String, bgHex: String, onClick: () -> Unit): Button = Button(this).apply {
        text = label
        textSize = 11f
        setPadding(4, 0, 4, 0)
        setTextColor(Color.WHITE)
        setBackgroundColor(Color.parseColor(bgHex))
        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginStart = 3
            marginEnd = 3
        }
        setOnClickListener { onClick() }
    }

    private fun switchTab(index: Int) {
        homeScroll.visibility = if (index == 0) View.VISIBLE else View.GONE
        webPrSocial.visibility = if (index == 1) View.VISIBLE else View.GONE
        webInstagram.visibility = if (index == 2) View.VISIBLE else View.GONE
        webTikTok.visibility = if (index == 3) View.VISIBLE else View.GONE
        webX.visibility = if (index == 4) View.VISIBLE else View.GONE

        tabHomeBtn.setBackgroundColor(Color.parseColor(if (index == 0) "#2563EB" else "#3F3F46"))
        tabPrBtn.setBackgroundColor(Color.parseColor(if (index == 1) "#F97316" else "#3F3F46"))
        tabIgBtn.setBackgroundColor(Color.parseColor(if (index == 2) "#E1306C" else "#3F3F46"))
        tabTtBtn.setBackgroundColor(Color.parseColor(if (index == 3) "#00F2FE" else "#3F3F46"))
        tabXBtn.setBackgroundColor(Color.parseColor(if (index == 4) "#0EA5E9" else "#3F3F46"))
    }

    private fun pushConfigToWebView() {
        val jsConfig = "window.setBotConfig({ platform: '$selectedPlatform', taskType: '$selectedTaskType', sortBy: '$selectedSortBy' });"
        webPrSocial.evaluateJavascript(jsConfig, null)
    }

    private fun stopBotManually(reason: String) {
        isRunning = false
        pendingPlatform = ""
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
    private fun createConfiguredWebView(type: String): WebView = WebView(this).apply {
        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
        settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            useWideViewPort = true
            loadWithOverviewMode = true
            userAgentString = if (type != "pr") {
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
                if (url.contains("applink.instagram.com") || url.startsWith("intent:")) return true
                return false
            }

            override fun onPageFinished(view: WebView, url: String) {
                super.onPageFinished(view, url)
                CookieManager.getInstance().flush()
                when (type) {
                    "pr" -> {
                        val js = assets.open("prsocial_bot.js").bufferedReader().use { it.readText() }
                        view.evaluateJavascript(js, null)
                        pushConfigToWebView()
                        if (isRunning) view.evaluateJavascript("window.setBotState(true);", null)
                    }
                    "instagram" -> {
                        val js = assets.open("instagram_bot.js").bufferedReader().use { it.readText() }
                        view.evaluateJavascript(js, null)
                        if (pendingPlatform == "instagram" && isRunning) {
                            pendingPlatform = ""
                            view.evaluateJavascript("window.executeInstagramAction('$pendingActionType');", null)
                        }
                    }
                    "tiktok" -> {
                        val js = assets.open("tiktok_bot.js").bufferedReader().use { it.readText() }
                        view.evaluateJavascript(js, null)
                        if (pendingPlatform == "tiktok" && isRunning) {
                            pendingPlatform = ""
                            view.evaluateJavascript("window.executeTikTokAction('$pendingActionType');", null)
                        }
                    }
                    "x" -> {
                        val js = assets.open("x_bot.js").bufferedReader().use { it.readText() }
                        view.evaluateJavascript(js, null)
                        if (pendingPlatform == "x" && isRunning) {
                            pendingPlatform = ""
                            view.evaluateJavascript("window.executeXAction('$pendingActionType');", null)
                        }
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
        fun openSocialUrl(platform: String, url: String, actionType: String) {
            runOnUiThread {
                if (!isRunning) return@runOnUiThread
                pendingPlatform = platform
                pendingActionType = actionType
                when (platform) {
                    "instagram" -> {
                        switchTab(2)
                        webInstagram.loadUrl(url)
                    }
                    "tiktok" -> {
                        switchTab(3)
                        webTikTok.loadUrl(url)
                    }
                    "x" -> {
                        switchTab(4)
                        webX.loadUrl(url)
                    }
                }
            }
        }

        @JavascriptInterface
        fun onSocialActionDone(success: Boolean) {
            runOnUiThread {
                switchTab(1)
                webPrSocial.evaluateJavascript("window.onSocialFinished($success);", null)
            }
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        when {
            webPrSocial.visibility == View.VISIBLE && webPrSocial.canGoBack() -> webPrSocial.goBack()
            webInstagram.visibility == View.VISIBLE && webInstagram.canGoBack() -> webInstagram.goBack()
            webTikTok.visibility == View.VISIBLE && webTikTok.canGoBack() -> webTikTok.goBack()
            webX.visibility == View.VISIBLE && webX.canGoBack() -> webX.goBack()
            homeScroll.visibility != View.VISIBLE -> switchTab(0)
            else -> super.onBackPressed()
        }
    }
}
