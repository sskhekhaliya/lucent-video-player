package com.archos.mediacenter.video.player;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.RelativeLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.cardview.widget.CardView;

import com.archos.mediacenter.video.R;
import com.archos.medialib.IMediaMetadataRetriever;
import com.archos.medialib.MediaFactory;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Manages the floating seekbar preview card, centered drag circle thumb, background storyboard
 * pre-fetching, and asynchronous FFmpeg/Android frame extraction.
 */
public class SeekFramePreviewHelper {

    public interface FrameCallback {
        void onFrameReady(@Nullable Bitmap bitmap);
    }

    private static final long EXACT_HIT_MS = 4000L;
    private static final int STORYBOARD_SLOTS = 20;
    private static final int MAX_STORYBOARD_FRAMES = 48;
    private static final long WARMUP_DELAY_MS = 4000L;
    private static final long DECODE_DEBOUNCE_MS = 200L;
    private static final int MAX_CACHE_VIDEOS = 25;
    private static final String DISK_CACHE_DIR = "seek_frames";

    private final Context mContext;
    private final Handler mMainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService mExecutor = Executors.newSingleThreadExecutor();
    private final AtomicLong mSessionGen = new AtomicLong(0);
    private final AtomicLong mPendingTimeMs = new AtomicLong(-1);
    private final AtomicBoolean mIsDecoding = new AtomicBoolean(false);
    private final TreeMap<Long, Bitmap> mStoryboard = new TreeMap<>();

    private Runnable mPendingWarmupRunnable;

    private Uri mActiveUri;
    private long mActiveDurationMs = 0L;
    private IMediaMetadataRetriever mArchosRetriever;
    private boolean mArchosFailed = false;
    private MediaMetadataRetriever mAndroidRetriever;
    private boolean mRetrieverFailed = false;
    private long mLastDecodedTimeMs = -10000L;
    private FrameCallback mLastCallback;

    private View mPreviewCard;
    private ImageView mPreviewImage;
    private TextView mPreviewTime;
    private final GradientDrawable mThumbDrawable;
    private boolean mThumbBound = false;
    private volatile boolean mIsScrubbing = false;
    private final Runnable mDebouncedDecodeRunnable = () -> {
        if (mIsScrubbing && !mRetrieverFailed) {
            triggerNextDecode();
        }
    };

    public SeekFramePreviewHelper(@NonNull Context context) {
        mContext = context.getApplicationContext();
        mThumbDrawable = createSeekThumbDrawable(mContext);
        mThumbDrawable.setAlpha(0);
    }

    /** Binds the preview card views from XML or creates a programmatic fallback if absent. */
    public void bindViews(@Nullable View root) {
        if (root == null) {
            return;
        }
        mPreviewCard = root.findViewById(R.id.lucent_seek_preview_card);
        mPreviewImage = root.findViewById(R.id.lucent_seek_preview_image);
        mPreviewTime = root.findViewById(R.id.lucent_seek_preview_time);
        if (mPreviewCard == null) {
            ensureFallbackPreviewCard(root);
        }
        SeekBar bar = root.findViewById(R.id.seek_progress);
        if (bar != null) {
            ensureThumbBound(bar);
        }
    }

    private void ensureThumbBound(@NonNull SeekBar bar) {
        if (!mThumbBound) {
            bar.setThumb(mThumbDrawable);
            bar.setThumbOffset(mThumbDrawable.getIntrinsicWidth() / 2);
            mThumbBound = true;
        }
    }

