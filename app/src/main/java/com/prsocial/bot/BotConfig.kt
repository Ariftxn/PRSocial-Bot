package com.prsocial.bot

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

enum class Platform(
    val code: String,
    val label: String,
    val defaultFilter: String,
    val filterOptions: List<String>,
    val targetUrl: String,
    val requiresScreenshot: Boolean,
    val accentHex: String
) {
    IG(
        code = "IG",
        label = "Instagram",
        defaultFilter = "follow",
        filterOptions = listOf("follow", "like", "all"),
        targetUrl = "https://www.instagram.com/",
        requiresScreenshot = false,
        accentHex = "#E1306C"
    ),
    MAX(
        code = "MAX",
        label = "MAX",
        defaultFilter = "bergabung",
        filterOptions = listOf("bergabung", "reaksi", "all"),
        targetUrl = "https://web.max.ru/",
        requiresScreenshot = true,
        accentHex = "#38BDF8"
    ),
    X(
        code = "X",
        label = "X (Twitter)",
        defaultFilter = "follow",
        filterOptions = listOf("follow", "repost", "like", "all"),
        targetUrl = "https://x.com/",
        requiresScreenshot = false,
        accentHex = "#94A3B8"
    );

    companion object {
        val ROTATION_ORDER = listOf(IG, MAX, X)

        fun fromCode(code: String?): Platform? =
            values().firstOrNull { it.code.equals(code?.trim(), ignoreCase = true) }
    }
}

data class PlatformSettings(
    val enabled: Boolean,
    val filter: String,
    val dailyLimit: Int
)

class BotConfig(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("nexie_v2_prefs", Context.MODE_PRIVATE)

    companion object {
        const val PR_URL = "https://pr.social/"
        const val KEY_EMPTY_THRESHOLD = "empty_threshold"
        const val KEY_MIN_DELAY = "min_delay_sec"
        const val KEY_MAX_DELAY = "max_delay_sec"
        const val KEY_COOLDOWN_SEC = "all_empty_cooldown_sec"
        const val KEY_AUTO_ROTATE = "auto_rotate"
    }

    var autoRotate: Boolean
        get() = prefs.getBoolean(KEY_AUTO_ROTATE, true)
        set(v) = prefs.edit().putBoolean(KEY_AUTO_ROTATE, v).apply()

    var emptyThreshold: Int
        get() = prefs.getInt(KEY_EMPTY_THRESHOLD, 1).coerceIn(1, 5)
        set(v) = prefs.edit().putInt(KEY_EMPTY_THRESHOLD, v.coerceIn(1, 5)).apply()

    var minDelaySec: Int
        get() = prefs.getInt(KEY_MIN_DELAY, 3).coerceIn(1, 30)
        set(v) = prefs.edit().putInt(KEY_MIN_DELAY, v.coerceIn(1, 30)).apply()

    var maxDelaySec: Int
        get() = prefs.getInt(KEY_MAX_DELAY, 7).coerceIn(minDelaySec, 60)
        set(v) = prefs.edit().putInt(KEY_MAX_DELAY, v.coerceIn(minDelaySec, 60)).apply()

    var allEmptyCooldownSec: Int
        get() = prefs.getInt(KEY_COOLDOWN_SEC, 45).coerceIn(10, 300)
        set(v) = prefs.edit().putInt(KEY_COOLDOWN_SEC, v.coerceIn(10, 300)).apply()

    fun getPlatformSettings(p: Platform): PlatformSettings = PlatformSettings(
        enabled = prefs.getBoolean("enabled_${p.code}", true),
        filter = prefs.getString("filter_${p.code}", p.defaultFilter) ?: p.defaultFilter,
        dailyLimit = prefs.getInt("limit_${p.code}", 60).coerceIn(1, 500)
    )

    fun setEnabled(p: Platform, enabled: Boolean) {
        prefs.edit().putBoolean("enabled_${p.code}", enabled).apply()
    }

    fun setFilter(p: Platform, filter: String) {
        val clean = if (filter in p.filterOptions) filter else p.defaultFilter
        prefs.edit().putString("filter_${p.code}", clean).apply()
    }

    fun setDailyLimit(p: Platform, limit: Int) {
        prefs.edit().putInt("limit_${p.code}", limit.coerceIn(1, 500)).apply()
    }

    fun toJson(activePlatform: Platform, running: Boolean): String {
        val obj = JSONObject()
        obj.put("running", running)
        obj.put("activePlatform", activePlatform.code)
        obj.put("autoRotate", autoRotate)
        obj.put("emptyThreshold", emptyThreshold)
        obj.put("minDelaySec", minDelaySec)
        obj.put("maxDelaySec", maxDelaySec)
        obj.put("allEmptyCooldownSec", allEmptyCooldownSec)

        val platformsObj = JSONObject()
        for (p in Platform.ROTATION_ORDER) {
            val s = getPlatformSettings(p)
            val po = JSONObject()
            po.put("enabled", s.enabled)
            po.put("filter", s.filter)
            po.put("dailyLimit", s.dailyLimit)
            po.put("requiresScreenshot", p.requiresScreenshot)
            po.put("filterOptions", JSONArray(p.filterOptions))
            platformsObj.put(p.code, po)
        }
        obj.put("platforms", platformsObj)
        return obj.toString()
    }
}
