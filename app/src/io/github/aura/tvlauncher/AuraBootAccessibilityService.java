package io.github.aura.tvlauncher;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.os.SystemClock;
import android.util.Log;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;
import java.util.ArrayList;

/** Optional boot hand-off and global key sounds. Key events always pass through. */
public final class AuraBootAccessibilityService extends AccessibilityService {
    private static final String TAG = "AuraTV";
    /** Resolved at runtime so one code base can be built under any applicationId. */
    private String ownPkg = "";
    private final Runnable verify = new Runnable() {
        @Override public void run() { verifyHandoff(); }
    };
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
        // The event and key subscriptions live in accessibility_service.xml.
        try {
            if (sfx == null) sfx = new Sfx(this);
        } catch (Throwable t) {
            Log.w(TAG, "sfx init failed: " + t.getClass().getSimpleName());
            sfx = null;
        }
        handoff();
    }

    private void stopHandoff() {
        BootPolicy.finish(this);
        handler.removeCallbacks(verify);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null) return;
        CharSequence pkg = event.getPackageName();
        if (pkg != null && pkg.length() > 0) foregroundPkg = pkg.toString();
        if (event.getEventType() == AccessibilityEvent.TYPE_VIEW_CLICKED
                || (event.getEventType() == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                && ownPkg.equals(foregroundPkg))) stopHandoff();

        // Global key tones for every other app. This firmware does not deliver filtered
        // key events, so cues are derived from the accessibility events every app emits:
        //   focus move -> switch, click -> confirm, returning to the previous window -> back
        int type = event.getEventType();
        if (sfx == null || !sfx.isEnabled()) {
            windowStack.clear();
            return;
        }
        if (ownPkg.equals(foregroundPkg)) {
            if (type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) trackWindow(event, false);
            return;
        }
        long now = SystemClock.elapsedRealtime();
        if (type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            boolean wentBack = trackWindow(event, true);
            if (wentBack && now >= keyEventUntil) {
                sfx.playBack();
                lastSound = now;

            }
            quietUntil = now + 350L;   // skip the focus burst when a screen appears
            return;
        }
        if (now < quietUntil || now < keyEventUntil) return;
        if (type == AccessibilityEvent.TYPE_VIEW_CLICKED) {
            sfx.playConfirm();
            lastSound = now;

        } else if (type == AccessibilityEvent.TYPE_VIEW_FOCUSED
                || type == AccessibilityEvent.TYPE_VIEW_SELECTED) {
            if (now - lastSound < 80L) return;   // never stack cues on fast scrolling
            sfx.playSwitch();
            lastSound = now;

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
        if (event != null && event.getAction() == KeyEvent.ACTION_DOWN) stopHandoff();
        if (event == null || sfx == null || !sfx.isEnabled()) return false;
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

    private void handoff() {
        handler.removeCallbacks(verify);
        if (!BootPolicy.pending(this)) return;
        handler.postDelayed(verify, 2000L);
        if (!BootPolicy.claim(this)) return;
        try {
            Intent i = new Intent(this, MainActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_CLEAR_TOP
                    | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            i.putExtra("boot_intro", true);
            startActivity(i);
        } catch (Throwable t) {
            Log.w(TAG, "boot a11y handoff failed (will retry): " + t.getClass().getSimpleName());
        }
    }

    private void verifyHandoff() {
        if (!BootPolicy.pending(this)) return;
        // MainActivity.onResume marks completion even without window events.
        handoff();
    }

    @Override
    public void onInterrupt() {
        stopHandoff();
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacks(verify);
        if (sfx != null) {
            try { sfx.release(); } catch (Throwable ignored) { }
            sfx = null;
        }
        super.onDestroy();
    }
}
