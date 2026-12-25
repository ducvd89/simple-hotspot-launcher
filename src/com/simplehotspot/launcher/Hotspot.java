package com.simplehotspot.launcher;

import android.content.Context;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.Uri;
import android.provider.Settings;
import android.util.Log;

/** Turns the Wi-Fi hotspot on and off. Needs "Modify system settings"; works while locked. */
final class Hotspot {
    private static final int WIFI = 0;

    static boolean allowed(Context c) { return Settings.System.canWrite(c); }

    static Intent permissionScreen(Context c) {
        return new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + c.getPackageName()));
    }

    static void turnOff(Context c) {
        Log.i("SimpleHotspot", "wifi off");
        c.getSystemService(ConnectivityManager.class).stopTethering(WIFI);
    }

    static void turnOn(Context c) {
        Log.i("SimpleHotspot", "wifi on");
        c.getSystemService(ConnectivityManager.class).startTethering(WIFI, false,
                new ConnectivityManager.OnStartTetheringCallback() {
                    @Override public void onTetheringFailed() { Log.w("SimpleHotspot", "wifi on failed"); }
                });
    }
}
