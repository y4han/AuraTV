package io.github.aura.tvlauncher;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.SoundPool;
import android.util.Log;

/**
 * Key tones for Aura TV - the stock Hisense "喜上眉梢" (Upbeat) theme, replayed by Aura.
 *
 * Why this exists (Hisense VIDAA, Android 8, VIDAA_TV):
 * On this firmware the system-wide key tone provider is packaged inside
 * com.hisense.business.ad / com.hisense.service.ad. Once those AD packages are
 * disabled - which is the whole point of this project - tapping the D-pad in Settings,
 * in video apps or anywhere outside Aura plays nothing at all. Android's own
 * sound_effects_enabled path is wired to the Hisense theme player rather than to
 * framework-res, so it falls silent as well; only the theme preview inside
 * VIDAA's own sound page still makes a noise, because it plays the OGG directly.
 *
 * The stock files live in /system/media/audio/ui/hisense_{focus,select,dismiss}{1,2,3}.ogg
 * and the Settings resource array is
 *     audio_themes = [Upbeat, Space Age, Gizmo]   // 喜上眉梢 / 太空时代 / 机械达人
 * so index 1 is 喜上眉梢: hisense_focus1 / hisense_select1 / hisense_dismiss1.
 * Those three are bundled as R.raw.sfx_hs_focus / sfx_hs_select / sfx_hs_dismiss so
 * Aura can reproduce the exact stock timbre without re-enabling the advertising
 * packages. One stream only: a new cue stops the previous one.
 */
final class Sfx {
    private static final String TAG = "AuraTV";

    private final SoundPool pool;
    private final int focusId;
    private final int selectId;
    private final int dismissId;
    private boolean enabled = true;
    private int streamId = 0;
    private float gain = 1.0f;

    Sfx(Context context) {
        AudioAttributes attrs = new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build();
        pool = new SoundPool.Builder().setMaxStreams(1).setAudioAttributes(attrs).build();
        focusId = pool.load(context, R.raw.sfx_hs_focus, 1);
        selectId = pool.load(context, R.raw.sfx_hs_select, 1);
        dismissId = pool.load(context, R.raw.sfx_hs_dismiss, 1);
    }

    void setEnabled(boolean enabled) {
        this.enabled = enabled;
        if (!enabled) stop();
    }

    /** 0.0 - 1.0 loudness applied on top of the stock Hisense tone. */
    void setGain(float gain) {
        this.gain = gain < 0f ? 0f : (gain > 1f ? 1f : gain);
    }

    /** D-pad / focus movement. */
    void playSwitch() {
        play(focusId, "focus");
    }

    /** OK / click. */
    void playConfirm() {
        play(selectId, "select");
    }

    /** Back / dismiss. */
    void playBack() {
        play(dismissId, "dismiss");
    }

    private void play(int id, String cue) {
        if (!enabled || id == 0) return;
        try {
            stop();
            streamId = pool.play(id, gain, gain, 1, 0, 1f);
            Log.i(TAG, "sfx " + cue + " stream=" + streamId);
        } catch (Throwable ignored) {
            streamId = 0;
        }
    }

    private void stop() {
        if (streamId != 0) {
            try {
                pool.stop(streamId);
            } catch (Throwable ignored) {
            }
            streamId = 0;
        }
    }

    void release() {
        stop();
        try {
            pool.release();
        } catch (Throwable ignored) {
        }
    }
}
