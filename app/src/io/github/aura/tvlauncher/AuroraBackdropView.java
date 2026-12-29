package io.github.aura.tvlauncher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.Shader;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.util.Log;
import android.view.View;

/**
 * Layer 1: live aurora built from three drifting, breathing radial glows (main, accent,
 * bridge) on a deep night base. Rendered into a 480x270 soft buffer and bilinearly
 * upscaled to 1080p. Deliberately NO grain / noise overlay: large radii and smooth
 * multi-stop falloffs keep the background clean and band-free.
 *
 * 24 fps rendering, 400 ms smooth palette transitions, flow stops after three idle
 * minutes and wakes on the next remote key. No particles, no video, no network.
 */
final class AuroraBackdropView extends View {
    private static final String TAG = "AuraTV";
    private static final int FW = 480;
    private static final int FH = 270;
    private static final long FRAME_MS = 41L;       // ~24 fps (red line: 20-30 fps)
    private static final long PALETTE_MS = 400L;
    private static final long IDLE_MS = 180000L;

    private final Bitmap frame = Bitmap.createBitmap(FW, FH, Bitmap.Config.ARGB_8888);
    private final Canvas frameCanvas = new Canvas(frame);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
    private final Paint vignettePaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
    private final Paint blitPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Rect dst = new Rect();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final long startMs = SystemClock.uptimeMillis();
    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (!running || !attached) return;
            long now = SystemClock.uptimeMillis();
            if (!paletteAnimating && now - lastWakeMs > IDLE_MS) {
                running = false;
                Log.i(TAG, "aurora idle: flow paused");
                return;
            }
            long spend0 = SystemClock.uptimeMillis();
            renderFrame(now);
            invalidate();
            long spent = SystemClock.uptimeMillis() - spend0;
            // Fixed 41 ms cadence (≈24 fps): subtract render cost instead of adding to it.
            handler.postDelayed(this, Math.max(1L, FRAME_MS - spent));
        }
    };

    private long lastWakeMs = startMs;
    private boolean attached;
    private boolean running;
    private boolean paletteAnimating;
    private long paletteStartMs;

    private int targetMain = 0xFF2A2A33;
    private int targetAccent = 0xFF3F3F4D;
    private int fromMain = targetMain;
    private int fromAccent = targetAccent;
    private int curMain = targetMain;
    private int curAccent = targetAccent;

    private long renderCostAccum;
    private int renderCostFrames;

    AuroraBackdropView(Context context) {
        this(context, null);
    }

    AuroraBackdropView(Context context, AttributeSet attrs) {
        super(context, attrs);
        setWillNotDraw(false);
        blitPaint.setFilterBitmap(true);
        float cx = FW * 0.44f;
        float cy = FH * 0.42f;
        float radius = (float) Math.sqrt(FW * FW + FH * FH) * 0.68f;
        vignettePaint.setShader(new RadialGradient(cx, cy, radius,
                new int[]{0x00000000, 0x00000000, 0x1C000000, 0x60000000},
                new float[]{0f, 0.56f, 0.82f, 1f}, Shader.TileMode.CLAMP));
    }

    /** Palette for the focused app; colors ease over 400 ms from live values. */
    void setPalette(int main, int accent, boolean animate) {
        wake();
        long now = SystemClock.uptimeMillis();
        if (!animate) {
            targetMain = fromMain = curMain = main;
            targetAccent = fromAccent = curAccent = accent;
            paletteAnimating = false;
        } else {
            if (!paletteAnimating && main == targetMain && accent == targetAccent) return;
            fromMain = curMain;
            fromAccent = curAccent;
            targetMain = main;
            targetAccent = accent;
            paletteStartMs = now;
            paletteAnimating = true;
        }
        if (!running) {
            renderFrame(now);
            invalidate();
        }
        if (attached && !running) startLoop();
    }

    void wake() {
        lastWakeMs = SystemClock.uptimeMillis();
        if (attached && !running) startLoop();
    }

    void pause() {
        running = false;
        handler.removeCallbacks(tick);
    }

    void resume() {
        wake();
    }

    private void startLoop() {
        if (running || !attached) return;
        running = true;
        handler.removeCallbacks(tick);
        handler.post(tick);
    }

    private void renderFrame(long now) {
        long t0 = SystemClock.uptimeMillis();
        if (paletteAnimating) {
            float f = Math.max(0f, Math.min(1f, (now - paletteStartMs) / (float) PALETTE_MS));
            float e = f * f * (3f - 2f * f);
            curMain = Ui.blend(fromMain, targetMain, e);
            curAccent = Ui.blend(fromAccent, targetAccent, e);
            if (f >= 1f) {
                curMain = targetMain;
                curAccent = targetAccent;
                paletteAnimating = false;
            }
        }
        float t = (now - startMs) / 1000f;
        Canvas c = frameCanvas;
        c.drawColor(0xFF04050B);

        // Glow 1 — main brand colour, large and soft in the left / middle field.
        float b1 = 0.84f + 0.16f * (float) Math.sin(t * 0.78f);
        float cx1 = FW * (0.24f + 0.068f * (float) Math.sin(t * 0.142f));
        float cy1 = FH * (0.41f + 0.082f * (float) Math.cos(t * 0.116f));
        drawGlow(c, cx1, cy1, FW * 0.74f * b1, FH * 0.99f * b1, curMain, 232, 0.30f, 0.64f, 0.86f);

        // Glow 2 — accent colour, large and soft lower-right, breathing out of phase.
        float b2 = 0.82f + 0.18f * (float) Math.sin(t * 0.68f + 1.9f);
        float cx2 = FW * (0.80f + 0.068f * (float) Math.cos(t * 0.125f + 0.4f));
        float cy2 = FH * (0.74f + 0.078f * (float) Math.sin(t * 0.134f + 1.0f));
        drawGlow(c, cx2, cy2, FW * 0.66f * b2, FH * 0.93f * b2, curAccent, 220, 0.28f, 0.62f, 0.85f);

        // Glow 3 — luminous bridge between both colors, floating high and centre.
        float b3 = 0.74f + 0.26f * (float) Math.sin(t * 0.62f + 0.7f);
        int mix = Ui.blend(curMain, curAccent, 0.50f);
        int highlight = Ui.blend(mix, 0xFFFFFFFF, 0.12f);
        float cx3 = FW * (0.52f + 0.095f * (float) Math.sin(t * 0.100f + 1.3f));
        float cy3 = FH * (0.19f + 0.085f * (float) Math.sin(t * 0.150f + 0.2f));
        drawGlow(c, cx3, cy3, FW * 0.54f * b3, FH * 0.70f * b3, highlight, 138, 0.26f, 0.60f, 0.84f);

        // Gentle shade behind the title zone + soft corner vignette, both smooth.
        drawSoftShade(c, FW * 0.69f, FH * 0.42f, FW * 0.42f, FH * 0.38f, 0x3D000000);
        c.drawRect(0, 0, FW, FH, vignettePaint);

        long cost = SystemClock.uptimeMillis() - t0;
        renderCostAccum += cost;
        renderCostFrames++;
        if (renderCostFrames >= 120) {
            Log.i(TAG, String.format("aurora avgRenderMs=%.2f", renderCostAccum / (float) renderCostFrames));
            renderCostAccum = 0;
            renderCostFrames = 0;
        }
    }

    private void drawGlow(Canvas c, float cx, float cy, float rx, float ry, int color,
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
        c.save();
        c.translate(cx, cy);
        c.scale(rx, ry);
        c.drawCircle(0f, 0f, 1f, glowPaint);
        c.restore();
    }

    private void drawSoftShade(Canvas c, float cx, float cy, float rx, float ry, int color) {
        int a = Color.alpha(color);
        int rgb = color & 0x00FFFFFF;
        glowPaint.setShader(new RadialGradient(0f, 0f, 1f,
                new int[]{(a << 24) | rgb, ((a * 55 / 100) << 24) | rgb,
                        ((a * 12 / 100) << 24) | rgb, 0x00000000},
                new float[]{0f, 0.42f, 0.75f, 1f}, Shader.TileMode.CLAMP));
        glowPaint.setDither(true);
        c.save();
        c.translate(cx, cy);
        c.scale(rx, ry);
        c.drawCircle(0f, 0f, 1f, glowPaint);
        c.restore();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        dst.set(0, 0, w, h);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        canvas.drawBitmap(frame, null, dst, blitPaint);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        attached = true;
        startLoop();
    }

    @Override
    protected void onDetachedFromWindow() {
        attached = false;
        running = false;
        handler.removeCallbacks(tick);
        super.onDetachedFromWindow();
    }
}
