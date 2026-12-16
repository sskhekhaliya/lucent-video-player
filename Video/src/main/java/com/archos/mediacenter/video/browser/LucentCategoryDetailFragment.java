package com.archos.mediacenter.video.browser;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.cardview.widget.CardView;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.loader.app.LoaderManager;
import androidx.loader.content.Loader;
import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.archos.mediacenter.video.R;
import com.archos.mediacenter.video.browser.adapters.mappers.AnimesNShowsMapper;
import com.archos.mediacenter.video.browser.adapters.mappers.CollectionCursorMapper;
import com.archos.mediacenter.video.browser.adapters.mappers.TvshowCursorMapper;
import com.archos.mediacenter.video.browser.adapters.mappers.VideoCursorMapper;
import com.archos.mediacenter.video.browser.adapters.object.Base;
import com.archos.mediacenter.video.browser.adapters.object.Collection;
import com.archos.mediacenter.video.browser.adapters.object.Episode;
import com.archos.mediacenter.video.browser.adapters.object.Genre;
import com.archos.mediacenter.video.browser.adapters.object.Movie;
import com.archos.mediacenter.video.browser.adapters.object.Tvshow;
import com.archos.mediacenter.video.utils.LucentArtworkCache;
import com.google.firebase.firestore.FirebaseFirestore;
import com.archos.mediacenter.video.browser.adapters.object.Video;
import com.archos.mediacenter.video.browser.loader.AllCollectionsLoader;
import com.archos.mediacenter.video.browser.loader.AllTvshowsLoader;
import com.archos.mediacenter.video.browser.loader.AllVideosLoader;
import com.archos.mediacenter.video.browser.loader.AnimesNShowsLoader;
import com.archos.mediacenter.video.browser.loader.CastContentLoader;
import com.archos.mediacenter.video.browser.LucentWidgetManager;
import com.archos.mediacenter.video.browser.loader.GenreContentLoader;
import com.archos.mediacenter.video.browser.loader.LastAddedLoader;
import com.archos.mediacenter.video.browser.loader.MovieCollectionLoader;
import com.archos.mediacenter.video.browser.loader.MovieGenreLoader;
import com.archos.mediacenter.video.browser.loader.MoviesByGenreLoader;
import com.archos.mediacenter.video.browser.loader.MoviesLoader;
import com.archos.mediacenter.video.browser.loader.NonScrapedVideosLoader;
import com.archos.mediacenter.video.browser.loader.VideoLoader;
import com.archos.mediacenter.video.browser.loader.WatchingUpNextLoader;
import com.archos.mediacenter.video.info.VideoInfoActivity;
import com.archos.mediacenter.video.picasso.ThumbnailRequestHandler;
import com.archos.mediacenter.video.player.PlayerActivity;
import com.archos.mediacenter.video.player.PrivateMode;
import com.archos.mediacenter.video.ui.LiquidGlassLinearLayout;
import com.archos.mediacenter.video.ui.LiquidGlassMenu;
import com.archos.mediacenter.video.utils.LucentTouchUtils;
import com.archos.mediacenter.video.utils.MiscUtils;
import com.archos.mediacenter.video.utils.PlayUtils;
import com.archos.mediacenter.video.utils.ThemeManager;
import com.archos.mediacenter.video.utils.VideoPreferencesCommon;
import com.archos.mediaprovider.video.ScraperStore;
import com.archos.mediaprovider.video.VideoStore;
import com.squareup.picasso.Picasso;
import com.archos.mediacenter.video.browser.download.LucentDownloadManager;
import com.archos.mediacenter.video.browser.download.LucentDownloadTask;
import android.text.format.Formatter;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import android.graphics.drawable.GradientDrawable;

/**
 * Modern Apple VisionOS / Infuse style Category Detail Screen ("See All").
 *
 * Supports switching smoothly between Grid Mode and detailed Tiles Mode,
 * displaying movies, series (with available seasons in library), durations,
 * and plot summaries.
 */
public class LucentCategoryDetailFragment extends Fragment implements LoaderManager.LoaderCallbacks<Cursor> {

    public static final String ARG_CATEGORY = "arg_category";
    public static final String ARG_TITLE = "arg_title";
    public static final String ARG_COLLECTION_ID = "arg_collection_id";
    public static final String ARG_GENRE_ID = "arg_genre_id";
    public static final String ARG_GENRE_MOVIE_IDS = "arg_genre_movie_ids";
    public static final String ARG_CUSTOM_WIDGET_ID = "arg_custom_widget_id";

    public static final int CATEGORY_RESUME = 0;
    public static final int CATEGORY_RECENT = 1;
    public static final int CATEGORY_MOVIES = 2;
    public static final int CATEGORY_TV_SHOWS = 3;
    public static final int CATEGORY_ANIME = 4;
    public static final int CATEGORY_UNWATCHED = 5;
    public static final int CATEGORY_TOP_RATED = 6;
    public static final int CATEGORY_OTHERS = 7;
    public static final int CATEGORY_ALL_FILES = 8;
    public static final int CATEGORY_COLLECTION = 10;
    public static final int CATEGORY_GENRES = 11;
    public static final int CATEGORY_GENRE_MOVIES = 12;
    public static final int CATEGORY_ALL_COLLECTIONS = 13;
    public static final int CATEGORY_PLAYLISTS = 14;
    public static final int CATEGORY_CAST = 15;
    public static final int CATEGORY_FAVORITES = 16;
    public static final int CATEGORY_DOWNLOADS = 17;
    public static final int CATEGORY_CUSTOM_WIDGET = 100;

    private String mCustomWidgetId;
    private LucentWidgetManager.WidgetFilterSpec mCustomFilterSpec;
    private final List<Base> mCustomMovieCandidates = new ArrayList<>();
    private final List<Tvshow> mCustomTvCandidates = new ArrayList<>();

    private static final int LOADER_COLLECTIONS_ID = 99;
    private static final String PREF_VIEW_MODE_GRID = "lucent_see_all_grid_mode";

    private int mCategoryType = CATEGORY_MOVIES;
    private boolean mIsLoadingMoreFromCloud = false;
    private boolean mHasMoreCloudPages = true;
    private ProgressBar mInitialLoadingProgress;

    public static class SafeGridLayoutManager extends GridLayoutManager {
        public SafeGridLayoutManager(Context context, int spanCount) {
            super(context, spanCount);
        }

        @Override
        public void onLayoutChildren(RecyclerView.Recycler recycler, RecyclerView.State state) {
            try {
                super.onLayoutChildren(recycler, state);
            } catch (IndexOutOfBoundsException e) {
                android.util.Log.w("SafeGridLayoutManager",
                        "Inconsistency caught in onLayoutChildren: " + e.getMessage());
            }
        }
    }

    public static class SafeLinearLayoutManager extends LinearLayoutManager {
        public SafeLinearLayoutManager(Context context, int orientation, boolean reverseLayout) {
            super(context, orientation, reverseLayout);
        }

        @Override
        public void onLayoutChildren(RecyclerView.Recycler recycler, RecyclerView.State state) {
            try {
                super.onLayoutChildren(recycler, state);
            } catch (IndexOutOfBoundsException e) {
                android.util.Log.w("SafeLinearLayoutManager",
                        "Inconsistency caught in onLayoutChildren: " + e.getMessage());
            }
        }
    }

    private void loadNextPageFromCloud() {
        if (mIsLoadingMoreFromCloud || !mHasMoreCloudPages || getContext() == null)
            return;
        mIsLoadingMoreFromCloud = true;
        if (mItems.isEmpty() && mInitialLoadingProgress != null) {
            mInitialLoadingProgress.setVisibility(View.VISIBLE);
        }
        if (mRecyclerView != null && mAdapter != null && !mItems.isEmpty()) {
            mRecyclerView.post(() -> {
                if (mAdapter != null && !mItems.isEmpty()) {
                    mAdapter.notifyItemChanged(mItems.size());
                }
            });
        }

        Context ctx = getContext().getApplicationContext();
        com.archos.mediacenter.video.sync.FirebaseSyncManager.getInstance(ctx)
                .fetchCategoryPageFromCloud(mCategoryType, 30, (countLoaded, hasMore) -> {
                    mIsLoadingMoreFromCloud = false;
                    mHasMoreCloudPages = hasMore;
                    if (mRecyclerView != null && mAdapter != null && !mItems.isEmpty()) {
                        mRecyclerView.post(() -> {
                            if (mAdapter != null && !mItems.isEmpty()) {
                                mAdapter.notifyItemChanged(mItems.size());
                            }
                        });
                    }
                    if (mInitialLoadingProgress != null) {
                        mInitialLoadingProgress.setVisibility(View.GONE);
                    }
                    if (countLoaded > 0 && isAdded()) {
                        LoaderManager.getInstance(this).restartLoader(mCategoryType, null, this);
                        if (mCategoryType == CATEGORY_RECENT || mCategoryType == CATEGORY_TOP_RATED
                                || mCategoryType == CATEGORY_UNWATCHED) {
                            LoaderManager.getInstance(this).restartLoader(CATEGORY_TV_SHOWS, null, this);
                        }
                    }
                });
    }

    private void appendOrUpdateItems(List<Object> freshList) {
        if (mInitialLoadingProgress != null) {
            mInitialLoadingProgress.setVisibility(View.GONE);
        }
        if (freshList == null)
            return;

        mItems.clear();
        mItems.addAll(freshList);
        if (mAdapter != null) {
            mAdapter.notifyDataSetChanged();
        }
        updateEmptyState();
        if (mItems.size() < 12 && mHasMoreCloudPages && !mIsLoadingMoreFromCloud) {
            loadNextPageFromCloud();
        }
    }

    private void updateEmptyState() {
        boolean isEmpty = mItems.isEmpty();
        if (mEmptyContainer != null) {
            mEmptyContainer.setVisibility(isEmpty ? View.VISIBLE : View.GONE);
            if (isEmpty) {
                boolean isDark = getContext() != null && ThemeManager.getInstance(getContext()).isBlackTheme();
                int textPrimary = isDark ? Color.WHITE : Color.parseColor("#111318");
                int textSecondary = isDark ? Color.parseColor("#8E929B") : Color.parseColor("#6B7280");
                if (mEmptyView != null)
                    mEmptyView.setTextColor(textPrimary);
                if (mEmptySubtitle != null)
                    mEmptySubtitle.setTextColor(textSecondary);

                if (mCategoryType == CATEGORY_DOWNLOADS) {
                    if (mEmptyIcon != null) {
                        mEmptyIcon.setImageResource(R.drawable.ic_youtube_download);
                        mEmptyIcon.setColorFilter(Color.parseColor("#3EA6FF"));
                    }
                    if (mEmptyView != null)
                        mEmptyView.setText("No Downloads Yet");
                    if (mEmptySubtitle != null) {
                        mEmptySubtitle.setVisibility(View.VISIBLE);
                        mEmptySubtitle.setText("Downloaded movies and shows will appear here for offline viewing.");
                    }
                } else if (mCategoryType == CATEGORY_FAVORITES) {
                    if (mEmptyIcon != null) {
                        mEmptyIcon.setImageResource(R.drawable.ic_star_filled);
                        mEmptyIcon.setColorFilter(Color.parseColor("#F59E0B"));
                    }
                    if (mEmptyView != null)
                        mEmptyView.setText("No Favorites Yet");
                    if (mEmptySubtitle != null) {
                        mEmptySubtitle.setVisibility(View.VISIBLE);
                        mEmptySubtitle.setText("Items you add to favorites will be saved here.");
                    }
                } else {
                    if (mEmptyIcon != null) {
                        mEmptyIcon.setImageResource(R.drawable.filetype_new_video);
                        mEmptyIcon.setColorFilter(textSecondary);
                    }
                    if (mEmptyView != null)
                        mEmptyView.setText("No videos found");
                    if (mEmptySubtitle != null)
                        mEmptySubtitle.setVisibility(View.GONE);
                }
            }
        } else if (mEmptyView != null) {
            mEmptyView.setVisibility(isEmpty ? View.VISIBLE : View.GONE);
            if (isEmpty) {
                if (mCategoryType == CATEGORY_FAVORITES) {
                    mEmptyView.setText("No favorites yet");
                } else if (mCategoryType == CATEGORY_DOWNLOADS) {
                    mEmptyView.setText(
                            "No downloads yet\nDownloaded movies and shows will appear here for offline viewing.");
                }
            }
        }
    }

    private void reloadDownloads() {
        if (mCategoryType != CATEGORY_DOWNLOADS || !isAdded())
            return;
        List<Object> freshList = new ArrayList<>();
        List<LucentDownloadTask> activeTasks = LucentDownloadManager.getInstance().getActiveTasks();
        if (activeTasks != null && !activeTasks.isEmpty()) {
            freshList.addAll(activeTasks);
        }
        Set<String> addedPaths = new HashSet<>();
        List<java.io.File> downloadedFiles = com.archos.mediacenter.video.browser.download.LucentDownloadManager
                .getAllDownloadedFiles();
        for (java.io.File file : downloadedFiles) {
            if (!addedPaths.contains(file.getAbsolutePath())) {
                com.archos.mediacenter.video.browser.adapters.object.NonIndexedVideo niv = new com.archos.mediacenter.video.browser.adapters.object.NonIndexedVideo(
                        file.getAbsolutePath());
                applyDownloadedMetaIfMissing(niv);
                freshList.add(niv);
                addedPaths.add(file.getAbsolutePath());
            }
        }
        appendOrUpdateItems(freshList);
        try {
            LoaderManager.getInstance(this).restartLoader(CATEGORY_DOWNLOADS, null, this);
        } catch (Throwable ignored) {
        }
    }

    private final LucentDownloadManager.DownloadListener mDownloadsListener = new LucentDownloadManager.DownloadListener() {
        @Override
        public void onDownloadProgress(LucentDownloadTask task) {
            if (mCategoryType != CATEGORY_DOWNLOADS || !isAdded() || getActivity() == null)
                return;
            getActivity().runOnUiThread(() -> {
                boolean found = false;
                for (int i = 0; i < mItems.size(); i++) {
                    Object o = mItems.get(i);
                    if (o instanceof LucentDownloadTask t && t.id.equals(task.id)) {
                        if (mAdapter != null) {
                            mAdapter.notifyItemChanged(i);
                        }
                        found = true;
                        break;
                    }
                }
                if (!found) {
                    reloadDownloads();
                }
            });
        }

        @Override
        public void onDownloadStatusChanged(LucentDownloadTask task) {
            if (mCategoryType != CATEGORY_DOWNLOADS || !isAdded() || getActivity() == null)
                return;
            getActivity().runOnUiThread(() -> reloadDownloads());
        }

        @Override
        public void onDownloadCompleted(LucentDownloadTask task) {
            if (mCategoryType != CATEGORY_DOWNLOADS || !isAdded() || getActivity() == null)
                return;
            getActivity().runOnUiThread(() -> reloadDownloads());
        }

        @Override
        public void onDownloadFailed(LucentDownloadTask task, String error) {
            if (mCategoryType != CATEGORY_DOWNLOADS || !isAdded() || getActivity() == null)
                return;
            getActivity().runOnUiThread(() -> reloadDownloads());
        }

        @Override
        public void onDownloadsChanged() {
            if (mCategoryType != CATEGORY_DOWNLOADS || !isAdded() || getActivity() == null)
                return;
            getActivity().runOnUiThread(() -> reloadDownloads());
        }
    };

    private String mTitle = "Videos";
    private long mCollectionId = -1;
    private long mGenreId = -1;
    private String mGenreMovieIds = null;

