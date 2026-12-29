package com.micharge.tracker.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class ChargeDatabaseHelper extends SQLiteOpenHelper {

    private static final String DB_NAME = "mi_charge_tracker.db";
    private static final int DB_VERSION = 2;
    private static final String TABLE_SESSIONS = "charge_sessions";
    private static final String TABLE_SAMPLES = "battery_samples";
    private static final String TABLE_DISCHARGES = "discharge_sessions";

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
        createV2Tables(db);
    }

    private void createV2Tables(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE_SAMPLES + " ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "timestamp INTEGER NOT NULL, "
                + "level INTEGER NOT NULL, "
                + "is_charging INTEGER NOT NULL DEFAULT 0, "
                + "temp_c REAL NOT NULL DEFAULT 0, "
                + "voltage_v REAL NOT NULL DEFAULT 0, "
                + "current_ma INTEGER NOT NULL DEFAULT 0, "
                + "source TEXT NOT NULL DEFAULT 'auto'"
                + ")");
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_samples_ts ON " + TABLE_SAMPLES + "(timestamp DESC)");

        db.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE_DISCHARGES + " ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "start_time INTEGER NOT NULL, "
                + "end_time INTEGER NOT NULL DEFAULT 0, "
                + "duration_ms INTEGER NOT NULL DEFAULT 0, "
                + "start_level INTEGER NOT NULL DEFAULT 0, "
                + "end_level INTEGER NOT NULL DEFAULT 0, "
                + "max_temp REAL NOT NULL DEFAULT 0, "
                + "is_active INTEGER NOT NULL DEFAULT 0"
                + ")");
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_discharge_start ON " + TABLE_DISCHARGES + "(start_time DESC)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion < 2) {
            createV2Tables(db);
        }
    }

    // ==================== Charge Sessions ====================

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

    public synchronized void reopenSessionAsActive(long id) {
        if (id <= 0) return;
        ContentValues cv = new ContentValues();
        cv.put("is_active", 1);
        cv.put("end_time", 0L);
        getWritableDatabase().update(TABLE_SESSIONS, cv, "id = ?", new String[]{String.valueOf(id)});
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

    public synchronized void updateSessionPlugType(long id, String plugType) {
        if (id <= 0 || plugType == null) return;
        ContentValues cv = new ContentValues();
        cv.put("plug_type", plugType);
        getWritableDatabase().update(TABLE_SESSIONS, cv, "id = ?", new String[]{String.valueOf(id)});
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

    public synchronized int mergeShortFragmentedSessions(long maxGapMs) {
        List<ChargeSession> finished = new ArrayList<>();
        SQLiteDatabase db = getWritableDatabase();
        try (Cursor c = db.query(TABLE_SESSIONS, null, "is_active = 0", null, null, null, "start_time ASC")) {
            while (c.moveToNext()) finished.add(fromCursor(c));
        }
        if (finished.size() < 2) return 0;

        int mergedCount = 0;
        ChargeSession prev = finished.get(0);
        for (int i = 1; i < finished.size(); i++) {
            ChargeSession cur = finished.get(i);
            long gap = cur.startTime - prev.endTime;
            if (gap >= -10_000L && gap <= maxGapMs) {
                long newEnd = Math.max(prev.endTime, cur.endTime);
                long newDur = Math.max(1000L, newEnd - prev.startTime);
                ContentValues cv = new ContentValues();
                cv.put("end_time", newEnd);
                cv.put("duration_ms", newDur);
                cv.put("end_level", cur.endLevel);
                cv.put("max_temp", Math.max(prev.maxTemp, cur.maxTemp));
                cv.put("peak_watts", Math.max(prev.peakWatts, cur.peakWatts));
                cv.put("reached_full", (prev.reachedFull || cur.reachedFull) ? 1 : 0);
                db.update(TABLE_SESSIONS, cv, "id = ?", new String[]{String.valueOf(prev.id)});
                db.delete(TABLE_SESSIONS, "id = ?", new String[]{String.valueOf(cur.id)});
                prev.endTime = newEnd;
                prev.durationMs = newDur;
                prev.endLevel = cur.endLevel;
                prev.maxTemp = Math.max(prev.maxTemp, cur.maxTemp);
                prev.peakWatts = Math.max(prev.peakWatts, cur.peakWatts);
                mergedCount++;
            } else {
                prev = cur;
            }
        }
        return mergedCount;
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

    // ==================== Battery Samples (24h/48h Curve) ====================

    public static class BatterySample {
        public long id;
        public long timestamp;
        public int level;
        public boolean isCharging;
        public float tempC;
        public float voltageV;
        public int currentMa;
        public String source;
    }

    public synchronized void recordBatterySample(long ts, int level, boolean isCharging, float tempC, float voltageV, int currentMa, String source, boolean force) {
        SQLiteDatabase db = getWritableDatabase();
        if (!force) {
            try (Cursor c = db.query(TABLE_SAMPLES, new String[]{"timestamp", "level", "is_charging"}, null, null, null, null, "timestamp DESC", "1")) {
                if (c.moveToFirst()) {
                    long lastTs = c.getLong(0);
                    int lastLvl = c.getInt(1);
                    boolean lastChg = c.getInt(2) == 1;
                    if (lastLvl == level && lastChg == isCharging && (ts - lastTs) < 10 * 60_000L) {
                        return;
                    }
                }
            }
        }
        ContentValues cv = new ContentValues();
        cv.put("timestamp", ts);
        cv.put("level", level);
        cv.put("is_charging", isCharging ? 1 : 0);
        cv.put("temp_c", tempC);
        cv.put("voltage_v", voltageV);
        cv.put("current_ma", currentMa);
        cv.put("source", source == null ? "auto" : source);
        db.insert(TABLE_SAMPLES, null, cv);

        // Keep last 14 days of samples
        long cutoff = ts - 14L * 24 * 3600_000L;
        db.delete(TABLE_SAMPLES, "timestamp < ?", new String[]{String.valueOf(cutoff)});
    }

    public synchronized List<BatterySample> getBatterySamplesSince(long sinceMs) {
        List<BatterySample> list = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor c = db.query(TABLE_SAMPLES, null, "timestamp >= ?", new String[]{String.valueOf(sinceMs)}, null, null, "timestamp ASC")) {
            while (c.moveToNext()) {
                BatterySample b = new BatterySample();
                b.id = c.getLong(c.getColumnIndexOrThrow("id"));
                b.timestamp = c.getLong(c.getColumnIndexOrThrow("timestamp"));
                b.level = c.getInt(c.getColumnIndexOrThrow("level"));
                b.isCharging = c.getInt(c.getColumnIndexOrThrow("is_charging")) == 1;
                b.tempC = c.getFloat(c.getColumnIndexOrThrow("temp_c"));
                b.voltageV = c.getFloat(c.getColumnIndexOrThrow("voltage_v"));
                b.currentMa = c.getInt(c.getColumnIndexOrThrow("current_ma"));
                b.source = c.getString(c.getColumnIndexOrThrow("source"));
                list.add(b);
            }
        }
        return list;
    }

    // ==================== Discharge Sessions (Drain Analysis) ====================

    public static class DischargeSession {
        public long id;
        public long startTime;
        public long endTime;
        public long durationMs;
        public int startLevel;
        public int endLevel;
        public float maxTemp;
        public boolean isActive;

        public int getDropPercent() {
            return Math.max(0, startLevel - endLevel);
        }

        public Double getDrainPctPerHour() {
            int drop = getDropPercent();
            if (drop <= 0 || durationMs < 600_000L) return null;
            double hrs = durationMs / 3600_000.0;
            if (hrs <= 0) return null;
            return Math.round((drop / hrs) * 10.0) / 10.0;
        }

        public boolean isOvernightIdle() {
            if (durationMs < 4L * 3600_000L) return false;
            Calendar sCal = Calendar.getInstance();
            sCal.setTimeInMillis(startTime);
            Calendar eCal = Calendar.getInstance();
            eCal.setTimeInMillis(endTime > 0 ? endTime : System.currentTimeMillis());
            int sh = sCal.get(Calendar.HOUR_OF_DAY);
            int eh = eCal.get(Calendar.HOUR_OF_DAY);
            return (sh >= 22 || sh <= 2) && (eh >= 5 && eh <= 11);
        }
    }

    public synchronized long startDischarge(long startTime, int startLevel, float tempC) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("start_time", startTime);
        cv.put("end_time", 0L);
        cv.put("duration_ms", 0L);
        cv.put("start_level", startLevel);
        cv.put("end_level", startLevel);
        cv.put("max_temp", tempC);
        cv.put("is_active", 1);
        return db.insert(TABLE_DISCHARGES, null, cv);
    }

    public synchronized void updateActiveDischarge(long id, long nowMs, int currentLevel, float maxTemp) {
        if (id <= 0) return;
        SQLiteDatabase db = getWritableDatabase();
        long start = 0L;
        try (Cursor c = db.rawQuery("SELECT start_time FROM " + TABLE_DISCHARGES + " WHERE id = ?", new String[]{String.valueOf(id)})) {
            if (c.moveToFirst()) start = c.getLong(0);
        }
        ContentValues cv = new ContentValues();
        cv.put("duration_ms", start > 0 ? Math.max(0L, nowMs - start) : 0L);
        cv.put("end_level", currentLevel);
        cv.put("max_temp", maxTemp);
        db.update(TABLE_DISCHARGES, cv, "id = ?", new String[]{String.valueOf(id)});
    }

    public synchronized void finishDischarge(long id, long endTime, int endLevel, float maxTemp) {
        if (id <= 0) return;
        SQLiteDatabase db = getWritableDatabase();
        long start = 0L;
        try (Cursor c = db.rawQuery("SELECT start_time FROM " + TABLE_DISCHARGES + " WHERE id = ?", new String[]{String.valueOf(id)})) {
            if (c.moveToFirst()) start = c.getLong(0);
        }
        long dur = start > 0 ? Math.max(0L, endTime - start) : 0L;
        if (dur < 60_000L) {
            db.delete(TABLE_DISCHARGES, "id = ?", new String[]{String.valueOf(id)});
            return;
        }
        ContentValues cv = new ContentValues();
        cv.put("end_time", endTime);
        cv.put("duration_ms", dur);
        cv.put("end_level", endLevel);
        cv.put("max_temp", maxTemp);
        cv.put("is_active", 0);
        db.update(TABLE_DISCHARGES, cv, "id = ?", new String[]{String.valueOf(id)});
    }

    public synchronized List<DischargeSession> getDischargesSince(long sinceMs) {
        List<DischargeSession> list = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        String sel = sinceMs > 0 ? "start_time >= ?" : null;
        String[] args = sinceMs > 0 ? new String[]{String.valueOf(sinceMs)} : null;
        try (Cursor c = db.query(TABLE_DISCHARGES, null, sel, args, null, null, "start_time DESC")) {
            while (c.moveToNext()) {
                DischargeSession d = new DischargeSession();
                d.id = c.getLong(c.getColumnIndexOrThrow("id"));
                d.startTime = c.getLong(c.getColumnIndexOrThrow("start_time"));
                d.endTime = c.getLong(c.getColumnIndexOrThrow("end_time"));
                d.durationMs = c.getLong(c.getColumnIndexOrThrow("duration_ms"));
                d.startLevel = c.getInt(c.getColumnIndexOrThrow("start_level"));
                d.endLevel = c.getInt(c.getColumnIndexOrThrow("end_level"));
                d.maxTemp = c.getFloat(c.getColumnIndexOrThrow("max_temp"));
                d.isActive = c.getInt(c.getColumnIndexOrThrow("is_active")) == 1;
                if (d.isActive) {
                    d.durationMs = Math.max(d.durationMs, System.currentTimeMillis() - d.startTime);
                }
                list.add(d);
            }
        }
        return list;
    }

    // ==================== Stats & Exports ====================

    public static class StatsSummary {
        public int count;
        public long totalDurationMs;
        public long avgDurationMs;
        public long maxDurationMs;
        public int totalChargedPercent;
        public float avgPeakWatts;
    }

    public StatsSummary getSummarySince(long sinceTimeMs) {
        List<ChargeSession> list = getSessionsSince(sinceTimeMs);
        StatsSummary sum = new StatsSummary();
        sum.count = list.size();
        float wattSum = 0f;
        int wattCount = 0;
        for (ChargeSession s : list) {
            sum.totalDurationMs += s.durationMs;
            if (s.durationMs > sum.maxDurationMs) {
                sum.maxDurationMs = s.durationMs;
            }
            sum.totalChargedPercent += s.getChargedPercent();
            if (s.peakWatts > 0.5f) {
                wattSum += s.peakWatts;
                wattCount++;
            }
        }
        sum.avgDurationMs = sum.count > 0 ? sum.totalDurationMs / sum.count : 0L;
        sum.avgPeakWatts = wattCount > 0 ? (wattSum / wattCount) : 0f;
        return sum;
    }

    public static class DailyStat {
        public String label;
        public String dayKey;
        public int count;
        public long durationMs;
        public int dropPercent;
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
        List<DischargeSession> discharges = getDischargesSince(startBoundary);
        for (DischargeSession d : discharges) {
            String key = keyFmt.format(new Date(d.startTime));
            DailyStat ds = map.get(key);
            if (ds != null) {
                ds.dropPercent += d.getDropPercent();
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

    public static long getStartOfDaysAgoMs(int days) {
        Calendar cal = Calendar.getInstance();
        cal.add(Calendar.DAY_OF_YEAR, -days);
        return cal.getTimeInMillis();
    }

    public String exportCsv() {
        List<ChargeSession> all = getSessionsSince(0L);
        SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA);
        StringBuilder sb = new StringBuilder();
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

    public String exportDrainCsv() {
        List<DischargeSession> all = getDischargesSince(0L);
        SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA);
        StringBuilder sb = new StringBuilder();
        sb.append('\uFEFF');
        sb.append("离电开始时间,结束时间,离电时长(分钟),起始电量(%),结束电量(%),掉电量(%),掉电速率(%/时),夜间待机,最高温度(°C)\r\n");
        for (DischargeSession d : all) {
            String startStr = fmt.format(new Date(d.startTime));
            String endStr = d.isActive ? "离电中" : fmt.format(new Date(d.endTime));
            double mins = d.durationMs / 60000.0;
            Double rate = d.getDrainPctPerHour();
            sb.append(startStr).append(',')
                    .append(endStr).append(',')
                    .append(String.format(Locale.US, "%.1f", mins)).append(',')
                    .append(d.startLevel).append(',')
                    .append(d.endLevel).append(',')
                    .append(d.getDropPercent()).append(',')
                    .append(rate != null ? String.format(Locale.US, "%.1f", rate) : "").append(',')
                    .append(d.isOvernightIdle() ? "是" : "否").append(',')
                    .append(String.format(Locale.US, "%.1f", d.maxTemp)).append("\r\n");
        }
        return sb.toString();
    }
}
