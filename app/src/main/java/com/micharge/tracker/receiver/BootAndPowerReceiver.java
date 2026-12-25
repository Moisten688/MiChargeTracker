package com.micharge.tracker.receiver;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import androidx.core.content.ContextCompat;

import com.micharge.tracker.data.ChargePrefs;
import com.micharge.tracker.service.ChargingMonitorService;

/**
 * 开机自启 / 更新恢复 / 充电连接唤醒常驻监听服务
 */
public class BootAndPowerReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || intent.getAction() == null) return;
        ChargePrefs prefs = new ChargePrefs(context);
        if (!prefs.isMonitorEnabled()) return;
        try {
            Intent svc = new Intent(context, ChargingMonitorService.class);
            if (Intent.ACTION_POWER_CONNECTED.equals(intent.getAction())) {
                svc.putExtra(ChargingMonitorService.EXTRA_FROM_CHARGER, true);
            }
            ContextCompat.startForegroundService(context, svc);
        } catch (Exception ignored) {
        }
    }
}
