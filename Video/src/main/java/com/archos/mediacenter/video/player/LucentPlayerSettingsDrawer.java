package com.archos.mediacenter.video.player;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.ShapeDrawable;
import android.graphics.drawable.shapes.RoundRectShape;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.Interpolator;
import android.view.animation.PathInterpolator;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.widget.SwitchCompat;
import androidx.preference.PreferenceManager;

import com.archos.mediacenter.video.R;
import com.archos.mediacenter.video.info.VideoInfoActivityFragment;
import com.archos.mediacenter.video.ui.LiquidGlassFrameLayout;
import com.archos.mediacenter.video.ui.LiquidGlassLinearLayout;
import com.archos.mediacenter.video.utils.ThemeManager;
import com.archos.mediacenter.video.utils.VideoMetadata;

import java.util.Locale;

/**
 * Modern floating Glassmorphic Settings Popover (matching iOS / Infuse design).
 * Adapts to active App Theme (Dark Glass / Light Glass).
 *
 * Primary Menu:
 * 1. Volume Boost (100% to 500%) >
 * 2. Playback Speed >
 * 3. [Current Audio Track, e.g. English - AAC 5.1] >
 * 4. [Current Subtitle, e.g. English / Off] >
 * 5. Advanced Options > (Opens centered glass modal popup)
 */
public class LucentPlayerSettingsDrawer {

    public static boolean isOpen(View rootView) {
        if (rootView == null)
            return false;
        View drawerRoot = rootView.findViewById(R.id.lucent_settings_drawer_root);
        return drawerRoot != null && drawerRoot.getVisibility() == View.VISIBLE;
    }

