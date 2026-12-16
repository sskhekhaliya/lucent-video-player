// Copyright 2017 Archos SA
//
// Licensed under the Apache License, Version 2.0 (the "License");
// you may not use this file except in compliance with the License.
// You may obtain a copy of the License at
//
//      http://www.apache.org/licenses/LICENSE-2.0
//
// Unless required by applicable law or agreed to in writing, software
// distributed under the License is distributed on an "AS IS" BASIS,
// WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
// See the License for the specific language governing permissions and
// limitations under the License.

package com.archos.mediacenter.video.utils;

import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.archos.mediacenter.video.R;
import com.archos.mediacenter.video.player.PrivateMode;

public class VideoPreferencesActivity extends AppCompatActivity {

    final public static String ALLOW_3RD_PARTY_PLAYER = "allow_3rd_party_player";
    final public static boolean ALLOW_3RD_PARTY_PLAYER_DEFAULT = false;
    private SharedPreferences.OnSharedPreferenceChangeListener mThemeChangeListener;

    final public static String FOLDER_BROWSING_DEFAULT_FOLDER = "folder_browsing_default_folder";
    final public static String FOLDER_BROWSING_DEFAULT_FOLDER_DEFAULT = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES).getPath();
    public final static int    FOLDER_PICKER_REQUEST_CODE=2;
    public static final String EXTRA_LAUNCH_INAPP_PURCHASE = "extra_launch_inapp_purchase";

    @Override
    public void onCreate(Bundle savedInstanceState) {
        ThemeManager themeManager = ThemeManager.getInstance(this);
        boolean isIncognito = PrivateMode.isActive();
        boolean isDark = themeManager.isBlackTheme();

        int themeRes;
        if (isIncognito) {
            themeRes = R.style.LucentSettingsTheme_Incognito;
        } else if (isDark) {
            themeRes = R.style.LucentSettingsTheme_Dark;
        } else {
            themeRes = R.style.LucentSettingsTheme_Light;
        }
        setTheme(themeRes);

        super.onCreate(savedInstanceState);

        // Edge-to-edge transparent system bars
        try {
            WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
            getWindow().setStatusBarColor(Color.TRANSPARENT);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                getWindow().setNavigationBarColor(Color.TRANSPARENT);
            }
            WindowInsetsControllerCompat insetsController = new WindowInsetsControllerCompat(
                    getWindow(), getWindow().getDecorView());
            boolean lightStatusBars = !isDark && !isIncognito;
            insetsController.setAppearanceLightStatusBars(lightStatusBars);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                insetsController.setAppearanceLightNavigationBars(lightStatusBars);
            }
        } catch (Throwable ignored) {
        }

        setContentView(R.layout.preferences_video);

        if (savedInstanceState == null) {
            getSupportFragmentManager().beginTransaction()
                    .replace(R.id.settings_fragment_container, new LucentProfileHubFragment())
                    .commit();
        }

        setupCustomHeader(isIncognito, isDark);
        setupInsets();

        getSupportFragmentManager().addOnBackStackChangedListener(() -> {
            boolean hasBackStack = getSupportFragmentManager().getBackStackEntryCount() > 0;
            TextView headerTitle = findViewById(R.id.settings_header_title);
            TextView headerSubtitle = findViewById(R.id.settings_header_subtitle);
            if (headerTitle != null) {
                headerTitle.setText(hasBackStack ? "Settings" : "Account & Profile");
            }
            if (headerSubtitle != null) {
                if (isIncognito) {
                    headerSubtitle.setText("Incognito Mode • No history recorded");
                } else {
                    headerSubtitle.setText(hasBackStack ? "Preferences & Playback" : "Cloud Server & Preferences");
                }
            }
        });

        getOnBackPressedDispatcher().addCallback(this, new androidx.activity.OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                handleBack();
            }
        });

        mThemeChangeListener = new SharedPreferences.OnSharedPreferenceChangeListener() {
            @Override
            public void onSharedPreferenceChanged(SharedPreferences sharedPreferences, String key) {
                if (VideoPreferencesCommon.KEY_APP_THEME.equals(key) || "PREF_PRIVATE_MODE".equals(key)) {
                    recreate();
                }
            }
        };
        ThemeManager.getInstance(this).registerThemeChangeListener(mThemeChangeListener);
    }

    private void setupCustomHeader(boolean isIncognito, boolean isDark) {
        View root = findViewById(R.id.settings_root);
        View btnBack = findViewById(R.id.btn_back_settings);
        ImageView btnBackIcon = findViewById(R.id.btn_back_settings_icon);
        TextView headerTitle = findViewById(R.id.settings_header_title);
        TextView headerSubtitle = findViewById(R.id.settings_header_subtitle);
        View incognitoBadge = findViewById(R.id.incognito_badge);

        int bgColor;
        int textPrimary;
        int textSecondary;
        int backBgRes;

        if (isIncognito) {
            bgColor = 0xFF000000;
            textPrimary = 0xFFFFFFFF;
            textSecondary = 0xFFA1A1AA;
            backBgRes = R.drawable.search_back_btn_bg_incognito;
        } else if (isDark) {
            bgColor = 0xFF0B0C10;
            textPrimary = 0xFFFFFFFF;
            textSecondary = 0xFF8E929B;
            backBgRes = R.drawable.search_back_btn_bg_dark;
        } else {
            bgColor = 0xFFF4F6F9;
            textPrimary = 0xFF111318;
            textSecondary = 0xFF5A6070;
            backBgRes = R.drawable.search_back_btn_bg_light;
        }

        if (root != null) root.setBackgroundColor(bgColor);
        if (headerTitle != null) {
            headerTitle.setTextColor(textPrimary);
            headerTitle.setText("Account & Profile");
        }
        if (headerSubtitle != null) {
            headerSubtitle.setTextColor(textSecondary);
            if (isIncognito) {
                headerSubtitle.setText("Incognito Mode • No history recorded");
            } else {
                headerSubtitle.setText("Cloud Server & Preferences");
            }
        }
        if (btnBack != null) {
            btnBack.setBackgroundResource(backBgRes);
            btnBack.setOnClickListener(v -> handleBack());
        }
        if (btnBackIcon != null) {
            btnBackIcon.setColorFilter(textPrimary);
        }
        if (incognitoBadge != null) {
            incognitoBadge.setVisibility(isIncognito ? View.VISIBLE : View.GONE);
        }
    }

    private void setupInsets() {
        View spacer = findViewById(R.id.settings_status_bar_spacer);
        float density = getResources().getDisplayMetrics().density;
        int minSpacerHeight = (int) (52 * density);

        int initialStatusHeight = Math.max(MiscUtils.getStatusBarHeight(this), minSpacerHeight);
        if (spacer != null) {
            ViewGroup.LayoutParams lp = spacer.getLayoutParams();
            if (lp != null) {
                lp.height = initialStatusHeight;
                spacer.setLayoutParams(lp);
            }
        }

        View root = findViewById(R.id.settings_root);
        if (root != null) {
            ViewCompat.setOnApplyWindowInsetsListener(root, (v, windowInsets) -> {
                int top = windowInsets.getInsets(
                        WindowInsetsCompat.Type.statusBars() | WindowInsetsCompat.Type.displayCutout()).top;
                int finalHeight = Math.max(top, minSpacerHeight);
                if (spacer != null) {
                    ViewGroup.LayoutParams lp = spacer.getLayoutParams();
                    if (lp != null && lp.height != finalHeight) {
                        lp.height = finalHeight;
                        spacer.setLayoutParams(lp);
                    }
                }
                return windowInsets;
            });
            ViewCompat.requestApplyInsets(root);
        }
    }

    public void videoPreferenceOsClick(View v) {
        WebUtils.openWebLink(this, "https://www.opensubtitles.org");
    }

    public void videoPreferenceTmdbClick(View v) {
        WebUtils.openWebLink(this, "https://www.themoviedb.org");
    }

    public void videoPreferenceTvdbClick(View v) {
        WebUtils.openWebLink(this, "https://thetvdb.com");
    }

    public void videoPreferenceTraktClick(View v) {
        WebUtils.openWebLink(this, "https://trakt.tv/");
    }

    private void handleBack() {
        if (getSupportFragmentManager().getBackStackEntryCount() > 0) {
            getSupportFragmentManager().popBackStack();
        } else {
            finish();
        }
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            handleBack();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    @Override
    protected void onDestroy() {
        if (mThemeChangeListener != null) {
            ThemeManager.getInstance(this).unregisterThemeChangeListener(mThemeChangeListener);
        }
        super.onDestroy();
    }
}
