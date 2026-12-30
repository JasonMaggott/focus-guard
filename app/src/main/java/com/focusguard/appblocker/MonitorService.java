package com.focusguard.appblocker;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Runs all the time. It counts YouTube watch time, starts blocks when a limit
 * is reached, and covers blocked apps with a full-screen panel.
 */
public class MonitorService extends Service {

    public static volatile boolean RUNNING = false;

    private static final String CHANNEL_ID = "focus_guard";
    private static final int NOTIF_ID = 1;
    private static final long TICK_MS = 700L;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private WindowManager wm;

    private LinearLayout overlay;
    private TextView overlayTitle;
    private TextView overlayDetail;
    private String overlayReason;

    private String lastForeground;
    private long lastForegroundCheck;

    private String lastNotifText;
    private long lastNotifAt;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            try {
                poll();
            } catch (Exception ignored) {
                // Keep the service alive even if one check fails.
            }
            handler.postDelayed(this, TICK_MS);
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        RUNNING = true;
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);

        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID, "Focus Guard", NotificationManager.IMPORTANCE_LOW);
        channel.setDescription("Shows what Focus Guard blocks today.");
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null) nm.createNotificationChannel(channel);

        startForeground(NOTIF_ID, buildNotification("Starting..."));

        long now = System.currentTimeMillis();
        lastForegroundCheck = Prefs.startOfDay(now);
        handler.post(tick);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        RUNNING = false;
        handler.removeCallbacksAndMessages(null);
        removeOverlay();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    // ---- Main check, runs about every 0.7 s ----

    private void poll() {
        long now = System.currentTimeMillis();
        Prefs p = Prefs.get(this);
        p.rolloverIfNeeded(now);

        UsageStatsManager usm = (UsageStatsManager) getSystemService(USAGE_STATS_SERVICE);
        if (usm == null) return;

        countYouTube(p, usm, now);
        updateForeground(usm, now);

        int limitMin = p.getYtLimitMin();
        if (limitMin > 0 && p.getYtUsedMs() >= limitMin * 60000L && !p.isBlocked(Prefs.KEY_YT, now)) {
            p.setBlockUntil(Prefs.KEY_YT, Prefs.nextMidnight(now));
        }

        String title = null;
        String detail = null;
        String reason = null;

        if (p.isBlocked(Prefs.KEY_YT, now) && Prefs.YOUTUBE.equals(lastForeground)) {
            reason = "yt";
            title = "YouTube is blocked";
            detail = "You reached today's YouTube limit.\nYouTube opens again tomorrow at 00:00.";
        } else if (p.isBlocked(Prefs.KEY_GOOGLE, now) && Prefs.GOOGLE_APP.equals(lastForeground)) {
            reason = "google";
            title = "Google is blocked";
            detail = "The Google app is blocked " + untilText(p.getBlockUntil(Prefs.KEY_GOOGLE, now), now) + ".";
        } else if (p.isBlocked(Prefs.KEY_INTERNET, now) && Prefs.isBrowser(lastForeground)) {
            reason = "internet";
            title = "Internet is blocked";
            detail = "Your internet apps are blocked " + untilText(p.getBlockUntil(Prefs.KEY_INTERNET, now), now) + ".";
        }

        if (reason == null) {
            removeOverlay();
        } else {
            showOverlay(reason, title, detail);
        }

        updateNotification(p, now);
    }

    /** Add YouTube foreground time since the last check to the daily total. */
    private void countYouTube(Prefs p, UsageStatsManager usm, long now) {
        long last = p.getYtLastCheckMs();
        if (last <= 0 || last > now) {
            last = now;
            p.setYtLastCheckMs(now);
        }

        long used = p.getYtUsedMs();
        long resumed = p.getYtResumedMs();

        if (last < now) {
            UsageEvents events = usm.queryEvents(last, now);
            if (events != null) {
                UsageEvents.Event e = new UsageEvents.Event();
                while (events.hasNextEvent()) {
                    events.getNextEvent(e);
                    int type = e.getEventType();
                    String pkg = e.getPackageName();
                    long ts = e.getTimeStamp();

                    if (Prefs.YOUTUBE.equals(pkg)) {
                        if (type == UsageEvents.Event.ACTIVITY_RESUMED) {
                            if (resumed == 0) resumed = ts;
                        } else if (type == UsageEvents.Event.ACTIVITY_PAUSED) {
                            if (resumed > 0) {
                                used += Math.max(0L, ts - resumed);
                                resumed = 0;
                            }
                        }
                    } else if ("android".equals(pkg)) {
                        // Screen off or phone locked: YouTube is no longer on screen.
                        if (type == UsageEvents.Event.SCREEN_NON_INTERACTIVE
                                || type == UsageEvents.Event.KEYGUARD_SHOWN) {
                            if (resumed > 0) {
                                used += Math.max(0L, ts - resumed);
                                resumed = 0;
                            }
                        }
                    }
                }
            }
            p.setYtLastCheckMs(now);
        }

        // Still on screen: count up to now and keep the timer running.
        if (resumed > 0) {
            used += Math.max(0L, now - resumed);
            resumed = now;
        }

        p.setYtUsedMs(used);
        p.setYtResumedMs(resumed);
    }

    /** Remember which app came to the front last. */
    private void updateForeground(UsageStatsManager usm, long now) {
        long from = lastForegroundCheck;
        if (from <= 0 || from > now) from = Prefs.startOfDay(now);

        if (from < now) {
            UsageEvents events = usm.queryEvents(from, now);
            if (events != null) {
                UsageEvents.Event e = new UsageEvents.Event();
                while (events.hasNextEvent()) {
                    events.getNextEvent(e);
                    if (e.getEventType() == UsageEvents.Event.ACTIVITY_RESUMED) {
                        lastForeground = e.getPackageName();
                    }
                }
            }
        }
        lastForegroundCheck = now;
    }

    private String untilText(long untilMs, long now) {
        if (untilMs >= Prefs.nextMidnight(now) - 500L) {
            return "until tomorrow at 00:00";
        }
        return "until " + Prefs.clock(untilMs);
    }

    // ---- Full-screen block panel ----

    private void showOverlay(String reason, String title, String detail) {
        if (overlay != null) {
            if (reason.equals(overlayReason)) {
                overlayTitle.setText(title);
                overlayDetail.setText(detail);
                return;
            }
            removeOverlay();
        }
        if (!Settings.canDrawOverlays(this)) return;

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setBackgroundColor(Color.parseColor("#F5111216"));
        box.setPadding(dp(32), dp(48), dp(32), dp(48));

        TextView mark = new TextView(this);
        mark.setText("FOCUS GUARD");
        mark.setTextColor(Color.parseColor("#F87171"));
        mark.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        mark.setTypeface(Typeface.DEFAULT_BOLD);
        mark.setLetterSpacing(0.15f);
        mark.setGravity(Gravity.CENTER);
        box.addView(mark);

        overlayTitle = new TextView(this);
        overlayTitle.setText(title);
        overlayTitle.setTextColor(Color.WHITE);
        overlayTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 32);
        overlayTitle.setTypeface(Typeface.DEFAULT_BOLD);
        overlayTitle.setGravity(Gravity.CENTER);
        overlayTitle.setPadding(0, dp(14), 0, dp(12));
        box.addView(overlayTitle);

        overlayDetail = new TextView(this);
        overlayDetail.setText(detail);
        overlayDetail.setTextColor(Color.parseColor("#C7FFFFFF"));
        overlayDetail.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        overlayDetail.setGravity(Gravity.CENTER);
        overlayDetail.setLineSpacing(dp(4), 1f);
        box.addView(overlayDetail);

        Button home = new Button(this);
        home.setText("Go to home screen");
        home.setAllCaps(false);
        home.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        home.setTextColor(Color.WHITE);
        home.setBackgroundColor(Color.parseColor("#B91C1C"));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        blp.topMargin = dp(28);
        home.setLayoutParams(blp);
        home.setPadding(dp(24), dp(12), dp(24), dp(12));
        home.setOnClickListener(v -> goHome());
        box.addView(home);

        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                        | WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.CENTER;

        try {
            wm.addView(box, lp);
            overlay = box;
            overlayReason = reason;
        } catch (Exception e) {
            overlay = null;
            overlayReason = null;
        }
    }

    private void removeOverlay() {
        if (overlay != null) {
            try {
                wm.removeView(overlay);
            } catch (Exception ignored) {
            }
            overlay = null;
            overlayReason = null;
            overlayTitle = null;
            overlayDetail = null;
        }
    }

    private void goHome() {
        Intent home = new Intent(Intent.ACTION_MAIN);
        home.addCategory(Intent.CATEGORY_HOME);
        home.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(home);
        } catch (Exception ignored) {
        }
    }

    // ---- Notification ----

    private Notification buildNotification(String text) {
        Intent open = new Intent(this, MainActivity.class);
        PendingIntent pi = PendingIntent.getActivity(this, 0, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_guard)
                .setContentTitle("Focus Guard is on")
                .setContentText(text)
                .setContentIntent(pi)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .build();
    }

    private void updateNotification(Prefs p, long now) {
        StringBuilder sb = new StringBuilder("YouTube today: ");
        sb.append(Prefs.fmtDuration(p.getYtUsedMs()));
        int limit = p.getYtLimitMin();
        if (limit > 0) sb.append(" of ").append(limit).append(" min");
        if (p.isBlocked(Prefs.KEY_YT, now)) sb.append(" (blocked)");
        if (p.isBlocked(Prefs.KEY_GOOGLE, now)) sb.append(" · Google blocked");
        if (p.isBlocked(Prefs.KEY_INTERNET, now)) sb.append(" · Internet blocked");

        String text = sb.toString();
        if (!text.equals(lastNotifText) || now - lastNotifAt > 20000L) {
            lastNotifText = text;
            lastNotifAt = now;
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm != null) nm.notify(NOTIF_ID, buildNotification(text));
        }
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }
}
