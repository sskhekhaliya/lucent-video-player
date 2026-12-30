// Copyright 2026 Lucent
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

package com.archos.mediacenter.video.browser;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.text.format.Formatter;
import android.text.method.HideReturnsTransformationMethod;
import android.text.method.PasswordTransformationMethod;
import android.view.LayoutInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.PopupMenu;
import com.archos.mediacenter.video.ui.LiquidGlassMenu;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.core.widget.NestedScrollView;
import androidx.fragment.app.Fragment;
import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.archos.filecorelibrary.FileUtils;
import com.archos.filecorelibrary.ListingEngine;
import com.archos.filecorelibrary.MetaFile2;
import com.archos.filecorelibrary.MetaFile2Factory;
import com.archos.filecorelibrary.MimeUtils;
import com.archos.filecorelibrary.samba.NetworkCredentialsDatabase;
import com.archos.mediacenter.filecoreextension.UriUtils;
import com.archos.mediacenter.filecoreextension.upnp2.ListingEngineFactoryWithUpnp;
import com.archos.mediacenter.utils.ShortcutDbAdapter;
import com.archos.mediacenter.video.R;
import com.archos.mediacenter.video.player.PrivateMode;
import com.archos.mediacenter.video.utils.FolderPicker;
import com.archos.mediacenter.video.utils.MiscUtils;
import com.archos.mediacenter.video.utils.PlayUtils;
import com.archos.mediacenter.video.utils.ThemeManager;
import com.archos.mediaprovider.NetworkScanner;
import com.google.android.material.bottomsheet.BottomSheetDialog;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Stack;

public class LucentFilesFragment extends Fragment implements ListingEngine.Listener {

    private static final Logger log = LoggerFactory.getLogger(LucentFilesFragment.class);

    // Root views
    private FrameLayout mRootView;
    private View mBtnHeaderBack;
    private ImageView mBtnHeaderBackIcon;
    private TextView mHeaderTitle;
    private TextView mHeaderSubtitle;
    private View mBtnAddSource;
    private ImageView mBtnAddSourceIcon;
    private TextView mBtnAddSourceText;
    private View mBtnRefresh;
    private ImageView mBtnRefreshIcon;

    // Breadcrumbs
    private HorizontalScrollView mBreadcrumbsScroll;
    private LinearLayout mBreadcrumbsLayout;

    // Sources View
    private NestedScrollView mSourcesScrollView;
    private RecyclerView mSourcesRecyclerView;
    private View mCardAddSource;
    private TextView mSectionNetworkTitle;
    private TextView mCardAddSourceTitle;
    private TextView mCardAddSourceDesc;
    private View mEmptySourcesView;
    private View mBtnEmptyAddSource;

    // Directory Explorer View
    private FrameLayout mDirectoryContainer;
    private RecyclerView mDirectoryRecyclerView;
    private View mDirectoryLoadingView;
    private TextView mLoadingStatusText;
    private View mDirectoryEmptyView;
    private TextView mEmptyText;
    private ImageView mEmptyIcon;
    private View mDirectoryErrorView;
    private TextView mErrorTitle;
    private TextView mErrorDesc;
    private Button mBtnErrorCredentials;
    private Button mBtnErrorRetry;

    // Data Models
    public static class SourceItem {
        public long shortcutId;
        public String name;
        public Uri uri;
        public String friendlyUri;
        public boolean isIndexed;

        public SourceItem(long shortcutId, String name, Uri uri, String friendlyUri, boolean isIndexed) {
            this.shortcutId = shortcutId;
            this.name = name;
            this.uri = uri;
            this.friendlyUri = friendlyUri;
            this.isIndexed = isIndexed;
        }
    }

    public static class BreadcrumbItem {
        public Uri uri;
        public String name;

        public BreadcrumbItem(Uri uri, String name) {
            this.uri = uri;
            this.name = name;
        }
    }

    private final List<SourceItem> mSourceList = new ArrayList<>();
    private SourcesAdapter mSourcesAdapter;

    private final List<MetaFile2> mDirectoryItems = new ArrayList<>();
    private DirectoryAdapter mDirectoryAdapter;

    private final Stack<BreadcrumbItem> mBreadcrumbStack = new Stack<>();
    private ListingEngine mCurrentListingEngine;
    private Uri mCurrentDirectoryUri = null;

