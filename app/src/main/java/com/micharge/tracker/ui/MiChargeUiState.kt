package com.micharge.tracker.ui

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import com.micharge.tracker.R
import com.micharge.tracker.data.ChargeDatabaseHelper
import com.micharge.tracker.data.ChargePrefs
import com.micharge.tracker.data.ChargeSession
import com.micharge.tracker.service.ChargingMonitorService
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class ColorWallpaperPreset(val index: Int, val title: String, val drawableRes: Int) {
    UMBRELLA_SKY(0, "晴空微雨", R.drawable.bg_color_2),
    WATER_PRAYER(1, "浮水祈愿", R.drawable.bg_color_4),
    SUNSET_GAZE(2, "夕暮相望", R.drawable.bg_color_1),
    SUNLIT_WINDOW(3, "窗畔微光", R.drawable.bg_color_3);

    companion object {
        fun fromIndex(idx: Int): ColorWallpaperPreset = entries.firstOrNull { it.index == idx } ?: UMBRELLA_SKY
    }
}

enum class BatteryLiquidStyle(val key: String, val label: String) {
    ICE_BLUE("iceBlue", "冰蓝水晶"),
    RUBY_RED("rubyRed", "炽红琉璃"),
    EMERALD("emerald", "翡翠水晶"),
    MERCURY("mercury", "墨银水银");

    companion object {
        fun fromKey(k: String?): BatteryLiquidStyle = entries.firstOrNull { it.key == k } ?: ICE_BLUE
    }
}

data class LiveChargeMetrics(
    val isActive: Boolean,
    val startTime: Long,
    val startLevel: Int,
    val elapsedMs: Long,
    val addedMah: Int,
    val liveWatts: Float,
    val plugType: String,
    val eta80Text: String?,
    val eta100Text: String?
)

data class LiveDrainMetrics(
    val startTime: Long,
    val startLevel: Int,
    val currentLevel: Int,
    val elapsedMs: Long,
    val dropPercent: Int,
    val drainedMah: Int,
    val ratePerHour: Double?,
    val eta20Hours: Double?,
    val eta20TimeText: String?,
    val estFullHours: Double?,
    val baselineDiffPct: Int?
)

data class OvernightReport(
    val dateText: String?,
    val dropPct: Int?,
    val ratePerHour: Double?,
    val gradeLabel: String,
    val isGood: Boolean,
    val isWarn: Boolean
)

data class MiChargeSnapshot(
    val nowMs: Long = System.currentTimeMillis(),
    val deviceName: String = "Android",
    val designCapacityMah: Int = 5000,
    val liquidStyle: BatteryLiquidStyle = BatteryLiquidStyle.ICE_BLUE,
    val wallpaperIndex: Int = 0,
    val level: Int = 0,
    val isPhysicallyCharging: Boolean = false,
    val tempC: Float = 0f,
    val voltageV: Float = 0f,
    val currentMa: Int = 0,
    val watts: Float = 0f,
    val healthLabel: String = "良好",
    val technology: String = "Li-poly",
    val cycleCount: Int = -1,
    val chargeCounterMah: Int = 0,
    val liveCharge: LiveChargeMetrics = LiveChargeMetrics(false, 0L, 0, 0L, 0, 0f, "AC", null, null),
    val liveDrain: LiveDrainMetrics? = null,
    val lastFinishedCharge: ChargeSession? = null,
    val allSessions: List<ChargeSession> = emptyList(),
    val allDischarges: List<ChargeDatabaseHelper.DischargeSession> = emptyList(),
    val samples48h: List<ChargeDatabaseHelper.BatterySample> = emptyList(),
    val daily7: List<ChargeDatabaseHelper.DailyStat> = emptyList(),
    val daily30: List<ChargeDatabaseHelper.DailyStat> = emptyList(),
    val overnight: OvernightReport = OvernightReport(null, null, null, "待采集（睡前离电一夜自动生成）", false, false),
    val habitScore: Int = 88,
    val healthyRatioPct: Int = 0,
    val lowStartCount: Int = 0,
    val hourBuckets: List<Int> = List(24) { 0 },
    val autoOpenEnabled: Boolean = true,
    val wakeOnLockEnabled: Boolean = true,
    val antiFlickerEnabled: Boolean = true,
    val ignoreShortEnabled: Boolean = false,
    val serviceRunning: Boolean = false
) {
    val activeLiquidStyle: BatteryLiquidStyle
        get() = if (liveCharge.isActive) liquidStyle else BatteryLiquidStyle.MERCURY

    val currentWallpaper: ColorWallpaperPreset
        get() = ColorWallpaperPreset.fromIndex(wallpaperIndex)
}

object MiChargeRepository {

