package com.simplehotspot.launcher;

import android.app.Application;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;

/** Keeps the battery history going while the home screen is not visible. */
public class App extends Application {
    @Override public void onCreate() {
        super.onCreate();
        OffTimer.restore(this);
        registerReceiver(new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent i) { Battery.record(c, i); }
        }, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
    }
}