    /**
     * Loads any disk-cached storyboard frames immediately (0 ms network I/O), then schedules
     * background retriever warmup after ~4s so initial playback & stream_cache aren't slowed down.
     */
    public void warmup(@Nullable Uri videoUri, long durationMs) {
        if (videoUri == null) {
            return;
        }
        if (mActiveUri == null || !mActiveUri.equals(videoUri)) {
            resetRetrieverForUri(videoUri);
        }
        if (durationMs > 0) {
            mActiveDurationMs = durationMs;
        }
        cancelPendingWarmup();
        final long gen = mSessionGen.get();

        // 1. Restore disk-cached frames right away (no network I/O)
        mExecutor.execute(() -> {
            if (gen == mSessionGen.get()) {
                loadDiskCache(videoUri, gen);
            }
        });

        // 2. Delay remote/FFmpeg storyboard warmup by ~4s so playback startup stays fast
        mPendingWarmupRunnable = () -> {
            if (gen != mSessionGen.get() || mArchosFailed) {
                return;
            }
            mExecutor.execute(() -> {
                if (gen != mSessionGen.get() || mArchosFailed || mIsScrubbing) {
                    return;
                }
                ensureArchosRetriever(videoUri);
                if (mArchosFailed || mArchosRetriever == null || mActiveDurationMs <= 30_000L) {
                    return;
                }
                long stepMs = mActiveDurationMs / (STORYBOARD_SLOTS + 1);
                for (int i = 1; i <= STORYBOARD_SLOTS; i++) {
                    if (gen != mSessionGen.get() || mIsScrubbing || mArchosFailed) {
                        return;
                    }
                    long sampleMs = stepMs * i;
                    if (hasNearFrame(sampleMs, EXACT_HIT_MS)) {
                        continue;
                    }
                    Bitmap bmp = decodeFrameInternal(videoUri, sampleMs);
                    if (bmp != null && gen == mSessionGen.get()) {
                        putStoryboardFrame(sampleMs, bmp);
                        saveFrameToDisk(videoUri, sampleMs, bmp);
                    }
                    try {
                        Thread.sleep(250);
                    } catch (InterruptedException ignored) {
                        return;
                    }
                }
            });
        };
        mMainHandler.postDelayed(mPendingWarmupRunnable, WARMUP_DELAY_MS);
    }

    private void cancelPendingWarmup() {
        if (mPendingWarmupRunnable != null) {
            mMainHandler.removeCallbacks(mPendingWarmupRunnable);
            mPendingWarmupRunnable = null;
        }
    }

    public void onStartScrub(@Nullable SeekBar bar, long positionMs,
                             @Nullable CharSequence timeText, @Nullable Uri videoUri) {
        mIsScrubbing = true;
        if (bar != null) {
            ensureThumbBound(bar);
            mThumbDrawable.setAlpha(255);
            bar.invalidate();
            updatePreview(bar, bar.getProgress(), positionMs, timeText, videoUri);
        }
    }

    public void onScrubProgress(@Nullable SeekBar bar, int progress, long positionMs,
                                @Nullable CharSequence timeText, @Nullable Uri videoUri) {
        updatePreview(bar, progress, positionMs, timeText, videoUri);
    }

    public void onStopScrub(@Nullable SeekBar bar) {
        mIsScrubbing = false;
        mMainHandler.removeCallbacks(mDebouncedDecodeRunnable);
        mThumbDrawable.setAlpha(0);
        if (bar != null) {
            bar.invalidate();
        }
        hidePreview();
    }

    public void hidePreview() {
        mIsScrubbing = false;
        mMainHandler.removeCallbacks(mDebouncedDecodeRunnable);
        mThumbDrawable.setAlpha(0);
        if (mPreviewCard != null && mPreviewCard.getVisibility() == View.VISIBLE) {
            mPreviewCard.setVisibility(View.GONE);
        }
    }

    private void updatePreview(@Nullable SeekBar bar, int progress, long positionMs,
                               @Nullable CharSequence timeText, @Nullable Uri videoUri) {
        if (mPreviewCard == null || bar == null) {
            return;
        }
        if (mPreviewCard.getVisibility() != View.VISIBLE) {
            mPreviewCard.setVisibility(View.VISIBLE);
            mPreviewCard.bringToFront();
        }
        if (mPreviewTime != null && timeText != null) {
            mPreviewTime.setText(timeText);
        }
        int barWidth = bar.getWidth();
        int cardWidth = mPreviewCard.getWidth();
        if (cardWidth <= 0) {
            cardWidth = (int) (160 * bar.getResources().getDisplayMetrics().density);
        }
        if (barWidth > cardWidth) {
            float fraction = Math.max(0f, Math.min(1f, progress / 1000f));
            float rawX = fraction * barWidth - (cardWidth / 2f);
            float clampedX = Math.max(0f, Math.min(barWidth - cardWidth, rawX));
            mPreviewCard.setTranslationX(clampedX);
        }
        if (videoUri != null && positionMs > 0) {
            requestFrame(videoUri, positionMs, bmp -> {
                if (mIsScrubbing && mPreviewImage != null && bmp != null && !bmp.isRecycled()) {
                    mPreviewImage.setImageBitmap(bmp);
                }
            });
        }
    }

