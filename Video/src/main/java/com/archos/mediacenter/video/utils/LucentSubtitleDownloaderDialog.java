// Copyright 2023 Courville Software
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

import android.app.Activity;
import android.app.Dialog;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.preference.PreferenceManager;

import com.archos.environment.ArchosUtils;
import com.archos.environment.NetworkState;
import com.archos.filecorelibrary.FileEditor;
import com.archos.filecorelibrary.FileEditorFactory;
import com.archos.filecorelibrary.FileUtils;
import com.archos.filecorelibrary.MetaFile2;
import com.archos.filecorelibrary.MetaFile2Factory;
import com.archos.mediacenter.filecoreextension.UriUtils;
import com.archos.mediacenter.filecoreextension.upnp2.MetaFileFactoryWithUpnp;
import com.archos.mediacenter.utils.MediaUtils;
import com.archos.mediacenter.utils.videodb.VideoDbInfo;
import com.archos.mediacenter.video.R;
import com.archos.mediaprovider.ArchosMediaIntent;
import com.archos.mediaprovider.video.VideoStore;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.MalformedURLException;
import java.net.URL;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static com.archos.filecorelibrary.FileUtils.removeFileSlashSlash;

/**
 * Modern glassmorphic OpenSubtitles downloader dialog.
 * Runs directly inside the calling Activity's window so it never triggers an orientation change.
 */
public class LucentSubtitleDownloaderDialog {

    private static final Logger log = LoggerFactory.getLogger(LucentSubtitleDownloaderDialog.class);
    private static final int ACCENT_COLOR = Color.parseColor("#7C5CFC");

    private final Activity mActivity;
    private final String mFileUrl;
    private final String mFriendlyFileName;
    private final Runnable mOnDownloaded;
    private final Runnable mOnDismissed;

    private final SharedPreferences mSharedPreferences;
    private final File mSubsDir;
    private final Handler mHandler = new Handler(Looper.getMainLooper());
    private final ArrayList<String> mLanguages;
    private final ExecutorService mExecutor = Executors.newSingleThreadExecutor();

    private Dialog mDialog;
    private volatile boolean mDismissed = false;
    private volatile boolean mIsDownloading = false;
    private boolean mLoggedIn = false;
    private boolean mIsDark = true;

    private LinearLayout mCardView;
    private TextView mTvTitle;
    private TextView mTvVideoName;
    private TextView mTvLangBadge;
    private EditText mEtSearch;
    private TextView mBtnSearch;
    private ListView mListView;
    private View mLoadingView;
    private TextView mTvLoadingMsg;
    private View mEmptyView;
    private TextView mTvEmptyTitle;
    private TextView mTvEmptyDesc;
    private TextView mBtnRetry;
    private TextView mTvFooter;

    private final ArrayList<OpenSubtitlesSearchResult> mSearchResults = new ArrayList<>();
    private SubtitleResultAdapter mAdapter;

