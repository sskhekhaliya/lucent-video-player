package com.archos.mediacenter.video.player;

import android.app.Dialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.widget.SwitchCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.preference.PreferenceManager;

import com.archos.mediacenter.video.R;
import com.archos.mediacenter.video.ui.LiquidGlassLinearLayout;
import com.archos.mediacenter.video.utils.ThemeManager;

import java.util.Locale;

/**
 * Mobile-first 3-tab Advanced Settings modal (Video | Audio | Subtitle),
 * with live caption editing, Ambient Mode toggle, and per-tab Reset buttons.
 */
public class LucentAdvancedSettingsDialog {

    private static final int[] SUB_SWATCH_COLORS = new int[]{
            0xFFFFFFFF, 0xFFFFD60A, 0xFF64D2FF, 0xFF30D158, 0xFFD1D1D6
    };

    public static void show(@NonNull PlayerActivity activity, Player player) {
        if (activity.isFinishing()) return;

        final Dialog dialog = new Dialog(activity, android.R.style.Theme_Translucent_NoTitleBar);
        dialog.setContentView(R.layout.dialog_lucent_advanced_settings);

        Window window = dialog.getWindow();
        if (window != null) {
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            WindowInsetsControllerCompat controller = WindowCompat.getInsetsController(window, window.getDecorView());
            if (controller != null) {
                controller.setSystemBarsBehavior(WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                controller.hide(WindowInsetsCompat.Type.systemBars());
            }
        }

        boolean isDark = ThemeManager.getInstance(activity).isBlackTheme();
        int primaryText = isDark ? Color.WHITE : Color.parseColor("#1C1C1E");
        int secondaryText = isDark ? Color.parseColor("#80FFFFFF") : Color.parseColor("#6E6E73");
        int capsuleBg = isDark ? R.drawable.player_hud_capsule : R.drawable.player_tab_active_light_bg;

        View root = dialog.findViewById(R.id.dialog_advanced_root);
        if (root != null) {
            root.setBackgroundColor(isDark ? Color.parseColor("#66000000") : Color.parseColor("#33000000"));
            root.setOnClickListener(v -> dialog.dismiss());
        }

        View dialogCard = dialog.findViewById(R.id.dialog_card);
        float d = activity.getResources().getDisplayMetrics().density;
        int screenW = activity.getResources().getDisplayMetrics().widthPixels;
        int screenH = activity.getResources().getDisplayMetrics().heightPixels;
        if (dialogCard != null) {
            if (dialogCard instanceof LiquidGlassLinearLayout) {
                LiquidGlassLinearLayout glass = (LiquidGlassLinearLayout) dialogCard;
                glass.setGlassBackgroundOpacity(1.0f);
                glass.setGlassBlurLevel(0f);
                glass.setGlassSpecularOpacity(0f);
                glass.setGlassPrismEffect(false);
            }
            GradientDrawable cardBg = new GradientDrawable();
            cardBg.setShape(GradientDrawable.RECTANGLE);
            cardBg.setCornerRadius(18f * d);
            cardBg.setColor(isDark ? 0xFF181A20 : 0xFFF5F6FA);
            cardBg.setStroke((int) (1f * d), isDark ? 0x26FFFFFF : 0x18000000);
            dialogCard.setBackground(cardBg);
            dialogCard.setElevation(16f * d);
            ViewGroup.LayoutParams lp = dialogCard.getLayoutParams();
            lp.width = Math.min((int) (560 * d), screenW - (int) (36 * d));
            lp.height = Math.min((int) (304 * d), screenH - (int) (36 * d));
            dialogCard.setLayoutParams(lp);
            dialogCard.setOnClickListener(v -> {});
        }

        ScrollView scroll = dialog.findViewById(R.id.scroll_adv_body);

        TextView tvTitle = dialog.findViewById(R.id.tv_adv_title);
        if (tvTitle != null) tvTitle.setTextColor(primaryText);

        View divider = dialog.findViewById(R.id.adv_divider);
        if (divider != null) {
            divider.setBackgroundColor(isDark ? Color.parseColor("#22FFFFFF") : Color.parseColor("#18000000"));
        }

        View btnClosePill = dialog.findViewById(R.id.btn_adv_close_pill);
        ImageButton btnClose = dialog.findViewById(R.id.btn_adv_close);
        TextView tvDone = dialog.findViewById(R.id.tv_adv_done);
        if (btnClose != null) btnClose.setColorFilter(primaryText);
        if (tvDone != null) tvDone.setTextColor(primaryText);
        if (btnClosePill != null) {
            btnClosePill.setBackgroundResource(capsuleBg);
            btnClosePill.setOnClickListener(v -> dialog.dismiss());
        } else if (btnClose != null) {
            btnClose.setOnClickListener(v -> dialog.dismiss());
        }

        // Theme all labels & descriptions uniformly
        for (int id : new int[]{
                R.id.tv_adv_ambient_label, R.id.tv_adv_aspect_label, R.id.tv_adv_hw_label,
                R.id.tv_adv_autoplay_label, R.id.tv_adv_audio_label, R.id.tv_adv_night_label,
                R.id.tv_adv_pass_label, R.id.tv_adv_speed_label, R.id.tv_adv_sub_label,
                R.id.tv_adv_sub_size_label, R.id.tv_adv_sub_vpos_label, R.id.tv_adv_sub_bold_label,
                R.id.tv_adv_sub_bg_label, R.id.tv_adv_sub_color_label
        }) {
            TextView tv = dialog.findViewById(id);
            if (tv != null) tv.setTextColor(primaryText);
        }
        for (int id : new int[]{
                R.id.tv_adv_ambient_desc, R.id.tv_adv_hw_desc, R.id.tv_adv_autoplay_desc,
                R.id.tv_adv_audio_desc, R.id.tv_adv_night_desc, R.id.tv_adv_pass_desc
        }) {
            TextView tv = dialog.findViewById(id);
            if (tv != null) tv.setTextColor(secondaryText);
        }

        // Setup 3 Tabs: Video | Audio | Subtitle
        TextView tabVideo = dialog.findViewById(R.id.tv_tab_video);
        TextView tabAudio = dialog.findViewById(R.id.tv_tab_audio);
        TextView tabSubtitle = dialog.findViewById(R.id.tv_tab_subtitle);
        View bodyVideo = dialog.findViewById(R.id.tab_content_video);
        View bodyAudio = dialog.findViewById(R.id.tab_content_audio);
        View bodySubtitle = dialog.findViewById(R.id.tab_content_subtitle);

        final TextView[] tabs = new TextView[]{tabVideo, tabAudio, tabSubtitle};
        final View[] bodies = new View[]{bodyVideo, bodyAudio, bodySubtitle};
        Runnable[] selectTab = new Runnable[1];
        for (int i = 0; i < tabs.length; i++) {
            final int idx = i;
            if (tabs[i] != null) {
                tabs[i].setOnClickListener(v -> {
                    for (int j = 0; j < tabs.length; j++) {
                        boolean active = (j == idx);
                        if (tabs[j] != null) {
                            tabs[j].setBackground(active
                                    ? LucentPlayerSettingsDrawer.createSelectedItemDrawable(d, isDark)
                                    : LucentPlayerSettingsDrawer.createItemRippleDrawable(d, isDark));
                            tabs[j].setTextColor(active ? (isDark ? Color.WHITE : Color.parseColor("#007AFF")) : secondaryText);
                        }
                        if (bodies[j] != null) {
                            bodies[j].setVisibility(active ? View.VISIBLE : View.GONE);
                        }
                    }
                    if (scroll != null) scroll.scrollTo(0, 0);
                });
            }
        }
        if (tabVideo != null) tabVideo.performClick();

        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(activity);
        setupVideoTab(dialog, activity, prefs, primaryText, secondaryText, capsuleBg);
        setupAudioTab(dialog, activity, prefs, primaryText, secondaryText, capsuleBg);
        setupSubtitleTab(dialog, activity, prefs, primaryText, secondaryText, capsuleBg);

        dialog.show();
    }

    private static void setupVideoTab(Dialog dialog, PlayerActivity activity, SharedPreferences prefs,
                                      int primaryText, int secondaryText, int capsuleBg) {
        SwitchCompat swAmbient = dialog.findViewById(R.id.switch_adv_ambient);
        SwitchCompat swHw = dialog.findViewById(R.id.switch_adv_hw);
        SwitchCompat swAutoPlay = dialog.findViewById(R.id.switch_adv_autoplay);
        SurfaceController sc = activity.getSurfaceController();

        final int[] formats = new int[]{
                SurfaceController.VideoFormat.ORIGINAL,
                SurfaceController.VideoFormat.STRETCH_XY,
                SurfaceController.VideoFormat.FULL_SCREEN,
                SurfaceController.VideoFormat.FORCE169
        };
        final TextView[] aspectPills = new TextView[]{
                dialog.findViewById(R.id.pill_aspect_fit),
                dialog.findViewById(R.id.pill_aspect_fill),
                dialog.findViewById(R.id.pill_aspect_stretch),
                dialog.findViewById(R.id.pill_aspect_169)
        };

        Runnable refreshVideo = () -> {
            if (swAmbient != null) {
                swAmbient.setOnCheckedChangeListener(null);
                swAmbient.setChecked(activity.isAmbientModeEnabled());
                swAmbient.setOnCheckedChangeListener((b, c) -> activity.setAmbientModeEnabled(c));
            }
            if (swHw != null) {
                swHw.setOnCheckedChangeListener(null);
                swHw.setChecked(!prefs.getBoolean("force_sw", false));
                swHw.setOnCheckedChangeListener((b, c) -> {
                    prefs.edit().putBoolean("force_sw", !c).apply();
                    Toast.makeText(activity, "Codec preference saved for next video", Toast.LENGTH_SHORT).show();
                });
            }
            if (swAutoPlay != null) {
                swAutoPlay.setOnCheckedChangeListener(null);
                swAutoPlay.setChecked(prefs.getBoolean("pref_lucent_autoplay_next", true));
                swAutoPlay.setOnCheckedChangeListener((b, c) ->
                        prefs.edit().putBoolean("pref_lucent_autoplay_next", c).apply());
            }
            int curFmt = sc != null ? sc.getCurrentFormat() : SurfaceController.VideoFormat.ORIGINAL;
            for (int i = 0; i < aspectPills.length; i++) {
                stylePill(aspectPills[i], curFmt == formats[i], primaryText, secondaryText);
            }
        };

        for (int i = 0; i < aspectPills.length; i++) {
            final int fmt = formats[i];
            if (aspectPills[i] != null) {
                aspectPills[i].setOnClickListener(v -> {
                    if (sc != null) {
                        sc.setVideoFormat(fmt);
                        prefs.edit().putString("player_pref_format_key", String.valueOf(fmt)).apply();
                    }
                    refreshVideo.run();
                });
            }
        }

        Button btnReset = dialog.findViewById(R.id.btn_reset_video);
        if (btnReset != null) {
            btnReset.setBackgroundResource(capsuleBg);
            btnReset.setTextColor(primaryText);
            btnReset.setOnClickListener(v -> {
                activity.setAmbientModeEnabled(true);
                if (sc != null) {
                    sc.setVideoFormat(SurfaceController.VideoFormat.ORIGINAL);
                }
                prefs.edit()
                        .putBoolean("force_sw", false)
                        .putBoolean("pref_lucent_autoplay_next", true)
                        .putString("player_pref_format_key", String.valueOf(SurfaceController.VideoFormat.ORIGINAL))
                        .apply();
                refreshVideo.run();
                Toast.makeText(activity, "Video settings reset", Toast.LENGTH_SHORT).show();
            });
        }
        refreshVideo.run();
    }

    private static void setupAudioTab(Dialog dialog, PlayerActivity activity, SharedPreferences prefs,
                                      int primaryText, int secondaryText, int capsuleBg) {
        View stepContainer = dialog.findViewById(R.id.container_adv_audio_stepper);
        if (stepContainer != null) stepContainer.setBackgroundResource(capsuleBg);

        TextView tvDelay = dialog.findViewById(R.id.tv_adv_audio_val);
        Button btnMinus = dialog.findViewById(R.id.btn_adv_audio_minus);
        Button btnPlus = dialog.findViewById(R.id.btn_adv_audio_plus);
        SwitchCompat swNight = dialog.findViewById(R.id.switch_adv_night);
        SwitchCompat swPass = dialog.findViewById(R.id.switch_adv_passthrough);

        final float[] speedVals = new float[]{0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f};
        final TextView[] speedPills = new TextView[]{
                dialog.findViewById(R.id.pill_speed_05),
                dialog.findViewById(R.id.pill_speed_075),
                dialog.findViewById(R.id.pill_speed_10),
                dialog.findViewById(R.id.pill_speed_125),
                dialog.findViewById(R.id.pill_speed_15),
                dialog.findViewById(R.id.pill_speed_20)
        };

        Runnable refreshAudio = () -> {
            int delay = activity.getAudioDelayMs();
            if (tvDelay != null) {
                tvDelay.setTextColor(primaryText);
                tvDelay.setText(String.format(Locale.US, "%+.1fs", delay / 1000f));
            }
            if (swNight != null) {
                swNight.setOnCheckedChangeListener(null);
                boolean night = PlayerService.sPlayerService != null
                        ? PlayerService.sPlayerService.mNightModeOn
                        : prefs.getBoolean("pref_audio_filt_night_int_key", false);
                swNight.setChecked(night);
                swNight.setOnCheckedChangeListener((b, c) -> {
                    if (PlayerService.sPlayerService != null) PlayerService.sPlayerService.setNightMode(c);
                    prefs.edit().putBoolean("pref_audio_filt_night_int_key", c).apply();
                });
            }
            if (swPass != null) {
                swPass.setOnCheckedChangeListener(null);
                swPass.setChecked(prefs.getBoolean("passthrough", false));
                swPass.setOnCheckedChangeListener((b, c) -> prefs.edit().putBoolean("passthrough", c).apply());
            }
            float curSpeed = PlayerService.sPlayerService != null ? PlayerService.sPlayerService.getAudioSpeed() : 1.0f;
            for (int i = 0; i < speedPills.length; i++) {
                stylePill(speedPills[i], Math.abs(curSpeed - speedVals[i]) < 0.05f, primaryText, secondaryText);
            }
        };

        if (btnMinus != null) {
            btnMinus.setTextColor(primaryText);
            btnMinus.setBackgroundResource(capsuleBg);
            btnMinus.setOnClickListener(v -> {
                activity.setAudioDelayMs(Math.max(-3000, activity.getAudioDelayMs() - 100));
                refreshAudio.run();
            });
        }
        if (btnPlus != null) {
            btnPlus.setTextColor(primaryText);
            btnPlus.setBackgroundResource(capsuleBg);
            btnPlus.setOnClickListener(v -> {
                activity.setAudioDelayMs(Math.min(3000, activity.getAudioDelayMs() + 100));
                refreshAudio.run();
            });
        }
        for (int i = 0; i < speedPills.length; i++) {
            final float sp = speedVals[i];
            if (speedPills[i] != null) {
                speedPills[i].setOnClickListener(v -> {
                    if (PlayerService.sPlayerService != null) {
                        PlayerService.sPlayerService.setAudioSpeed(sp, true);
                    }
                    refreshAudio.run();
                });
            }
        }

        Button btnReset = dialog.findViewById(R.id.btn_reset_audio);
        if (btnReset != null) {
            btnReset.setBackgroundResource(capsuleBg);
            btnReset.setTextColor(primaryText);
            btnReset.setOnClickListener(v -> {
                activity.setAudioDelayMs(0);
                if (PlayerService.sPlayerService != null) {
                    PlayerService.sPlayerService.setNightMode(false);
                    PlayerService.sPlayerService.setAudioSpeed(1.0f, true);
                }
                prefs.edit()
                        .putBoolean("pref_audio_filt_night_int_key", false)
                        .putBoolean("passthrough", false)
                        .apply();
                refreshAudio.run();
                Toast.makeText(activity, "Audio settings reset", Toast.LENGTH_SHORT).show();
            });
        }
        refreshAudio.run();
    }

    private static void setupSubtitleTab(Dialog dialog, PlayerActivity activity, SharedPreferences prefs,
                                         int primaryText, int secondaryText, int capsuleBg) {
        SubtitleManager sm = activity.getSubtitleManager();
        View delayContainer = dialog.findViewById(R.id.container_adv_sub_stepper);
        if (delayContainer != null) delayContainer.setBackgroundResource(capsuleBg);
        View sizeContainer = dialog.findViewById(R.id.container_adv_sub_size);
        if (sizeContainer != null) sizeContainer.setBackgroundResource(capsuleBg);

        TextView tvDelay = dialog.findViewById(R.id.tv_adv_sub_val);
        Button btnDelayMinus = dialog.findViewById(R.id.btn_adv_sub_minus);
        Button btnDelayPlus = dialog.findViewById(R.id.btn_adv_sub_plus);

        TextView tvSize = dialog.findViewById(R.id.tv_sub_size_val);
        Button btnSizeMinus = dialog.findViewById(R.id.btn_sub_size_minus);
        Button btnSizePlus = dialog.findViewById(R.id.btn_sub_size_plus);

        SeekBar seekVpos = dialog.findViewById(R.id.seek_sub_vpos);
        SwitchCompat swBold = dialog.findViewById(R.id.switch_adv_sub_bold);

        final TextView[] bgPills = new TextView[]{
                dialog.findViewById(R.id.pill_sub_bg_off),
                dialog.findViewById(R.id.pill_sub_bg_line),
                dialog.findViewById(R.id.pill_sub_bg_box)
        };
        final View[] swatches = new View[]{
                dialog.findViewById(R.id.swatch_sub_white),
                dialog.findViewById(R.id.swatch_sub_yellow),
                dialog.findViewById(R.id.swatch_sub_cyan),
                dialog.findViewById(R.id.swatch_sub_green),
                dialog.findViewById(R.id.swatch_sub_gray)
        };

        Runnable refreshSub = () -> {
            if (tvDelay != null) {
                tvDelay.setTextColor(primaryText);
                tvDelay.setText(String.format(Locale.US, "%+.1fs", activity.getSubtitleDelayMs() / 1000f));
            }
            if (sm != null) {
                if (tvSize != null) {
                    tvSize.setTextColor(primaryText);
                    tvSize.setText(sm.getFontSizePt() + " pt");
                }
                if (seekVpos != null) {
                    seekVpos.setProgress(sm.getVerticalPosition());
                }
                if (swBold != null) {
                    swBold.setOnCheckedChangeListener(null);
                    swBold.setChecked(sm.getBold());
                    swBold.setOnCheckedChangeListener((b, c) -> {
                        sm.setOverrideMode(SubtitleManager.OVERRIDE_CUSTOM);
                        sm.setBold(c);
                        prefs.edit()
                                .putInt(SubtitleManager.KEY_OVERRIDE_MODE, SubtitleManager.OVERRIDE_CUSTOM)
                                .putBoolean(SubtitleManager.KEY_BOLD, c)
                                .apply();
                    });
                }
                int bgMode = sm.getBgMode();
                for (int i = 0; i < bgPills.length; i++) {
                    stylePill(bgPills[i], bgMode == i, primaryText, secondaryText);
                }
                int curColor = sm.getColor() & 0x00FFFFFF;
                for (int i = 0; i < swatches.length; i++) {
                    styleSwatch(swatches[i], SUB_SWATCH_COLORS[i],
                            (SUB_SWATCH_COLORS[i] & 0x00FFFFFF) == curColor);
                }
            }
        };

        if (btnDelayMinus != null) {
            btnDelayMinus.setTextColor(primaryText);
            btnDelayMinus.setBackgroundResource(capsuleBg);
            btnDelayMinus.setOnClickListener(v -> {
                activity.setSubtitleDelayMs(Math.max(-5000, activity.getSubtitleDelayMs() - 200));
                refreshSub.run();
            });
        }
        if (btnDelayPlus != null) {
            btnDelayPlus.setTextColor(primaryText);
            btnDelayPlus.setBackgroundResource(capsuleBg);
            btnDelayPlus.setOnClickListener(v -> {
                activity.setSubtitleDelayMs(Math.min(5000, activity.getSubtitleDelayMs() + 200));
                refreshSub.run();
            });
        }

        if (btnSizeMinus != null) {
            btnSizeMinus.setTextColor(primaryText);
            btnSizeMinus.setBackgroundResource(capsuleBg);
            btnSizeMinus.setOnClickListener(v -> {
                if (sm != null) {
                    int next = Math.max(12, sm.getFontSizePt() - 2);
                    sm.setOverrideMode(SubtitleManager.OVERRIDE_CUSTOM);
                    sm.setFontSizePt(next);
                    prefs.edit()
                            .putInt(SubtitleManager.KEY_OVERRIDE_MODE, SubtitleManager.OVERRIDE_CUSTOM)
                            .putInt(SubtitleManager.KEY_FONT_SIZE_PT, next)
                            .apply();
                    refreshSub.run();
                }
            });
        }
        if (btnSizePlus != null) {
            btnSizePlus.setTextColor(primaryText);
            btnSizePlus.setBackgroundResource(capsuleBg);
            btnSizePlus.setOnClickListener(v -> {
                if (sm != null) {
                    int next = Math.min(80, sm.getFontSizePt() + 2);
                    sm.setOverrideMode(SubtitleManager.OVERRIDE_CUSTOM);
                    sm.setFontSizePt(next);
                    prefs.edit()
                            .putInt(SubtitleManager.KEY_OVERRIDE_MODE, SubtitleManager.OVERRIDE_CUSTOM)
                            .putInt(SubtitleManager.KEY_FONT_SIZE_PT, next)
                            .apply();
                    refreshSub.run();
                }
            });
        }

        if (seekVpos != null) {
            seekVpos.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(SeekBar bar, int p, boolean fromUser) {
                    if (fromUser && sm != null) {
                        sm.setVerticalPosition(p);
                        prefs.edit().putInt(SubtitleManager.KEY_VPOS, p).apply();
                    }
                }
                @Override public void onStartTrackingTouch(SeekBar bar) {}
                @Override public void onStopTrackingTouch(SeekBar bar) {}
            });
        }