    public void requestFrame(@Nullable Uri videoUri, long timeMs, @NonNull FrameCallback callback) {
        if (videoUri == null || timeMs < 0) {
            return;
        }
        if (mActiveUri == null || !mActiveUri.equals(videoUri)) {
            resetRetrieverForUri(videoUri);
        }
        // Instant hit from storyboard/nearest cached frame so scrubbing feels continuous at 60 FPS
        Bitmap nearest = findNearestCachedFrame(timeMs);
        if (nearest != null && !nearest.isRecycled()) {
            callback.onFrameReady(nearest);
        }
        mMainHandler.removeCallbacks(mDebouncedDecodeRunnable);
        if (hasNearFrame(timeMs, EXACT_HIT_MS) || mRetrieverFailed) {
            return;
        }
        mPendingTimeMs.set(timeMs);
        mLastCallback = callback;
        mMainHandler.postDelayed(mDebouncedDecodeRunnable, DECODE_DEBOUNCE_MS);
    }

    private boolean hasNearFrame(long timeMs, long toleranceMs) {
        synchronized (mStoryboard) {
            Map.Entry<Long, Bitmap> floor = mStoryboard.floorEntry(timeMs);
            if (floor != null && Math.abs(timeMs - floor.getKey()) <= toleranceMs && !floor.getValue().isRecycled()) {
                return true;
            }
            Map.Entry<Long, Bitmap> ceil = mStoryboard.ceilingEntry(timeMs);
            return ceil != null && Math.abs(ceil.getKey() - timeMs) <= toleranceMs && !ceil.getValue().isRecycled();
        }
    }

    @Nullable
    private Bitmap findNearestCachedFrame(long timeMs) {
        synchronized (mStoryboard) {
            Map.Entry<Long, Bitmap> floor = mStoryboard.floorEntry(timeMs);
            Map.Entry<Long, Bitmap> ceil = mStoryboard.ceilingEntry(timeMs);
            if (floor == null && ceil == null) {
                return null;
            }
            if (floor == null) return ceil.getValue();
            if (ceil == null) return floor.getValue();
            long df = Math.abs(timeMs - floor.getKey());
            long dc = Math.abs(ceil.getKey() - timeMs);
            return (df <= dc) ? floor.getValue() : ceil.getValue();
        }
    }

    private void putStoryboardFrame(long timeMs, @NonNull Bitmap bmp) {
        synchronized (mStoryboard) {
            if (mStoryboard.size() >= MAX_STORYBOARD_FRAMES && !mStoryboard.containsKey(timeMs)) {
                Long firstKey = mStoryboard.firstKey();
                if (firstKey != null) {
                    mStoryboard.remove(firstKey);
                }
            }
            mStoryboard.put(timeMs, bmp);
        }
    }

