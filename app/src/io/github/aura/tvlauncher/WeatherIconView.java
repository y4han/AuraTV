package io.github.aura.tvlauncher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/** Small monochrome line/fill weather glyph drawn locally; no icon font, no bitmap. */
final class WeatherIconView extends View {
    static final int CLEAR = 0;
    static final int PARTLY = 1;
    static final int CLOUDY = 2;
    static final int FOG = 3;
    static final int RAIN = 4;
    static final int SNOW = 5;
    static final int THUNDER = 6;

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int kind = CLOUDY;

    WeatherIconView(Context context) {
        super(context);
        int color = 0xE6FFFFFF;
        fill.setColor(color);
        fill.setStyle(Paint.Style.FILL);
        stroke.setColor(color);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setStrokeJoin(Paint.Join.ROUND);
    }

    void setKind(int kind) {
        if (this.kind == kind) return;
        this.kind = kind;
        invalidate();
    }

    static int kindFromWmo(int code) {
        if (code == 0) return CLEAR;
        if (code == 1 || code == 2) return PARTLY;
        if (code == 3) return CLOUDY;
        if (code == 45 || code == 48) return FOG;
        if ((code >= 51 && code <= 67) || (code >= 80 && code <= 82)) return RAIN;
        if ((code >= 71 && code <= 77) || code == 85 || code == 86) return SNOW;
        if (code >= 95 && code <= 99) return THUNDER;
        return CLOUDY;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float s = Math.min(getWidth(), getHeight());
        if (s <= 0) return;
        float ox = (getWidth() - s) / 2f;
        float oy = (getHeight() - s) / 2f;
        canvas.save();
        canvas.translate(ox, oy);
        stroke.setStrokeWidth(s * 0.055f);
        switch (kind) {
            case CLEAR:
                drawSun(canvas, s, 0.50f, 0.50f, 0.20f);
                break;
            case PARTLY:
                drawSun(canvas, s, 0.36f, 0.34f, 0.135f);
                drawCloud(canvas, s, 0.55f, 0.57f, 0.86f);
                break;
            case FOG:
                drawCloud(canvas, s, 0.50f, 0.36f, 0.86f);
                line(canvas, s, 0.20f, 0.70f, 0.80f, 0.70f);
                line(canvas, s, 0.28f, 0.84f, 0.72f, 0.84f);
                break;
            case RAIN:
                drawCloud(canvas, s, 0.50f, 0.34f, 0.86f);
                line(canvas, s, 0.34f, 0.68f, 0.29f, 0.84f);
                line(canvas, s, 0.51f, 0.68f, 0.46f, 0.84f);
                line(canvas, s, 0.68f, 0.68f, 0.63f, 0.84f);
                break;
            case SNOW:
                drawCloud(canvas, s, 0.50f, 0.34f, 0.86f);
                float r = s * 0.045f;
                canvas.drawCircle(s * 0.32f, s * 0.77f, r, fill);
                canvas.drawCircle(s * 0.50f, s * 0.84f, r, fill);
                canvas.drawCircle(s * 0.68f, s * 0.77f, r, fill);
                break;
            case THUNDER:
                drawCloud(canvas, s, 0.50f, 0.32f, 0.86f);
                Path bolt = new Path();
                bolt.moveTo(s * 0.53f, s * 0.58f);
                bolt.lineTo(s * 0.40f, s * 0.78f);
                bolt.lineTo(s * 0.50f, s * 0.78f);
                bolt.lineTo(s * 0.44f, s * 0.96f);
                bolt.lineTo(s * 0.63f, s * 0.71f);
                bolt.lineTo(s * 0.52f, s * 0.71f);
                bolt.close();
                canvas.drawPath(bolt, fill);
                break;
            case CLOUDY:
            default:
                drawCloud(canvas, s, 0.50f, 0.46f, 1f);
                break;
        }
        canvas.restore();
    }

    private void drawSun(Canvas canvas, float s, float cx, float cy, float r) {
        canvas.drawCircle(cx * s, cy * s, r * s, fill);
        float r1 = (r + 0.065f) * s;
        float r2 = (r + 0.135f) * s;
        for (int i = 0; i < 8; i++) {
            double a = Math.PI * i / 4.0;
            float dx = (float) Math.cos(a), dy = (float) Math.sin(a);
            canvas.drawLine(cx * s + dx * r1, cy * s + dy * r1,
                    cx * s + dx * r2, cy * s + dy * r2, stroke);
        }
    }

    private void drawCloud(Canvas canvas, float s, float cx, float cy, float scale) {
        float k = s * scale;
        float x = cx * s, y = cy * s;
        canvas.drawCircle(x - 0.19f * k, y + 0.05f * k, 0.155f * k, fill);
        canvas.drawCircle(x - 0.02f * k, y - 0.08f * k, 0.205f * k, fill);
        canvas.drawCircle(x + 0.18f * k, y + 0.04f * k, 0.150f * k, fill);
        canvas.drawRoundRect(new RectF(x - 0.31f * k, y + 0.02f * k, x + 0.31f * k, y + 0.185f * k),
                0.08f * k, 0.08f * k, fill);
    }

    private void line(Canvas canvas, float s, float x1, float y1, float x2, float y2) {
        canvas.drawLine(x1 * s, y1 * s, x2 * s, y2 * s, stroke);
    }
}
