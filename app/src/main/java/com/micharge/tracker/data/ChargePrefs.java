package com.micharge.tracker.data;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;

public class ChargePrefs {
    private static final String PREF_NAME = "mi_charge_prefs";

    private static final String KEY_AUTO_OPEN = "auto_open_on_charge";
    private static final String KEY_WAKE_LOCKSCREEN = "wake_on_lockscreen";
    private static final String KEY_IGNORE_SHORT = "ignore_short_5s";
    private static final String KEY_MONITOR_ENABLED = "monitor_enabled";
    private static final String KEY_ANTI_FLICKER = "anti_flicker_merge";

    private static final String KEY_DEVICE_NAME = "custom_device_name";
    private static final String KEY_DESIGN_CAPACITY_MAH = "design_capacity_mah";
    private static final String KEY_LIQUID_STYLE = "battery_liquid_style"; // iceBlue | rubyRed | emerald | mercury
    private static final String KEY_WALLPAPER_INDEX = "selected_wallpaper_index";

    private static final String KEY_ACTIVE_ID = "active_session_id";
    private static final String KEY_ACTIVE_START_TIME = "active_start_time";
    private static final String KEY_ACTIVE_START_LEVEL = "active_start_level";
    private static final String KEY_ACTIVE_PLUG = "active_plug_type";
    private static final String KEY_ACTIVE_MAX_TEMP = "active_max_temp";
    private static final String KEY_ACTIVE_PEAK_WATTS = "active_peak_watts";
    private static final String KEY_ACTIVE_LAST_SEEN = "active_last_seen";
    private static final String KEY_ACTIVE_LAST_LEVEL = "active_last_level";
    private static final String KEY_LAST_DISCONNECT = "last_disconnect_time";
    private static final String KEY_LAST_MANUAL_STOP = "last_manual_stop_time";
    private static final String KEY_IS_MANUAL_SESSION = "is_manual_session";

    private static final String KEY_ACTIVE_DISCHARGE_ID = "active_discharge_id";
    private static final String KEY_ACTIVE_DISCHARGE_START = "active_discharge_start";
    private static final String KEY_ACTIVE_DISCHARGE_LEVEL = "active_discharge_level";
    private static final String KEY_ACTIVE_DISCHARGE_MAX_TEMP = "active_discharge_max_temp";

    private final SharedPreferences prefs;

