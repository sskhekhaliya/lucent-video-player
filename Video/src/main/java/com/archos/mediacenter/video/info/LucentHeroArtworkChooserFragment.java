package com.archos.mediacenter.video.info;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.AsyncTask;
import android.os.Build;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import com.archos.mediacenter.video.player.PrivateMode;
import com.archos.mediacenter.video.sync.TmdbCatalogClient;
import com.archos.mediacenter.video.ui.LiquidGlassLinearLayout;
import com.archos.mediacenter.video.utils.MiscUtils;
import com.archos.mediacenter.video.utils.ThemeManager;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.cardview.widget.CardView;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.archos.mediacenter.video.R;
import com.squareup.picasso.Picasso;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class LucentHeroArtworkChooserFragment extends Fragment {

    private long mOnlineId;
    private boolean mIsMovie;
    private boolean mIsPoster;
    private boolean mIsLogo;
    private boolean mIsThumbnail;
    private boolean mIsCollection;

    private RecyclerView mRecyclerView;
    private ProgressBar mProgress;
    private TextView mEmptyView;
    private TextView mTitleView;
    private LiquidGlassLinearLayout mBackButton;
    private LiquidGlassLinearLayout mResetButton;
    private TextView mResetText;
    private View mTopFloatingBar;
    private View mTopHeaderGradientScrim;
    private HorizontalScrollView mLangScroll;
    private LinearLayout mLangContainer;
    private int mTotalScrolledY = 0;
    private int mSystemTopInset = 0;
    private int mSystemBottomInset = 0;
    private final List<ArtworkItem> mAllItems = new ArrayList<>();
    private String mSelectedLangFilter = "ALL";
    private ArtworkAdapter mAdapter;

    private static class ArtworkItem {
        final String path;
        final String lang;

        ArtworkItem(String path, String lang) {
            this.path = path;
            this.lang = lang;
        }
    }

    public static LucentHeroArtworkChooserFragment newInstance(long onlineId, boolean isMovie, boolean isPoster) {
        return newInstance(onlineId, isMovie, isPoster, false);
    }

    public static LucentHeroArtworkChooserFragment newInstance(long onlineId, boolean isMovie, boolean isPoster,
            boolean isLogo) {
        LucentHeroArtworkChooserFragment fragment = new LucentHeroArtworkChooserFragment();
        Bundle args = new Bundle();
        args.putLong(VideoInfoPosterBackdropActivity.EXTRA_ONLINE_ID, onlineId);
        args.putBoolean(VideoInfoPosterBackdropActivity.EXTRA_IS_MOVIE, isMovie);
        args.putBoolean(VideoInfoPosterBackdropActivity.EXTRA_IS_POSTER, isPoster);
        args.putBoolean(VideoInfoPosterBackdropActivity.EXTRA_IS_LOGO, isLogo);
        fragment.setArguments(args);
        return fragment;
    }

    public static LucentHeroArtworkChooserFragment newInstanceForThumbnail(long onlineId, boolean isMovie,
            boolean isCollection) {
        LucentHeroArtworkChooserFragment fragment = new LucentHeroArtworkChooserFragment();
        Bundle args = new Bundle();
        args.putLong(VideoInfoPosterBackdropActivity.EXTRA_ONLINE_ID, onlineId);
        args.putBoolean(VideoInfoPosterBackdropActivity.EXTRA_IS_MOVIE, isMovie);
        args.putBoolean(VideoInfoPosterBackdropActivity.EXTRA_IS_POSTER, true);
        args.putBoolean(VideoInfoPosterBackdropActivity.EXTRA_IS_LOGO, false);
        args.putBoolean(VideoInfoPosterBackdropActivity.EXTRA_IS_THUMBNAIL, true);
        args.putBoolean(VideoInfoPosterBackdropActivity.EXTRA_IS_COLLECTION, isCollection);
        fragment.setArguments(args);
        return fragment;
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Bundle args = getArguments();
        if (args != null) {
            mOnlineId = args.getLong(VideoInfoPosterBackdropActivity.EXTRA_ONLINE_ID, -1);
            mIsMovie = args.getBoolean(VideoInfoPosterBackdropActivity.EXTRA_IS_MOVIE, true);
            mIsPoster = args.getBoolean(VideoInfoPosterBackdropActivity.EXTRA_IS_POSTER, true);
            mIsLogo = args.getBoolean(VideoInfoPosterBackdropActivity.EXTRA_IS_LOGO, false);
            mIsThumbnail = args.getBoolean(VideoInfoPosterBackdropActivity.EXTRA_IS_THUMBNAIL, false);
            mIsCollection = args.getBoolean(VideoInfoPosterBackdropActivity.EXTRA_IS_COLLECTION, false);
        } else if (getActivity() != null) {
            Intent intent = getActivity().getIntent();
            mOnlineId = intent.getLongExtra(VideoInfoPosterBackdropActivity.EXTRA_ONLINE_ID, -1);
            mIsMovie = intent.getBooleanExtra(VideoInfoPosterBackdropActivity.EXTRA_IS_MOVIE, true);
            mIsPoster = intent.getBooleanExtra(VideoInfoPosterBackdropActivity.EXTRA_IS_POSTER, true);
            mIsLogo = intent.getBooleanExtra(VideoInfoPosterBackdropActivity.EXTRA_IS_LOGO, false);
            mIsThumbnail = intent.getBooleanExtra(VideoInfoPosterBackdropActivity.EXTRA_IS_THUMBNAIL, false);
            mIsCollection = intent.getBooleanExtra(VideoInfoPosterBackdropActivity.EXTRA_IS_COLLECTION, false);
        }
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.lucent_hero_artwork_chooser, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        mRecyclerView = view.findViewById(R.id.hero_chooser_grid);
        mProgress = view.findViewById(R.id.hero_chooser_progress);
        mEmptyView = view.findViewById(R.id.hero_chooser_empty);
        mTitleView = view.findViewById(R.id.hero_chooser_title);
        mBackButton = view.findViewById(R.id.hero_chooser_back);
        mResetButton = view.findViewById(R.id.hero_chooser_reset);
        mResetText = view.findViewById(R.id.hero_chooser_reset_text);
        mTopFloatingBar = view.findViewById(R.id.top_floating_bar);
        mTopHeaderGradientScrim = view.findViewById(R.id.top_header_gradient_scrim);
        mLangScroll = view.findViewById(R.id.hero_chooser_lang_scroll);
        mLangContainer = view.findViewById(R.id.hero_chooser_lang_container);

        int spanCount;
        if (mIsLogo) {
            mTitleView.setText("Change Logo");
            spanCount = 2;
        } else if (mIsThumbnail) {
            mTitleView.setText("Change Thumbnail");
            spanCount = 3;
        } else {
            mTitleView.setText(mIsPoster ? R.string.menu_change_hero_poster : R.string.menu_change_hero_backdrop);
            spanCount = mIsPoster ? 3 : 2;
        }

        mBackButton.setOnClickListener(v -> {
            if (getActivity() != null) getActivity().finish();
        });
        mBackButton.setBehindView(mRecyclerView);
        if (mResetButton != null) {
            mResetButton.setBehindView(mRecyclerView);
            mResetButton.setOnClickListener(v -> {
                if (getActivity() != null) {
                    if (mIsThumbnail && mOnlineId > 0) {
                        String type = mIsCollection ? "collection" : (mIsMovie ? "movie" : "tv");
                        com.archos.mediacenter.video.utils.LucentArtworkCache.clearUserCustomThumbnail(
                                getActivity(), type, mOnlineId);
                        com.archos.mediacenter.video.sync.FirebaseSyncManager.getInstance(getActivity())
                                .scheduleContentResolverNotify();
                    }
                    Intent data = new Intent();
                    data.putExtra(VideoInfoPosterBackdropActivity.RESULT_RESET_ARTWORK, true);
                    getActivity().setResult(Activity.RESULT_OK, data);
                    getActivity().finish();
                }
            });
        }

        mRecyclerView.setLayoutManager(new GridLayoutManager(requireContext(), spanCount));
        mAdapter = new ArtworkAdapter(mIsPoster, mIsLogo, path -> {
            if (path != null && getActivity() != null) {
                String fullUrl = mIsLogo
                        ? ("https://image.tmdb.org/t/p/w500" + path)
                        : (mIsPoster
                                ? ("https://image.tmdb.org/t/p/w780" + path)
                                : ("https://image.tmdb.org/t/p/w1280" + path));
                if (mIsThumbnail && mOnlineId > 0) {
                    String type = mIsCollection ? "collection" : (mIsMovie ? "movie" : "tv");
                    com.archos.mediacenter.video.utils.LucentArtworkCache.setUserCustomThumbnail(
                            getActivity(), type, mOnlineId, fullUrl);
                    com.archos.mediacenter.video.sync.FirebaseSyncManager.getInstance(getActivity())
                            .scheduleContentResolverNotify();
                }
                Intent data = new Intent();
                data.putExtra(VideoInfoPosterBackdropActivity.RESULT_SELECTED_HERO_URL, fullUrl);
                getActivity().setResult(Activity.RESULT_OK, data);
                getActivity().finish();
            }
        });
        mRecyclerView.setAdapter(mAdapter);

        applyTheme(view);

        MiscUtils.applySystemWindowInsets(view, true, (v, left, top, right, bottom) -> {
            mSystemTopInset = top;
            mSystemBottomInset = bottom;
            updateHeaderAndRecyclerInsets();
        });

        mRecyclerView.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                mTotalScrolledY += dy;
                if (mTotalScrolledY < 0) mTotalScrolledY = 0;
                float maxScrollPx = 45.0f * getResources().getDisplayMetrics().density;
                float alpha = Math.min(1.0f, mTotalScrolledY / maxScrollPx);
                if (mTopHeaderGradientScrim != null) {
                    mTopHeaderGradientScrim.setAlpha(alpha);
                }
            }
        });

        loadArtworkList();
    }

    private void applyTheme(View root) {
        if (root == null || getContext() == null) return;
        boolean isDark = ThemeManager.getInstance(getContext()).isBlackTheme();
        boolean isIncognito = PrivateMode.isActive();

        int textPrimary = isDark ? Color.WHITE : Color.parseColor("#111318");
        if (isDark) {
            if (isIncognito) {
                root.setBackgroundColor(Color.BLACK);
            } else {
                root.setBackground(ThemeManager.getInstance(getContext()).getPhoneCategoryGradient());
            }
        } else {
            root.setBackgroundColor(Color.parseColor("#F4F6F9"));
        }

        int headerBaseColor = isIncognito ? Color.BLACK
                : (isDark ? Color.parseColor("#0B0C10") : Color.parseColor("#F4F6F9"));
        int headerSemi = Color.argb(165, Color.red(headerBaseColor), Color.green(headerBaseColor),
                Color.blue(headerBaseColor));
        int headerTransparent = Color.argb(0, Color.red(headerBaseColor), Color.green(headerBaseColor),
                Color.blue(headerBaseColor));
        GradientDrawable headerGradient = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[] { headerBaseColor, headerBaseColor, headerSemi, headerTransparent });
        if (mTopHeaderGradientScrim != null) {
            mTopHeaderGradientScrim.setBackground(headerGradient);
        }

        if (getActivity() != null && getActivity().getWindow() != null) {
            try {
                androidx.core.view.WindowInsetsControllerCompat insetsController =
                        new androidx.core.view.WindowInsetsControllerCompat(
                                getActivity().getWindow(), getActivity().getWindow().getDecorView());
                insetsController.setAppearanceLightStatusBars(!isDark);
            } catch (Throwable ignored) {
            }
        }

        if (mProgress != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            mProgress.setIndeterminateTintList(ColorStateList.valueOf(textPrimary));
        }
        if (mBackButton != null) {
            mBackButton.refreshTheme(isDark);
        }
        if (mResetButton != null) {
            mResetButton.refreshTheme(isDark);
        }
        if (mResetText != null) {
            mResetText.setTextColor(textPrimary);
        }
        if (mTitleView != null) {
            mTitleView.setTextColor(textPrimary);
        }
        View backIcon = root.findViewById(R.id.top_btn_back_icon);
        if (backIcon instanceof ImageView) {
            ((ImageView) backIcon).setColorFilter(textPrimary);
        }
    }

    private void loadArtworkList() {
        if (mOnlineId <= 0) {
            mProgress.setVisibility(View.GONE);
            mEmptyView.setVisibility(View.VISIBLE);
            return;
        }

        new AsyncTask<Void, Void, List<ArtworkItem>>() {
            @Override
            protected List<ArtworkItem> doInBackground(Void... voids) {
                List<ArtworkItem> results = new ArrayList<>();
                try {
                    String type = mIsCollection ? "collection" : (mIsMovie ? "movie" : "tv");
                    if (mIsLogo || mIsThumbnail) {
                        String arrayKey = mIsLogo ? "logos" : "posters";
                        String urlStr = "https://api.themoviedb.org/3/" + type + "/" + mOnlineId
                                + "/images?api_key=051012651ba326cf5b1e2f482342eaa2";
                        JSONObject json = TmdbCatalogClient.fetchJson(urlStr);
                        if (json != null && json.has(arrayKey)) {
                            JSONArray array = json.getJSONArray(arrayKey);
                            List<ArtworkItem> enItems = new ArrayList<>();
                            List<ArtworkItem> otherItems = new ArrayList<>();
                            for (int i = 0; i < array.length(); i++) {
                                JSONObject obj = array.getJSONObject(i);
                                String lang = obj.isNull("iso_639_1") ? "" : obj.optString("iso_639_1", "");
                                String path = obj.optString("file_path", "");
                                if (!path.isEmpty()) {
                                    ArtworkItem item = new ArtworkItem(path, lang);
                                    if ("en".equalsIgnoreCase(lang)) {
                                        enItems.add(item);
                                    } else {
                                        otherItems.add(item);
                                    }
                                }
                            }
                            results.addAll(enItems);
                            results.addAll(otherItems);
                        }
                        return results;
                    }
                    // Strictly fetch textless images with include_image_language=null
                    String urlStr = "https://api.themoviedb.org/3/" + type + "/" + mOnlineId + "/images?api_key=051012651ba326cf5b1e2f482342eaa2&include_image_language=null";
                    JSONObject json = TmdbCatalogClient.fetchJson(urlStr);
                    if (json != null) {
                        String arrayKey = mIsPoster ? "posters" : "backdrops";
                        if (json.has(arrayKey)) {
                            JSONArray array = json.getJSONArray(arrayKey);
                            for (int i = 0; i < array.length(); i++) {
                                JSONObject obj = array.getJSONObject(i);
                                String lang = obj.optString("iso_639_1", "");
                                String path = obj.optString("file_path", "");
                                // Strictly textless (no language / null / empty)
                                if (!path.isEmpty() && (obj.isNull("iso_639_1") || lang.isEmpty() || "null".equalsIgnoreCase(lang) || "xx".equalsIgnoreCase(lang) || "zxx".equalsIgnoreCase(lang))) {
                                    results.add(new ArtworkItem(path, ""));
                                }
                            }
                        }
                        // Fallback: If no textless poster is available, fall back to textless backdrops!
                        if (mIsPoster && results.isEmpty() && json.has("backdrops")) {
                            JSONArray array = json.getJSONArray("backdrops");
                            for (int i = 0; i < array.length(); i++) {
                                JSONObject obj = array.getJSONObject(i);
                                String lang = obj.optString("iso_639_1", "");
                                String path = obj.optString("file_path", "");
                                if (!path.isEmpty() && (obj.isNull("iso_639_1") || lang.isEmpty() || "null".equalsIgnoreCase(lang) || "xx".equalsIgnoreCase(lang) || "zxx".equalsIgnoreCase(lang))) {
                                    results.add(new ArtworkItem(path, ""));
                                }
                            }
                        }
                    }
                } catch (Exception ignored) {
                }
                return results;
            }

            @Override
            protected void onPostExecute(List<ArtworkItem> list) {
                if (getActivity() == null || getActivity().isFinishing() || isDetached()) return;
                mProgress.setVisibility(View.GONE);
                mAllItems.clear();
                if (list != null && !list.isEmpty()) {
                    mAllItems.addAll(list);
                    if (mIsLogo || mIsThumbnail) {
                        populateLogoLanguagePills();
                    }
                    applyLogoLanguageFilter();
                    mEmptyView.setVisibility(View.GONE);
                } else {
                    mEmptyView.setVisibility(View.VISIBLE);
                }
            }
        }.executeOnExecutor(AsyncTask.THREAD_POOL_EXECUTOR);
    }

    private void updateHeaderAndRecyclerInsets() {
        if (getResources() == null) return;
        float density = getResources().getDisplayMetrics().density;
        boolean hasPills = (mLangScroll != null && mLangScroll.getVisibility() == View.VISIBLE);
        int extraPillsPx = hasPills ? (int) (46 * density) : 0;
        if (mTopHeaderGradientScrim != null) {
            ViewGroup.LayoutParams sblp = mTopHeaderGradientScrim.getLayoutParams();
            if (sblp != null) {
                sblp.height = mSystemTopInset + (int) (88 * density) + extraPillsPx;
                mTopHeaderGradientScrim.setLayoutParams(sblp);
            }
        }
        if (mTopFloatingBar != null) {
            ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) mTopFloatingBar.getLayoutParams();
            if (lp != null) {
                lp.topMargin = mSystemTopInset + (int) (6 * density);
                mTopFloatingBar.setLayoutParams(lp);
            }
        }
        if (mLangScroll != null) {
            ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) mLangScroll.getLayoutParams();
            if (lp != null) {
                lp.topMargin = mSystemTopInset + (int) (58 * density);
                mLangScroll.setLayoutParams(lp);
            }
        }
        if (mRecyclerView != null) {
            int topPad = mSystemTopInset + (int) (58 * density) + extraPillsPx;
            int botPad = mSystemBottomInset + (int) (24 * density);
            int hPad = (int) (12 * density);
            mRecyclerView.setPadding(hPad, topPad, hPad, botPad);
        }
    }

    private void populateLogoLanguagePills() {
        if (mLangScroll == null || mLangContainer == null || getContext() == null) return;
        mLangContainer.removeAllViews();

        java.util.LinkedHashMap<String, String> langLabels = new java.util.LinkedHashMap<>();
        langLabels.put("ALL", "All");
        for (ArtworkItem item : mAllItems) {
            String code = item.lang != null ? item.lang.trim().toLowerCase(java.util.Locale.ROOT) : "";
            if (!langLabels.containsKey(code)) {
                String label = code.isEmpty() || "null".equals(code) || "xx".equals(code)
                        ? "Textless"
                        : VideoInfoActivityFragment.getCleanLanguageLabel(code, null);
                if (label == null || label.isEmpty()) {
                    label = code.toUpperCase(java.util.Locale.ROOT);
                }
                langLabels.put(code, label);
            }
        }

        if (langLabels.size() <= 2) {
            mLangScroll.setVisibility(View.GONE);
            updateHeaderAndRecyclerInsets();
            return;
        }

        mLangScroll.setVisibility(View.VISIBLE);
        updateHeaderAndRecyclerInsets();

        boolean isDark = ThemeManager.getInstance(getContext()).isBlackTheme();
        float density = getResources().getDisplayMetrics().density;
        int padH = (int) (14 * density);
        int padV = (int) (6 * density);
        int marginEnd = (int) (8 * density);

        for (java.util.Map.Entry<String, String> entry : langLabels.entrySet()) {
            final String code = entry.getKey();
            TextView pill = new TextView(getContext());
            pill.setTag(code);
            pill.setText(entry.getValue());
            pill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
            pill.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            pill.setGravity(Gravity.CENTER);
            pill.setPadding(padH, padV, padH, padV);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMarginEnd(marginEnd);
            pill.setLayoutParams(lp);

            styleFilterPill(pill, code.equals(mSelectedLangFilter), isDark);
            pill.setOnClickListener(v -> {
                mSelectedLangFilter = code;
                updateFilterPillSelection(isDark);
                applyLogoLanguageFilter();
            });
            mLangContainer.addView(pill);
        }
    }

    private void updateFilterPillSelection(boolean isDark) {
        if (mLangContainer == null) return;
        for (int i = 0; i < mLangContainer.getChildCount(); i++) {
            View child = mLangContainer.getChildAt(i);
            if (child instanceof TextView tv && tv.getTag() instanceof String code) {
                styleFilterPill(tv, code.equals(mSelectedLangFilter), isDark);
            }
        }
    }

    private void styleFilterPill(TextView pill, boolean selected, boolean isDark) {
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(16f * getResources().getDisplayMetrics().density);
        if (selected) {
            bg.setColor(isDark ? Color.WHITE : Color.parseColor("#111318"));
            pill.setTextColor(isDark ? Color.parseColor("#111318") : Color.WHITE);
        } else {
            bg.setColor(isDark ? Color.parseColor("#26FFFFFF") : Color.parseColor("#14000000"));
            pill.setTextColor(isDark ? Color.WHITE : Color.parseColor("#111318"));
        }
        pill.setBackground(bg);
    }

    private void applyLogoLanguageFilter() {
        if ("ALL".equals(mSelectedLangFilter) || (!mIsLogo && !mIsThumbnail)) {
            mAdapter.setItems(mAllItems);
            return;
        }
        List<ArtworkItem> filtered = new ArrayList<>();
        for (ArtworkItem item : mAllItems) {
            String code = item.lang != null ? item.lang.trim().toLowerCase(java.util.Locale.ROOT) : "";
            if (code.equals(mSelectedLangFilter)) {
                filtered.add(item);
            }
        }
        mAdapter.setItems(filtered);
    }

    private interface OnArtworkClickListener {
        void onArtworkClick(String path);
    }

    private static class ArtworkViewHolder extends RecyclerView.ViewHolder {
        final CardView card;
        final ImageView image;

        ArtworkViewHolder(@NonNull CardView card, @NonNull ImageView image) {
            super(card);
            this.card = card;
            this.image = image;
        }
    }

    private static class ArtworkAdapter extends RecyclerView.Adapter<ArtworkViewHolder> {
        private final boolean mIsPoster;
        private final boolean mIsLogo;
        private final OnArtworkClickListener mListener;
        private List<ArtworkItem> mItems = Collections.emptyList();

        public ArtworkAdapter(boolean isPoster, boolean isLogo, OnArtworkClickListener listener) {
            mIsPoster = isPoster;
            mIsLogo = isLogo;
            mListener = listener;
        }

        public void setItems(List<ArtworkItem> items) {
            mItems = items != null ? items : Collections.emptyList();
            notifyDataSetChanged();
        }

        @Override
        public int getItemCount() {
            return mItems.size();
        }

        @NonNull
        @Override
        public ArtworkViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            Context ctx = parent.getContext();
            float density = ctx.getResources().getDisplayMetrics().density;
            boolean isDark = ThemeManager.getInstance(ctx).isBlackTheme();
            boolean isIncognito = PrivateMode.isActive();

            CardView card = new CardView(ctx);
            card.setRadius(10f * density);
            card.setCardElevation(isDark ? 3f * density : 2f * density);
            if (isIncognito) {
                card.setCardBackgroundColor(0xFF121214);
            } else if (isDark) {
                card.setCardBackgroundColor(0xFF1E2029);
            } else {
                card.setCardBackgroundColor(0xFFFFFFFF);
            }

            int margin = (int) (4 * density);
            int heightPx = (int) ((mIsPoster && !mIsLogo ? 170 : 110) * density);
            RecyclerView.LayoutParams clp = new RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, heightPx);
            clp.setMargins(margin, margin, margin, margin);
            card.setLayoutParams(clp);

            ImageView image = new ImageView(ctx);
            if (mIsLogo) {
                image.setScaleType(ImageView.ScaleType.FIT_CENTER);
                int pad = (int) (14 * density);
                image.setPadding(pad, pad, pad, pad);
            } else {
                image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            }
            card.addView(image, new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

            return new ArtworkViewHolder(card, image);
        }

        @Override
        public void onBindViewHolder(@NonNull ArtworkViewHolder holder, int position) {
            ArtworkItem item = mItems.get(position);
            String thumbUrl = "https://image.tmdb.org/t/p/" + (mIsPoster && !mIsLogo ? "w342" : "w300") + item.path;
            Picasso.get().load(thumbUrl).into(holder.image);
            holder.card.setOnClickListener(v -> {
                if (mListener != null) mListener.onArtworkClick(item.path);
            });
        }
    }
}
