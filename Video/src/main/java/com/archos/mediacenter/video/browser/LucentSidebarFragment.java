package com.archos.mediacenter.video.browser;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;

import com.archos.mediacenter.video.R;
import com.archos.mediacenter.video.player.PrivateMode;
import com.archos.mediacenter.video.utils.MiscUtils;
import com.archos.mediacenter.video.utils.ThemeManager;

public class LucentSidebarFragment extends Fragment {

    public LucentSidebarFragment() {
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_lucent_sidebar, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        setupInsets(view);
        applyTheme(view);
        setupActions(view);
        updateLibraryStats(view);
    }

    private void updateLibraryStats(View view) {
        if (view == null || getContext() == null) return;
        TextView statsTv = view.findViewById(R.id.sidebar_library_stats);
        if (statsTv == null) return;
        Context ctx = getContext();
        if (ctx == null) return;

        com.archos.mediacenter.video.sync.FirebaseSyncManager fsm = com.archos.mediacenter.video.sync.FirebaseSyncManager.getInstance(ctx);
        if (fsm != null) {
            int cachedM = fsm.getCachedMovieCount();
            int cachedS = fsm.getCachedSeriesCount();
            if (cachedM > 0 || cachedS > 0) {
                final String mStr = cachedM == 1 ? "1 Movie" : (cachedM + " Movies");
                final String sStr = cachedS == 1 ? "1 Series" : (cachedS + " Series");
                statsTv.setText(mStr + "   •   " + sStr);
                statsTv.setVisibility(View.VISIBLE);
            }
            fsm.fetchLibraryStats((movies, series) -> {
                if (isAdded() && getContext() != null && (movies > 0 || series > 0)) {
                    final String mStr = movies == 1 ? "1 Movie" : (movies + " Movies");
                    final String sStr = series == 1 ? "1 Series" : (series + " Series");
                    statsTv.setText(mStr + "   •   " + sStr);
                    statsTv.setVisibility(View.VISIBLE);
                }
            });
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        applyTheme();
    }

    private void setupInsets(View view) {
        if (view == null || getContext() == null) return;
        View statusBarSpacer = view.findViewById(R.id.sidebar_status_bar_spacer);
        View navBarSpacer = view.findViewById(R.id.sidebar_nav_bar_spacer);

        float density = getResources().getDisplayMetrics().density;
        int minTopSpacer = (int) (52 * density);
        int initialStatus = Math.max(MiscUtils.getStatusBarHeight(getContext()), minTopSpacer);

        if (statusBarSpacer != null) {
            ViewGroup.LayoutParams lp = statusBarSpacer.getLayoutParams();
            if (lp != null) {
                lp.height = initialStatus;
                statusBarSpacer.setLayoutParams(lp);
            }
        }

        ViewCompat.setOnApplyWindowInsetsListener(view, (v, windowInsets) -> {
            int statusBarHeight = windowInsets.getInsets(
                    WindowInsetsCompat.Type.statusBars() | WindowInsetsCompat.Type.displayCutout()).top;
            int navBarHeight = windowInsets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom;

            int finalTop = Math.max(statusBarHeight, minTopSpacer);
            if (statusBarSpacer != null) {
                ViewGroup.LayoutParams lp = statusBarSpacer.getLayoutParams();
                if (lp != null && lp.height != finalTop) {
                    lp.height = finalTop;
                    statusBarSpacer.setLayoutParams(lp);
                }
            }
            if (navBarSpacer != null) {
                ViewGroup.LayoutParams lp = navBarSpacer.getLayoutParams();
                if (lp != null) {
                    lp.height = Math.max(navBarHeight, (int) (16 * density));
                    navBarSpacer.setLayoutParams(lp);
                }
            }
            return windowInsets;
        });
        ViewCompat.requestApplyInsets(view);
    }

    public void applyTheme() {
        if (getView() != null) {
            applyTheme(getView());
        }
    }

    public void applyTheme(View view) {
        Context context = getContext();
        if (context == null || view == null) return;

        boolean isIncognito = PrivateMode.isActive();
        boolean isDark = ThemeManager.getInstance(context).isBlackTheme();

        int bgColor;
        int textPrimary;
        int textSecondary;
        int dividerColor;
        int iconTint;
        int chevronColor;
        int badgeBgTint;

        if (isIncognito) {
            bgColor = Color.parseColor("#000000"); // Pure AMOLED black
            textPrimary = Color.WHITE;
            textSecondary = Color.parseColor("#A1A1AA");
            dividerColor = Color.parseColor("#26A855F7");
            iconTint = Color.parseColor("#C084FC"); // Incognito purple tint
            chevronColor = Color.parseColor("#A855F7");
            badgeBgTint = Color.parseColor("#33A855F7");
        } else if (isDark) {
            bgColor = Color.parseColor("#16181F");
            textPrimary = Color.WHITE;
            textSecondary = Color.parseColor("#8E929B");
            dividerColor = Color.parseColor("#1AFFFFFF");
            iconTint = Color.WHITE;
            chevronColor = Color.parseColor("#55FFFFFF");
            badgeBgTint = Color.parseColor("#1F8E929B");
        } else {
            bgColor = Color.parseColor("#F4F6F9"); // Lucent Light Canvas
            textPrimary = Color.parseColor("#111318");
            textSecondary = Color.parseColor("#5A6070");
            dividerColor = Color.parseColor("#14000000");
            iconTint = Color.parseColor("#111318");
            chevronColor = Color.parseColor("#55111318");
            badgeBgTint = Color.parseColor("#14111318");
        }

        view.setBackgroundColor(bgColor);

        // Also synchronize the category container background
        if (view.getParent() instanceof View parent) {
            parent.setBackgroundColor(bgColor);
        }

        View d1 = view.findViewById(R.id.sidebar_divider_1);
        if (d1 != null) d1.setBackgroundColor(dividerColor);

        View d2 = view.findViewById(R.id.sidebar_divider_2);
        if (d2 != null) d2.setBackgroundColor(dividerColor);

        ImageView profileAvatar = view.findViewById(R.id.sidebar_profile_avatar);
        TextView profileName = view.findViewById(R.id.sidebar_profile_name);
        TextView profileSwitch = view.findViewById(R.id.sidebar_profile_switch);
        ImageView profileChevron = view.findViewById(R.id.sidebar_profile_chevron);

        if (isIncognito) {
            if (profileAvatar != null) {
                profileAvatar.setImageResource(R.drawable.ic_incognito);
                profileAvatar.setColorFilter(Color.parseColor("#C084FC"), PorterDuff.Mode.SRC_IN);
            }
            if (profileName != null) {
                profileName.setText("Incognito Mode");
                profileName.setTextColor(Color.WHITE);
            }
            if (profileSwitch != null) {
                profileSwitch.setText("Private Session • No History");
                profileSwitch.setTextColor(Color.parseColor("#C084FC"));
            }
        } else {
            com.archos.mediacenter.video.profile.LucentProfile activeProfile =
                    com.archos.mediacenter.video.profile.LucentProfileManager.getInstance(context).getActiveProfile();
            if (profileAvatar != null) {
                String aUrl = activeProfile.avatarUrl;
                if (aUrl == null || aUrl.trim().isEmpty()) {
                    aUrl = com.archos.mediacenter.video.profile.LucentProfile.getDiceBearUrl(activeProfile.avatarSeed);
                }
                profileAvatar.clearColorFilter();
                try {
                    com.squareup.picasso.Picasso.get()
                            .load(aUrl)
                            .placeholder(R.drawable.player_hud_capsule)
                            .error(R.drawable.ic_sidebar_profile)
                            .into(profileAvatar);
                } catch (Exception ignored) {
                    profileAvatar.setImageResource(R.drawable.ic_sidebar_profile);
                }
            }
            if (profileName != null) {
                profileName.setText(activeProfile.name);
                profileName.setTextColor(textPrimary);
            }
            if (profileSwitch != null) {
                profileSwitch.setText("Switch Profile ▾");
                profileSwitch.setTextColor(textSecondary);
            }
        }
        if (profileChevron != null) {
            profileChevron.setColorFilter(chevronColor, PorterDuff.Mode.SRC_IN);
        }

        TextView titleLib = view.findViewById(R.id.sidebar_title_library);
        if (titleLib != null) titleLib.setTextColor(isIncognito ? Color.parseColor("#C084FC") : textSecondary);

        // Apply item text colors
        int[] textIds = new int[] {
                R.id.nav_text_home,
                R.id.nav_text_widgets,
                R.id.nav_text_movies,
                R.id.nav_text_tvshows,
                R.id.nav_text_animes,
                R.id.nav_text_others,
                R.id.nav_text_files,
                R.id.nav_text_favorites,
                R.id.nav_text_downloads,
                R.id.nav_text_playlist,
                R.id.nav_text_collection,
                R.id.nav_text_settings
        };
        for (int id : textIds) {
            TextView tv = view.findViewById(id);
            if (tv != null) tv.setTextColor(textPrimary);
        }

        // Apply icon tints
        int[] iconIds = new int[] {
                R.id.nav_icon_home,
                R.id.nav_icon_widgets,
                R.id.nav_icon_movies,
                R.id.nav_icon_tvshows,
                R.id.nav_icon_animes,
                R.id.nav_icon_others,
                R.id.nav_icon_files,
                R.id.nav_icon_favorites,
                R.id.nav_icon_downloads,
                R.id.nav_icon_playlist,
                R.id.nav_icon_collection
        };
        for (int id : iconIds) {
            ImageView iv = view.findViewById(id);
            if (iv != null) {
                iv.setColorFilter(iconTint, PorterDuff.Mode.SRC_IN);
            }
        }

        ImageView settingsIcon = view.findViewById(R.id.nav_icon_settings);
        if (settingsIcon != null) {
            settingsIcon.setColorFilter(isIncognito ? Color.parseColor("#C084FC") : textSecondary, PorterDuff.Mode.SRC_IN);
        }

        TextView settingsSub = view.findViewById(R.id.nav_text_settings_sub);
        if (settingsSub != null) settingsSub.setTextColor(textSecondary);

        ImageView settingsChevron = view.findViewById(R.id.sidebar_settings_chevron);
        if (settingsChevron != null) {
            settingsChevron.setColorFilter(chevronColor, PorterDuff.Mode.SRC_IN);
        }
    }

    private void setupActions(View view) {
        // 1. Profile Switcher (Lucent multi-profile system)
        View profileHeader = view.findViewById(R.id.sidebar_profile_header);
        if (profileHeader != null) {
            profileHeader.setOnClickListener(v -> {
                closeDrawer();
                if (getContext() != null) {
                    com.archos.mediacenter.video.profile.LucentProfilePickerActivity.start(getContext(), true);
                }
            });
        }

        // 1b. Home
        View itemHome = view.findViewById(R.id.nav_item_home);
        if (itemHome != null) {
            itemHome.setOnClickListener(v -> {
                closeDrawer();
                if (getActivity() instanceof MainActivity main) {
                    main.selectNavigationTab(0);
                }
            });
        }

        // 2. Widgets (Home Widget Customizer Dialog)
        View itemWidgets = view.findViewById(R.id.nav_item_widgets);
        if (itemWidgets != null) {
            itemWidgets.setOnClickListener(v -> {
                closeDrawer();
                LucentWidgetManagerDialog.show(getContext(), () -> {
                    if (getActivity() instanceof MainActivity main) {
                        main.refreshHomeWidgets();
                    }
                });
            });
        }

        // 3. Movies
        View itemMovies = view.findViewById(R.id.nav_item_movies);
        if (itemMovies != null) {
            itemMovies.setOnClickListener(v -> {
                closeDrawer();
                if (getActivity() instanceof MainActivity main) {
                    String title = LucentWidgetManager.getWidgetTitle(getContext(), LucentWidgetManager.ID_MOVIES, "Movies");
                    main.openCategoryDetail(LucentCategoryDetailFragment.CATEGORY_MOVIES, title);
                }
            });
        }

        // 4. TV Shows
        View itemTvshows = view.findViewById(R.id.nav_item_tvshows);
        if (itemTvshows != null) {
            itemTvshows.setOnClickListener(v -> {
                closeDrawer();
                if (getActivity() instanceof MainActivity main) {
                    String title = LucentWidgetManager.getWidgetTitle(getContext(), LucentWidgetManager.ID_TVSHOWS, "TV Shows");
                    main.openCategoryDetail(LucentCategoryDetailFragment.CATEGORY_TV_SHOWS, title);
                }
            });
        }

        // 5. Animes
        View itemAnimes = view.findViewById(R.id.nav_item_animes);
        if (itemAnimes != null) {
            itemAnimes.setOnClickListener(v -> {
                closeDrawer();
                if (getActivity() instanceof MainActivity main) {
                    String title = LucentWidgetManager.getWidgetTitle(getContext(), LucentWidgetManager.ID_ANIME, "Animes");
                    main.openCategoryDetail(LucentCategoryDetailFragment.CATEGORY_ANIME, title);
                }
            });
        }

        // 6. Others (Raw non-scraped files without metadata)
        View itemOthers = view.findViewById(R.id.nav_item_others);
        if (itemOthers != null) {
            itemOthers.setOnClickListener(v -> {
                closeDrawer();
                if (getActivity() instanceof MainActivity main) {
                    String title = LucentWidgetManager.getWidgetTitle(getContext(), LucentWidgetManager.ID_OTHERS, "Others");
                    main.openCategoryDetail(LucentCategoryDetailFragment.CATEGORY_OTHERS, title);
                }
            });
        }

        // 7. All Files (Everything: Movies, TV Shows, Anime, Others)
        View itemFiles = view.findViewById(R.id.nav_item_files);
        if (itemFiles != null) {
            itemFiles.setOnClickListener(v -> {
                closeDrawer();
                if (getActivity() instanceof MainActivity main) {
                    String title = LucentWidgetManager.getWidgetTitle(getContext(), LucentWidgetManager.ID_ALL_FILES, "All Files");
                    main.openCategoryDetail(LucentCategoryDetailFragment.CATEGORY_ALL_FILES, title);
                }
            });
        }

        // 7b. Favorites
        View itemFavorites = view.findViewById(R.id.nav_item_favorites);
        if (itemFavorites != null) {
            itemFavorites.setOnClickListener(v -> {
                closeDrawer();
                if (getActivity() instanceof MainActivity main) {
                    main.openFavorites();
                }
            });
        }

        // 7c. Downloads
        View itemDownloads = view.findViewById(R.id.nav_item_downloads);
        if (itemDownloads != null) {
            itemDownloads.setOnClickListener(v -> {
                closeDrawer();
                if (getActivity() instanceof MainActivity main) {
                    main.openDownloads();
                }
            });
        }

        // 8. Playlist
        View itemPlaylist = view.findViewById(R.id.nav_item_playlist);
        if (itemPlaylist != null) {
            itemPlaylist.setOnClickListener(v -> {
                closeDrawer();
                if (getActivity() instanceof MainActivity main) {
                    main.openPlaylists();
                }
            });
        }

        // 9. Collection
        View itemCollection = view.findViewById(R.id.nav_item_collection);
        if (itemCollection != null) {
            itemCollection.setOnClickListener(v -> {
                closeDrawer();
                if (getActivity() instanceof MainActivity main) {
                    main.openCategoryDetail(LucentCategoryDetailFragment.CATEGORY_ALL_COLLECTIONS, "Collections");
                }
            });
        }

        // 10. Settings
        View itemSettings = view.findViewById(R.id.nav_item_settings);
        if (itemSettings != null) {
            itemSettings.setOnClickListener(v -> {
                closeDrawer();
                if (getActivity() instanceof MainActivity main) {
                    main.selectNavigationTab(3);
                }
            });
        }
    }

    private void closeDrawer() {
        if (getActivity() instanceof MainActivity main) {
            main.closeDrawer();
        }
    }

    public void startContent(Fragment fragment) {
        startContent(fragment, null);
    }

    public void startContent(Fragment fragment, String tag) {
        if (getActivity() != null && getParentFragmentManager() != null) {
            getParentFragmentManager().beginTransaction()
                    .setCustomAnimations(R.anim.browser_content_enter,
                            R.anim.browser_content_exit, R.anim.browser_content_pop_enter,
                            R.anim.browser_content_pop_exit)
                    .replace(R.id.content, fragment, tag)
                    .addToBackStack(null)
                    .commitAllowingStateLoss();
            if (getActivity() instanceof MainActivity main) {
                main.updateHomeIcon(getParentFragmentManager().getBackStackEntryCount() > 0);
            }
        }
    }

    public void clearCheckedItem() {
        // Lucent sidebar uses stateless or category navigation
    }

    public void goToRecentlyAdded() {
        if (getActivity() instanceof MainActivity main) {
            main.openCategoryDetail(LucentCategoryDetailFragment.CATEGORY_RECENT, "Recently Added");
        }
    }

    public void goToRecentlyPlayed() {
        if (getActivity() instanceof MainActivity main) {
            main.openCategoryDetail(LucentCategoryDetailFragment.CATEGORY_RESUME, "Recently Played");
        }
    }
}
