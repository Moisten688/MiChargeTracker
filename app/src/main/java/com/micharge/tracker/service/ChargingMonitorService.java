package com.micharge.tracker.service;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ServiceInfo;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;

import com.micharge.tracker.MainActivity;
import com.micharge.tracker.R;
import com.micharge.tracker.data.ChargeDatabaseHelper;
import com.micharge.tracker.data.ChargePrefs;
import com.micharge.tracker.data.ChargeSession;

import java.util.Locale;

/**
 * 轻量级常驻充电与掉电监听服务（适配小米澎湃 OS）
 * - 插上充电线自动记录开始时间、实时温度、电压、电流、功率，并在启用「一充电就自动打开」时自动弹出主界面
 * - 支持 90 秒短断连自动续接、实时掉电采样、以及实测速率校准的平滑两位小数电量递增
 */
public class ChargingMonitorService extends Service {

    public static final String ACTION_CHARGE_STATE_UPDATED = "com.micharge.tracker.ACTION_CHARGE_STATE_UPDATED";
    public static final String EXTRA_FROM_CHARGER = "extra_from_charger";

    private static final String CHANNEL_MONITOR_ID = "charge_monitor_channel";
    private static final String CHANNEL_POPUP_ID = "charge_popup_channel";
    private static final int NOTIF_MONITOR_ID = 1001;
    private static final int NOTIF_POPUP_ID = 1002;
    private static final long MIN_VALID_DURATION_MS = 5000L;
    private static final long AUTO_RESUME_GAP_MS = 90_000L;

    public static volatile boolean isServiceRunning = false;

    // 实时硬件传感器快照，供 Compose 界面毫秒级读取
    public static volatile boolean liveIsCharging = false;
    public static volatile int liveLevel = 0;
    public static volatile float liveTempC = 0f;
    public static volatile float liveVoltageV = 0f;
    public static volatile int liveCurrentMa = 0;
    public static volatile float liveWatts = 0f;
    public static volatile String livePlugType = "AC";
    public static volatile String liveHealthLabel = "良好";
    public static volatile String liveTechnology = "Li-poly";
    public static volatile int liveCycleCount = -1;
    public static volatile int liveChargeCounterMah = 0;

    // 两位小数平滑递增校准状态（锁死系统整数真值，小数按实时充电速度平滑推进）
    private static volatile int stepBaseLevel = 0;
    private static volatile long stepStartTimeMs = 0L;
    private static volatile double observedSecPerPct = 0.0;

    private ChargePrefs prefs;
    private ChargeDatabaseHelper db;
    private BatteryManager batteryManager;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private int tickCounter = 0;

    public static double smoothChargingPercent(long nowMs, boolean isCharging) {
        int base = liveLevel;
        if (!isCharging) return base;
        if (base >= 100) return 100.0;
        if (stepStartTimeMs <= 0L) {
            stepBaseLevel = base;
            stepStartTimeMs = nowMs;
        }
        double elapsedSec = Math.max(0.0, (nowMs - stepStartTimeMs) / 1000.0);
        double secPerPct = observedSecPerPct > 3.0 ? observedSecPerPct : 42.0;
        if (base >= 85) secPerPct = Math.max(secPerPct, 65.0);
        double rawFrac = elapsedSec / Math.max(5.0, secPerPct);
        double frac;
        if (rawFrac <= 0.85) {
            frac = rawFrac;
        } else {
            double excess = rawFrac - 0.85;
            frac = 0.85 + 0.14 * (1.0 - Math.exp(-excess * 1.4));
        }
        return base + Math.min(0.99, Math.max(0.0, frac));
    }

