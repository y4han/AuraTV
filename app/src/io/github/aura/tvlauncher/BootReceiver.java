package io.github.aura.tvlauncher;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

/**
 * Starts Aura TV automatically after the TV finishes booting so the user does not have
 * to press HOME on the stock tuner / LiveTV screen. MainActivity receives the
 * "boot_intro" extra and plays the short Aura boot transition.
 */
public class BootReceiver extends BroadcastReceiver {
    private static final String TAG = "AuraTV";

    @Override
    public void onReceive(final Context context, Intent intent) {
        final String action = intent != null ? intent.getAction() : null;
        if (action == null) return;
        if (!Intent.ACTION_BOOT_COMPLETED.equals(action)
                && !"android.intent.action.QUICKBOOT_POWERON".equals(action)
                && !"android.intent.action.USER_UNLOCKED".equals(action)) {
            return;
        }
        if ("android.intent.action.USER_UNLOCKED".equals(action)) {
            int user = intent.getIntExtra("android.intent.extra.user_handle", 0);
            if (user != 0) return;
        }
        if (!BootPolicy.pending(context)) return;
        final PendingResult pending = goAsync();
        // Give the firmware a moment to settle its own post-boot activities first.
        new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
            @Override
            public void run() {
                try {
                    if (!BootPolicy.claim(context)) return;
                    Intent i = new Intent(context, MainActivity.class);
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                            | Intent.FLAG_ACTIVITY_CLEAR_TOP
                            | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                    i.putExtra("boot_intro", true);
                    Log.i(TAG, "boot receiver: starting Aura TV");
                    context.startActivity(i);
                } catch (Throwable t) {
                    Log.w(TAG, "boot receiver start failed: " + t.getClass().getSimpleName());
                } finally {
                    try { pending.finish(); } catch (Throwable ignored) { }
                }
            }
        }, 120L);
    }
}