    fun captureSnapshot(context: Context): MiChargeSnapshot {
        val prefs = ChargePrefs(context)
        val db = ChargeDatabaseHelper.getInstance(context)
        val now = System.currentTimeMillis()

        // Ensure sticky battery intent has been read even before foreground service starts
        if (ChargingMonitorService.liveLevel == 0 && ChargingMonitorService.liveVoltageV == 0f) {
            val sticky = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            if (sticky != null) {
                val lvl = sticky.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1)
                val scale = sticky.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, 100)
                if (lvl >= 0 && scale > 0) {
                    ChargingMonitorService.liveLevel = (lvl * 100 / scale).coerceIn(0, 100)
                }
                val temp = sticky.getIntExtra(android.os.BatteryManager.EXTRA_TEMPERATURE, 0)
                ChargingMonitorService.liveTempC = temp / 10f
                val mv = sticky.getIntExtra(android.os.BatteryManager.EXTRA_VOLTAGE, 0)
                ChargingMonitorService.liveVoltageV = if (mv > 100) mv / 1000f else mv.toFloat()
            }
        }

        val level = ChargingMonitorService.liveLevel
        val capacity = prefs.getDesignCapacityMah()
        val activeId = prefs.getActiveSessionId()
        val isCharging = activeId > 0 || ChargingMonitorService.liveIsCharging
        val startTime = if (activeId > 0 && prefs.getActiveStartTime() > 0) prefs.getActiveStartTime() else now
        val startLevel = if (activeId > 0) prefs.getActiveStartLevel() else level
        val elapsedMs = if (isCharging) max(0L, now - startTime) else 0L
        val gainedPct = max(0, level - startLevel)
        val addedMah = ((gainedPct / 100.0) * capacity).roundToInt()

        val allSessions = db.getSessionsSince(0L)
        val allDischarges = db.getDischargesSince(0L)
        val samples48h = db.getBatterySamplesSince(now - 48L * 3600_000L)
        val daily7 = db.getDailyStats(7)
        val daily30 = db.getDailyStats(30)

        // Estimate charging speed (% per min) for ETA 80% and ETA 100%
        val avgPctPerMin = estimateAvgChargePctPerMin(allSessions, elapsedMs, gainedPct)
        val hhmm = SimpleDateFormat("HH:mm", Locale.CHINA)
        val eta80: String? = if (isCharging && level < 80) {
            val mins = ((80 - level) / avgPctPerMin).coerceIn(1.0, 480.0)
            hhmm.format(Date(now + (mins * 60_000).toLong()))
        } else null
        val eta100: String? = if (isCharging && level < 100) {
            val fastPart = max(0, 80 - level) / avgPctPerMin
            val slowPart = max(0, 100 - max(level, 80)) / max(0.35, avgPctPerMin * 0.52)
            val mins = (fastPart + slowPart).coerceIn(1.0, 600.0)
            hhmm.format(Date(now + (mins * 60_000).toLong()))
        } else null

        val liveCharge = LiveChargeMetrics(
            isActive = isCharging,
            startTime = startTime,
            startLevel = startLevel,
            elapsedMs = elapsedMs,
            addedMah = addedMah,
            liveWatts = ChargingMonitorService.liveWatts,
            plugType = prefs.getActivePlugType(),
            eta80Text = eta80,
            eta100Text = eta100
        )

        // Live discharge & baseline
        val liveDrain: LiveDrainMetrics? = if (!isCharging && prefs.getActiveDischargeId() > 0) {
            val dStart = prefs.getActiveDischargeStartTime()
            val dStartLvl = prefs.getActiveDischargeStartLevel()
            val dElapsed = max(0L, now - dStart)
            val drop = max(0, dStartLvl - level)
            val drainedMah = ((drop / 100.0) * capacity).roundToInt()
            val hrs = dElapsed / 3600_000.0
            val curRate = if (drop > 0 && dElapsed >= 600_000L && hrs > 0) {
                (drop / hrs * 10.0).roundToInt() / 10.0
            } else null

            // Historical 7-day average drain rate
            val recentRates = allDischarges.take(20).mapNotNull { it.drainPctPerHour }
            val baselineRate = if (recentRates.isNotEmpty()) recentRates.average() else null
            val effectiveRate = curRate ?: baselineRate

            val eta20H = if (effectiveRate != null && effectiveRate > 0.2 && level > 20) {
                ((level - 20) / effectiveRate * 10.0).roundToInt() / 10.0
            } else null
            val eta20Txt = eta20H?.let { hhmm.format(Date(now + (it * 3600_000).toLong())) }
            val estFullH = if (effectiveRate != null && effectiveRate > 0.2) {
                (100.0 / effectiveRate * 10.0).roundToInt() / 10.0
            } else null
            val diffPct = if (curRate != null && baselineRate != null && baselineRate > 0.5) {
                (((curRate - baselineRate) / baselineRate) * 100.0).roundToInt()
            } else null

            LiveDrainMetrics(
                startTime = dStart,
                startLevel = dStartLvl,
                currentLevel = level,
                elapsedMs = dElapsed,
                dropPercent = drop,
                drainedMah = drainedMah,
                ratePerHour = effectiveRate,
                eta20Hours = eta20H,
                eta20TimeText = eta20Txt,
                estFullHours = estFullH,
                baselineDiffPct = diffPct
            )
        } else null

        // Overnight standby report
        val overnightSession = allDischarges.firstOrNull { !it.isActive && it.isOvernightIdle }
        val overnight = if (overnightSession != null && overnightSession.drainPctPerHour != null) {
            val r = overnightSession.drainPctPerHour!!
            val fmt = SimpleDateFormat("M月d日", Locale.CHINA)
            val (grade, good, warn) = when {
                r <= 0.8 -> Triple("极佳 · 几乎无偷跑", true, false)
                r <= 1.5 -> Triple("正常待机范围", true, false)
                else -> Triple("偏高 · 建议排查后台", false, true)
            }
            OvernightReport(fmt.format(Date(overnightSession.startTime)), overnightSession.dropPercent, r, grade, good, warn)
        } else {
            OvernightReport(null, null, null, "待采集（睡前离电一夜自动生成）", false, false)
        }

        // Habit score & 24h distribution
        val finished = allSessions.filter { !it.isActive }
        val healthyCnt = finished.count { it.isHealthyRange }
        val lowCnt = finished.count { it.isLowStart }
        val overCnt = finished.count { it.isOverLong }
        val healthyRatio = if (finished.isNotEmpty()) ((healthyCnt * 100.0) / finished.size).roundToInt() else 100
        val score = (92 - lowCnt * 2 - overCnt * 3 + min(8, healthyRatio / 12)).coerceIn(55, 100)

        val buckets = IntArray(24)
        val cal = Calendar.getInstance()
        for (s in allSessions) {
            cal.timeInMillis = s.startTime
            val h = cal.get(Calendar.HOUR_OF_DAY)
            if (h in 0..23) buckets[h]++
        }

        return MiChargeSnapshot(
            nowMs = now,
            deviceName = prefs.getDisplayDeviceName(),
            designCapacityMah = capacity,
            liquidStyle = BatteryLiquidStyle.fromKey(prefs.getBatteryLiquidStyle()),
            wallpaperIndex = prefs.getWallpaperIndex(),
            level = level,
            isPhysicallyCharging = ChargingMonitorService.liveIsCharging,
            tempC = ChargingMonitorService.liveTempC,
            voltageV = ChargingMonitorService.liveVoltageV,
            currentMa = ChargingMonitorService.liveCurrentMa,
            watts = ChargingMonitorService.liveWatts,
            healthLabel = ChargingMonitorService.liveHealthLabel,
            technology = ChargingMonitorService.liveTechnology,
            cycleCount = ChargingMonitorService.liveCycleCount,
            chargeCounterMah = ChargingMonitorService.liveChargeCounterMah,
            liveCharge = liveCharge,
            liveDrain = liveDrain,
            lastFinishedCharge = db.getLastFinishedSession(),
            allSessions = allSessions,
            allDischarges = allDischarges,
            samples48h = samples48h,
            daily7 = daily7,
            daily30 = daily30,
            overnight = overnight,
            habitScore = score,
            healthyRatioPct = healthyRatio,
            lowStartCount = lowCnt,
            hourBuckets = buckets.toList(),
            autoOpenEnabled = prefs.isAutoOpenEnabled(),
            wakeOnLockEnabled = prefs.isWakeOnLockScreenEnabled(),
            antiFlickerEnabled = prefs.isAntiFlickerEnabled(),
            ignoreShortEnabled = prefs.isIgnoreShortEnabled(),
            serviceRunning = ChargingMonitorService.isServiceRunning
        )
    }

    private fun estimateAvgChargePctPerMin(sessions: List<ChargeSession>, curElapsedMs: Long, curGain: Int): Double {
        if (curGain >= 2 && curElapsedMs >= 60_000L) {
            val liveSpeed = curGain / (curElapsedMs / 60_000.0)
            if (liveSpeed in 0.25..4.5) return liveSpeed
        }
        val speeds = sessions.filter { !it.isActive && it.chargedPercent >= 5 && it.durationMs >= 180_000L }
            .take(10)
            .map { it.chargedPercent / (it.durationMs / 60_000.0) }
            .filter { it in 0.25..4.5 }
        return if (speeds.isNotEmpty()) speeds.average() else 1.45
    }
}
