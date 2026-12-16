package com.archos.mediacenter.video.profile;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.SwitchCompat;
import androidx.cardview.widget.CardView;

import com.archos.mediacenter.video.utils.ThemeManager;
import com.squareup.picasso.Picasso;

import java.util.List;
import java.util.Random;

/**
 * Dialog to create or edit a Lucent Profile with DiceBear Big Smile avatar preview.
 * Fully theme-adaptive across Dark and Light modes.
 */
public class LucentCreateProfileDialog {

    public interface OnProfileSavedListener {
        void onProfileSaved(@NonNull LucentProfile profile);
    }

    public static void show(@NonNull Context context, @Nullable LucentProfile existingProfile, @Nullable OnProfileSavedListener listener) {
        Dialog dialog = new Dialog(context);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        View root = LayoutInflater.from(context).inflate(com.archos.mediacenter.video.R.layout.dialog_lucent_create_profile, null);
        dialog.setContentView(root);

        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            dialog.getWindow().setLayout(
                    (int) (context.getResources().getDisplayMetrics().widthPixels * 0.90),
                    WindowManager.LayoutParams.WRAP_CONTENT
            );
        }

        boolean isDark = ThemeManager.getInstance(context).isBlackTheme();

        int dialogBg = isDark ? com.archos.mediacenter.video.R.drawable.glass_bottom_sheet_bg :
                com.archos.mediacenter.video.R.drawable.glass_bottom_sheet_bg_light;
        root.setBackgroundResource(dialogBg);

        int textPrimary = isDark ? Color.WHITE : Color.parseColor("#0F172A");
        int textSecondary = isDark ? Color.parseColor("#94A3B8") : Color.parseColor("#64748B");
        int editBg = isDark ? com.archos.mediacenter.video.R.drawable.glass_edittext_bg_dark :
                com.archos.mediacenter.video.R.drawable.glass_edittext_bg_light;
        int editHintColor = isDark ? Color.parseColor("#475569") : Color.parseColor("#94A3B8");

        TextView titleView = root.findViewById(com.archos.mediacenter.video.R.id.dialog_profile_title);
        TextView subtitleView = root.findViewById(com.archos.mediacenter.video.R.id.dialog_profile_subtitle);
        TextView nameLabel = root.findViewById(com.archos.mediacenter.video.R.id.dialog_name_label);
        CardView avatarCard = root.findViewById(com.archos.mediacenter.video.R.id.dialog_avatar_card);
        ImageView avatarPreview = root.findViewById(com.archos.mediacenter.video.R.id.dialog_avatar_preview);
        View btnShuffle = root.findViewById(com.archos.mediacenter.video.R.id.btn_shuffle_avatar);
        ImageView btnShuffleIcon = root.findViewById(com.archos.mediacenter.video.R.id.btn_shuffle_icon);
        TextView shuffleHint = root.findViewById(com.archos.mediacenter.video.R.id.dialog_shuffle_hint);
        EditText editName = root.findViewById(com.archos.mediacenter.video.R.id.edit_profile_name);
        View kidsContainer = root.findViewById(com.archos.mediacenter.video.R.id.dialog_kids_container);
        TextView kidsTitle = root.findViewById(com.archos.mediacenter.video.R.id.dialog_kids_title);
        TextView kidsSubtitle = root.findViewById(com.archos.mediacenter.video.R.id.dialog_kids_subtitle);
        SwitchCompat switchKids = root.findViewById(com.archos.mediacenter.video.R.id.switch_is_kids);
        TextView errorView = root.findViewById(com.archos.mediacenter.video.R.id.profile_dialog_error);
        Button btnCancel = root.findViewById(com.archos.mediacenter.video.R.id.btn_cancel_profile);
        Button btnSave = root.findViewById(com.archos.mediacenter.video.R.id.btn_save_profile);

        // Apply theme colors
        if (titleView != null) titleView.setTextColor(textPrimary);
        if (subtitleView != null) subtitleView.setTextColor(textSecondary);
        if (nameLabel != null) nameLabel.setTextColor(textPrimary);
        if (shuffleHint != null) shuffleHint.setTextColor(textSecondary);
        if (kidsTitle != null) kidsTitle.setTextColor(textPrimary);
        if (kidsSubtitle != null) kidsSubtitle.setTextColor(textSecondary);

