package com.lockeditor.rs118;

import android.app.AlertDialog;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.Bundle;
import android.text.InputType;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;

/** One page per settings category: grid, hide, notifications, automation, tools, appearance. */
public class SettingsActivity extends BaseActivity {
    private String section;
    private Config cfg, cfgP, cfgL;
    private boolean land;
    private Limits lim;
    private LockPreview pv;
    private ScrollView scroll;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        section = getIntent().getStringExtra("section");
        if (section == null) section = "grid";
        land = getSharedPreferences("lockeditor_ui", MODE_PRIVATE).getBoolean("editLand", false);
        cfgP = ConfigStore.load(this);
        cfgL = ConfigStore.load(this, true);
        cfg = land ? cfgL : cfgP;
        lim = Limits.load(this);
        build();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (pv != null) pv.start();
    }

    @Override
    protected void onPause() {
        if (pv != null) pv.stop();
        super.onPause();
    }

    private void save() {
        ConfigStore.saveLayout(this, cfgP, false);
        if (land) ConfigStore.saveLayout(this, cfgL, true); // only once the landscape layout is being edited
        if (pv != null) pv.view.invalidate();
    }

    private AlertDialog.Builder dialog() { return new AlertDialog.Builder(this, ui.dialogTheme()); }

    // ---------- page ----------
    private void build() {
        scroll = new ScrollView(this);
        scroll.setBackgroundColor(ui.bg);
        scroll.setFillViewport(true);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(PAD), dp(20), dp(PAD), dp(28));
        scroll.addView(root);

        String title, desc;
        boolean preview = false;
        switch (section) {
            case "hide": title = "Hide stock elements"; desc = "Remove parts of the stock lock screen."; preview = true; break;
            case "notif": title = "Notifications"; desc = "Size, position and style of the notification list."; preview = true; break;
            case "automation": title = "Tasker & intents"; desc = "Control widgets and layouts from Tasker."; break;
            case "tools": title = "Tools & advanced"; desc = "Diagnostics, maintenance and limits."; break;
            case "appearance": title = "Appearance"; desc = "How this app looks."; break;
            default: title = "Grid & area"; desc = "Rows, columns and the area widgets can use."; preview = true; break;
        }
        root.addView(header(title, desc, true));
        if (preview) put(root, previewCard());

        switch (section) {
            case "hide": buildHide(root); break;
            case "notif": buildNotif(root); break;
            case "automation": buildAutomation(root); break;
            case "tools": buildTools(root); break;
            case "appearance": buildAppearance(root); break;
            default: buildGrid(root); break;
        }
        setContentView(scroll);
        List<View> reveal = new ArrayList<>();
        for (int i = 1; i < root.getChildCount(); i++) reveal.add(root.getChildAt(i));
        Anim.staggerIn(reveal, 60, 50);
    }

    /** Live preview with the portrait / landscape switch (per-layout settings follow it). */
    private View previewCard() {
        LinearLayout c = card(null);
        c.setOrientation(LinearLayout.HORIZONTAL);
        c.setGravity(Gravity.CENTER_VERTICAL);
        c.setPadding(dp(14), dp(14), dp(14), dp(14));
        DisplayMetrics real = new DisplayMetrics();
        getWindowManager().getDefaultDisplay().getRealMetrics(real);
        float aspect = Math.max(real.widthPixels, real.heightPixels) / (float) Math.max(1, Math.min(real.widthPixels, real.heightPixels));
        int w = land ? dp(150) : dp(84);
        int h = Math.round(land ? w / aspect : w * aspect);
        pv = new LockPreview(this, !ui.dark, land, cfg);
        c.addView(pv.view, new LinearLayout.LayoutParams(w, h));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(16), 0, 0, 0);
        TextView lbl = text("LIVE PREVIEW", 11, ui.sub, true);
        lbl.setLetterSpacing(0.1f);
        lbl.setPadding(dp(2), 0, 0, dp(8));
        col.addView(lbl);
        Segmented seg = new Segmented(this, ui, new String[]{"Portrait", "Landscape"}, land ? 1 : 0, i -> {
            getSharedPreferences("lockeditor_ui", MODE_PRIVATE).edit().putBoolean("editLand", i == 1).apply();
            scroll.postDelayed(this::recreate, 250);
        });
        col.addView(seg, new LinearLayout.LayoutParams(-1, dp(40)));
        TextView note = text(section.equals("hide")
                ? "These switches apply to both layouts."
                : "You are editing the " + (land ? "landscape" : "portrait") + " layout.", 12, ui.sub, false);
        note.setPadding(dp(2), dp(10), 0, 0);
        col.addView(note);
        c.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
        return c;
    }

    // ---------- controls ----------
    private TextView circleBtn(String s, View.OnClickListener l) {
        TextView t = text(s, 20, ui.acc, true);
        t.setGravity(Gravity.CENTER);
        t.setBackground(rounded(ui.track, 20));
        t.setOnClickListener(l);
        Anim.press(t);
        t.setLayoutParams(new LinearLayout.LayoutParams(dp(40), dp(40)));
        return t;
    }

    /** Label on top, [-] value [+] below. */
    private View stepper(String label, int init, int min, int max, IntConsumer cb) {
        final int[] val = {Math.max(min, Math.min(max, init))};
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.addView(text(label, 12, ui.sub, false));
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, dp(6), 0, 0);
        final TextView v = text(String.valueOf(val[0]), 18, ui.txt, true);
        v.setGravity(Gravity.CENTER);
        r.addView(circleBtn("−", x -> { if (val[0] > min) { val[0]--; v.setText(String.valueOf(val[0])); cb.accept(val[0]); } }));
        r.addView(v, new LinearLayout.LayoutParams(0, -2, 1f));
        r.addView(circleBtn("+", x -> { if (val[0] < max) { val[0]++; v.setText(String.valueOf(val[0])); cb.accept(val[0]); } }));
        box.addView(r);
        return box;
    }

    /** Label and value on one line, slider below it. */
    private View slider(String label, int init, int min, int max, String unit, IntConsumer cb) {
        int start = Math.max(min, Math.min(max, init));
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, dp(6), 0, dp(2));
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        final TextView val = text(start + unit, 13, ui.acc, true);
        head.addView(text(label, 14, ui.txt, false), new LinearLayout.LayoutParams(0, -2, 1f));
        head.addView(val);
        SeekBar s = new SeekBar(this);
        s.setMax(max - min);
        s.setProgress(start - min);
        s.setProgressTintList(ColorStateList.valueOf(ui.acc));
        s.setThumbTintList(ColorStateList.valueOf(ui.acc));
        s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int p, boolean user) {
                val.setText((p + min) + unit);
                if (user) cb.accept(p + min);
            }
            @Override public void onStartTrackingTouch(SeekBar sb) { }
            @Override public void onStopTrackingTouch(SeekBar sb) { save(); }
        });
        box.addView(head);
        box.addView(s, new LinearLayout.LayoutParams(-1, dp(34)));
        return box;
    }

    private TextView note(String s) {
        TextView t = text(s, 12, ui.sub, false);
        t.setPadding(dp(2), dp(6), dp(2), dp(4));
        return t;
    }

    // ---------- sections ----------
    private void buildGrid(LinearLayout root) {
        LinearLayout g = card("Grid");
        LinearLayout pair = new LinearLayout(this);
        View rows = stepper("Rows", cfg.rows, lim.min[Limits.ROWS], lim.max[Limits.ROWS], v -> { cfg.rows = v; cfg.clamp(); save(); });
        View cols = stepper("Columns", cfg.cols, lim.min[Limits.COLS], lim.max[Limits.COLS], v -> { cfg.cols = v; cfg.clamp(); save(); });
        LinearLayout.LayoutParams l1 = new LinearLayout.LayoutParams(0, -2, 1f);
        l1.rightMargin = dp(10);
        LinearLayout.LayoutParams l2 = new LinearLayout.LayoutParams(0, -2, 1f);
        l2.leftMargin = dp(10);
        pair.addView(rows, l1);
        pair.addView(cols, l2);
        g.addView(pair);
        g.addView(note("Widgets snap to this grid in the editor."));
        put(root, g);

        LinearLayout a = card("Safe area");
        a.addView(slider("Top inset", cfg.insetTop, lim.min[Limits.ITOP], lim.max[Limits.ITOP], " dp", v -> { cfg.insetTop = v; if (pv != null) pv.view.invalidate(); }));
        a.addView(slider("Bottom inset", cfg.insetBottom, lim.min[Limits.IBOT], lim.max[Limits.IBOT], " dp", v -> { cfg.insetBottom = v; if (pv != null) pv.view.invalidate(); }));
        a.addView(note("Keeps widgets clear of the status bar and the bottom shortcuts."));
        put(root, a);
    }

    private void buildHide(LinearLayout root) {
        root.addView(groupTitle("Lock screen"));
        LinearLayout a = listCard();
        addRow(a, switchRowIcon(R.drawable.ic_clock, C_BLUE, "Clock", null, cfgP.hideClock, v -> { cfgP.hideClock = v; save(); }));
        addRow(a, switchRowIcon(R.drawable.ic_calendar, C_TEAL, "Date", null, cfgP.hideDate, v -> { cfgP.hideDate = v; save(); }));
        addRow(a, switchRowIcon(R.drawable.ic_lock, C_PURPLE, "Lock icon", null, cfgP.hideLockIcon, v -> { cfgP.hideLockIcon = v; save(); }));
        addRow(a, switchRowIcon(R.drawable.ic_info, C_AMBER, "Hints", "Unlock and charging text", cfgP.hideHints, v -> { cfgP.hideHints = v; save(); }));
        addRow(a, switchRowIcon(R.drawable.ic_widgets, C_PINK, "Bottom shortcuts", null, cfgP.hideShortcuts, v -> { cfgP.hideShortcuts = v; save(); }));
        put(root, a);
        root.addView(groupTitle("Status area & notifications"));
        LinearLayout b = listCard();
        addRow(b, switchRowIcon(R.drawable.ic_phone, C_GREEN, "Carrier name", null, cfgP.hideCarrier, v -> { cfgP.hideCarrier = v; save(); }));
        addRow(b, switchRowIcon(R.drawable.ic_cards, C_GRAY, "Status bar", "Icons, battery and clock at the top", cfgP.hideStatusBar, v -> { cfgP.hideStatusBar = v; save(); }));
        addRow(b, switchRowIcon(R.drawable.ic_bell, C_AMBER, "Notifications", "Hide the whole list", cfgP.hideNotifs, v -> { cfgP.hideNotifs = v; save(); }));
        put(root, b);
    }

    private void buildNotif(LinearLayout root) {
        // card style
        boolean styled = cfgP.notifBg || cfgP.notifText != 0 || cfgP.notifRadius > 0;
        LinearLayout style = listCard();
        addRow(style, navRow(R.drawable.ic_cards, C_AMBER, "Card style", styled ? "Custom colour, corners or text" : "Stock", v ->
                NotifBgDialog.show(this, cfgP.notifBg, cfgP.notifBgColor, cfgP.notifRadius, cfgP.notifText,
                        (custom, argb, radius, textMode) -> {
                            for (Config c : new Config[]{cfgP, cfgL}) {
                                c.notifBg = custom;
                                c.notifBgColor = argb;
                                c.notifRadius = radius;
                                c.notifText = textMode;
                            }
                            save();
                            recreate();
                        })));
        put(root, style);

        // size mode
        LinearLayout mode = card("Size mode");
        final TextView desc = note("");
        Segmented seg = new Segmented(this, ui, new String[]{"Stretch", "Reflow"}, cfg.notifMode == 1 ? 1 : 0, i -> {
            cfg.notifMode = i;
            desc.setText(i == 1 ? "Resizes the list itself. Notifications keep their size and wrap to the new width."
                    : "Scales the whole list, so the notifications get stretched too.");
            save();
        });
        mode.addView(seg, new LinearLayout.LayoutParams(-1, dp(42)));
        desc.setText(cfg.notifMode == 1 ? "Resizes the list itself. Notifications keep their size and wrap to the new width."
                : "Scales the whole list, so the notifications get stretched too.");
        mode.addView(desc);
        put(root, mode);

        // size & position
        LinearLayout sz = card("Size & position");
        sz.addView(slider("Width", cfg.notifW, lim.min[Limits.NW], lim.max[Limits.NW], " %", v -> cfg.notifW = v));
        sz.addView(slider("Height", cfg.notifH, lim.min[Limits.NH], lim.max[Limits.NH], " %", v -> cfg.notifH = v));
        sz.addView(slider("Left / right", cfg.notifDx, lim.min[Limits.NDX], lim.max[Limits.NDX], " dp", v -> cfg.notifDx = v));
        sz.addView(slider("Up / down", cfg.notifDy, lim.min[Limits.NDY], lim.max[Limits.NDY], " dp", v -> cfg.notifDy = v));
        sz.addView(slider("Most shown (0 = auto)", cfg.notifMax, 0, 12, "", v -> cfg.notifMax = v));
        TextView reset = button("Reset size & position", false, v -> {
            cfg.notifW = 100; cfg.notifH = 100; cfg.notifDx = 0; cfg.notifDy = 0;
            save();
            recreate();
        });
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, dp(42));
        rlp.topMargin = dp(10);
        sz.addView(reset, rlp);
        sz.addView(note("You can also drag the notification box in the editor."));
        put(root, sz);
    }

    private void buildAutomation(LinearLayout root) {
        LinearLayout sw = listCard();
        addRow(sw, switchRowIcon(R.drawable.ic_bolt, C_GREEN, "Allow external control",
                "Tasker plugin and intents from other apps", ExternalControl.allowed(this), on -> ExternalControl.setAllowed(this, on)));
        put(root, sw);

        LinearLayout plugin = card("Tasker plugin");
        plugin.addView(note("Action > Plugin > Lock Editor. Turn a widget on, off or toggle it, or switch to a saved layout (a backup). "
                + "Widgets are found by the name you give them in the editor (Rename), by their label, or by \"all\"."));
        put(root, plugin);

        LinearLayout intent = card("Send Intent");
        TextView code = text("Action: com.lockeditor.rs118.action.WIDGET\nPackage: com.lockeditor.rs118\nTarget: Broadcast Receiver\n"
                + "Extra: widget:Clock\nExtra: state:off   (on / off / toggle)\n\n"
                + "Layouts:\nAction: com.lockeditor.rs118.action.LAYOUT\nExtra: layout:<backup name>", 12, ui.txt, false);
        code.setTypeface(android.graphics.Typeface.MONOSPACE);
        code.setTextIsSelectable(true);
        code.setPadding(dp(12), dp(12), dp(12), dp(12));
        code.setBackground(rounded(ui.track, 12));
        intent.addView(code);
        intent.addView(note("Open Lock Editor once after installing, so Android lets it receive these."));
        put(root, intent);
    }

    private void buildTools(LinearLayout root) {
        root.addView(groupTitle("Diagnostics"));
        LinearLayout a = listCard();
        addRow(a, navRow(R.drawable.ic_log, C_BLUE, "Status log", "What SystemUI reported", v -> showLog()));
        addRow(a, navRow(R.drawable.ic_check, C_GREEN, "Setup check", "Verify that everything works",
                v -> go(new Intent(this, SetupActivity.class))));
        addRow(a, switchRowIcon(R.drawable.ic_info, C_AMBER, "Debug marker", "Draw a frame around the widget layer",
                cfgP.debug, v -> { cfgP.debug = v; save(); }));
        put(root, a);

        root.addView(groupTitle("SystemUI"));
        LinearLayout b = listCard();
        addRow(b, navRow(R.drawable.ic_refresh, C_TEAL, "Restart SystemUI", "Needed after updating the module",
                v -> runRoot("killall com.android.systemui", "Restarting SystemUI")));
        addRow(b, navRow(R.drawable.ic_widgets, C_PURPLE, "Grant widget access", "Lets SystemUI host widgets (root)",
                v -> runRoot("cmd appwidget grantbind --package com.android.systemui", "Done")));
        addRow(b, navRow(R.drawable.ic_shield, C_RED, "Safe mode", "Stop all changes to SystemUI", v -> showSafeMode()));
        put(root, b);

        root.addView(groupTitle("Advanced"));
        LinearLayout c = listCard();
        addRow(c, navRow(R.drawable.ic_tune, C_GRAY, "Limits", "Min and max of every slider", v -> showAdvanced()));
        put(root, c);
    }

    private void buildAppearance(LinearLayout root) {
        LinearLayout c = card("Theme");
        Segmented seg = new Segmented(this, ui, new String[]{"System", "Light", "Dark"}, Ui.mode(this), i -> {
            Ui.setMode(this, i);
            scroll.postDelayed(this::recreate, 260);
        });
        c.addView(seg, new LinearLayout.LayoutParams(-1, dp(44)));
        c.addView(note("System follows your phone's dark mode setting. The layout editor is always dark."));
        put(root, c);
    }

    // ---------- dialogs and root actions ----------
    private void showLog() {
        String log = ConfigStore.readLog(this);
        if (log.isEmpty()) log = "(empty)\n\nThe SystemUI hook has not reported anything.\n"
                + "Check: module enabled in LSPosed with scopes System UI and System Framework, phone rebooted, then lock and unlock once.";
        TextView t = text(log, 11, ui.txt, false);
        t.setTypeface(android.graphics.Typeface.MONOSPACE);
        t.setTextIsSelectable(true);
        t.setPadding(dp(16), dp(8), dp(16), dp(8));
        ScrollView sv = new ScrollView(this);
        sv.addView(t);
        dialog().setTitle("SystemUI status").setView(sv)
                .setPositiveButton("Close", null)
                .setNeutralButton("Clear", (x, w) -> ConfigStore.clearLog(this)).show();
    }

    private void showSafeMode() {
        new Thread(() -> {
            final boolean on = SafeMode.isOn(this);
            runOnUiThread(() -> dialog().setTitle("Safe mode: " + (on ? "ON" : "off"))
                    .setMessage(on
                            ? "Lock Editor is not changing SystemUI at all. Turn it off to bring your lock screen layout back (SystemUI restarts)."
                            : "Turn it on to stop Lock Editor from changing SystemUI (SystemUI restarts).\n\n"
                            + "It also turns itself on if SystemUI restarts 5 times within 90 seconds, which means something is crashing it.\n\n"
                            + "Without this app: create or delete the file lockeditor_safe in SystemUI's data folder "
                            + "(/data/user/0/com.android.systemui) with root or adb, then restart SystemUI.")
                    .setPositiveButton(on ? "Turn off" : "Turn on", (x, w) -> new Thread(() -> {
                        boolean ok = SafeMode.setOn(this, !on);
                        runOnUiThread(() -> Toast.makeText(this, ok ? (on ? "Safe mode off" : "Safe mode on")
                                : "Root command failed (is root granted to Lock Editor?)", Toast.LENGTH_SHORT).show());
                    }).start())
                    .setNegativeButton("Cancel", null).show());
        }).start();
    }

    private void showAdvanced() {
        final EditText[][] f = new EditText[Limits.N][2];
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), dp(8));
        TextView hint = text("Set the minimum and maximum of every slider, and of rows and columns.", 12, ui.sub, false);
        hint.setPadding(0, 0, 0, dp(8));
        box.addView(hint);
        for (int i = 0; i < Limits.N; i++) {
            box.addView(text(Limits.NAMES[i], 13, ui.txt, true));
            LinearLayout r = new LinearLayout(this);
            for (int k = 0; k < 2; k++) {
                EditText e = new EditText(this);
                e.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_SIGNED);
                e.setHint(k == 0 ? "Min" : "Max");
                e.setText(String.valueOf(k == 0 ? lim.min[i] : lim.max[i]));
                e.setTextSize(15);
                f[i][k] = e;
                r.addView(e, new LinearLayout.LayoutParams(0, -2, 1f));
            }
            box.addView(r);
        }
        ScrollView sv = new ScrollView(this);
        sv.addView(box);
        final AlertDialog dlg = dialog()
                .setTitle("Limits").setView(sv)
                .setPositiveButton("Save", null).setNegativeButton("Cancel", null)
                .setNeutralButton("Defaults", null).create();
        dlg.show();
        dlg.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
            Limits def = new Limits();
            for (int i = 0; i < Limits.N; i++) {
                f[i][0].setText(String.valueOf(def.min[i]));
                f[i][1].setText(String.valueOf(def.max[i]));
            }
        });
        dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            Limits n = new Limits();
            for (int i = 0; i < Limits.N; i++) {
                try {
                    n.min[i] = Integer.parseInt(f[i][0].getText().toString().trim());
                    n.max[i] = Integer.parseInt(f[i][1].getText().toString().trim());
                } catch (NumberFormatException ex) {
                    Toast.makeText(this, Limits.NAMES[i] + ": enter whole numbers", Toast.LENGTH_SHORT).show();
                    return;
                }
                boolean needsPositive = i <= Limits.COLS;
                boolean noNeg = i == Limits.ITOP || i == Limits.IBOT;
                if (n.min[i] >= n.max[i] || (needsPositive && n.min[i] < 1) || (noNeg && n.min[i] < 0)
                        || ((i == Limits.NW || i == Limits.NH) && n.min[i] < 10) || (needsPositive && n.max[i] > 200)) {
                    Toast.makeText(this, Limits.NAMES[i] + ": min must be below max and in a sensible range", Toast.LENGTH_LONG).show();
                    return;
                }
            }
            lim = n;
            lim.save(this);
            cfg.rows = lim.clamp(Limits.ROWS, cfg.rows);
            cfg.cols = lim.clamp(Limits.COLS, cfg.cols);
            cfg.notifW = lim.clamp(Limits.NW, cfg.notifW);
            cfg.notifH = lim.clamp(Limits.NH, cfg.notifH);
            cfg.notifDx = lim.clamp(Limits.NDX, cfg.notifDx);
            cfg.notifDy = lim.clamp(Limits.NDY, cfg.notifDy);
            cfg.insetTop = lim.clamp(Limits.ITOP, cfg.insetTop);
            cfg.insetBottom = lim.clamp(Limits.IBOT, cfg.insetBottom);
            cfg.clamp();
            save();
            dlg.dismiss();
        });
    }

    private void runRoot(final String cmd, final String okMsg) {
        new Thread(() -> {
            boolean ok = cmd.startsWith("cmd appwidget grantbind") ? RootUtil.grantBind() : RootUtil.run(cmd);
            runOnUiThread(() -> Toast.makeText(this, ok ? okMsg : "Root command failed (is root granted to Lock Editor?)",
                    Toast.LENGTH_SHORT).show());
        }).start();
    }
}
