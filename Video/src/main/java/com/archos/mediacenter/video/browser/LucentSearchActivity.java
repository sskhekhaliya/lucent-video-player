package com.archos.mediacenter.video.browser;

import android.app.Activity;
import android.app.SearchManager;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognizerIntent;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.cardview.widget.CardView;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.archos.mediacenter.video.R;
import com.archos.mediacenter.video.browser.adapters.mappers.TvshowCursorMapper;
import com.archos.mediacenter.video.browser.adapters.mappers.VideoCursorMapper;
import com.archos.mediacenter.video.browser.adapters.object.Base;
import com.archos.mediacenter.video.browser.adapters.object.Episode;
import com.archos.mediacenter.video.browser.adapters.object.Movie;
import com.archos.mediacenter.video.browser.adapters.object.Tvshow;
import com.archos.mediacenter.video.browser.adapters.object.Video;
import com.archos.mediacenter.video.browser.loader.AllTvshowsLoader;
import com.archos.mediacenter.video.browser.loader.SearchVideoLoader;
import com.archos.mediacenter.video.info.VideoInfoActivity;
import com.archos.mediacenter.video.picasso.ThumbnailRequestHandler;
import com.archos.mediacenter.video.player.PrivateMode;
import com.archos.mediacenter.video.utils.ThemeManager;
import com.squareup.picasso.Picasso;

import org.json.JSONArray;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Dedicated Full-Screen Lucent Search Screen.
 *
 * Implements a modern Liquid Glass aesthetic with:
 * - Liquid Glass Pill Search Bar with specular rim and live blur
 * - Liquid Glass Circular Back Button
 * - Liquid Glass Category Filter Chips (All, Movies, TV Shows, Episodes)
 * - Real-time unified database searching across movies, shows, episodes, and anime
 * - Interactive Recent Searches history with one-tap removal
 * - Quick Genre Exploration pills
 * - 3-Column 2:3 Lucent Poster Card Grid Results
 */
public class LucentSearchActivity extends AppCompatActivity {

    private static final String PREF_RECENT_SEARCHES = "lucent_recent_searches_json";
    private static final int MAX_RECENT_SEARCHES = 12;

    public static final int FILTER_ALL = 0;
    public static final int FILTER_MOVIES = 1;
    public static final int FILTER_SHOWS = 2;
    public static final int FILTER_EPISODES = 3;

    private int mCurrentFilter = FILTER_ALL;
    private String mCurrentQuery = "";

    // Views
    private View mSearchRoot;
    private View mTopHeaderBar;
    private FrameLayout mTopBtnBack;
    private ImageView mTopBtnBackIcon;
    private LinearLayout mSearchBarCapsule;
    private ImageView mIconSearch;
    private EditText mSearchInput;
    private FrameLayout mBtnClear;
    private FrameLayout mBtnVoice;
    private ImageView mBtnVoiceIcon;

    // Filter Chips
    private FrameLayout mChipFilterAll;
    private FrameLayout mChipFilterMovies;
    private FrameLayout mChipFilterShows;
    private FrameLayout mChipFilterEpisodes;
    private TextView mTextFilterAll;
    private TextView mTextFilterMovies;
    private TextView mTextFilterShows;
    private TextView mTextFilterEpisodes;

    // Content Containers
    private View mInitialContentScroll;
    private View mSectionRecentSearches;
    private TextView mLabelRecentSearches;
    private TextView mLabelExploreGenres;
    private RecyclerView mRecentSearchesRecyclerView;
    private TextView mBtnClearRecentSearches;
    private RecyclerView mGenresRecyclerView;

    private RecyclerView mResultsRecyclerView;
    private View mEmptyView;
    private TextView mTextEmptyTitle;
    private TextView mTextEmptySubtitle;
    private ProgressBar mSearchLoading;

    // Adapters & Data
    private SearchResultsAdapter mResultsAdapter;
    private RecentSearchesAdapter mRecentSearchesAdapter;
    private GenresAdapter mGenresAdapter;

    private final List<Base> mAllResults = new ArrayList<>();
    private final List<Base> mFilteredResults = new ArrayList<>();
    private final List<String> mRecentSearchesList = new ArrayList<>();

    private final Handler mMainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService mSearchExecutor = Executors.newSingleThreadExecutor();
    private Runnable mSearchDebounceRunnable;

