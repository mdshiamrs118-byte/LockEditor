package com.lockeditor.rs118;

import android.app.Activity;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

import java.util.Locale;
import java.util.function.Consumer;

/** Shared look for the app screens: cards, icon badges, list rows, headers, light/dark colours. */
public abstract class BaseActivity extends Activity {
    protected static final int PAD = 16, GAP = 12, CARD_PAD = 16;
    protected static final int C_BLUE = 0xFF4C6EF5, C_PURPLE = 0xFF7950F2, C_AMBER = 0xFFF59F00, C_GREEN = 0xFF37B24D,
            C_TEAL = 0xFF15AABF, C_PINK = 0xFFE64980, C_GRAY = 0xFF868E96, C_RED = 0xFFF03E3E;

    protected Ui ui;
    protected float d;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        ui = new Ui(this);
        d = getResources().getDisplayMetrics().density;
        ui.window(this);
    }

    protected int dp(int v) { return Math.round(v * d); }

    protected GradientDrawable rounded(int color, int radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    protected GradientDrawable outlined(int color, int radiusDp, int strokeColor) {
        GradientDrawable g = rounded(color, radiusDp);
        g.setStroke(Math.max(1, dp(1)), strokeColor);
        return g;
    }

    protected TextView text(String s, int sizeSp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sizeSp);
        t.setTextColor(color);
        if (bold) t.setTypeface(t.getTypeface(), android.graphics.Typeface.BOLD);
        return t;
    }

    protected LinearLayout card(String heading) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(CARD_PAD), dp(CARD_PAD), dp(CARD_PAD), dp(CARD_PAD - 4));
        c.setBackground(outlined(ui.card, 20, ui.line));
        c.setClipToOutline(true);
        if (heading != null) {
            TextView h = text(heading.toUpperCase(Locale.ROOT), 11, ui.sub, true);
            h.setLetterSpacing(0.08f);
            h.setPadding(dp(2), 0, 0, dp(8));
            c.addView(h);
        }
        return c;
    }

    /** Adds a view to a column with the gap below it. */
    protected void put(LinearLayout col, View v) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(GAP);
        col.addView(v, lp);
    }

    protected LinearLayout rowBase() {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setMinimumHeight(dp(40));
        return r;
    }

    protected void styleSwitch(Switch sw) {
        sw.setThumbTintList(new ColorStateList(new int[][]{{android.R.attr.state_checked}, {}},
                new int[]{Color.WHITE, ui.dark ? 0xFFB0B6C3 : Color.WHITE}));
        sw.setTrackTintList(new ColorStateList(new int[][]{{android.R.attr.state_checked}, {}},
                new int[]{ui.acc, ui.dark ? 0xFF454B58 : 0xFFC9CED8}));
    }

    protected View switchRow(String label, boolean init, Consumer<Boolean> cb) {
        LinearLayout r = rowBase();
        TextView t = text(label, 14, ui.txt, false);
        Switch sw = new Switch(this);
        styleSwitch(sw);
        sw.setChecked(init);
        sw.setOnCheckedChangeListener((v, on) -> cb.accept(on));
        r.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
        r.addView(sw);
        return r;
    }

    protected View tapRow(String label, View.OnClickListener l) {
        LinearLayout r = rowBase();
        r.addView(text(label, 14, ui.txt, false), new LinearLayout.LayoutParams(0, -2, 1f));
        r.addView(icon(R.drawable.ic_chevron, ui.sub, 18));
        r.setOnClickListener(l);
        return r;
    }

    /** Small rounded button used in cards and lists. */
    protected TextView button(String label, boolean primary, View.OnClickListener l) {
        TextView t = text(label, 13, primary ? Color.WHITE : ui.txt, true);
        t.setGravity(Gravity.CENTER);
        t.setBackground(rounded(primary ? ui.acc : ui.track, 16));
        t.setOnClickListener(l);
        return t;
    }

    // ---------------- icons, badges, rows ----------------
    protected ImageView icon(int res, int color, int sizeDp) {
        ImageView v = new ImageView(this);
        v.setImageResource(res);
        v.setImageTintList(ColorStateList.valueOf(color));
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp)));
        return v;
    }

    /** Coloured rounded square with a white icon. */
    protected View badge(int res, int color) {
        LinearLayout b = new LinearLayout(this);
        b.setGravity(Gravity.CENTER);
        b.setBackground(rounded(color, 11));
        ImageView i = icon(res, Color.WHITE, 20);
        b.addView(i);
        return b;
    }

    private Drawable ripple() {
        TypedValue tv = new TypedValue();
        getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true);
        return getDrawable(tv.resourceId);
    }

    protected LinearLayout rowLayout() {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(14), dp(12), dp(14), dp(12));
        r.setBackground(ripple());
        return r;
    }

    private LinearLayout textColumn(String title, String sub) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(14), 0, dp(8), 0);
        col.addView(text(title, 15, ui.txt, true));
        if (sub != null) {
            TextView s = text(sub, 12, ui.sub, false);
            s.setTag("sub");
            s.setSingleLine(true);
            s.setEllipsize(TextUtils.TruncateAt.END);
            col.addView(s);
        }
        return col;
    }

    /** List row with a coloured icon badge, title, subtitle (tagged "sub") and a chevron. */
    protected View navRow(int iconRes, int color, String title, String sub, View.OnClickListener l) {
        LinearLayout r = rowLayout();
        r.addView(badge(iconRes, color), new LinearLayout.LayoutParams(dp(38), dp(38)));
        r.addView(textColumn(title, sub), new LinearLayout.LayoutParams(0, -2, 1f));
        r.addView(icon(R.drawable.ic_chevron, ui.sub, 20));
        r.setOnClickListener(l);
        return r;
    }

    /** List row with an icon badge, title, optional subtitle and a switch. */
    protected View switchRowIcon(int iconRes, int color, String title, String sub, boolean init, Consumer<Boolean> cb) {
        LinearLayout r = rowLayout();
        r.addView(badge(iconRes, color), new LinearLayout.LayoutParams(dp(38), dp(38)));
        r.addView(textColumn(title, sub), new LinearLayout.LayoutParams(0, -2, 1f));
        final Switch sw = new Switch(this);
        styleSwitch(sw);
        sw.setChecked(init);
        sw.setOnCheckedChangeListener((v, on) -> cb.accept(on));
        r.addView(sw);
        r.setOnClickListener(v -> sw.toggle());
        return r;
    }

    /** Vertical card that holds list rows separated by hairlines. */
    protected LinearLayout listCard() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(outlined(ui.card, 20, ui.line));
        c.setClipToOutline(true);
        return c;
    }

    protected void addRow(LinearLayout card, View row) {
        if (card.getChildCount() > 0) {
            View line = new View(this);
            line.setBackgroundColor(ui.line);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, 1);
            lp.leftMargin = dp(66);
            card.addView(line, lp);
        }
        card.addView(row, new LinearLayout.LayoutParams(-1, -2));
    }

    protected TextView groupTitle(String s) {
        TextView t = text(s.toUpperCase(Locale.ROOT), 11, ui.sub, true);
        t.setLetterSpacing(0.1f);
        t.setPadding(dp(6), dp(6), 0, dp(8));
        return t;
    }

    /** Page header: optional back button, title and description. */
    protected LinearLayout header(String title, String sub, boolean back) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, dp(4), 0, dp(14));
        if (back) {
            LinearLayout b = new LinearLayout(this);
            b.setGravity(Gravity.CENTER);
            b.setBackground(outlined(ui.card, 14, ui.line));
            b.addView(icon(R.drawable.ic_back, ui.txt, 22));
            b.setOnClickListener(v -> finish());
            Anim.press(b);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(42), dp(42));
            lp.rightMargin = dp(14);
            r.addView(b, lp);
        }
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(text(title, 24, ui.txt, true));
        if (sub != null) {
            TextView s = text(sub, 13, ui.sub, false);
            s.setPadding(0, dp(2), 0, 0);
            col.addView(s);
        }
        r.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
        return r;
    }

    protected LinearLayout primaryButton(String label, int iconRes, View.OnClickListener l) {
        LinearLayout b = new LinearLayout(this);
        b.setGravity(Gravity.CENTER);
        b.setBackground(rounded(ui.acc, 15));
        b.addView(icon(iconRes, Color.WHITE, 18));
        TextView t = text(label, 14, Color.WHITE, true);
        t.setPadding(dp(8), 0, 0, 0);
        b.addView(t);
        b.setOnClickListener(l);
        Anim.press(b);
        return b;
    }

    // ---------------- navigation ----------------
    protected void go(Intent i) {
        startActivity(i);
        overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left);
    }

    protected boolean isSubScreen() { return true; }

    @Override
    public void finish() {
        super.finish();
        if (isSubScreen()) overridePendingTransition(R.anim.slide_in_left, R.anim.slide_out_right);
    }
}