    private RecyclerView mRecyclerView;
    private View mEmptyContainer;
    private View mEmptyIconContainer;
    private ImageView mEmptyIcon;
    private TextView mEmptyView;
    private TextView mEmptySubtitle;
    private View mTopFloatingBar;
    private View mTopHeaderGradientScrim;
    private LiquidGlassLinearLayout mTopBtnBack;
    private TextView mTopTitle;
    private LiquidGlassLinearLayout mTopRightCapsule;
    private View mBtnViewMode;
    private ImageView mIvViewMode;
    private View mBtnSettings;

    private boolean mIsGridMode = true;
    private GridLayoutManager mGridLayoutManager;
    private LinearLayoutManager mLinearLayoutManager;
    private CategoryAdapter mAdapter;
    private final List<Object> mItems = new ArrayList<>();
    private final List<Video> mRawMoviesList = new ArrayList<>();
    private final Map<String, Tvshow> mTvshowsMap = new HashMap<>();
    private final Map<Long, Collection> mCollectionsMap = new HashMap<>();
    private Cursor mLastAddedCursor = null;
    private Cursor mLastMoviesCursor = null;
    private Cursor mLastAnimeCursor = null;
    private int mTotalScrolledY = 0;
    private final java.util.Set<String> mPendingArtworkFetches = new java.util.HashSet<>();

    private void fetchMissingArtworkAsync(Object item, int position) {
        if (item == null || getContext() == null)
            return;
        long onlineId = -1;
        String type = "movie";
        if (item instanceof Video v) {
            onlineId = v.getOnlineId();
            type = v.isMovie() ? "movie" : "show";
        } else if (item instanceof Tvshow s) {
            onlineId = s.getOnlineId();
            type = "show";
        }
        if (onlineId <= 0)
            return;
        String key = type + "_" + onlineId;
        if (mPendingArtworkFetches.contains(key))
            return;
        mPendingArtworkFetches.add(key);

        final long fOnlineId = onlineId;
        final String fType = type;
        final Context ctx = getContext() != null ? getContext().getApplicationContext() : null;
        if (ctx == null)
            return;

        android.os.AsyncTask.execute(() -> {
            try {
                String tmdbKey = com.archos.mediacenter.video.sync.TmdbCatalogClient.getTmdbApiKey(ctx);
                if (tmdbKey == null || tmdbKey.isEmpty())
                    return;

                java.util.Map<String, Object> doc = fType.equals("show")
                        ? com.archos.mediacenter.video.sync.TmdbCatalogClient.fetchShowCatalogDoc(fOnlineId, tmdbKey)
                        : com.archos.mediacenter.video.sync.TmdbCatalogClient.fetchMovieCatalogDoc(fOnlineId, tmdbKey);

                if (doc != null) {
                    Object pNoLang = doc.get("posterNoLang");
                    if (pNoLang != null && !String.valueOf(pNoLang).trim().isEmpty()
                            && !"null".equalsIgnoreCase(String.valueOf(pNoLang))) {
                        String pStr = String.valueOf(pNoLang).trim();
                        String url = pStr.startsWith("/") ? ("https://image.tmdb.org/t/p/w780" + pStr) : pStr;
                        LucentArtworkCache.setHeroUrl(ctx, fType, fOnlineId, true, url);
                        if (getActivity() != null) {
                            getActivity().runOnUiThread(() -> {
                                if (mAdapter != null && position >= 0 && position < mItems.size()) {
                                    mAdapter.notifyItemChanged(position);
                                }
                            });
                        }
                    }
                    Object bNoLang = doc.get("backdropNoLang");
                    if (bNoLang != null && !String.valueOf(bNoLang).trim().isEmpty()
                            && !"null".equalsIgnoreCase(String.valueOf(bNoLang))) {
                        String bStr = String.valueOf(bNoLang).trim();
                        String url = bStr.startsWith("/") ? ("https://image.tmdb.org/t/p/w1280" + bStr) : bStr;
                        LucentArtworkCache.setHeroUrl(ctx, fType, fOnlineId, false, url);
                    }
                }
            } catch (Throwable ignored) {
            }
        });
    }

    private void applyCustomWidgetFilter() {
        if (mCategoryType != CATEGORY_CUSTOM_WIDGET || getContext() == null)
            return;
        List<Base> combined = new ArrayList<>();
        combined.addAll(mCustomMovieCandidates);
        combined.addAll(mCustomTvCandidates);
        List<Object> out = new ArrayList<>();
        if (mCustomFilterSpec != null) {
            out.addAll(mCustomFilterSpec.filterAndSort(getContext(), combined));
        } else {
            out.addAll(combined);
        }
        appendOrUpdateItems(out);
    }

    public static LucentCategoryDetailFragment newInstance(int categoryType, String title) {
        LucentCategoryDetailFragment fragment = new LucentCategoryDetailFragment();
        Bundle args = new Bundle();
        args.putInt(ARG_CATEGORY, categoryType);
        args.putString(ARG_TITLE, title);
        fragment.setArguments(args);
        return fragment;
    }

    public static LucentCategoryDetailFragment newInstanceForCollection(long collectionId, String title) {
        LucentCategoryDetailFragment fragment = new LucentCategoryDetailFragment();
        Bundle args = new Bundle();
        args.putInt(ARG_CATEGORY, CATEGORY_COLLECTION);
        args.putLong(ARG_COLLECTION_ID, collectionId);
        args.putString(ARG_TITLE, title);
        fragment.setArguments(args);
        return fragment;
    }

    public static LucentCategoryDetailFragment newInstanceForGenre(long genreId, String title, String movieIds) {
        LucentCategoryDetailFragment fragment = new LucentCategoryDetailFragment();
        Bundle args = new Bundle();
        args.putInt(ARG_CATEGORY, CATEGORY_GENRE_MOVIES);
        args.putLong(ARG_GENRE_ID, genreId);
        args.putString(ARG_GENRE_MOVIE_IDS, movieIds);
        args.putString(ARG_TITLE, title);
        fragment.setArguments(args);
        return fragment;
    }

    public static LucentCategoryDetailFragment newInstanceForCast(String castName) {
        LucentCategoryDetailFragment fragment = new LucentCategoryDetailFragment();
        Bundle args = new Bundle();
        args.putInt(ARG_CATEGORY, CATEGORY_CAST);
        args.putString(ARG_TITLE, castName);
        fragment.setArguments(args);
        return fragment;
    }

    public static LucentCategoryDetailFragment newInstanceForCustomWidget(String widgetId, String title) {
        LucentCategoryDetailFragment fragment = new LucentCategoryDetailFragment();
        Bundle args = new Bundle();
        args.putInt(ARG_CATEGORY, CATEGORY_CUSTOM_WIDGET);
        args.putString(ARG_CUSTOM_WIDGET_ID, widgetId);
        args.putString(ARG_TITLE, title);
        fragment.setArguments(args);
        return fragment;
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (getArguments() != null) {
            mCategoryType = getArguments().getInt(ARG_CATEGORY, CATEGORY_MOVIES);
            mTitle = getArguments().getString(ARG_TITLE, "Videos");
            mCollectionId = getArguments().getLong(ARG_COLLECTION_ID, -1);
            mGenreId = getArguments().getLong(ARG_GENRE_ID, -1);
            mGenreMovieIds = getArguments().getString(ARG_GENRE_MOVIE_IDS, null);
            mCustomWidgetId = getArguments().getString(ARG_CUSTOM_WIDGET_ID, null);
        }
        if (mCategoryType == CATEGORY_CUSTOM_WIDGET && mCustomWidgetId != null && getContext() != null) {
            LucentWidgetManager.WidgetItem wi = LucentWidgetManager.getCustomWidgetById(getContext(), mCustomWidgetId);
            if (wi != null) {
                mCustomFilterSpec = wi.filterSpec;
            }
        }
        if (mCategoryType == CATEGORY_DOWNLOADS || mCategoryType == CATEGORY_FAVORITES
                || mCategoryType == CATEGORY_PLAYLISTS || mCategoryType == CATEGORY_COLLECTION
                || mCategoryType == CATEGORY_RESUME) {
            mHasMoreCloudPages = false;
        }
        if (getContext() != null) {
            SharedPreferences sp = PreferenceManager.getDefaultSharedPreferences(getContext());
            mIsGridMode = sp.getBoolean(PREF_VIEW_MODE_GRID, true);
        }
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_lucent_category_detail, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        mRecyclerView = view.findViewById(R.id.category_recycler_view);
        mEmptyContainer = view.findViewById(R.id.empty_container);
        mEmptyIconContainer = view.findViewById(R.id.empty_icon_container);
        mEmptyIcon = view.findViewById(R.id.empty_icon);
        mEmptyView = view.findViewById(R.id.empty_view);
        mEmptySubtitle = view.findViewById(R.id.empty_subtitle);
        mInitialLoadingProgress = view.findViewById(R.id.initial_loading_progress);
        mTopFloatingBar = view.findViewById(R.id.top_floating_bar);
        mTopHeaderGradientScrim = view.findViewById(R.id.top_header_gradient_scrim);
        mTopBtnBack = view.findViewById(R.id.top_btn_back);
        mTopTitle = view.findViewById(R.id.top_title);
        mTopRightCapsule = view.findViewById(R.id.top_right_capsule);
        mBtnViewMode = view.findViewById(R.id.btn_view_mode);
        mIvViewMode = view.findViewById(R.id.iv_view_mode);
        mBtnSettings = view.findViewById(R.id.btn_settings);

        if (mTopTitle != null) {
            mTopTitle.setText(mTitle);
        }

        // Hide host Toolbar if present so no faint "Lucent" title bar overlaps
        if (getActivity() != null) {
            View tb = getActivity().findViewById(R.id.main_toolbar);
            if (tb != null) {
                tb.setVisibility(View.GONE);
            }
        }

        // Back button navigation
        if (mTopBtnBack != null) {
            mTopBtnBack.setOnClickListener(v -> {
                if (getActivity() != null) {
                    getActivity().getOnBackPressedDispatcher().onBackPressed();
                } else if (getParentFragmentManager().getBackStackEntryCount() > 0) {
                    getParentFragmentManager().popBackStack();
                }
            });
        }

        // Layout managers for Grid & Tiles mode
        Context ctx = requireContext();
        mGridLayoutManager = new SafeGridLayoutManager(ctx, 3);
        mGridLayoutManager.setSpanSizeLookup(new GridLayoutManager.SpanSizeLookup() {
            @Override
            public int getSpanSize(int position) {
                if (mAdapter != null) {
                    int vt = mAdapter.getItemViewType(position);
                    if (vt == CategoryAdapter.VIEW_TYPE_LOADING_FOOTER || vt == CategoryAdapter.VIEW_TYPE_DOWNLOADING) {
                        return mGridLayoutManager.getSpanCount();
                    }
                }
                return 1;
            }
        });
        mLinearLayoutManager = new SafeLinearLayoutManager(ctx, RecyclerView.VERTICAL, false);

        mAdapter = new CategoryAdapter();
        mRecyclerView.setLayoutManager(mIsGridMode ? mGridLayoutManager : mLinearLayoutManager);
        mRecyclerView.setAdapter(mAdapter);

        // Update view mode icon
        updateViewModeIcon();

        // Toggle View Mode on click
        if (mBtnViewMode != null) {
            mBtnViewMode.setOnClickListener(v -> toggleViewMode());
        }

        // Settings / More menu on click
        if (mBtnSettings != null) {
            mBtnSettings.setOnClickListener(this::showSettingsMenu);
        }

        // Connect liquid glass optical backdrop to RecyclerView
        if (mTopBtnBack != null) {
            mTopBtnBack.setBehindView(mRecyclerView);
        }
        if (mTopRightCapsule != null) {
            mTopRightCapsule.setBehindView(mRecyclerView);
        }

        // Apply theme colors
        applyTheme(view);

        // Status bar & system window insets handling (guaranteed immediate status bar
        // positioning)
        MiscUtils.applySystemWindowInsets(view, true, (v, left, top, right, bottom) -> {
            if (mTopHeaderGradientScrim != null) {
                ViewGroup.LayoutParams sblp = mTopHeaderGradientScrim.getLayoutParams();
                if (sblp != null) {
                    sblp.height = top + (int) (88 * getResources().getDisplayMetrics().density);
                    mTopHeaderGradientScrim.setLayoutParams(sblp);
                }
            }
            if (mTopFloatingBar != null) {
                ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) mTopFloatingBar.getLayoutParams();
                if (lp != null) {
                    lp.topMargin = top + (int) (6 * getResources().getDisplayMetrics().density);
                    mTopFloatingBar.setLayoutParams(lp);
                }
            }
            if (mRecyclerView != null) {
                int topPad = top + (int) (58 * getResources().getDisplayMetrics().density);
                int botPad = (int) (96 * getResources().getDisplayMetrics().density);
                int hPad = mIsGridMode ? (int) (12 * getResources().getDisplayMetrics().density) : 0;
                mRecyclerView.setPadding(hPad, topPad, hPad, botPad);
            }
        });

        // Reset floating dock backdrop so it samples the new screen content in
        // real-time
        if (getActivity() instanceof MainActivity) {
            ((MainActivity) getActivity()).resetNavDockBackdrop();
        }
        mRecyclerView.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                mTotalScrolledY += dy;
                if (mTotalScrolledY < 0)
                    mTotalScrolledY = 0;

                // Smoothly fade in header gradient over the first 45dp of scroll
                float maxScrollPx = 45.0f * getResources().getDisplayMetrics().density;
                float ratio = Math.min(1.0f, Math.max(0.0f, mTotalScrolledY / maxScrollPx));
                if (mTopHeaderGradientScrim != null) {
                    mTopHeaderGradientScrim.setAlpha(ratio);
                }

                if (getActivity() instanceof MainActivity) {
                    ((MainActivity) getActivity()).resetNavDockBackdrop();
                }

