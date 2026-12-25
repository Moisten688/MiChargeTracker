package com.micharge.tracker.data;

import android.content.Context;
import android.content.SharedPreferences;

public class ChargePrefs {
    private static final String PREF_NAME = "mi_charge_prefs";

    private static final String KEY_AUTO_OPEN = "auto_open_on_charge";
    private static final String KEY_WAKE_LOCKSCREEN = "wake_on_lockscreen";
    private static final String KEY_IGNORE_SHORT = "ignore_short_5s";
    private static final String KEY_MONITOR_ENABLED = "monitor_enabled";

    private static final String KEY_ACTIVE_ID = "active_session_id";
    private static final String KEY_ACTIVE_START_TIME = "active_start_time";
    private static final String KEY_ACTIVE_START_LEVEL = "active_start_level";
    private static final String KEY_ACTIVE_PLUG = "active_plug_type";
    private static final String KEY_ACTIVE_MAX_TEMP = "active_max_temp";
    private static final String KEY_ACTIVE_PEAK_WATTS = "active_peak_watts";
    private static final String KEY_ACTIVE_LAST_SEEN = "active_last_seen";
    private static final String KEY_ACTIVE_LAST_LEVEL = "active_last_level";
    private static final String KEY_LAST_DISCONNECT = "last_disconnect_time";

    private final SharedPreferences prefs;

    public ChargePrefs(Context context) {
        this.prefs = context.getApplicationContext().getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public boolean isAutoOpenEnabled() {
        return prefs.getBoolean(KEY_AUTO_OPEN, true);
    }

    public void setAutoOpenEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_AUTO_OPEN, enabled).apply();
    }

    public boolean isWakeOnLockScreenEnabled() {
        return prefs.getBoolean(KEY_WAKE_LOCKSCREEN, true);
    }

    public void setWakeOnLockScreenEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_WAKE_LOCKSCREEN, enabled).apply();
    }

    public boolean isIgnoreShortEnabled() {
        return prefs.getBoolean(KEY_IGNORE_SHORT, false);
    }

    public void setIgnoreShortEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_IGNORE_SHORT, enabled).apply();
    }

    public boolean isMonitorEnabled() {
        return prefs.getBoolean(KEY_MONITOR_ENABLED, true);
    }

    public void setMonitorEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_MONITOR_ENABLED, enabled).apply();
    }

    public long getActiveSessionId() {
        return prefs.getLong(KEY_ACTIVE_ID, -1L);
    }

    public long getActiveStartTime() {
        return prefs.getLong(KEY_ACTIVE_START_TIME, 0L);
    }

    public int getActiveStartLevel() {
        return prefs.getInt(KEY_ACTIVE_START_LEVEL, 0);
    }

    public String getActivePlugType() {
        return prefs.getString(KEY_ACTIVE_PLUG, "AC");
    }

    public float getActiveMaxTemp() {
        return prefs.getFloat(KEY_ACTIVE_MAX_TEMP, 0f);
    }

    public float getActivePeakWatts() {
        return prefs.getFloat(KEY_ACTIVE_PEAK_WATTS, 0f);
    }

    public long getActiveLastSeen() {
        return prefs.getLong(KEY_ACTIVE_LAST_SEEN, 0L);
    }

    public int getActiveLastLevel() {
        return prefs.getInt(KEY_ACTIVE_LAST_LEVEL, 0);
    }

    public long getLastDisconnectTime() {
        return prefs.getLong(KEY_LAST_DISCONNECT, 0L);
    }

    public void setLastDisconnectTime(long timeMs) {
        prefs.edit().putLong(KEY_LAST_DISCONNECT, timeMs).apply();
    }

    public void saveActiveSession(long id, long startTime, int startLevel, String plugType, float temp, float watts) {
        prefs.edit()
                .putLong(KEY_ACTIVE_ID, id)
                .putLong(KEY_ACTIVE_START_TIME, startTime)
                .putInt(KEY_ACTIVE_START_LEVEL, startLevel)
                .putString(KEY_ACTIVE_PLUG, plugType)
                .putFloat(KEY_ACTIVE_MAX_TEMP, temp)
                .putFloat(KEY_ACTIVE_PEAK_WATTS, watts)
                .putLong(KEY_ACTIVE_LAST_SEEN, startTime)
                .putInt(KEY_ACTIVE_LAST_LEVEL, startLevel)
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
        if (plugType != null && !"UNKNOWN".equals(plugType)) {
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
                .apply();
    }
}
