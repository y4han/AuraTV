package io.github.aura.tvlauncher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;

/**
 * Pre-renders a crisp rounded icon plus a soft, already-blurred shadow once at startup.
 * Drawing the result is a single bitmap blit per frame, which keeps dock / grid motion
 * smooth on a 2 GB Android 8 TV.
 */
final class IconArt {
    static final int SIZE = 224;        // 112dp at xhdpi
    static final int INSET = 12;        // transparent breathing room for the shadow
    static final float VISUAL_RATIO = (SIZE - 2f * INSET) / SIZE; // visual icon = art * 0.8929
    private static final float RADIUS = 42f;

    final Bitmap bitmap;

    private IconArt(Bitmap bitmap) {
        this.bitmap = bitmap;
    }

    static float artSizeForVisual(Context c, float visualDp) {
        return Ui.dp(c, visualDp) / VISUAL_RATIO;
    }

    static IconArt create(Context c, Drawable icon) {
        Bitmap out = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888);
        if (icon == null) return new IconArt(out);

        // ---- soft shadow mask: rounded rectangle, blurred by 3 box-blur passes ----
        Bitmap mask = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888);
        Canvas mc = new Canvas(mask);
        Paint mp = new Paint(Paint.ANTI_ALIAS_FLAG);
        mp.setColor(Color.WHITE);
        mc.drawRoundRect(new RectF(INSET, INSET, SIZE - INSET, SIZE - INSET), RADIUS, RADIUS, mp);
        int[] pixels = new int[SIZE * SIZE];
        mask.getPixels(pixels, 0, SIZE, 0, 0, SIZE, SIZE);
        mask.recycle();
        int[] a = new int[SIZE * SIZE];
        int[] b = new int[SIZE * SIZE];
        for (int i = 0; i < a.length; i++) a[i] = Color.alpha(pixels[i]);
        final int radius = 15;
        for (int pass = 0; pass < 3; pass++) {
            boxBlurHorizontal(a, b, SIZE, SIZE, radius);
            boxBlurVertical(b, a, SIZE, SIZE, radius);
        }
        // Shadow offset down by 7 px, black, 58% max alpha.
        for (int y = 0; y < SIZE; y++) {
            int sy = y - 7;
            if (sy < 0) sy = 0;
            for (int x = 0; x < SIZE; x++) {
                int alpha = a[sy * SIZE + x];
                int pa = Math.min(255, Math.round(alpha * 0.58f));
                pixels[y * SIZE + x] = (pa << 24);
            }
        }
        out.setPixels(pixels, 0, SIZE, 0, 0, SIZE, SIZE);

        // ---- icon, aspect-fit and rounded-clipped ----
        Canvas canvas = new Canvas(out);
        Drawable d = icon;
        try {
            if (icon.getConstantState() != null) d = icon.getConstantState().newDrawable();
        } catch (Throwable ignored) {
            d = icon;
        }
        int iw = Math.max(1, d.getIntrinsicWidth());
        int ih = Math.max(1, d.getIntrinsicHeight());
        float box = SIZE - 2f * INSET;
        float scale = Math.min(box / iw, box / ih);
        float w = iw * scale;
        float h = ih * scale;
        float left = INSET + (box - w) / 2f;
        float top = INSET + (box - h) / 2f;
        Path clip = new Path();
        clip.addRoundRect(new RectF(left, top, left + w, top + h), RADIUS, RADIUS, Path.Direction.CW);
        canvas.save();
        canvas.clipPath(clip);
        d.setBounds(Math.round(left), Math.round(top), Math.round(left + w), Math.round(top + h));
        d.draw(canvas);
        canvas.restore();
        return new IconArt(out);
    }

    /**
     * Auto-generated 16:9 hero card for apps that ship no leanback banner and have no
     * curated artwork. Uses the app's own icon over a gradient built from the colours
     * pulled out of that icon, so every app - a local IPTV client, a game, a store -
     * gets the same "big card" treatment without anyone supplying an image.
     */
    static Drawable makeAutoHero(Context c, Drawable icon, int mainColor, int accentColor) {
        final int W = 640;
        final int H = 360;
        Bitmap b = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(b);

        int deep = blendToward(mainColor, 0xFF05060A, 0.60f);
        int mid = blendToward(mainColor, 0xFF000000, 0.18f);
        int glow = accentColor != 0 ? accentColor : deriveAccent(mainColor);

        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new LinearGradient(0, 0, W, H, deep, mid, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, W, H, p);

        // Soft accent glow bottom-right, keeps the card from reading as flat gradient.
        p.setShader(new RadialGradient(W * 0.78f, H * 0.86f, W * 0.62f,
                new int[]{withAlpha(glow, 0x8A), withAlpha(glow, 0x00)},
                new float[]{0f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, W, H, p);

        p.setShader(null);
        p.setColor(0x14FFFFFF);
        canvas.drawRect(0, 0, W, H, p);

        if (icon != null) {
            Drawable d = icon;
            try {
                if (icon.getConstantState() != null) d = icon.getConstantState().newDrawable();
            } catch (Throwable ignored) {
                d = icon;
            }
            int box = 168;
            int left = (W - box) / 2;
            int top = (H - box) / 2;
            d.setBounds(left, top, left + box, top + box);
            p.setAlpha(255);
            d.draw(canvas);
        }
        return new BitmapDrawable(c.getResources(), b);
    }

    private static int blendToward(int from, int to, float t) {
        int r = Math.round(Color.red(from) + (Color.red(to) - Color.red(from)) * t);
        int g = Math.round(Color.green(from) + (Color.green(to) - Color.green(from)) * t);
        int b = Math.round(Color.blue(from) + (Color.blue(to) - Color.blue(from)) * t);
        return Color.rgb(Math.max(0, Math.min(255, r)),
                Math.max(0, Math.min(255, g)), Math.max(0, Math.min(255, b)));
    }

    private static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | (alpha << 24);
    }

    private static int deriveAccent(int main) {
        return BrandPalette.deriveAccent(main);
    }

    /** Generated "全部应用" tile: restrained dark gradient with a 2x2 grid glyph. */
    static Drawable makeAllAppsDrawable(Context c) {
        Bitmap b = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new LinearGradient(0, 0, SIZE, SIZE,
                0xFF343440, 0xFF17171E, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(new RectF(0, 0, SIZE, SIZE), 44, 44, p);
        p.setShader(null);
        p.setColor(0xE6FFFFFF);
        final float cell = 34f;
        final float gap = 16f;
        float total = cell * 2 + gap;
        float x0 = (SIZE - total) / 2f;
        float y0 = (SIZE - total) / 2f;
        for (int r = 0; r < 2; r++) {
            for (int col = 0; col < 2; col++) {
                float l = x0 + col * (cell + gap);
                float t = y0 + r * (cell + gap);
                canvas.drawRoundRect(new RectF(l, t, l + cell, t + cell), 9f, 9f, p);
            }
        }
        return new BitmapDrawable(c.getResources(), b);
    }

    private static void boxBlurHorizontal(int[] src, int[] dst, int w, int h, int r) {
        int div = 2 * r + 1;
        for (int y = 0; y < h; y++) {
            int row = y * w;
            int sum = 0;
            for (int i = -r; i <= r; i++) {
                int xi = i < 0 ? 0 : (i >= w ? w - 1 : i);
                sum += src[row + xi];
            }
            for (int x = 0; x < w; x++) {
                dst[row + x] = sum / div;
                int outX = x - r;
                int inX = x + r + 1;
                if (outX < 0) outX = 0;
                if (inX >= w) inX = w - 1;
                sum += src[row + inX] - src[row + outX];
            }
        }
    }

    private static void boxBlurVertical(int[] src, int[] dst, int w, int h, int r) {
        int div = 2 * r + 1;
        for (int x = 0; x < w; x++) {
            int sum = 0;
            for (int i = -r; i <= r; i++) {
                int yi = i < 0 ? 0 : (i >= h ? h - 1 : i);
                sum += src[yi * w + x];
            }
            for (int y = 0; y < h; y++) {
                dst[y * w + x] = sum / div;
                int outY = y - r;
                int inY = y + r + 1;
                if (outY < 0) outY = 0;
                if (inY >= h) inY = h - 1;
                sum += src[inY * w + x] - src[outY * w + x];
            }
        }
    }
}
