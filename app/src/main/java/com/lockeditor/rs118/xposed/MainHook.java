package com.lockeditor.rs118.xposed;

import com.lockeditor.rs118.SafeMode;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public class MainHook implements IXposedHookLoadPackage {
    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lp) throws Throwable {
        try {
            if ("android".equals(lp.packageName)) {
                SystemHooks.install(lp.classLoader);
            } else if ("com.android.systemui".equals(lp.packageName)) {
                String dir = null; // the stub has no Android types, so read LoadPackageParam.appInfo by reflection
                try {
                    Object ai = lp.getClass().getField("appInfo").get(lp);
                    if (ai instanceof android.content.pm.ApplicationInfo) dir = ((android.content.pm.ApplicationInfo) ai).dataDir;
                } catch (Throwable ignored) { }
                if (SafeMode.startupSkip(dir)) { // safe mode, or SystemUI is crash-looping
                    XposedBridge.log("[LockEditor] safe mode: no hooks installed in SystemUI");
                    return;
                }
                KeyguardHooks.install(lp.classLoader);
            }
        } catch (Throwable t) {
            XposedBridge.log(t);
        }
    }
}