    private void triggerNextDecode() {
        if (!mIsDecoding.compareAndSet(false, true)) {
            return;
        }
        final long targetMs = mPendingTimeMs.get();
        final Uri uriSnapshot = mActiveUri;
        final long gen = mSessionGen.get();
        final FrameCallback cb = mLastCallback;
        if (targetMs < 0 || uriSnapshot == null || mRetrieverFailed || cb == null
                || Math.abs(targetMs - mLastDecodedTimeMs) < 800L) {
            mIsDecoding.set(false);
            return;
        }

        mExecutor.execute(() -> {
            Bitmap bmp = null;
            try {
                if (gen == mSessionGen.get()) {
                    bmp = decodeFrameInternal(uriSnapshot, targetMs);
                }
            } finally {
                mIsDecoding.set(false);
            }
            if (bmp != null && gen == mSessionGen.get()) {
                mLastDecodedTimeMs = targetMs;
                putStoryboardFrame(targetMs, bmp);
                saveFrameToDisk(uriSnapshot, targetMs, bmp);
                final Bitmap finalBmp = bmp;
                mMainHandler.post(() -> {
                    if (gen == mSessionGen.get()) {
                        cb.onFrameReady(finalBmp);
                    }
                });
            }
            long newestMs = mPendingTimeMs.get();
            if (gen == mSessionGen.get() && !mRetrieverFailed
                    && Math.abs(newestMs - targetMs) >= 800L) {
                triggerNextDecode();
            }
        });
    }

    private void ensureArchosRetriever(@NonNull Uri uri) {
        if (mArchosFailed || mArchosRetriever != null) {
            return;
        }
        try {
            String scheme = uri.getScheme() != null ? uri.getScheme().toLowerCase(Locale.ROOT) : "";
            IMediaMetadataRetriever r = MediaFactory.createMetadataRetriever(mContext);
            if (scheme.isEmpty() || "file".equals(scheme) || "content".equals(scheme)) {
                r.setDataSource(mContext, uri);
            } else if ("http".equals(scheme) || "https".equals(scheme)) {
                Map<String, String> hdrs = com.archos.mediacenter.video.info.VideoInfoCommonClass
                        .ensureAuthHeadersForHttp(mContext, uri.toString(), null);
                if (hdrs != null && !hdrs.isEmpty()) {
                    r.setDataSource(uri.toString(), hdrs);
                } else {
                    r.setDataSource(uri.toString());
                }
            } else {
                r.setDataSource(uri.toString());
            }
            mArchosRetriever = r;
        } catch (Throwable t) {
            Log.w("SeekFramePreview", "Archos retriever init failed for " + uri + ": " + t.getMessage());
            mArchosFailed = true;
            releaseArchosOnly();
        }
    }

