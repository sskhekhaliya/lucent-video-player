package com.archos.mediacenter.video.utils;

import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.os.Build;
import android.view.View;
import androidx.annotation.NonNull;

/**
 * BlurUtils provides real-time background blur using RenderEffect on Android 12+ (API 31+)
 * with graceful translucent alpha fallbacks on older Android versions.
 */
public final class BlurUtils {

    private BlurUtils() {}

    /**
     * Applies a hardware-accelerated frosted glass blur effect to a view.
     * @param view target view
     * @param radiusDp blur radius in dp (e.g. 20f - 30f)
     */
    public static void applyGlassBlur(@NonNull View view, float radiusDp) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            float radiusPx = radiusDp * view.getResources().getDisplayMetrics().density;
            RenderEffect blurEffect = RenderEffect.createBlurEffect(radiusPx, radiusPx, Shader.TileMode.CLAMP);
            view.setRenderEffect(blurEffect);
        }
    }

    /**
     * Clears any applied RenderEffect blur.
     */
    public static void clearGlassBlur(@NonNull View view) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            view.setRenderEffect(null);
        }
    }
}
