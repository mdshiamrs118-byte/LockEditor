package com.lockeditor.rs118;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.graphics.Bitmap;
import android.graphics.drawable.Drawable;

import java.util.HashMap;
import java.util.Map;

/** A live, non-interactive preview of the lock screen: wallpaper plus real widget renders from SystemUI. */
public final class LockPreview implements GridEditorView.Host {
    public final GridEditorView view;
    private final Activity a;
    private final SnapSync snaps;
    private final Map<String, AppWidgetProviderInfo> infos = new HashMap<>();
    private final Map<String, Drawable> previews = new HashMap<>();
    private final Map<String, String> labels = new HashMap<>();

    public LockPreview(Activity a, boolean light, boolean land, Config cfg) {
        this.a = a;
        try {
            for (AppWidgetProviderInfo i : AppWidgetManager.getInstance(a).getInstalledProviders())
                infos.put(i.provider.flattenToString(), i);
        } catch (Throwable ignored) { }
        view = new GridEditorView(a);
        view.setHost(this);
        view.setLight(light);
        view.setInteractive(false);
        view.setMarginDp(0);
        view.setCornerDp(16);
        view.setLandscape(land);
        view.setConfig(cfg);
        snaps = new SnapSync(a, 4000, () -> view.invalidate());
    }

    public void start() {
        snaps.start();
        // re-read every time: picks up a changed wallpaper
        WallpaperLoader.load(a, bmp -> { if (bmp != null) view.setWallpaper(bmp); });
    }

    public void stop() { snaps.stop(); }

    @Override public Drawable preview(String p) {
        Drawable dr = previews.get(p);
        if (dr == null) {
            AppWidgetProviderInfo i = infos.get(p);
            if (i != null) {
                try { dr = i.loadPreviewImage(a, 0); } catch (Throwable ignored) { }
                if (dr == null) try { dr = i.loadIcon(a, 0); } catch (Throwable ignored) { }
            }
            if (dr != null) previews.put(p, dr);
        }
        return dr;
    }

    @Override public String label(String p) {
        String l = labels.get(p);
        if (l == null) {
            AppWidgetProviderInfo i = infos.get(p);
            l = i != null ? i.loadLabel(a.getPackageManager()) : p;
            labels.put(p, l);
        }
        return l;
    }

    @Override public Bitmap snapshot(String uid) { return snaps.get(uid); }
    @Override public void onChanged() { }
    @Override public void onSelected(Config.Widget w) { }
}
