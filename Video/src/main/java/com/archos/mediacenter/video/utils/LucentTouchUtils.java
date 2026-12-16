package com.archos.mediacenter.video.utils;

import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

public class LucentTouchUtils {

    private static final DecelerateInterpolator INTERPOLATOR = new DecelerateInterpolator();

    /**
     * Applies a subtle physical spring-press animation (scale to 0.96f on touch down,
     * restore to 1.0f on release) without blocking clicks or ripples.
     */
    public static void applyCardTouchFeedback(View touchTarget, View visualCard) {
        if (touchTarget == null) return;
        final View animTarget = visualCard != null ? visualCard : touchTarget;
        touchTarget.setOnTouchListener((v, event) -> {
            switch (event.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    animTarget.animate()
                            .scaleX(0.96f)
                            .scaleY(0.96f)
                            .setDuration(100)
                            .setInterpolator(INTERPOLATOR)
                            .start();
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    animTarget.animate()
                            .scaleX(1.0f)
                            .scaleY(1.0f)
                            .setDuration(150)
                            .setInterpolator(INTERPOLATOR)
                            .start();
                    break;
            }
            return false;
        });
    }
}
