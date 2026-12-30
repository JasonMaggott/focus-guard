package com.focusguard.appblocker;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/** The control screen. Only this screen has the buttons to set limits and end blocks. */
public class MainActivity extends Activity {

    private static final int TEXT = 0xFF111827;
    private static final int MUTED = 0xFF6B7280;
    private static final int ACCENT = 0xFFB91C1C;
    private static final int OK = 0xFF15803D;

    private Prefs prefs;

    private TextView permUsageTv;
    private TextView permOverlayTv;
    private TextView permNotifTv;
    private TextView protectionText;
    private TextView ytStatus;
    private TextView googleStatus;
    private TextView internetStatus;
    private TextView pinStatus;

    private Button startBtn;
    private Button ytEndBtn;
    private Button pinBtn;
    private EditText ytLimitInput;

    /** [15 min, 30 min, 1 hour, 2 hours, Until tomorrow, End block now] */
    private Button[] googleBtns;
    private Button[] internetBtns;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = Prefs.get(this);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(0xFFF3F4F6);
        scroll.setFillViewport(true);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(24), dp(18), dp(36));
        scroll.addView(root);

        // Header
        TextView title = new TextView(this);
        title.setText("Focus Guard");
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 28);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(TEXT);
        root.addView(title);

        TextView sub = body();
        sub.setText("Blocks YouTube, Google and internet apps on this phone.");
        sub.setTextColor(MUTED);
        sub.setPadding(0, dp(2), 0, dp(16));
        root.addView(sub);

        // 1. Permissions
        LinearLayout perm = card();
        perm.addView(cardTitle("1. Permissions"));
        perm.addView(small("Focus Guard needs these three permissions. Tap Allow on each one."));

        permUsageTv = body();
        perm.addView(permRow(permUsageTv, "Allow", v -> {
            try {
                startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS));
            } catch (Exception e) {
                toast("Open phone Settings > Apps > Special access > Usage access.");
            }
        }));

        permOverlayTv = body();
        perm.addView(permRow(permOverlayTv, "Allow", v -> openOverlaySettings()));

        permNotifTv = body();
        perm.addView(permRow(permNotifTv, "Allow", v -> openNotificationSettings()));
        root.addView(perm);

        // 2. Protection
        LinearLayout prot = card();
        prot.addView(cardTitle("2. Protection"));
        protectionText = body();
        protectionText.setPadding(0, dp(4), 0, dp(4));
        prot.addView(protectionText);
        startBtn = button("Start protection", v -> {
            if (!BootReceiver.hasUsageAccess(this)) {
                toast("Allow usage access first.");
                return;
            }
            startProtection();
            refresh();
        });
        prot.addView(startBtn);
        root.addView(prot);

        // 3. YouTube
        LinearLayout yt = card();
        yt.addView(cardTitle("YouTube"));
        ytStatus = body();
        ytStatus.setPadding(0, 0, 0, dp(8));
        yt.addView(ytStatus);
        yt.addView(small("Daily watch-time limit in minutes. Use 0 for no limit. When the limit is reached, YouTube is blocked until 00:00."));

        LinearLayout limitRow = row();
        ytLimitInput = new EditText(this);
        ytLimitInput.setInputType(InputType.TYPE_CLASS_NUMBER);
        ytLimitInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        ytLimitInput.setHint("Minutes");
        limitRow.addView(ytLimitInput, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        Button save = button("Save limit", v -> onSaveLimit());
        LinearLayout.LayoutParams saveLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        saveLp.leftMargin = dp(8);
        limitRow.addView(save, saveLp);
        yt.addView(limitRow);

        ytEndBtn = button("End block now", v -> onEndBlock(Prefs.KEY_YT));
        ytEndBtn.setVisibility(View.GONE);
        yt.addView(ytEndBtn);
        root.addView(yt);

        // 4. Google app
        LinearLayout google = card();
        google.addView(cardTitle("Google app"));
        googleStatus = body();
        googleStatus.setPadding(0, 0, 0, dp(4));
        google.addView(googleStatus);
        google.addView(small("Block the Google app for a time length, or until the next day."));
        googleBtns = addBlockControls(google, Prefs.KEY_GOOGLE);
        root.addView(google);

        // 5. Internet apps
        LinearLayout internet = card();
        internet.addView(cardTitle("Internet apps"));
        internetStatus = body();
        internetStatus.setPadding(0, 0, 0, dp(4));
        internet.addView(internetStatus);
        internet.addView(small("Blocks Chrome, Samsung Internet, Firefox, Edge, Opera, Brave, DuckDuckGo and other browsers."));
        internetBtns = addBlockControls(internet, Prefs.KEY_INTERNET);
        root.addView(internet);

        // 6. PIN
        LinearLayout pin = card();
        pin.addView(cardTitle("PIN lock"));
        pinStatus = body();
        pinStatus.setPadding(0, 0, 0, dp(4));
        pin.addView(pinStatus);
        pinBtn = button("Set PIN", v -> onPinButton());
        pin.addView(pinBtn);
        root.addView(pin);

        // Footer note
        TextView note = small("Focus Guard cannot stop someone from uninstalling the app or turning off the permissions in phone Settings. Keep the PIN to yourself.");
        note.setPadding(dp(4), dp(4), dp(4), 0);
        root.addView(note);

        setContentView(scroll);
        requestNotificationPermissionIfNeeded();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (BootReceiver.hasUsageAccess(this)) startProtection();
        refresh();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        refresh();
    }

    // ---- Actions ----

    private void onSaveLimit() {
        withPin(() -> {
            int minutes;
            try {
                minutes = Integer.parseInt(ytLimitInput.getText().toString().trim());
            } catch (Exception e) {
                minutes = -1;
            }
            if (minutes < 0 || minutes > 1440) {
                toast("Enter a number from 0 to 1440. Use 0 for no limit.");
                return;
            }
            prefs.setYtLimitMin(minutes);
            ytLimitInput.clearFocus();
            toast(minutes == 0 ? "Daily YouTube limit removed." : "Daily YouTube limit saved: " + minutes + " min.");
            refresh();
        });
    }

    private void blockFor(String key, int minutes) {
        long until = System.currentTimeMillis() + minutes * 60000L;
        prefs.setBlockUntil(key, until);
        toast("Blocked for " + minutes + " min.");
        refresh();
    }

    private void blockUntilTomorrow(String key) {
        prefs.setBlockUntil(key, Prefs.nextMidnight(System.currentTimeMillis()));
        toast("Blocked until tomorrow at 00:00.");
        refresh();
    }

    private void onEndBlock(String key) {
        withPin(() -> {
            prefs.setBlockUntil(key, 0L);
            toast("Block ended.");
            refresh();
        });
    }

    private void onPinButton() {
        if (prefs.hasPin()) {
            withPin("Enter current PIN", this::showSetPinDialog);
        } else {
            showSetPinDialog();
        }
    }

    private void showSetPinDialog() {
        EditText first = pinInput("New PIN (4 to 8 digits)", false);
        EditText second = pinInput("Repeat new PIN", false);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(24), dp(8), dp(24), 0);
        box.addView(first);
        box.addView(second);

        new AlertDialog.Builder(this)
                .setTitle("Set PIN")
                .setView(box)
                .setPositiveButton("Save", (d, w) -> {
                    String p1 = first.getText().toString().trim();
                    String p2 = second.getText().toString().trim();
                    if (p1.length() < 4 || p1.length() > 8) {
                        toast("Use 4 to 8 digits.");
                        return;
                    }
                    if (!p1.equals(p2)) {
                        toast("The two PINs do not match.");
                        return;
                    }
                    prefs.setPin(p1);
                    toast("PIN saved.");
                    refresh();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    /** Run an action now, or only after the correct PIN is entered. */
    private void withPin(Runnable action) {
        withPin("Enter PIN", action);
    }

    private void withPin(String title, Runnable action) {
        if (!prefs.hasPin()) {
            action.run();
            return;
        }
        EditText input = pinInput("PIN", true);
        LinearLayout box = new LinearLayout(this);
        box.setPadding(dp(24), dp(8), dp(24), 0);
        box.addView(input);

        new AlertDialog.Builder(this)
                .setTitle(title)
                .setView(box)
                .setPositiveButton("OK", (d, w) -> {
                    if (prefs.checkPin(input.getText().toString().trim())) {
                        action.run();
                    } else {
                        toast("Wrong PIN.");
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // ---- Screen state ----

    private void refresh() {
        long now = System.currentTimeMillis();

        boolean usage = BootReceiver.hasUsageAccess(this);
        boolean overlay = Settings.canDrawOverlays(this);
        boolean notif = Build.VERSION.SDK_INT < 33
                || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;

        setPerm(permUsageTv, "Usage access", usage);
        setPerm(permOverlayTv, "Display over other apps", overlay);
        setPerm(permNotifTv, "Notifications", notif);

        if (!usage) {
            protectionText.setText("Protection is off. Allow usage access first.");
            protectionText.setTextColor(ACCENT);
            startBtn.setVisibility(View.GONE);
        } else if (MonitorService.RUNNING) {
            protectionText.setText("Protection is on. Focus Guard watches which app is on screen.");
            protectionText.setTextColor(OK);
            startBtn.setVisibility(View.GONE);
        } else {
            protectionText.setText("Protection is off.");
            protectionText.setTextColor(ACCENT);
            startBtn.setVisibility(View.VISIBLE);
        }

        // YouTube
        int limit = prefs.getYtLimitMin();
        boolean ytBlocked = prefs.isBlocked(Prefs.KEY_YT, now);
        String ys = "Used today: " + Prefs.fmtDuration(prefs.getYtUsedMs());
        ys += limit > 0 ? (" of " + limit + " min.") : ". No daily limit.";
        ys += ytBlocked ? "\nBlocked until tomorrow at 00:00." : "\nOpen.";
        ytStatus.setText(ys);
        ytStatus.setTextColor(ytBlocked ? ACCENT : TEXT);
        ytEndBtn.setVisibility(ytBlocked ? View.VISIBLE : View.GONE);
        if (!ytLimitInput.hasFocus()) ytLimitInput.setText(String.valueOf(limit));

        setBlockStatus(googleStatus, Prefs.KEY_GOOGLE, googleBtns, now);
        setBlockStatus(internetStatus, Prefs.KEY_INTERNET, internetBtns, now);

        boolean hasPin = prefs.hasPin();
        pinStatus.setText(hasPin
                ? "PIN is set. A PIN is needed to end a block early or change the YouTube limit."
                : "No PIN yet. Anyone can end a block or change the YouTube limit.");
        pinBtn.setText(hasPin ? "Change PIN" : "Set PIN");
    }

    private void setPerm(TextView tv, String label, boolean allowed) {
        tv.setText(label + ": " + (allowed ? "allowed" : "not allowed"));
        tv.setTextColor(allowed ? OK : ACCENT);
    }

    private void setBlockStatus(TextView tv, String key, Button[] btns, long now) {
        boolean blocked = prefs.isBlocked(key, now);
        if (blocked) {
            tv.setText("Blocked " + blockText(prefs.getBlockUntil(key), now) + ".");
            tv.setTextColor(ACCENT);
        } else {
            tv.setText("Open.");
            tv.setTextColor(TEXT);
        }
        for (int i = 0; i < 5; i++) btns[i].setEnabled(!blocked);
        btns[5].setVisibility(blocked ? View.VISIBLE : View.GONE);
    }

    private String blockText(long untilMs, long now) {
        if (untilMs >= Prefs.nextMidnight(now) - 500L) return "until tomorrow at 00:00";
        return "until " + Prefs.clock(untilMs);
    }

    // ---- Builders ----

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.WHITE);
        bg.setCornerRadius(dp(16));
        c.setBackground(bg);
        c.setPadding(dp(16), dp(16), dp(16), dp(16));
        c.setElevation(dp(1));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(14);
        c.setLayoutParams(lp);
        return c;
    }

    private TextView cardTitle(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextColor(TEXT);
        return t;
    }

    private TextView small(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        t.setTextColor(MUTED);
        t.setLineSpacing(dp(2), 1f);
        t.setPadding(0, dp(2), 0, dp(6));
        return t;
    }

    private TextView body() {
        TextView t = new TextView(this);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        t.setTextColor(TEXT);
        t.setLineSpacing(dp(2), 1f);
        return t;
    }

    private Button button(String text, View.OnClickListener listener) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        b.setOnClickListener(listener);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setPadding(dp(6), dp(6), dp(6), dp(6));
        return b;
    }

    private LinearLayout permRow(TextView label, String buttonText, View.OnClickListener listener) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, dp(4), 0, dp(4));
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        r.setLayoutParams(rlp);
        label.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        r.addView(label);
        Button b = button(buttonText, listener);
        r.addView(b);
        return r;
    }

    private LinearLayout row() {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(2);
        lp.bottomMargin = dp(2);
        r.setLayoutParams(lp);
        return r;
    }

    private Button addWeighted(LinearLayout row, Button b) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMargins(dp(2), 0, dp(2), 0);
        row.addView(b, lp);
        return b;
    }

    /** Adds the block buttons to a card. Returns the 6 buttons (5 block buttons + End block). */
    private Button[] addBlockControls(LinearLayout card, String key) {
        LinearLayout r1 = row();
        Button b15 = addWeighted(r1, button("15 min", v -> blockFor(key, 15)));
        Button b30 = addWeighted(r1, button("30 min", v -> blockFor(key, 30)));
        Button b60 = addWeighted(r1, button("1 hour", v -> blockFor(key, 60)));
        card.addView(r1);

        LinearLayout r2 = row();
        Button b120 = addWeighted(r2, button("2 hours", v -> blockFor(key, 120)));
        Button bTom = addWeighted(r2, button("Until tomorrow", v -> blockUntilTomorrow(key)));
        card.addView(r2);

        Button end = button("End block now", v -> onEndBlock(key));
        end.setVisibility(View.GONE);
        card.addView(end);

        return new Button[]{b15, b30, b60, b120, bTom, end};
    }

    private EditText pinInput(String hint, boolean secret) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setInputType(InputType.TYPE_CLASS_NUMBER
                | (secret ? InputType.TYPE_NUMBER_VARIATION_PASSWORD : 0));
        e.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        return e;
    }

    // ---- System helpers ----

    private void startProtection() {
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                startForegroundService(new Intent(this, MonitorService.class));
            } else {
                startService(new Intent(this, MonitorService.class));
            }
        } catch (Exception ignored) {
        }
    }

    private void openOverlaySettings() {
        try {
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName())));
        } catch (Exception e) {
            try {
                startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION));
            } catch (Exception e2) {
                toast("Open phone Settings > Apps > Special access > Display over other apps.");
            }
        }
    }

    private void openNotificationSettings() {
        try {
            Intent i = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
            i.putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
            startActivity(i);
        } catch (Exception e) {
            toast("Open phone Settings > Apps > Focus Guard > Notifications.");
        }
    }

    private void requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 100);
        }
    }

    private void toast(String text) {
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show();
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }
}
