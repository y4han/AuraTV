package io.github.aura.tvlauncher;

import android.content.Context;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.TextView;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;

final class PanelUi {
    final Context context;

    PanelUi(Context context) { this.context = context; }

    int dpi(float dp) { return Ui.dpi(context, dp); }

    GradientDrawable roundedBg(int color, float radiusDp, float strokeWidthDp, int strokeColor) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setColor(color);
        d.setCornerRadius(Ui.dp(context, radiusDp));
        if (strokeWidthDp > 0) d.setStroke(dpi(strokeWidthDp), strokeColor);
        return d;
    }

    StateListDrawable fieldBackground() {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_focused}, roundedBg(0x2EFFFFFF, 12f, 1.2f, 0xB3FFFFFF));
        s.addState(new int[]{}, roundedBg(0x14FFFFFF, 12f, 1f, 0x22FFFFFF));
        return s;
    }

    TextView makeButton(String label, final Runnable action) {
        TextView b = new TextView(context);
        b.setText(label);
        b.setTextColor(0xFFFFFFFF);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f);
        b.setTypeface(Ui.MEDIUM);
        b.setGravity(Gravity.CENTER);
        b.setIncludeFontPadding(false);
        b.setPadding(dpi(22f), dpi(13f), dpi(22f), dpi(13f));
        b.setFocusable(true);
        b.setClickable(true);
        b.setBackground(fieldBackground());
        b.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                action.run();
            }
        });
        return b;
    }
}