    public static void startManualSession(Context context) {
        ChargePrefs p = new ChargePrefs(context);
        ChargeDatabaseHelper database = ChargeDatabaseHelper.getInstance(context);
        if (p.getActiveSessionId() > 0) return;
        long now = System.currentTimeMillis();
        // Finish any active discharge
        long disId = p.getActiveDischargeId();
        if (disId > 0) {
            database.finishDischarge(disId, now, liveLevel, p.getActiveDischargeMaxTemp());
            p.clearActiveDischarge();
        }
        long id = database.startSession(now, liveLevel, p.getActivePlugType(), liveTempC, liveWatts);
        p.saveActiveSession(id, now, liveLevel, p.getActivePlugType(), liveTempC, liveWatts, true);
        stepBaseLevel = liveLevel;
        stepStartTimeMs = now;
        observedSecPerPct = 0.0;
        database.recordBatterySample(now, liveLevel, true, liveTempC, liveVoltageV, liveCurrentMa, "manual", true);
        broadcastStatic(context);
    }

    public static void stopCurrentSession(Context context) {
        ChargePrefs p = new ChargePrefs(context);
        ChargeDatabaseHelper database = ChargeDatabaseHelper.getInstance(context);
        long now = System.currentTimeMillis();
        long activeId = p.getActiveSessionId();
        if (activeId > 0) {
            database.finishSession(activeId, now, liveLevel, p.getActiveMaxTemp(), p.getActivePeakWatts(), p.isIgnoreShortEnabled(), MIN_VALID_DURATION_MS);
            p.clearActiveSession();
            p.setLastManualStopTime(now);
            long dId = database.startDischarge(now, liveLevel, liveTempC);
            p.saveActiveDischarge(dId, now, liveLevel, liveTempC);
            database.recordBatterySample(now, liveLevel, false, liveTempC, liveVoltageV, 0, "manual_stop", true);
            broadcastStatic(context);
        }
    }

    public static void updateActivePlugMode(Context context, String plugType) {
        ChargePrefs p = new ChargePrefs(context);
        p.setActivePlugType(plugType);
        long activeId = p.getActiveSessionId();
        if (activeId > 0) {
            ChargeDatabaseHelper.getInstance(context).updateSessionPlugType(activeId, plugType);
        }
        broadcastStatic(context);
    }

    public static void recordManualSample(Context context) {
        long now = System.currentTimeMillis();
        ChargePrefs p = new ChargePrefs(context);
        boolean active = p.getActiveSessionId() > 0 || liveIsCharging;
        ChargeDatabaseHelper.getInstance(context).recordBatterySample(
                now, liveLevel, active, liveTempC, liveVoltageV, liveCurrentMa, "manual", true
        );
        broadcastStatic(context);
    }

    private static void broadcastStatic(Context context) {
        Intent i = new Intent(ACTION_CHARGE_STATE_UPDATED);
        i.setPackage(context.getPackageName());
        context.sendBroadcast(i);
    }

    private final Runnable liveTicker = new Runnable() {
        @Override
        public void run() {
            boolean hasActive = prefs != null && prefs.getActiveSessionId() > 0;
            if (!liveIsCharging && !hasActive) return;
            refreshLiveElectricalMetrics();
            tickCounter++;
            long activeId = prefs.getActiveSessionId();
            if (activeId > 0 && tickCounter % 5 == 0) {
                long now = System.currentTimeMillis();
                prefs.updateActiveHeartbeat(now, liveLevel, liveTempC, liveWatts, livePlugType);
                db.updateActiveSession(activeId, now, liveLevel, prefs.getActiveMaxTemp(), prefs.getActivePeakWatts(), prefs.getActivePlugType());
            }
            if (tickCounter % 15 == 0) {
                updateMonitorNotification();
            }
            sendStateBroadcast();
            handler.postDelayed(this, 1000L);
        }
    };

