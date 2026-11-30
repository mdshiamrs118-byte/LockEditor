package com.lockeditor.rs118;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Segmented control with a sliding selection pill. */
public class Segmented extends FrameLayout {
    public interface Listener { void onSelected(int index); }

    private final Ui ui;
    private final View pill;
    private final TextView[] labels;
    private final float d;
    private final int pad;
    private int selected;
    private Listener listener;

    public Segmented(Context c, Ui ui, String[] options, int selected, Listener l) {
        super(c);
        this.ui = ui;
        this.selected = selected;
        this.listener = l;
        d = c.getResources().getDisplayMetrics().density;
        pad = Math.round(3 * d);
        setBackground(shape(ui.track, 14));

        pill = new View(c);
        pill.setBackground(shape(ui.acc, 11));
        addView(pill, new LayoutParams(0, 0));

        LinearLayout row = new LinearLayout(c);
        row.setPadding(pad, pad, pad, pad);
        labels = new TextView[options.length];
        for (int i = 0; i < options.length; i++) {
            final int idx = i;
            TextView t = new TextView(c);
            t.setText(options[i]);
            t.setTextSize(13);
            t.setTypeface(t.getTypeface(), android.graphics.Typeface.BOLD);
            t.setGravity(Gravity.CENTER);
            t.setOnClickListener(v -> select(idx, true));
            labels[i] = t;
            row.addView(t, new LinearLayout.LayoutParams(0, -1, 1f));
        }
        addView(row, new LayoutParams(-1, -1));
        paint();
    }

    private GradientDrawable shape(int color, int radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radiusDp * d);
        return g;
    }

    private void paint() {
        for (int i = 0; i < labels.length; i++) labels[i].setTextColor(i == selected ? Color.WHITE : ui.sub);
    }

    private int cellWidth() { return (getWidth() - 2 * pad) / Math.max(1, labels.length); }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        LayoutParams lp = (LayoutParams) pill.getLayoutParams();
        lp.width = cellWidth();
        lp.height = h - 2 * pad;
        lp.leftMargin = pad;
        lp.topMargin = pad;
        pill.setLayoutParams(lp);
        pill.setTranslationX(selected * cellWidth());
    }

    public void select(int index, boolean notify) {
        if (index == selected) return;
        selected = index;
        pill.animate().translationX(index * cellWidth()).setDuration(240).setInterpolator(new DecelerateInterpolator(1.5f)).start();
        paint();
        if (notify && listener != null) listener.onSelected(index);
    }
}
