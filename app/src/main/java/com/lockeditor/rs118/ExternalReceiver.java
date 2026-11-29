package com.lockeditor.rs118;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;

/**
 * Receives the Tasker/Locale plugin "fire" broadcast and plain intents:
 *   com.lockeditor.rs118.action.WIDGET  extras: widget = name/uid/"all", state = on | off | toggle
 *   com.lockeditor.rs118.action.LAYOUT  extra:  layout = name of a backup
 * Send plain intents with the package set (Tasker: Send Intent, Package = com.lockeditor.rs118).
 */
public class ExternalReceiver extends BroadcastReceiver {
    private static String str(Intent i, String key) {
        Bundle e = i.getExtras();
        Object o = e == null ? null : e.get(key);
        return o == null ? null : String.valueOf(o);
    }

    @Override
    public void onReceive(Context c, Intent i) {
        if (i == null || i.getAction() == null || !ExternalControl.allowed(c)) return;
        String type, target, state;
        switch (i.getAction()) {
            case ExternalControl.FIRE: {
                Bundle b = i.getBundleExtra(ExternalControl.EXTRA_BUNDLE);
                if (b == null) return;
                type = b.getString(ExternalControl.K_TYPE, "widget");
                target = b.getString(ExternalControl.K_TARGET);
                state = b.getString(ExternalControl.K_STATE);
                break;
            }
            case ExternalControl.ACTION_LAYOUT:
                type = "layout";
                target = str(i, "layout");
                state = null;
                break;
            case ExternalControl.ACTION_WIDGET:
                type = "widget";
                target = str(i, "widget");
                state = str(i, "state");
                break;
            default:
                return;
        }
        String res;
        try {
            res = ExternalControl.run(c, type, target, state);
        } catch (Throwable t) {
            res = "failed: " + t;
        }
        ConfigStore.appendLog(c, "external " + type + " [" + target + "] " + (state == null ? "" : state) + " -> " + res);
    }
}