    private final BroadcastReceiver powerReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null || intent.getAction() == null) return;
            String action = intent.getAction();
            if (Intent.ACTION_POWER_CONNECTED.equals(action)) {
                readBatteryIntent(registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED)));
                handleChargerConnected(true);
            } else if (Intent.ACTION_POWER_DISCONNECTED.equals(action)) {
                readBatteryIntent(registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED)));
                handleChargerDisconnected();
            } else if (Intent.ACTION_BATTERY_CHANGED.equals(action)) {
                boolean wasCharging = liveIsCharging;
                int prevLevel = liveLevel;
                readBatteryIntent(intent);
                long now = System.currentTimeMillis();

                // 校准两位小数增速
                if (liveLevel != prevLevel) {
                    if (liveIsCharging && liveLevel > stepBaseLevel && stepStartTimeMs > 0) {
                        double dt = (now - stepStartTimeMs) / 1000.0;
                        int delta = liveLevel - stepBaseLevel;
                        if (dt >= 4.0 && dt <= 900.0 && delta > 0) {
                            double sampleRate = dt / delta;
                            observedSecPerPct = observedSecPerPct > 0 ? (observedSecPerPct * 0.55 + sampleRate * 0.45) : sampleRate;
                        }
                    }
                    stepBaseLevel = liveLevel;
                    stepStartTimeMs = now;
                    db.recordBatterySample(now, liveLevel, liveIsCharging, liveTempC, liveVoltageV, liveCurrentMa, "battery", false);
                }

                if (liveIsCharging && !wasCharging) {
                    handleChargerConnected(true);
                } else if (!liveIsCharging && wasCharging) {
                    handleChargerDisconnected();
                } else if (liveIsCharging) {
                    long activeId = prefs.getActiveSessionId();
                    if (activeId > 0) {
                        prefs.updateActiveHeartbeat(now, liveLevel, liveTempC, liveWatts, livePlugType);
                        db.updateActiveSession(activeId, now, liveLevel, prefs.getActiveMaxTemp(), prefs.getActivePeakWatts(), prefs.getActivePlugType());
                    }
                    sendStateBroadcast();
                } else {
                    long disId = prefs.getActiveDischargeId();
                    if (disId > 0) {
                        prefs.updateActiveDischargeTemp(liveTempC);
                        db.updateActiveDischarge(disId, now, liveLevel, prefs.getActiveDischargeMaxTemp());
                    }
                    sendStateBroadcast();
                }
            }
        }
    };

    public static void ensureStarted(Context context) {
        ChargePrefs p = new ChargePrefs(context);
        if (!p.isMonitorEnabled()) return;
        try {
            Intent intent = new Intent(context, ChargingMonitorService.class);
            ContextCompat.startForegroundService(context, intent);
        } catch (Exception ignored) {
        }
    }

    public static void stopService(Context context) {
        try {
            context.stopService(new Intent(context, ChargingMonitorService.class));
        } catch (Exception ignored) {
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        isServiceRunning = true;
        prefs = new ChargePrefs(this);
        db = ChargeDatabaseHelper.getInstance(this);
        batteryManager = (BatteryManager) getSystemService(BATTERY_SERVICE);

        createNotificationChannels();
        startAsForeground();

        Intent sticky = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        readBatteryIntent(sticky);
        stepBaseLevel = liveLevel;
        stepStartTimeMs = System.currentTimeMillis();
        reconcileInitialState();

        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_POWER_CONNECTED);
        filter.addAction(Intent.ACTION_POWER_DISCONNECTED);
        filter.addAction(Intent.ACTION_BATTERY_CHANGED);
        ContextCompat.registerReceiver(this, powerReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED);

        updateMonitorNotification();
        sendStateBroadcast();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (!prefs.isMonitorEnabled()) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (intent != null && intent.getBooleanExtra(EXTRA_FROM_CHARGER, false) && prefs.isAutoOpenEnabled()) {
            readBatteryIntent(registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED)));
            if (liveIsCharging) {
                handleChargerConnected(true);
            }
        }
        updateMonitorNotification();
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        isServiceRunning = false;
        handler.removeCallbacks(liveTicker);
        try {
            unregisterReceiver(powerReceiver);
        } catch (Exception ignored) {
        }
        super.onDestroy();
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void reconcileInitialState() {
        long activeId = prefs.getActiveSessionId();
        long now = System.currentTimeMillis();
        if (liveIsCharging) {
            if (activeId <= 0) {
                handleChargerConnected(false);
            } else {
                startLiveTicker();
            }
        } else {
            if (activeId > 0 && !prefs.isManualSession()) {
                long endMs = prefs.getActiveLastSeen() > 0 ? prefs.getActiveLastSeen() : now;
                db.finishSession(
                        activeId,
                        endMs,
                        prefs.getActiveLastLevel(),
                        prefs.getActiveMaxTemp(),
                        prefs.getActivePeakWatts(),
                        prefs.isIgnoreShortEnabled(),
                        MIN_VALID_DURATION_MS
                );
                prefs.clearActiveSession();
            }
            if (prefs.getActiveDischargeId() <= 0) {
                long dId = db.startDischarge(now, liveLevel, liveTempC);
                prefs.saveActiveDischarge(dId, now, liveLevel, liveTempC);
            }
        }
        db.recordBatterySample(now, liveLevel, liveIsCharging, liveTempC, liveVoltageV, liveCurrentMa, "init", false);
    }

    private void handleChargerConnected(boolean shouldAutoOpen) {
        liveIsCharging = true;
        refreshLiveElectricalMetrics();
        long now = System.currentTimeMillis();

        // 结束当前离电会话
        long disId = prefs.getActiveDischargeId();
        if (disId > 0) {
            db.finishDischarge(disId, now, liveLevel, prefs.getActiveDischargeMaxTemp());
            prefs.clearActiveDischarge();
        }

        long activeId = prefs.getActiveSessionId();
        if (activeId <= 0) {
            // 90 秒内防抖自动续接上次会话
            boolean resumed = false;
            if (prefs.isAntiFlickerEnabled()) {
                ChargeSession last = db.getLastFinishedSession();
                long manualStopDiff = Math.abs(now - prefs.getLastManualStopTime());
                if (last != null && last.endTime > 0 && (now - last.endTime) >= -5000L && (now - last.endTime) <= AUTO_RESUME_GAP_MS && manualStopDiff > 5000L) {
                    db.reopenSessionAsActive(last.id);
                    prefs.saveActiveSession(last.id, last.startTime, last.startLevel, last.plugType, Math.max(last.maxTemp, liveTempC), Math.max(last.peakWatts, liveWatts), false);
                    resumed = true;
                }
            }
            if (!resumed) {
                long newId = db.startSession(now, liveLevel, livePlugType, liveTempC, liveWatts);
                prefs.saveActiveSession(newId, now, liveLevel, livePlugType, liveTempC, liveWatts, false);
            }
        }

        stepBaseLevel = liveLevel;
        stepStartTimeMs = now;
        observedSecPerPct = 0.0;
        db.recordBatterySample(now, liveLevel, true, liveTempC, liveVoltageV, liveCurrentMa, "connect", true);

        startLiveTicker();
        updateMonitorNotification();
        sendStateBroadcast();

        if (shouldAutoOpen && prefs.isAutoOpenEnabled()) {
            autoLaunchDashboard();
        }
    }

    private void handleChargerDisconnected() {
        liveIsCharging = false;
        liveCurrentMa = 0;
        liveWatts = 0f;
        handler.removeCallbacks(liveTicker);

        long now = System.currentTimeMillis();
        prefs.setLastDisconnectTime(now);
        long activeId = prefs.getActiveSessionId();
        if (activeId > 0) {
            db.finishSession(
                    activeId,
                    now,
                    liveLevel,
                    prefs.getActiveMaxTemp(),
                    prefs.getActivePeakWatts(),
                    prefs.isIgnoreShortEnabled(),
                    MIN_VALID_DURATION_MS
            );
            prefs.clearActiveSession();
        }

        // 立刻开始新一轮离电续航记录
        long dId = db.startDischarge(now, liveLevel, liveTempC);
        prefs.saveActiveDischarge(dId, now, liveLevel, liveTempC);
        db.recordBatterySample(now, liveLevel, false, liveTempC, liveVoltageV, 0, "disconnect", true);

        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm != null) nm.cancel(NOTIF_POPUP_ID);

        updateMonitorNotification();
        sendStateBroadcast();
    }

    private void startLiveTicker() {
        handler.removeCallbacks(liveTicker);
        tickCounter = 0;
        handler.postDelayed(liveTicker, 1000L);
    }

    @SuppressWarnings("deprecation")
    private void autoLaunchDashboard() {
        Intent launchIntent = new Intent(this, MainActivity.class);
        launchIntent.addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK
                        | Intent.FLAG_ACTIVITY_SINGLE_TOP
                        | Intent.FLAG_ACTIVITY_CLEAR_TOP
                        | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
        );
        launchIntent.putExtra(EXTRA_FROM_CHARGER, true);

        if (prefs.isWakeOnLockScreenEnabled()) {
            try {
                PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
                if (pm != null && !pm.isInteractive()) {
                    PowerManager.WakeLock wl = pm.newWakeLock(
                            PowerManager.SCREEN_BRIGHT_WAKE_LOCK | PowerManager.ACQUIRE_CAUSES_WAKEUP,
                            "MiChargeTracker:WakeOnCharge"
                    );
                    wl.acquire(3500L);
                }
            } catch (Exception ignored) {
            }
        }

        try {
            startActivity(launchIntent);
        } catch (Exception ignored) {
        }

        try {
            PendingIntent pi = PendingIntent.getActivity(
                    this,
                    2001,
                    launchIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
            );
            Notification popup = new NotificationCompat.Builder(this, CHANNEL_POPUP_ID)
                    .setSmallIcon(R.drawable.ic_bolt_notif)
                    .setContentTitle("已开始充电 · 当前电量 " + liveLevel + "%")
                    .setContentText("正在实时记录充电时长与功率，点击查看")
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setCategory(NotificationCompat.CATEGORY_ALARM)
                    .setAutoCancel(true)
                    .setTimeoutAfter(8000L)
                    .setContentIntent(pi)
                    .setFullScreenIntent(pi, true)
                    .build();
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm != null) {
                nm.notify(NOTIF_POPUP_ID, popup);
            }
        } catch (Exception ignored) {
        }
    }

    public void readBatteryIntent(@Nullable Intent intent) {
        if (intent == null) return;
        int level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        if (level >= 0 && scale > 0) {
            liveLevel = Math.max(0, Math.min(100, (level * 100) / scale));
        }

        int plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0);
        int status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
        liveIsCharging = plugged != 0
                || status == BatteryManager.BATTERY_STATUS_CHARGING
                || (status == BatteryManager.BATTERY_STATUS_FULL && plugged != 0);

        if (plugged == BatteryManager.BATTERY_PLUGGED_AC) {
            livePlugType = "AC";
        } else if (plugged == BatteryManager.BATTERY_PLUGGED_USB) {
            livePlugType = "USB";
        } else if (plugged == BatteryManager.BATTERY_PLUGGED_WIRELESS) {
            livePlugType = "WIRELESS";
        }

        int tempTenths = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0);
        liveTempC = tempTenths / 10.0f;

        int voltageMv = intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0);
        liveVoltageV = voltageMv > 100 ? (voltageMv / 1000.0f) : voltageMv;

        int health = intent.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_GOOD);
        switch (health) {
            case BatteryManager.BATTERY_HEALTH_GOOD: liveHealthLabel = "良好"; break;
            case BatteryManager.BATTERY_HEALTH_OVERHEAT: liveHealthLabel = "偏热预警"; break;
            case BatteryManager.BATTERY_HEALTH_DEAD: liveHealthLabel = "衰减严重"; break;
            case BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE: liveHealthLabel = "电压偏高"; break;
            case BatteryManager.BATTERY_HEALTH_COLD: liveHealthLabel = "温度偏低"; break;
            default: liveHealthLabel = "正常"; break;
        }

        String tech = intent.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY);
        if (tech != null && !tech.isEmpty()) liveTechnology = tech;

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            int cyc = intent.getIntExtra(BatteryManager.EXTRA_CYCLE_COUNT, -1);
            if (cyc >= 0) liveCycleCount = cyc;
        }

        refreshLiveElectricalMetrics();
    }

    private void refreshLiveElectricalMetrics() {
        if (batteryManager == null) return;
        try {
            int chargeCounterUah = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER);
            if (chargeCounterUah > 0) {
                liveChargeCounterMah = chargeCounterUah / 1000;
            }
        } catch (Exception ignored) {
        }

        if (!liveIsCharging) {
            liveCurrentMa = 0;
            liveWatts = 0f;
            return;
        }
        try {
            int rawCurrent = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW);
            int absCurrent = Math.abs(rawCurrent);
            int ma = absCurrent > 25000 ? (absCurrent / 1000) : absCurrent;
            if (ma > 30000) ma = 0;
            liveCurrentMa = ma;
            if (liveVoltageV > 1f && ma > 0) {
                liveWatts = (ma / 1000.0f) * liveVoltageV;
            } else {
                liveWatts = 0f;
            }
        } catch (Exception e) {
            liveCurrentMa = 0;
            liveWatts = 0f;
        }
    }

    private void createNotificationChannels() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm == null) return;

        NotificationChannel monitorCh = new NotificationChannel(
                CHANNEL_MONITOR_ID,
                "充电守卫常驻通知",
                NotificationManager.IMPORTANCE_LOW
        );
        monitorCh.setDescription("保持后台实时感知插线充电，确保一充电立即记录并自动打开");
        monitorCh.setShowBadge(false);
        nm.createNotificationChannel(monitorCh);

        NotificationChannel popupCh = new NotificationChannel(
                CHANNEL_POPUP_ID,
                "开始充电自动提醒",
                NotificationManager.IMPORTANCE_HIGH
        );
        popupCh.setDescription("插入充电器时弹出提醒并唤起充电统计页");
        nm.createNotificationChannel(popupCh);
    }

    private Notification buildMonitorNotification() {
        Intent openIntent = new Intent(this, MainActivity.class);
        openIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent pi = PendingIntent.getActivity(
                this,
                1001,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        ChargeDatabaseHelper.StatsSummary today = db.getSummarySince(ChargeDatabaseHelper.getStartOfTodayMs());
        String title;
        String text;
        if (liveIsCharging || prefs.getActiveSessionId() > 0) {
            long start = prefs.getActiveStartTime();
            long elapsed = start > 0 ? Math.max(0L, System.currentTimeMillis() - start) : 0L;
            title = String.format(Locale.CHINA, "正在充电 %d%% · 已充 %s", liveLevel, ChargeSession.formatDurationCompact(elapsed));
            text = String.format(Locale.CHINA, "今日第 %d 次充电 · 累计 %s", Math.max(1, today.count), ChargeSession.formatDurationCompact(today.totalDurationMs));
        } else {
            title = "晴充记 · 充电自动监听中";
            text = String.format(Locale.CHINA, "今日已充 %d 次 · 累计 %s · 插线自动打开", today.count, ChargeSession.formatDurationCompact(today.totalDurationMs));
        }

        return new NotificationCompat.Builder(this, CHANNEL_MONITOR_ID)
                .setSmallIcon(R.drawable.ic_bolt_notif)
                .setContentTitle(title)
                .setContentText(text)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(pi)
                .build();
    }

    private void startAsForeground() {
        Notification notif = buildMonitorNotification();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIF_MONITOR_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(NOTIF_MONITOR_ID, notif);
        }
    }

    private void updateMonitorNotification() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm != null) {
            nm.notify(NOTIF_MONITOR_ID, buildMonitorNotification());
        }
    }

    private void sendStateBroadcast() {
        Intent intent = new Intent(ACTION_CHARGE_STATE_UPDATED);
        intent.setPackage(getPackageName());
        sendBroadcast(intent);
    }
}