        if (avatarCard != null) {
            avatarCard.setCardBackgroundColor(isDark ? Color.parseColor("#1E293B") : Color.parseColor("#FFFFFF"));
        }
        if (btnShuffle != null) {
            btnShuffle.setBackgroundResource(isDark ? com.archos.mediacenter.video.R.drawable.player_hud_capsule :
                    com.archos.mediacenter.video.R.drawable.glass_top_pill_light_bg);
        }
        if (btnShuffleIcon != null) {
            btnShuffleIcon.setColorFilter(textPrimary);
        }
        if (kidsContainer != null) {
            kidsContainer.setBackgroundResource(isDark ? com.archos.mediacenter.video.R.drawable.lucent_sidebar_profile_card_dark :
                    com.archos.mediacenter.video.R.drawable.lucent_sidebar_profile_card_light);
        }
        if (editName != null) {
            editName.setBackgroundResource(editBg);
            editName.setTextColor(textPrimary);
            editName.setHintTextColor(editHintColor);
        }
        if (btnCancel != null) {
            btnCancel.setTextColor(textSecondary);
        }
        if (btnSave != null) {
            if (isDark) {
                btnSave.setBackgroundResource(com.archos.mediacenter.video.R.drawable.player_hud_capsule);
                btnSave.setTextColor(Color.WHITE);
            } else {
                btnSave.setBackgroundResource(com.archos.mediacenter.video.R.drawable.glass_top_pill_light_bg);
                btnSave.setTextColor(Color.parseColor("#0F172A"));
            }
        }

        final List<String> seedList = LucentProfileManager.CURATED_AVATAR_SEEDS;
        final Random random = new Random();
        final String[] currentSeed = new String[1];

        if (existingProfile != null) {
            if (titleView != null) titleView.setText("Edit Profile");
            if (editName != null) editName.setText(existingProfile.name);
            if (switchKids != null) switchKids.setChecked(existingProfile.isKids);
            currentSeed[0] = existingProfile.avatarSeed;
        } else {
            if (titleView != null) titleView.setText("Create Profile");
            currentSeed[0] = seedList.get(random.nextInt(seedList.size()));
        }

        Runnable updateAvatarPreview = () -> {
            String url = LucentProfile.getDiceBearUrl(currentSeed[0]);
            try {
                if (avatarPreview != null) {
                    avatarPreview.clearColorFilter();
                    Picasso.get()
                            .load(url)
                            .placeholder(com.archos.mediacenter.video.R.drawable.player_hud_capsule)
                            .error(com.archos.mediacenter.video.R.drawable.ic_lucent_cloud)
                            .into(avatarPreview);
                }
            } catch (Exception ignored) {}
        };

        updateAvatarPreview.run();

        View.OnClickListener shuffleClick = v -> {
            int idx = random.nextInt(seedList.size());
            if (seedList.get(idx).equalsIgnoreCase(currentSeed[0])) {
                idx = (idx + 1) % seedList.size();
            }
            currentSeed[0] = seedList.get(idx);
            updateAvatarPreview.run();
        };

        if (btnShuffle != null) btnShuffle.setOnClickListener(shuffleClick);
        if (avatarPreview != null) avatarPreview.setOnClickListener(shuffleClick);

        if (btnCancel != null) btnCancel.setOnClickListener(v -> dialog.dismiss());

        if (btnSave != null) {
            btnSave.setOnClickListener(v -> {
                String name = editName != null ? editName.getText().toString().trim() : "";
                if (name.isEmpty()) {
                    if (errorView != null) {
                        errorView.setText("Please enter a profile name");
                        errorView.setVisibility(View.VISIBLE);
                    }
                    return;
                }

                if (errorView != null) errorView.setVisibility(View.GONE);
                boolean isKids = switchKids != null && switchKids.isChecked();

                LucentProfile resultProfile;
                if (existingProfile != null) {
                    existingProfile.name = name;
                    existingProfile.avatarSeed = currentSeed[0];
                    existingProfile.avatarUrl = LucentProfile.getDiceBearUrl(currentSeed[0]);
                    existingProfile.isKids = isKids;
                    LucentProfileManager.getInstance(context).updateProfile(existingProfile);
                    resultProfile = existingProfile;
                    Toast.makeText(context, "Profile updated!", Toast.LENGTH_SHORT).show();
                } else {
                    resultProfile = LucentProfileManager.getInstance(context).createProfile(name, currentSeed[0], isKids);
                    Toast.makeText(context, "Profile created!", Toast.LENGTH_SHORT).show();
                }

                dialog.dismiss();
                if (listener != null) {
                    listener.onProfileSaved(resultProfile);
                }
            });
        }

        dialog.show();
    }
}
