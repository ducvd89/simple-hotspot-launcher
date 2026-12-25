package com.simplehotspot.launcher;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

/** One-time countdown that turns Wi-Fi off, also while the screen is off or locked. */
public class OffTimer extends BroadcastReceiver {
    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("timer", Context.MODE_PRIVATE);
    }

    /** Milliseconds left, or 0 when no countdown is running. */
    static long left(Context c) { return Math.max(0, end(c) - System.currentTimeMillis()); }

    static long end(Context c) { return prefs(c).getLong("end", 0); }

    static int lastMinutes(Context c) { return prefs(c).getInt("minutes", 60); }

    static void start(Context c, int minutes) {
        long end = System.currentTimeMillis() + minutes * 60000L;
        prefs(c).edit().putLong("end", end).putInt("minutes", minutes).apply();
        schedule(c, end);
    }

    static void cancel(Context c) {
        prefs(c).edit().remove("end").apply();
        c.getSystemService(AlarmManager.class).cancel(intent(c));
    }

    /** Alarms are lost on a reboot, so a countdown that is still running is set again. */
    static void restore(Context c) { if (left(c) > 0) schedule(c, end(c)); }

    private static void schedule(Context c, long end) {
        c.getSystemService(AlarmManager.class).setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, end, intent(c));
        Log.i("SimpleHotspot", "timer set, " + left(c) / 1000 + " s");
    }

    private static PendingIntent intent(Context c) {
        return PendingIntent.getBroadcast(c, 0, new Intent(c, OffTimer.class), PendingIntent.FLAG_UPDATE_CURRENT);
    }

    @Override public void onReceive(Context context, Intent i) {
        Context c = context.getApplicationContext();
        Log.i("SimpleHotspot", "timer ended");
        prefs(c).edit().remove("end").apply();
        if (!Band.wifiUp(c)) return;
        Hotspot.turnOff(c);
        // Check that it really went off, and try once more if not.
        PendingResult result = goAsync();
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            if (Band.wifiUp(c)) Hotspot.turnOff(c);
            result.finish();
        }, 5000);
    }
}
