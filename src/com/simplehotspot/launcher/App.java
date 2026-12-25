package com.simplehotspot.launcher;

import android.app.Application;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.UserManager;

/** Keeps the battery history going while the home screen is not visible. */
public class App extends Application {
    @Override public void onCreate() {
        super.onCreate();
        // Right after a restart this runs before the first unlock, when saved settings can't be read.
        if (getSystemService(UserManager.class).isUserUnlocked()) start();
    }

    private boolean started;

    void start() {
        if (started) return;
        started = true;
        OffTimer.restore(this);
        registerReceiver(new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent i) { Battery.record(c, i); }
        }, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
    }
}
