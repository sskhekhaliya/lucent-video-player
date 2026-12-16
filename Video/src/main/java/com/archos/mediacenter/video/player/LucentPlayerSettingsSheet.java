package com.archos.mediacenter.video.player;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.widget.SwitchCompat;
import androidx.preference.PreferenceManager;

import com.archos.mediacenter.video.R;
import com.archos.mediacenter.video.info.VideoInfoActivityFragment;
import com.archos.mediacenter.video.utils.VideoMetadata;
import com.archos.mediacenter.video.utils.VideoPreferencesCommon;
import com.google.android.material.bottomsheet.BottomSheetDialog;

import java.util.Locale;

/**
 * Modern glass BottomSheet dialog for video player controls:
 * - Volume boost / Dialogue clarity (Night Mode)
 * - Playback speed selector (0.5x to 2.0x)
 * - Audio track selector with clean language labels
 * - Subtitles selector + Online subtitle download
 * - Advanced settings tabs (Video, Audio, Subtitles delay & codecs)
 */
public class LucentPlayerSettingsSheet {

    public static void show(PlayerActivity activity, Player player, SurfaceController surfaceController) {
        if (activity == null || activity.isFinishing()) return;

        BottomSheetDialog dialog = new BottomSheetDialog(activity, R.style.LucentBottomSheetDialogTheme);
        View view = LayoutInflater.from(activity).inflate(R.layout.dialog_lucent_player_settings, null);
        dialog.setContentView(view);

        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(activity);

        // Close button
        View btnClose = view.findViewById(R.id.settings_btn_close);
        if (btnClose != null) {
            btnClose.setOnClickListener(v -> dialog.dismiss());
        }

        // -------------------------------------------------------------
        // 1. VOLUME BOOST (Night mode / Dialogue clarity)
        // -------------------------------------------------------------
        SwitchCompat switchVolumeBoost = view.findViewById(R.id.switch_volume_boost);
        if (switchVolumeBoost != null) {
            boolean nightMode = false;
            if (PlayerService.sPlayerService != null) {
                nightMode = PlayerService.sPlayerService.mNightModeOn;
            } else {
                nightMode = prefs.getBoolean("pref_audio_filt_night_int_key", false);
            }
            switchVolumeBoost.setChecked(nightMode);
            switchVolumeBoost.setOnCheckedChangeListener((btn, isChecked) -> {
                if (PlayerService.sPlayerService != null) {
                    PlayerService.sPlayerService.setNightMode(isChecked);
                }
                prefs.edit().putBoolean("pref_audio_filt_night_int_key", isChecked).apply();
            });
        }

        // -------------------------------------------------------------
        // 2. PLAYBACK SPEED (0.5x, 0.75x, 1.0x, 1.25x, 1.5x, 2.0x)
        // -------------------------------------------------------------
        float currentSpeed = 1.0f;
        if (PlayerService.sPlayerService != null) {
            currentSpeed = PlayerService.sPlayerService.getAudioSpeed();
        }

        final TextView[] speedPills = new TextView[]{
            view.findViewById(R.id.speed_05),
            view.findViewById(R.id.speed_075),
            view.findViewById(R.id.speed_10),
            view.findViewById(R.id.speed_125),
            view.findViewById(R.id.speed_15),
            view.findViewById(R.id.speed_20)
        };
        final float[] speedVals = new float[]{0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f};

        for (int i = 0; i < speedPills.length; i++) {
            final float sp = speedVals[i];
            final TextView pill = speedPills[i];
            if (pill == null) continue;

            boolean isActive = Math.abs(currentSpeed - sp) < 0.05f;
            updatePillStyle(pill, isActive);

            pill.setOnClickListener(v -> {
                if (PlayerService.sPlayerService != null) {
                    PlayerService.sPlayerService.setAudioSpeed(sp, true);
                }
                for (int j = 0; j < speedPills.length; j++) {
                    if (speedPills[j] != null) {
                        updatePillStyle(speedPills[j], speedPills[j] == pill);
                    }
                }
            });
        }

        // -------------------------------------------------------------
        // 3. AUDIO TRACKS
        // -------------------------------------------------------------
        LinearLayout audioContainer = view.findViewById(R.id.audio_tracks_container);
        if (audioContainer != null && player != null) {
            VideoMetadata vMeta = player.getVideoMetadata();
            int currentAudioTrack = activity.getSelectedAudioTrack();
            if (vMeta != null && vMeta.getAudioTrackNb() > 0) {
                int count = vMeta.getAudioTrackNb();
                for (int i = 0; i < count; i++) {
                    final int trackIdx = i;
                    VideoMetadata.AudioTrack track = vMeta.getAudioTrack(i);
                    String rawLang = track != null ? track.language : "";
                    String rawName = track != null ? track.name : "";
                    String cleanLabel = VideoInfoActivityFragment.getCleanLanguageLabel(rawLang, rawName);
                    String format = track != null && track.format != null ? " (" + track.format + ")" : "";

                    View row = createTrackItemView(activity, cleanLabel + format, (trackIdx == currentAudioTrack));
                    row.setOnClickListener(v -> {
                        activity.setPlayerAudioTrackIndex(trackIdx);
                        updateTrackItemSelection(audioContainer, row);
                    });
                    audioContainer.addView(row);
                }
            } else {
                TextView tvNone = new TextView(activity);
                tvNone.setText("Default Audio Track");
                tvNone.setTextColor(Color.parseColor("#B3FFFFFF"));
                tvNone.setPadding(16, 12, 16, 12);
                audioContainer.addView(tvNone);
            }
        }

        // -------------------------------------------------------------
        // 4. SUBTITLES
        // -------------------------------------------------------------
        LinearLayout subtitleContainer = view.findViewById(R.id.subtitle_tracks_container);
        if (subtitleContainer != null && player != null) {
            VideoMetadata vMeta = player.getVideoMetadata();
            int currentSubTrack = activity.getSelectedSubtitleTrack();

            // "Off" option
            View rowOff = createTrackItemView(activity, "Off", (currentSubTrack == -1));
            rowOff.setOnClickListener(v -> {
                activity.setPlayerSubtitleTrackIndex(-1);
                updateTrackItemSelection(subtitleContainer, rowOff);
            });
            subtitleContainer.addView(rowOff);

            if (vMeta != null && vMeta.getSubtitleTrackNb() > 0) {
                int count = vMeta.getSubtitleTrackNb();
                for (int i = 0; i < count; i++) {
                    final int subIdx = i;
                    VideoMetadata.SubtitleTrack track = vMeta.getSubtitleTrack(i);
                    String rawLang = track != null ? track.language : "";
                    String rawName = track != null ? track.name : "";
                    String cleanLabel = VideoInfoActivityFragment.getCleanLanguageLabel(rawLang, rawName);

                    View row = createTrackItemView(activity, cleanLabel, (subIdx == currentSubTrack));
                    row.setOnClickListener(v -> {
                        activity.setPlayerSubtitleTrackIndex(subIdx);
                        updateTrackItemSelection(subtitleContainer, row);
                    });
                    subtitleContainer.addView(row);
                }
            }
        }

        View btnOnlineSub = view.findViewById(R.id.btn_online_subtitles);
        if (btnOnlineSub != null) {
            btnOnlineSub.setOnClickListener(v -> {
                dialog.dismiss();
                activity.downloadSubtitles();
            });
        }

        // -------------------------------------------------------------
        // 5. ADVANCED SETTINGS TABS (Video | Audio | Subtitles)
        // -------------------------------------------------------------
        TextView tabVideo = view.findViewById(R.id.tab_video);
        TextView tabAudio = view.findViewById(R.id.tab_audio);
        TextView tabSub = view.findViewById(R.id.tab_subtitles);

        View contentVideo = view.findViewById(R.id.content_tab_video);
        View contentAudio = view.findViewById(R.id.content_tab_audio);
        View contentSub = view.findViewById(R.id.content_tab_subtitles);

        View.OnClickListener tabListener = v -> {
            boolean isV = (v == tabVideo);
            boolean isA = (v == tabAudio);
            boolean isS = (v == tabSub);

            tabVideo.setBackgroundResource(isV ? R.drawable.player_tab_active_bg : 0);
            tabVideo.setTextColor(isV ? Color.WHITE : Color.parseColor("#80FFFFFF"));

            tabAudio.setBackgroundResource(isA ? R.drawable.player_tab_active_bg : 0);
            tabAudio.setTextColor(isA ? Color.WHITE : Color.parseColor("#80FFFFFF"));

            tabSub.setBackgroundResource(isS ? R.drawable.player_tab_active_bg : 0);
            tabSub.setTextColor(isS ? Color.WHITE : Color.parseColor("#80FFFFFF"));

            contentVideo.setVisibility(isV ? View.VISIBLE : View.GONE);
            contentAudio.setVisibility(isA ? View.VISIBLE : View.GONE);
            contentSub.setVisibility(isS ? View.VISIBLE : View.GONE);
        };

        if (tabVideo != null) tabVideo.setOnClickListener(tabListener);
        if (tabAudio != null) tabAudio.setOnClickListener(tabListener);
        if (tabSub != null) tabSub.setOnClickListener(tabListener);

        // Hardware Decoder switch
        SwitchCompat switchHw = view.findViewById(R.id.switch_hw_decoder);
        if (switchHw != null) {
            boolean isSw = prefs.getBoolean("force_sw", false);
            switchHw.setChecked(!isSw);
            switchHw.setOnCheckedChangeListener((btn, isChecked) -> {
                prefs.edit().putBoolean("force_sw", !isChecked).apply();
                Toast.makeText(activity, "Codec preference saved for next video", Toast.LENGTH_SHORT).show();
            });
        }

        // Deinterlacing switch
        SwitchCompat switchDeint = view.findViewById(R.id.switch_deinterlace);
        if (switchDeint != null) {
            boolean isDeint = prefs.getBoolean("deinterlacing", false);
            switchDeint.setChecked(isDeint);
            switchDeint.setOnCheckedChangeListener((btn, isChecked) -> {
                prefs.edit().putBoolean("deinterlacing", isChecked).apply();
            });
        }

        // Audio Delay (-3.0s to +3.0s)
        TextView tvAudioDelay = view.findViewById(R.id.tv_audio_delay_val);
        Button btnAudioMinus = view.findViewById(R.id.btn_audio_delay_minus);
        Button btnAudioPlus = view.findViewById(R.id.btn_audio_delay_plus);

        if (tvAudioDelay != null) {
            final int[] aDelay = new int[]{ activity.getAudioDelayMs() };
            updateDelayText(tvAudioDelay, aDelay[0]);

            if (btnAudioMinus != null) {
                btnAudioMinus.setOnClickListener(v -> {
                    aDelay[0] = Math.max(-3000, aDelay[0] - 100);
                    activity.setAudioDelayMs(aDelay[0]);
                    updateDelayText(tvAudioDelay, aDelay[0]);
                });
            }
            if (btnAudioPlus != null) {
                btnAudioPlus.setOnClickListener(v -> {
                    aDelay[0] = Math.min(3000, aDelay[0] + 100);
                    activity.setAudioDelayMs(aDelay[0]);
                    updateDelayText(tvAudioDelay, aDelay[0]);
                });
            }
        }

        // Audio Passthrough switch
        SwitchCompat switchPass = view.findViewById(R.id.switch_audio_passthrough);
        if (switchPass != null) {
            boolean isPass = prefs.getBoolean("passthrough", false);
            switchPass.setChecked(isPass);
            switchPass.setOnCheckedChangeListener((btn, isChecked) -> {
                prefs.edit().putBoolean("passthrough", isChecked).apply();
            });
        }

        // Subtitle Delay (-5.0s to +5.0s)
        TextView tvSubDelay = view.findViewById(R.id.tv_sub_delay_val);
        Button btnSubMinus = view.findViewById(R.id.btn_sub_delay_minus);
        Button btnSubPlus = view.findViewById(R.id.btn_sub_delay_plus);

        if (tvSubDelay != null) {
            final int[] sDelay = new int[]{ activity.getSubtitleDelayMs() };
            updateDelayText(tvSubDelay, sDelay[0]);

            if (btnSubMinus != null) {
                btnSubMinus.setOnClickListener(v -> {
                    sDelay[0] = Math.max(-5000, sDelay[0] - 200);
                    activity.setSubtitleDelayMs(sDelay[0]);
                    updateDelayText(tvSubDelay, sDelay[0]);
                });
            }
            if (btnSubPlus != null) {
                btnSubPlus.setOnClickListener(v -> {
                    sDelay[0] = Math.min(5000, sDelay[0] + 200);
                    activity.setSubtitleDelayMs(sDelay[0]);
                    updateDelayText(tvSubDelay, sDelay[0]);
                });
            }
        }

        dialog.show();
    }

