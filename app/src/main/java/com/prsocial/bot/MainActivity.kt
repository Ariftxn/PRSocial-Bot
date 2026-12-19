package com.prsocial.bot

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.*
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.os.SystemClock
import android.text.Editable
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.util.Base64
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.PixelCopy
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.webkit.*
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

class MainActivity : AppCompatActivity() {

    companion object {
        private const val VIEW_MODE_HOME = 0
        private const val VIEW_MODE_VIEW = 1
        private const val PR_TASKS_URL = "https://pr.social/tasks"
        private const val MAX_HOME_URL = "https://web.max.ru/"
        private const val APP_VERSION_LABEL = "v1.2.3-max"
        private const val FILE_CHOOSER_REQ = 4401
    }

    private data class ActivityEntry(val time: String, val message: String, val type: String)

    // Core layout & WebView containers
    private lateinit var homePanel: FrameLayout
    private lateinit var homeScroll: ScrollView
    private lateinit var webPrSocial: WebView
    private lateinit var webMax: WebView

    // Shared status / compact bar views (PR & MAX tabs)
    private lateinit var statusText: TextView
    private lateinit var counterText: TextView
    private lateinit var toggleBtn: Button
    private lateinit var compactModeHomeBtn: LinearLayout
    private lateinit var compactModeViewBtn: LinearLayout
    private lateinit var compactModeHomeIcon: VectorIconView
    private lateinit var compactModeViewIcon: VectorIconView
    private lateinit var compactModeHomeLabel: TextView
    private lateinit var compactModeViewLabel: TextView
    private lateinit var compactModeHintText: TextView

    // Top Navigation views
    private lateinit var tabHomeBtn: View
    private lateinit var tabPrBtn: View
    private lateinit var tabMaxBtn: View
    private lateinit var tabDivLeft: View
    private lateinit var tabDivRight: View
    private lateinit var tabHomeLabel: TextView
    private lateinit var tabPrLabel: TextView
    private lateinit var tabMaxLabel: TextView
    private lateinit var tabHomeIcon: VectorIconView
    private lateinit var tabPrIcon: VectorIconView
    private lateinit var tabMaxIcon: VectorIconView

    // Settings controls
    private lateinit var limitInput: EditText
    private lateinit var warningBox: TextView
    private lateinit var dailyStatsText: TextView
    private lateinit var sortSpinner: Spinner
    private lateinit var settingsCardView: LinearLayout

    // HOME dashboard dynamic views
    private lateinit var readyPill: LinearLayout
    private lateinit var readyPillBg: GradientDrawable
    private lateinit var readyDot: View
    private lateinit var readyText: TextView
    private lateinit var botStatusValueText: TextView
    private lateinit var botStatusSubText: TextView
    private lateinit var botPlayIconView: VectorIconView
    private lateinit var botPlayCircleBg: GradientDrawable
    private lateinit var platformValueText: TextView
    private lateinit var progressPillText: TextView
    private lateinit var progressView: GradientProgressView
    private lateinit var maxLimitLabelText: TextView
    private lateinit var activityContainer: LinearLayout

    // HOME bottom primary action (dual mode HOME / VIEW + running controls)
    private lateinit var homeBottomAction: FrameLayout
    private lateinit var homeDualStartRow: LinearLayout
    private lateinit var homeRunningPanel: LinearLayout
    private lateinit var homeModeHomePill: LinearLayout
    private lateinit var homeModeViewPill: LinearLayout
    private lateinit var homeModeHomeIcon: VectorIconView
    private lateinit var homeModeViewIcon: VectorIconView
    private lateinit var homeModeHomeLabel: TextView
    private lateinit var homeModeViewLabel: TextView
    private lateinit var homeStopSubText: TextView
    private lateinit var compactBottomBar: LinearLayout

    // Runtime state
    private val handler = Handler(Looper.getMainLooper())
    private var pendingTasksRunnable: Runnable? = null

    private var activeTabIndex = 0
    private var activeBotWebTab = 1 // 1 = PR, 2 = MAX
    private var botViewMode = VIEW_MODE_HOME
    private var preferredViewMode = VIEW_MODE_HOME

    private var isRunning = false
    private var awaitingTasksPageStart = false
    private var tasksNavAttemptCount = 0
    private var tasksLoadTriggered = false
    private var tasksStartToken = 0
    private var isCapturingProof = false

    private var pendingPlatform = ""
    private var pendingActionType = "join"
    private var pendingMaxUrl = ""
    private var maxLoaded = false
    private var maxSessionActive = false
    private var maxSessionId = 0L
    private var maxSessionStartedAt = 0L
    private var maxWatchdogRunnable: Runnable? = null
    private var lastRawStatus = "Siap (Mode MAX + Auto Screenshot)"
    private var lastStatusIsAlert = false

    // Screenshot proof & upload chooser state
    private var pendingProofFile: File? = null
    private var pendingProofBase64: String? = null
    private var pendingProofName: String = "max_proof.jpg"
    private var filePathCallback: ValueCallback<Array<Uri>>? = null

