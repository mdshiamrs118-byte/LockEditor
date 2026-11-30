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
                String dir = lp.appInfo != null ? lp.appInfo.dataDir : null;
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
