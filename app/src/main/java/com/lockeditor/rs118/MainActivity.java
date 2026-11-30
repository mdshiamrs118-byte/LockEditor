package com.lockeditor.rs118;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Dashboard: live preview of the lock screen plus the settings, grouped by topic. */
public class MainActivity extends BaseActivity {
    private Config cfg, cfgP, cfgL;
    private boolean land;
    private LockPreview pv;
    private FrameLayout wrap;
    private float aspect = 2f; // long side / short side of the screen
    private int slotW;
    private TextView statWidgets, statGrid, statHidden, statusText;
    private View statusDot;
    private ObjectAnimator pulse;
    private View rowGrid, rowHide, rowNotif, rowTasker, rowBackups, rowAppearance;

    @Override
    protected boolean isSubScreen() { return false; }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        land = getSharedPreferences("lockeditor_ui", MODE_PRIVATE).getBoolean("editLand", false);
        loadConfigs();
        buildUi();
    }

    private void loadConfigs() {
        cfgP = ConfigStore.load(this);
        cfgL = ConfigStore.load(this, true);
        cfg = land ? cfgL : cfgP;
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadConfigs();
        pv.view.setConfig(cfg);
        pv.start();
        refresh();
    }

    @Override
    protected void onPause() {
        pv.stop();
        if (pulse != null) pulse.cancel();
        super.onPause();
    }

    // ---------- helpers ----------
    private void setSub(View row, String s) {
        TextView t = row.findViewWithTag("sub");
        if (t != null) t.setText(s);
    }

    private int hiddenCount() {
        boolean[] f = {cfgP.hideClock, cfgP.hideDate, cfgP.hideNotifs, cfgP.hideShortcuts,
                cfgP.hideLockIcon, cfgP.hideHints, cfgP.hideCarrier, cfgP.hideStatusBar};
        int n = 0;
        for (boolean x : f) if (x) n++;
        return n;
    }

    private static String themeName(int m) { return m == Ui.LIGHT ? "Light" : m == Ui.DARK ? "Dark" : "Follow system"; }

    private void refresh() {
        statWidgets.setText(String.valueOf(cfg.widgets.size()));
        statGrid.setText(cfg.rows + " × " + cfg.cols);
        int h = hiddenCount();
        statHidden.setText(h == 0 ? "None" : h + " hidden");
        setSub(rowGrid, cfg.rows + " × " + cfg.cols + " grid · insets " + cfg.insetTop + " / " + cfg.insetBottom + " dp");
        setSub(rowHide, h == 0 ? "Nothing hidden" : h + (h == 1 ? " element hidden" : " elements hidden"));
        boolean styled = cfgP.notifBg || cfgP.notifText != 0 || cfgP.notifRadius > 0;
        setSub(rowNotif, (styled ? "Custom card style" : "Stock cards") + " · " + (cfg.notifMode == 1 ? "Reflow" : "Stretch"));
        setSub(rowTasker, ExternalControl.allowed(this) ? "Tasker plugin and intents on" : "External control off");
        int n = BackupStore.list(this).size();
        setSub(rowBackups, n == 0 ? "No backups yet" : n + (n == 1 ? " backup saved" : " backups saved"));
        setSub(rowAppearance, themeName(Ui.mode(this)));
        JSONObject hook = ConfigStore.flags(this).optJSONObject("hook");
        boolean ok = hook != null;
        statusText.setText(ok ? "Active" : "Not connected");
        ((GradientDrawable) statusDot.getBackground()).setColor(ok ? C_GREEN : C_AMBER);
        if (pulse != null) pulse.cancel();
        statusDot.setAlpha(1f);
        if (ok) pulse = Anim.pulse(statusDot);
    }

    private int prevW() { return slotW; }
    private int prevH() { return Math.round(land ? slotW / aspect : slotW * aspect); }

    private void animatePreviewSize() {
        final FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) wrap.getLayoutParams();
        final int w0 = lp.width, h0 = lp.height, w1 = prevW(), h1 = prevH();
        ValueAnimator va = ValueAnimator.ofFloat(0f, 1f);
        va.setDuration(280);
        va.addUpdateListener(a -> {
            float f = (float) a.getAnimatedValue();
            lp.width = Math.round(w0 + (w1 - w0) * f);
            lp.height = Math.round(h0 + (h1 - h0) * f);
            wrap.setLayoutParams(lp);
        });
        va.start();
    }

    private void openSection(String s) {
        go(new Intent(this, SettingsActivity.class).putExtra("section", s));
    }

    private LinearLayout statRow(int iconRes, String label, TextView value) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, dp(6), 0, dp(6));
        r.addView(icon(iconRes, ui.sub, 18));
        TextView l = text(label, 13, ui.sub, false);
        l.setPadding(dp(10), 0, 0, 0);
        r.addView(l, new LinearLayout.LayoutParams(0, -2, 1f));
        value.setTextSize(14);
        value.setTextColor(ui.txt);
        value.setTypeface(value.getTypeface(), android.graphics.Typeface.BOLD);
        r.addView(value);
        return r;
    }

    // ---------- screen ----------
    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(ui.bg);
        scroll.setFillViewport(true);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(PAD), dp(22), dp(PAD), dp(28));
        scroll.addView(root);
        List<View> reveal = new ArrayList<>();

        // ---- top bar: logo, title, status ----
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(2), 0, 0, dp(16));
        top.addView(badge(R.drawable.ic_lock, ui.acc), new LinearLayout.LayoutParams(dp(44), dp(44)));
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.setPadding(dp(12), 0, dp(8), 0);
        titles.addView(text("Lock Editor", 22, ui.txt, true));
        titles.addView(text("Design your lock screen", 12, ui.sub, false));
        top.addView(titles, new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout pill = new LinearLayout(this);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        pill.setPadding(dp(11), dp(7), dp(12), dp(7));
        pill.setBackground(outlined(ui.card, 16, ui.line));
        statusDot = new View(this);
        GradientDrawable dot = new GradientDrawable();
        dot.setShape(GradientDrawable.OVAL);
        dot.setColor(C_AMBER);
        statusDot.setBackground(dot);
        pill.addView(statusDot, new LinearLayout.LayoutParams(dp(8), dp(8)));
        statusText = text("", 12, ui.txt, true);
        statusText.setPadding(dp(7), 0, 0, 0);
        pill.addView(statusText);
        pill.setOnClickListener(v -> go(new Intent(this, SetupActivity.class)));
        Anim.press(pill);
        top.addView(pill);
        root.addView(top);
        reveal.add(top);

        // ---- hero: live preview + quick facts + edit ----
        DisplayMetrics real = new DisplayMetrics();
        getWindowManager().getDefaultDisplay().getRealMetrics(real);
        aspect = Math.max(real.widthPixels, real.heightPixels) / (float) Math.max(1, Math.min(real.widthPixels, real.heightPixels));
        int inner = getResources().getDisplayMetrics().widthPixels - 2 * dp(PAD) - 2 * dp(14);
        slotW = Math.round(inner * 0.47f);
        int slotH = Math.round(slotW * aspect);

        LinearLayout hero = new LinearLayout(this);
        hero.setBackground(outlined(ui.card, 24, ui.line));
        hero.setPadding(dp(14), dp(14), dp(14), dp(14));
        hero.setBaselineAligned(false);

        FrameLayout slot = new FrameLayout(this);
        pv = new LockPreview(this, !ui.dark, land, cfg);
        wrap = new FrameLayout(this);
        wrap.addView(pv.view, new FrameLayout.LayoutParams(-1, -1));
        wrap.setOnClickListener(v -> openEditor());
        Anim.press(wrap);
        slot.addView(wrap, new FrameLayout.LayoutParams(prevW(), prevH(), Gravity.CENTER));
        hero.addView(slot, new LinearLayout.LayoutParams(slotW, slotH));

        LinearLayout side = new LinearLayout(this);
        side.setOrientation(LinearLayout.VERTICAL);
        side.setPadding(dp(14), 0, 0, 0);
        Segmented seg = new Segmented(this, ui, new String[]{"Portrait", "Landscape"}, land ? 1 : 0, i -> {
            land = i == 1;
            getSharedPreferences("lockeditor_ui", MODE_PRIVATE).edit().putBoolean("editLand", land).apply();
            cfg = land ? cfgL : cfgP;
            pv.view.setLandscape(land);
            pv.view.setConfig(cfg);
            animatePreviewSize();
            refresh();
        });
        side.addView(seg, new LinearLayout.LayoutParams(-1, dp(40)));
        TextView lbl = text("LAYOUT", 11, ui.sub, true);
        lbl.setLetterSpacing(0.1f);
        lbl.setPadding(dp(2), dp(16), 0, dp(4));
        side.addView(lbl);
        statWidgets = new TextView(this);
        statGrid = new TextView(this);
        statHidden = new TextView(this);
        side.addView(statRow(R.drawable.ic_widgets, "Widgets", statWidgets));
        side.addView(statRow(R.drawable.ic_grid, "Grid", statGrid));
        side.addView(statRow(R.drawable.ic_eye_off, "Hidden", statHidden));
        side.addView(new View(this), new LinearLayout.LayoutParams(-1, 0, 1f));
        side.addView(primaryButton("Edit layout", R.drawable.ic_edit, v -> openEditor()), new LinearLayout.LayoutParams(-1, dp(48)));
        hero.addView(side, new LinearLayout.LayoutParams(0, -1, 1f));
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(-1, -2);
        hlp.bottomMargin = dp(20);
        root.addView(hero, hlp);
        reveal.add(hero);

        // ---- Customize ----
        root.addView(groupTitle("Customize"));
        reveal.add(root.getChildAt(root.getChildCount() - 1));
        LinearLayout c1 = listCard();
        rowGrid = navRow(R.drawable.ic_grid, C_BLUE, "Grid & area", "", v -> openSection("grid"));
        rowHide = navRow(R.drawable.ic_eye_off, C_PURPLE, "Hide stock elements", "", v -> openSection("hide"));
        rowNotif = navRow(R.drawable.ic_bell, C_AMBER, "Notifications", "", v -> openSection("notif"));
        addRow(c1, rowGrid);
        addRow(c1, rowHide);
        addRow(c1, rowNotif);
        put(root, c1);
        reveal.add(c1);

        // ---- Automate & protect ----
        root.addView(groupTitle("Automate & protect"));
        reveal.add(root.getChildAt(root.getChildCount() - 1));
        LinearLayout c2 = listCard();
        rowTasker = navRow(R.drawable.ic_bolt, C_GREEN, "Tasker & intents", "", v -> openSection("automation"));
        rowBackups = navRow(R.drawable.ic_cloud, C_TEAL, "Backups", "", v -> go(new Intent(this, BackupsActivity.class)));
        addRow(c2, rowTasker);
        addRow(c2, rowBackups);
        put(root, c2);
        reveal.add(c2);

        // ---- App ----
        root.addView(groupTitle("App"));
        reveal.add(root.getChildAt(root.getChildCount() - 1));
        LinearLayout c3 = listCard();
        rowAppearance = navRow(R.drawable.ic_contrast, C_PINK, "Appearance", "", v -> openSection("appearance"));
        addRow(c3, rowAppearance);
        addRow(c3, navRow(R.drawable.ic_check, C_RED, "Setup check", "Verify that everything works",
                v -> go(new Intent(this, SetupActivity.class))));
        addRow(c3, navRow(R.drawable.ic_wrench, C_GRAY, "Tools & advanced", "Status log, restart, safe mode, limits",
                v -> openSection("tools")));
        put(root, c3);
        reveal.add(c3);

        String ver = "";
        try { ver = " v" + getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Throwable ignored) { }
        TextView foot = text("Lock Editor" + ver + " · LSPosed module", 11, ui.sub, false);
        foot.setGravity(Gravity.CENTER);
        foot.setPadding(0, dp(8), 0, 0);
        root.addView(foot, new LinearLayout.LayoutParams(-1, -2));

        setContentView(scroll);
        refresh();
        Anim.staggerIn(reveal, 40, 55);
    }

    private void openEditor() {
        go(new Intent(this, EditorActivity.class).putExtra("land", land));
    }
}
