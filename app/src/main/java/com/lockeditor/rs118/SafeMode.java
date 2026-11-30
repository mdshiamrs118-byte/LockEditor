package com.lockeditor.rs118;

import android.content.Context;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * Safe mode: while the marker file exists in SystemUI's data folder, Lock Editor installs no hooks at all.
 * It is created by the app (with root), by hand over adb, or automatically when SystemUI restarts
 * 5 times within 90 seconds (a crash loop). Delete the file and restart SystemUI to leave safe mode.
 */
public final class SafeMode {
    public static final String MARKER = "lockeditor_safe";
    private static final String BOOTS = "lockeditor_boots";
    private static final int LOOP_COUNT = 5;
    private static final long LOOP_WINDOW_MS = 90_000;

    private SafeMode() { }

    // ---- SystemUI side: runs before anything is hooked ----
    /** True = install nothing. Also records this start and trips the crash-loop breaker. */
    public static boolean startupSkip(String dataDir) {
        if (dataDir == null) return false;
        try {
            File dir = new File(dataDir);
            if (new File(dir, MARKER).exists()) return true;
            long now = System.currentTimeMillis();
            List<Long> boots = new ArrayList<>();
            File f = new File(dir, BOOTS);
            if (f.exists()) {
                for (String line : BackupStore.readAll(new java.io.FileInputStream(f)).split("\n")) {
                    try {
                        long t = Long.parseLong(line.trim());
                        if (now - t < LOOP_WINDOW_MS && t <= now) boots.add(t);
                    } catch (NumberFormatException ignored) { }
                }
            }
            boots.add(now);
            if (boots.size() >= LOOP_COUNT) {
                write(new File(dir, MARKER), "auto: SystemUI restarted " + boots.size() + " times within 90 s at " + now);
                f.delete();
                return true;
            }
            StringBuilder sb = new StringBuilder();
            for (long t : boots) sb.append(t).append('\n');
            write(f, sb.toString());
        } catch (Throwable ignored) { }
        return false;
    }

    private static void write(File f, String s) throws java.io.IOException {
        try (FileOutputStream o = new FileOutputStream(f)) { o.write(s.getBytes("UTF-8")); }
    }

    // ---- app side (needs root: the folder belongs to SystemUI) ----
    public static String dir(Context c) {
        try {
            return c.getPackageManager().getApplicationInfo("com.android.systemui", 0).dataDir;
        } catch (Throwable t) {
            return "/data/user/0/com.android.systemui";
        }
    }

    public static boolean isOn(Context c) {
        return RootUtil.run("test -e '" + dir(c) + "/" + MARKER + "'");
    }

    /** Command that leaves safe mode and restarts SystemUI. */
    public static String offCommand(Context c) {
        String d = dir(c);
        return "rm -f '" + d + "/" + MARKER + "' '" + d + "/" + BOOTS + "' && killall com.android.systemui";
    }

    public static boolean setOn(Context c, boolean on) {
        if (!on) return RootUtil.run(offCommand(c));
        return RootUtil.run("touch '" + dir(c) + "/" + MARKER + "' && killall com.android.systemui");
    }
}
