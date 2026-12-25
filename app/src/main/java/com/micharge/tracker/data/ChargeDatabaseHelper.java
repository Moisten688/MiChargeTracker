package com.micharge.tracker.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class ChargeDatabaseHelper extends SQLiteOpenHelper {

    private static final String DB_NAME = "mi_charge_tracker.db";
    private static final int DB_VERSION = 1;
    private static final String TABLE_SESSIONS = "charge_sessions";

    private static ChargeDatabaseHelper instance;

    public static synchronized ChargeDatabaseHelper getInstance(Context context) {
        if (instance == null) {
            instance = new ChargeDatabaseHelper(context.getApplicationContext());
        }
        return instance;
    }

    private ChargeDatabaseHelper(Context context) {
        super(context, DB_NAME, null, DB_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE " + TABLE_SESSIONS + " ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "start_time INTEGER NOT NULL, "
                + "end_time INTEGER NOT NULL DEFAULT 0, "
                + "duration_ms INTEGER NOT NULL DEFAULT 0, "
                + "start_level INTEGER NOT NULL DEFAULT 0, "
                + "end_level INTEGER NOT NULL DEFAULT 0, "
                + "plug_type TEXT NOT NULL DEFAULT 'AC', "
                + "max_temp REAL NOT NULL DEFAULT 0, "
                + "peak_watts REAL NOT NULL DEFAULT 0, "
                + "reached_full INTEGER NOT NULL DEFAULT 0, "
                + "is_active INTEGER NOT NULL DEFAULT 0"
                + ")");
        db.execSQL("CREATE INDEX idx_charge_start ON " + TABLE_SESSIONS + "(start_time DESC)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        // Future migrations
    }

    public synchronized long startSession(long startTime, int startLevel, String plugType, float temp, float watts) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("start_time", startTime);
        cv.put("end_time", 0L);
        cv.put("duration_ms", 0L);
        cv.put("start_level", startLevel);
        cv.put("end_level", startLevel);
        cv.put("plug_type", plugType == null ? "AC" : plugType);
        cv.put("max_temp", temp);
        cv.put("peak_watts", watts);
        cv.put("reached_full", startLevel >= 100 ? 1 : 0);
        cv.put("is_active", 1);
        return db.insert(TABLE_SESSIONS, null, cv);
    }

    public synchronized void updateActiveSession(long id, long nowMs, int level, float maxTemp, float peakWatts, String plugType) {
        if (id <= 0) return;
        SQLiteDatabase db = getWritableDatabase();
        long start = getSessionStartTime(db, id);
        long dur = start > 0 ? Math.max(0L, nowMs - start) : 0L;
        ContentValues cv = new ContentValues();
        cv.put("duration_ms", dur);
        cv.put("end_level", level);
        cv.put("max_temp", maxTemp);
        cv.put("peak_watts", peakWatts);
        if (plugType != null && !"UNKNOWN".equals(plugType)) {
            cv.put("plug_type", plugType);
        }
        if (level >= 100) {
            cv.put("reached_full", 1);
        }
        db.update(TABLE_SESSIONS, cv, "id = ?", new String[]{String.valueOf(id)});
    }

    public synchronized void finishSession(long id, long endTime, int endLevel, float maxTemp, float peakWatts, boolean deleteIfShort, long minDurationMs) {
        if (id <= 0) return;
        SQLiteDatabase db = getWritableDatabase();
        long start = getSessionStartTime(db, id);
        long dur = start > 0 ? Math.max(0L, endTime - start) : 0L;
        if (deleteIfShort && dur < minDurationMs) {
            db.delete(TABLE_SESSIONS, "id = ?", new String[]{String.valueOf(id)});
            return;
        }
        ContentValues cv = new ContentValues();
        cv.put("end_time", endTime);
        cv.put("duration_ms", dur);
        cv.put("end_level", endLevel);
        cv.put("max_temp", maxTemp);
        cv.put("peak_watts", peakWatts);
        if (endLevel >= 100) {
            cv.put("reached_full", 1);
        }
        cv.put("is_active", 0);
        db.update(TABLE_SESSIONS, cv, "id = ?", new String[]{String.valueOf(id)});
    }

    public synchronized void deleteSession(long id) {
        getWritableDatabase().delete(TABLE_SESSIONS, "id = ?", new String[]{String.valueOf(id)});
    }

    public synchronized void clearAllCompleted() {
        getWritableDatabase().delete(TABLE_SESSIONS, "is_active = 0", null);
    }

    private long getSessionStartTime(SQLiteDatabase db, long id) {
        try (Cursor c = db.rawQuery("SELECT start_time FROM " + TABLE_SESSIONS + " WHERE id = ?", new String[]{String.valueOf(id)})) {
            if (c.moveToFirst()) return c.getLong(0);
        }
        return 0L;
    }

    public synchronized List<ChargeSession> getSessionsSince(long sinceTimeMs) {
        List<ChargeSession> list = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        String selection = sinceTimeMs > 0 ? "start_time >= ?" : null;
        String[] args = sinceTimeMs > 0 ? new String[]{String.valueOf(sinceTimeMs)} : null;
        try (Cursor c = db.query(TABLE_SESSIONS, null, selection, args, null, null, "start_time DESC")) {
            while (c.moveToNext()) {
                list.add(fromCursor(c));
            }
        }
        return list;
    }

    public synchronized ChargeSession getLastFinishedSession() {
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor c = db.query(TABLE_SESSIONS, null, "is_active = 0", null, null, null, "start_time DESC", "1")) {
            if (c.moveToFirst()) return fromCursor(c);
        }
        return null;
    }

    private ChargeSession fromCursor(Cursor c) {
        ChargeSession s = new ChargeSession();
        s.id = c.getLong(c.getColumnIndexOrThrow("id"));
        s.startTime = c.getLong(c.getColumnIndexOrThrow("start_time"));
        s.endTime = c.getLong(c.getColumnIndexOrThrow("end_time"));
        s.durationMs = c.getLong(c.getColumnIndexOrThrow("duration_ms"));
        s.startLevel = c.getInt(c.getColumnIndexOrThrow("start_level"));
        s.endLevel = c.getInt(c.getColumnIndexOrThrow("end_level"));
        s.plugType = c.getString(c.getColumnIndexOrThrow("plug_type"));
        s.maxTemp = c.getFloat(c.getColumnIndexOrThrow("max_temp"));
        s.peakWatts = c.getFloat(c.getColumnIndexOrThrow("peak_watts"));
        s.reachedFull = c.getInt(c.getColumnIndexOrThrow("reached_full")) == 1;
        s.isActive = c.getInt(c.getColumnIndexOrThrow("is_active")) == 1;
        if (s.isActive) {
            s.durationMs = Math.max(s.durationMs, System.currentTimeMillis() - s.startTime);
        }
        return s;
    }

    public static class StatsSummary {
        public int count;
        public long totalDurationMs;
        public long avgDurationMs;
        public long maxDurationMs;
        public int totalChargedPercent;
    }

    public StatsSummary getSummarySince(long sinceTimeMs) {
        List<ChargeSession> list = getSessionsSince(sinceTimeMs);
        StatsSummary sum = new StatsSummary();
        sum.count = list.size();
        for (ChargeSession s : list) {
            sum.totalDurationMs += s.durationMs;
            if (s.durationMs > sum.maxDurationMs) {
                sum.maxDurationMs = s.durationMs;
            }
            sum.totalChargedPercent += s.getChargedPercent();
        }
        sum.avgDurationMs = sum.count > 0 ? sum.totalDurationMs / sum.count : 0L;
        return sum;
    }

    public static class DailyStat {
        public String label;
        public String dayKey;
        public int count;
        public long durationMs;
    }

    public List<DailyStat> getDailyStats(int daysCount) {
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        cal.add(Calendar.DAY_OF_YEAR, -(daysCount - 1));
        long startBoundary = cal.getTimeInMillis();

        SimpleDateFormat keyFmt = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        SimpleDateFormat labelFmt = new SimpleDateFormat(daysCount <= 7 ? "M/d" : "d", Locale.CHINA);

        Map<String, DailyStat> map = new LinkedHashMap<>();
        for (int i = 0; i < daysCount; i++) {
            Date d = cal.getTime();
            DailyStat ds = new DailyStat();
            ds.dayKey = keyFmt.format(d);
            ds.label = labelFmt.format(d);
            map.put(ds.dayKey, ds);
            cal.add(Calendar.DAY_OF_YEAR, 1);
        }

        List<ChargeSession> sessions = getSessionsSince(startBoundary);
        for (ChargeSession s : sessions) {
            String key = keyFmt.format(new Date(s.startTime));
            DailyStat ds = map.get(key);
            if (ds != null) {
                ds.count += 1;
                ds.durationMs += s.durationMs;
            }
        }
        return new ArrayList<>(map.values());
    }

    public static long getStartOfTodayMs() {
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        return cal.getTimeInMillis();
    }

    public static long getStartOfWeekMs() {
        Calendar cal = Calendar.getInstance();
        int dow = cal.get(Calendar.DAY_OF_WEEK);
        int diffToMon = (dow == Calendar.SUNDAY) ? -6 : (Calendar.MONDAY - dow);
        cal.add(Calendar.DAY_OF_YEAR, diffToMon);
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        return cal.getTimeInMillis();
    }

    public static long getStartOfMonthMs() {
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.DAY_OF_MONTH, 1);
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        return cal.getTimeInMillis();
    }

    public String exportCsv() {
        List<ChargeSession> all = getSessionsSince(0L);
        SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA);
        StringBuilder sb = new StringBuilder();
        // UTF-8 BOM 确保 Excel 打开不乱码
        sb.append('\uFEFF');
        sb.append("开始时间,结束时间,充电时长(分钟),起始电量(%),结束电量(%),充入电量(%),充电方式,最高温度(°C),峰值估算功率(W)\r\n");
        for (ChargeSession s : all) {
            String startStr = fmt.format(new Date(s.startTime));
            String endStr = s.isActive ? "充电中" : fmt.format(new Date(s.endTime));
            double mins = s.durationMs / 60000.0;
            sb.append(startStr).append(',')
                    .append(endStr).append(',')
                    .append(String.format(Locale.US, "%.1f", mins)).append(',')
                    .append(s.startLevel).append(',')
                    .append(s.endLevel).append(',')
                    .append(s.getChargedPercent()).append(',')
                    .append(s.getPlugLabel()).append(',')
                    .append(String.format(Locale.US, "%.1f", s.maxTemp)).append(',')
                    .append(String.format(Locale.US, "%.1f", s.peakWatts)).append("\r\n");
        }
        return sb.toString();
    }
}
