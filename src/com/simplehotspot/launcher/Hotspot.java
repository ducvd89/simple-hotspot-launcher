package com.simplehotspot.launcher;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.ConnectivityManager;
import android.net.Uri;
import android.provider.Settings;
import android.util.Log;
import java.util.List;

/** Turns the Wi-Fi hotspot and USB tethering on and off. Needs "Modify system settings"; works while locked. */
final class Hotspot {
    private static final int WIFI = 0, USB = 1;

    static final String USB_STATE = "android.hardware.usb.action.USB_STATE";
    static final String TETHER_STATE = "android.net.conn.TETHER_STATE_CHANGED";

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
        start(c, WIFI, () -> Log.w("SimpleHotspot", "wifi on failed"));
    }

    static void usbOn(Context c, Runnable failed) {
        Log.i("SimpleHotspot", "usb on");
        start(c, USB, failed);
    }

    static void usbOff(Context c) {
        Log.i("SimpleHotspot", "usb off");
        c.getSystemService(ConnectivityManager.class).stopTethering(USB);
    }

    /** Plugged into a computer or other device that talks over USB, not just a charger. */
    static boolean usbPlugged(Context c) {
        Intent i = c.registerReceiver(null, new IntentFilter(USB_STATE));
        return i != null && i.getBooleanExtra("connected", false);
    }

    static boolean usbShared(Context c) {
        Intent i = c.registerReceiver(null, new IntentFilter(TETHER_STATE));
        List<String> on = i == null ? null : i.getStringArrayListExtra("tetherArray");
        if (on != null) for (String name : on) if (name.startsWith("rndis") || name.startsWith("usb")) return true;
        return false;
    }

    private static void start(Context c, int type, Runnable failed) {
        c.getSystemService(ConnectivityManager.class).startTethering(type, false,
                new ConnectivityManager.OnStartTetheringCallback() {
                    @Override public void onTetheringFailed() { failed.run(); }
                });
    }
}
