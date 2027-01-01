package io.github.aura.tvlauncher;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import java.util.ArrayList;
import java.util.List;

/**
 * "全部应用" grid (4 x 3). When recent launches exist, the top strip shows the last four
 * opened apps in recency order; with no record the strip is completely hidden. Focused
 * icon grows to 1.12x over 220 ms while the shared focus preview and aurora palette
 * follow the same app.
 */
final class AllAppsView extends View {
    private static final int COLS = AppPages.COLS;
    private static final int ROWS = AppPages.ROWS;
    private static final long GRID_DURATION = 220L;
    private static final float SELECTED_SCALE = 1.12f;
    private static final float IDLE_SCALE = 0.94f;
    private static final float SELECTED_ALPHA = 1f;
    private static final float IDLE_ALPHA = 0.72f;

    private final List<AppTile> apps = new ArrayList<>();
    private final List<AppTile> recents = new ArrayList<>();
    private final Paint bitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint recentLabelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint recentTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF dest = new RectF();

    private int selected = 0;
    private int recentIndex = -1;
    private final Paint recentFocus = new Paint(Paint.ANTI_ALIAS_FLAG);

    void highlightRecent(int index) {
        recentIndex = index;
        invalidate();
    }
    private float[] scale = new float[0];
    private float[] alpha = new float[0];
    private float[] fromScale, fromAlpha;
    private ValueAnimator animator;

    private int viewW, viewH;
    private int cellW, cellH, colGap, rowGap, gridLeft, gridTop;
    private float iconArtSize, iconCxOffset, iconCyOffset, labelBaselineOffset;
    private float recentArtSize, recentCy, recentLabelBase, recentTextBase, recentStep;
    private boolean showRecents;

    AllAppsView(Context context) {
        super(context);
        setWillNotDraw(false);
        recentFocus.setColor(0xFFFFFFFF);
        recentFocus.setStyle(Paint.Style.STROKE);
        recentFocus.setStrokeWidth(Ui.dp(context, 2));
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTypeface(Ui.MEDIUM);
        textPaint.setColor(0xFFFFFFFF);
        recentLabelPaint.setTypeface(Ui.MEDIUM);
        recentLabelPaint.setTextSize(Ui.spPx(context, 13f));
        recentLabelPaint.setColor(0x8CFFFFFF);
        recentLabelPaint.setLetterSpacing(0.04f);
        recentTextPaint.setTextAlign(Paint.Align.CENTER);
        recentTextPaint.setTypeface(Ui.MEDIUM);
        recentTextPaint.setTextSize(Ui.spPx(context, 12f));
        recentTextPaint.setColor(0x9EFFFFFF);
    }

    void setApps(List<AppTile> list) {
        cancelAnimator();
        apps.clear();
        apps.addAll(list);
        int n = apps.size();
        scale = new float[n];
        alpha = new float[n];
        fromScale = new float[n];
        fromAlpha = new float[n];
        if (selected >= n) selected = Math.max(0, n - 1);
        applyTargetsImmediately();
        invalidate();
    }

    void setRecents(List<AppTile> list) {
        recents.clear();
        for (int i = 0; i < list.size() && recents.size() < 4; i++) recents.add(list.get(i));
        updateGeometry();
        invalidate();
    }

