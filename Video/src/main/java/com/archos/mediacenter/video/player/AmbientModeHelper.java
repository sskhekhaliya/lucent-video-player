package com.archos.mediacenter.video.player;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.PixelCopy;
import android.view.SurfaceView;
import android.view.TextureView;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.preference.PreferenceManager;

import com.archos.mediacenter.video.R;

/**
 * Samples edge colors from the active video surface and renders a soft, cross-faded
 * ambient glow behind the video inside letterbox/pillarbox bars.
 */
public class AmbientModeHelper {

    public static final String PREF_AMBIENT_MODE = "pref_lucent_ambient_mode";
    private static final long SAMPLE_INTERVAL_MS = 550L;
    private static final int SAMPLE_W = 16;
    private static final int SAMPLE_H = 9;

    private final Context mContext;
    private final SharedPreferences mPrefs;
    private final Handler mHandler = new Handler(Looper.getMainLooper());
    private final View mGlowView;
    private final SurfaceView mSurfaceView;
    private final TextureView mTextureView;
    private final Bitmap mSampleBitmap;
    private final GradientDrawable mGradientDrawable;

    private boolean mEnabled;
    private boolean mResumed = false;
    private boolean mCopyInFlight = false;
    private int mCurrLeftColor = 0xFF141416;
    private int mCurrRightColor = 0xFF141416;
    private ValueAnimator mColorAnimator;

    private final Runnable mSampleRunnable = new Runnable() {
        @Override
        public void run() {
            if (!mEnabled || !mResumed) {
                return;
            }
            sampleOnce();
            mHandler.postDelayed(this, SAMPLE_INTERVAL_MS);
        }
    };

    public AmbientModeHelper(@NonNull Context context, @NonNull View rootView) {
        mContext = context.getApplicationContext();
        mPrefs = PreferenceManager.getDefaultSharedPreferences(mContext);
        mGlowView = rootView.findViewById(R.id.lucent_ambient_glow);
        mSurfaceView = rootView.findViewById(R.id.surface_view);
        mTextureView = rootView.findViewById(R.id.gl_surface_view);
        mSampleBitmap = Bitmap.createBitmap(SAMPLE_W, SAMPLE_H, Bitmap.Config.ARGB_8888);
        mGradientDrawable = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0xFF141416, 0xFF141416, 0xFF141416}
        );
        if (mGlowView != null) {
            mGlowView.setBackground(mGradientDrawable);
        }
        mEnabled = mPrefs.getBoolean(PREF_AMBIENT_MODE, true);
        updateVisibility();
    }

    public boolean isEnabled() {
        return mEnabled;
    }

    public void setEnabled(boolean enabled) {
        mEnabled = enabled;
        mPrefs.edit().putBoolean(PREF_AMBIENT_MODE, enabled).apply();
        updateVisibility();
        restartLoopIfNeeded();
    }

    public void onResume() {
        mResumed = true;
        restartLoopIfNeeded();
    }

    public void onPause() {
        mResumed = false;
        mHandler.removeCallbacks(mSampleRunnable);
    }

    public void release() {
        mResumed = false;
        mHandler.removeCallbacks(mSampleRunnable);
        if (mColorAnimator != null) {
            mColorAnimator.cancel();
            mColorAnimator = null;
        }
        if (!mSampleBitmap.isRecycled()) {
            mSampleBitmap.recycle();
        }
    }

    private void updateVisibility() {
        if (mGlowView != null) {
            mGlowView.setVisibility(mEnabled ? View.VISIBLE : View.GONE);
        }
    }

    private void restartLoopIfNeeded() {
        mHandler.removeCallbacks(mSampleRunnable);
        if (mEnabled && mResumed) {
            mHandler.postDelayed(mSampleRunnable, 200L);
        }
    }

    private void sampleOnce() {
        if (mGlowView == null || Player.sPlayer == null || !Player.sPlayer.isPlaying()) {
            return;
        }
        if (mTextureView != null && mTextureView.getVisibility() == View.VISIBLE && mTextureView.isAvailable()) {
            Bitmap bmp = mTextureView.getBitmap(SAMPLE_W, SAMPLE_H);
            if (bmp != null) {
                applyColorsFromBitmap(bmp);
                bmp.recycle();
            }
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N
                && mSurfaceView != null
                && mSurfaceView.getVisibility() == View.VISIBLE
                && mSurfaceView.getHolder().getSurface() != null
                && mSurfaceView.getHolder().getSurface().isValid()
                && !mCopyInFlight) {
            mCopyInFlight = true;
            try {
                PixelCopy.request(mSurfaceView, mSampleBitmap, result -> {
                    mCopyInFlight = false;
                    if (result == PixelCopy.SUCCESS && mEnabled && mResumed) {
                        applyColorsFromBitmap(mSampleBitmap);
                    }
                }, mHandler);
            } catch (Throwable ignored) {
                mCopyInFlight = false;
            }
        }
    }

    private void applyColorsFromBitmap(@Nullable Bitmap bmp) {
        if (bmp == null || bmp.isRecycled()) {
            return;
        }
        int w = bmp.getWidth();
        int h = bmp.getHeight();
        if (w < 4 || h < 2) {
            return;
        }
        int left = averageRegionColor(bmp, 0, w / 3, h);
        int right = averageRegionColor(bmp, (2 * w) / 3, w, h);
        animateToColors(left, right);
    }

    private int averageRegionColor(@NonNull Bitmap bmp, int xStart, int xEnd, int h) {
        long r = 0, g = 0, b = 0, count = 0;
        for (int y = 0; y < h; y++) {
            for (int x = xStart; x < xEnd; x++) {
                int px = bmp.getPixel(x, y);
                r += Color.red(px);
                g += Color.green(px);
                b += Color.blue(px);
                count++;
            }
        }
        if (count == 0) {
            return 0xFF141416;
        }
        // Soft ambient glow: ~48% luminance so letterbox bars glow without distracting from video
        int rr = Math.min(255, (int) ((r / count) * 0.48f) + 12);
        int gg = Math.min(255, (int) ((g / count) * 0.48f) + 12);
        int bb = Math.min(255, (int) ((b / count) * 0.50f) + 14);
        return Color.rgb(rr, gg, bb);
    }

    private void animateToColors(final int targetLeft, final int targetRight) {
        if (mColorAnimator != null) {
            mColorAnimator.cancel();
        }
        final int startLeft = mCurrLeftColor;
        final int startRight = mCurrRightColor;
        mColorAnimator = ValueAnimator.ofFloat(0f, 1f);
        mColorAnimator.setDuration(480L);
        mColorAnimator.addUpdateListener(anim -> {
            float t = (float) anim.getAnimatedValue();
            mCurrLeftColor = lerpColor(startLeft, targetLeft, t);
            mCurrRightColor = lerpColor(startRight, targetRight, t);
            int center = lerpColor(mCurrLeftColor, mCurrRightColor, 0.5f);
            mGradientDrawable.setColors(new int[]{mCurrLeftColor, center, mCurrRightColor});
        });
        mColorAnimator.start();
    }

    private static int lerpColor(int a, int b, float t) {
        int r = (int) (Color.red(a) + (Color.red(b) - Color.red(a)) * t);
        int g = (int) (Color.green(a) + (Color.green(b) - Color.green(a)) * t);
        int bl = (int) (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t);
        return Color.rgb(r, g, bl);
    }
}

