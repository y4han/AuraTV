package io.github.aura.tvlauncher;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.Drawable;

/**
 * Main + accent aurora palettes. Presets come from the launcher's fixed brand table;
 * apps without a preset get their main colour from the icon (dominant saturated hue),
 * with an analogous accent. Achromatic icons or failed extraction fall back to deep grey.
 */
final class BrandPalette {
    static final int FALLBACK_MAIN = 0xFF2A2A33;
    static final int FALLBACK_ACCENT = 0xFF3F3F4D;

    static final class Resolved {
        final int main;
        final int accent;
        final String source; // preset | icon | fallback

        Resolved(int main, int accent, String source) {
            this.main = main;
            this.accent = accent;
            this.source = source;
        }
    }

    private BrandPalette() {}

    static Resolved resolve(int presetMain, int presetAccent, Drawable icon) {
        if (presetMain != 0) {
            int accent = presetAccent != 0 ? presetAccent : deriveAccent(presetMain);
            return new Resolved(presetMain, accent, "preset");
        }
        int extracted = extractFromIcon(icon);
        if (extracted != 0) {
            return new Resolved(extracted, deriveAccent(extracted), "icon");
        }
        return new Resolved(FALLBACK_MAIN, FALLBACK_ACCENT, "fallback");
    }

    /** Analogous, slightly brighter accent so main and accent fuse naturally in the aurora. */
    static int deriveAccent(int main) {
        float[] hsv = new float[3];
        Color.colorToHSV(main, hsv);
        float h = (hsv[0] + 34f) % 360f;
        float s = Math.max(0.55f, Math.min(0.96f, hsv[1] * 1.04f + 0.03f));
        float v = Math.max(0.70f, Math.min(1.0f, hsv[2] * 1.06f + 0.03f));
        return Color.HSVToColor(new float[]{h, s, v});
    }

    /**
     * Weighted dominant saturated hue from the icon (48x48 sample). Returns 0 when the
     * icon is achromatic, nearly transparent, or extraction fails.
     */
    static int extractFromIcon(Drawable icon) {
        if (icon == null) return 0;
        final int n = 48;
        Bitmap bmp;
        try {
            bmp = Ui.drawableToBitmapCentered(icon, n);
        } catch (Throwable t) {
            return 0;
        }
        int[] pixels = new int[n * n];
        bmp.getPixels(pixels, 0, n, 0, 0, n, n);
        bmp.recycle();

        float[] score = new float[24];
        float[] sumR = new float[24];
        float[] sumG = new float[24];
        float[] sumB = new float[24];
        float[] sumS = new float[24];
        float[] sumV = new float[24];
        float[] wsum = new float[24];
        int[] count = new int[24];
        float[] hsv = new float[3];
        for (int p : pixels) {
            int a = Color.alpha(p);
            if (a < 180) continue;
            int r = Color.red(p), g = Color.green(p), b = Color.blue(p);
            Color.RGBToHSV(r, g, b, hsv);
            float h = hsv[0], s = hsv[1], v = hsv[2];
            if (s < 0.30f || v < 0.24f || v > 0.97f) continue;
            if (v > 0.88f && s < 0.45f) continue;
            int bucket = Math.min(23, (int) (h / 15f));
            float w = s * (0.45f + 0.55f * v) * (a / 255f);
            score[bucket] += w;
            sumR[bucket] += r * w;
            sumG[bucket] += g * w;
            sumB[bucket] += b * w;
            sumS[bucket] += s * w;
            sumV[bucket] += v * w;
            wsum[bucket] += w;
            count[bucket]++;
        }
        int best = -1;
        float bestScore = 0f;
        for (int i = 0; i < 24; i++) {
            if (count[i] < 4) continue;
            if (score[i] > bestScore) {
                bestScore = score[i];
                best = i;
            }
        }
        if (best < 0 || wsum[best] <= 0f) return 0;
        int r = Math.round(sumR[best] / wsum[best]);
        int g = Math.round(sumG[best] / wsum[best]);
        int b = Math.round(sumB[best] / wsum[best]);
        float sat = sumS[best] / wsum[best];
        if (sat < 0.28f || Math.max(r, Math.max(g, b)) < 56) return 0;
        return Color.rgb(r, g, b);
    }
}
