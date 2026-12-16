package com.archos.mediacenter.video.player;

import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.archos.mediacenter.video.R;
import com.archos.mediacenter.video.utils.ThemeManager;

import java.util.Locale;

/**
 * Non-blocking floating glassmorphic bar for VLC-style two-tap subtitle sync:
 * 1) Tap "Heard Voice" when you hear dialogue
 * 2) Tap "Saw Subtitle" when you see the matching subtitle (in either order)
 * Automatically computes and applies the exact subtitle delay while the video keeps playing.
 */
public class LucentSubtitleSyncBar {

    private static final int OVERLAY_TAG = 0x53594E43; // "SYNC"
    private static final int ACCENT_COLOR = Color.parseColor("#7C5CFC");
    private static final int SUCCESS_COLOR = Color.parseColor("#22C55E");
    private static final int MAX_DELAY_MS = 60_000;

    public static void show(PlayerActivity activity, Player player) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed() || player == null) {
            return;
        }
        ViewGroup root = activity.findViewById(android.R.id.content);
        if (root == null) return;

        // Remove any existing sync bar first
        hide(activity);

        boolean isDark = ThemeManager.getInstance(activity).isBlackTheme();
        float density = activity.getResources().getDisplayMetrics().density;

        FrameLayout wrapper = new FrameLayout(activity);
        wrapper.setTag(OVERLAY_TAG);
        wrapper.setClickable(false);
        wrapper.setFocusable(false);

        LinearLayout bar = new LinearLayout(activity);
        bar.setOrientation(LinearLayout.VERTICAL);
        bar.setElevation(16f * density);
        bar.setClickable(true);

        GradientDrawable barBg = new GradientDrawable();
        barBg.setCornerRadius(18f * density);
        barBg.setColor(isDark ? Color.parseColor("#E614161D") : Color.parseColor("#F2FFFFFF"));
        barBg.setStroke((int) (1f * density), isDark ? Color.parseColor("#2EFFFFFF") : Color.parseColor("#1F000000"));
        bar.setBackground(barBg);

        int padH = dp(density, 14);
        int padV = dp(density, 10);
        bar.setPadding(padH, padV, padH, padV);

        int textPrimary = isDark ? Color.WHITE : Color.parseColor("#111318");
        int textSecondary = isDark ? Color.parseColor("#B3FFFFFF") : Color.parseColor("#667085");

        // --- Top row: Title + Delay badge + Reset + Close ---
        LinearLayout topRow = new LinearLayout(activity);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView tvTitle = new TextView(activity);
        tvTitle.setText("Sync Subtitles");
        tvTitle.setTextColor(textPrimary);
        tvTitle.setTextSize(14f);
        tvTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        topRow.addView(tvTitle);

        TextView tvDelay = new TextView(activity);
        tvDelay.setTextSize(12f);
        tvDelay.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tvDelay.setPadding(dp(density, 8), dp(density, 2), dp(density, 8), dp(density, 2));
        LinearLayout.LayoutParams delayLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        delayLp.setMarginStart(dp(density, 8));
        tvDelay.setLayoutParams(delayLp);
        GradientDrawable delayBg = new GradientDrawable();
        delayBg.setCornerRadius(10f * density);
        delayBg.setColor(Color.parseColor("#2E7C5CFC"));
        tvDelay.setBackground(delayBg);
        tvDelay.setTextColor(isDark ? Color.parseColor("#D4C8FF") : ACCENT_COLOR);
        updateDelayBadge(tvDelay, activity.getSubtitleDelayMs());
        topRow.addView(tvDelay);

        View spacer = new View(activity);
        topRow.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));

        TextView btnReset = createSmallPill(activity, density, "Reset", isDark, textSecondary);
        LinearLayout.LayoutParams resetLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(density, 28));
        resetLp.setMarginEnd(dp(density, 6));
        btnReset.setLayoutParams(resetLp);
        topRow.addView(btnReset);

        ImageButton btnClose = new ImageButton(activity);
        btnClose.setImageResource(R.drawable.ic_player_close);
        btnClose.setBackgroundResource(R.drawable.player_hud_circle);
        btnClose.setColorFilter(textPrimary);
        int closePad = dp(density, 6);
        btnClose.setPadding(closePad, closePad, closePad, closePad);
        btnClose.setScaleType(ImageButton.ScaleType.FIT_CENTER);
        btnClose.setLayoutParams(new LinearLayout.LayoutParams(dp(density, 28), dp(density, 28)));
        btnClose.setOnClickListener(v -> hide(activity));
        topRow.addView(btnClose);

        bar.addView(topRow);

        // --- Hint text ---
        TextView tvHint = new TextView(activity);
        tvHint.setText("Tap both buttons as you hear the voice and see the matching subtitle");
        tvHint.setTextColor(textSecondary);
        tvHint.setTextSize(11f);
        LinearLayout.LayoutParams hintLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hintLp.topMargin = dp(density, 3);
        hintLp.bottomMargin = dp(density, 8);
        tvHint.setLayoutParams(hintLp);
        bar.addView(tvHint);

        // --- Action row: [Heard Voice] [Saw Subtitle] [-0.2s] [+0.2s] ---
        LinearLayout actionRow = new LinearLayout(activity);
        actionRow.setOrientation(LinearLayout.HORIZONTAL);
        actionRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView btnVoice = createActionPill(activity, density, "Heard Voice", isDark, false);
        LinearLayout.LayoutParams voiceLp = new LinearLayout.LayoutParams(0, dp(density, 36), 1f);
        voiceLp.setMarginEnd(dp(density, 6));
        btnVoice.setLayoutParams(voiceLp);
        actionRow.addView(btnVoice);

        TextView btnSub = createActionPill(activity, density, "Saw Subtitle", isDark, false);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(0, dp(density, 36), 1f);
        subLp.setMarginEnd(dp(density, 6));
        btnSub.setLayoutParams(subLp);
        actionRow.addView(btnSub);

        TextView btnMinus = createSmallPill(activity, density, "-0.2s", isDark, textPrimary);
        LinearLayout.LayoutParams minusLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(density, 36));
        minusLp.setMarginEnd(dp(density, 4));
        btnMinus.setLayoutParams(minusLp);
        actionRow.addView(btnMinus);

        TextView btnPlus = createSmallPill(activity, density, "+0.2s", isDark, textPrimary);
        btnPlus.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(density, 36)));
        actionRow.addView(btnPlus);

        bar.addView(actionRow);

        // State for two-tap sync
        final int[] voicePos = new int[]{ -1 };
        final int[] subPos = new int[]{ -1 };

        Runnable tryApplySync = () -> {
            if (voicePos[0] >= 0 && subPos[0] >= 0) {
                int currentDelay = activity.getSubtitleDelayMs();
                int delta = voicePos[0] - subPos[0];
                int newDelay = Math.max(-MAX_DELAY_MS, Math.min(MAX_DELAY_MS, currentDelay + delta));
                activity.setSubtitleDelayMs(newDelay);
                updateDelayBadge(tvDelay, newDelay);
                tvHint.setText(String.format(Locale.US, "Synced (%+.1fs). Tap either button to re-sync.", newDelay / 1000f));
                Toast.makeText(activity, String.format(Locale.US, "Subtitle delay: %+.1fs", newDelay / 1000f), Toast.LENGTH_SHORT).show();
            }
        };

        btnVoice.setOnClickListener(v -> {
            if (voicePos[0] >= 0 && subPos[0] >= 0) {
                // Start a fresh sync pair
                subPos[0] = -1;
                styleActionPill(btnSub, density, "Saw Subtitle", isDark, false);
            }
            int pos = Math.max(0, player.getCurrentPosition());
            voicePos[0] = pos;
            styleActionPill(btnVoice, density, "✓ Voice " + formatSec(pos), isDark, true);
            if (subPos[0] < 0) {
                tvHint.setText("Voice marked. Now tap \"Saw Subtitle\" when the line appears.");
            }
            tryApplySync.run();
        });

        btnSub.setOnClickListener(v -> {
            if (voicePos[0] >= 0 && subPos[0] >= 0) {
                // Start a fresh sync pair
                voicePos[0] = -1;
                styleActionPill(btnVoice, density, "Heard Voice", isDark, false);
            }
            int pos = Math.max(0, player.getCurrentPosition());
            subPos[0] = pos;
            styleActionPill(btnSub, density, "✓ Sub " + formatSec(pos), isDark, true);
            if (voicePos[0] < 0) {
                tvHint.setText("Subtitle marked. Now tap \"Heard Voice\" when you hear the line.");
            }
            tryApplySync.run();
        });

        btnMinus.setOnClickListener(v -> {
            int next = Math.max(-MAX_DELAY_MS, activity.getSubtitleDelayMs() - 200);
            activity.setSubtitleDelayMs(next);
            updateDelayBadge(tvDelay, next);
        });

        btnPlus.setOnClickListener(v -> {
            int next = Math.min(MAX_DELAY_MS, activity.getSubtitleDelayMs() + 200);
            activity.setSubtitleDelayMs(next);
            updateDelayBadge(tvDelay, next);
        });

        btnReset.setOnClickListener(v -> {
            voicePos[0] = -1;
            subPos[0] = -1;
            styleActionPill(btnVoice, density, "Heard Voice", isDark, false);
            styleActionPill(btnSub, density, "Saw Subtitle", isDark, false);
            activity.setSubtitleDelayMs(0);
            updateDelayBadge(tvDelay, 0);
            tvHint.setText("Delay reset to 0.0s. Tap both buttons to sync.");
        });

        FrameLayout.LayoutParams barLp = new FrameLayout.LayoutParams(
                dp(density, 440), ViewGroup.LayoutParams.WRAP_CONTENT);
        barLp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        barLp.topMargin = dp(density, 14);
        int screenW = activity.getResources().getDisplayMetrics().widthPixels;
        if (screenW > 0) {
            barLp.width = (int) Math.min(screenW * 0.88f, 460 * density);
        }
        wrapper.addView(bar, barLp);

        root.addView(wrapper, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    public static void hide(PlayerActivity activity) {
        if (activity == null) return;
        ViewGroup root = activity.findViewById(android.R.id.content);
        if (root == null) return;
        for (int i = root.getChildCount() - 1; i >= 0; i--) {
            View child = root.getChildAt(i);
            if (Integer.valueOf(OVERLAY_TAG).equals(child.getTag())) {
                root.removeViewAt(i);
            }
        }
    }

    private static void updateDelayBadge(TextView tv, int delayMs) {
        tv.setText(String.format(Locale.US, "%+.1fs", delayMs / 1000f));
    }

    private static String formatSec(int ms) {
        int totalSec = ms / 1000;
        int m = totalSec / 60;
        int s = totalSec % 60;
        int tenths = (ms % 1000) / 100;
        return String.format(Locale.US, "%02d:%02d.%d", m, s, tenths);
    }

    private static TextView createActionPill(PlayerActivity activity, float density, String text,
                                             boolean isDark, boolean active) {
        TextView tv = new TextView(activity);
        tv.setGravity(Gravity.CENTER);
        tv.setTextSize(12f);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tv.setSingleLine(true);
        tv.setClickable(true);
        tv.setFocusable(true);
        styleActionPill(tv, density, text, isDark, active);
        return tv;
    }

    private static void styleActionPill(TextView tv, float density, String text, boolean isDark, boolean active) {
        tv.setText(text);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(12f * density);
        if (active) {
            bg.setColor(Color.parseColor("#3322C55E"));
            bg.setStroke((int) (1f * density), SUCCESS_COLOR);
            tv.setTextColor(isDark ? Color.parseColor("#86EFAC") : Color.parseColor("#15803D"));
        } else {
            bg.setColor(ACCENT_COLOR);
            tv.setTextColor(Color.WHITE);
        }
        tv.setBackground(new RippleDrawable(ColorStateList.valueOf(Color.parseColor("#40FFFFFF")), bg, null));
    }

    private static TextView createSmallPill(PlayerActivity activity, float density, String text,
                                            boolean isDark, int textColor) {
        TextView tv = new TextView(activity);
        tv.setText(text);
        tv.setGravity(Gravity.CENTER);
        tv.setTextSize(11f);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tv.setTextColor(textColor);
        tv.setPadding(dp(density, 10), 0, dp(density, 10), 0);
        tv.setClickable(true);
        tv.setFocusable(true);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(10f * density);
        bg.setColor(isDark ? Color.parseColor("#1AFFFFFF") : Color.parseColor("#12000000"));
        tv.setBackground(new RippleDrawable(ColorStateList.valueOf(Color.parseColor("#337C5CFC")), bg, null));
        return tv;
    }

    private static int dp(float density, int dp) {
        return Math.round(dp * density);
    }
}
