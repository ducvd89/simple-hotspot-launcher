package com.simplehotspot.launcher;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.BatteryManager;

/** Battery reading plus a time estimate based on how fast this battery is really draining. */
final class Battery {
    /** Level changes kept for the drain rate; older ones say little about current use. */
    private static final int MAX_POINTS = 15;

    int percent;
    float celsius;
    boolean plugged;
    boolean full;
    /** Minutes to empty, or to full while charging. -1 when not known yet. */
    long minutes = -1;

    private static double avgMilliamps = 0;

    static Battery read(Context c) {
        Intent i = c.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        Battery b = new Battery();
        if (i == null) return b;
        b.percent = level(i);
        b.celsius = i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f;
        b.plugged = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
        int status = i.getIntExtra(BatteryManager.EXTRA_STATUS, 0);
        b.full = status == BatteryManager.BATTERY_STATUS_FULL;
        BatteryManager bm = c.getSystemService(BatteryManager.class);
        if (b.plugged) {
            avgMilliamps = 0;
            if (status == BatteryManager.BATTERY_STATUS_CHARGING) {
                long ms = bm.computeChargeTimeRemaining();
                if (ms > 0) b.minutes = ms / 60000;
            }
        } else {
            b.minutes = fromHistory(c, b.percent);
            if (b.minutes < 0) b.minutes = fromCurrent(bm, b.percent);
        }
        return b;
    }

    private static int level(Intent i) {
        int scale = Math.max(1, i.getIntExtra(BatteryManager.EXTRA_SCALE, 100));
        return Math.round(100f * i.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) / scale);
    }

    /** Stores "time:level" whenever the level drops on battery; starts over when plugged in. */
    static void record(Context c, Intent i) {
        SharedPreferences p = c.getSharedPreferences("battery", Context.MODE_PRIVATE);
        String old = p.getString("points", "");
        if (i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0) {
            if (!old.isEmpty() || p.contains("last")) p.edit().clear().apply();
            return;
        }
        int level = level(i);
        int last = p.getInt("last", -1);
        if (level == last) return;
        SharedPreferences.Editor e = p.edit().putInt("last", level);
        // The first reading after unplugging is part-way through a percent, so it isn't a point.
        if (last > level) {
            String all = old + (old.isEmpty() ? "" : ",") + System.currentTimeMillis() + ":" + level;
            String[] pts = all.split(",");
            if (pts.length > MAX_POINTS) all = all.substring(all.indexOf(',') + 1);
            e.putString("points", all);
        } else {
            e.remove("points");
        }
        e.apply();
    }

    private static long fromHistory(Context c, int percent) {
        String s = c.getSharedPreferences("battery", Context.MODE_PRIVATE).getString("points", "");
        String[] pts = s.split(",");
        if (pts.length < 3) return -1;
        String[] a = pts[0].split(":"), z = pts[pts.length - 1].split(":");
        long ms = Long.parseLong(z[0]) - Long.parseLong(a[0]);
        int drop = Integer.parseInt(a[1]) - Integer.parseInt(z[1]);
        if (ms <= 0 || drop <= 0) return -1;
        return Math.round((double) ms / drop * percent / 60000);
    }

    /** Used for the first few percent, until there is a real drain rate. */
    private static long fromCurrent(BatteryManager bm, int percent) {
        long now = Math.abs(bm.getLongProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW));
        long uah = bm.getLongProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER);
        // Samsung reports milliamps here where Android documents microamps.
        double ma = now > 20000 ? now / 1000.0 : now;
        if (ma < 10 || ma > 10000 || uah <= 0) return -1;
        avgMilliamps = avgMilliamps == 0 ? ma : avgMilliamps * 0.8 + ma * 0.2;
        return Math.round(uah / 1000.0 / avgMilliamps * 60);
    }
}
