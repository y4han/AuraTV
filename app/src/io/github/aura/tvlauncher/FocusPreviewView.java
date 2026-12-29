package io.github.aura.tvlauncher;

import android.content.Context;
import android.graphics.Outline;
import android.graphics.drawable.AdaptiveIconDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.VectorDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Layer 2: large card + app name + category + short description. The foreground pieces
 * fade in and rise 16dp over 300 ms; every new focus cancels the running animation
 * immediately and starts from the new target (no queue).
 */
final class FocusPreviewView extends FrameLayout {
    private static final long PREVIEW_DURATION = 300L;

    private final FrameLayout heroBox;
    private final ImageView heroImage;
    private final LinearLayout textBox;
    private final TextView titleView;
    private final TextView subtitleView;
    private final TextView descView;
    private final float cornerRadiusPx;

    private AppEntry pendingEntry;
    private boolean pendingGrid;
    private boolean pendingAnimate;
    private boolean laidOut;
    private boolean hasShown;

    FocusPreviewView(Context context) {
        super(context);
        setClipChildren(false);
        setClipToPadding(false);
        setWillNotDraw(true);
        cornerRadiusPx = Ui.dp(context, 24f);

        heroBox = new FrameLayout(context);
        heroBox.setClipToOutline(true);
        heroBox.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), cornerRadiusPx);
            }
        });
        heroImage = new ImageView(context);
        heroImage.setScaleType(ImageView.ScaleType.FIT_CENTER);
        heroImage.setAdjustViewBounds(false);
        heroBox.addView(heroImage, new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        addView(heroBox);

        textBox = new LinearLayout(context);
        textBox.setOrientation(LinearLayout.VERTICAL);

        titleView = new TextView(context);
        titleView.setTextColor(0xFFFFFFFF);
        titleView.setTypeface(Ui.BOLD);
        titleView.setLetterSpacing(-0.025f);
        titleView.setLineSpacing(0f, 0.94f);
        titleView.setIncludeFontPadding(false);
        titleView.setMaxLines(2);
        titleView.setEllipsize(android.text.TextUtils.TruncateAt.END);

        subtitleView = new TextView(context);
        subtitleView.setTextColor(0xB3FFFFFF);
        subtitleView.setTypeface(Ui.MEDIUM);
        subtitleView.setLetterSpacing(0.035f);
        subtitleView.setIncludeFontPadding(false);
        subtitleView.setSingleLine(true);
        subtitleView.setEllipsize(android.text.TextUtils.TruncateAt.END);

        descView = new TextView(context);
        descView.setTextColor(0xB8FFFFFF);
        descView.setTypeface(Ui.REGULAR);
        descView.setLetterSpacing(0.01f);
        descView.setLineSpacing(Ui.dp(context, 5f), 1.0f);
        descView.setIncludeFontPadding(false);
        descView.setMaxLines(2);
        descView.setEllipsize(android.text.TextUtils.TruncateAt.END);

        textBox.addView(titleView, new LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        subLp.topMargin = Ui.dpi(context, 14f);
        textBox.addView(subtitleView, subLp);
        LinearLayout.LayoutParams descLp = new LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        descLp.topMargin = Ui.dpi(context, 12f);
        textBox.addView(descView, descLp);
        addView(textBox);
    }

    void show(AppEntry entry, boolean grid, boolean animate) {
        if (!laidOut || getWidth() == 0) {
            pendingEntry = entry;
            pendingGrid = grid;
            pendingAnimate = animate;
            return;
        }
        apply(entry, grid, animate);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        laidOut = w > 0 && h > 0;
        if (laidOut && pendingEntry != null) {
            final AppEntry e = pendingEntry;
            final boolean g = pendingGrid;
            final boolean a = pendingAnimate;
            pendingEntry = null;
            // Changing child LayoutParams inside the first layout pass is swallowed by
            // requestLayout(); post it so children get their real measured sizes.
            post(new Runnable() {
                @Override
                public void run() {
                    if (getWidth() > 0) apply(e, g, a);
                }
            });
        }
    }

    private void apply(AppEntry e, boolean grid, boolean animate) {
        Context c = getContext();
        final float contentCenterY = Ui.dp(c, grid ? 202f : 244f);
        final float heroLeftBase = Ui.dp(c, grid ? 474f : 62f);
        final float heroMaxW = Ui.dp(c, grid ? 390f : 420f);
        final float heroMaxH = Ui.dp(c, grid ? 196f : 236f);
        final float textLeft = Ui.dp(c, grid ? 474f : 522f);
        final float textWidth = grid ? (getWidth() - textLeft - Ui.dp(c, 44f))
                : (getWidth() - textLeft - Ui.dp(c, 48f));

        float heroW;
        float heroH;
        float heroLeft;
        float heroTop;
        if (e.brandHero != null || (e.banner != null && e.bannerAspect > 0f)) {
            float aspect = e.brandHero != null ? (16f / 9f) : e.bannerAspect;
            heroW = heroMaxW;
            heroH = heroW / aspect;
            if (heroH > heroMaxH) {
                heroH = heroMaxH;
                heroW = heroH * aspect;
            }
            heroLeft = heroLeftBase + (heroMaxW - heroW) / 2f;
            heroTop = contentCenterY - heroH / 2f;
            heroImage.setImageDrawable(e.brandHero != null ? e.brandHero : e.banner);
        } else {
            int maxPx = Math.round(Ui.dp(c, grid ? 186f : 232f));
            int sizePx = iconHeroSizePx(c, e, maxPx, grid);
            heroW = sizePx;
            heroH = sizePx;
            heroLeft = heroLeftBase + (heroMaxW - heroW) / 2f;
            heroTop = contentCenterY - heroH / 2f;
            heroImage.setImageDrawable(e.iconDrawable);
        }

        heroBox.setBackground(Ui.rounded(0xFF121218, cornerRadiusPx));
        heroBox.setElevation(Ui.dp(c, grid ? 12f : 16f));
        FrameLayout.LayoutParams heroLp = new FrameLayout.LayoutParams(
                Math.round(heroW), Math.round(heroH));
        heroLp.leftMargin = Math.round(heroLeft);
        heroLp.topMargin = Math.round(heroTop);
        heroBox.setLayoutParams(heroLp);
        heroBox.invalidateOutline();

        titleView.setText(e.name);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, grid ? 48f : 56f);
        titleView.setMaxLines(grid ? 1 : 2);
        if (e.category.length() > 0) {
            subtitleView.setText(e.category);
            subtitleView.setVisibility(VISIBLE);
        } else {
            subtitleView.setText("");
            subtitleView.setVisibility(GONE);
        }
        if (e.description.length() > 0) {
            descView.setText(e.description);
            descView.setVisibility(VISIBLE);
            descView.setTextSize(TypedValue.COMPLEX_UNIT_SP, grid ? 16f : 17f);
        } else {
            descView.setText("");
            descView.setVisibility(GONE);
        }
        LinearLayout.LayoutParams subLp = (LinearLayout.LayoutParams) subtitleView.getLayoutParams();
        subLp.topMargin = Ui.dpi(c, grid ? 10f : 14f);
        subtitleView.setLayoutParams(subLp);
        LinearLayout.LayoutParams descLp = (LinearLayout.LayoutParams) descView.getLayoutParams();
        descLp.topMargin = Ui.dpi(c, grid ? 8f : 12f);
        descView.setLayoutParams(descLp);

        FrameLayout.LayoutParams textLp;
        if (grid) {
            textLp = new FrameLayout.LayoutParams(Math.round(textWidth), LayoutParams.WRAP_CONTENT);
            textLp.leftMargin = Math.round(textLeft);
            textLp.topMargin = Math.round(heroTop + heroH + Ui.dp(c, 20f));
            textBox.setGravity(Gravity.TOP | Gravity.START);
        } else {
            textLp = new FrameLayout.LayoutParams(Math.round(textWidth), Math.round(heroH));
            textLp.leftMargin = Math.round(textLeft);
            textLp.topMargin = Math.round(heroTop);
            textBox.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        }
        textBox.setLayoutParams(textLp);
        textBox.requestLayout();

        // 300 ms fade + 16dp rise on the two foreground pieces (not the full-screen parent).
        heroBox.animate().cancel();
        textBox.animate().cancel();
        if (!animate || !hasShown) {
            heroBox.setAlpha(1f);
            heroBox.setTranslationY(0f);
            textBox.setAlpha(1f);
            textBox.setTranslationY(0f);
        } else {
            float offset = Ui.dp(c, 16f);
            DecelerateInterpolator ease = new DecelerateInterpolator(1.9f);
            heroBox.setAlpha(0f);
            heroBox.setTranslationY(offset);
            textBox.setAlpha(0f);
            textBox.setTranslationY(offset);
            heroBox.animate().alpha(1f).translationY(0f)
                    .setDuration(PREVIEW_DURATION).setInterpolator(ease).start();
            textBox.animate().alpha(1f).translationY(0f)
                    .setDuration(PREVIEW_DURATION).setInterpolator(ease).start();
        }
        hasShown = true;
    }

    private static int iconHeroSizePx(Context c, AppEntry e, int maxPx, boolean grid) {
        Drawable d = e.iconDrawable;
        boolean scalable = d instanceof VectorDrawable || d instanceof AdaptiveIconDrawable
                || e.iconIntrinsicW <= 0 || e.iconIntrinsicH <= 0;
        if (scalable) return maxPx;
        int intrinsic = Math.max(e.iconIntrinsicW, e.iconIntrinsicH);
        int target = Math.round(intrinsic * (grid ? 1.50f : 1.60f));
        int minPx = Ui.dpi(c, grid ? 118f : 134f);
        return Math.min(maxPx, Math.max(minPx, target));
    }

    @Override
    protected void onDetachedFromWindow() {
        heroBox.animate().cancel();
        textBox.animate().cancel();
        super.onDetachedFromWindow();
    }
}
