package com.micharge.tracker.data;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class ChargeSession {
    public long id;
    public long startTime;
    public long endTime;
    public long durationMs;
    public int startLevel;
    public int endLevel;
    public String plugType; // AC | USB | WIRELESS | UNKNOWN
    public float maxTemp;
    public float peakWatts;
    public boolean reachedFull;
    public boolean isActive;

    public int getChargedPercent() {
        return Math.max(0, endLevel - startLevel);
    }

    public String getPlugLabel() {
        if ("AC".equals(plugType)) return "充电器";
        if ("USB".equals(plugType)) return "USB";
        if ("WIRELESS".equals(plugType)) return "无线充";
        return "充电";
    }

    public String getDateTimeRangeText() {
        SimpleDateFormat dayFmt = new SimpleDateFormat("MM月dd日 HH:mm", Locale.CHINA);
        SimpleDateFormat timeFmt = new SimpleDateFormat("HH:mm", Locale.CHINA);
        String startStr = dayFmt.format(new Date(startTime));
        if (isActive || endTime <= 0) {
            return startStr + " ~ 充电中";
        }
        return startStr + " ~ " + timeFmt.format(new Date(endTime));
    }

    public static String formatDurationLong(long ms) {
        if (ms <= 0) return "0 分钟";
        long totalSec = ms / 1000;
        long hours = totalSec / 3600;
        long mins = (totalSec % 3600) / 60;
        long secs = totalSec % 60;
        if (hours > 0) {
            return String.format(Locale.CHINA, "%d小时%d分", hours, mins);
        }
        if (mins > 0) {
            return String.format(Locale.CHINA, "%d分%d秒", mins, secs);
        }
        return String.format(Locale.CHINA, "%d秒", secs);
    }

    public static String formatDurationCompact(long ms) {
        if (ms <= 0) return "0分";
        long totalMin = ms / 60000;
        if (totalMin == 0) {
            long sec = ms / 1000;
            return sec + "秒";
        }
        long hours = totalMin / 60;
        long mins = totalMin % 60;
        if (hours > 0) {
            return mins > 0 ? (hours + "h" + mins + "m") : (hours + "小时");
        }
        return mins + "分";
    }

    public static String formatClockTimer(long ms) {
        long totalSec = Math.max(0, ms / 1000);
        long h = totalSec / 3600;
        long m = (totalSec % 3600) / 60;
        long s = totalSec % 60;
        return String.format(Locale.US, "%02d:%02d:%02d", h, m, s);
    }
}