        for (int i = 0; i < bgPills.length; i++) {
            final int mode = i;
            if (bgPills[i] != null) {
                bgPills[i].setOnClickListener(v -> {
                    if (sm != null) {
                        sm.setOverrideMode(SubtitleManager.OVERRIDE_CUSTOM);
                        sm.setBgMode(mode);
                        prefs.edit()
                                .putInt(SubtitleManager.KEY_OVERRIDE_MODE, SubtitleManager.OVERRIDE_CUSTOM)
                                .putInt(SubtitleManager.KEY_BG_MODE, mode)
                                .apply();
                        refreshSub.run();
                    }
                });
            }
        }

        for (int i = 0; i < swatches.length; i++) {
            final int color = SUB_SWATCH_COLORS[i];
            if (swatches[i] != null) {
                swatches[i].setOnClickListener(v -> {
                    if (sm != null) {
                        sm.setOverrideMode(SubtitleManager.OVERRIDE_CUSTOM);
                        sm.setColor(color);
                        prefs.edit()
                                .putInt(SubtitleManager.KEY_OVERRIDE_MODE, SubtitleManager.OVERRIDE_CUSTOM)
                                .putInt(SubtitleManager.KEY_COLOR, color)
                                .apply();
                        refreshSub.run();
                    }
                });
            }
        }