    public static void show(View rootView, PlayerActivity activity, Player player) {
        if (rootView == null || activity == null || activity.isFinishing())
            return;

        View drawerRoot = rootView.findViewById(R.id.lucent_settings_drawer_root);
        View scrim = rootView.findViewById(R.id.lucent_settings_scrim);
        View panel = rootView.findViewById(R.id.lucent_settings_panel);

        View mainMenu = rootView.findViewById(R.id.settings_main_menu);
        View subSpeed = rootView.findViewById(R.id.sub_view_speed);
        View subAudio = rootView.findViewById(R.id.sub_view_audio);
        View subSubtitles = rootView.findViewById(R.id.sub_view_subtitles);
        View subVolumeBoost = rootView.findViewById(R.id.sub_view_volume_boost);
        View subAdvanced = rootView.findViewById(R.id.sub_view_advanced);

        if (drawerRoot == null || panel == null || mainMenu == null)
            return;

        // Cancel previous animations and clear persistent listeners (fixing re-open instant close bug)
        panel.animate().cancel();
        panel.animate().setListener(null);
        if (scrim != null) {
            scrim.animate().cancel();
            scrim.animate().setListener(null);
        }

        // Consume clicks on panel so they don't fall through to scrim
        panel.setOnClickListener(v -> {});

        boolean isDark = ThemeManager.getInstance(activity).isBlackTheme();
        applyCardTheme(rootView, isDark);

        // Reset to Main Menu
        mainMenu.setVisibility(View.VISIBLE);
        mainMenu.setAlpha(1f);
        if (subSpeed != null) subSpeed.setVisibility(View.GONE);
        if (subAudio != null) subAudio.setVisibility(View.GONE);
        if (subSubtitles != null) subSubtitles.setVisibility(View.GONE);
        if (subVolumeBoost != null) subVolumeBoost.setVisibility(View.GONE);
        if (subAdvanced != null) subAdvanced.setVisibility(View.GONE);

        // Dismiss on scrim click
        if (scrim != null) {
            scrim.setOnClickListener(v -> hide(rootView));
        }

        // Subview navigation helpers
        final View[] allViews = new View[] { mainMenu, subSpeed, subAudio, subSubtitles, subVolumeBoost, subAdvanced };
        Runnable showMainMenu = () -> {
            for (View v : allViews) {
                if (v != null)
                    v.setVisibility(v == mainMenu ? View.VISIBLE : View.GONE);
            }
        };

        // Wire Back buttons on all subviews
        View btnBackSpeed = rootView.findViewById(R.id.btn_back_speed);
        if (btnBackSpeed != null) btnBackSpeed.setOnClickListener(v -> showMainMenu.run());

        View btnBackAudio = rootView.findViewById(R.id.btn_back_audio);
        if (btnBackAudio != null) btnBackAudio.setOnClickListener(v -> showMainMenu.run());

        View btnBackSubs = rootView.findViewById(R.id.btn_back_subtitles);
        if (btnBackSubs != null) btnBackSubs.setOnClickListener(v -> showMainMenu.run());

        View btnBackVol = rootView.findViewById(R.id.btn_back_volume_boost);
        if (btnBackVol != null) btnBackVol.setOnClickListener(v -> showMainMenu.run());

        View btnBackAdv = rootView.findViewById(R.id.btn_back_advanced);
        if (btnBackAdv != null) btnBackAdv.setOnClickListener(v -> showMainMenu.run());

        // -------------------------------------------------------------
        // 1. VOLUME BOOST (100% to 500% selection)
        // -------------------------------------------------------------
        View rowVolume = rootView.findViewById(R.id.row_setting_volume_boost);
        TextView tvVolumeLabel = rootView.findViewById(R.id.tv_setting_volume_label);

        updateVolumeBoostSummary(tvVolumeLabel, activity);

        if (rowVolume != null) {
            rowVolume.setOnClickListener(v -> {
                populateVolumeBoostOptions(rootView, activity, tvVolumeLabel, isDark, showMainMenu);
                for (View sv : allViews) {
                    if (sv != null)
                        sv.setVisibility(sv == subVolumeBoost ? View.VISIBLE : View.GONE);
                }
            });
        }

        // -------------------------------------------------------------
        // 2. PLAYBACK SPEED
        // -------------------------------------------------------------
        View rowSpeed = rootView.findViewById(R.id.row_setting_speed);
        TextView tvSpeedLabel = rootView.findViewById(R.id.tv_setting_speed_label);

        updateSpeedSummary(tvSpeedLabel);

        if (rowSpeed != null) {
            rowSpeed.setOnClickListener(v -> {
                populateSpeedOptions(rootView, activity, tvSpeedLabel, isDark, showMainMenu);
                for (View sv : allViews) {
                    if (sv != null)
                        sv.setVisibility(sv == subSpeed ? View.VISIBLE : View.GONE);
                }
            });
        }

        // -------------------------------------------------------------
        // 3. AUDIO TRACKS
        // -------------------------------------------------------------
        View rowAudio = rootView.findViewById(R.id.row_setting_audio);
        TextView tvAudioLabel = rootView.findViewById(R.id.tv_setting_audio_label);

        updateAudioSummary(tvAudioLabel, activity, player);

        if (rowAudio != null) {
            rowAudio.setOnClickListener(v -> {
                populateAudioTracks(rootView, activity, player, tvAudioLabel, isDark, showMainMenu);
                for (View sv : allViews) {
                    if (sv != null)
                        sv.setVisibility(sv == subAudio ? View.VISIBLE : View.GONE);
                }
            });
        }

        // -------------------------------------------------------------
        // 4. SUBTITLES
        // -------------------------------------------------------------
        View rowSubtitles = rootView.findViewById(R.id.row_setting_subtitles);
        TextView tvSubtitlesLabel = rootView.findViewById(R.id.tv_setting_subtitles_label);

        updateSubtitleSummary(tvSubtitlesLabel, activity, player);

        if (rowSubtitles != null) {
            rowSubtitles.setOnClickListener(v -> {
                populateSubtitleTracks(rootView, activity, player, tvSubtitlesLabel, isDark, showMainMenu);
                for (View sv : allViews) {
                    if (sv != null)
                        sv.setVisibility(sv == subSubtitles ? View.VISIBLE : View.GONE);
                }
            });
        }

        // -------------------------------------------------------------
        // 5. LOCK SCREEN
        // -------------------------------------------------------------
        View rowLock = rootView.findViewById(R.id.row_setting_lock);
        if (rowLock != null) {
            rowLock.setOnClickListener(v -> {
                hide(rootView);
                activity.lockScreen();
            });
        }

        // -------------------------------------------------------------
        // 6. ADVANCED OPTIONS (Open as Glass Modal Popup)
        // -------------------------------------------------------------
        View rowAdvanced = rootView.findViewById(R.id.row_setting_advanced);
        if (rowAdvanced != null) {
            rowAdvanced.setOnClickListener(v -> {
                hide(rootView);
                showAdvancedPopup(activity, player);
            });
        }

        // Popover presentation animation matching LiquidGlassMenu
        if (panel instanceof LiquidGlassFrameLayout) {
            ((LiquidGlassFrameLayout) panel).setBehindView(activity.getWindow().getDecorView());
        }

        drawerRoot.setVisibility(View.VISIBLE);
        panel.setAlpha(0f);
        panel.setScaleX(0.88f);
        panel.setScaleY(0.88f);

        Interpolator popInterpolator;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            popInterpolator = new PathInterpolator(0.2f, 0f, 0f, 1f);
        } else {
            popInterpolator = new DecelerateInterpolator(1.8f);
        }