    private ActivityResultLauncher<Intent> mVoiceSearchLauncher;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);

        setContentView(R.layout.activity_lucent_search);

        initViews();
        setupInsets();
        applyTheme();
        setupRecentSearches();
        setupGenres();
        setupFilters();
        setupListeners();
        setupVoiceLauncher();

        // Handle incoming search intent if any
        handleIntent(getIntent());

        // Auto show keyboard if no query provided
        if (TextUtils.isEmpty(mSearchInput.getText())) {
            mSearchInput.postDelayed(() -> {
                if (!isFinishing() && !isDestroyed()) {
                    mSearchInput.requestFocus();
                    InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
                    if (imm != null) {
                        imm.showSoftInput(mSearchInput, InputMethodManager.SHOW_IMPLICIT);
                    }
                }
            }, 250);
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIntent(intent);
    }

    private void handleIntent(Intent intent) {
        if (intent == null) return;
        String query = null;
        String action = intent.getAction();
        if (Intent.ACTION_SEARCH.equals(action) || "android.intent.action.MEDIA_SEARCH".equals(action)) {
            query = intent.getStringExtra(SearchManager.QUERY);
        }
        if (query == null) {
            query = intent.getStringExtra("query");
        }
        if (query == null) {
            query = intent.getStringExtra("filter_string");
        }
        if (!TextUtils.isEmpty(query)) {
            mSearchInput.setText(query);
            mSearchInput.setSelection(query.length());
            executeSearch(query);
        }
    }

    private void initViews() {
        mSearchRoot = findViewById(R.id.search_root);
        mTopHeaderBar = findViewById(R.id.top_header_bar);
        mTopBtnBack = findViewById(R.id.top_btn_back);
        mTopBtnBackIcon = findViewById(R.id.top_btn_back_icon);
        mSearchBarCapsule = findViewById(R.id.search_bar_capsule);
        mIconSearch = findViewById(R.id.icon_search);
        mSearchInput = findViewById(R.id.search_input);
        mBtnClear = findViewById(R.id.btn_clear);
        mBtnVoice = findViewById(R.id.btn_voice);
        mBtnVoiceIcon = findViewById(R.id.btn_voice_icon);

        mChipFilterAll = findViewById(R.id.chip_filter_all);
        mChipFilterMovies = findViewById(R.id.chip_filter_movies);
        mChipFilterShows = findViewById(R.id.chip_filter_shows);
        mChipFilterEpisodes = findViewById(R.id.chip_filter_episodes);
        mTextFilterAll = findViewById(R.id.text_filter_all);
        mTextFilterMovies = findViewById(R.id.text_filter_movies);
        mTextFilterShows = findViewById(R.id.text_filter_shows);
        mTextFilterEpisodes = findViewById(R.id.text_filter_episodes);

        mInitialContentScroll = findViewById(R.id.initial_content_scroll);
        mSectionRecentSearches = findViewById(R.id.section_recent_searches);
        mLabelRecentSearches = findViewById(R.id.label_recent_searches);
        mLabelExploreGenres = findViewById(R.id.label_explore_genres);
        mRecentSearchesRecyclerView = findViewById(R.id.recent_searches_recycler_view);
        mBtnClearRecentSearches = findViewById(R.id.btn_clear_recent_searches);
        mGenresRecyclerView = findViewById(R.id.genres_recycler_view);

        mResultsRecyclerView = findViewById(R.id.search_results_recycler_view);
        mEmptyView = findViewById(R.id.search_empty_view);
        mTextEmptyTitle = findViewById(R.id.text_empty_title);
        mTextEmptySubtitle = findViewById(R.id.text_empty_subtitle);
        mSearchLoading = findViewById(R.id.search_loading);

        // Results RecyclerView
        mResultsRecyclerView.setLayoutManager(new GridLayoutManager(this, 3));
        mResultsAdapter = new SearchResultsAdapter();
        mResultsRecyclerView.setAdapter(mResultsAdapter);
    }

    private void applyTheme() {
        boolean isDark = ThemeManager.getInstance(this).isBlackTheme();
        boolean isIncognito = PrivateMode.isActive();

        int bgColor = isIncognito ? Color.BLACK : (isDark ? Color.parseColor("#0B0C10") : Color.parseColor("#F4F6F9"));
        int textPrimary = isDark ? Color.WHITE : Color.parseColor("#111318");
        int textSecondary = isDark ? Color.parseColor("#8E929B") : Color.parseColor("#5A6070");
        int iconTint = isDark ? Color.WHITE : Color.parseColor("#111318");

        // Simple solid background as per theme (Light, Dark, Incognito) - NO gradient
        getWindow().setBackgroundDrawable(new ColorDrawable(bgColor));
        if (getWindow().getDecorView() != null) {
            getWindow().getDecorView().setBackgroundColor(bgColor);
        }
        if (mSearchRoot != null) {
            mSearchRoot.setBackgroundColor(bgColor);
        }

        if (mTopBtnBack != null) {
            mTopBtnBack.setBackgroundResource(isDark ? R.drawable.search_back_btn_bg_dark : R.drawable.search_back_btn_bg_light);
        }
        if (mSearchBarCapsule != null) {
            mSearchBarCapsule.setBackgroundResource(isDark ? R.drawable.search_bar_bg_dark : R.drawable.search_bar_bg_light);
        }

        if (mSearchInput != null) {
            mSearchInput.setTextColor(textPrimary);
            mSearchInput.setHintTextColor(isDark ? Color.parseColor("#60FFFFFF") : Color.parseColor("#70111318"));
        }
        if (mTopBtnBackIcon != null) {
            mTopBtnBackIcon.setColorFilter(iconTint);
        }
        if (mIconSearch != null) {
            mIconSearch.setColorFilter(iconTint);
        }
        if (mBtnVoiceIcon != null) {
            mBtnVoiceIcon.setColorFilter(iconTint);
        }
        ImageView btnClearIcon = findViewById(R.id.btn_clear_icon);
        if (btnClearIcon != null) {
            btnClearIcon.setColorFilter(textSecondary);
        }
        if (mLabelRecentSearches != null) {
            mLabelRecentSearches.setTextColor(textSecondary);
        }
        if (mLabelExploreGenres != null) {
            mLabelExploreGenres.setTextColor(textSecondary);
        }
        if (mTextEmptyTitle != null) {
            mTextEmptyTitle.setTextColor(textPrimary);
        }
        if (mTextEmptySubtitle != null) {
            mTextEmptySubtitle.setTextColor(textSecondary);
        }

        updateFilterVisuals();

        // Window status bar and navigation bar appearance
        androidx.core.view.WindowInsetsControllerCompat controller =
                WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        if (controller != null) {
            controller.setAppearanceLightStatusBars(!isDark);
            controller.setAppearanceLightNavigationBars(!isDark);
        }
    }

    private void setupInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(mSearchRoot, (v, insets) -> {
            Insets status = insets.getInsets(WindowInsetsCompat.Type.statusBars());
            Insets nav = insets.getInsets(WindowInsetsCompat.Type.navigationBars());

            if (mTopHeaderBar != null) {
                mTopHeaderBar.setPadding(
                        mTopHeaderBar.getPaddingLeft(),
                        status.top + dpToPx(8),
                        mTopHeaderBar.getPaddingRight(),
                        mTopHeaderBar.getPaddingBottom()
                );
            }

            int topPadding = status.top + dpToPx(122);
            int bottomPadding = nav.bottom + dpToPx(24);

            if (mResultsRecyclerView != null) {
                mResultsRecyclerView.setPadding(
                        mResultsRecyclerView.getPaddingLeft(),
                        topPadding,
                        mResultsRecyclerView.getPaddingRight(),
                        bottomPadding
                );
            }
            if (mInitialContentScroll != null) {
                mInitialContentScroll.setPadding(
                        mInitialContentScroll.getPaddingLeft(),
                        topPadding,
                        mInitialContentScroll.getPaddingRight(),
                        bottomPadding
                );
            }

            return insets;
        });
    }

    private void setupListeners() {
        if (mTopBtnBack != null) {
            mTopBtnBack.setOnClickListener(v -> finishSmoothly());
        }

        if (mBtnClear != null) {
            mBtnClear.setOnClickListener(v -> {
                mSearchInput.setText("");
                showInitialContent();
                mSearchInput.requestFocus();
                InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
                if (imm != null) {
                    imm.showSoftInput(mSearchInput, InputMethodManager.SHOW_IMPLICIT);
                }
            });
        }

        if (mBtnVoice != null) {
            mBtnVoice.setOnClickListener(v -> launchVoiceSearch());
        }

        mSearchInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                String text = s != null ? s.toString().trim() : "";
                if (mBtnClear != null) {
                    mBtnClear.setVisibility(text.isEmpty() ? View.GONE : View.VISIBLE);
                }

                if (mSearchDebounceRunnable != null) {
                    mMainHandler.removeCallbacks(mSearchDebounceRunnable);
                }

                if (text.isEmpty()) {
                    mCurrentQuery = "";
                    showInitialContent();
                } else {
                    mSearchDebounceRunnable = () -> executeSearch(text);
                    mMainHandler.postDelayed(mSearchDebounceRunnable, 180);
                }
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });

        mSearchInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH || (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER)) {
                hideKeyboard();
                String text = mSearchInput.getText().toString().trim();
                if (!text.isEmpty()) {
                    executeSearch(text);
                    saveRecentSearch(text);
                }
                return true;
            }
            return false;
        });

        // Dynamic Header Scrim and Liquid Glass Backdrop Updating on scroll
        mResultsRecyclerView.addOnScrollListener(new RecyclerView.OnScrollListener() {
            private int mTotalScrollY = 0;

            @Override
            public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                mTotalScrollY += dy;
                updateHeaderVisuals(mTotalScrollY);
            }
        });
    }

    private void updateHeaderVisuals(int scrollY) {
        if (mTopHeaderBar != null) {
            boolean isDark = ThemeManager.getInstance(this).isBlackTheme();
            boolean isIncognito = PrivateMode.isActive();
            int bgColor = isIncognito ? Color.BLACK : (isDark ? Color.parseColor("#0B0C10") : Color.parseColor("#F4F6F9"));
            if (scrollY > dpToPx(8)) {
                mTopHeaderBar.setBackgroundColor(bgColor);
            } else {
                mTopHeaderBar.setBackgroundColor(Color.TRANSPARENT);
            }
        }
    }

    private void setupFilters() {
        View.OnClickListener listener = v -> {
            int id = v.getId();
            if (id == R.id.chip_filter_all) {
                setFilter(FILTER_ALL);
            } else if (id == R.id.chip_filter_movies) {
                setFilter(FILTER_MOVIES);
            } else if (id == R.id.chip_filter_shows) {
                setFilter(FILTER_SHOWS);
            } else if (id == R.id.chip_filter_episodes) {
                setFilter(FILTER_EPISODES);
            }
        };

        if (mChipFilterAll != null) mChipFilterAll.setOnClickListener(listener);
        if (mChipFilterMovies != null) mChipFilterMovies.setOnClickListener(listener);
        if (mChipFilterShows != null) mChipFilterShows.setOnClickListener(listener);
        if (mChipFilterEpisodes != null) mChipFilterEpisodes.setOnClickListener(listener);

        updateFilterVisuals();
    }

    private void setFilter(int filter) {
        if (mCurrentFilter == filter) return;
        mCurrentFilter = filter;
        updateFilterVisuals();
        filterAndDisplayResults();
    }

    private void updateFilterVisuals() {
        boolean isDark = ThemeManager.getInstance(this).isBlackTheme();
        int activeTextColor = isDark ? Color.WHITE : Color.parseColor("#111318");
        int inactiveTextColor = isDark ? Color.parseColor("#8E929B") : Color.parseColor("#6A7080");

        updateChipState(mChipFilterAll, mTextFilterAll, mCurrentFilter == FILTER_ALL, isDark, activeTextColor, inactiveTextColor);
        updateChipState(mChipFilterMovies, mTextFilterMovies, mCurrentFilter == FILTER_MOVIES, isDark, activeTextColor, inactiveTextColor);
        updateChipState(mChipFilterShows, mTextFilterShows, mCurrentFilter == FILTER_SHOWS, isDark, activeTextColor, inactiveTextColor);
        updateChipState(mChipFilterEpisodes, mTextFilterEpisodes, mCurrentFilter == FILTER_EPISODES, isDark, activeTextColor, inactiveTextColor);
    }

    private void updateChipState(FrameLayout chip, TextView text, boolean active, boolean isDark, int activeTextColor, int inactiveTextColor) {
        if (chip == null || text == null) return;
        text.setTextColor(active ? activeTextColor : inactiveTextColor);
        text.setTypeface(null, active ? Typeface.BOLD : Typeface.NORMAL);
        if (active) {
            chip.setBackgroundResource(isDark ? R.drawable.search_chip_active_dark : R.drawable.search_chip_active_light);
        } else {
            chip.setBackgroundResource(isDark ? R.drawable.search_chip_inactive_dark : R.drawable.search_chip_inactive_light);
        }
    }

    private void setupRecentSearches() {
        loadRecentSearches();
        mRecentSearchesRecyclerView.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
        mRecentSearchesAdapter = new RecentSearchesAdapter();
        mRecentSearchesRecyclerView.setAdapter(mRecentSearchesAdapter);

        if (mBtnClearRecentSearches != null) {
            mBtnClearRecentSearches.setOnClickListener(v -> clearRecentSearches());
        }

        updateRecentSearchesVisibility();
    }

    private void loadRecentSearches() {
        mRecentSearchesList.clear();
        SharedPreferences sp = PreferenceManager.getDefaultSharedPreferences(this);
        String json = sp.getString(PREF_RECENT_SEARCHES, null);
        if (!TextUtils.isEmpty(json)) {
            try {
                JSONArray arr = new JSONArray(json);
                for (int i = 0; i < arr.length(); i++) {
                    String item = arr.optString(i);
                    if (!TextUtils.isEmpty(item) && !mRecentSearchesList.contains(item)) {
                        mRecentSearchesList.add(item);
                    }
                }
            } catch (Throwable ignored) {}
        }
    }

    private void saveRecentSearch(String term) {
        if (TextUtils.isEmpty(term)) return;
        mRecentSearchesList.remove(term);
        mRecentSearchesList.add(0, term);
        while (mRecentSearchesList.size() > MAX_RECENT_SEARCHES) {
            mRecentSearchesList.remove(mRecentSearchesList.size() - 1);
        }
        persistRecentSearches();
        if (mRecentSearchesAdapter != null) {
            mRecentSearchesAdapter.notifyDataSetChanged();
        }
        updateRecentSearchesVisibility();
    }

    private void removeRecentSearch(String term) {
        mRecentSearchesList.remove(term);
        persistRecentSearches();
        if (mRecentSearchesAdapter != null) {
            mRecentSearchesAdapter.notifyDataSetChanged();
        }
        updateRecentSearchesVisibility();
    }

    private void clearRecentSearches() {
        mRecentSearchesList.clear();
        persistRecentSearches();
        if (mRecentSearchesAdapter != null) {
            mRecentSearchesAdapter.notifyDataSetChanged();
        }
        updateRecentSearchesVisibility();
    }

    private void persistRecentSearches() {
        JSONArray arr = new JSONArray(mRecentSearchesList);
        PreferenceManager.getDefaultSharedPreferences(this)
                .edit()
                .putString(PREF_RECENT_SEARCHES, arr.toString())
                .apply();
    }

    private void updateRecentSearchesVisibility() {
        if (mSectionRecentSearches != null) {
            mSectionRecentSearches.setVisibility(mRecentSearchesList.isEmpty() ? View.GONE : View.VISIBLE);
        }
    }

    private void setupGenres() {
        List<String> genres = new ArrayList<>();
        Collections.addAll(genres, "Action", "Adventure", "Animation", "Comedy", "Crime", "Documentary",
                "Drama", "Fantasy", "Horror", "Mystery", "Romance", "Sci-Fi", "Thriller");

        mGenresRecyclerView.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
        mGenresAdapter = new GenresAdapter(genres);
        mGenresRecyclerView.setAdapter(mGenresAdapter);
    }

    private void setupVoiceLauncher() {
        mVoiceSearchLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null) {
                        ArrayList<String> matches = result.getData().getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
                        if (matches != null && !matches.isEmpty()) {
                            String spoken = matches.get(0);
                            mSearchInput.setText(spoken);
                            mSearchInput.setSelection(spoken.length());
                            executeSearch(spoken);
                            saveRecentSearch(spoken);
                        }
                    }
                }
        );
    }

    private void launchVoiceSearch() {
        try {
            Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            intent.putExtra(RecognizerIntent.EXTRA_PROMPT, "Say a movie, TV show, or actor");
            mVoiceSearchLauncher.launch(intent);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "Voice search is not supported on this device", Toast.LENGTH_SHORT).show();
        }
    }

    private void showInitialContent() {
        if (mSearchLoading != null) mSearchLoading.setVisibility(View.GONE);
        if (mResultsRecyclerView != null) mResultsRecyclerView.setVisibility(View.GONE);
        if (mEmptyView != null) mEmptyView.setVisibility(View.GONE);
        if (mInitialContentScroll != null) mInitialContentScroll.setVisibility(View.VISIBLE);
        mAllResults.clear();
        mFilteredResults.clear();
        if (mResultsAdapter != null) mResultsAdapter.notifyDataSetChanged();
    }

    private void executeSearch(String query) {
        mCurrentQuery = query.trim();
        if (mCurrentQuery.isEmpty()) {
            showInitialContent();
            return;
        }

        if (mInitialContentScroll != null) mInitialContentScroll.setVisibility(View.GONE);
        if (mEmptyView != null) mEmptyView.setVisibility(View.GONE);
        if (mSearchLoading != null) mSearchLoading.setVisibility(View.VISIBLE);

        final String querySnapshot = mCurrentQuery;

        mSearchExecutor.execute(() -> {
            List<Base> results = queryDatabase(querySnapshot);

            mMainHandler.post(() -> {
                if (!querySnapshot.equals(mCurrentQuery)) {
                    // Outdated query, skip
                    return;
                }
                if (mSearchLoading != null) mSearchLoading.setVisibility(View.GONE);

                mAllResults.clear();
                mAllResults.addAll(results);

                filterAndDisplayResults();
            });

            // Also query cloud files in Firestore for media not yet cached locally
            com.archos.mediacenter.video.sync.FirebaseSyncManager fsm = com.archos.mediacenter.video.sync.FirebaseSyncManager.getInstance();
            if (fsm != null) {
                fsm.searchCloudFilesAndSync(querySnapshot, () -> {
                    mSearchExecutor.execute(() -> {
                        List<Base> refreshed = queryDatabase(querySnapshot);
                        mMainHandler.post(() -> {
                            if (!querySnapshot.equals(mCurrentQuery)) return;
                            mAllResults.clear();
                            mAllResults.addAll(refreshed);
                            filterAndDisplayResults();
                        });
                    });
                });
            }
        });
    }

    private List<Base> queryDatabase(String query) {
        List<Base> items = new ArrayList<>();
        Set<Long> addedShowIds = new HashSet<>();
        Set<Long> addedVideoIds = new HashSet<>();

        String queryTrimmed = query.trim();
        String queryLower = queryTrimmed.toLowerCase(Locale.ROOT);
        String queryDigits = queryTrimmed.replaceAll("[^0-9]", "");

        // 1. Query TV Shows (matches by title, TMDB id, IMDb id, actors, genres)
        try {
            String[] baseProjection = AllTvshowsLoader.getStaticProjection();
            String[] tvProjection = new String[baseProjection.length + 1];
            System.arraycopy(baseProjection, 0, tvProjection, 0, baseProjection.length);
            tvProjection[tvProjection.length - 1] = com.archos.mediaprovider.video.VideoStore.Video.VideoColumns.SCRAPER_S_GENRES;

            Cursor tvCursor = getContentResolver().query(
                    com.archos.mediaprovider.video.VideoStore.Video.Media.EXTERNAL_CONTENT_URI,
                    tvProjection,
                    com.archos.mediaprovider.video.VideoStore.Video.VideoColumns.SCRAPER_SHOW_ID + " > '0') GROUP BY (" + com.archos.mediaprovider.video.VideoStore.Video.VideoColumns.SCRAPER_SHOW_ID,
                    null,
                    "s_name COLLATE LOCALIZED ASC"
            );

            if (tvCursor != null) {
                TvshowCursorMapper showMapper = new TvshowCursorMapper();
                showMapper.bindColumns(tvCursor);
                int sGenresCol = tvCursor.getColumnIndex(com.archos.mediaprovider.video.VideoStore.Video.VideoColumns.SCRAPER_S_GENRES);

                while (tvCursor.moveToNext()) {
                    Tvshow show = (Tvshow) showMapper.bind(tvCursor);
                    if (show != null) {
                        boolean matches = false;

                        // Title match
                        if (show.getName() != null && show.getName().toLowerCase(Locale.ROOT).contains(queryLower)) {
                            matches = true;
                        }

                        // TMDB ID match (show.getOnlineId())
                        if (!matches && show.getOnlineId() > 0) {
                            String onlineIdStr = String.valueOf(show.getOnlineId());
                            if (onlineIdStr.equals(queryTrimmed) || (!queryDigits.isEmpty() && onlineIdStr.equals(queryDigits))) {
                                matches = true;
                            }
                        }

                        // IMDb ID match (show.getImdbId())
                        if (!matches && show.getImdbId() != null) {
                            String imdb = show.getImdbId().toLowerCase(Locale.ROOT);
                            if (imdb.contains(queryLower) || (!queryDigits.isEmpty() && imdb.contains(queryDigits))) {
                                matches = true;
                            }
                        }

                        // Actors match
                        if (!matches && show.getActors() != null && show.getActors().toLowerCase(Locale.ROOT).contains(queryLower)) {
                            matches = true;
                        }

                        // Genre match
                        if (!matches && sGenresCol != -1 && !tvCursor.isNull(sGenresCol)) {
                            String sGenres = tvCursor.getString(sGenresCol);
                            if (checkGenreMatch(sGenres, queryLower)) {
                                matches = true;
                            }
                        }

                        if (matches && !addedShowIds.contains(show.getTvshowId())) {
                            items.add(show);
                            addedShowIds.add(show.getTvshowId());
                        }
                    }
                }
                tvCursor.close();
            }
        } catch (Throwable t) {
            android.util.Log.e("LucentSearch", "Error querying TV shows for: " + query, t);
        }

        // 2. Query Videos (Movies and Episodes) via VideoStore and SearchVideoLoader selection
        try {
            Cursor videoCursor = getContentResolver().query(
                    com.archos.mediaprovider.video.VideoStore.Video.Media.EXTERNAL_CONTENT_URI,
                    com.archos.mediacenter.video.browser.loader.VideoLoader.mProjection,
                    SearchVideoLoader.SELECTION,
                    SearchVideoLoader.buildSelectionArgs(queryTrimmed),
                    SearchVideoLoader.DEFAULT_SORT
            );

            if (videoCursor != null) {
                VideoCursorMapper mapper = new VideoCursorMapper();
                mapper.bindColumns(videoCursor);
                while (videoCursor.moveToNext()) {
                    Video video = (Video) mapper.bind(videoCursor);
                    if (video != null) {
                        String uriStr = video.getFileUri() != null ? video.getFileUri().toString() : "";
                        if (uriStr.contains("/season_") || uriStr.contains("#season")) {
                            continue;
                        }
                        if (!addedVideoIds.contains(video.getId())) {
                            items.add(video);
                            addedVideoIds.add(video.getId());
                        }
                    }
                }
                videoCursor.close();
            }
        } catch (Throwable t) {
            android.util.Log.e("LucentSearch", "Error querying videos for: " + query, t);
        }

        return items;
    }

    private boolean checkGenreMatch(String genres, String queryLower) {
        if (genres == null || queryLower == null || queryLower.isEmpty()) return false;
        String g = genres.toLowerCase(Locale.ROOT);
        if (g.contains(queryLower)) return true;
        if ((queryLower.contains("sci") || queryLower.contains("science"))
                && (g.contains("sci") || g.contains("science"))) {
            return true;
        }
        return false;
    }

    private void filterAndDisplayResults() {
        mFilteredResults.clear();

        for (Base item : mAllResults) {
            if (mCurrentFilter == FILTER_ALL) {
                // If a full TV Show is in results, don't flood the "All" tab with all its episodes
                // unless an episode's own specific episode name matched the query.
                if (item instanceof Episode ep && ep.getShowName() != null) {
                    boolean parentShowInResults = false;
                    for (Base b : mAllResults) {
                        if (b instanceof Tvshow s && s.getName() != null && s.getName().equalsIgnoreCase(ep.getShowName())) {
                            parentShowInResults = true;
                            break;
                        }
                    }
                    if (parentShowInResults) {
                        String epName = ep.getName();
                        if (epName == null || !epName.toLowerCase(Locale.ROOT).contains(mCurrentQuery.toLowerCase(Locale.ROOT))) {
                            continue;
                        }
                    }
                }
                mFilteredResults.add(item);
            } else if (mCurrentFilter == FILTER_MOVIES) {
                if (item instanceof Movie) {
                    mFilteredResults.add(item);
                }
            } else if (mCurrentFilter == FILTER_SHOWS) {
                if (item instanceof Tvshow) {
                    mFilteredResults.add(item);
                }
            } else if (mCurrentFilter == FILTER_EPISODES) {
                if (item instanceof Episode) {
                    mFilteredResults.add(item);
                }
            }
        }

        if (mFilteredResults.isEmpty()) {
            if (mResultsRecyclerView != null) mResultsRecyclerView.setVisibility(View.GONE);
            if (mEmptyView != null) {
                mEmptyView.setVisibility(View.VISIBLE);
                if (mTextEmptyTitle != null) {
                    mTextEmptyTitle.setText("No results for \"" + mCurrentQuery + "\"");
                }
                if (mTextEmptySubtitle != null) {
                    mTextEmptySubtitle.setText(getEmptySubtitleForFilter());
                }
            }
        } else {
            if (mEmptyView != null) mEmptyView.setVisibility(View.GONE);
            if (mResultsRecyclerView != null) {
                mResultsRecyclerView.setVisibility(View.VISIBLE);
                mResultsAdapter.notifyDataSetChanged();
                mResultsRecyclerView.scrollToPosition(0);
            }
        }
    }

    private String getEmptySubtitleForFilter() {
        return switch (mCurrentFilter) {
            case FILTER_MOVIES -> "No movies matched your search in library";
            case FILTER_SHOWS -> "No TV series matched your search in library";
            case FILTER_EPISODES -> "No episodes matched your search in library";
            default -> "Check spelling or search for another movie, TV show, or genre";
        };
    }

    private void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null && mSearchInput != null) {
            imm.hideSoftInputFromWindow(mSearchInput.getWindowToken(), 0);
        }
    }

    private void finishSmoothly() {
        hideKeyboard();
        finish();
    }

    private int dpToPx(int dp) {
        return (int) (dp * getResources().getDisplayMetrics().density + 0.5f);
    }

    // =========================================================================
    // Adapters
    // =========================================================================

    private class SearchResultsAdapter extends RecyclerView.Adapter<SearchResultsAdapter.ViewHolder> {

        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_category_grid, parent, false);
            return new ViewHolder(v);
        }

        @Override
        public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
            Base item = mFilteredResults.get(position);
            holder.bind(item);
        }

        @Override
        public int getItemCount() {
            return mFilteredResults.size();
        }

        class ViewHolder extends RecyclerView.ViewHolder {
            CardView cardView;
            ImageView poster;
            TextView title;
            TextView subtitle;
            View folderOverlay;
            ImageView folderBadge;
            ProgressBar progress;

            ViewHolder(@NonNull View v) {
                super(v);
                cardView = v.findViewById(R.id.grid_card);
                poster = v.findViewById(R.id.grid_poster);
                title = v.findViewById(R.id.grid_title);
                subtitle = v.findViewById(R.id.grid_subtitle);
                folderOverlay = v.findViewById(R.id.grid_folder_overlay);
                folderBadge = v.findViewById(R.id.grid_folder_badge);
                progress = v.findViewById(R.id.grid_progress);
            }

            void bind(Base item) {
                boolean isDark = ThemeManager.getInstance(itemView.getContext()).isBlackTheme();
                if (cardView != null) {
                    cardView.setCardBackgroundColor(isDark ? Color.parseColor("#16181F") : Color.WHITE);
                }
                if (title != null) {
                    title.setTextColor(isDark ? Color.WHITE : Color.parseColor("#111318"));
                }
                if (subtitle != null) {
                    subtitle.setTextColor(isDark ? Color.parseColor("#8E929B") : Color.parseColor("#5A6070"));
                }

                if (folderOverlay != null) folderOverlay.setVisibility(View.GONE);
                if (folderBadge != null) folderBadge.setVisibility(View.GONE);
                LucentHomeFragment.bindProgressAndBadge(progress, null, item);

                loadPoster(item, poster);

                if (item instanceof Movie movie) {
                    title.setText(movie.getName());
                    String yearStr = movie.getYear() > 0 ? movie.getYear() + " • " : "";
                    String ratingStr = movie.getRating() > 0 ? " • ★ " + String.format(Locale.US, "%.1f", movie.getRating()) : "";
                    subtitle.setText(yearStr + "Movie" + ratingStr);

                    itemView.setOnClickListener(v -> {
                        saveRecentSearch(mCurrentQuery);
                        VideoInfoActivity.startInstance(LucentSearchActivity.this, movie, movie.getFileUri(), movie.getId());
                    });
                } else if (item instanceof Tvshow show) {
                    title.setText(show.getName());
                    String seasonsStr = show.getSeasonDisplayString();
                    String ratingStr = show.getRating() > 0 ? " • ★ " + String.format(Locale.US, "%.1f", show.getRating()) : "";
                    subtitle.setText(seasonsStr + ratingStr);

                    itemView.setOnClickListener(v -> {
                        saveRecentSearch(mCurrentQuery);
                        Episode bestEp = LucentHomeFragment.findBestEpisodeForShow(LucentSearchActivity.this, show.getTvshowId());
                        if (bestEp == null && show.getOnlineId() > 0) {
                            bestEp = LucentHomeFragment.findFirstEpisodeByShowOnlineId(LucentSearchActivity.this, show.getOnlineId());
                        }
                        if (bestEp != null) {
                            VideoInfoActivity.startInstance(LucentSearchActivity.this, bestEp, bestEp.getFileUri(), bestEp.getId());
                        } else if (show.getOnlineId() > 0) {
                            com.archos.mediacenter.video.sync.FirebaseSyncManager fsm =
                                    com.archos.mediacenter.video.sync.FirebaseSyncManager.getInstance(LucentSearchActivity.this);
                            if (fsm != null) {
                                fsm.fetchEpisodesForShowSeasonPaged(show.getOnlineId(), 1, 1, 25, () -> {
                                    if (!isFinishing() && !isDestroyed()) {
                                        Episode ep = LucentHomeFragment.findBestEpisodeForShow(LucentSearchActivity.this, show.getTvshowId());
                                        if (ep == null) {
                                            ep = LucentHomeFragment.findFirstEpisodeByShowOnlineId(LucentSearchActivity.this, show.getOnlineId());
                                        }
                                        if (ep != null) {
                                            VideoInfoActivity.startInstance(LucentSearchActivity.this, ep, ep.getFileUri(), ep.getId());
                                        }
                                    }
                                });
                            }
                        }
                    });
                } else if (item instanceof Episode ep) {
                    title.setText(ep.getName());
                    String epMeta = "S" + ep.getSeasonNumber() + " E" + ep.getEpisodeNumber();
                    String showName = ep.getShowName() != null ? " • " + ep.getShowName() : "";
                    subtitle.setText(epMeta + showName);

                    itemView.setOnClickListener(v -> {
                        saveRecentSearch(mCurrentQuery);
                        VideoInfoActivity.startInstance(LucentSearchActivity.this, ep, ep.getFileUri(), ep.getId());
                    });
                } else if (item instanceof Video video) {
                    title.setText(video.getName());
                    subtitle.setText("Video");

                    itemView.setOnClickListener(v -> {
                        saveRecentSearch(mCurrentQuery);
                        VideoInfoActivity.startInstance(LucentSearchActivity.this, video, video.getFileUri(), video.getId());
                    });
                }
            }

            private void loadPoster(Base item, ImageView iv) {
                Uri posterUri = null;
                if (item instanceof Video v) {
                    posterUri = v.getPosterUri();
                    if (posterUri == null && v instanceof Episode ep) {
                        posterUri = ep.getPictureUri();
                    }
                    if (posterUri == null && v.getId() >= 0) {
                        posterUri = ThumbnailRequestHandler.buildUri(v.getId());
                    }
                } else if (item instanceof Tvshow s) {
                    posterUri = s.getPosterUri();
                }

                if (posterUri != null) {
                    Picasso.get()
                            .load(posterUri)
                            .placeholder(R.drawable.filetype_new_video)
                            .error(R.drawable.filetype_new_video)
                            .fit()
                            .centerCrop()
                            .into(iv);
                } else {
                    iv.setImageResource(R.drawable.filetype_new_video);
                }
            }
        }
    }

    private class RecentSearchesAdapter extends RecyclerView.Adapter<RecentSearchesAdapter.ViewHolder> {

        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_search_recent_chip, parent, false);
            return new ViewHolder(v);
        }

        @Override
        public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
            String term = mRecentSearchesList.get(position);
            holder.text.setText(term);
            boolean isDark = ThemeManager.getInstance(holder.itemView.getContext()).isBlackTheme();
            holder.text.setTextColor(isDark ? Color.WHITE : Color.parseColor("#111318"));
            holder.itemView.setBackgroundResource(isDark ? R.drawable.search_chip_inactive_dark : R.drawable.search_chip_inactive_light);
            holder.itemView.setOnClickListener(v -> {
                mSearchInput.setText(term);
                mSearchInput.setSelection(term.length());
                hideKeyboard();
                executeSearch(term);
            });
            holder.btnRemove.setOnClickListener(v -> removeRecentSearch(term));
        }

        @Override
        public int getItemCount() {
            return mRecentSearchesList.size();
        }

        class ViewHolder extends RecyclerView.ViewHolder {
            TextView text;
            View btnRemove;

            ViewHolder(@NonNull View v) {
                super(v);
                text = v.findViewById(R.id.text_recent_query);
                btnRemove = v.findViewById(R.id.btn_remove_recent);
            }
        }
    }

    private class GenresAdapter extends RecyclerView.Adapter<GenresAdapter.ViewHolder> {
        private final List<String> mGenres;

        GenresAdapter(List<String> genres) {
            mGenres = genres;
        }

        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_search_genre_chip, parent, false);
            return new ViewHolder(v);
        }

        @Override
        public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
            String genre = mGenres.get(position);
            holder.text.setText(genre);
            boolean isDark = ThemeManager.getInstance(holder.itemView.getContext()).isBlackTheme();
            holder.text.setTextColor(isDark ? Color.parseColor("#E0E3EB") : Color.parseColor("#222630"));
            holder.itemView.setBackgroundResource(isDark ? R.drawable.search_chip_inactive_dark : R.drawable.search_chip_inactive_light);
            holder.itemView.setOnClickListener(v -> {
                mSearchInput.setText(genre);
                mSearchInput.setSelection(genre.length());
                hideKeyboard();
                executeSearch(genre);
                saveRecentSearch(genre);
            });
        }

        @Override
        public int getItemCount() {
            return mGenres.size();
        }

        class ViewHolder extends RecyclerView.ViewHolder {
            TextView text;

            ViewHolder(@NonNull View v) {
                super(v);
                text = v.findViewById(R.id.text_genre_name);
            }
        }
    }
}
