package com.simplehotspot.launcher;

import android.accessibilityservice.AccessibilityService;
import android.app.KeyguardManager;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.PixelFormat;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import android.widget.FrameLayout;
import android.widget.ImageView;
import java.util.ArrayList;
import java.util.List;

/**
 * Changes the hotspot band by pressing the buttons in Samsung's Wi-Fi settings, because Android
 * only lets system apps change it directly. Buttons are found by Samsung's own ids and by the
 * labels in Samsung's app, so it works in any display language.
 *
 * It also makes the on-screen Home button open this launcher: Samsung wired that button to its
 * own launcher, whatever the default home app is.
 */
public class BandService extends AccessibilityService {
    static final String STOCK = "com.samsung.android.mhshome";
    private static final String TAG = "SimpleHotspot";
    private static final int OPEN_WIFI = 0, OPEN_BAND = 1, PICK = 2, SAVE = 3, INDOOR = 4, CONFIRM = 5, WAIT = 6;
    private static final long TAPS_MS = 20000, RESTART_MS = 40000;
    private static final String HOME_BUTTON = "com.android.systemui:id/home";

    static BandService instance;
    /** Result of the last switch, shown once on the home screen. */
    static String message;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private FrameLayout cover;
    /** Band to switch to, or UNKNOWN to only read the current one. */
    private int target;
    private int step;
    private long deadline, savedAt, homeAt;
    private boolean running, sawDown;
    /** Samsung has asked where the device is used, which it does after a restart on 5 GHz. */
    private boolean asked;
    /** That question is on the screen now. */
    static boolean questionOpen;

    @Override protected void onServiceConnected() { instance = this; }
    @Override public boolean onUnbind(Intent i) { stop(); instance = null; return false; }
    @Override public void onAccessibilityEvent(AccessibilityEvent e) {
        if (running) return;
        if (e.getEventType() == AccessibilityEvent.TYPE_VIEW_CLICKED) {
            AccessibilityNodeInfo n = e.getSource();
            if (n == null || !HOME_BUTTON.equals(n.getViewIdResourceName())) return;
            homeAt = SystemClock.elapsedRealtime();
            goHome();
            return;
        }
        String screen = String.valueOf(e.getClassName());
        if (screen.equals(STOCK + ".MainActivity")) {
            // Samsung's launcher opening because Home was tapped, not because it was asked for.
            if (SystemClock.elapsedRealtime() - homeAt < 1500) { homeAt = 0; goHome(); }
        } else if (screen.endsWith(".WifiApWarning")) {
            asked = questionOpen = true;
            Band.save(this, Band.UNKNOWN);
        } else if (screen.endsWith(".WifiSettingsActivity")) {
            // The band may have been changed by hand; note what the screen says.
            handler.postDelayed(() -> { int b = shownBand(); if (!running && b != 0) Band.save(this, b); }, 600);
        }
    }

    private void goHome() {
        startActivity(new Intent(this, HomeActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }

    @Override public void onInterrupt() { }

    boolean isRunning() { return running; }

    /** False while Samsung's question is still expected, so that a look-up can't hide it. */
    boolean canLookUp() {
        return !running && (asked || Band.last(this) != Band.GHZ5 || SystemClock.elapsedRealtime() > 60000);
    }

    /**
     * Switches to a band, or only reads the current one for UNKNOWN. Meanwhile a picture of the
     * launcher stays on top of Samsung's screens, with the moving slider live on it.
     */
    void switchTo(int band, View launcher, Slider slider) {
        if (running || locked()) return;
        running = true;
        target = band;
        message = null;
        go(OPEN_WIFI);
        deadline = SystemClock.elapsedRealtime() + TAPS_MS;
        showCover(launcher, slider);
        startActivity(new Intent().setClassName(STOCK, STOCK + ".MainActivity")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        handler.postDelayed(tick, 700);
    }

    private boolean locked() { return getSystemService(KeyguardManager.class).isKeyguardLocked(); }

    static String label(int band) { return band == Band.GHZ5 ? "5 GHz" : "2.4 GHz"; }

    private void go(int s) { step = s; Log.i(TAG, "step " + s); }

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!running) return;
            // Never cover the lock screen. A band that was already saved still takes effect.
            if (locked()) { finish(step == WAIT || target == Band.UNKNOWN ? null : "The screen locked before the band changed."); return; }
            try { advance(); } catch (RuntimeException e) { Log.w(TAG, "step " + step, e); }
            if (!running) return;
            if (SystemClock.elapsedRealtime() > deadline) {
                if (step == WAIT) finish("Saved " + label(target) + ", but Wi-Fi hasn't come back yet.");
                else if (target == Band.UNKNOWN) finish("Couldn't read the current band.");
                else finish("Couldn't switch the band. Try it in All settings.");
                return;
            }
            handler.postDelayed(this, 350);
        }
    };

