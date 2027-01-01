package io.github.aura.tvlauncher;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import java.util.ArrayList;
import java.util.List;

/**
 * Layer 3: centered icon dock. 72dp visual icons, 24dp gaps, selected 1.15x + lifted 10dp,
 * unselected 0.90x + 60% opacity. Scale/lift/opacity are re-targeted from their current
 * values over 250 ms, so fast remote input never queues animations.
 */
final class DockView extends View {
    private static final long DOCK_DURATION = 250L;
    private static final float SELECTED_SCALE = 1.15f;
    private static final float IDLE_SCALE = 0.90f;
    private static final float SELECTED_ALPHA = 1f;
    private static final float IDLE_ALPHA = 0.60f;

    private final List<AppTile> items = new ArrayList<>();
    private final Paint bitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint backdropPaint = new Paint(Paint.DITHER_FLAG);
    private final RectF dest = new RectF();

    private int selected = 0;
    private float[] scale = new float[0];
    private float[] lift = new float[0];
    private float[] alpha = new float[0];
    private float[] fromScale, fromLift, fromAlpha;
    private ValueAnimator animator;
    private float centerY;
    private float itemSpacingPx;
    private float artSizePx;
    private float liftPx;
    private int first, slots;

    DockView(Context context) {
        super(context);
        setWillNotDraw(false);
    }

    void setItems(List<AppTile> list) {
        cancelAnimator();
        items.clear();
        items.addAll(list);
        int n = items.size();
        scale = new float[n];
        lift = new float[n];
        alpha = new float[n];
        fromScale = new float[n];
        fromLift = new float[n];
        fromAlpha = new float[n];
        selected = Math.max(0, Math.min(selected, n - 1));
        updateWindow(getWidth());
        applyTargetsImmediately();
        invalidate();
    }

    void setSelected(int index, boolean animate) {
        if (index < 0 || index >= items.size()) return;
        if (index == selected) return;
        int previous = selected;
        selected = index;
        first = AppPages.dockStart(selected, items.size(), slots);
        if (previous < first || previous >= first + slots) {
            scale[previous] = IDLE_SCALE;
            lift[previous] = 0f;
            alpha[previous] = IDLE_ALPHA;
        }
        if (!animate || getWidth() == 0) {
            cancelAnimator();
            applyTargetsImmediately();
            invalidate();
            return;
        }
        cancelAnimator();
        System.arraycopy(scale, 0, fromScale, 0, scale.length);
        System.arraycopy(lift, 0, fromLift, 0, lift.length);
        System.arraycopy(alpha, 0, fromAlpha, 0, alpha.length);
        animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(DOCK_DURATION);
        animator.setInterpolator(new DecelerateInterpolator(1.7f));
        animator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator a) {
                float f = (Float) a.getAnimatedValue();
                for (int i = first; i < first + slots; i++) {
                    boolean sel = i == selected;
                    float ts = sel ? SELECTED_SCALE : IDLE_SCALE;
                    float tl = sel ? liftPx : 0f;
                    float ta = sel ? SELECTED_ALPHA : IDLE_ALPHA;
                    scale[i] = fromScale[i] + (ts - fromScale[i]) * f;
                    lift[i] = fromLift[i] + (tl - fromLift[i]) * f;
                    alpha[i] = fromAlpha[i] + (ta - fromAlpha[i]) * f;
                }
                invalidate();
            }
        });
        animator.start();
    }

    private void applyTargetsImmediately() {
        for (int i = 0; i < items.size(); i++) {
            boolean sel = i == selected;
            scale[i] = sel ? SELECTED_SCALE : IDLE_SCALE;
            lift[i] = sel ? liftPx : 0f;
            alpha[i] = sel ? SELECTED_ALPHA : IDLE_ALPHA;
        }
    }

    private void cancelAnimator() {
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        Context c = getContext();
        updateWindow(w);
        artSizePx = IconArt.artSizeForVisual(c, 72f);
        liftPx = Ui.dp(c, 10f);
        centerY = h - Ui.dp(c, 44f);
        // Re-apply lift in the right pixel unit after a size change.
        for (int i = 0; i < items.size(); i++) {
            if (i == selected) lift[i] = liftPx;
        }
        backdropPaint.setShader(new LinearGradient(0f, 0f, 0f, h,
                new int[]{0x00000000, 0x8C050508, 0xE8050508},
                new float[]{0f, 0.50f, 1f}, Shader.TileMode.CLAMP));
        backdropPaint.setDither(true);
    }

    private void updateWindow(int width) {
        Context c = getContext();
        float available = Math.max(0f, width - 2f * Ui.dp(c, 28f));
        float visual = Ui.dp(c, 72f);
        float minGap = Ui.dp(c, 8f);
        int capacity = Math.max(1, (int) ((available + minGap) / (visual + minGap)));
        slots = Math.min(items.size(), capacity);
        first = AppPages.dockStart(selected, items.size(), slots);
        float gap = slots > 1 ? (available - slots * visual) / (slots - 1) : 0f;
        itemSpacingPx = visual + Math.min(Ui.dp(c, 24f), gap);
    }

    List<AppTile> visibleItems() {
        return items.subList(first, first + slots);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        canvas.drawRect(0, 0, getWidth(), getHeight(), backdropPaint);
        int n = slots;
        if (n == 0) return;
        float total = (n - 1) * itemSpacingPx;
        float startX = (getWidth() - total) / 2f;

        for (int pass = 0; pass < 2; pass++) {
            for (int i = first; i < first + n; i++) {
                boolean isSel = i == selected;
                if ((pass == 0) == isSel) continue; // idle first, selected last (on top)
                AppTile e = items.get(i);
                if (e.iconArt == null) continue;
                float cx = startX + (i - first) * itemSpacingPx;
                float cy = centerY - lift[i];
                float size = artSizePx * scale[i];
                dest.set(cx - size / 2f, cy - size / 2f, cx + size / 2f, cy + size / 2f);
                bitmapPaint.setAlpha(Math.max(0, Math.min(255, Math.round(alpha[i] * 255f))));
                canvas.drawBitmap(e.iconArt.bitmap, null, dest, bitmapPaint);
            }
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        cancelAnimator();
        super.onDetachedFromWindow();
    }
}
