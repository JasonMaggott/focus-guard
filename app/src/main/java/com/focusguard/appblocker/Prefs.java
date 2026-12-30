package com.focusguard.appblocker;

import android.content.Context;
import android.content.SharedPreferences;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/** All saved settings and daily numbers live here. */
public final class Prefs {

    public static final String YOUTUBE = "com.google.android.youtube";
    public static final String GOOGLE_APP = "com.google.android.googlequicksearchbox";

    /** Internet apps that the "Internet" block covers. */
    public static final String[] BROWSERS = {
            "com.android.chrome",
            "com.sec.android.app.sbrowser",
            "org.mozilla.firefox",
            "com.microsoft.emmx",
            "com.opera.browser",
            "com.opera.mini.native",
            "com.brave.browser",
            "com.duckduckgo.mobile.android",
            "com.android.browser",
            "org.chromium.chrome",
            "com.vivaldi.browser",
            "com.ecosia.android"
    };

    public static final String KEY_YT = "yt";
    public static final String KEY_GOOGLE = "google";
    public static final String KEY_INTERNET = "internet";

    private static final String NAME = "focus_guard";

    private final SharedPreferences sp;

    private Prefs(Context c) {
        sp = c.getApplicationContext().getSharedPreferences(NAME, Context.MODE_PRIVATE);
    }

    public static Prefs get(Context c) {
        return new Prefs(c);
    }

    // ---- YouTube limit ----

    public int getYtLimitMin() {
        return sp.getInt("yt_limit_min", 30);
    }

    public void setYtLimitMin(int minutes) {
        sp.edit().putInt("yt_limit_min", Math.max(0, minutes)).apply();
    }

    public long getYtUsedMs() {
        return sp.getLong("yt_used_ms", 0L);
    }

    public void setYtUsedMs(long ms) {
        sp.edit().putLong("yt_used_ms", Math.max(0L, ms)).apply();
    }

    public long getYtResumedMs() {
        return sp.getLong("yt_resumed_ms", 0L);
    }

    public void setYtResumedMs(long ms) {
        sp.edit().putLong("yt_resumed_ms", ms).apply();
    }

    public long getYtLastCheckMs() {
        return sp.getLong("yt_last_check_ms", 0L);
    }

    public void setYtLastCheckMs(long ms) {
        sp.edit().putLong("yt_last_check_ms", ms).apply();
    }

    /** Reset the YouTube counter when a new day starts. */
    public void rolloverIfNeeded(long now) {
        String today = dayKey(now);
        if (!today.equals(sp.getString("yt_day", ""))) {
            sp.edit()
                    .putString("yt_day", today)
                    .putLong("yt_used_ms", 0L)
                    .putLong("yt_resumed_ms", 0L)
                    .putLong("yt_last_check_ms", startOfDay(now))
                    .apply();
        }
    }

    // ---- Blocks ----

    public long getBlockUntil(String key) {
        return sp.getLong("block_" + key + "_until", 0L);
    }

    public void setBlockUntil(String key, long untilMs) {
        sp.edit().putLong("block_" + key + "_until", Math.max(0L, untilMs)).apply();
    }

    public boolean isBlocked(String key, long now) {
        return getBlockUntil(key) > now;
    }

    // ---- PIN ----

    public boolean hasPin() {
        return sp.contains("pin_hash") && sp.contains("pin_salt");
    }

    public void setPin(String pin) {
        byte[] salt = new byte[16];
        new SecureRandom().nextBytes(salt);
        String saltHex = hex(salt);
        sp.edit()
                .putString("pin_salt", saltHex)
                .putString("pin_hash", hash(saltHex, pin))
                .apply();
    }

    public boolean checkPin(String pin) {
        String salt = sp.getString("pin_salt", null);
        String stored = sp.getString("pin_hash", null);
        if (salt == null || stored == null || pin == null) return false;
        byte[] a = hash(salt, pin).getBytes(StandardCharsets.UTF_8);
        byte[] b = stored.getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(a, b);
    }

    private static String hash(String salt, String pin) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return hex(md.digest((salt + ":" + pin).getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private static String hex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) sb.append(String.format(Locale.US, "%02x", b));
        return sb.toString();
    }

    // ---- Helpers ----

    public static boolean isBrowser(String pkg) {
        if (pkg == null) return false;
        for (String b : BROWSERS) {
            if (b.equals(pkg)) return true;
        }
        return false;
    }

    public static String dayKey(long timeMs) {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date(timeMs));
    }

    public static long startOfDay(long timeMs) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(timeMs);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    public static long nextMidnight(long timeMs) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(timeMs);
        c.add(Calendar.DAY_OF_YEAR, 1);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    public static String clock(long timeMs) {
        return new SimpleDateFormat("HH:mm", Locale.US).format(new Date(timeMs));
    }

    /** "45 s", "12 min" or "1 h 5 min". */
    public static String fmtDuration(long ms) {
        long totalSec = Math.max(0L, ms) / 1000L;
        long h = totalSec / 3600L;
        long m = (totalSec % 3600L) / 60L;
        long s = totalSec % 60L;
        if (h > 0) return h + " h " + m + " min";
        if (m > 0) return m + " min";
        return s + " s";
    }
}
