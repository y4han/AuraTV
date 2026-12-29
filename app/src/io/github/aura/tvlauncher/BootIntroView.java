package io.github.aura.tvlauncher;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.View;
import android.view.animation.LinearInterpolator;

/**
 * Aura boot intro (static poster -> living motion), total ~2.6 s on cold start only.
 *
 * The Hisense custom boot picture is rendered offline from the exact same geometry
 * as frame t = 0 below, so the TV's static picture continues seamlessly into this
 * animation with no jump or redraw:
 *   - white base washed with very pale pastel aurora glows + three silky light veils
 *   - centre wordmark "y4han" in Quicksand Bold (rounded geometric, wide tracking)
 *   - liquid-glass carbon grey lettering: layered soft shadow, graphite gradient body,
 *     bright glass highlight on the upper part of each glyph, iridescent rim sheen
 *   - below: fine horizon hairline with tiny end ticks and a quiet "AURA TV" micro mark
 * On start (t = 0) the frame is identical to the boot picture, then:
 *   - the aurora wakes up and drifts, faint ripple rings expand from the mark
 *   - two glass sheens (white + cool/warm iridescent) sweep across the wordmark
 *   - the wordmark breathes by a hair (0.4 %), the horizon hairline carries a light glint
 *   - from 86 % the whole overlay dissolves into the desk while home content rises
 * Any key skips (handled by MainActivity calling skip()); settings can disable it.
 */
final class BootIntroView extends View {
    interface Listener {
        void onReveal();    // fade to desk starts: bring home content in
        void onFinished();  // overlay fully transparent: remove view
    }

    private static final long DURATION_MS = 2600L;
    private static final float FADE_START = 0.86f;  // 2.24 s, then 0.36 s dissolve

    private static final int COL_BG = 0xFFF8F9FB;
    private static final int COL_AURORA_CYAN = 0xFFA6EBFF;
    private static final int COL_AURORA_VIOLET = 0xFFD3C8FF;
    private static final int COL_AURORA_PEACH = 0xFFFFDCC8;
    private static final int COL_AURORA_MINT = 0xFFC8F5E6;
    private static final String WORD = "y4han";

    private final Listener listener;
    private final float density;
    private final float scaledDensity;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
    private final Paint textFill = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final Paint textHi = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final Paint textShadow = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final Paint capPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final Path clipPath = new Path();
    private final Path wordPath = new Path();
    private final Path tmpPath = new Path();
    private final Path ribbonPath = new Path();
    private final float[] glyphW = new float[WORD.length()];

    private Typeface typeface;
    private float tracking;
    private float totalW;
    private float leftX;
    private float baselineY;
    private float textTopY;
    private float textBottomY;
    private float textH;
    private float inkTopY;
    private float inkBottomY;
    private float inkH;
    private boolean laidOut;

    private ValueAnimator animator;
    private float t;
    private boolean revealed;
    private boolean finished;

