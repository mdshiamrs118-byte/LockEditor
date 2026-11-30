package com.lockeditor.rs118;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;

import java.util.List;

/** Small animation helpers shared by the app screens. */
public final class Anim {
    private Anim() { }

    /** Fades and slides the views up one after another. */
    public static void staggerIn(List<View> views, long firstDelayMs, long stepMs) {
        for (int i = 0; i < views.size(); i++) {
            View v = views.get(i);
            v.setAlpha(0f);
            v.setTranslationY(v.getResources().getDisplayMetrics().density * 18f);
            v.animate().alpha(1f).translationY(0f).setStartDelay(firstDelayMs + i * stepMs).setDuration(340)
                    .setInterpolator(new DecelerateInterpolator(1.6f)).start();
        }
    }

    /** Slight shrink while pressed, springy release. Does not consume the touch, so clicks still work. */
    public static void press(View v) {
        v.setOnTouchListener((view, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    view.animate().scaleX(0.97f).scaleY(0.97f).setDuration(90).start();
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    view.animate().scaleX(1f).scaleY(1f).setDuration(220).setInterpolator(new OvershootInterpolator(2.2f)).start();
                    break;
                default:
                    break;
            }
            return false;
        });
    }

    /** Slow breathing of a status dot. Cancel the returned animator when the screen pauses. */
    public static ObjectAnimator pulse(View v) {
        ObjectAnimator a = ObjectAnimator.ofFloat(v, View.ALPHA, 1f, 0.3f);
        a.setDuration(900);
        a.setRepeatMode(ValueAnimator.REVERSE);
        a.setRepeatCount(ValueAnimator.INFINITE);
        a.start();
        return a;
    }
}
