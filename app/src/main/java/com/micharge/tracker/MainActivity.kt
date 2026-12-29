package com.micharge.tracker

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.micharge.tracker.data.ChargeDatabaseHelper
import com.micharge.tracker.data.ChargePrefs
import com.micharge.tracker.service.ChargingMonitorService
import com.micharge.tracker.ui.BatteryHealthScreen
import com.micharge.tracker.ui.ColorWallpaperPreset
import com.micharge.tracker.ui.DrainAnalysisScreen
import com.micharge.tracker.ui.LiquidGlassTabBar
import com.micharge.tracker.ui.MiChargeRepository
import com.micharge.tracker.ui.OverviewScreen
import com.micharge.tracker.ui.SettingsScreen
import com.micharge.tracker.ui.StatsCalendarScreen
import com.micharge.tracker.util.XiaomiPermissionHelper
import kotlinx.coroutines.delay
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {

    private val selectedTabState = mutableIntStateOf(0)
    private val externalRefreshTick = mutableIntStateOf(0)
    private val toastMessageState = mutableStateOf<String?>(null)

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        externalRefreshTick.intValue++
        if (granted) {
            ChargingMonitorService.ensureStarted(this)
            showBannerToast("已开启通知权限，后台守卫运行中")
        } else {
            showBannerToast("建议开启通知权限以保障后台保活")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
        )

        applyLockScreenWakeFlags()

        if (intent?.getBooleanExtra(ChargingMonitorService.EXTRA_FROM_CHARGER, false) == true) {
            selectedTabState.intValue = 0
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !XiaomiPermissionHelper.hasNotificationPermission(this)
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        ChargingMonitorService.ensureStarted(this)

        val prefs = ChargePrefs(this)
        val db = ChargeDatabaseHelper.getInstance(this)

        val monochromeLightScheme = lightColorScheme(
            primary = Color(0xFF14171F),
            onPrimary = Color.White,
            secondary = Color(0xFF1594D8),
            onSecondary = Color.White,
            background = Color.White,
            onBackground = Color(0xFF10131A),
            surface = Color.White,
            onSurface = Color(0xFF10131A),
            surfaceVariant = Color(0xFFF3F5FA),
            onSurfaceVariant = Color(0xFF565D6B)
        )

        setContent {
            MaterialTheme(colorScheme = monochromeLightScheme) {
                var tick by remember { mutableIntStateOf(0) }
                val extTick = externalRefreshTick.intValue
                var snapshot by remember { mutableStateOf(MiChargeRepository.captureSnapshot(this)) }

                // 监听后台充电广播，毫秒级同步状态
                DisposableEffect(Unit) {
                    val receiver = object : BroadcastReceiver() {
                        override fun onReceive(context: Context?, intent: Intent?) {
                            tick++
                        }
                    }
                    ContextCompat.registerReceiver(
                        this@MainActivity,
                        receiver,
                        IntentFilter(ChargingMonitorService.ACTION_CHARGE_STATE_UPDATED),
                        ContextCompat.RECEIVER_NOT_EXPORTED
                    )
                    onDispose {
                        try {
                            unregisterReceiver(receiver)
                        } catch (_: Exception) {
                        }
                    }
                }

                // 1 秒心跳刷新实时计时器与温度/电压/功率
                LaunchedEffect(Unit) {
                    while (true) {
                        delay(1000L)
                        tick++
                    }
                }

                LaunchedEffect(tick, extTick) {
                    snapshot = MiChargeRepository.captureSnapshot(this@MainActivity)
                }

                // 自动隐藏顶部轻提示胶囊
                val bannerText = toastMessageState.value
                LaunchedEffect(bannerText) {
                    if (bannerText != null) {
                        delay(2200L)
                        toastMessageState.value = null
                    }
                }

                val currentTab = selectedTabState.intValue

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.White)
                ) {
                    when (currentTab) {
                        0 -> OverviewScreen(
                            state = snapshot,
                            onRenameDevice = { newName ->
                                prefs.setCustomDeviceName(newName)
                                tick++
                                showBannerToast(if (newName.isNullOrBlank()) "已恢复默认设备名" else "已更新显示名称")
                            },
                            onSelectLiquidStyle = { style ->
                                prefs.setBatteryLiquidStyle(style.key)
                                tick++
                                showBannerToast("已切换为「${style.label}」")
                            },
                            onNextWallpaper = {
                                val nextIdx = (snapshot.wallpaperIndex + 1) % ColorWallpaperPreset.entries.size
                                prefs.setWallpaperIndex(nextIdx)
                                tick++
                                showBannerToast("壁纸：${ColorWallpaperPreset.fromIndex(nextIdx).title}")
                            },
                            onSelectWallpaper = { idx ->
                                prefs.setWallpaperIndex(idx)
                                tick++
                                showBannerToast("已切换壁纸「${ColorWallpaperPreset.fromIndex(idx).title}」")
                            },
                            onChangePlugMode = { plugCode ->
                                ChargingMonitorService.updateActivePlugMode(this@MainActivity, plugCode)
                                tick++
                            },
                            onStartManualCharge = {
                                ChargingMonitorService.startManualSession(this@MainActivity)
                                tick++
                                showBannerToast("已开始手动充电计时")
                            },
                            onStopCharge = {
                                ChargingMonitorService.stopCurrentSession(this@MainActivity)
                                tick++
                                showBannerToast("已结束并保存本次充电记录")
                            }
                        )

                        1 -> DrainAnalysisScreen(
                            state = snapshot,
                            onRecordSample = {
                                ChargingMonitorService.recordManualSample(this@MainActivity)
                                tick++
                                showBannerToast("已打点记录当前电量 ${snapshot.level}%")
                            },
                            onExportDrainCsv = {
                                exportCsvAndShare(
                                    prefix = "TenkiCharge_Drain_",
                                    csvContent = db.exportDrainCsv()
                                )
                            }
                        )

                        2 -> BatteryHealthScreen(
                            state = snapshot,
                            onUpdateCapacity = { mah ->
                                prefs.setDesignCapacityMah(mah)
                                tick++
                                showBannerToast("额定容量已校准为 ${prefs.getDesignCapacityMah()} mAh")
                            }
                        )

                        3 -> StatsCalendarScreen(
                            state = snapshot,
                            onDeleteSession = { id ->
                                db.deleteSession(id)
                                tick++
                                showBannerToast("已删除该条充电记录")
                            }
                        )

                        4 -> SettingsScreen(
                            state = snapshot,
                            onToggleAutoOpen = { enabled ->
                                prefs.setAutoOpenEnabled(enabled)
                                tick++
                            },
                            onToggleWakeLock = { enabled ->
                                prefs.setWakeOnLockScreenEnabled(enabled)
                                tick++
                            },
                            onToggleAntiFlicker = { enabled ->
                                prefs.setAntiFlickerEnabled(enabled)
                                tick++
                            },
                            onToggleIgnoreShort = { enabled ->
                                prefs.setIgnoreShortEnabled(enabled)
                                tick++
                            },
                            onSelectLiquidStyle = { style ->
                                prefs.setBatteryLiquidStyle(style.key)
                                tick++
                                showBannerToast("已切换为「${style.label}」")
                            },
                            onSelectWallpaper = { idx ->
                                prefs.setWallpaperIndex(idx)
                                tick++
                                showBannerToast("已切换首页壁纸「${ColorWallpaperPreset.fromIndex(idx).title}」")
                            },
                            onRestartService = {
                                prefs.setMonitorEnabled(true)
                                ChargingMonitorService.ensureStarted(this@MainActivity)
                                tick++
                                showBannerToast("充电守卫服务已激活")
                            },
                            onRequestNotificationPermission = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    XiaomiPermissionHelper.openAppDetails(this@MainActivity)
                                }
                            },
                            onMergeFragmented = {
                                val merged = db.mergeShortFragmentedSessions(90_000L)
                                tick++
                                showBannerToast(if (merged > 0) "已合并 $merged 条短断连碎片记录" else "暂无可合并的碎片记录")
                            },
                            onExportChargeCsv = {
                                exportCsvAndShare(
                                    prefix = "TenkiCharge_Sessions_",
                                    csvContent = db.exportCsv()
                                )
                            },
                            onExportDrainCsv = {
                                exportCsvAndShare(
                                    prefix = "TenkiCharge_Drain_",
                                    csvContent = db.exportDrainCsv()
                                )
                            },
                            onClearHistory = {
                                db.clearAllCompleted()
                                tick++
                                showBannerToast("已清空已完成的历史充电记录")
                            }
                        )
                    }

                    // 悬浮 iOS 26 液态玻璃交互滑动底栏（全五页统一）
                    LiquidGlassTabBar(
                        selectedTab = currentTab,
                        onSelectTab = { selectedTabState.intValue = it },
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )

                    // 顶部轻盈黑曜石提示胶囊
                    AnimatedVisibility(
                        visible = bannerText != null,
                        enter = fadeIn(),
                        exit = fadeOut(),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .statusBarsPadding()
                            .padding(top = 56.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .shadow(12.dp, CircleShape)
                                .clip(CircleShape)
                                .background(Color(0xEE14171F))
                                .padding(horizontal = 16.dp, vertical = 9.dp)
                        ) {
                            Text(
                                text = bannerText.orEmpty(),
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        ChargingMonitorService.ensureStarted(this)
        externalRefreshTick.intValue++
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(ChargingMonitorService.EXTRA_FROM_CHARGER, false)) {
            selectedTabState.intValue = 0
        }
        externalRefreshTick.intValue++
    }

    @Suppress("DEPRECATION")
    private fun applyLockScreenWakeFlags() {
        val prefs = ChargePrefs(this)
        if (!prefs.isWakeOnLockScreenEnabled()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
    }

    private fun showBannerToast(msg: String) {
        toastMessageState.value = msg
    }

    private fun exportCsvAndShare(prefix: String, csvContent: String) {
        try {
            val exportDir = File(cacheDir, "exports").apply { mkdirs() }
            val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
            val outFile = File(exportDir, "$prefix$stamp.csv")
            outFile.writeText(csvContent, Charsets.UTF_8)

            val uri = FileProvider.getUriForFile(this, "${packageName}.fileprovider", outFile)
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/csv"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(shareIntent, "导出 CSV 文件"))
        } catch (e: Exception) {
            showBannerToast("导出失败：${e.message ?: "请重试"}")
        }
    }
}
