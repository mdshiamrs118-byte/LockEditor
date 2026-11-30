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
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import java.util.Locale;

/** Style of the notification cards on the lock screen: background colour and opacity, corner radius, text colour. */
public final class NotifBgDialog {
    public interface OnApply { void apply(boolean custom, int argb, int radiusDp, int textMode); }

    private static final int[] SWATCHES = {0x000000, 0x202124, 0x0D1B3A, 0x3B5BDB, 0x6A1B9A, 0xB3261E, 0x1B7F4B, 0xE0A100, 0xFFFFFF};
    private static final String[] TEXT_MODES = {"Stock", "Auto", "Light", "Dark"};

    private NotifBgDialog() { }

    private static GradientDrawable shape(Activity a, int color, float radiusDp, int strokeColor) {
        float d = a.getResources().getDisplayMetrics().density;
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radiusDp * d);
        if (strokeColor != 0) g.setStroke(Math.round(d), strokeColor);
        return g;
    }

    private static TextView label(Activity a, Ui ui, String s, float d) {
        TextView t = new TextView(a);
        t.setText(s);
        t.setTextColor(ui.sub);
        t.setTextSize(12);
        t.setPadding(0, Math.round(12 * d), 0, Math.round(6 * d));
        return t;
    }

    public static void show(final Activity a, boolean customNow, int argbNow, int radiusNow, int textNow, final OnApply cb) {
        final Ui ui = new Ui(a);
        final float d = a.getResources().getDisplayMetrics().density;
        final boolean[] custom = {customNow};
        final int[] rgb = {argbNow & 0xFFFFFF};
        final int[] alpha = {Math.round((argbNow >>> 24) * 100f / 255f)};
        final int[] radius = {Math.max(0, Math.min(32, radiusNow))};
        final int[] text = {Math.max(0, Math.min(3, textNow))};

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
        final TextView prev = new TextView(a);
        prev.setText("Notification text");
        prev.setTextSize(14);
        prev.setGravity(Gravity.CENTER_VERTICAL);
        prev.setPadding(Math.round(16 * d), 0, Math.round(16 * d), 0);
        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(-1, Math.round(60 * d));
        plp.setMargins(Math.round(12 * d), Math.round(12 * d), Math.round(12 * d), Math.round(12 * d));
        backdrop.addView(prev, plp);
        box.addView(backdrop, new LinearLayout.LayoutParams(-1, -2));

        box.addView(label(a, ui, "Color", d));

        final EditText hex = new EditText(a);
        final TextView opLabel = new TextView(a);
        final TextView radLabel = new TextView(a);
        final TextView[] textBtns = new TextView[TEXT_MODES.length];
        final Runnable[] refresh = new Runnable[1];

        LinearLayout sws = new LinearLayout(a);
        for (final int c : SWATCHES) {
            View s = new View(a);
            s.setBackground(shape(a, 0xFF000000 | c, 15, ui.line));
            s.setOnClickListener(v -> {
                rgb[0] = c;
                hex.setText(String.format(Locale.US, "%06X", c));
                refresh[0].run();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Math.round(30 * d), Math.round(30 * d));
            lp.rightMargin = Math.round(6 * d);
            sws.addView(s, lp);
        }
        HorizontalScrollView hs = new HorizontalScrollView(a);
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
            @Override public void onProgressChanged(SeekBar s, int p, boolean user) { alpha[0] = p; refresh[0].run(); }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) { }
        });
        box.addView(sb, new LinearLayout.LayoutParams(-1, Math.round(36 * d)));

        radLabel.setTextColor(ui.txt);
        radLabel.setTextSize(13);
        radLabel.setPadding(0, Math.round(4 * d), 0, 0);
        box.addView(radLabel);
        SeekBar rb = new SeekBar(a);
        rb.setMax(32);
        rb.setProgress(radius[0]);
        rb.setProgressTintList(android.content.res.ColorStateList.valueOf(ui.acc));
        rb.setThumbTintList(android.content.res.ColorStateList.valueOf(ui.acc));
        rb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean user) { radius[0] = p; refresh[0].run(); }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) { }
        });
        box.addView(rb, new LinearLayout.LayoutParams(-1, Math.round(36 * d)));

        box.addView(label(a, ui, "Text color", d));
        LinearLayout tr = new LinearLayout(a);
        for (int i = 0; i < TEXT_MODES.length; i++) {
            final int idx = i;
            TextView t = new TextView(a);
            t.setText(TEXT_MODES[i]);
            t.setTextSize(13);
            t.setGravity(Gravity.CENTER);
            t.setOnClickListener(v -> { text[0] = idx; refresh[0].run(); });
            textBtns[i] = t;
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Math.round(38 * d), 1f);
            lp.rightMargin = Math.round(4 * d);
            tr.addView(t, lp);
        }
        box.addView(tr);

        TextView note = new TextView(a);
        note.setText("Applies to notification cards on the lock screen only. Auto picks light or dark text from the card colour. "
                + "Text colour and corner radius work together with the custom background.");
        note.setTextColor(ui.sub);
        note.setTextSize(11);
        note.setPadding(0, Math.round(8 * d), 0, 0);
        box.addView(note);

        refresh[0] = () -> {
            int argb = (Math.round(alpha[0] * 255f / 100f) << 24) | rgb[0];
            prev.setBackground(shape(a, argb, radius[0] > 0 ? radius[0] : 12, 0));
            int tc = Config.notifTextColor(text[0], true, argb);
            prev.setTextColor(tc != 0 ? tc : Color.WHITE);
            opLabel.setText("Opacity  " + alpha[0] + "%");
            radLabel.setText(radius[0] == 0 ? "Corner radius  stock" : "Corner radius  " + radius[0] + " dp");
            for (int i = 0; i < textBtns.length; i++) {
                boolean on = i == text[0];
                textBtns[i].setBackground(shape(a, on ? ui.acc : ui.track, 14, 0));
                textBtns[i].setTextColor(on ? Color.WHITE : ui.txt);
            }
        };
        refresh[0].run();

        ScrollView sv = new ScrollView(a);
        sv.addView(box);
        new AlertDialog.Builder(a, ui.dialogTheme()).setTitle("Notification card style").setView(sv)
                .setPositiveButton("Apply", (x, w) ->
                        cb.apply(custom[0], (Math.round(alpha[0] * 255f / 100f) << 24) | rgb[0], radius[0], text[0]))
                .setNegativeButton("Cancel", null).show();
    }
}