    BootIntroView(Context context, Listener listener) {
        super(context);
        this.listener = listener;
        density = context.getResources().getDisplayMetrics().density;
        scaledDensity = context.getResources().getDisplayMetrics().scaledDensity;
        setWillNotDraw(false);
        fill.setDither(true);
        stroke.setDither(true);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        try {
            typeface = Typeface.createFromAsset(context.getAssets(), "fonts/Quicksand-Bold.ttf");
        } catch (Throwable ignored) {
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD);
        }
        textFill.setTypeface(typeface);
        textHi.setTypeface(typeface);
        textShadow.setTypeface(typeface);
    }

    void start() {
        if (animator != null) return;
        animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(DURATION_MS);
        animator.setInterpolator(new LinearInterpolator());
        animator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator a) {
                t = (float) a.getAnimatedValue();
                if (!revealed && t >= FADE_START) {
                    revealed = true;
                    if (listener != null) listener.onReveal();
                }
                invalidate();
            }
        });
        animator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator a) {
                if (finished) return;
                finished = true;
                if (listener != null) listener.onFinished();
            }
        });
        animator.start();
    }

    void cancel() {
        if (animator != null) {
            animator.removeAllListeners();
            animator.cancel();
            animator = null;
        }
    }

    private static float clamp01(float v) { return v < 0f ? 0f : (v > 1f ? 1f : v); }

    private static float span(float t, float a, float b) { return clamp01((t - a) / (b - a)); }

    private static float smooth(float v) { v = clamp01(v); return v * v * (3f - 2f * v); }

    private static float easeInOut(float v) {
        v = clamp01(v);
        return v < 0.5f ? 4f * v * v * v : 1f - (float) Math.pow(-2f * v + 2f, 3f) / 2f;
    }

    private static float easeOut(float v) { float i = 1f - clamp01(v); return 1f - i * i * i; }

    private static int withAlpha(int color, float alpha) {
        int a = Math.round(255f * clamp01(alpha));
        return (a << 24) | (color & 0x00FFFFFF);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        layoutType(w, h);
    }

    private void layoutType(float w, float h) {
        float sizeSp = 156f;
        for (int pass = 0; pass < 4; pass++) {
            textFill.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sizeSp,
                    getResources().getDisplayMetrics()));
            textHi.setTextSize(textFill.getTextSize());
            textShadow.setTextSize(textFill.getTextSize());
            tracking = density * (15f + sizeSp * 0.020f);
            textFill.getTextWidths(WORD, glyphW);
            totalW = tracking * (WORD.length() - 1);
            for (float gw : glyphW) totalW += gw;
            float maxW = w * 0.64f;
            if (totalW <= maxW) break;
            sizeSp *= maxW / totalW;
        }
        textFill.getTextWidths(WORD, glyphW);
        totalW = tracking * (WORD.length() - 1);
        for (float gw : glyphW) totalW += gw;
        leftX = (w - totalW) * 0.5f;

        Paint.FontMetrics fm = textFill.getFontMetrics();
        float cy = h * 0.49f;
        baselineY = cy - (fm.ascent + fm.descent) * 0.5f;
        textTopY = baselineY + fm.ascent;
        textBottomY = baselineY + fm.descent;
        textH = textBottomY - textTopY;

        // outline of the complete wordmark for clipping the glass sheens
        wordPath.reset();
        float x = leftX;
        for (int i = 0; i < WORD.length(); i++) {
            tmpPath.reset();
            textFill.getTextPath(WORD, i, i + 1, x, baselineY, tmpPath);
            wordPath.addPath(tmpPath);
            x += glyphW[i] + tracking;
        }
        android.graphics.Rect ink = new android.graphics.Rect();
        textFill.getTextBounds(WORD, 0, WORD.length(), ink);
        inkTopY = baselineY + ink.top;
        inkBottomY = baselineY + ink.bottom;
        inkH = inkBottomY - inkTopY;

        capPaint.setTypeface(typeface);
        capPaint.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 11.5f,
                getResources().getDisplayMetrics()));
        laidOut = true;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        final float w = getWidth();
        final float h = getHeight();
        if (!laidOut) layoutType(w, h);

        float master = 1f - smooth(span(t, FADE_START, 1.0f));
        if (master <= 0.001f) return;
        int layer = -1;
        if (master < 0.999f) layer = canvas.saveLayerAlpha(0f, 0f, w, h, Math.round(255f * master));

        // ---- layer 1: white base + pale drifting aurora glows --------------------
        canvas.drawColor(COL_BG);
        float drift = t * 2.3f;
        drawGlow(canvas, w * (0.27f + 0.020f * (float) Math.sin(drift)), h * (0.30f + 0.030f * (float) Math.cos(drift * 0.8f)),
                w * 0.36f, h * 0.50f, COL_AURORA_CYAN, 0.36f);
        drawGlow(canvas, w * (0.75f + 0.022f * (float) Math.cos(drift * 0.7f)), h * (0.28f + 0.024f * (float) Math.sin(drift * 1.05f)),
                w * 0.32f, h * 0.46f, COL_AURORA_VIOLET, 0.30f);
        drawGlow(canvas, w * (0.64f + 0.015f * (float) Math.sin(drift * 0.6f)), h * 0.84f,
                w * 0.38f, h * 0.42f, COL_AURORA_PEACH, 0.24f);
        drawGlow(canvas, w * (0.16f + 0.015f * (float) Math.cos(drift * 0.55f)), h * 0.80f,
                w * 0.28f, h * 0.36f, COL_AURORA_MINT, 0.22f);

        // ---- layer 2: silky aurora veils (very low alpha, flowing with drift) ----
        // cool veil: cyan -> periwinkle -> violet, rising from mid-left to upper right
        drawRibbon(canvas, w, h, 0.575f, -0.190f, 0.052f, 1.02f, 0.08f, 0.020f, 2.25f, 0.30f,
                0.040f, drift * 0.86f,
                new int[]{0x00A6EBFF, 0x38A6EBFF, 0x48B8D8FF, 0x3ED9C4FF, 0x24F0CCFF, 0x00F0CCFF},
                new float[]{0f, 0.16f, 0.44f, 0.72f, 0.92f, 1f});
        // warm veil: mint -> pearl -> peach -> rose along the lower third
        drawRibbon(canvas, w, h, 0.805f, -0.155f, 0.055f, 0.88f, 0.52f, 0.018f, 2.10f, 0.10f,
                0.046f, -drift * 0.78f,
                new int[]{0x00C4F5E4, 0x40C4F5E4, 0x2EDDF2E7, 0x46FFE0CB, 0x38FFC9DE, 0x00FFC9DE},
                new float[]{0f, 0.14f, 0.42f, 0.64f, 0.86f, 1f});
        // high wisp: lilac -> ice blue across the top
        drawRibbon(canvas, w, h, 0.220f, 0.160f, 0.042f, 1.20f, 0.40f, 0.014f, 2.40f, 0.05f,
                0.032f, drift * 0.70f,
                new int[]{0x00C9E8FF, 0x24C9E8FF, 0x32E4D5FF, 0x24C8F0FF, 0x00C8F0FF},
                new float[]{0f, 0.20f, 0.50f, 0.80f, 1f});

        // soft breath of light behind the mark while it wakes
        float gp = (float) Math.sin(Math.PI * span(t, 0.06f, 0.62f));
        if (gp > 0f) {
            drawGlow(canvas, w * 0.5f, baselineY - textH * 0.30f, totalW * 0.66f, textH * 1.0f,
                    0xFFEAF7FF, 0.16f * gp);
        }

        // ---- layer 3: faint ripple rings expanding from the mark ----------------
        final float ccx = w * 0.5f;
        final float ccy = h * 0.49f;
        for (int k = 0; k < 2; k++) {
            float rp = span(t, 0.02f + 0.10f * k, 0.58f + 0.09f * k);
            if (rp > 0f && rp < 1f) {
                float rr = w * 0.07f + w * 0.26f * easeOut(rp);
                stroke.setShader(null);
                stroke.setStyle(Paint.Style.STROKE);
                stroke.setStrokeCap(Paint.Cap.BUTT);
                stroke.setStrokeWidth(Math.max(1f, density * 1.0f));
                stroke.setColor(withAlpha(0xFF1B1D22, 0.15f * (float) Math.pow(1f - rp, 1.5f)));
                canvas.drawCircle(ccx, ccy, rr, stroke);
                stroke.setStyle(Paint.Style.FILL);
            }
        }

        // ---- layer 4: fine horizon hairline + end ticks + travelling glint ------
        float hy = baselineY + density * 62f;
        float half = w * 0.235f;
        fill.setShader(new LinearGradient(ccx - half, hy, ccx + half, hy,
                new int[]{withAlpha(0xFF1B1D22, 0f), withAlpha(0xFF1B1D22, 0.24f),
                        withAlpha(0xFF1B1D22, 0f)},
                new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(ccx - half, hy - density * 0.55f, ccx + half, hy + density * 0.55f, fill);
        fill.setShader(null);
        fill.setColor(withAlpha(0xFF1B1D22, 0.28f));
        canvas.drawCircle(ccx - half, hy, density * 1.6f, fill);
        canvas.drawCircle(ccx + half, hy, density * 1.6f, fill);

        float gl = span(t, 0.16f, 0.54f);
        if (gl > 0f && gl < 1f) {
            float gx = ccx - half + 2f * half * easeInOut(gl);
            float gw = w * 0.080f * (float) Math.sin(Math.PI * gl);
            fill.setShader(new LinearGradient(gx - gw, 0f, gx + gw, 0f,
                    new int[]{0x00D6F4FF, 0xCCD6F4FF, 0x00D6F4FF},
                    new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawRect(gx - gw, hy - density * 1.15f, gx + gw, hy + density * 1.15f, fill);
            fill.setShader(null);
        }

        // ---- layer 5: liquid-glass wordmark (always present, comes alive) --------
        float breathe = 1f + 0.004f * (float) Math.sin(Math.PI * span(t, 0.03f, 0.66f));
        float pivotY = baselineY + (textTopY - baselineY) * 0.42f;
        int wSave = canvas.save();
        if (breathe != 1f) {
            canvas.translate(ccx, pivotY);
            canvas.scale(breathe, breathe);
            canvas.translate(-ccx, -pivotY);
        }

        // 1) layered soft shadows: five feathered carbon silhouettes, no hard bands
        textShadow.setStyle(Paint.Style.FILL_AND_STROKE);
        textShadow.setStrokeWidth(density * 15f);
        textShadow.setColor(0x0A0B0E14);
        drawTracked(canvas, baselineY + density * 16f, textShadow);
        textShadow.setStrokeWidth(density * 11f);
        textShadow.setColor(0x0B0B0E14);
        drawTracked(canvas, baselineY + density * 13f, textShadow);
        textShadow.setStrokeWidth(density * 7f);
        textShadow.setColor(0x0F0B0E14);
        drawTracked(canvas, baselineY + density * 10f, textShadow);
        textShadow.setStrokeWidth(density * 3.5f);
        textShadow.setColor(0x120B0E14);
        drawTracked(canvas, baselineY + density * 8f, textShadow);
        textShadow.setStyle(Paint.Style.FILL);
        textShadow.setColor(0x1C0B0E14);
        drawTracked(canvas, baselineY + density * 6f, textShadow);

        // 2) liquid-glass body gradient mapped to the real ink bounds:
        //    lit silver graphite at the cap line -> deep carbon at the descender
        textFill.setShader(new LinearGradient(0f, inkTopY, 0f, inkBottomY,
                new int[]{0xFF666C78, 0xFF3B4049, 0xFF22262D, 0xFF13151A, 0xFF0A0B0E},
                new float[]{0f, 0.20f, 0.48f, 0.78f, 1f}, Shader.TileMode.CLAMP));
        drawTracked(canvas, baselineY, textFill);

        // 2b) whisper of prismatic reflection across the glass (cyan -> rose)
        int prSave = canvas.save();
        canvas.clipPath(wordPath);
        fill.setShader(new LinearGradient(leftX, 0f, leftX + totalW, 0f,
                new int[]{0x309FD9FF, 0x009FD9FF, 0x00FFD0E0, 0x2EFFC0D4},
                new float[]{0f, 0.34f, 0.66f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(leftX, inkTopY, leftX + totalW, inkBottomY, fill);
        fill.setShader(null);
        canvas.restoreToCount(prSave);

        // 3) glass highlight on the upper half of the glyphs + soft specular streak
        int hiSave = canvas.save();
        float clipBottom = inkTopY + inkH * 0.52f;
        canvas.clipRect(0f, 0f, w, clipBottom);
        textHi.setShader(new LinearGradient(0f, inkTopY, 0f, clipBottom,
                new int[]{0xAAFFFFFF, 0x4DFFFFFF, 0x00FFFFFF},
                new float[]{0f, 0.46f, 1f}, Shader.TileMode.CLAMP));
        drawTracked(canvas, baselineY, textHi);
        textHi.setShader(new LinearGradient(leftX, 0f, leftX + totalW, 0f,
                new int[]{0x00FFFFFF, 0x40FFFFFF, 0x00FFFFFF},
                new float[]{0.06f, 0.42f, 0.86f}, Shader.TileMode.CLAMP));
        drawTracked(canvas, baselineY - density * 0.8f, textHi);
        canvas.restoreToCount(hiSave);

        // 4) white glass sheen sweeping left -> right
        drawSheen(canvas, w, t, 0.10f, 0.46f,
                new int[]{0x00FFFFFF, 0x94FFFFFF, 0x00FFFFFF},
                new float[]{0f, 0.5f, 1f}, 86f);

        // 5) cool -> warm iridescent sheen trailing just behind
        drawSheen(canvas, w, t, 0.28f, 0.64f,
                new int[]{0x00C4F1FF, 0x59C4F1FF, 0x70FFFFFF, 0x59FFD0E2, 0x00FFD0E2},
                new float[]{0f, 0.24f, 0.50f, 0.76f, 1f}, 72f);

        canvas.restoreToCount(wSave);

        // ---- layer 6: quiet micro brand line under the hairline ------------------
        capPaint.setColor(withAlpha(0xFF1B1D22, 0.40f));
        drawTrackedCap(canvas, "A U R A   T V", ccx, baselineY + density * 88f, density * 3.4f);

        if (layer >= 0) canvas.restoreToCount(layer);
    }

    /** Slide a soft gradient band across the clipped wordmark. */
    private void drawSheen(Canvas canvas, float w, float t, float t0, float t1,
                           int[] colors, float[] stops, float halfWidthDp) {
        float sp = span(t, t0, t1);
        if (sp <= 0f || sp >= 1f) return;
        float sx = leftX - density * 90f + (totalW + density * 180f) * easeInOut(sp);
        float hw = density * halfWidthDp;
        int save = canvas.save();
        canvas.clipPath(wordPath);
        fill.setShader(new LinearGradient(sx - hw, 0f, sx + hw, 0f, colors, stops, Shader.TileMode.CLAMP));
        canvas.drawRect(leftX - density * 2f, inkTopY - density * 8f,
                leftX + totalW + density * 2f, inkBottomY + density * 8f, fill);
        fill.setShader(null);
        canvas.restoreToCount(save);
    }

    private static float ribbonY(float u, float h, float y0, float slope,
                                 float amp1, float f1, float ph1, float amp2, float f2, float ph2,
                                 float drift) {
        double a = 2.0 * Math.PI;
        float s1 = (float) Math.sin(a * (f1 * u + ph1 + drift));
        float s2 = (float) Math.sin(a * (f2 * u + ph2 - 0.6 * drift));
        return h * (y0 + slope * u + amp1 * s1 + amp2 * s2);
    }

    /** Silk veil: a tapered band built from four nested strokes for feathered edges. */
    private void drawRibbon(Canvas canvas, float w, float h,
                            float y0, float slope, float amp1, float f1, float ph1,
                            float amp2, float f2, float ph2, float thick, float drift,
                            int[] baseColors, float[] stops) {
        final float[] widths = {2.6f, 1.8f, 1.15f, 0.55f};
        final float[] factors = {0.24f, 0.30f, 0.42f, 0.55f};
        final int n = 36;
        int[] cols = new int[baseColors.length];
        for (int p = 0; p < widths.length; p++) {
            ribbonPath.reset();
            for (int i = 0; i <= n; i++) {
                float u = (float) i / n;
                float cy = ribbonY(u, h, y0, slope, amp1, f1, ph1, amp2, f2, ph2, drift);
                float sh = thick * h * (0.22f + 0.78f * (float) Math.pow(
                        Math.max(0f, (float) Math.sin(Math.PI * u)), 1.05));
                float half = sh * widths[p];
                if (i == 0) ribbonPath.moveTo(u * w, cy - half);
                else ribbonPath.lineTo(u * w, cy - half);
            }
            for (int i = n; i >= 0; i--) {
                float u = (float) i / n;
                float cy = ribbonY(u, h, y0, slope, amp1, f1, ph1, amp2, f2, ph2, drift);
                float sh = thick * h * (0.22f + 0.78f * (float) Math.pow(
                        Math.max(0f, (float) Math.sin(Math.PI * u)), 1.05));
                float half = sh * widths[p];
                ribbonPath.lineTo(u * w, cy + half);
            }
            ribbonPath.close();
            for (int i = 0; i < baseColors.length; i++) {
                int a = (baseColors[i] >>> 24) & 0xFF;
                cols[i] = (Math.round(a * factors[p]) << 24) | (baseColors[i] & 0x00FFFFFF);
            }
            fill.setShader(new LinearGradient(0f, 0f, w, 0f, cols, stops, Shader.TileMode.CLAMP));
            canvas.drawPath(ribbonPath, fill);
            fill.setShader(null);
        }
    }

    private void drawTrackedCap(Canvas c, String text, float cx, float baseline, float extraPx) {
        float[] ws = new float[text.length()];
        capPaint.getTextWidths(text, ws);
        float total = extraPx * (text.length() - 1);
        for (float wv : ws) total += wv;
        float x = cx - total * 0.5f;
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) != ' ') c.drawText(text, i, i + 1, x, baseline, capPaint);
            x += ws[i] + extraPx;
        }
    }

    private void drawGlow(Canvas c, float cx, float cy, float rx, float ry, int rgb, float alpha) {
        int a = Math.round(255f * clamp01(alpha));
        int rgbOnly = rgb & 0x00FFFFFF;
        fill.setShader(new RadialGradient(0f, 0f, 1f,
                new int[]{(a << 24) | rgbOnly, (Math.round(a * 0.55f) << 24) | rgbOnly,
                        (Math.round(a * 0.18f) << 24) | rgbOnly, 0},
                new float[]{0f, 0.45f, 0.76f, 1f}, Shader.TileMode.CLAMP));
        c.save();
        c.translate(cx, cy);
        c.scale(rx, ry);
        c.drawCircle(0f, 0f, 1f, fill);
        c.restore();
        fill.setShader(null);
    }

    private void drawTracked(Canvas c, float baseline, Paint paint) {
        float x = leftX;
        for (int i = 0; i < WORD.length(); i++) {
            c.drawText(WORD, i, i + 1, x, baseline, paint);
            x += glyphW[i] + tracking;
        }
    }
}