    public ChargePrefs(Context context) {
        this.prefs = context.getApplicationContext().getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public boolean isAutoOpenEnabled() { return prefs.getBoolean(KEY_AUTO_OPEN, true); }
    public void setAutoOpenEnabled(boolean enabled) { prefs.edit().putBoolean(KEY_AUTO_OPEN, enabled).apply(); }

    public boolean isWakeOnLockScreenEnabled() { return prefs.getBoolean(KEY_WAKE_LOCKSCREEN, true); }
    public void setWakeOnLockScreenEnabled(boolean enabled) { prefs.edit().putBoolean(KEY_WAKE_LOCKSCREEN, enabled).apply(); }

    public boolean isIgnoreShortEnabled() { return prefs.getBoolean(KEY_IGNORE_SHORT, false); }
    public void setIgnoreShortEnabled(boolean enabled) { prefs.edit().putBoolean(KEY_IGNORE_SHORT, enabled).apply(); }

    public boolean isMonitorEnabled() { return prefs.getBoolean(KEY_MONITOR_ENABLED, true); }
    public void setMonitorEnabled(boolean enabled) { prefs.edit().putBoolean(KEY_MONITOR_ENABLED, enabled).apply(); }

    public boolean isAntiFlickerEnabled() { return prefs.getBoolean(KEY_ANTI_FLICKER, true); }
    public void setAntiFlickerEnabled(boolean enabled) { prefs.edit().putBoolean(KEY_ANTI_FLICKER, enabled).apply(); }

    public String getDisplayDeviceName() {
        String custom = prefs.getString(KEY_DEVICE_NAME, null);
        if (custom != null && !custom.trim().isEmpty()) {
            return custom.trim();
        }
        String brand = Build.BRAND != null ? Build.BRAND.trim() : "";
        String model = Build.MODEL != null ? Build.MODEL.trim() : "";
        if (!model.isEmpty()) {
            if (!brand.isEmpty() && !model.toLowerCase().startsWith(brand.toLowerCase())) {
                String niceBrand = brand.substring(0, 1).toUpperCase() + brand.substring(1);
                return niceBrand + " " + model;
            }
            return model;
        }
        return "我的安卓手机";
    }

    public void setCustomDeviceName(String name) {
        if (name == null || name.trim().isEmpty()) {
            prefs.edit().remove(KEY_DEVICE_NAME).apply();
        } else {
            prefs.edit().putString(KEY_DEVICE_NAME, name.trim()).apply();
        }
    }

    public int getDesignCapacityMah() {
        return prefs.getInt(KEY_DESIGN_CAPACITY_MAH, 5000);
    }

    public void setDesignCapacityMah(int mah) {
        int clamped = Math.max(2000, Math.min(12000, mah));
        prefs.edit().putInt(KEY_DESIGN_CAPACITY_MAH, clamped).apply();
    }

    public String getBatteryLiquidStyle() {
        return prefs.getString(KEY_LIQUID_STYLE, "iceBlue");
    }

    public void setBatteryLiquidStyle(String style) {
        prefs.edit().putString(KEY_LIQUID_STYLE, style == null ? "iceBlue" : style).apply();
    }

    public int getWallpaperIndex() {
        int idx = prefs.getInt(KEY_WALLPAPER_INDEX, 0);
        return Math.max(0, Math.min(3, idx));
    }

    public void setWallpaperIndex(int index) {
        int safe = ((index % 4) + 4) % 4;
        prefs.edit().putInt(KEY_WALLPAPER_INDEX, safe).apply();
    }

    public long getActiveSessionId() { return prefs.getLong(KEY_ACTIVE_ID, -1L); }
    public long getActiveStartTime() { return prefs.getLong(KEY_ACTIVE_START_TIME, 0L); }
    public int getActiveStartLevel() { return prefs.getInt(KEY_ACTIVE_START_LEVEL, 0); }
    public String getActivePlugType() { return prefs.getString(KEY_ACTIVE_PLUG, "AC"); }
    public float getActiveMaxTemp() { return prefs.getFloat(KEY_ACTIVE_MAX_TEMP, 0f); }
    public float getActivePeakWatts() { return prefs.getFloat(KEY_ACTIVE_PEAK_WATTS, 0f); }
    public long getActiveLastSeen() { return prefs.getLong(KEY_ACTIVE_LAST_SEEN, 0L); }
    public int getActiveLastLevel() { return prefs.getInt(KEY_ACTIVE_LAST_LEVEL, 0); }
    public long getLastDisconnectTime() { return prefs.getLong(KEY_LAST_DISCONNECT, 0L); }
    public long getLastManualStopTime() { return prefs.getLong(KEY_LAST_MANUAL_STOP, 0L); }
    public boolean isManualSession() { return prefs.getBoolean(KEY_IS_MANUAL_SESSION, false); }

    public void setLastDisconnectTime(long timeMs) { prefs.edit().putLong(KEY_LAST_DISCONNECT, timeMs).apply(); }
    public void setLastManualStopTime(long timeMs) { prefs.edit().putLong(KEY_LAST_MANUAL_STOP, timeMs).apply(); }
    public void setActivePlugType(String plugType) {
        if (plugType != null) prefs.edit().putString(KEY_ACTIVE_PLUG, plugType).apply();
    }

    public void saveActiveSession(long id, long startTime, int startLevel, String plugType, float temp, float watts, boolean manual) {
        prefs.edit()
                .putLong(KEY_ACTIVE_ID, id)
                .putLong(KEY_ACTIVE_START_TIME, startTime)
                .putInt(KEY_ACTIVE_START_LEVEL, startLevel)
                .putString(KEY_ACTIVE_PLUG, plugType == null ? "AC" : plugType)
                .putFloat(KEY_ACTIVE_MAX_TEMP, temp)
                .putFloat(KEY_ACTIVE_PEAK_WATTS, watts)
                .putLong(KEY_ACTIVE_LAST_SEEN, startTime)
                .putInt(KEY_ACTIVE_LAST_LEVEL, startLevel)
                .putBoolean(KEY_IS_MANUAL_SESSION, manual)
                .apply();
    }

    public void updateActiveHeartbeat(long nowMs, int level, float temp, float watts, String plugType) {
        float maxT = Math.max(getActiveMaxTemp(), temp);
        float maxW = Math.max(getActivePeakWatts(), watts);
        SharedPreferences.Editor ed = prefs.edit()
                .putLong(KEY_ACTIVE_LAST_SEEN, nowMs)
                .putInt(KEY_ACTIVE_LAST_LEVEL, level)
                .putFloat(KEY_ACTIVE_MAX_TEMP, maxT)
                .putFloat(KEY_ACTIVE_PEAK_WATTS, maxW);
        if (plugType != null && !"UNKNOWN".equals(plugType) && !isManualSession()) {
            ed.putString(KEY_ACTIVE_PLUG, plugType);
        }
        ed.apply();
    }

    public void clearActiveSession() {
        prefs.edit()
                .remove(KEY_ACTIVE_ID)
                .remove(KEY_ACTIVE_START_TIME)
                .remove(KEY_ACTIVE_START_LEVEL)
                .remove(KEY_ACTIVE_PLUG)
                .remove(KEY_ACTIVE_MAX_TEMP)
                .remove(KEY_ACTIVE_PEAK_WATTS)
                .remove(KEY_ACTIVE_LAST_SEEN)
                .remove(KEY_ACTIVE_LAST_LEVEL)
                .remove(KEY_IS_MANUAL_SESSION)
                .apply();
    }

    // Active discharge tracking
    public long getActiveDischargeId() { return prefs.getLong(KEY_ACTIVE_DISCHARGE_ID, -1L); }
    public long getActiveDischargeStartTime() { return prefs.getLong(KEY_ACTIVE_DISCHARGE_START, 0L); }
    public int getActiveDischargeStartLevel() { return prefs.getInt(KEY_ACTIVE_DISCHARGE_LEVEL, 0); }
    public float getActiveDischargeMaxTemp() { return prefs.getFloat(KEY_ACTIVE_DISCHARGE_MAX_TEMP, 0f); }

    public void saveActiveDischarge(long id, long startTime, int startLevel, float temp) {
        prefs.edit()
                .putLong(KEY_ACTIVE_DISCHARGE_ID, id)
                .putLong(KEY_ACTIVE_DISCHARGE_START, startTime)
                .putInt(KEY_ACTIVE_DISCHARGE_LEVEL, startLevel)
                .putFloat(KEY_ACTIVE_DISCHARGE_MAX_TEMP, temp)
                .apply();
    }

    public void updateActiveDischargeTemp(float temp) {
        float maxT = Math.max(getActiveDischargeMaxTemp(), temp);
        prefs.edit().putFloat(KEY_ACTIVE_DISCHARGE_MAX_TEMP, maxT).apply();
    }

    public void clearActiveDischarge() {
        prefs.edit()
                .remove(KEY_ACTIVE_DISCHARGE_ID)
                .remove(KEY_ACTIVE_DISCHARGE_START)
                .remove(KEY_ACTIVE_DISCHARGE_LEVEL)
                .remove(KEY_ACTIVE_DISCHARGE_MAX_TEMP)
                .apply();
    }
}