    private void advance() {
        switch (step) {
            case OPEN_WIFI:
                if (byText("wifi_frequency_band_title") != null) { go(OPEN_BAND); return; }
                if (click(clickableIn(orScroll(byId(STOCK + ":id/dashboard_card_wifi_settings"))))) go(OPEN_BAND);
                break;
            case OPEN_BAND:
                int shown = shownBand();
                if (shown != Band.UNKNOWN && (target == Band.UNKNOWN || target == shown)) {
                    Band.save(this, shown);
                    finish(null);
                    return;
                }
                if (target == Band.UNKNOWN) { orScroll(byText("wifi_frequency_band_title")); return; }
                if (click(orScroll(byText("wifi_frequency_band_title")))) go(PICK);
                break;
            case PICK:
                if (byId(STOCK + ":id/save_button") == null) return;
                if (click(orScroll(byText(target == Band.GHZ5 ? "wifi_band_5ghz" : "wifi_band_2ghz")))) go(SAVE);
                break;
            case SAVE:
                if (click(byId(STOCK + ":id/save_button"))) {
                    if (target == Band.GHZ5) go(INDOOR); else waitForWifi();
                }
                break;
            case INDOOR:
                // Samsung asks where the device is used; the home screen says 5 GHz is indoor only.
                if (click(byText("indoor"))) go(CONFIRM);
                break;
            case CONFIRM:
                if (byText("indoor") != null) return;
                if (click(byId("android:id/button1"))) waitForWifi();
                break;
            case WAIT:
                // Done once Wi-Fi has gone down and come back, and Samsung's screen shows the new band.
                boolean up = Band.wifiUp(this);
                if (!up) sawDown = true;
                boolean settled = sawDown || SystemClock.elapsedRealtime() - savedAt > 6000;
                if (up && settled && shownBand() == target) { Band.save(this, target); finish(null); }
                break;
        }
    }

    private void waitForWifi() {
        go(WAIT);
        sawDown = false;
        savedAt = SystemClock.elapsedRealtime();
        deadline = SystemClock.elapsedRealtime() + RESTART_MS;
    }

    private void finish(String result) {
        message = result;
        Log.i(TAG, "done: " + (result == null ? "ok" : result));
        goHome();
        running = false;
        handler.postDelayed(this::hideCover, 400);
    }

    private void stop() { running = false; handler.removeCallbacks(tick); hideCover(); }

    private List<AccessibilityNodeInfo> roots() {
        List<AccessibilityNodeInfo> out = new ArrayList<>();
        for (AccessibilityWindowInfo w : getWindows()) {
            AccessibilityNodeInfo r = w.getRoot();
            if (r != null && STOCK.contentEquals(r.getPackageName())) out.add(r);
        }
        return out;
    }

    private AccessibilityNodeInfo byId(String id) {
        for (AccessibilityNodeInfo r : roots())
            for (AccessibilityNodeInfo n : r.findAccessibilityNodeInfosByViewId(id)) return n;
        return null;
    }

    /** The band named in the "Frequency band" row of Samsung's Wi-Fi settings, or UNKNOWN. */
    private int shownBand() {
        AccessibilityNodeInfo row = byText("wifi_frequency_band_title");
        while (row != null && !row.isClickable()) row = row.getParent();
        if (row == null) return Band.UNKNOWN;
        if (has(row, stockString("wifi_band_5ghz"))) return Band.GHZ5;
        return has(row, stockString("wifi_band_2ghz")) ? Band.GHZ2 : Band.UNKNOWN;
    }