    // Local folder picker launcher
    private final ActivityResultLauncher<Intent> mFolderPickerLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null) {
                    String selectedFolder = result.getData().getStringExtra(FolderPicker.EXTRA_SELECTED_FOLDER);
                    if (selectedFolder != null && !selectedFolder.isEmpty()) {
                        File f = new File(selectedFolder);
                        if (f.exists() && f.isDirectory()) {
                            String name = f.getName();
                            if (name == null || name.isEmpty())
                                name = f.getPath();
                            ShortcutDbAdapter.Shortcut shortcut = new ShortcutDbAdapter.Shortcut(name, f.getPath());
                            ShortcutDbAdapter.VIDEO.addShortcut(requireContext(), shortcut);
                            NetworkScanner.scanVideos(requireContext(), Uri.fromFile(f));
                            Toast.makeText(requireContext(), "Added: " + name, Toast.LENGTH_SHORT).show();
                            loadSources();
                        }
                    }
                }
            });

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.lucent_files_fragment, container, false);
        bindViews(view);
        setupAdapters();
        setupListeners();
        applyTheme(view);
        loadSources();
        return view;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        if (getActivity() instanceof MainActivity) {
            ((MainActivity) getActivity()).resetNavDockBackdrop();
        }
        setupInsets(view);
        view.post(() -> setupInsets(view));
    }

    private int getEffectiveStatusBarHeight() {
        int statusBarHeight = 0;
        if (getActivity() != null && getActivity().getWindow() != null) {
            View decorView = getActivity().getWindow().getDecorView();
            WindowInsetsCompat rootInsets = ViewCompat.getRootWindowInsets(decorView);
            if (rootInsets != null) {
                statusBarHeight = rootInsets.getInsets(
                        WindowInsetsCompat.Type.statusBars() | WindowInsetsCompat.Type.displayCutout()).top;
            }
        }
        if (statusBarHeight <= 0 && getView() != null) {
            WindowInsetsCompat rootInsets = ViewCompat.getRootWindowInsets(getView());
            if (rootInsets != null) {
                statusBarHeight = rootInsets.getInsets(
                        WindowInsetsCompat.Type.statusBars() | WindowInsetsCompat.Type.displayCutout()).top;
            }
        }
        if (statusBarHeight <= 0 && getContext() != null) {
            statusBarHeight = MiscUtils.getStatusBarHeight(getContext());
        }
        if (statusBarHeight <= 0 && getResources() != null) {
            int resourceId = getResources().getIdentifier("status_bar_height", "dimen", "android");
            if (resourceId > 0) {
                statusBarHeight = getResources().getDimensionPixelSize(resourceId);
            }
        }
        if (statusBarHeight <= 0 && getResources() != null) {
            statusBarHeight = (int) (48 * getResources().getDisplayMetrics().density);
        }
        return statusBarHeight;
    }

    private void setupInsets(View view) {
        if (view == null || getContext() == null) return;
        View topBar = view.findViewById(R.id.files_top_bar);
        View spacer = view.findViewById(R.id.files_status_bar_spacer);
        if (topBar == null) return;

        float density = getResources().getDisplayMetrics().density;
        int padStart = (int) (16 * density);
        int padEnd = (int) (16 * density);
        int padVertical = (int) (10 * density);

        // Keep clean vertical padding inside the bar
        topBar.setPaddingRelative(padStart, padVertical, padEnd, padVertical);

        // Ensure top spacer is at least 52dp so header is never covered by status bar
        int minSpacerHeight = (int) (52 * density);
        int statusBarHeight = Math.max(getEffectiveStatusBarHeight(), minSpacerHeight);
        if (spacer != null) {
            ViewGroup.LayoutParams lp = spacer.getLayoutParams();
            if (lp != null && lp.height != statusBarHeight) {
                lp.height = statusBarHeight;
                spacer.setLayoutParams(lp);
            }
        }

        ViewCompat.setOnApplyWindowInsetsListener(view, (v, windowInsets) -> {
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
        ViewCompat.requestApplyInsets(view);
    }

    private void applyTopMargin(View view, int top) {
        if (view == null) return;
        ViewGroup.LayoutParams params = view.getLayoutParams();
        if (params instanceof ViewGroup.MarginLayoutParams) {
            ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) params;
            if (lp.topMargin != top) {
                lp.topMargin = top;
                view.setLayoutParams(lp);
            }
        }
    }

    private void bindViews(View view) {
        mRootView = view.findViewById(R.id.lucent_files_root);

        mBtnHeaderBack = view.findViewById(R.id.btn_header_back);
        mBtnHeaderBackIcon = view.findViewById(R.id.btn_header_back_icon);
        mHeaderTitle = view.findViewById(R.id.files_header_title);
        mHeaderSubtitle = view.findViewById(R.id.files_header_subtitle);
        mBtnAddSource = view.findViewById(R.id.btn_add_source);
        mBtnAddSourceIcon = view.findViewById(R.id.btn_add_source_icon);
        mBtnAddSourceText = view.findViewById(R.id.btn_add_source_text);
        mBtnRefresh = view.findViewById(R.id.btn_refresh);
        mBtnRefreshIcon = view.findViewById(R.id.btn_refresh_icon);

        mBreadcrumbsScroll = view.findViewById(R.id.breadcrumbs_scroll);
        mBreadcrumbsLayout = view.findViewById(R.id.breadcrumbs_layout);

        mSourcesScrollView = view.findViewById(R.id.sources_scroll_view);
        mSourcesRecyclerView = view.findViewById(R.id.sources_recycler_view);
        mCardAddSource = view.findViewById(R.id.card_add_source);
        mSectionNetworkTitle = view.findViewById(R.id.section_network_title);
        mCardAddSourceTitle = view.findViewById(R.id.card_add_source_title);
        mCardAddSourceDesc = view.findViewById(R.id.card_add_source_desc);
        mEmptySourcesView = view.findViewById(R.id.files_empty_sources_view);
        mBtnEmptyAddSource = view.findViewById(R.id.btn_empty_add_source);

        mDirectoryContainer = view.findViewById(R.id.directory_container);
        mDirectoryRecyclerView = view.findViewById(R.id.directory_recycler_view);
        mDirectoryLoadingView = view.findViewById(R.id.directory_loading_view);
        mLoadingStatusText = view.findViewById(R.id.loading_status_text);
        mDirectoryEmptyView = view.findViewById(R.id.directory_empty_view);
        mEmptyText = view.findViewById(R.id.empty_text);
        mEmptyIcon = view.findViewById(R.id.empty_icon);
        mDirectoryErrorView = view.findViewById(R.id.directory_error_view);
        mErrorTitle = view.findViewById(R.id.error_title);
        mErrorDesc = view.findViewById(R.id.error_desc);
        mBtnErrorCredentials = view.findViewById(R.id.btn_error_credentials);
        mBtnErrorRetry = view.findViewById(R.id.btn_error_retry);
    }

    private void setupAdapters() {
        mSourcesRecyclerView.setLayoutManager(new LinearLayoutManager(getContext()));
        mSourcesAdapter = new SourcesAdapter();
        mSourcesRecyclerView.setAdapter(mSourcesAdapter);

        mDirectoryRecyclerView.setLayoutManager(new LinearLayoutManager(getContext()));
        mDirectoryAdapter = new DirectoryAdapter();
        mDirectoryRecyclerView.setAdapter(mDirectoryAdapter);
    }

    private void setupListeners() {
        mBtnHeaderBack.setOnClickListener(v -> onBackPressed());

        mBtnAddSource.setOnClickListener(v -> showAddSourceDialog());
        mCardAddSource.setOnClickListener(v -> showAddSourceDialog());
        if (mBtnEmptyAddSource != null) {
            mBtnEmptyAddSource.setOnClickListener(v -> showAddSourceDialog());
        }

        mBtnRefresh.setOnClickListener(v -> {
            if (mCurrentDirectoryUri != null) {
                loadDirectory(mCurrentDirectoryUri);
            }
        });

        mBtnErrorRetry.setOnClickListener(v -> {
            if (mCurrentDirectoryUri != null) {
                loadDirectory(mCurrentDirectoryUri);
            }
        });

        mBtnErrorCredentials.setOnClickListener(v -> {
            if (mCurrentDirectoryUri != null) {
                showServerCredentialsSheet(6, mCurrentDirectoryUri);
            }
        });
    }

    public void applyTheme(View root) {
        if (root == null || getContext() == null)
            return;
        boolean isDark = ThemeManager.getInstance(requireContext()).isBlackTheme();
        boolean isIncognito = PrivateMode.isActive();

        int bg = isIncognito ? Color.BLACK : (isDark ? Color.parseColor("#0B0C10") : Color.parseColor("#F4F6F9"));
        int textPrimary = isDark ? Color.WHITE : Color.parseColor("#111318");
        int textSecondary = isDark ? Color.parseColor("#8E929B") : Color.parseColor("#5A6070");
        int cardBg = isDark ? R.drawable.bg_grouped_card_dark : R.drawable.bg_grouped_card_light;
        int pillBg = isDark ? R.drawable.search_chip_active_dark : R.drawable.search_chip_active_light;
        int actionCircleBg = isDark ? R.drawable.search_back_btn_bg_dark : R.drawable.search_back_btn_bg_light;
        int accentColor = isDark ? Color.parseColor("#FF7C5CFC") : Color.parseColor("#FF6366F1");

        root.setBackgroundColor(bg);

        if (mHeaderTitle != null)
            mHeaderTitle.setTextColor(textPrimary);
        if (mHeaderSubtitle != null)
            mHeaderSubtitle.setTextColor(textSecondary);

        if (mBtnAddSource != null)
            mBtnAddSource.setBackgroundResource(pillBg);
        if (mBtnAddSourceText != null)
            mBtnAddSourceText.setTextColor(textPrimary);
        if (mBtnAddSourceIcon != null)
            mBtnAddSourceIcon.setColorFilter(textPrimary);

        if (mBtnHeaderBack != null)
            mBtnHeaderBack.setBackgroundResource(actionCircleBg);
        if (mBtnHeaderBackIcon != null)
            mBtnHeaderBackIcon.setColorFilter(textPrimary);

        if (mBtnRefresh != null)
            mBtnRefresh.setBackgroundResource(actionCircleBg);
        if (mBtnRefreshIcon != null)
            mBtnRefreshIcon.setColorFilter(textPrimary);

        if (mSectionNetworkTitle != null)
            mSectionNetworkTitle.setTextColor(textSecondary);

        if (mCardAddSource != null)
            mCardAddSource.setBackgroundResource(cardBg);
        if (mCardAddSourceTitle != null)
            mCardAddSourceTitle.setTextColor(textPrimary);
        if (mCardAddSourceDesc != null)
            mCardAddSourceDesc.setTextColor(textSecondary);

        View cardAddContainer = root.findViewById(R.id.card_add_source_icon_container);
        if (cardAddContainer != null)
            cardAddContainer.setBackgroundResource(actionCircleBg);
        ImageView cardAddIcon = root.findViewById(R.id.card_add_source_icon);
        if (cardAddIcon != null)
            cardAddIcon.setColorFilter(textPrimary);
        ImageView cardAddChev = root.findViewById(R.id.card_add_source_chevron);
        if (cardAddChev != null)
            cardAddChev.setColorFilter(textSecondary);

        TextView emptyTitle = root.findViewById(R.id.files_empty_sources_title);
        if (emptyTitle != null)
            emptyTitle.setTextColor(textPrimary);
        TextView emptySubtitle = root.findViewById(R.id.files_empty_sources_subtitle);
        if (emptySubtitle != null)
            emptySubtitle.setTextColor(textSecondary);
        ImageView emptyIcon = root.findViewById(R.id.files_empty_sources_icon);
        if (emptyIcon != null)
            emptyIcon.setColorFilter(accentColor);
        View btnEmptyAdd = root.findViewById(R.id.btn_empty_add_source);
        if (btnEmptyAdd != null)
            btnEmptyAdd.setBackgroundResource(pillBg);
        TextView btnEmptyText = root.findViewById(R.id.btn_empty_add_source_text);
        if (btnEmptyText != null)
            btnEmptyText.setTextColor(textPrimary);

        if (mLoadingStatusText != null)
            mLoadingStatusText.setTextColor(textSecondary);
        if (mEmptyText != null)
            mEmptyText.setTextColor(textSecondary);
        if (mEmptyIcon != null)
            mEmptyIcon.setColorFilter(accentColor);

        if (mDirectoryErrorView != null)
            mDirectoryErrorView.setBackgroundResource(cardBg);
        if (mErrorTitle != null)
            mErrorTitle.setTextColor(textPrimary);
        if (mErrorDesc != null)
            mErrorDesc.setTextColor(textSecondary);
        if (mBtnErrorCredentials != null)
            mBtnErrorCredentials.setBackgroundResource(pillBg);
        if (mBtnErrorRetry != null)
            mBtnErrorRetry.setBackgroundResource(actionCircleBg);

        if (getActivity() != null && getActivity().getWindow() != null) {
            WindowInsetsControllerCompat insetsController = new WindowInsetsControllerCompat(
                    getActivity().getWindow(), getActivity().getWindow().getDecorView());
            insetsController.setAppearanceLightStatusBars(!isDark);
        }
    }

    public void loadSources() {
        mSourceList.clear();
        Context context = getContext();
        if (context == null)
            return;

        java.util.Set<String> privateVaultUris = PrivateMode.getPrivateVaultUris(context);
        boolean isIncognito = PrivateMode.isActive();

        Cursor cursor = null;
        try {
            cursor = ShortcutDbAdapter.VIDEO.queryAllShortcuts(context);
            if (cursor != null) {
                int idIdx = cursor.getColumnIndex(ShortcutDbAdapter.KEY_ROWID);
                int nameIdx = cursor.getColumnIndex(ShortcutDbAdapter.KEY_NAME);
                int pathIdx = cursor.getColumnIndex(ShortcutDbAdapter.KEY_PATH);
                int friendlyIdx = cursor.getColumnIndex(ShortcutDbAdapter.KEY_FRIENDLY_URI);
                while (cursor.moveToNext()) {
                    long id = cursor.getLong(idIdx);
                    String name = cursor.getString(nameIdx);
                    String path = cursor.getString(pathIdx);
                    String friendly = (friendlyIdx != -1) ? cursor.getString(friendlyIdx) : path;
                    if (path != null && !path.isEmpty()) {
                        // When Incognito mode is OFF, hide Private Vault sources!
                        if (!isIncognito && (privateVaultUris.contains(path) || PrivateMode.isPrivateVaultSource(context, path))) {
                            continue;
                        }
                        Uri uri = Uri.parse(path);
                        mSourceList.add(new SourceItem(id, name, uri, friendly, true));
                    }
                }
            }
        } catch (Throwable t) {
            log.error("loadSources: error reading shortcuts", t);
        } finally {
            if (cursor != null)
                cursor.close();
        }

        // Also query static unindexed shortcuts if any
        try {
            List<ShortcutDb.Shortcut> staticShortcuts = ShortcutDb.STATIC.getAllShortcuts(context);
            if (staticShortcuts != null) {
                for (ShortcutDb.Shortcut sc : staticShortcuts) {
                    if (sc.uri != null) {
                        Uri scUri = Uri.parse(sc.uri);
                        boolean alreadyAdded = false;
                        for (SourceItem item : mSourceList) {
                            if (item.uri.equals(scUri)) {
                                alreadyAdded = true;
                                break;
                            }
                        }
                        if (!alreadyAdded) {
                            mSourceList.add(new SourceItem(-1, sc.name != null ? sc.name : sc.uri, scUri,
                                    sc.friendlyUri, false));
                        }
                    }
                }
            }
        } catch (Throwable t) {
            log.warn("loadSources: error reading static shortcuts", t);
        }

        if (mSourcesAdapter != null) {
            mSourcesAdapter.notifyDataSetChanged();
        }

        boolean hasSources = !mSourceList.isEmpty();
        if (mEmptySourcesView != null) {
            mEmptySourcesView.setVisibility(hasSources ? View.GONE : View.VISIBLE);
        }
        if (mSourcesRecyclerView != null) {
            mSourcesRecyclerView.setVisibility(hasSources ? View.VISIBLE : View.GONE);
        }
        if (mSectionNetworkTitle != null) {
            mSectionNetworkTitle.setVisibility(hasSources ? View.VISIBLE : View.GONE);
        }
        if (mCardAddSource != null) {
            mCardAddSource.setVisibility(hasSources ? View.VISIBLE : View.GONE);
        }
    }

    private void enterSource(SourceItem source) {
        mBreadcrumbStack.clear();
        mBreadcrumbStack.push(new BreadcrumbItem(source.uri, source.name));
        showDirectoryView(source.uri, source.name);
    }

    private void enterDirectory(MetaFile2 dir) {
        mBreadcrumbStack.push(new BreadcrumbItem(dir.getUri(), dir.getName()));
        showDirectoryView(dir.getUri(), dir.getName());
    }

    private void showDirectoryView(Uri uri, String title) {
        mCurrentDirectoryUri = uri;
        mSourcesScrollView.setVisibility(View.GONE);
        mDirectoryContainer.setVisibility(View.VISIBLE);
        mBtnHeaderBack.setVisibility(View.VISIBLE);
        mBtnAddSource.setVisibility(View.GONE);
        mBtnRefresh.setVisibility(View.VISIBLE);

        mHeaderTitle.setText(title);
        mHeaderSubtitle.setText(
                mBreadcrumbStack.size() > 1 ? mBreadcrumbStack.get(mBreadcrumbStack.size() - 2).name : "Root Folder");

        updateBreadcrumbs();
        loadDirectory(uri);
    }

    private void showSourcesView() {
        mCurrentDirectoryUri = null;
        if (mCurrentListingEngine != null) {
            mCurrentListingEngine.abort();
            mCurrentListingEngine = null;
        }

        mBreadcrumbStack.clear();
        mBreadcrumbsScroll.setVisibility(View.GONE);
        mDirectoryContainer.setVisibility(View.GONE);
        mSourcesScrollView.setVisibility(View.VISIBLE);

        mBtnHeaderBack.setVisibility(View.GONE);
        mBtnAddSource.setVisibility(View.VISIBLE);
        mBtnRefresh.setVisibility(View.GONE);

        mHeaderTitle.setText("Files");
        mHeaderSubtitle.setText("Storage & Network Sources");

        loadSources();
    }

    private void updateBreadcrumbs() {
        mBreadcrumbsLayout.removeAllViews();
        if (mBreadcrumbStack.isEmpty()) {
            mBreadcrumbsScroll.setVisibility(View.GONE);
            return;
        }

        mBreadcrumbsScroll.setVisibility(View.VISIBLE);
        LayoutInflater inflater = LayoutInflater.from(getContext());
        boolean isDark = ThemeManager.getInstance(requireContext()).isBlackTheme();

        // 1. Root "Sources" crumb
        View rootCrumb = inflater.inflate(R.layout.lucent_item_breadcrumb, mBreadcrumbsLayout, false);
        TextView rootTitle = rootCrumb.findViewById(R.id.breadcrumb_title);
        TextView rootSep = rootCrumb.findViewById(R.id.breadcrumb_separator);
        rootTitle.setText("Sources");
        rootTitle.setBackgroundResource(isDark ? R.drawable.search_chip_inactive_dark : R.drawable.search_chip_inactive_light);
        rootTitle.setTextColor(isDark ? Color.WHITE : Color.parseColor("#111318"));
        rootSep.setTextColor(isDark ? Color.parseColor("#66FFFFFF") : Color.parseColor("#66111318"));
        rootTitle.setOnClickListener(v -> showSourcesView());
        mBreadcrumbsLayout.addView(rootCrumb);

        // 2. Each level in stack
        for (int i = 0; i < mBreadcrumbStack.size(); i++) {
            final int index = i;
            BreadcrumbItem item = mBreadcrumbStack.get(i);
            boolean isLast = (i == mBreadcrumbStack.size() - 1);

            View crumbView = inflater.inflate(R.layout.lucent_item_breadcrumb, mBreadcrumbsLayout, false);
            TextView crumbTitle = crumbView.findViewById(R.id.breadcrumb_title);
            TextView crumbSep = crumbView.findViewById(R.id.breadcrumb_separator);

            crumbTitle.setText(item.name);
            if (isLast) {
                crumbTitle.setBackgroundResource(isDark ? R.drawable.search_chip_active_dark : R.drawable.search_chip_active_light);
                crumbTitle.setTextColor(isDark ? Color.WHITE : Color.parseColor("#111318"));
            } else {
                crumbTitle.setBackgroundResource(isDark ? R.drawable.search_chip_inactive_dark : R.drawable.search_chip_inactive_light);
                crumbTitle.setTextColor(isDark ? Color.parseColor("#8E929B") : Color.parseColor("#5A6070"));
            }
            crumbSep.setVisibility(isLast ? View.GONE : View.VISIBLE);
            crumbSep.setTextColor(isDark ? Color.parseColor("#66FFFFFF") : Color.parseColor("#66111318"));

            if (!isLast) {
                crumbTitle.setOnClickListener(v -> {
                    while (mBreadcrumbStack.size() > index + 1) {
                        mBreadcrumbStack.pop();
                    }
                    BreadcrumbItem target = mBreadcrumbStack.peek();
                    showDirectoryView(target.uri, target.name);
                });
            }
            mBreadcrumbsLayout.addView(crumbView);
        }

        mBreadcrumbsScroll.post(() -> mBreadcrumbsScroll.fullScroll(HorizontalScrollView.FOCUS_RIGHT));
    }

    private void loadDirectory(Uri uri) {
        if (getContext() == null || uri == null)
            return;

        if (mCurrentListingEngine != null) {
            mCurrentListingEngine.abort();
            mCurrentListingEngine = null;
        }

        mDirectoryItems.clear();
        mDirectoryAdapter.notifyDataSetChanged();

        mDirectoryLoadingView.setVisibility(View.VISIBLE);
        mDirectoryEmptyView.setVisibility(View.GONE);
        mDirectoryErrorView.setVisibility(View.GONE);
        mDirectoryRecyclerView.setVisibility(View.GONE);

        try {
            mCurrentListingEngine = ListingEngineFactoryWithUpnp.getListingEngineForUrl(getContext(), uri);
            mCurrentListingEngine.setListener(this);
            mCurrentListingEngine.setFilter(null, null);
            mCurrentListingEngine.setSortOrder(ListingEngine.SortOrder.SORT_BY_NAME_ASC);
            mCurrentListingEngine.start();
        } catch (Throwable t) {
            log.error("loadDirectory: failed to start listing engine for {}", uri, t);
            onListingFatalError(new Exception(t), ListingEngine.ErrorEnum.ERROR_UNKNOWN);
        }
    }

    // ListingEngine.Listener Implementation
    @Override
    public void onListingStart() {
        if (getActivity() == null)
            return;
        getActivity().runOnUiThread(() -> {
            mDirectoryLoadingView.setVisibility(View.VISIBLE);
            mDirectoryEmptyView.setVisibility(View.GONE);
            mDirectoryErrorView.setVisibility(View.GONE);
            mDirectoryRecyclerView.setVisibility(View.GONE);
        });
    }

    @Override
    public void onListingUpdate(List<? extends MetaFile2> files) {
        if (getActivity() == null || files == null)
            return;
        getActivity().runOnUiThread(() -> {
            List<MetaFile2> dirs = new ArrayList<>();
            List<MetaFile2> mediaFiles = new ArrayList<>();

            for (MetaFile2 f : files) {
                if (f.getName() != null && f.getName().startsWith("."))
                    continue; // skip hidden files
                if (f.isDirectory()) {
                    dirs.add(f);
                } else if (isPlayableFile(f)) {
                    mediaFiles.add(f);
                }
            }

            Collections.sort(dirs, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
            Collections.sort(mediaFiles, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));

            mDirectoryItems.clear();
            mDirectoryItems.addAll(dirs);
            mDirectoryItems.addAll(mediaFiles);

            mDirectoryAdapter.notifyDataSetChanged();
            mDirectoryLoadingView.setVisibility(View.GONE);
            mDirectoryRecyclerView.setVisibility(View.VISIBLE);
        });
    }

    @Override
    public void onListingEnd() {
        if (getActivity() == null)
            return;
        getActivity().runOnUiThread(() -> {
            mDirectoryLoadingView.setVisibility(View.GONE);
            if (mDirectoryItems.isEmpty()) {
                mDirectoryRecyclerView.setVisibility(View.GONE);
                mDirectoryEmptyView.setVisibility(View.VISIBLE);
            } else {
                mDirectoryRecyclerView.setVisibility(View.VISIBLE);
                mDirectoryEmptyView.setVisibility(View.GONE);
            }
        });
    }

    @Override
    public void onListingTimeOut() {
        if (getActivity() == null)
            return;
        getActivity().runOnUiThread(() -> {
            mDirectoryLoadingView.setVisibility(View.GONE);
            if (mDirectoryItems.isEmpty()) {
                mDirectoryErrorView.setVisibility(View.VISIBLE);
                mErrorTitle.setText("Connection Timeout");
                mErrorDesc.setText("The server took too long to respond. Please check your network or server address.");
            }
        });
    }

    @Override
    public void onCredentialRequired(Exception e) {
        if (getActivity() == null)
            return;
        getActivity().runOnUiThread(() -> {
            mDirectoryLoadingView.setVisibility(View.GONE);
            mDirectoryRecyclerView.setVisibility(View.GONE);
            mDirectoryErrorView.setVisibility(View.VISIBLE);
            mErrorTitle.setText("Authentication Required");
            mErrorDesc.setText("This server requires a username and password to access files.");
        });
    }

    @Override
    public void onListingFatalError(Exception e, ListingEngine.ErrorEnum errorCode) {
        if (getActivity() == null)
            return;
        getActivity().runOnUiThread(() -> {
            mDirectoryLoadingView.setVisibility(View.GONE);
            mDirectoryRecyclerView.setVisibility(View.GONE);
            mDirectoryErrorView.setVisibility(View.VISIBLE);

            if (errorCode == ListingEngine.ErrorEnum.ERROR_AUTHENTICATION
                    || errorCode == ListingEngine.ErrorEnum.ERROR_NO_PERMISSION) {
                mErrorTitle.setText("Access Denied");
                mErrorDesc.setText("Authentication failed or permission was denied.");
            } else {
                mErrorTitle.setText("Unable to Connect");
                mErrorDesc.setText(
                        "Could not connect to this server or folder. Please check if the device is reachable.");
            }
        });
    }

    @Override
    public void onListingFileInfoUpdate(Uri uri, MetaFile2 metaFile2) {
    }

    private boolean isPlayableFile(MetaFile2 file) {
        if (file == null)
            return false;
        String mime = file.getMimeType();
        if (mime != null && (mime.startsWith("video/") || mime.startsWith("audio/")))
            return true;
        String ext = file.getExtension();
        if (ext != null) {
            ext = ext.toLowerCase(Locale.ROOT);
            return ext.matches("^(mp4|mkv|avi|mov|wmv|flv|webm|m4v|ts|mpg|mpeg|vob|iso|m2ts|3gp)$");
        }
        return false;
    }

    public boolean onBackPressed() {
        if (!mBreadcrumbStack.isEmpty()) {
            mBreadcrumbStack.pop();
            if (!mBreadcrumbStack.isEmpty()) {
                BreadcrumbItem prev = mBreadcrumbStack.peek();
                showDirectoryView(prev.uri, prev.name);
            } else {
                showSourcesView();
            }
            return true;
        }
        return false;
    }

    @Override
    public void onResume() {
        super.onResume();
        if (getView() != null) {
            setupInsets(getView());
        }
        if (mCurrentDirectoryUri == null) {
            loadSources();
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (getActivity() instanceof MainActivity) {
            ((MainActivity) getActivity()).resetNavDockBackdrop();
        }
        if (mCurrentListingEngine != null) {
            mCurrentListingEngine.abort();
            mCurrentListingEngine = null;
        }
    }

    // Open Full-screen Add Storage / Add Share Page
    private void showAddSourceDialog() {
        if (getContext() == null || getActivity() == null)
            return;
        getParentFragmentManager().beginTransaction()
                .setCustomAnimations(R.anim.browser_content_enter, R.anim.browser_content_exit,
                        R.anim.browser_content_pop_enter, R.anim.browser_content_pop_exit)
                .replace(R.id.content, new LucentAddSourceFragment())
                .addToBackStack("add_source")
                .commit();
    }

    private void showServerCredentialsSheet(int defaultType, @Nullable Uri prefillUri) {
        showServerCredentialsSheet(defaultType, prefillUri, null, null);
    }

    private void showServerCredentialsSheet(int defaultType, @Nullable Uri prefillUri,
            @Nullable SourceItem editItem, @Nullable String existingServerId) {
        if (getContext() == null)
            return;
        final boolean isEditMode = (editItem != null && editItem.uri != null);
        if (isEditMode && prefillUri == null) {
            prefillUri = editItem.uri;
        }
        boolean isDark = ThemeManager.getInstance(requireContext()).isBlackTheme();
        BottomSheetDialog dialog = new BottomSheetDialog(requireContext(), R.style.LucentBottomSheetDialogTheme);
        View sheet = LayoutInflater.from(getContext()).inflate(R.layout.dialog_lucent_credentials_sheet, null);
        dialog.setContentView(sheet);

        dialog.setOnShowListener(d -> {
            View bottomSheet = dialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (bottomSheet != null) {
                bottomSheet.setBackgroundColor(Color.TRANSPARENT);
            }
        });

        // Theme colors
        int textPrimary = isDark ? Color.WHITE : Color.parseColor("#FF111318");
        int textSecondary = isDark ? Color.parseColor("#80FFFFFF") : Color.parseColor("#80111318");
        int editTextBg = isDark ? R.drawable.glass_edittext_bg_dark : R.drawable.glass_edittext_bg_light;
        int actionCircleBg = isDark ? R.drawable.glass_circle_action_button : R.drawable.glass_circle_nav_button;
        int pillBg = isDark ? R.drawable.glass_top_pill_bg : R.drawable.glass_top_pill_light_bg;
        int inactivePillBg = isDark ? R.drawable.glass_meta_pill : R.drawable.glass_meta_pill_light;
        int editHintColor = isDark ? Color.parseColor("#4DFFFFFF") : Color.parseColor("#4D111318");

        View sheetRoot = sheet.findViewById(R.id.cred_sheet_root);
        if (sheetRoot != null)
            sheetRoot.setBackgroundResource(
                    isDark ? R.drawable.glass_bottom_sheet_bg : R.drawable.glass_bottom_sheet_bg_light);

        View dragHandle = sheet.findViewById(R.id.cred_drag_handle);
        if (dragHandle != null)
            dragHandle.setBackgroundResource(inactivePillBg);

        TextView title = sheet.findViewById(R.id.cred_sheet_title);
        if (title != null) {
            title.setTextColor(textPrimary);
            if (isEditMode) {
                title.setText("Edit Server");
            }
        }

        ImageView btnClose = sheet.findViewById(R.id.cred_btn_close);
        if (btnClose != null) {
            btnClose.setBackgroundResource(actionCircleBg);
            btnClose.setColorFilter(textPrimary);
            btnClose.setOnClickListener(v -> dialog.dismiss());
        }

        // Labels
        int[] labelIds = { R.id.lbl_protocol, R.id.lbl_server_address, R.id.lbl_server_port, R.id.lbl_server_path,
                R.id.lbl_username, R.id.lbl_password, R.id.lbl_friendly_name };
        for (int lid : labelIds) {
            TextView l = sheet.findViewById(lid);
            if (l != null)
                l.setTextColor(textSecondary);
        }

        // Form Fields
        EditText editAddress = sheet.findViewById(R.id.edit_server_address);
        EditText editPort = sheet.findViewById(R.id.edit_server_port);
        EditText editPath = sheet.findViewById(R.id.edit_server_path);
        EditText editUsername = sheet.findViewById(R.id.edit_username);
        EditText editPassword = sheet.findViewById(R.id.edit_password);
        EditText editFriendlyName = sheet.findViewById(R.id.edit_friendly_name);
        Button btnSubmit = sheet.findViewById(R.id.btn_submit_server);
        ImageView btnTogglePassword = sheet.findViewById(R.id.btn_toggle_password);

        EditText[] fields = { editAddress, editPort, editPath, editUsername, editPassword, editFriendlyName };
        for (EditText et : fields) {
            if (et != null) {
                et.setBackgroundResource(editTextBg);
                et.setTextColor(textPrimary);
                et.setHintTextColor(editHintColor);
            }
        }

        if (btnSubmit != null) {
            btnSubmit.setBackgroundResource(pillBg);
            btnSubmit.setTextColor(textPrimary);
            if (isEditMode) {
                btnSubmit.setText("Save Changes");
            }
        }

        if (btnTogglePassword != null) {
            btnTogglePassword.setColorFilter(textSecondary);
            final boolean[] isPasswordVisible = { false };
            btnTogglePassword.setOnClickListener(v -> {
                isPasswordVisible[0] = !isPasswordVisible[0];
                if (isPasswordVisible[0]) {
                    editPassword.setTransformationMethod(HideReturnsTransformationMethod.getInstance());
                } else {
                    editPassword.setTransformationMethod(PasswordTransformationMethod.getInstance());
                }
                editPassword.setSelection(editPassword.getText().length());
            });
        }

        // Protocol Selector: 6=WebDAV (HTTP), 7=WebDAVS (HTTPS), 4=SMB, 1=SFTP, 0=FTP
        final int[] currentProto = { defaultType };
        TextView tabWebdav = sheet.findViewById(R.id.tab_proto_webdav);
        TextView tabSmb = sheet.findViewById(R.id.tab_proto_smb);
        TextView tabSftp = sheet.findViewById(R.id.tab_proto_sftp);
        TextView tabFtp = sheet.findViewById(R.id.tab_proto_ftp);
        View rowWebdavHttps = sheet.findViewById(R.id.row_webdav_https);
        TextView lblWebdavHttps = sheet.findViewById(R.id.lbl_webdav_https);
        androidx.appcompat.widget.SwitchCompat switchWebdavHttps = sheet.findViewById(R.id.switch_webdav_https);
        if (lblWebdavHttps != null) {
            lblWebdavHttps.setTextColor(textPrimary);
        }

        final boolean[] isUpdatingTabs = { false };
        Runnable updateProtoTabs = () -> {
            int p = currentProto[0];
            boolean isWebdav = (p == 6 || p == 7);
            updateProtoTab(tabWebdav, isWebdav, isDark, pillBg, inactivePillBg, textPrimary, textSecondary);
            updateProtoTab(tabSmb, p == 4, isDark, pillBg, inactivePillBg, textPrimary, textSecondary);
            updateProtoTab(tabSftp, p == 1, isDark, pillBg, inactivePillBg, textPrimary, textSecondary);
            updateProtoTab(tabFtp, p == 0, isDark, pillBg, inactivePillBg, textPrimary, textSecondary);
            if (rowWebdavHttps != null) {
                rowWebdavHttps.setVisibility(isWebdav ? View.VISIBLE : View.GONE);
            }
            if (switchWebdavHttps != null && isWebdav) {
                isUpdatingTabs[0] = true;
                switchWebdavHttps.setChecked(p == 7);
                isUpdatingTabs[0] = false;
            }
        };

        if (switchWebdavHttps != null) {
            switchWebdavHttps.setOnCheckedChangeListener((buttonView, isChecked) -> {
                if (isUpdatingTabs[0]) return;
                if (currentProto[0] == 6 || currentProto[0] == 7) {
                    currentProto[0] = isChecked ? 7 : 6;
                    String curPort = editPort.getText().toString().trim();
                    if (isChecked && (curPort.isEmpty() || "80".equals(curPort) || "10000".equals(curPort))) {
                        editPort.setText("443");
                    } else if (!isChecked && (curPort.isEmpty() || "443".equals(curPort))) {
                        editPort.setText("80");
                    }
                }
            });
        }

        tabWebdav.setOnClickListener(v -> {
            currentProto[0] = (switchWebdavHttps != null && switchWebdavHttps.isChecked()) ? 7 : 6;
            updateProtoTabs.run();
            if (editPort.getText().toString().isEmpty() || editPort.getText().toString().matches("^(21|22|445)$"))
                editPort.setText("10000");
            if (editPath.getText().toString().isEmpty() || editPath.getText().toString().equals("/"))
                editPath.setText("/webdav/family_ott");
        });
        tabSmb.setOnClickListener(v -> {
            currentProto[0] = 4;
            updateProtoTabs.run();
            if (editPort.getText().toString().isEmpty() || editPort.getText().toString().matches("^(21|22|10000)$"))
                editPort.setText("445");
            if (editPath.getText().toString().startsWith("/webdav"))
                editPath.setText("/");
        });
        tabSftp.setOnClickListener(v -> {
            currentProto[0] = 1;
            updateProtoTabs.run();
            if (editPort.getText().toString().isEmpty() || editPort.getText().toString().matches("^(21|445|10000)$"))
                editPort.setText("22");
            if (editPath.getText().toString().startsWith("/webdav"))
                editPath.setText("/");
        });
        tabFtp.setOnClickListener(v -> {
            currentProto[0] = 0;
            updateProtoTabs.run();
            if (editPort.getText().toString().isEmpty() || editPort.getText().toString().matches("^(22|445|10000)$"))
                editPort.setText("21");
            if (editPath.getText().toString().startsWith("/webdav"))
                editPath.setText("/");
        });

        updateProtoTabs.run();

        // Prefill existing values
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(requireContext());
        String existingPassHolder = "";
        if (prefillUri != null) {
            editAddress.setText(prefillUri.getHost() != null ? prefillUri.getHost() : "");
            if (prefillUri.getPort() != -1)
                editPort.setText(String.valueOf(prefillUri.getPort()));
            editPath.setText(prefillUri.getPath() != null ? prefillUri.getPath() : "/");
            editFriendlyName.setText(isEditMode && editItem.name != null ? editItem.name : FileUtils.getName(prefillUri));
            Integer pType = UriUtils.getUriType(prefillUri);
            if (pType != null && pType != -1) {
                currentProto[0] = pType;
                updateProtoTabs.run();
            } else if (prefillUri.getScheme() != null && "webdavs".equalsIgnoreCase(prefillUri.getScheme())) {
                currentProto[0] = 7;
                updateProtoTabs.run();
            }
            NetworkCredentialsDatabase.Credential cred = NetworkCredentialsDatabase.getInstance()
                    .getCredential(prefillUri.toString());
            if (cred != null) {
                editUsername.setText(cred.getUsername());
                if (isEditMode) {
                    existingPassHolder = cred.getPassword() != null ? cred.getPassword() : "";
                    editPassword.setText("");
                    editPassword.setHint("Enter new password (leave blank to keep current)");
                } else {
                    editPassword.setText(cred.getPassword());
                }
            } else if (isEditMode) {
                editPassword.setText("");
                editPassword.setHint("Enter new password (leave blank to keep current)");
            }
        } else {
            // Default prefill: check if WebDAV family OTT or saved prefs
            String savedHost = prefs.getString("NET_LATEST_ADDRESS", "130.210.49.153");
            int savedPort = prefs.getInt("NET_LATEST_PORT", 10000);
            String savedPath = prefs.getString("NET_LATEST_PATH", "/webdav/family_ott");
            String savedUser = prefs.getString("NET_LATEST_USERNAME", "ssk");

            if (currentProto[0] == 6) {
                editAddress.setText(savedHost);
                editPort.setText(String.valueOf(savedPort));
                editPath.setText(savedPath);
                editUsername.setText(savedUser);
                editFriendlyName.setText("Family OTT");
            } else {
                editPath.setText("/");
            }
        }

        final String existingPasswordForEdit = existingPassHolder;
        btnSubmit.setOnClickListener(v -> {
            String host = editAddress.getText().toString().trim();
            if (host.isEmpty()) {
                Toast.makeText(requireContext(), "Please enter server address / IP", Toast.LENGTH_SHORT).show();
                return;
            }

            int port = -1;
            String portStr = editPort.getText().toString().trim();
            if (!portStr.isEmpty()) {
                try {
                    port = Integer.parseInt(portStr);
                } catch (Exception ignored) {
                }
            }

            String path = editPath.getText().toString().trim();
            if (path.isEmpty())
                path = "/";
            if (!path.startsWith("/"))
                path = "/" + path;

            String username = editUsername.getText().toString().trim();
            String enteredPassword = editPassword.getText().toString();
            String password = (isEditMode && enteredPassword.isEmpty()) ? existingPasswordForEdit : enteredPassword;
            String alias = editFriendlyName.getText().toString().trim();

            int type = currentProto[0];
            String scheme = UriUtils.getTypeUri(type);
            if (port == -1) {
                port = MetaFile2Factory.defaultPortForProtocol(scheme);
            }

            String uriToBuild = scheme + "://" + host + (port != -1 ? ":" + port : "") + path;
            Uri uri = Uri.parse(uriToBuild);
            final int finalPort = port;
            final String finalPath = path;
            final String finalOriginalBtnText = btnSubmit.getText() != null ? btnSubmit.getText().toString() : "Save";
            btnSubmit.setEnabled(false);
            btnSubmit.setText("Testing...");

            java.util.concurrent.Executors.newSingleThreadExecutor().execute(() -> {
                String testError = testSourceConnectionBlocking(type, scheme, host, finalPort, finalPath, username, password, uriToBuild);
                if (!isAdded() || getActivity() == null) return;
                requireActivity().runOnUiThread(() -> {
                    if (!isAdded() || !dialog.isShowing()) return;
                    if (testError != null) {
                        btnSubmit.setEnabled(true);
                        btnSubmit.setText(finalOriginalBtnText);
                        Toast.makeText(requireContext(), testError, Toast.LENGTH_LONG).show();
                        return;
                    }

                    // Connection verified — persist locally & in Firestore
                    if (isEditMode && !editItem.uri.toString().equals(uriToBuild)) {
                        try {
                            NetworkCredentialsDatabase.getInstance().deleteCredential(editItem.uri.toString());
                        } catch (Throwable ignored) {}
                    }
                    NetworkCredentialsDatabase.Credential cred = new NetworkCredentialsDatabase.Credential(username, password,
                            uriToBuild, "", true);
                    NetworkCredentialsDatabase.getInstance().saveCredential(cred);

                    String name = !alias.isEmpty() ? alias : FileUtils.getName(uri);
                    if (name == null || name.isEmpty() || name.equals("/"))
                        name = host;

                    if (isEditMode) {
                        if (editItem.shortcutId != -1) {
                            ShortcutDbAdapter.VIDEO.deleteShortcut(requireContext(), editItem.shortcutId);
                        }
                        ShortcutDb.STATIC.removeShortcut(requireContext(), editItem.uri);
                        ShortcutDbAdapter.Shortcut shortcut = new ShortcutDbAdapter.Shortcut(name, uriToBuild);
                        ShortcutDbAdapter.VIDEO.addShortcut(requireContext(), shortcut);
                        try {
                            com.archos.mediacenter.video.sync.FirebaseSyncManager fsm = com.archos.mediacenter.video.sync.FirebaseSyncManager.getInstance(requireContext());
                            fsm.updateSourceDetails(existingServerId, editItem.uri.toString(), uriToBuild, username, password, name);
                        } catch (Throwable ignored) {}
                        Toast.makeText(requireContext(), "Source updated: " + name, Toast.LENGTH_SHORT).show();
                    } else {
                        ShortcutDbAdapter.Shortcut shortcut = new ShortcutDbAdapter.Shortcut(name, uriToBuild);
                        ShortcutDbAdapter.VIDEO.addShortcut(requireContext(), shortcut);

                        boolean cloudSynced = false;
                        try {
                            com.archos.mediacenter.video.sync.FirebaseSyncManager fsm = com.archos.mediacenter.video.sync.FirebaseSyncManager.getInstance(requireContext());
                            fsm.recordUserAddedOnlineSource(uriToBuild);
                            String serverId = fsm.getServerIdForShortcut(uriToBuild);
                            if (fsm.getRealCurrentUser() != null && !serverId.isEmpty()) {
                                cloudSynced = true;
                            }
                            fsm.startServerSync(serverId, uriToBuild);
                            fsm.scanAndScrapeServerMedia(serverId, uriToBuild);
                        } catch (Throwable ignored) {}
                        if (!cloudSynced) {
                            NetworkScanner.scanVideos(requireContext(), uri);
                        }

                        Toast.makeText(requireContext(), "Source added: " + name, Toast.LENGTH_SHORT).show();
                    }
                    dialog.dismiss();

                    loadSources();

                    if (mCurrentDirectoryUri != null) {
                        loadDirectory(mCurrentDirectoryUri);
                    }
                });
            });
        });

        dialog.show();
    }

    @Nullable
    private String testSourceConnectionBlocking(int type, String scheme, String host, int port,
            String path, String username, String password, String fullUri) {
        if (type == 6 || type == 7) {
            String httpScheme = (type == 7) ? "https" : "http";
            String normalizedPath = path.endsWith("/") ? path : (path + "/");
            String testUrl = httpScheme + "://" + host + (port > 0 ? ":" + port : "") + normalizedPath;
            okhttp3.OkHttpClient client = new okhttp3.OkHttpClient.Builder()
                    .connectTimeout(7, java.util.concurrent.TimeUnit.SECONDS)
                    .readTimeout(7, java.util.concurrent.TimeUnit.SECONDS)
                    .build();
            try {
                okhttp3.Request.Builder rb = new okhttp3.Request.Builder()
                        .url(testUrl)
                        .method("PROPFIND", null)
                        .header("Depth", "0");
                if (username != null && !username.isEmpty()) {
                    rb.header("Authorization", okhttp3.Credentials.basic(username, password != null ? password : ""));
                }
                try (okhttp3.Response resp = client.newCall(rb.build()).execute()) {
                    int code = resp.code();
                    if (code == 200 || code == 206 || code == 207) {
                        return null;
                    }
                    if (code == 401 || code == 403) {
                        return "Authentication failed (" + code + ") - check username/password";
                    }
                    if (code == 404) {
                        return "Path not found on server (404)";
                    }
                    if (code == 405) {
                        // Fallback to GET if server rejects PROPFIND
                        okhttp3.Request.Builder gb = new okhttp3.Request.Builder().url(testUrl).get();
                        if (username != null && !username.isEmpty()) {
                            gb.header("Authorization", okhttp3.Credentials.basic(username, password != null ? password : ""));
                        }
                        try (okhttp3.Response gResp = client.newCall(gb.build()).execute()) {
                            int gCode = gResp.code();
                            if (gCode >= 200 && gCode < 300) return null;
                            return "Server returned HTTP " + gCode;
                        }
                    }
                    return "Server returned HTTP " + code;
                }
            } catch (Throwable t) {
                return "Connection failed: " + (t.getMessage() != null ? t.getMessage() : t.getClass().getSimpleName());
            }
        } else {
            NetworkCredentialsDatabase ncd = NetworkCredentialsDatabase.getInstance();
            NetworkCredentialsDatabase.Credential prev = ncd.getCredential(fullUri);
            try {
                ncd.saveCredential(new NetworkCredentialsDatabase.Credential(username, password, fullUri, "", false));
                com.archos.filecorelibrary.RawLister lister = com.archos.filecorelibrary.RawListerFactory.getRawListerForUrl(Uri.parse(fullUri));
                lister.getFileList();
                return null;
            } catch (Throwable t) {
                return "Connection failed: " + (t.getMessage() != null ? t.getMessage() : t.getClass().getSimpleName());
            } finally {
                try {
                    if (prev != null) ncd.saveCredential(prev);
                    else ncd.deleteCredential(fullUri);
                } catch (Throwable ignored) {}
            }
        }
    }

    private void updateProtoTab(TextView tab, boolean isSelected, boolean isDark, int activeBg, int inactiveBg,
            int activeText, int inactiveText) {
        if (tab == null)
            return;
        tab.setBackgroundResource(isSelected ? activeBg : inactiveBg);
        tab.setTextColor(isSelected ? activeText : inactiveText);
    }

    // Sources Adapter
    private class SourcesAdapter extends RecyclerView.Adapter<SourcesAdapter.SourceViewHolder> {

        @NonNull
        @Override
        public SourceViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.lucent_item_source_card, parent,
                    false);
            return new SourceViewHolder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull SourceViewHolder holder, int position) {
            SourceItem item = mSourceList.get(position);
            holder.bind(item);
        }

        @Override
        public int getItemCount() {
            return mSourceList.size();
        }

        class SourceViewHolder extends RecyclerView.ViewHolder {
            View root;
            View iconContainer;
            ImageView icon;
            TextView name;
            TextView detail;
            ImageView btnMore;
            ImageView chevron;

            SourceViewHolder(View v) {
                super(v);
                root = v.findViewById(R.id.source_card_root);
                iconContainer = v.findViewById(R.id.source_icon_container);
                icon = v.findViewById(R.id.source_icon);
                name = v.findViewById(R.id.source_name);
                detail = v.findViewById(R.id.source_detail);
                btnMore = v.findViewById(R.id.btn_source_more);
                chevron = v.findViewById(R.id.source_chevron);
            }

            void bind(SourceItem item) {
                boolean isDark = ThemeManager.getInstance(requireContext()).isBlackTheme();
                int accentColor = isDark ? Color.parseColor("#FF7C5CFC") : Color.parseColor("#FF6366F1");
                int actionCircleBg = isDark ? R.drawable.search_back_btn_bg_dark : R.drawable.search_back_btn_bg_light;

                root.setBackgroundResource(isDark ? R.drawable.bg_grouped_card_dark : R.drawable.bg_grouped_card_light);
                name.setTextColor(isDark ? Color.WHITE : Color.parseColor("#111318"));
                detail.setTextColor(isDark ? Color.parseColor("#8E929B") : Color.parseColor("#5A6070"));

                name.setText(item.name);
                String scheme = item.uri.getScheme();
                String schemeTag = (scheme != null) ? scheme.toUpperCase(Locale.ROOT) : "SHARE";
                String uriStr = item.uri.toString();
                if (PrivateMode.isActive()) {
                    if (PrivateMode.isEphemeralSource(uriStr)) {
                        schemeTag = "⚡ EPHEMERAL • " + schemeTag;
                    } else if (PrivateMode.isPrivateVaultSource(requireContext(), uriStr)) {
                        schemeTag = "🔒 PRIVATE VAULT • " + schemeTag;
                    }
                }
                detail.setText(schemeTag + " • " + (item.friendlyUri != null ? item.friendlyUri : uriStr));

                if (scheme != null && "file".equalsIgnoreCase(scheme)) {
                    icon.setImageResource(R.drawable.ic_internal_storage);
                } else {
                    icon.setImageResource(R.drawable.ic_server_storage);
                }
                icon.setColorFilter(accentColor);
                if (iconContainer != null)
                    iconContainer.setBackgroundResource(actionCircleBg);

                root.setOnClickListener(v -> enterSource(item));

                btnMore.setVisibility(View.VISIBLE);
                btnMore.setBackgroundResource(actionCircleBg);
                btnMore.setColorFilter(isDark ? Color.WHITE : Color.parseColor("#FF111318"));
                btnMore.setOnClickListener(v -> showSourceContextMenu(v, item));

                if (chevron != null) {
                    chevron.setColorFilter(isDark ? Color.parseColor("#8E929B") : Color.parseColor("#5A6070"));
                }
            }

            private void showSourceContextMenu(View anchor, SourceItem item) {
                String serverId = "";
                boolean canEdit = false;
                try {
                    com.archos.mediacenter.video.sync.FirebaseSyncManager fsm = com.archos.mediacenter.video.sync.FirebaseSyncManager.getInstance(requireContext());
                    serverId = fsm.getServerIdForShortcut(item.uri.toString());
                    canEdit = fsm.canEditSource(serverId, item.uri.toString());
                } catch (Throwable ignored) {}
                final String finalServerId = serverId;

                LiquidGlassMenu popup = new LiquidGlassMenu(anchor.getContext(), anchor);
                popup.add(1, "Rescan Videos", R.drawable.ic_refresh_glass);
                if (canEdit) {
                    popup.add(4, "Edit Source", R.drawable.ic_cog_outline);
                }
                if (!serverId.isEmpty()) {
                    popup.add(3, "Cloud ID: " + serverId, R.drawable.cloud_24px);
                }
                popup.add(2, "Remove Source", R.drawable.ic_infuse_trash);
                popup.setOnMenuItemClickListener(menuItem -> {
                    if (menuItem.getItemId() == 4) {
                        Integer pType = UriUtils.getUriType(item.uri);
                        showServerCredentialsSheet(pType != null && pType != -1 ? pType : 6, item.uri, item, finalServerId);
                        return true;
                    } else if (menuItem.getItemId() == 1) {
                        NetworkScanner.scanVideos(requireContext(), item.uri);
                        Toast.makeText(requireContext(), "Rescanning " + item.name + "...", Toast.LENGTH_SHORT).show();
                        return true;
                    } else if (menuItem.getItemId() == 3) {
                        android.content.ClipboardManager clipboard = (android.content.ClipboardManager)
                                requireContext().getSystemService(Context.CLIPBOARD_SERVICE);
                        if (clipboard != null) {
                            clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Server ID", finalServerId));
                            Toast.makeText(requireContext(), "Cloud Server ID copied: " + finalServerId, Toast.LENGTH_SHORT).show();
                        }
                        return true;
                    } else if (menuItem.getItemId() == 2) {
                        if (item.shortcutId != -1) {
                            ShortcutDbAdapter.VIDEO.deleteShortcut(requireContext(), item.shortcutId);
                        }
                        ShortcutDb.STATIC.removeShortcut(requireContext(), item.uri);
                        try {
                            com.archos.mediacenter.video.sync.FirebaseSyncManager.getInstance(requireContext())
                                    .removeUserAddedOnlineSource(item.uri != null ? item.uri.toString() : null);
                            com.archos.mediacenter.video.sync.FirebaseSyncManager.getInstance(requireContext())
                                    .stopServerSync(finalServerId);
                        } catch (Throwable ignored) {}
                        Toast.makeText(requireContext(), "Removed " + item.name, Toast.LENGTH_SHORT).show();
                        loadSources();
                        return true;
                    }
                    return false;
                });
                popup.show();
            }
        }
    }

    // Directory Explorer Adapter
    private class DirectoryAdapter extends RecyclerView.Adapter<DirectoryAdapter.FileViewHolder> {

        @NonNull
        @Override
        public FileViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.lucent_item_file_row, parent, false);
            return new FileViewHolder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull FileViewHolder holder, int position) {
            MetaFile2 item = mDirectoryItems.get(position);
            holder.bind(item);
        }

        @Override
        public int getItemCount() {
            return mDirectoryItems.size();
        }

        class FileViewHolder extends RecyclerView.ViewHolder {
            View root;
            View iconContainer;
            ImageView icon;
            TextView name;
            TextView meta;
            ImageView chevron;
            ImageView btnMore;

            FileViewHolder(View v) {
                super(v);
                root = v.findViewById(R.id.file_row_root);
                iconContainer = v.findViewById(R.id.file_icon_container);
                icon = v.findViewById(R.id.file_icon);
                name = v.findViewById(R.id.file_name);
                meta = v.findViewById(R.id.file_meta);
                chevron = v.findViewById(R.id.file_chevron);
                btnMore = v.findViewById(R.id.btn_file_more);
            }

            void bind(MetaFile2 file) {
                boolean isDark = ThemeManager.getInstance(requireContext()).isBlackTheme();
                int accentColor = isDark ? Color.parseColor("#FF7C5CFC") : Color.parseColor("#FF6366F1");
                int actionCircleBg = isDark ? R.drawable.search_back_btn_bg_dark : R.drawable.search_back_btn_bg_light;

                root.setBackgroundResource(isDark ? R.drawable.bg_grouped_card_dark : R.drawable.bg_grouped_card_light);
                name.setTextColor(isDark ? Color.WHITE : Color.parseColor("#111318"));
                meta.setTextColor(isDark ? Color.parseColor("#8E929B") : Color.parseColor("#5A6070"));
                if (iconContainer != null)
                    iconContainer.setBackgroundResource(actionCircleBg);

                name.setText(file.getName());

                if (file.isDirectory()) {
                    icon.setImageResource(R.drawable.ic_glass_folder);
                    icon.setColorFilter(accentColor);
                    meta.setText("Folder");
                    chevron.setVisibility(View.VISIBLE);
                    chevron.setColorFilter(isDark ? Color.parseColor("#8E929B") : Color.parseColor("#5A6070"));
                    btnMore.setVisibility(View.GONE);

                    root.setOnClickListener(v -> enterDirectory(file));
                } else {
                    icon.setImageResource(R.drawable.ic_lucent_glass_play);
                    icon.setColorFilter(null); // Clear filter to show vibrant native glass play ribbon

                    String sizeStr = Formatter.formatFileSize(root.getContext(), file.length());
                    String dateStr = "";
                    if (file.lastModified() > 0) {
                        SimpleDateFormat sdf = new SimpleDateFormat("MMM d, yyyy", Locale.getDefault());
                        dateStr = " • " + sdf.format(new Date(file.lastModified()));
                    }
                    meta.setText(sizeStr + dateStr);

                    chevron.setVisibility(View.GONE);
                    btnMore.setVisibility(View.VISIBLE);
                    btnMore.setBackgroundResource(actionCircleBg);
                    btnMore.setColorFilter(isDark ? Color.WHITE : Color.parseColor("#111318"));

                    root.setOnClickListener(v -> playFile(file));
                    btnMore.setOnClickListener(v -> showFileMenu(v, file));
                }
            }

            private void playFile(MetaFile2 file) {
                try {
                    PlayUtils.openAnyFile(file, getActivity());
                } catch (Throwable t) {
                    log.error("playFile error", t);
                    Toast.makeText(requireContext(), "Could not open video", Toast.LENGTH_SHORT).show();
                }
            }

            private void showFileMenu(View anchor, MetaFile2 file) {
                LiquidGlassMenu popup = new LiquidGlassMenu(anchor.getContext(), anchor);
                popup.add(1, "Play Video", R.drawable.ic_player_play_crisp);
                popup.add(2, "Rescan File", R.drawable.ic_refresh_glass);
                popup.setOnMenuItemClickListener(menuItem -> {
                    if (menuItem.getItemId() == 1) {
                        playFile(file);
                        return true;
                    } else if (menuItem.getItemId() == 2) {
                        NetworkScanner.scanVideos(requireContext(), file.getUri());
                        Toast.makeText(requireContext(), "Scanning video metadata...", Toast.LENGTH_SHORT).show();
                        return true;
                    }
                    return false;
                });
                popup.show();
            }
        }
    }
}