    @Nullable
    private Bitmap decodeFrameInternal(@NonNull Uri uri, long timeMs) {
        Bitmap raw = null;
        String scheme = uri.getScheme() != null ? uri.getScheme().toLowerCase(Locale.ROOT) : "";

        // 1. Primary: Archos native FFmpeg-based IMediaMetadataRetriever (supports webdav://, smb://, mkv, hevc, etc.)
        ensureArchosRetriever(uri);
        if (!mArchosFailed && mArchosRetriever != null) {
            try {
                raw = mArchosRetriever.getFrameAtTime(timeMs * 1000L, IMediaMetadataRetriever.OPTION_CLOSEST_SYNC);
                Log.i("SeekFramePreview", "Archos getFrameAtTime pos=" + timeMs + "ms -> "
                        + (raw != null ? (raw.getWidth() + "x" + raw.getHeight()) : "null"));
            } catch (Throwable t) {
                Log.w("SeekFramePreview", "Archos decode failed for " + uri + ": " + t.getMessage());
                mArchosFailed = true;
                releaseArchosOnly();
            }
        }

        // 2. Fallback: Android framework MediaMetadataRetriever (only when Archos FFmpeg retriever failed to open)
        if (raw == null && mArchosFailed) {
            try {
                if (mAndroidRetriever == null) {
                    MediaMetadataRetriever r = new MediaMetadataRetriever();
                    if (scheme.isEmpty() || "file".equals(scheme) || "content".equals(scheme)) {
                        r.setDataSource(mContext, uri);
                    } else if ("http".equals(scheme) || "https".equals(scheme)
                            || "webdav".equals(scheme) || "webdavs".equals(scheme)
                            || "dav".equals(scheme) || "davs".equals(scheme)) {
                        String httpScheme = (scheme.endsWith("s")) ? "https" : "http";
                        Map<String, String> headers = new HashMap<>();
                        String userInfo = uri.getUserInfo();
                        if (userInfo != null && !userInfo.isEmpty()) {
                            String encoded = Base64.encodeToString(userInfo.getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP);
                            headers.put("Authorization", "Basic " + encoded);
                        }
                        Uri.Builder clean = uri.buildUpon().scheme(httpScheme);
                        if (uri.getPort() > 0 && uri.getHost() != null) {
                            clean.encodedAuthority(uri.getHost() + ":" + uri.getPort());
                        } else if (uri.getHost() != null) {
                            clean.encodedAuthority(uri.getHost());
                        }
                        r.setDataSource(clean.build().toString(), headers);
                    } else {
                        mRetrieverFailed = true;
                        return null;
                    }
                    mAndroidRetriever = r;
                }
                raw = mAndroidRetriever.getFrameAtTime(timeMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
                Log.i("SeekFramePreview", "Android getFrameAtTime pos=" + timeMs + "ms -> "
                        + (raw != null ? (raw.getWidth() + "x" + raw.getHeight()) : "null"));
            } catch (Throwable t) {
                Log.w("SeekFramePreview", "Android retriever failed for " + uri + " at " + timeMs + "ms: " + t.getMessage());
                mRetrieverFailed = true;
                releaseAndroidOnly();
                return null;
            }
        }

        if (raw == null) {
            return null;
        }
        int maxW = 320;
        if (raw.getWidth() > maxW) {
            int targetH = Math.max(1, (int) ((long) raw.getHeight() * maxW / raw.getWidth()));
            Bitmap scaled = Bitmap.createScaledBitmap(raw, maxW, targetH, true);
            if (scaled != raw) {
                raw.recycle();
            }
            return scaled;
        }
        return raw;
    }

    private void ensureFallbackPreviewCard(@NonNull View root) {
        if (!(root instanceof RelativeLayout)) {
            return;
        }
        float d = mContext.getResources().getDisplayMetrics().density;
        CardView card = new CardView(mContext);
        card.setCardBackgroundColor(0xEE111318);
        card.setRadius(10f * d);
        card.setCardElevation(8f * d);
        card.setVisibility(View.GONE);

        FrameLayout inner = new FrameLayout(mContext);
        ImageView img = new ImageView(mContext);
        img.setScaleType(ImageView.ScaleType.CENTER_CROP);
        inner.addView(img, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        View scrim = new View(mContext);
        scrim.setBackgroundColor(0x88000000);
        FrameLayout.LayoutParams scrimLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, (int) (30 * d));
        scrimLp.gravity = Gravity.BOTTOM;
        inner.addView(scrim, scrimLp);

        TextView tv = new TextView(mContext);
        tv.setTextColor(0xFFFFFFFF);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        FrameLayout.LayoutParams tvLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        tvLp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        tvLp.bottomMargin = (int) (4 * d);
        inner.addView(tv, tvLp);

        card.addView(inner, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        RelativeLayout.LayoutParams lp = new RelativeLayout.LayoutParams((int) (160 * d), (int) (90 * d));
        lp.addRule(RelativeLayout.ALIGN_PARENT_BOTTOM);
        lp.addRule(RelativeLayout.ALIGN_PARENT_START);
        lp.setMarginStart((int) (36 * d));
        lp.bottomMargin = (int) (82 * d);
        ((RelativeLayout) root).addView(card, lp);

        mPreviewCard = card;
        mPreviewImage = img;
        mPreviewTime = tv;
    }

    @NonNull
    private GradientDrawable createSeekThumbDrawable(@NonNull Context ctx) {
        float density = ctx.getResources().getDisplayMetrics().density;
        int size = (int) (18 * density);
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.OVAL);
        gd.setSize(size, size);
        gd.setBounds(0, 0, size, size);
        gd.setColor(0xFFFFFFFF);
        gd.setStroke((int) (2 * density), 0x66000000);
        return gd;
    }

    private void resetRetrieverForUri(@NonNull Uri uri) {
        cancelPendingWarmup();
        mMainHandler.removeCallbacks(mDebouncedDecodeRunnable);
        mActiveUri = uri;
        mActiveDurationMs = 0L;
        mArchosFailed = false;
        mRetrieverFailed = false;
        mLastDecodedTimeMs = -10000L;
        synchronized (mStoryboard) {
            mStoryboard.clear();
        }
        mSessionGen.incrementAndGet();
        mExecutor.execute(this::releaseRetrieverOnly);
    }

    @Nullable
    private File getCacheDirForUri(@NonNull Uri uri) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(uri.toString().getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                hex.append(String.format(Locale.US, "%02x", b));
            }
            File base = new File(mContext.getCacheDir(), DISK_CACHE_DIR);
            File dir = new File(base, hex.toString());
            if (!dir.exists() && !dir.mkdirs()) {
                return null;
            }
            return dir;
        } catch (Throwable t) {
            return null;
        }
    }

    private void loadDiskCache(@NonNull Uri uri, long gen) {
        File dir = getCacheDirForUri(uri);
        if (dir == null || !dir.isDirectory()) return;
        File[] files = dir.listFiles((d, name) -> name.endsWith(".jpg"));
        if (files == null || files.length == 0) return;
        //noinspection ResultOfMethodCallIgnored
        dir.setLastModified(System.currentTimeMillis());
        int loaded = 0;
        for (File f : files) {
            if (gen != mSessionGen.get() || loaded >= MAX_STORYBOARD_FRAMES) break;
            String name = f.getName();
            try {
                long timeMs = Long.parseLong(name.substring(0, name.length() - 4));
                Bitmap bmp = BitmapFactory.decodeFile(f.getAbsolutePath());
                if (bmp != null && gen == mSessionGen.get()) {
                    putStoryboardFrame(timeMs, bmp);
                    loaded++;
                }
            } catch (Throwable ignored) {
            }
        }
    }

    private void saveFrameToDisk(@NonNull Uri uri, long timeMs, @NonNull Bitmap bmp) {
        if (bmp.isRecycled()) return;
        File dir = getCacheDirForUri(uri);
        if (dir == null) return;
        File outFile = new File(dir, timeMs + ".jpg");
        if (outFile.exists()) return;
        try (FileOutputStream fos = new FileOutputStream(outFile)) {
            bmp.compress(Bitmap.CompressFormat.JPEG, 82, fos);
            fos.flush();
            pruneDiskCacheIfNeeded();
        } catch (Throwable ignored) {
        }
    }

    private void pruneDiskCacheIfNeeded() {
        File base = new File(mContext.getCacheDir(), DISK_CACHE_DIR);
        File[] dirs = base.listFiles(File::isDirectory);
        if (dirs == null || dirs.length <= MAX_CACHE_VIDEOS) return;
        Arrays.sort(dirs, Comparator.comparingLong(File::lastModified));
        int toRemove = dirs.length - MAX_CACHE_VIDEOS;
        for (int i = 0; i < toRemove; i++) {
            deleteDirRecursive(dirs[i]);
        }
    }

    private static void deleteDirRecursive(File f) {
        if (f == null || !f.exists()) return;
        if (f.isDirectory()) {
            File[] children = f.listFiles();
            if (children != null) {
                for (File c : children) deleteDirRecursive(c);
            }
        }
        //noinspection ResultOfMethodCallIgnored
        f.delete();
    }

    private void releaseArchosOnly() {
        if (mArchosRetriever != null) {
            try {
                mArchosRetriever.release();
            } catch (Throwable ignored) {
            }
            mArchosRetriever = null;
        }
    }

    private void releaseAndroidOnly() {
        if (mAndroidRetriever != null) {
            try {
                mAndroidRetriever.release();
            } catch (Throwable ignored) {
            }
            mAndroidRetriever = null;
        }
    }

    private void releaseRetrieverOnly() {
        releaseArchosOnly();
        releaseAndroidOnly();
    }

    public void release() {
        mSessionGen.incrementAndGet();
        synchronized (mStoryboard) {
            mStoryboard.clear();
        }
        mMainHandler.removeCallbacksAndMessages(null);
        mExecutor.execute(this::releaseRetrieverOnly);
    }
}
