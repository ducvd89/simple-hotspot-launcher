package com.simplehotspot.launcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.KeyguardManager;
import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.NumberPicker;
import android.widget.ScrollView;
import android.widget.Space;
import android.widget.TextView;
import java.text.SimpleDateFormat;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class HomeActivity extends Activity {
    static final int DIM = 0xFFA3AEC2;
    private static final int CARD = 0xFF151C2A, EDGE = 0xFF232C3D, BUTTON = 0xFF1F283A, TEXT = 0xFFFFFFFF,
            GREEN = 0xFF3FCF9B, BLUE = 0xFF3D9BF0, AMBER = 0xFFFFB84D, RED = 0xFFFF6B6B;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private Slider to5, to2, off;
    private TextView bandNote, timer, usb, temp, time, left, reset;
    private Gauge batteryRing, dataRing;
    /** Everything on the screen, for the picture shown while switching. */
    private ScrollView page;
    private int band = Band.UNKNOWN;
    /** When the band was last looked up by itself, so a failed look-up can't loop. */
    private static long checkedAt = -60000;
    /** When this screen came to the front, or 0 while something else is on top. */
    private long shownAt;
    /** Until when a USB change is still under way. */
    private long usbBusyUntil;
    private boolean usbWanted;
    private boolean turningOn;
    /** Band being turned on from off, or UNKNOWN. */
    private int turningOnBand = Band.UNKNOWN;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ((App) getApplication()).start();
        setRequestedOrientation(landscape() ? ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                : ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
        build();
    }

    @Override public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        build();
        refreshNow();
    }

    private boolean landscape() { return getPreferences(MODE_PRIVATE).getBoolean("landscape", false); }

    /** The hotspot has no motion sensor, so turning the screen is a button. */
    private void rotate() {
        boolean to = !landscape();
        getPreferences(MODE_PRIVATE).edit().putBoolean("landscape", to).apply();
        setRequestedOrientation(to ? ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE : ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
    }

    /** Upright: Wi-Fi above the two gauges. Sideways: Wi-Fi on the left, gauges on the right. */
    private void build() {
        boolean wide = getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(wide ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        root.setPadding(dp(14), dp(wide ? 8 : 12), dp(14), dp(wide ? 8 : 4));

        LinearLayout wifi = card();
        wifi.setPadding(dp(14), dp(12), dp(14), dp(14));
        root.addView(wifi, wide ? new LinearLayout.LayoutParams(0, -1, 1.12f) : new LinearLayout.LayoutParams(-1, -2));
        title(wifi, "Wi-Fi hotspot");
        int h = wide ? 50 : 58;
        to5 = slider(wifi, h, "slide to turn on 5 GHz", "5 GHz is on", 0xFF2563EB, 0xFF1B86D1, () -> choose(Band.GHZ5));
        to2 = slider(wifi, h, "slide to turn on 2.4 GHz", "2.4 GHz is on", 0xFF0B6B5B, 0xFF14917A, () -> choose(Band.GHZ2));
        off = slider(wifi, h, "slide to turn off Wi-Fi", "Wi-Fi is off", 0xFFA32F38, 0xFFC4503F, this::turnOff);
        bandNote = text(wifi, 13, DIM);
        bandNote.setGravity(Gravity.CENTER);
        bandNote.setPadding(0, dp(8), 0, dp(8));
        if (wide) wifi.addView(new Space(this), new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout extras = new LinearLayout(this);
        wifi.addView(extras, new LinearLayout.LayoutParams(-1, dp(44)));
        timer = text(extras, 15, DIM);
        timer.setBackground(round(BUTTON, 22));
        timer.setOnClickListener(v -> setTimer());
        timer.setLayoutParams(new LinearLayout.LayoutParams(0, -1, 1));
        usb = text(extras, 15, DIM);
        usb.setOnClickListener(v -> toggleUsb());
        LinearLayout.LayoutParams up = new LinearLayout.LayoutParams(0, -1, 1);
        up.leftMargin = dp(8);
        usb.setLayoutParams(up);
        showUsb();

        LinearLayout side = column();
        LinearLayout.LayoutParams sp = wide ? new LinearLayout.LayoutParams(0, -1, 1) : new LinearLayout.LayoutParams(-1, 0, 1);
        if (wide) sp.leftMargin = dp(12); else sp.topMargin = dp(12);
        root.addView(side, sp);

        LinearLayout tiles = new LinearLayout(this);
        side.addView(tiles, new LinearLayout.LayoutParams(-1, wide ? 0 : -2, wide ? 1 : 0));
        LinearLayout bat = tile(tiles, "Battery", false);
        batteryRing = gauge(bat);
        temp = centered(bat, 18, TEXT);
        time = centered(bat, 13, DIM);
        LinearLayout data = tile(tiles, "Internet", true);
        dataRing = gauge(data);
        left = centered(data, 18, TEXT);
        reset = centered(data, 13, DIM);
        data.setOnClickListener(v -> { if (!DataUsage.allowed(this)) open(Settings.ACTION_USAGE_ACCESS_SETTINGS); });

        LinearLayout foot = new LinearLayout(this);
        LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(-1, dp(44));
        fp.topMargin = dp(6);
        side.addView(foot, fp);
        TextView all = text(foot, 15, DIM), turn = text(foot, 15, DIM);
        all.setText("All settings");
        button(all, R.drawable.ic_settings);
        all.setOnClickListener(v -> startActivity(new Intent()
                .setClassName(BandService.STOCK, BandService.STOCK + ".MainActivity")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)));
        turn.setText("Rotate");
        button(turn, R.drawable.ic_rotate);
        turn.setOnClickListener(v -> rotate());
        for (TextView t : new TextView[] {all, turn}) t.setLayoutParams(new LinearLayout.LayoutParams(0, -1, 1));

        page = new ScrollView(this);
        page.setFillViewport(true);
        page.setVerticalScrollBarEnabled(false);
        page.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[] {0xFF0F1828, 0xFF05070C}));
        page.addView(root);
        setContentView(page);
        if (turningOnBand != Band.UNKNOWN) sliderFor(turningOnBand).setBusy("Turning on Wi-Fi…");
    }

    private Slider sliderFor(int b) { return b == Band.GHZ5 ? to5 : to2; }

    @Override protected void onStart() {
        super.onStart();
        registerReceiver(battery, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        IntentFilter f = new IntentFilter("android.net.wifi.WIFI_AP_STATE_CHANGED");
        f.addAction(Hotspot.USB_STATE);
        f.addAction(Hotspot.TETHER_STATE);
        registerReceiver(changes, f);
        handler.post(refresh);
        handler.post(clock);
    }

    @Override protected void onStop() {
        super.onStop();
        unregisterReceiver(battery);
        unregisterReceiver(changes);
        handler.removeCallbacks(refresh);
        handler.removeCallbacks(clock);
    }

    @Override protected void onResume() { super.onResume(); shownAt = SystemClock.elapsedRealtime(); BandService.questionOpen = false; }
    @Override protected void onPause() { shownAt = 0; super.onPause(); }
    @Override protected void onDestroy() { super.onDestroy(); worker.shutdown(); }
    /** This is the home screen: there is nothing to go back to. */
    @Override public void onBackPressed() { }

    private final BroadcastReceiver battery = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { showBattery(); }
    };

    /** Wi-Fi, the USB cable or USB tethering changed. */
    private final BroadcastReceiver changes = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { showUsb(); refreshNow(); }
    };

    private final Runnable refresh = new Runnable() {
        @Override public void run() {
            showBattery();
            worker.execute(() -> {
                int b = Band.current(HomeActivity.this);
                boolean ok = DataUsage.allowed(HomeActivity.this);
                long bytes = -1;
                try { if (ok) bytes = DataUsage.usedBytes(HomeActivity.this); }
                catch (Exception e) { android.util.Log.w("SimpleHotspot", "data usage", e); }
                long total = bytes;
                handler.post(() -> { showBand(b); showData(ok, total); });
            });
            handler.postDelayed(this, band == Band.UNKNOWN ? 2000 : 10000);
        }
    };

    private void showBand(int now) {
        band = now;
        to5.setDone(now == Band.GHZ5);
        to2.setDone(now == Band.GHZ2);
        off.setDone(now == Band.OFF && !turningOn);
        bandNote.setText(BandService.message != null ? BandService.message
                : now == Band.GHZ5 ? "Faster, shorter range. Indoor use only."
                : now == Band.GHZ2 ? "Longer range, slower. Works outdoors."
                : now == Band.OFF ? "Slide a band to turn Wi-Fi on." : BandService.instance != null ? "Wi-Fi is on. Checking the band…" : "Wi-Fi is on.");
        // Not known yet (first use or after a restart): look it up once this screen has settled.
        long up = SystemClock.elapsedRealtime();
        if (now == Band.UNKNOWN && BandService.message == null && BandService.instance != null && !BootReceiver.holding()
                && shownAt != 0 && up - shownAt > 3000 && up - checkedAt > 60000
                && BandService.instance.canLookUp()
                && !getSystemService(KeyguardManager.class).isKeyguardLocked()) {
            checkedAt = up;
            BandService.instance.switchTo(Band.UNKNOWN, page, null);
        }
    }

    private final Runnable clock = new Runnable() {
        @Override public void run() {
            long s = (OffTimer.left(HomeActivity.this) + 999) / 1000;
            timer.setTextColor(s == 0 ? DIM : AMBER);
            timer.setText(s == 0 ? "Auto-off timer"
                    : String.format(Locale.US, "Off in %d:%02d:%02d", s / 3600, s / 60 % 60, s % 60));
            button(timer, R.drawable.ic_timer);
            if (usbBusyUntil != 0) showUsb();
            handler.postDelayed(this, 1000);
        }
    };

    /** Only usable while plugged into a device; a charger alone doesn't count. */
    private void showUsb() {
        boolean on = Hotspot.usbShared(this), plugged = Hotspot.usbPlugged(this);
        // Switching restarts the USB connection, so for a moment it looks unplugged.
        boolean busy = SystemClock.elapsedRealtime() < usbBusyUntil && !(on == usbWanted && plugged);
        if (!busy) usbBusyUntil = 0;
        boolean lit = !busy && on && plugged;
        usb.setEnabled(plugged && !busy);
        usb.setAlpha(plugged || busy ? 1 : 0.4f);
        usb.setTextColor(lit ? TEXT : DIM);
        usb.setText(busy ? (usbWanted ? "Turning on…" : "Turning off…") : lit ? "USB is on" : "USB tethering");
        usb.setBackground(round(lit ? 0xFF2563EB : BUTTON, 22));
        button(usb, R.drawable.ic_usb);
    }

    private void toggleUsb() {
        if (!canControl()) return;
        usbWanted = !Hotspot.usbShared(this);
        usbBusyUntil = SystemClock.elapsedRealtime() + 12000;
        if (usbWanted) Hotspot.usbOn(this, () -> { usbBusyUntil = 0; showUsb(); });
        else Hotspot.usbOff(this);
        showUsb();
    }

    private void setTimer() {
        if (!canControl()) return;
        int last = OffTimer.lastMinutes(this);
        NumberPicker h = picker(0, 23, last / 60, "h"), m = picker(0, 59, last % 60, "min");
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER);
        row.addView(h);
        row.addView(m);
        AlertDialog.Builder b = new AlertDialog.Builder(this).setTitle("Turn off Wi-Fi after").setView(row)
                .setPositiveButton("Start", (d, w) -> {
                    int min = h.getValue() * 60 + m.getValue();
                    if (min > 0) OffTimer.start(this, min);
                    refreshNow();
                })
                .setNegativeButton("Close", null);
        if (OffTimer.left(this) > 0) b.setNeutralButton("Stop timer", (d, w) -> { OffTimer.cancel(this); refreshNow(); });
        b.show();
    }

    private NumberPicker picker(int min, int max, int value, String unit) {
        NumberPicker p = new NumberPicker(this);
        p.setMinValue(min);
        p.setMaxValue(max);
        String[] labels = new String[max - min + 1];
        for (int i = 0; i < labels.length; i++) labels[i] = (min + i) + " " + unit;
        p.setDisplayedValues(labels);
        p.setDescendantFocusability(NumberPicker.FOCUS_BLOCK_DESCENDANTS);
        p.setValue(value);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(96), -2);
        lp.setMargins(dp(8), dp(8), dp(8), 0);
        p.setLayoutParams(lp);
        return p;
    }

    private void refreshNow() {
        handler.removeCallbacks(clock);
        handler.post(clock);
        handler.removeCallbacks(refresh);
        handler.post(refresh);
    }

    /** Turning Wi-Fi or USB tethering on or off needs "Modify system settings"; asks for it when it's missing. */
    private boolean canControl() {
        if (Hotspot.allowed(this)) return true;
        new AlertDialog.Builder(this).setTitle("Allow turning things on and off")
                .setMessage("Android needs your OK once. On the next screen, turn on the switch for Simple Hotspot.")
                .setPositiveButton("Open", (d, w) -> startActivity(Hotspot.permissionScreen(this)))
                .setNegativeButton("Cancel", null).show();
        return false;
    }

    private void turnOff() {
        if (!canControl()) return;
        BandService.message = null;
        turningOn = false;
        OffTimer.cancel(this);
        Hotspot.turnOff(this);
        off.setDone(true);
        handler.postDelayed(this::refreshNow, 1500);
    }

    /** Turns Wi-Fi on first, then moves it to the wanted band if it came back on the other one. */
    private void turnOnThen(int wanted) {
        BandService.message = null;
        turningOn = true;
        turningOnBand = wanted;
        sliderFor(wanted).setBusy("Turning on Wi-Fi…");
        Hotspot.turnOn(this);
        refreshNow();
        long giveUp = SystemClock.elapsedRealtime() + 20000;
        handler.postDelayed(new Runnable() {
            @Override public void run() {
                int now = Band.current(HomeActivity.this);
                if (now != Band.OFF) {
                    turningOn = false;
                    turningOnBand = Band.UNKNOWN;
                    sliderFor(wanted).setBusy(null);
                    if (now != wanted) choose(wanted);
                } else if (SystemClock.elapsedRealtime() < giveUp) {
                    handler.postDelayed(this, 500);
                    return;
                } else {
                    turningOn = false;
                    turningOnBand = Band.UNKNOWN;
                    sliderFor(wanted).setBusy(null);
                    BandService.message = "Couldn't turn on Wi-Fi. Try All settings.";
                }
                refreshNow();
            }
        }, 1000);
    }

    private void showBattery() {
        Battery b = Battery.read(this);
        int c = b.plugged || b.percent > 20 ? GREEN : b.percent > 10 ? AMBER : RED;
        batteryRing.set(b.percent / 100f, c, b.percent + "%", b.full ? "full" : b.plugged ? "charging" : "on battery");
        temp.setText(String.format(Locale.US, "%.1f °C", b.celsius));
        temp.setTextColor(b.celsius >= 45 ? RED : b.celsius >= 40 ? AMBER : TEXT);
        String t;
        if (b.full) t = "Fully charged";
        else if (b.plugged) t = b.minutes < 0 ? "Charging" : "Full in " + span(b.minutes);
        else t = b.minutes < 0 ? "Working out time" : span(b.minutes) + " left";
        time.setText(t);
    }

    private void showData(boolean allowed, long bytes) {
        if (!allowed || bytes < 0) {
            dataRing.set(0, BLUE, "–", "of 500 GB");
            left.setText(allowed ? "Not available" : "Tap to allow");
            reset.setText(allowed ? "No data total" : "Needs usage access");
            return;
        }
        double share = (double) bytes / DataUsage.LIMIT_BYTES;
        int color = share >= 0.95 ? RED : share >= 0.8 ? AMBER : BLUE;
        dataRing.set((float) share, color, gb(bytes), "of " + DataUsage.LIMIT_BYTES / 1000000000L + " GB");
        long rest = DataUsage.LIMIT_BYTES - bytes;
        left.setText(rest >= 0 ? gb(rest) + " GB left" : gb(-rest) + " GB over");
        left.setTextColor(share >= 0.8 ? color : TEXT);
        reset.setText("Resets " + new SimpleDateFormat("d MMM", Locale.US).format(DataUsage.cycleEnd(this).getTime()));
    }

    private void choose(int wanted) {
        BandService s = BandService.instance;
        if ((s != null && s.isRunning()) || turningOn) return;
        BootReceiver.release();
        if (s == null) {
            new AlertDialog.Builder(this)
                    .setTitle("Allow the band switch")
                    .setMessage("Android needs your OK once. On the next screen, open \"Wi-Fi band switch\" and turn it on.")
                    .setPositiveButton("Open", (d, w) -> open(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    .setNegativeButton("Cancel", null).show();
            return;
        }
        if (band == Band.OFF && !Band.wifiUp(this)) {
            if (canControl()) turnOnThen(wanted);
            return;
        }
        BandService.message = null;
        s.switchTo(wanted, page, sliderFor(wanted));
    }

    private void open(String action) {
        try { startActivity(new Intent(action)); }
        catch (ActivityNotFoundException e) { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
    }

    private static String gb(long bytes) {
        double g = bytes / 1e9;
        return String.format(Locale.US, g < 100 ? "%.1f" : "%.0f", g);
    }

    private static String span(long min) {
        return min < 60 ? min + " min" : (min / 60) + " h " + (min % 60) + " min";
    }

    // --- small view helpers ---
    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private LinearLayout card() {
        LinearLayout c = column();
        GradientDrawable g = round(CARD, 26);
        g.setStroke(dp(1), EDGE);
        c.setBackground(g);
        return c;
    }

    private void title(LinearLayout card, String s) {
        TextView t = text(card, 14, DIM);
        t.setText(s);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, 0, 0, dp(2));
    }

    private LinearLayout tile(LinearLayout row, String title, boolean second) {
        LinearLayout c = card();
        c.setPadding(dp(8), dp(12), dp(8), dp(12));
        c.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -1, 1);
        if (second) p.leftMargin = dp(12);
        row.addView(c, p);
        title(c, title);
        return c;
    }

    private Gauge gauge(LinearLayout tile) {
        Gauge g = new Gauge(this);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(122), dp(122));
        p.gravity = Gravity.CENTER_HORIZONTAL;
        p.topMargin = dp(8);
        p.bottomMargin = dp(8);
        tile.addView(g, p);
        return g;
    }

    private TextView centered(LinearLayout parent, int sp, int color) {
        TextView t = text(parent, sp, color);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        t.setPadding(0, dp(1), 0, 0);
        return t;
    }

    /** Text with an icon in front, centred together. */
    private void button(TextView t, int icon) {
        android.text.SpannableString s = new android.text.SpannableString("   " + t.getText());
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, 0, 0, 0);
        android.graphics.drawable.Drawable d = getDrawable(icon).mutate();
        d.setTint(t.getCurrentTextColor());
        d.setBounds(0, 0, dp(18), dp(18));
        s.setSpan(new CenteredIcon(d), 0, 1, 0);
        t.setText(s);
    }

    /** Keeps an inline icon level with the middle of the text. */
    private static final class CenteredIcon extends android.text.style.ImageSpan {
        CenteredIcon(android.graphics.drawable.Drawable d) { super(d); }
        @Override public void draw(android.graphics.Canvas c, CharSequence s, int a, int b, float x, int top, int y, int bottom, android.graphics.Paint p) {
            android.graphics.Paint.FontMetrics f = p.getFontMetrics();
            c.save();
            c.translate(x, y + (f.ascent + f.descent) / 2 - getDrawable().getBounds().height() / 2f);
            getDrawable().draw(c);
            c.restore();
        }
    }

    private Slider slider(LinearLayout parent, int height, String prompt, String done, int from, int to, Runnable action) {
        Slider s = new Slider(this, prompt, done, from, to, action);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(height));
        p.topMargin = dp(7);
        parent.addView(s, p);
        return s;
    }

    private TextView text(LinearLayout parent, int sp, int color) {
        TextView t = new TextView(this);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setPadding(0, dp(4), 0, 0);
        parent.addView(t);
        return t;
    }

    private GradientDrawable round(int color, int radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radius));
        return g;
    }
}
