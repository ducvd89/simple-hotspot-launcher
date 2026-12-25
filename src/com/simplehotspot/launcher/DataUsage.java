package com.simplehotspot.launcher;

import android.app.AppOpsManager;
import android.app.usage.NetworkStats;
import android.app.usage.NetworkStatsManager;
import android.content.Context;
import android.net.ConnectivityManager;
import android.os.Process;
import android.provider.Settings;
import java.util.Calendar;

/** Mobile data used in this billing month, from Android's own counters. */
final class DataUsage {
    static final long LIMIT_BYTES = 500L * 1000 * 1000 * 1000;

    static boolean allowed(Context c) {
        AppOpsManager ops = c.getSystemService(AppOpsManager.class);
        return ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(),
                c.getPackageName()) == AppOpsManager.MODE_ALLOWED;
    }

    /** Uses the billing start day already set in Samsung's data usage screen (1st by default). */
    private static int startDay(Context c) {
        int d = Settings.System.getInt(c.getContentResolver(), "mhs_data_usage_month_start_billing", 1);
        return d < 1 || d > 31 ? 1 : d;
    }

    private static Calendar at(Calendar month, int day) {
        Calendar r = (Calendar) month.clone();
        r.set(Calendar.DAY_OF_MONTH, 1);
        r.set(Calendar.HOUR_OF_DAY, 0); r.set(Calendar.MINUTE, 0);
        r.set(Calendar.SECOND, 0); r.set(Calendar.MILLISECOND, 0);
        r.set(Calendar.DAY_OF_MONTH, Math.min(day, r.getActualMaximum(Calendar.DAY_OF_MONTH)));
        return r;
    }

    private static Calendar shifted(Calendar from, int months) {
        Calendar m = (Calendar) from.clone();
        m.set(Calendar.DAY_OF_MONTH, 1);
        m.add(Calendar.MONTH, months);
        return m;
    }

    static Calendar cycleStart(Context c) {
        Calendar now = Calendar.getInstance();
        Calendar s = at(now, startDay(c));
        return s.after(now) ? at(shifted(now, -1), startDay(c)) : s;
    }

    static Calendar cycleEnd(Context c) { return at(shifted(cycleStart(c), 1), startDay(c)); }

    @SuppressWarnings("deprecation")
    static long usedBytes(Context c) throws Exception {
        NetworkStatsManager m = c.getSystemService(NetworkStatsManager.class);
        NetworkStats.Bucket b = m.querySummaryForDevice(ConnectivityManager.TYPE_MOBILE, null,
                cycleStart(c).getTimeInMillis(), System.currentTimeMillis());
        return b == null ? 0 : b.getRxBytes() + b.getTxBytes();
    }
}
