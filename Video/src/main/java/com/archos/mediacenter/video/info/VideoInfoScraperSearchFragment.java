package com.archos.mediacenter.video.info;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.cardview.widget.CardView;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.archos.environment.NetworkState;
import com.archos.mediacenter.utils.trakt.TraktService;
import com.archos.mediacenter.video.R;
import com.archos.mediacenter.video.browser.adapters.object.Episode;
import com.archos.mediacenter.video.browser.adapters.object.Video;
import com.archos.mediacenter.video.player.PrivateMode;
import com.archos.mediacenter.video.sync.TmdbCatalogClient;
import com.archos.mediacenter.video.ui.LiquidGlassLinearLayout;
import com.archos.mediacenter.video.ui.LiquidGlassMenu;
import com.archos.mediacenter.video.utils.DbUtils;
import com.archos.mediacenter.video.utils.MiscUtils;
import com.archos.mediacenter.video.utils.ThemeManager;
import com.archos.mediascraper.BaseTags;
import com.archos.mediascraper.EpisodeTags;
import com.archos.mediascraper.MovieTags;
import com.archos.mediascraper.NfoWriter;
import com.archos.mediascraper.ScrapeDetailResult;
import com.archos.mediascraper.Scraper;
import com.archos.mediascraper.SearchResult;
import com.archos.mediascraper.ShowTags;
import com.archos.mediascraper.preprocess.SearchInfo;
import com.archos.mediascraper.preprocess.SearchPreprocessor;
import com.archos.mediascraper.xml.MovieScraper3;
import com.archos.mediascraper.xml.ShowScraper4;
import com.squareup.picasso.Picasso;

