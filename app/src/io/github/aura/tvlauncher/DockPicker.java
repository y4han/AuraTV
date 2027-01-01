package io.github.aura.tvlauncher;

import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.TextView;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Owns the temporary selection and focus loop. Only Save commits edits. */
final class DockPicker {
    interface Listener {
        void toggle();
        void save(Set<String> checked);
        void reset();
        void cancel();
    }

    private DockPicker() {}

    private static LinearLayout.LayoutParams wrap() {
        return new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    }

    static FrameLayout create(final PanelUi ui, Map<String, String> candidates,
                              List<String> selected, final Listener listener) {
        FrameLayout overlay = new FrameLayout(ui.context);
        overlay.setBackgroundColor(0xCC04050B);
        overlay.setClickable(true);
        overlay.setFocusable(false);

        LinearLayout panel = new LinearLayout(ui.context);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(ui.roundedBg(0xB80B0E16, 26f, 1f, 0x24FFFFFF));
        panel.setPadding(ui.dpi(34f), ui.dpi(20f), ui.dpi(34f), ui.dpi(16f));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ui.dpi(720f),
                FrameLayout.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.CENTER;

        TextView title = new TextView(ui.context);
        title.setText("Dock 应用");
        title.setTextColor(0xFFFFFFFF);
        title.setTypeface(Ui.BOLD);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 28f);
        title.setIncludeFontPadding(false);
        panel.addView(title);

        TextView sub = new TextView(ui.context);
        sub.setText("勾选的应用会出现在首页图标栏 · 顺序即列表顺序 · 未安装的自动跳过");
        sub.setTextColor(0xB3FFFFFF);
        sub.setTypeface(Ui.REGULAR);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        sub.setIncludeFontPadding(false);
        LinearLayout.LayoutParams subLp = wrap();
        subLp.topMargin = ui.dpi(6f);
        subLp.bottomMargin = ui.dpi(8f);
        panel.addView(sub, subLp);

        final Set<String> current = new HashSet<>(selected);
        final List<TextView> rows = new ArrayList<>();

        // The list is scrollable: any TV can carry dozens of apps, and the panel must
        // never push its buttons off the bottom of a 1080p screen.
        ScrollView scroller = new ScrollView(ui.context);
        scroller.setVerticalScrollBarEnabled(false);
        LinearLayout list = new LinearLayout(ui.context);
        list.setOrientation(LinearLayout.VERTICAL);
        scroller.addView(list);

        for (Map.Entry<String, String> candidate : candidates.entrySet()) {
            final String pkg = candidate.getKey();
            final String name = candidate.getValue();
            final TextView row = new TextView(ui.context);
            final boolean on = current.contains(pkg);
            row.setText((on ? "✓  " : "     ") + name);
            row.setTextColor(on ? 0xFFFFFFFF : 0xB3FFFFFF);
            row.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f);
            row.setTypeface(Ui.MEDIUM);
            row.setIncludeFontPadding(false);
            row.setPadding(ui.dpi(14f), ui.dpi(9f), ui.dpi(14f), ui.dpi(9f));
            row.setId(View.generateViewId());
            row.setFocusable(true);
            row.setClickable(true);
            row.setBackground(ui.fieldBackground());
            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (current.contains(pkg)) {
                        current.remove(pkg);
                    } else {
                        current.add(pkg);
                    }
                    final boolean nowOn = current.contains(pkg);
                    row.setText((nowOn ? "✓  " : "     ") + name);
                    row.setTextColor(nowOn ? 0xFFFFFFFF : 0xB3FFFFFF);
                    listener.toggle();
                }
            });
            row.setOnFocusChangeListener(new View.OnFocusChangeListener() {
                @Override
                public void onFocusChange(View v, boolean hasFocus) {
                    if (hasFocus) scroller.smoothScrollTo(0, Math.max(0, v.getTop() - ui.dpi(30f)));
                }
            });
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, ui.dpi(40f));
            rowLp.topMargin = ui.dpi(4f);
            list.addView(row, rowLp);
            rows.add(row);
        }
        LinearLayout.LayoutParams scLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, ui.dpi(290f));
        scLp.topMargin = ui.dpi(4f);
        panel.addView(scroller, scLp);

        LinearLayout buttons = new LinearLayout(ui.context);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams btnLp = wrap();
        btnLp.topMargin = ui.dpi(12f);
        panel.addView(buttons, btnLp);

        TextView save = ui.makeButton("保存", new Runnable() {
            @Override
            public void run() {
                listener.save(current);
            }
        });
        buttons.addView(save);

        TextView reset = ui.makeButton("恢复推荐", new Runnable() {
            @Override
            public void run() {
                listener.reset();
            }
        });
        LinearLayout.LayoutParams resetLp = wrap();
        resetLp.leftMargin = ui.dpi(12f);
        buttons.addView(reset, resetLp);

        TextView cancel = ui.makeButton("取消", new Runnable() {
            @Override
            public void run() {
                listener.cancel();
            }
        });
        LinearLayout.LayoutParams cancelLp = wrap();
        cancelLp.leftMargin = ui.dpi(12f);
        buttons.addView(cancel, cancelLp);

        overlay.addView(panel, lp);
        // Focus must never escape a modal: on a remote there is no pointer to steer back,
        // and the home tiles underneath would steal the OK press. Pin the last row to the
        // button row, the buttons back up to the last row, and the first row's "up" to the
        // first button, so the panel behaves like one closed loop.
        if (!rows.isEmpty()) {
            TextView firstRow = rows.get(0);
            TextView lastRow = rows.get(rows.size() - 1);
            TextView[] btns = {save, reset, cancel};
            for (TextView b : btns) {
                if (b.getId() == View.NO_ID) b.setId(View.generateViewId());
                b.setNextFocusUpId(lastRow.getId());
                b.setNextFocusDownId(firstRow.getId());
            }
            lastRow.setNextFocusDownId(save.getId());
            firstRow.setNextFocusUpId(save.getId());
            firstRow.requestFocus();
        }
        return overlay;
    }
}
