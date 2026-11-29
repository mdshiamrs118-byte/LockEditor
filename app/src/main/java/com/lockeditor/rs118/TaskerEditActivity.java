package com.lockeditor.rs118;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Configuration screen of the Tasker / Locale action plugin. Tasker opens it when you add
 * Action > Plugin > Lock Editor; going back saves the choice.
 */
public class TaskerEditActivity extends BaseActivity {
    private static final String[] ACTIONS = {"Widget: turn on", "Widget: turn off", "Widget: toggle", "Switch layout"};

    private int action = 2;
    private EditText target;
    private LinearLayout choices;
    private final TextView[] actionBtns = new TextView[ACTIONS.length];
    private boolean cancel;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Bundle old = getIntent().getBundleExtra(ExternalControl.EXTRA_BUNDLE);
        String oldTarget = "";
        if (old != null) {
            oldTarget = old.getString(ExternalControl.K_TARGET, "");
            if ("layout".equals(old.getString(ExternalControl.K_TYPE))) action = 3;
            else {
                String s = old.getString(ExternalControl.K_STATE, "");
                action = "on".equals(s) ? 0 : "off".equals(s) ? 1 : 2;
            }
        }

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(ui.bg);
        scroll.setFillViewport(true);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(PAD), dp(20), dp(PAD), dp(PAD));
        scroll.addView(root);

        TextView title = text("Lock Editor", 26, ui.txt, true);
        title.setPadding(dp(6), 0, 0, dp(4));
        root.addView(title);
        TextView hint = text("Press back to save the action.", 12, ui.sub, false);
        hint.setPadding(dp(6), 0, 0, dp(12));
        root.addView(hint);

        LinearLayout ac = card("Action");
        for (int i = 0; i < ACTIONS.length; i++) {
            final int idx = i;
            actionBtns[i] = button(ACTIONS[i], false, v -> pickAction(idx));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(42));
            lp.bottomMargin = dp(6);
            ac.addView(actionBtns[i], lp);
        }
        put(root, ac);

        LinearLayout tc = card("Target");
        target = new EditText(this);
        target.setInputType(InputType.TYPE_CLASS_TEXT);
        target.setSingleLine(true);
        target.setText(oldTarget);
        target.setTextColor(ui.txt);
        target.setHintTextColor(ui.sub);
        tc.addView(target, new LinearLayout.LayoutParams(-1, -2));
        TextView tip = text("A name, a widget id, or a Tasker variable such as %widget. Tap a suggestion below to fill it in. "
                + "For widgets, \"all\" means every widget.", 12, ui.sub, false);
        tip.setPadding(dp(2), dp(4), 0, dp(8));
        tc.addView(tip);
        choices = new LinearLayout(this);
        choices.setOrientation(LinearLayout.VERTICAL);
        tc.addView(choices);
        put(root, tc);

        setContentView(scroll);
        pickAction(action);
    }

    private void pickAction(int idx) {
        action = idx;
        for (int i = 0; i < actionBtns.length; i++) {
            boolean on = i == idx;
            actionBtns[i].setBackground(rounded(on ? ui.acc : ui.track, 16));
            actionBtns[i].setTextColor(on ? Color.WHITE : ui.txt);
        }
        fillChoices();
    }

    private void suggestion(String label, final String value) {
        TextView t = text(label, 14, ui.txt, false);
        t.setPadding(dp(8), dp(10), dp(8), dp(10));
        t.setBackground(rounded(ui.track, 12));
        t.setOnClickListener(v -> { target.setText(value); target.setSelection(value.length()); });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(6);
        choices.addView(t, lp);
    }

    private void fillChoices() {
        choices.removeAllViews();
        if (action == 3) {
            target.setHint("Backup name");
            List<BackupStore.Backup> all = BackupStore.list(this);
            if (all.isEmpty()) choices.addView(text("No backups yet. Create one in Lock Editor > Backups.", 12, ui.sub, false));
            for (BackupStore.Backup bk : all) suggestion(bk.name, bk.name);
            return;
        }
        target.setHint("Widget name or id");
        suggestion("All widgets", "all");
        Map<String, String> labels = ExternalControl.labels(this);
        List<Config.Widget> ws = ConfigStore.allWidgets(this);
        Map<String, Integer> count = new HashMap<>();
        for (Config.Widget w : ws) {
            String n = ExternalControl.displayName(w, labels);
            count.put(n, count.containsKey(n) ? count.get(n) + 1 : 1);
        }
        if (ws.isEmpty()) choices.addView(text("No widgets in the layout yet.", 12, ui.sub, false));
        for (Config.Widget w : ws) {
            String n = ExternalControl.displayName(w, labels);
            boolean unique = count.get(n) == 1; // names that appear twice are picked by id instead
            suggestion(unique ? n : n + "  (" + w.uid.substring(0, Math.min(8, w.uid.length())) + ")", unique ? n : w.uid);
        }
    }

    @Override
    public void onBackPressed() { // Tasker convention: back = save
        finish();
    }

    @Override
    public void finish() {
        String t = target == null ? "" : target.getText().toString().trim();
        if (cancel || t.isEmpty()) {
            setResult(RESULT_CANCELED);
        } else {
            Bundle b = new Bundle();
            String state = action == 0 ? "on" : action == 1 ? "off" : "toggle";
            b.putString(ExternalControl.K_TYPE, action == 3 ? "layout" : "widget");
            b.putString(ExternalControl.K_TARGET, t);
            if (action != 3) b.putString(ExternalControl.K_STATE, state);
            b.putString(ExternalControl.TASKER_VARS, ExternalControl.K_TARGET); // let Tasker replace %variables in the target
            String blurb = action == 3 ? "Layout: " + t : ("Widget " + t + ": " + state);
            Intent r = new Intent();
            r.putExtra(ExternalControl.EXTRA_BUNDLE, b);
            r.putExtra(ExternalControl.EXTRA_BLURB, blurb.length() > 120 ? blurb.substring(0, 120) : blurb);
            setResult(RESULT_OK, r);
        }
        super.finish();
    }
}
