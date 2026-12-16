package com.archos.mediacenter.video.profile;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.cardview.widget.CardView;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.archos.mediacenter.video.R;
import com.archos.mediacenter.video.browser.MainActivity;
import com.archos.mediacenter.video.utils.ThemeManager;
import com.squareup.picasso.Picasso;

import java.util.ArrayList;
import java.util.List;

/**
 * Modern Netflix / OTT style "Who is watching?" profile picker screen.
 * Fully theme-adaptive with safe delete confirmations and clean centered branding.
 */
public class LucentProfilePickerActivity extends AppCompatActivity {

    public static final String EXTRA_CAN_CANCEL = "extra_can_cancel";

    private View mRootView;
    private View mBtnBack;
    private ImageView mBackIcon;
    private TextView mBrandTitle;
    private TextView mTitle;
    private TextView mSubtitle;
    private TextView mManageHint;
    private RecyclerView mRecycler;
    private Button mBtnManageProfiles;
    private ProfileAdapter mAdapter;
    private boolean mIsManageMode = false;
    private boolean mCanCancel = true;
    private boolean mIsDarkTheme = true;

    public static void start(@NonNull Context context) {
        start(context, true);
    }

    public static void start(@NonNull Context context, boolean canCancel) {
        Intent intent = new Intent(context, LucentProfilePickerActivity.class);
        intent.putExtra(EXTRA_CAN_CANCEL, canCancel);
        if (!(context instanceof AppCompatActivity)) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        }
        context.startActivity(intent);
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_lucent_profile_picker);

        mCanCancel = getIntent().getBooleanExtra(EXTRA_CAN_CANCEL, true);
        mIsDarkTheme = ThemeManager.getInstance(this).isBlackTheme();

        mRootView = findViewById(R.id.profile_picker_root);
        mBtnBack = findViewById(R.id.profile_picker_btn_back);
        mBackIcon = findViewById(R.id.profile_picker_back_icon);
        mBrandTitle = findViewById(R.id.profile_picker_brand_title);
        mTitle = findViewById(R.id.profile_picker_title);
        mSubtitle = findViewById(R.id.profile_picker_subtitle);
        mManageHint = findViewById(R.id.profile_picker_manage_hint);
        mRecycler = findViewById(R.id.profile_picker_recycler);
        mBtnManageProfiles = findViewById(R.id.btn_manage_profiles);

        if (mBtnBack != null) {
            mBtnBack.setVisibility(mCanCancel ? View.VISIBLE : View.GONE);
            mBtnBack.setOnClickListener(v -> handleBackAction());
        }

        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(mRootView, (v, insets) -> {
            androidx.core.graphics.Insets bars = insets.getInsets(
                    androidx.core.view.WindowInsetsCompat.Type.systemBars());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });

        int spanCount = getResources().getConfiguration().screenWidthDp >= 600 ? 4 : 2;
        mRecycler.setLayoutManager(new GridLayoutManager(this, spanCount));

        mAdapter = new ProfileAdapter();
        mRecycler.setAdapter(mAdapter);

        if (mBtnManageProfiles != null) {
            mBtnManageProfiles.setOnClickListener(v -> toggleManageMode());
        }

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                handleBackAction();
            }
        });

        applyTheme();

        // Fetch cloud profiles in background
        LucentProfileManager.getInstance(this).fetchProfilesFromCloud(profiles -> {
            runOnUiThread(() -> {
                if (mAdapter != null) {
                    mAdapter.setProfiles(profiles);
                }
            });
        });

        loadProfiles();
    }

    private void handleBackAction() {
        if (mIsManageMode) {
            toggleManageMode();
            return;
        }
        if (!mCanCancel) {
            LucentProfile p = LucentProfileManager.getInstance(this).getActiveProfile();
            selectProfileAndGoHome(p);
            return;
        }
        finish();
    }

    private void selectProfileAndGoHome(@NonNull LucentProfile profile) {
        LucentProfileManager.getInstance(this).setActiveProfile(profile);
        Intent homeIntent = new Intent(this, MainActivity.class);
        homeIntent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        homeIntent.putExtra("extra_go_to_home", true);
        startActivity(homeIntent);
        finish();
    }

    private void applyTheme() {
        // System status bar
        if (getWindow() != null) {
            try {
                WindowInsetsControllerCompat insetsController = new WindowInsetsControllerCompat(
                        getWindow(), getWindow().getDecorView());
                insetsController.setAppearanceLightStatusBars(!mIsDarkTheme);
            } catch (Throwable ignored) {}
        }

        if (mIsDarkTheme) {
            if (mRootView != null) mRootView.setBackgroundColor(Color.parseColor("#0B0C10"));
            if (mTitle != null) mTitle.setTextColor(Color.WHITE);
            if (mSubtitle != null) mSubtitle.setTextColor(Color.parseColor("#94A3B8"));
            if (mBackIcon != null) mBackIcon.setColorFilter(Color.WHITE);
            if (mBtnBack != null) mBtnBack.setBackgroundResource(R.drawable.glass_top_pill_bg);
            if (mBtnManageProfiles != null) {
                mBtnManageProfiles.setBackgroundResource(R.drawable.player_hud_capsule);
                mBtnManageProfiles.setTextColor(Color.parseColor("#CBD5E1"));
            }
        } else {
            if (mRootView != null) mRootView.setBackgroundColor(Color.parseColor("#F8FAFC"));
            if (mTitle != null) mTitle.setTextColor(Color.parseColor("#0F172A"));
            if (mSubtitle != null) mSubtitle.setTextColor(Color.parseColor("#64748B"));
            if (mBackIcon != null) mBackIcon.setColorFilter(Color.parseColor("#0F172A"));
            if (mBtnBack != null) mBtnBack.setBackgroundResource(R.drawable.glass_top_pill_light_bg);
            if (mBtnManageProfiles != null) {
                mBtnManageProfiles.setBackgroundResource(R.drawable.glass_top_pill_light_bg);
                mBtnManageProfiles.setTextColor(Color.parseColor("#334155"));
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadProfiles();
    }

    private void loadProfiles() {
        List<LucentProfile> profiles = LucentProfileManager.getInstance(this).getProfiles();
        if (mAdapter != null) {
            mAdapter.setProfiles(profiles);
        }
    }

    private void toggleManageMode() {
        mIsManageMode = !mIsManageMode;
        if (mBtnManageProfiles != null) {
            mBtnManageProfiles.setText(mIsManageMode ? "DONE" : "MANAGE PROFILES");
        }
        if (mManageHint != null) {
            mManageHint.setVisibility(mIsManageMode ? View.VISIBLE : View.GONE);
        }
        if (mAdapter != null) {
            mAdapter.notifyDataSetChanged();
        }
    }

    private void showDeleteConfirmationDialog(@NonNull LucentProfile profile) {
        new AlertDialog.Builder(this)
                .setTitle("Delete Profile")
                .setMessage("Are you sure you want to delete profile \"" + profile.name + "\"?\n\nAll watch progress, favorites, and history for this profile will be permanently removed.")
                .setPositiveButton("Delete", (dialog, which) -> {
                    LucentProfileManager.getInstance(this).deleteProfile(profile.id);
                    Toast.makeText(this, "Profile \"" + profile.name + "\" deleted", Toast.LENGTH_SHORT).show();
                    loadProfiles();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private class ProfileAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
        private static final int TYPE_PROFILE = 0;
        private static final int TYPE_ADD = 1;

        private final List<LucentProfile> mList = new ArrayList<>();

        public void setProfiles(List<LucentProfile> profiles) {
            mList.clear();
            if (profiles != null) {
                mList.addAll(profiles);
            }
            notifyDataSetChanged();
        }

        @Override
        public int getItemViewType(int position) {
            return (position < mList.size()) ? TYPE_PROFILE : TYPE_ADD;
        }

        @Override
        public int getItemCount() {
            // Show "+ Add Profile" slot if less than 6 profiles
            return mList.size() < 6 ? (mList.size() + 1) : mList.size();
        }

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_lucent_profile_card, parent, false);
            return new ProfileViewHolder(v);
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
            ProfileViewHolder vh = (ProfileViewHolder) holder;
            if (getItemViewType(position) == TYPE_PROFILE) {
                LucentProfile profile = mList.get(position);
                vh.bindProfile(profile, mIsManageMode);
            } else {
                vh.bindAddButton();
            }
        }
    }

    private class ProfileViewHolder extends RecyclerView.ViewHolder {
        final ImageView avatarImage;
        final ImageView addIcon;
        final TextView nameText;
        final TextView badgeText;
        final CardView avatarCard;
        final View avatarBorder;
        final View manageOverlay;

        ProfileViewHolder(@NonNull View itemView) {
            super(itemView);
            avatarImage = itemView.findViewById(R.id.profile_avatar_image);
            addIcon = itemView.findViewById(R.id.profile_add_icon);
            nameText = itemView.findViewById(R.id.profile_name_text);
            badgeText = itemView.findViewById(R.id.profile_badge_text);
            avatarCard = itemView.findViewById(R.id.profile_avatar_card);
            avatarBorder = itemView.findViewById(R.id.profile_avatar_border);
            manageOverlay = itemView.findViewById(R.id.profile_manage_overlay);
        }

        void bindProfile(LucentProfile profile, boolean isManage) {
            addIcon.setVisibility(View.GONE);
            avatarImage.setVisibility(View.VISIBLE);
            nameText.setText(profile.name);

            // Theme adaptation
            if (mIsDarkTheme) {
                nameText.setTextColor(Color.WHITE);
                avatarCard.setCardBackgroundColor(Color.parseColor("#1E293B"));
            } else {
                nameText.setTextColor(Color.parseColor("#0F172A"));
                avatarCard.setCardBackgroundColor(Color.parseColor("#FFFFFF"));
            }

            if (manageOverlay != null) {
                manageOverlay.setVisibility(isManage ? View.VISIBLE : View.GONE);
            }

            if (profile.isKids) {
                badgeText.setText("KIDS");
                badgeText.setVisibility(View.VISIBLE);
            } else {
                badgeText.setVisibility(View.GONE);
            }

            // Load DiceBear Big Smile Avatar
            String url = LucentProfile.getDiceBearUrl(profile.avatarSeed);
            try {
                avatarImage.clearColorFilter();
                Picasso.get()
                        .load(url)
                        .placeholder(R.drawable.player_hud_capsule)
                        .error(R.drawable.ic_top_profile)
                        .into(avatarImage);
            } catch (Exception ignored) {}

            itemView.setOnClickListener(v -> {
                if (isManage) {
                    LucentCreateProfileDialog.show(LucentProfilePickerActivity.this, profile, updated -> {
                        loadProfiles();
                    });
                } else {
                    selectProfileAndGoHome(profile);
                }
            });

            if (isManage) {
                itemView.setOnLongClickListener(v -> {
                    if (!LucentProfile.DEFAULT_PROFILE_ID.equals(profile.id)) {
                        showDeleteConfirmationDialog(profile);
                    } else {
                        Toast.makeText(LucentProfilePickerActivity.this, "Default profile cannot be deleted", Toast.LENGTH_SHORT).show();
                    }
                    return true;
                });
            } else {
                itemView.setOnLongClickListener(null);
            }
        }

        void bindAddButton() {
            avatarImage.setVisibility(View.GONE);
            badgeText.setVisibility(View.GONE);
            if (manageOverlay != null) manageOverlay.setVisibility(View.GONE);
            addIcon.setVisibility(View.VISIBLE);
            nameText.setText("Add Profile");

            if (mIsDarkTheme) {
                nameText.setTextColor(Color.parseColor("#94A3B8"));
                avatarCard.setCardBackgroundColor(Color.parseColor("#1E293B"));
                addIcon.setColorFilter(Color.parseColor("#94A3B8"));
            } else {
                nameText.setTextColor(Color.parseColor("#64748B"));
                avatarCard.setCardBackgroundColor(Color.parseColor("#F1F5F9"));
                addIcon.setColorFilter(Color.parseColor("#64748B"));
            }

            itemView.setOnClickListener(v -> {
                LucentCreateProfileDialog.show(LucentProfilePickerActivity.this, null, newProfile -> {
                    selectProfileAndGoHome(newProfile);
                });
            });
            itemView.setOnLongClickListener(null);
        }
    }
}
