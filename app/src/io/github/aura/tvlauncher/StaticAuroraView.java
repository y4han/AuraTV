package io.github.aura.tvlauncher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.Shader;
import android.view.View;

/**
 * Single-frame, completely static sibling of AuroraBackdropView for panels such as
 * the settings page. Same three-glow composition, same palette, same soft falloff,
 * but rendered once and never animated (no timers, no per-frame work).
 */
final class StaticAuroraView extends View {
    private static final int FW = 480;
    private static final int FH = 270;
    private final Bitmap frame = Bitmap.createBitmap(FW, FH, Bitmap.Config.ARGB_8888);
    private final Canvas fc = new Canvas(frame);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
    private final Paint blitPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Rect dst = new Rect();
    private boolean painted;

    StaticAuroraView(Context context) {
        super(context);
        setWillNotDraw(false);
    }

    /** Paints one static frame for the given palette; call again to repaint. */
    void setPalette(int main, int accent) {
        fc.drawColor(0xFF04050B);
        // Same proportions as the live aurora at its neutral moment.
        drawGlow(FW * 0.26f, FH * 0.42f, FW * 0.70f, FH * 0.93f, main, 220, 0.30f, 0.64f, 0.86f);
        drawGlow(FW * 0.80f, FH * 0.74f, FW * 0.63f, FH * 0.89f, accent, 205, 0.28f, 0.62f, 0.85f);
        int mix = Ui.blend(main, accent, 0.50f);
        int highlight = Ui.blend(mix, 0xFFFFFFFF, 0.12f);
        drawGlow(FW * 0.54f, FH * 0.20f, FW * 0.50f, FH * 0.66f, highlight, 128, 0.26f, 0.60f, 0.84f);
        painted = true;
        invalidate();
    }

    private void drawGlow(float cx, float cy, float rx, float ry, int color,
                          int centerAlpha, float s1, float s2, float s3) {
        int rgb = color & 0x00FFFFFF;
        int a0 = (Math.max(0, Math.min(255, centerAlpha)) << 24) | rgb;
        int a1 = (Math.round(centerAlpha * 0.66f) << 24) | rgb;
        int a2 = (Math.round(centerAlpha * 0.26f) << 24) | rgb;
        int a3 = (Math.round(centerAlpha * 0.06f) << 24) | rgb;
        glowPaint.setShader(new RadialGradient(0f, 0f, 1f,
                new int[]{a0, a1, a2, a3, 0x00000000},
                new float[]{0f, s1, s2, s3, 1f}, Shader.TileMode.CLAMP));
        glowPaint.setDither(true);
        fc.save();
        fc.translate(cx, cy);
        fc.scale(rx, ry);
        fc.drawCircle(0f, 0f, 1f, glowPaint);
        fc.restore();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        dst.set(0, 0, w, h);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (painted) canvas.drawBitmap(frame, null, dst, blitPaint);
    }
}