                // Infinite scroll pagination for cloud library items
                if (dy > 0 && !mIsLoadingMoreFromCloud && mHasMoreCloudPages) {
                    RecyclerView.LayoutManager lm = mRecyclerView.getLayoutManager();
                    if (lm != null) {
                        int visibleItemCount = lm.getChildCount();
                        int totalItemCount = lm.getItemCount();
                        int firstVisible = 0;
                        if (lm instanceof LinearLayoutManager) {
                            firstVisible = ((LinearLayoutManager) lm).findFirstVisibleItemPosition();
                        }
                        if ((visibleItemCount + firstVisible) >= totalItemCount - 6) {
                            loadNextPageFromCloud();
                        }
                    }
                }
            }
        });

        // Initialize loader
        if (mCategoryType == CATEGORY_CUSTOM_WIDGET) {
            String mediaType = mCustomFilterSpec != null ? mCustomFilterSpec.mediaType : LucentWidgetManager.MEDIA_ALL;
            if (!LucentWidgetManager.MEDIA_TV.equals(mediaType)) {
                LoaderManager.getInstance(this).initLoader(CATEGORY_MOVIES, null, this);
            }
            if (!LucentWidgetManager.MEDIA_MOVIE.equals(mediaType)) {
                LoaderManager.getInstance(this).initLoader(CATEGORY_TV_SHOWS, null, this);
            }
        } else {
            LoaderManager.getInstance(this).initLoader(mCategoryType, null, this);
        }
        if (mCategoryType == CATEGORY_DOWNLOADS) {
            reloadDownloads();
        }
        if (mCategoryType == CATEGORY_RECENT || mCategoryType == CATEGORY_UNWATCHED
                || mCategoryType == CATEGORY_TOP_RATED || mCategoryType == CATEGORY_GENRES
                || mCategoryType == CATEGORY_FAVORITES) {
            // Also load TV shows so recently added episodes can be grouped into full Series
            // (Tvshow) objects, unwatched/top-rated shows are included, and genres can be
            // populated
            LoaderManager.getInstance(this).initLoader(CATEGORY_TV_SHOWS, null, this);
        }
        if (mCategoryType == CATEGORY_GENRES) {
            LoaderManager.getInstance(this).initLoader(CATEGORY_MOVIES, null, this);
        } else if (mCategoryType == CATEGORY_MOVIES || mCategoryType == CATEGORY_ANIME
                || mCategoryType == CATEGORY_FAVORITES) {
            // Also load Collections so movies belonging to collections can be grouped
            LoaderManager.getInstance(this).initLoader(LOADER_COLLECTIONS_ID, null, this);
        }
    }

    @Override
    public void onStart() {
        super.onStart();
        if (mCategoryType == CATEGORY_DOWNLOADS) {
            LucentDownloadManager.getInstance().addListener(mDownloadsListener);
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        if (getActivity() != null) {
            View tb = getActivity().findViewById(R.id.main_toolbar);
            if (tb != null) {
                tb.setVisibility(View.GONE);
            }
        }
        if (mCategoryType == CATEGORY_DOWNLOADS) {
            reloadDownloads();
        }
    }

    @Override
    public void onStop() {
        super.onStop();
        LucentDownloadManager.getInstance().removeListener(mDownloadsListener);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (getContext() != null) {
            com.archos.mediacenter.video.sync.FirebaseSyncManager.getInstance(getContext().getApplicationContext())
                    .resetCategoryPagination();
        }
        if (getActivity() instanceof MainActivity ma) {
            ma.updateToolbarAndDock();
            ma.resetNavDockBackdrop();
        }
    }

    private void toggleViewMode() {
        mIsGridMode = !mIsGridMode;
        if (getContext() != null) {
            PreferenceManager.getDefaultSharedPreferences(getContext())
                    .edit()
                    .putBoolean(PREF_VIEW_MODE_GRID, mIsGridMode)
                    .apply();
        }

        updateViewModeIcon();

        // Adjust RecyclerView padding and layout manager
        int hPad = mIsGridMode ? (int) (12 * getResources().getDisplayMetrics().density) : 0;
        int topPad = mRecyclerView.getPaddingTop();
        int botPad = mRecyclerView.getPaddingBottom();
        mRecyclerView.setPadding(hPad, topPad, hPad, botPad);

        mRecyclerView.setLayoutManager(mIsGridMode ? mGridLayoutManager : mLinearLayoutManager);
        mAdapter.notifyDataSetChanged();
    }

    private void updateViewModeIcon() {
        if (mIvViewMode == null)
            return;
        // In Grid mode, show the Tiles icon so tapping switches to Tiles; and
        // vice-versa
        mIvViewMode.setImageResource(mIsGridMode ? R.drawable.ic_view_tiles : R.drawable.ic_view_grid);
    }

    private void showSettingsMenu(View anchor) {
        if (getContext() == null || getActivity() == null)
            return;
        LiquidGlassMenu popup = new LiquidGlassMenu(getContext(), anchor);
        popup.add(1, mIsGridMode ? "Switch to Tiles View" : "Switch to Grid View",
                mIsGridMode ? R.drawable.ic_view_tiles : R.drawable.ic_view_grid);
        popup.add(2, "Force Sync Now", R.drawable.ic_refresh_glass);

        popup.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == 1) {
                toggleViewMode();
                return true;
            } else if (item.getItemId() == 2) {
                try {
                    com.google.firebase.firestore.FirebaseFirestore.getInstance().collection("servers")
                            .get()
                            .addOnSuccessListener(querySnapshot -> {
                                if (querySnapshot != null) {
                                    for (com.google.firebase.firestore.DocumentSnapshot doc : querySnapshot
                                            .getDocuments()) {
                                        doc.getReference().update("forceSyncRequestedAt", System.currentTimeMillis());
                                    }
                                }
                            });
                } catch (Throwable ignored) {
                }
                mItems.clear();
                if (mAdapter != null) {
                    mAdapter.notifyDataSetChanged();
                }
                com.archos.mediacenter.video.sync.FirebaseSyncManager.getInstance(requireContext())
                        .syncAllConfiguredServers();
                LoaderManager.getInstance(this).restartLoader(mCategoryType, null, this);
                Toast.makeText(requireContext(), "Force sync signal sent to server agent!", Toast.LENGTH_SHORT).show();
                return true;
            }
            return false;
        });
        popup.show();
    }

    private void applyTheme(View root) {
        if (root == null || getContext() == null)
            return;
        boolean isDark = ThemeManager.getInstance(getContext()).isBlackTheme();
        boolean isIncognito = PrivateMode.isActive();

        int textPrimary = isDark ? Color.WHITE : Color.parseColor("#111318");
        int textSecondary = isDark ? Color.parseColor("#8E929B") : Color.parseColor("#666666");

        if (isDark) {
            if (isIncognito) {
                root.setBackgroundColor(Color.BLACK);
            } else {
                root.setBackground(ThemeManager.getInstance(getContext()).getPhoneCategoryGradient());
            }
        } else {
            root.setBackgroundColor(Color.parseColor("#F4F6F9"));
        }

        // Theme-based top-to-bottom header gradient that protects the status bar &
        // header controls on scroll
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

        // Ensure status bar icon contrast matches the theme
        if (getActivity() != null && getActivity().getWindow() != null) {
            try {
                androidx.core.view.WindowInsetsControllerCompat insetsController = new androidx.core.view.WindowInsetsControllerCompat(
                        getActivity().getWindow(), getActivity().getWindow().getDecorView());
                insetsController.setAppearanceLightStatusBars(!isDark);
            } catch (Throwable ignored) {
            }
        }

        updateEmptyState();
        if (mInitialLoadingProgress != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            mInitialLoadingProgress.setIndeterminateTintList(
                    ColorStateList.valueOf(isDark ? Color.WHITE : Color.parseColor("#111318")));
        }
        if (mTopBtnBack != null) {
            mTopBtnBack.refreshTheme(isDark);
        }
        if (mTopRightCapsule != null) {
            mTopRightCapsule.refreshTheme(isDark);
        }
        if (mTopTitle != null) {
            mTopTitle.setTextColor(textPrimary);
        }
        View backIcon = root.findViewById(R.id.top_btn_back_icon);
        if (backIcon instanceof ImageView) {
            ((ImageView) backIcon).setColorFilter(textPrimary);
        }
        if (mIvViewMode != null) {
            mIvViewMode.setColorFilter(textPrimary);
        }
        View settingsIcon = root.findViewById(R.id.iv_settings);
        if (settingsIcon instanceof ImageView) {
            ((ImageView) settingsIcon).setColorFilter(textPrimary);
        }
    }

    private void applyDownloadedMetaIfMissing(Video v) {
        if (v == null || getContext() == null)
            return;
        String fp = v.getFilePath();
        if (fp != null) {
            LucentDownloadManager.DownloadedMeta meta = LucentDownloadManager.getDownloadedMetadata(getContext(), fp);
            if (meta != null) {
                if (meta.posterUri != null && !meta.posterUri.isEmpty()) {
                    v.setPosterUri(Uri.parse(meta.posterUri));
                }
                if (meta.title != null && !meta.title.isEmpty()) {
                    v.setName(meta.title);
                }
                if (meta.durationMs > 0) {
                    v.setDuration((int) meta.durationMs);
                }
                if (meta.year > 0) {
                    v.setYear(meta.year);
                }
                if (meta.rating > 0) {
                    v.setRating(meta.rating);
                }
                if (meta.plot != null) {
                    v.setDescriptionBody(meta.plot);
                }
                return;
            }
        }
        // Fallback: check VideoStore by matching title for poster only (preserve real
        // filename)
        if (v.getPosterUri() == null && v.getName() != null) {
            String searchTitle = v.getName();
            if (searchTitle.contains(" (") && searchTitle.endsWith(")")) {
                int p = searchTitle.lastIndexOf(" (");
                searchTitle = searchTitle.substring(0, p).trim();
            }
            try (Cursor tc = getContext().getContentResolver().query(
                    VideoStore.Video.Media.EXTERNAL_CONTENT_URI,
                    new String[] { VideoStore.Video.VideoColumns.SCRAPER_COVER,
                            VideoStore.Video.VideoColumns.SCRAPER_TITLE },
                    VideoStore.Video.VideoColumns.TITLE + " = ? OR " + VideoStore.Video.VideoColumns.SCRAPER_TITLE
                            + " = ?",
                    new String[] { searchTitle, searchTitle },
                    null)) {
                if (tc != null && tc.moveToFirst()) {
                    String p = tc.getString(0);
                    if (p != null && !p.isEmpty()) {
                        v.setPosterUri(Uri.parse(p));
                    }
                }
            } catch (Throwable ignored) {
            }
        }
    }

    @NonNull
    @Override
    public Loader<Cursor> onCreateLoader(int id, @Nullable Bundle args) {
        Context context = requireContext();
        return switch (id) {
            case CATEGORY_RESUME -> new WatchingUpNextLoader(context);
            case CATEGORY_RECENT -> new LastAddedLoader(context, 1000, false);
            case CATEGORY_MOVIES ->
                new MoviesLoader(context, false, false, 0);
            case CATEGORY_COLLECTION -> new MovieCollectionLoader(context, mCollectionId);
            case LOADER_COLLECTIONS_ID -> new AllCollectionsLoader(context);
            case CATEGORY_TV_SHOWS -> new AllTvshowsLoader(context);
            case CATEGORY_ANIME -> new AnimesNShowsLoader(context);
            case CATEGORY_UNWATCHED -> new MoviesLoader(context, MoviesLoader.DEFAULT_SORT, false, true, false, 0);
            case CATEGORY_TOP_RATED -> new MoviesLoader(context,
                    VideoStore.Video.VideoColumns.SCRAPER_RATING + " DESC LIMIT 100", true, true, false, 0);
            case CATEGORY_OTHERS -> new NonScrapedVideosLoader(context);
            case CATEGORY_ALL_FILES -> new AllVideosLoader(context);
            case CATEGORY_GENRES -> new MoviesByGenreLoader(context).getV4CursorLoader(false, false);
            case CATEGORY_GENRE_MOVIES -> new GenreContentLoader(context, mGenreId, mTitle);
            case CATEGORY_CAST -> new CastContentLoader(context, mTitle);
            case CATEGORY_ALL_COLLECTIONS -> new AllCollectionsLoader(context);
            case CATEGORY_PLAYLISTS -> new com.archos.mediacenter.video.browser.loader.VideosByListLoader(context);
            case CATEGORY_FAVORITES, CATEGORY_DOWNLOADS -> new AllVideosLoader(context);
            default ->
                new MoviesLoader(context, true, VideoLoader.ALLVIDEO_THROTTLE, VideoLoader.ALLVIDEO_THROTTLE_DELAY);
        };
    }

    @Override
    public void onLoadFinished(@NonNull Loader<Cursor> loader, Cursor data) {
        if (!isAdded())
            return;

        if (loader.getId() == LOADER_COLLECTIONS_ID) {
            mCollectionsMap.clear();
            if (data != null && data.moveToFirst()) {
                CollectionCursorMapper mapper = new CollectionCursorMapper();
                mapper.bindColumns(data);
                do {
                    Collection c = (Collection) mapper.bind(data);
                    if (c != null) {
                        mCollectionsMap.put(c.getCollectionId(), c);
                    }
                } while (data.moveToNext());
            }
            if (mCategoryType == CATEGORY_MOVIES && mLastMoviesCursor != null) {
                processMovies(mLastMoviesCursor);
            } else if (mCategoryType == CATEGORY_ANIME && mLastAnimeCursor != null) {
                processAnime(mLastAnimeCursor);
            } else if (mCategoryType == CATEGORY_FAVORITES) {
                LoaderManager.getInstance(this).restartLoader(CATEGORY_FAVORITES, null, this);
            }
            return;
        }

        if (loader.getId() == CATEGORY_MOVIES) {
            mLastMoviesCursor = data;
            if (mCategoryType == CATEGORY_MOVIES) {
                processMovies(data);
            } else if (mCategoryType == CATEGORY_CUSTOM_WIDGET) {
                mCustomMovieCandidates.clear();
                if (data != null && data.moveToFirst()) {
                    VideoCursorMapper mapper = new VideoCursorMapper();
                    mapper.publicBindColumns(data);
                    do {
                        Video v = (Video) mapper.bind(data);
                        if (v != null)
                            mCustomMovieCandidates.add(v);
                    } while (data.moveToNext());
                }
                applyCustomWidgetFilter();
            } else if (mCategoryType == CATEGORY_GENRES) {
                cacheRawMovies(data);
                populateGenresFromLibrary();
            }
            return;
        }

        if (loader.getId() == CATEGORY_ANIME) {
            mLastAnimeCursor = data;
            processAnime(data);
            return;
        }

        if (loader.getId() == CATEGORY_COLLECTION) {
            mItems.clear();
            if (data != null && data.moveToFirst()) {
                VideoCursorMapper mapper = new VideoCursorMapper();
                mapper.publicBindColumns(data);
                do {
                    Video v = (Video) mapper.bind(data);
                    if (v != null) {
                        mItems.add(v);
                    }
                } while (data.moveToNext());
            }
            mAdapter.notifyDataSetChanged();
            updateEmptyState();
            return;
        }

        if (loader.getId() == CATEGORY_ALL_COLLECTIONS) {
            mItems.clear();
            if (data != null && data.moveToFirst()) {
                CollectionCursorMapper mapper = new CollectionCursorMapper();
                mapper.bindColumns(data);
                do {
                    Collection c = (Collection) mapper.bind(data);
                    if (c != null) {
                        mItems.add(c);
                    }
                } while (data.moveToNext());
            }
            mAdapter.notifyDataSetChanged();
            updateEmptyState();
            return;
        }

        if (loader.getId() == CATEGORY_PLAYLISTS) {
            mItems.clear();
            mAdapter.notifyDataSetChanged();
            updateEmptyState();
            return;
        }

        if (loader.getId() == CATEGORY_GENRES) {
            mItems.clear();
            if (data != null && data.moveToFirst()) {
                int colId = data.getColumnIndex(MoviesByGenreLoader.COLUMN_SUBSET_ID);
                int colName = data.getColumnIndex(MoviesByGenreLoader.COLUMN_SUBSET_NAME);
                int colList = data.getColumnIndex("list");
                int colPo = data.getColumnIndex(MoviesByGenreLoader.COLUMN_LIST_OF_POSTER_FILES);
                int colBd = data.getColumnIndex("bd_file_list");
                int colNum = data.getColumnIndex(MoviesByGenreLoader.COLUMN_NUMBER_OF_MOVIES);
                int colMovie = data.getColumnIndex(MoviesByGenreLoader.COLUMN_MOVIE_COUNT);
                int colShow = data.getColumnIndex(MoviesByGenreLoader.COLUMN_SHOW_COUNT);
                do {
                    long gid = colId >= 0 ? data.getLong(colId) : -1L;
                    String name = colName >= 0 ? data.getString(colName) : null;
                    if (name == null || name.trim().isEmpty())
                        continue;
                    String list = colList >= 0 ? data.getString(colList) : "";
                    String po = colPo >= 0 ? data.getString(colPo) : null;
                    String bd = colBd >= 0 ? data.getString(colBd) : null;
                    int count = colNum >= 0 ? data.getInt(colNum) : 0;
                    int movieCount = colMovie >= 0 ? data.getInt(colMovie) : 0;
                    int showCount = colShow >= 0 ? data.getInt(colShow) : 0;

                    String firstPo = null;
                    if (po != null && !po.isEmpty()) {
                        String[] parts = po.split(",");
                        if (parts.length > 0)
                            firstPo = parts[0].trim();
                    }
                    String firstBd = null;
                    if (bd != null && !bd.isEmpty()) {
                        String[] parts = bd.split(",");
                        if (parts.length > 0)
                            firstBd = parts[0].trim();
                    }
                    if (count <= 0 && (movieCount > 0 || showCount > 0)) {
                        count = movieCount + showCount;
                    }
                    mItems.add(new Genre(gid, name, count, movieCount, showCount, list, firstPo, firstBd));
                } while (data.moveToNext());
            }
            populateGenresFromLibrary();
            assignDistinctGenrePosters();
            mItems.sort((o1, o2) -> {
                String n1 = (o1 instanceof Base b1) ? b1.getName() : "";
                String n2 = (o2 instanceof Base b2) ? b2.getName() : "";
                if (n1 == null)
                    n1 = "";
                if (n2 == null)
                    n2 = "";
                return n1.compareToIgnoreCase(n2);
            });
            mAdapter.notifyDataSetChanged();
            updateEmptyState();
            return;
        }

        if (loader.getId() == CATEGORY_GENRE_MOVIES || loader.getId() == CATEGORY_CAST) {
            List<Object> freshCast = new ArrayList<>();
            if (data != null && data.moveToFirst()) {
                AnimesNShowsMapper mapper = new AnimesNShowsMapper();
                mapper.publicBindColumns(data);
                do {
                    Object obj = mapper.publicBind(data);
                    if (obj != null) {
                        freshCast.add(obj);
                    }
                } while (data.moveToNext());
            }
            appendOrUpdateItems(freshCast);
            if (mEmptyView != null && mItems.isEmpty()) {
                mEmptyView.setText(loader.getId() == CATEGORY_CAST
                        ? "No videos found featuring " + mTitle
                        : "No videos found for " + mTitle);
            }
            return;
        }

        if (loader.getId() == CATEGORY_TV_SHOWS) {
            mTvshowsMap.clear();
            if (data != null && data.moveToFirst()) {
                TvshowCursorMapper mapper = new TvshowCursorMapper();
                mapper.bindColumns(data);
                do {
                    Tvshow s = (Tvshow) mapper.bind(data);
                    if (s != null && s.getName() != null) {
                        mTvshowsMap.put(LucentHomeFragment.getShowMatchKey(
                                s.getOnlineId(), s.getTvshowId(), s.getName()), s);
                    }
                } while (data.moveToNext());
            }

            if (mCategoryType == CATEGORY_CUSTOM_WIDGET) {
                mCustomTvCandidates.clear();
                mCustomTvCandidates.addAll(mTvshowsMap.values());
                applyCustomWidgetFilter();
                return;
            }
            if (mCategoryType == CATEGORY_TV_SHOWS) {
                List<Object> freshShows = new ArrayList<>(mTvshowsMap.values());
                freshShows.sort((o1, o2) -> {
                    String n1 = (o1 instanceof Base b1) ? b1.getName() : "";
                    String n2 = (o2 instanceof Base b2) ? b2.getName() : "";
                    if (n1 == null)
                        n1 = "";
                    if (n2 == null)
                        n2 = "";
                    return n1.compareToIgnoreCase(n2);
                });
                appendOrUpdateItems(freshShows);
            } else if (mCategoryType == CATEGORY_GENRES) {
                assignDistinctGenrePosters();
                if (mAdapter != null)
                    mAdapter.notifyDataSetChanged();
            } else if (mCategoryType == CATEGORY_RECENT && mLastAddedCursor != null) {
                // Re-process recently added with mapped TV shows
                processRecentlyAdded(mLastAddedCursor);
            } else if (mCategoryType == CATEGORY_UNWATCHED) {
                List<Object> freshUnwatched = new ArrayList<>(mItems);
                Set<String> seenKeys = new HashSet<>();
                for (Object item : freshUnwatched) {
                    seenKeys.add(LucentHomeFragment.getMediaUniqueKey(item));
                }
                for (Tvshow s : mTvshowsMap.values()) {
                    if (s != null && !s.isWatched() && seenKeys.add(LucentHomeFragment.getMediaUniqueKey(s))) {
                        freshUnwatched.add(s);
                    }
                }
                appendOrUpdateItems(freshUnwatched);
            } else if (mCategoryType == CATEGORY_TOP_RATED) {
                List<Object> freshTopRated = new ArrayList<>(mItems);
                Set<String> seenKeys = new HashSet<>();
                Set<String> seenTitles = new HashSet<>();
                for (Object item : freshTopRated) {
                    seenKeys.add(LucentHomeFragment.getMediaUniqueKey(item));
                    String title = (item instanceof Base) ? ((Base) item).getName() : "";
                    if (title != null && !title.isEmpty()) {
                        seenTitles.add(title.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", ""));
                    }
                }
                for (Tvshow s : mTvshowsMap.values()) {
                    if (s != null && s.getRating() > 0) {
                        String t = s.getName() != null
                                ? s.getName().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "")
                                : "";
                        if (seenKeys.add(LucentHomeFragment.getMediaUniqueKey(s))
                                && (t.isEmpty() || seenTitles.add(t))) {
                            freshTopRated.add(s);
                        }
                    }
                }
                freshTopRated.sort((a, b) -> {
                    float rA = (a instanceof Movie) ? ((Movie) a).getRating()
                            : (a instanceof Tvshow ? ((Tvshow) a).getRating() : 0f);
                    float rB = (b instanceof Movie) ? ((Movie) b).getRating()
                            : (b instanceof Tvshow ? ((Tvshow) b).getRating() : 0f);
                    return Float.compare(rB, rA);
                });
                appendOrUpdateItems(freshTopRated);
            } else if (mCategoryType == CATEGORY_FAVORITES) {
                LoaderManager.getInstance(this).restartLoader(CATEGORY_FAVORITES, null, this);
            } else if (mCategoryType == CATEGORY_GENRES) {
                populateGenresFromLibrary();
            }
            return;
        }

        if (loader.getId() == CATEGORY_RECENT) {
            mLastAddedCursor = data;
            processRecentlyAdded(data);
            return;
        }

        if (loader.getId() == CATEGORY_DOWNLOADS) {
            List<Object> freshList = new ArrayList<>();
            List<LucentDownloadTask> activeTasks = LucentDownloadManager.getInstance().getActiveTasks();
            if (activeTasks != null && !activeTasks.isEmpty()) {
                freshList.addAll(activeTasks);
            }
            Set<String> addedPaths = new HashSet<>();
            if (data != null && data.moveToFirst()) {
                VideoCursorMapper mapper = new VideoCursorMapper();
                mapper.publicBindColumns(data);
                do {
                    Video v = (Video) mapper.bind(data);
                    if (v != null && v.getFilePath() != null) {
                        String fp = v.getFilePath();
                        if (fp.contains("/Download/Lucent/") || fp.contains("/Lucent/Movie")
                                || fp.contains("/Lucent/Series")) {
                            applyDownloadedMetaIfMissing(v);
                            freshList.add(v);
                            addedPaths.add(fp);
                        }
                    }
                } while (data.moveToNext());
            }

            // Scan disk directly so any newly downloaded file appears immediately even
            // before MediaScanner
            List<java.io.File> downloadedFiles = com.archos.mediacenter.video.browser.download.LucentDownloadManager
                    .getAllDownloadedFiles();
            for (java.io.File file : downloadedFiles) {
                if (!addedPaths.contains(file.getAbsolutePath())) {
                    com.archos.mediacenter.video.browser.adapters.object.NonIndexedVideo niv = new com.archos.mediacenter.video.browser.adapters.object.NonIndexedVideo(
                            file.getAbsolutePath());
                    applyDownloadedMetaIfMissing(niv);
                    freshList.add(niv);
                    addedPaths.add(file.getAbsolutePath());
                }
            }
            appendOrUpdateItems(freshList);
            return;
        }

        List<Object> freshList = new ArrayList<>();
        if (data != null && data.moveToFirst()) {
            switch (loader.getId()) {
                case CATEGORY_RESUME -> {
                    VideoCursorMapper mapper = new VideoCursorMapper();
                    mapper.publicBindColumns(data);
                    do {
                        Video v = (Video) mapper.bind(data);
                        if (v != null && (v.getResumeMs() > 0 || v.getRemoteResumeMs() > 0)) {
                            freshList.add(v);
                        }
                    } while (data.moveToNext());
                }
                case CATEGORY_UNWATCHED -> {
                    VideoCursorMapper mapper = new VideoCursorMapper();
                    mapper.publicBindColumns(data);
                    do {
                        Video v = (Video) mapper.bind(data);
                        if (v != null) {
                            freshList.add(v);
                        }
                    } while (data.moveToNext());
                    for (Tvshow s : mTvshowsMap.values()) {
                        if (s != null && !s.isWatched() && !freshList.contains(s)) {
                            freshList.add(s);
                        }
                    }
                }
                case CATEGORY_TOP_RATED -> {
                    VideoCursorMapper mapper = new VideoCursorMapper();
                    mapper.publicBindColumns(data);
                    Set<String> seenTopKeys = new HashSet<>();
                    do {
                        Video v = (Video) mapper.bind(data);
                        if (v != null && seenTopKeys.add(LucentHomeFragment.getMediaUniqueKey(v))) {
                            freshList.add(v);
                        }
                    } while (data.moveToNext());
                    for (Tvshow s : mTvshowsMap.values()) {
                        if (s != null && s.getRating() > 0
                                && seenTopKeys.add(LucentHomeFragment.getMediaUniqueKey(s))) {
                            freshList.add(s);
                        }
                    }
                    freshList.sort((a, b) -> {
                        float rA = (a instanceof Movie) ? ((Movie) a).getRating()
                                : (a instanceof Tvshow ? ((Tvshow) a).getRating() : 0f);
                        float rB = (b instanceof Movie) ? ((Movie) b).getRating()
                                : (b instanceof Tvshow ? ((Tvshow) b).getRating() : 0f);
                        return Float.compare(rB, rA);
                    });
                }
                case CATEGORY_FAVORITES -> {
                    VideoCursorMapper mapper = new VideoCursorMapper();
                    mapper.publicBindColumns(data);
                    LucentFavoritesManager favMgr = LucentFavoritesManager.getInstance();
                    do {
                        Video v = (Video) mapper.bind(data);
                        if (v != null && favMgr.isFavorite(getContext(), v)) {
                            freshList.add(v);
                        }
                    } while (data.moveToNext());
                    if (mTvshowsMap != null) {
                        for (Tvshow show : mTvshowsMap.values()) {
                            if (show != null && favMgr.isFavorite(getContext(), show) && !freshList.contains(show)) {
                                freshList.add(show);
                            }
                        }
                    }
                    if (mCollectionsMap != null) {
                        for (Collection coll : mCollectionsMap.values()) {
                            if (coll != null && favMgr.isFavorite(getContext(), coll) && !freshList.contains(coll)) {
                                freshList.add(coll);
                            }
                        }
                    }
                }
                case CATEGORY_OTHERS, CATEGORY_ALL_FILES -> {
                    VideoCursorMapper mapper = new VideoCursorMapper();
                    mapper.publicBindColumns(data);
                    do {
                        Video v = (Video) mapper.bind(data);
                        if (v != null) {
                            freshList.add(v);
                        }
                    } while (data.moveToNext());
                }
            }
        }

        appendOrUpdateItems(freshList);
    }

    private void processMovies(Cursor data) {
        List<Object> freshMovies = new ArrayList<>();
        if (data != null && data.moveToFirst()) {
            VideoCursorMapper mapper = new VideoCursorMapper();
            mapper.publicBindColumns(data);

            int collIdCol = data.getColumnIndex(VideoStore.Video.VideoColumns.SCRAPER_C_ID);
            if (collIdCol < 0)
                collIdCol = data.getColumnIndex("m_coll_id");
            int collNameCol = data.getColumnIndex(VideoStore.Video.VideoColumns.SCRAPER_C_NAME);
            if (collNameCol < 0)
                collNameCol = data.getColumnIndex("m_coll_name");
            int collPosterCol = data.getColumnIndex(VideoStore.Video.VideoColumns.SCRAPER_C_POSTER_LARGE_FILE);
            if (collPosterCol < 0)
                collPosterCol = data.getColumnIndex("m_coll_po_large_file");
            int collPosterUrlCol = data.getColumnIndex(VideoStore.Video.VideoColumns.SCRAPER_C_POSTER_LARGE_URL);
            if (collPosterUrlCol < 0)
                collPosterUrlCol = data.getColumnIndex("m_coll_po_large_url");
            int collDescCol = data.getColumnIndex(VideoStore.Video.VideoColumns.SCRAPER_C_DESCRIPTION);
            if (collDescCol < 0)
                collDescCol = data.getColumnIndex("m_coll_description");

            // Count occurrences of each collection present in current movie library
            Map<Long, Integer> localCollCounts = new HashMap<>();
            if (collIdCol >= 0) {
                do {
                    if (!data.isNull(collIdCol)) {
                        long cid = data.getLong(collIdCol);
                        if (cid > 0) {
                            localCollCounts.put(cid, localCollCounts.getOrDefault(cid, 0) + 1);
                        }
                    }
                } while (data.moveToNext());
                data.moveToFirst();
            }

            Set<Long> seenCollections = new HashSet<>();

            do {
                long collId = (collIdCol >= 0 && !data.isNull(collIdCol)) ? data.getLong(collIdCol) : -1L;
                int count = localCollCounts.getOrDefault(collId, 0);
                Collection coll = (collId > 0) ? mCollectionsMap.get(collId) : null;
                if (coll != null) {
                    coll.setMovieCollectionCount(count);
                }

                // Only group into a collection if there are 2 or more movies present from this
                // collection
                if (collId > 0 && count > 1) {
                    if (coll != null) {
                        if (seenCollections.add(collId)) {
                            if (coll.getName() == null || coll.getName().trim().isEmpty()) {
                                String cachedName = LucentArtworkCache.getCollectionTitle(getContext(), collId);
                                if (cachedName != null && !cachedName.isEmpty()) {
                                    coll.setName(cachedName);
                                }
                            }
                            String officialPoster = getContext() != null
                                    ? com.archos.mediacenter.video.utils.LucentArtworkCache
                                            .getCollectionThumbnail(getContext(), collId)
                                    : null;
                            Uri pUri = (officialPoster != null && !officialPoster.isEmpty()) ? Uri.parse(officialPoster)
                                    : null;
                            if (pUri == null) {
                                String cPoster = collPosterCol >= 0 ? data.getString(collPosterCol) : null;
                                String cPosterUrl = collPosterUrlCol >= 0 ? data.getString(collPosterUrlCol) : null;
                                pUri = com.archos.mediacenter.video.browser.adapters.mappers.VideoCursorMapper
                                        .resolvePosterUri(cPoster, cPosterUrl);
                            }
                            if (pUri != null) {
                                coll.setPosterUri(pUri);
                            } else if (coll.getPosterUri() == null) {
                                Video v = (Video) mapper.bind(data);
                                if (v != null && v.getPosterUri() != null) {
                                    coll.setPosterUri(v.getPosterUri());
                                }
                            }
                            freshMovies.add(coll);
                        }
                        continue;
                    }

                    // Fallback from cursor if AllCollectionsLoader hasn't loaded this item yet
                    String cName = collNameCol >= 0 ? data.getString(collNameCol) : null;
                    if (cName == null || cName.trim().isEmpty() || "null".equalsIgnoreCase(cName.trim())) {
                        cName = LucentArtworkCache.getCollectionTitle(getContext(), collId);
                    }
                    if (seenCollections.add(collId)) {
                        String officialPoster = getContext() != null
                                ? com.archos.mediacenter.video.utils.LucentArtworkCache
                                        .getCollectionThumbnail(getContext(), collId)
                                : null;
                        Uri pUri = (officialPoster != null && !officialPoster.isEmpty()) ? Uri.parse(officialPoster)
                                : null;
                        if (pUri == null) {
                            String cPoster = collPosterCol >= 0 ? data.getString(collPosterCol) : null;
                            String cPosterUrl = collPosterUrlCol >= 0 ? data.getString(collPosterUrlCol) : null;
                            pUri = com.archos.mediacenter.video.browser.adapters.mappers.VideoCursorMapper
                                    .resolvePosterUri(cPoster, cPosterUrl);
                        }
                        if (pUri == null) {
                            Video v = (Video) mapper.bind(data);
                            if (v != null) {
                                pUri = v.getPosterUri();
                            }
                        }
                        String cDesc = collDescCol >= 0 ? data.getString(collDescCol) : null;
                        Collection fallbackColl = new Collection(collId, cName != null ? cName : "", pUri, null, count,
                                count, 0, false,
                                false, cDesc, 0);
                        freshMovies.add(fallbackColl);
                    }
                    continue;
                }

                Video v = (Video) mapper.bind(data);
                if (v != null) {
                    freshMovies.add(v);
                }
            } while (data.moveToNext());

            // Alphabetical sort by title
            freshMovies.sort((o1, o2) -> {
                String n1 = (o1 instanceof Base b1) ? b1.getName() : "";
                String n2 = (o2 instanceof Base b2) ? b2.getName() : "";
                if (n1 == null)
                    n1 = "";
                if (n2 == null)
                    n2 = "";
                return n1.compareToIgnoreCase(n2);
            });
        }
        appendOrUpdateItems(freshMovies);
    }

    private void processAnime(Cursor data) {
        List<Object> freshAnime = new ArrayList<>();
        if (data != null && data.moveToFirst()) {
            AnimesNShowsMapper mapper = new AnimesNShowsMapper();
            mapper.publicBindColumns(data);

            boolean groupCollections = false;
            try {
                if (getContext() != null) {
                    groupCollections = PreferenceManager.getDefaultSharedPreferences(getContext())
                            .getBoolean(VideoPreferencesCommon.KEY_GROUP_COLLECTIONS_ON_HOME,
                                    VideoPreferencesCommon.GROUP_COLLECTIONS_ON_HOME_DEFAULT);
                }
            } catch (Throwable ignored) {
            }

            int collIdCol = data.getColumnIndex(VideoStore.Video.VideoColumns.SCRAPER_C_ID);
            if (collIdCol < 0)
                collIdCol = data.getColumnIndex("m_coll_id");
            int collNameCol = data.getColumnIndex(VideoStore.Video.VideoColumns.SCRAPER_C_NAME);
            if (collNameCol < 0)
                collNameCol = data.getColumnIndex("m_coll_name");
            int collPosterCol = data.getColumnIndex(VideoStore.Video.VideoColumns.SCRAPER_C_POSTER_LARGE_FILE);
            if (collPosterCol < 0)
                collPosterCol = data.getColumnIndex("m_coll_po_large_file");
            int collPosterUrlCol = data.getColumnIndex(VideoStore.Video.VideoColumns.SCRAPER_C_POSTER_LARGE_URL);
            if (collPosterUrlCol < 0)
                collPosterUrlCol = data.getColumnIndex("m_coll_po_large_url");
            int collDescCol = data.getColumnIndex(VideoStore.Video.VideoColumns.SCRAPER_C_DESCRIPTION);
            if (collDescCol < 0)
                collDescCol = data.getColumnIndex("m_coll_description");

            Map<Long, Integer> localCollCounts = new HashMap<>();
            Map<Long, Integer> localCollWatchedCounts = new HashMap<>();
            int traktCol = data.getColumnIndex(VideoStore.Video.VideoColumns.ARCHOS_TRAKT_SEEN);
            int bmCol = data.getColumnIndex(VideoStore.Video.VideoColumns.BOOKMARK);
            if (groupCollections && collIdCol >= 0) {
                do {
                    if (!data.isNull(collIdCol)) {
                        long cid = data.getLong(collIdCol);
                        if (cid > 0) {
                            localCollCounts.put(cid, localCollCounts.getOrDefault(cid, 0) + 1);
                            boolean w = (traktCol >= 0 && data.getInt(traktCol) == 1)
                                    || (bmCol >= 0 && data.getInt(bmCol) == PlayerActivity.LAST_POSITION_END);
                            if (w) {
                                localCollWatchedCounts.put(cid, localCollWatchedCounts.getOrDefault(cid, 0) + 1);
                            }
                        }
                    }
                } while (data.moveToNext());
                data.moveToFirst();
            }

            Set<Long> seenCollections = new HashSet<>();

            do {
                if (groupCollections && collIdCol >= 0) {
                    long collId = !data.isNull(collIdCol) ? data.getLong(collIdCol) : -1L;
                    int count = localCollCounts.getOrDefault(collId, 0);
                    Collection coll = (collId > 0) ? mCollectionsMap.get(collId) : null;
                    if (coll != null) {
                        coll.setMovieCollectionCount(count);
                        coll.setMovieCollectionWatchedCount(localCollWatchedCounts.getOrDefault(collId, 0));
                    }

                    if (collId > 0 && count > 1) {
                        if (coll != null) {
                            if (seenCollections.add(collId)) {
                                if (coll.getName() == null || coll.getName().trim().isEmpty()) {
                                    String cachedName = LucentArtworkCache.getCollectionTitle(getContext(), collId);
                                    if (cachedName != null && !cachedName.isEmpty()) {
                                        coll.setName(cachedName);
                                    }
                                }
                                String officialPoster = getContext() != null
                                        ? com.archos.mediacenter.video.utils.LucentArtworkCache
                                                .getCollectionThumbnail(getContext(), collId)
                                        : null;
                                Uri pUri = (officialPoster != null && !officialPoster.isEmpty())
                                        ? Uri.parse(officialPoster)
                                        : null;
                                if (pUri == null) {
                                    String cPoster = collPosterCol >= 0 ? data.getString(collPosterCol) : null;
                                    String cPosterUrl = collPosterUrlCol >= 0 ? data.getString(collPosterUrlCol) : null;
                                    pUri = com.archos.mediacenter.video.browser.adapters.mappers.VideoCursorMapper
                                            .resolvePosterUri(cPoster, cPosterUrl);
                                }
                                if (pUri != null) {
                                    coll.setPosterUri(pUri);
                                } else if (coll.getPosterUri() == null) {
                                    Object obj = mapper.publicBind(data);
                                    if (obj instanceof Video v && v.getPosterUri() != null) {
                                        coll.setPosterUri(v.getPosterUri());
                                    }
                                }
                                freshAnime.add(coll);
                            }
                            continue;
                        }

                        String cName = collNameCol >= 0 ? data.getString(collNameCol) : null;
                        if (cName == null || cName.trim().isEmpty() || "null".equalsIgnoreCase(cName.trim())) {
                            cName = LucentArtworkCache.getCollectionTitle(getContext(), collId);
                        }
                        if (seenCollections.add(collId)) {
                            String officialPoster = getContext() != null
                                    ? com.archos.mediacenter.video.utils.LucentArtworkCache
                                            .getCollectionThumbnail(getContext(), collId)
                                    : null;
                            Uri pUri = (officialPoster != null && !officialPoster.isEmpty())
                                    ? Uri.parse(officialPoster)
                                    : null;
                            if (pUri == null) {
                                String cPoster = collPosterCol >= 0 ? data.getString(collPosterCol) : null;
                                String cPosterUrl = collPosterUrlCol >= 0 ? data.getString(collPosterUrlCol) : null;
                                pUri = com.archos.mediacenter.video.browser.adapters.mappers.VideoCursorMapper
                                        .resolvePosterUri(cPoster, cPosterUrl);
                            }
                            if (pUri == null) {
                                Object obj = mapper.publicBind(data);
                                if (obj instanceof Video v && v.getPosterUri() != null) {
                                    pUri = v.getPosterUri();
                                }
                            }
                            String cDesc = collDescCol >= 0 ? data.getString(collDescCol) : null;
                            int watchedCount = localCollWatchedCounts.getOrDefault(collId, 0);
                            Collection fallbackColl = new Collection(collId, cName != null ? cName : "", pUri, null,
                                    count, count, watchedCount,
                                    (count > 0 && watchedCount >= count), false, cDesc, 0);
                            freshAnime.add(fallbackColl);
                        }
                        continue;
                    }
                }

                Object obj = mapper.publicBind(data);
                if (obj != null) {
                    freshAnime.add(obj);
                }
            } while (data.moveToNext());

            // Alphabetical sort by title
            freshAnime.sort((o1, o2) -> {
                String n1 = (o1 instanceof Base b1) ? b1.getName() : "";
                String n2 = (o2 instanceof Base b2) ? b2.getName() : "";
                if (n1 == null)
                    n1 = "";
                if (n2 == null)
                    n2 = "";
                return n1.compareToIgnoreCase(n2);
            });
        }
        appendOrUpdateItems(freshAnime);
    }

    private void processRecentlyAdded(Cursor data) {
        List<Object> freshRecent = new ArrayList<>();
        if (data != null && data.moveToFirst()) {
            VideoCursorMapper mapper = new VideoCursorMapper();
            mapper.publicBindColumns(data);
            Set<String> seenShowKeys = new HashSet<>();
            do {
                try {
                    Video v = (Video) mapper.bind(data);
                    if (v == null)
                        continue;

                    String uriStr = v.getFileUri() != null ? v.getFileUri().toString() : "";
                    boolean isSyntheticSeason = uriStr.contains("#season") || uriStr.contains("/season_");
                    boolean hasValidShow = (v instanceof Episode epCheck)
                            && epCheck.getShowName() != null && !epCheck.getShowName().trim().isEmpty();
                    if (isSyntheticSeason && !hasValidShow) {
                        continue;
                    }

                    if (v instanceof Episode ep) {
                        String showName = ep.getShowName();
                        if (showName != null && !showName.trim().isEmpty()) {
                            int sIdIdx = data.getColumnIndex(VideoStore.Video.VideoColumns.SCRAPER_SHOW_ID);
                            long showScraperId = (sIdIdx >= 0 && !data.isNull(sIdIdx)) ? data.getLong(sIdIdx) : -1L;
                            long onlineId = ep.getOnlineId();
                            String key = LucentHomeFragment.getShowMatchKey(onlineId, showScraperId, showName);
                            if (seenShowKeys.add(key)) {
                                Tvshow matched = LucentHomeFragment.findMatchedShow(
                                        mTvshowsMap, onlineId, showScraperId, showName);
                                if (matched != null) {
                                    freshRecent.add(matched);
                                } else {
                                    Uri pUri = ep.getPosterUri();
                                    if (pUri == null && onlineId > 0 && getContext() != null) {
                                        String hero = LucentArtworkCache.getHeroUrl(getContext(), "tv", onlineId, true);
                                        if (hero != null && !hero.isEmpty()) {
                                            pUri = Uri.parse(hero);
                                        }
                                    }
                                    Tvshow collective = new Tvshow(
                                            showScraperId > 0 ? showScraperId : ep.getId(),
                                            showName,
                                            pUri != null ? pUri : ep.getFileUri(),
                                            null,
                                            1, 1, ep.isWatched() ? 1 : 0,
                                            false, false, null, null, null, -1, -1, "", 0,
                                            onlineId,
                                            ep.getFilePath());
                                    freshRecent.add(collective);
                                }
                            }
                        } else {
                            freshRecent.add(v);
                        }
                    } else {
                        freshRecent.add(v);
                    }
                } catch (Throwable t) {
                    android.util.Log.w("LucentCategoryDetail", "Error binding recently added item", t);
                }
            } while (data.moveToNext());
        }
        appendOrUpdateItems(freshRecent);
    }

    @Override
    public void onLoaderReset(@NonNull Loader<Cursor> loader) {
        mItems.clear();
        mAdapter.notifyDataSetChanged();
    }

    private void onItemClick(Object item) {
        if (item == null || getContext() == null)
            return;
        String widgetId;
        String widgetTitle = (mTitle != null && !mTitle.isEmpty()) ? mTitle : "Videos";
        switch (mCategoryType) {
            case CATEGORY_RESUME -> widgetId = LucentWidgetManager.ID_RESUME;
            case CATEGORY_RECENT -> widgetId = LucentWidgetManager.ID_RECENTLY_ADDED;
            case CATEGORY_MOVIES -> widgetId = LucentWidgetManager.ID_MOVIES;
            case CATEGORY_TV_SHOWS -> widgetId = LucentWidgetManager.ID_TVSHOWS;
            case CATEGORY_ANIME -> widgetId = LucentWidgetManager.ID_ANIME;
            case CATEGORY_TOP_RATED -> widgetId = LucentWidgetManager.ID_TOP_RATED;
            case CATEGORY_UNWATCHED -> widgetId = LucentWidgetManager.ID_UNWATCHED;
            case CATEGORY_GENRES, CATEGORY_GENRE_MOVIES, CATEGORY_CAST -> widgetId = LucentWidgetManager.ID_GENRES;
            default -> widgetId = LucentWidgetManager.ID_RECENTLY_ADDED;
        }

        if (item instanceof Video video) {
            if (mCategoryType == CATEGORY_DOWNLOADS && getContext() != null) {
                PlayUtils.startVideo(getContext(), video, -1, false, -1, null, -1);
            } else if (mCategoryType == CATEGORY_RESUME && getContext() != null) {
                PlayUtils.startVideo(getContext(), video, PlayerActivity.RESUME_FROM_LAST_POS, false,
                        (int) video.getResumeMs(), null, -1);
            } else {
                VideoInfoActivity.startInstance(getContext(), video, video.getFileUri(), video.getId(), widgetId,
                        widgetTitle);
            }
        } else if (item instanceof Tvshow show) {
            Episode bestEp = null;
            if (show.getTvshowId() > 0) {
                bestEp = LucentHomeFragment.findBestEpisodeForShow(getContext(), show.getTvshowId());
            }
            if (bestEp == null && show.getOnlineId() > 0) {
                bestEp = LucentHomeFragment.findFirstEpisodeByShowOnlineId(getContext(), show.getOnlineId());
            }
            if (bestEp != null) {
                VideoInfoActivity.startInstanceForShow(getContext(), bestEp, bestEp.getFileUri(), bestEp.getId(),
                        widgetId,
                        widgetTitle);
            } else if (show.getOnlineId() > 0) {
                com.archos.mediacenter.video.sync.FirebaseSyncManager fsm = com.archos.mediacenter.video.sync.FirebaseSyncManager
                        .getInstance();
                if (fsm != null) {
                    fsm.fetchEpisodesForShowSeasonPaged(show.getOnlineId(), 1, 1, 25,
                            (fetchedCount, totalInSeason, hasMore) -> {
                                if (isAdded() && getActivity() != null) {
                                    getActivity().runOnUiThread(() -> {
                                        Episode ep = null;
                                        if (show.getTvshowId() > 0) {
                                            ep = LucentHomeFragment.findBestEpisodeForShow(getContext(),
                                                    show.getTvshowId());
                                        }
                                        if (ep == null) {
                                            ep = LucentHomeFragment.findFirstEpisodeByShowOnlineId(getContext(),
                                                    show.getOnlineId());
                                        }
                                        if (ep != null) {
                                            VideoInfoActivity.startInstanceForShow(getContext(), ep, ep.getFileUri(),
                                                    ep.getId(), widgetId, widgetTitle);
                                        }
                                    });
                                }
                            });
                }
            }
        } else if (item instanceof Collection coll) {
            VideoInfoActivity.startInstanceForCollection(getContext(), coll.getCollectionId(), coll.getName(), widgetId,
                    widgetTitle);
        } else if (item instanceof Genre genre) {
            LucentCategoryDetailFragment fragment = LucentCategoryDetailFragment.newInstanceForGenre(
                    genre.getId(), genre.getName(), genre.getMovieIds());
            getParentFragmentManager().beginTransaction()
                    .setCustomAnimations(R.anim.slide_in_from_right, android.R.anim.fade_out,
                            android.R.anim.fade_in, R.anim.slide_out_to_right)
                    .replace(R.id.content, fragment)
                    .addToBackStack(null)
                    .commit();
        }
    }

    private final java.util.Map<String, Uri> mGenrePosterCache = new java.util.HashMap<>();
    private final java.util.Map<String, Uri> mGenreDistinctPosters = new java.util.HashMap<>();

    private void assignDistinctGenrePosters() {
        if (mItems == null || mItems.isEmpty() || getContext() == null)
            return;
        List<String> names = new ArrayList<>();
        for (Object obj : mItems) {
            if (obj instanceof Genre g) {
                names.add(g.getName());
            }
        }
        if (names.isEmpty())
            return;
        Map<String, Uri> distinct = LucentGenreThemeHelper.allocateDistinctGenreArtwork(
                getContext(), names, mRawMoviesList, mTvshowsMap.values(), false);
        mGenreDistinctPosters.clear();
        mGenreDistinctPosters.putAll(distinct);
    }

    private void cacheRawMovies(Cursor data) {
        mRawMoviesList.clear();
        if (data != null && data.moveToFirst()) {
            VideoCursorMapper mapper = new VideoCursorMapper();
            mapper.publicBindColumns(data);
            do {
                Video v = (Video) mapper.bind(data);
                if (v != null) {
                    mRawMoviesList.add(v);
                }
            } while (data.moveToNext());
        }
        if (mCategoryType == CATEGORY_GENRES) {
            assignDistinctGenrePosters();
            if (mAdapter != null)
                mAdapter.notifyDataSetChanged();
        }
    }

    private Uri findPosterForGenre(String genreName) {
        if (genreName == null || genreName.trim().isEmpty())
            return null;
        if (mGenrePosterCache.containsKey(genreName)) {
            return mGenrePosterCache.get(genreName);
        }
        String lower = genreName.toLowerCase(Locale.ROOT).trim();

        // 1. Check movies first (resolve textless posterNoLang for genre cover)
        if (mRawMoviesList != null) {
            for (Video v : mRawMoviesList) {
                if (v == null)
                    continue;
                String g = v.getGenres();
                if (g != null && g.toLowerCase(Locale.ROOT).contains(lower)) {
                    Uri p = LucentGenreThemeHelper.resolvePosterNoLang(getContext(), v);
                    if (p != null) {
                        mGenrePosterCache.put(genreName, p);
                        return p;
                    }
                }
            }
        }

        // 2. Check TV shows (resolve textless posterNoLang for genre cover)
        if (mTvshowsMap != null) {
            for (Tvshow s : mTvshowsMap.values()) {
                if (s == null)
                    continue;
                String g = s.getGenres();
                if (g != null && g.toLowerCase(Locale.ROOT).contains(lower)) {
                    Uri p = LucentGenreThemeHelper.resolvePosterNoLang(getContext(), s);
                    if (p != null) {
                        mGenrePosterCache.put(genreName, p);
                        return p;
                    }
                }
            }
        }
        return null;
    }

    private void populateGenresFromLibrary() {
        if ((mTvshowsMap == null || mTvshowsMap.isEmpty()) && mRawMoviesList.isEmpty())
            return;
        java.util.Map<String, java.util.List<Object>> genreItemsMap = new java.util.LinkedHashMap<>();

        // 1. Movies
        for (Video v : mRawMoviesList) {
            if (v == null)
                continue;
            String genres = v.getGenres();
            if (genres == null || genres.trim().isEmpty())
                continue;
            String[] parts = genres.split("[,/]");
            for (String p : parts) {
                String gName = p.trim();
                if (gName.isEmpty())
                    continue;
                genreItemsMap.computeIfAbsent(gName, k -> new java.util.ArrayList<>()).add(v);
            }
        }

        // 2. TV Shows
        if (mTvshowsMap != null) {
            for (Tvshow s : mTvshowsMap.values()) {
                if (s == null)
                    continue;
                String genres = s.getGenres();
                if (genres == null || genres.trim().isEmpty())
                    continue;
                String[] parts = genres.split("[,/]");
                for (String p : parts) {
                    String gName = p.trim();
                    if (gName.isEmpty())
                        continue;
                    genreItemsMap.computeIfAbsent(gName, k -> new java.util.ArrayList<>()).add(s);
                }
            }
        }

        for (java.util.Map.Entry<String, java.util.List<Object>> entry : genreItemsMap.entrySet()) {
            String gName = entry.getKey();
            java.util.List<Object> items = entry.getValue();
            int movieCount = 0;
            int showCount = 0;
            String poster = null;
            String backdrop = null;

            for (Object obj : items) {
                if (obj instanceof Video v) {
                    movieCount++;
                    if (poster == null && v.getPosterUri() != null) {
                        poster = v.getPosterUri().toString();
                    }
                    if (backdrop == null && v.getBackdropUri() != null) {
                        backdrop = v.getBackdropUri().toString();
                    }
                } else if (obj instanceof Tvshow s) {
                    showCount++;
                    if (poster == null && s.getPosterUri() != null) {
                        poster = s.getPosterUri().toString();
                    }
                    if (backdrop == null && s.getBackdropUri() != null) {
                        backdrop = s.getBackdropUri().toString();
                    }
                }
            }
            if (poster == null)
                poster = backdrop;
            if (backdrop == null)
                backdrop = poster;

            boolean exists = false;
            for (Object obj : mItems) {
                if (obj instanceof Genre g && g.getName().equalsIgnoreCase(gName)) {
                    exists = true;
                    break;
                }
            }
            if (!exists) {
                mItems.add(new Genre(-1L, gName, movieCount + showCount, movieCount, showCount, "", poster, backdrop));
            }
        }
        mItems.sort((o1, o2) -> {
            String n1 = (o1 instanceof Base b1) ? b1.getName() : "";
            String n2 = (o2 instanceof Base b2) ? b2.getName() : "";
            if (n1 == null)
                n1 = "";
            if (n2 == null)
                n2 = "";
            return n1.compareToIgnoreCase(n2);
        });
        mAdapter.notifyDataSetChanged();
        updateEmptyState();
    }

    private static int getVideoYear(Video v) {
        if (v instanceof Movie m)
            return m.getYear();
        if (v instanceof Episode ep) {
            long date = ep.getEpisodeDate();
            if (date > 0) {
                java.util.Calendar cal = java.util.Calendar.getInstance();
                cal.setTimeInMillis(date);
                int year = cal.get(java.util.Calendar.YEAR);
                if (year >= 1900 && year <= 2100)
                    return year;
            }
        }
        return 0;
    }

    private static int parseShowYear(int rawYear) {
        if (rawYear <= 0)
            return 0;
        if (rawYear >= 1900 && rawYear <= 2100)
            return rawYear;
        try {
            long ms = (rawYear > 10000000000L) ? rawYear : ((long) rawYear * 1000L);
            java.util.Calendar cal = java.util.Calendar.getInstance();
            cal.setTimeInMillis(ms);
            int year = cal.get(java.util.Calendar.YEAR);
            if (year >= 1900 && year <= 2100)
                return year;
        } catch (Throwable ignored) {
        }
        return 0;
    }

    private static float getVideoRating(Video v) {
        if (v instanceof Movie m)
            return m.getRating();
        if (v instanceof Episode ep)
            return ep.getEpisodeRating();
        return 0f;
    }

    private static String getVideoPlot(Video v) {
        if (v instanceof Movie m) {
            String p = m.getDescriptionBody();
            return (p != null) ? p : "";
        }
        if (v instanceof Episode ep) {
            String p = ep.getDescriptionBody();
            return (p != null) ? p : "";
        }
        return "";
    }

    private static String formatDuration(int ms) {
        if (ms <= 0)
            return "";
        int totalMinutes = ms / 60000;
        int hours = totalMinutes / 60;
        int minutes = totalMinutes % 60;
        if (hours > 0) {
            return (minutes > 0) ? (hours + "h " + minutes + "m") : (hours + "h");
        }
        return minutes + "m";
    }

    // =========================================================================
    // Dual-Mode (Grid & Tiles) RecyclerView Adapter
    // =========================================================================

    private class CategoryAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

        private static final int VIEW_TYPE_GRID = 0;
        private static final int VIEW_TYPE_TILE = 1;
        public static final int VIEW_TYPE_LOADING_FOOTER = 2;
        public static final int VIEW_TYPE_DOWNLOADING = 3;
        public static final int VIEW_TYPE_DOWNLOADING_GRID = 4;

        CategoryAdapter() {
            setHasStableIds(true);
        }

        @Override
        public long getItemId(int position) {
            if (position >= 0 && position < mItems.size()) {
                Object item = mItems.get(position);
                if (item instanceof LucentDownloadTask t) {
                    return t.id.hashCode();
                }
                return LucentHomeFragment.getMediaUniqueKey(item).hashCode();
            }
            if (position == mItems.size()) {
                return -9999L;
            }
            return RecyclerView.NO_ID;
        }

        @Override
        public int getItemViewType(int position) {
            if (position == mItems.size()) {
                return VIEW_TYPE_LOADING_FOOTER;
            }
            Object item = mItems.get(position);
            if (item instanceof LucentDownloadTask) {
                return mIsGridMode ? VIEW_TYPE_DOWNLOADING_GRID : VIEW_TYPE_DOWNLOADING;
            }
            return mIsGridMode ? VIEW_TYPE_GRID : VIEW_TYPE_TILE;
        }

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            LayoutInflater inflater = LayoutInflater.from(parent.getContext());
            if (viewType == VIEW_TYPE_LOADING_FOOTER) {
                View v = inflater.inflate(R.layout.item_category_loading_footer, parent, false);
                return new FooterLoadingViewHolder(v);
            } else if (viewType == VIEW_TYPE_DOWNLOADING_GRID) {
                View v = inflater.inflate(R.layout.item_category_downloading_grid, parent, false);
                return new DownloadingGridViewHolder(v);
            } else if (viewType == VIEW_TYPE_DOWNLOADING) {
                View v = inflater.inflate(R.layout.item_category_downloading, parent, false);
                return new DownloadingViewHolder(v);
            } else if (viewType == VIEW_TYPE_GRID) {
                View v = inflater.inflate(R.layout.item_category_grid, parent, false);
                return new GridViewHolder(v);
            } else {
                View v = inflater.inflate(R.layout.item_category_tile, parent, false);
                return new TileViewHolder(v);
            }
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
            if (holder instanceof FooterLoadingViewHolder fh) {
                boolean isDark = ThemeManager.getInstance(requireContext()).isBlackTheme();
                if (mIsLoadingMoreFromCloud) {
                    fh.progressBar.setVisibility(View.VISIBLE);
                    int textColor = isDark ? Color.parseColor("#B3FFFFFF") : Color.parseColor("#99111318");
                    fh.loadingText.setTextColor(textColor);
                    fh.loadingText.setText("Loading more titles...");
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                        fh.progressBar.setIndeterminateTintList(
                                ColorStateList.valueOf(isDark ? Color.WHITE : Color.parseColor("#111318")));
                    }
                } else {
                    fh.progressBar.setVisibility(View.GONE);
                    int count = mItems.size();
                    String countText;
                    if (mCategoryType == CATEGORY_MOVIES) {
                        countText = count == 1 ? "1 Movie" : (count + " Movies");
                    } else if (mCategoryType == CATEGORY_TV_SHOWS) {
                        countText = count == 1 ? "1 Series" : (count + " Series");
                    } else if (mCategoryType == CATEGORY_ANIME) {
                        countText = count == 1 ? "1 Anime Title" : (count + " Anime Titles");
                    } else {
                        countText = count == 1 ? ("1 " + mTitle) : (count + " " + mTitle);
                    }
                    fh.loadingText.setText(countText);
                    fh.loadingText.setTextColor(isDark ? Color.parseColor("#8E929B") : Color.parseColor("#5A5F6E"));
                }
                return;
            }
            if (position >= mItems.size())
                return;
            Object item = mItems.get(position);
            boolean isDark = ThemeManager.getInstance(requireContext()).isBlackTheme();
            int textPrimary = isDark ? Color.WHITE : Color.parseColor("#111318");
            int textSecondary = isDark ? Color.parseColor("#9E9E9E") : Color.parseColor("#666666");
            int textPlot = isDark ? Color.parseColor("#808080") : Color.parseColor("#777777");

            if (holder instanceof DownloadingGridViewHolder dh) {
                LucentDownloadTask task = (LucentDownloadTask) item;
                Context ctx = dh.itemView.getContext();
                dh.title.setTextColor(textPrimary);
                dh.status.setTextColor(Color.parseColor("#3EA6FF"));

                dh.title.setText(task.title != null ? task.title : "Downloading...");

                if (task.status == LucentDownloadTask.Status.QUEUED) {
                    dh.circle.setIndeterminate(false);
                    dh.circle.setProgress(0);
                    dh.bar.setIndeterminate(false);
                    dh.bar.setProgress(0);
                    dh.status.setText("Queued in order");
                } else if (task.status == LucentDownloadTask.Status.CONNECTING) {
                    dh.circle.setIndeterminate(true);
                    dh.bar.setIndeterminate(true);
                    dh.status.setText("Connecting...");
                } else {
                    dh.circle.setIndeterminate(false);
                    dh.bar.setIndeterminate(false);
                    dh.circle.setProgress(Math.max(1, task.progressPercent));
                    dh.bar.setProgress(Math.max(1, task.progressPercent));
                    String stat = task.progressPercent + "%";
                    if (task.speedBytesPerSec > 0) {
                        stat += " • " + Formatter.formatShortFileSize(ctx, task.speedBytesPerSec) + "/s";
                    }
                    dh.status.setText(stat);
                }

                Uri posterUri = task.posterUri;
                if (posterUri == null && task.videoId > 0) {
                    posterUri = ThumbnailRequestHandler.buildUri(task.videoId);
                }
                if (posterUri != null) {
                    Picasso.get().load(posterUri)
                            .placeholder(R.drawable.filetype_new_video)
                            .error(R.drawable.filetype_new_video)
                            .into(dh.poster);
                    if (dh.placeholderIcon != null)
                        dh.placeholderIcon.setVisibility(View.GONE);
                } else {
                    dh.poster.setImageResource(R.drawable.filetype_new_video);
                    if (dh.placeholderIcon != null)
                        dh.placeholderIcon.setVisibility(View.VISIBLE);
                }

                View.OnClickListener cancelClick = v -> {
                    LucentDownloadManager.getInstance().cancelTask(ctx, task.id);
                    Toast.makeText(ctx, "Download cancelled", Toast.LENGTH_SHORT).show();
                    int idx = mItems.indexOf(task);
                    if (idx >= 0) {
                        mItems.remove(idx);
                        mAdapter.notifyItemRemoved(idx);
                        updateEmptyState();
                    }
                };
                if (dh.stopCircleContainer != null) {
                    dh.stopCircleContainer.setOnClickListener(cancelClick);
                }
                dh.itemView.setOnClickListener(cancelClick);
                return;
            }

            if (holder instanceof DownloadingViewHolder dh) {
                LucentDownloadTask task = (LucentDownloadTask) item;
                Context ctx = dh.itemView.getContext();
                dh.title.setTextColor(textPrimary);
                dh.subtitle.setTextColor(textSecondary);
                dh.details.setTextColor(textSecondary);
                if (dh.iconCancel != null) {
                    dh.iconCancel.setColorFilter(textSecondary);
                }

                dh.title.setText(task.title != null ? task.title : "Downloading...");
                if (task.groupTitle != null && !task.groupTitle.isEmpty()
                        && !task.groupTitle.equalsIgnoreCase(task.title)) {
                    dh.subtitle.setVisibility(View.VISIBLE);
                    dh.subtitle.setText(task.groupTitle);
                } else {
                    dh.subtitle.setVisibility(View.GONE);
                }

                if (task.status == LucentDownloadTask.Status.QUEUED) {
                    dh.progressBar.setIndeterminate(false);
                    dh.progressBar.setProgress(0);
                    dh.details.setText("Queued in order");
                } else if (task.status == LucentDownloadTask.Status.CONNECTING) {
                    dh.progressBar.setIndeterminate(true);
                    dh.details.setText("Connecting...");
                } else {
                    dh.progressBar.setIndeterminate(false);
                    dh.progressBar.setProgress(Math.max(1, task.progressPercent));
                    String current = Formatter.formatShortFileSize(ctx, task.downloadedBytes);
                    String detailStr;
                    if (task.totalBytes > 0) {
                        String total = Formatter.formatShortFileSize(ctx, task.totalBytes);
                        detailStr = current + " / " + total + " (" + task.progressPercent + "%)";
                    } else {
                        detailStr = current;
                    }
                    if (task.speedBytesPerSec > 0) {
                        detailStr += " • " + Formatter.formatShortFileSize(ctx, task.speedBytesPerSec) + "/s";
                    }
                    dh.details.setText(detailStr);
                }

                Uri posterUri = task.posterUri;
                if (posterUri == null && task.videoId > 0) {
                    posterUri = ThumbnailRequestHandler.buildUri(task.videoId);
                }
                if (posterUri != null) {
                    Picasso.get().load(posterUri)
                            .placeholder(R.drawable.filetype_new_video)
                            .error(R.drawable.filetype_new_video)
                            .into(dh.thumb);
                    dh.placeholderIcon.setVisibility(View.GONE);
                } else {
                    dh.thumb.setImageResource(R.drawable.filetype_new_video);
                    dh.placeholderIcon.setVisibility(View.VISIBLE);
                }

                dh.btnCancel.setOnClickListener(v -> {
                    LucentDownloadManager.getInstance().cancelTask(ctx, task.id);
                    Toast.makeText(ctx, "Download cancelled", Toast.LENGTH_SHORT).show();
                    int idx = mItems.indexOf(task);
                    if (idx >= 0) {
                        mItems.remove(idx);
                        mAdapter.notifyItemRemoved(idx);
                        updateEmptyState();
                    }
                });
                return;
            }

            if (holder instanceof GridViewHolder gh) {
                LucentTouchUtils.applyCardTouchFeedback(gh.itemView, gh.cardView);
                gh.title.setTextColor(textPrimary);
                gh.subtitle.setTextColor(textSecondary);
                if (gh.folderBadge != null) {
                    boolean isColl = (item instanceof Collection);
                    boolean isGenre = (item instanceof Genre);
                    if (isColl || isGenre) {
                        gh.folderBadge.setVisibility(View.VISIBLE);
                        gh.folderBadge.setImageResource(R.drawable.ic_sidebar_collection);
                    } else {
                        gh.folderBadge.setVisibility(View.GONE);
                    }
                }
                if (gh.folderOverlay != null) {
                    if (item instanceof Genre genre) {
                        gh.folderOverlay.setVisibility(View.VISIBLE);
                        android.graphics.drawable.GradientDrawable cached = LucentGenreThemeHelper
                                .getCachedGradient(genre.getName());
                        if (cached != null) {
                            gh.folderOverlay.setBackground(cached);
                        } else {
                            gh.folderOverlay.setBackground(LucentGenreThemeHelper.getGenreGradient(genre.getName()));
                        }
                    } else {
                        gh.folderOverlay.setVisibility(View.GONE);
                    }
                }

                if (item instanceof Video v) {
                    if (v instanceof Episode ep) {
                        String showName = ep.getShowName();
                        String epName = ep.getName();
                        String seasonEp = "S" + ep.getSeasonNumber() + ":E" + ep.getEpisodeNumber();
                        if (showName != null && !showName.trim().isEmpty()) {
                            gh.title.setText(showName);
                            String dur = formatDuration(v.getDurationMs());
                            String sub = seasonEp + (epName != null && !epName.isEmpty() ? " • " + epName : "")
                                    + (dur.isEmpty() ? "" : " • " + dur);
                            gh.subtitle.setText(sub);
                        } else {
                            gh.title.setText(v.getName());
                            String dur = formatDuration(v.getDurationMs());
                            String sub = seasonEp + (dur.isEmpty() ? "" : " • " + dur);
                            gh.subtitle.setText(sub);
                        }
                    } else {
                        gh.title.setText(v.getName());
                        // Subtitle: Year / Duration / Rating
                        String dur = formatDuration(v.getDurationMs());
                        int year = getVideoYear(v);
                        float rating = v.getRating();
                        String sub = (year > 0) ? (year + (dur.isEmpty() ? "" : " • " + dur)) : dur;
                        if (rating > 0) {
                            String rStr = String.format(Locale.US, "★ %.1f", rating);
                            sub = sub.isEmpty() ? rStr : (sub + " • " + rStr);
                        }
                        gh.subtitle.setText(sub);
                    }
                    gh.subtitle.setVisibility(View.VISIBLE);

                    // Unified progress bar (in-progress %, 100% full if watched)
                    LucentHomeFragment.bindProgressAndBadge(gh.progressBar, null, v);

                    // Poster: Standard localized thumbnail with title/text (or user custom
                    // thumbnail)
                    String thumbType = (v instanceof Episode) ? "tv" : "movie";
                    Uri poster = LucentArtworkCache.resolveThumbnailUri(
                            gh.itemView.getContext(), thumbType, v.getOnlineId(), v.getPosterUri());
                    if (poster == null && v instanceof Episode ep) {
                        poster = ep.getPictureUri();
                    }
                    if (poster == null && v.getId() >= 0) {
                        poster = ThumbnailRequestHandler.buildUri(v.getId());
                    }
                    if (poster == null) {
                        applyDownloadedMetaIfMissing(v);
                        poster = v.getPosterUri();
                    }
                    if (poster != null) {
                        Picasso.get().load(poster).placeholder(R.drawable.filetype_new_video)
                                .error(R.drawable.filetype_new_video).into(gh.poster);
                    } else {
                        gh.poster.setImageResource(R.drawable.filetype_new_video);
                    }
                } else if (item instanceof Tvshow s) {
                    gh.title.setText(s.getName());
                    gh.subtitle.setText(s.getSubtitleWithRating());
                    gh.subtitle.setVisibility(View.VISIBLE);
                    LucentHomeFragment.bindProgressAndBadge(gh.progressBar, null, s);

                    Uri poster = LucentArtworkCache.resolveThumbnailUri(
                            gh.itemView.getContext(), "tv", s.getOnlineId(), s.getPosterUri());
                    if (poster == null && s.getTvshowId() >= 0) {
                        poster = ThumbnailRequestHandler.buildUri(s.getTvshowId());
                    }
                    if (poster != null) {
                        Picasso.get().load(poster).placeholder(R.drawable.filetype_new_video)
                                .error(R.drawable.filetype_new_video).into(gh.poster);
                    } else {
                        gh.poster.setImageResource(R.drawable.filetype_new_video);
                    }
                } else if (item instanceof Collection coll) {
                    long collId = coll.getCollectionId();
                    String title = coll.getName();
                    if (title == null || title.trim().isEmpty() || "null".equalsIgnoreCase(title.trim())) {
                        title = LucentArtworkCache.getCollectionTitle(gh.itemView.getContext(), collId);
                    }
                    if (title != null && !title.trim().isEmpty() && !"null".equalsIgnoreCase(title.trim())) {
                        coll.setName(title);
                        gh.title.setText(title);
                    } else {
                        gh.title.setText("Collection");
                    }

                    int count = coll.getMovieCollectionCount();
                    if (count <= 0)
                        count = coll.getCollectionCount();
                    String sub = count > 1 ? (count + " Movies") : (count + " Movie");
                    gh.subtitle.setText(sub);
                    gh.subtitle.setVisibility(View.VISIBLE);
                    LucentHomeFragment.bindProgressAndBadge(gh.progressBar, null, coll);

                    Uri poster = LucentArtworkCache.resolveThumbnailUri(
                            gh.itemView.getContext(), "collection", collId, coll.getPosterUri());
                    if (poster == null) {
                        poster = coll.getBackdropUri();
                    }
                    if (poster == null) {
                        String cachedThumb = LucentArtworkCache.getCollectionThumbnail(gh.itemView.getContext(),
                                collId);
                        if (cachedThumb != null && !cachedThumb.isEmpty()) {
                            poster = Uri.parse(cachedThumb);
                            coll.setPosterUri(poster);
                        }
                    }
                    if (poster != null) {
                        Picasso.get().load(poster).placeholder(R.drawable.filetype_new_video)
                                .error(R.drawable.filetype_new_video).into(gh.poster);
                    } else {
                        gh.poster.setImageResource(R.drawable.filetype_new_video);
                    }

                    if (coll.getName() == null || coll.getName().trim().isEmpty() || coll.getPosterUri() == null) {
                        LucentArtworkCache.fetchCollectionInfoFromTmdb(gh.itemView.getContext(), collId,
                                (tmdbTitle, tmdbOverview, tmdbPoster) -> {
                                    if (tmdbTitle != null && !tmdbTitle.trim().isEmpty()) {
                                        coll.setName(tmdbTitle);
                                        if (gh.getBindingAdapterPosition() != RecyclerView.NO_POSITION) {
                                            gh.title.setText(tmdbTitle);
                                        }
                                    }
                                    if (tmdbPoster != null && !tmdbPoster.trim().isEmpty()
                                            && coll.getPosterUri() == null) {
                                        coll.setPosterUri(Uri.parse(tmdbPoster));
                                        if (gh.getBindingAdapterPosition() != RecyclerView.NO_POSITION) {
                                            Picasso.get().load(Uri.parse(tmdbPoster))
                                                    .placeholder(R.drawable.filetype_new_video)
                                                    .error(R.drawable.filetype_new_video)
                                                    .into(gh.poster);
                                        }
                                    }
                                });
                    }
                } else if (item instanceof Genre genre) {
                    gh.title.setText(genre.getName());
                    gh.subtitle.setText(genre.getFormattedDetailedCount());
                    gh.subtitle.setVisibility(View.VISIBLE);
                    gh.progressBar.setVisibility(View.GONE);

                    Uri poster = mGenreDistinctPosters.get(genre.getName());
                    if (poster == null)
                        poster = genre.getPosterUri();
                    if (poster == null)
                        poster = findPosterForGenre(genre.getName());
                    if (poster == null)
                        poster = genre.getBackdropUri();
                    if (poster != null) {
                        Picasso.get().load(poster).placeholder(R.drawable.filetype_new_video)
                                .error(R.drawable.filetype_new_video)
                                .into(gh.poster, new com.squareup.picasso.Callback() {
                                    @Override
                                    public void onSuccess() {
                                        android.graphics.drawable.Drawable d = gh.poster.getDrawable();
                                        if (d instanceof android.graphics.drawable.BitmapDrawable bd) {
                                            android.graphics.Bitmap bmp = bd.getBitmap();
                                            if (bmp != null && !bmp.isRecycled()) {
                                                LucentGenreThemeHelper.extractGradientFromBitmap(bmp, genre.getName(),
                                                        genre.getName(), grad -> {
                                                            if (grad != null && gh.folderOverlay != null && holder
                                                                    .getBindingAdapterPosition() != RecyclerView.NO_POSITION) {
                                                                gh.folderOverlay.setBackground(grad);
                                                            }
                                                        });
                                            }
                                        }
                                    }

                                    @Override
                                    public void onError(Exception e) {
                                    }
                                });
                    } else {
                        gh.poster.setImageResource(R.drawable.filetype_new_video);
                    }
                }

                gh.itemView.setOnClickListener(v -> onItemClick(item));
                gh.itemView.setOnLongClickListener(v -> {
                    if (item instanceof Video || item instanceof Tvshow || item instanceof Collection) {
                        boolean isFromCurrentlyWatching = (mCategoryType == CATEGORY_RESUME);
                        LucentItemActionDialog.show(v.getContext(), item, isFromCurrentlyWatching, () -> {
                            if (isAdded()) {
                                if (mCategoryType == CATEGORY_DOWNLOADS) {
                                    reloadDownloads();
                                }
                                androidx.loader.app.LoaderManager.getInstance(LucentCategoryDetailFragment.this)
                                        .restartLoader(mCategoryType, null, LucentCategoryDetailFragment.this);
                            }
                        });
                        return true;
                    }
                    return false;
                });

            } else if (holder instanceof TileViewHolder th) {
                LucentTouchUtils.applyCardTouchFeedback(th.itemView, th.cardView);
                th.title.setTextColor(textPrimary);
                th.meta.setTextColor(textSecondary);
                th.plot.setTextColor(textPlot);
                if (th.folderBadge != null) {
                    boolean isColl = (item instanceof Collection);
                    boolean isGenre = (item instanceof Genre);
                    if (isColl || isGenre) {
                        th.folderBadge.setVisibility(View.VISIBLE);
                        th.folderBadge.setImageResource(R.drawable.ic_sidebar_collection);
                    } else {
                        th.folderBadge.setVisibility(View.GONE);
                    }
                }
                if (th.folderOverlay != null) {
                    if (item instanceof Genre genre) {
                        th.folderOverlay.setVisibility(View.VISIBLE);
                        android.graphics.drawable.GradientDrawable cached = LucentGenreThemeHelper
                                .getCachedGradient(genre.getName());
                        if (cached != null) {
                            th.folderOverlay.setBackground(cached);
                        } else {
                            th.folderOverlay.setBackground(LucentGenreThemeHelper.getGenreGradient(genre.getName()));
                        }
                    } else {
                        th.folderOverlay.setVisibility(View.GONE);
                    }
                }

                if (item instanceof Video v) {
                    if (v instanceof Episode ep) {
                        String showName = ep.getShowName();
                        String epName = ep.getName();
                        String seasonEp = "S" + ep.getSeasonNumber() + ":E" + ep.getEpisodeNumber();
                        if (showName != null && !showName.trim().isEmpty()) {
                            th.title.setText(showName + " • " + seasonEp);
                        } else {
                            th.title.setText(v.getName());
                        }

                        // Meta: Episode Name • Duration • Rating
                        StringBuilder meta = new StringBuilder();
                        if (epName != null && !epName.isEmpty()) {
                            meta.append("\"").append(epName).append("\"");
                        }
                        int year = getVideoYear(v);
                        if (year > 0) {
                            if (meta.length() > 0)
                                meta.append(" • ");
                            meta.append(year);
                        }
                        String dur = formatDuration(v.getDurationMs());
                        if (!dur.isEmpty()) {
                            if (meta.length() > 0)
                                meta.append(" • ");
                            meta.append(dur);
                        }
                        float rating = getVideoRating(v);
                        if (rating > 0) {
                            if (meta.length() > 0)
                                meta.append(" • ");
                            meta.append(String.format(Locale.US, "★ %.1f", rating));
                        }
                        th.meta.setText(meta.toString());
                        th.meta.setVisibility(meta.length() > 0 ? View.VISIBLE : View.GONE);
                    } else {
                        th.title.setText(v.getName());

                        // Meta: Year • Duration • Rating
                        StringBuilder meta = new StringBuilder();
                        int year = getVideoYear(v);
                        if (year > 0)
                            meta.append(year);
                        String dur = formatDuration(v.getDurationMs());
                        if (!dur.isEmpty()) {
                            if (meta.length() > 0)
                                meta.append(" • ");
                            meta.append(dur);
                        }
                        float rating = getVideoRating(v);
                        if (rating > 0) {
                            if (meta.length() > 0)
                                meta.append(" • ");
                            meta.append(String.format(Locale.US, "★ %.1f", rating));
                        }
                        th.meta.setText(meta.toString());
                        th.meta.setVisibility(meta.length() > 0 ? View.VISIBLE : View.GONE);
                    }

                    // Plot summary
                    String plot = getVideoPlot(v);
                    th.plot.setText(plot);
                    th.plot.setVisibility((plot != null && !plot.trim().isEmpty()) ? View.VISIBLE : View.GONE);

                    // Unified progress bar (in-progress %, 100% full if watched)
                    LucentHomeFragment.bindProgressAndBadge(th.progressBar, null, v);

                    // Poster: Standard localized thumbnail with title/text (or user custom
                    // thumbnail)
                    String thumbType = (v instanceof Episode) ? "tv" : "movie";
                    Uri poster = LucentArtworkCache.resolveThumbnailUri(
                            th.itemView.getContext(), thumbType, v.getOnlineId(), v.getPosterUri());
                    if (poster == null && v instanceof Episode ep) {
                        poster = ep.getPictureUri();
                    }
                    if (poster == null && v.getId() >= 0) {
                        poster = ThumbnailRequestHandler.buildUri(v.getId());
                    }
                    if (poster == null) {
                        applyDownloadedMetaIfMissing(v);
                        poster = v.getPosterUri();
                    }
                    if (poster != null) {
                        Picasso.get().load(poster).placeholder(R.drawable.filetype_new_video)
                                .error(R.drawable.filetype_new_video).into(th.poster);
                    } else {
                        th.poster.setImageResource(R.drawable.filetype_new_video);
                    }
                } else if (item instanceof Tvshow s) {
                    th.title.setText(s.getName());

                    // Meta: Total seasons in library • Rating
                    StringBuilder meta = new StringBuilder();
                    meta.append(s.getSeasonDisplayString());
                    if (s.getRating() > 0) {
                        if (meta.length() > 0)
                            meta.append(" • ");
                        meta.append(String.format(Locale.US, "★ %.1f", s.getRating()));
                    }
                    th.meta.setText(meta.toString());
                    th.meta.setVisibility(meta.length() > 0 ? View.VISIBLE : View.GONE);

                    // Plot summary
                    String plot = s.getPlot();
                    th.plot.setText(plot != null ? plot : "");
                    th.plot.setVisibility((plot != null && !plot.trim().isEmpty()) ? View.VISIBLE : View.GONE);
                    LucentHomeFragment.bindProgressAndBadge(th.progressBar, null, s);

                    Uri poster = LucentArtworkCache.resolveThumbnailUri(
                            th.itemView.getContext(), "tv", s.getOnlineId(), s.getPosterUri());
                    if (poster == null && s.getTvshowId() >= 0) {
                        poster = ThumbnailRequestHandler.buildUri(s.getTvshowId());
                    }
                    if (poster != null) {
                        Picasso.get().load(poster).placeholder(R.drawable.filetype_new_video)
                                .error(R.drawable.filetype_new_video).into(th.poster);
                    } else {
                        th.poster.setImageResource(R.drawable.filetype_new_video);
                    }
                } else if (item instanceof Collection coll) {
                    long collId = coll.getCollectionId();
                    String title = coll.getName();
                    if (title == null || title.trim().isEmpty() || "null".equalsIgnoreCase(title.trim())) {
                        title = LucentArtworkCache.getCollectionTitle(th.itemView.getContext(), collId);
                    }
                    if (title != null && !title.trim().isEmpty() && !"null".equalsIgnoreCase(title.trim())) {
                        coll.setName(title);
                        th.title.setText(title);
                    } else {
                        th.title.setText("Collection");
                    }

                    // Meta: Movie count in library
                    int count = coll.getMovieCollectionCount();
                    if (count <= 0)
                        count = coll.getCollectionCount();
                    String meta = count > 1 ? (count + " Movies") : (count + " Movie");
                    th.meta.setText(meta);
                    th.meta.setVisibility(View.VISIBLE);

                    // Plot summary from TMDB
                    String plot = coll.getPlot();
                    if (plot == null || plot.trim().isEmpty()) {
                        plot = LucentArtworkCache.getCollectionOverview(th.itemView.getContext(), collId);
                    }
                    if (plot != null && !plot.trim().isEmpty()) {
                        th.plot.setText(plot);
                        th.plot.setVisibility(View.VISIBLE);
                    } else {
                        th.plot.setVisibility(View.GONE);
                    }

                    Uri poster = LucentArtworkCache.resolveThumbnailUri(
                            th.itemView.getContext(), "collection", collId, coll.getPosterUri());
                    if (poster == null) {
                        poster = coll.getBackdropUri();
                    }
                    if (poster == null) {
                        String cachedThumb = LucentArtworkCache.getCollectionThumbnail(th.itemView.getContext(),
                                collId);
                        if (cachedThumb != null && !cachedThumb.isEmpty()) {
                            poster = Uri.parse(cachedThumb);
                            coll.setPosterUri(poster);
                        }
                    }
                    if (poster != null) {
                        Picasso.get().load(poster).placeholder(R.drawable.filetype_new_video)
                                .error(R.drawable.filetype_new_video).into(th.poster);
                    } else {
                        th.poster.setImageResource(R.drawable.filetype_new_video);
                    }

                    if (coll.getName() == null || coll.getName().trim().isEmpty() || plot == null
                            || plot.trim().isEmpty() || coll.getPosterUri() == null) {
                        LucentArtworkCache.fetchCollectionInfoFromTmdb(th.itemView.getContext(), collId,
                                (tmdbTitle, overview, posterUrl) -> {
                                    if (tmdbTitle != null && !tmdbTitle.trim().isEmpty()) {
                                        coll.setName(tmdbTitle);
                                        if (th.getBindingAdapterPosition() != RecyclerView.NO_POSITION) {
                                            th.title.setText(tmdbTitle);
                                        }
                                    }
                                    if (overview != null && !overview.isEmpty()) {
                                        coll.setPlot(overview);
                                        if (th.getBindingAdapterPosition() != RecyclerView.NO_POSITION) {
                                            th.plot.setText(overview);
                                            th.plot.setVisibility(View.VISIBLE);
                                        }
                                    }
                                    if (posterUrl != null && !posterUrl.isEmpty() && coll.getPosterUri() == null) {
                                        coll.setPosterUri(Uri.parse(posterUrl));
                                        if (th.getBindingAdapterPosition() != RecyclerView.NO_POSITION) {
                                            Picasso.get().load(posterUrl).placeholder(R.drawable.filetype_new_video)
                                                    .into(th.poster);
                                        }
                                    }
                                });
                    }
                    LucentHomeFragment.bindProgressAndBadge(th.progressBar, null, coll);
                } else if (item instanceof Genre genre) {
                    th.title.setText(genre.getName());
                    String detailedMeta = genre.getFormattedDetailedCount();
                    th.meta.setText(detailedMeta);
                    th.meta.setVisibility(View.VISIBLE);
                    th.plot.setText(
                            "Collection of " + detailedMeta.toLowerCase(Locale.ROOT) + " in " + genre.getName());
                    th.plot.setVisibility(View.VISIBLE);
                    th.progressBar.setVisibility(View.GONE);

                    Uri poster = mGenreDistinctPosters.get(genre.getName());
                    if (poster == null)
                        poster = genre.getPosterUri();
                    if (poster == null)
                        poster = findPosterForGenre(genre.getName());
                    if (poster == null)
                        poster = genre.getBackdropUri();
                    if (poster != null) {
                        Picasso.get().load(poster).placeholder(R.drawable.filetype_new_video)
                                .error(R.drawable.filetype_new_video)
                                .into(th.poster, new com.squareup.picasso.Callback() {
                                    @Override
                                    public void onSuccess() {
                                        android.graphics.drawable.Drawable d = th.poster.getDrawable();
                                        if (d instanceof android.graphics.drawable.BitmapDrawable bd) {
                                            android.graphics.Bitmap bmp = bd.getBitmap();
                                            if (bmp != null && !bmp.isRecycled()) {
                                                LucentGenreThemeHelper.extractGradientFromBitmap(bmp, genre.getName(),
                                                        genre.getName(), grad -> {
                                                            if (grad != null && th.folderOverlay != null && holder
                                                                    .getBindingAdapterPosition() != RecyclerView.NO_POSITION) {
                                                                th.folderOverlay.setBackground(grad);
                                                            }
                                                        });
                                            }
                                        }
                                    }

                                    @Override
                                    public void onError(Exception e) {
                                    }
                                });
                    } else {
                        th.poster.setImageResource(R.drawable.filetype_new_video);
                    }
                }

                th.itemView.setOnClickListener(v -> onItemClick(item));
                th.itemView.setOnLongClickListener(v -> {
                    if (item instanceof Video || item instanceof Tvshow || item instanceof Collection) {
                        boolean isFromCurrentlyWatching = (mCategoryType == CATEGORY_RESUME);
                        LucentItemActionDialog.show(v.getContext(), item, isFromCurrentlyWatching, () -> {
                            if (isAdded()) {
                                if (mCategoryType == CATEGORY_DOWNLOADS) {
                                    reloadDownloads();
                                }
                                androidx.loader.app.LoaderManager.getInstance(LucentCategoryDetailFragment.this)
                                        .restartLoader(mCategoryType, null, LucentCategoryDetailFragment.this);
                            }
                        });
                        return true;
                    }
                    return false;
                });
            }
        }

        @Override
        public int getItemCount() {
            if (mItems.isEmpty())
                return 0;
            return mItems.size() + 1;
        }
    }

    private static class FooterLoadingViewHolder extends RecyclerView.ViewHolder {
        final ProgressBar progressBar;
        final TextView loadingText;

        FooterLoadingViewHolder(@NonNull View itemView) {
            super(itemView);
            progressBar = itemView.findViewById(R.id.footer_loading_progress);
            loadingText = itemView.findViewById(R.id.footer_loading_text);
        }
    }

    private static class GridViewHolder extends RecyclerView.ViewHolder {
        final CardView cardView;
        final ImageView poster;
        final ProgressBar progressBar;
        final TextView title;
        final TextView subtitle;
        final ImageView folderBadge;
        final View folderOverlay;

        GridViewHolder(@NonNull View itemView) {
            super(itemView);
            cardView = itemView.findViewById(R.id.grid_card);
            poster = itemView.findViewById(R.id.grid_poster);
            progressBar = itemView.findViewById(R.id.grid_progress);
            title = itemView.findViewById(R.id.grid_title);
            subtitle = itemView.findViewById(R.id.grid_subtitle);
            folderBadge = itemView.findViewById(R.id.grid_folder_badge);
            folderOverlay = itemView.findViewById(R.id.grid_folder_overlay);
        }
    }

    private static class TileViewHolder extends RecyclerView.ViewHolder {
        final CardView cardView;
        final ImageView poster;
        final ProgressBar progressBar;
        final TextView title;
        final TextView meta;
        final TextView plot;
        final ImageView folderBadge;
        final View folderOverlay;

        TileViewHolder(@NonNull View itemView) {
            super(itemView);
            cardView = itemView.findViewById(R.id.tile_card);
            poster = itemView.findViewById(R.id.tile_poster);
            progressBar = itemView.findViewById(R.id.tile_progress);
            title = itemView.findViewById(R.id.tile_title);
            meta = itemView.findViewById(R.id.tile_meta);
            plot = itemView.findViewById(R.id.tile_plot);
            folderBadge = itemView.findViewById(R.id.tile_folder_badge);
            folderOverlay = itemView.findViewById(R.id.tile_folder_overlay);
        }
    }

    private static class DownloadingViewHolder extends RecyclerView.ViewHolder {
        final View card;
        final View thumbContainer;
        final ImageView thumb;
        final ImageView placeholderIcon;
        final TextView title;
        final TextView subtitle;
        final ProgressBar progressBar;
        final TextView details;
        final View btnCancel;
        final ImageView iconCancel;

        DownloadingViewHolder(@NonNull View itemView) {
            super(itemView);
            card = itemView.findViewById(R.id.card_downloading);
            thumbContainer = itemView.findViewById(R.id.container_download_thumb);
            thumb = itemView.findViewById(R.id.download_thumb);
            placeholderIcon = itemView.findViewById(R.id.download_placeholder_icon);
            title = itemView.findViewById(R.id.download_item_title);
            subtitle = itemView.findViewById(R.id.download_item_subtitle);
            progressBar = itemView.findViewById(R.id.download_item_progressbar);
            details = itemView.findViewById(R.id.download_item_details);
            btnCancel = itemView.findViewById(R.id.btn_cancel_download);
            iconCancel = itemView.findViewById(R.id.icon_cancel_download);
        }
    }

    private static class DownloadingGridViewHolder extends RecyclerView.ViewHolder {
        final View card;
        final ImageView poster;
        final ImageView placeholderIcon;
        final View stopCircleContainer;
        final ProgressBar circle;
        final ImageView iconStop;
        final ProgressBar bar;
        final TextView title;
        final TextView status;

        DownloadingGridViewHolder(@NonNull View itemView) {
            super(itemView);
            card = itemView.findViewById(R.id.card_downloading_grid);
            poster = itemView.findViewById(R.id.downloading_grid_poster);
            placeholderIcon = itemView.findViewById(R.id.downloading_grid_placeholder_icon);
            stopCircleContainer = itemView.findViewById(R.id.container_grid_stop_circle);
            circle = itemView.findViewById(R.id.downloading_grid_circle);
            iconStop = itemView.findViewById(R.id.downloading_grid_stop);
            bar = itemView.findViewById(R.id.downloading_grid_bar);
            title = itemView.findViewById(R.id.downloading_grid_title);
            status = itemView.findViewById(R.id.downloading_grid_status);
        }
    }
}
