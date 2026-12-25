package com.simplehotspot.launcher;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.provider.Settings;

/**
 * The band last seen in Samsung's Wi-Fi settings. Android doesn't let normal apps ask the hotspot
 * directly, so BandService reads it from that screen. It is forgotten after a reboot, because
 * Samsung may start the hotspot on another band.
 */
final class Band {
    static final int UNKNOWN = 0, GHZ2 = 2, GHZ5 = 5, OFF = -1;

    static int current(Context c) {
        if (!wifiUp(c)) return OFF;
        SharedPreferences p = prefs(c);
        return p.getInt("boot", -1) == boot(c) ? p.getInt("band", UNKNOWN) : UNKNOWN;
    }

    /** The band last seen, also when that was before a restart. */
    static int last(Context c) { return prefs(c).getInt("band", UNKNOWN); }

    static void save(Context c, int band) {
        prefs(c).edit().putInt("band", band).putInt("boot", boot(c)).apply();
    }

    /** Android's announced hotspot state: 13 means on. */
    static boolean wifiUp(Context c) {
        Intent i = c.registerReceiver(null, new IntentFilter("android.net.wifi.WIFI_AP_STATE_CHANGED"));
        return i != null && i.getIntExtra("wifi_state", 0) == 13;
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("band", Context.MODE_PRIVATE);
    }

    private static int boot(Context c) {
        return Settings.Global.getInt(c.getContentResolver(), Settings.Global.BOOT_COUNT, 0);
    }
}