    private static boolean has(AccessibilityNodeInfo row, String text) {
        if (text == null) return false;
        for (AccessibilityNodeInfo n : row.findAccessibilityNodeInfosByText(text))
            if (n.getText() != null && text.contentEquals(n.getText())) return true;
        return false;
    }

    private String stockString(String name) {
        try {
            Resources r = createPackageContext(STOCK, 0).getResources();
            return r.getString(r.getIdentifier(name, "string", STOCK));
        } catch (Exception e) { Log.w(TAG, name, e); return null; }
    }

    /** Finds the node whose whole text is the given label from Samsung's app. */
    private AccessibilityNodeInfo byText(String resource) {
        String want = stockString(resource);
        if (want == null) return null;
        for (AccessibilityNodeInfo r : roots())
            for (AccessibilityNodeInfo n : r.findAccessibilityNodeInfosByText(want))
                if (n.getText() != null && want.equalsIgnoreCase(n.getText().toString())) return n;
        return null;
    }

    /** In landscape a row can be below the edge: when it isn't found, scrolls down for next time. */
    private AccessibilityNodeInfo orScroll(AccessibilityNodeInfo found) {
        if (found == null) for (AccessibilityNodeInfo r : roots()) if (scroll(r)) break;
        return found;
    }

    private static boolean scroll(AccessibilityNodeInfo n) {
        if (n == null) return false;
        for (int i = 0; i < n.getChildCount(); i++) if (scroll(n.getChild(i))) return true;
        return n.isScrollable() && n.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD);
    }

    /** The card itself isn't clickable; the layout inside it is. */
    private static AccessibilityNodeInfo clickableIn(AccessibilityNodeInfo n) {
        if (n == null || n.isClickable()) return n;
        for (int i = 0; i < n.getChildCount(); i++) {
            AccessibilityNodeInfo hit = clickableIn(n.getChild(i));
            if (hit != null) return hit;
        }
        return null;
    }

    private static boolean click(AccessibilityNodeInfo n) {
        while (n != null && !n.isClickable()) n = n.getParent();
        return n != null && n.isEnabled() && n.performAction(AccessibilityNodeInfo.ACTION_CLICK);
    }

    private void showCover(View launcher, Slider slider) {
        int[] at = new int[2], sliderAt = new int[2];
        launcher.getLocationOnScreen(at);
        Bitmap picture = Bitmap.createBitmap(launcher.getWidth(), launcher.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(picture);
        canvas.drawColor(0xFF000000);
        launcher.draw(canvas);
        cover = new FrameLayout(this);
        ImageView image = new ImageView(this);
        image.setScaleType(ImageView.ScaleType.MATRIX);
        image.setImageBitmap(picture);
        cover.addView(image, new FrameLayout.LayoutParams(-1, -1));
        if (slider != null) {
            slider.getLocationOnScreen(sliderAt);
            Slider live = slider.copy();
            live.setBusy("Switching to " + label(target) + "…");
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(slider.getWidth(), slider.getHeight());
            lp.leftMargin = sliderAt[0] - at[0];
            lp.topMargin = sliderAt[1] - at[1];
            cover.addView(live, lp);
        }
        // Two pixels stay uncovered: Android hides fully covered windows from this service, and
        // the cover has to be touchable so that touches can't reach Samsung's screens below.
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(
                launcher.getWidth(), launcher.getHeight() - 2, at[0], at[1],
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                        | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
                        | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON, PixelFormat.OPAQUE);
        p.gravity = Gravity.TOP | Gravity.LEFT;
        // Holds the display the way it is now; Samsung's screens would turn it back to upright.
        p.screenOrientation = launcher.getWidth() > launcher.getHeight()
                ? ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE : ActivityInfo.SCREEN_ORIENTATION_PORTRAIT;
        getSystemService(WindowManager.class).addView(cover, p);
    }

    private void hideCover() {
        if (cover == null) return;
        getSystemService(WindowManager.class).removeView(cover);
        cover = null;
    }
}
