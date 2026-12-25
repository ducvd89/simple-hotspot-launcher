package com.simplehotspot.launcher;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;

/**
 * Keeps Wi-Fi off after a restart until it is turned on here. Samsung turns it on by itself:
 * during startup, or on 5 GHz once its indoor/outdoor question is answered or has timed out.
 * This runs before the first unlock too, so it must not read any saved settings.
 */
public class BootReceiver extends BroadcastReceiver {
    /** How long after the first unlock, and after Samsung's question closes, Wi-Fi may still come on. */
    private static final long HOLD_MS = 90000, AFTER_QUESTION_MS = 20000;
    private static final Handler handler = new Handler(Looper.getMainLooper());
    private static long until;
    private static Runnable check;

    /** Wi-Fi is being kept off because the hotspot has just started. */
    static boolean holding() { return SystemClock.elapsedRealtime() < until; }

    /** Wi-Fi was turned on by hand: stop keeping it off. */
    static void release() { until = 0; }

    @Override public void onReceive(Context context, Intent i) {
        String action = i.getAction();
        boolean unlocked = Intent.ACTION_BOOT_COMPLETED.equals(action);
        if (!unlocked && !Intent.ACTION_LOCKED_BOOT_COMPLETED.equals(action)) return;
        Context c = context.getApplicationContext();
        if (unlocked) ((App) c).start();
        Log.i("SimpleHotspot", "startup: keeping wifi off" + (unlocked ? "" : ", still locked"));
        // Samsung also turns Wi-Fi on at the first unlock, so before that there is no time limit.
        until = unlocked ? SystemClock.elapsedRealtime() + HOLD_MS : Long.MAX_VALUE;
        if (check != null) handler.removeCallbacks(check);
        check = new Runnable() {
            private long offAt;
            @Override public void run() {
                long now = SystemClock.elapsedRealtime();
                if (!holding()) return;
                if (BandService.questionOpen) until = Math.max(until, now + AFTER_QUESTION_MS);
                // Turning off takes a moment, so ask again only after a few seconds.
                if (Band.wifiUp(c) && Hotspot.allowed(c) && now - offAt > 4000) { offAt = now; Hotspot.turnOff(c); }
                handler.postDelayed(this, 500);
            }
        };
        handler.post(check);
    }
}
