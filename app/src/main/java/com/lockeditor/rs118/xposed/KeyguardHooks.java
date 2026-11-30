package com.lockeditor.rs118.xposed;

import android.app.PendingIntent;
import android.content.Context;
import android.database.ContentObserver;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;

import com.lockeditor.rs118.Config;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/** All hooks that run inside com.android.systemui. */
final class KeyguardHooks {
    static final String TAG = "[LockEditor] ";
    static final String BUILD = "style-3"; // shown in the Status log so you can tell which version SystemUI is running
    static final Uri URI = Uri.parse(Config.URI);
    static final Handler MAIN = new Handler(Looper.getMainLooper());
    static final ExecutorService IO = Executors.newSingleThreadExecutor();

    private static final Map<View, String> hidden = Collections.synchronizedMap(new WeakHashMap<View, String>());
    private static final Map<View, Integer> orig = Collections.synchronizedMap(new WeakHashMap<View, Integer>());
    private static final List<String> pendingLog = new ArrayList<>();
    private static volatile Context logCtx;

    static volatile Config cfg = new Config();      // the layout that matches the screen orientation
    static volatile Config cfgPort = new Config();
    static volatile Config cfgLand;                  // null until a landscape layout exists
    static volatile LockWidgetLayer layer;
    private static WeakReference<ViewTreeObserver.OnPreDrawListener> lastListener = new WeakReference<>(null);
    private static WeakReference<View> lastListenerView = new WeakReference<>(null);
    private static ClassLoader sysuiLoader;
    private static boolean applying, observing;
    private static WeakReference<View> notifRef = new WeakReference<>(null);
    private static boolean notifApplied, notifMissingLogged;
    private static long lastRefresh;

    private static final String[] SHORTCUT_IDS = {
            "left_button", "camera_button", "right_button", "start_button",
            "end_button", "wallet_button", "controls_button"};

    private KeyguardHooks() { }

    // ---------------- diagnostics (shown in the app's "Status log") ----------------
    static void dlog(String s) {
        XposedBridge.log(TAG + s);
        synchronized (pendingLog) { pendingLog.add(s); }
        flushLog();
    }

    private static void flushLog() {
        final Context c = logCtx;
        if (c == null) return;
        IO.execute(new Runnable() {
            @Override public void run() {
                List<String> copy;
                synchronized (pendingLog) {
                    copy = new ArrayList<>(pendingLog);
                    pendingLog.clear();
                }
                for (String s : copy) {
                    try { c.getContentResolver().call(URI, "log", s, null); } catch (Throwable ignored) { }
                }
            }
        });
    }

    private static void setLogCtx(Context c) {
        if (logCtx != null || c == null) return;
        Context a = c.getApplicationContext();
        logCtx = a != null ? a : c;
        flushLog();
    }

