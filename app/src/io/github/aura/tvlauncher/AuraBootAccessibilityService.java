package io.github.aura.tvlauncher;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.Intent;
import android.os.SystemClock;
import android.util.Log;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;
import java.util.ArrayList;

/**
 * Two jobs, both lightweight and reversible:
 *  1) Boot hand-off: Hisense firmware always starts LiveTV before any third-party HOME
 *     app. During the first 20 s after boot this service watches for that LiveTV window
 *     and brings Aura to the front immediately. It fires once per boot only, so manually
 *     opening HDMI / LiveTV later is never affected.
 *  2) Global key tones: the stock key-tone provider (com.hisense.business.ad, kept
 *     disabled to block shopping ads) no longer supplies sounds, so this service plays
 *     Aura's own Apple TV cues for D-pad / OK / Back in every other app (settings, video
 *     apps ...). Inside Aura itself it stays silent because the launcher plays its own
 *     cues. Key events are never consumed - only listened to.
 */
public final class AuraBootAccessibilityService extends AccessibilityService {
    private static final String TAG = "AuraTV";
    /** Resolved at runtime so one code base can be built under any applicationId. */
    private String ownPkg = "";
    private static final long BOOT_WINDOW_MS = 90000L;

    private boolean done;
    private long lastHandoffMs;
    private int handoffAttempts;
    private final android.os.Handler handler =
            new android.os.Handler(android.os.Looper.getMainLooper());
    private Sfx sfx;
    private String foregroundPkg = "";
    private long quietUntil;
    private long lastSound;
    /** Suppresses the accessibility event that follows a filtered key press. */
    private long keyEventUntil;
    private final ArrayList<String> windowStack = new ArrayList<String>();

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        ownPkg = getPackageName();
        try {
            AccessibilityServiceInfo info = getServiceInfo();
            info.flags |= AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS;
            info.eventTypes |= AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                    | AccessibilityEvent.TYPE_VIEW_FOCUSED
                    | AccessibilityEvent.TYPE_VIEW_CLICKED
                    | AccessibilityEvent.TYPE_VIEW_SELECTED;
            info.packageNames = null;
            setServiceInfo(info);
        } catch (Throwable t) {
            Log.w(TAG, "a11y config failed: " + t);
        }
        // The stock Hisense key-tone provider lives inside the disabled AD packages, so
        // nothing plays system-wide once they are off (see Sfx.java). This service now
        // supplies the very same 喜上眉梢 tones to every other app as well.
        try {
            if (sfx == null) sfx = new Sfx(this);
        } catch (Throwable t) {
            Log.w(TAG, "sfx init failed: " + t);
            sfx = null;
        }
        if (!done && SystemClock.elapsedRealtime() < BOOT_WINDOW_MS) {
            handoff("service connected");
        }
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null) return;
        CharSequence pkg = event.getPackageName();
        if (pkg != null && pkg.length() > 0) foregroundPkg = pkg.toString();
        if (!done && SystemClock.elapsedRealtime() <= BOOT_WINDOW_MS
                && pkg != null && pkg.length() > 0
                && !ownPkg.equals(foregroundPkg)
                && foregroundPkg.indexOf("inputmethod") < 0) {
            handoff("boot window: " + foregroundPkg);
        }

        // Global key tones for every other app. This firmware does not deliver filtered
        // key events, so cues are derived from the accessibility events every app emits:
        //   focus move -> switch, click -> confirm, returning to the previous window -> back
        int type = event.getEventType();
        if (sfx == null || ownPkg.equals(foregroundPkg)) {
            if (type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) trackWindow(event, false);
            return;
        }
        long now = SystemClock.elapsedRealtime();
        if (type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            boolean wentBack = trackWindow(event, true);
            if (wentBack) {
                sfx.playBack();
                lastSound = now;
                Log.i(TAG, "global key: back in " + foregroundPkg);
            }
            quietUntil = now + 350L;   // skip the focus burst when a screen appears
            return;
        }
        if (now < quietUntil || now < keyEventUntil) return;
        if (type == AccessibilityEvent.TYPE_VIEW_CLICKED) {
            sfx.playConfirm();
            lastSound = now;
            Log.i(TAG, "global key: confirm in " + foregroundPkg);
        } else if (type == AccessibilityEvent.TYPE_VIEW_FOCUSED
                || type == AccessibilityEvent.TYPE_VIEW_SELECTED) {
            if (now - lastSound < 80L) return;   // never stack cues on fast scrolling
            sfx.playSwitch();
            lastSound = now;
            Log.i(TAG, "global key: switch in " + foregroundPkg);
        }
    }

    /**
     * Keeps a short history of windows. A window change that lands on the entry right
     * below the current one is a "back" navigation (activity pop, dialog dismissed,
     * returning to the previous app). Returns true when that happened.
     */
    private boolean trackWindow(AccessibilityEvent event, boolean allowBack) {
        CharSequence cls = event.getClassName();
        String key = foregroundPkg + "/" + (cls == null ? "" : cls.toString());
        int n = windowStack.size();
        if (n >= 2 && key.equals(windowStack.get(n - 2))) {
            windowStack.remove(n - 1);
            return allowBack;
        }
        if (n >= 1 && key.equals(windowStack.get(n - 1))) return false;
        windowStack.add(key);
        if (windowStack.size() > 24) windowStack.remove(0);
        return false;
    }

    /** Optional listen-only key hook; some firmware never delivers filtered keys. */
    @Override
    public boolean onKeyEvent(KeyEvent event) {
        if (event == null || sfx == null) return false;
        if (event.getAction() != KeyEvent.ACTION_DOWN || event.getRepeatCount() > 0) return false;
        if (ownPkg.equals(foregroundPkg)) return false;
        // Same echo, opposite order: if the app already reacted with an event cue
        // (some apps emit focus/click before the key reaches us) stay silent here.
        if (SystemClock.elapsedRealtime() - lastSound < 260L) return false;
        // A physical key produces BOTH the filtered key event and, a moment later, the
        // focus/click event the app emits in reaction to it. Whichever arrives first
        // plays the cue; keyEventUntil suppresses the follow-up from onAccessibilityEvent
        // so a single press never fires twice.
        boolean played = false;
        switch (event.getKeyCode()) {
            case KeyEvent.KEYCODE_DPAD_UP:
            case KeyEvent.KEYCODE_DPAD_DOWN:
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_DPAD_RIGHT:
            case KeyEvent.KEYCODE_MENU:
                sfx.playSwitch();
                played = true;
                break;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_NUMPAD_ENTER:
                sfx.playConfirm();
                played = true;
                break;
            case KeyEvent.KEYCODE_BACK:
                sfx.playBack();
                played = true;
                break;
            default:
                break;
        }
        if (played) {
            long now = SystemClock.elapsedRealtime();
            lastSound = now;
            keyEventUntil = now + 260L;   // swallow the event-derived echo
        }
        return false;
    }

    private void handoff(String why) {
        if (done) return;
        long now = SystemClock.elapsedRealtime();
        if (now > BOOT_WINDOW_MS || handoffAttempts >= 40) {
            done = true;
            return;
        }
        if (now - lastHandoffMs < 1500L) return;
        lastHandoffMs = now;
        handoffAttempts++;
        Log.i(TAG, "boot a11y: " + why + ", attempt=" + handoffAttempts);
        try {
            Intent i = new Intent(this, MainActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_CLEAR_TOP
                    | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            i.putExtra("boot_intro", true);
            startActivity(i);
        } catch (Throwable t) {
            Log.w(TAG, "boot a11y handoff failed (will retry): " + t);
        }
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                verifyHandoff();
            }
        }, 2000L);
    }

    private void verifyHandoff() {
        if (done) return;
        String current = foregroundPkg;
        try {
            android.view.accessibility.AccessibilityNodeInfo root = getRootInActiveWindow();
            if (root != null) {
                CharSequence p = root.getPackageName();
                if (p != null && p.length() > 0) current = p.toString();
                root.recycle();
            }
        } catch (Throwable ignored) { }
        if (ownPkg.equals(current)) {
            done = true;
            Log.i(TAG, "boot a11y: Aura foreground confirmed, handoff complete");
        } else if (SystemClock.elapsedRealtime() <= BOOT_WINDOW_MS) {
            handoff("retry (current=" + current + ")");
        }
    }

    @Override
    public void onInterrupt() {
        // nothing to undo
    }

    @Override
    public void onDestroy() {
        if (sfx != null) {
            try { sfx.release(); } catch (Throwable ignored) { }
            sfx = null;
        }
        super.onDestroy();
    }
}
