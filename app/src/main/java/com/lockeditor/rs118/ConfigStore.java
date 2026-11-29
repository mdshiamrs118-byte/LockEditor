package com.lockeditor.rs118;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Module-side storage. There are two layouts, portrait ("layout") and landscape ("layout_land").
 * A widget (identified by its uid) can be in both: it is then the same hosted widget, placed twice.
 * Runtime ids and the on/off state of widgets are stored per uid, shared by both layouts.
 */
public final class ConfigStore {
    private static final String PREFS = "lockeditor";

    private ConfigStore() { }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static JSONObject runtime(Context c) {
        try {
            return new JSONObject(prefs(c).getString("runtime", "{}"));
        } catch (JSONException e) {
            return new JSONObject();
        }
    }

    private static JSONObject states(Context c) {
        try {
            return new JSONObject(prefs(c).getString("states", "{}"));
        } catch (JSONException e) {
            return new JSONObject();
        }
    }

    public static synchronized Config load(Context c) { return load(c, false); }

    public static synchronized Config load(Context c, boolean land) {
        String s = prefs(c).getString(land ? "layout_land" : "layout", null);
        Config cfg = Config.fromJson(s);
        if (land) {
            if (s == null) { cfg.rows = 4; cfg.cols = 8; } // sensible start for a landscape screen
            cfg.copySharedFrom(Config.fromJson(prefs(c).getString("layout", null)));
        }
        JSONObject rt = runtime(c), st = states(c);
        for (Config.Widget w : cfg.widgets) {
            JSONObject r = rt.optJSONObject(w.uid);
            if (r != null) {
                w.id = r.optInt("id", -1);
                w.configured = r.optBoolean("configured");
            }
            w.enabled = st.optBoolean(w.uid, true);
        }
        return cfg;
    }

    /** True once a landscape layout has been saved; until then the lock screen uses the portrait layout in landscape too. */
    public static synchronized boolean hasLand(Context c) { return prefs(c).contains("layout_land"); }

    public static synchronized void saveLayout(Context c, Config cfg) { saveLayout(c, cfg, false); }

    public static synchronized void saveLayout(Context c, Config cfg, boolean land) {
        prefs(c).edit().putString(land ? "layout_land" : "layout", cfg.toJson(false).toString()).apply();
        Set<String> live = uids(cfg);
        live.addAll(uids(load(c, !land)));
        pruneSnaps(c, live);
        pruneStates(c, live);
        notifyChanged(c);
    }

    private static Set<String> uids(Config cfg) {
        Set<String> s = new HashSet<>();
        for (Config.Widget w : cfg.widgets) s.add(w.uid);
        return s;
    }

    /** Every widget of either layout, each uid once (portrait entry first). */
    public static synchronized List<Config.Widget> allWidgets(Context c) {
        List<Config.Widget> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (Config.Widget w : load(c, false).widgets) if (seen.add(w.uid)) out.add(w);
        for (Config.Widget w : load(c, true).widgets) if (seen.add(w.uid)) out.add(w);
        return out;
    }

    public static void notifyChanged(Context c) {
        c.getContentResolver().notifyChange(Uri.parse(Config.URI), null);
    }

    // ---- widget on/off (Tasker, editor) ----
    public static synchronized boolean isEnabled(Context c, String uid) {
        return states(c).optBoolean(uid, true);
    }

    /** Stores the state only; call notifyChanged() afterwards. */
    public static synchronized void setEnabled(Context c, String uid, boolean on) {
        if (uid == null) return;
        JSONObject st = states(c);
        try {
            if (on) st.remove(uid); else st.put(uid, false);
        } catch (JSONException e) {
            return;
        }
        prefs(c).edit().putString("states", st.toString()).apply();
    }