import org.json.JSONArray;
import org.json.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class VideoInfoScraperSearchFragment extends Fragment {

    private static final Logger log = LoggerFactory.getLogger(VideoInfoScraperSearchFragment.class);

    private static class MatchItem {
        final int tmdbId;
        final boolean isTv;
        final String title;
        final String date;
        final String overview;
        final String posterPath;

        MatchItem(int tmdbId, boolean isTv, String title, String date, String overview, String posterPath) {
            this.tmdbId = tmdbId;
            this.isTv = isTv;
            this.title = title;
            this.date = date;
            this.overview = overview;
            this.posterPath = posterPath;
        }
    }

    private final Handler mHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService mExecutor = Executors.newSingleThreadExecutor();

    private Video mVideo;
    private Uri mUri;
    private String mTitle;
    private boolean mIsTvMode = false;
    private int mSelectedSeason = 1;
    private int mSelectedEpisode = 1;
    private int mSelectedPosition = -1;
    private boolean mRawDataSelected = false;

    private View mRoot;
    private View mTopHeaderContainer;
    private View mTopFloatingBar;
    private View mTopHeaderGradientScrim;
    private LiquidGlassLinearLayout mBackButton;
    private TextView mTitleView;
    private TextView mFilePathView;
    private CardView mSearchCard;
    private EditText mSearchEditText;
    private ImageView mClearBtn;
    private View mTypeBtn;
    private TextView mTypeText;
    private ImageView mTypeChevron;
    private CardView mRawCard;
    private TextView mRawText;
    private View mRawRadio;
    private RecyclerView mRecyclerView;
    private ProgressBar mProgress;
    private TextView mMessage;

    private final List<MatchItem> mItems = new ArrayList<>();
    private EditInfoAdapter mAdapter;
    private int mSystemTopInset = 0;
    private int mSystemBottomInset = 0;

    @SuppressWarnings("deprecation")
    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (getActivity() != null && getActivity().getIntent() != null) {
            if (Build.VERSION.SDK_INT >= 33) {
                mVideo = getActivity().getIntent().getSerializableExtra(VideoInfoScraperActivity.EXTRA_VIDEO, Video.class);
            } else {
                mVideo = (Video) getActivity().getIntent().getSerializableExtra(VideoInfoScraperActivity.EXTRA_VIDEO);
            }
            if (mVideo != null) {
                mUri = mVideo.getFileUri();
                if (mUri == null && mVideo.getFilePath() != null) {
                    mUri = Uri.parse(mVideo.getFilePath());
                }
                mTitle = mVideo.getName();
                if (mVideo instanceof Episode ep) {
                    mIsTvMode = true;
                    mSelectedSeason = Math.max(1, ep.getSeasonNumber());
                    mSelectedEpisode = Math.max(1, ep.getEpisodeNumber());
                    if (ep.getShowName() != null && !ep.getShowName().trim().isEmpty()) {
                        mTitle = ep.getShowName().trim();
                    }
                }
            }
        }
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState) {
        mRoot = inflater.inflate(R.layout.video_info_scraper_search, container, false);
        return mRoot;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        mTopHeaderContainer = view.findViewById(R.id.top_header_container);
        mTopFloatingBar = view.findViewById(R.id.top_floating_bar);
        mTopHeaderGradientScrim = view.findViewById(R.id.top_header_gradient_scrim);
        mBackButton = view.findViewById(R.id.edit_info_back);
        mTitleView = view.findViewById(R.id.edit_info_title);
        mFilePathView = view.findViewById(R.id.edit_info_filepath);
        mSearchCard = view.findViewById(R.id.custom_search_container);
        mSearchEditText = view.findViewById(R.id.custom_search_edittext);
        mClearBtn = view.findViewById(R.id.edit_info_clear);
        mTypeBtn = view.findViewById(R.id.edit_info_type_btn);
        mTypeText = view.findViewById(R.id.edit_info_type_text);
        mTypeChevron = view.findViewById(R.id.edit_info_type_chevron);
        mRawCard = view.findViewById(R.id.edit_info_raw_card);
        mRawText = view.findViewById(R.id.edit_info_raw_text);
        mRawRadio = view.findViewById(R.id.edit_info_raw_radio);
        mRecyclerView = view.findViewById(R.id.list);
        mProgress = view.findViewById(R.id.progress);
        mMessage = view.findViewById(R.id.message);

        if (mBackButton != null) {
            mBackButton.setOnClickListener(v -> {
                if (getActivity() != null) getActivity().finish();
            });
            mBackButton.setBehindView(mRecyclerView);
        }

        if (mFilePathView != null && mVideo != null && mVideo.getFilePath() != null) {
            mFilePathView.setText(mVideo.getFilePath());
        } else if (mFilePathView != null && mUri != null) {
            mFilePathView.setText(mUri.toString());
        }

        String initialQuery = mTitle != null ? mTitle : "";
        if (mUri != null) {
            try {
                SearchInfo si = SearchPreprocessor.instance().parseFileBasedWithTitleFallback(mUri, mTitle);
                if (si != null && si.getSearchSuggestion() != null && !si.getSearchSuggestion().trim().isEmpty()) {
                    initialQuery = si.getSearchSuggestion().trim();
                }
            } catch (Throwable ignored) {
            }
        }
        mSearchEditText.setText(initialQuery);
        mSearchEditText.setSelection(initialQuery.length());

        updateTypeLabel();
        mTypeBtn.setOnClickListener(v -> showTypePickerMenu());

        mClearBtn.setVisibility(initialQuery.isEmpty() ? View.GONE : View.VISIBLE);
        mClearBtn.setOnClickListener(v -> {
            mSearchEditText.setText("");
            mSearchEditText.requestFocus();
        });
        mSearchEditText.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (mClearBtn != null) {
                    mClearBtn.setVisibility(s != null && s.length() > 0 ? View.VISIBLE : View.GONE);
                }
            }
            @Override public void afterTextChanged(Editable s) {}
        });
        mSearchEditText.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_DONE) {
                hideKeyboard();
                runSearch();
                return true;
            }
            return false;
        });

        mRawCard.setOnClickListener(v -> applyRawData());

        mRecyclerView.setLayoutManager(new LinearLayoutManager(requireContext()));
        mAdapter = new EditInfoAdapter();
        mRecyclerView.setAdapter(mAdapter);

        applyTheme(view);

        MiscUtils.applySystemWindowInsets(view, true, (v, left, top, right, bottom) -> {
            mSystemTopInset = top;
            mSystemBottomInset = bottom;
            updateLayoutInsets();
        });
        if (mTopHeaderContainer != null) {
            mTopHeaderContainer.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> updateLayoutInsets());
        }

        if (!initialQuery.isEmpty()) {
            runSearch();
        }
    }

    private void updateLayoutInsets() {
        if (getResources() == null) return;
        float density = getResources().getDisplayMetrics().density;
        if (mTopHeaderContainer != null) {
            mTopHeaderContainer.setPadding(0, mSystemTopInset + (int) (6 * density), 0, (int) (8 * density));
        }
        int headerHeight = (mTopHeaderContainer != null && mTopHeaderContainer.getHeight() > 0)
                ? mTopHeaderContainer.getHeight()
                : (mSystemTopInset + (int) (188 * density));
        if (mTopHeaderGradientScrim != null) {
            ViewGroup.LayoutParams lp = mTopHeaderGradientScrim.getLayoutParams();
            if (lp != null) {
                lp.height = headerHeight + (int) (18 * density);
                mTopHeaderGradientScrim.setLayoutParams(lp);
            }
        }
        if (mRecyclerView != null) {
            int hPad = (int) (16 * density);
            mRecyclerView.setPadding(hPad, headerHeight + (int) (6 * density), hPad,
                    mSystemBottomInset + (int) (24 * density));
        }
    }

    private void applyTheme(View root) {
        if (root == null || getContext() == null) return;
        boolean isDark = ThemeManager.getInstance(getContext()).isBlackTheme();
        boolean isIncognito = PrivateMode.isActive();

        int textPrimary = isDark ? Color.WHITE : Color.parseColor("#111318");
        int textSecondary = isDark ? Color.parseColor("#8E929B") : Color.parseColor("#5A6070");
        int cardBg = isIncognito ? 0xFF121214 : (isDark ? 0xFF1E2029 : 0xFFFFFFFF);
        int headerBaseColor = isIncognito ? Color.BLACK : (isDark ? Color.parseColor("#0B0C10") : Color.parseColor("#F4F6F9"));

        if (isDark) {
            if (isIncognito) {
                root.setBackgroundColor(Color.BLACK);
            } else {
                root.setBackground(ThemeManager.getInstance(getContext()).getPhoneCategoryGradient());
            }
        } else {
            root.setBackgroundColor(Color.parseColor("#F4F6F9"));
        }

        GradientDrawable scrim = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[] { headerBaseColor, headerBaseColor,
                        Color.argb(220, Color.red(headerBaseColor), Color.green(headerBaseColor), Color.blue(headerBaseColor)),
                        Color.argb(0, Color.red(headerBaseColor), Color.green(headerBaseColor), Color.blue(headerBaseColor)) });
        if (mTopHeaderGradientScrim != null) {
            mTopHeaderGradientScrim.setBackground(scrim);
        }

        if (getActivity() != null && getActivity().getWindow() != null) {
            try {
                androidx.core.view.WindowInsetsControllerCompat ic =
                        new androidx.core.view.WindowInsetsControllerCompat(
                                getActivity().getWindow(), getActivity().getWindow().getDecorView());
                ic.setAppearanceLightStatusBars(!isDark);
            } catch (Throwable ignored) {
            }
        }

        if (mBackButton != null) mBackButton.refreshTheme(isDark);
        if (mTitleView != null) mTitleView.setTextColor(textPrimary);
        View backIcon = root.findViewById(R.id.top_btn_back_icon);
        if (backIcon instanceof ImageView) ((ImageView) backIcon).setColorFilter(textPrimary);
        if (mFilePathView != null) mFilePathView.setTextColor(textSecondary);
        if (mSearchCard != null) mSearchCard.setCardBackgroundColor(cardBg);
        if (mSearchEditText != null) {
            mSearchEditText.setTextColor(textPrimary);
            mSearchEditText.setHintTextColor(textSecondary);
        }
        if (mClearBtn != null) mClearBtn.setColorFilter(textSecondary);
        if (mRawCard != null) mRawCard.setCardBackgroundColor(cardBg);
        if (mRawText != null) mRawText.setTextColor(textPrimary);
        if (mMessage != null) mMessage.setTextColor(textSecondary);
        if (mProgress != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            mProgress.setIndeterminateTintList(ColorStateList.valueOf(textPrimary));
        }
        updateRadioView(mRawRadio, mRawDataSelected, isDark);
    }

    private void updateTypeLabel() {
        if (mTypeText != null) {
            mTypeText.setText(mIsTvMode ? "TV Shows" : "Movie");
        }
    }

    private void showTypePickerMenu() {
        if (getActivity() == null || mTypeBtn == null) return;
        LiquidGlassMenu menu = new LiquidGlassMenu(getActivity(), mTypeBtn);
        menu.add(1, "Movie");
        menu.add(2, "TV Shows");
        menu.setOnMenuItemClickListener(item -> {
            boolean newTv = (item.getItemId() == 2);
            if (newTv != mIsTvMode) {
                mIsTvMode = newTv;
                mSelectedPosition = -1;
                updateTypeLabel();
                runSearch();
            }
            return true;
        });
        menu.show();
    }

    private void hideKeyboard() {
        if (getActivity() != null && mSearchEditText != null) {
            InputMethodManager imm = (InputMethodManager) getActivity().getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.hideSoftInputFromWindow(mSearchEditText.getWindowToken(), 0);
        }
    }

    private void runSearch() {
        if (getContext() == null) return;
        if (!NetworkState.isNetworkConnected(getContext())) {
            mProgress.setVisibility(View.GONE);
            mMessage.setText(R.string.scrap_no_network);
            mMessage.setVisibility(View.VISIBLE);
            return;
        }
        final String query = mSearchEditText.getText().toString().trim();
        if (query.isEmpty()) return;

        final boolean isTv = mIsTvMode;
        mSelectedPosition = -1;
        mItems.clear();
        mAdapter.notifyDataSetChanged();
        mMessage.setVisibility(View.GONE);
        mProgress.setVisibility(View.VISIBLE);

        final Context appCtx = getContext().getApplicationContext();
        mExecutor.execute(() -> {
            List<MatchItem> fetched = new ArrayList<>();
            try {
                String apiKey = TmdbCatalogClient.getTmdbApiKey(appCtx);
                String url = "https://api.themoviedb.org/3/search/" + (isTv ? "tv" : "movie")
                        + "?api_key=" + apiKey + "&query=" + URLEncoder.encode(query, "UTF-8");
                JSONObject json = TmdbCatalogClient.fetchJson(url);
                if (json != null && json.has("results")) {
                    JSONArray arr = json.getJSONArray("results");
                    int limit = Math.min(arr.length(), 15);
                    for (int i = 0; i < limit; i++) {
                        JSONObject o = arr.getJSONObject(i);
                        int id = o.optInt("id", -1);
                        String title = isTv ? o.optString("name", "") : o.optString("title", "");
                        String date = isTv ? o.optString("first_air_date", "") : o.optString("release_date", "");
                        String overview = o.optString("overview", "");
                        String poster = o.isNull("poster_path") ? null : o.optString("poster_path", null);
                        if (id > 0 && !title.isEmpty()) {
                            fetched.add(new MatchItem(id, isTv, title, date, overview, poster));
                        }
                    }
                }
            } catch (Throwable t) {
                log.warn("runSearch failed", t);
            }

            mHandler.post(() -> {
                if (!isAdded()) return;
                mProgress.setVisibility(View.GONE);
                mItems.clear();
                mItems.addAll(fetched);
                mAdapter.notifyDataSetChanged();
                if (mItems.isEmpty()) {
                    mMessage.setText(R.string.scrap_failed);
                    mMessage.setVisibility(View.VISIBLE);
                } else {
                    mMessage.setVisibility(View.GONE);
                }
            });
        });
    }

    private void applyRawData() {
        if (getActivity() == null || mVideo == null) return;
        mRawDataSelected = true;
        mSelectedPosition = -1;
        if (getContext() != null) {
            updateRadioView(mRawRadio, true, ThemeManager.getInstance(getContext()).isBlackTheme());
        }
        mAdapter.notifyDataSetChanged();
        final Context ctx = getActivity().getApplicationContext();
        mExecutor.execute(() -> {
            DbUtils.deleteScraperInfo(ctx, mVideo);
            mHandler.post(() -> {
                if (getActivity() != null) {
                    Toast.makeText(getActivity(), "Using raw file info", Toast.LENGTH_SHORT).show();
                    getActivity().setResult(Activity.RESULT_OK);
                    getActivity().finish();
                }
            });
        });
    }

    private void confirmSelection(MatchItem item) {
        if (getActivity() == null || mUri == null || item == null) return;
        mProgress.setVisibility(View.VISIBLE);
        mMessage.setVisibility(View.GONE);
        final Context ctx = getActivity().getApplicationContext();
        final int season = mSelectedSeason;
        final int episode = mSelectedEpisode;

        mExecutor.execute(() -> {
            try {
                SearchResult sr = new SearchResult(
                        item.isTv ? SearchResult.tvshow : SearchResult.movie, item.title, item.tmdbId);
                sr.setFile(mUri);
                sr.setPosterPath(item.posterPath);
                sr.setScraper(item.isTv ? new ShowScraper4(ctx) : new MovieScraper3(ctx));
                Bundle b = new Bundle();
                b.putBoolean(Scraper.ITEM_REQUEST_BASIC_VIDEO, true);
                b.putBoolean(Scraper.ITEM_REQUEST_REFRESH_SHOW_METADATA, true);
                if (item.isTv) {
                    b.putInt(Scraper.ITEM_REQUEST_SEASON, season);
                    b.putInt(Scraper.ITEM_REQUEST_EPISODE, episode);
                }
                ScrapeDetailResult detail = Scraper.getDetails(sr, b);
                BaseTags tags = (detail != null) ? detail.tag : null;
                if (tags == null) {
                    if (item.isTv) {
                        ShowTags st = new ShowTags();
                        st.setTitle(item.title);
                        EpisodeTags et = new EpisodeTags();
                        et.setShowTags(st);
                        et.setSeason(season);
                        et.setEpisode(episode);
                        tags = et;
                    } else {
                        MovieTags mt = new MovieTags();
                        mt.setTitle(item.title);
                        tags = mt;
                    }
                }
                tags.downloadPoster(ctx);
                tags.save(ctx, mUri);
                if (NfoWriter.isNfoAutoExportEnabled(ctx)) {
                    try {
                        NfoWriter.export(mUri, tags, null);
                    } catch (IOException ignored) {
                    }
                }
                TraktService.onNewVideo(ctx);
                mHandler.post(() -> {
                    if (getActivity() != null) {
                        Toast.makeText(getActivity(), "Metadata updated", Toast.LENGTH_SHORT).show();
                        getActivity().setResult(Activity.RESULT_OK);
                        getActivity().finish();
                    }
                });
            } catch (Throwable t) {
                log.warn("confirmSelection failed", t);
                mHandler.post(() -> {
                    if (isAdded()) {
                        mProgress.setVisibility(View.GONE);
                        Toast.makeText(getContext(), "Failed to update metadata", Toast.LENGTH_SHORT).show();
                    }
                });
            }
        });
    }

    private void updateRadioView(View radio, boolean selected, boolean isDark) {
        if (radio == null || getResources() == null) return;
        float d = getResources().getDisplayMetrics().density;
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.OVAL);
        if (selected) {
            gd.setColor(Color.parseColor("#38BDF8"));
            gd.setStroke((int) (2 * d), Color.parseColor("#38BDF8"));
        } else {
            gd.setColor(Color.TRANSPARENT);
            gd.setStroke((int) (1.5f * d), isDark ? 0x66FFFFFF : 0x44000000);
        }
        radio.setBackground(gd);
    }

    private void showNumberPickerMenu(View anchor, boolean isSeason) {
        if (getActivity() == null) return;
        LiquidGlassMenu menu = new LiquidGlassMenu(getActivity(), anchor);
        int max = isSeason ? 20 : 40;
        for (int i = 1; i <= max; i++) {
            menu.add(i, (isSeason ? "Season " : "Episode ") + i);
        }
        menu.setOnMenuItemClickListener(item -> {
            if (isSeason) {
                mSelectedSeason = item.getItemId();
            } else {
                mSelectedEpisode = item.getItemId();
            }
            mAdapter.notifyDataSetChanged();
            return true;
        });
        menu.show();
    }

    private class EditInfoAdapter extends RecyclerView.Adapter<EditInfoAdapter.VH> {
        class VH extends RecyclerView.ViewHolder {
            final CardView card;
            final ImageView poster;
            final ImageView typeIcon;
            final TextView title;
            final TextView date;
            final TextView overview;
            final View radio;
            final LinearLayout tvControls;
            final TextView btnSeason;
            final TextView btnEpisode;
            final TextView btnConfirm;

            VH(@NonNull CardView card) {
                super(card);
                this.card = card;
                Context ctx = card.getContext();
                float d = ctx.getResources().getDisplayMetrics().density;

                LinearLayout root = new LinearLayout(ctx);
                root.setOrientation(LinearLayout.HORIZONTAL);
                root.setGravity(Gravity.CENTER_VERTICAL);
                int pad = (int) (12 * d);
                root.setPadding(pad, pad, pad, pad);

                CardView posterCard = new CardView(ctx);
                posterCard.setRadius(8f * d);
                posterCard.setCardElevation(0f);
                posterCard.setCardBackgroundColor(0x228E929B);
                poster = new ImageView(ctx);
                poster.setScaleType(ImageView.ScaleType.CENTER_CROP);
                posterCard.addView(poster, new ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams((int) (62 * d), (int) (92 * d));
                plp.setMarginEnd((int) (12 * d));
                root.addView(posterCard, plp);

                LinearLayout infoCol = new LinearLayout(ctx);
                infoCol.setOrientation(LinearLayout.VERTICAL);
                LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                ilp.setMarginEnd((int) (10 * d));

                LinearLayout titleRow = new LinearLayout(ctx);
                titleRow.setOrientation(LinearLayout.HORIZONTAL);
                titleRow.setGravity(Gravity.CENTER_VERTICAL);
                typeIcon = new ImageView(ctx);
                typeIcon.setImageResource(R.drawable.ic_file_video);
                LinearLayout.LayoutParams tilp = new LinearLayout.LayoutParams((int) (15 * d), (int) (15 * d));
                tilp.setMarginEnd((int) (6 * d));
                titleRow.addView(typeIcon, tilp);

                title = new TextView(ctx);
                title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
                title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
                title.setSingleLine(true);
                title.setEllipsize(TextUtils.TruncateAt.END);
                titleRow.addView(title, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                infoCol.addView(titleRow);

                date = new TextView(ctx);
                date.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
                date.setPadding(0, (int) (2 * d), 0, (int) (4 * d));
                infoCol.addView(date);

                overview = new TextView(ctx);
                overview.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
                overview.setMaxLines(3);
                overview.setEllipsize(TextUtils.TruncateAt.END);
                infoCol.addView(overview);

                tvControls = new LinearLayout(ctx);
                tvControls.setOrientation(LinearLayout.HORIZONTAL);
                tvControls.setPadding(0, (int) (8 * d), 0, 0);
                btnSeason = createPill(ctx, d, false);
                btnEpisode = createPill(ctx, d, false);
                btnConfirm = createPill(ctx, d, true);
                btnConfirm.setText("Confirm");
                tvControls.addView(btnSeason);
                tvControls.addView(btnEpisode);
                tvControls.addView(btnConfirm);
                infoCol.addView(tvControls);

                root.addView(infoCol, ilp);

                radio = new View(ctx);
                root.addView(radio, new LinearLayout.LayoutParams((int) (18 * d), (int) (18 * d)));

                card.addView(root, new ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            }

            private TextView createPill(Context ctx, float d, boolean primary) {
                TextView tv = new TextView(ctx);
                tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
                tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
                tv.setGravity(Gravity.CENTER);
                tv.setPadding((int) (12 * d), (int) (5 * d), (int) (12 * d), (int) (5 * d));
                GradientDrawable bg = new GradientDrawable();
                bg.setCornerRadius(10f * d);
                if (primary) {
                    bg.setColor(Color.parseColor("#38BDF8"));
                    tv.setTextColor(Color.WHITE);
                } else {
                    bg.setColor(0x2238BDF8);
                    tv.setTextColor(Color.parseColor("#38BDF8"));
                }
                tv.setBackground(bg);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.setMarginEnd((int) (8 * d));
                tv.setLayoutParams(lp);
                return tv;
            }
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            Context ctx = parent.getContext();
            float d = ctx.getResources().getDisplayMetrics().density;
            CardView card = new CardView(ctx);
            card.setRadius(14f * d);
            card.setCardElevation(2f * d);
            RecyclerView.LayoutParams lp = new RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = (int) (10 * d);
            card.setLayoutParams(lp);
            return new VH(card);
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int position) {
            MatchItem item = mItems.get(position);
            Context ctx = h.card.getContext();
            boolean isDark = ThemeManager.getInstance(ctx).isBlackTheme();
            boolean isIncognito = PrivateMode.isActive();

            h.card.setCardBackgroundColor(isIncognito ? 0xFF121214 : (isDark ? 0xFF1E2029 : 0xFFFFFFFF));
            h.title.setText(item.title);
            h.title.setTextColor(isDark ? Color.WHITE : Color.parseColor("#111318"));
            h.typeIcon.setColorFilter(Color.parseColor("#38BDF8"));
            h.date.setText(item.date != null ? item.date : "");
            h.date.setTextColor(isDark ? Color.parseColor("#8E929B") : Color.parseColor("#5A6070"));
            h.overview.setText(item.overview != null ? item.overview : "");
            h.overview.setVisibility(item.overview != null && !item.overview.isEmpty() ? View.VISIBLE : View.GONE);
            h.overview.setTextColor(isDark ? Color.parseColor("#B0B4BE") : Color.parseColor("#5A6070"));

            if (item.posterPath != null && !item.posterPath.isEmpty()) {
                Picasso.get().load("https://image.tmdb.org/t/p/w185" + item.posterPath)
                        .placeholder(R.drawable.filetype_new_video_poster)
                        .error(R.drawable.filetype_new_video_poster)
                        .into(h.poster);
            } else {
                h.poster.setImageResource(R.drawable.filetype_new_video_poster);
            }

            boolean selected = (position == mSelectedPosition && !mRawDataSelected);
            updateRadioView(h.radio, selected, isDark);

            if (item.isTv && selected) {
                h.tvControls.setVisibility(View.VISIBLE);
                h.btnSeason.setText("S" + mSelectedSeason);
                h.btnEpisode.setText("E" + mSelectedEpisode);
                h.btnSeason.setOnClickListener(v -> showNumberPickerMenu(v, true));
                h.btnEpisode.setOnClickListener(v -> showNumberPickerMenu(v, false));
                h.btnConfirm.setOnClickListener(v -> confirmSelection(item));
            } else {
                h.tvControls.setVisibility(View.GONE);
            }

            h.card.setOnClickListener(v -> {
                mRawDataSelected = false;
                updateRadioView(mRawRadio, false, isDark);
                mSelectedPosition = h.getBindingAdapterPosition();
                notifyDataSetChanged();
                if (!item.isTv) {
                    confirmSelection(item);
                }
            });
        }

        @Override
        public int getItemCount() {
            return mItems.size();
        }
    }
}