    static void install(final ClassLoader cl) {
        sysuiLoader = cl;
        dlog("hooks installed in SystemUI (build " + BUILD + ")");

        // 1) Find keyguard views when they attach
        XposedHelpers.findAndHookMethod(View.class, "onAttachedToWindow", new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam p) {
                try {
                    View v = (View) p.thisObject;
                    if (logCtx == null) setLogCtx(v.getContext());
                    String n = v.getClass().getName();
                    if (!lateDone && (n.startsWith("com.android.systemui") || n.startsWith("com.android.keyguard"))) {
                        lateDone = true; // a SystemUI view's class loader certainly sees SystemUI's classes
                        installNotifHooks(v.getClass().getClassLoader(), true);
                    }
                    registerCardText(v);
                    if (n.equals("com.android.keyguard.KeyguardStatusView")) onStatusView((ViewGroup) v);
                    else if (n.equals("com.android.systemui.statusbar.phone.KeyguardBottomAreaView")) onBottomArea((ViewGroup) v);
                    else detectStock(v, n);
                } catch (Throwable t) {
                    XposedBridge.log(t);
                }
            }
        });

        // 2) Keep hidden views hidden even when SystemUI resets their visibility
        XposedHelpers.findAndHookMethod(View.class, "setVisibility", int.class, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam p) {
                View v = (View) p.thisObject;
                String cat = hidden.get(v);
                if (cat != null) {
                    if (!applying) orig.put(v, (Integer) p.args[0]);
                    if (isHidden(cat)) p.args[0] = View.GONE;
                }
            }
        });

        // 3) notification hooks (hide on lock screen, max shown); retried with SystemUI's own class loader on the first view
        installNotifHooks(cl, false);

        // 7) Text colour inside notification cards: swapped in just for the draw, SystemUI's own colours stay untouched
        try {
            XposedBridge.hookAllMethods(android.widget.TextView.class, "onDraw", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam p) {
                    try {
                        if (!lockShown || !(p.thisObject instanceof android.widget.TextView)) return;
                        android.widget.TextView tv = (android.widget.TextView) p.thisObject;
                        if (!cardTexts.containsKey(tv)) return;
                        Config c = cfg;
                        int col = Config.notifTextColor(c.notifText, c.notifBg, c.notifBgColor);
                        if (col == 0) return;
                        if (!curTextTried) {
                            curTextTried = true;
                            curTextColor = findField(android.widget.TextView.class, "mCurTextColor");
                            if (curTextColor == null) dlog("TextView.mCurTextColor not found (the text colour option won't work)");
                        }
                        if (curTextColor == null) return;
                        int orig = curTextColor.getInt(tv);
                        int nc = (orig & 0xFF000000) | (col & 0x00FFFFFF); // keeps each text's own alpha, so secondary text stays fainter
                        if (nc == orig) return;
                        curTextColor.setInt(tv, nc);
                        savedTv = tv;
                        savedTextColor = orig;
                    } catch (Throwable ignored) { }
                }

                @Override
                protected void afterHookedMethod(MethodHookParam p) {
                    try {
                        if (savedTv != null && savedTv == p.thisObject) {
                            curTextColor.setInt(savedTv, savedTextColor);
                            savedTv = null;
                        }
                    } catch (Throwable ignored) { }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log(t);
        }

        // 4) Widget taps on the lock screen: dismiss keyguard then launch
        try {
            Class<?> och = XposedHelpers.findClassIfExists("android.widget.RemoteViews$OnClickHandler", cl);
            if (och != null) {
                XposedBridge.hookAllMethods(och, "onClickHandler", new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam p) {
                        try {
                            LockWidgetLayer l = layer;
                            if (l == null || p.args.length < 3) return;
                            if (!(p.args[0] instanceof View) || !(p.args[1] instanceof PendingIntent)) return;
                            if (p.args[2] != null) return;
                            if (!l.owns((View) p.args[0])) return;
                            Class<?> dep = XposedHelpers.findClass("com.android.systemui.Dependency", sysuiLoader);
                            Class<?> as = XposedHelpers.findClass("com.android.systemui.plugins.ActivityStarter", sysuiLoader);
                            Object starter = XposedHelpers.callStaticMethod(dep, "get", as);
                            XposedHelpers.callMethod(starter, "postStartActivityDismissingKeyguard", p.args[1]);
                            p.setResult(Boolean.TRUE);
                        } catch (Throwable t) {
                            XposedBridge.log(t);
                        }
                    }
                });
            }
        } catch (Throwable t) {
            XposedBridge.log(t);
        }
    }

    // ---------------- status flags for the app's Setup check ----------------
    static void flag(final String key, final String value) {
        final Context c = logCtx;
        if (c == null) return;
        IO.execute(new Runnable() {
            @Override public void run() {
                try {
                    Bundle b = new Bundle();
                    b.putString("v", value);
                    c.getContentResolver().call(URI, "flag", key, b);
                } catch (Throwable ignored) { }
            }
        });
    }

    // ---------------- extra stock elements (lock icon, hints, carrier, status bar) ----------------
    private static final java.util.Set<String> stockFound = new java.util.TreeSet<>();

    private static void detectStock(View v, String cls) {
        if (cls.endsWith(".FakeShadowView")) { // a translucent custom card would show its shadow through
            register(v, "cardshadow");
            applyHidden();
            return;
        }
        if (cls.endsWith(".NotificationBackgroundView")) { // notification cards: see applyNotifBg
            hookBgClass(v.getClass());
            applyNotifBg(v);
            return;
        }
        String cat = null;
        if (cls.endsWith(".LockIcon")) cat = "lockicon";
        else if (cls.endsWith(".KeyguardStatusBarView")) cat = "statusbar";
        else {
            int id = v.getId();
            if (id != View.NO_ID && (id >>> 24) == 0x7f) { // SystemUI's own resources only
                try {
                    switch (v.getResources().getResourceEntryName(id)) {
                        case "lock_icon": cat = "lockicon"; break;
                        case "keyguard_indication_area": cat = "hint"; break;
                        case "keyguard_carrier_text": cat = "carrier"; break;
                        default: break;
                    }
                } catch (Throwable ignored) { }
            }
        }
        if (cat == null) return;
        register(v, cat);
        boolean first;
        String joined;
        synchronized (stockFound) {
            first = stockFound.add(cat);
            joined = android.text.TextUtils.join(",", stockFound);
        }
        if (first) {
            dlog("stock element found: " + cat + " (" + cls + ")");
            flag("stock", joined);
        }
        applyHidden();
    }

    // ---------------- view discovery ----------------
    private static void onStatusView(final ViewGroup sv) {
        Context ctx = sv.getContext();
        dlog("KeyguardStatusView attached (parent=" + (sv.getParent() == null ? "null" : sv.getParent().getClass().getName()) + ")");
        flag("statusview", "ok");
        registerClockViews(sv);
        if (layer == null) layer = new LockWidgetLayer(ctx);
        final LockWidgetLayer l = layer;
        sv.post(new Runnable() {
            @Override public void run() { l.attachTo(sv); }
        });

        // follow the status view's visibility/alpha every frame (animators bypass setAlpha/setVisibility hooks)
        try {
            View old = lastListenerView.get();
            ViewTreeObserver.OnPreDrawListener ol = lastListener.get();
            if (old != null && ol != null) {
                try { old.getViewTreeObserver().removeOnPreDrawListener(ol); } catch (Throwable ignored) { }
            }
            ViewTreeObserver.OnPreDrawListener nl = new ViewTreeObserver.OnPreDrawListener() {
                @Override public boolean onPreDraw() {
                    LockWidgetLayer ly = layer;
                    if (ly != null) ly.sync(sv);
                    return true;
                }
            };
            sv.getViewTreeObserver().addOnPreDrawListener(nl);
            lastListener = new WeakReference<>(nl);
            lastListenerView = new WeakReference<View>(sv);
        } catch (Throwable t) {
            XposedBridge.log(t);
        }

        observe(ctx);
        refresh(ctx);
        applyHidden();
    }

    private static void onBottomArea(ViewGroup ba) {
        for (String n : SHORTCUT_IDS) {
            int id = ba.getResources().getIdentifier(n, "id", "com.android.systemui");
            if (id == 0) continue;
            View v = ba.findViewById(id);
            if (v != null) register(v, "shortcut");
        }
        applyHidden();
    }

    private static void registerClockViews(ViewGroup sv) {
        List<View> switches = new ArrayList<>(), slices = new ArrayList<>();
        collect(sv, "com.android.keyguard.KeyguardClockSwitch", switches);
        collect(sv, "com.android.keyguard.KeyguardSliceView", slices);
        View slice = slices.isEmpty() ? null : slices.get(0);
        for (View s : switches) {
            if (!(s instanceof ViewGroup)) continue;
            ViewGroup g = (ViewGroup) s;
            for (int i = 0; i < g.getChildCount(); i++) {
                View ch = g.getChildAt(i);
                if (slice == null || !isAncestorOrSelf(ch, slice)) register(ch, "clock");
            }
        }
        if (slice != null) register(slice, "date");
        dlog("clock switches=" + switches.size() + " slice=" + (slice != null));
    }

    private static void collect(View v, String cls, List<View> out) {
        if (v.getClass().getName().equals(cls)) out.add(v);
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) collect(g.getChildAt(i), cls, out);
        }
    }

    private static boolean isAncestorOrSelf(View anc, View v) {
        for (Object x = v; x instanceof View; x = ((View) x).getParent()) if (x == anc) return true;
        return false;
    }

    // ---------------- notification list size / position ----------------
    private static final String NSSL = "com.android.systemui.statusbar.notification.stack.NotificationStackScrollLayout";
    private static float[] defRect;   // l,t,r,b,rootW,rootH of the stock list, captured before this module changes it
    private static float parentOffX, parentOffY;
    private static int[] origLp;      // width, height, left/top/right/bottom margin, gravity
    private static boolean lpChanged, layoutWarned;
    private static String lastNotifFlag = "", lastNotifRect = "";
    private static long lastNotifReport;

    private static Boolean notifLandSeen;
    private static boolean notifLand;
    private static long captureAfter;

    /** After a rotation the stock list has other bounds: undo our changes and capture them again once laid out. */
    private static void checkOrientation(View n) {
        boolean land = n.getResources().getConfiguration().orientation
                == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
        if (notifLandSeen != null && notifLandSeen != land) {
            restoreLayout(n);
            resetTransform(n);
            defRect = null;
            origLp = null;
            lpChanged = false;
            lastNotifRect = "";
            captureAfter = SystemClock.uptimeMillis() + 800;
        }
        notifLandSeen = land;
        notifLand = land;
    }

    private static View findNotif(View anchor) {
        View n = notifRef.get();
        if (n != null && n.isAttachedToWindow()) return n;
        n = null;
        if (anchor.getParent() instanceof View) {
            List<View> found = new ArrayList<>();
            collect((View) anchor.getParent(), NSSL, found);
            if (!found.isEmpty()) n = found.get(0);
        }
        notifRef = new WeakReference<>(n);
        defRect = null;
        origLp = null;
        lpChanged = false;
        notifApplied = false;
        String f = n == null ? "missing" : "ok";
        if (!f.equals(lastNotifFlag)) {
            lastNotifFlag = f;
            flag("notif", f);
        }
        if (n == null && !notifMissingLogged) {
            notifMissingLogged = true;
            dlog("notification list view not found (size/position sliders won't work)");
        }
        return n;
    }

    /** Remembers where the stock list sits (and its layout params) before we touch it. */
    private static void captureDefault(View n) {
        if (defRect != null || lpChanged || SystemClock.uptimeMillis() < captureAfter) return;
        if (n.getWidth() <= 0 || n.getHeight() <= 0) return;
        float px = 0, py = 0;
        android.view.ViewParent p = n.getParent();
        while (p instanceof View) {
            View pv = (View) p;
            px += pv.getLeft() - pv.getScrollX();
            py += pv.getTop() - pv.getScrollY();
            p = pv.getParent();
        }
        parentOffX = px;
        parentOffY = py;
        float x = n.getLeft() + px, y = n.getTop() + py;
        View root = n.getRootView();
        defRect = new float[]{x, y, x + n.getWidth(), y + n.getHeight(), root.getWidth(), root.getHeight()};
        if (n.getLayoutParams() instanceof android.widget.FrameLayout.LayoutParams) {
            android.widget.FrameLayout.LayoutParams f = (android.widget.FrameLayout.LayoutParams) n.getLayoutParams();
            origLp = new int[]{f.width, f.height, f.leftMargin, f.topMargin, f.rightMargin, f.bottomMargin, f.gravity};
        }
    }

    private static void resetTransform(View n) {
        if (!notifApplied) return;
        n.setScaleX(1f);
        n.setScaleY(1f);
        n.setTranslationX(0f);
        n.setTranslationY(0f);
        notifApplied = false;
    }

    private static void restoreLayout(View n) {
        if (!lpChanged) return;
        lpChanged = false;
        if (origLp == null || !(n.getLayoutParams() instanceof android.widget.FrameLayout.LayoutParams)) return;
        android.widget.FrameLayout.LayoutParams lp = (android.widget.FrameLayout.LayoutParams) n.getLayoutParams();
        lp.width = origLp[0];
        lp.height = origLp[1];
        lp.leftMargin = origLp[2];
        lp.topMargin = origLp[3];
        lp.rightMargin = origLp[4];
        lp.bottomMargin = origLp[5];
        lp.gravity = origLp[6];
        n.setLayoutParams(lp);
    }

    /** Reflow: really resize the list (its notifications keep their size and wrap to the new width). */
    private static void applyLayout(View n, Config c, float den) {
        float defW = defRect[2] - defRect[0], defH = defRect[3] - defRect[1];
        float cx = (defRect[0] + defRect[2]) / 2f;
        int w = Math.max(1, Math.round(defW * c.notifW / 100f)), h = Math.max(1, Math.round(defH * c.notifH / 100f));
        float l = cx + c.notifDx * den - w / 2f, t = defRect[1] + c.notifDy * den;
        ViewGroup parent = (ViewGroup) n.getParent();
        int ml = Math.round(l - parentOffX - parent.getPaddingLeft());
        int mt = Math.round(t - parentOffY - parent.getPaddingTop());
        int g = android.view.Gravity.TOP | android.view.Gravity.LEFT;
        android.widget.FrameLayout.LayoutParams lp = (android.widget.FrameLayout.LayoutParams) n.getLayoutParams();
        if (lp.width != w || lp.height != h || lp.leftMargin != ml || lp.topMargin != mt
                || lp.rightMargin != 0 || lp.bottomMargin != 0 || lp.gravity != g) {
            lp.width = w;
            lp.height = h;
            lp.leftMargin = ml;
            lp.topMargin = mt;
            lp.rightMargin = 0;
            lp.bottomMargin = 0;
            lp.gravity = g;
            n.setLayoutParams(lp);
        }
        lpChanged = true;
    }

    /** Called every frame from the layer sync. Stretches (scales) or reflows (resizes) and moves the notification list. */
    static void applyNotifTransform(View statusView, boolean shown) {
        Config c = cfg;
        boolean custom = c.notifW != 100 || c.notifH != 100 || c.notifDx != 0 || c.notifDy != 0;
        boolean want = shown && custom;
        if (!want && !notifApplied && !lpChanged) return;
        View n = findNotif(statusView);
        if (n == null) return;
        checkOrientation(n);
        captureDefault(n);
        float d = n.getResources().getDisplayMetrics().density;
        boolean reflow = c.notifMode == 1;
        if (reflow && (defRect == null || origLp == null || !(n.getParent() instanceof ViewGroup))) {
            reflow = false; // this ROM's layout is not what we expect: fall back to scaling
            if (!layoutWarned) {
                layoutWarned = true;
                dlog("notification list cannot be resized on this ROM, using stretch instead");
            }
        }
        if (!want) {
            resetTransform(n);
            restoreLayout(n);
        } else if (reflow) {
            resetTransform(n);
            applyLayout(n, c, d);
        } else {
            restoreLayout(n);
            float sx = c.notifW / 100f, sy = c.notifH / 100f, tx = c.notifDx * d, ty = c.notifDy * d;
            n.setPivotX(n.getWidth() / 2f);
            n.setPivotY(0f);
            if (n.getScaleX() != sx) n.setScaleX(sx);
            if (n.getScaleY() != sy) n.setScaleY(sy);
            if (n.getTranslationX() != tx) n.setTranslationX(tx);
            if (n.getTranslationY() != ty) n.setTranslationY(ty);
            notifApplied = true;
        }
    }

    // ---------------- tell the app where the notification list sits (for the editor) ----------------
    static void reportNotifBounds(View anchor) {
        long now = SystemClock.uptimeMillis();
        if (now - lastNotifReport < 1500) return;
        lastNotifReport = now;
        try {
            View n = findNotif(anchor);
            if (n == null) return;
            checkOrientation(n);
            captureDefault(n);
            float[] r = defRect;
            if (r == null) return;
            String v = Math.round(r[0]) + "," + Math.round(r[1]) + "," + Math.round(r[2]) + ","
                    + Math.round(r[3]) + "," + Math.round(r[4]) + "," + Math.round(r[5]);
            if (!v.equals(lastNotifRect)) {
                lastNotifRect = v;
                flag(notifLand ? "notifrect_land" : "notifrect", v);
            }
        } catch (Throwable ignored) { }
    }

    // ---------------- notification hooks that need SystemUI's own classes ----------------
    private static boolean lateDone, hideHooked, maxHooked;
    private static final java.util.Set<String> hookedBg = new java.util.HashSet<>();

    private static void installNotifHooks(ClassLoader cl, boolean last) {
        if (cl == null) return;
        if (!hideHooked) {
            for (String name : new String[]{"com.android.systemui.statusbar.NotificationLockscreenUserManagerImpl",
                    "com.android.systemui.statusbar.NotificationLockscreenUserManager"}) {
                try {
                    Class<?> c = XposedHelpers.findClassIfExists(name, cl);
                    if (c == null) continue;
                    java.util.Set<XC_MethodHook.Unhook> hs = XposedBridge.hookAllMethods(c, "shouldShowOnKeyguard", new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam p) {
                            if (cfg.hideNotifs) p.setResult(Boolean.FALSE);
                        }
                    });
                    if (!hs.isEmpty()) { hideHooked = true; break; }
                } catch (Throwable t) {
                    XposedBridge.log(t);
                }
            }
            if (!hideHooked && last) dlog("shouldShowOnKeyguard not found (the notification hide toggle won't work)");
        }
        if (!maxHooked) {
            for (String name : new String[]{"com.android.systemui.statusbar.phone.NotificationPanelViewController",
                    "com.android.systemui.statusbar.phone.NotificationPanelView"}) {
                try {
                    Class<?> c = XposedHelpers.findClassIfExists(name, cl);
                    if (c == null) continue;
                    java.util.Set<XC_MethodHook.Unhook> hs = XposedBridge.hookAllMethods(c, "computeMaxKeyguardNotifications",
                            new XC_MethodHook() {
                                @Override
                                protected void afterHookedMethod(MethodHookParam p) {
                                    int max = cfg.notifMax;
                                    Object r = p.getResult();
                                    if (max > 0 && r instanceof Integer && (Integer) r > max) p.setResult(max);
                                }
                            });
                    if (!hs.isEmpty()) { maxHooked = true; break; }
                } catch (Throwable t) {
                    XposedBridge.log(t);
                }
            }
            if (!maxHooked && last) dlog("computeMaxKeyguardNotifications not found (max notifications won't work)");
        }
    }

    /** Hooks the card class SystemUI actually uses (found from a live view, so no guessing of package names). */
    private static void hookBgClass(Class<?> k) {
        synchronized (hookedBg) { if (!hookedBg.add(k.getName())) return; }
        try {
            XC_MethodHook after = new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam p) {
                    if (p.thisObject instanceof View) applyNotifBg((View) p.thisObject);
                }
            };
            XC_MethodHook draw = new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam p) {
                    if (!(p.thisObject instanceof View)) return;
                    View v = (View) p.thisObject;
                    Object a0 = p.args != null && p.args.length > 0 ? p.args[0] : null;
                    if (a0 instanceof android.graphics.Canvas && drawCustomBg(v, (android.graphics.Canvas) a0)) {
                        p.setResult(null); // the original background is not drawn at all
                        return;
                    }
                    enforceNotifBg(v);
                }
            };
            int n = XposedBridge.hookAllMethods(k, "setTint", after).size()
                    + XposedBridge.hookAllMethods(k, "setCustomBackground", after).size();
            int dr = XposedBridge.hookAllMethods(k, "onDraw", draw).size();
            dlog("notification card hooks on " + k.getName() + " (setTint/setCustomBackground: " + n + ", onDraw: " + dr + ")");
        } catch (Throwable t) {
            XposedBridge.log(t);
        }
    }

    private static final android.graphics.Paint bgPaint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
    private static final android.graphics.Path bgPath = new android.graphics.Path();
    private static final android.graphics.RectF bgRect = new android.graphics.RectF();
    private static java.lang.reflect.Field fTop, fHeight, fClipTop, fClipBottom, fRadii;
    private static boolean bgDrawFieldsTried, drawLogged;

    /**
     * Draws the card in our colour instead of the original background (same bounds, clipping and corner radii as the
     * original uses). Returns true when the original must be skipped.
     */
    private static boolean drawCustomBg(View v, android.graphics.Canvas canvas) {
        try {
            Config c = cfg;
            if (!c.notifBg || !lockShown) return false;
            if (!bgDrawFieldsTried) {
                bgDrawFieldsTried = true;
                fTop = findField(v.getClass(), "mBackgroundTop");
                fHeight = findField(v.getClass(), "mActualHeight");
                fClipTop = findField(v.getClass(), "mClipTopAmount");
                fClipBottom = findField(v.getClass(), "mClipBottomAmount");
                fRadii = findField(v.getClass(), "mCornerRadii");
            }
            int w = v.getWidth();
            int top = fTop != null ? fTop.getInt(v) : 0;
            int bottom = fHeight != null ? fHeight.getInt(v) : v.getHeight();
            if (bottom <= 0) bottom = v.getHeight();
            int clipTop = fClipTop != null ? fClipTop.getInt(v) : 0;
            int clipBottom = fClipBottom != null ? fClipBottom.getInt(v) : 0;
            if (w <= 0 || bottom <= top) return true; // nothing to draw, still skip the original
            float[] radii = null;
            if (fRadii != null) {
                Object r = fRadii.get(v);
                if (r instanceof float[] && ((float[]) r).length == 8) radii = (float[]) r;
            }
            float den = v.getResources().getDisplayMetrics().density;
            if (c.notifRadius > 0) { // user-chosen corner radius for every card
                radii = new float[8];
                java.util.Arrays.fill(radii, c.notifRadius * den);
            } else if (radii == null) {
                radii = new float[8];
                java.util.Arrays.fill(radii, 12 * den);
            }
            bgRect.set(0, top, w, bottom);
            bgPath.reset();
            bgPath.addRoundRect(bgRect, radii, android.graphics.Path.Direction.CW);
            bgPaint.setStyle(android.graphics.Paint.Style.FILL);
            if (bgPaint.getXfermode() == null)
                bgPaint.setXfermode(new android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.SRC));
            bgPaint.setColor(c.notifBgColor);
            canvas.save();
            canvas.clipRect(0, clipTop, w, bottom - clipBottom);
            canvas.drawPath(bgPath, bgPaint);
            canvas.restore();
            if (!drawLogged) {
                drawLogged = true;
                dlog("notification card drawn with the custom background, color #" + Integer.toHexString(c.notifBgColor)
                        + " (" + w + "x" + (bottom - top) + ", corner radii " + (fRadii != null ? "from the card" : "default") + ")");
            }
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /** Called right before a card is drawn: keeps our colour even if SystemUI re-tinted it in between. Never invalidates. */
    private static void enforceNotifBg(View v) {
        try {
            Config c = cfg;
            if (!c.notifBg || !lockShown || bgField == null) return;
            Object o = bgField.get(v);
            if (!(o instanceof android.graphics.drawable.Drawable)) return;
            android.graphics.drawable.Drawable d = (android.graphics.drawable.Drawable) o;
            List<android.graphics.drawable.Drawable> shapes = new ArrayList<>();
            shapeLayers(d, shapes, 0);
            if (shapes.isEmpty()) return;
            d.clearColorFilter();
            for (int i = 0; i < shapes.size(); i++) setShapeColor(shapes.get(i), i == 0 ? c.notifBgColor : 0);
        } catch (Throwable ignored) { }
    }

    // ---------------- notification text colour ----------------
    private static final Map<android.widget.TextView, Boolean> cardTexts =
            Collections.synchronizedMap(new WeakHashMap<android.widget.TextView, Boolean>());
    private static java.lang.reflect.Field curTextColor;
    private static boolean curTextTried;
    private static android.widget.TextView savedTv;
    private static int savedTextColor;

    /** Remembers text views that sit inside a notification row (checked once, when they attach). */
    private static void registerCardText(View v) {
        if (!(v instanceof android.widget.TextView)) return;
        android.view.ViewParent p = v.getParent();
        for (int i = 0; p != null && i < 14; i++, p = p.getParent()) {
            if (p.getClass().getName().endsWith(".ExpandableNotificationRow")) {
                cardTexts.put((android.widget.TextView) v, Boolean.TRUE);
                return;
            }
        }
    }

    // ---------------- notification card background ----------------
    private static final Map<View, Boolean> bgViews = Collections.synchronizedMap(new WeakHashMap<View, Boolean>());
    private static volatile boolean lockShown;
    private static java.lang.reflect.Field bgField, tintField;
    private static boolean bgFieldsTried, bgTouched;

    private static java.lang.reflect.Field findField(Class<?> c, String name) {
        for (Class<?> k = c; k != null; k = k.getSuperclass()) {
            try {
                java.lang.reflect.Field f = k.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException ignored) { }
        }
        return null;
    }

    // The card's drawable is a ripple (a LayerDrawable) whose shape layer(s) hold the card colour.
    // Custom colour = edit that original layer's colour (and clear SystemUI's tint filter), so nothing is drawn twice.
    private static final Map<android.graphics.drawable.Drawable, Object> bgOrig =
            Collections.synchronizedMap(new WeakHashMap<android.graphics.drawable.Drawable, Object>());
    private static boolean bgDumped;

    private static void shapeLayers(android.graphics.drawable.Drawable d, List<android.graphics.drawable.Drawable> out, int depth) {
        if (d == null || depth > 4) return;
        if (d instanceof android.graphics.drawable.LayerDrawable) { // also RippleDrawable
            android.graphics.drawable.LayerDrawable l = (android.graphics.drawable.LayerDrawable) d;
            for (int i = 0; i < l.getNumberOfLayers(); i++) shapeLayers(l.getDrawable(i), out, depth + 1);
        } else if (d instanceof android.graphics.drawable.GradientDrawable || d instanceof android.graphics.drawable.ColorDrawable) {
            out.add(d);
        }
    }

    private static void setShapeColor(android.graphics.drawable.Drawable d, int argb) {
        if (!bgOrig.containsKey(d)) {
            bgOrig.put(d, d instanceof android.graphics.drawable.GradientDrawable
                    ? (Object) ((android.graphics.drawable.GradientDrawable) d).getColor()
                    : (Object) Integer.valueOf(((android.graphics.drawable.ColorDrawable) d).getColor()));
        }
        if (d instanceof android.graphics.drawable.GradientDrawable) {
            android.graphics.drawable.GradientDrawable g = (android.graphics.drawable.GradientDrawable) d;
            android.content.res.ColorStateList cs = g.getColor();
            if (cs != null && cs.getDefaultColor() == argb) return;
            g.setColor(argb);
        } else {
            android.graphics.drawable.ColorDrawable cd = (android.graphics.drawable.ColorDrawable) d;
            if (cd.getColor() != argb) cd.setColor(argb);
        }
    }

    private static void restoreShape(android.graphics.drawable.Drawable d) {
        if (!bgOrig.containsKey(d)) return;
        Object o = bgOrig.remove(d);
        if (d instanceof android.graphics.drawable.GradientDrawable) {
            ((android.graphics.drawable.GradientDrawable) d).setColor((android.content.res.ColorStateList) o);
        } else if (o instanceof Integer) {
            ((android.graphics.drawable.ColorDrawable) d).setColor((Integer) o);
        }
    }

    private static String describe(android.graphics.drawable.Drawable d, int depth) {
        if (d == null) return "null";
        String n = d.getClass().getSimpleName();
        if (d instanceof android.graphics.drawable.LayerDrawable && depth < 4) {
            android.graphics.drawable.LayerDrawable l = (android.graphics.drawable.LayerDrawable) d;
            StringBuilder sb = new StringBuilder(n).append('[');
            for (int i = 0; i < l.getNumberOfLayers(); i++) sb.append(i > 0 ? ", " : "").append(describe(l.getDrawable(i), depth + 1));
            return sb.append(']').toString();
        }
        if (d instanceof android.graphics.drawable.GradientDrawable) {
            android.content.res.ColorStateList cs = ((android.graphics.drawable.GradientDrawable) d).getColor();
            return n + (cs == null ? "#none" : "#" + Integer.toHexString(cs.getDefaultColor()));
        }
        if (d instanceof android.graphics.drawable.ColorDrawable)
            return n + "#" + Integer.toHexString(((android.graphics.drawable.ColorDrawable) d).getColor());
        return n;
    }

    /** Status log lines describing the card and the current setting (helps when a ROM differs). */
    private static void dumpBgOnce(View v, android.graphics.drawable.Drawable d) {
        if (bgDumped) return;
        bgDumped = true;
        Config c = cfg;
        dlog("notification background setting: custom=" + c.notifBg + " color=#" + Integer.toHexString(c.notifBgColor)
                + " lockScreenShown=" + lockShown);
        StringBuilder sb = new StringBuilder();
        if (v.getParent() instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v.getParent();
            sb.append("row ").append(g.getClass().getSimpleName()).append(" bg=")
                    .append(g.getBackground() == null ? "none" : describe(g.getBackground(), 0))
                    .append(" elevation=").append(g.getElevation()).append(" children:");
            for (int i = 0; i < g.getChildCount(); i++) {
                View ch = g.getChildAt(i);
                sb.append(' ').append(ch.getClass().getSimpleName()).append("(vis=").append(ch.getVisibility())
                        .append(",alpha=").append(ch.getAlpha()).append(")");
            }
        }
        dlog("notification card: " + v.getClass().getSimpleName() + ", drawable " + describe(d, 0) + " | " + sb);
    }

    static void applyNotifBg(View v) {
        try {
            bgViews.put(v, Boolean.TRUE);
            Config c = cfg;
            if (!c.notifBg && !bgTouched) return; // feature unused: leave SystemUI alone
            if (!bgFieldsTried) {
                bgFieldsTried = true;
                bgField = findField(v.getClass(), "mBackground");
                tintField = findField(v.getClass(), "mTintColor");
                if (bgField == null) dlog("notification background drawable not found (the background option won't work)");
            }
            if (bgField == null) return;
            Object o = bgField.get(v);
            if (!(o instanceof android.graphics.drawable.Drawable)) return;
            android.graphics.drawable.Drawable d = (android.graphics.drawable.Drawable) o;
            List<android.graphics.drawable.Drawable> shapes = new ArrayList<>();
            shapeLayers(d, shapes, 0);
            if (c.notifBg && lockShown) {
                bgTouched = true;
                dumpBgOnce(v, d);
                if (shapes.isEmpty()) { // unknown drawable: tint it instead
                    d.setColorFilter(new android.graphics.PorterDuffColorFilter(c.notifBgColor, android.graphics.PorterDuff.Mode.SRC_IN));
                } else {
                    d.clearColorFilter(); // SystemUI's own tint must not blend over our colour
                    for (int i = 0; i < shapes.size(); i++) setShapeColor(shapes.get(i), i == 0 ? c.notifBgColor : 0);
                }
            } else {
                for (android.graphics.drawable.Drawable sh : shapes) restoreShape(sh);
                int tint = tintField != null ? tintField.getInt(v) : 0;
                if (tint != 0) d.setColorFilter(tint, android.graphics.PorterDuff.Mode.SRC_ATOP);
                else d.clearColorFilter();
            }
            v.invalidate();
        } catch (Throwable ignored) { }
    }

    static void applyAllNotifBg() {
        List<View> vs;
        synchronized (bgViews) { vs = new ArrayList<>(bgViews.keySet()); }
        for (View v : vs) applyNotifBg(v);
        List<View> ts;
        synchronized (cardTexts) { ts = new ArrayList<View>(cardTexts.keySet()); }
        for (View t : ts) t.invalidate();
    }

    static void setLockShown(boolean shown) {
        if (lockShown == shown) return;
        lockShown = shown;
        applyAllNotifBg();
        applyHidden();
    }

    // ---------------- portrait / landscape ----------------
    static void pickActive(Context c) {
        boolean land = c.getResources().getConfiguration().orientation
                == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
        Config l = cfgLand;
        cfg = land && l != null ? l : cfgPort;
    }

    static void onOrientationChanged(Context c) {
        pickActive(c);
        applyHidden();
    }

    // ---------------- hide logic ----------------
    private static boolean isHidden(String cat) {
        Config c = cfg;
        switch (cat) {
            case "clock": return c.hideClock;
            case "date": return c.hideDate;
            case "shortcut": return c.hideShortcuts;
            case "lockicon": return c.hideLockIcon;
            case "hint": return c.hideHints;
            case "carrier": return c.hideCarrier;
            case "statusbar": return c.hideStatusBar;
            case "cardshadow": return c.notifBg && lockShown;
            default: return false;
        }
    }

    private static void register(View v, String cat) {
        synchronized (hidden) {
            if (hidden.containsKey(v)) return;
            orig.put(v, v.getVisibility());
            hidden.put(v, cat);
        }
    }

    static void applyHidden() {
        List<View> keys;
        synchronized (hidden) { keys = new ArrayList<>(hidden.keySet()); }
        applying = true;
        try {
            for (View v : keys) {
                String cat = hidden.get(v);
                if (cat == null) continue;
                Integer o = orig.get(v);
                int want = isHidden(cat) ? View.GONE : (o != null ? o : View.VISIBLE);
                if (v.getVisibility() != want) v.setVisibility(want);
            }
        } finally {
            applying = false;
        }
    }

    // ---------------- config sync ----------------
    private static void observe(final Context ctx) {
        if (observing) return;
        observing = true;
        ctx.getContentResolver().registerContentObserver(URI, true, new ContentObserver(MAIN) {
            @Override public void onChange(boolean selfChange) { onChange(selfChange, null); }
            @Override public void onChange(boolean selfChange, Uri uri) {
                if (uri != null && "snap".equals(uri.getLastPathSegment())) {
                    LockWidgetLayer l = layer;
                    if (l != null) l.scheduleSnapshot(100);   // editor/preview asked for fresh renders
                } else {
                    refresh(ctx);
                }
            }
        });
    }

    static void maybeRefresh(Context ctx) {
        if (SystemClock.uptimeMillis() - lastRefresh > 5000) refresh(ctx);
    }

    static void refresh(final Context ctx) {
        lastRefresh = SystemClock.uptimeMillis();
        IO.execute(new Runnable() {
            @Override public void run() {
                try {
                    Bundle b = ctx.getContentResolver().call(URI, "get", null, null);
                    if (b == null) {
                        dlog("config provider returned null (module process blocked?)");
                        return;
                    }
                    final Config n = Config.fromJson(b.getString("json"));
                    String jl = b.getString("jsonLand");
                    final Config nl = jl == null ? null : Config.fromJson(jl);
                    MAIN.post(new Runnable() {
                        @Override public void run() {
                            cfgPort = n;
                            cfgLand = nl;
                            pickActive(ctx);
                            applyHidden();
                            applyAllNotifBg();
                            LockWidgetLayer l = layer;
                            if (l != null) l.update(n, nl);
                        }
                    });
                } catch (Throwable t) {
                    dlog("config fetch failed: " + t);
                }
            }
        });
    }
}
