package com.lockeditor.rs118;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import java.util.Locale;

/** Picks the colour and opacity of the notification cards on the lock screen. */
public final class NotifBgDialog {
    public interface OnApply { void apply(boolean custom, int argb); }

    private static final int[] SWATCHES = {0x000000, 0x202124, 0x0D1B3A, 0x3B5BDB, 0x6A1B9A, 0xB3261E, 0x1B7F4B, 0xE0A100, 0xFFFFFF};

    private NotifBgDialog() { }

    private static GradientDrawable shape(Activity a, int color, int radiusDp, int strokeColor) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radiusDp * a.getResources().getDisplayMetrics().density);
        if (strokeColor != 0) g.setStroke(Math.round(a.getResources().getDisplayMetrics().density), strokeColor);
        return g;
    }

    public static void show(final Activity a, boolean customNow, int argbNow, final OnApply cb) {
        final Ui ui = new Ui(a);
        final float d = a.getResources().getDisplayMetrics().density;
        final boolean[] custom = {customNow};
        final int[] rgb = {argbNow & 0xFFFFFF};
        final int[] alpha = {Math.round((argbNow >>> 24) * 100f / 255f)};

        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Math.round(20 * d), Math.round(8 * d), Math.round(20 * d), Math.round(8 * d));

        final Switch sw = new Switch(a);
        sw.setText("Custom background");
        sw.setTextColor(ui.txt);
        sw.setChecked(custom[0]);
        sw.setOnCheckedChangeListener((v, on) -> custom[0] = on);
        box.addView(sw, new LinearLayout.LayoutParams(-1, Math.round(48 * d)));

        // preview over a grey backdrop so the opacity is visible
        FrameLayout backdrop = new FrameLayout(a);
        backdrop.setBackground(shape(a, 0xFF808080, 12, 0));
        final View prev = new View(a);
        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(-1, Math.round(56 * d));
        plp.setMargins(Math.round(12 * d), Math.round(12 * d), Math.round(12 * d), Math.round(12 * d));
        backdrop.addView(prev, plp);
        box.addView(backdrop, new LinearLayout.LayoutParams(-1, -2));

        TextView cl = new TextView(a);
        cl.setText("Color");
        cl.setTextColor(ui.sub);
        cl.setTextSize(12);
        cl.setPadding(0, Math.round(12 * d), 0, Math.round(6 * d));
        box.addView(cl);

        final EditText hex = new EditText(a);
        final TextView opLabel = new TextView(a);
        final Runnable[] refresh = new Runnable[1];

        LinearLayout sws = new LinearLayout(a);
        for (final int c : SWATCHES) {
            View s = new View(a);
            s.setBackground(shape(a, 0xFF000000 | c, 17, ui.line));
            s.setOnClickListener(v -> {
                rgb[0] = c;
                hex.setText(String.format(Locale.US, "%06X", c));
                refresh[0].run();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Math.round(30 * d), Math.round(30 * d));
            lp.rightMargin = Math.round(6 * d);
            sws.addView(s, lp);
        }
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(a);
        hs.setHorizontalScrollBarEnabled(false);
        hs.addView(sws);
        box.addView(hs);

        hex.setSingleLine(true);
        hex.setHint("RRGGBB");
        hex.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        hex.setFilters(new InputFilter[]{new InputFilter.LengthFilter(6)});
        hex.setTextColor(ui.txt);
        hex.setHintTextColor(ui.sub);
        hex.setText(String.format(Locale.US, "%06X", rgb[0]));
        hex.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int c, int af) { }
            @Override public void onTextChanged(CharSequence s, int st, int b, int c) { }
            @Override public void afterTextChanged(Editable e) {
                if (e.length() != 6) return;
                try {
                    rgb[0] = Integer.parseInt(e.toString(), 16);
                    refresh[0].run();
                } catch (NumberFormatException ignored) { }
            }
        });
        box.addView(hex, new LinearLayout.LayoutParams(-1, -2));

        opLabel.setTextColor(ui.txt);
        opLabel.setTextSize(13);
        opLabel.setPadding(0, Math.round(8 * d), 0, 0);
        box.addView(opLabel);
        SeekBar sb = new SeekBar(a);
        sb.setMax(100);
        sb.setProgress(alpha[0]);
        sb.setProgressTintList(android.content.res.ColorStateList.valueOf(ui.acc));
        sb.setThumbTintList(android.content.res.ColorStateList.valueOf(ui.acc));
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean user) {
                alpha[0] = p;
                refresh[0].run();
            }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) { }
        });
        box.addView(sb, new LinearLayout.LayoutParams(-1, Math.round(36 * d)));

        TextView note = new TextView(a);
        note.setText("Replaces the colour of the notification cards on the lock screen (the original background is not drawn). "
                + "Their text keeps its colour, so pick a dark colour if the text is white.");
        note.setTextColor(ui.sub);
        note.setTextSize(11);
        note.setPadding(0, Math.round(6 * d), 0, 0);
        box.addView(note);

        refresh[0] = () -> {
            int argb = (Math.round(alpha[0] * 255f / 100f) << 24) | rgb[0];
            prev.setBackground(shape(a, argb, 14, 0));
            opLabel.setText("Opacity  " + alpha[0] + "%");
        };
        refresh[0].run();

        ScrollView sv = new ScrollView(a);
        sv.addView(box);
        new AlertDialog.Builder(a, ui.dialogTheme()).setTitle("Notification background").setView(sv)
                .setPositiveButton("Apply", (x, w) -> cb.apply(custom[0], (Math.round(alpha[0] * 255f / 100f) << 24) | rgb[0]))
                .setNegativeButton("Cancel", null).show();
    }
}
