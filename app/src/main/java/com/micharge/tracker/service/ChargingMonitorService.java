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
 * 轻量级常驻充电监听服务
 * 插上充电线立即记录开始时间、电量、功率与温度，并在启用「一充电就自动打开」时自动弹出主界面。
 */
public class ChargingMonitorService extends Service {

    public static final String ACTION_CHARGE_STATE_UPDATED = "com.micharge.tracker.ACTION_CHARGE_STATE_UPDATED";
    public static final String EXTRA_FROM_CHARGER = "extra_from_charger";

    private static final String CHANNEL_MONITOR_ID = "charge_monitor_channel";
    private static final String CHANNEL_POPUP_ID = "charge_popup_channel";
    private static final int NOTIF_MONITOR_ID = 1001;
    private static final int NOTIF_POPUP_ID = 1002;
    private static final long MIN_VALID_DURATION_MS = 5000L;

    public static volatile boolean isServiceRunning = false;

    // 实时快照，供主界面毫秒级读取
    public static volatile boolean liveIsCharging = false;
    public static volatile int liveLevel = 0;
    public static volatile float liveTempC = 0f;
    public static volatile float liveVoltageV = 0f;
    public static volatile int liveCurrentMa = 0;
    public static volatile float liveWatts = 0f;
    public static volatile String livePlugType = "UNKNOWN";

    private ChargePrefs prefs;
    private ChargeDatabaseHelper db;
    private BatteryManager batteryManager;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private int tickCounter = 0;

    private final Runnable liveTicker = new Runnable() {
        @Override
        public void run() {
            if (!liveIsCharging) return;
            refreshLiveElectricalMetrics();
            tickCounter++;
            long activeId = prefs.getActiveSessionId();
            if (activeId > 0 && tickCounter % 5 == 0) {
                long now = System.currentTimeMillis();
                prefs.updateActiveHeartbeat(now, liveLevel, liveTempC, liveWatts, livePlugType);
                db.updateActiveSession(activeId, now, liveLevel, prefs.getActiveMaxTemp(), prefs.getActivePeakWatts(), livePlugType);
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
                readBatteryIntent(intent);
                if (liveIsCharging && !wasCharging) {
                    handleChargerConnected(true);
                } else if (!liveIsCharging && wasCharging) {
                    handleChargerDisconnected();
                } else if (liveIsCharging) {
                    long activeId = prefs.getActiveSessionId();
                    if (activeId > 0) {
                        long now = System.currentTimeMillis();
                        prefs.updateActiveHeartbeat(now, liveLevel, liveTempC, liveWatts, livePlugType);
                        db.updateActiveSession(activeId, now, liveLevel, prefs.getActiveMaxTemp(), prefs.getActivePeakWatts(), livePlugType);
                    }
                    sendStateBroadcast();
                } else {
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

        // 读取当前实时电池状态，自动修复上次异常退出未结束的会话
        Intent sticky = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        readBatteryIntent(sticky);
        reconcileInitialState();

        // 动态注册充电连接、断开、电量变化广播（Android 8+ 唯一实时秒响方式）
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
        if (liveIsCharging) {
            if (activeId <= 0) {
                handleChargerConnected(false);
            } else {
                startLiveTicker();
            }
        } else {
            if (activeId > 0) {
                long endMs = prefs.getActiveLastSeen() > 0 ? prefs.getActiveLastSeen() : System.currentTimeMillis();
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
        }
    }

    private void handleChargerConnected(boolean shouldAutoOpen) {
        liveIsCharging = true;
        refreshLiveElectricalMetrics();
        long now = System.currentTimeMillis();
        long activeId = prefs.getActiveSessionId();

        if (activeId <= 0) {
            long newId = db.startSession(now, liveLevel, livePlugType, liveTempC, liveWatts);
            prefs.saveActiveSession(newId, now, liveLevel, livePlugType, liveTempC, liveWatts);
        }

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

        // 取消临时弹出通知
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

    /**
     * 核心：一插上充电线立刻自动打开 App（适配锁屏亮屏 + 小米后台弹出 + 兜底全屏通知）
     */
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

        // 若开启了锁屏亮屏，唤醒屏幕 3.5 秒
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

        // 同时发送一条高优先级提醒（若用户未授予小米「后台弹出界面」，点横幅也可 1 秒进入）
        try {
            PendingIntent pi = PendingIntent.getActivity(
                    this,
                    2001,
                    launchIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
            );
            Notification popup = new NotificationCompat.Builder(this, CHANNEL_POPUP_ID)
                    .setSmallIcon(R.drawable.ic_bolt_notif)
                    .setContentTitle("⚡ 已开始充电 · 当前电量 " + liveLevel + "%")
                    .setContentText("正在统计本次充电时长与功率，点击查看详情")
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

    private void readBatteryIntent(@Nullable Intent intent) {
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
        } else if (!liveIsCharging) {
            livePlugType = "UNKNOWN";
        }

        int tempTenths = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0);
        liveTempC = tempTenths / 10.0f;

        int voltageMv = intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0);
        liveVoltageV = voltageMv > 100 ? (voltageMv / 1000.0f) : voltageMv;

        refreshLiveElectricalMetrics();
    }

    private void refreshLiveElectricalMetrics() {
        if (!liveIsCharging || batteryManager == null) {
            liveCurrentMa = 0;
            liveWatts = 0f;
            return;
        }
        try {
            int rawCurrent = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW);
            int absCurrent = Math.abs(rawCurrent);
            // 兼容不同小米机型单位（微安 µA 或 毫安 mA）
            int ma = absCurrent > 25000 ? (absCurrent / 1000) : absCurrent;
            if (ma > 30000) ma = 0; // 过滤异常哨兵值 (Integer.MIN_VALUE)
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
        if (liveIsCharging) {
            long start = prefs.getActiveStartTime();
            long elapsed = start > 0 ? Math.max(0L, System.currentTimeMillis() - start) : 0L;
            title = String.format(Locale.CHINA, "⚡ 正在充电 %d%% · 已充 %s", liveLevel, ChargeSession.formatDurationCompact(elapsed));
            text = String.format(Locale.CHINA, "今日第 %d 次充电 · 今日累计 %s", Math.max(1, today.count), ChargeSession.formatDurationCompact(today.totalDurationMs));
        } else {
            title = "米充记 · 充电自动监听中";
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
