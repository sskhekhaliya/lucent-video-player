package com.archos.mediacenter.video.browser;

import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.database.ContentObserver;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.AsyncTask;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.util.TypedValue;
import java.util.Collections;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.PopupMenu;
import androidx.preference.PreferenceManager;
import com.archos.mediacenter.video.browser.adapters.object.Collection;
import com.archos.mediacenter.video.ui.LiquidGlassLinearLayout;
import com.archos.mediacenter.video.ui.LiquidGlassMenu;
import com.archos.mediacenter.video.utils.ActiveOperationMonitor;
import com.archos.mediacenter.video.utils.VideoPreferencesCommon;
import androidx.cardview.widget.CardView;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.fragment.app.Fragment;
import androidx.loader.app.LoaderManager;
import androidx.loader.content.Loader;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.PagerSnapHelper;
import androidx.recyclerview.widget.RecyclerView;

import com.archos.filecorelibrary.ExtStorageManager;
import com.archos.filecorelibrary.FileUtils;
import com.archos.filecorelibrary.ftp.Session;
import com.archos.filecorelibrary.sftp.SFTPSession;
import com.archos.mediacenter.filecoreextension.upnp2.UpnpServiceManager;
import com.archos.mediacenter.utils.ShortcutDbAdapter;
import com.archos.mediacenter.video.browser.ShortcutDb;
import com.archos.mediaprovider.ArchosMediaIntent;
import com.archos.mediaprovider.NetworkScanner;
import com.archos.mediacenter.video.R;
import com.archos.mediaprovider.video.ScraperStore;
import com.archos.mediaprovider.video.VideoStore;
import com.archos.mediacenter.video.ui.LiquidGlassLinearLayout;
import com.archos.mediacenter.video.utils.ThemeManager;
import com.archos.mediacenter.video.sync.FirebaseSyncManager;
import com.archos.mediacenter.video.sync.model.CurrentlyWatchingItem;
import com.archos.mediacenter.video.sync.LucentNotificationDialog;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;
import com.archos.mediacenter.video.browser.BrowserByIndexedVideos.BrowserAllMovies;
import com.archos.mediacenter.video.browser.BrowserByIndexedVideos.BrowserByVideoSelection;
import com.archos.mediacenter.video.browser.BrowserByIndexedVideos.BrowserMoviesByGenre2;
import com.archos.mediacenter.video.browser.BrowserByIndexedVideos.CursorBrowserByVideo;
import com.archos.mediacenter.video.browser.adapters.mappers.AnimesNShowsMapper;
import com.archos.mediacenter.video.browser.adapters.mappers.TvshowCursorMapper;
import com.archos.mediacenter.video.browser.adapters.mappers.VideoCursorMapper;
import com.archos.mediacenter.video.browser.adapters.object.Base;
import com.archos.mediacenter.video.browser.adapters.object.Episode;
import com.archos.mediacenter.video.browser.adapters.object.Movie;
import com.archos.mediacenter.video.browser.adapters.object.Tvshow;
import com.archos.mediacenter.video.browser.adapters.object.Video;
import com.archos.mediacenter.video.browser.loader.AllTvshowsLoader;
import com.archos.mediacenter.video.browser.loader.AnimesNShowsLoader;
import com.archos.mediacenter.video.browser.loader.LastAddedLoader;
import com.archos.mediacenter.video.browser.loader.MoviesByGenreLoader;
import com.archos.mediacenter.video.browser.loader.MoviesLoader;
import com.archos.mediacenter.video.browser.loader.VideoLoader;
import com.archos.mediacenter.video.browser.loader.WatchingUpNextLoader;
import com.archos.mediacenter.video.info.VideoInfoActivity;
import com.archos.mediacenter.video.leanback.animes.AllAnimesGridActivity;
import com.archos.mediacenter.video.picasso.ThumbnailRequestHandler;
import com.archos.mediacenter.video.player.PlaybackQueueHelper;
import com.archos.mediacenter.video.player.PlayerActivity;
import com.archos.mediacenter.video.player.PrivateMode;
import com.archos.mediacenter.video.utils.LucentArtworkCache;
import com.archos.mediacenter.video.utils.LucentTouchUtils;
import com.archos.mediacenter.video.utils.PlayUtils;
import com.archos.mediacenter.video.utils.LucentTrendingManager;
import com.archos.mediacenter.video.utils.VideoPreferencesActivity;
import com.archos.mediaprovider.video.NetworkAutoRefresh;
import com.archos.mediaprovider.video.VideoStore;
import com.archos.mediascraper.AutoScrapeService;
import com.archos.mediascraper.BaseTags;
import com.archos.mediascraper.MovieTags;
import com.archos.mediascraper.ScraperImage;
import com.archos.mediascraper.ShowTags;
import com.archos.mediascraper.VideoTags;
import com.squareup.picasso.Picasso;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Lucent Modern Home Fragment inspired by Infuse and Nothing OS 2A aesthetic.
 * Features:
 * - Dynamic featured hero carousel banner with ratings, badges and synopsis
 * - "Resume Playback" row with progress indicator and timestamps
 * - "Recently Added" row (with TV shows shown collectively as a single show
 * card)
 * - "Movies" poster row
 * - "TV Shows" poster row
 * - "Film Genres" card row
 * - "Unwatched" poster row
 * - "Top Rated Films" poster row
 * - Floating glass top controls (Files pill, Search, More menu)
 * - Orange corner caps on unwatched video cards
 */
