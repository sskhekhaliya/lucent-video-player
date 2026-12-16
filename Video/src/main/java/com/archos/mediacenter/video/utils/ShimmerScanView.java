package com.archos.mediacenter.video.utils;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.LinearInterpolator;

/**
 * Elegant scanning shimmer beam across the hero artwork area while loading.
 */
public class ShimmerScanView extends View {
    private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Matrix mMatrix = new Matrix();
    private ValueAnimator mAnimator;
    private float mAnimatedValue = 0f;
    private boolean mIsScanning = false;

    public ShimmerScanView(Context context) {
        super(context);
        init();
    }

    public ShimmerScanView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public ShimmerScanView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        setWillNotDraw(false);
    }

    private boolean mIsLightMode = false;

    public void setLightMode(boolean isLightMode) {
        if (mIsLightMode != isLightMode) {
            mIsLightMode = isLightMode;
            updateShader(getWidth(), getHeight());
            invalidate();
        }
    }

    private void updateShader(int w, int h) {
        if (w > 0 && h > 0) {
            int[] colors = mIsLightMode
                    ? new int[] { 0x00000000, 0x06000000, 0x16000000, 0x06000000, 0x00000000 }
                    : new int[] { 0x00FFFFFF, 0x0AFFFFFF, 0x2AFFFFFF, 0x0AFFFFFF, 0x00FFFFFF };
            Shader shader = new LinearGradient(
                    0, 0, w * 0.8f, h * 0.8f,
                    colors,
                    new float[] { 0.0f, 0.35f, 0.5f, 0.65f, 1.0f },
                    Shader.TileMode.CLAMP
            );
            mPaint.setShader(shader);
        }
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        updateShader(w, h);
    }

    public void startScan() {
        if (mIsScanning) return;
        mIsScanning = true;
        setVisibility(VISIBLE);
        if (mAnimator == null) {
            mAnimator = ValueAnimator.ofFloat(-1.3f, 1.3f);
            mAnimator.setDuration(1600);
            mAnimator.setRepeatCount(ValueAnimator.INFINITE);
            mAnimator.setInterpolator(new LinearInterpolator());
            mAnimator.addUpdateListener(animation -> {
                mAnimatedValue = (float) animation.getAnimatedValue();
                invalidate();
            });
        }
        if (!mAnimator.isRunning()) {
            mAnimator.start();
        }
    }

    public void stopScan() {
        mIsScanning = false;
        if (mAnimator != null) {
            mAnimator.cancel();
        }
        setVisibility(GONE);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (!mIsScanning) return;
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        mMatrix.reset();
        mMatrix.setTranslate(mAnimatedValue * w, mAnimatedValue * h);
        if (mPaint.getShader() != null) {
            mPaint.getShader().setLocalMatrix(mMatrix);
        }
        canvas.drawRect(0, 0, w, h, mPaint);
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        stopScan();
    }
}
