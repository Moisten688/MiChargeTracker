package com.micharge.tracker;

import android.Manifest;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;

import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.switchmaterial.SwitchMaterial;
import com.micharge.tracker.data.ChargeDatabaseHelper;
import com.micharge.tracker.data.ChargePrefs;
import com.micharge.tracker.data.ChargeSession;
import com.micharge.tracker.service.ChargingMonitorService;
import com.micharge.tracker.ui.ChargeBarChartView;
import com.micharge.tracker.util.XiaomiPermissionHelper;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class MainActivity extends AppCompatActivity {

    private ChargePrefs prefs;
    private ChargeDatabaseHelper db;

    // 3 大视图容器
    private View tabOverview;
    private View tabStats;
    private View tabPermissions;
    private BottomNavigationView bottomNav;

    // 概览页控件
    private View permWarningCard;
    private View heroCardBg;
    private TextView tvChargeStatusBadge;
    private TextView tvBatteryPercent;
    private TextView tvLiveTimer;
    private TextView tvLiveMetrics;
    private TextView tvLastChargeInfo;
    private TextView tvTodayCount;
    private TextView tvTodayDuration;
    private TextView tvTodayGain;
    private TextView tvWeekSummary;
    private TextView tvMonthSummary;
    private TextView tvAllSummary;
    private SwitchMaterial switchAutoOpen;
    private SwitchMaterial switchWakeLock;
    private SwitchMaterial switchMonitorService;

    // 统计页控件
    private ChipGroup chipRangeGroup;
    private ChipGroup chipMetricGroup;
    private TextView tvStatCount;
    private TextView tvStatDuration;
    private TextView tvStatAvg;
    private TextView tvStatMax;
    private ChargeBarChartView barChartView;
    private LinearLayout historyContainer;
    private TextView tvHistoryEmpty;

    // 权限设置页控件
    private TextView tvOverlayStatus;
    private TextView tvBatteryStatus;
    private TextView tvNotifStatus;
    private SwitchMaterial switchIgnoreShort;

    private int currentRangeDays = 7; // 7 | 30 | 0(全部)
    private int currentChartMode = ChargeBarChartView.MODE_DURATION;
    private boolean updatingSwitches = false;

    private final ActivityResultLauncher<String> notifPermLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                refreshPermissionBadges();
                if (granted) {
                    ChargingMonitorService.ensureStarted(this);
                }
            });

    private final BroadcastReceiver stateUpdateReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            refreshAllUi();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        applyLockScreenFlagsIfNeeded(getIntent());
        setContentView(R.layout.activity_main);

        prefs = new ChargePrefs(this);
        db = ChargeDatabaseHelper.getInstance(this);

        bindViews();
        setupListeners();

        // 启动时请求通知权限（Android 13+）并拉起后台监听服务
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && !XiaomiPermissionHelper.hasNotificationPermission(this)) {
            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
        }
        if (prefs.isMonitorEnabled()) {
            ChargingMonitorService.ensureStarted(this);
        }

        if (getIntent() != null && getIntent().getBooleanExtra(ChargingMonitorService.EXTRA_FROM_CHARGER, false)) {
            Toast.makeText(this, "⚡ 检测到接入充电器，已自动开始计时", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        applyLockScreenFlagsIfNeeded(intent);
        if (intent != null && intent.getBooleanExtra(ChargingMonitorService.EXTRA_FROM_CHARGER, false)) {
            bottomNav.setSelectedItemId(R.id.nav_overview);
            Toast.makeText(this, "⚡ 已开始充电，实时统计中", Toast.LENGTH_SHORT).show();
        }
        refreshAllUi();
    }

    @SuppressWarnings("deprecation")
    private void applyLockScreenFlagsIfNeeded(Intent intent) {
        boolean fromCharger = intent != null && intent.getBooleanExtra(ChargingMonitorService.EXTRA_FROM_CHARGER, false);
        ChargePrefs p = new ChargePrefs(this);
        if (fromCharger && p.isWakeOnLockScreenEnabled()) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                setShowWhenLocked(true);
                setTurnScreenOn(true);
            } else {
                getWindow().addFlags(
                        WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                                | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                );
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        IntentFilter f = new IntentFilter(ChargingMonitorService.ACTION_CHARGE_STATE_UPDATED);
        ContextCompat.registerReceiver(this, stateUpdateReceiver, f, ContextCompat.RECEIVER_NOT_EXPORTED);
        if (prefs.isMonitorEnabled() && !ChargingMonitorService.isServiceRunning) {
            ChargingMonitorService.ensureStarted(this);
        }
        refreshAllUi();
    }

    @Override
    protected void onPause() {
        super.onPause();
        try {
            unregisterReceiver(stateUpdateReceiver);
        } catch (Exception ignored) {
        }
    }

    private void bindViews() {
        tabOverview = findViewById(R.id.tabOverview);
        tabStats = findViewById(R.id.tabStats);
        tabPermissions = findViewById(R.id.tabPermissions);
        bottomNav = findViewById(R.id.bottomNav);

        permWarningCard = findViewById(R.id.permWarningCard);
        heroCardBg = findViewById(R.id.heroCardBg);
        tvChargeStatusBadge = findViewById(R.id.tvChargeStatusBadge);
        tvBatteryPercent = findViewById(R.id.tvBatteryPercent);
        tvLiveTimer = findViewById(R.id.tvLiveTimer);
        tvLiveMetrics = findViewById(R.id.tvLiveMetrics);
        tvLastChargeInfo = findViewById(R.id.tvLastChargeInfo);

        tvTodayCount = findViewById(R.id.tvTodayCount);
        tvTodayDuration = findViewById(R.id.tvTodayDuration);
        tvTodayGain = findViewById(R.id.tvTodayGain);
        tvWeekSummary = findViewById(R.id.tvWeekSummary);
        tvMonthSummary = findViewById(R.id.tvMonthSummary);
        tvAllSummary = findViewById(R.id.tvAllSummary);

        switchAutoOpen = findViewById(R.id.switchAutoOpen);
        switchWakeLock = findViewById(R.id.switchWakeLock);
        switchMonitorService = findViewById(R.id.switchMonitorService);

        chipRangeGroup = findViewById(R.id.chipRangeGroup);
        chipMetricGroup = findViewById(R.id.chipMetricGroup);
        tvStatCount = findViewById(R.id.tvStatCount);
        tvStatDuration = findViewById(R.id.tvStatDuration);
        tvStatAvg = findViewById(R.id.tvStatAvg);
        tvStatMax = findViewById(R.id.tvStatMax);
        barChartView = findViewById(R.id.barChartView);
        historyContainer = findViewById(R.id.historyContainer);
        tvHistoryEmpty = findViewById(R.id.tvHistoryEmpty);

        tvOverlayStatus = findViewById(R.id.tvOverlayStatus);
        tvBatteryStatus = findViewById(R.id.tvBatteryStatus);
        tvNotifStatus = findViewById(R.id.tvNotifStatus);
        switchIgnoreShort = findViewById(R.id.switchIgnoreShort);
    }

    private void setupListeners() {
        bottomNav.setOnItemSelectedListener(item -> {
            int id = item.getItemId();
            tabOverview.setVisibility(id == R.id.nav_overview ? View.VISIBLE : View.GONE);
            tabStats.setVisibility(id == R.id.nav_stats ? View.VISIBLE : View.GONE);
            tabPermissions.setVisibility(id == R.id.nav_permissions ? View.VISIBLE : View.GONE);
            refreshAllUi();
            return true;
        });

        permWarningCard.setOnClickListener(v -> bottomNav.setSelectedItemId(R.id.nav_permissions));

        switchAutoOpen.setOnCheckedChangeListener((btn, isChecked) -> {
            if (updatingSwitches) return;
            prefs.setAutoOpenEnabled(isChecked);
            Toast.makeText(this, isChecked ? "已开启：一充电就自动打开" : "已关闭自动打开（仍会继续统计）", Toast.LENGTH_SHORT).show();
        });

        switchWakeLock.setOnCheckedChangeListener((btn, isChecked) -> {
            if (updatingSwitches) return;
            prefs.setWakeOnLockScreenEnabled(isChecked);
        });

        switchMonitorService.setOnCheckedChangeListener((btn, isChecked) -> {
            if (updatingSwitches) return;
            prefs.setMonitorEnabled(isChecked);
            if (isChecked) {
                ChargingMonitorService.ensureStarted(this);
                Toast.makeText(this, "后台充电监听服务已开启", Toast.LENGTH_SHORT).show();
            } else {
                ChargingMonitorService.stopService(this);
                Toast.makeText(this, "已停止后台监听（插线将不会自动弹出）", Toast.LENGTH_SHORT).show();
            }
        });

        switchIgnoreShort.setOnCheckedChangeListener((btn, isChecked) -> {
            if (updatingSwitches) return;
            prefs.setIgnoreShortEnabled(isChecked);
        });

        chipRangeGroup.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) return;
            int id = checkedIds.get(0);
            if (id == R.id.chip7d) currentRangeDays = 7;
            else if (id == R.id.chip30d) currentRangeDays = 30;
            else currentRangeDays = 0;
            refreshStatsTab();
        });

        chipMetricGroup.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) return;
            int id = checkedIds.get(0);
            currentChartMode = (id == R.id.chipCount) ? ChargeBarChartView.MODE_COUNT : ChargeBarChartView.MODE_DURATION;
            refreshStatsTab();
        });

        // 小米权限一键跳转按钮
        findViewById(R.id.btnPermOverlay).setOnClickListener(v -> XiaomiPermissionHelper.openOverlaySettings(this));
        findViewById(R.id.btnPermMiuiPopup).setOnClickListener(v -> {
            Toast.makeText(this, "请打开「后台弹出界面」和「锁屏显示」", Toast.LENGTH_LONG).show();
            XiaomiPermissionHelper.openXiaomiBackgroundPopupSettings(this);
        });
        findViewById(R.id.btnPermAutoStart).setOnClickListener(v -> {
            Toast.makeText(this, "请在列表中找到「米充记」并打开自启动", Toast.LENGTH_LONG).show();
            XiaomiPermissionHelper.openXiaomiAutoStartSettings(this);
        });
        findViewById(R.id.btnPermBattery).setOnClickListener(v -> XiaomiPermissionHelper.openBatteryOptimizationSettings(this));
        findViewById(R.id.btnPermNotif).setOnClickListener(v -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
            } else {
                XiaomiPermissionHelper.openAppDetails(this);
            }
        });
        findViewById(R.id.btnExportCsv).setOnClickListener(v -> exportCsvAndShare());
        findViewById(R.id.btnClearHistory).setOnClickListener(v -> confirmClearHistory());
    }

    private void refreshAllUi() {
        updatingSwitches = true;
        switchAutoOpen.setChecked(prefs.isAutoOpenEnabled());
        switchWakeLock.setChecked(prefs.isWakeOnLockScreenEnabled());
        switchMonitorService.setChecked(prefs.isMonitorEnabled());
        switchIgnoreShort.setChecked(prefs.isIgnoreShortEnabled());
        updatingSwitches = false;

        refreshPermissionBadges();
        refreshOverviewTab();
        refreshStatsTab();
    }

    private void refreshPermissionBadges() {
        boolean hasOverlay = XiaomiPermissionHelper.hasOverlayPermission(this);
        boolean hasBattery = XiaomiPermissionHelper.isIgnoringBatteryOptimizations(this);
        boolean hasNotif = XiaomiPermissionHelper.hasNotificationPermission(this);

        tvOverlayStatus.setText(hasOverlay ? "✅ 已开启" : "⚠️ 去开启");
        tvOverlayStatus.setTextColor(ContextCompat.getColor(this, hasOverlay ? R.color.mi_green : R.color.mi_orange));

        tvBatteryStatus.setText(hasBattery ? "✅ 无限制" : "⚠️ 去开启");
        tvBatteryStatus.setTextColor(ContextCompat.getColor(this, hasBattery ? R.color.mi_green : R.color.mi_orange));

        tvNotifStatus.setText(hasNotif ? "✅ 已允许" : "⚠️ 去开启");
        tvNotifStatus.setTextColor(ContextCompat.getColor(this, hasNotif ? R.color.mi_green : R.color.mi_orange));

        // 只要核心权限还没开全，首页顶部显示一键提醒横幅
        permWarningCard.setVisibility((hasOverlay && hasBattery && hasNotif) ? View.GONE : View.VISIBLE);
    }

    private void refreshOverviewTab() {
        boolean charging = ChargingMonitorService.liveIsCharging;
        int level = ChargingMonitorService.liveLevel;
        float temp = ChargingMonitorService.liveTempC;
        float volts = ChargingMonitorService.liveVoltageV;
        int ma = ChargingMonitorService.liveCurrentMa;
        float watts = ChargingMonitorService.liveWatts;

        tvBatteryPercent.setText(String.format(Locale.US, "%d%%", level));

        if (charging) {
            heroCardBg.setBackgroundResource(R.drawable.bg_hero_charging);
            String plugText = "AC".equals(ChargingMonitorService.livePlugType) ? "⚡ 正在充电 · 充电器"
                    : "WIRELESS".equals(ChargingMonitorService.livePlugType) ? "⚡ 正在充电 · 无线充"
                    : "⚡ 正在充电 · USB";
            tvChargeStatusBadge.setText(plugText);

            long start = prefs.getActiveStartTime();
            long elapsed = start > 0 ? Math.max(0L, System.currentTimeMillis() - start) : 0L;
            tvLiveTimer.setText("本次已充 " + ChargeSession.formatClockTimer(elapsed));

            int gained = Math.max(0, level - prefs.getActiveStartLevel());
            StringBuilder metrics = new StringBuilder();
            metrics.append("已充入 +").append(gained).append("%");
            if (watts > 0.5f) {
                metrics.append(String.format(Locale.US, " · %.1fW", watts));
            }
            if (ma > 0) {
                metrics.append(String.format(Locale.US, " (%dmA)", ma));
            }
            if (temp > 0f) {
                metrics.append(String.format(Locale.US, " · %.1f°C", temp));
            }
            tvLiveMetrics.setText(metrics.toString());
            tvLastChargeInfo.setText(String.format(Locale.CHINA, "起始电量 %d%% · 电压 %.2fV", prefs.getActiveStartLevel(), volts));
        } else {
            heroCardBg.setBackgroundResource(R.drawable.bg_hero_idle);
            tvChargeStatusBadge.setText("🔋 当前未充电 · 等待插线自动弹出");
            tvLiveTimer.setText("插上充电线自动计时");
            tvLiveMetrics.setText(String.format(Locale.CHINA, "电池温度 %.1f°C · 电压 %.2fV", temp, volts));

            ChargeSession last = db.getLastFinishedSession();
            if (last != null) {
                tvLastChargeInfo.setText(String.format(
                        Locale.CHINA,
                        "上次充电：%s · 时长 %s (+%d%%)",
                        last.getDateTimeRangeText(),
                        ChargeSession.formatDurationCompact(last.durationMs),
                        last.getChargedPercent()
                ));
            } else {
                tvLastChargeInfo.setText("暂无历史记录，插上充电线即可开始自动统计");
            }
        }

        // 今日统计
        ChargeDatabaseHelper.StatsSummary today = db.getSummarySince(ChargeDatabaseHelper.getStartOfTodayMs());
        tvTodayCount.setText(today.count + " 次");
        tvTodayDuration.setText(ChargeSession.formatDurationCompact(today.totalDurationMs));
        tvTodayGain.setText("+" + today.totalChargedPercent + "%");

        // 本周 / 本月 / 历史累计
        ChargeDatabaseHelper.StatsSummary week = db.getSummarySince(ChargeDatabaseHelper.getStartOfWeekMs());
        ChargeDatabaseHelper.StatsSummary month = db.getSummarySince(ChargeDatabaseHelper.getStartOfMonthMs());
        ChargeDatabaseHelper.StatsSummary all = db.getSummarySince(0L);

        tvWeekSummary.setText(String.format(Locale.CHINA, "%d 次 · %s", week.count, ChargeSession.formatDurationCompact(week.totalDurationMs)));
        tvMonthSummary.setText(String.format(Locale.CHINA, "%d 次 · %s", month.count, ChargeSession.formatDurationCompact(month.totalDurationMs)));
        tvAllSummary.setText(String.format(Locale.CHINA, "%d 次 · %s", all.count, ChargeSession.formatDurationCompact(all.totalDurationMs)));
    }

    private void refreshStatsTab() {
        long sinceMs = 0L;
        if (currentRangeDays > 0) {
            sinceMs = System.currentTimeMillis() - (currentRangeDays * 24L * 3600L * 1000L);
        }
        ChargeDatabaseHelper.StatsSummary sum = db.getSummarySince(sinceMs);
        tvStatCount.setText(sum.count + " 次");
        tvStatDuration.setText(ChargeSession.formatDurationCompact(sum.totalDurationMs));
        tvStatAvg.setText(ChargeSession.formatDurationCompact(sum.avgDurationMs));
        tvStatMax.setText(ChargeSession.formatDurationCompact(sum.maxDurationMs));

        int chartDays = currentRangeDays == 30 ? 30 : 7;
        List<ChargeDatabaseHelper.DailyStat> dailyStats = db.getDailyStats(chartDays);
        barChartView.setChartData(dailyStats, currentChartMode);

        // 渲染历史记录列表
        List<ChargeSession> sessions = db.getSessionsSince(sinceMs);
        historyContainer.removeAllViews();
        if (sessions.isEmpty()) {
            tvHistoryEmpty.setVisibility(View.VISIBLE);
            return;
        }
        tvHistoryEmpty.setVisibility(View.GONE);
        LayoutInflater inflater = LayoutInflater.from(this);
        int limit = Math.min(sessions.size(), 60);
        for (int i = 0; i < limit; i++) {
            ChargeSession s = sessions.get(i);
            View row = inflater.inflate(R.layout.item_charge_session, historyContainer, false);
            TextView tvRange = row.findViewById(R.id.tvSessionRange);
            TextView tvDur = row.findViewById(R.id.tvSessionDuration);
            TextView tvMeta = row.findViewById(R.id.tvSessionMeta);
            TextView tvBadge = row.findViewById(R.id.tvSessionBadge);

            tvRange.setText(s.getDateTimeRangeText());
            tvDur.setText(ChargeSession.formatDurationLong(s.durationMs));
            tvBadge.setText(s.isActive ? "充电中" : s.getPlugLabel());

            String meta = String.format(
                    Locale.CHINA,
                    "电量 %d%% → %d%% (+%d%%)",
                    s.startLevel, s.endLevel, s.getChargedPercent()
            );
            if (s.peakWatts > 0.5f) {
                meta += String.format(Locale.US, " · 峰值 %.1fW", s.peakWatts);
            }
            if (s.maxTemp > 0f) {
                meta += String.format(Locale.US, " · 最高 %.1f°C", s.maxTemp);
            }
            tvMeta.setText(meta);

            if (!s.isActive) {
                row.setOnLongClickListener(v -> {
                    new AlertDialog.Builder(this)
                            .setTitle("删除该条充电记录？")
                            .setMessage(s.getDateTimeRangeText() + " (" + ChargeSession.formatDurationLong(s.durationMs) + ")")
                            .setNegativeButton("取消", null)
                            .setPositiveButton("删除", (d, w) -> {
                                db.deleteSession(s.id);
                                refreshAllUi();
                                Toast.makeText(this, "已删除记录", Toast.LENGTH_SHORT).show();
                            })
                            .show();
                    return true;
                });
            }
            historyContainer.addView(row);
        }
    }

    private void exportCsvAndShare() {
        try {
            String csv = db.exportCsv();
            String ts = new SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(new Date());
            File dir = new File(getCacheDir(), "exports");
            if (!dir.exists()) dir.mkdirs();
            File outFile = new File(dir, "米充记_充电统计_" + ts + ".csv");
            try (FileOutputStream fos = new FileOutputStream(outFile)) {
                fos.write(csv.getBytes(StandardCharsets.UTF_8));
            }
            Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", outFile);
            Intent share = new Intent(Intent.ACTION_SEND);
            share.setType("text/csv");
            share.putExtra(Intent.EXTRA_STREAM, uri);
            share.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(share, "导出充电统计 CSV 表格"));
        } catch (Exception e) {
            Toast.makeText(this, "导出失败：" + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void confirmClearHistory() {
        new AlertDialog.Builder(this)
                .setTitle("清空全部历史充电记录？")
                .setMessage("此操作将删除所有已完成的充电时长与次数统计，无法恢复。")
                .setNegativeButton("取消", null)
                .setPositiveButton("确定清空", (d, w) -> {
                    db.clearAllCompleted();
                    refreshAllUi();
                    Toast.makeText(this, "已清空历史记录", Toast.LENGTH_SHORT).show();
                })
                .show();
    }
}
