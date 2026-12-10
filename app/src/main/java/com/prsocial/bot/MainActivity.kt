package com.prsocial.bot

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.*
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private lateinit var homeScroll: ScrollView
    private lateinit var webInstagram: WebView
    private lateinit var webTikTok: WebView
    private lateinit var webX: WebView

    private lateinit var statusText: TextView
    private lateinit var counterText: TextView
    private lateinit var toggleBtn: Button
    private lateinit var tabHomeBtn: Button
    private lateinit var tabIgBtn: Button
    private lateinit var tabTtBtn: Button
    private lateinit var tabXBtn: Button

    private lateinit var apiTokenInput: EditText
    private lateinit var igUserInput: EditText
    private lateinit var ttUserInput: EditText
    private lateinit var xUserInput: EditText
    private lateinit var apiLogText: TextView
    private lateinit var limitInput: EditText
    private lateinit var warningBox: TextView
    private lateinit var dailyStatsText: TextView

    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val apiBase = "https://api.pr.social/api/v1"

    private var isRunning = false
    private var pendingPlatform = ""
    private var pendingActionType = "follow"
    private var currentOrderId: Long = -1L
    private var currentAccountIdentity = ""

    private var igLoaded = false
    private var ttLoaded = false
    private var xLoaded = false

    private var apiToken = "prsa_547e97a31ce490598756763f00211c52677106572bc8608d"
    private var igUsername = ""
    private var ttUsername = ""
    private var xUsername = ""

    private var selectedPlatform = "TikTok"
    private var selectedTaskType = "Follow"
    private var maxDailyLimit = 150
    private var todayCompletedCount = 0
    private var todayEarnedUsd = 0.0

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
        tabHomeBtn = createTabButton("HOME (API)", "#2563EB") { switchTab(0) }
        tabIgBtn = createTabButton("IG", "#3F3F46") { switchTab(1) }
        tabTtBtn = createTabButton("TIKTOK", "#3F3F46") { switchTab(2) }
        tabXBtn = createTabButton("X", "#3F3F46") { switchTab(3) }
        topBar.addView(tabHomeBtn); topBar.addView(tabIgBtn); topBar.addView(tabTtBtn); topBar.addView(tabXBtn)

        val contentContainer = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        homeScroll = buildHomeDashboard()
        webInstagram = createConfiguredWebView("instagram").apply { visibility = View.GONE }
        webTikTok = createConfiguredWebView("tiktok").apply { visibility = View.GONE }
        webX = createConfiguredWebView("x").apply { visibility = View.GONE }
        contentContainer.addView(homeScroll); contentContainer.addView(webInstagram)
        contentContainer.addView(webTikTok); contentContainer.addView(webX)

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
            text = "Status: Siap (Native Worker API v1)"
            setTextColor(Color.parseColor("#E4E4E7"))
            textSize = 12f
        }
        counterText = TextView(this).apply {
            text = String.format(Locale.US, "Hari ini: %d / %d tugas ($%.4f)", todayCompletedCount, maxDailyLimit, todayEarnedUsd)
            setTextColor(Color.parseColor("#4ADE80"))
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
        }
        infoCol.addView(statusText); infoCol.addView(counterText)

        toggleBtn = Button(this).apply {
            text = "MULAI BOT"
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#16A34A"))
            setOnClickListener {
                if (!isRunning) {
                    syncInputsToVars()
                    if (apiToken.isBlank()) {
                        statusText.text = "Status: Isi API Token prsa_ dulu!"
                        return@setOnClickListener
                    }
                    if (todayCompletedCount >= maxDailyLimit) {
                        statusText.text = "Status: Limit harian ($maxDailyLimit) tercapai!"
                        return@setOnClickListener
                    }
                    isRunning = true
                    text = "STOP BOT"
                    setBackgroundColor(Color.parseColor("#DC2626"))
                    fetchNextApiOrder()
                } else {
                    stopBotManually("Bot dihentikan pengguna.")
                }
            }
        }
        bottomBar.addView(infoCol); bottomBar.addView(toggleBtn)
        root.addView(topBar); root.addView(contentContainer); root.addView(bottomBar)
        setContentView(root)
    }

    private fun buildHomeDashboard(): ScrollView {
        val scroll = ScrollView(this).apply { setBackgroundColor(Color.parseColor("#121214")) }
        val container = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(24, 20, 24, 36) }

        container.addView(TextView(this).apply {
            text = "PR.SOCIAL Bot v2.0.0 — Native Worker API"
            setTextColor(Color.WHITE); textSize = 18f; setTypeface(null, Typeface.BOLD)
        })
        container.addView(TextView(this).apply {
            text = "Tanpa WebView PR.SOCIAL yang berat — tugas diambil & diklaim langsung lewat API."
            setTextColor(Color.parseColor("#A1A1AA")); textSize = 12.5f; setPadding(0, 4, 0, 12)
        })

        container.addView(createSectionLabel("1. Konfigurasi API & Akun Sosmed"))
        val apiCard = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = createCardDrawable("#1E1E24"); setPadding(20, 16, 20, 16) }

        apiTokenInput = createStyledEditText("API Token (prsa_...)", apiToken, InputType.TYPE_CLASS_TEXT)
        igUserInput = createStyledEditText("Username Instagram (tanpa @)", igUsername, InputType.TYPE_CLASS_TEXT)
        ttUserInput = createStyledEditText("Username TikTok (tanpa @)", ttUsername, InputType.TYPE_CLASS_TEXT)
        xUserInput = createStyledEditText("Username X / Twitter (tanpa @)", xUsername, InputType.TYPE_CLASS_TEXT)

        apiCard.addView(apiTokenInput)
        apiCard.addView(igUserInput)
        apiCard.addView(ttUserInput)
        apiCard.addView(xUserInput)

        val linkBtn = Button(this).apply {
            text = "SIMPAN & TAUTKAN AKUN KE API (/accounts/add)"
            textSize = 12f
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#2563EB"))
            setOnClickListener {
                syncInputsToVars()
                linkAccountsToApi()
            }
        }
        apiCard.addView(linkBtn)

        apiLogText = TextView(this).apply {
            text = "Isi username akun yang sudah login di tab IG / TIKTOK / X, lalu ketuk tombol di atas."
            setTextColor(Color.parseColor("#93C5FD"))
            textSize = 12f
            setPadding(0, 10, 0, 0)
        }
        apiCard.addView(apiLogText)
        container.addView(apiCard)

        container.addView(createSectionLabel("2. Filter Target Tugas"))
        container.addView(createDropdownSpinner(listOf("TikTok", "Instagram", "X"), selectedPlatform) { selectedPlatform = it; savePrefs() })
        container.addView(createDropdownSpinner(listOf("Follow", "Like", "Semua jenis"), selectedTaskType) { selectedTaskType = it; savePrefs() })

        container.addView(createSectionLabel("3. Batas Maksimal Tugas per Hari"))
        val limitCard = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = createCardDrawable("#1E1E24"); setPadding(20, 16, 20, 16) }
        dailyStatsText = TextView(this).apply {
            text = String.format(Locale.US, "Progres Hari Ini: %d / %d tugas ($%.4f)", todayCompletedCount, maxDailyLimit, todayEarnedUsd)
            setTextColor(Color.parseColor("#4ADE80")); textSize = 13f; setTypeface(null, Typeface.BOLD); setPadding(0, 0, 0, 10)
        }
        limitCard.addView(dailyStatsText)

        limitInput = createStyledEditText("Contoh: 150", maxDailyLimit.toString(), InputType.TYPE_CLASS_NUMBER)
        limitCard.addView(limitInput)

        val presetRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, 8, 0, 12) }
        for ((label, value) in listOf("80 (Baru)" to 80, "150 (Aman)" to 150, "200 (Maks)" to 200)) {
            presetRow.addView(Button(this).apply {
                text = label; textSize = 11f; setTextColor(Color.WHITE); setBackgroundColor(Color.parseColor("#3F3F46"))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = 6 }
                setOnClickListener { limitInput.setText(value.toString()) }
            })
        }
        limitCard.addView(presetRow)
        warningBox = TextView(this).apply { textSize = 12f; setPadding(16, 14, 16, 14) }
        updateWarningBanner(maxDailyLimit)
        limitCard.addView(warningBox)

        limitInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val parsed = s?.toString()?.toIntOrNull() ?: 150
                maxDailyLimit = if (parsed > 0) parsed else 1
                savePrefs(); updateCounterUI(); updateWarningBanner(maxDailyLimit)

            }
        })
        container.addView(limitCard)
        scroll.addView(container)
        return scroll
    }

    private fun syncInputsToVars() {
        apiToken = apiTokenInput.text.toString().trim()
        igUsername = igUserInput.text.toString().trim().removePrefix("@")
        ttUsername = ttUserInput.text.toString().trim().removePrefix("@")
        xUsername = xUserInput.text.toString().trim().removePrefix("@")
        savePrefs()
    }

    private fun linkAccountsToApi() {
        apiLogText.text = "Menautkan akun ke PR.SOCIAL API..."
        executor.execute {
            val sb = StringBuilder()
            for ((plat, user) in listOf("instagram" to igUsername, "tiktok" to ttUsername, "twitter" to xUsername)) {
                if (user.isBlank()) continue
                try {
                    val body = JSONObject().put("platform", plat).put("usernames", JSONArray().put(user)).toString()
                    val json = JSONObject(httpPostJson("$apiBase/accounts/add?api_token=${enc(apiToken)}", body))
                    if (json.optBoolean("ok", false)) sb.append("• $plat (@$user): OK (active=${json.optInt("total_active")})\n")
                    else sb.append("• $plat (@$user): ${json.optString("error")}\n")
                } catch (e: Exception) { sb.append("• $plat: Gagal (${e.message})\n") }
            }
            val msg = if (sb.isEmpty()) "Isi minimal satu username sosmed." else sb.toString().trim()
            mainHandler.post { apiLogText.text = msg }
        }
    }

    private fun fetchNextApiOrder() {
        if (!isRunning) return
        val platSlug = when (selectedPlatform) { "Instagram" -> "instagram"; "TikTok" -> "tiktok"; else -> "twitter" }
        val identity = when (platSlug) { "instagram" -> igUsername; "tiktok" -> ttUsername; else -> xUsername }
        if (identity.isBlank()) { stopBotManually("Username $selectedPlatform belum diisi di HOME!"); return }

        statusText.text = "Status: Mencari layanan $selectedPlatform ($selectedTaskType)..."
        executor.execute {
            try {
                val svcJson = JSONObject(httpGet("$apiBase/services?api_token=${enc(apiToken)}"))
                if (svcJson.has("error")) { handleApiError(svcJson); return@execute }
                val services = svcJson.optJSONArray("services") ?: JSONArray()
                val wantAction = when (selectedTaskType) { "Follow" -> "follow"; "Like" -> "like"; else -> "" }

                var chosenServiceId = -1
                var chosenAction = "follow"
                for (i in 0 until services.length()) {
                    val item = services.getJSONObject(i)
                    val p = item.optString("platform")
                    val a = item.optString("action")
                    if (((p == platSlug) || (platSlug == "twitter" && p == "x")) && (wantAction.isEmpty() || a == wantAction) && item.optInt("available", 0) > 0) {
                        chosenServiceId = item.optInt("service_id", -1); chosenAction = a; break
                    }
                }
                if (chosenServiceId == -1) {
                    mainHandler.post { statusText.text = "Status: Tugas kosong, cek lagi 15s..."; mainHandler.postDelayed({ if (isRunning) fetchNextApiOrder() }, 15000) }
                    return@execute
                }
                val orderJson = JSONObject(httpGet("$apiBase/getOrder?service_id=$chosenServiceId&account_identity=${enc(identity)}&api_token=${enc(apiToken)}"))
                if (orderJson.has("error")) { handleApiError(orderJson); return@execute }

                val resp = orderJson.getJSONObject("response")
                val orderId = resp.getLong("id")
                val targetUrl = resp.getString("url")
                val actionMode = resp.optString("action", chosenAction)
                mainHandler.post {
                    if (!isRunning) return@post
                    currentOrderId = orderId; currentAccountIdentity = identity
                    pendingPlatform = if (platSlug == "twitter") "x" else platSlug
                    pendingActionType = if (actionMode == "like") "like" else "follow"
                    statusText.text = "Status: Eksekusi #$orderId ($pendingActionType)..."
                    openSocialTabAndLoad(pendingPlatform, targetUrl)
                }
            } catch (_: Exception) {
                mainHandler.post { statusText.text = "Status: Error jaringan, ulangi 10s..."; mainHandler.postDelayed({ if (isRunning) fetchNextApiOrder() }, 10000) }
            }
        }
    }

    private fun handleApiError(json: JSONObject) {
        val err = json.optString("error", "unknown")
        val retryAfter = json.optInt("retry_after", 20).coerceAtLeast(5)
        mainHandler.post {
            if (!isRunning) return@post
            when (err) {
                "account_not_linked" -> stopBotManually("Akun belum ditautkan! Klik Simpan & Tautkan.")
                "api_token_invalid" -> stopBotManually("API Token tidak valid!")
                else -> { statusText.text = "Status: API '$err' — tunggu ${retryAfter}s..."; mainHandler.postDelayed({ if (isRunning) fetchNextApiOrder() }, retryAfter * 1000L) }
            }
        }
    }

    private fun verifyOrIgnoreOrder(success: Boolean) {
        val oid = currentOrderId; val acc = currentAccountIdentity
        if (oid <= 0 || acc.isBlank()) { if (isRunning) fetchNextApiOrder(); return }
        statusText.text = if (success) "Status: Verifikasi /check #$oid..." else "Status: Melepas /ignore #$oid..."
        executor.execute {
            try {
                if (success) {
                    val resJson = JSONObject(httpGet("$apiBase/check?order_id=$oid&account_identity=${enc(acc)}&api_token=${enc(apiToken)}"))
                    mainHandler.post {
                        if (resJson.optBoolean("ok", false)) {
                            val reward = resJson.optDouble("reward", 0.0)
                            todayCompletedCount++; todayEarnedUsd += reward; savePrefs(); updateCounterUI()
                            if (todayCompletedCount >= maxDailyLimit) { stopBotManually("Target harian ($maxDailyLimit) tercapai!"); return@post }
                            statusText.text = String.format(Locale.US, "Status: Dibayar +$%.4f! Jeda 15s...", reward)
                        } else {
                            statusText.text = "Status: Check '${resJson.optString("error")}', lanjut 15s..."
                        }
                        if (isRunning) mainHandler.postDelayed({ fetchNextApiOrder() }, 15000)
                    }
                } else {
                    httpGet("$apiBase/ignore?order_id=$oid&account_identity=${enc(acc)}&api_token=${enc(apiToken)}")
                    mainHandler.post { statusText.text = "Status: Tugas dilewati, lanjut 8s..."; if (isRunning) mainHandler.postDelayed({ fetchNextApiOrder() }, 8000) }
                }
            } catch (_: Exception) { mainHandler.post { if (isRunning) mainHandler.postDelayed({ fetchNextApiOrder() }, 10000) } }
        }
    }

    private fun openSocialTabAndLoad(platform: String, url: String) {
        when (platform) {
            "instagram" -> { igLoaded = true; switchTab(1); webInstagram.loadUrl(url) }
            "tiktok" -> { ttLoaded = true; switchTab(2); webTikTok.loadUrl(url) }
            "x" -> { xLoaded = true; switchTab(3); webX.loadUrl(url) }
        }
    }

    private fun httpGet(urlStr: String): String {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"; connectTimeout = 15000; readTimeout = 15000; setRequestProperty("Accept", "application/json")
        }
        return (if (conn.responseCode in 200..299) conn.inputStream else (conn.errorStream ?: conn.inputStream)).bufferedReader().use { it.readText() }
    }

    private fun httpPostJson(urlStr: String, jsonBody: String): String {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"; doOutput = true; connectTimeout = 15000; readTimeout = 15000
            setRequestProperty("Content-Type", "application/json"); setRequestProperty("Accept", "application/json")
        }
        conn.outputStream.use { it.write(jsonBody.toByteArray(Charsets.UTF_8)) }
        return (if (conn.responseCode in 200..299) conn.inputStream else (conn.errorStream ?: conn.inputStream)).bufferedReader().use { it.readText() }
    }

    private fun enc(v: String): String = URLEncoder.encode(v, "UTF-8")

    private fun createStyledEditText(hintStr: String, initialVal: String, type: Int) = EditText(this).apply {
        inputType = type; setText(initialVal); hint = hintStr; setTextColor(Color.WHITE)
        setHintTextColor(Color.parseColor("#71717A")); setBackgroundColor(Color.parseColor("#27272A")); setPadding(20, 16, 20, 16)
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 10 }
    }

    private fun createDropdownSpinner(items: List<String>, currentVal: String, onSelect: (String) -> Unit): Spinner {
        val adapter = object : ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, items) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup) =
                (super.getView(position, convertView, parent) as TextView).apply { setTextColor(Color.WHITE); textSize = 14f; setPadding(24, 22, 24, 22) }
            override fun getDropDownView(position: Int, convertView: View?, parent: ViewGroup) =
                (super.getDropDownView(position, convertView, parent) as TextView).apply { setBackgroundColor(Color.parseColor("#27272A")); setTextColor(Color.WHITE); textSize = 14f; setPadding(28, 26, 28, 26) }
        }
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        return Spinner(this).apply {
            this.adapter = adapter; background = createCardDrawable("#1E1E24")
            val idx = items.indexOf(currentVal); if (idx >= 0) setSelection(idx)
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, pos: Int, id: Long) { onSelect(items[pos]) }
                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }
        }
    }

    private fun updateWarningBanner(limit: Int) {
        if (limit > 200) {
            warningBox.background = createCardDrawable("#451A1A"); warningBox.setTextColor(Color.parseColor("#FCA5A5"))
            warningBox.text = "⚠️ PERINGATAN ($limit/hari): Melampaui batas aman 150–200 aksi/hari berisiko memicu Action Block."
        } else {
            warningBox.background = createCardDrawable("#1E293B"); warningBox.setTextColor(Color.parseColor("#CBD5E1"))
            warningBox.text = "ℹ️ Mode API Aktif: Jeda otomatis ±15 detik antar aksi sesuai parameter 'delay' dari /services."
        }
    }

    private fun createSectionLabel(text: String): TextView {
        return TextView(this).apply {
            this.text = text
            setTextColor(Color.parseColor("#F4F4F5"))
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setPadding(4, 16, 4, 8)
        }
    }

    private fun createCardDrawable(hexColor: String): GradientDrawable {
        return GradientDrawable().apply {
            setColor(Color.parseColor(hexColor))
            cornerRadius = 18f
        }
    }

    private fun createTabButton(label: String, bgHex: String, onClick: () -> Unit): Button {
        return Button(this).apply {
            text = label
            textSize = 11.5f
            setPadding(4, 0, 4, 0)
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor(bgHex))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = 3
                marginEnd = 3
            }
            setOnClickListener { onClick() }
        }
    }

    private fun switchTab(index: Int) {
        homeScroll.visibility = if (index == 0) View.VISIBLE else View.GONE
        webInstagram.visibility = if (index == 1) View.VISIBLE else View.GONE
        webTikTok.visibility = if (index == 2) View.VISIBLE else View.GONE
        webX.visibility = if (index == 3) View.VISIBLE else View.GONE
        tabHomeBtn.setBackgroundColor(Color.parseColor(if (index == 0) "#2563EB" else "#3F3F46"))
        tabIgBtn.setBackgroundColor(Color.parseColor(if (index == 1) "#E1306C" else "#3F3F46"))
        tabTtBtn.setBackgroundColor(Color.parseColor(if (index == 2) "#06B6D4" else "#3F3F46"))
        tabXBtn.setBackgroundColor(Color.parseColor(if (index == 3) "#0EA5E9" else "#3F3F46"))
        if (index == 1 && !igLoaded) { igLoaded = true; webInstagram.loadUrl("https://www.instagram.com/accounts/login/") }
        else if (index == 2 && !ttLoaded) { ttLoaded = true; webTikTok.loadUrl("https://www.tiktok.com/login") }
        else if (index == 3 && !xLoaded) { xLoaded = true; webX.loadUrl("https://x.com/i/flow/login") }
    }

    private fun stopBotManually(reason: String) {
        isRunning = false; pendingPlatform = ""; toggleBtn.text = "MULAI BOT"
        toggleBtn.setBackgroundColor(Color.parseColor("#16A34A")); statusText.text = "Status: $reason"
    }

    private fun loadDailyStats() {
        val prefs = getSharedPreferences("prsocial_prefs", Context.MODE_PRIVATE)
        val todayKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        apiToken = prefs.getString("api_token", apiToken) ?: apiToken
        igUsername = prefs.getString("ig_user", "") ?: ""
        ttUsername = prefs.getString("tt_user", "") ?: ""
        xUsername = prefs.getString("x_user", "") ?: ""
        selectedPlatform = prefs.getString("platform", "TikTok") ?: "TikTok"
        selectedTaskType = prefs.getString("task_type", "Follow") ?: "Follow"
        maxDailyLimit = prefs.getInt("max_daily_limit", 150)
        val isToday = prefs.getString("last_date", todayKey) == todayKey
        todayCompletedCount = if (isToday) prefs.getInt("today_count", 0) else 0
        todayEarnedUsd = if (isToday) prefs.getFloat("today_usd", 0f).toDouble() else 0.0
        savePrefs()
    }

    private fun savePrefs() {
        val todayKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        getSharedPreferences("prsocial_prefs", Context.MODE_PRIVATE).edit()
            .putString("last_date", todayKey).putString("api_token", apiToken)
            .putString("ig_user", igUsername).putString("tt_user", ttUsername).putString("x_user", xUsername)
            .putString("platform", selectedPlatform).putString("task_type", selectedTaskType)
            .putInt("max_daily_limit", maxDailyLimit).putInt("today_count", todayCompletedCount)
            .putFloat("today_usd", todayEarnedUsd.toFloat()).apply()
    }

    private fun updateCounterUI() {
        counterText.text = String.format(Locale.US, "Hari ini: %d / %d tugas ($%.4f)", todayCompletedCount, maxDailyLimit, todayEarnedUsd)
        if (::dailyStatsText.isInitialized) dailyStatsText.text = String.format(Locale.US, "Progres Hari Ini: %d / %d tugas ($%.4f)", todayCompletedCount, maxDailyLimit, todayEarnedUsd)
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createConfiguredWebView(type: String): WebView = WebView(this).apply {
        setLayerType(View.LAYER_TYPE_HARDWARE, null)
        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
        settings.apply {
            javaScriptEnabled = true; domStorageEnabled = true; databaseEnabled = true
            cacheMode = WebSettings.LOAD_DEFAULT; useWideViewPort = true; loadWithOverviewMode = true
            javaScriptCanOpenWindowsAutomatically = true; setSupportMultipleWindows(true)
            userAgentString = "Mozilla/5.0 (Linux; Android 14; Pixel 8 Pro) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.6778.135 Mobile Safari/537.36"
        }
        addJavascriptInterface(BotJsBridge(), "AndroidBridge")
        webChromeClient = object : WebChromeClient() {
            override fun onCreateWindow(view: WebView, isDialog: Boolean, isUserGesture: Boolean, resultMsg: Message?): Boolean {
                val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                val tempWeb = WebView(this@MainActivity).apply {
                    settings.javaScriptEnabled = true; settings.domStorageEnabled = true; settings.userAgentString = view.settings.userAgentString
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(v: WebView, req: WebResourceRequest): Boolean {
                            val u = req.url.toString(); if (u.startsWith("http")) view.loadUrl(u); return true
                        }
                    }
                }
                transport.webView = tempWeb; resultMsg.sendToTarget(); return true
            }
        }
        webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val url = request.url.toString()
                if (!url.startsWith("http://") && !url.startsWith("https://")) return true
                if (url.contains("applink.instagram.com") || url.startsWith("intent:")) return true
                return false
            }
            override fun onPageFinished(view: WebView, url: String) {
                super.onPageFinished(view, url); CookieManager.getInstance().flush()
                view.evaluateJavascript(assets.open("${type}_bot.js").bufferedReader().use { it.readText() }, null)
                if (pendingPlatform == type && isRunning) {
                    pendingPlatform = ""
                    val fn = when (type) { "instagram" -> "executeInstagramAction"; "tiktok" -> "executeTikTokAction"; else -> "executeXAction" }
                    view.evaluateJavascript("window.$fn('$pendingActionType');", null)
                }
            }
        }
    }

    inner class BotJsBridge {
        @JavascriptInterface fun logStatus(msg: String) { runOnUiThread { statusText.text = "Status: $msg" } }
        @JavascriptInterface fun incrementCompleted() {}
        @JavascriptInterface fun openSocialUrl(platform: String, url: String, actionType: String) {}
        @JavascriptInterface fun onSocialActionDone(success: Boolean) { runOnUiThread { switchTab(0); verifyOrIgnoreOrder(success) } }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        when {
            webInstagram.visibility == View.VISIBLE && webInstagram.canGoBack() -> webInstagram.goBack()
            webTikTok.visibility == View.VISIBLE && webTikTok.canGoBack() -> webTikTok.goBack()
            webX.visibility == View.VISIBLE && webX.canGoBack() -> webX.goBack()
            homeScroll.visibility != View.VISIBLE -> switchTab(0)
            else -> super.onBackPressed()
        }
    }
}
