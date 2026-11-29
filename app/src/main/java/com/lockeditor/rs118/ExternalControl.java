package com.lockeditor.rs118;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.Context;
import android.content.pm.PackageManager;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** What Tasker (plugin or Send Intent) and other apps can ask Lock Editor to do. */
public final class ExternalControl {
    public static final String ACTION_WIDGET = "com.lockeditor.rs118.action.WIDGET"; // extras: widget, state
    public static final String ACTION_LAYOUT = "com.lockeditor.rs118.action.LAYOUT"; // extra: layout (backup name)
    public static final String FIRE = "com.twofortyfouram.locale.intent.action.FIRE_SETTING";
    public static final String EDIT = "com.twofortyfouram.locale.intent.action.EDIT_SETTING";
    public static final String EXTRA_BUNDLE = "com.twofortyfouram.locale.intent.extra.BUNDLE";
    public static final String EXTRA_BLURB = "com.twofortyfouram.locale.intent.extra.BLURB";
    public static final String TASKER_VARS = "net.dinglisch.android.tasker.extras.VARIABLE_REPLACE_KEYS";
    public static final String K_TYPE = "type", K_TARGET = "target", K_STATE = "state";

    private ExternalControl() { }

    public static boolean allowed(Context c) {
        return c.getSharedPreferences("lockeditor_ui", Context.MODE_PRIVATE).getBoolean("external", true);
    }

    public static void setAllowed(Context c, boolean on) {
        c.getSharedPreferences("lockeditor_ui", Context.MODE_PRIVATE).edit().putBoolean("external", on).apply();
    }

    /** Runs one request and returns a short result text (also written to the Status log). */
    public static String run(Context c, String type, String target, String state) {
        if ("layout".equals(type)) return runLayout(c, target);
        return runWidget(c, target, state);
    }

    /** Provider component -> the label the widget picker shows. */
    public static Map<String, String> labels(Context c) {
        Map<String, String> m = new HashMap<>();
        PackageManager pm = c.getPackageManager();
        try {
            for (AppWidgetProviderInfo i : AppWidgetManager.getInstance(c).getInstalledProviders())
                m.put(i.provider.flattenToString(), i.loadLabel(pm));
        } catch (Throwable ignored) { }
        return m;
    }

    /** Custom name if set, else the widget's own label. */
    public static String displayName(Config.Widget w, Map<String, String> labels) {
        if (w.name != null && !w.name.trim().isEmpty()) return w.name.trim();
        String l = labels.get(w.provider);
        return l != null ? l : w.provider;
    }

    /** Widgets whose uid, custom name, label or component equals the key; "*" or "all" = every widget. */
    public static List<Config.Widget> matches(Context c, String key) {
        List<Config.Widget> all = ConfigStore.allWidgets(c), out = new ArrayList<>();
        key = key == null ? "" : key.trim();
        if (key.isEmpty()) return out;
        if (key.equals("*") || key.equalsIgnoreCase("all")) return all;
        Map<String, String> labels = null;
        for (Config.Widget w : all) {
            if (key.equals(w.uid) || key.equalsIgnoreCase(w.name) || key.equalsIgnoreCase(w.provider)) { out.add(w); continue; }
            if (labels == null) labels = labels(c);
            String l = labels.get(w.provider);
            if (l != null && l.equalsIgnoreCase(key)) out.add(w);
        }
        return out;
    }

    private static String runWidget(Context c, String target, String state) {
        List<Config.Widget> ws = matches(c, target);
        if (ws.isEmpty()) return "no widget matches \"" + target + "\"";
        String s = state == null ? "" : state.trim().toLowerCase(Locale.ROOT);
        int mode; // 1 = on, 0 = off, -1 = toggle
        if (s.equals("on") || s.equals("show") || s.equals("true") || s.equals("1") || s.equals("enable")) mode = 1;
        else if (s.equals("off") || s.equals("hide") || s.equals("false") || s.equals("0") || s.equals("disable")) mode = 0;
        else mode = -1;
        int on = 0, off = 0;
        for (Config.Widget w : ws) {
            boolean now = mode == -1 ? !ConfigStore.isEnabled(c, w.uid) : mode == 1;
            ConfigStore.setEnabled(c, w.uid, now);
            if (now) on++; else off++;
        }
        ConfigStore.notifyChanged(c);
        return ws.size() + " widget(s): " + on + " on, " + off + " off";
    }

    private static String runLayout(Context c, String name) {
        String key = name == null ? "" : name.trim();
        for (BackupStore.Backup b : BackupStore.list(c)) {
            if (key.equalsIgnoreCase(b.name) || key.equals(b.id)) {
                BackupStore.restore(c, b);
                return "layout \"" + b.name + "\" applied";
            }
        }
        return "no backup named \"" + key + "\"";
    }
}