    void setSelected(int index, boolean animate) {
        if (index < 0 || index >= apps.size()) return;
        if (index == selected) return;
        selected = index;
        if (!animate || getWidth() == 0) {
            cancelAnimator();
            applyTargetsImmediately();
            invalidate();
            return;
        }
        cancelAnimator();
        System.arraycopy(scale, 0, fromScale, 0, scale.length);
        System.arraycopy(alpha, 0, fromAlpha, 0, alpha.length);
        animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(GRID_DURATION);
        animator.setInterpolator(new DecelerateInterpolator(1.7f));
        animator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator a) {
                float f = (Float) a.getAnimatedValue();
                for (int i = 0; i < apps.size(); i++) {
                    boolean sel = i == selected;
                    float ts = sel ? SELECTED_SCALE : IDLE_SCALE;
                    float ta = sel ? SELECTED_ALPHA : IDLE_ALPHA;
                    scale[i] = fromScale[i] + (ts - fromScale[i]) * f;
                    alpha[i] = fromAlpha[i] + (ta - fromAlpha[i]) * f;
                }
                invalidate();
            }
        });
        animator.start();
    }

    private void applyTargetsImmediately() {
        for (int i = 0; i < apps.size(); i++) {
            boolean sel = i == selected;
            scale[i] = sel ? SELECTED_SCALE : IDLE_SCALE;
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
        viewW = w;
        viewH = h;
        updateGeometry();
    }

    private void updateGeometry() {
        Context c = getContext();
        if (viewW == 0 || viewH == 0) return;
        cellW = Ui.dpi(c, 98f);
        colGap = Ui.dpi(c, 6f);
        gridLeft = Ui.dpi(c, 36f);
        showRecents = !recents.isEmpty();
        if (showRecents) {
            cellH = Ui.dpi(c, 94f);
            rowGap = Ui.dpi(c, 6f);
            iconArtSize = IconArt.artSizeForVisual(c, 56f);
            iconCxOffset = cellW / 2f;
            iconCyOffset = Ui.dp(c, 32f);
            labelBaselineOffset = cellH - Ui.dp(c, 11f);
            textPaint.setTextSize(Ui.spPx(c, 14f));
            recentArtSize = IconArt.artSizeForVisual(c, 40f);
            recentCy = Ui.dp(c, 130f);
            recentLabelBase = Ui.dp(c, 100f);
            recentTextBase = Ui.dp(c, 164f);
            recentStep = Ui.dp(c, 62f);
            gridTop = Ui.dpi(c, 180f);
        } else {
            cellH = Ui.dpi(c, 112f);
            rowGap = Ui.dpi(c, 10f);
            iconArtSize = IconArt.artSizeForVisual(c, 64f);
            iconCxOffset = cellW / 2f;
            iconCyOffset = Ui.dp(c, 42f);
            labelBaselineOffset = cellH - Ui.dp(c, 14f);
            textPaint.setTextSize(Ui.spPx(c, 15f));
            int gridH = ROWS * cellH + (ROWS - 1) * rowGap;
            int contentTop = Ui.dpi(c, 92f);
            int contentBottom = viewH - Ui.dpi(c, 26f);
            gridTop = contentTop + (contentBottom - contentTop - gridH) / 2;
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (recents.isEmpty() && apps.isEmpty()) return;
        if (showRecents) drawRecents(canvas);
        int n = apps.size();
        for (int pass = 0; pass < 2; pass++) {
            for (int i = 0; i < n; i++) {
                boolean isSel = recentIndex < 0 && i == selected;
                if ((pass == 0) == isSel) continue;
                drawItem(canvas, i, isSel);
            }
        }
    }

    private void drawRecents(Canvas canvas) {
        float left = gridLeft + Ui.dp(getContext(), 4f);
        canvas.drawText("最近使用", left, recentLabelBase, recentLabelPaint);
        for (int i = 0; i < recents.size(); i++) {
            AppTile e = recents.get(i);
            float cx = gridLeft + recentStep * 0.45f + i * recentStep;
            if (recentIndex == i) {
                float radius = Ui.dp(getContext(), 23);
                dest.set(cx - radius, recentCy - radius, cx + radius, recentCy + radius);
                float corner = Ui.dp(getContext(), 10);
                canvas.drawRoundRect(dest, corner, corner, recentFocus);
            }
            if (e.iconArt != null) {
                float size = recentArtSize;
                dest.set(cx - size / 2f, recentCy - size / 2f, cx + size / 2f, recentCy + size / 2f);
                bitmapPaint.setAlpha(235);
                canvas.drawBitmap(e.iconArt.bitmap, null, dest, bitmapPaint);
            }
            float maxW = recentStep - Ui.dp(getContext(), 4f);
            float baseSize = recentTextPaint.getTextSize();
            float tw = recentTextPaint.measureText(e.name);
            if (tw > maxW && tw > 0f) recentTextPaint.setTextSize(baseSize * maxW / tw);
            canvas.drawText(e.name, cx, recentTextBase, recentTextPaint);
            recentTextPaint.setTextSize(baseSize);
        }
        bitmapPaint.setAlpha(255);
    }

    private void drawItem(Canvas canvas, int i, boolean isSel) {
        AppTile e = apps.get(i);
        int col = i % COLS;
        int row = i / COLS;
        float cellLeft = gridLeft + col * (cellW + colGap);
        float cellTop = gridTop + row * (cellH + rowGap);
        float cx = cellLeft + iconCxOffset;
        float cy = cellTop + iconCyOffset;
        if (e.iconArt != null) {
            float size = iconArtSize * (recentIndex < 0 ? scale[i] : IDLE_SCALE);
            dest.set(cx - size / 2f, cy - size / 2f, cx + size / 2f, cy + size / 2f);
            bitmapPaint.setAlpha(Math.max(0, Math.min(255, Math.round((recentIndex < 0 ? alpha[i] : IDLE_ALPHA) * 255f))));
            canvas.drawBitmap(e.iconArt.bitmap, null, dest, bitmapPaint);
        }
        textPaint.setAlpha(Math.max(0, Math.min(255, Math.round((recentIndex < 0 ? alpha[i] : IDLE_ALPHA) * 255f))));
        float maxWidth = cellW + colGap - Ui.dp(getContext(), 2f);
        float baseSize = textPaint.getTextSize();
        float textWidth = textPaint.measureText(e.name);
        if (textWidth > maxWidth && textWidth > 0f) {
            textPaint.setTextSize(baseSize * maxWidth / textWidth);
        }
        canvas.drawText(e.name, cx, cellTop + labelBaselineOffset, textPaint);
        textPaint.setTextSize(baseSize);
    }

    @Override
    protected void onDetachedFromWindow() {
        cancelAnimator();
        super.onDetachedFromWindow();
    }
}
