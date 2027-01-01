package io.github.aura.tvlauncher;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.provider.Settings;

/** Receiver, service and Activity run on the same main thread, per applicationId. */
final class BootPolicy {
    private static final String ENABLED = "auto_start";
    private static final String FINISHED = "finished_boot";
    private static final long WINDOW = 90000L;
    private static boolean finished;
    private static int attempts;
    private static long nextAttempt;

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("aura_prefs", Context.MODE_PRIVATE);
    }

    static boolean enabled(Context c) {
        return prefs(c).getBoolean(ENABLED, true);
    }

    static void setEnabled(Context c, boolean enabled) {
        prefs(c).edit().putBoolean(ENABLED, enabled).apply();
        finish(c); // Changing the preference must never interrupt this session.
    }

    private static int boot(Context c) {
        try {
            return Settings.Global.getInt(c.getContentResolver(), "boot_count", -1);
        } catch (RuntimeException unavailable) {
            return -1;
        }
    }

    static void finish(Context c) {
        if (finished) return;
        finished = true;
        if (SystemClock.elapsedRealtime() >= WINDOW) return;
        int id = boot(c);
        if (id >= 0) prefs(c).edit().putInt(FINISHED, id).apply();
    }

    static boolean pending(Context c) {
        if (finished || SystemClock.elapsedRealtime() >= WINDOW || attempts >= 3) return false;
        if (!enabled(c)) return false;
        int id = boot(c);
        if (id >= 0 && prefs(c).getInt(FINISHED, -1) == id) finished = true;
        return !finished;
    }

    static boolean claim(Context c) {
        long now = SystemClock.elapsedRealtime();
        if (now < nextAttempt || !pending(c)) return false;
        nextAttempt = now + 1500L;
        if (++attempts == 3) finish(c);
        return true;
    }
}