        panel.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(220)
                .setInterpolator(popInterpolator)
                .start();

        if (scrim != null) {
            scrim.setAlpha(0f);
            scrim.animate().alpha(1f).setDuration(220).start();
        }
    }

    public static void hide(View rootView) {
        if (rootView == null)
            return;
        View drawerRoot = rootView.findViewById(R.id.lucent_settings_drawer_root);
        View panel = rootView.findViewById(R.id.lucent_settings_panel);
        View scrim = rootView.findViewById(R.id.lucent_settings_scrim);

        if (drawerRoot == null || panel == null || drawerRoot.getVisibility() != View.VISIBLE)
            return;

        panel.animate().cancel();
        panel.animate().setListener(null);
        if (scrim != null) {
            scrim.animate().cancel();
            scrim.animate().setListener(null);
        }

        panel.animate()
                .alpha(0f)
                .scaleX(0.88f)
                .scaleY(0.88f)
                .setDuration(160)
                .setInterpolator(new AccelerateInterpolator(1.5f))
                .setListener(new AnimatorListenerAdapter() {
                    @Override
                    public void onAnimationEnd(Animator animation) {
                        drawerRoot.setVisibility(View.GONE);
                        panel.animate().setListener(null);
                    }
                })
                .start();

        if (scrim != null) {
            scrim.animate().alpha(0f).setDuration(160).start();
        }
    }

    private static void applyCardTheme(View rootView, boolean isDark) {
        View panel = rootView.findViewById(R.id.lucent_settings_panel);
        View scrim = rootView.findViewById(R.id.lucent_settings_scrim);
        float density = rootView.getContext().getResources().getDisplayMetrics().density;

        if (panel instanceof LiquidGlassFrameLayout) {
            LiquidGlassFrameLayout glassPanel = (LiquidGlassFrameLayout) panel;
            glassPanel.setGlassCornerRadius(18f * density);
            glassPanel.setGlassBorderWidth(1.2f * density);
            glassPanel.setGlassBlurLevel(1.2f);
            glassPanel.setGlassBackgroundOpacity(isDark ? 0.16f : 0.60f);
            glassPanel.setGlassSpecularOpacity(0.65f);
            glassPanel.setGlassPrismEffect(true);
            glassPanel.setElevation(16f * density);
            glassPanel.setBackground(null);
        } else if (panel != null) {
            panel.setBackgroundResource(isDark ? R.drawable.player_settings_card_thick_glass : R.drawable.player_settings_card_glass_light);
        }

        if (scrim != null) {
            scrim.setBackgroundColor(isDark ? Color.parseColor("#40000000") : Color.parseColor("#26000000"));
        }

        int primaryText = isDark ? Color.WHITE : Color.parseColor("#111318");
        int secondaryText = isDark ? Color.parseColor("#80FFFFFF") : Color.parseColor("#8E8E93");
        int iconColor = isDark ? Color.WHITE : Color.parseColor("#222630");

        // Hairline Dividers matching LiquidGlassMenu
        int dividerColor = isDark ? Color.argb(28, 255, 255, 255) : Color.argb(20, 0, 0, 0);
        int[] dividerIds = new int[] {
            R.id.div_setting_1,
            R.id.div_setting_2,
            R.id.div_setting_3,
            R.id.div_setting_4,
            R.id.div_setting_5
        };
        for (int id : dividerIds) {
            View d = rootView.findViewById(id);
            if (d != null) {
                d.setBackgroundColor(dividerColor);
            }
        }

        int[] rowIds = new int[] {
            R.id.row_setting_volume_boost,
            R.id.row_setting_speed,
            R.id.row_setting_audio,
            R.id.row_setting_subtitles,
            R.id.row_setting_lock,
            R.id.row_setting_advanced
        };
        for (int id : rowIds) {
            ViewGroup row = rootView.findViewById(id);
            if (row != null) {
                row.setBackground(createItemRippleDrawable(density, isDark));
                for (int i = 0; i < row.getChildCount(); i++) {
                    View child = row.getChildAt(i);
                    if (child instanceof ImageView) {
                        if (i == row.getChildCount() - 1 && id != R.id.row_setting_lock) {
                            ((ImageView) child).setColorFilter(secondaryText);
                        } else {
                            ((ImageView) child).setColorFilter(iconColor);
                        }
                    } else if (child instanceof TextView) {
                        ((TextView) child).setTextColor(primaryText);
                        ((TextView) child).setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
                    }
                }
            }
        }

        // Subview back header buttons
        int[] backBtnIds = new int[] {
            R.id.btn_back_speed,
            R.id.btn_back_audio,
            R.id.btn_back_subtitles,
            R.id.btn_back_volume_boost,
            R.id.btn_back_advanced
        };
        for (int id : backBtnIds) {
            ViewGroup header = rootView.findViewById(id);
            if (header != null) {
                header.setBackground(createItemRippleDrawable(density, isDark));
                for (int i = 0; i < header.getChildCount(); i++) {
                    View child = header.getChildAt(i);
                    if (child instanceof ImageView) {
                        ((ImageView) child).setColorFilter(iconColor);
                    } else if (child instanceof TextView) {
                        ((TextView) child).setTextColor(primaryText);
                        ((TextView) child).setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                    }
                }
            }
        }
    }

    private static void updateVolumeBoostSummary(TextView tvVolumeLabel, PlayerActivity activity) {
        if (tvVolumeLabel == null || activity == null) return;
        int boost = activity.getVolumeBoost();
        tvVolumeLabel.setText(boost <= 100 ? "Volume Boost" : String.format(Locale.US, "Volume Boost (%d%%)", boost));
    }

    private static void updateSpeedSummary(TextView tvSpeedLabel) {
        if (tvSpeedLabel == null) return;
        float currentSpeed = 1.0f;
        if (PlayerService.sPlayerService != null) {
            currentSpeed = PlayerService.sPlayerService.getAudioSpeed();
        }
        tvSpeedLabel.setText(currentSpeed == 1.0f ? "Playback Speed"
                : String.format(Locale.US, "Playback Speed (%.2fx)", currentSpeed));
    }

    private static void updateAudioSummary(TextView tvAudioLabel, PlayerActivity activity, Player player) {
        if (tvAudioLabel == null || activity == null) return;
        VideoMetadata vMeta = (player != null) ? player.getVideoMetadata() : null;
        int currentAudioTrack = activity.getSelectedAudioTrack();
        if (vMeta != null && vMeta.getAudioTrackNb() > 0 && currentAudioTrack >= 0 && currentAudioTrack < vMeta.getAudioTrackNb()) {
            VideoMetadata.AudioTrack track = vMeta.getAudioTrack(currentAudioTrack);
            String rawLang = track != null ? track.language : "";
            String rawName = track != null ? track.name : "";
            String cleanLabel = VideoInfoActivityFragment.getCleanLanguageLabel(rawLang, rawName);
            StringBuilder sb = new StringBuilder(cleanLabel);
            if (track != null && track.format != null && !track.format.isEmpty()) {
                sb.append(" - ").append(track.format);
            }
            tvAudioLabel.setText(sb.toString());
        } else {
            tvAudioLabel.setText("Audio");
        }
    }

    private static void updateSubtitleSummary(TextView tvSubtitlesLabel, PlayerActivity activity, Player player) {
        if (tvSubtitlesLabel == null || activity == null) return;
        VideoMetadata vMeta = (player != null) ? player.getVideoMetadata() : null;
        int currentSubTrack = activity.getSelectedSubtitleTrack();
        if (currentSubTrack == -1) {
            tvSubtitlesLabel.setText("Off");
        } else if (vMeta != null && currentSubTrack >= 0 && currentSubTrack < vMeta.getSubtitleTrackNb()) {
            VideoMetadata.SubtitleTrack track = vMeta.getSubtitleTrack(currentSubTrack);
            String rawLang = track != null ? track.language : "";
            String rawName = track != null ? track.name : "";
            tvSubtitlesLabel.setText(VideoInfoActivityFragment.getCleanLanguageLabel(rawLang, rawName));
        } else {
            tvSubtitlesLabel.setText("Subtitles");
        }
    }

    private static void populateVolumeBoostOptions(View rootView, PlayerActivity activity,
                                                   TextView tvVolumeLabel, boolean isDark, Runnable showMainMenu) {
        LinearLayout volContainer = rootView.findViewById(R.id.container_volume_boost_options);
        if (volContainer == null || activity == null) return;
        volContainer.removeAllViews();

        int currentBoost = activity.getVolumeBoost();
        int[] boostVals = new int[] { 100, 150, 200, 300, 500 };
        String[] boostLabels = new String[] { "100% (Normal)", "150%", "200%", "300%", "500%" };

        for (int i = 0; i < boostVals.length; i++) {
            final int boost = boostVals[i];
            final String label = boostLabels[i];
            boolean isSelected = (currentBoost == boost);

            View optRow = createPopoverItemView(activity, label, isSelected, isDark);
            optRow.setOnClickListener(v -> {
                activity.setVolumeBoost(boost);
                if (tvVolumeLabel != null) {
                    tvVolumeLabel.setText(boost <= 100 ? "Volume Boost"
                            : String.format(Locale.US, "Volume Boost (%d%%)", boost));
                }
                showMainMenu.run();
            });
            volContainer.addView(optRow);
        }
    }

    private static void populateAudioTracks(View rootView, PlayerActivity activity, Player player,
                                            TextView tvAudioLabel, boolean isDark, Runnable showMainMenu) {
        LinearLayout audioContainer = rootView.findViewById(R.id.container_sub_audio_tracks);
        if (audioContainer == null || activity == null) return;
        audioContainer.removeAllViews();

        VideoMetadata vMeta = (player != null) ? player.getVideoMetadata() : null;
        int currentAudioTrack = activity.getSelectedAudioTrack();

        if (vMeta != null && vMeta.getAudioTrackNb() > 0) {
            int count = vMeta.getAudioTrackNb();
            for (int i = 0; i < count; i++) {
                final int trackIdx = i;
                VideoMetadata.AudioTrack track = vMeta.getAudioTrack(i);
                String rawLang = track != null ? track.language : "";
                String rawName = track != null ? track.name : "";
                String cleanLabel = VideoInfoActivityFragment.getCleanLanguageLabel(rawLang, rawName);

                StringBuilder sb = new StringBuilder(cleanLabel);
                if (track != null && track.format != null && !track.format.isEmpty()) {
                    sb.append(" - ").append(track.format);
                }
                String fullTrackLabel = sb.toString();

                boolean isSelected = (trackIdx == currentAudioTrack);
                View optRow = createPopoverItemView(activity, fullTrackLabel, isSelected, isDark);
                optRow.setOnClickListener(v -> {
                    activity.setPlayerAudioTrackIndex(trackIdx);
                    if (tvAudioLabel != null) {
                        tvAudioLabel.setText(fullTrackLabel);
                    }
                    showMainMenu.run();
                });
                audioContainer.addView(optRow);
            }
        } else {
            TextView tvNone = new TextView(activity);
            tvNone.setText("Default Audio Track");
            tvNone.setTextColor(isDark ? Color.parseColor("#B3FFFFFF") : Color.parseColor("#8E8E93"));
            tvNone.setPadding(dpToPx(activity, 18), dpToPx(activity, 12), dpToPx(activity, 18), dpToPx(activity, 12));
            audioContainer.addView(tvNone);
        }
    }

    private static void populateSubtitleTracks(View rootView, PlayerActivity activity, Player player,
                                               TextView tvSubtitlesLabel, boolean isDark, Runnable showMainMenu) {
        LinearLayout subContainer = rootView.findViewById(R.id.container_sub_subtitle_tracks);
        if (subContainer == null || activity == null) return;
        subContainer.removeAllViews();

        VideoMetadata vMeta = (player != null) ? player.getVideoMetadata() : null;
        int currentSubTrack = activity.getSelectedSubtitleTrack();

        // Option 1: Off
        boolean isOffSelected = (currentSubTrack == -1);
        View rowOff = createPopoverItemView(activity, "Off", isOffSelected, isDark);
        rowOff.setOnClickListener(v -> {
            activity.setPlayerSubtitleTrackIndex(-1);
            if (tvSubtitlesLabel != null) {
                tvSubtitlesLabel.setText("Off");
            }
            showMainMenu.run();
        });
        subContainer.addView(rowOff);

        // Subtitle tracks from metadata
        if (vMeta != null && vMeta.getSubtitleTrackNb() > 0) {
            int count = vMeta.getSubtitleTrackNb();
            for (int i = 0; i < count; i++) {
                final int trackIdx = i;
                VideoMetadata.SubtitleTrack track = vMeta.getSubtitleTrack(i);
                String rawLang = track != null ? track.language : "";
                String rawName = track != null ? track.name : "";
                String cleanLabel = VideoInfoActivityFragment.getCleanLanguageLabel(rawLang, rawName);

                boolean isSelected = (trackIdx == currentSubTrack);
                View optRow = createPopoverItemView(activity, cleanLabel, isSelected, isDark);
                optRow.setOnClickListener(v -> {
                    activity.setPlayerSubtitleTrackIndex(trackIdx);
                    if (tvSubtitlesLabel != null) {
                        tvSubtitlesLabel.setText(cleanLabel);
                    }
                    showMainMenu.run();
                });
                subContainer.addView(optRow);
            }
        }

        // Option: Download Subtitles... & Sync Subtitles...
        addSubtitleActionRow(activity, subContainer, "Download Subtitles...", isDark, () -> {
            hide(rootView);
            activity.downloadSubtitles();
        });
        addSubtitleActionRow(activity, subContainer, "Sync Subtitles (Voice / Text)...", isDark, () -> {
            hide(rootView);
            LucentSubtitleSyncBar.show(activity, player);
        });
    }

    private static void addSubtitleActionRow(PlayerActivity activity, LinearLayout container,
                                             String label, boolean isDark, Runnable onClick) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        float density = activity.getResources().getDisplayMetrics().density;
        row.setBackground(createItemRippleDrawable(density, isDark));

        int marginH = dpToPx(activity, 6);
        int marginV = dpToPx(activity, 4);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, (int) (42 * density));
        lp.setMargins(marginH, marginV, marginH, marginV);
        row.setLayoutParams(lp);
        row.setPadding(dpToPx(activity, 12), 0, dpToPx(activity, 12), 0);
        row.setClickable(true);
        row.setFocusable(true);

        TextView tv = new TextView(activity);
        tv.setText(label);
        tv.setTextColor(isDark ? Color.WHITE : Color.parseColor("#111318"));
        tv.setTextSize(14f);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        row.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));

        row.setOnClickListener(v -> onClick.run());
        container.addView(row);
    }

    private static void populateSpeedOptions(View rootView, PlayerActivity activity,
                                             TextView tvSpeedLabel, boolean isDark, Runnable showMainMenu) {
        LinearLayout speedContainer = rootView.findViewById(R.id.container_speed_options);
        if (speedContainer == null || activity == null) return;
        speedContainer.removeAllViews();

        float currentSpeed = 1.0f;
        if (PlayerService.sPlayerService != null) {
            currentSpeed = PlayerService.sPlayerService.getAudioSpeed();
        }

        float[] speedVals = new float[] { 0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f };
        String[] speedLabels = new String[] { "0.5x", "0.75x", "1.0x (Normal)", "1.25x", "1.5x", "2.0x" };

        for (int i = 0; i < speedVals.length; i++) {
            final float sp = speedVals[i];
            final String label = speedLabels[i];
            boolean isSelected = Math.abs(currentSpeed - sp) < 0.05f;

            View optRow = createPopoverItemView(activity, label, isSelected, isDark);
            optRow.setOnClickListener(v -> {
                if (PlayerService.sPlayerService != null) {
                    PlayerService.sPlayerService.setAudioSpeed(sp, true);
                }
                if (tvSpeedLabel != null) {
                    tvSpeedLabel.setText(
                            sp == 1.0f ? "Playback Speed" : String.format(Locale.US, "Playback Speed (%.2fx)", sp));
                }
                showMainMenu.run();
            });
            speedContainer.addView(optRow);
        }
    }

    /**
     * Shows Advanced Options in a dedicated Glass Modal Dialog Popup.
     * Adapts theme to Dark Glass or Light Glass matching app/system theme.
     */
    public static void showAdvancedPopup(PlayerActivity activity, Player player) {
        if (activity == null || activity.isFinishing()) return;
        LucentAdvancedSettingsDialog.show(activity, player);
    }

    private static void updateDelayText(TextView tv, int delayMs) {
        if (tv == null)
            return;
        float sec = delayMs / 1000f;
        tv.setText(String.format(Locale.US, "%+.1fs", sec));
    }

    private static int dpToPx(Context context, float dp) {
        return Math.round(dp * context.getResources().getDisplayMetrics().density);
    }

    public static Drawable createItemRippleDrawable(float density, boolean isDark) {
        float r = 10f * density;
        float[] radii = new float[]{r, r, r, r, r, r, r, r};
        RoundRectShape shape = new RoundRectShape(radii, null, null);
        ShapeDrawable mask = new ShapeDrawable(shape);
        mask.getPaint().setColor(Color.WHITE);

        int rippleColor = isDark ? Color.argb(45, 255, 255, 255) : Color.argb(30, 0, 0, 0);
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), null, mask);
    }

    public static Drawable createSelectedItemDrawable(float density, boolean isDark) {
        float r = 10f * density;
        float[] radii = new float[]{r, r, r, r, r, r, r, r};
        RoundRectShape shape = new RoundRectShape(radii, null, null);
        ShapeDrawable content = new ShapeDrawable(shape);
        content.getPaint().setColor(isDark ? Color.argb(36, 255, 255, 255) : Color.argb(25, 0, 122, 255));

        ShapeDrawable mask = new ShapeDrawable(shape);
        mask.getPaint().setColor(Color.WHITE);

        int rippleColor = isDark ? Color.argb(45, 255, 255, 255) : Color.argb(30, 0, 0, 0);
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), content, mask);
    }

    private static View createPopoverItemView(Context context, String label, boolean isSelected, boolean isDark) {
        float density = context.getResources().getDisplayMetrics().density;
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setClickable(true);
        row.setFocusable(true);

        int marginH = dpToPx(context, 6);
        int marginV = dpToPx(context, 2);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, (int) (42 * density));
        lp.setMargins(marginH, marginV, marginH, marginV);
        row.setLayoutParams(lp);

        int padStart = dpToPx(context, 12);
        int padEnd = dpToPx(context, 12);
        row.setPadding(padStart, 0, padEnd, 0);

        row.setBackground(isSelected ? createSelectedItemDrawable(density, isDark) : createItemRippleDrawable(density, isDark));

        int selectedText = isDark ? Color.WHITE : Color.parseColor("#007AFF");
        int unselectedText = isDark ? Color.WHITE : Color.parseColor("#111318");

        TextView tv = new TextView(context);
        tv.setText(label);
        tv.setTextColor(isSelected ? selectedText : unselectedText);
        tv.setTextSize(14f);
        tv.setTypeface(Typeface.create("sans-serif-medium", isSelected ? Typeface.BOLD : Typeface.NORMAL));
        row.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));

        if (isSelected) {
            ImageView check = new ImageView(context);
            check.setImageResource(R.drawable.ic_player_check);
            check.setColorFilter(selectedText);
            int checkSize = dpToPx(context, 16);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(checkSize, checkSize);
            row.addView(check, clp);
        }

        return row;
    }
}