    public static Dialog show(Activity activity, String fileUrl, String friendlyFileName,
                              Runnable onDownloaded, Runnable onDismissed) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()
                || fileUrl == null || fileUrl.isEmpty()) {
            if (onDismissed != null) onDismissed.run();
            return null;
        }
        LucentSubtitleDownloaderDialog instance = new LucentSubtitleDownloaderDialog(
                activity, fileUrl, friendlyFileName, onDownloaded, onDismissed);
        instance.showInternal();
        return instance.mDialog;
    }

    private LucentSubtitleDownloaderDialog(Activity activity, String fileUrl, String friendlyFileName,
                                           Runnable onDownloaded, Runnable onDismissed) {
        mActivity = activity;
        mFileUrl = fileUrl;
        mFriendlyFileName = friendlyFileName;
        mOnDownloaded = onDownloaded;
        mOnDismissed = onDismissed;
        mSharedPreferences = PreferenceManager.getDefaultSharedPreferences(activity);
        mSubsDir = MediaUtils.getSubsDir(activity);
        mLanguages = getSubLangValue();
    }

    private void showInternal() {
        mDialog = new Dialog(mActivity, android.R.style.Theme_Translucent_NoTitleBar_Fullscreen);
        mDialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        View root = LayoutInflater.from(mActivity).inflate(R.layout.activity_subtitles_downloader, null);
        mDialog.setContentView(root);

        Window window = mDialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                    | WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN);
        }

        mDialog.setCancelable(true);
        mDialog.setOnDismissListener(d -> {
            mDismissed = true;
            mExecutor.shutdownNow();
            logOut();
            if (mOnDismissed != null) mOnDismissed.run();
        });

        initViews(root);
        applyTheme(root);
        adjustCardSize();
        mDialog.show();
        startAutoSearch();
    }

    private void dismiss() {
        if (mDialog != null && mDialog.isShowing()) {
            mDialog.dismiss();
        }
    }

    private void initViews(View root) {
        View backdrop = root.findViewById(R.id.sub_downloader_backdrop);
        mCardView = root.findViewById(R.id.sub_downloader_card);
        mTvTitle = root.findViewById(R.id.tv_sub_title);
        mTvVideoName = root.findViewById(R.id.tv_sub_video_name);
        mTvLangBadge = root.findViewById(R.id.tv_sub_lang_badge);
        ImageButton btnClose = root.findViewById(R.id.btn_sub_close);
        mEtSearch = root.findViewById(R.id.et_sub_search);
        mBtnSearch = root.findViewById(R.id.btn_sub_search);
        mListView = root.findViewById(R.id.lv_sub_results);
        mLoadingView = root.findViewById(R.id.sub_loading_view);
        mTvLoadingMsg = root.findViewById(R.id.tv_sub_loading_msg);
        mEmptyView = root.findViewById(R.id.sub_empty_view);
        mTvEmptyTitle = root.findViewById(R.id.tv_sub_empty_title);
        mTvEmptyDesc = root.findViewById(R.id.tv_sub_empty_desc);
        mBtnRetry = root.findViewById(R.id.btn_sub_retry);
        mTvFooter = root.findViewById(R.id.tv_sub_footer);

        String displayName = getFriendlyFilename(mFileUrl);
        mTvVideoName.setText(displayName);
        mTvLangBadge.setText(TextUtils.join(", ", mLanguages).toUpperCase(Locale.ROOT));
        mEtSearch.setText(cleanTitleForSearch(displayName));

        backdrop.setOnClickListener(v -> {
            if (!mIsDownloading) dismiss();
        });
        btnClose.setOnClickListener(v -> dismiss());

        mBtnSearch.setOnClickListener(v -> triggerManualSearch());
        mEtSearch.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH
                    || (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER && event.getAction() == KeyEvent.ACTION_DOWN)) {
                triggerManualSearch();
                return true;
            }
            return false;
        });

        mBtnRetry.setOnClickListener(v -> {
            String q = mEtSearch.getText() != null ? mEtSearch.getText().toString().trim() : "";
            if (!q.isEmpty()) {
                startManualSearch(q);
            } else {
                startAutoSearch();
            }
        });

        mAdapter = new SubtitleResultAdapter();
        mListView.setAdapter(mAdapter);
        mListView.setOnItemClickListener((parent, view, position, id) -> {
            if (mIsDownloading || position < 0 || position >= mSearchResults.size()) return;
            startDownloadSelected(mSearchResults.get(position));
        });
    }

    private void applyTheme(View root) {
        mIsDark = ThemeManager.getInstance(mActivity).isBlackTheme();
        float density = mActivity.getResources().getDisplayMetrics().density;

        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setCornerRadius(20f * density);
        cardBg.setColor(mIsDark ? Color.parseColor("#EE14161D") : Color.parseColor("#F5FFFFFF"));
        cardBg.setStroke((int) (1f * density), mIsDark ? Color.parseColor("#2AFFFFFF") : Color.parseColor("#1A000000"));
        mCardView.setBackground(cardBg);

        int textPrimary = mIsDark ? Color.WHITE : Color.parseColor("#111318");
        int textSecondary = mIsDark ? Color.parseColor("#99FFFFFF") : Color.parseColor("#667085");
        int surfaceTint = mIsDark ? Color.parseColor("#1AFFFFFF") : Color.parseColor("#0D000000");

        mTvTitle.setTextColor(textPrimary);
        mTvVideoName.setTextColor(textSecondary);
        mTvLoadingMsg.setTextColor(textSecondary);
        mTvEmptyTitle.setTextColor(textPrimary);
        mTvEmptyDesc.setTextColor(textSecondary);
        mTvFooter.setTextColor(textSecondary);

        ImageView headerIcon = root.findViewById(R.id.iv_sub_header_icon);
        if (headerIcon != null) headerIcon.setColorFilter(ACCENT_COLOR);

        ImageView searchIcon = root.findViewById(R.id.iv_sub_search_icon);
        if (searchIcon != null) searchIcon.setColorFilter(textSecondary);

        ProgressBar pb = root.findViewById(R.id.sub_progress_bar);
        if (pb != null) pb.setIndeterminateTintList(ColorStateList.valueOf(ACCENT_COLOR));

        GradientDrawable langBg = new GradientDrawable();
        langBg.setCornerRadius(13f * density);
        langBg.setColor(Color.parseColor("#337C5CFC"));
        langBg.setStroke((int) (1f * density), Color.parseColor("#667C5CFC"));
        mTvLangBadge.setBackground(langBg);
        mTvLangBadge.setTextColor(mIsDark ? Color.parseColor("#D4C8FF") : ACCENT_COLOR);

        View searchContainer = root.findViewById(R.id.sub_search_bar_container);
        GradientDrawable searchBg = new GradientDrawable();
        searchBg.setCornerRadius(12f * density);
        searchBg.setColor(surfaceTint);
        searchBg.setStroke((int) (1f * density), mIsDark ? Color.parseColor("#1FFFFFFF") : Color.parseColor("#1A000000"));
        searchContainer.setBackground(searchBg);

        mEtSearch.setTextColor(textPrimary);
        mEtSearch.setHintTextColor(mIsDark ? Color.parseColor("#66FFFFFF") : Color.parseColor("#98A2B3"));

        mBtnSearch.setBackground(createAccentPillDrawable(density, 8f));
        mBtnRetry.setBackground(createAccentPillDrawable(density, 17f));
    }

    private RippleDrawable createAccentPillDrawable(float density, float radiusDp) {
        GradientDrawable normal = new GradientDrawable();
        normal.setCornerRadius(radiusDp * density);
        normal.setColor(ACCENT_COLOR);
        return new RippleDrawable(ColorStateList.valueOf(Color.parseColor("#40FFFFFF")), normal, null);
    }

    private RippleDrawable createItemBackground(float density) {
        GradientDrawable normal = new GradientDrawable();
        normal.setCornerRadius(12f * density);
        normal.setColor(mIsDark ? Color.parseColor("#14FFFFFF") : Color.parseColor("#0A000000"));
        normal.setStroke((int) (0.75f * density), mIsDark ? Color.parseColor("#18FFFFFF") : Color.parseColor("#12000000"));
        ColorStateList rippleColor = ColorStateList.valueOf(Color.parseColor("#337C5CFC"));
        return new RippleDrawable(rippleColor, normal, null);
    }

    private void adjustCardSize() {
        if (mCardView == null) return;
        DisplayMetrics dm = mActivity.getResources().getDisplayMetrics();
        boolean isLandscape = dm.widthPixels > dm.heightPixels;
        int maxW = isLandscape ? (int) Math.min(dm.widthPixels * 0.82f, 640 * dm.density)
                : (int) Math.min(dm.widthPixels * 0.94f, 520 * dm.density);
        int maxH = isLandscape ? (int) Math.min(dm.heightPixels * 0.82f, 420 * dm.density)
                : (int) Math.min(dm.heightPixels * 0.75f, 560 * dm.density);

        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) mCardView.getLayoutParams();
        lp.width = maxW;
        lp.height = maxH;
        mCardView.setLayoutParams(lp);
    }

    private void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) mActivity.getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null && mEtSearch != null) {
            imm.hideSoftInputFromWindow(mEtSearch.getWindowToken(), 0);
        }
    }

    private void triggerManualSearch() {
        hideKeyboard();
        String query = mEtSearch.getText() != null ? mEtSearch.getText().toString().trim() : "";
        if (query.isEmpty()) {
            Toast.makeText(mActivity, "Enter a title to search", Toast.LENGTH_SHORT).show();
            return;
        }
        startManualSearch(query);
    }

    private void showLoading(String message) {
        if (isDead()) return;
        mLoadingView.setVisibility(View.VISIBLE);
        mTvLoadingMsg.setText(message);
        mListView.setVisibility(View.GONE);
        mEmptyView.setVisibility(View.GONE);
        mTvFooter.setVisibility(View.GONE);
    }

    private void showResults(ArrayList<OpenSubtitlesSearchResult> results) {
        if (isDead()) return;
        mLoadingView.setVisibility(View.GONE);
        mEmptyView.setVisibility(View.GONE);
        mSearchResults.clear();
        if (results != null) mSearchResults.addAll(results);
        mAdapter.notifyDataSetChanged();
        mListView.setVisibility(View.VISIBLE);

        String quotaText = OpenSubtitlesApiHelper.getRemainingDownloads() > 0
                ? " • " + OpenSubtitlesApiHelper.getRemainingDownloads() + "/" + OpenSubtitlesApiHelper.getAllowedDownloads() + " downloads left"
                : "";
        mTvFooter.setText(mSearchResults.size() + (mSearchResults.size() == 1 ? " subtitle found" : " subtitles found") + " • Tap to download" + quotaText);
        mTvFooter.setVisibility(View.VISIBLE);
    }

    private void showEmpty(String title, String description) {
        if (isDead()) return;
        mLoadingView.setVisibility(View.GONE);
        mListView.setVisibility(View.GONE);
        mTvFooter.setVisibility(View.GONE);
        mEmptyView.setVisibility(View.VISIBLE);
        mTvEmptyTitle.setText(title);
        mTvEmptyDesc.setText(description);
    }

    private void startAutoSearch() {
        if (!NetworkState.isNetworkConnected(mActivity)) {
            showEmpty(mActivity.getString(R.string.dialog_subloader_nonetwork_title),
                    mActivity.getString(R.string.dialog_subloader_nonetwork_message));
            return;
        }
        showLoading(mActivity.getString(R.string.dialog_subloader_connecting));
        mExecutor.execute(() -> {
            if (!ensureLoggedIn()) return;
            runOnUi(() -> showLoading("Searching OpenSubtitles..."));
            OpenSubtitlesQueryParams fileInfo = getFileInfo(mFileUrl);
            if (fileInfo != null && fileInfo.isShow() && fileInfo.getShowTitle() != null && !fileInfo.getShowTitle().isEmpty()) {
                StringBuilder suggestedSb = new StringBuilder(fileInfo.getShowTitle());
                if (fileInfo.getSeasonNumber() != null && fileInfo.getSeasonNumber() > 0
                        && fileInfo.getEpisodeNumber() != null && fileInfo.getEpisodeNumber() > 0) {
                    suggestedSb.append(String.format(Locale.ROOT, " S%02dE%02d",
                            fileInfo.getSeasonNumber(), fileInfo.getEpisodeNumber()));
                }
                final String suggested = suggestedSb.toString();
                runOnUi(() -> {
                    if (mEtSearch != null) mEtSearch.setText(suggested);
                });
            }
            String languagesString = TextUtils.join(",", mLanguages);
            try {
                ArrayList<OpenSubtitlesSearchResult> results = OpenSubtitlesApiHelper.searchSubtitle(fileInfo, languagesString);
                handleSearchResults(results);
            } catch (Throwable e) {
                log.error("startAutoSearch: caught Throwable", e);
                OpenSubtitlesApiHelper.persistStatus(mActivity.getApplicationContext(), OpenSubtitlesApiHelper.OS_STATUS_NETWORK_ERROR, -1, -1, "");
                runOnUi(() -> showEmpty(mActivity.getString(R.string.toast_subloader_service_unreachable),
                        "Could not reach OpenSubtitles. Check your connection and try again."));
            }
        });
    }

    private void startManualSearch(final String query) {
        if (!NetworkState.isNetworkConnected(mActivity)) {
            showEmpty(mActivity.getString(R.string.dialog_subloader_nonetwork_title),
                    mActivity.getString(R.string.dialog_subloader_nonetwork_message));
            return;
        }
        showLoading("Searching \"" + query + "\"...");
        mExecutor.execute(() -> {
            if (!ensureLoggedIn()) return;
            String languagesString = TextUtils.join(",", mLanguages);
            try {
                ArrayList<OpenSubtitlesSearchResult> results = OpenSubtitlesApiHelper.searchSubtitleByQuery(query, languagesString);
                handleSearchResults(results);
            } catch (Throwable e) {
                log.error("startManualSearch: caught Throwable", e);
                OpenSubtitlesApiHelper.persistStatus(mActivity.getApplicationContext(), OpenSubtitlesApiHelper.OS_STATUS_NETWORK_ERROR, -1, -1, "");
                runOnUi(() -> showEmpty(mActivity.getString(R.string.toast_subloader_service_unreachable),
                        "Could not reach OpenSubtitles. Check your connection and try again."));
            }
        });
    }

    private void handleSearchResults(ArrayList<OpenSubtitlesSearchResult> results) {
        if (results == null) {
            int qr = OpenSubtitlesApiHelper.getLastQueryResult();
            String msg = "Search failed (ERR " + qr + ").";
            if (qr == OpenSubtitlesApiHelper.RESULT_CODE_BAD_CREDENTIALS || qr == OpenSubtitlesApiHelper.RESULT_CODE_TOKEN_EXPIRED) {
                OpenSubtitlesApiHelper.persistStatus(mActivity.getApplicationContext(), OpenSubtitlesApiHelper.OS_STATUS_BAD_CREDENTIALS, -1, -1, "");
                msg = mActivity.getString(R.string.toast_subloader_login_failed);
            } else if (qr == OpenSubtitlesApiHelper.RESULT_CODE_QUOTA_EXCEEDED || qr == OpenSubtitlesApiHelper.RESULT_CODE_TOO_MANY_REQUESTS) {
                OpenSubtitlesApiHelper.persistStatus(mActivity.getApplicationContext(), OpenSubtitlesApiHelper.OS_STATUS_QUOTA_EXCEEDED, -1, -1, "");
                msg = mActivity.getString(R.string.toast_subloader_quota_exceeded);
            } else if (qr != OpenSubtitlesApiHelper.RESULT_CODE_OK) {
                OpenSubtitlesApiHelper.persistStatus(mActivity.getApplicationContext(), OpenSubtitlesApiHelper.OS_STATUS_NETWORK_ERROR, -1, -1, "");
            }
            final String finalMsg = msg;
            runOnUi(() -> showEmpty("Unable to search subtitles", finalMsg));
            return;
        }
        if (results.isEmpty()) {
            runOnUi(() -> showEmpty("No subtitles found",
                    "Try editing the search query above (for example, use only the show or movie title)."));
        } else {
            MediaUtils.removeLastSubs(mActivity);
            runOnUi(() -> showResults(results));
        }
    }

    private boolean ensureLoggedIn() {
        if (mLoggedIn && OpenSubtitlesApiHelper.isAuthenticated()) return true;
        SharedPreferences prefs = mActivity.getApplicationContext().getSharedPreferences("opensubtitles_credentials", Context.MODE_PRIVATE);
        String username = prefs.getString(OpenSubtitlesCredentialsDialog.OPENSUBTITLES_USERNAME, "");
        String password = prefs.getString(OpenSubtitlesCredentialsDialog.OPENSUBTITLES_PASSWORD, "");
        try {
            if (username.isEmpty() || password.isEmpty()) {
                displayToast(mActivity.getString(R.string.toast_subloader_credentials_empty));
            }
            boolean loginOk = OpenSubtitlesApiHelper.login(mActivity.getApplicationContext().getString(R.string.opensubtitles_api_key), username, password);
            if (!loginOk && !username.isEmpty()) {
                OpenSubtitlesApiHelper.persistStatus(mActivity.getApplicationContext(), OpenSubtitlesApiHelper.OS_STATUS_BAD_CREDENTIALS, -1, -1, "");
                runOnUi(() -> showEmpty("Login failed",
                        mActivity.getString(R.string.toast_subloader_login_failed) + " (ERR " + OpenSubtitlesApiHelper.getLastQueryResult() + ")"));
                return false;
            }
            mLoggedIn = true;
            return true;
        } catch (IOException e) {
            log.warn("logIn error: result={} msg={}", OpenSubtitlesApiHelper.getLastQueryResult(), e.getMessage());
            OpenSubtitlesApiHelper.persistStatus(mActivity.getApplicationContext(), OpenSubtitlesApiHelper.OS_STATUS_NETWORK_ERROR, -1, -1, "");
            runOnUi(() -> showEmpty("Connection failed",
                    mActivity.getString(R.string.toast_subloader_login_failed) + " (ERR " + OpenSubtitlesApiHelper.getLastQueryResult() + ")"));
            return false;
        } catch (Throwable e) {
            log.error("logIn: caught Throwable", e);
            OpenSubtitlesApiHelper.persistStatus(mActivity.getApplicationContext(), OpenSubtitlesApiHelper.OS_STATUS_NETWORK_ERROR, -1, -1, "");
            runOnUi(() -> showEmpty(mActivity.getString(R.string.toast_subloader_service_unreachable),
                    "Service error (ERR " + OpenSubtitlesApiHelper.getLastQueryResult() + ")"));
            return false;
        }
    }

    private void startDownloadSelected(OpenSubtitlesSearchResult searchResult) {
        mIsDownloading = true;
        showLoading("Downloading " + (searchResult.getFileName() != null ? searchResult.getFileName() : "subtitle") + "...");
        mExecutor.execute(() -> {
            boolean success = getSub(mFileUrl, searchResult);
            mIsDownloading = false;
            if (success) {
                runOnUi(() -> {
                    if (mOnDownloaded != null) mOnDownloaded.run();
                    dismiss();
                });
            } else {
                runOnUi(() -> showResults(new ArrayList<>(mSearchResults)));
            }
        });
    }

    private boolean getSub(String fileUrl, OpenSubtitlesSearchResult searchResult) {
        String subUrl;
        try {
            subUrl = OpenSubtitlesApiHelper.getDownloadSubtitleLink(searchResult.getFileId());
            if (OpenSubtitlesApiHelper.getLastQueryResult() == OpenSubtitlesApiHelper.RESULT_CODE_QUOTA_EXCEEDED) {
                log.warn("getSub: quota exceeded, resets in {}", OpenSubtitlesApiHelper.getTimeRemaining());
                OpenSubtitlesApiHelper.persistStatus(mActivity.getApplicationContext(), OpenSubtitlesApiHelper.OS_STATUS_QUOTA_EXCEEDED);
                displayToast(mActivity.getString(R.string.toast_subloader_quota_exceeded));
                displayToast(mActivity.getString(R.string.opensubtitles_quota_reset_time_remaining, OpenSubtitlesApiHelper.getTimeRemaining()));
                return false;
            }
            if (subUrl == null) {
                log.warn("getSub: subUrl is null for {}", fileUrl);
                displayToast(mActivity.getString(R.string.dialog_subloader_fails) + " " + searchResult.getFileName());
                return false;
            }
            OpenSubtitlesApiHelper.persistStatus(mActivity.getApplicationContext(), OpenSubtitlesApiHelper.OS_STATUS_OK);
            displayToast(mActivity.getString(R.string.opensubtitles_quota_download_remaining,
                    OpenSubtitlesApiHelper.getRemainingDownloads(), OpenSubtitlesApiHelper.getAllowedDownloads()));
        } catch (IOException e) {
            log.error("getSub: caught IOException", e);
            OpenSubtitlesApiHelper.persistStatus(mActivity.getApplicationContext(), OpenSubtitlesApiHelper.OS_STATUS_NETWORK_ERROR, -1, -1, "");
            displayToast(mActivity.getString(R.string.toast_subloader_service_unreachable));
            return false;
        }

        return downloadSubtitles(subUrl, fileUrl,
                FileUtils.getFileNameWithoutExtension(Uri.parse(fileUrl)),
                searchResult.getLanguage());
    }

    private OpenSubtitlesQueryParams getFileInfo(String fileUrl) {
        OpenSubtitlesQueryParams params = new OpenSubtitlesQueryParams();
        boolean isHttp = fileUrl.startsWith("http://") || fileUrl.startsWith("https://");
        MetaFile2 mf2 = null;
        if (!isHttp) {
            try {
                mf2 = MetaFileFactoryWithUpnp.getMetaFileForUrl(Uri.parse(fileUrl));
            } catch (Exception e) {
                log.error("getFileInfo: caught Exception", e);
            }
        }

        String newFileUrl = fileUrl;
        if (mf2 != null && newFileUrl.startsWith("upnp://")) {
            Uri newUri = mf2.getStreamingUri();
            if (newUri != null) {
                newFileUrl = newUri.toString();
                params.setFileName(FileUtils.getName(Uri.parse(fileUrl)));
                Long fileLength = mf2.length();
                params.setFileLength(fileLength != null ? fileLength : 0);
            }
        }

        if (newFileUrl.startsWith("http://")) {
            HttpURLConnection urlConnection = null;
            try {
                URL url = new URL(newFileUrl);
                urlConnection = (HttpURLConnection) url.openConnection();
                if (params.getFileLength() != null && params.getFileLength() > 0
                        && !"bytes".equalsIgnoreCase(urlConnection.getHeaderField("Accept-Ranges"))) {
                    params.setFileHash(OpenSubtitlesHasher.computeHash(urlConnection, params.getFileLength()));
                }
            } catch (MalformedURLException e) {
                log.error("getFileInfo: malformed URL {}", newFileUrl, e);
                params.setFileHash(null);
            } catch (IOException e) {
                log.error("getFileInfo: IOException for {}", newFileUrl, e);
                params.setFileHash(null);
            } finally {
                if (urlConnection != null) urlConnection.disconnect();
            }
        } else if (mf2 != null) {
            try {
                Long fileLength = mf2.length();
                params.setFileLength(fileLength != null ? fileLength : 0);
                if (params.getFileLength() != null && params.getFileLength() > 0) {
                    params.setFileHash(OpenSubtitlesHasher.computeHash(Uri.parse(fileUrl), params.getFileLength()));
                }
            } catch (Exception e) {
                params.setFileHash(null);
            }
        }

        params.setFileName(getFriendlyFilename(fileUrl));
        ContentResolver resolver = mActivity.getContentResolver();
        VideoDbInfo videoDbInfo = VideoDbInfo.fromUri(resolver, Uri.parse(removeFileSlashSlash(fileUrl)));
        if (videoDbInfo != null) {
            params.setOnlineId(OnlineIdUtils.getOnlineId(fileUrl, resolver));
            params.setIsShow(videoDbInfo.isShow);
            if (params.isShow()) {
                if (videoDbInfo.scraperShowId != null && !videoDbInfo.scraperShowId.isEmpty() && !"-1".equals(videoDbInfo.scraperShowId)) {
                    params.setTmdbId(videoDbInfo.scraperShowId);
                }
                if ((params.getImdbId() == null || params.getImdbId().isEmpty())
                        && videoDbInfo.scraperShowImdbId != null && !videoDbInfo.scraperShowImdbId.isEmpty()) {
                    String numImdb = videoDbInfo.scraperShowImdbId.replaceAll("[^\\d]", "");
                    if (!numImdb.isEmpty()) params.setImdbId(numImdb);
                }
                if (videoDbInfo.scraperTitle != null) {
                    params.setShowTitle(videoDbInfo.scraperTitle.replaceAll(" *\\(\\d*?\\)", "").trim());
                }
                params.setEpisodeName(videoDbInfo.scraperEpisodeName);
                params.setSeasonNumber(videoDbInfo.scraperSeasonNr);
                params.setEpisodeNumber(videoDbInfo.scraperEpisodeNr);
            } else if ((params.getImdbId() == null || params.getImdbId().isEmpty())
                    && videoDbInfo.scraperMovieImdbId != null && !videoDbInfo.scraperMovieImdbId.isEmpty()) {
                String numImdb = videoDbInfo.scraperMovieImdbId.replaceAll("[^\\d]", "");
                if (!numImdb.isEmpty()) params.setImdbId(numImdb);
            }
        } else {
            log.warn("getFileInfo: cannot rely on scrape data for fileUrl {}", fileUrl);
        }
        return params;
    }

    private boolean downloadSubtitles(String subUrl, String fileUrl, String name, String language) {
        if (log.isDebugEnabled()) log.debug("downloadSubtitles: subUrl={}, fileUrl={}, name={}, language={}", subUrl, fileUrl, name, language);
        if (fileUrl == null) return false;

        boolean canWrite = false;
        if (UriUtils.isImplementedByFileCore(Uri.parse(fileUrl)) && !FileUtils.isSlowRemote(Uri.parse(fileUrl))) {
            Uri parentUri = FileUtils.getParentUrl(Uri.parse(fileUrl));
            if (parentUri != null) {
                try {
                    MetaFile2 metaFile2 = MetaFile2Factory.getMetaFileForUrl(parentUri);
                    if (metaFile2 != null) canWrite = metaFile2.canWrite();
                } catch (Exception e) {
                    log.error("downloadSubtitles: caught Exception", e);
                }
            }
        }

        StringBuilder sb = null;
        if (canWrite) {
            int dotIdx = fileUrl.lastIndexOf('.');
            String baseUrl = dotIdx > 0 ? fileUrl.substring(0, dotIdx + 1) : (fileUrl + ".");
            sb = new StringBuilder();
            sb.append(baseUrl).append(language).append('.').append("srt");
            try {
                FileEditor editor = FileEditorFactory.getFileEditorForUrl(Uri.parse(sb.toString()), mActivity);
                OutputStream tmp = editor.getOutputStream();
                tmp.write(0);
                tmp.flush();
                tmp.close();
                if (!editor.exists()) canWrite = false;
            } catch (Exception e) {
                canWrite = false;
            }
        }

        if (name == null || name.isEmpty()) {
            name = FileUtils.getFileNameWithoutExtension(Uri.parse(fileUrl));
        }
        StringBuilder localSb = new StringBuilder();
        localSb.append(mSubsDir.getPath()).append('/').append(name).append('.').append(language).append('.').append("srt");
        if (!canWrite) sb = localSb;
        String srtUrl = sb.toString();

        OutputStream f = null;
        InputStream in = null;
        HttpURLConnection urlConnection = null;
        try {
            URL url = new URL(subUrl);
            urlConnection = (HttpURLConnection) url.openConnection();
            String userAgent = OpenSubtitlesApiHelper.getUserAgent();
            String apiKey = OpenSubtitlesApiHelper.getApiKey();
            if (userAgent != null) urlConnection.setRequestProperty("User-Agent", userAgent);
            if (apiKey != null) urlConnection.setRequestProperty("Api-Key", apiKey);
            if (OpenSubtitlesApiHelper.isAuthenticated()) {
                String authToken = OpenSubtitlesApiHelper.getAuthToken();
                if (authToken != null) urlConnection.setRequestProperty("Authorization", "Bearer " + authToken);
            }
            int responseCode = urlConnection.getResponseCode();
            if (responseCode != HttpURLConnection.HTTP_OK) {
                throw new IOException("HTTP error code: " + responseCode);
            }
            in = urlConnection.getInputStream();
            FileEditor editor = FileEditorFactory.getFileEditorForUrl(Uri.parse(srtUrl), mActivity);
            f = editor.getOutputStream();
            byte[] buffer = new byte[1024];
            int l;
            while ((l = in.read(buffer)) != -1) {
                f.write(buffer, 0, l);
            }
            f.close();
            f = null;

            ContentResolver resolver = mActivity.getContentResolver();
            VideoDbInfo videoDbInfo = VideoDbInfo.fromUri(resolver, Uri.parse(fileUrl));
            if (videoDbInfo != null) {
                final String where = VideoStore.Video.VideoColumns._ID + " = " + videoDbInfo.id;
                videoDbInfo.nbSubtitles = videoDbInfo.nbSubtitles == -1 ? 1 : videoDbInfo.nbSubtitles + 1;
                ContentValues values = new ContentValues(1);
                values.put(VideoStore.Video.VideoColumns.SUBTITLE_COUNT_EXTERNAL, videoDbInfo.nbSubtitles);
                resolver.update(VideoStore.Video.Media.EXTERNAL_CONTENT_URI, values, where, null);
            }
            try {
                Intent intent = new Intent(ArchosMediaIntent.ACTION_VIDEO_SCANNER_METADATA_UPDATE, Uri.parse(fileUrl));
                intent.setPackage(ArchosUtils.getGlobalContext().getPackageName());
                mActivity.sendBroadcast(intent);
            } catch (Exception ignored) {
            }
            if (canWrite && !FileUtils.isLocal(Uri.parse(fileUrl))) {
                editor.copyFileTo(Uri.parse(localSb.toString()), mActivity);
            }
            return true;
        } catch (FileNotFoundException e) {
            log.error("downloadSubtitles: caught FileNotFoundException", e);
            displayToast(mActivity.getString(R.string.dialog_subloader_fails) + ": " + e.getMessage());
            return false;
        } catch (IOException e) {
            log.error("downloadSubtitles: caught IOException", e);
            displayToast(mActivity.getString(R.string.dialog_subloader_fails) + ": " + e.getMessage());
            return false;
        } catch (Throwable e) {
            log.error("downloadSubtitles: caught Throwable", e);
            displayToast(mActivity.getString(R.string.dialog_subloader_fails) + ": " + e.getMessage());
            return false;
        } finally {
            MediaUtils.closeSilently(f);
            MediaUtils.closeSilently(in);
            if (urlConnection != null) urlConnection.disconnect();
        }
    }

    private String getFriendlyFilename(String fileUrl) {
        if (mFriendlyFileName != null && !mFriendlyFileName.isEmpty()) return mFriendlyFileName;
        return FileUtils.getFileNameWithoutExtension(Uri.parse(fileUrl));
    }

    private static String cleanTitleForSearch(String raw) {
        if (raw == null) return "";
        String cleaned = raw
                .replaceAll("\\[[^\\]]*\\]", " ")
                .replaceAll("\\([^)]*\\)", " ")
                .replace('.', ' ')
                .replace('_', ' ')
                .replaceAll("\\s+", " ")
                .trim();
        return cleaned.isEmpty() ? raw : cleaned;
    }

    private ArrayList<String> getSubLangValue() {
        Set<String> existingLanguages = new HashSet<>(mSharedPreferences.getStringSet("languages_list", new HashSet<>()));
        if (existingLanguages.isEmpty()) {
            String defaultLanguage = Locale.getDefault().getLanguage();
            if (defaultLanguage.toLowerCase(Locale.ROOT).startsWith("zh") && !defaultLanguage.equalsIgnoreCase("zh-cn") && !defaultLanguage.equalsIgnoreCase("zh-tw")) {
                defaultLanguage = "zh-cn";
            }
            if (defaultLanguage.toLowerCase(Locale.ROOT).startsWith("pt") && !defaultLanguage.equalsIgnoreCase("pt-br") && !defaultLanguage.equalsIgnoreCase("pt-pt")) {
                defaultLanguage = "pt-pt";
            }
            existingLanguages.add(defaultLanguage);
            mSharedPreferences.edit().putStringSet("languages_list", existingLanguages).apply();
        }
        Set<String> toRemove = new HashSet<>();
        Set<String> toAdd = new HashSet<>();
        boolean modifiedList = false;
        for (String lang : existingLanguages) {
            if (lang.toLowerCase(Locale.ROOT).startsWith("zh") && !lang.equalsIgnoreCase("zh-cn") && !lang.equalsIgnoreCase("zh-tw")) {
                toRemove.add(lang);
                toAdd.add("zh-cn");
                modifiedList = true;
            }
            if (lang.toLowerCase(Locale.ROOT).startsWith("pt") && !lang.equalsIgnoreCase("pt-pt") && !lang.equalsIgnoreCase("pt-br")) {
                toRemove.add(lang);
                toAdd.add("pt-pt");
                modifiedList = true;
            }
        }
        if (modifiedList) {
            existingLanguages.removeAll(toRemove);
            existingLanguages.addAll(toAdd);
            mSharedPreferences.edit().putStringSet("languages_list", existingLanguages).apply();
        }
        return new ArrayList<>(existingLanguages);
    }

    private boolean isDead() {
        return mDismissed || mActivity == null || mActivity.isFinishing() || mActivity.isDestroyed();
    }

    private void runOnUi(Runnable action) {
        if (!isDead()) {
            mHandler.post(() -> {
                if (!isDead()) action.run();
            });
        }
    }

    private void displayToast(final String message) {
        runOnUi(() -> Toast.makeText(mActivity, message, Toast.LENGTH_SHORT).show());
    }

    private void logOut() {
        new Thread(() -> {
            try {
                OpenSubtitlesApiHelper.logout();
            } catch (Throwable e) {
                log.error("logOut: caught Exception", e);
            }
        }).start();
    }

    private class SubtitleResultAdapter extends BaseAdapter {

        @Override
        public int getCount() {
            return mSearchResults.size();
        }

        @Override
        public Object getItem(int position) {
            return mSearchResults.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            View row = convertView;
            if (row == null) {
                row = LayoutInflater.from(mActivity)
                        .inflate(R.layout.item_subtitle_result, parent, false);
            }

            float density = mActivity.getResources().getDisplayMetrics().density;
            row.setBackground(createItemBackground(density));

            OpenSubtitlesSearchResult item = mSearchResults.get(position);
            TextView tvName = row.findViewById(R.id.tv_sub_item_name);
            TextView tvMeta = row.findViewById(R.id.tv_sub_item_meta);
            TextView tvHashBadge = row.findViewById(R.id.tv_sub_item_hash_badge);
            TextView tvLang = row.findViewById(R.id.tv_sub_item_lang);
            ImageView ivDownload = row.findViewById(R.id.iv_sub_item_download);

            int textPrimary = mIsDark ? Color.WHITE : Color.parseColor("#111318");
            int textSecondary = mIsDark ? Color.parseColor("#88FFFFFF") : Color.parseColor("#667085");

            String title = (item.getFileName() != null && !item.getFileName().isEmpty())
                    ? item.getFileName()
                    : item.getRelease();
            tvName.setText(title != null ? title : "Subtitle #" + item.getFileId());
            tvName.setTextColor(textPrimary);

            StringBuilder meta = new StringBuilder();
            if (item.getParentTitle() != null && !item.getParentTitle().isEmpty()) {
                meta.append(item.getParentTitle());
                if (item.getSeasonNumber() != null && item.getSeasonNumber() > 0) {
                    meta.append(String.format(Locale.ROOT, " S%02d", item.getSeasonNumber()));
                    if (item.getEpisodeNumber() != null && item.getEpisodeNumber() > 0) {
                        meta.append(String.format(Locale.ROOT, "E%02d", item.getEpisodeNumber()));
                    }
                }
            } else if (item.getMovieName() != null && !item.getMovieName().isEmpty()) {
                meta.append(item.getMovieName());
            }
            if (item.getRelease() != null && !item.getRelease().isEmpty() && !item.getRelease().equals(title)) {
                if (meta.length() > 0) meta.append(" • ");
                meta.append(item.getRelease());
            }
            if (meta.length() > 0) {
                tvMeta.setText(meta.toString());
                tvMeta.setTextColor(textSecondary);
                tvMeta.setVisibility(View.VISIBLE);
            } else {
                tvMeta.setVisibility(View.GONE);
            }

            if (Boolean.TRUE.equals(item.getMoviehashMatch())) {
                GradientDrawable hashBg = new GradientDrawable();
                hashBg.setCornerRadius(11f * density);
                hashBg.setColor(Color.parseColor("#2E22C55E"));
                hashBg.setStroke((int) (1f * density), Color.parseColor("#8022C55E"));
                tvHashBadge.setBackground(hashBg);
                tvHashBadge.setTextColor(mIsDark ? Color.parseColor("#86EFAC") : Color.parseColor("#15803D"));
                tvHashBadge.setVisibility(View.VISIBLE);
            } else {
                tvHashBadge.setVisibility(View.GONE);
            }

            String lang = item.getLanguage() != null ? item.getLanguage().toUpperCase(Locale.ROOT) : "";
            tvLang.setText(lang);
            GradientDrawable langBg = new GradientDrawable();
            langBg.setCornerRadius(11f * density);
            langBg.setColor(Color.parseColor("#2E7C5CFC"));
            tvLang.setBackground(langBg);
            tvLang.setTextColor(mIsDark ? Color.parseColor("#D4C8FF") : ACCENT_COLOR);

            ivDownload.setColorFilter(ACCENT_COLOR);
            return row;
        }
    }
}