        Button btnReset = dialog.findViewById(R.id.btn_reset_subtitle);
        if (btnReset != null) {
            btnReset.setBackgroundResource(capsuleBg);
            btnReset.setTextColor(primaryText);
            btnReset.setOnClickListener(v -> {
                activity.setSubtitleDelayMs(0);
                if (sm != null) {
                    SharedPreferences.Editor e = prefs.edit();
                    for (String k : SubtitleManager.STYLE_KEYS) e.remove(k);
                    e.apply();
                    sm.restoreStyle(prefs);
                    sm.setVerticalPosition(prefs.getInt(SubtitleManager.KEY_VPOS, sm.getDefaults().vpos));
                }
                refreshSub.run();
                Toast.makeText(activity, "Subtitle settings reset", Toast.LENGTH_SHORT).show();
            });
        }
        refreshSub.run();
    }

    private static void stylePill(TextView tv, boolean active, int primaryText, int secondaryText) {
        if (tv == null) return;
        tv.setBackgroundResource(active ? R.drawable.player_hud_capsule : 0);
        tv.setTextColor(active ? primaryText : secondaryText);
    }

    private static void styleSwatch(View v, int argb, boolean selected) {
        if (v == null) return;
        float d = v.getResources().getDisplayMetrics().density;
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.OVAL);
        gd.setColor(argb);
        gd.setStroke((int) ((selected ? 3f : 1f) * d), selected ? 0xFF0A84FF : 0x55FFFFFF);
        v.setBackground(gd);
    }
}
