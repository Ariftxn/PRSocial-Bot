package com.prsocial.bot

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class PlatformStats(
    var doneToday: Int = 0,
    var skipped: Int = 0,
    var errors: Int = 0,
    var consecutiveEmpty: Int = 0,
    var lastTaskCount: Int = -1
)

sealed class RotationDecision {
    data class SwitchTo(val next: Platform, val reason: String) : RotationDecision()
    data class Stay(val current: Platform) : RotationDecision()
    data class CooldownAllEmpty(val seconds: Int) : RotationDecision()
}

class TaskQueueManager(private val config: BotConfig) {

    var isRunning: Boolean = false
        private set

    var activePlatform: Platform = Platform.IG
        private set

    private val statsMap: MutableMap<Platform, PlatformStats> =
        Platform.ROTATION_ORDER.associateWith { PlatformStats() }.toMutableMap()

    private val logs: ArrayDeque<String> = ArrayDeque()
    private val maxLogs = 60
    private val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

    fun start(): Platform {
        isRunning = true
        if (!config.getPlatformSettings(activePlatform).enabled) {
            activePlatform = firstEnabled() ?: Platform.IG
        }
        addLog("SYS", "Bot aktif | mulai dari ${activePlatform.code} (filter: ${config.getPlatformSettings(activePlatform).filter})")
        return activePlatform
    }

    fun pause() {
        isRunning = false
        addLog("SYS", "Bot dijeda.")
    }

    fun stats(p: Platform): PlatformStats = statsMap.getOrPut(p) { PlatformStats() }

    fun setActivePlatform(p: Platform, reason: String) {
        stats(p).consecutiveEmpty = 0
        activePlatform = p
        addLog("ROT", "Pindah ke ${p.code} (${config.getPlatformSettings(p).filter}) - $reason")
    }

    fun recordScanResult(p: Platform, taskCount: Int): RotationDecision {
        val st = stats(p)
        st.lastTaskCount = taskCount

        if (hasReachedLimit(p)) {
            return rotateFrom(p, "batas harian tercapai")
        }

        if (taskCount > 0) {
            st.consecutiveEmpty = 0
            return RotationDecision.Stay(p)
        }

        st.consecutiveEmpty++
        return if (config.autoRotate && st.consecutiveEmpty >= config.emptyThreshold) {
            rotateFrom(p, "0 tugas")
        } else {
            RotationDecision.Stay(p)
        }
    }

    fun recordTaskVerified(p: Platform, success: Boolean, detail: String): RotationDecision {
        val st = stats(p)
        if (success) {
            st.doneToday++
            st.consecutiveEmpty = 0
            val lim = config.getPlatformSettings(p).dailyLimit
            addLog(p.code, "Selesai (${st.doneToday}/$lim) $detail")
            if (hasReachedLimit(p)) {
                return rotateFrom(p, "batas harian $lim tercapai")
            }
        } else {
            st.errors++
            addLog(p.code, "Gagal/skip: $detail")
        }
        return RotationDecision.Stay(activePlatform)
    }

    fun rotateFrom(current: Platform, reason: String): RotationDecision {
        val order = Platform.ROTATION_ORDER
        val startIdx = order.indexOf(current).coerceAtLeast(0)

        for (step in 1..order.size) {
            val candidate = order[(startIdx + step) % order.size]
            val settings = config.getPlatformSettings(candidate)
            if (settings.enabled && !hasReachedLimit(candidate)) {
                if (candidate == current && reason.contains("0 tugas")) {
                    // Hanya 1 platform aktif dan sedang 0 tugas
                    addLog("ROT", "Semua platform aktif kosong, tunggu ${config.allEmptyCooldownSec}d")
                    return RotationDecision.CooldownAllEmpty(config.allEmptyCooldownSec)
                }
                val emptyAll = order.none {
                    config.getPlatformSettings(it).enabled &&
                        !hasReachedLimit(it) &&
                        stats(it).lastTaskCount != 0
                }
                if (candidate != current) {
                    setActivePlatform(candidate, "${current.code} $reason")
                    return RotationDecision.SwitchTo(candidate, reason)
                }
                if (emptyAll) {
                    return RotationDecision.CooldownAllEmpty(config.allEmptyCooldownSec)
                }
            }
        }

        addLog("ROT", "Tidak ada platform aktif tersisa, cooldown ${config.allEmptyCooldownSec}d")
        return RotationDecision.CooldownAllEmpty(config.allEmptyCooldownSec)
    }

    fun resetEmptyCounters() {
        statsMap.values.forEach { it.consecutiveEmpty = 0 }
    }

    fun hasReachedLimit(p: Platform): Boolean =
        stats(p).doneToday >= config.getPlatformSettings(p).dailyLimit

    private fun firstEnabled(): Platform? =
        Platform.ROTATION_ORDER.firstOrNull {
            config.getPlatformSettings(it).enabled && !hasReachedLimit(it)
        }

    fun addLog(tag: String, message: String) {
        val line = "[${timeFmt.format(Date())}] [$tag] $message"
        if (logs.size >= maxLogs) logs.removeFirst()
        logs.addLast(line)
    }

    fun recentLogs(limit: Int = 18): String =
        logs.toList().takeLast(limit).reversed().joinToString("\n")
}