public class LucentHomeFragment extends Fragment implements LoaderManager.LoaderCallbacks<Cursor>,
        FirebaseSyncManager.CurrentlyWatchingListener {

    private static final Logger log = LoggerFactory.getLogger(LucentHomeFragment.class);

    private static final int LOADER_WATCHING = 1001;
    private static final int LOADER_RECENTLY_ADDED = 1002;
    private static final int LOADER_MOVIES = 1003;
    private static final int LOADER_TV_SHOWS = 1004;
    private static final int LOADER_GENRES = 1005;
    private static final int LOADER_UNWATCHED = 1006;
    private static final int LOADER_TOP_RATED = 1007;
    private static final int LOADER_ANIME = 1008;

    private ContentObserver mMediaDbObserver;
    private final Handler mDbObserverHandler = new Handler(Looper.getMainLooper());
    private final Runnable mReloadLoadersRunnable = this::restartAllLoaders;
    private com.archos.mediacenter.video.profile.LucentProfileManager.OnProfileChangeListener mProfileChangeListener;

    public void restartAllLoaders() {
        if (!isAdded())
            return;
        LoaderManager lm = LoaderManager.getInstance(this);
        lm.restartLoader(LOADER_RECENTLY_ADDED, null, this);
        lm.restartLoader(LOADER_MOVIES, null, this);
        lm.restartLoader(LOADER_TV_SHOWS, null, this);
        lm.restartLoader(LOADER_GENRES, null, this);
        lm.restartLoader(LOADER_UNWATCHED, null, this);
        lm.restartLoader(LOADER_TOP_RATED, null, this);
        lm.restartLoader(LOADER_ANIME, null, this);
    }

    // Hero Section Views
    private View mHeroContainer;
    private RecyclerView mHeroRecyclerView;
    private HeroCarouselAdapter mHeroAdapter;
    private androidx.swiperefreshlayout.widget.SwipeRefreshLayout mSwipeRefresh;
    private long mLastManualRefreshMs = 0L;
    private LinearLayout mHeroDotsContainer;

    // Top Controls
    private View mTopBtnFiles;
    private TextView mTopBtnFilesText;
    private ImageView mTopBtnProfileIcon;
    private View mTopBtnNotification;
    private ImageView mTopBtnNotificationIcon;
    private View mTopBtnNotificationBadge;
    private View mTopBtnMore;
    private View mTopRightCapsule;
    private ImageView mTopBtnMoreIcon;
    private com.google.firebase.firestore.ListenerRegistration mNotificationReg;
    private com.google.firebase.firestore.ListenerRegistration mNotificationReg2;

    // Content Sections
    private View mSectionResume;
    private RecyclerView mResumeRecyclerView;
    private ResumeAdapter mResumeAdapter;

    private View mSectionRecentlyAdded;
    private RecyclerView mRecentlyAddedRecyclerView;
    private UnifiedPosterAdapter mRecentlyAddedAdapter;
    private int mRecentlyAddedLimit = 50;

    private View mSectionMovies;
    private RecyclerView mMoviesRecyclerView;
    private PosterAdapter mMoviesAdapter;

    private View mSectionTvshows;
    private RecyclerView mTvshowsRecyclerView;
    private TvshowAdapter mTvshowsAdapter;

    private View mSectionAnime;
    private RecyclerView mAnimeRecyclerView;
    private UnifiedPosterAdapter mAnimeAdapter;

    private View mSectionGenres;
    private RecyclerView mGenresRecyclerView;
    private GenreAdapter mGenresAdapter;

    private View mSectionUnwatched;
    private RecyclerView mUnwatchedRecyclerView;
    private UnifiedPosterAdapter mUnwatchedAdapter;

    private View mSectionTopRated;
    private RecyclerView mTopRatedRecyclerView;
    private UnifiedPosterAdapter mTopRatedAdapter;

    // Data lists
    private final List<Video> mResumeList = new ArrayList<>();
    private final List<Object> mRecentlyAddedList = new ArrayList<>();
    private final List<Video> mRawMoviesList = new ArrayList<>();
    private boolean mHasLoadedMovies = false;
    private boolean mHasLoadedTvShows = false;
    private final List<Base> mMoviesList = new ArrayList<>();
    private final List<Tvshow> mTvshowsList = new ArrayList<>();
    private final List<Object> mAnimeList = new ArrayList<>();
    private final List<GenreItem> mGenresList = new ArrayList<>();
    private final List<Object> mUnwatchedList = new ArrayList<>();
    private final List<Object> mTopRatedList = new ArrayList<>();
    private final List<Base> mHeroCandidates = new ArrayList<>();
    private int mCurrentHeroIndex = 0;

    // Library Stats Footer (Total movies and series)
    private View mLayoutLibraryStats;
    private TextView mTextLibraryStats;
    private LinearLayout mCustomWidgetsContainer;
    private final Set<Long> mHydratingCountryIds = Collections.synchronizedSet(new HashSet<>());
    private int mTotalMovieCount = 0;
    private int mTotalSeriesCount = 0;

    // Raw last-added cursor cache to allow re-processing when tvshows finish
    // loading
    private Cursor mLastAddedCursor = null;

    private final Handler mCarouselHandler = new Handler(Looper.getMainLooper());
    private final Runnable mCarouselRunnable = new Runnable() {
        @Override
        public void run() {
            if (isAdded() && mHeroRecyclerView != null && mHeroCandidates.size() > 1) {
                if (mHeroRecyclerView.getScrollState() == RecyclerView.SCROLL_STATE_IDLE) {
                    mCurrentHeroIndex++;
                    mHeroRecyclerView.smoothScrollToPosition(mCurrentHeroIndex);
                }
            }
            mCarouselHandler.removeCallbacks(this);
            mCarouselHandler.postDelayed(this, 8000);
        }
    };

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.lucent_home_fragment, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        // Setup Swipe-Down Quick Refresh (delta-only Firestore check + local loader reload)
        mSwipeRefresh = view.findViewById(R.id.home_swipe_refresh);
        if (mSwipeRefresh != null && getContext() != null) {
            boolean isDark = ThemeManager.getInstance(getContext()).isBlackTheme();
            mSwipeRefresh.setColorSchemeColors(0xFFFF9500, isDark ? 0xFFFFFFFF : 0xFF111318);
            mSwipeRefresh.setProgressBackgroundColorSchemeColor(isDark ? 0xFF1C1E26 : 0xFFFFFFFF);
            int dp = (int) (getResources().getDisplayMetrics().density * 56);
            mSwipeRefresh.setProgressViewOffset(false, dp, dp + (int) (getResources().getDisplayMetrics().density * 52));
            mSwipeRefresh.setOnRefreshListener(() -> {
                if (!isAdded()) {
                    mSwipeRefresh.setRefreshing(false);
                    return;
                }
                restartAllLoaders();
                long now = System.currentTimeMillis();
                if (now - mLastManualRefreshMs >= 15000L && getContext() != null) {
                    mLastManualRefreshMs = now;
                    FirebaseSyncManager.getInstance(getContext()).quickDeltaSyncAllServers(() -> {
                        if (isAdded() && mSwipeRefresh != null) {
                            mSwipeRefresh.setRefreshing(false);
                            restartAllLoaders();
                        }
                    });
                } else {
                    mCarouselHandler.postDelayed(() -> {
                        if (isAdded() && mSwipeRefresh != null) {
                            mSwipeRefresh.setRefreshing(false);
                        }
                    }, 400L);
                }
            });
        }

        // Pre-fetch TMDb trending lists in background for hero carousel
        if (getContext() != null) {
            LucentTrendingManager.initFromDisk(getContext());
            LucentTrendingManager.ensureTrendingDataAsync(getContext(), null);

            mProfileChangeListener = new com.archos.mediacenter.video.profile.LucentProfileManager.OnProfileChangeListener() {
                @Override
                public void onProfileChanged(@NonNull com.archos.mediacenter.video.profile.LucentProfile activeProfile) {
                    if (isAdded()) {
                        updateProfileName();
                        restartAllLoaders();
                    }
                }

                @Override
                public void onProfilesListUpdated(@NonNull List<com.archos.mediacenter.video.profile.LucentProfile> profiles) {
                    if (isAdded()) {
                        updateProfileName();
                    }
                }
            };
            com.archos.mediacenter.video.profile.LucentProfileManager.getInstance(getContext()).addListener(mProfileChangeListener);
        }

        // Edge-to-edge system insets: Hero backdrop starts at y=0 behind transparent
        // status bar
        ViewCompat.setOnApplyWindowInsetsListener(view, (v, windowInsets) -> {
            androidx.core.graphics.Insets insets = windowInsets.getInsets(
                    WindowInsetsCompat.Type.statusBars() | WindowInsetsCompat.Type.displayCutout());
            int statusBarHeight = insets.top;
            if (statusBarHeight > 0) {
                // Adjust top status bar protection scrim height to cover status bar + smooth
                // fade
                View statusBarScrim = v.findViewById(R.id.home_status_bar_scrim);
                if (statusBarScrim != null) {
                    ViewGroup.LayoutParams sblp = statusBarScrim.getLayoutParams();
                    if (sblp != null) {
                        sblp.height = statusBarHeight + (int) (24 * v.getResources().getDisplayMetrics().density);
                        statusBarScrim.setLayoutParams(sblp);
                    }
                }

                // Adjust top_floating_bar margin just below the mobile status bar
                View topBar = v.findViewById(R.id.top_floating_bar);
                if (topBar != null) {
                    ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) topBar.getLayoutParams();
                    if (lp != null) {
                        lp.topMargin = statusBarHeight + (int) (2 * v.getResources().getDisplayMetrics().density);
                        topBar.setLayoutParams(lp);
                    }
                }
            }
            return windowInsets;
        });
        ViewCompat.requestApplyInsets(view);

        // Bind Hero
        mHeroContainer = view.findViewById(R.id.hero_container);
        if (mHeroContainer != null) {
            mHeroContainer.setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View view, Outline outline) {
                    int r = (int) (24 * view.getResources().getDisplayMetrics().density);
                    outline.setRoundRect(0, -r, view.getWidth(), view.getHeight(), r);
                }
            });
            mHeroContainer.setClipToOutline(true);
        }
        mHeroDotsContainer = view.findViewById(R.id.hero_dots_container);
        mHeroRecyclerView = view.findViewById(R.id.hero_recycler_view);

        LinearLayoutManager heroLm = new LinearLayoutManager(getContext(), LinearLayoutManager.HORIZONTAL, false);
        mHeroRecyclerView.setLayoutManager(heroLm);
        mHeroAdapter = new HeroCarouselAdapter(mHeroCandidates);
        mHeroRecyclerView.setAdapter(mHeroAdapter);

        PagerSnapHelper snapHelper = new PagerSnapHelper();
        snapHelper.attachToRecyclerView(mHeroRecyclerView);

        mHeroRecyclerView.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                super.onScrolled(recyclerView, dx, dy);
                updateHeroDotsScrollProgress();
            }

            @Override
            public void onScrollStateChanged(@NonNull RecyclerView recyclerView, int newState) {
                super.onScrollStateChanged(recyclerView, newState);
                if (newState == RecyclerView.SCROLL_STATE_IDLE) {
                    View snapView = snapHelper.findSnapView(heroLm);
                    if (snapView != null) {
                        int pos = heroLm.getPosition(snapView);
                        if (pos >= 0 && pos != mCurrentHeroIndex) {
                            mCurrentHeroIndex = pos;
                        }
                    }
                    updateHeroDotsScrollProgress();
                    mCarouselHandler.removeCallbacks(mCarouselRunnable);
                    mCarouselHandler.postDelayed(mCarouselRunnable, 8000);
                } else if (newState == RecyclerView.SCROLL_STATE_DRAGGING) {
                    mCarouselHandler.removeCallbacks(mCarouselRunnable);
                }
            }
        });

        // Ensure horizontal paging isn't swallowed by parent vertical NestedScrollView
        mHeroRecyclerView.addOnItemTouchListener(new RecyclerView.OnItemTouchListener() {
            private float startX = 0, startY = 0;

            @Override
            public boolean onInterceptTouchEvent(@NonNull RecyclerView rv, @NonNull MotionEvent e) {
                switch (e.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        startX = e.getX();
                        startY = e.getY();
                        rv.getParent().requestDisallowInterceptTouchEvent(true);
                        mCarouselHandler.removeCallbacks(mCarouselRunnable);
                        break;
                    case MotionEvent.ACTION_MOVE:
                        float dx = Math.abs(e.getX() - startX);
                        float dy = Math.abs(e.getY() - startY);
                        if (dx > dy) {
                            rv.getParent().requestDisallowInterceptTouchEvent(true);
                        } else if (dy > 10) {
                            rv.getParent().requestDisallowInterceptTouchEvent(false);
                        }
                        break;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        rv.getParent().requestDisallowInterceptTouchEvent(false);
                        mCarouselHandler.postDelayed(mCarouselRunnable, 8000);
                        break;
                }
                return false;
            }

            @Override
            public void onTouchEvent(@NonNull RecyclerView rv, @NonNull MotionEvent e) {
            }

            @Override
            public void onRequestDisallowInterceptTouchEvent(boolean disallowIntercept) {
            }
        });

        // Bind Top Controls
        mTopBtnFiles = view.findViewById(R.id.top_btn_files);
        mTopBtnFilesText = view.findViewById(R.id.top_btn_files_text);
        mTopBtnProfileIcon = view.findViewById(R.id.top_btn_profile_icon);
        mTopBtnNotification = view.findViewById(R.id.top_btn_notification);
        mTopBtnNotificationIcon = view.findViewById(R.id.top_btn_notification_icon);
        mTopBtnNotificationBadge = view.findViewById(R.id.top_btn_notification_badge);
        mTopBtnMore = view.findViewById(R.id.top_btn_more);
        mTopRightCapsule = view.findViewById(R.id.top_right_capsule);
        mTopBtnMoreIcon = view.findViewById(R.id.top_btn_more_icon);

        setupTopControls();

        androidx.core.widget.NestedScrollView homeScroll = view.findViewById(R.id.home_nested_scroll);
        if (homeScroll != null) {
            if (mTopBtnFiles instanceof LiquidGlassLinearLayout) {
                ((LiquidGlassLinearLayout) mTopBtnFiles).setBehindView(homeScroll);
            }
            if (mTopRightCapsule instanceof LiquidGlassLinearLayout) {
                ((LiquidGlassLinearLayout) mTopRightCapsule).setBehindView(homeScroll);
            }
            homeScroll.setOnScrollChangeListener((androidx.core.widget.NestedScrollView.OnScrollChangeListener) (v,
                    scrollX, scrollY, oldScrollX, oldScrollY) -> {
                if (mTopBtnFiles instanceof LiquidGlassLinearLayout) {
                    ((LiquidGlassLinearLayout) mTopBtnFiles).updateBackdropExplicit();
                }
                if (mTopRightCapsule instanceof LiquidGlassLinearLayout) {
                    ((LiquidGlassLinearLayout) mTopRightCapsule).updateBackdropExplicit();
                }
                if (getActivity() instanceof MainActivity) {
                    ((MainActivity) getActivity()).resetNavDockBackdrop();
                }
            });
        }

        if (mHeroRecyclerView != null) {
            mHeroRecyclerView.addOnScrollListener(new RecyclerView.OnScrollListener() {
                @Override
                public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                    if (mTopBtnFiles instanceof LiquidGlassLinearLayout) {
                        ((LiquidGlassLinearLayout) mTopBtnFiles).updateBackdropExplicit();
                    }
                    if (mTopRightCapsule instanceof LiquidGlassLinearLayout) {
                        ((LiquidGlassLinearLayout) mTopRightCapsule).updateBackdropExplicit();
                    }
                }
            });
        }

        applyTheme(view);

        // 1. Resume Row
        mSectionResume = view.findViewById(R.id.section_resume);
        mResumeRecyclerView = view.findViewById(R.id.resume_recycler_view);
        mResumeRecyclerView
                .setLayoutManager(new LinearLayoutManager(getContext(), LinearLayoutManager.HORIZONTAL, false));
        mResumeAdapter = new ResumeAdapter(mResumeList);
        mResumeRecyclerView.setAdapter(mResumeAdapter);

        // 2. Recently Added Row
        mSectionRecentlyAdded = view.findViewById(R.id.section_recently_added);
        mRecentlyAddedRecyclerView = view.findViewById(R.id.recently_added_recycler_view);
        mRecentlyAddedRecyclerView
                .setLayoutManager(new LinearLayoutManager(getContext(), LinearLayoutManager.HORIZONTAL, false));
        mRecentlyAddedAdapter = new UnifiedPosterAdapter(mRecentlyAddedList, LucentWidgetManager.ID_RECENTLY_ADDED,
                "Recently Added");
        mRecentlyAddedRecyclerView.setAdapter(mRecentlyAddedAdapter);
        attachHorizontalCloudLazyLoader(mRecentlyAddedRecyclerView, com.archos.mediacenter.video.sync.FirebaseSyncManager.CATEGORY_RECENT);

        // 3. Movies Row
        mSectionMovies = view.findViewById(R.id.section_movies);
        mMoviesRecyclerView = view.findViewById(R.id.movies_recycler_view);
        mMoviesRecyclerView
                .setLayoutManager(new LinearLayoutManager(getContext(), LinearLayoutManager.HORIZONTAL, false));
        mMoviesAdapter = new PosterAdapter(mMoviesList, LucentWidgetManager.ID_MOVIES, "Movies");
        mMoviesRecyclerView.setAdapter(mMoviesAdapter);
        attachHorizontalCloudLazyLoader(mMoviesRecyclerView, com.archos.mediacenter.video.sync.FirebaseSyncManager.CATEGORY_MOVIES);

        // 4. TV Shows Row
        mSectionTvshows = view.findViewById(R.id.section_tvshows);
        mTvshowsRecyclerView = view.findViewById(R.id.tvshows_recycler_view);
        mTvshowsRecyclerView
                .setLayoutManager(new LinearLayoutManager(getContext(), LinearLayoutManager.HORIZONTAL, false));
        mTvshowsAdapter = new TvshowAdapter(mTvshowsList);
        mTvshowsRecyclerView.setAdapter(mTvshowsAdapter);
        attachHorizontalCloudLazyLoader(mTvshowsRecyclerView, com.archos.mediacenter.video.sync.FirebaseSyncManager.CATEGORY_TV_SHOWS);

        // 5. Anime Row
        mSectionAnime = view.findViewById(R.id.section_anime);
        mAnimeRecyclerView = view.findViewById(R.id.anime_recycler_view);
        if (mAnimeRecyclerView != null) {
            mAnimeRecyclerView
                    .setLayoutManager(new LinearLayoutManager(getContext(), LinearLayoutManager.HORIZONTAL, false));
            mAnimeAdapter = new UnifiedPosterAdapter(mAnimeList, LucentWidgetManager.ID_ANIME, "Anime");
            mAnimeRecyclerView.setAdapter(mAnimeAdapter);
            attachHorizontalCloudLazyLoader(mAnimeRecyclerView, com.archos.mediacenter.video.sync.FirebaseSyncManager.CATEGORY_ANIME);
        }

        // 6. Film Genres Row
        mSectionGenres = view.findViewById(R.id.section_genres);
        mGenresRecyclerView = view.findViewById(R.id.genres_recycler_view);
        if (mGenresRecyclerView != null) {
            mGenresRecyclerView
                    .setLayoutManager(new LinearLayoutManager(getContext(), LinearLayoutManager.HORIZONTAL, false));
            mGenresAdapter = new GenreAdapter(mGenresList);
            mGenresRecyclerView.setAdapter(mGenresAdapter);
        }

        // 6. Unwatched Row
        mSectionUnwatched = view.findViewById(R.id.section_unwatched);
        mUnwatchedRecyclerView = view.findViewById(R.id.unwatched_recycler_view);
        if (mUnwatchedRecyclerView != null) {
            mUnwatchedRecyclerView
                    .setLayoutManager(new LinearLayoutManager(getContext(), LinearLayoutManager.HORIZONTAL, false));
            mUnwatchedAdapter = new UnifiedPosterAdapter(mUnwatchedList, LucentWidgetManager.ID_UNWATCHED, "Unwatched");
            mUnwatchedRecyclerView.setAdapter(mUnwatchedAdapter);
        }

        // 7. Top Rated Row
        mSectionTopRated = view.findViewById(R.id.section_top_rated);
        mTopRatedRecyclerView = view.findViewById(R.id.top_rated_recycler_view);
        if (mTopRatedRecyclerView != null) {
            mTopRatedRecyclerView
                    .setLayoutManager(new LinearLayoutManager(getContext(), LinearLayoutManager.HORIZONTAL, false));
            mTopRatedAdapter = new UnifiedPosterAdapter(mTopRatedList, LucentWidgetManager.ID_TOP_RATED,
                    "Top Rated Films");
            mTopRatedRecyclerView.setAdapter(mTopRatedAdapter);
        }

        // Section "All >" actions
        View btnSeeAllResume = view.findViewById(R.id.btn_see_all_resume);
        if (btnSeeAllResume != null) {
            btnSeeAllResume.setVisibility(View.GONE);
            btnSeeAllResume.setOnClickListener(
                    v -> openCategoryDetail(LucentCategoryDetailFragment.CATEGORY_RESUME, "Currently Watching"));
        }

        View btnSeeAllRecent = view.findViewById(R.id.btn_see_all_recently_added);
        if (btnSeeAllRecent != null) {
            btnSeeAllRecent.setOnClickListener(
                    v -> openCategoryDetail(LucentCategoryDetailFragment.CATEGORY_RECENT, "Recently Added"));
        }

        View btnSeeAllMovies = view.findViewById(R.id.btn_see_all_movies);
        if (btnSeeAllMovies != null) {
            btnSeeAllMovies.setOnClickListener(
                    v -> openCategoryDetail(LucentCategoryDetailFragment.CATEGORY_MOVIES, "Movies"));
        }

        View btnSeeAllTv = view.findViewById(R.id.btn_see_all_tvshows);
        if (btnSeeAllTv != null) {
            btnSeeAllTv.setOnClickListener(
                    v -> openCategoryDetail(LucentCategoryDetailFragment.CATEGORY_TV_SHOWS, "TV Shows"));
        }

        View btnSeeAllAnime = view.findViewById(R.id.btn_see_all_anime);
        if (btnSeeAllAnime != null) {
            btnSeeAllAnime
                    .setOnClickListener(v -> openCategoryDetail(LucentCategoryDetailFragment.CATEGORY_ANIME, "Anime"));
        }

        View btnSeeAllGenres = view.findViewById(R.id.btn_see_all_genres);
        if (btnSeeAllGenres != null) {
            btnSeeAllGenres.setOnClickListener(
                    v -> openCategoryDetail(LucentCategoryDetailFragment.CATEGORY_GENRES, "By Genre"));
        }
        View titleSectionGenres = view.findViewById(R.id.title_section_genres);
        if (titleSectionGenres != null) {
            titleSectionGenres.setOnClickListener(
                    v -> openCategoryDetail(LucentCategoryDetailFragment.CATEGORY_GENRES, "By Genre"));
        }

        View btnSeeAllUnwatched = view.findViewById(R.id.btn_see_all_unwatched);
        if (btnSeeAllUnwatched != null) {
            btnSeeAllUnwatched.setOnClickListener(
                    v -> openCategoryDetail(LucentCategoryDetailFragment.CATEGORY_UNWATCHED, "Unwatched"));
        }

        View btnSeeAllTopRated = view.findViewById(R.id.btn_see_all_top_rated);
        if (btnSeeAllTopRated != null) {
            btnSeeAllTopRated.setOnClickListener(
                    v -> openCategoryDetail(LucentCategoryDetailFragment.CATEGORY_TOP_RATED, "Top Rated"));
        }

        // Library statistics footer (total movies and series directly from Firestore)
        mCustomWidgetsContainer = view.findViewById(R.id.custom_widgets_container);
        mLayoutLibraryStats = view.findViewById(R.id.layout_library_stats);
        mTextLibraryStats = view.findViewById(R.id.text_library_stats);
        refreshLibraryStatsFromFirestore();

        // Initialize all loaders
        initLoaders();
    }

    private void openCategoryDetail(int categoryType, String title) {
        if (!isAdded() || getContext() == null)
            return;
        if (getActivity() instanceof MainActivity) {
            ((MainActivity) getActivity()).resetNavDockBackdrop();
        }
        LucentCategoryDetailFragment fragment = LucentCategoryDetailFragment.newInstance(categoryType, title);
        getParentFragmentManager().beginTransaction()
                .setCustomAnimations(R.anim.slide_in_from_right, android.R.anim.fade_out,
                        android.R.anim.fade_in, R.anim.slide_out_to_right)
                .replace(R.id.content, fragment)
                .addToBackStack(null)
                .commit();
    }

    private void openCategoryDetailForGenre(long genreId, String title, String movieIds) {
        if (!isAdded() || getContext() == null)
            return;
        if (getActivity() instanceof MainActivity) {
            ((MainActivity) getActivity()).resetNavDockBackdrop();
        }
        LucentCategoryDetailFragment fragment = LucentCategoryDetailFragment.newInstanceForGenre(
                genreId, title, movieIds);
        getParentFragmentManager().beginTransaction()
                .setCustomAnimations(R.anim.slide_in_from_right, android.R.anim.fade_out,
                        android.R.anim.fade_in, R.anim.slide_out_to_right)
                .replace(R.id.content, fragment)
                .addToBackStack(null)
                .commit();
    }

    public void updateProfileName() {
        if (getContext() != null) {
            boolean isLoggedIn = false;
            try {
                isLoggedIn = com.archos.mediacenter.video.sync.FirebaseSyncManager.getInstance(getContext()).isRealUserSignedIn();
            } catch (Throwable ignored) {}
            com.archos.mediacenter.video.profile.LucentProfile active = com.archos.mediacenter.video.profile.LucentProfileManager
                    .getInstance(getContext()).getActiveProfile();
            String displayName = !isLoggedIn ? "Guest" : active.getFirstName();
            if (mTopBtnFilesText != null) {
                mTopBtnFilesText.setText(displayName);
            }
            if (mTopBtnProfileIcon != null) {
                String avatarUrl = active.avatarUrl;
                if (avatarUrl == null || avatarUrl.trim().isEmpty()) {
                    avatarUrl = com.archos.mediacenter.video.profile.LucentProfile.getDiceBearUrl(active.avatarSeed);
                }
                mTopBtnProfileIcon.clearColorFilter();
                try {
                    com.squareup.picasso.Picasso.get()
                            .load(avatarUrl)
                            .placeholder(R.drawable.ic_top_profile)
                            .error(R.drawable.ic_top_profile)
                            .into(mTopBtnProfileIcon);
                } catch (Exception ignored) {
                }
            }
        }
    }

    private void setupTopControls() {
        updateProfileName();
        if (mTopBtnFiles != null) {
            mTopBtnFiles.setOnClickListener(v -> {
                if (getActivity() instanceof MainActivity) {
                    ((MainActivity) getActivity()).openDrawer();
                }
            });
        }

        if (mTopBtnNotification != null) {
            mTopBtnNotification.setOnClickListener(v -> {
                if (getContext() != null) {
                    LucentNotificationDialog.show(getContext(), this::listenForNotifications);
                }
            });
        }
        listenForNotifications();

        if (mTopBtnMore != null) {
            mTopBtnMore.setOnClickListener(this::showPopupMenu);
        }
    }

    private void applyTheme(View root) {
        if (root == null || getContext() == null)
            return;
        boolean isDark = ThemeManager.getInstance(getContext()).isBlackTheme();

        int bgColor = isDark ? (PrivateMode.isActive() ? Color.parseColor("#000000") : Color.parseColor("#0B0C10"))
                : Color.parseColor("#F4F6F9");
        int textPrimary = isDark ? Color.parseColor("#FFFFFFFF") : Color.parseColor("#111318");
        int textSecondary = isDark ? Color.parseColor("#8E929B") : Color.parseColor("#5A6070");

        View homeRoot = root.findViewById(R.id.lucent_home_root);
        if (homeRoot != null) {
            homeRoot.setBackgroundColor(bgColor);
        }

        // Top Controls Bar
        if (mTopBtnFiles != null) {
            if (mTopBtnFiles instanceof LiquidGlassLinearLayout) {
                mTopBtnFiles.setBackground(null);
                ((LiquidGlassLinearLayout) mTopBtnFiles).refreshTheme(isDark);
            } else {
                mTopBtnFiles
                        .setBackgroundResource(
                                isDark ? R.drawable.glass_top_pill_bg : R.drawable.glass_top_pill_light_bg);
            }
        }
        updateProfileName();
        if (mTopBtnFilesText != null) {
            mTopBtnFilesText.setTextColor(textPrimary);
        }

        // Apply capsule and action button visuals according to Private Mode & theme
        updatePrivateModeVisuals();

        View statusBarScrim = root.findViewById(R.id.home_status_bar_scrim);
        if (statusBarScrim != null) {
            if (!isDark) {
                statusBarScrim.setVisibility(View.GONE);
            } else {
                statusBarScrim.setVisibility(View.VISIBLE);
                statusBarScrim.setBackgroundResource(R.drawable.glass_status_bar_scrim);
            }
        }

        if (getActivity() != null && getActivity().getWindow() != null) {
            try {
                WindowInsetsControllerCompat insetsController = new WindowInsetsControllerCompat(
                        getActivity().getWindow(), getActivity().getWindow().getDecorView());
                insetsController.setAppearanceLightStatusBars(!isDark);
            } catch (Throwable ignored) {
            }
        }

        // Section Titles
        int[] titleIds = new int[] {
                R.id.title_section_resume,
                R.id.title_section_recently_added,
                R.id.title_section_movies,
                R.id.title_section_tvshows,
                R.id.title_section_anime,
                R.id.title_section_genres,
                R.id.title_section_unwatched,
                R.id.title_section_top_rated
        };
        for (int id : titleIds) {
            TextView tv = root.findViewById(id);
            if (tv != null) {
                tv.setTextColor(textPrimary);
            }
        }

        // Section "All >" buttons
        int[] seeAllIds = new int[] {
                R.id.btn_see_all_resume,
                R.id.btn_see_all_recently_added,
                R.id.btn_see_all_movies,
                R.id.btn_see_all_tvshows,
                R.id.btn_see_all_anime,
                R.id.btn_see_all_genres,
                R.id.btn_see_all_unwatched,
                R.id.btn_see_all_top_rated
        };
        for (int id : seeAllIds) {
            TextView tv = root.findViewById(id);
            if (tv != null) {
                tv.setTextColor(textSecondary);
            }
        }

        if (mHeroAdapter != null)
            mHeroAdapter.notifyDataSetChanged();
        if (mResumeAdapter != null)
            mResumeAdapter.notifyDataSetChanged();
        if (mRecentlyAddedAdapter != null)
            mRecentlyAddedAdapter.notifyDataSetChanged();
        if (mMoviesAdapter != null)
            mMoviesAdapter.notifyDataSetChanged();
        if (mTvshowsAdapter != null)
            mTvshowsAdapter.notifyDataSetChanged();
        if (mAnimeAdapter != null)
            mAnimeAdapter.notifyDataSetChanged();
        if (mGenresAdapter != null)
            mGenresAdapter.notifyDataSetChanged();
        if (mUnwatchedAdapter != null)
            mUnwatchedAdapter.notifyDataSetChanged();
        if (mTopRatedAdapter != null)
            mTopRatedAdapter.notifyDataSetChanged();
        setupHeroDots(mHeroCandidates.size(), mCurrentHeroIndex);
        refreshWidgetsConfiguration();
    }

    public void refreshWidgetsConfiguration() {
        if (!isAdded() || getView() == null || getContext() == null)
            return;
        View root = getView();
        updateProfileName();

        // 1. Update Titles
        TextView titleResume = root.findViewById(R.id.title_section_resume);
        if (titleResume != null) {
            titleResume.setText(LucentWidgetManager.getWidgetTitle(getContext(), LucentWidgetManager.ID_RESUME,
                    "Currently Watching"));
        }
        TextView titleRecent = root.findViewById(R.id.title_section_recently_added);
        if (titleRecent != null) {
            titleRecent.setText(LucentWidgetManager.getWidgetTitle(getContext(), LucentWidgetManager.ID_RECENTLY_ADDED,
                    "Recently Added"));
        }
        TextView titleMovies = root.findViewById(R.id.title_section_movies);
        if (titleMovies != null) {
            titleMovies
                    .setText(LucentWidgetManager.getWidgetTitle(getContext(), LucentWidgetManager.ID_MOVIES, "Movies"));
        }
        TextView titleTv = root.findViewById(R.id.title_section_tvshows);
        if (titleTv != null) {
            titleTv.setText(
                    LucentWidgetManager.getWidgetTitle(getContext(), LucentWidgetManager.ID_TVSHOWS, "TV Shows"));
        }
        TextView titleAnime = root.findViewById(R.id.title_section_anime);
        if (titleAnime != null) {
            titleAnime.setText(LucentWidgetManager.getWidgetTitle(getContext(), LucentWidgetManager.ID_ANIME, "Anime"));
        }
        TextView titleGenres = root.findViewById(R.id.title_section_genres);
        if (titleGenres != null) {
            titleGenres.setText(
                    LucentWidgetManager.getWidgetTitle(getContext(), LucentWidgetManager.ID_GENRES, "By Genre"));
        }
        TextView titleUnwatched = root.findViewById(R.id.title_section_unwatched);
        if (titleUnwatched != null) {
            titleUnwatched.setText(
                    LucentWidgetManager.getWidgetTitle(getContext(), LucentWidgetManager.ID_UNWATCHED, "Unwatched"));
        }
        TextView titleTop = root.findViewById(R.id.title_section_top_rated);
        if (titleTop != null) {
            titleTop.setText(
                    LucentWidgetManager.getWidgetTitle(getContext(), LucentWidgetManager.ID_TOP_RATED, "Top Rated"));
        }

        // 2. Update Visibilities
        if (mSectionResume != null) {
            boolean v = LucentWidgetManager.isWidgetVisible(getContext(), LucentWidgetManager.ID_RESUME);
            mSectionResume.setVisibility((v && !mResumeList.isEmpty()) ? View.VISIBLE : View.GONE);
        }
        if (mSectionRecentlyAdded != null) {
            boolean v = LucentWidgetManager.isWidgetVisible(getContext(), LucentWidgetManager.ID_RECENTLY_ADDED);
            mSectionRecentlyAdded.setVisibility((v && !mRecentlyAddedList.isEmpty()) ? View.VISIBLE : View.GONE);
        }
        if (mSectionMovies != null) {
            boolean v = LucentWidgetManager.isWidgetVisible(getContext(), LucentWidgetManager.ID_MOVIES);
            mSectionMovies.setVisibility((v && !mMoviesList.isEmpty()) ? View.VISIBLE : View.GONE);
        }
        if (mSectionTvshows != null) {
            boolean v = LucentWidgetManager.isWidgetVisible(getContext(), LucentWidgetManager.ID_TVSHOWS);
            mSectionTvshows.setVisibility((v && !mTvshowsList.isEmpty()) ? View.VISIBLE : View.GONE);
        }
        if (mSectionAnime != null) {
            boolean v = LucentWidgetManager.isWidgetVisible(getContext(), LucentWidgetManager.ID_ANIME);
            mSectionAnime.setVisibility((v && !mAnimeList.isEmpty()) ? View.VISIBLE : View.GONE);
        }
        if (mSectionGenres != null) {
            boolean v = LucentWidgetManager.isWidgetVisible(getContext(), LucentWidgetManager.ID_GENRES);
            mSectionGenres.setVisibility((v && !mGenresList.isEmpty()) ? View.VISIBLE : View.GONE);
        }
        if (mSectionUnwatched != null) {
            boolean v = LucentWidgetManager.isWidgetVisible(getContext(), LucentWidgetManager.ID_UNWATCHED);
            mSectionUnwatched.setVisibility((v && !mUnwatchedList.isEmpty()) ? View.VISIBLE : View.GONE);
        }
        if (mSectionTopRated != null) {
            boolean v = LucentWidgetManager.isWidgetVisible(getContext(), LucentWidgetManager.ID_TOP_RATED);
            mSectionTopRated.setVisibility((v && !mTopRatedList.isEmpty()) ? View.VISIBLE : View.GONE);
        }
        refreshCustomWidgetShelves();
        updateLibraryStatsFooter();
    }

    private void refreshCustomWidgetShelves() {
        if (mCustomWidgetsContainer == null || getContext() == null || !isAdded()) return;
        Context ctx = getContext();
        mCustomWidgetsContainer.removeAllViews();

        List<LucentWidgetManager.WidgetItem> customWidgets = LucentWidgetManager.getCustomWidgets(ctx);
        if (customWidgets.isEmpty()) return;

        // Build deduplicated candidate pool from Movies + TV Shows + Anime
        List<Base> candidates = new ArrayList<>();
        Set<String> seenKeys = new HashSet<>();
        for (Video v : mRawMoviesList) {
            if (v == null) continue;
            String key = "m_" + (v instanceof Movie m && m.getOnlineId() > 0 ? m.getOnlineId() : v.getId());
            if (seenKeys.add(key)) candidates.add(v);
        }
        for (Tvshow s : mTvshowsList) {
            if (s == null) continue;
            String key = "t_" + (s.getOnlineId() > 0 ? s.getOnlineId() : s.getTvshowId());
            if (seenKeys.add(key)) candidates.add(s);
        }
        for (Object obj : mAnimeList) {
            if (obj instanceof Tvshow s) {
                String key = "t_" + (s.getOnlineId() > 0 ? s.getOnlineId() : s.getTvshowId());
                if (seenKeys.add(key)) candidates.add(s);
            } else if (obj instanceof Video v) {
                String key = "m_" + (v instanceof Movie m && m.getOnlineId() > 0 ? m.getOnlineId() : v.getId());
                if (seenKeys.add(key)) candidates.add(v);
            }
        }

        boolean needsCountryHydration = false;
        boolean isDark = ThemeManager.getInstance(ctx).isBlackTheme();
        float density = getResources().getDisplayMetrics().density;
        int pad16 = (int) (16 * density);
        int marginTop = (int) (20 * density);
        int headerBottom = (int) (10 * density);

        for (LucentWidgetManager.WidgetItem widget : customWidgets) {
            if (!widget.isVisible) continue;
            if (widget.filterSpec != null && widget.filterSpec.countries != null && !widget.filterSpec.countries.isEmpty()) {
                needsCountryHydration = true;
            }
            List<Object> shelfItems = new ArrayList<>();
            if (widget.filterSpec != null) {
                shelfItems.addAll(widget.filterSpec.filterAndSort(ctx, candidates));
            } else {
                shelfItems.addAll(candidates);
            }
            if (shelfItems.isEmpty()) continue;

            LinearLayout section = new LinearLayout(ctx);
            section.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams secLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            secLp.topMargin = marginTop;
            section.setLayoutParams(secLp);

            android.widget.RelativeLayout header = new android.widget.RelativeLayout(ctx);
            header.setPadding(pad16, 0, pad16, headerBottom);

            TextView titleTv = new TextView(ctx);
            titleTv.setText(widget.getDisplayName());
            titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f);
            titleTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            titleTv.setTextColor(isDark ? Color.WHITE : Color.parseColor("#111318"));
            header.addView(titleTv);

            TextView seeAllTv = new TextView(ctx);
            seeAllTv.setText("All >");
            seeAllTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
            seeAllTv.setTextColor(isDark ? Color.parseColor("#8E929B") : Color.parseColor("#5A6070"));
            android.widget.RelativeLayout.LayoutParams seeAllLp = new android.widget.RelativeLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            seeAllLp.addRule(android.widget.RelativeLayout.ALIGN_PARENT_END);
            seeAllLp.addRule(android.widget.RelativeLayout.CENTER_VERTICAL);
            seeAllTv.setLayoutParams(seeAllLp);
            seeAllTv.setOnClickListener(v -> {
                if (getActivity() instanceof MainActivity main) {
                    main.openCustomWidgetDetail(widget.id, widget.getDisplayName());
                }
            });
            header.addView(seeAllTv);
            section.addView(header);

            RecyclerView rv = new RecyclerView(ctx);
            rv.setLayoutManager(new LinearLayoutManager(ctx, LinearLayoutManager.HORIZONTAL, false));
            rv.setPadding(pad16, 0, pad16, 0);
            rv.setClipToPadding(false);
            rv.setNestedScrollingEnabled(false);
            rv.setAdapter(new UnifiedPosterAdapter(shelfItems, widget.id, widget.getDisplayName()));
            section.addView(rv);

            mCustomWidgetsContainer.addView(section);
        }

        if (needsCountryHydration) {
            hydrateMissingCountryMetadata(ctx, candidates);
        }
    }

    private void hydrateMissingCountryMetadata(Context ctx, List<Base> candidates) {
        if (ctx == null || candidates == null || candidates.isEmpty()) return;
        List<Base> toFetch = new ArrayList<>();
        for (Base item : candidates) {
            String type = null;
            long onlineId = 0;
            if (item instanceof Tvshow s && s.getOnlineId() > 0) {
                type = "tv";
                onlineId = s.getOnlineId();
            } else if (item instanceof Movie m && m.getOnlineId() > 0) {
                type = "movie";
                onlineId = m.getOnlineId();
            }
            if (onlineId > 0 && LucentArtworkCache.getOriginCountries(ctx, type, onlineId) == null
                    && mHydratingCountryIds.add(onlineId)) {
                toFetch.add(item);
                if (toFetch.size() >= 30) break;
            }
        }
        if (toFetch.isEmpty()) return;

        Context appCtx = ctx.getApplicationContext();
        AsyncTask.execute(() -> {
            boolean anyUpdated = false;
            String apiKey = com.archos.mediacenter.video.sync.TmdbCatalogClient.getTmdbApiKey(appCtx);
            if (apiKey == null || apiKey.trim().isEmpty()) apiKey = "051012651ba326cf5b1e2f482342eaa2";
            for (Base item : toFetch) {
                boolean isTv = item instanceof Tvshow;
                String type = isTv ? "tv" : "movie";
                long onlineId = isTv ? ((Tvshow) item).getOnlineId() : ((Movie) item).getOnlineId();
                try {
                    org.json.JSONObject json = com.archos.mediacenter.video.sync.TmdbCatalogClient.fetchJson(
                            "https://api.themoviedb.org/3/" + type + "/" + onlineId + "?api_key=" + apiKey);
                    if (json != null) {
                        List<String> codes = new ArrayList<>();
                        org.json.JSONArray oc = json.optJSONArray("origin_country");
                        if (oc != null) {
                            for (int i = 0; i < oc.length(); i++) {
                                String c = oc.optString(i, "").trim();
                                if (!c.isEmpty()) codes.add(c);
                            }
                        }
                        if (codes.isEmpty()) {
                            org.json.JSONArray pc = json.optJSONArray("production_countries");
                            if (pc != null) {
                                for (int i = 0; i < pc.length(); i++) {
                                    org.json.JSONObject co = pc.optJSONObject(i);
                                    if (co != null) {
                                        String iso = co.optString("iso_3166_1", "").trim();
                                        if (!iso.isEmpty()) codes.add(iso);
                                    }
                                }
                            }
                        }
                        if (!codes.isEmpty()) {
                            LucentArtworkCache.setOriginCountries(appCtx, type, onlineId, String.join(",", codes));
                            anyUpdated = true;
                        }
                        if (json.has("genres")) {
                            org.json.JSONArray ga = json.optJSONArray("genres");
                            if (ga != null && ga.length() > 0) {
                                List<String> gNames = new ArrayList<>();
                                for (int i = 0; i < ga.length(); i++) {
                                    org.json.JSONObject go = ga.optJSONObject(i);
                                    if (go != null) {
                                        String gn = go.optString("name", "").trim();
                                        if (!gn.isEmpty()) gNames.add(gn);
                                    }
                                }
                                if (!gNames.isEmpty()) {
                                    LucentArtworkCache.setGenres(appCtx, type, onlineId, String.join(", ", gNames));
                                }
                            }
                        }
                    }
                } catch (Throwable ignored) {
                }
            }
            if (anyUpdated && isAdded() && getActivity() != null) {
                getActivity().runOnUiThread(this::refreshCustomWidgetShelves);
            }
        });
    }

    private void updateLibraryStatsFooter() {
        if (mTextLibraryStats == null)
            return;
        if (mTotalMovieCount <= 0 && mTotalSeriesCount <= 0) {
            if (mLayoutLibraryStats != null)
                mLayoutLibraryStats.setVisibility(View.GONE);
            return;
        }
        if (getContext() != null) {
            boolean isDark = ThemeManager.getInstance(getContext()).isBlackTheme();
            mTextLibraryStats.setTextColor(isDark ? Color.parseColor("#8E929B") : Color.parseColor("#5A5F6E"));
        }
        String movieStr = mTotalMovieCount == 1 ? "1 Movie" : (mTotalMovieCount + " Movies");
        String seriesStr = mTotalSeriesCount == 1 ? "1 Series" : (mTotalSeriesCount + " Series");
        String statsText = movieStr + "   •   " + seriesStr;
        mTextLibraryStats.setText(statsText);
        if (mLayoutLibraryStats != null)
            mLayoutLibraryStats.setVisibility(View.VISIBLE);
    }

    private void refreshLibraryStatsFromFirestore() {
        if (getContext() == null) return;
        com.archos.mediacenter.video.sync.FirebaseSyncManager fsm = com.archos.mediacenter.video.sync.FirebaseSyncManager.getInstance(getContext());
        if (fsm != null) {
            if (mTotalMovieCount <= 0 && mTotalSeriesCount <= 0) {
                mTotalMovieCount = fsm.getCachedMovieCount();
                mTotalSeriesCount = fsm.getCachedSeriesCount();
                updateLibraryStatsFooter();
            }
            fsm.fetchLibraryStats((movieCount, seriesCount) -> {
                if (isAdded() && getContext() != null && (movieCount > 0 || seriesCount > 0)) {
                    mTotalMovieCount = movieCount;
                    mTotalSeriesCount = seriesCount;
                    updateLibraryStatsFooter();
                }
            });
        }
    }

    private void updatePrivateModeVisuals() {
        if (getContext() == null) {
            return;
        }
        boolean isDark = ThemeManager.getInstance(getContext()).isBlackTheme();
        int textPrimary = isDark ? Color.parseColor("#FFFFFFFF") : Color.parseColor("#111318");

        if (mTopRightCapsule != null) {
            if (mTopRightCapsule instanceof LiquidGlassLinearLayout) {
                mTopRightCapsule.setBackground(null);
                ((LiquidGlassLinearLayout) mTopRightCapsule).refreshTheme(isDark);
            } else {
                if (PrivateMode.isActive()) {
                    // Option 2: Ambient violet aura glowing border on the capsule
                    mTopRightCapsule.setBackgroundResource(R.drawable.player_hud_capsule_private);
                } else {
                    mTopRightCapsule.setBackgroundResource(
                            isDark ? R.drawable.player_hud_capsule : R.drawable.player_hud_capsule_light);
                }
            }
        }

        if (mTopBtnMoreIcon != null) {
            if (PrivateMode.isActive()) {
                // Option 1: Transform 3-dots into Incognito icon tinted with signature Lucent
                // Violet glow
                mTopBtnMoreIcon.setImageResource(R.drawable.ic_incognito);
                mTopBtnMoreIcon.setColorFilter(Color.parseColor("#7C5CFC"));
            } else {
                mTopBtnMoreIcon.setImageResource(R.drawable.ic_infuse_more_horiz);
                mTopBtnMoreIcon.setColorFilter(textPrimary);
            }
        }

        if (mTopBtnNotificationIcon != null) {
            mTopBtnNotificationIcon.setColorFilter(textPrimary);
        }
    }

    private LiquidGlassMenu mActiveMenu;

    private void showPopupMenu(View anchor) {
        if (getContext() == null || getActivity() == null)
            return;
        if (mActiveMenu != null && mActiveMenu.isShowing()) {
            mActiveMenu.dismiss();
            mActiveMenu = null;
            return;
        }
        LiquidGlassMenu popup = new LiquidGlassMenu(getContext(), anchor);
        mActiveMenu = popup;
        popup.setOnDismissListener(() -> {
            if (mActiveMenu == popup) {
                mActiveMenu = null;
            }
        });
        popup.add(1, "Force Sync Now", R.drawable.ic_refresh_glass);
        popup.add(2,
                PrivateMode.isActive() ? R.string.private_mode_is_on : R.string.private_mode_is_off,
                PrivateMode.isActive() ? R.drawable.ic_player_lock : R.drawable.ic_player_check);
        popup.add(3, "Switch Profile", R.drawable.ic_top_profile);
        String currentTheme = ThemeManager.getInstance(getContext()).getCurrentTheme();
        String themeLabel = ThemeManager.THEME_LIGHT.equals(currentTheme) ? "Light"
                : (ThemeManager.THEME_DARK.equals(currentTheme) || ThemeManager.THEME_BLACK.equals(currentTheme)
                        ? "Dark" : "System");
        popup.add(4, "Theme (" + themeLabel + ")", R.drawable.ic_hub_settings);

        popup.setOnMenuItemClickListener(item -> {
            Context ctx = getContext();
            if (ctx == null)
                return false;

            switch (item.getItemId()) {
                case 1 -> {
                    Toast.makeText(ctx, "⚡ Force sync signal sent to server agent...", Toast.LENGTH_SHORT).show();
                    try {
                        com.google.firebase.firestore.FirebaseFirestore.getInstance().collection("servers")
                                .get()
                                .addOnSuccessListener(querySnapshot -> {
                                    if (querySnapshot != null) {
                                        for (com.google.firebase.firestore.DocumentSnapshot doc : querySnapshot
                                                .getDocuments()) {
                                            doc.getReference().update("forceSyncRequestedAt",
                                                    System.currentTimeMillis());
                                        }
                                    }
                                });
                    } catch (Throwable ignored) {
                    }
                    com.archos.mediacenter.video.sync.FirebaseSyncManager.getInstance(ctx).syncAllConfiguredServers();
                    triggerFullLibraryRescan(ctx);
                    return true;
                }
                case 2 -> {
                    if (PrivateMode.isActive()) {
                        PrivateMode.showTurnOffDialog(getActivity(), () -> {
                            if (getActivity() != null) {
                                getActivity().recreate();
                            }
                        });
                    } else {
                        PrivateMode.showTurnOnDialog(getActivity(), () -> {
                            if (getActivity() != null) {
                                getActivity().recreate();
                            }
                        });
                    }
                    return true;
                }
                case 3 -> {
                    com.archos.mediacenter.video.profile.LucentProfilePickerActivity.start(ctx, true);
                    return true;
                }
                case 4 -> {
                    showThemePickerMenu(anchor);
                    return true;
                }
            }
            return false;
        });
        popup.show();
    }

    private void showThemePickerMenu(View anchor) {
        Context ctx = getContext();
        if (ctx == null || anchor == null) return;
        String current = ThemeManager.getInstance(ctx).getCurrentTheme();
        LiquidGlassMenu sub = new LiquidGlassMenu(ctx, anchor);
        sub.add(1, "System", ThemeManager.THEME_AUTO.equals(current) ? R.drawable.ic_player_check : 0);
        sub.add(2, "Light", ThemeManager.THEME_LIGHT.equals(current) ? R.drawable.ic_player_check : 0);
        sub.add(3, "Dark",
                (ThemeManager.THEME_DARK.equals(current) || ThemeManager.THEME_BLACK.equals(current))
                        ? R.drawable.ic_player_check : 0);
        sub.setOnMenuItemClickListener(item -> {
            String chosen = switch (item.getItemId()) {
                case 2 -> ThemeManager.THEME_LIGHT;
                case 3 -> ThemeManager.THEME_DARK;
                default -> ThemeManager.THEME_AUTO;
            };
            androidx.preference.PreferenceManager.getDefaultSharedPreferences(ctx)
                    .edit()
                    .putString(ThemeManager.KEY_APP_THEME, chosen)
                    .apply();
            if (getActivity() != null) {
                getActivity().recreate();
            }
            return true;
        });
        sub.show();
    }

    private void triggerFullLibraryRescan(Context ctx) {
        if (ctx == null)
            return;
        startTopBarLoading();

        boolean isIncognito = PrivateMode.isActive();
        Set<String> privateVaultUris = PrivateMode.getPrivateVaultUris(ctx);

        List<Uri> sourcesToScan = new ArrayList<>();
        Set<String> processedPaths = new HashSet<>();

        // 1. Collect all indexed sources from ShortcutDbAdapter.VIDEO
        Cursor cursor = null;
        try {
            cursor = ShortcutDbAdapter.VIDEO.queryAllShortcuts(ctx);
            if (cursor != null) {
                int pathIdx = cursor.getColumnIndex(ShortcutDbAdapter.KEY_PATH);
                while (cursor.moveToNext()) {
                    String path = cursor.getString(pathIdx);
                    if (path != null && !path.isEmpty()) {
                        // When Incognito mode is OFF, hide Private Vault sources!
                        if (!isIncognito
                                && (privateVaultUris.contains(path) || PrivateMode.isPrivateVaultSource(ctx, path))) {
                            continue;
                        }
                        if (processedPaths.add(path)) {
                            Uri uri = path.startsWith("/") ? Uri.fromFile(new File(path)) : Uri.parse(path);
                            sourcesToScan.add(uri);
                        }
                    }
                }
            }
        } catch (Throwable t) {
            log.warn("Rescan: Failed querying ShortcutDbAdapter", t);
        } finally {
            if (cursor != null)
                cursor.close();
        }

        // 2. Collect any bookmarks / static shortcuts from ShortcutDb.STATIC
        try {
            List<ShortcutDb.Shortcut> staticShortcuts = ShortcutDb.STATIC.getAllShortcuts(ctx);
            if (staticShortcuts != null) {
                for (ShortcutDb.Shortcut sc : staticShortcuts) {
                    if (sc.uri != null && !sc.uri.isEmpty()) {
                        if (!isIncognito && (privateVaultUris.contains(sc.uri)
                                || PrivateMode.isPrivateVaultSource(ctx, sc.uri))) {
                            continue;
                        }
                        if (processedPaths.add(sc.uri)) {
                            Uri uri = sc.uri.startsWith("/") ? Uri.fromFile(new File(sc.uri)) : Uri.parse(sc.uri);
                            sourcesToScan.add(uri);
                        }
                    }
                }
            }
        } catch (Throwable t) {
            log.warn("Rescan: Failed querying ShortcutDb.STATIC", t);
        }

        // 3. Scan all configured sources directly via NetworkScanner
        for (Uri uri : sourcesToScan) {
            try {
                String scheme = uri.getScheme();
                if ("upnp".equalsIgnoreCase(scheme)) {
                    UpnpServiceManager.startServiceIfNeeded(ctx);
                } else if ("ftp".equalsIgnoreCase(scheme) || "ftps".equalsIgnoreCase(scheme)) {
                    Session.getInstance().removeFTPClient(uri);
                } else if ("sftp".equalsIgnoreCase(scheme)) {
                    SFTPSession.getInstance().removeSession(uri);
                }
                NetworkScanner.scanVideos(ctx, uri);
                Intent directScan = new Intent(ArchosMediaIntent.ACTION_VIDEO_SCANNER_SCAN_FILE, uri);
                directScan.setPackage(ctx.getPackageName());
                com.archos.mediaprovider.video.NetworkScannerServiceVideo.startIfHandles(ctx, directScan);
                log.info("Rescan: Triggered scanVideos for source: {}", uri);
            } catch (Throwable t) {
                log.warn("Rescan: Failed scanning source {}", uri, t);
            }
        }

        // 4. Also trigger NetworkAutoRefresh broadcast for background network sync
        try {
            NetworkAutoRefresh.forceRescan(getActivity() != null ? getActivity() : ctx);
        } catch (Throwable t) {
            log.warn("Rescan: Failed NetworkAutoRefresh.forceRescan", t);
        }

        // 5. Trigger AutoScrapeService to scrape unscraped videos
        try {
            Intent scrapeIntent = new Intent(AutoScrapeService.RESCAN_EVERYTHING, null, ctx, AutoScrapeService.class);
            scrapeIntent.putExtra(AutoScrapeService.RESCAN_EVERYTHING, false);
            scrapeIntent.putExtra(AutoScrapeService.RESCAN_ONLY_DESC_NOT_FOUND, true);
            ctx.startService(scrapeIntent);
        } catch (Throwable t) {
            log.warn("Failed to start AutoScrapeService", t);
        }

        // 5.1 Also trigger FirebaseSyncManager to check Firebase /catalog first for any
        // unscraped media
        try {
            com.archos.mediacenter.video.sync.FirebaseSyncManager.getInstance(ctx).scanAndScrapeAllConfiguredServers();
        } catch (Throwable t) {
            log.warn("Rescan: Failed scanAndScrapeAllConfiguredServers", t);
        }

        // 6. Refresh local loaders
        restartAllLoaders();

        // 7. Toast feedback
        int count = sourcesToScan.size();
        String toastText;
        if (count > 0) {
            toastText = "Rescanning " + count + " source" + (count > 1 ? "s" : "") + "...";
        } else {
            toastText = "No sources configured yet.";
        }
        Toast.makeText(ctx, toastText, Toast.LENGTH_SHORT).show();
    }

    private Runnable mScanStatusCheckRunnable;

    private void startTopBarLoading() {
        if (mTopRightCapsule instanceof LiquidGlassLinearLayout) {
            ((LiquidGlassLinearLayout) mTopRightCapsule).startLoading();
        }

        final long startTime = System.currentTimeMillis();
        final long minDisplayDurationMs = 3800; // Keep glowing for at least 3.8s so user sees the rotating light

        if (mScanStatusCheckRunnable != null && getView() != null) {
            getView().removeCallbacks(mScanStatusCheckRunnable);
        }

        mScanStatusCheckRunnable = new Runnable() {
            @Override
            public void run() {
                if (!isAdded() || getActivity() == null || getView() == null) {
                    stopTopBarLoading();
                    return;
                }

                long elapsed = System.currentTimeMillis() - startTime;
                boolean stillActive = ActiveOperationMonitor.isOperationActive();

                if (stillActive || elapsed < minDisplayDurationMs) {
                    getView().postDelayed(this, 500);
                } else {
                    stopTopBarLoading();
                }
            }
        };

        if (getView() != null) {
            getView().postDelayed(mScanStatusCheckRunnable, 500);
        }
    }

    private void stopTopBarLoading() {
        if (mTopRightCapsule instanceof LiquidGlassLinearLayout) {
            ((LiquidGlassLinearLayout) mTopRightCapsule).stopLoading();
        }
        if (mScanStatusCheckRunnable != null && getView() != null) {
            getView().removeCallbacks(mScanStatusCheckRunnable);
            mScanStatusCheckRunnable = null;
        }
    }

    private void initLoaders() {
        LoaderManager lm = LoaderManager.getInstance(this);
        lm.initLoader(LOADER_RECENTLY_ADDED, null, this);
        lm.initLoader(LOADER_MOVIES, null, this);
        lm.initLoader(LOADER_TV_SHOWS, null, this);
        lm.initLoader(LOADER_GENRES, null, this);
        lm.initLoader(LOADER_UNWATCHED, null, this);
        lm.initLoader(LOADER_TOP_RATED, null, this);
        lm.initLoader(LOADER_ANIME, null, this);
    }

    @Override
    public void onResume() {
        super.onResume();
        if (getActivity() instanceof MainActivity ma) {
            ma.updateToolbarAndDock();
        }
        applyTheme(getView());
        updateProfileName();
        refreshLibraryStatsFromFirestore();
        mCarouselHandler.removeCallbacks(mCarouselRunnable);
        mCarouselHandler.postDelayed(mCarouselRunnable, 8000);

        if (ActiveOperationMonitor.isOperationActive()) {
            startTopBarLoading();
        }

        if (mMediaDbObserver == null && getContext() != null) {
            mMediaDbObserver = new ContentObserver(mDbObserverHandler) {
                @Override
                public void onChange(boolean selfChange, Uri uri) {
                    mDbObserverHandler.removeCallbacks(mReloadLoadersRunnable);
                    mDbObserverHandler.postDelayed(mReloadLoadersRunnable, 1000);
                }
            };
            try {
                getContext().getContentResolver().registerContentObserver(
                        VideoStore.Video.Media.EXTERNAL_CONTENT_URI, true, mMediaDbObserver);
                getContext().getContentResolver().registerContentObserver(
                        ScraperStore.ALL_CONTENT_URI, true, mMediaDbObserver);
            } catch (Throwable t) {
                log.warn("Failed to register media content observer", t);
            }
        }
        // Always refresh loaders on resume to catch any background scan changes
        restartAllLoaders();
        if (getContext() != null) {
            FirebaseSyncManager.getInstance(getContext()).registerCurrentlyWatchingListener(this);
        }
        listenForNotifications();
    }

    private void listenForNotifications() {
        if (mNotificationReg != null) {
            mNotificationReg.remove();
            mNotificationReg = null;
        }
        if (mNotificationReg2 != null) {
            mNotificationReg2.remove();
            mNotificationReg2 = null;
        }
        Context ctx = getContext();
        if (ctx == null)
            return;
        FirebaseUser user = FirebaseSyncManager.getInstance(ctx).getRealCurrentUser();
        if (user == null) {
            if (mTopBtnNotificationBadge != null)
                mTopBtnNotificationBadge.setVisibility(View.GONE);
            return;
        }
        final boolean[] hasUnread1 = new boolean[] { false };
        final boolean[] hasUnread2 = new boolean[] { false };
        Runnable updateBadge = () -> {
            if (mTopBtnNotificationBadge != null) {
                mTopBtnNotificationBadge.setVisibility((hasUnread1[0] || hasUnread2[0]) ? View.VISIBLE : View.GONE);
            }
        };

        final String userEmail = user.getEmail() != null ? user.getEmail().toLowerCase().trim() : "";
        try {
            mNotificationReg = FirebaseFirestore.getInstance().collection("invitations")
                    .whereEqualTo("toEmail", userEmail)
                    .whereEqualTo("status", "PENDING")
                    .addSnapshotListener((snap, e) -> {
                        hasUnread1[0] = (snap != null && !snap.isEmpty());
                        updateBadge.run();
                    });
            mNotificationReg2 = FirebaseFirestore.getInstance().collection("users")
                    .document(user.getUid())
                    .collection("invitations")
                    .whereEqualTo("status", "PENDING")
                    .addSnapshotListener((snap, e) -> {
                        hasUnread2[0] = (snap != null && !snap.isEmpty());
                        updateBadge.run();
                    });
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void onPause() {
        super.onPause();
        stopTopBarLoading();
        mCarouselHandler.removeCallbacks(mCarouselRunnable);
        if (mMediaDbObserver != null && getContext() != null) {
            try {
                getContext().getContentResolver().unregisterContentObserver(mMediaDbObserver);
            } catch (Throwable t) {
                log.warn("Failed to unregister media content observer", t);
            }
            mMediaDbObserver = null;
        }
        mDbObserverHandler.removeCallbacks(mReloadLoadersRunnable);
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        stopTopBarLoading();
        if (mProfileChangeListener != null && getContext() != null) {
            com.archos.mediacenter.video.profile.LucentProfileManager.getInstance(getContext()).removeListener(mProfileChangeListener);
            mProfileChangeListener = null;
        }
        if (mNotificationReg != null) {
            mNotificationReg.remove();
            mNotificationReg = null;
        }
        if (mNotificationReg2 != null) {
            mNotificationReg2.remove();
            mNotificationReg2 = null;
        }
        if (getContext() != null) {
            FirebaseSyncManager.getInstance(getContext()).unregisterCurrentlyWatchingListener(this);
        }
    }

    @Override
    public void onCurrentlyWatchingChanged(List<CurrentlyWatchingItem> items) {
        if (!isAdded() || getActivity() == null) return;
        requireActivity().runOnUiThread(() -> {
            mResumeList.clear();
            Context ctx = getContext();
            if (ctx != null && items != null) {
                for (CurrentlyWatchingItem item : items) {
                    Video v = convertCurrentlyWatchingToVideo(ctx, item);
                    if (v != null) {
                        mResumeList.add(v);
                    }
                }
            }
            if (mResumeAdapter != null) {
                mResumeAdapter.notifyDataSetChanged();
            }
            if (mSectionResume != null) {
                boolean visible = LucentWidgetManager.isWidgetVisible(getContext(), LucentWidgetManager.ID_RESUME);
                mSectionResume.setVisibility((visible && !mResumeList.isEmpty()) ? View.VISIBLE : View.GONE);
            }
        });
    }

    private Video convertCurrentlyWatchingToVideo(Context context, CurrentlyWatchingItem item) {
        if (context == null || item == null) return null;
        ContentResolver cr = context.getContentResolver();
        Uri uri = VideoStore.Video.Media.EXTERNAL_CONTENT_URI;
        String selection = null;
        String[] selectionArgs = null;

        if (item.videoId > 0) {
            selection = VideoStore.Video.VideoColumns._ID + " = ?";
            selectionArgs = new String[] { String.valueOf(item.videoId) };
        } else if (item.videoUri != null && !item.videoUri.isEmpty()) {
            selection = VideoStore.MediaColumns.DATA + " = ?";
            selectionArgs = new String[] { item.videoUri };
        } else if (item.movieOnlineId > 0) {
            selection = VideoStore.Video.VideoColumns.SCRAPER_M_ONLINE_ID + " = ?";
            selectionArgs = new String[] { String.valueOf(item.movieOnlineId) };
        } else if (item.showOnlineId > 0 && item.season > 0 && item.episode > 0) {
            selection = VideoStore.Video.VideoColumns.SCRAPER_S_ONLINE_ID + " = ? AND "
                    + VideoStore.Video.VideoColumns.SCRAPER_E_SEASON + " = ? AND "
                    + VideoStore.Video.VideoColumns.SCRAPER_E_EPISODE + " = ?";
            selectionArgs = new String[] { String.valueOf(item.showOnlineId), String.valueOf(item.season), String.valueOf(item.episode) };
        }

        if (selection != null) {
            try (Cursor c = cr.query(uri, VideoLoader.mProjection, selection, selectionArgs, null)) {
                if (c != null && c.moveToFirst()) {
                    VideoCursorMapper mapper = new VideoCursorMapper();
                    mapper.publicBindColumns(c);
                    Video v = (Video) mapper.bind(c);
                    if (v != null) {
                        v.setResumeMs(item.bookmark);
                        if (item.duration > 0) v.setDuration(item.duration);
                        return v;
                    }
                }
            } catch (Throwable t) {
                log.warn("Failed to resolve local video for CW item: {}", item.title, t);
            }
        }

        String resolvedPoster = LucentArtworkCache.resolveArtworkUrl(item.posterUrl, "w500");
        Uri posterUri = resolvedPoster != null ? Uri.parse(resolvedPoster) : null;
        long fallbackId = 1000000000L + Math.abs((long) (item.videoUri != null ? item.videoUri.hashCode() : (item.title != null ? item.title.hashCode() : 1)));
        if ("episode".equals(item.mediaType) || item.showOnlineId > 0) {
            return new Episode(fallbackId, fallbackId, item.season, item.episode, item.episodeName != null ? item.episodeName : item.title,
                    0, 0f, null, null, item.title != null ? item.title : "TV Show",
                    item.videoUri, posterUri, posterUri, item.duration, item.bookmark,
                    0, 0, false, true, false, false, item.showOnlineId, item.lastTimePlayed,
                    0, 0, null, null, null, null, -1, 1, 0);
        } else if ("movie".equals(item.mediaType) || item.movieOnlineId > 0) {
            return new Movie(fallbackId, item.videoUri, item.title != null ? item.title : "Movie",
                    item.movieOnlineId, null, 0, 0f, null, posterUri, item.duration, item.bookmark,
                    0, 0, false, true, false, false, item.movieOnlineId, item.lastTimePlayed,
                    0, 0, null, null, null, null, -1, 1, 0, 0);
        } else {
            return new Video(fallbackId, item.videoUri, item.title != null ? item.title : "Video", posterUri, item.duration, item.bookmark,
                    0, 0, false, true, false, false, item.lastTimePlayed, 0);
        }
    }

    @NonNull
    @Override
    public Loader<Cursor> onCreateLoader(int id, @Nullable Bundle args) {
        Context context = requireContext();
        return switch (id) {
            case LOADER_WATCHING -> new WatchingUpNextLoader(context);
            case LOADER_RECENTLY_ADDED -> new LastAddedLoader(context, mRecentlyAddedLimit, false);
            case LOADER_MOVIES ->
                new MoviesLoader(context, false, false, 0);
            case LOADER_TV_SHOWS -> new AllTvshowsLoader(context);
            case LOADER_GENRES -> new MoviesByGenreLoader(context).getV4CursorLoader(false, false);
            case LOADER_UNWATCHED -> new MoviesLoader(context, MoviesLoader.DEFAULT_SORT, false, true, false, 0);
            case LOADER_TOP_RATED -> new MoviesLoader(context,
                    VideoStore.Video.VideoColumns.SCRAPER_RATING + " DESC LIMIT 50", true, true, false, 0);
            case LOADER_ANIME -> new AnimesNShowsLoader(context);
            default -> throw new IllegalArgumentException("Unknown loader id: " + id);
        };
    }

    @Override
    public void onLoadFinished(@NonNull Loader<Cursor> loader, Cursor data) {
        if (!isAdded())
            return;

        switch (loader.getId()) {
            case LOADER_WATCHING -> {
                // Currently Watching is loaded and managed directly from Firebase via onCurrentlyWatchingChanged
            }
            case LOADER_RECENTLY_ADDED -> {
                mLastAddedCursor = data;
                processRecentlyAddedCursor(data);
            }
            case LOADER_MOVIES -> {
                mRawMoviesList.clear();
                mMoviesList.clear();
                if (data != null && data.moveToFirst()) {
                    VideoCursorMapper mapper = new VideoCursorMapper();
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
                    int collPosterUrlCol = data
                            .getColumnIndex(VideoStore.Video.VideoColumns.SCRAPER_C_POSTER_LARGE_URL);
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
                        Video v = (Video) mapper.bind(data);
                        if (v != null) {
                            mRawMoviesList.add(v);
                        }

                        if (groupCollections && collIdCol >= 0) {
                            long collId = !data.isNull(collIdCol) ? data.getLong(collIdCol) : -1L;
                            int count = localCollCounts.getOrDefault(collId, 0);

                            // Only group into collection if 2 or more movies are present in library
                            if (collId > 0 && count > 1) {
                                String cName = collNameCol >= 0 ? data.getString(collNameCol) : null;
                                if (cName != null && !cName.trim().isEmpty()) {
                                    if (seenCollections.add(collId)) {
                                        String officialPoster = getContext() != null
                                                ? LucentArtworkCache.getCollectionThumbnail(getContext(), collId)
                                                : null;
                                        Uri pUri = (officialPoster != null && !officialPoster.isEmpty())
                                                ? Uri.parse(officialPoster)
                                                : null;
                                        if (pUri == null) {
                                            String cPoster = collPosterCol >= 0 ? data.getString(collPosterCol) : null;
                                            String cPosterUrl = collPosterUrlCol >= 0 ? data.getString(collPosterUrlCol)
                                                    : null;
                                            pUri = VideoCursorMapper.resolvePosterUri(cPoster, cPosterUrl);
                                        }
                                        if (pUri == null && v != null) {
                                            pUri = v.getPosterUri();
                                        }
                                        String cDesc = collDescCol >= 0 ? data.getString(collDescCol) : null;
                                        int watchedCount = localCollWatchedCounts.getOrDefault(collId, 0);
                                        Collection coll = new Collection(collId, cName, pUri, null, count, count, watchedCount,
                                                (count > 0 && watchedCount >= count), false, cDesc, 0);
                                        mMoviesList.add(coll);
                                    }
                                    continue;
                                }
                            }
                        }

                        if (v != null) {
                            mMoviesList.add(v);
                        }
                    } while (data.moveToNext());
                }
                mHasLoadedMovies = true;
                mMoviesAdapter.notifyDataSetChanged();
                if (mSectionMovies != null) {
                    boolean v = LucentWidgetManager.isWidgetVisible(getContext(), LucentWidgetManager.ID_MOVIES);
                    mSectionMovies.setVisibility((v && !mMoviesList.isEmpty()) ? View.VISIBLE : View.GONE);
                }
                if (mHasLoadedTvShows) {
                    refreshCustomWidgetShelves();
                }
                populateGenresFromLibrary();
                if (mGenresAdapter != null)
                    mGenresAdapter.notifyDataSetChanged();
                if (mSectionGenres != null) {
                    boolean v = LucentWidgetManager.isWidgetVisible(getContext(), LucentWidgetManager.ID_GENRES);
                    mSectionGenres.setVisibility((v && !mGenresList.isEmpty()) ? View.VISIBLE : View.GONE);
                }
                if (mHasLoadedTvShows) {
                    updateHeroCandidates();
                }
            }
            case LOADER_TV_SHOWS -> {
                mTvshowsList.clear();
                if (data != null && data.moveToFirst()) {
                    TvshowCursorMapper mapper = new TvshowCursorMapper();
                    mapper.bindColumns(data);
                    do {
                        Tvshow s = (Tvshow) mapper.bind(data);
                        if (s != null) {
                            mTvshowsList.add(s);
                            if (s.getPosterUri() == null && s.getOnlineId() > 0) {
                                com.archos.mediacenter.video.sync.FirebaseSyncManager fsm = com.archos.mediacenter.video.sync.FirebaseSyncManager.getInstance();
                                if (fsm != null) {
                                    fsm.hydrateShowMetadata(s.getOnlineId());
                                }
                            }
                        }
                    } while (data.moveToNext());
                }
                mHasLoadedTvShows = true;
                mTvshowsAdapter.notifyDataSetChanged();
                if (mSectionTvshows != null) {
                    boolean v = LucentWidgetManager.isWidgetVisible(getContext(), LucentWidgetManager.ID_TVSHOWS);
                    mSectionTvshows.setVisibility((v && !mTvshowsList.isEmpty()) ? View.VISIBLE : View.GONE);
                }
                if (mHasLoadedMovies) {
                    refreshCustomWidgetShelves();
                }
                // If recently added cursor is cached, re-process with populated TV shows list
                if (mLastAddedCursor != null) {
                    processRecentlyAddedCursor(mLastAddedCursor);
                }
                populateGenresFromLibrary();
                if (mGenresAdapter != null)
                    mGenresAdapter.notifyDataSetChanged();
                if (mSectionGenres != null) {
                    boolean v = LucentWidgetManager.isWidgetVisible(getContext(), LucentWidgetManager.ID_GENRES);
                    mSectionGenres.setVisibility((v && !mGenresList.isEmpty()) ? View.VISIBLE : View.GONE);
                }
                refreshUnwatchedAndTopRatedShows();
                if (mHasLoadedMovies) {
                    updateHeroCandidates();
                }
            }
            case LOADER_GENRES -> {
                mGenresList.clear();
                if (data != null && data.moveToFirst()) {
                    int colId = data.getColumnIndex(MoviesByGenreLoader.COLUMN_SUBSET_ID);
                    int colName = data.getColumnIndex(MoviesByGenreLoader.COLUMN_SUBSET_NAME);
                    int colList = data.getColumnIndex("list");
                    int colPo = data.getColumnIndex(MoviesByGenreLoader.COLUMN_LIST_OF_POSTER_FILES);
                    int colBd = data.getColumnIndex("bd_file_list");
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
                        int movieCount = colMovie >= 0 ? data.getInt(colMovie) : 0;
                        int showCount = colShow >= 0 ? data.getInt(colShow) : 0;

                        String firstBd = null;
                        if (bd != null && !bd.isEmpty()) {
                            String[] parts = bd.split(",");
                            if (parts.length > 0)
                                firstBd = parts[0].trim();
                        }
                        String firstPo = null;
                        if (po != null && !po.isEmpty()) {
                            String[] parts = po.split(",");
                            if (parts.length > 0)
                                firstPo = parts[0].trim();
                        }
                        mGenresList.add(new GenreItem(gid, name, list, firstPo, firstBd, movieCount, showCount));
                    } while (data.moveToNext());
                }
                populateGenresFromLibrary();
                if (mGenresAdapter != null)
                    mGenresAdapter.notifyDataSetChanged();
                if (mSectionGenres != null) {
                    boolean v = LucentWidgetManager.isWidgetVisible(getContext(), LucentWidgetManager.ID_GENRES);
                    mSectionGenres.setVisibility((v && !mGenresList.isEmpty()) ? View.VISIBLE : View.GONE);
                }
            }
            case LOADER_UNWATCHED -> {
                mUnwatchedList.clear();
                if (data != null && data.moveToFirst()) {
                    VideoCursorMapper mapper = new VideoCursorMapper();
                    mapper.publicBindColumns(data);
                    do {
                        Video v = (Video) mapper.bind(data);
                        if (v != null) {
                            mUnwatchedList.add(v);
                        }
                    } while (data.moveToNext());
                }
                for (Tvshow s : mTvshowsList) {
                    if (s != null && !s.isWatched() && !mUnwatchedList.contains(s)) {
                        mUnwatchedList.add(s);
                    }
                }
                if (mUnwatchedAdapter != null)
                    mUnwatchedAdapter.notifyDataSetChanged();
                if (mSectionUnwatched != null) {
                    boolean v = LucentWidgetManager.isWidgetVisible(getContext(), LucentWidgetManager.ID_UNWATCHED);
                    mSectionUnwatched.setVisibility((v && !mUnwatchedList.isEmpty()) ? View.VISIBLE : View.GONE);
                }
            }
            case LOADER_TOP_RATED -> {
                mTopRatedList.clear();
                Set<String> seenTopRatedKeys = new HashSet<>();
                Set<String> seenTopRatedTitles = new HashSet<>();
                if (data != null && data.moveToFirst()) {
                    VideoCursorMapper mapper = new VideoCursorMapper();
                    mapper.publicBindColumns(data);
                    do {
                        Video v = (Video) mapper.bind(data);
                        if (v != null && (v.isMovie() || v instanceof Movie)) {
                            String t = v.getName() != null ? v.getName().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "") : "";
                            if (seenTopRatedKeys.add(getMediaUniqueKey(v)) && (t.isEmpty() || seenTopRatedTitles.add(t))) {
                                mTopRatedList.add(v);
                            }
                        }
                    } while (data.moveToNext());
                }
                for (Tvshow s : mTvshowsList) {
                    if (s != null && s.getRating() > 0) {
                        String t = s.getName() != null ? s.getName().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "") : "";
                        if (seenTopRatedKeys.add(getMediaUniqueKey(s)) && (t.isEmpty() || seenTopRatedTitles.add(t))) {
                            mTopRatedList.add(s);
                        }
                    }
                }
                mTopRatedList.sort((a, b) -> {
                    float rA = (a instanceof Movie) ? ((Movie) a).getRating()
                            : (a instanceof Tvshow ? ((Tvshow) a).getRating() : 0f);
                    float rB = (b instanceof Movie) ? ((Movie) b).getRating()
                            : (b instanceof Tvshow ? ((Tvshow) b).getRating() : 0f);
                    return Float.compare(rB, rA);
                });
                if (mTopRatedAdapter != null)
                    mTopRatedAdapter.notifyDataSetChanged();
                if (mSectionTopRated != null) {
                    boolean v = LucentWidgetManager.isWidgetVisible(getContext(), LucentWidgetManager.ID_TOP_RATED);
                    mSectionTopRated.setVisibility((v && !mTopRatedList.isEmpty()) ? View.VISIBLE : View.GONE);
                }
                updateHeroCandidates();
            }
            case LOADER_ANIME -> {
                mAnimeList.clear();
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
                    int collPosterUrlCol = data
                            .getColumnIndex(VideoStore.Video.VideoColumns.SCRAPER_C_POSTER_LARGE_URL);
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

                            // Only group into collection if 2 or more anime movies are present in library
                            if (collId > 0 && count > 1) {
                                String cName = collNameCol >= 0 ? data.getString(collNameCol) : null;
                                if (cName != null && !cName.trim().isEmpty()) {
                                    if (seenCollections.add(collId)) {
                                        String officialPoster = getContext() != null
                                                ? LucentArtworkCache.getCollectionThumbnail(getContext(), collId)
                                                : null;
                                        Uri pUri = (officialPoster != null && !officialPoster.isEmpty())
                                                ? Uri.parse(officialPoster)
                                                : null;
                                        if (pUri == null) {
                                            String cPoster = collPosterCol >= 0 ? data.getString(collPosterCol) : null;
                                            String cPosterUrl = collPosterUrlCol >= 0 ? data.getString(collPosterUrlCol)
                                                    : null;
                                            pUri = VideoCursorMapper.resolvePosterUri(cPoster, cPosterUrl);
                                        }
                                        if (pUri == null) {
                                            Object boundObj = mapper.publicBind(data);
                                            if (boundObj instanceof Video v) {
                                                pUri = v.getPosterUri();
                                            }
                                        }
                                        String cDesc = collDescCol >= 0 ? data.getString(collDescCol) : null;
                                        int watchedCount = localCollWatchedCounts.getOrDefault(collId, 0);
                                        Collection coll = new Collection(collId, cName, pUri, null, count, count, watchedCount,
                                                (count > 0 && watchedCount >= count), false, cDesc, 0);
                                        mAnimeList.add(coll);
                                    }
                                    continue;
                                }
                            }
                        }

                        Object obj = mapper.publicBind(data);
                        if (obj != null) {
                            mAnimeList.add(obj);
                        }
                    } while (data.moveToNext());
                }
                if (mAnimeAdapter != null)
                    mAnimeAdapter.notifyDataSetChanged();
                if (mSectionAnime != null) {
                    boolean v = LucentWidgetManager.isWidgetVisible(getContext(), LucentWidgetManager.ID_ANIME);
                    mSectionAnime.setVisibility((v && !mAnimeList.isEmpty()) ? View.VISIBLE : View.GONE);
                }
                if (mHasLoadedMovies && mHasLoadedTvShows) {
                    refreshCustomWidgetShelves();
                }
            }
        }
    }

    /**
     * Groups episodes into collective TV shows in Recently Added row.
     */
    private void processRecentlyAddedCursor(Cursor data) {
        mRecentlyAddedList.clear();
        if (data != null && data.moveToFirst()) {
            VideoCursorMapper mapper = new VideoCursorMapper();
            mapper.publicBindColumns(data);

            Set<String> seenShowKeys = new HashSet<>();
            Map<String, Tvshow> showMap = new HashMap<>();
            for (Tvshow s : mTvshowsList) {
                if (s.getOnlineId() > 0) {
                    showMap.put("oid_" + s.getOnlineId(), s);
                }
                if (s.getTvshowId() > 0) {
                    showMap.put("sid_" + s.getTvshowId(), s);
                }
                if (s.getName() != null) {
                    showMap.putIfAbsent("name_" + s.getName().toLowerCase(Locale.ROOT).trim(), s);
                }
            }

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

                    if (v instanceof Episode) {
                        Episode ep = (Episode) v;
                        String showName = ep.getShowName();
                        if (showName != null && !showName.trim().isEmpty()) {
                            int sIdIdx = data.getColumnIndex(VideoStore.Video.VideoColumns.SCRAPER_SHOW_ID);
                            long showScraperId = (sIdIdx >= 0 && !data.isNull(sIdIdx)) ? data.getLong(sIdIdx) : -1L;
                            long onlineId = ep.getOnlineId();
                            String key = getShowMatchKey(onlineId, showScraperId, showName);
                            if (seenShowKeys.add(key)) {
                                Tvshow matched = findMatchedShow(showMap, onlineId, showScraperId, showName);
                                if (matched != null) {
                                    mRecentlyAddedList.add(matched);
                                    if (matched.getPosterUri() == null && matched.getOnlineId() > 0) {
                                        com.archos.mediacenter.video.sync.FirebaseSyncManager fsm = com.archos.mediacenter.video.sync.FirebaseSyncManager.getInstance();
                                        if (fsm != null) {
                                            fsm.hydrateShowMetadata(matched.getOnlineId());
                                        }
                                    }
                                } else {
                                    Uri pUri = ep.getPosterUri();
                                    if (pUri == null && onlineId > 0 && getContext() != null) {
                                        String hero = LucentArtworkCache.getHeroUrl(getContext(), "tv", onlineId, true);
                                        if (hero != null && !hero.isEmpty()) {
                                            pUri = Uri.parse(hero);
                                        }
                                    }
                                    int detectedSeasons = 1;
                                    if (onlineId > 0 && getContext() != null) {
                                        try (Cursor sc = getContext().getContentResolver().query(
                                                VideoStore.Video.Media.EXTERNAL_CONTENT_URI,
                                                new String[] { "COUNT(DISTINCT " + VideoStore.Video.VideoColumns.SCRAPER_E_SEASON + ")" },
                                                VideoStore.Video.VideoColumns.SCRAPER_S_ONLINE_ID + " = ?",
                                                new String[] { String.valueOf(onlineId) }, null)) {
                                            if (sc != null && sc.moveToFirst()) {
                                                int c = sc.getInt(0);
                                                if (c > 0) detectedSeasons = c;
                                            }
                                        } catch (Throwable ignored) {}
                                    }
                                    Tvshow collective = new Tvshow(
                                            showScraperId > 0 ? showScraperId : ep.getId(),
                                            showName,
                                            pUri,
                                            null,
                                            detectedSeasons, 1, ep.isWatched() ? 1 : 0,
                                            false, false, null, null, null, -1, -1, "", 0,
                                            onlineId,
                                            ep.getFilePath());
                                    mRecentlyAddedList.add(collective);
                                    if (onlineId > 0 && pUri == null) {
                                        com.archos.mediacenter.video.sync.FirebaseSyncManager fsm = com.archos.mediacenter.video.sync.FirebaseSyncManager.getInstance();
                                        if (fsm != null) {
                                            fsm.hydrateShowMetadata(onlineId);
                                        }
                                    }
                                }
                            }
                        } else {
                            mRecentlyAddedList.add(v);
                        }
                    } else {
                        mRecentlyAddedList.add(v);
                    }
                } catch (Throwable t) {
                    log.warn("Error binding recently added item", t);
                }
            } while (data.moveToNext());
        }
        mRecentlyAddedAdapter.notifyDataSetChanged();
        if (mSectionRecentlyAdded != null) {
            boolean v = LucentWidgetManager.isWidgetVisible(getContext(), LucentWidgetManager.ID_RECENTLY_ADDED);
            mSectionRecentlyAdded.setVisibility((v && !mRecentlyAddedList.isEmpty()) ? View.VISIBLE : View.GONE);
        }
        updateHeroCandidates();
    }

    public static String getShowMatchKey(long onlineId, long showId, String name) {
        if (onlineId > 0) {
            return "oid_" + onlineId;
        }
        if (showId > 0) {
            return "sid_" + showId;
        }
        return "name_" + (name != null ? name.toLowerCase(Locale.ROOT).trim() : "");
    }

    public static Tvshow findMatchedShow(Map<String, Tvshow> showMap, long onlineId, long showId, String name) {
        if (showMap == null || showMap.isEmpty()) {
            return null;
        }
        if (onlineId > 0) {
            Tvshow byOid = showMap.get("oid_" + onlineId);
            if (byOid != null) {
                return byOid;
            }
        }
        if (showId > 0) {
            Tvshow bySid = showMap.get("sid_" + showId);
            if (bySid != null) {
                return bySid;
            }
        }
        if (name != null && onlineId <= 0 && showId <= 0) {
            return showMap.get("name_" + name.toLowerCase(Locale.ROOT).trim());
        }
        return null;
    }

    public static String getMediaUniqueKey(Object obj) {
        if (obj == null) return "";
        if (obj instanceof Video v) {
            if (v.isMovie() && v.getName() != null && !v.getName().trim().isEmpty()) {
                return "movie_" + v.getName().trim().toLowerCase(Locale.ROOT);
            }
            long onlineId = v.getOnlineId();
            if (onlineId > 0) return (v.isMovie() ? "movie_id_" : "show_id_") + onlineId;
            return "video_" + v.getId();
        } else if (obj instanceof Tvshow s) {
            long onlineId = s.getOnlineId();
            if (onlineId > 0) return "show_id_" + onlineId;
            if (s.getTvshowId() > 0) return "tvshow_" + s.getTvshowId();
            if (s.getName() != null && !s.getName().trim().isEmpty()) {
                return "show_" + s.getName().trim().toLowerCase(Locale.ROOT);
            }
            return "tvshow_" + s.getId();
        } else if (obj instanceof Collection c) {
            return "coll_" + c.getCollectionId();
        }
        return String.valueOf(obj);
    }

    private void refreshUnwatchedAndTopRatedShows() {
        if (!isAdded() || getContext() == null)
            return;
        boolean unwatchedChanged = false;
        Set<String> unwatchedKeys = new HashSet<>();
        for (Object obj : mUnwatchedList) {
            unwatchedKeys.add(getMediaUniqueKey(obj));
        }
        for (Tvshow s : mTvshowsList) {
            if (s != null && !s.isWatched() && unwatchedKeys.add(getMediaUniqueKey(s))) {
                mUnwatchedList.add(s);
                unwatchedChanged = true;
            }
        }
        if (unwatchedChanged && mUnwatchedAdapter != null) {
            mUnwatchedAdapter.notifyDataSetChanged();
            if (mSectionUnwatched != null) {
                boolean v = LucentWidgetManager.isWidgetVisible(getContext(), LucentWidgetManager.ID_UNWATCHED);
                mSectionUnwatched.setVisibility((v && !mUnwatchedList.isEmpty()) ? View.VISIBLE : View.GONE);
            }
        }

        boolean topRatedChanged = false;
        Set<String> topRatedKeys = new HashSet<>();
        Set<String> topRatedTitles = new HashSet<>();
        for (Object obj : mTopRatedList) {
            topRatedKeys.add(getMediaUniqueKey(obj));
            String title = (obj instanceof Base) ? ((Base) obj).getName() : "";
            if (title != null && !title.isEmpty()) {
                topRatedTitles.add(title.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", ""));
            }
        }
        for (Tvshow s : mTvshowsList) {
            if (s != null && s.getRating() > 0) {
                String t = s.getName() != null ? s.getName().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "") : "";
                if (topRatedKeys.add(getMediaUniqueKey(s)) && (t.isEmpty() || topRatedTitles.add(t))) {
                    mTopRatedList.add(s);
                    topRatedChanged = true;
                }
            }
        }
        if (topRatedChanged) {
            mTopRatedList.sort((a, b) -> {
                float rA = (a instanceof Movie) ? ((Movie) a).getRating()
                        : (a instanceof Tvshow ? ((Tvshow) a).getRating() : 0f);
                float rB = (b instanceof Movie) ? ((Movie) b).getRating()
                        : (b instanceof Tvshow ? ((Tvshow) b).getRating() : 0f);
                return Float.compare(rB, rA);
            });
            if (mTopRatedAdapter != null) {
                mTopRatedAdapter.notifyDataSetChanged();
            }
            if (mSectionTopRated != null) {
                boolean v = LucentWidgetManager.isWidgetVisible(getContext(), LucentWidgetManager.ID_TOP_RATED);
                mSectionTopRated.setVisibility((v && !mTopRatedList.isEmpty()) ? View.VISIBLE : View.GONE);
            }
        }
    }

    private final java.util.Map<String, String> mGenreBackdropCache = new java.util.HashMap<>();

    private void populateGenresFromLibrary() {
        java.util.Map<String, String[]> genreMediaMap = new java.util.LinkedHashMap<>(); // name -> [poster, backdrop]

        // 1. Process movies first
        if (mRawMoviesList != null) {
            for (Video v : mRawMoviesList) {
                if (v == null)
                    continue;
                String genres = v.getGenres();
                if (genres == null || genres.trim().isEmpty())
                    continue;
                String poster = v.getPosterUri() != null ? v.getPosterUri().toString() : null;
                String backdrop = v.getBackdropUri() != null ? v.getBackdropUri().toString() : poster;
                String[] parts = genres.split("[,/]");
                for (String p : parts) {
                    String gName = p.trim();
                    if (gName.isEmpty())
                        continue;
                    if (!genreMediaMap.containsKey(gName)) {
                        genreMediaMap.put(gName, new String[] { poster, backdrop });
                    }
                }
            }
        }

        // 2. Process TV shows
        if (mTvshowsList != null) {
            for (Tvshow s : mTvshowsList) {
                if (s == null)
                    continue;
                String genres = s.getGenres();
                if (genres == null || genres.trim().isEmpty())
                    continue;
                String poster = s.getPosterUri() != null ? s.getPosterUri().toString() : null;
                String backdrop = s.getBackdropUri() != null ? s.getBackdropUri().toString() : poster;
                String[] parts = genres.split("[,/]");
                for (String p : parts) {
                    String gName = p.trim();
                    if (gName.isEmpty())
                        continue;
                    if (!genreMediaMap.containsKey(gName)) {
                        genreMediaMap.put(gName, new String[] { poster, backdrop });
                    }
                }
            }
        }

        for (java.util.Map.Entry<String, String[]> entry : genreMediaMap.entrySet()) {
            String gName = entry.getKey();
            String[] media = entry.getValue();
            boolean exists = false;
            for (GenreItem existing : mGenresList) {
                if (existing.name.equalsIgnoreCase(gName)) {
                    exists = true;
                    break;
                }
            }
            if (!exists) {
                mGenresList.add(new GenreItem(-1L, gName, "", media[0], media[1]));
            }
        }
        mGenresList.sort((a, b) -> {
            String n1 = a != null && a.name != null ? a.name : "";
            String n2 = b != null && b.name != null ? b.name : "";
            return n1.compareToIgnoreCase(n2);
        });
        assignDistinctGenreArtworks();
    }

    private void assignDistinctGenreArtworks() {
        if (mGenresList == null || mGenresList.isEmpty() || getContext() == null)
            return;
        List<String> names = new ArrayList<>();
        for (GenreItem gi : mGenresList) {
            if (gi != null && gi.name != null)
                names.add(gi.name);
        }
        Map<String, Uri> distinct = LucentGenreThemeHelper.allocateDistinctGenreArtwork(
                getContext(), names, mRawMoviesList, mTvshowsList, true);
        for (GenreItem gi : mGenresList) {
            if (gi != null && distinct.containsKey(gi.name)) {
                gi.customBackdropUri = distinct.get(gi.name);
            }
        }
    }

    private String findBackdropForGenre(String genreName) {
        if (genreName == null || genreName.trim().isEmpty())
            return null;
        if (mGenreBackdropCache.containsKey(genreName)) {
            return mGenreBackdropCache.get(genreName);
        }
        String lower = genreName.toLowerCase(java.util.Locale.ROOT).trim();

        // 1. Check movies first for backdrop
        if (mRawMoviesList != null) {
            for (Video v : mRawMoviesList) {
                if (v == null)
                    continue;
                String g = v.getGenres();
                if (g != null && g.toLowerCase(java.util.Locale.ROOT).contains(lower)) {
                    if (v.getBackdropUri() != null) {
                        String res = v.getBackdropUri().toString();
                        mGenreBackdropCache.put(genreName, res);
                        return res;
                    } else if (v.getPosterUri() != null) {
                        String res = v.getPosterUri().toString();
                        mGenreBackdropCache.put(genreName, res);
                        return res;
                    }
                }
            }
        }

        // 2. Check TV shows
        if (mTvshowsList != null) {
            for (Tvshow s : mTvshowsList) {
                if (s == null)
                    continue;
                String g = s.getGenres();
                if (g != null && g.toLowerCase(java.util.Locale.ROOT).contains(lower)) {
                    if (s.getBackdropUri() != null) {
                        String res = s.getBackdropUri().toString();
                        mGenreBackdropCache.put(genreName, res);
                        return res;
                    } else if (s.getPosterUri() != null) {
                        String res = s.getPosterUri().toString();
                        mGenreBackdropCache.put(genreName, res);
                        return res;
                    }
                }
            }
        }
        return null;
    }

    @Override
    public void onLoaderReset(@NonNull Loader<Cursor> loader) {
        // No-op
    }

    private void updateHeroCandidates() {
        if (getContext() != null) {
            LucentTrendingManager.initFromDisk(getContext());
        }
        List<Base> selected = LucentTrendingManager.selectHeroCandidates(mRawMoviesList, mTvshowsList, mTopRatedList,
                mRecentlyAddedList, 8);
        if (selected == null || selected.isEmpty())
            return;

        List<String> currentKeys = new ArrayList<>();
        for (Base b : mHeroCandidates) {
            currentKeys.add(LucentTrendingManager.getItemKey(b));
        }
        List<String> newKeys = new ArrayList<>();
        for (Base b : selected) {
            newKeys.add(LucentTrendingManager.getItemKey(b));
        }

        if (currentKeys.equals(newKeys)) {
            // Identical candidate order; avoid resetting scroll, clearing, or notifying
            // adapter
            return;
        }

        boolean wasEmpty = mHeroCandidates.isEmpty();
        mHeroCandidates.clear();
        mHeroCandidates.addAll(selected);

        if (mHeroAdapter != null) {
            mHeroAdapter.notifyDataSetChanged();
        }
        int count = mHeroCandidates.size();
        if (wasEmpty && count > 0) {
            int startPos = (count > 1) ? ((10000 / 2) - ((10000 / 2) % count)) : 0;
            mCurrentHeroIndex = startPos;
            if (mHeroRecyclerView != null) {
                mHeroRecyclerView.scrollToPosition(startPos);
            }
        }
        setupHeroDots(count, mCurrentHeroIndex % Math.max(1, count));

        mCarouselHandler.removeCallbacks(mCarouselRunnable);
        mCarouselHandler.postDelayed(mCarouselRunnable, 8000);

        // Trigger background fetch of TMDb trending lists if not yet cached, then
        // update hero
        Context ctx = getContext();
        if (ctx != null) {
            LucentTrendingManager.ensureTrendingDataAsync(ctx, () -> {
                if (isAdded() && ((mRawMoviesList != null && !mRawMoviesList.isEmpty())
                        || (mTvshowsList != null && !mTvshowsList.isEmpty())
                        || (mTopRatedList != null && !mTopRatedList.isEmpty()))) {
                    updateHeroCandidates();
                }
            });
        }
    }

    private GradientDrawable createDotDrawable(int color, int radiusPx) {
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.RECTANGLE);
        gd.setCornerRadius(radiusPx);
        gd.setColor(color);
        return gd;
    }

    private final ArgbEvaluator mDotColorEvaluator = new ArgbEvaluator();

    private void updateHeroDotsScrollProgress() {
        if (mHeroDotsContainer == null || mHeroRecyclerView == null || mHeroCandidates.isEmpty())
            return;
        RecyclerView.LayoutManager lm = mHeroRecyclerView.getLayoutManager();
        if (!(lm instanceof LinearLayoutManager))
            return;
        LinearLayoutManager hlm = (LinearLayoutManager) lm;

        int firstPos = hlm.findFirstVisibleItemPosition();
        if (firstPos < 0)
            return;
        View firstView = hlm.findViewByPosition(firstPos);
        if (firstView == null)
            return;

        int itemWidth = firstView.getWidth();
        if (itemWidth <= 0)
            return;

        int count = mHeroCandidates.size();
        if (count <= 1)
            return;

        float offset = ((float) -firstView.getLeft()) / itemWidth;
        float virtualProgress = firstPos + offset;
        float progress = virtualProgress % count;
        if (progress < 0)
            progress += count;
        applyHeroDotsProgress(progress);
    }

    private void applyHeroDotsProgress(float progress) {
        if (mHeroDotsContainer == null)
            return;
        int count = mHeroCandidates.size();
        if (count <= 1) {
            mHeroDotsContainer.removeAllViews();
            return;
        }

        Context context = getContext();
        if (context == null)
            return;

        int activeDot = Math.round(progress) % count;
        if (activeDot < 0)
            activeDot += count;
        if (mHeroDotsContainer.getChildCount() != count) {
            setupHeroDots(count, activeDot);
            return;
        }

        int dp6 = (int) (6 * getResources().getDisplayMetrics().density);
        int dp22 = (int) (22 * getResources().getDisplayMetrics().density);
        int radius = dp6 / 2;

        boolean isDark = ThemeManager.getInstance(context).isBlackTheme();
        int activeDotColor = isDark ? Color.WHITE : Color.parseColor("#111318");
        int inactiveDotColor = isDark ? Color.parseColor("#4DFFFFFF") : Color.parseColor("#33111318");

        for (int i = 0; i < count; i++) {
            View dot = mHeroDotsContainer.getChildAt(i);
            if (dot == null)
                continue;
            float diff = Math.abs(i - progress);
            if (diff > count / 2.0f) {
                diff = count - diff;
            }
            float activeFactor = Math.max(0.0f, Math.min(1.0f, 1.0f - diff));

            int width = dp6 + Math.round((dp22 - dp6) * activeFactor);
            int color = (int) mDotColorEvaluator.evaluate(activeFactor, inactiveDotColor, activeDotColor);

            ViewGroup.LayoutParams lp = dot.getLayoutParams();
            if (lp != null && lp.width != width) {
                lp.width = width;
                dot.setLayoutParams(lp);
            }

            Drawable bg = dot.getBackground();
            if (bg instanceof GradientDrawable) {
                ((GradientDrawable) bg).setColor(color);
            } else {
                dot.setBackground(createDotDrawable(color, radius));
            }
        }
    }

    private void setupHeroDots(int count, int activeIndex) {
        if (mHeroDotsContainer == null)
            return;
        if (count <= 1) {
            mHeroDotsContainer.removeAllViews();
            return;
        }

        Context context = getContext();
        if (context == null)
            return;

        int dp4 = (int) (4 * getResources().getDisplayMetrics().density);
        int dp6 = (int) (6 * getResources().getDisplayMetrics().density);
        int dp22 = (int) (22 * getResources().getDisplayMetrics().density);
        int radius = dp6 / 2;

        boolean isDark = ThemeManager.getInstance(context).isBlackTheme();
        int activeDotColor = isDark ? Color.WHITE : Color.parseColor("#111318");
        int inactiveDotColor = isDark ? Color.parseColor("#4DFFFFFF") : Color.parseColor("#33111318");

        if (mHeroDotsContainer.getChildCount() != count) {
            mHeroDotsContainer.removeAllViews();
            for (int i = 0; i < count; i++) {
                View dot = new View(context);
                boolean isActive = (i == activeIndex);
                int width = isActive ? dp22 : dp6;
                int dotColor = isActive ? activeDotColor : inactiveDotColor;

                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(width, dp6);
                lp.setMargins(dp4, 0, dp4, 0);
                dot.setLayoutParams(lp);
                dot.setBackground(createDotDrawable(dotColor, radius));

                final int targetIndex = i;
                dot.setOnClickListener(v -> {
                    mCurrentHeroIndex = targetIndex;
                    if (mHeroRecyclerView != null) {
                        mHeroRecyclerView.smoothScrollToPosition(mCurrentHeroIndex);
                    }
                });
                mHeroDotsContainer.addView(dot);
            }
        } else {
            applyHeroDotsProgress(activeIndex);
        }
    }

    private void openVideo(Video video) {
        openVideo(video, null, null);
    }

    private void openVideo(Video video, String widgetId, String widgetTitle) {
        if (video == null || getContext() == null)
            return;
        VideoInfoActivity.startInstance(getContext(), video, video.getFileUri(), video.getId(), widgetId, widgetTitle);
    }

    private void openTvshow(Tvshow show) {
        openTvshow(show, null, null);
    }

    private void openTvshow(Tvshow show, String widgetId, String widgetTitle) {
        if (show == null || getContext() == null)
            return;
        Context context = getContext();
        Episode bestEp = null;
        if (show.getTvshowId() > 0) {
            bestEp = findBestEpisodeForShow(context, show.getTvshowId());
        }
        if (bestEp == null && show.getOnlineId() > 0) {
            bestEp = findFirstEpisodeByShowOnlineId(context, show.getOnlineId());
        }
        if (bestEp != null) {
            VideoInfoActivity.startInstanceForShow(context, bestEp, bestEp.getFileUri(), bestEp.getId(), widgetId,
                    widgetTitle);
        } else if (show.getOnlineId() > 0) {
            com.archos.mediacenter.video.sync.FirebaseSyncManager fsm = com.archos.mediacenter.video.sync.FirebaseSyncManager.getInstance();
            if (fsm != null) {
                fsm.fetchEpisodesForShowSeasonPaged(show.getOnlineId(), 1, 1, 25, () -> {
                    if (isAdded() && getContext() != null) {
                        mCarouselHandler.post(() -> {
                            Episode ep = null;
                            if (show.getTvshowId() > 0) {
                                ep = findBestEpisodeForShow(getContext(), show.getTvshowId());
                            }
                            if (ep == null) {
                                ep = findFirstEpisodeByShowOnlineId(getContext(), show.getOnlineId());
                            }
                            if (ep != null) {
                                VideoInfoActivity.startInstanceForShow(getContext(), ep, ep.getFileUri(), ep.getId(), widgetId, widgetTitle);
                            }
                        });
                    }
                });
            }
        }
    }

    private void setShelfLoading(int categoryType, boolean loading) {
        if (!isAdded()) return;
        if (categoryType == com.archos.mediacenter.video.sync.FirebaseSyncManager.CATEGORY_RECENT && mRecentlyAddedAdapter != null) {
            mRecentlyAddedAdapter.setLoadingMore(loading);
        } else if (categoryType == com.archos.mediacenter.video.sync.FirebaseSyncManager.CATEGORY_MOVIES && mMoviesAdapter != null) {
            mMoviesAdapter.setLoadingMore(loading);
        } else if (categoryType == com.archos.mediacenter.video.sync.FirebaseSyncManager.CATEGORY_TV_SHOWS && mTvshowsAdapter != null) {
            mTvshowsAdapter.setLoadingMore(loading);
        } else if (categoryType == com.archos.mediacenter.video.sync.FirebaseSyncManager.CATEGORY_ANIME && mAnimeAdapter != null) {
            mAnimeAdapter.setLoadingMore(loading);
        }
    }

    private void attachHorizontalCloudLazyLoader(RecyclerView rv, int categoryType) {
        if (rv == null) return;
        final java.util.concurrent.atomic.AtomicBoolean isLoading = new java.util.concurrent.atomic.AtomicBoolean(false);
        final boolean[] hasMore = new boolean[]{true};

        rv.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                super.onScrolled(recyclerView, dx, dy);
                if (dx <= 0 || !hasMore[0] || isLoading.get()) return;

                RecyclerView.LayoutManager lm = recyclerView.getLayoutManager();
                if (!(lm instanceof LinearLayoutManager)) return;
                LinearLayoutManager llm = (LinearLayoutManager) lm;

                int totalCount = llm.getItemCount();
                int lastVisible = llm.findLastVisibleItemPosition();

                if (lastVisible >= totalCount - 3 && totalCount > 0) {
                    isLoading.set(true);
                    setShelfLoading(categoryType, true);

                    com.archos.mediacenter.video.sync.FirebaseSyncManager fsm = com.archos.mediacenter.video.sync.FirebaseSyncManager.getInstance();
                    if (fsm != null) {
                        fsm.fetchCategoryPageFromCloud(categoryType, 30, (count, more) -> {
                            isLoading.set(false);
                            hasMore[0] = more;
                            setShelfLoading(categoryType, false);
                            if (count > 0 && isAdded()) {
                                if (categoryType == com.archos.mediacenter.video.sync.FirebaseSyncManager.CATEGORY_RECENT) {
                                    mRecentlyAddedLimit += 30;
                                    LoaderManager.getInstance(LucentHomeFragment.this).restartLoader(LOADER_RECENTLY_ADDED, null, LucentHomeFragment.this);
                                } else if (categoryType == com.archos.mediacenter.video.sync.FirebaseSyncManager.CATEGORY_MOVIES) {
                                    LoaderManager.getInstance(LucentHomeFragment.this).restartLoader(LOADER_MOVIES, null, LucentHomeFragment.this);
                                } else if (categoryType == com.archos.mediacenter.video.sync.FirebaseSyncManager.CATEGORY_TV_SHOWS) {
                                    LoaderManager.getInstance(LucentHomeFragment.this).restartLoader(LOADER_TV_SHOWS, null, LucentHomeFragment.this);
                                } else if (categoryType == com.archos.mediacenter.video.sync.FirebaseSyncManager.CATEGORY_ANIME) {
                                    LoaderManager.getInstance(LucentHomeFragment.this).restartLoader(LOADER_ANIME, null, LucentHomeFragment.this);
                                }
                            }
                        });
                    } else {
                        isLoading.set(false);
                        setShelfLoading(categoryType, false);
                    }
                }
            }
        });
    }

    public static String formatMovieSubtitle(int year, float rating) {
        if (year > 0 && rating > 0) {
            return year + " • ★ " + String.format(Locale.US, "%.1f", rating);
        } else if (rating > 0) {
            return "★ " + String.format(Locale.US, "%.1f", rating);
        } else if (year > 0) {
            return String.valueOf(year);
        }
        return "";
    }

    public static Episode findDefaultEpisodeForShow(List<Episode> episodes) {
        if (episodes == null || episodes.isEmpty())
            return null;

        Episode latestPlayedEp = null;
        long latestPlayedTime = -1;

        // 1. Check for the episode with the most recent lastPlayed timestamp
        for (Episode ep : episodes) {
            long lastPlayed = ep.getLastPlayed();
            if (lastPlayed > 0 && lastPlayed > latestPlayedTime) {
                latestPlayedTime = lastPlayed;
                latestPlayedEp = ep;
            }
        }

        // 2. If no timestamp found, look for the highest watched or in-progress episode
        // in sequence
        if (latestPlayedEp == null) {
            for (Episode ep : episodes) {
                if (ep.getResumeMs() > 0 || ep.getRemoteResumeMs() > 0 || ep.isWatched()) {
                    latestPlayedEp = ep;
                }
            }
        }

        // 3. If nothing was ever played or watched, default to the very first episode
        if (latestPlayedEp == null) {
            return episodes.get(0);
        }

        // 4. If the latest watched episode is NOT completed (in progress / resume
        // bookmark), select it!
        if (!latestPlayedEp.isWatched()) {
            return latestPlayedEp;
        }

        // 5. If we completed the last watched episode, select the NEXT episode in
        // sequence!
        int lastIdx = episodes.indexOf(latestPlayedEp);
        if (lastIdx >= 0 && lastIdx + 1 < episodes.size()) {
            return episodes.get(lastIdx + 1);
        }

        // 6. If it was the last episode of the series and completed, select it
        return latestPlayedEp;
    }

    public static Episode findBestEpisodeForShow(Context context, long showId) {
        if (context == null || showId < 0)
            return null;
        Uri uri = VideoStore.Video.Media.EXTERNAL_CONTENT_URI;
        String selection = VideoStore.Video.VideoColumns.SCRAPER_SHOW_ID + "=? AND "
                + VideoStore.MediaColumns.DATA + " NOT LIKE '%/season/_%' ESCAPE '/' AND "
                + VideoStore.MediaColumns.DATA + " NOT LIKE '%#season%' AND "
                + VideoStore.MediaColumns.DATA + " NOT LIKE '%/shows/show_%'";
        String[] selectionArgs = new String[] { String.valueOf(showId) };
        String sortOrder = VideoStore.Video.VideoColumns.SCRAPER_E_SEASON + " ASC, "
                + VideoStore.Video.VideoColumns.SCRAPER_E_EPISODE + " ASC";

        List<Episode> episodes = new ArrayList<>();
        try (Cursor cursor = context.getContentResolver().query(uri, VideoLoader.mProjection, selection, selectionArgs,
                sortOrder)) {
            if (cursor != null && cursor.moveToFirst()) {
                VideoCursorMapper mapper = new VideoCursorMapper();
                mapper.publicBindColumns(cursor);
                do {
                    Video v = (Video) mapper.bind(cursor);
                    if (v instanceof Episode ep) {
                        String fUri = ep.getFileUri() != null ? ep.getFileUri().toString() : "";
                        if (!fUri.contains("/season_") && !fUri.contains("#season") && !fUri.contains("/shows/show_")) {
                            episodes.add(ep);
                        }
                    } else if (v != null) {
                        String fUri = v.getFileUri() != null ? v.getFileUri().toString() : "";
                        if (!fUri.contains("/season_") && !fUri.contains("#season") && !fUri.contains("/shows/show_")) {
                            int sIdx = cursor.getColumnIndex(VideoStore.Video.VideoColumns.SCRAPER_E_SEASON);
                            if (sIdx < 0) sIdx = cursor.getColumnIndex("e_season");
                            int epIdx = cursor.getColumnIndex(VideoStore.Video.VideoColumns.SCRAPER_E_EPISODE);
                            if (epIdx < 0) epIdx = cursor.getColumnIndex("e_episode");
                            int s = (sIdx >= 0 && !cursor.isNull(sIdx)) ? cursor.getInt(sIdx) : 1;
                            int e = (epIdx >= 0 && !cursor.isNull(epIdx)) ? cursor.getInt(epIdx) : 1;
                            episodes.add(new Episode(
                                    v.getId(), v.getId(), s, e, v.getName(), 0L, 0f, null, null, null,
                                    fUri, v.getPosterUri(), v.getPosterUri(), (int) v.getDurationMs(),
                                    0, 0, 0, false, false, false, false, -1L,
                                    0L, 0, 0, null, null, null, null, -1, 1, 0L
                            ));
                        }
                    }
                } while (cursor.moveToNext());
            }
        } catch (Exception e) {
            Log.e("LucentSeries", "findBestEpisodeForShow failed for showId=" + showId, e);
        }

        if (episodes.isEmpty()) {
            String joinSel = "_id IN (SELECT video_id FROM episode e JOIN show s ON e.show_episode=s._id WHERE s._id=?) AND "
                    + VideoStore.MediaColumns.DATA + " NOT LIKE '%/season/_%' ESCAPE '/' AND "
                    + VideoStore.MediaColumns.DATA + " NOT LIKE '%#season%' AND "
                    + VideoStore.MediaColumns.DATA + " NOT LIKE '%/shows/show_%'";
            try (Cursor cursor = context.getContentResolver().query(uri, VideoLoader.mProjection, joinSel,
                    selectionArgs, sortOrder)) {
                if (cursor != null && cursor.moveToFirst()) {
                    VideoCursorMapper mapper = new VideoCursorMapper();
                    mapper.publicBindColumns(cursor);
                    do {
                        Video v = (Video) mapper.bind(cursor);
                        if (v instanceof Episode ep) {
                            episodes.add(ep);
                        }
                    } while (cursor.moveToNext());
                }
            } catch (Exception e) {
                Log.e("LucentSeries", "findBestEpisodeForShow join fallback failed for showId=" + showId, e);
            }
        }

        return findDefaultEpisodeForShow(episodes);
    }

    public static Episode findFirstEpisodeByShowOnlineId(Context context, long onlineId) {
        if (context == null || onlineId <= 0) return null;
        Uri uri = VideoStore.Video.Media.EXTERNAL_CONTENT_URI;
        String selection = "(" + VideoStore.Video.VideoColumns.SCRAPER_S_ONLINE_ID + "=? OR "
                + VideoStore.Video.VideoColumns.SCRAPER_ONLINE_ID + "=?) AND "
                + VideoStore.MediaColumns.DATA + " NOT LIKE '%/season/_%' ESCAPE '/' AND "
                + VideoStore.MediaColumns.DATA + " NOT LIKE '%#season%' AND "
                + VideoStore.MediaColumns.DATA + " NOT LIKE '%/shows/show_%'";
        String[] selectionArgs = new String[] { String.valueOf(onlineId), String.valueOf(onlineId) };
        String sortOrder = VideoStore.Video.VideoColumns.SCRAPER_E_SEASON + " ASC, "
                + VideoStore.Video.VideoColumns.SCRAPER_E_EPISODE + " ASC";
        try (Cursor cursor = context.getContentResolver().query(uri, VideoLoader.mProjection, selection, selectionArgs, sortOrder)) {
            if (cursor != null && cursor.moveToFirst()) {
                VideoCursorMapper mapper = new VideoCursorMapper();
                mapper.publicBindColumns(cursor);
                do {
                    Video v = (Video) mapper.bind(cursor);
                    if (v instanceof Episode ep) {
                        String fUri = ep.getFileUri() != null ? ep.getFileUri().toString() : "";
                        if (!fUri.contains("/season_") && !fUri.contains("#season") && !fUri.contains("/shows/show_")) {
                            return ep;
                        }
                    } else if (v != null) {
                        String fUri = v.getFileUri() != null ? v.getFileUri().toString() : "";
                        if (!fUri.contains("/season_") && !fUri.contains("#season") && !fUri.contains("/shows/show_")) {
                            int sIdx = cursor.getColumnIndex(VideoStore.Video.VideoColumns.SCRAPER_E_SEASON);
                            if (sIdx < 0) sIdx = cursor.getColumnIndex("e_season");
                            int epIdx = cursor.getColumnIndex(VideoStore.Video.VideoColumns.SCRAPER_E_EPISODE);
                            if (epIdx < 0) epIdx = cursor.getColumnIndex("e_episode");
                            int s = (sIdx >= 0 && !cursor.isNull(sIdx)) ? cursor.getInt(sIdx) : 1;
                            int e = (epIdx >= 0 && !cursor.isNull(epIdx)) ? cursor.getInt(epIdx) : 1;
                            return new Episode(
                                    v.getId(), v.getId(), s, e, v.getName(), 0L, 0f, null, null, null,
                                    fUri, v.getPosterUri(), v.getPosterUri(), (int) v.getDurationMs(),
                                    0, 0, 0, false, false, false, false, onlineId,
                                    0L, 0, 0, null, null, null, null, -1, 1, 0L
                            );
                        }
                    }
                } while (cursor.moveToNext());
            }
        } catch (Throwable t) {
            Log.e("LucentSeries", "findFirstEpisodeByShowOnlineId failed for onlineId=" + onlineId, t);
        }
        return null;
    }

    private void openGenre(GenreItem item) {
        if (item == null || getContext() == null)
            return;
        openCategoryDetailForGenre(item.genreId, item.name, item.movieIds);
    }

    private static String formatDuration(int ms) {
        if (ms <= 0)
            return "00:00";
        int s = ms / 1000;
        int h = s / 3600;
        int m = (s % 3600) / 60;
        int sec = s % 60;
        if (h > 0) {
            return String.format(Locale.US, "%d:%02d:%02d", h, m, sec);
        } else {
            return String.format(Locale.US, "%02d:%02d", m, sec);
        }
    }

    private static int getGenreColor(String name) {
        if (name == null)
            return Color.parseColor("#771F2430");
        String lower = name.toLowerCase(Locale.ROOT);
        if (lower.contains("action"))
            return Color.parseColor("#88C62828");
        if (lower.contains("adventure"))
            return Color.parseColor("#881565C0");
        if (lower.contains("comedy"))
            return Color.parseColor("#88AD1457");
        if (lower.contains("drama"))
            return Color.parseColor("#88E65100");
        if (lower.contains("horror"))
            return Color.parseColor("#884A148C");
        if (lower.contains("animation"))
            return Color.parseColor("#882E7D32");
        if (lower.contains("sci"))
            return Color.parseColor("#8800838F");
        if (lower.contains("thrill"))
            return Color.parseColor("#8837474F");
        if (lower.contains("fantasy"))
            return Color.parseColor("#886A1B9A");
        if (lower.contains("crime"))
            return Color.parseColor("#88424242");
        if (lower.contains("romance"))
            return Color.parseColor("#88C2185B");
        return Color.parseColor("#77263238");
    }

    // ==========================================
    // 0. Hero Carousel Adapter (Full-bleed Paging Cards)
    // ==========================================
    private class HeroCarouselAdapter extends RecyclerView.Adapter<HeroCarouselAdapter.ViewHolder> {
        private final List<Base> mList;

        HeroCarouselAdapter(List<Base> list) {
            this.mList = list;
        }

        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.lucent_hero_carousel_item, parent,
                    false);
            return new ViewHolder(v);
        }

        @Override
        public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
            if (mList == null || mList.isEmpty())
                return;
            int realPos = position % mList.size();
            Base v = mList.get(realPos);
            holder.bind(v);
        }

        @Override
        public int getItemCount() {
            if (mList == null || mList.isEmpty())
                return 0;
            return mList.size() > 1 ? 10000 : mList.size();
        }

        class ViewHolder extends RecyclerView.ViewHolder {
            private final ImageView backdrop;
            private final View scrim;
            private final ImageView logo;
            private final TextView title;
            private final TextView metadata;
            private final TextView synopsis;
            private final View badgeImdb;
            private final TextView ratingImdb;
            private final View badgeTmdb;
            private final TextView ratingTmdb;
            private final View badgeRt;
            private final TextView ratingRt;
            private final View badgePopcorn;
            private final TextView ratingPopcorn;

            ViewHolder(View itemView) {
                super(itemView);
                backdrop = itemView.findViewById(R.id.hero_backdrop);
                scrim = itemView.findViewById(R.id.hero_scrim);
                logo = itemView.findViewById(R.id.hero_logo);
                title = itemView.findViewById(R.id.hero_title);
                metadata = itemView.findViewById(R.id.hero_metadata);
                synopsis = itemView.findViewById(R.id.hero_synopsis);
                badgeImdb = itemView.findViewById(R.id.badge_imdb_container);
                ratingImdb = itemView.findViewById(R.id.hero_rating_imdb);
                badgeTmdb = itemView.findViewById(R.id.badge_tmdb_container);
                ratingTmdb = itemView.findViewById(R.id.hero_rating_tmdb);
                badgeRt = itemView.findViewById(R.id.badge_rt_container);
                ratingRt = itemView.findViewById(R.id.hero_rating_rt);
                badgePopcorn = itemView.findViewById(R.id.badge_popcorn_container);
                ratingPopcorn = itemView.findViewById(R.id.hero_rating_popcorn);

                itemView.setOnClickListener(v -> {
                    int pos = getBindingAdapterPosition();
                    if (pos >= 0 && mList != null && !mList.isEmpty()) {
                        int realPos = pos % mList.size();
                        Base item = mList.get(realPos);
                        if (item instanceof Video) {
                            openVideo((Video) item, LucentWidgetManager.ID_TOP_RATED, "Top Rated Films");
                        } else if (item instanceof Tvshow) {
                            openTvshow((Tvshow) item, LucentWidgetManager.ID_TVSHOWS, "TV Shows");
                        }
                    }
                });
            }

            void bind(Base item) {
                Context ctx = itemView.getContext();
                if (item == null || ctx == null)
                    return;

                boolean isDark = ThemeManager.getInstance(ctx).isBlackTheme();
                int textPrimary = isDark ? Color.WHITE : Color.parseColor("#111318");
                int textSecondary = isDark ? Color.parseColor("#D0D5DD") : Color.parseColor("#5A6070");
                int textSynopsis = isDark ? Color.parseColor("#A0A5B0") : Color.parseColor("#7A808C");
                int bgColor = isDark ? Color.parseColor("#0B0C10") : Color.parseColor("#F4F6F9");

                // Option 1: Floating Cinematic Card
                // Use a deep dark vignette scrim in BOTH themes so the poster artwork remains
                // 100% vivid
                // and clearlogos/titles always have rich, sharp contrast.
                GradientDrawable scrimGrad = new GradientDrawable(
                        GradientDrawable.Orientation.TOP_BOTTOM,
                        new int[] {
                                0x00000000,
                                0x00000000,
                                0x4D000000,
                                0xD9000000
                        });
                scrimGrad.setGradientType(GradientDrawable.LINEAR_GRADIENT);
                scrim.setBackground(scrimGrad);

                // Setup Tags, OnlineId & ArtType
                boolean isShow = (item instanceof Tvshow);
                String artType = isShow ? "tv" : "movie";
                long onlineId = -1;
                BaseTags tags = null;
                try {
                    tags = item.getFullScraperTags(ctx);
                } catch (Throwable t) {
                    log.warn("bind: error fetching tags", t);
                }

                if (tags != null) {
                    if (tags instanceof com.archos.mediascraper.EpisodeTags) {
                        com.archos.mediascraper.ShowTags st = ((com.archos.mediascraper.EpisodeTags) tags)
                                .getShowTags();
                        if (st != null && st.getOnlineId() > 0) {
                            onlineId = st.getOnlineId();
                        }
                    } else {
                        onlineId = tags.getOnlineId();
                    }
                }
                if (onlineId <= 0 && item != null) {
                    if (item instanceof Movie) {
                        onlineId = ((Movie) item).getOnlineId();
                    } else if (item instanceof Tvshow) {
                        onlineId = ((Tvshow) item).getOnlineId();
                    } else if (item instanceof Episode) {
                        onlineId = ((Episode) item).getOnlineId();
                    }
                }

                // Title theme styling (High-contrast cinematic white with drop shadow)
                title.setText(item.getName());
                title.setTextColor(Color.WHITE);
                title.setShadowLayer(6, 0, 2, Color.parseColor("#99000000"));

                // Logo vs Title
                if (logo != null) {
                    if (onlineId > 0) {
                        String cachedLogo = LucentArtworkCache.getLogoUrl(ctx, artType, onlineId);
                        if (cachedLogo != null && !cachedLogo.isEmpty()) {
                            logo.setVisibility(View.VISIBLE);
                            title.setVisibility(View.GONE);
                            Picasso.get().load(cachedLogo).into(logo);
                        } else {
                            logo.setVisibility(View.GONE);
                            title.setVisibility(View.VISIBLE);
                            final long targetOnlineId = onlineId;
                            final String targetType = artType;
                            final Object targetTag = isShow ? ("s_" + ((Tvshow) item).getTvshowId())
                                    : (item instanceof Video ? ("v_" + ((Video) item).getId()) : item.hashCode());
                            logo.setTag(targetTag);
                            LucentArtworkCache.fetchLogoAsync(ctx, targetType, targetOnlineId, loadedUrl -> {
                                if (loadedUrl != null && !loadedUrl.isEmpty() && logo.getTag() != null
                                        && logo.getTag().equals(targetTag)) {
                                    Picasso.get().load(loadedUrl).into(logo, new com.squareup.picasso.Callback() {
                                        @Override
                                        public void onSuccess() {
                                            if (logo.getTag() != null && logo.getTag().equals(targetTag)) {
                                                logo.setVisibility(View.VISIBLE);
                                                title.setVisibility(View.GONE);
                                            }
                                        }

                                        @Override
                                        public void onError(Exception e) {
                                            logo.setVisibility(View.GONE);
                                            title.setVisibility(View.VISIBLE);
                                        }
                                    });
                                }
                            });
                        }
                    } else {
                        logo.setVisibility(View.GONE);
                        title.setVisibility(View.VISIBLE);
                    }
                }

                // Metadata & Synopsis colors (Bright readable silver against dark vignette)
                metadata.setTextColor(Color.parseColor("#E0E3EB"));
                synopsis.setTextColor(Color.parseColor("#B0B5C2"));

                // Rating numbers colors
                if (ratingImdb != null)
                    ratingImdb.setTextColor(Color.WHITE);
                if (ratingTmdb != null)
                    ratingTmdb.setTextColor(Color.WHITE);
                if (ratingRt != null)
                    ratingRt.setTextColor(Color.WHITE);
                if (ratingPopcorn != null)
                    ratingPopcorn.setTextColor(Color.WHITE);

                // Load Backdrop Image (prioritize user custom preference first)
                Uri imageUri = null;
                if (onlineId > 0) {
                    String userHero = LucentArtworkCache.getHeroUrl(ctx, artType, onlineId, false);
                    if (userHero != null && !userHero.isEmpty()) {
                        imageUri = Uri.parse(userHero);
                    }
                }

                if (imageUri == null && tags != null && tags.getDefaultBackdrop() != null) {
                    ScraperImage defaultBackdrop = tags.getDefaultBackdrop();
                    File f = defaultBackdrop.getLargeFileF();
                    if (f != null && f.exists()) {
                        imageUri = Uri.fromFile(f);
                    } else {
                        String url = defaultBackdrop.getLargeUrl();
                        if (url != null)
                            imageUri = Uri.parse(url);
                    }
                }
                if (imageUri == null && item instanceof Tvshow) {
                    imageUri = ((Tvshow) item).getBackdropUri();
                }
                if (imageUri == null) {
                    imageUri = item.getPosterUri();
                }
                if (imageUri == null && item instanceof Video && ((Video) item).getId() >= 0) {
                    imageUri = ThumbnailRequestHandler.buildUri(((Video) item).getId());
                }
                if (imageUri != null) {
                    Picasso.get().load(imageUri)
                            .placeholder(R.drawable.filetype_new_video)
                            .error(R.drawable.filetype_new_video)
                            .into(backdrop);
                }

                // Metadata extraction
                StringBuilder metaSb = new StringBuilder();
                int year = 0;
                float rating = 0f;
                String cert = null;
                String genres = null;
                String plot = null;

                if (item instanceof Movie m) {
                    year = m.getYear();
                    rating = m.getRating();
                    cert = m.getContentRating();
                    plot = m.getDescriptionBody();
                } else if (item instanceof Tvshow s) {
                    year = s.getYear();
                    rating = s.getRating();
                    cert = s.getContentRating();
                    plot = s.getPlot();
                } else if (item instanceof Episode ep) {
                    rating = ep.getEpisodeRating();
                    cert = ep.getContentRating();
                    plot = ep.getDescriptionBody();
                    long d = ep.getEpisodeDate();
                    if (d > 0) {
                        java.util.Calendar cal = java.util.Calendar.getInstance();
                        cal.setTimeInMillis(d);
                        year = cal.get(java.util.Calendar.YEAR);
                    }
                } else if (item instanceof Video v) {
                    plot = v.getDescriptionBody();
                }

                if (tags instanceof MovieTags mt) {
                    if (year <= 0)
                        year = mt.getYear();
                    if (rating <= 0)
                        rating = mt.getRating();
                    if (cert == null)
                        cert = mt.getContentRating();
                } else if (tags instanceof ShowTags st) {
                    if (rating <= 0)
                        rating = st.getRating();
                    if (cert == null)
                        cert = st.getContentRating();
                } else if (tags != null) {
                    if (rating <= 0)
                        rating = tags.getRating();
                    if (cert == null)
                        cert = tags.getContentRating();
                }

                // If rating is still <= 0, check cache
                if (rating <= 0 && onlineId > 0) {
                    rating = LucentArtworkCache.getTmdbRating(ctx, artType, onlineId);
                }
                if (rating > 0 && onlineId > 0) {
                    LucentArtworkCache.setTmdbRating(ctx, artType, onlineId, rating);
                }

                if (rating > 0) {
                    metaSb.append("★ ").append(String.format(Locale.US, "%.1f", rating)).append("  |  ");
                }
                if (item instanceof Tvshow) {
                    Tvshow s = (Tvshow) item;
                    metaSb.append(s.getSeasonDisplayString()).append("  |  ");
                }
                if (year > 0) {
                    metaSb.append(year).append("  |  ");
                }

                if (tags instanceof VideoTags vt) {
                    genres = vt.getGenresFormatted();
                    if (genres != null && !genres.isEmpty()) {
                        metaSb.append(genres).append("  |  ");
                    }
                }

                if (cert != null && !cert.isEmpty()) {
                    metaSb.append("[").append(cert).append("]");
                }

                String metaString = metaSb.toString().replaceAll("  \\|  $", "").trim();
                metadata.setText(metaString.isEmpty() ? "Lucent" : metaString);

                // Synopsis
                if (plot != null && !plot.isEmpty()) {
                    synopsis.setText(plot);
                    synopsis.setVisibility(View.VISIBLE);
                } else {
                    synopsis.setVisibility(View.GONE);
                }

                // Rating Badges Row (TMDb, Popcorn, IMDb, RT)
                final Object itemTag = isShow ? ("s_" + ((Tvshow) item).getTvshowId())
                        : (item instanceof Video ? ("v_" + ((Video) item).getId()) : item.hashCode());
                itemView.setTag(itemTag);

                // Resolve IMDb ID
                String resolvedImdbId = null;
                if (item instanceof Tvshow s) {
                    resolvedImdbId = s.getImdbId();
                }
                if ((resolvedImdbId == null || resolvedImdbId.isEmpty()) && tags != null && tags.getImdbId() != null) {
                    resolvedImdbId = tags.getImdbId().trim();
                }
                if ((resolvedImdbId == null || resolvedImdbId.isEmpty()) && onlineId > 0) {
                    resolvedImdbId = LucentArtworkCache.getImdbId(ctx, artType, onlineId);
                }
                if (resolvedImdbId != null && !resolvedImdbId.isEmpty() && onlineId > 0) {
                    LucentArtworkCache.setImdbId(ctx, artType, onlineId, resolvedImdbId);
                }

                // Initial binding of TMDb and Popcorn
                if (ratingTmdb != null && badgeTmdb != null) {
                    if (rating > 0) {
                        badgeTmdb.setVisibility(View.VISIBLE);
                        ratingTmdb.setText(String.format(Locale.US, "%.1f", rating));
                    } else {
                        badgeTmdb.setVisibility(View.GONE);
                    }
                }

                if (ratingPopcorn != null && badgePopcorn != null) {
                    if (rating > 0) {
                        badgePopcorn.setVisibility(View.VISIBLE);
                        int popcorn = Math.min(99, Math.max(50, Math.round(rating * 10)));
                        ratingPopcorn.setText(popcorn + "%");
                    } else {
                        badgePopcorn.setVisibility(View.GONE);
                    }
                }

                String imdbRatingStr = null;
                String rtRatingStr = null;
                if (resolvedImdbId != null && !resolvedImdbId.isEmpty()) {
                    try {
                        LucentArtworkCache.CriticRatings cr = LucentArtworkCache.getRatings(ctx, resolvedImdbId, year);
                        if (cr == null) {
                            cr = LucentArtworkCache.getStaleRatings(ctx, resolvedImdbId);
                        }
                        if (cr != null) {
                            if (cr.imdb != null && !cr.imdb.isEmpty() && !"N/A".equalsIgnoreCase(cr.imdb)) {
                                imdbRatingStr = cr.imdb;
                            }
                            if (cr.rt != null && !cr.rt.isEmpty() && !"N/A".equalsIgnoreCase(cr.rt)) {
                                rtRatingStr = cr.rt;
                            }
                        } else {
                            final int fYear = year;
                            final String fImdbId = resolvedImdbId;
                            LucentArtworkCache.fetchCriticRatingsAsync(ctx, fImdbId, fYear, ratingsResult -> {
                                if (ratingsResult != null && getActivity() != null) {
                                    getActivity().runOnUiThread(() -> {
                                        if (itemView.getTag() != null && itemView.getTag().equals(itemTag)) {
                                            if (ratingsResult.imdb != null && !ratingsResult.imdb.isEmpty()
                                                    && !"N/A".equalsIgnoreCase(ratingsResult.imdb)) {
                                                if (badgeImdb != null)
                                                    badgeImdb.setVisibility(View.VISIBLE);
                                                if (ratingImdb != null)
                                                    ratingImdb.setText(ratingsResult.imdb);
                                            }
                                            if (ratingsResult.rt != null && !ratingsResult.rt.isEmpty()
                                                    && !"N/A".equalsIgnoreCase(ratingsResult.rt)) {
                                                if (badgeRt != null)
                                                    badgeRt.setVisibility(View.VISIBLE);
                                                if (ratingRt != null)
                                                    ratingRt.setText(ratingsResult.rt);
                                            }
                                        }
                                    });
                                }
                            });
                        }
                    } catch (Throwable ignored) {
                    }
                }

                // If resolvedImdbId or TMDb rating is missing, consult TMDb directly in background
                if ((resolvedImdbId == null || resolvedImdbId.isEmpty() || rating <= 0) && onlineId > 0) {
                    final long fOnlineId = onlineId;
                    final int fYear = year;
                    final float curR = rating;
                    final Context fCtx = ctx != null ? ctx.getApplicationContext() : null;
                    if (fCtx != null) {
                        android.os.AsyncTask.execute(() -> {
                            try {
                                String tmdbKey = com.archos.mediacenter.video.sync.TmdbCatalogClient.getTmdbApiKey(fCtx);
                                if (tmdbKey == null || tmdbKey.isEmpty())
                                    return;

                                java.util.Map<String, Object> doc = artType.equals("tv")
                                        ? com.archos.mediacenter.video.sync.TmdbCatalogClient.fetchShowCatalogDoc(fOnlineId, tmdbKey)
                                        : com.archos.mediacenter.video.sync.TmdbCatalogClient.fetchMovieCatalogDoc(fOnlineId, tmdbKey);

                                if (doc != null && getActivity() != null) {
                                    float fetchedR = curR;
                                    if (fetchedR <= 0 && doc.get("rating") instanceof Number) {
                                        fetchedR = ((Number) doc.get("rating")).floatValue();
                                    }
                                    if (fetchedR > 0) {
                                        LucentArtworkCache.setTmdbRating(fCtx, artType, fOnlineId, fetchedR);
                                        final float finalR = fetchedR;
                                        getActivity().runOnUiThread(() -> {
                                            if (itemView.getTag() != null && itemView.getTag().equals(itemTag)) {
                                                if (badgeTmdb != null) {
                                                    badgeTmdb.setVisibility(View.VISIBLE);
                                                    ratingTmdb.setText(String.format(Locale.US, "%.1f", finalR));
                                                }
                                                if (badgePopcorn != null) {
                                                    badgePopcorn.setVisibility(View.VISIBLE);
                                                    int popcorn = Math.min(99,
                                                            Math.max(50, Math.round(finalR * 10)));
                                                    ratingPopcorn.setText(popcorn + "%");
                                                }
                                            }
                                        });
                                    }
                                    Object imdbObj = doc.get("imdbId");
                                    String catImdb = imdbObj != null ? String.valueOf(imdbObj).trim() : null;
                                    if (catImdb != null && !catImdb.isEmpty() && !"null".equalsIgnoreCase(catImdb)) {
                                        String norm = catImdb;
                                        LucentArtworkCache.setImdbId(fCtx, artType, fOnlineId, norm);
                                        LucentArtworkCache.fetchCriticRatingsAsync(fCtx, norm, fYear,
                                                ratingsResult -> {
                                                    if (ratingsResult != null && getActivity() != null) {
                                                        getActivity().runOnUiThread(() -> {
                                                            if (itemView.getTag() != null
                                                                    && itemView.getTag().equals(itemTag)) {
                                                                if (ratingsResult.imdb != null
                                                                        && !ratingsResult.imdb.isEmpty()
                                                                        && !"N/A".equalsIgnoreCase(
                                                                                ratingsResult.imdb)) {
                                                                    if (badgeImdb != null)
                                                                        badgeImdb.setVisibility(View.VISIBLE);
                                                                    if (ratingImdb != null)
                                                                        ratingImdb.setText(ratingsResult.imdb);
                                                                }
                                                                if (ratingsResult.rt != null
                                                                        && !ratingsResult.rt.isEmpty()
                                                                        && !"N/A".equalsIgnoreCase(
                                                                                ratingsResult.rt)) {
                                                                    if (badgeRt != null)
                                                                        badgeRt.setVisibility(View.VISIBLE);
                                                                    if (ratingRt != null)
                                                                        ratingRt.setText(ratingsResult.rt);
                                                                }
                                                            }
                                                        });
                                                    }
                                                });
                                    }
                                }
                            } catch (Throwable ignored) {
                            }
                        });
                    }
                }

                if (ratingImdb != null && badgeImdb != null) {
                    if (imdbRatingStr != null) {
                        badgeImdb.setVisibility(View.VISIBLE);
                        ratingImdb.setText(imdbRatingStr);
                    } else {
                        badgeImdb.setVisibility(View.GONE);
                    }
                }

                if (ratingRt != null && badgeRt != null) {
                    if (rtRatingStr != null) {
                        badgeRt.setVisibility(View.VISIBLE);
                        ratingRt.setText(rtRatingStr);
                    } else {
                        badgeRt.setVisibility(View.GONE);
                    }
                }
            }
        }
    }

    // ==========================================
    // 1. Resume Adapter (16:9 Backdrop Cards)
    // ==========================================
    private class ResumeAdapter extends RecyclerView.Adapter<ResumeAdapter.ViewHolder> {
        private final List<Video> mList;

        ResumeAdapter(List<Video> list) {
            this.mList = list;
        }

        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.lucent_item_resume_card, parent, false);
            return new ViewHolder(v);
        }

        @Override
        public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
            Video item = mList.get(position);

            boolean isDark = ThemeManager.getInstance(holder.itemView.getContext()).isBlackTheme();
            if (holder.cardView != null) {
                holder.cardView.setCardBackgroundColor(isDark ? 0xFF16181F : 0xFFFFFFFF);
            }
            holder.title.setTextColor(isDark ? 0xFFFFFFFF : 0xFF111318);
            holder.subtitle.setTextColor(isDark ? 0xFF8E929B : 0xFF5A6070);
            LucentTouchUtils.applyCardTouchFeedback(holder.itemView, holder.cardView);

            if (item instanceof Episode ep) {
                String showName = ep.getShowName();
                String epInfo = "S" + ep.getSeasonNumber() + ":E" + ep.getEpisodeNumber();
                if (showName != null && !showName.trim().isEmpty()) {
                    holder.title.setText(showName);
                    holder.subtitle.setText(epInfo
                            + (item.getName() != null && !item.getName().isEmpty() ? " • " + item.getName() : ""));
                } else {
                    holder.title.setText(item.getName());
                    holder.subtitle.setText(epInfo);
                }
            } else {
                holder.title.setText(item.getName());
                int itemYear = (item instanceof Movie) ? ((Movie) item).getYear() : 0;
                holder.subtitle.setText(itemYear > 0 ? String.valueOf(itemYear) : "");
            }

            // Thumbnail (prefer episode still poster for series episodes)
            Uri thumbUri = null;
            if (item instanceof Episode ep) {
                thumbUri = ep.getPictureUri();
            }
            if (thumbUri == null) {
                BaseTags tags = null;
                try {
                    tags = item.getFullScraperTags(getContext());
                } catch (Throwable ignored) {
                }

                if (tags != null && tags.getDefaultBackdrop() != null) {
                    ScraperImage defaultBackdrop = tags.getDefaultBackdrop();
                    File f = defaultBackdrop.getLargeFileF();
                    if (f != null && f.exists()) {
                        thumbUri = Uri.fromFile(f);
                    } else {
                        String url = defaultBackdrop.getLargeUrl();
                        if (url != null)
                            thumbUri = Uri.parse(url);
                    }
                }
            }
            if (thumbUri == null) {
                thumbUri = item.getPosterUri();
            }
            if (thumbUri == null && item.getId() >= 0) {
                thumbUri = ThumbnailRequestHandler.buildUri(item.getId());
            }

            if (thumbUri != null) {
                Picasso.get().load(thumbUri).placeholder(R.drawable.filetype_new_video)
                        .error(R.drawable.filetype_new_video).into(holder.backdrop);
            } else {
                holder.backdrop.setImageResource(R.drawable.filetype_new_video);
            }

            // Progress & Timestamp
            int resume = item.getResumeMs() > 0 ? item.getResumeMs() : item.getRemoteResumeMs();
            int dur = item.getDurationMs();
            if (dur > 0 && resume > 0) {
                int progress = (int) ((resume * 100L) / dur);
                holder.progressBar.setMax(100);
                holder.progressBar.setProgress(Math.max(2, Math.min(100, progress)));
                holder.timeRemaining.setText(formatDuration(resume) + " / " + formatDuration(dur));
                holder.timeRemaining.setVisibility(View.VISIBLE);
                holder.progressBar.setVisibility(View.VISIBLE);
            } else {
                holder.progressBar.setVisibility(View.GONE);
                holder.timeRemaining.setText(dur > 0 ? formatDuration(dur) : "");
                holder.timeRemaining.setVisibility(dur > 0 ? View.VISIBLE : View.GONE);
            }

            LucentTouchUtils.applyCardTouchFeedback(holder.itemView, holder.cardView);
            holder.itemView.setOnClickListener(v -> {
                if (getContext() != null) {
                    PlaybackQueueHelper.prepareQueueForVideo(getContext(), item);
                    PlayUtils.startVideo(getContext(), item, PlayerActivity.RESUME_FROM_LAST_POS, false,
                            (int) item.getResumeMs(), null, -1);
                }
            });
            holder.itemView.setOnLongClickListener(v -> {
                LucentItemActionDialog.show(v.getContext(), item, true, () -> {
                    if (isAdded()) restartAllLoaders();
                });
                return true;
            });
        }

        @Override
        public int getItemCount() {
            return mList.size();
        }

        class ViewHolder extends RecyclerView.ViewHolder {
            CardView cardView;
            ImageView backdrop;
            ImageView playIcon;
            TextView timeRemaining;
            ProgressBar progressBar;
            TextView title;
            TextView subtitle;

            ViewHolder(@NonNull View v) {
                super(v);
                cardView = v.findViewById(R.id.card_view);
                backdrop = v.findViewById(R.id.card_backdrop);
                playIcon = v.findViewById(R.id.card_play_icon);
                timeRemaining = v.findViewById(R.id.card_time_remaining);
                progressBar = v.findViewById(R.id.card_progress_bar);
                title = v.findViewById(R.id.card_title);
                subtitle = v.findViewById(R.id.card_subtitle);
            }
        }
    }

    // ==========================================
    // Unified Progress & Unwatched Badge Binder for all Video, Show & Collection cards
    // ==========================================
    public static void bindProgressAndBadge(ProgressBar progressBar, ImageView unwatchedBadge, Object obj) {
        if (progressBar == null) return;
        if (obj instanceof Video v) {
            boolean isWatched = v.isWatched();
            int resume = v.getResumeMs() > 0 ? v.getResumeMs() : v.getRemoteResumeMs();
            int dur = v.getDurationMs();
            if (isWatched) {
                progressBar.setMax(100);
                progressBar.setProgress(100);
                progressBar.setVisibility(View.VISIBLE);
                if (unwatchedBadge != null) unwatchedBadge.setVisibility(View.GONE);
            } else if (dur > 0 && resume > 0) {
                int pct = Math.max(2, Math.min(100, (int) ((resume * 100L) / dur)));
                progressBar.setMax(100);
                progressBar.setProgress(pct);
                progressBar.setVisibility(View.VISIBLE);
                if (unwatchedBadge != null) unwatchedBadge.setVisibility(View.GONE);
            } else {
                progressBar.setVisibility(View.GONE);
                if (unwatchedBadge != null) unwatchedBadge.setVisibility(View.VISIBLE);
            }
        } else if (obj instanceof Tvshow show) {
            int total = show.getEpisodeCount();
            int watched = show.getEpisodeWatchedCount();
            boolean isWatched = show.isWatched() || (total > 0 && watched >= total);
            if (!isWatched && total == 0 && show.getOnlineId() > 0) {
                com.archos.mediacenter.video.sync.FirebaseSyncManager fsm =
                        com.archos.mediacenter.video.sync.FirebaseSyncManager.getInstance();
                if (fsm != null && fsm.getCachedWatchedCountForShow(show.getOnlineId()) > 0) {
                    isWatched = true;
                }
            }
            if (isWatched) {
                progressBar.setMax(100);
                progressBar.setProgress(100);
                progressBar.setVisibility(View.VISIBLE);
                if (unwatchedBadge != null) unwatchedBadge.setVisibility(View.GONE);
            } else if (total > 0 && watched > 0) {
                int pct = Math.max(2, Math.min(100, (int) ((watched * 100L) / total)));
                progressBar.setMax(100);
                progressBar.setProgress(pct);
                progressBar.setVisibility(View.VISIBLE);
                if (unwatchedBadge != null) unwatchedBadge.setVisibility(View.GONE);
            } else {
                progressBar.setVisibility(View.GONE);
                if (unwatchedBadge != null) unwatchedBadge.setVisibility(View.VISIBLE);
            }
        } else if (obj instanceof Collection coll) {
            int total = coll.getMovieCollectionCount();
            if (total <= 0) total = coll.getCollectionCount();
            int watched = coll.getMovieCollectionWatchedCount();
            boolean isWatched = coll.isWatched() || (total > 0 && watched >= total);
            if (isWatched) {
                progressBar.setMax(100);
                progressBar.setProgress(100);
                progressBar.setVisibility(View.VISIBLE);
                if (unwatchedBadge != null) unwatchedBadge.setVisibility(View.GONE);
            } else if (total > 0 && watched > 0) {
                int pct = Math.max(2, Math.min(100, (int) ((watched * 100L) / total)));
                progressBar.setMax(100);
                progressBar.setProgress(pct);
                progressBar.setVisibility(View.VISIBLE);
                if (unwatchedBadge != null) unwatchedBadge.setVisibility(View.GONE);
            } else {
                progressBar.setVisibility(View.GONE);
                if (unwatchedBadge != null) unwatchedBadge.setVisibility(View.GONE);
            }
        } else {
            progressBar.setVisibility(View.GONE);
        }
    }

    // ==========================================
    // 2. Unified Poster Adapter (for Collective Recently Added)
    // ==========================================
    private class UnifiedPosterAdapter extends RecyclerView.Adapter<UnifiedPosterAdapter.ViewHolder> {
        private final List<Object> mList;
        private final String mWidgetId;
        private final String mWidgetTitle;
        private boolean mIsLoadingMore = false;

        UnifiedPosterAdapter(List<Object> list, String widgetId, String widgetTitle) {
            this.mList = list;
            this.mWidgetId = widgetId;
            this.mWidgetTitle = widgetTitle;
            setHasStableIds(true);
        }

        public void setLoadingMore(boolean loading) {
            if (mIsLoadingMore == loading) return;
            mIsLoadingMore = loading;
            if (loading) {
                notifyItemInserted(mList.size());
            } else {
                notifyItemRemoved(mList.size());
            }
        }

        @Override
        public long getItemId(int position) {
            if (position == mList.size() && mIsLoadingMore) {
                return -999L;
            }
            if (position >= 0 && position < mList.size()) {
                Object obj = mList.get(position);
                return getMediaUniqueKey(obj).hashCode();
            }
            return RecyclerView.NO_ID;
        }

        @Override
        public int getItemCount() {
            return mList.size() + (mIsLoadingMore ? 1 : 0);
        }

        @Override
        public int getItemViewType(int position) {
            if (position == mList.size() && mIsLoadingMore) {
                return 999;
            }
            return 0;
        }

        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            if (viewType == 999) {
                View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.lucent_item_poster_card_loading, parent, false);
                return new ViewHolder(v);
            }
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.lucent_item_poster_card, parent, false);
            return new ViewHolder(v);
        }

        @Override
        public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
            if (position >= mList.size()) return;
            Object obj = mList.get(position);

            boolean isDark = ThemeManager.getInstance(holder.itemView.getContext()).isBlackTheme();
            if (holder.cardView != null) {
                holder.cardView.setCardBackgroundColor(isDark ? 0xFF16181F : 0xFFFFFFFF);
            }
            holder.title.setTextColor(isDark ? 0xFFFFFFFF : 0xFF111318);
            holder.subtitle.setTextColor(isDark ? 0xFF8E929B : 0xFF5A6070);
            LucentTouchUtils.applyCardTouchFeedback(holder.itemView, holder.cardView);

            if (obj instanceof Collection coll) {
                long collId = coll.getCollectionId();
                String title = coll.getName();
                if (title == null || title.trim().isEmpty() || "null".equalsIgnoreCase(title.trim())) {
                    title = LucentArtworkCache.getCollectionTitle(holder.itemView.getContext(), collId);
                }
                if (title != null && !title.trim().isEmpty() && !"null".equalsIgnoreCase(title.trim())) {
                    coll.setName(title);
                    holder.title.setText(title);
                } else {
                    holder.title.setText("Collection");
                    LucentArtworkCache.fetchCollectionInfoFromTmdb(holder.itemView.getContext(), collId, (tmdbTitle, tmdbOverview, tmdbPoster) -> {
                        if (tmdbTitle != null && !tmdbTitle.trim().isEmpty()) {
                            coll.setName(tmdbTitle);
                            if (holder.getBindingAdapterPosition() != RecyclerView.NO_POSITION) {
                                holder.title.setText(tmdbTitle);
                            }
                        }
                        if (tmdbPoster != null && !tmdbPoster.trim().isEmpty() && coll.getPosterUri() == null) {
                            coll.setPosterUri(Uri.parse(tmdbPoster));
                            if (holder.getBindingAdapterPosition() != RecyclerView.NO_POSITION) {
                                Picasso.get().load(Uri.parse(tmdbPoster))
                                        .placeholder(R.drawable.filetype_new_video)
                                        .error(R.drawable.filetype_new_video)
                                        .into(holder.poster);
                            }
                        }
                    });
                }
                int count = coll.getMovieCollectionCount();
                if (count <= 0)
                    count = coll.getCollectionCount();
                String sub = count > 1 ? (count + " Movies") : (count + " Movie");
                holder.subtitle.setText(sub);
                bindProgressAndBadge(holder.progressBar, holder.unwatchedBadge, coll);
                if (holder.collectionBadge != null) {
                    holder.collectionBadge.setVisibility(View.VISIBLE);
                }

                Uri posterUri = LucentArtworkCache.resolveThumbnailUri(
                        holder.itemView.getContext(), "collection", collId, coll.getPosterUri());
                if (posterUri == null)
                    posterUri = coll.getBackdropUri();
                if (posterUri == null) {
                    String cachedThumb = LucentArtworkCache.getCollectionThumbnail(holder.itemView.getContext(),
                            coll.getCollectionId());
                    if (cachedThumb != null)
                        posterUri = Uri.parse(cachedThumb);
                }
                if (posterUri != null) {
                    Picasso.get().load(posterUri).placeholder(R.drawable.filetype_new_video)
                            .error(R.drawable.filetype_new_video).into(holder.poster);
                } else {
                    holder.poster.setImageResource(R.drawable.filetype_new_video);
                }

                holder.itemView.setOnClickListener(v -> {
                    VideoInfoActivity.startInstanceForCollection(v.getContext(), coll.getCollectionId(), coll.getName(),
                            mWidgetId, mWidgetTitle);
                });
                holder.itemView.setOnLongClickListener(v -> {
                    LucentItemActionDialog.show(v.getContext(), coll, () -> {
                        if (isAdded()) restartAllLoaders();
                    });
                    return true;
                });
                return;
            }

            if (holder.collectionBadge != null) {
                holder.collectionBadge.setVisibility(View.GONE);
            }

            if (obj instanceof Tvshow) {
                Tvshow item = (Tvshow) obj;
                holder.title.setText(item.getName());
                holder.subtitle.setText(item.getSubtitleWithRating());
            if (item.getOnlineId() > 0 && item.getSeasonCount() <= 1 && !item.isMiniseries()) {
                com.archos.mediacenter.video.utils.MiniseriesHelper.isMiniseries(
                        item.getOnlineId(), item.getName(), null, null,
                        () -> {
                            if (holder.getBindingAdapterPosition() != RecyclerView.NO_POSITION) {
                                holder.subtitle.setText(item.getSubtitleWithRating());
                            }
                        });
            }

                Uri posterUri = LucentArtworkCache.resolveThumbnailUri(
                        holder.itemView.getContext(), "tv", item.getOnlineId(), item.getPosterUri());
                if (posterUri == null && item.getOnlineId() > 0 && holder.itemView.getContext() != null) {
                    String heroPoster = com.archos.mediacenter.video.utils.LucentArtworkCache.getHeroUrl(holder.itemView.getContext(), "tv", item.getOnlineId(), true);
                    if (heroPoster != null && !heroPoster.isEmpty()) {
                        posterUri = Uri.parse(heroPoster);
                    }
                }
                if (posterUri == null && item.getTvshowId() >= 0) {
                    posterUri = ThumbnailRequestHandler.buildUri(item.getTvshowId());
                }
                if (posterUri != null) {
                    Picasso.get().load(posterUri).placeholder(R.drawable.filetype_new_video)
                            .error(R.drawable.filetype_new_video).into(holder.poster);
                } else {
                    holder.poster.setImageResource(R.drawable.filetype_new_video);
                }

                if (item.getOnlineId() > 0) {
                    com.archos.mediacenter.video.sync.FirebaseSyncManager fsm = com.archos.mediacenter.video.sync.FirebaseSyncManager.getInstance();
                    if (fsm != null) {
                        if (item.getPosterUri() == null) {
                            fsm.hydrateShowMetadata(item.getOnlineId());
                        }
                        fsm.prefetchActiveSeasonForShow(item.getOnlineId(), item.getSeasonCount());
                    }
                }

                bindProgressAndBadge(holder.progressBar, holder.unwatchedBadge, item);

                holder.itemView.setOnClickListener(v -> openTvshow(item, mWidgetId, mWidgetTitle));
                holder.itemView.setOnLongClickListener(v -> {
                    LucentItemActionDialog.show(v.getContext(), item, () -> {
                        if (isAdded()) restartAllLoaders();
                    });
                    return true;
                });

            } else if (obj instanceof Video) {
                Video item = (Video) obj;
                holder.title.setText(item.getName());
                int itemYear = 0;
                float rating = 0f;
                if (item instanceof Movie movieItem) {
                    itemYear = movieItem.getYear();
                    rating = movieItem.getRating();
                    if (rating <= 0 && movieItem.getOnlineId() > 0 && holder.itemView.getContext() != null) {
                        rating = LucentArtworkCache.getTmdbRating(holder.itemView.getContext(), "movie", movieItem.getOnlineId());
                    }
                }
                holder.subtitle.setText(formatMovieSubtitle(itemYear, rating));

                String thumbType = (item instanceof Episode) ? "tv" : "movie";
                Uri posterUri = LucentArtworkCache.resolveThumbnailUri(
                        holder.itemView.getContext(), thumbType, item.getOnlineId(), item.getPosterUri());
                if (posterUri == null && item.getId() >= 0) {
                    posterUri = ThumbnailRequestHandler.buildUri(item.getId());
                }
                if (posterUri != null) {
                    Picasso.get().load(posterUri).placeholder(R.drawable.filetype_new_video)
                            .error(R.drawable.filetype_new_video).into(holder.poster);
                } else {
                    holder.poster.setImageResource(R.drawable.filetype_new_video);
                }

                bindProgressAndBadge(holder.progressBar, holder.unwatchedBadge, item);

                holder.itemView.setOnClickListener(v -> openVideo(item, mWidgetId, mWidgetTitle));
                holder.itemView.setOnLongClickListener(v -> {
                    LucentItemActionDialog.show(v.getContext(), item, () -> {
                        if (isAdded()) restartAllLoaders();
                    });
                    return true;
                });
            }
        }



        class ViewHolder extends RecyclerView.ViewHolder {
            CardView cardView;
            ImageView poster;
            ImageView unwatchedBadge;
            ImageView collectionBadge;
            ProgressBar progressBar;
            TextView title;
            TextView subtitle;

            ViewHolder(@NonNull View v) {
                super(v);
                cardView = v.findViewById(R.id.card_view);
                poster = v.findViewById(R.id.card_poster);
                unwatchedBadge = v.findViewById(R.id.card_unwatched_badge);
                collectionBadge = v.findViewById(R.id.card_collection_badge);
                progressBar = v.findViewById(R.id.card_progress_bar);
                title = v.findViewById(R.id.card_title);
                subtitle = v.findViewById(R.id.card_subtitle);
            }
        }
    }

    // ==========================================
    // 3. Poster Adapter (Movies & Unwatched)
    // ==========================================
    private class PosterAdapter extends RecyclerView.Adapter<PosterAdapter.ViewHolder> {
        private final List<? extends Base> mList;
        private final String mWidgetId;
        private final String mWidgetTitle;
        private boolean mIsLoadingMore = false;

        PosterAdapter(List<? extends Base> list, String widgetId, String widgetTitle) {
            this.mList = list;
            this.mWidgetId = widgetId;
            this.mWidgetTitle = widgetTitle;
        }

        public void setLoadingMore(boolean loading) {
            if (mIsLoadingMore == loading) return;
            mIsLoadingMore = loading;
            if (loading) {
                notifyItemInserted(mList.size());
            } else {
                notifyItemRemoved(mList.size());
            }
        }

        @Override
        public int getItemCount() {
            return mList.size() + (mIsLoadingMore ? 1 : 0);
        }

        @Override
        public int getItemViewType(int position) {
            if (position == mList.size() && mIsLoadingMore) {
                return 999;
            }
            return 0;
        }

        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            if (viewType == 999) {
                View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.lucent_item_poster_card_loading, parent, false);
                return new ViewHolder(v);
            }
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.lucent_item_poster_card, parent, false);
            return new ViewHolder(v);
        }

        @Override
        public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
            if (position >= mList.size()) return;
            Base item = mList.get(position);
            holder.title.setText(item.getName());

            boolean isDark = ThemeManager.getInstance(holder.itemView.getContext()).isBlackTheme();
            if (holder.cardView != null) {
                holder.cardView.setCardBackgroundColor(isDark ? 0xFF16181F : 0xFFFFFFFF);
            }
            holder.title.setTextColor(isDark ? 0xFFFFFFFF : 0xFF111318);
            holder.subtitle.setTextColor(isDark ? 0xFF8E929B : 0xFF5A6070);
            LucentTouchUtils.applyCardTouchFeedback(holder.itemView, holder.cardView);

            if (item instanceof Collection coll) {
                long collId = coll.getCollectionId();
                String title = coll.getName();
                if (title == null || title.trim().isEmpty() || "null".equalsIgnoreCase(title.trim())) {
                    title = LucentArtworkCache.getCollectionTitle(holder.itemView.getContext(), collId);
                }
                if (title != null && !title.trim().isEmpty() && !"null".equalsIgnoreCase(title.trim())) {
                    coll.setName(title);
                    holder.title.setText(title);
                } else {
                    holder.title.setText("Collection");
                    LucentArtworkCache.fetchCollectionInfoFromTmdb(holder.itemView.getContext(), collId, (tmdbTitle, tmdbOverview, tmdbPoster) -> {
                        if (tmdbTitle != null && !tmdbTitle.trim().isEmpty()) {
                            coll.setName(tmdbTitle);
                            if (holder.getBindingAdapterPosition() != RecyclerView.NO_POSITION) {
                                holder.title.setText(tmdbTitle);
                            }
                        }
                        if (tmdbPoster != null && !tmdbPoster.trim().isEmpty() && coll.getPosterUri() == null) {
                            coll.setPosterUri(Uri.parse(tmdbPoster));
                            if (holder.getBindingAdapterPosition() != RecyclerView.NO_POSITION) {
                                Picasso.get().load(Uri.parse(tmdbPoster))
                                        .placeholder(R.drawable.filetype_new_video)
                                        .error(R.drawable.filetype_new_video)
                                        .into(holder.poster);
                            }
                        }
                    });
                }
                int count = coll.getMovieCollectionCount();
                if (count <= 0)
                    count = coll.getCollectionCount();
                String sub = count > 1 ? (count + " Movies") : (count + " Movie");
                holder.subtitle.setText(sub);
                bindProgressAndBadge(holder.progressBar, holder.unwatchedBadge, coll);
                if (holder.collectionBadge != null) {
                    holder.collectionBadge.setVisibility(View.VISIBLE);
                }

                Uri posterUri = LucentArtworkCache.resolveThumbnailUri(
                        holder.itemView.getContext(), "collection", collId, coll.getPosterUri());
                if (posterUri == null)
                    posterUri = coll.getBackdropUri();
                if (posterUri == null) {
                    String cachedThumb = LucentArtworkCache.getCollectionThumbnail(holder.itemView.getContext(),
                            coll.getCollectionId());
                    if (cachedThumb != null)
                        posterUri = Uri.parse(cachedThumb);
                }
                if (posterUri != null) {
                    Picasso.get().load(posterUri).placeholder(R.drawable.filetype_new_video)
                            .error(R.drawable.filetype_new_video).into(holder.poster);
                } else {
                    holder.poster.setImageResource(R.drawable.filetype_new_video);
                }

                holder.itemView.setOnClickListener(v -> {
                    VideoInfoActivity.startInstanceForCollection(v.getContext(), coll.getCollectionId(), coll.getName(),
                            mWidgetId, mWidgetTitle);
                });
                holder.itemView.setOnLongClickListener(v -> {
                    LucentItemActionDialog.show(v.getContext(), coll, () -> {
                        if (isAdded()) restartAllLoaders();
                    });
                    return true;
                });
                return;
            }

            if (holder.collectionBadge != null) {
                holder.collectionBadge.setVisibility(View.GONE);
            }

            if (item instanceof Video video) {
                int itemYear = 0;
                float rating = 0f;
                if (video instanceof Movie movieItem) {
                    itemYear = movieItem.getYear();
                    rating = movieItem.getRating();
                    if (rating <= 0 && movieItem.getOnlineId() > 0 && holder.itemView.getContext() != null) {
                        rating = LucentArtworkCache.getTmdbRating(holder.itemView.getContext(), "movie", movieItem.getOnlineId());
                    }
                }
                holder.subtitle.setText(formatMovieSubtitle(itemYear, rating));

                Uri posterUri = video.getPosterUri();
                if (posterUri == null && video.getId() >= 0) {
                    posterUri = ThumbnailRequestHandler.buildUri(video.getId());
                }
                if (posterUri != null) {
                    Picasso.get().load(posterUri).placeholder(R.drawable.filetype_new_video)
                            .error(R.drawable.filetype_new_video).into(holder.poster);
                } else {
                    holder.poster.setImageResource(R.drawable.filetype_new_video);
                }

                // Unwatched corner cap & bottom progress bar
                bindProgressAndBadge(holder.progressBar, holder.unwatchedBadge, video);

                holder.itemView.setOnClickListener(v -> openVideo(video, mWidgetId, mWidgetTitle));
                holder.itemView.setOnLongClickListener(v -> {
                    LucentItemActionDialog.show(v.getContext(), video, () -> {
                        if (isAdded()) restartAllLoaders();
                    });
                    return true;
                });
            }
        }



        class ViewHolder extends RecyclerView.ViewHolder {
            CardView cardView;
            ImageView poster;
            ImageView unwatchedBadge;
            ImageView collectionBadge;
            ProgressBar progressBar;
            TextView title;
            TextView subtitle;

            ViewHolder(@NonNull View v) {
                super(v);
                cardView = v.findViewById(R.id.card_view);
                poster = v.findViewById(R.id.card_poster);
                unwatchedBadge = v.findViewById(R.id.card_unwatched_badge);
                collectionBadge = v.findViewById(R.id.card_collection_badge);
                progressBar = v.findViewById(R.id.card_progress_bar);
                title = v.findViewById(R.id.card_title);
                subtitle = v.findViewById(R.id.card_subtitle);
            }
        }
    }

    // ==========================================
    // 4. Top Rated Adapter (Shows Rating in Subtitle)
    // ==========================================
    private class TopRatedAdapter extends RecyclerView.Adapter<TopRatedAdapter.ViewHolder> {
        private final List<Video> mList;

        TopRatedAdapter(List<Video> list) {
            this.mList = list;
        }

        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.lucent_item_poster_card, parent, false);
            return new ViewHolder(v);
        }

        @Override
        public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
            Video item = mList.get(position);
            holder.title.setText(item.getName());

            boolean isDark = ThemeManager.getInstance(holder.itemView.getContext()).isBlackTheme();
            if (holder.cardView != null) {
                holder.cardView.setCardBackgroundColor(isDark ? 0xFF16181F : 0xFFFFFFFF);
            }
            holder.title.setTextColor(isDark ? 0xFFFFFFFF : 0xFF111318);
            holder.subtitle.setTextColor(isDark ? 0xFF8E929B : 0xFF5A6070);
            LucentTouchUtils.applyCardTouchFeedback(holder.itemView, holder.cardView);

            int itemYear = 0;
            float rating = 0;
            if (item instanceof Movie movieItem) {
                itemYear = movieItem.getYear();
                rating = movieItem.getRating();
                if (rating <= 0 && movieItem.getOnlineId() > 0 && holder.itemView.getContext() != null) {
                    rating = LucentArtworkCache.getTmdbRating(holder.itemView.getContext(), "movie", movieItem.getOnlineId());
                }
            }
            holder.subtitle.setText(formatMovieSubtitle(itemYear, rating));

            Uri posterUri = item.getPosterUri();
            if (posterUri == null && item.getId() >= 0) {
                posterUri = ThumbnailRequestHandler.buildUri(item.getId());
            }
            if (posterUri != null) {
                Picasso.get().load(posterUri).placeholder(R.drawable.filetype_new_video)
                        .error(R.drawable.filetype_new_video).into(holder.poster);
            } else {
                holder.poster.setImageResource(R.drawable.filetype_new_video);
            }

            bindProgressAndBadge(holder.progressBar, holder.unwatchedBadge, item);

            holder.itemView
                    .setOnClickListener(v -> openVideo(item, LucentWidgetManager.ID_TOP_RATED, "Top Rated Films"));
            holder.itemView.setOnLongClickListener(v -> {
                LucentItemActionDialog.show(v.getContext(), item, () -> {
                    if (isAdded()) restartAllLoaders();
                });
                return true;
            });
        }

        @Override
        public int getItemCount() {
            return mList.size();
        }

        class ViewHolder extends RecyclerView.ViewHolder {
            CardView cardView;
            ImageView poster;
            ImageView unwatchedBadge;
            ImageView collectionBadge;
            ProgressBar progressBar;
            TextView title;
            TextView subtitle;

            ViewHolder(@NonNull View v) {
                super(v);
                cardView = v.findViewById(R.id.card_view);
                poster = v.findViewById(R.id.card_poster);
                unwatchedBadge = v.findViewById(R.id.card_unwatched_badge);
                collectionBadge = v.findViewById(R.id.card_collection_badge);
                progressBar = v.findViewById(R.id.card_progress_bar);
                title = v.findViewById(R.id.card_title);
                subtitle = v.findViewById(R.id.card_subtitle);
            }
        }
    }

    // ==========================================
    // 5. Tvshow Adapter (2:3 Poster Cards)
    // ==========================================
    private class TvshowAdapter extends RecyclerView.Adapter<TvshowAdapter.ViewHolder> {
        private final List<Tvshow> mList;
        private boolean mIsLoadingMore = false;

        TvshowAdapter(List<Tvshow> list) {
            this.mList = list;
        }

        public void setLoadingMore(boolean loading) {
            if (mIsLoadingMore == loading) return;
            mIsLoadingMore = loading;
            if (loading) {
                notifyItemInserted(mList.size());
            } else {
                notifyItemRemoved(mList.size());
            }
        }

        @Override
        public int getItemCount() {
            return mList.size() + (mIsLoadingMore ? 1 : 0);
        }

        @Override
        public int getItemViewType(int position) {
            if (position == mList.size() && mIsLoadingMore) {
                return 999;
            }
            return 0;
        }

        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            if (viewType == 999) {
                View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.lucent_item_poster_card_loading, parent, false);
                return new ViewHolder(v);
            }
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.lucent_item_poster_card, parent, false);
            return new ViewHolder(v);
        }

        @Override
        public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
            if (position >= mList.size()) return;
            Tvshow item = mList.get(position);
            holder.title.setText(item.getName());

            boolean isDark = ThemeManager.getInstance(holder.itemView.getContext()).isBlackTheme();
            if (holder.cardView != null) {
                holder.cardView.setCardBackgroundColor(isDark ? 0xFF16181F : 0xFFFFFFFF);
            }
            holder.title.setTextColor(isDark ? 0xFFFFFFFF : 0xFF111318);
            holder.subtitle.setTextColor(isDark ? 0xFF8E929B : 0xFF5A6070);
            LucentTouchUtils.applyCardTouchFeedback(holder.itemView, holder.cardView);

            holder.subtitle.setText(item.getSubtitleWithRating());
            if (item.getOnlineId() > 0 && item.getSeasonCount() <= 1 && !item.isMiniseries()) {
                com.archos.mediacenter.video.utils.MiniseriesHelper.isMiniseries(
                        item.getOnlineId(), item.getName(), null, null,
                        () -> {
                            if (holder.getBindingAdapterPosition() != RecyclerView.NO_POSITION) {
                                holder.subtitle.setText(item.getSubtitleWithRating());
                            }
                        });
            }

            Uri posterUri = item.getPosterUri();
            if (posterUri == null && item.getOnlineId() > 0 && holder.itemView.getContext() != null) {
                String heroPoster = com.archos.mediacenter.video.utils.LucentArtworkCache.getHeroUrl(holder.itemView.getContext(), "tv", item.getOnlineId(), true);
                if (heroPoster != null && !heroPoster.isEmpty()) {
                    posterUri = Uri.parse(heroPoster);
                }
            }
            if (posterUri == null && item.getTvshowId() >= 0) {
                posterUri = ThumbnailRequestHandler.buildUri(item.getTvshowId());
            }
            if (posterUri != null) {
                Picasso.get().load(posterUri).placeholder(R.drawable.filetype_new_video)
                        .error(R.drawable.filetype_new_video).into(holder.poster);
            } else {
                holder.poster.setImageResource(R.drawable.filetype_new_video);
            }

            if (item.getPosterUri() == null && item.getOnlineId() > 0) {
                com.archos.mediacenter.video.sync.FirebaseSyncManager fsm = com.archos.mediacenter.video.sync.FirebaseSyncManager.getInstance();
                if (fsm != null) {
                    fsm.hydrateShowMetadata(item.getOnlineId());
                }
            }

            bindProgressAndBadge(holder.progressBar, holder.unwatchedBadge, item);

            holder.itemView.setOnClickListener(v -> openTvshow(item, LucentWidgetManager.ID_TVSHOWS, "TV Shows"));
            holder.itemView.setOnLongClickListener(v -> {
                LucentItemActionDialog.show(v.getContext(), item, () -> {
                    if (isAdded()) restartAllLoaders();
                });
                return true;
            });
        }



        class ViewHolder extends RecyclerView.ViewHolder {
            CardView cardView;
            ImageView poster;
            ImageView unwatchedBadge;
            ImageView collectionBadge;
            ProgressBar progressBar;
            TextView title;
            TextView subtitle;

            ViewHolder(@NonNull View v) {
                super(v);
                cardView = v.findViewById(R.id.card_view);
                poster = v.findViewById(R.id.card_poster);
                unwatchedBadge = v.findViewById(R.id.card_unwatched_badge);
                collectionBadge = v.findViewById(R.id.card_collection_badge);
                progressBar = v.findViewById(R.id.card_progress_bar);
                title = v.findViewById(R.id.card_title);
                subtitle = v.findViewById(R.id.card_subtitle);
            }
        }
    }

    // ==========================================
    // 6. Genre Adapter (Landscape Colorful Cards)
    // ==========================================
    private class GenreAdapter extends RecyclerView.Adapter<GenreAdapter.ViewHolder> {
        private final List<GenreItem> mList;

        GenreAdapter(List<GenreItem> list) {
            this.mList = list;
        }

        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.lucent_item_genre_card, parent, false);
            return new ViewHolder(v);
        }

        @Override
        public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
            GenreItem item = mList.get(position);
            holder.title.setText(item.name);

            boolean isDark = ThemeManager.getInstance(holder.itemView.getContext()).isBlackTheme();
            if (holder.cardView != null) {
                holder.cardView.setCardBackgroundColor(isDark ? 0xFF1A1D24 : 0xFFFFFFFF);
            }

            Uri uri = item.customBackdropUri;
            String imagePath = null;
            if (uri == null) {
                imagePath = (item.backdropFile != null && !item.backdropFile.isEmpty())
                        ? item.backdropFile
                        : item.posterFile;
                if (imagePath == null || imagePath.isEmpty()) {
                    imagePath = findBackdropForGenre(item.name);
                }
                uri = LucentGenreThemeHelper.resolveMediaUri(imagePath);
            }

            // Check if gradient is already cached from palette extraction
            final String cacheKey = uri != null ? uri.toString() : (imagePath != null ? imagePath : item.name);
            android.graphics.drawable.GradientDrawable cachedGrad = LucentGenreThemeHelper.getCachedGradient(cacheKey);
            if (cachedGrad != null) {
                holder.overlay.setBackground(cachedGrad);
            } else {
                holder.overlay.setBackground(LucentGenreThemeHelper.getGenreGradient(item.name));
            }

            if (uri != null) {
                Picasso.get().load(uri)
                        .placeholder(R.drawable.filetype_new_video)
                        .error(R.drawable.filetype_new_video)
                        .into(holder.backdrop, new com.squareup.picasso.Callback() {
                            @Override
                            public void onSuccess() {
                                android.graphics.drawable.Drawable d = holder.backdrop.getDrawable();
                                if (d instanceof android.graphics.drawable.BitmapDrawable bd) {
                                    android.graphics.Bitmap bmp = bd.getBitmap();
                                    if (bmp != null && !bmp.isRecycled()) {
                                        LucentGenreThemeHelper.extractGradientFromBitmap(bmp, cacheKey, item.name,
                                                gradient -> {
                                                    if (gradient != null && holder
                                                            .getBindingAdapterPosition() != RecyclerView.NO_POSITION) {
                                                        holder.overlay.setBackground(gradient);
                                                    }
                                                });
                                    }
                                }
                            }

                            @Override
                            public void onError(Exception e) {
                                // Keep default curated gradient
                            }
                        });
            } else {
                holder.backdrop.setImageResource(R.drawable.filetype_new_video);
            }

            holder.itemView.setOnClickListener(v -> openGenre(item));
        }

        @Override
        public int getItemCount() {
            return mList.size();
        }

        class ViewHolder extends RecyclerView.ViewHolder {
            CardView cardView;
            ImageView backdrop;
            View overlay;
            TextView title;

            ViewHolder(@NonNull View v) {
                super(v);
                cardView = v.findViewById(R.id.card_view);
                backdrop = v.findViewById(R.id.genre_backdrop);
                overlay = v.findViewById(R.id.genre_overlay);
                title = v.findViewById(R.id.genre_title);
            }
        }
    }

    // Genre Item Model
    public static class GenreItem {
        public final long genreId;
        public final String name;
        public final String movieIds;
        public final String posterFile;
        public final String backdropFile;
        public int movieCount;
        public int showCount;
        public Uri customBackdropUri;

        public GenreItem(long genreId, String name, String movieIds, String posterFile, String backdropFile) {
            this(genreId, name, movieIds, posterFile, backdropFile, 0, 0);
        }

        public GenreItem(long genreId, String name, String movieIds, String posterFile, String backdropFile,
                int movieCount, int showCount) {
            this.genreId = genreId;
            this.name = name;
            this.movieIds = movieIds;
            this.posterFile = posterFile;
            this.backdropFile = backdropFile;
            this.movieCount = movieCount;
            this.showCount = showCount;
        }

        public String getFormattedDetailedCount() {
            if (movieCount > 0 && showCount > 0) {
                return movieCount + (movieCount > 1 ? " Movies" : " Movie") + " • " + showCount + " Series";
            } else if (movieCount > 0) {
                return movieCount + (movieCount > 1 ? " Movies" : " Movie");
            } else if (showCount > 0) {
                return showCount + " Series";
            } else {
                return "Explore Titles";
            }
        }
    }
}