    private static void pruneStates(Context c, Set<String> live) {
        JSONObject st = states(c);
        List<String> dead = new ArrayList<>();
        Iterator<String> it = st.keys();
        while (it.hasNext()) { String k = it.next(); if (!live.contains(k)) dead.add(k); }
        if (dead.isEmpty()) return;
        for (String k : dead) st.remove(k);
        prefs(c).edit().putString("states", st.toString()).apply();
    }

    public static synchronized void setRuntime(Context c, String uid, int id, boolean configured) {
        if (uid == null) return;
        JSONObject rt = runtime(c);
        try {
            if (id <= 0) rt.remove(uid);
            else rt.put(uid, new JSONObject().put("id", id).put("configured", configured));
        } catch (JSONException e) {
            return;
        }
        prefs(c).edit().putString("runtime", rt.toString()).apply();
    }

    /** Ids of widgets that are in no layout any more; SystemUI frees them. */
    public static synchronized List<Integer> popOrphans(Context c, Config... cfgs) {
        JSONObject rt = runtime(c);
        Set<String> live = new HashSet<>();
        for (Config cfg : cfgs) live.addAll(uids(cfg));
        List<Integer> ids = new ArrayList<>();
        List<String> dead = new ArrayList<>();
        Iterator<String> it = rt.keys();
        while (it.hasNext()) {
            String k = it.next();
            if (live.contains(k)) continue;
            JSONObject r = rt.optJSONObject(k);
            if (r != null && r.optInt("id", -1) > 0) ids.add(r.optInt("id"));
            dead.add(k);
        }
        if (!dead.isEmpty()) {
            for (String k : dead) rt.remove(k);
            prefs(c).edit().putString("runtime", rt.toString()).apply();
        }
        return ids;
    }

    // ---- widget snapshots (rendered by SystemUI, shown by the editor/preview) ----
    public static File snapDir(Context c) {
        File d = new File(c.getFilesDir(), "snaps");
        if (!d.isDirectory()) d.mkdirs();
        return d;
    }

    public static void requestSnapshot(Context c) {
        c.getContentResolver().notifyChange(Uri.parse(Config.URI_SNAP_REQ), null);
    }

    public static void notifySnapDone(Context c) {
        c.getContentResolver().notifyChange(Uri.parse(Config.URI_SNAP_DONE), null);
    }

    private static void pruneSnaps(Context c, Set<String> live) {
        File[] fs = snapDir(c).listFiles();
        if (fs == null) return;
        Set<String> names = new HashSet<>();
        for (String u : live) names.add(u + ".png");
        for (File f : fs) if (!names.contains(f.getName())) f.delete();
    }

    // ---- status flags reported by the SystemUI hook (shown in the Setup check) ----
    public static synchronized void setFlag(Context c, String key, String value) {
        if (key == null) return;
        JSONObject f = flags(c);
        try {
            f.put(key, new JSONObject().put("v", value == null ? "" : value).put("t", System.currentTimeMillis()));
        } catch (JSONException e) {
            return;
        }
        prefs(c).edit().putString("flags", f.toString()).apply();
    }

    public static synchronized JSONObject flags(Context c) {
        try {
            return new JSONObject(prefs(c).getString("flags", "{}"));
        } catch (JSONException e) {
            return new JSONObject();
        }
    }

    // ---- diagnostics written by the SystemUI hook ----
    public static synchronized void appendLog(Context c, String line) {
        if (line == null) return;
        String ts = new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date());
        String old = prefs(c).getString("log", "");
        String[] ls = old.isEmpty() ? new String[0] : old.split("\n");
        StringBuilder sb = new StringBuilder();
        for (int i = Math.max(0, ls.length - 199); i < ls.length; i++) sb.append(ls[i]).append('\n');
        sb.append(ts).append("  ").append(line);
        prefs(c).edit().putString("log", sb.toString()).apply();
    }

    public static synchronized String readLog(Context c) {
        return prefs(c).getString("log", "");
    }

    public static synchronized void clearLog(Context c) {
        prefs(c).edit().remove("log").apply();
    }
}