    private static void updatePillStyle(TextView pill, boolean isActive) {
        if (pill == null) return;
        pill.setBackgroundResource(isActive ? R.drawable.player_tab_active_bg : R.drawable.player_hud_capsule);
        pill.setTextColor(isActive ? Color.WHITE : Color.parseColor("#B3FFFFFF"));
    }

    private static void updateDelayText(TextView tv, int delayMs) {
        if (tv == null) return;
        float sec = delayMs / 1000f;
        tv.setText(String.format(Locale.US, "%+.1fs", sec));
    }

    private static View createTrackItemView(Context context, String label, boolean isSelected) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        row.setPadding(24, 20, 24, 20);
        row.setBackgroundResource(isSelected ? R.drawable.player_tab_active_bg : 0);
        row.setClickable(true);
        row.setFocusable(true);

        TextView tv = new TextView(context);
        tv.setText(label);
        tv.setTextColor(isSelected ? Color.WHITE : Color.parseColor("#B3FFFFFF"));
        tv.setTextSize(14);
        tv.setTypeface(null, isSelected ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f);
        row.addView(tv, lp);

        ImageView check = new ImageView(context);
        check.setImageResource(R.drawable.ic_player_check);
        check.setColorFilter(Color.WHITE);
        check.setVisibility(isSelected ? View.VISIBLE : View.GONE);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(40, 40);
        row.addView(check, clp);

        return row;
    }

    private static void updateTrackItemSelection(LinearLayout container, View selectedRow) {
        if (container == null) return;
        int count = container.getChildCount();
        for (int i = 0; i < count; i++) {
            View child = container.getChildAt(i);
            boolean isCur = (child == selectedRow);
            child.setBackgroundResource(isCur ? R.drawable.player_tab_active_bg : 0);
            if (child instanceof ViewGroup) {
                ViewGroup vg = (ViewGroup) child;
                if (vg.getChildCount() >= 2) {
                    View text = vg.getChildAt(0);
                    View check = vg.getChildAt(1);
                    if (text instanceof TextView) {
                        ((TextView) text).setTextColor(isCur ? Color.WHITE : Color.parseColor("#B3FFFFFF"));
                        ((TextView) text).setTypeface(null, isCur ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
                    }
                    if (check != null) {
                        check.setVisibility(isCur ? View.VISIBLE : View.GONE);
                    }
                }
            }
        }
    }
}