    private var selectedPlatform = "MAX"
    private var selectedTaskType = "Gabung Saluran"
    private var selectedSortBy = "Bayaran tertinggi"
    private var maxDailyLimit = 150
    private var todayCompletedCount = 0
    private val activityLogs = mutableListOf<ActivityEntry>()

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Wajib sebelum setContentView agar fallback draw(canvas) dapat menangkap halaman penuh WebView
        try {
            WebView.enableSlowWholeDocumentDraw()
        } catch (_: Throwable) {
        }
        supportActionBar?.hide()
        window.statusBarColor = Color.parseColor("#0B0D1E")
        window.navigationBarColor = Color.parseColor("#070713")
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }

        loadDailyStats()
        loadActivityLogs()
        CookieManager.getInstance().setAcceptCookie(true)

        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#070713"))
            clipChildren = false
        }
        val mainColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        val topBar = buildTopNavigation()
        val contentContainer = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }

        buildSettingsPanel()

        webPrSocial = createConfiguredWebView("pr").apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            visibility = View.GONE
        }
        webMax = createConfiguredWebView("max").apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            visibility = View.GONE
        }

        homeScroll = buildHomeDashboard()
        homePanel = FrameLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            background = HomeBackdropDrawable()
            isClickable = true
            isFocusable = true
            addView(homeScroll)
        }

        contentContainer.addView(webPrSocial)
        contentContainer.addView(webMax)
        contentContainer.addView(homePanel)

        val bottomHost = FrameLayout(this).apply {
            clipChildren = false
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        homeBottomAction = buildHomePrimaryCta()
        compactBottomBar = buildCompactBottomBar().apply { visibility = View.GONE }
        bottomHost.addView(homeBottomAction)
        bottomHost.addView(compactBottomBar)

        mainColumn.addView(topBar)
        mainColumn.addView(contentContainer)
        mainColumn.addView(bottomHost)
        root.addView(mainColumn)
        setContentView(root)

        updateCounterUI()
        updateBotStateVisuals()
        renderRecentActivities()
        switchTab(0)

        webPrSocial.loadUrl(PR_TASKS_URL)
    }

    override fun onDestroy() {
        cancelPendingTasksCheck()
        clearStoredProof()
        filePathCallback?.onReceiveValue(null)
        filePathCallback = null
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == FILE_CHOOSER_REQ) {
            val cb = filePathCallback
            filePathCallback = null
            if (cb != null) {
                val results = try {
                    WebChromeClient.FileChooserParams.parseResult(resultCode, data)
                } catch (_: Exception) {
                    if (resultCode == Activity.RESULT_OK && data?.data != null) {
                        arrayOf(data.data!!)
                    } else null
                }
                cb.onReceiveValue(results)
            }
        }
    }

    private fun buildTopNavigation(): FrameLayout {
        val outer = FrameLayout(this).apply {
            clipChildren = false
            clipToPadding = false
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(76f)
            )
            background = TopBarShellDrawable(dpf(22f), dpf(10f))
        }
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            clipChildren = false
            clipToPadding = false
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(66f),
                Gravity.TOP
            )
        }

        val homeParts = createNavTabItem("HOME", "home") { onTopHomeTabClicked() }
        tabHomeBtn = homeParts.container
        tabHomeIcon = homeParts.icon
        tabHomeLabel = homeParts.label

        tabDivLeft = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(1f), dp(34f))
            setBackgroundColor(Color.parseColor("#2A2E52"))
        }

        val prParts = createNavTabItem("PR", "pr") { switchTab(1) }
        tabPrBtn = prParts.container
        tabPrIcon = prParts.icon
        tabPrLabel = prParts.label

        tabDivRight = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(1f), dp(34f))
            setBackgroundColor(Color.parseColor("#2A2E52"))
        }

        val maxParts = createNavTabItem("MAX", "max") { switchTab(2) }
        tabMaxBtn = maxParts.container
        tabMaxIcon = maxParts.icon
        tabMaxLabel = maxParts.label

        row.addView(tabHomeBtn)
        row.addView(tabDivLeft)
        row.addView(tabPrBtn)
        row.addView(tabDivRight)
        row.addView(tabMaxBtn)
        outer.addView(row)
        return outer
    }

    private fun onTopHomeTabClicked() {
        if (isRunning && botViewMode != VIEW_MODE_HOME) {
            setBotViewMode(VIEW_MODE_HOME, jumpIfRunning = false, announce = true)
        } else {
            switchTab(0)
        }
    }

    private data class NavTabParts(val container: LinearLayout, val icon: VectorIconView, val label: TextView)

    private fun createNavTabItem(text: String, iconKind: String, onClick: () -> Unit): NavTabParts {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            isClickable = true
            isFocusable = true
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
            setPadding(dp(4f), dp(4f), dp(4f), dp(5f))
            setOnClickListener { onClick() }
        }
        val icon = VectorIconView(this, iconKind).apply {
            val w = if (iconKind == "pr") dp(36f) else dp(23f)
            val h = dp(23f)
            layoutParams = LinearLayout.LayoutParams(w, h)
        }
        val lbl = TextView(this).apply {
            this.text = text
            gravity = Gravity.CENTER_HORIZONTAL
            textSize = 11.5f
            letterSpacing = 0.04f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding(0, dp(3f), 0, 0)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        box.addView(icon)
        box.addView(lbl)
        return NavTabParts(box, icon, lbl)
    }

    private fun buildHomeDashboard(): ScrollView {
        val scroll = ScrollView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            isFillViewport = true
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            setBackgroundColor(Color.TRANSPARENT)
        }
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10f), dp(2f), dp(10f), dp(10f))
        }

        // Brand Header
        val brandRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6f), dp(4f), dp(4f), dp(10f))
        }
        val brandLogo = VectorIconView(this, "pr").apply {
            layoutParams = LinearLayout.LayoutParams(dp(50f), dp(34f))
        }
        val brandTextCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(10f)
            }
        }
        val titleLine = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val prTitle = TextView(this).apply {
            text = "PR."
            setTextColor(Color.WHITE)
            textSize = 21.5f
            setTypeface(Typeface.DEFAULT, Typeface.BOLD_ITALIC)
            includeFontPadding = false
        }
        val socialTitle = GradientTextView(
            this,
            "SOCIAL",
            intArrayOf(
                Color.parseColor("#38BDF8"),
                Color.parseColor("#2563EB"),
                Color.parseColor("#8B2CFF")
            )
        ).apply {
            textSize = 21.5f
            setTypeface(Typeface.DEFAULT, Typeface.BOLD_ITALIC)
            includeFontPadding = false
            setPadding(0, 0, dp(4f), 0)
        }
        titleLine.addView(prTitle)
        titleLine.addView(socialTitle)

        val subtitle = TextView(this).apply {
            text = "MAX Auto-Join & Screenshot Proof"
            setTextColor(Color.parseColor("#A6AAC5"))
            textSize = 11.5f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, dp(1f), 0, 0)
        }
        brandTextCol.addView(titleLine)
        brandTextCol.addView(subtitle)

        readyPillBg = GradientDrawable().apply {
            cornerRadius = dpf(999f)
            setColor(Color.parseColor("#133322"))
            setStroke(dp(1f), Color.parseColor("#6600E85A"))
        }
        readyPill = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = makeRipple(readyPillBg, 999f)
            setPadding(dp(10f), dp(5f), dp(11f), dp(5f))
            isClickable = true
            isFocusable = true
            setOnClickListener {
                Toast.makeText(this@MainActivity, statusText.text.toString(), Toast.LENGTH_SHORT).show()
            }
        }
        readyDot = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(8f), dp(8f))
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#00E85A"))
            }
        }
        readyText = TextView(this).apply {
            text = "Ready"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#47FF8F"))
            setPadding(dp(6f), 0, 0, 0)
        }
        readyPill.addView(readyDot)
        readyPill.addView(readyText)

        val settingsBg = GradientDrawable().apply {
            cornerRadius = dpf(12f)
            setColor(Color.parseColor("#171A32"))
            setStroke(dp(1f), Color.parseColor("#2F355D"))
        }
        val settingsBtn = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(40f), dp(40f)).apply { marginStart = dp(8f) }
            background = makeRipple(settingsBg, 12f)
            isClickable = true
            isFocusable = true
            contentDescription = "Settings"
            setOnClickListener { showSettingsDialog() }
        }
        settingsBtn.addView(VectorIconView(this, "gear").apply {
            layoutParams = FrameLayout.LayoutParams(dp(20f), dp(20f), Gravity.CENTER)
        })

        brandRow.addView(brandLogo)
        brandRow.addView(brandTextCol)
        brandRow.addView(readyPill)
        brandRow.addView(settingsBtn)
        container.addView(brandRow)

        // Welcome Section
        val welcomeCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(6f), dp(4f), dp(6f), dp(14f))
        }
        welcomeCol.addView(TextView(this).apply {
            text = "Welcome Back! \uD83D\uDC4B"
            setTextColor(Color.WHITE)
            textSize = 25f
            setTypeface(null, Typeface.BOLD)
            letterSpacing = -0.01f
        })
        welcomeCol.addView(TextView(this).apply {
            text = "Otomasi Gabung MAX + tangkapan layar bukti."
            setTextColor(Color.parseColor("#A6AAC5"))
            textSize = 13f
            setPadding(0, dp(3f), 0, 0)
        })
        container.addView(welcomeCol)

        // Bot Status Card
        val statusCardBg = GradientCardDrawable(
            fillColors = intArrayOf(Color.parseColor("#151C3C"), Color.parseColor("#0F1228"), Color.parseColor("#0E1D3B")),
            borderColors = intArrayOf(Color.parseColor("#38BDF8"), Color.parseColor("#2563EB"), Color.parseColor("#8B2CFF"), Color.parseColor("#00CFFF")),
            radiusPx = dpf(20f),
            strokePx = dpf(1.3f),
            glowPadPx = dpf(4f),
            glowLeftColor = Color.parseColor("#300077FF"),
            glowRightColor = Color.parseColor("#2A00CFFF"),
            waveColorA = Color.parseColor("#160077FF"),
            waveColorB = Color.parseColor("#1200CFFF"),
            drawWaves = true
        )
        val statusCard = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = statusCardBg
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(112f)
            )
            setPadding(dp(14f), dp(12f), dp(12f), dp(12f))
        }

        val statusLeft = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.15f)
            isClickable = true
            isFocusable = true
            setOnClickListener {
                if (!isRunning) initiateBotStart(preferredViewMode) else stopBotManually("Bot dihentikan pengguna.")
            }
        }
        botPlayCircleBg = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(Color.parseColor("#1E335C"), Color.parseColor("#141F3D"))
        ).apply {
            shape = GradientDrawable.OVAL
            setStroke(dp(1.5f), Color.parseColor("#38BDF8"))
        }
        val playGlowWrap = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(54f), dp(54f))
            background = SoftCircleGlowDrawable(Color.parseColor("#440077FF"))
        }
        val playBtn = FrameLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(dp(45f), dp(45f), Gravity.CENTER)
            background = makeRipple(botPlayCircleBg, 999f)
        }
        botPlayIconView = VectorIconView(this, "play", Color.parseColor("#7DD3FC")).apply {
            layoutParams = FrameLayout.LayoutParams(dp(17f), dp(17f), Gravity.CENTER).apply {
                marginStart = dp(2f)
            }
        }
        playBtn.addView(botPlayIconView)
        playGlowWrap.addView(playBtn)

        val statusTextCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(8f)
            }
        }
        statusTextCol.addView(TextView(this).apply {
            text = "Status Bot"
            setTextColor(Color.parseColor("#A6AAC5"))
            textSize = 11f
            maxLines = 1
        })
        botStatusValueText = TextView(this).apply {
            text = "Stopped"
            setTextColor(Color.WHITE)
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, dp(1f), 0, 0)
        }
        botStatusSubText = TextView(this).apply {
            text = "Pilih HOME / VIEW"
            setTextColor(Color.parseColor("#9298BA"))
            textSize = 10.5f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, dp(1f), 0, 0)
        }
        statusTextCol.addView(botStatusValueText)
        statusTextCol.addView(botStatusSubText)
        statusLeft.addView(playGlowWrap)
        statusLeft.addView(statusTextCol)

        val statusDivider = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(1f), dp(54f)).apply {
                marginStart = dp(4f)
                marginEnd = dp(8f)
            }
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.TRANSPARENT, Color.parseColor("#665F6795"), Color.TRANSPARENT)
            )
        }

        val statusRight = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.0f)
            isClickable = true
            isFocusable = true
            setOnClickListener { showSettingsDialog() }
        }
        val maxMiniIcon = VectorIconView(this, "max").apply {
            layoutParams = LinearLayout.LayoutParams(dp(28f), dp(28f))
        }
        val platTextCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(8f)
            }
        }
        platTextCol.addView(TextView(this).apply {
            text = "Platform"
            setTextColor(Color.parseColor("#A6AAC5"))
            textSize = 11f
            maxLines = 1
        })
        platformValueText = TextView(this).apply {
            text = selectedPlatform
            setTextColor(Color.WHITE)
            textSize = 15.5f
            setTypeface(null, Typeface.BOLD)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        val platUnderline = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(2.5f)
            ).apply {
                topMargin = dp(4f)
                marginEnd = dp(6f)
            }
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(Color.parseColor("#00CFFF"), Color.parseColor("#2563EB"), Color.parseColor("#8B2CFF"))
            ).apply { cornerRadius = dpf(999f) }
        }
        platTextCol.addView(platformValueText)
        platTextCol.addView(platUnderline)
        statusRight.addView(maxMiniIcon)
        statusRight.addView(platTextCol)

        statusCard.addView(statusLeft)
        statusCard.addView(statusDivider)
        statusCard.addView(statusRight)
        container.addView(statusCard)

        // Platform Cards: MAX & PR
        val cardsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            isBaselineAligned = false
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8f) }
        }

        val maxCardBg = GradientCardDrawable(
            fillColors = intArrayOf(Color.parseColor("#0A2A5C"), Color.parseColor("#0A132C"), Color.parseColor("#0C1E44")),
            borderColors = intArrayOf(Color.parseColor("#38BDF8"), Color.parseColor("#0077FF"), Color.parseColor("#1E3A7A")),
            radiusPx = dpf(20f),
            strokePx = dpf(1.3f),
            glowPadPx = dpf(4f),
            glowLeftColor = Color.parseColor("#300095FF"),
            glowRightColor = Color.parseColor("#2400CFFF"),
            waveColorA = Color.parseColor("#300077FF"),
            waveColorB = Color.parseColor("#2400CFFF"),
            drawWaves = true
        )
        val maxCard = buildPlatformCard(
            bg = maxCardBg,
            iconKind = "max",
            iconW = 48f,
            iconH = 48f,
            title = "MAX",
            desc = "Login & cek channel\nweb.max.ru Anda",
            arrowFill = "#102C59",
            arrowStroke = "#2B68C4"
        ) { switchTab(2) }
        (maxCard.layoutParams as LinearLayout.LayoutParams).marginEnd = dp(3f)

        val prCardBg = GradientCardDrawable(
            fillColors = intArrayOf(Color.parseColor("#221242"), Color.parseColor("#0D0D26"), Color.parseColor("#161038")),
            borderColors = intArrayOf(Color.parseColor("#A855F7"), Color.parseColor("#6366F1"), Color.parseColor("#2C2458")),
            radiusPx = dpf(20f),
            strokePx = dpf(1.3f),
            glowPadPx = dpf(4f),
            glowLeftColor = Color.parseColor("#2A8B2CFF"),
            glowRightColor = Color.parseColor("#206366F1"),
            waveColorA = Color.parseColor("#288B2CFF"),
            waveColorB = Color.parseColor("#206366F1"),
            drawWaves = true
        )
        val prCard = buildPlatformCard(
            bg = prCardBg,
            iconKind = "pr",
            iconW = 60f,
            iconH = 40f,
            title = "PR",
            desc = "Kelola filter & tugas\nPR.SOCIAL",
            arrowFill = "#24184B",
            arrowStroke = "#6547B0"
        ) { switchTab(1) }
        (prCard.layoutParams as LinearLayout.LayoutParams).marginStart = dp(3f)

        cardsRow.addView(maxCard)
        cardsRow.addView(prCard)
        container.addView(cardsRow)

        // Daily Progress Card
        val progressCardBg = GradientDrawable().apply {
            cornerRadius = dpf(18f)
            setColor(Color.parseColor("#111326"))
            setStroke(dp(1f), Color.parseColor("#23284A"))
        }
        val progressCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = makeRipple(progressCardBg, 18f)
            isClickable = true
            isFocusable = true
            setPadding(dp(16f), dp(14f), dp(16f), dp(14f))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(8f)
                marginStart = dp(4f)
                marginEnd = dp(4f)
            }
            setOnClickListener { showSettingsDialog() }
        }

        val progHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        progHeader.addView(VectorIconView(this, "bars", Color.parseColor("#9DA9EC")).apply {
            layoutParams = LinearLayout.LayoutParams(dp(20f), dp(18f))
        })
        progHeader.addView(TextView(this).apply {
            text = "Progress Harian"
            setTextColor(Color.WHITE)
            textSize = 15.5f
            setTypeface(null, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(10f)
            }
        })
        progressPillText = TextView(this).apply {
            text = "$todayCompletedCount / $maxDailyLimit"
            setTextColor(Color.WHITE)
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
            setPadding(dp(13f), dp(5f), dp(13f), dp(5f))
            background = GradientDrawable().apply {
                cornerRadius = dpf(999f)
                setColor(Color.parseColor("#181C36"))
                setStroke(dp(1f), Color.parseColor("#323862"))
            }
        }
        progHeader.addView(progressPillText)

        progressView = GradientProgressView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(22f)
            ).apply {
                topMargin = dp(10f)
                bottomMargin = dp(8f)
            }
        }

        val progFooter = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        progFooter.addView(VectorIconView(this, "calendar", Color.parseColor("#9DA5C7")).apply {
            layoutParams = LinearLayout.LayoutParams(dp(15f), dp(15f))
        })
        maxLimitLabelText = TextView(this).apply {
            text = "Batas Maksimal: $maxDailyLimit tugas per hari"
            setTextColor(Color.parseColor("#A6AAC5"))
            textSize = 12f
            setPadding(dp(8f), 0, 0, 0)
        }
        progFooter.addView(maxLimitLabelText)

        progressCard.addView(progHeader)
        progressCard.addView(progressView)
        progressCard.addView(progFooter)
        container.addView(progressCard)

        // Recent Activity Card
        val actCardBg = GradientDrawable().apply {
            cornerRadius = dpf(18f)
            setColor(Color.parseColor("#111326"))
            setStroke(dp(1f), Color.parseColor("#23284A"))
        }
        val actCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = actCardBg
            setPadding(dp(16f), dp(14f), dp(16f), dp(16f))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(12f)
                marginStart = dp(4f)
                marginEnd = dp(4f)
            }
        }
        val actHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        actHeader.addView(VectorIconView(this, "history", Color.parseColor("#E4E8FF")).apply {
            layoutParams = LinearLayout.LayoutParams(dp(22f), dp(22f))
        })
        actHeader.addView(TextView(this).apply {
            text = "Aktivitas Terbaru"
            setTextColor(Color.WHITE)
            textSize = 15.5f
            setTypeface(null, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(10f)
            }
        })
        val viewAllBtn = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            isFocusable = true
            setPadding(dp(6f), dp(4f), dp(2f), dp(4f))
            setOnClickListener { showAllActivityDialog() }
        }
        viewAllBtn.addView(TextView(this).apply {
            text = "Lihat Semua"
            setTextColor(Color.parseColor("#C2C8E6"))
            textSize = 12.5f
        })
        viewAllBtn.addView(VectorIconView(this, "chevron", Color.parseColor("#C2C8E6")).apply {
            layoutParams = LinearLayout.LayoutParams(dp(11f), dp(13f)).apply { marginStart = dp(4f) }
        })
        actHeader.addView(viewAllBtn)

        activityContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10f) }
        }

        actCard.addView(actHeader)
        actCard.addView(activityContainer)
        container.addView(actCard)

        scroll.addView(container)
        return scroll
    }

    private fun buildPlatformCard(
        bg: Drawable,
        iconKind: String,
        iconW: Float,
        iconH: Float,
        title: String,
        desc: String,
        arrowFill: String,
        arrowStroke: String,
        onClick: () -> Unit
    ): LinearLayout {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = makeRipple(bg, 20f)
            isClickable = true
            isFocusable = true
            minimumHeight = dp(160f)
            setPadding(dp(16f), dp(18f), dp(14f), dp(16f))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
            setOnClickListener { onClick() }
        }
        val iconHolder = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(62f), dp(50f))
        }
        iconHolder.addView(VectorIconView(this, iconKind).apply {
            layoutParams = FrameLayout.LayoutParams(dp(iconW), dp(iconH), Gravity.START or Gravity.CENTER_VERTICAL)
        })
        val spacer = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(16f), 1f)
        }
        val bottom = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.BOTTOM
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        val textCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        textCol.addView(TextView(this).apply {
            text = title
            setTextColor(Color.WHITE)
            textSize = 16.5f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setTypeface(null, Typeface.BOLD)
        })
        textCol.addView(TextView(this).apply {
            text = desc
            setTextColor(Color.parseColor("#B2B6CE"))
            textSize = 11f
            setLineSpacing(dpf(1.5f), 1f)
            setPadding(0, dp(2f), dp(4f), 0)
        })
        val arrowCircle = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(34f), dp(34f))
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor(arrowFill))
                setStroke(dp(1f), Color.parseColor(arrowStroke))
            }
        }
        arrowCircle.addView(VectorIconView(this, "chevron", Color.WHITE).apply {
            layoutParams = FrameLayout.LayoutParams(dp(12f), dp(14f), Gravity.CENTER).apply {
                marginStart = dp(1f)
            }
        })
        bottom.addView(textCol)
        bottom.addView(arrowCircle)

        card.addView(iconHolder)
        card.addView(spacer)
        card.addView(bottom)
        return card
    }

    private fun buildHomePrimaryCta(): FrameLayout {
        val wrapper = FrameLayout(this).apply {
            clipChildren = false
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            setPadding(dp(10f), dp(4f), dp(10f), dp(10f))
            setBackgroundColor(Color.parseColor("#0A0B1B"))
        }

        // State 1 (Stopped): Dual Mulai Mode Buttons — HOME & VIEW
        homeDualStartRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            clipChildren = false
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        val startHomeBtn = buildDualStartButton(
            title = "HOME",
            subtitle = "Mulai • Diam di Home",
            iconKind = "home",
            fillColors = intArrayOf(
                Color.parseColor("#7C3AED"),
                Color.parseColor("#3B82F6"),
                Color.parseColor("#1D4ED8")
            ),
            glowLeft = Color.parseColor("#487C3AED"),
            glowRight = Color.parseColor("#401D4ED8")
        ) {
            initiateBotStart(VIEW_MODE_HOME)
        }
        (startHomeBtn.layoutParams as LinearLayout.LayoutParams).marginEnd = dp(3f)

        val startViewBtn = buildDualStartButton(
            title = "VIEW",
            subtitle = "Mulai • Lihat PR ↔ MAX",
            iconKind = "eye",
            fillColors = intArrayOf(
                Color.parseColor("#0EA5E9"),
                Color.parseColor("#2563EB"),
                Color.parseColor("#8B2CFF")
            ),
            glowLeft = Color.parseColor("#480EA5E9"),
            glowRight = Color.parseColor("#488B2CFF")
        ) {
            initiateBotStart(VIEW_MODE_VIEW)
        }
        (startViewBtn.layoutParams as LinearLayout.LayoutParams).marginStart = dp(3f)

        homeDualStartRow.addView(startHomeBtn)
        homeDualStartRow.addView(startViewBtn)

        // State 2 (Running): Mode switcher pill (HOME / VIEW) + Hentikan Bot button
        homeRunningPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        val switcherShell = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4f), dp(4f), dp(4f), dp(4f))
            background = GradientDrawable().apply {
                cornerRadius = dpf(14f)
                setColor(Color.parseColor("#13162D"))
                setStroke(dp(1f), Color.parseColor("#2B3159"))
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(40f)
            ).apply { bottomMargin = dp(7f) }
        }

        val homeParts = buildModePill("home", "HOME • Diam") {
            setBotViewMode(VIEW_MODE_HOME, jumpIfRunning = false, announce = true)
        }
        homeModeHomePill = homeParts.container
        homeModeHomeIcon = homeParts.icon
        homeModeHomeLabel = homeParts.label

        val viewParts = buildModePill("eye", "VIEW • Live") {
            setBotViewMode(VIEW_MODE_VIEW, jumpIfRunning = true, announce = true)
        }
        homeModeViewPill = viewParts.container
        homeModeViewIcon = viewParts.icon
        homeModeViewLabel = viewParts.label

        switcherShell.addView(homeModeHomePill)
        switcherShell.addView(homeModeViewPill)

        val stopBg = GradientCardDrawable(
            fillColors = intArrayOf(
                Color.parseColor("#E11D48"),
                Color.parseColor("#C026D3"),
                Color.parseColor("#7C3AED")
            ),
            borderColors = intArrayOf(
                Color.parseColor("#66FFFFFF"),
                Color.parseColor("#22FFFFFF"),
                Color.parseColor("#55FFFFFF")
            ),
            radiusPx = dpf(18f),
            strokePx = dpf(1f),
            glowPadPx = dpf(4f),
            glowLeftColor = Color.parseColor("#55E11D48"),
            glowRightColor = Color.parseColor("#507C3AED"),
            waveColorA = Color.TRANSPARENT,
            waveColorB = Color.TRANSPARENT,
            drawWaves = false
        )
        val stopBtn = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(62f)
            )
            background = makeRipple(stopBg, 18f)
            isClickable = true
            isFocusable = true
            setOnClickListener { stopBotManually("Bot dihentikan pengguna.") }
        }
        val stopRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setPadding(dp(16f), 0, dp(16f), 0)
        }
        stopRow.addView(VectorIconView(this, "stop", Color.WHITE).apply {
            layoutParams = LinearLayout.LayoutParams(dp(18f), dp(18f))
        })
        val stopTextCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1f
            ).apply {
                marginStart = dp(10f)
                marginEnd = dp(10f)
            }
        }
        stopTextCol.addView(TextView(this).apply {
            text = "Hentikan Bot"
            setTextColor(Color.WHITE)
            textSize = 16.5f
            setTypeface(null, Typeface.BOLD)
            includeFontPadding = false
        })
        homeStopSubText = TextView(this).apply {
            text = lastRawStatus
            setTextColor(Color.parseColor("#FCE7F3"))
            textSize = 11f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, dp(2f), 0, 0)
        }
        stopTextCol.addView(homeStopSubText)
        stopRow.addView(stopTextCol)
        stopBtn.addView(stopRow)

        homeRunningPanel.addView(switcherShell)
        homeRunningPanel.addView(stopBtn)

        wrapper.addView(homeDualStartRow)
        wrapper.addView(homeRunningPanel)
        return wrapper
    }

    private fun buildDualStartButton(
        title: String,
        subtitle: String,
        iconKind: String,
        fillColors: IntArray,
        glowLeft: Int,
        glowRight: Int,
        onClick: () -> Unit
    ): FrameLayout {
        val bg = GradientCardDrawable(
            fillColors = fillColors,
            borderColors = intArrayOf(
                Color.parseColor("#66FFFFFF"),
                Color.parseColor("#22FFFFFF"),
                Color.parseColor("#55FFFFFF")
            ),
            radiusPx = dpf(18f),
            strokePx = dpf(1f),
            glowPadPx = dpf(4f),
            glowLeftColor = glowLeft,
            glowRightColor = glowRight,
            waveColorA = Color.TRANSPARENT,
            waveColorB = Color.TRANSPARENT,
            drawWaves = false
        )
        return FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(72f), 1f)
            background = makeRipple(bg, 18f)
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }

            val inner = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                setPadding(dp(10f), dp(6f), dp(10f), dp(6f))
            }
            val iconCircle = FrameLayout(this@MainActivity).apply {
                layoutParams = LinearLayout.LayoutParams(dp(34f), dp(34f))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.parseColor("#2DFFFFFF"))
                    setStroke(dp(1f), Color.parseColor("#55FFFFFF"))
                }
            }
            iconCircle.addView(VectorIconView(this@MainActivity, iconKind, Color.WHITE).apply {
                layoutParams = FrameLayout.LayoutParams(dp(17f), dp(17f), Gravity.CENTER)
            })
            val col = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = dp(8f)
                }
            }
            col.addView(TextView(this@MainActivity).apply {
                text = title
                setTextColor(Color.WHITE)
                textSize = 15.5f
                setTypeface(null, Typeface.BOLD)
                maxLines = 1
                includeFontPadding = false
            })
            col.addView(TextView(this@MainActivity).apply {
                text = subtitle
                setTextColor(Color.parseColor("#EEF2FF"))
                textSize = 10f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setPadding(0, dp(2f), 0, 0)
            })
            inner.addView(iconCircle)
            inner.addView(col)
            addView(inner)
        }
    }

    private data class ModePillParts(val container: LinearLayout, val icon: VectorIconView, val label: TextView)

    private fun buildModePill(iconKind: String, text: String, onClick: () -> Unit): ModePillParts {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            isClickable = true
            isFocusable = true
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
            setPadding(dp(8f), dp(2f), dp(8f), dp(2f))
            setOnClickListener { onClick() }
        }
        val icon = VectorIconView(this, iconKind, Color.parseColor("#A6AAC5")).apply {
            layoutParams = LinearLayout.LayoutParams(dp(14f), dp(14f))
        }
        val lbl = TextView(this).apply {
            this.text = text
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#A6AAC5"))
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(dp(6f), 0, 0, 0)
        }
        box.addView(icon)
        box.addView(lbl)
        return ModePillParts(box, icon, lbl)
    }

    private fun buildCompactBottomBar(): LinearLayout {
        val wrapper = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12f), dp(7f), dp(12f), dp(9f))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#0D1022"))
                setStroke(dp(1f), Color.parseColor("#23284A"))
            }
        }

        val modeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(30f)
            ).apply { bottomMargin = dp(6f) }
        }
        modeRow.addView(TextView(this).apply {
            text = "Mode:"
            setTextColor(Color.parseColor("#9DA5C7"))
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 0, dp(8f), 0)
        })

        val cHomeParts = buildModePill("home", "HOME") {
            setBotViewMode(VIEW_MODE_HOME, jumpIfRunning = false, announce = isRunning)
        }
        compactModeHomeBtn = cHomeParts.container.apply {
            layoutParams = LinearLayout.LayoutParams(dp(82f), ViewGroup.LayoutParams.MATCH_PARENT).apply {
                marginEnd = dp(6f)
            }
        }
        compactModeHomeIcon = cHomeParts.icon
        compactModeHomeLabel = cHomeParts.label

        val cViewParts = buildModePill("eye", "VIEW") {
            setBotViewMode(VIEW_MODE_VIEW, jumpIfRunning = true, announce = isRunning)
        }
        compactModeViewBtn = cViewParts.container.apply {
            layoutParams = LinearLayout.LayoutParams(dp(82f), ViewGroup.LayoutParams.MATCH_PARENT)
        }
        compactModeViewIcon = cViewParts.icon
        compactModeViewLabel = cViewParts.label

        compactModeHintText = TextView(this).apply {
            text = "Diam di Home"
            setTextColor(Color.parseColor("#7D85AD"))
            textSize = 10.5f
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply {
                marginStart = dp(6f)
            }
        }

        modeRow.addView(compactModeHomeBtn)
        modeRow.addView(compactModeViewBtn)
        modeRow.addView(compactModeHintText)

        val mainRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val infoCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(10f)
            }
        }
        statusText = TextView(this).apply {
            text = "Status: $lastRawStatus"
            setTextColor(Color.parseColor("#E4E8FF"))
            textSize = 11.5f
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
        }
        counterText = TextView(this).apply {
            text = "Hari ini: $todayCompletedCount / $maxDailyLimit tugas"
            setTextColor(Color.parseColor("#00E85A"))
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
        }
        infoCol.addView(statusText)
        infoCol.addView(counterText)

        toggleBtn = Button(this).apply {
            text = "MULAI BOT"
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            isAllCaps = true
            setPadding(dp(16f), dp(8f), dp(16f), dp(8f))
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(Color.parseColor("#0EA5E9"), Color.parseColor("#2563EB"))
            ).apply { cornerRadius = dpf(12f) }
            setOnClickListener {
                if (!isRunning) initiateBotStart(preferredViewMode) else stopBotManually("Bot dihentikan pengguna.")
            }
        }
        mainRow.addView(infoCol)
        mainRow.addView(toggleBtn)

        wrapper.addView(modeRow)
        wrapper.addView(mainRow)
        return wrapper
    }

    private fun buildSettingsPanel() {
        settingsCardView = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20f), dp(18f), dp(20f), dp(18f))
            background = GradientDrawable().apply {
                cornerRadius = dpf(22f)
                setColor(Color.parseColor("#111326"))
                setStroke(dp(1.2f), Color.parseColor("#2F355D"))
            }
        }

        settingsCardView.addView(TextView(this).apply {
            text = "Pengaturan Bot"
            setTextColor(Color.WHITE)
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
        })
        settingsCardView.addView(TextView(this).apply {
            text = "Mode MAX Only (Join + Auto Screenshot Proof) • $APP_VERSION_LABEL"
            setTextColor(Color.parseColor("#A6AAC5"))
            textSize = 12f
            setPadding(0, dp(2f), 0, dp(10f))
        })

        settingsCardView.addView(createSectionLabel("1. Platform Target"))
        settingsCardView.addView(createReadOnlyBadge("MAX (max.ru / web.max.ru)"))

        settingsCardView.addView(createSectionLabel("2. Sistem Bukti"))
        settingsCardView.addView(createReadOnlyBadge("Auto Capture (Opsi 2) + Auto Upload"))

        settingsCardView.addView(createSectionLabel("3. Urutkan Menurut"))
        val sortItems = listOf("Bayaran tertinggi", "Terbaru")
        sortSpinner = createDropdownSpinner(sortItems, selectedSortBy) { picked ->
            if (picked != selectedSortBy) {
                selectedSortBy = picked
                savePrefs()
                if (::webPrSocial.isInitialized) pushConfigToWebView()
            }
        }
        settingsCardView.addView(sortSpinner)

        settingsCardView.addView(createSectionLabel("4. Batas Maksimal Tugas per Hari"))
        val limitCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = createCardDrawable("#17182D")
            setPadding(dp(14f), dp(12f), dp(14f), dp(12f))
        }
        dailyStatsText = TextView(this).apply {
            text = "Progres Hari Ini: $todayCompletedCount dari $maxDailyLimit tugas"
            setTextColor(Color.parseColor("#00E85A"))
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 0, 0, dp(8f))
        }
        limitCard.addView(dailyStatsText)

        limitInput = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            setText(maxDailyLimit.toString())
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#777D9C"))
            hint = "Contoh: 150"
            background = createCardDrawable("#0D1022")
            setPadding(dp(14f), dp(11f), dp(14f), dp(11f))
        }
        limitCard.addView(limitInput)

        val presetRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(10f), 0, dp(10f))
        }
        for ((label, value) in listOf("50 (Baru)" to 50, "100 (Aman)" to 100, "150 (Tinggi)" to 150)) {
            presetRow.addView(Button(this).apply {
                text = label
                textSize = 11f
                isAllCaps = false
                setTextColor(Color.WHITE)
                background = GradientDrawable().apply {
                    cornerRadius = dpf(10f)
                    setColor(Color.parseColor("#24294A"))
                    setStroke(dp(1f), Color.parseColor("#384070"))
                }
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = dp(5f)
                }
                setOnClickListener { limitInput.setText(value.toString()) }
            })
        }
        limitCard.addView(presetRow)

        warningBox = TextView(this).apply {
            textSize = 11.5f
            setPadding(dp(12f), dp(10f), dp(12f), dp(10f))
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
        settingsCardView.addView(limitCard)
    }

    private fun showSettingsDialog() {
        (settingsCardView.parent as? ViewGroup)?.removeView(settingsCardView)
        val sortItems = listOf("Bayaran tertinggi", "Terbaru")
        val idx = sortItems.indexOf(selectedSortBy)
        if (idx >= 0) sortSpinner.setSelection(idx, false)
        if (limitInput.text.toString() != maxDailyLimit.toString()) {
            limitInput.setText(maxDailyLimit.toString())
        }
        updateWarningBanner(maxDailyLimit)

        val scrollWrap = ScrollView(this).apply {
            addView(settingsCardView)
        }
        val dialog = AlertDialog.Builder(this).setView(scrollWrap).create()
        val closeTag = "settings_close_btn"
        if (settingsCardView.findViewWithTag<View>(closeTag) == null) {
            settingsCardView.addView(Button(this).apply {
                tag = closeTag
                text = "Simpan & Tutup"
                isAllCaps = false
                setTextColor(Color.WHITE)
                textSize = 14f
                setTypeface(null, Typeface.BOLD)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    dp(46f)
                ).apply { topMargin = dp(14f) }
                background = GradientDrawable(
                    GradientDrawable.Orientation.LEFT_RIGHT,
                    intArrayOf(Color.parseColor("#0EA5E9"), Color.parseColor("#2563EB"))
                ).apply { cornerRadius = dpf(14f) }
            })
        }
        settingsCardView.findViewWithTag<Button>(closeTag)?.setOnClickListener { dialog.dismiss() }
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.show()
    }

    private fun showAllActivityDialog() {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20f), dp(18f), dp(20f), dp(18f))
            background = GradientDrawable().apply {
                cornerRadius = dpf(22f)
                setColor(Color.parseColor("#111326"))
                setStroke(dp(1.2f), Color.parseColor("#2F355D"))
            }
        }
        card.addView(TextView(this).apply {
            text = "Semua Aktivitas"
            setTextColor(Color.WHITE)
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
        })
        card.addView(TextView(this).apply {
            text = if (activityLogs.isEmpty()) "Belum ada aktivitas tercatat." else "${activityLogs.size} catatan terbaru"
            setTextColor(Color.parseColor("#A6AAC5"))
            textSize = 12f
            setPadding(0, dp(2f), 0, dp(12f))
        })

        val listCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        if (activityLogs.isEmpty()) {
            listCol.addView(buildEmptyActivityView())
        } else {
            activityLogs.forEachIndexed { i, entry ->
                listCol.addView(buildActivityRow(entry, showDivider = i < activityLogs.lastIndex))
            }
        }
        val scroller = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(320f)
            )
            addView(listCol)
        }
        card.addView(scroller)

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(12f) }
        }
        val dialog = AlertDialog.Builder(this).setView(card).create()
        if (activityLogs.isNotEmpty()) {
            btnRow.addView(Button(this).apply {
                text = "Hapus Log"
                isAllCaps = false
                setTextColor(Color.parseColor("#FCA5A5"))
                background = createCardDrawable("#2B1726")
                layoutParams = LinearLayout.LayoutParams(0, dp(42f), 1f).apply { marginEnd = dp(6f) }
                setOnClickListener {
                    activityLogs.clear()
                    saveActivityLogs()
                    renderRecentActivities()
                    dialog.dismiss()
                }
            })
        }
        btnRow.addView(Button(this).apply {
            text = "Tutup"
            isAllCaps = false
            setTextColor(Color.WHITE)
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(Color.parseColor("#0EA5E9"), Color.parseColor("#2563EB"))
            ).apply { cornerRadius = dpf(12f) }
            layoutParams = LinearLayout.LayoutParams(0, dp(42f), 1f)
            setOnClickListener { dialog.dismiss() }
        })
        card.addView(btnRow)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.show()
    }

    private fun renderRecentActivities() {
        if (!::activityContainer.isInitialized) return
        activityContainer.removeAllViews()
        if (activityLogs.isEmpty()) {
            activityContainer.addView(buildEmptyActivityView())
            return
        }
        val visible = activityLogs.take(4)
        visible.forEachIndexed { idx, entry ->
            activityContainer.addView(buildActivityRow(entry, showDivider = idx < visible.lastIndex))
        }
    }

    private fun buildEmptyActivityView(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        setPadding(dp(8f), dp(10f), dp(8f), dp(8f))
        addView(VectorIconView(this@MainActivity, "empty_doc").apply {
            layoutParams = LinearLayout.LayoutParams(dp(72f), dp(54f))
        })
        addView(TextView(this@MainActivity).apply {
            text = "Belum ada aktivitas"
            setTextColor(Color.WHITE)
            textSize = 14.5f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, dp(8f), 0, 0)
        })
        addView(TextView(this@MainActivity).apply {
            text = "Aktivitas Anda akan muncul di sini."
            setTextColor(Color.parseColor("#8E94B6"))
            textSize = 12f
            setPadding(0, dp(2f), 0, 0)
        })
    }

    private fun buildActivityRow(entry: ActivityEntry, showDivider: Boolean): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        val row = LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(8f), 0, dp(8f))
        }
        val dotColor = when (entry.type) {
            "ok" -> "#00E85A"
            "warn" -> "#FF4D94"
            else -> "#38BDF8"
        }
        row.addView(View(this@MainActivity).apply {
            layoutParams = LinearLayout.LayoutParams(dp(8f), dp(8f)).apply { marginEnd = dp(10f) }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor(dotColor))
            }
        })
        row.addView(TextView(this@MainActivity).apply {
            text = entry.message
            setTextColor(Color.parseColor("#E8ECFF"))
            textSize = 12.5f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(8f)
            }
        })
        row.addView(TextView(this@MainActivity).apply {
            text = entry.time
            setTextColor(Color.parseColor("#777D9C"))
            textSize = 11f
        })
        addView(row)
        if (showDivider) {
            addView(View(this@MainActivity).apply {
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1f))
                setBackgroundColor(Color.parseColor("#1D213E"))
            })
        }
    }

    private fun createReadOnlyBadge(label: String): TextView = TextView(this).apply {
        text = label
        setTextColor(Color.WHITE)
        textSize = 14f
        background = createCardDrawable("#17182D")
        setPadding(dp(14f), dp(12f), dp(14f), dp(12f))
    }

    private fun createDropdownSpinner(items: List<String>, currentVal: String, onSelect: (String) -> Unit): Spinner {
        val adapter = object : ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, items) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View =
                (super.getView(position, convertView, parent) as TextView).apply {
                    setTextColor(Color.WHITE)
                    textSize = 14f
                    setPadding(dp(14f), dp(12f), dp(14f), dp(12f))
                }
            override fun getDropDownView(position: Int, convertView: View?, parent: ViewGroup): View =
                (super.getDropDownView(position, convertView, parent) as TextView).apply {
                    setBackgroundColor(Color.parseColor("#1B1E38"))
                    setTextColor(Color.WHITE)
                    textSize = 14f
                    setPadding(dp(16f), dp(14f), dp(16f), dp(14f))
                }
        }
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        return Spinner(this).apply {
            this.adapter = adapter
            background = createCardDrawable("#17182D")
            val idx = items.indexOf(currentVal)
            if (idx >= 0) setSelection(idx)
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, pos: Int, id: Long) {
                    onSelect(items[pos])
                }
                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }
        }
    }

    private fun updateWarningBanner(limit: Int) {
        if (limit > 150) {
            warningBox.background = createCardDrawable("#451A1A")
            warningBox.setTextColor(Color.parseColor("#FCA5A5"))
            warningBox.text = "⚠️ Batas Tinggi ($limit/hari):\nPastikan akun MAX sudah login di tab MAX dan beri jeda wajar agar screenshot & verifikasi berjalan stabil."
        } else {
            warningBox.background = createCardDrawable("#141F36")
            warningBox.setTextColor(Color.parseColor("#CBD5E1"))
            warningBox.text = "ℹ️ Cara kerja Opsi 2 (MAX):\n• Bot memilih filter MAX → klik tugas → buka link max.ru → klik Join → tunggu 'You joined' → potret layar otomatis → unggah bukti → lanjut tugas berikutnya.\n• Mode HOME: jika draw(canvas) kosong pada HP tertentu, tab MAX akan berkedip ±0,3 detik khusus saat PixelCopy mengambil bukti."
        }
    }

    private fun createSectionLabel(text: String) = TextView(this).apply {
        this.text = text
        setTextColor(Color.parseColor("#E8ECFF"))
        textSize = 13f
        setTypeface(null, Typeface.BOLD)
        setPadding(dp(2f), dp(12f), dp(2f), dp(6f))
    }

    private fun createCardDrawable(hexColor: String) = GradientDrawable().apply {
        setColor(Color.parseColor(hexColor))
        cornerRadius = dpf(14f)
    }

    private fun makeRipple(bg: Drawable, radiusDp: Float): Drawable {
        val mask = GradientDrawable().apply {
            cornerRadius = dpf(radiusDp)
            setColor(Color.WHITE)
        }
        return RippleDrawable(ColorStateList.valueOf(0x30FFFFFF), bg, mask)
    }

    private fun hideSoftKeyboard() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        currentFocus?.windowToken?.let { imm?.hideSoftInputFromWindow(it, 0) }
    }

    private fun syncBackgroundWebViews() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val prio = if (isRunning) WebView.RENDERER_PRIORITY_IMPORTANT else WebView.RENDERER_PRIORITY_BOUND
            webPrSocial.setRendererPriorityPolicy(prio, false)
            webMax.setRendererPriorityPolicy(prio, false)
        }

        when (activeTabIndex) {
            0 -> {
                homePanel.visibility = View.VISIBLE
                if (isRunning) {
                    webPrSocial.visibility = if (activeBotWebTab == 1) View.VISIBLE else View.INVISIBLE
                    webMax.visibility = if (activeBotWebTab == 2) View.VISIBLE else View.INVISIBLE
                } else {
                    webPrSocial.visibility = View.GONE
                    webMax.visibility = View.GONE
                }
                homePanel.bringToFront()
            }
            1 -> {
                homePanel.visibility = View.GONE
                webPrSocial.visibility = View.VISIBLE
                webMax.visibility = if (isRunning) View.INVISIBLE else View.GONE
                webPrSocial.bringToFront()
            }
            2 -> {
                homePanel.visibility = View.GONE
                webMax.visibility = View.VISIBLE
                webPrSocial.visibility = if (isRunning) View.INVISIBLE else View.GONE
                webMax.bringToFront()
            }
        }
    }

    private fun switchTab(index: Int) {
        activeTabIndex = index

        if (index == 0) {
            webPrSocial.clearFocus()
            webMax.clearFocus()
            hideSoftKeyboard()
        }

        homeBottomAction.visibility = if (index == 0) View.VISIBLE else View.GONE
        compactBottomBar.visibility = if (index == 0) View.GONE else View.VISIBLE

        tabHomeBtn.background = if (index == 0) {
            TopNavActiveDrawable(
                colors = intArrayOf(
                    Color.parseColor("#00CFFF"),
                    Color.parseColor("#2A62FF"),
                    Color.parseColor("#8B2CFF")
                ),
                glowColor = Color.parseColor("#662563EB"),
                radiusPx = dpf(20f)
            )
        } else null

        tabPrBtn.background = if (index == 1) {
            TopNavActiveDrawable(
                colors = intArrayOf(
                    Color.parseColor("#8B2CFF"),
                    Color.parseColor("#6366F1"),
                    Color.parseColor("#2563EB")
                ),
                glowColor = Color.parseColor("#668B2CFF"),
                radiusPx = dpf(20f)
            )
        } else null

        tabMaxBtn.background = if (index == 2) {
            TopNavActiveDrawable(
                colors = intArrayOf(
                    Color.parseColor("#00CFFF"),
                    Color.parseColor("#0077FF"),
                    Color.parseColor("#1D4ED8")
                ),
                glowColor = Color.parseColor("#660077FF"),
                radiusPx = dpf(20f)
            )
        } else null

        tabHomeLabel.setTextColor(Color.parseColor(if (index == 0) "#FFFFFF" else "#D4D8EE"))
        tabPrLabel.setTextColor(Color.parseColor(if (index == 1) "#FFFFFF" else "#D4D8EE"))
        tabMaxLabel.setTextColor(Color.parseColor(if (index == 2) "#FFFFFF" else "#D4D8EE"))
        tabHomeIcon.setTint(Color.parseColor(if (index == 0) "#FFFFFF" else "#D4D8EE"))
        tabPrIcon.setTint(Color.WHITE)

        tabDivLeft.visibility = if (index == 0 || index == 1) View.INVISIBLE else View.VISIBLE
        tabDivRight.visibility = if (index == 1 || index == 2) View.INVISIBLE else View.VISIBLE

        if (index == 2 && !maxLoaded) {
            maxLoaded = true
            webMax.loadUrl(MAX_HOME_URL)
        }

        syncBackgroundWebViews()
    }

    private fun setBotViewMode(mode: Int, jumpIfRunning: Boolean, announce: Boolean) {
        val changed = (preferredViewMode != mode) || (isRunning && botViewMode != mode)
        preferredViewMode = mode
        botViewMode = mode
        savePrefs()

        if (isRunning) {
            if (mode == VIEW_MODE_HOME) {
                switchTab(0)
                if (announce && changed) {
                    recordActivity("Beralih ke mode HOME (layar diam)", "info")
                    Toast.makeText(this, "Mode HOME: bot tetap jalan di background", Toast.LENGTH_SHORT).show()
                }
            } else if (jumpIfRunning) {
                switchTab(activeBotWebTab)
                if (announce && changed) {
                    recordActivity("Beralih ke mode VIEW (lihat PR ↔ MAX)", "info")
                    Toast.makeText(this, "Mode VIEW: menampilkan proses PR ↔ MAX", Toast.LENGTH_SHORT).show()
                }
            }
        }
        updateBotStateVisuals()
    }

    private fun initiateBotStart(mode: Int) {
        if (isRunning) return
        if (todayCompletedCount >= maxDailyLimit) {
            lastRawStatus = "Limit harian ($maxDailyLimit) tercapai!"
            lastStatusIsAlert = true
            statusText.text = "Status: $lastRawStatus"
            recordActivity(lastRawStatus, "warn")
            updateBotStateVisuals()
            return
        }

        clearStoredProof()
        preferredViewMode = mode
        botViewMode = mode
        isRunning = true
        activeBotWebTab = 1
        lastStatusIsAlert = false
        clearMaxSession()
        awaitingTasksPageStart = true
        tasksNavAttemptCount = 0
        tasksLoadTriggered = false
        tasksStartToken++
        val token = tasksStartToken
        savePrefs()

        val modeLabel = if (mode == VIEW_MODE_HOME) "HOME" else "VIEW"
        lastRawStatus = "Mode $modeLabel • Membuka halaman Tugas PR.SOCIAL..."
        statusText.text = "Status: $lastRawStatus"
        recordActivity("Bot MAX dimulai (Mode $modeLabel) • cek halaman Tugas", "info")

        if (mode == VIEW_MODE_VIEW) {
            switchTab(1)
        } else {
            switchTab(0)
        }
        updateBotStateVisuals()
        ensurePrTasksBeforeStart(token)
    }

    private fun cancelPendingTasksCheck() {
        pendingTasksRunnable?.let { handler.removeCallbacks(it) }
        pendingTasksRunnable = null
    }

    private fun cancelMaxWatchdog() {
        maxWatchdogRunnable?.let { handler.removeCallbacks(it) }
        maxWatchdogRunnable = null
    }

    private fun clearMaxSession() {
        cancelMaxWatchdog()
        maxSessionActive = false
        pendingPlatform = ""
        pendingMaxUrl = ""
    }

    private fun scheduleTasksCheck(token: Int, delayMs: Long) {
        cancelPendingTasksCheck()
        val r = Runnable {
            pendingTasksRunnable = null
            ensurePrTasksBeforeStart(token)
        }
        pendingTasksRunnable = r
        handler.postDelayed(r, delayMs)
    }

    private fun ensurePrTasksBeforeStart(token: Int) {
        if (!isRunning || !awaitingTasksPageStart || token != tasksStartToken) return

        val probeJs = """
            (function() {
              try {
                var href = String(location.href || '');
                if (!/^https?:\/\//i.test(href)) return 'NEED_LOAD:blank';
                var path = String(location.pathname || '/').toLowerCase();
                var search = String(location.search || '').toLowerCase();
                var hash = String(location.hash || '').toLowerCase();
                var full = path + search + hash;

                if (/\/(login|signin|sign-in|auth|register|signup)(\/|$|\?)/.test(path)) {
                  return 'NEED_LOGIN';
                }

                var items = Array.prototype.slice.call(document.querySelectorAll('a, button, [role="tab"], [role="button"]'));
                function cleanText(el) {
                  return (el.innerText || el.textContent || '').replace(/\s+/g, ' ').trim().toLowerCase();
                }
                function isVisibleBottomNav(el) {
                  var r = el.getBoundingClientRect();
                  return r.width > 0 && r.height > 0 && r.top >= window.innerHeight * 0.55;
                }
                function isNavTugas(el) {
                  if (!isVisibleBottomNav(el)) return false;
                  var t = cleanText(el);
                  if (!t || t.indexOf('saya') !== -1 || t.indexOf('my') !== -1) return false;
                  return t === 'tugas' || /^tugas\s*\d+$/.test(t) || /^\d+\s*tugas$/.test(t);
                }
                function isNavTugasSaya(el) {
                  if (!isVisibleBottomNav(el)) return false;
                  var t = cleanText(el);
                  return t.indexOf('tugas saya') !== -1;
                }
                function isNavActive(el) {
                  if (!el) return false;
                  if (el.getAttribute('aria-current') === 'page') return true;
                  if (el.getAttribute('aria-selected') === 'true') return true;
                  var cls = String(el.className || '').toLowerCase();
                  if (/\b(active|selected|current)\b/.test(cls)) return true;
                  var nodes = [el].concat(Array.prototype.slice.call(el.querySelectorAll('svg, path, span, div')));
                  for (var i = 0; i < nodes.length; i++) {
                    var nd = nodes[i];
                    var nr = nd.getBoundingClientRect ? nd.getBoundingClientRect() : null;
                    var nt = (nd.innerText || nd.textContent || '').trim();
                    if (nr && nr.width > 0 && nr.width < 26 && nr.height < 26 && /^\d+$/.test(nt)) continue;
                    var cs = window.getComputedStyle(nd);
                    var bg = cs.backgroundColor || '';
                    var img = cs.backgroundImage || '';
                    var fg = cs.color || '';
                    if (/rgb\(\s*(2[2-5]\d|2[01]\d)\s*,\s*([5-9]\d|1[0-4]\d)\s*,\s*([0-5]?\d)\s*\)/.test(bg)) return true;
                    if (img && img.indexOf('gradient') !== -1 && /(249|255|234|244|f97|ff6|ff5|ea5)/i.test(img)) return true;
                    if (/rgb\(\s*(2[2-5]\d)\s*,\s*([5-9]\d|1[0-5]\d)\s*,\s*([0-5]?\d)\s*\)/.test(fg)) return true;
                  }
                  return false;
                }

                var tugasEl = null;
                var tugasSayaEl = null;
                for (var j = 0; j < items.length; j++) {
                  if (!tugasEl && isNavTugas(items[j])) tugasEl = items[j];
                  if (!tugasSayaEl && isNavTugasSaya(items[j])) tugasSayaEl = items[j];
                }

                var isMyTasksRoute = /(my[-_]?tasks|tugas[-_]?saya|\/my\b|tab=my|tab=active|tab=completed|completed|history|riwayat|submissions)/.test(full);
                var isTasksRoute = /^\/tasks\/?$/.test(path) && !isMyTasksRoute;
                var tugasActive = tugasEl ? isNavActive(tugasEl) : false;
                var tugasSayaActive = tugasSayaEl ? isNavActive(tugasSayaEl) : false;

                if ((isTasksRoute && !tugasSayaActive) || (tugasActive && !tugasSayaActive && !isMyTasksRoute)) {
                  return 'READY';
                }

                if (tugasEl && !tugasActive) {
                  tugasEl.click();
                  return 'CLICKED_TUGAS';
                }

                return 'NEED_LOAD:' + href;
              } catch (e) {
                return 'ERR:' + String(e && e.message ? e.message : e);
              }
            })()
        """.trimIndent()

        webPrSocial.evaluateJavascript(probeJs) { raw ->
            if (!isRunning || !awaitingTasksPageStart || token != tasksStartToken) return@evaluateJavascript
            val result = raw?.trim()?.removeSurrounding("\"") ?: ""

            when {
                result == "READY" -> startPrBotEngine(token)
                result == "NEED_LOGIN" -> {
                    stopBotManually("Silakan login PR.SOCIAL terlebih dahulu!")
                    switchTab(1)
                }
                result == "CLICKED_TUGAS" -> {
                    tasksNavAttemptCount++
                    updateLiveStatus("Menunggu tab Tugas PR.SOCIAL terbuka...")
                    if (tasksNavAttemptCount <= 2) {
                        scheduleTasksCheck(token, 700L)
                    } else if (!tasksLoadTriggered) {
                        tasksLoadTriggered = true
                        webPrSocial.loadUrl(PR_TASKS_URL)
                        scheduleTasksCheck(token, 3200L)
                    } else if (tasksNavAttemptCount < 8) {
                        scheduleTasksCheck(token, 1000L)
                    } else {
                        stopBotManually("Gagal pindah ke halaman Tugas PR.SOCIAL.")
                    }
                }
                result.startsWith("NEED_LOAD:") || result.startsWith("ERR:") || result.isEmpty() -> {
                    tasksNavAttemptCount++
                    if (!tasksLoadTriggered) {
                        tasksLoadTriggered = true
                        updateLiveStatus("Membuka https://pr.social/tasks...")
                        webPrSocial.loadUrl(PR_TASKS_URL)
                        scheduleTasksCheck(token, 3500L)
                    } else if (tasksNavAttemptCount < 8) {
                        updateLiveStatus("Menunggu halaman Tugas siap... ($tasksNavAttemptCount)")
                        scheduleTasksCheck(token, 1200L)
                    } else {
                        stopBotManually("Gagal membuka halaman Tugas PR.SOCIAL. Cek koneksi.")
                    }
                }
            }
        }
    }

    private fun startPrBotEngine(token: Int) {
        if (!isRunning || token != tasksStartToken) return
        cancelPendingTasksCheck()
        awaitingTasksPageStart = false

        webPrSocial.evaluateJavascript("typeof window.setBotState === 'function'") { raw ->
            if (!isRunning || token != tasksStartToken) return@evaluateJavascript
            if (raw?.trim() != "true") {
                injectAssetScript(webPrSocial, "prsocial_bot.js")
            }
            pushConfigToWebView()
            val modeTag = if (botViewMode == VIEW_MODE_HOME) "HOME" else "VIEW"
            updateLiveStatus("Bot MAX aktif (Mode $modeTag) • memilih filter MAX...")
            recordActivity("Halaman Tugas siap • Bot MAX berjalan ($modeTag)", "info")
            webPrSocial.evaluateJavascript("if (window.setBotState) window.setBotState(true);", null)
            updateBotStateVisuals()
        }
    }

    private fun injectAssetScript(view: WebView, filename: String) {
        try {
            val js = assets.open(filename).bufferedReader().use { it.readText() }
            view.evaluateJavascript(js, null)
        } catch (e: Exception) {
            updateLiveStatus("Gagal memuat $filename: ${e.message}")
        }
    }

    private fun updateLiveStatus(msg: String) {
        lastRawStatus = msg
        if (::statusText.isInitialized) statusText.text = "Status: $msg"
        if (::homeStopSubText.isInitialized && isRunning) {
            val modeLabel = if (botViewMode == VIEW_MODE_HOME) "Mode HOME" else "Mode VIEW"
            homeStopSubText.text = "$modeLabel • $msg"
        }
    }

    private fun pushConfigToWebView() {
        webPrSocial.evaluateJavascript(
            "if (window.setBotConfig) window.setBotConfig({ platform: 'MAX', taskType: 'Gabung Saluran', sortBy: '$selectedSortBy' });",
            null
        )
    }

    private fun stopBotManually(reason: String) {
        cancelPendingTasksCheck()
        tasksStartToken++
        awaitingTasksPageStart = false
        isRunning = false
        isCapturingProof = false
        clearMaxSession()
        activeBotWebTab = 1
        clearStoredProof()
        lastRawStatus = reason
        lastStatusIsAlert = Regex("limit|target|gagal|error|login", RegexOption.IGNORE_CASE).containsMatchIn(reason)
        if (::statusText.isInitialized) statusText.text = "Status: $reason"
        recordActivity(reason, if (lastStatusIsAlert) "warn" else "info")
        webPrSocial.evaluateJavascript("if (window.setBotState) window.setBotState(false);", null)
        syncBackgroundWebViews()
        updateBotStateVisuals()
    }

    // ==================== SCREENSHOT PROOF ENGINE (OPSI 2) ====================

    private fun clearStoredProof() {
        pendingProofBase64 = null
        val oldFile = pendingProofFile
        pendingProofFile = null
        try {
            if (oldFile != null && oldFile.exists()) oldFile.delete()
        } catch (_: Exception) {
        }
    }

    private fun isBitmapMostlyUniform(bmp: Bitmap): Boolean {
        val w = bmp.width
        val h = bmp.height
        if (w < 16 || h < 16) return true
        val samples = mutableSetOf<Int>()
        for (ix in 1..6) {
            for (iy in 1..8) {
                val px = bmp.getPixel((w * ix) / 7, (h * iy) / 9)
                val q = ((Color.red(px) / 16) shl 8) or ((Color.green(px) / 16) shl 4) or (Color.blue(px) / 16)
                samples.add(q)
                if (samples.size >= 5) return false
            }
        }
        return true
    }

    private fun captureByCanvasDraw(view: WebView): Bitmap? {
        return try {
            val w = view.width
            val h = view.height
            if (w <= 0 || h <= 0) return null
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            canvas.drawColor(Color.parseColor("#0B0D1E"))
            view.draw(canvas)
            bmp
        } catch (_: Throwable) {
            null
        }
    }

    private fun saveProofBitmapAndFinish(rawBitmap: Bitmap?) {
        isCapturingProof = false
        if (!isRunning) {
            rawBitmap?.recycle()
            return
        }
        if (rawBitmap == null || isBitmapMostlyUniform(rawBitmap)) {
            rawBitmap?.recycle()
            updateLiveStatus("Gagal mengambil screenshot MAX (frame kosong).")
            recordActivity("Screenshot MAX gagal (layar kosong) • dilewati", "warn")
            returnToPrAfterMax(success = false, hasProof = false)
            return
        }

        try {
            clearStoredProof()
            // Pertahankan rasio layar penuh tanpa crop (hanya turunkan resolusi jika > 1080px lebar)
            val finalBmp = if (rawBitmap.width > 1080) {
                val ratio = 1080f / rawBitmap.width.toFloat()
                val targetH = (rawBitmap.height * ratio).roundToInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(rawBitmap, 1080, targetH, true)
            } else {
                rawBitmap
            }

            val ts = System.currentTimeMillis()
            val fileName = "max_proof_$ts.jpg"
            val outFile = File(cacheDir, fileName)
            val baos = ByteArrayOutputStream()
            finalBmp.compress(Bitmap.CompressFormat.JPEG, 88, baos)
            val bytes = baos.toByteArray()

            FileOutputStream(outFile).use { fos ->
                fos.write(bytes)
                fos.flush()
            }

            pendingProofFile = outFile
            pendingProofName = fileName
            pendingProofBase64 = Base64.encodeToString(bytes, Base64.NO_WRAP)

            if (finalBmp !== rawBitmap) finalBmp.recycle()
            rawBitmap.recycle()

            val kb = (bytes.size / 1024).coerceAtLeast(1)
            updateLiveStatus("Screenshot MAX siap ($kb KB) • kembali ke PR...")
            recordActivity("Screenshot bukti MAX diambil ($kb KB)", "info")
            returnToPrAfterMax(success = true, hasProof = true)
        } catch (e: Exception) {
            try { rawBitmap.recycle() } catch (_: Throwable) {}
            updateLiveStatus("Error simpan screenshot: ${e.message}")
            recordActivity("Gagal simpan bukti screenshot: ${e.message}", "warn")
            returnToPrAfterMax(success = false, hasProof = false)
        }
    }

    private fun captureViaPixelCopy(view: WebView, restoreHomeAfter: Boolean, retriesLeft: Int = 2) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || view.width <= 0 || view.height <= 0 || window.decorView.width <= 1 || window.decorView.height <= 1) {
            val fallback = captureByCanvasDraw(view)
            if (restoreHomeAfter) syncBackgroundWebViews()
            saveProofBitmapAndFinish(fallback)
            return
        }
        try {
            val loc = IntArray(2)
            view.getLocationInWindow(loc)
            val decor = window.decorView
            val left = loc[0].coerceIn(0, decor.width - 1)
            val top = loc[1].coerceIn(0, decor.height - 1)
            val right = (loc[0] + view.width).coerceIn(left + 1, decor.width)
            val bottom = (loc[1] + view.height).coerceIn(top + 1, decor.height)
            val rect = Rect(left, top, right, bottom)
            val bmp = Bitmap.createBitmap(rect.width(), rect.height(), Bitmap.Config.ARGB_8888)

            PixelCopy.request(window, rect, bmp, { copyResult ->
                if (copyResult == PixelCopy.SUCCESS && !isBitmapMostlyUniform(bmp)) {
                    if (restoreHomeAfter) {
                        syncBackgroundWebViews()
                    }
                    saveProofBitmapAndFinish(bmp)
                } else {
                    bmp.recycle()
                    if (retriesLeft > 0 && isRunning) {
                        handler.postDelayed({
                            if (!isRunning) {
                                isCapturingProof = false
                                if (restoreHomeAfter) syncBackgroundWebViews()
                                return@postDelayed
                            }
                            captureViaPixelCopy(view, restoreHomeAfter, retriesLeft - 1)
                        }, 260L)
                    } else {
                        if (restoreHomeAfter) {
                            syncBackgroundWebViews()
                        }
                        saveProofBitmapAndFinish(captureByCanvasDraw(view))
                    }
                }
            }, handler)
        } catch (_: Throwable) {
            if (restoreHomeAfter) syncBackgroundWebViews()
            saveProofBitmapAndFinish(captureByCanvasDraw(view))
        }
    }

    private fun captureMaxProofAndReturn() {
        if (!isRunning || isCapturingProof) return
        cancelMaxWatchdog()
        isCapturingProof = true
        updateLiveStatus("Mengambil tangkapan layar bukti MAX...")

        if (activeTabIndex == 2 && webMax.visibility == View.VISIBLE) {
            // VIEW mode: langsung PixelCopy 1:1 frame GPU tajam tanpa flicker
            webMax.invalidate()
            handler.postDelayed({
                if (!isRunning) {
                    isCapturingProof = false
                    return@postDelayed
                }
                captureViaPixelCopy(webMax, restoreHomeAfter = false, retriesLeft = 2)
            }, 120L)
        } else {
            // HOME mode: tampilkan webMax sesaat agar PixelCopy menangkap 1:1 penuh (hindari bug zoom draw(canvas))
            webMax.visibility = View.VISIBLE
            webMax.bringToFront()
            webMax.invalidate()
            handler.postDelayed({
                if (!isRunning) {
                    isCapturingProof = false
                    syncBackgroundWebViews()
                    return@postDelayed
                }
                captureViaPixelCopy(webMax, restoreHomeAfter = true, retriesLeft = 2)
            }, 380L)
        }
    }

    private fun returnToPrAfterMax(success: Boolean, hasProof: Boolean) {
        clearMaxSession()
        activeBotWebTab = 1
        if (isRunning && botViewMode == VIEW_MODE_VIEW) {
            switchTab(1)
        } else {
            syncBackgroundWebViews()
        }
        webPrSocial.evaluateJavascript(
            "if (window.onSocialFinished) window.onSocialFinished($success, $hasProof);",
            null
        )
    }

    private fun applyModePillStyle(
        container: LinearLayout,
        icon: VectorIconView,
        label: TextView,
        active: Boolean,
        isViewPill: Boolean
    ) {
        if (active) {
            val colors = if (isViewPill) {
                intArrayOf(Color.parseColor("#0EA5E9"), Color.parseColor("#2563EB"), Color.parseColor("#8B2CFF"))
            } else {
                intArrayOf(Color.parseColor("#7C3AED"), Color.parseColor("#2563EB"))
            }
            container.background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                colors
            ).apply { cornerRadius = dpf(10f) }
            icon.setTint(Color.WHITE)
            label.setTextColor(Color.WHITE)
        } else {
            container.background = GradientDrawable().apply {
                cornerRadius = dpf(10f)
                setColor(Color.parseColor("#1A1E38"))
                setStroke(dp(1f), Color.parseColor("#2A3056"))
            }
            icon.setTint(Color.parseColor("#9AA1C4"))
            label.setTextColor(Color.parseColor("#9AA1C4"))
        }
    }

    private fun updateBotStateVisuals() {
        if (!::botStatusValueText.isInitialized) return
        platformValueText.text = selectedPlatform

        val activeMode = if (isRunning) botViewMode else preferredViewMode
        val isHomeMode = activeMode == VIEW_MODE_HOME

        if (::homeModeHomePill.isInitialized) {
            applyModePillStyle(homeModeHomePill, homeModeHomeIcon, homeModeHomeLabel, isHomeMode, isViewPill = false)
            applyModePillStyle(homeModeViewPill, homeModeViewIcon, homeModeViewLabel, !isHomeMode, isViewPill = true)
        }
        if (::compactModeHomeBtn.isInitialized) {
            applyModePillStyle(compactModeHomeBtn, compactModeHomeIcon, compactModeHomeLabel, isHomeMode, isViewPill = false)
            applyModePillStyle(compactModeViewBtn, compactModeViewIcon, compactModeViewLabel, !isHomeMode, isViewPill = true)
            compactModeHintText.text = if (isHomeMode) "Diam di Home" else "Live PR ↔ MAX"
            compactModeHintText.setTextColor(
                Color.parseColor(if (isHomeMode) "#A5B4FC" else "#67E8F9")
            )
        }

        if (isRunning) {
            homeDualStartRow.visibility = View.GONE
            homeRunningPanel.visibility = View.VISIBLE

            val modeLabel = if (isHomeMode) "HOME" else "VIEW"
            readyPillBg.setColor(Color.parseColor("#11263F"))
            readyPillBg.setStroke(dp(1f), Color.parseColor(if (isHomeMode) "#778B2CFF" else "#7700CFFF"))
            (readyDot.background as? GradientDrawable)?.setColor(
                Color.parseColor(if (isHomeMode) "#A855F7" else "#38BDF8")
            )
            readyText.text = "Running"
            readyText.setTextColor(Color.parseColor(if (isHomeMode) "#D8B4FE" else "#7DD3FC"))

            botStatusValueText.text = "Running"
            botStatusValueText.setTextColor(Color.parseColor(if (isHomeMode) "#C4B5FD" else "#7DD3FC"))
            botStatusSubText.text = "Mode $modeLabel • Tap stop"
            botPlayIconView.setKind("stop", Color.parseColor("#FF5C9E"))
            (botPlayIconView.layoutParams as? FrameLayout.LayoutParams)?.marginStart = 0

            homeStopSubText.text = "Mode $modeLabel • $lastRawStatus"

            toggleBtn.text = "STOP BOT"
            toggleBtn.background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(Color.parseColor("#DC2626"), Color.parseColor("#C026D3"))
            ).apply { cornerRadius = dpf(12f) }
        } else {
            homeDualStartRow.visibility = View.VISIBLE
            homeRunningPanel.visibility = View.GONE

            val limitReached = todayCompletedCount >= maxDailyLimit
            if (limitReached) {
                readyPillBg.setColor(Color.parseColor("#332911"))
                readyPillBg.setStroke(dp(1f), Color.parseColor("#77FBBF24"))
                (readyDot.background as? GradientDrawable)?.setColor(Color.parseColor("#FBBF24"))
                readyText.text = "Limit"
                readyText.setTextColor(Color.parseColor("#FCD34D"))
            } else if (lastStatusIsAlert) {
                readyPillBg.setColor(Color.parseColor("#331424"))
                readyPillBg.setStroke(dp(1f), Color.parseColor("#77FB7185"))
                (readyDot.background as? GradientDrawable)?.setColor(Color.parseColor("#FB7185"))
                readyText.text = "Stopped"
                readyText.setTextColor(Color.parseColor("#FDA4AF"))
            } else {
                readyPillBg.setColor(Color.parseColor("#133322"))
                readyPillBg.setStroke(dp(1f), Color.parseColor("#6600E85A"))
                (readyDot.background as? GradientDrawable)?.setColor(Color.parseColor("#00E85A"))
                readyText.text = "Ready"
                readyText.setTextColor(Color.parseColor("#47FF8F"))
            }

            botStatusValueText.text = "Stopped"
            botStatusValueText.setTextColor(Color.WHITE)
            botStatusSubText.text = if (limitReached) "Limit harian tercapai" else "Pilih HOME / VIEW di bawah"
            botPlayIconView.setKind("play", Color.parseColor("#7DD3FC"))
            (botPlayIconView.layoutParams as? FrameLayout.LayoutParams)?.marginStart = dp(2f)

            toggleBtn.text = "MULAI BOT"
            toggleBtn.background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(Color.parseColor("#0EA5E9"), Color.parseColor("#2563EB"))
            ).apply { cornerRadius = dpf(12f) }
        }
        botPlayIconView.requestLayout()
    }

    private fun loadDailyStats() {
        val prefs = getSharedPreferences("prsocial_prefs", Context.MODE_PRIVATE)
        val todayKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        selectedPlatform = "MAX"
        selectedTaskType = "Gabung Saluran"
        selectedSortBy = prefs.getString("sort_by", "Bayaran tertinggi") ?: "Bayaran tertinggi"
        maxDailyLimit = prefs.getInt("max_daily_limit", 150)
        preferredViewMode = prefs.getInt("preferred_view_mode", VIEW_MODE_HOME)
        botViewMode = preferredViewMode
        todayCompletedCount = if (prefs.getString("last_date", todayKey) == todayKey) prefs.getInt("today_count", 0) else 0
        savePrefs()
    }

    private fun savePrefs() {
        val todayKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        getSharedPreferences("prsocial_prefs", Context.MODE_PRIVATE).edit()
            .putString("last_date", todayKey)
            .putString("platform", selectedPlatform)
            .putString("task_type", selectedTaskType)
            .putString("sort_by", selectedSortBy)
            .putInt("max_daily_limit", maxDailyLimit)
            .putInt("today_count", todayCompletedCount)
            .putInt("preferred_view_mode", preferredViewMode)
            .apply()
    }

    private fun loadActivityLogs() {
        activityLogs.clear()
        val raw = getSharedPreferences("prsocial_prefs", Context.MODE_PRIVATE)
            .getString("activity_logs_json", null) ?: return
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                activityLogs.add(
                    ActivityEntry(
                        time = obj.optString("time", ""),
                        message = obj.optString("message", ""),
                        type = obj.optString("type", "info")
                    )
                )
            }
        } catch (_: Exception) {
        }
    }

    private fun saveActivityLogs() {
        val arr = JSONArray()
        for (e in activityLogs) {
            arr.put(
                JSONObject()
                    .put("time", e.time)
                    .put("message", e.message)
                    .put("type", e.type)
            )
        }
        getSharedPreferences("prsocial_prefs", Context.MODE_PRIVATE)
            .edit()
            .putString("activity_logs_json", arr.toString())
            .apply()
    }

    private fun recordActivity(message: String, type: String) {
        val clean = message.trim()
        if (clean.isEmpty()) return
        val now = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
        val top = activityLogs.firstOrNull()
        if (top != null && top.message == clean && top.time == now) return
        activityLogs.add(0, ActivityEntry(now, clean, type))
        while (activityLogs.size > 50) activityLogs.removeAt(activityLogs.lastIndex)
        saveActivityLogs()
        renderRecentActivities()
    }

    private fun updateCounterUI() {
        counterText.text = "Hari ini: $todayCompletedCount / $maxDailyLimit tugas"
        if (::dailyStatsText.isInitialized) {
            dailyStatsText.text = "Progres Hari Ini: $todayCompletedCount dari $maxDailyLimit tugas"
        }
        if (::progressPillText.isInitialized) {
            progressPillText.text = "$todayCompletedCount / $maxDailyLimit"
        }
        if (::maxLimitLabelText.isInitialized) {
            maxLimitLabelText.text = "Batas Maksimal: $maxDailyLimit tugas per hari"
        }
        if (::progressView.isInitialized) {
            val ratio = if (maxDailyLimit > 0) todayCompletedCount.toFloat() / maxDailyLimit.toFloat() else 0f
            progressView.setProgress(ratio)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createConfiguredWebView(type: String): WebView = WebView(this).apply {
        setLayerType(View.LAYER_TYPE_HARDWARE, null)
        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
        settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            cacheMode = WebSettings.LOAD_DEFAULT
            useWideViewPort = true
            loadWithOverviewMode = true
            javaScriptCanOpenWindowsAutomatically = true
            setSupportMultipleWindows(true)
            userAgentString = "Mozilla/5.0 (Linux; Android 14; Pixel 8 Pro) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.6778.135 Mobile Safari/537.36"
        }
        addJavascriptInterface(BotJsBridge(), "AndroidBridge")
        webChromeClient = object : WebChromeClient() {
            override fun onCreateWindow(view: WebView, isDialog: Boolean, isUserGesture: Boolean, resultMsg: Message?): Boolean {
                val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                val tempWeb = WebView(this@MainActivity).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.userAgentString = view.settings.userAgentString
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(v: WebView, req: WebResourceRequest): Boolean {
                            val u = req.url.toString()
                            if (type == "pr" && isRunning && (u.contains("max.ru") || u.contains("oneme.ru"))) {
                                routeToMaxUrl(u)
                                return true
                            }
                            if (u.startsWith("http")) view.loadUrl(u)
                            return true
                        }
                    }
                }
                transport.webView = tempWeb
                resultMsg.sendToTarget()
                return true
            }

            override fun onShowFileChooser(
                webView: WebView?,
                callback: ValueCallback<Array<Uri>>?,
                fileChooserParams: FileChooserParams?
            ): Boolean {
                if (type != "pr" || callback == null) return false

                // Selalu tutup callback lama agar WebView file chooser tidak macet
                filePathCallback?.onReceiveValue(null)
                filePathCallback = null

                val proof = pendingProofFile
                if (isRunning && proof != null && proof.exists() && proof.length() > 2048L) {
                    updateLiveStatus("Mengunggah bukti screenshot otomatis...")
                    recordActivity("Mengunggah bukti MAX ke PR.SOCIAL", "info")
                    callback.onReceiveValue(arrayOf(Uri.fromFile(proof)))
                    return true
                }

                // Fallback manual file picker saat bot berhenti / tanpa proof file
                return try {
                    filePathCallback = callback
                    val pick = Intent(Intent.ACTION_GET_CONTENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        this.type = "image/*"
                    }
                    startActivityForResult(Intent.createChooser(pick, "Pilih tangkapan layar"), FILE_CHOOSER_REQ)
                    true
                } catch (_: Exception) {
                    filePathCallback = null
                    callback.onReceiveValue(null)
                    false
                }
            }
        }
        webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val url = request.url.toString()
                if (url.startsWith("intent:")) {
                    try {
                        val parsed = Intent.parseUri(url, Intent.URI_INTENT_SCHEME)
                        val fb = parsed.getStringExtra("browser_fallback_url")
                        if (!fb.isNullOrBlank() && (fb.startsWith("http://") || fb.startsWith("https://"))) {
                            view.loadUrl(fb)
                        }
                    } catch (_: Exception) {
                    }
                    return true
                }
                if (!url.startsWith("http://") && !url.startsWith("https://")) return true
                if (url.startsWith("max:") || url.startsWith("market:")) return true
                if (type == "pr" && isRunning && (url.contains("max.ru") || url.contains("oneme.ru"))) {
                    routeToMaxUrl(url)
                    return true
                }
                return false
            }

            override fun onPageFinished(view: WebView, url: String) {
                super.onPageFinished(view, url)
                if (!url.startsWith("http")) return
                CookieManager.getInstance().flush()
                when (type) {
                    "pr" -> {
                        injectAssetScript(view, "prsocial_bot.js")
                        pushConfigToWebView()
                        if (isRunning && awaitingTasksPageStart) {
                            val token = tasksStartToken
                            scheduleTasksCheck(token, 950L)
                        } else if (isRunning) {
                            view.evaluateJavascript("if (window.setBotState) window.setBotState(true);", null)
                        }
                    }
                    "max" -> {
                        injectAssetScript(view, "max_bot.js")
                        if (isRunning && maxSessionActive) {
                            val sid = maxSessionId
                            view.evaluateJavascript("if (window.executeMaxAction) window.executeMaxAction('$sid');", null)
                        }
                    }
                }
            }
        }
    }

    private fun routeToMaxUrl(url: String) {
        if (!isRunning) return
        val normalized = url.trim()
        if (normalized.isEmpty()) return
        val now = System.currentTimeMillis()
        if (maxSessionActive && pendingMaxUrl == normalized && (now - maxSessionStartedAt) < 2500L) {
            return
        }
        cancelMaxWatchdog()
        maxSessionActive = true
        maxSessionId = now
        maxSessionStartedAt = now
        pendingPlatform = "max"
        pendingActionType = "join"
        pendingMaxUrl = normalized
        maxLoaded = true
        activeBotWebTab = 2
        webPrSocial.evaluateJavascript("if (window.onMaxChannelOpened) window.onMaxChannelOpened();", null)
        if (botViewMode == VIEW_MODE_VIEW) {
            switchTab(2)
        } else {
            syncBackgroundWebViews()
        }
        updateLiveStatus("Membuka saluran MAX...")
        webMax.loadUrl(normalized)
        val watchdog = Runnable {
            if (isRunning && maxSessionActive && maxSessionId == now) {
                updateLiveStatus("Waktu proses di MAX habis • kembali ke PR...")
                recordActivity("Timeout saluran MAX (48 dtk) • dilewati", "warn")
                returnToPrAfterMax(success = false, hasProof = false)
            }
        }
        maxWatchdogRunnable = watchdog
        handler.postDelayed(watchdog, 48000L)
    }

    inner class BotJsBridge {
        @JavascriptInterface fun logStatus(msg: String) {
            runOnUiThread {
                updateLiveStatus(msg)
                val isWarn = Regex("gagal|error|dilewati|limit|penuh|sibuk|kosong|login", RegexOption.IGNORE_CASE).containsMatchIn(msg)
                val shouldLog = isRunning || Regex("selesai|terkirim|gagal|error|dilewati|limit|dihentikan|tercapai", RegexOption.IGNORE_CASE).containsMatchIn(msg)
                if (shouldLog) {
                    recordActivity(
                        msg,
                        if (Regex("selesai|terkirim|berhasil", RegexOption.IGNORE_CASE).containsMatchIn(msg)) "ok"
                        else if (isWarn) "warn"
                        else "info"
                    )
                }
            }
        }

        @JavascriptInterface fun incrementCompleted() {
            runOnUiThread {
                todayCompletedCount++
                savePrefs()
                updateCounterUI()
                recordActivity("Tugas MAX terkirim ($todayCompletedCount/$maxDailyLimit)", "ok")
                if (todayCompletedCount >= maxDailyLimit) {
                    stopBotManually("Target harian ($maxDailyLimit) tercapai!")
                }
            }
        }

        @JavascriptInterface fun openSocialUrl(platform: String, url: String, actionType: String) {
            runOnUiThread {
                if (!isRunning) return@runOnUiThread
                val p = platform.lowercase(Locale.ROOT)
                if (p == "max" || url.contains("max.ru")) {
                    routeToMaxUrl(url)
                }
            }
        }

        @JavascriptInterface fun captureProofAndFinish(success: Boolean) {
            runOnUiThread {
                if (!isRunning) return@runOnUiThread
                if (success) {
                    captureMaxProofAndReturn()
                } else {
                    clearStoredProof()
                    returnToPrAfterMax(success = false, hasProof = false)
                }
            }
        }

        @JavascriptInterface fun onSocialActionDone(success: Boolean) {
            runOnUiThread {
                if (!isRunning) return@runOnUiThread
                if (success) captureMaxProofAndReturn() else returnToPrAfterMax(false, false)
            }
        }

        @JavascriptInterface fun getProofBase64(): String {
            return pendingProofBase64 ?: ""
        }

        @JavascriptInterface fun getProofFilename(): String {
            return pendingProofName
        }

        @JavascriptInterface fun clearProofFile() {
            runOnUiThread { clearStoredProof() }
        }

        /**
         * Mengirim event sentuh asli (user activation) ke webPrSocial sebagai fallback
         * jika <input type="file"> hanya dibuat dinamis saat tombol diklik.
         */
        @JavascriptInterface fun nativeTapPr(xRatio: Float, yRatio: Float) {
            runOnUiThread {
                if (!isRunning) return@runOnUiThread
                val x = (webPrSocial.width * xRatio.coerceIn(0.05f, 0.95f))
                val y = (webPrSocial.height * yRatio.coerceIn(0.05f, 0.95f))
                val downTime = SystemClock.uptimeMillis()
                val evDown = MotionEvent.obtain(downTime, downTime, MotionEvent.ACTION_DOWN, x, y, 0)
                val evUp = MotionEvent.obtain(downTime, downTime + 45L, MotionEvent.ACTION_UP, x, y, 0)
                webPrSocial.dispatchTouchEvent(evDown)
                handler.postDelayed({
                    try {
                        webPrSocial.dispatchTouchEvent(evUp)
                    } finally {
                        evDown.recycle()
                        evUp.recycle()
                    }
                }, 45L)
            }
        }

        @JavascriptInterface fun nativeTapMax(xRatio: Float, yRatio: Float) {
            runOnUiThread {
                if (!isRunning || !maxSessionActive) return@runOnUiThread
                val x = (webMax.width * xRatio.coerceIn(0.05f, 0.95f))
                val y = (webMax.height * yRatio.coerceIn(0.05f, 0.95f))
                val downTime = SystemClock.uptimeMillis()
                val evDown = MotionEvent.obtain(downTime, downTime, MotionEvent.ACTION_DOWN, x, y, 0)
                val evUp = MotionEvent.obtain(downTime, downTime + 45L, MotionEvent.ACTION_UP, x, y, 0)
                webMax.dispatchTouchEvent(evDown)
                handler.postDelayed({
                    try {
                        webMax.dispatchTouchEvent(evUp)
                    } finally {
                        evDown.recycle()
                        evUp.recycle()
                    }
                }, 45L)
            }
        }

        @JavascriptInterface fun stopBotWithError(reason: String) {
            runOnUiThread { stopBotManually(reason) }
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        when {
            activeTabIndex == 1 && webPrSocial.canGoBack() -> webPrSocial.goBack()
            activeTabIndex == 2 && webMax.canGoBack() -> webMax.goBack()
            activeTabIndex != 0 -> onTopHomeTabClicked()
            else -> super.onBackPressed()
        }
    }

    private fun dp(v: Float): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics
    ).toInt()

    private fun dpf(v: Float): Float = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics
    )

    // ==================== CUSTOM PRESENTATION LAYER ====================

    private class GradientTextView(
        ctx: Context,
        label: String,
        private val gradColors: IntArray
    ) : TextView(ctx) {
        init {
            text = label
            setTextColor(Color.WHITE)
        }
        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            super.onSizeChanged(w, h, oldw, oldh)
            if (w > 0) {
                paint.shader = LinearGradient(
                    0f, 0f, w.toFloat(), 0f, gradColors, null, Shader.TileMode.CLAMP
                )
            }
        }
    }

    private class HomeBackdropDrawable : Drawable() {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        override fun draw(canvas: Canvas) {
            val w = bounds.width().toFloat()
            val h = bounds.height().toFloat()
            if (w <= 0f || h <= 0f) return

            paint.style = Paint.Style.FILL
            paint.shader = LinearGradient(
                0f, 0f, 0f, h,
                intArrayOf(Color.parseColor("#08091A"), Color.parseColor("#070713"), Color.parseColor("#080716")),
                null, Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, 0f, w, h, paint)

            paint.shader = RadialGradient(w * 0.12f, h * 0.14f, w * 0.55f, Color.parseColor("#330077FF"), Color.TRANSPARENT, Shader.TileMode.CLAMP)
            canvas.drawRect(0f, 0f, w, h * 0.45f, paint)

            paint.shader = RadialGradient(w * 0.88f, h * 0.24f, w * 0.62f, Color.parseColor("#362563EB"), Color.TRANSPARENT, Shader.TileMode.CLAMP)
            canvas.drawRect(0f, 0f, w, h * 0.55f, paint)

            paint.shader = RadialGradient(w * 0.16f, h * 0.94f, w * 0.55f, Color.parseColor("#2B8B2CFF"), Color.TRANSPARENT, Shader.TileMode.CLAMP)
            canvas.drawRect(0f, h * 0.6f, w, h, paint)

            paint.shader = RadialGradient(w * 0.85f, h * 0.94f, w * 0.55f, Color.parseColor("#2B00CFFF"), Color.TRANSPARENT, Shader.TileMode.CLAMP)
            canvas.drawRect(0f, h * 0.6f, w, h, paint)

            val wave1 = Path().apply {
                moveTo(0f, h * 0.26f)
                cubicTo(w * 0.30f, h * 0.19f, w * 0.56f, h * 0.31f, w, h * 0.16f)
                lineTo(w, h * 0.28f)
                cubicTo(w * 0.62f, h * 0.38f, w * 0.32f, h * 0.27f, 0f, h * 0.34f)
                close()
            }
            paint.shader = LinearGradient(
                0f, h * 0.16f, w, h * 0.34f,
                intArrayOf(Color.parseColor("#1800CFFF"), Color.parseColor("#2E0077FF"), Color.parseColor("#228B2CFF")),
                null, Shader.TileMode.CLAMP
            )
            canvas.drawPath(wave1, paint)
            paint.shader = null
        }

        override fun setAlpha(alpha: Int) {}
        override fun setColorFilter(cf: ColorFilter?) {}
        @Deprecated("Deprecated in Java") override fun getOpacity(): Int = PixelFormat.OPAQUE
    }

    private class TopBarShellDrawable(private val radiusPx: Float, private val bottomGapPx: Float) : Drawable() {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        override fun draw(canvas: Canvas) {
            val w = bounds.width().toFloat()
            val h = bounds.height().toFloat() - bottomGapPx
            if (w <= 0f || h <= 0f) return
            val rect = RectF(0f, -radiusPx, w, h)
            paint.shader = LinearGradient(0f, 0f, w, h, intArrayOf(Color.parseColor("#E813162D"), Color.parseColor("#E80E1124")), null, Shader.TileMode.CLAMP)
            paint.style = Paint.Style.FILL
            canvas.drawRoundRect(rect, radiusPx, radiusPx, paint)

            paint.shader = null
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2f
            paint.color = Color.parseColor("#336270B0")
            canvas.drawRoundRect(rect, radiusPx, radiusPx, paint)
        }
        override fun setAlpha(alpha: Int) {}
        override fun setColorFilter(cf: ColorFilter?) {}
        @Deprecated("Deprecated in Java") override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    private class TopNavActiveDrawable(
        private val colors: IntArray,
        private val glowColor: Int,
        private val radiusPx: Float
    ) : Drawable() {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        override fun draw(canvas: Canvas) {
            val w = bounds.width().toFloat()
            val h = bounds.height().toFloat()
            if (w <= 0f || h <= 0f) return
            paint.shader = null
            paint.style = Paint.Style.FILL
            for (step in 1..3) {
                val expand = step * 3.5f
                val alpha = (Color.alpha(glowColor) * (4 - step) / 6).coerceIn(0, 255)
                paint.color = Color.argb(alpha, Color.red(glowColor), Color.green(glowColor), Color.blue(glowColor))
                canvas.drawRoundRect(RectF(-expand * 0.08f, expand * 0.35f, w + expand * 0.08f, h + expand * 0.9f), radiusPx, radiusPx, paint)
            }
            val r = RectF(0f, 0f, w, h)
            paint.shader = LinearGradient(0f, 0f, w, h, colors, null, Shader.TileMode.CLAMP)
            canvas.drawRoundRect(r, radiusPx, radiusPx, paint)
            paint.shader = null
        }
        override fun setAlpha(alpha: Int) {}
        override fun setColorFilter(cf: ColorFilter?) {}
        @Deprecated("Deprecated in Java") override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    private class SoftCircleGlowDrawable(private val color: Int) : Drawable() {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        override fun draw(canvas: Canvas) {
            val cx = bounds.exactCenterX()
            val cy = bounds.exactCenterY()
            val rad = min(bounds.width(), bounds.height()) / 2f
            if (rad <= 0f) return
            paint.shader = RadialGradient(cx, cy, rad, color, Color.TRANSPARENT, Shader.TileMode.CLAMP)
            canvas.drawCircle(cx, cy, rad, paint)
            paint.shader = null
        }
        override fun setAlpha(alpha: Int) {}
        override fun setColorFilter(cf: ColorFilter?) {}
        @Deprecated("Deprecated in Java") override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    private class GradientCardDrawable(
        private var fillColors: IntArray,
        private val borderColors: IntArray,
        private val radiusPx: Float,
        private val strokePx: Float,
        private val glowPadPx: Float,
        private val glowLeftColor: Int,
        private val glowRightColor: Int,
        private val waveColorA: Int,
        private val waveColorB: Int,
        private val drawWaves: Boolean
    ) : Drawable() {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val rect = RectF()
        private val clipPath = Path()

        override fun draw(canvas: Canvas) {
            val w = bounds.width().toFloat()
            val h = bounds.height().toFloat()
            if (w <= 0f || h <= 0f) return

            if (glowPadPx > 0f) {
                paint.style = Paint.Style.FILL
                val steps = 3
                for (i in steps downTo 1) {
                    val spread = glowPadPx * (i.toFloat() / steps)
                    val gRect = RectF(
                        glowPadPx - spread,
                        glowPadPx - spread * 0.6f,
                        w - glowPadPx + spread,
                        h - glowPadPx + spread
                    )
                    val factor = (steps + 1 - i) / (steps * 2.2f)
                    val cL = scaleAlpha(glowLeftColor, factor)
                    val cR = scaleAlpha(glowRightColor, factor)
                    paint.shader = LinearGradient(gRect.left, gRect.top, gRect.right, gRect.bottom, cL, cR, Shader.TileMode.CLAMP)
                    canvas.drawRoundRect(gRect, radiusPx + spread * 0.4f, radiusPx + spread * 0.4f, paint)
                }
            }

            rect.set(glowPadPx, glowPadPx, w - glowPadPx, h - glowPadPx)
            clipPath.reset()
            clipPath.addRoundRect(rect, radiusPx, radiusPx, Path.Direction.CW)

            paint.style = Paint.Style.FILL
            paint.shader = LinearGradient(rect.left, rect.top, rect.right, rect.bottom, fillColors, null, Shader.TileMode.CLAMP)
            canvas.drawRoundRect(rect, radiusPx, radiusPx, paint)

            if (drawWaves) {
                canvas.save()
                canvas.clipPath(clipPath)
                val p1 = Path().apply {
                    moveTo(rect.left, rect.bottom * 0.72f)
                    cubicTo(rect.centerX() * 0.8f, rect.top + rect.height() * 0.15f, rect.right * 0.82f, rect.bottom * 0.92f, rect.right, rect.top + rect.height() * 0.28f)
                    lineTo(rect.right, rect.bottom)
                    lineTo(rect.left, rect.bottom)
                    close()
                }
                paint.shader = LinearGradient(rect.left, rect.top, rect.right, rect.bottom, waveColorA, waveColorB, Shader.TileMode.CLAMP)
                canvas.drawPath(p1, paint)
                canvas.restore()
            }

            paint.style = Paint.Style.STROKE
            paint.strokeWidth = strokePx
            paint.shader = LinearGradient(rect.left, rect.top, rect.right, rect.bottom, borderColors, null, Shader.TileMode.CLAMP)
            canvas.drawRoundRect(rect, radiusPx, radiusPx, paint)
            paint.shader = null
        }

        private fun scaleAlpha(c: Int, factor: Float): Int =
            Color.argb((Color.alpha(c) * factor).toInt().coerceIn(0, 255), Color.red(c), Color.green(c), Color.blue(c))

        override fun setAlpha(alpha: Int) {}
        override fun setColorFilter(cf: ColorFilter?) {}
        @Deprecated("Deprecated in Java") override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    private class GradientProgressView(ctx: Context) : View(ctx) {
        private var progress = 0f
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val density = ctx.resources.displayMetrics.density

        fun setProgress(value: Float) {
            progress = value.coerceIn(0f, 1f)
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            val trackH = 8f * density
            val pad = 7f * density
            val trackLeft = pad
            val trackRight = w - pad
            val trackW = (trackRight - trackLeft).coerceAtLeast(1f)
            val cy = h / 2f
            val r = trackH / 2f

            paint.style = Paint.Style.FILL
            paint.shader = null
            paint.color = Color.parseColor("#1E2242")
            canvas.drawRoundRect(RectF(trackLeft, cy - r, trackRight, cy + r), r, r, paint)

            val fillX = trackLeft + trackW * progress
            if (progress > 0f) {
                paint.shader = LinearGradient(
                    trackLeft, cy, fillX.coerceAtLeast(trackLeft + r * 2f), cy,
                    intArrayOf(Color.parseColor("#0077FF"), Color.parseColor("#2563EB"), Color.parseColor("#00CFFF")),
                    null, Shader.TileMode.CLAMP
                )
                canvas.drawRoundRect(RectF(trackLeft, cy - r, fillX.coerceAtLeast(trackLeft + r * 2f), cy + r), r, r, paint)
            }

            val glowR = 10f * density
            paint.shader = RadialGradient(fillX, cy, glowR, Color.parseColor("#8838BDF8"), Color.TRANSPARENT, Shader.TileMode.CLAMP)
            canvas.drawCircle(fillX, cy, glowR, paint)

            paint.shader = null
            paint.color = Color.parseColor("#38BDF8")
            canvas.drawCircle(fillX, cy, 5.2f * density, paint)

            paint.color = Color.parseColor("#EEFFFFFF")
            canvas.drawCircle(fillX, cy, 2f * density, paint)
        }
    }

    private class VectorIconView(
        ctx: Context,
        private var kind: String,
        private var tint: Int = Color.WHITE
    ) : View(ctx) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val path = Path()

        fun setTint(color: Int) {
            tint = color
            invalidate()
        }

        fun setKind(newKind: String, color: Int) {
            kind = newKind
            tint = color
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return
            paint.reset()
            paint.isAntiAlias = true
            paint.shader = null
            path.reset()

            when (kind) {
                "home" -> {
                    paint.style = Paint.Style.FILL
                    paint.color = tint
                    path.moveTo(w * 0.50f, h * 0.10f)
                    path.lineTo(w * 0.92f, h * 0.48f)
                    path.lineTo(w * 0.80f, h * 0.48f)
                    path.lineTo(w * 0.80f, h * 0.90f)
                    path.lineTo(w * 0.60f, h * 0.90f)
                    path.lineTo(w * 0.60f, h * 0.63f)
                    path.lineTo(w * 0.40f, h * 0.63f)
                    path.lineTo(w * 0.40f, h * 0.90f)
                    path.lineTo(w * 0.20f, h * 0.90f)
                    path.lineTo(w * 0.20f, h * 0.48f)
                    path.lineTo(w * 0.08f, h * 0.48f)
                    path.close()
                    canvas.drawPath(path, paint)
                }
                "eye" -> {
                    paint.style = Paint.Style.STROKE
                    paint.color = tint
                    paint.strokeWidth = min(w, h) * 0.12f
                    paint.strokeCap = Paint.Cap.ROUND
                    paint.strokeJoin = Paint.Join.ROUND
                    path.moveTo(w * 0.08f, h * 0.50f)
                    path.quadTo(w * 0.50f, h * 0.06f, w * 0.92f, h * 0.50f)
                    path.quadTo(w * 0.50f, h * 0.94f, w * 0.08f, h * 0.50f)
                    path.close()
                    canvas.drawPath(path, paint)
                    paint.style = Paint.Style.FILL
                    canvas.drawCircle(w * 0.50f, h * 0.50f, min(w, h) * 0.17f, paint)
                }
                "max" -> {
                    // Rounded blue square + white chat bubble with hollow circle (matching MAX logo)
                    val s = min(w, h)
                    val ox = (w - s) / 2f
                    val oy = (h - s) / 2f
                    val outer = RectF(ox + s * 0.03f, oy + s * 0.03f, ox + s * 0.97f, oy + s * 0.97f)
                    paint.style = Paint.Style.FILL
                    paint.shader = LinearGradient(
                        outer.left, outer.top, outer.right, outer.bottom,
                        intArrayOf(Color.parseColor("#2196F3"), Color.parseColor("#0B63F6")),
                        null, Shader.TileMode.CLAMP
                    )
                    canvas.drawRoundRect(outer, s * 0.25f, s * 0.25f, paint)
                    paint.shader = null
                    paint.color = Color.WHITE
                    val cx = w / 2f
                    val cy = h / 2f - s * 0.01f
                    val br = s * 0.29f
                    canvas.drawCircle(cx, cy, br, paint)
                    // Small speech tail bottom-left
                    path.moveTo(cx - br * 0.78f, cy + br * 0.28f)
                    path.lineTo(cx - br * 0.96f, cy + br * 0.95f)
                    path.lineTo(cx - br * 0.18f, cy + br * 0.78f)
                    path.close()
                    canvas.drawPath(path, paint)
                    // Hollow center dot matching MAX mark
                    paint.color = Color.parseColor("#1174F5")
                    canvas.drawCircle(cx, cy, br * 0.42f, paint)
                }
                "pr" -> {
                    val scale = min(w / 100f, h / 56f)
                    canvas.save()
                    canvas.translate(w / 2f, h / 2f)
                    canvas.scale(scale, scale)
                    canvas.skew(-0.24f, 0f)
                    paint.style = Paint.Style.FILL
                    paint.shader = LinearGradient(
                        0f, -22f, 0f, 22f,
                        intArrayOf(Color.WHITE, Color.parseColor("#E6EEFF")),
                        null, Shader.TileMode.CLAMP
                    )
                    val pPath = Path().apply {
                        fillType = Path.FillType.EVEN_ODD
                        moveTo(-38f, -21f)
                        lineTo(-14f, -21f)
                        cubicTo(-1f, -21f, 0f, 4f, -14f, 4f)
                        lineTo(-27f, 4f)
                        lineTo(-27f, 21f)
                        lineTo(-38f, 21f)
                        close()
                        moveTo(-27f, -12.5f)
                        lineTo(-15.5f, -12.5f)
                        cubicTo(-9.5f, -12.5f, -9.5f, -4.5f, -15.5f, -4.5f)
                        lineTo(-27f, -4.5f)
                        close()
                    }
                    val rPath = Path().apply {
                        fillType = Path.FillType.EVEN_ODD
                        moveTo(2f, -21f)
                        lineTo(25f, -21f)
                        cubicTo(39f, -21f, 40f, 2f, 26f, 4f)
                        lineTo(39f, 21f)
                        lineTo(26f, 21f)
                        lineTo(14.5f, 4f)
                        lineTo(13f, 4f)
                        lineTo(13f, 21f)
                        lineTo(2f, 21f)
                        close()
                        moveTo(13f, -12.5f)
                        lineTo(23.5f, -12.5f)
                        cubicTo(29.5f, -12.5f, 29.5f, -4.5f, 23.5f, -4.5f)
                        lineTo(13f, -4.5f)
                        close()
                    }
                    canvas.drawPath(pPath, paint)
                    canvas.drawPath(rPath, paint)
                    canvas.restore()
                }
                "gear" -> {
                    val cx = w / 2f
                    val cy = h / 2f
                    val rad = min(w, h) / 2f
                    paint.style = Paint.Style.STROKE
                    paint.color = tint
                    paint.strokeWidth = rad * 0.34f
                    canvas.drawCircle(cx, cy, rad * 0.56f, paint)
                    paint.style = Paint.Style.FILL
                    for (i in 0 until 8) {
                        val ang = Math.toRadians(i * 45.0)
                        val tx = cx + (cos(ang) * rad * 0.78f).toFloat()
                        val ty = cy + (sin(ang) * rad * 0.78f).toFloat()
                        canvas.save()
                        canvas.translate(tx, ty)
                        canvas.rotate(i * 45f)
                        canvas.drawRoundRect(
                            RectF(-rad * 0.16f, -rad * 0.15f, rad * 0.16f, rad * 0.15f),
                            rad * 0.06f, rad * 0.06f, paint
                        )
                        canvas.restore()
                    }
                }
                "play" -> {
                    paint.style = Paint.Style.FILL
                    paint.color = tint
                    path.moveTo(w * 0.22f, h * 0.10f)
                    path.lineTo(w * 0.90f, h * 0.50f)
                    path.lineTo(w * 0.22f, h * 0.90f)
                    path.close()
                    canvas.drawPath(path, paint)
                }
                "stop" -> {
                    paint.style = Paint.Style.FILL
                    paint.color = tint
                    canvas.drawRoundRect(RectF(w * 0.18f, h * 0.18f, w * 0.82f, h * 0.82f), w * 0.14f, w * 0.14f, paint)
                }
                "chevron" -> {
                    paint.style = Paint.Style.STROKE
                    paint.color = tint
                    paint.strokeWidth = min(w, h) * 0.20f
                    paint.strokeCap = Paint.Cap.ROUND
                    paint.strokeJoin = Paint.Join.ROUND
                    path.moveTo(w * 0.28f, h * 0.16f)
                    path.lineTo(w * 0.74f, h * 0.50f)
                    path.lineTo(w * 0.28f, h * 0.84f)
                    canvas.drawPath(path, paint)
                }
                "bars" -> {
                    paint.style = Paint.Style.FILL
                    paint.color = tint
                    val bw = w * 0.22f
                    canvas.drawRoundRect(RectF(w * 0.06f, h * 0.54f, w * 0.06f + bw, h * 0.94f), bw * 0.3f, bw * 0.3f, paint)
                    canvas.drawRoundRect(RectF(w * 0.39f, h * 0.32f, w * 0.39f + bw, h * 0.94f), bw * 0.3f, bw * 0.3f, paint)
                    canvas.drawRoundRect(RectF(w * 0.72f, h * 0.08f, w * 0.72f + bw, h * 0.94f), bw * 0.3f, bw * 0.3f, paint)
                }
                "calendar" -> {
                    paint.style = Paint.Style.STROKE
                    paint.color = tint
                    paint.strokeWidth = w * 0.10f
                    paint.strokeCap = Paint.Cap.ROUND
                    canvas.drawRoundRect(RectF(w * 0.12f, h * 0.22f, w * 0.88f, h * 0.90f), w * 0.14f, w * 0.14f, paint)
                    canvas.drawLine(w * 0.12f, h * 0.44f, w * 0.88f, h * 0.44f, paint)
                    canvas.drawLine(w * 0.34f, h * 0.10f, w * 0.34f, h * 0.30f, paint)
                    canvas.drawLine(w * 0.66f, h * 0.10f, w * 0.66f, h * 0.30f, paint)
                    paint.style = Paint.Style.FILL
                    canvas.drawCircle(w * 0.34f, h * 0.64f, w * 0.065f, paint)
                    canvas.drawCircle(w * 0.58f, h * 0.64f, w * 0.065f, paint)
                }
                "history" -> {
                    paint.style = Paint.Style.STROKE
                    paint.color = tint
                    paint.strokeWidth = min(w, h) * 0.095f
                    paint.strokeCap = Paint.Cap.ROUND
                    paint.strokeJoin = Paint.Join.ROUND
                    val arcRect = RectF(w * 0.14f, h * 0.14f, w * 0.86f, h * 0.86f)
                    canvas.drawArc(arcRect, -135f, 300f, false, paint)
                    path.moveTo(w * 0.08f, h * 0.32f)
                    path.lineTo(w * 0.21f, h * 0.45f)
                    path.lineTo(w * 0.32f, h * 0.28f)
                    canvas.drawPath(path, paint)
                    canvas.drawLine(w * 0.50f, h * 0.31f, w * 0.50f, h * 0.52f, paint)
                    canvas.drawLine(w * 0.50f, h * 0.52f, w * 0.64f, h * 0.60f, paint)
                }
                "empty_doc" -> {
                    paint.style = Paint.Style.FILL
                    paint.color = Color.parseColor("#545B7A")
                    canvas.drawRoundRect(RectF(w * 0.24f, h * 0.08f, w * 0.68f, h * 0.86f), w * 0.07f, w * 0.07f, paint)
                    paint.color = Color.parseColor("#111326")
                    canvas.drawRoundRect(RectF(w * 0.32f, h * 0.24f, w * 0.60f, h * 0.31f), 4f, 4f, paint)
                    canvas.drawRoundRect(RectF(w * 0.32f, h * 0.40f, w * 0.56f, h * 0.47f), 4f, 4f, paint)
                    canvas.drawRoundRect(RectF(w * 0.32f, h * 0.56f, w * 0.49f, h * 0.63f), 4f, 4f, paint)
                    val bx = w * 0.63f
                    val by = h * 0.72f
                    val br = min(w, h) * 0.21f
                    paint.color = Color.parseColor("#111326")
                    canvas.drawCircle(bx, by, br * 1.24f, paint)
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = br * 0.28f
                    paint.color = Color.parseColor("#8A90B0")
                    canvas.drawCircle(bx, by, br, paint)
                    paint.strokeCap = Paint.Cap.ROUND
                    canvas.drawLine(bx, by - br * 0.52f, bx, by + br * 0.05f, paint)
                    canvas.drawLine(bx, by + br * 0.05f, bx + br * 0.42f, by + br * 0.22f, paint)
                }
            }
        }
    }
}
