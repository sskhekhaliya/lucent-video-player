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

package com.archos.mediacenter.video.info;

import com.archos.mediacenter.video.sync.TmdbCatalogClient;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.SearchManager;
import android.content.ComponentName;
import android.content.ContentUris;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.LinearSmoothScroller;
import androidx.recyclerview.widget.RecyclerView;
import com.archos.mediacenter.video.browser.BrowserCategory;
import com.archos.mediacenter.video.browser.LucentItemActionDialog;
import com.archos.mediacenter.video.browser.download.LucentDownloadManager;
import com.archos.mediacenter.video.browser.download.LucentDownloadTask;
import com.archos.mediacenter.video.browser.loader.GenreContentLoader;
import com.archos.mediacenter.video.ui.LiquidGlassMenu;
import com.archos.mediacenter.video.browser.BrowserByIndexedVideos.CursorBrowserByVideo;
import com.archos.mediacenter.video.browser.loader.VideoLoader;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.content.ContentValues;
import com.archos.mediaprovider.video.ScraperStore;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.util.Log;
import android.view.Gravity;
import com.archos.mediacenter.video.browser.QueryBrowserActivityVideo;
import java.io.File;
import java.net.URLEncoder;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.LinkedHashSet;
import java.util.LinkedHashMap;
import android.os.Looper;
import android.os.IBinder;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.StyleSpan;
import android.text.TextUtils;
import android.text.format.Formatter;
import android.util.Pair;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;

import java.util.Locale;
import android.view.animation.Animation;
import android.view.animation.AnimationUtils;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.IntentSenderRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.content.res.AppCompatResources;
import androidx.appcompat.widget.Toolbar;
import androidx.cardview.widget.CardView;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import com.archos.mediacenter.video.utils.MiscUtils;
import androidx.fragment.app.Fragment;
import androidx.loader.app.LoaderManager;
import androidx.loader.content.CursorLoader;
import androidx.loader.content.Loader;
import androidx.palette.graphics.Palette;

import com.archos.environment.NetworkState;
import com.archos.filecorelibrary.FileUtils;
import com.archos.filecorelibrary.FileUtilsQ;
import com.archos.mediacenter.filecoreextension.UriUtils;
import com.archos.mediacenter.utils.MediaUtils;
import com.archos.mediacenter.utils.imageview.ImageProcessor;
import com.archos.mediacenter.utils.imageview.ImageViewSetter;
import com.archos.mediacenter.utils.imageview.ImageViewSetterConfiguration;
import com.archos.mediacenter.utils.videodb.VideoDbInfo;
import com.archos.mediacenter.utils.videodb.XmlDb;
import com.archos.mediacenter.video.CustomApplication;
import com.archos.mediacenter.video.R;
import com.archos.mediacenter.video.browser.LucentHomeFragment;
import com.archos.mediacenter.video.browser.LucentWidgetManager;
import com.archos.mediacenter.video.browser.adapters.mappers.AnimesNShowsMapper;
import com.archos.mediacenter.video.browser.adapters.mappers.TvshowCursorMapper;
import com.archos.mediacenter.video.browser.adapters.object.Base;
import com.archos.mediacenter.video.browser.adapters.object.Tvshow;
import com.archos.mediacenter.video.browser.loader.AllTvshowsLoader;
import com.archos.mediacenter.video.browser.loader.AnimesNShowsLoader;
import com.archos.mediacenter.video.browser.loader.LastAddedLoader;
import com.archos.mediacenter.video.browser.loader.MoviesLoader;
import com.archos.mediacenter.video.browser.loader.WatchingUpNextLoader;
import com.archos.mediacenter.video.browser.Delete;
import com.archos.mediacenter.video.browser.FileManagerService;
import com.archos.mediacenter.video.browser.MainActivity;
import com.archos.mediacenter.video.browser.adapters.mappers.VideoCursorMapper;
import com.archos.mediacenter.video.browser.adapters.mappers.CollectionCursorMapper;
import com.archos.mediacenter.video.browser.adapters.object.Collection;
import com.archos.mediacenter.video.browser.adapters.object.Episode;
import com.archos.mediacenter.video.browser.adapters.object.Movie;
import com.archos.mediacenter.video.browser.adapters.object.NonIndexedVideo;
import com.archos.mediacenter.video.browser.adapters.object.Video;
import com.archos.mediacenter.video.browser.dialogs.DialogRetrieveSubtitles;
import com.archos.mediacenter.video.player.PlaybackQueue;
import com.archos.mediacenter.video.player.PlaybackQueueItem;
import com.archos.mediacenter.video.browser.dialogs.Paste;
import com.archos.mediacenter.video.browser.filebrowsing.BrowserByFolder;
import com.archos.mediacenter.video.browser.loader.CollectionLoader;
import com.archos.mediacenter.video.browser.loader.NextEpisodeLoader;
import com.archos.mediacenter.video.browser.subtitlesmanager.SubtitleManager;
import com.archos.mediacenter.video.leanback.CompatibleCursorMapperConverter;
import com.archos.mediacenter.video.picasso.ThumbnailRequestHandler;
import com.archos.mediacenter.video.player.Player;
import com.archos.mediacenter.video.player.PlayerService;
import com.archos.mediacenter.video.player.PrivateMode;
import com.archos.mediacenter.utils.BitmapUtils;
import com.archos.mediacenter.video.utils.BackdropColorExtractor;
import com.archos.mediacenter.video.utils.DbUtils;
import com.archos.mediacenter.video.utils.DelayedBackgroundLoader;
import com.archos.mediacenter.video.utils.LucentArtworkCache;
import com.archos.mediacenter.video.utils.ShimmerScanView;
import com.archos.mediacenter.video.utils.CodecDiscovery;
import com.archos.mediacenter.video.utils.ExternalPlayerResultListener;
import com.archos.mediacenter.video.utils.ThemeManager;
import com.archos.mediacenter.video.utils.ExternalPlayerWithResultStarter;
import com.archos.mediacenter.video.utils.PlayUtils;
import com.archos.mediacenter.video.utils.StoreRatingDialogBuilder;
import com.archos.mediacenter.video.utils.SubtitlesDownloaderActivity2;
import com.archos.mediacenter.video.utils.TrailerServiceIconFactory;
import com.archos.mediacenter.video.utils.VideoMetadata;
import com.archos.mediaprovider.video.VideoStore;
import com.archos.mediaprovider.video.VideoStoreImportImpl;
import com.archos.mediascraper.BaseTags;
import com.archos.mediascraper.EpisodeTags;
import com.archos.mediascraper.MovieTags;
import com.archos.mediascraper.NfoWriter;
import com.archos.mediascraper.Scraper;
import com.archos.mediascraper.ScraperImage;
import com.archos.mediascraper.ScraperTrailer;
import com.archos.mediascraper.ShowTags;
import com.archos.mediascraper.StringUtils;
import com.archos.mediascraper.VideoTags;
import com.github.ksoichiro.android.observablescrollview.ObservableScrollView;
import com.github.ksoichiro.android.observablescrollview.ObservableScrollViewCallbacks;
import com.github.ksoichiro.android.observablescrollview.ScrollState;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.squareup.picasso.Picasso;
import com.archos.mediacenter.video.utils.VideoUtils;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import org.json.JSONArray;
import org.json.JSONObject;
import android.os.AsyncTask;

import java.beans.PropertyChangeListener;
import java.io.IOException;
import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.ArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static com.archos.mediacenter.video.browser.subtitlesmanager.ISO639codes.generateTrackName;
import static com.archos.mediacenter.video.browser.subtitlesmanager.ISO639codes.replaceLanguageCodeInString;
import static com.archos.mediacenter.video.utils.VideoUtils.getFileUriStringFromContentUri;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * A placeholder fragment containing a simple view.
 */
public class VideoInfoActivityFragment extends Fragment implements LoaderManager.LoaderCallbacks<Cursor>,
        View.OnClickListener, PlayUtils.SubtitleDownloadListener, XmlDb.ParseListener,
        Toolbar.OnMenuItemClickListener, Delete.DeleteListener, ObservableScrollViewCallbacks,
        Animation.AnimationListener, ExternalPlayerWithResultStarter {

    private static final boolean DBG_LISTENER = false;

    private static final Logger log = LoggerFactory.getLogger(VideoInfoActivityFragment.class);

    /** A serialized com.archos.mediacenter.video.leanback.adapter.object.Video */
    public static final String EXTRA_VIDEO = "VIDEO";
    public static final String EXTRA_FORCE_VIDEO_SELECTION = VideoInfoActivity.EXTRA_FORCE_VIDEO_SELECTION;
    /** The id of the video in the MediaDB (long) */
    public static final String EXTRA_VIDEO_ID = VideoInfoActivity.EXTRA_VIDEO_ID;

    public static final String EXTRA_LAUNCHED_FROM_PLAYER = VideoInfoActivity.EXTRA_LAUNCHED_FROM_PLAYER;
    public static final String EXTRA_VIDEO_PATH = "video_path";
    public static final String EXTRA_METADATA_CACHE = "metadata_cache";
    public static final String EXTRA_SUBTITLE_CACHE = "subtitle_cache";
    public static final String EXTRA_COLLECTION_ID = VideoInfoActivity.EXTRA_COLLECTION_ID;
    public static final String EXTRA_COLLECTION_NAME = VideoInfoActivity.EXTRA_COLLECTION_NAME;
    private static final int LOADER_COLLECTION_DETAILS = 1001;
    private static final int LOADER_COLLECTION_MOVIES = 1002;
    public static final int REQUEST_CODE_SUBTITLES_DOWNLOADER_ACTIVITY = 987;
    public static final int REQUEST_BACKDROP_ACTIVITY = 988;
    private static final int PLAY_ACTIVITY_REQUEST_CODE = 989;

    private static final int DELETE_GROUP = 1;
    private View mRoot;

    // private Context mContext;

    // need to be static otherwise ActivityResultLauncher find them null
    private Delete delete;
    private List<Uri> deleteUrisList;

    private final ActivityResultLauncher<Intent> playLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> ExternalPlayerResultListener.getInstance().onActivityResult(
                    PLAY_ACTIVITY_REQUEST_CODE, result.getResultCode(), result.getData()));

    private final ActivityResultLauncher<Intent> subtitleLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (result.getResultCode() == Activity.RESULT_OK)
                    onSubtitleResult();
            });

    private final ActivityResultLauncher<Intent> backdropLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (result.getResultCode() == Activity.RESULT_OK)
                    onBackdropResult();
            });

    private final ActivityResultLauncher<Intent> posterLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (result.getResultCode() == Activity.RESULT_OK)
                    onPosterResult();
            });

    private final ActivityResultLauncher<Intent> heroArtworkLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null) {
                    if (result.getData().getBooleanExtra(VideoInfoPosterBackdropActivity.RESULT_RESET_ARTWORK, false)) {
                        resetHeroArtwork();
                        return;
                    }
                    String selectedUrl = result.getData()
                            .getStringExtra(VideoInfoPosterBackdropActivity.RESULT_SELECTED_HERO_URL);
                    if (selectedUrl != null && !selectedUrl.isEmpty()) {
                        applyNewHeroArtwork(selectedUrl);
                    }
                }
            });

    private final ActivityResultLauncher<Intent> logoArtworkLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null) {
                    if (result.getData().getBooleanExtra(VideoInfoPosterBackdropActivity.RESULT_RESET_ARTWORK, false)) {
                        resetLogoArtwork();
                        return;
                    }
                    String selectedUrl = result.getData()
                            .getStringExtra(VideoInfoPosterBackdropActivity.RESULT_SELECTED_HERO_URL);
                    if (selectedUrl != null && !selectedUrl.isEmpty()) {
                        applyNewLogoArtwork(selectedUrl);
                    }
                }
            });

    private final ActivityResultLauncher<IntentSenderRequest> deleteLauncher = registerForActivityResult(
            new ActivityResultContracts.StartIntentSenderForResult(),
            result -> { // result can be RESULT_OK, RESULT_CANCELED
                Context context = getActivity();
                if (log.isDebugEnabled())
                    log.debug("ActivityResultLauncher deleteLauncher: result {}", result.toString());
                if (result.getResultCode() == Activity.RESULT_OK) {
                    if (log.isDebugEnabled())
                        log.debug("ActivityResultLauncher deleteLauncher: OK, deleteUris {}",
                                ((deleteUrisList != null) ? Arrays.toString(deleteUrisList.toArray()) : null));
                    if (delete != null && deleteUrisList != null && deleteUrisList.size() >= 1) {
                        if (log.isDebugEnabled())
                            log.debug("ActivityResultLauncher deleteLauncher: calling delete.deleteOK on {}",
                                    deleteUrisList.get(0));
                        delete.deleteOK(deleteUrisList.get(0));
                    }
                } else {
                    if (log.isDebugEnabled())
                        log.debug("ActivityResultLauncher deleteLauncher: NO, deleteUris {}",
                                ((deleteUrisList != null) ? Arrays.toString(deleteUrisList.toArray()) : null));
                    if (delete != null && deleteUrisList != null && deleteUrisList.size() > 1)
                        delete.deleteNOK(deleteUrisList.get(0));
                }
            });

    private Video mCurrentVideo;
    private Boolean mIsVideoMovie = null;
    private ThumbnailAsyncTask mThumbnailTask;

    private HashMap<String, VideoMetadata> mVideoMetadateCache;
    private HashMap<String, List<SubtitleManager.SubtitleFile>> mSubtitleListCache;
    private VideoInfoTask mVideoInfoTask;
    private SubtitleFilesListerTask mSubtitleFilesListerTask;
    private FullScraperTagsTask mFullScraperTagsTask;

    private boolean mIsLeavingPlayerActivity = false;

    private int mColor; // dark background color for cardview

    /**
     * pre-play subtitle download dialog is displayed only in case the wait is long
     * than DIALOG_LAUNCH_DELAY_MS
     */
    private static final int DIALOG_LAUNCH_DELAY_MS = 2000;
    private boolean mDownloadingSubs = false;
    private DialogRetrieveSubtitles mDialogRetrieveSubtitles;
    private List<Video> mVideoList;

    private boolean mSelectCurrentVideo;

    // poster
    private View mWatchedView;

    // scrap details
    private TextView mCastTextView;
    private TextView mScrapDirector;
    private TextView mScrapDirectorTitle;
    private TextView mScrapWriter;
    private TextView mScrapWriterTitle;
    private View mIMDBIcon;
    private View mTMDBIcon;
    private View mTVDBIcon;
    private LinearLayout mScrapTrailers;
    private LinearLayout mSourceLayout;
    private VideoBadgePresenter mVideoBadgePresenter;
    private View mScrapDetailsCard;
    private CardView mScrapTrailersContainer;
    private View mScraperContainer;
    private TextView mCastTextViewTitle;

    // Backdrop
    private ImageViewSetter mBackgroundSetter;
    private ImageProcessor mBackgroundLoader;
    private ImageView mApplicationBackdrop;
    private View mBackdropVignette;
    private int mCurrentPageThemeColor = Color.parseColor("#0B0C10");

    public int getCurrentPageThemeColor() {
        return mCurrentPageThemeColor;
    }

    private int getInitialThemeColor() {
        Context ctx = getActivity() != null ? getActivity() : getContext();
        boolean isIncognito = PrivateMode.isActive();
        boolean isDark = ctx != null ? ThemeManager.getInstance(ctx).isBlackTheme() : true;
        if (isIncognito) {
            return Color.parseColor("#121214");
        } else if (isDark) {
            return Color.parseColor("#0B0C10");
        } else {
            return Color.parseColor("#F4F6F9");
        }
    }

    private String mCurrentBackdropUrl;
    private com.squareup.picasso.Target mHeroPicassoTarget;
    private ShimmerScanView mHeroShimmerScan;

    // file info
    private View mFileInfoContent;
    private TextView mFileInfoHeader;
    private TextView mFileNameTextView;
    private TextView mFilePathTextView;
    private TextView mDecoderTextView;
    private View mTechnicalDisplayInfoRow;
    private TextView mTechnicalInfoTextView;
    private View mTechnicalHdmiInfoRow;
    private TextView mTechnicalHdmiInfoTextView;
    private View mTechnicalMediaCodecInfoRow;
    private TextView mTechnicalMediaCodecInfoTextView;
    private View mTechnicalSpatializationInfoRow;
    private TextView mTechnicalSpatializationInfoTextView;
    private View mFileInfoContainerLoading;
    private View mFileInfoAudioVideoContainer;
    private TextView mAudioTrackTextView;
    private TextView mFileSize;
    private TextView mVideoQualityLine;
    private TextView mVideoBitrateText;
    private TextView mVideoFpsText;
    private TextView mVideoBitDepthText;
    private TextView mDuration;
    private TextView mVideoTrackTextView;
    private CardView mFileInfoContainer;

    // subs
    private View mSubtitleContent;
    private TextView mSubtitleHeader;
    private View mSubtitleDownloadButton;
    private CardView mSubtitleContainer;
    private TextView mSubtitleTrack;

    // plot card
    private CardView mScraperPlotContainer;
    private TextView mPlotTextView;
    private TextView mScrapStudio;
    private TextView mScrapYear;
    private TextView mScrapDuration;
    private TextView mScrapRating;
    private View mScrapStudioContainer;
    private TextView mScrapContentRating;
    private View mScrapContentRatingContainer;

    // play buttons and poster

    private CardView mActionButtonsContainer;
    private CardView mNavActionButtonsContainer;
    private Button mRemoteResumeButton;
    private FloatingActionButton mGenericPlayButton;
    private Button mResumeLocalButton;
    private Button mPlayButton;
    private Button mNextEpisodeButton;
    private Button mListEpisodesButton;
    private ImageView mPosterImageView;

    /** The next episode, if there is one. */
    private Episode mNextEpisode;

    /** The id of the show the current episode belongs to, if any. */
    private long mShowId = -1;

    //
    private CardView mButtonsContainer;
    private Button mScrapButton;
    private Button mIndexButton;

    // Infuse-style Header Views
    private ImageView mInfuseHeroLogo;
    private TextView mInfuseHeroTitle;
    private TextView mInfuseMetaDuration;
    private TextView mInfuseMetaDate;
    private TextView mInfuseMetaAge;
    private TextView mInfuseMetaResolution;
    private TextView mInfuseMetaGenre;
    private View mInfuseAudioLanguagesScroll;
    private LinearLayout mInfuseAudioLanguagesContainer;
    private View mInfusePlayButton;
    private View mInfusePlayProgressFill;
    private TextView mInfusePlayText;
    private ImageButton mInfuseActionWatched;
    private ImageButton mInfuseActionDownload;
    private ImageButton mInfuseActionBookmark;
    private ImageButton mInfuseActionStar;
    private ImageButton mInfuseActionTrash;
    private TextView mInfuseSynopsis;
    private boolean mIsSynopsisExpanded = false;
    private View mInfuseCriticRatings;
    private View mInfuseBadgeImdbContainer;
    private TextView mInfuseBadgeImdb;
    private View mInfuseSpaceTmdb;
    private View mInfuseBadgeTmdbContainer;
    private TextView mInfuseBadgeTmdb;
    private View mInfuseSpaceRt;
    private View mInfuseBadgeRtContainer;
    private TextView mInfuseBadgeRt;
    private View mInfuseSpacePopcorn;
    private View mInfuseBadgePopcornContainer;
    private TextView mInfuseBadgePopcorn;
    private View mInfuseSpaceMeta;
    private View mInfuseBadgeMetaContainer;
    private TextView mInfuseBadgeMeta;
    private LucentArtworkCache.CriticRatings mSeriesCriticRatings;

    private View mLucentCastSection;
    private LinearLayout mLucentCastContainer;
    private List<CastMember> mSeriesCastMembers;
    private View mLucentGenreSection;
    private LinearLayout mLucentGenreContainer;

    // Series & Episodes Views
    private TextView mInfuseEpisodeName;
    private View mLucentEpisodesSection;
    private View mBtnSeasonSelector;
    private TextView mTvSeasonTitle;
    private ImageView mIvSeasonDropdownArrow;
    private TextView mBtnViewAllEpisodes;
    private RecyclerView mEpisodesRecyclerView;
    private HorizontalScrollView mEpisodeBatchScroll;
    private LinearLayout mEpisodeBatchContainer;
    private int mCurrentSelectedBatchIndex = -1;
    private RecyclerView.OnScrollListener mEpisodeScrollListener;
    private final Set<Long> mFetchedShowsOnDemand = new HashSet<>();
    private final Set<String> mFetchedSeasonKeys = new HashSet<>();
    private final Set<String> mFullyLoadedSeasons = new HashSet<>();
    private final Map<String, Integer> mSeasonTotalEpisodesMap = new HashMap<>();
    private boolean mIsLoadingMoreEpisodes = false;
    private int mPendingBatchTargetPos = -1;
    private boolean mPreserveEpisodeScrollPosition = false;
    private EpisodeAdapter mEpisodesAdapter;
    private final List<Episode> mCurrentSeasonEpisodes = new ArrayList<>();
    private final Map<Integer, List<Episode>> mSeasonEpisodesMap = new LinkedHashMap<>();
    private final Map<Integer, String> mSeasonNamesMap = new java.util.concurrent.ConcurrentHashMap<>();
    private final List<Integer> mSeasonNumbers = new ArrayList<>();
    private int mCurrentSeasonNumber = -1;
    private boolean mUserSelectedSeason = false;
    private long mSelectedEpisodeId = -1;
    private boolean mAutoSelectDefaultEpisode = false;
    private boolean mAutoSelectConsumed = false;
    private long mDefaultShowEpisodeDuration = 0;
    private boolean mIsMiniseries = false;

    // Collection mode & views
    private boolean mIsCollection = false;
    private long mCollectionId = -1;
    private String mCollectionTitle = null;
    private Collection mCollection = null;
    private final List<Movie> mCollectionMoviesList = new ArrayList<>();
    private View mLucentCollectionMoviesSection;
    private TextView mCollectionMoviesHeader;
    private TextView mCollectionMoviesCounter;
    private RecyclerView mCollectionMoviesRecycler;
    private CollectionMoviesAdapter mCollectionMoviesAdapter;

    // Source Widget Section
    private String mSourceWidgetId = null;
    private String mSourceWidgetTitle = null;
    private String mEffectiveSourceWidgetId = null;
    private String mEffectiveSourceWidgetTitle = null;
    private View mLucentSourceWidgetSection;
    private TextView mLucentSourceWidgetTitle;
    private RecyclerView mLucentSourceWidgetRecycler;
    private final List<Object> mSourceWidgetItems = new ArrayList<>();
    private SourceWidgetAdapter mSourceWidgetAdapter;
    private boolean mSourceWidgetLoaded = false;

    // titlebars
    private Toolbar mTitleBar;
    private TextView mSecondaryEpisodeTitleView;
    private TextView mSecondaryEpisodeSeasonView;
    private TextView mSecondaryTitleTextView;
    private View mTitleBarContent;
    private View mToolbarContainer;
    private ViewGroup mSecondaryTitleBar;
    private TextView mTitleTextView;
    private TextView mEpisodeSeasonView;
    private TextView mEpisodeTitleView;

    private ObservableScrollView mScrollView;

    private Animation mFABShowAnimation, mFABHideAnimation, mToolbarShowAnimation;
    private FABAnimationManager mFABManager;

    private String mIMDBId;
    private String mOriginalLanguage;
    private long mTMDBId;
    private long mTVDBId;
    private long mOnlineId = -1;
    private Bitmap mBitmap;
    private String mPath;
    private boolean mIsLaunchFromPlayer;
    private long mVideoIdFromPlayer;
    private String mVideoPathFromPlayer;
    private TextView mGenreTextView;
    private BaseTags mTags;
    private int mPlayerType;
    private boolean mWatchedStatus;
    private int mHeaderHeight;
    private boolean mIsPortraitMode;

    private static boolean isFileManagerServiceBound = false;

    private NetworkState networkState = null;
    private PropertyChangeListener propertyChangeListener = null;
    private boolean mNetworkStateListenerAdded = false;

    private Paste mPasteDialog; // download dialog
    private Uri mLastIndexed; // keep last index uri to avoid asking it twice (for example when leaving
                              // fragment and coming back while video hasn't yet been indexed)
    private VideoMetadata mVideoMetadataFromPlayer;
    private TextView mFileError;

    private boolean isFilePlayable = true;

    public static VideoInfoActivityFragment getInstance(Video video, Uri path, long id, boolean forceVideoSelection) {
        return getInstance(video, path, id, forceVideoSelection, -1, null);
    }

    public static VideoInfoActivityFragment getInstance(Video video, Uri path, long id, boolean forceVideoSelection,
            long collectionId, String collectionTitle) {
        if (log.isDebugEnabled())
            log.debug("VideoInfoActivityFragment for uri={}", path);
        Bundle arguments = new Bundle();
        arguments.putSerializable(EXTRA_VIDEO, video);
        if (path != null)
            arguments.putString(EXTRA_VIDEO_PATH, path.toString());
        arguments.putBoolean(EXTRA_FORCE_VIDEO_SELECTION, forceVideoSelection);
        arguments.putLong(EXTRA_VIDEO_ID, id);
        if (collectionId > 0) {
            arguments.putLong(EXTRA_COLLECTION_ID, collectionId);
            arguments.putString(EXTRA_COLLECTION_NAME, collectionTitle);
        }
        VideoInfoActivityFragment fragment = new VideoInfoActivityFragment();
        fragment.setArguments(arguments);
        return fragment;
    }

    public static VideoInfoActivityFragment getInstanceForCollection(long collectionId, String title) {
        return getInstance(null, null, -1, false, collectionId, title);
    }

    public VideoInfoActivityFragment() {
    }

    public void onCreate(Bundle save) {
        if (log.isDebugEnabled())
            log.debug("onCreate");
        super.onCreate(save);
        if (getArguments() != null) {
            mCollectionId = getArguments().getLong(EXTRA_COLLECTION_ID, -1);
            mCollectionTitle = getArguments().getString(EXTRA_COLLECTION_NAME, null);
            mSourceWidgetId = getArguments().getString(VideoInfoActivity.EXTRA_SOURCE_WIDGET_ID, null);
            mSourceWidgetTitle = getArguments().getString(VideoInfoActivity.EXTRA_SOURCE_WIDGET_TITLE, null);
        }
        if (getActivity() != null && getActivity().getIntent() != null) {
            if (mCollectionId == -1) {
                mCollectionId = getActivity().getIntent().getLongExtra(EXTRA_COLLECTION_ID, -1);
                mCollectionTitle = getActivity().getIntent().getStringExtra(EXTRA_COLLECTION_NAME);
            }
            if (mSourceWidgetId == null) {
                mSourceWidgetId = getActivity().getIntent().getStringExtra(VideoInfoActivity.EXTRA_SOURCE_WIDGET_ID);
                mSourceWidgetTitle = getActivity().getIntent()
                        .getStringExtra(VideoInfoActivity.EXTRA_SOURCE_WIDGET_TITLE);
            }
        }
        mIsCollection = (mCollectionId > 0);
        if (mIsCollection && (mCollectionTitle == null || mCollectionTitle.isEmpty())) {
            mCollectionTitle = LucentArtworkCache.getCollectionTitle(getContext(), mCollectionId);
        }
        deleteUrisList = new ArrayList<>();
        // pass the right deleteLauncher linked to activity
        FileUtilsQ.setDeleteLauncher(deleteLauncher);
        if (getContext() != null) {
            com.archos.mediacenter.video.sync.FirebaseSyncManager.getInstance(getContext())
                    .addCustomPosterListener(mCustomPosterListener);
        }
        CustomApplication.resetLastVideoPlayed();
        mVideoList = new ArrayList<>();
        mBackgroundLoader = new DelayedBackgroundLoader(getActivity(), 0, 1.0f);
        ((DelayedBackgroundLoader) mBackgroundLoader).setOnBitmapLoadedListener(bitmap -> {
            if (bitmap != null && !bitmap.isRecycled() && isAdded()) {
                boolean isDark = ThemeManager.getInstance(getActivity() != null ? getActivity() : getContext())
                        .isBlackTheme();
                int dominantColor = BackdropColorExtractor.extractDominantColor(bitmap, isDark);
                applyPageThemeColor(dominantColor);
            }
        });
        ImageViewSetterConfiguration config = ImageViewSetterConfiguration.Builder.createNew()
                .setUseCache(false)
                .build();
        mBackgroundSetter = new ImageViewSetter(getActivity(), config);
        mSubtitleListCache = new HashMap<>();
        mColor = ThemeManager.getInstance(getActivity()).getDetailsPrimaryColor();
    }

    @SuppressWarnings({ "deprecation", "unchecked" }) // getSerializableExtra/getSerializable: API 33+ branch uses typed
                                                      // form; else branch suppressed
    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container,
            Bundle savedInstanceState) {
        if (log.isDebugEnabled())
            log.debug("onCreateView");
        mRoot = inflater.inflate(R.layout.video_info2_fragment, container, false);
        mScrollView = (ObservableScrollView) mRoot.findViewById(R.id.scrollView);
        mIsPortraitMode = getResources().getConfiguration().orientation == Configuration.ORIENTATION_PORTRAIT;
        mGenericPlayButton = (FloatingActionButton) mRoot.findViewById(R.id.play_toolbar);
        mGenericPlayButton.setVisibility(View.GONE);
        // mContext = getContext();
        mFABShowAnimation = AnimationUtils.loadAnimation(getContext(), R.anim.fab_show_anim);
        mFABHideAnimation = AnimationUtils.loadAnimation(getContext(), R.anim.fab_hide_anim);
        mToolbarShowAnimation = AnimationUtils.loadAnimation(getContext(), R.anim.video_info_toolbar_show);
        mToolbarShowAnimation.setAnimationListener(this);
        mFABManager = new FABAnimationManager(mGenericPlayButton, mFABHideAnimation, mFABShowAnimation);
        mTitleBar = (Toolbar) mRoot.findViewById(R.id.titlebar);
        mTitleBarContent = mRoot.findViewById(R.id.titlebar_content);
        if (mTitleBarContent != null) {
            mTitleBarContent.setVisibility(View.GONE);
        }

        mSecondaryTitleBar = (ViewGroup) mRoot.findViewById(R.id.secondary_titlebar);
        if (mSecondaryTitleBar != null) {
            mToolbarContainer = mRoot.findViewById(R.id.toolbar_container);
            mTitleBarContent.setVisibility(View.GONE);
            mSecondaryEpisodeTitleView = (TextView) mSecondaryTitleBar.findViewById(R.id.episode_title_view);
            mSecondaryEpisodeSeasonView = (TextView) mSecondaryTitleBar.findViewById(R.id.s_e_text_view);
            mSecondaryTitleTextView = (TextView) mSecondaryTitleBar.findViewById(R.id.title_view);

        }
        mTitleBar.setOnMenuItemClickListener(this);
        // Public Toolbar API equivalent of
        // ToolbarWidgetWrapper.setDisplayOptions(DISPLAY_HOME_AS_UP):
        // shows the same themed "up" arrow (abc_ic_ab_back_material, tinted via
        // ?attr/colorControlNormal) that AppCompat's ActionBar/ToolbarWidgetWrapper use
        // by
        // default, without hooking this Toolbar into setSupportActionBar()'s menu/title
        // dispatch, which this fragment already manages itself below.
        mTitleBar.setNavigationIcon(AppCompatResources.getDrawable(getContext(),
                R.drawable.ic_infuse_chevron_back));
        mTitleBar.setNavigationContentDescription(androidx.appcompat.R.string.abc_action_bar_up_description);
        mTitleBar.setNavigationOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                getActivity().getOnBackPressedDispatcher().onBackPressed();
            }
        });
        mEpisodeTitleView = (TextView) mTitleBarContent.findViewById(R.id.episode_title_view);
        mEpisodeSeasonView = (TextView) mTitleBarContent.findViewById(R.id.s_e_text_view);

        mTitleTextView = (TextView) mTitleBarContent.findViewById(R.id.title_view);

        mTitleTextView = (TextView) mTitleBarContent.findViewById(R.id.title_view);
        setBackdropToApplicationBackground();

        mFileInfoContent = mRoot.findViewById(R.id.file_info_content);
        mFileInfoHeader = (TextView) mRoot.findViewById(R.id.file_info_header);
        mFileInfoHeader.setOnClickListener(this);
        mDecoderTextView = (TextView) mRoot.findViewById(R.id.video_decoder);
        mTechnicalDisplayInfoRow = mRoot.findViewById(R.id.technical_display_info_row);
        mTechnicalInfoTextView = (TextView) mRoot.findViewById(R.id.technical_info);
        mTechnicalHdmiInfoRow = mRoot.findViewById(R.id.technical_hdmi_info_row);
        mTechnicalHdmiInfoTextView = (TextView) mRoot.findViewById(R.id.technical_hdmi_info);
        mTechnicalMediaCodecInfoRow = mRoot.findViewById(R.id.technical_mediacodec_info_row);
        mTechnicalMediaCodecInfoTextView = (TextView) mRoot.findViewById(R.id.technical_mediacodec_info);
        mTechnicalSpatializationInfoRow = mRoot.findViewById(R.id.technical_spatialization_info_row);
        mTechnicalSpatializationInfoTextView = (TextView) mRoot.findViewById(R.id.technical_spatialization_info);
        mSubtitleHeader = (TextView) mRoot.findViewById(R.id.subtitle_header);
        mSubtitleHeader.setOnClickListener(this);
        mSubtitleContent = mRoot.findViewById(R.id.subtitle_content);
        mSubtitleContainer = (CardView) mRoot.findViewById(R.id.subtitles_container);
        mSubtitleDownloadButton = mSubtitleContent.findViewById(R.id.subtitles_online);
        mSubtitleDownloadButton.setOnClickListener(this);
        mResumeLocalButton = (Button) mRoot.findViewById(R.id.resume);
        mPlayButton = (Button) mRoot.findViewById(R.id.play);
        mNextEpisodeButton = (Button) mRoot.findViewById(R.id.next_episode);
        mListEpisodesButton = (Button) mRoot.findViewById(R.id.list_episodes);
        mActionButtonsContainer = (CardView) mRoot.findViewById(R.id.action_buttons_container);
        mNavActionButtonsContainer = (CardView) mRoot.findViewById(R.id.nav_action_buttons_container);
        mResumeLocalButton.setOnClickListener(this);
        mPlayButton.setOnClickListener(this);
        mNextEpisodeButton.setOnClickListener(this);
        mListEpisodesButton.setOnClickListener(this);
        mRemoteResumeButton = (Button) mRoot.findViewById(R.id.remote_resume);
        mRemoteResumeButton.setOnClickListener(this);
        mSourceLayout = (LinearLayout) mRoot.findViewById(R.id.source_layout);
        mFileInfoContainer = (CardView) mRoot.findViewById(R.id.info_file_container);
        mFileNameTextView = (TextView) mFileInfoContainer.findViewById(R.id.file_name);
        mFilePathTextView = (TextView) mFileInfoContainer.findViewById(R.id.file_path);
        mFileSize = (TextView) mRoot.findViewById(R.id.filesize);
        mVideoQualityLine = (TextView) mRoot.findViewById(R.id.video_quality_line);
        mVideoBitrateText = (TextView) mRoot.findViewById(R.id.video_bitrate_text);
        mVideoFpsText = (TextView) mRoot.findViewById(R.id.video_fps_text);
        mVideoBitDepthText = (TextView) mRoot.findViewById(R.id.video_bitdepth_text);
        mFileError = (TextView) mRoot.findViewById(R.id.file_error);
        mDuration = (TextView) mRoot.findViewById(R.id.duration);
        mFileInfoAudioVideoContainer = mRoot.findViewById(R.id.audio_video_info);
        mSubtitleTrack = (TextView) mRoot.findViewById(R.id.subtitle_track);
        mSubtitleTrack.setVisibility(View.GONE);
        mFileInfoContainerLoading = mRoot.findViewById(R.id.audio_video_info_processing);
        mPosterImageView = (ImageView) mRoot.findViewById(R.id.poster);
        mPosterImageView.setOnClickListener(this);
        mWatchedView = mRoot.findViewById(R.id.trakt_watched);
        // poster animation
        mPosterImageView.setTransitionName(VideoInfoActivity.SHARED_ELEMENT_NAME);
        mVideoTrackTextView = (TextView) mRoot.findViewById(R.id.video_track);
        mAudioTrackTextView = (TextView) mRoot.findViewById(R.id.audio_track);
        mIndexButton = (Button) mRoot.findViewById(R.id.index_button);
        mIndexButton.setOnClickListener(this);
        mButtonsContainer = (CardView) mRoot.findViewById(R.id.buttons_container);

        // Infuse-style Header Bindings
        mInfuseHeroLogo = (ImageView) mRoot.findViewById(R.id.infuse_hero_logo);
        mInfuseHeroTitle = (TextView) mRoot.findViewById(R.id.infuse_hero_title);
        mInfuseMetaDuration = (TextView) mRoot.findViewById(R.id.infuse_meta_duration);
        mInfuseMetaDate = (TextView) mRoot.findViewById(R.id.infuse_meta_date);
        mInfuseMetaAge = (TextView) mRoot.findViewById(R.id.infuse_meta_age);
        mInfuseMetaResolution = (TextView) mRoot.findViewById(R.id.infuse_meta_resolution);
        mInfuseMetaGenre = (TextView) mRoot.findViewById(R.id.infuse_meta_genre);
        mInfuseEpisodeName = (TextView) mRoot.findViewById(R.id.infuse_episode_name);
        mInfuseAudioLanguagesScroll = mRoot.findViewById(R.id.infuse_audio_languages_scroll);
        mInfuseAudioLanguagesContainer = (LinearLayout) mRoot.findViewById(R.id.infuse_audio_languages_container);
        mInfusePlayButton = mRoot.findViewById(R.id.infuse_play_pill_button);
        mInfusePlayProgressFill = mRoot.findViewById(R.id.infuse_play_progress_fill);
        mInfusePlayText = (TextView) mRoot.findViewById(R.id.infuse_play_pill_text);
        if (mInfusePlayButton != null) {
            mInfusePlayButton.setOnClickListener(this);
        }
        mInfuseActionWatched = (ImageButton) mRoot.findViewById(R.id.infuse_action_watched);
        if (mInfuseActionWatched != null) {
            mInfuseActionWatched.setOnClickListener(v -> {
                if (mCurrentVideo != null) {
                    boolean nextWatched = !mCurrentVideo.isWatched();
                    if (nextWatched) {
                        DbUtils.markAsRead(getActivity(), mCurrentVideo);
                    } else {
                        DbUtils.markAsNotRead(getActivity(), mCurrentVideo);
                    }
                    applyWatchedStateChange(nextWatched);
                }
            });
        }
        mInfuseActionDownload = (ImageButton) mRoot.findViewById(R.id.infuse_action_download);
        if (mInfuseActionDownload != null) {
            updateInfuseDownloadButton();
            mInfuseActionDownload.setOnClickListener(v -> {
                if (mCurrentVideo != null && getActivity() != null) {
                    boolean isDownloaded = LucentDownloadManager.getInstance().isDownloaded(getActivity(),
                            mCurrentVideo);
                    boolean isDownloading = LucentDownloadManager.getInstance().isDownloading(mCurrentVideo.getId());
                    if (isDownloaded) {
                        new androidx.appcompat.app.AlertDialog.Builder(getActivity())
                                .setTitle("Delete Download?")
                                .setMessage(
                                        "Do you want to delete this downloaded video from your device to free up storage?")
                                .setPositiveButton("Delete Download", (dialog, which) -> {
                                    LucentDownloadManager.getInstance().removeDownloadedVideo(getActivity(),
                                            mCurrentVideo);
                                    Toast.makeText(getActivity(), "Download deleted", Toast.LENGTH_SHORT).show();
                                    updateInfuseDownloadButton();
                                    if (mEpisodesAdapter != null)
                                        mEpisodesAdapter.notifyDataSetChanged();
                                })
                                .setNegativeButton("Cancel", null)
                                .show();
                    } else if (isDownloading) {
                        LucentDownloadManager.getInstance().cancelDownload(getActivity(), mCurrentVideo.getId());
                        Toast.makeText(getActivity(), "Download cancelled", Toast.LENGTH_SHORT).show();
                        updateInfuseDownloadButton();
                        if (mEpisodesAdapter != null)
                            mEpisodesAdapter.notifyDataSetChanged();
                    } else {
                        LucentDownloadManager.getInstance().downloadVideo(getActivity(), mCurrentVideo);
                        Toast.makeText(getActivity(), "Download started", Toast.LENGTH_SHORT).show();
                        updateInfuseDownloadButton();
                        if (mEpisodesAdapter != null)
                            mEpisodesAdapter.notifyDataSetChanged();
                    }
                }
            });
        }
        mInfuseActionBookmark = (ImageButton) mRoot.findViewById(R.id.infuse_action_bookmark);
        if (mInfuseActionBookmark != null) {
            mInfuseActionBookmark.setOnClickListener(v -> {
                Toast.makeText(getActivity(), "Saved to Bookmarks", Toast.LENGTH_SHORT).show();
            });
        }
        mInfuseActionStar = (ImageButton) mRoot.findViewById(R.id.infuse_action_star);
        if (mInfuseActionStar != null) {
            updateInfuseStarButton();
            mInfuseActionStar.setOnClickListener(v -> {
                if (getActivity() == null || mCurrentVideo == null)
                    return;
                boolean nowFav = com.archos.mediacenter.video.browser.LucentFavoritesManager.getInstance()
                        .toggleFavorite(getActivity(), mCurrentVideo);
                Toast.makeText(getActivity(), nowFav ? "Added to Favorites" : "Removed from Favorites",
                        Toast.LENGTH_SHORT).show();
                updateInfuseStarButton();
            });
        }
        mInfuseActionTrash = (ImageButton) mRoot.findViewById(R.id.infuse_action_trash);
        if (mInfuseActionTrash != null) {
            mInfuseActionTrash.setOnClickListener(v -> {
                if (mCurrentVideo != null) {
                    if (getActivity() != null
                            && LucentDownloadManager.getInstance().isDownloaded(getActivity(), mCurrentVideo)) {
                        LucentDownloadManager.getInstance().removeDownloadedVideo(getActivity(), mCurrentVideo);
                    }
                    deleteFile_async(mCurrentVideo);
                }
            });
        }
        mInfuseSynopsis = (TextView) mRoot.findViewById(R.id.infuse_synopsis);
        if (mInfuseSynopsis != null) {
            mInfuseSynopsis.setOnClickListener(v -> {
                mIsSynopsisExpanded = !mIsSynopsisExpanded;
                if (mIsSynopsisExpanded) {
                    mInfuseSynopsis.setMaxLines(Integer.MAX_VALUE);
                    mInfuseSynopsis.setEllipsize(null);
                } else {
                    mInfuseSynopsis.setMaxLines(2);
                    mInfuseSynopsis.setEllipsize(TextUtils.TruncateAt.END);
                }
            });
        }
        mInfuseCriticRatings = mRoot.findViewById(R.id.infuse_critic_ratings);
        mInfuseBadgeImdbContainer = mRoot.findViewById(R.id.infuse_badge_imdb_container);
        mInfuseBadgeImdb = (TextView) mRoot.findViewById(R.id.infuse_badge_imdb);
        mInfuseSpaceTmdb = mRoot.findViewById(R.id.infuse_space_tmdb);
        mInfuseBadgeTmdbContainer = mRoot.findViewById(R.id.infuse_badge_tmdb_container);
        mInfuseBadgeTmdb = (TextView) mRoot.findViewById(R.id.infuse_badge_tmdb);
        mInfuseSpaceRt = mRoot.findViewById(R.id.infuse_space_rt);
        mInfuseBadgeRtContainer = mRoot.findViewById(R.id.infuse_badge_rt_container);
        mInfuseBadgeRt = (TextView) mRoot.findViewById(R.id.infuse_badge_rt);
        mInfuseSpacePopcorn = mRoot.findViewById(R.id.infuse_space_popcorn);
        mInfuseBadgePopcornContainer = mRoot.findViewById(R.id.infuse_badge_popcorn_container);
        mInfuseBadgePopcorn = (TextView) mRoot.findViewById(R.id.infuse_badge_popcorn);
        mInfuseSpaceMeta = mRoot.findViewById(R.id.infuse_space_meta);
        mInfuseBadgeMetaContainer = mRoot.findViewById(R.id.infuse_badge_meta_container);
        mInfuseBadgeMeta = (TextView) mRoot.findViewById(R.id.infuse_badge_meta);
        setupRatingBadgeClicks();

        mLucentCastSection = mRoot.findViewById(R.id.lucent_cast_section);
        mLucentCastContainer = (LinearLayout) mRoot.findViewById(R.id.lucent_cast_container);
        mLucentGenreSection = mRoot.findViewById(R.id.lucent_genre_section);
        mLucentGenreContainer = (LinearLayout) mRoot.findViewById(R.id.lucent_genre_container);

        mLucentEpisodesSection = mRoot.findViewById(R.id.lucent_episodes_section);
        mBtnSeasonSelector = mRoot.findViewById(R.id.btn_season_selector);
        mTvSeasonTitle = (TextView) mRoot.findViewById(R.id.tv_season_title);
        mIvSeasonDropdownArrow = (ImageView) mRoot.findViewById(R.id.iv_season_dropdown_arrow);
        mBtnViewAllEpisodes = (TextView) mRoot.findViewById(R.id.btn_view_all_episodes);
        if (mBtnSeasonSelector != null && mTvSeasonTitle != null
                && mBtnSeasonSelector.getParent() instanceof View) {
            final View seasonHeaderRow = (View) mBtnSeasonSelector.getParent();
            seasonHeaderRow.addOnLayoutChangeListener((v, left, top, right, bottom,
                    oldLeft, oldTop, oldRight, oldBottom) -> {
                int rowWidth = right - left - v.getPaddingLeft() - v.getPaddingRight();
                if (rowWidth <= 0) {
                    return;
                }
                int viewAllWidth = (mBtnViewAllEpisodes != null
                        && mBtnViewAllEpisodes.getVisibility() != View.GONE)
                        ? mBtnViewAllEpisodes.getMeasuredWidth() : 0;
                int arrowWidth = 0;
                if (mIvSeasonDropdownArrow != null
                        && mIvSeasonDropdownArrow.getVisibility() != View.GONE) {
                    ViewGroup.MarginLayoutParams lp =
                            (ViewGroup.MarginLayoutParams) mIvSeasonDropdownArrow.getLayoutParams();
                    int arrowMeasured = mIvSeasonDropdownArrow.getMeasuredWidth();
                    if (arrowMeasured <= 0 && lp != null && lp.width > 0) {
                        arrowMeasured = lp.width;
                    }
                    arrowWidth = arrowMeasured
                            + (lp != null ? lp.getMarginStart() + lp.getMarginEnd() : 0);
                }
                int selectorMarginEnd = 0;
                if (mBtnSeasonSelector.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
                    selectorMarginEnd = ((ViewGroup.MarginLayoutParams) mBtnSeasonSelector.getLayoutParams())
                            .getMarginEnd();
                }
                int selectorPadding = mBtnSeasonSelector.getPaddingStart() + mBtnSeasonSelector.getPaddingEnd();
                int maxTitleWidth = rowWidth - viewAllWidth - selectorMarginEnd - selectorPadding - arrowWidth;
                if (maxTitleWidth > 0 && mTvSeasonTitle.getMaxWidth() != maxTitleWidth) {
                    mTvSeasonTitle.setMaxWidth(maxTitleWidth);
                }
            });
        }
        mEpisodesRecyclerView = (RecyclerView) mRoot.findViewById(R.id.episodes_recycler_view);
        mEpisodeBatchScroll = (HorizontalScrollView) mRoot.findViewById(R.id.episode_batch_scroll);
        mEpisodeBatchContainer = (LinearLayout) mRoot.findViewById(R.id.episode_batch_container);
        if (mEpisodesRecyclerView != null) {
            mEpisodesRecyclerView
                    .setLayoutManager(new LinearLayoutManager(getContext(), LinearLayoutManager.HORIZONTAL, false));
            mEpisodesAdapter = new EpisodeAdapter();
            mEpisodesRecyclerView.setAdapter(mEpisodesAdapter);
        }

        mLucentCollectionMoviesSection = mRoot.findViewById(R.id.lucent_collection_movies_section);
        mCollectionMoviesHeader = (TextView) mRoot.findViewById(R.id.collection_movies_header);
        mCollectionMoviesCounter = (TextView) mRoot.findViewById(R.id.collection_movies_counter);
        if (mCollectionMoviesHeader != null && mCollectionMoviesHeader.getParent() instanceof View) {
            final View collectionHeaderRow = (View) mCollectionMoviesHeader.getParent();
            collectionHeaderRow.addOnLayoutChangeListener((v, left, top, right, bottom,
                    oldLeft, oldTop, oldRight, oldBottom) -> {
                int rowWidth = right - left - v.getPaddingLeft() - v.getPaddingRight();
                if (rowWidth <= 0) {
                    return;
                }
                int counterWidth = (mCollectionMoviesCounter != null
                        && mCollectionMoviesCounter.getVisibility() != View.GONE)
                        ? mCollectionMoviesCounter.getMeasuredWidth() : 0;
                int headerMarginEnd = 0;
                if (mCollectionMoviesHeader.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
                    headerMarginEnd = ((ViewGroup.MarginLayoutParams) mCollectionMoviesHeader.getLayoutParams())
                            .getMarginEnd();
                }
                int maxTitleWidth = rowWidth - counterWidth - headerMarginEnd;
                if (maxTitleWidth > 0 && mCollectionMoviesHeader.getMaxWidth() != maxTitleWidth) {
                    mCollectionMoviesHeader.setMaxWidth(maxTitleWidth);
                }
            });
        }
        mCollectionMoviesRecycler = (RecyclerView) mRoot.findViewById(R.id.collection_movies_recycler);
        if (mCollectionMoviesRecycler != null) {
            mCollectionMoviesRecycler
                    .setLayoutManager(new LinearLayoutManager(getContext(), LinearLayoutManager.HORIZONTAL, false));
            mCollectionMoviesAdapter = new CollectionMoviesAdapter();
            mCollectionMoviesRecycler.setAdapter(mCollectionMoviesAdapter);
        }
        if (mLucentCollectionMoviesSection != null && !mIsCollection) {
            mLucentCollectionMoviesSection.setVisibility(View.GONE);
        }

        mLucentSourceWidgetSection = mRoot.findViewById(R.id.lucent_source_widget_section);
        mLucentSourceWidgetTitle = (TextView) mRoot.findViewById(R.id.lucent_source_widget_title);
        mLucentSourceWidgetRecycler = (RecyclerView) mRoot.findViewById(R.id.lucent_source_widget_recycler);
        if (mLucentSourceWidgetRecycler != null) {
            mLucentSourceWidgetRecycler
                    .setLayoutManager(new LinearLayoutManager(getContext(), LinearLayoutManager.HORIZONTAL, false));
            mSourceWidgetAdapter = new SourceWidgetAdapter();
            mLucentSourceWidgetRecycler.setAdapter(mSourceWidgetAdapter);
        }
        loadSourceWidgetData();

        mCurrentPageThemeColor = getInitialThemeColor();
        Context themeCtx = getActivity() != null ? getActivity() : getContext();
        boolean isDarkTheme = themeCtx != null ? ThemeManager.getInstance(themeCtx).isBlackTheme() : true;
        if (mHeroShimmerScan != null) {
            mHeroShimmerScan.setLightMode(!isDarkTheme);
        }
        applyPageThemeColor(mCurrentPageThemeColor);

        if (mIsCollection && mCollectionTitle != null && !mCollectionTitle.isEmpty() && mInfuseHeroTitle != null) {
            mInfuseHeroTitle.setText(mCollectionTitle);
            mInfuseHeroTitle.setVisibility(View.VISIBLE);
        }

        // scrap

        mScraperContainer = mRoot.findViewById(R.id.scraper_container);
        mIMDBIcon = mRoot.findViewById(R.id.scrap_link_imdb);
        mIMDBIcon.setOnClickListener(this);
        mTMDBIcon = mRoot.findViewById(R.id.scrap_link_tmdb);
        mTMDBIcon.setOnClickListener(this);
        mTVDBIcon = mRoot.findViewById(R.id.scrap_link_tvdb);
        mTVDBIcon.setOnClickListener(this);
        mScraperPlotContainer = (CardView) mRoot.findViewById(R.id.scraper_plot_container);
        mPlotTextView = (TextView) mRoot.findViewById(R.id.scrap_plot);
        mGenreTextView = (TextView) mRoot.findViewById(R.id.scrap_genre);
        mCastTextView = (TextView) mRoot.findViewById(R.id.scrap_cast);
        mCastTextViewTitle = (TextView) mRoot.findViewById(R.id.scrap_cast_title);
        mScrapButton = (Button) mRoot.findViewById(R.id.scrap_button);
        mScrapButton.setOnClickListener(this);
        mScrapDirector = (TextView) mRoot.findViewById(R.id.scrap_director);
        mScrapDirectorTitle = (TextView) mRoot.findViewById(R.id.scrap_director_title);
        mScrapWriter = (TextView) mRoot.findViewById(R.id.scrap_writer);
        mScrapWriterTitle = (TextView) mRoot.findViewById(R.id.scrap_writer_title);
        mScrapYear = (TextView) mRoot.findViewById(R.id.scrap_date);
        mScrapDuration = (TextView) mRoot.findViewById(R.id.scrap_duration);
        mScrapRating = (TextView) mRoot.findViewById(R.id.scrap_rating);
        mScrapTrailers = (LinearLayout) mRoot.findViewById(R.id.trailer_layout);
        mScrapTrailersContainer = (CardView) mRoot.findViewById(R.id.scrap_trailer_container);
        mScrapDetailsCard = mRoot.findViewById(R.id.scrap_details_container);
        mScrapStudio = (TextView) mRoot.findViewById(R.id.scrap_studio);
        mScrapStudioContainer = mRoot.findViewById(R.id.scrap_studio_container);
        mScrapContentRating = mRoot.findViewById(R.id.content_rating);
        mScrapContentRatingContainer = mRoot.findViewById(R.id.content_rating_container);

        mFileInfoAudioVideoContainer.setVisibility(View.GONE);
        mFileInfoContainerLoading.setVisibility(View.VISIBLE);
        if (getActivity().getIntent() != null) {
            mPlayerType = getActivity().getIntent().getIntExtra(VideoInfoActivity.EXTRA_PLAYER_TYPE, -1);
            mVideoMetadataFromPlayer = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                    ? getActivity().getIntent().getSerializableExtra(VideoInfoActivity.EXTRA_USE_VIDEO_METADATA,
                            VideoMetadata.class)
                    : (VideoMetadata) getActivity().getIntent()
                            .getSerializableExtra(VideoInfoActivity.EXTRA_USE_VIDEO_METADATA);

        }
        Bundle bundle = null;
        if (savedInstanceState != null)
            bundle = savedInstanceState;
        else if (getArguments() != null)
            bundle = getArguments();
        if (bundle != null) {
            if (bundle.containsKey(EXTRA_METADATA_CACHE)) {
                mVideoMetadateCache = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                        ? (HashMap<String, VideoMetadata>) bundle.getSerializable(EXTRA_METADATA_CACHE, HashMap.class)
                        : (HashMap<String, VideoMetadata>) bundle.getSerializable(EXTRA_METADATA_CACHE);
            } else
                mVideoMetadateCache = new HashMap<>();

            if (bundle.containsKey(EXTRA_SUBTITLE_CACHE)) {
                mSubtitleListCache = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                        ? (HashMap<String, List<SubtitleManager.SubtitleFile>>) bundle
                                .getSerializable(EXTRA_SUBTITLE_CACHE, HashMap.class)
                        : (HashMap<String, List<SubtitleManager.SubtitleFile>>) bundle
                                .getSerializable(EXTRA_SUBTITLE_CACHE);
            } else
                mSubtitleListCache = new HashMap<>();
            mSelectCurrentVideo = bundle.getBoolean(EXTRA_FORCE_VIDEO_SELECTION, false);
            Bundle intentExtras = getActivity().getIntent().getExtras();
            mIsLaunchFromPlayer = intentExtras != null && intentExtras.getBoolean(EXTRA_LAUNCHED_FROM_PLAYER, false);
            updateTechnicalInfoVisibility();
            Video video = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                    ? bundle.getSerializable(EXTRA_VIDEO, Video.class)
                    : (Video) bundle.getSerializable(EXTRA_VIDEO);
            if (video == null && mCollectionId <= 0) {
                mVideoIdFromPlayer = bundle.getLong(EXTRA_VIDEO_ID, -1);
                if (mVideoIdFromPlayer == -1) {
                    mPath = bundle.getString(EXTRA_VIDEO_PATH);
                    String nPath = getFileUriStringFromContentUri(getContext(), mPath);
                    if (nPath != null)
                        mPath = nPath;
                }

                CursorLoader loader = (CursorLoader) onCreateLoader(1, null);
                if (loader == null) {
                    log.warn("onCreateView loader is null");
                } else {
                    Cursor cursor = loader.loadInBackground();
                    if (cursor != null && cursor.moveToFirst()) {
                        VideoCursorMapper videoCursorMapper = new VideoCursorMapper();
                        videoCursorMapper.bindColumns(cursor);
                        video = (Video) videoCursorMapper.publicBind(cursor);
                    }
                    if (cursor != null)
                        cursor.close();
                }
            }
            if (video != null) {
                setCurrentVideo(video);
                applyInitialDataSynchronously(video);
                LoaderManager.getInstance(this).restartLoader(1, null, this);
            }
            if (mIsCollection && mCollectionId > 0) {
                loadCollectionMovies(mCollectionId, -1);
            }
        }
        setBackground();
        mTitleBar.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override
            public void onLayoutChange(View view, int i, int i1, int i2, int i3, int i4, int i5, int i6, int i7) {
                updateHeaderHeight();
            }
        });

        ((ObservableScrollView) mRoot.findViewById(R.id.scrollView)).setScrollViewCallbacks(this);

        if (mIsLaunchFromPlayer) { // hide play button
            mActionButtonsContainer.setVisibility(View.GONE);
            if (mNavActionButtonsContainer != null)
                mNavActionButtonsContainer.setVisibility(View.GONE);
        }
        return mRoot;
    }

    private void setupPlaybackQueue(Video videoToPlay) {
        List<PlaybackQueueItem> queueItems = new ArrayList<>();
        int currentIndex = 0;

        if (mCurrentVideo instanceof Episode || !mSeasonEpisodesMap.isEmpty() || !mCurrentSeasonEpisodes.isEmpty()) {
            // 1. Series: Add episodes across seasons in chronological order
            if (!mSeasonEpisodesMap.isEmpty()) {
                for (Map.Entry<Integer, List<Episode>> entry : mSeasonEpisodesMap.entrySet()) {
                    List<Episode> eps = entry.getValue();
                    if (eps != null) {
                        for (int i = 0; i < eps.size(); i++) {
                            Episode ep = eps.get(i);
                            String epPath = ep.getFilePath();
                            if (ep.getEpisodeNumber() <= 0 || (epPath != null && (epPath.contains("/season_") || epPath.contains("#season")))) {
                                continue;
                            }
                            PlaybackQueueItem item = PlaybackQueueItem.fromVideo(ep);
                            if (item != null)
                                queueItems.add(item);
                            if (videoToPlay != null
                                    && (ep.getId() == videoToPlay.getId() || (videoToPlay.getFileUri() != null
                                            && videoToPlay.getFileUri().equals(ep.getFileUri())))) {
                                currentIndex = queueItems.size() - 1;
                            }
                        }
                    }
                }
            } else if (!mCurrentSeasonEpisodes.isEmpty()) {
                for (int i = 0; i < mCurrentSeasonEpisodes.size(); i++) {
                    Episode ep = mCurrentSeasonEpisodes.get(i);
                    String epPath = ep.getFilePath();
                    if (ep.getEpisodeNumber() <= 0 || (epPath != null && (epPath.contains("/season_") || epPath.contains("#season")))) {
                        continue;
                    }
                    PlaybackQueueItem item = PlaybackQueueItem.fromVideo(ep);
                    if (item != null)
                        queueItems.add(item);
                    if (videoToPlay != null && (ep.getId() == videoToPlay.getId() || (videoToPlay.getFileUri() != null
                            && videoToPlay.getFileUri().equals(ep.getFileUri())))) {
                        currentIndex = queueItems.size() - 1;
                    }
                }
            }
        } else if (mIsCollection || mCollectionId > 0 || !mCollectionMoviesList.isEmpty()) {
            // 2. Movie Collection: Widget 1 is Movies carousel belonging to the collection
            if (!mCollectionMoviesList.isEmpty()) {
                for (int i = 0; i < mCollectionMoviesList.size(); i++) {
                    Movie m = mCollectionMoviesList.get(i);
                    PlaybackQueueItem item = PlaybackQueueItem.fromVideo(m);
                    if (item != null)
                        queueItems.add(item);
                    if (videoToPlay != null && (m.getId() == videoToPlay.getId()
                            || (videoToPlay.getFileUri() != null && videoToPlay.getFileUri().equals(m.getFileUri())))) {
                        currentIndex = queueItems.size() - 1;
                    }
                }
            }
        } else {
            // 3. Single Movie: Only 1 widget - The source widget carousel
            if (!mSourceWidgetItems.isEmpty()) {
                for (int i = 0; i < mSourceWidgetItems.size(); i++) {
                    Object itemObj = mSourceWidgetItems.get(i);
                    if (itemObj instanceof Video) {
                        Video v = (Video) itemObj;
                        PlaybackQueueItem item = PlaybackQueueItem.fromVideo(v);
                        if (item != null)
                            queueItems.add(item);
                        if (videoToPlay != null
                                && (v.getId() == videoToPlay.getId() || (videoToPlay.getFileUri() != null
                                        && videoToPlay.getFileUri().equals(v.getFileUri())))) {
                            currentIndex = queueItems.size() - 1;
                        }
                    }
                }
            }
        }

        // Fallback: if queue is empty or videoToPlay not found, ensure at least
        // videoToPlay is in queue
        if (queueItems.isEmpty() && videoToPlay != null) {
            PlaybackQueueItem item = PlaybackQueueItem.fromVideo(videoToPlay);
            if (item != null)
                queueItems.add(item);
            currentIndex = 0;
        }

        PlaybackQueue.getInstance().setQueue(queueItems, currentIndex);
    }

    private void updateGenericButtonAction() {
        if (log.isDebugEnabled())
            log.debug("updateGenericButtonAction");
        if (mCurrentVideo == null)
            return;
        int resume = 0;
        int resumePos = -1;
        if (mCurrentVideo.getResumeMs() > 0 && mCurrentVideo.getRemoteResumeMs() <= mCurrentVideo.getResumeMs()) {
            resume = PlayerService.RESUME_FROM_LOCAL_POS;
            resumePos = mCurrentVideo.getResumeMs();
            mGenericPlayButton.setImageResource(R.drawable.button_icon_resume);
        } else if (mCurrentVideo.getRemoteResumeMs() > 0) {
            resume = PlayerService.RESUME_FROM_REMOTE_POS;
            resumePos = mCurrentVideo.getRemoteResumeMs();
            mGenericPlayButton.setImageResource(R.drawable.button_icon_network);
        } else {
            resume = PlayerService.RESUME_NO;
            mGenericPlayButton.setImageResource(R.drawable.button_icon_play);
        }
        final int finalResume = resume;
        final int finalResumePos = resumePos;
        if (log.isDebugEnabled())
            log.debug("updateGenericButtonAction: resume={}, resumePos={}", resume, resumePos);
        mGenericPlayButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                mIsLeavingPlayerActivity = true;
                isFilePlayable = true;
                VideoMetadata mMetadata = mCurrentVideo.getMetadata();
                if (mMetadata != null) {
                    if (mMetadata.getFileSize() == 0 && mMetadata.getVideoTrack() == null
                            && mMetadata.getAudioTrackNb() == 0) {
                        // sometimes metadata are set to zero but the file is there, can be due to
                        // libavosjni not loaded
                        isFilePlayable = false;
                    }
                }
                if (isFilePlayable) {
                    setupPlaybackQueue(mCurrentVideo);
                    PlayUtils.startVideo(getActivity(),
                            mCurrentVideo,
                            finalResume,
                            false,
                            finalResumePos,
                            VideoInfoActivityFragment.this,
                            getActivity().getIntent().getLongExtra(VideoInfoActivity.EXTRA_PLAYLIST_ID, -1));
                } else {
                    Toast.makeText(getActivity(), R.string.player_err_cantplayvideo, Toast.LENGTH_SHORT).show();
                }
            }
        });

    }

    @Override
    public void onViewCreated(View view, Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        // Adjust padding for edge-to-edge: root view starts at y=0 so backdrop extends
        // behind transparent status bar
        MiscUtils.applySystemWindowInsets(view, true, (v, left, top, right, bottom) -> {
            v.setPadding(left, 0, right, bottom);
            if (mTitleBar != null) {
                mTitleBar.setPadding(mTitleBar.getPaddingLeft(), top, mTitleBar.getPaddingRight(),
                        mTitleBar.getPaddingBottom());
            }
        });
    }

    private void updateHeaderHeight() {
        if (log.isDebugEnabled())
            log.debug("updateHeaderHeight");
        int baseHeight = mTitleBar != null ? (mTitleBar.getMeasuredHeight() - mTitleBar.getPaddingTop()) : 0;
        if (baseHeight <= 0) {
            baseHeight = (int) (56 * getResources().getDisplayMetrics().density);
        }
        mHeaderHeight = baseHeight;
        if (mIsPortraitMode) {
            View scrollView = mRoot.findViewById(R.id.scroll_content);
            if (scrollView != null) {
                scrollView.setPadding(scrollView.getPaddingLeft(), mHeaderHeight, scrollView.getPaddingRight(),
                        scrollView.getPaddingBottom());
            }
        }
    }

    private void updateUI() {
        if (getActivity() != null)
            getActivity().runOnUiThread(() -> {
                if (log.isDebugEnabled())
                    log.debug("updateUI");
                // run this on UI thread
                // close activity if
                // not localfile (i.e. remote)
                // && (not connected || (no local connection && not ftp (i.e. smb/upnp))
                // && fragment is added
                // && not fragment detached
                if (mCurrentVideo != null &&
                        !FileUtils.isLocal(mCurrentVideo.getFileUri()) &&
                        !networkState.isConnected() &&
                        !NetworkState.isNetworkConnected(getContext()) &&
                        isAdded() &&
                        !isDetached()) {
                    getActivity().finish();
                }
            });
    }

    @Override
    public void onAttach(Context context) {
        if (log.isDebugEnabled())
            log.debug("onAttach");
        super.onAttach(context);
        // mContext = context;
        // handles NetworkState changes
        networkState = NetworkState.instance(getContext());
        if (propertyChangeListener == null)
            propertyChangeListener = evt -> {
                if (evt.getOldValue() != evt.getNewValue()) {
                    if (log.isDebugEnabled())
                        log.debug("NetworkState for {} changed:{} -> {}", evt.getPropertyName(), evt.getOldValue(),
                                evt.getNewValue());
                    updateUI();
                }
            };
        updateUI(); // be sure to be on right state
    }

    @SuppressLint("SetTextI18n")
    private void updateActionButtons() {
        if (mCurrentVideo == null)
            return;
        if (log.isDebugEnabled())
            log.debug("updateActionButtons: RemoteResumeMs={}, getResumeMs={}", mCurrentVideo.getRemoteResumeMs(),
                    mCurrentVideo.getResumeMs());
        if (mCurrentVideo.getRemoteResumeMs() > 0 && mCurrentVideo.getResumeMs() != mCurrentVideo.getRemoteResumeMs()) {
            mRemoteResumeButton.setVisibility(View.VISIBLE);
            mRemoteResumeButton.setText(getResources().getString(R.string.remote_resume) + " "
                    + MediaUtils.formatTime(mCurrentVideo.getRemoteResumeMs()));
        } else
            mRemoteResumeButton.setVisibility(View.GONE);

        if (mCurrentVideo.getResumeMs() > 0) {
            mResumeLocalButton.setVisibility(View.VISIBLE);
            mResumeLocalButton.setText(getResources().getString(R.string.resume) + " "
                    + MediaUtils.formatTime(mCurrentVideo.getResumeMs()));
        } else
            mResumeLocalButton.setVisibility(View.GONE);
        updateGenericButtonAction();
    }

    @Override
    public void onSaveInstanceState(Bundle bundle) {
        if (log.isDebugEnabled())
            log.debug("onSaveInstanceState: mCurrentVideo.getFilePath()={}",
                    ((mCurrentVideo != null) ? mCurrentVideo.getFilePath() : "null"));
        bundle.putSerializable(EXTRA_METADATA_CACHE, mVideoMetadateCache);
        bundle.putSerializable(EXTRA_SUBTITLE_CACHE, mSubtitleListCache);
        bundle.putBoolean(EXTRA_FORCE_VIDEO_SELECTION, true);
        bundle.putSerializable(EXTRA_VIDEO, mCurrentVideo);
    }

    private void setBackdropToApplicationBackground() {
        mApplicationBackdrop = (ImageView) mRoot.findViewById(R.id.backdrop);
        mBackdropVignette = mRoot.findViewById(R.id.backdrop_vignette);
        mHeroShimmerScan = (ShimmerScanView) mRoot.findViewById(R.id.hero_shimmer_scan);
    }

    private void applyNewLogoArtwork(String selectedUrl) {
        if (selectedUrl == null || selectedUrl.isEmpty() || getActivity() == null)
            return;
        long onlineIdToUse = mTMDBId > 0 ? mTMDBId : (mTags != null ? mTags.getOnlineId() : -1);
        if (onlineIdToUse <= 0)
            onlineIdToUse = mOnlineId;
        boolean isMovieTag = !(mCurrentVideo instanceof Episode || mShowId > 0);
        String artType = isMovieTag ? "movie" : "tv";
        LucentArtworkCache.setUserCustomLogo(getActivity(), artType, onlineIdToUse, selectedUrl);
        if (mInfuseHeroLogo != null) {
            mInfuseHeroLogo.setVisibility(View.VISIBLE);
            if (mInfuseHeroTitle != null) {
                mInfuseHeroTitle.setVisibility(View.GONE);
            }
            Picasso.get().load(selectedUrl).into(mInfuseHeroLogo);
        }
    }

    private final com.archos.mediacenter.video.sync.FirebaseSyncManager.CustomPosterListener mCustomPosterListener =
            (type, onlineId) -> {
                if (!isAdded() || getActivity() == null || onlineId <= 0)
                    return;
                long currentOnlineId = mTMDBId > 0 ? mTMDBId : (mTags != null ? mTags.getOnlineId() : -1);
                if (currentOnlineId <= 0)
                    currentOnlineId = mIsCollection ? mCollectionId : mOnlineId;
                boolean isMovieTag = !(mCurrentVideo instanceof Episode || mShowId > 0);
                String currentType = mIsCollection ? "collection" : (isMovieTag ? "movie" : "tv");
                if (!currentType.equalsIgnoreCase(type) || currentOnlineId != onlineId)
                    return;

                boolean isTablet = (getResources().getConfiguration().smallestScreenWidthDp >= 600);
                boolean isMobilePortrait = mIsPortraitMode && !isTablet;
                String heroUrl = LucentArtworkCache.getHeroUrl(getActivity(), currentType, currentOnlineId, isMobilePortrait);
                if (heroUrl != null && !heroUrl.isEmpty() && mApplicationBackdrop != null) {
                    final long finalOnlineId = currentOnlineId;
                    mHeroPicassoTarget = new com.squareup.picasso.Target() {
                        @Override
                        public void onBitmapLoaded(Bitmap bitmap, Picasso.LoadedFrom from) {
                            if (mHeroShimmerScan != null) mHeroShimmerScan.stopScan();
                            if (mApplicationBackdrop != null && bitmap != null && !bitmap.isRecycled()) {
                                mApplicationBackdrop.setImageBitmap(bitmap);
                                mApplicationBackdrop.setAlpha(1.0f);
                                Context ctx = getActivity() != null ? getActivity() : getContext();
                                if (ctx != null) {
                                    boolean isDark = ThemeManager.getInstance(ctx).isBlackTheme();
                                    int dominantColor = BackdropColorExtractor.extractDominantColor(bitmap, isDark);
                                    applyPageThemeColor(dominantColor);
                                    LucentArtworkCache.setThemeColor(ctx, currentType, finalOnlineId, dominantColor);
                                }
                            }
                        }
                        @Override
                        public void onBitmapFailed(Exception e, Drawable errorDrawable) {
                            if (mHeroShimmerScan != null) mHeroShimmerScan.stopScan();
                        }
                        @Override
                        public void onPrepareLoad(Drawable placeHolderDrawable) {}
                    };
                    Picasso.get().load(heroUrl).into(mHeroPicassoTarget);
                }

                String logoUrl = LucentArtworkCache.getLogoUrl(getActivity(), currentType, currentOnlineId);
                if (logoUrl != null && !logoUrl.isEmpty() && mInfuseHeroLogo != null) {
                    Picasso.get().load(logoUrl).into(mInfuseHeroLogo, new com.squareup.picasso.Callback() {
                        @Override
                        public void onSuccess() {
                            if (mInfuseHeroLogo != null) mInfuseHeroLogo.setVisibility(View.VISIBLE);
                            if (mInfuseHeroTitle != null) mInfuseHeroTitle.setVisibility(View.GONE);
                        }
                        @Override
                        public void onError(Exception e) {}
                    });
                } else if (heroUrl == null || logoUrl == null) {
                    startAsyncTasks();
                }
            };

    private void resetHeroArtwork() {
        if (getActivity() == null)
            return;
        boolean isTablet = (getResources().getConfiguration().smallestScreenWidthDp >= 600);
        boolean isMobilePortrait = mIsPortraitMode && !isTablet;
        long onlineIdToUse = mTMDBId > 0 ? mTMDBId : (mTags != null ? mTags.getOnlineId() : -1);
        if (onlineIdToUse <= 0)
            onlineIdToUse = mIsCollection ? mCollectionId : mOnlineId;
        boolean isMovieTag = !(mCurrentVideo instanceof Episode || mShowId > 0);
        String artType = mIsCollection ? "collection" : (isMovieTag ? "movie" : "tv");
        LucentArtworkCache.clearUserCustomPoster(getActivity(), artType, onlineIdToUse, isMobilePortrait);
        Toast.makeText(getActivity(), "Poster reset to default", Toast.LENGTH_SHORT).show();

        String defaultHero = LucentArtworkCache.getHeroUrl(getActivity(), artType, onlineIdToUse, isMobilePortrait);
        if (defaultHero != null && !defaultHero.isEmpty() && mApplicationBackdrop != null) {
            final long finalOnlineId = onlineIdToUse;
            mHeroPicassoTarget = new com.squareup.picasso.Target() {
                @Override
                public void onBitmapLoaded(Bitmap bitmap, Picasso.LoadedFrom from) {
                    if (mHeroShimmerScan != null)
                        mHeroShimmerScan.stopScan();
                    if (mApplicationBackdrop != null && bitmap != null && !bitmap.isRecycled()) {
                        mApplicationBackdrop.setImageBitmap(bitmap);
                        mApplicationBackdrop.setAlpha(1.0f);
                        Context ctx = getActivity() != null ? getActivity() : getContext();
                        if (ctx != null) {
                            boolean isDark = ThemeManager.getInstance(ctx).isBlackTheme();
                            int dominantColor = BackdropColorExtractor.extractDominantColor(bitmap, isDark);
                            applyPageThemeColor(dominantColor);
                            LucentArtworkCache.setThemeColor(ctx, artType, finalOnlineId, dominantColor);
                        }
                    }
                }

                @Override
                public void onBitmapFailed(Exception e, Drawable errorDrawable) {
                    if (mHeroShimmerScan != null)
                        mHeroShimmerScan.stopScan();
                }

                @Override
                public void onPrepareLoad(Drawable placeHolderDrawable) {
                }
            };
            Picasso.get().load(defaultHero).into(mHeroPicassoTarget);
        } else {
            startAsyncTasks();
        }
    }

    private void resetLogoArtwork() {
        if (getActivity() == null)
            return;
        long onlineIdToUse = mTMDBId > 0 ? mTMDBId : (mTags != null ? mTags.getOnlineId() : -1);
        if (onlineIdToUse <= 0)
            onlineIdToUse = mOnlineId;
        boolean isMovieTag = !(mCurrentVideo instanceof Episode || mShowId > 0);
        String artType = isMovieTag ? "movie" : "tv";
        LucentArtworkCache.clearUserCustomLogo(getActivity(), artType, onlineIdToUse);
        Toast.makeText(getActivity(), "Logo reset to default", Toast.LENGTH_SHORT).show();
        String defaultLogo = LucentArtworkCache.getLogoUrl(getActivity(), artType, onlineIdToUse);
        if (defaultLogo != null && !defaultLogo.isEmpty() && mInfuseHeroLogo != null) {
            mInfuseHeroLogo.setVisibility(View.VISIBLE);
            if (mInfuseHeroTitle != null) {
                mInfuseHeroTitle.setVisibility(View.GONE);
            }
            Picasso.get().load(defaultLogo).into(mInfuseHeroLogo);
        } else {
            startAsyncTasks();
        }
    }

    private String resolveShowDisplayName() {
        if (mCurrentVideo instanceof Episode) {
            String sn = ((Episode) mCurrentVideo).getShowName();
            if (sn != null && !sn.isEmpty())
                return sn;
        }
        if (mInfuseHeroTitle != null && mInfuseHeroTitle.getText() != null) {
            return mInfuseHeroTitle.getText().toString();
        }
        return "";
    }

    private void downloadCurrentSeason() {
        if (getActivity() == null)
            return;
        if (mCurrentSeasonEpisodes.isEmpty()) {
            Toast.makeText(getActivity(), "No episodes loaded for current season", Toast.LENGTH_SHORT).show();
            return;
        }
        int started = 0;
        LucentDownloadManager dm = LucentDownloadManager.getInstance();
        for (Episode ep : mCurrentSeasonEpisodes) {
            if (!dm.isDownloaded(getActivity(), ep) && !dm.isDownloading(ep.getId())) {
                dm.downloadVideo(getActivity(), ep);
                started++;
            }
        }
        Toast.makeText(getActivity(),
                started > 0 ? ("Downloading " + started + " episode(s) from Season " + mCurrentSeasonNumber)
                        : ("Season " + mCurrentSeasonNumber + " already downloaded or queued"),
                Toast.LENGTH_SHORT).show();
        updateInfuseDownloadButton();
        if (mEpisodesAdapter != null)
            mEpisodesAdapter.notifyDataSetChanged();
    }

    private void downloadAllSeasons() {
        if (getActivity() == null || mShowId <= 0)
            return;
        String showName = resolveShowDisplayName();
        Uri posterUri = mCurrentVideo != null ? mCurrentVideo.getPosterUri() : null;
        Tvshow tvshow = new Tvshow(mShowId, showName, posterUri, mSeasonNumbers.size(), 0, 0, null);
        LucentDownloadManager.getInstance().downloadTvshow(getActivity(), tvshow);
        Toast.makeText(getActivity(), "Downloading all seasons", Toast.LENGTH_SHORT).show();
        updateInfuseDownloadButton();
        if (mEpisodesAdapter != null)
            mEpisodesAdapter.notifyDataSetChanged();
    }

    private void markSeasonOrShowWatched(boolean allSeasons, boolean watched) {
        if (getActivity() == null || mShowId <= 0)
            return;
        String showName = resolveShowDisplayName();
        Uri posterUri = mCurrentVideo != null ? mCurrentVideo.getPosterUri() : null;
        if (allSeasons) {
            Tvshow tvshow = new Tvshow(mShowId, showName, posterUri, mSeasonNumbers.size(), 0, 0, null);
            if (watched) {
                DbUtils.markAsRead(getActivity(), tvshow);
            } else {
                DbUtils.markAsNotRead(getActivity(), tvshow);
            }
        } else {
            com.archos.mediacenter.video.browser.adapters.object.Season season = new com.archos.mediacenter.video.browser.adapters.object.Season(
                    mShowId, showName, posterUri, mCurrentSeasonNumber, 0, 0);
            if (watched) {
                DbUtils.markAsRead(getActivity(), season);
            } else {
                DbUtils.markAsNotRead(getActivity(), season);
            }
        }
        Toast.makeText(getActivity(),
                (allSeasons ? "All seasons" : ("Season " + mCurrentSeasonNumber))
                        + (watched ? " marked as watched" : " marked as unwatched"),
                Toast.LENGTH_SHORT).show();
        if (mCurrentVideo != null && (allSeasons
                || (mCurrentVideo instanceof Episode
                        && ((Episode) mCurrentVideo).getSeasonNumber() == mCurrentSeasonNumber))) {
            applyWatchedStateChange(watched);
        }
        loadShowEpisodes(mShowId, mSelectedEpisodeId);
    }

    private void rescanCurrentVideo() {
        if (getActivity() == null || mCurrentVideo == null)
            return;
        Toast.makeText(getActivity(), "Rescanning...", Toast.LENGTH_SHORT).show();
        final Uri uri = mCurrentVideo.getFileUri();
        final long videoId = mCurrentVideo.getId();
        final boolean isSeries = !mIsVideoMovie && mShowId > 0;
        final long showId = mShowId;
        final Context appCtx = getActivity().getApplicationContext();
        AsyncTask.THREAD_POOL_EXECUTOR.execute(() -> {
            boolean ok = false;
            try {
                if (uri != null) {
                    VideoStore.requestIndexing(uri, appCtx, true);
                }
                com.archos.mediacenter.video.sync.FirebaseSyncManager sync =
                        com.archos.mediacenter.video.sync.FirebaseSyncManager.getInstance(appCtx);
                if (isSeries) {
                    ok = sync.rescrapeShow(showId) > 0;
                }
                if (!ok && uri != null) {
                    ok = sync.rescrapeSingleVideo(uri, videoId);
                }
            } catch (Throwable ignored) {
            }
            final boolean finalOk = ok;
            if (isAdded() && getActivity() != null) {
                getActivity().runOnUiThread(() -> {
                    Toast.makeText(getActivity(), finalOk ? "Rescan complete" : "No new match found", Toast.LENGTH_SHORT).show();
                    startAsyncTasks();
                });
            }
        });
    }

    private void applyNewHeroArtwork(String selectedUrl) {
        if (selectedUrl == null || selectedUrl.isEmpty() || getActivity() == null)
            return;
        boolean isTablet = (getResources().getConfiguration().smallestScreenWidthDp >= 600);
        boolean isMobilePortrait = mIsPortraitMode && !isTablet;
        long onlineIdToUse = mTMDBId > 0 ? mTMDBId : (mTags != null ? mTags.getOnlineId() : -1);
        boolean isMovieTag = (mTags instanceof MovieTags);
        String artType = isMovieTag ? "movie" : "tv";

        // Strictly prioritize and store as user custom poster (replaces previous
        // choice)
        LucentArtworkCache.setUserCustomPoster(getActivity(), artType, onlineIdToUse, isMobilePortrait, selectedUrl);

        // Persist user selection into local SQLite database
        final Context appContext = getActivity().getApplicationContext();
        AsyncTask.THREAD_POOL_EXECUTOR.execute(() -> {
            try {
                ContentValues cv = new ContentValues();
                if (isMovieTag) {
                    cv.put(ScraperStore.Movie.BACKDROP_URL, selectedUrl);
                    if (onlineIdToUse > 0) {
                        appContext.getContentResolver().update(ScraperStore.Movie.URI.BASE, cv,
                                ScraperStore.Movie.ONLINE_ID + " = ?", new String[] { String.valueOf(onlineIdToUse) });
                    }
                } else {
                    cv.put(ScraperStore.Show.BACKDROP_URL, selectedUrl);
                    if (onlineIdToUse > 0) {
                        appContext.getContentResolver().update(ScraperStore.Show.URI.BASE, cv,
                                ScraperStore.Show.ONLINE_ID + " = ?", new String[] { String.valueOf(onlineIdToUse) });
                    }
                }
            } catch (Throwable t) {
                log.warn("applyNewHeroArtwork: error updating local DB", t);
            }
        });

        if (mHeroShimmerScan != null)
            mHeroShimmerScan.startScan();

        mHeroPicassoTarget = new com.squareup.picasso.Target() {
            @Override
            public void onBitmapLoaded(Bitmap bitmap, Picasso.LoadedFrom from) {
                if (mHeroShimmerScan != null)
                    mHeroShimmerScan.stopScan();
                if (mApplicationBackdrop != null && bitmap != null && !bitmap.isRecycled()) {
                    mApplicationBackdrop.setImageBitmap(bitmap);
                    mApplicationBackdrop.setAlpha(1.0f);
                    boolean isDark = ThemeManager.getInstance(getActivity() != null ? getActivity() : getContext())
                            .isBlackTheme();
                    int dominantColor = BackdropColorExtractor.extractDominantColor(bitmap, isDark);
                    applyPageThemeColor(dominantColor);
                    LucentArtworkCache.setThemeColor(getActivity(), artType, onlineIdToUse, dominantColor);
                }
            }

            @Override
            public void onBitmapFailed(Exception e, Drawable errorDrawable) {
                if (mHeroShimmerScan != null)
                    mHeroShimmerScan.stopScan();
            }

            @Override
            public void onPrepareLoad(Drawable placeHolderDrawable) {
            }
        };
        Picasso.get().load(selectedUrl).into(mHeroPicassoTarget);
    }

    private void applyPageThemeColor(int pageBgColor) {
        if (getActivity() == null)
            return;
        boolean isIncognito = PrivateMode.isActive();
        if (isIncognito) {
            pageBgColor = Color.parseColor("#121214");
        }
        mCurrentPageThemeColor = pageBgColor;
        boolean isDark = ThemeManager.getInstance(getActivity()).isBlackTheme();
        final int colorToApply = pageBgColor;

        if (mRoot != null) {
            mRoot.setBackgroundColor(colorToApply);
        }
        if (mBackdropVignette != null) {
            android.graphics.drawable.GradientDrawable vignette = new android.graphics.drawable.GradientDrawable(
                    android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[] {
                            Color.TRANSPARENT,
                            Color.argb(40, Color.red(colorToApply), Color.green(colorToApply),
                                    Color.blue(colorToApply)),
                            Color.argb(120, Color.red(colorToApply), Color.green(colorToApply),
                                    Color.blue(colorToApply)),
                            Color.argb(220, Color.red(colorToApply), Color.green(colorToApply),
                                    Color.blue(colorToApply)),
                            colorToApply,
                            colorToApply
                    });
            mBackdropVignette.setBackground(vignette);
        }
        if (mHeroShimmerScan != null) {
            mHeroShimmerScan.setLightMode(!isDark);
        }
        updateFloatingPlayButtonTint(colorToApply);
        applyThemeToDetailsPage(isDark);

        getActivity().runOnUiThread(() -> {
            if (mRoot != null) {
                mRoot.setBackgroundColor(colorToApply);
            }
            if (getActivity() != null) {
                if (getActivity().getWindow() != null) {
                    getActivity().getWindow().getDecorView().setBackgroundColor(colorToApply);
                }
                View content = getActivity().findViewById(android.R.id.content);
                if (content != null) {
                    content.setBackgroundColor(colorToApply);
                }
                View pager = getActivity().findViewById(R.id.pager);
                if (pager != null && pager.getParent() instanceof View) {
                    ((View) pager.getParent()).setBackgroundColor(colorToApply);
                }
                if (getActivity() instanceof VideoInfoActivity) {
                    ((VideoInfoActivity) getActivity()).setBackgroundColor(colorToApply);
                }
            }
            if (mBackdropVignette != null) {
                android.graphics.drawable.GradientDrawable vignette = new android.graphics.drawable.GradientDrawable(
                        android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                        new int[] {
                                Color.TRANSPARENT,
                                Color.argb(40, Color.red(colorToApply), Color.green(colorToApply),
                                        Color.blue(colorToApply)),
                                Color.argb(120, Color.red(colorToApply), Color.green(colorToApply),
                                        Color.blue(colorToApply)),
                                Color.argb(220, Color.red(colorToApply), Color.green(colorToApply),
                                        Color.blue(colorToApply)),
                                colorToApply,
                                colorToApply
                        });
                mBackdropVignette.setBackground(vignette);
            }
            applyThemeToDetailsPage(isDark);
            updateFloatingPlayButtonTint(colorToApply);
        });
    }

    private void updateFloatingPlayButtonTint(int pageBgColor) {
        if (mGenericPlayButton == null)
            return;
        float[] hsl = new float[3];
        androidx.core.graphics.ColorUtils.colorToHSL(pageBgColor, hsl);
        int fabColor;
        if (hsl[1] < 0.12f) {
            fabColor = Color.parseColor("#38BDF8");
        } else {
            hsl[1] = Math.min(0.85f, Math.max(0.45f, hsl[1] * 1.25f));
            hsl[2] = Math.min(0.60f, Math.max(0.42f, hsl[2] + 0.28f));
            fabColor = androidx.core.graphics.ColorUtils.HSLToColor(hsl);
        }
        mGenericPlayButton.setBackgroundTintList(ColorStateList.valueOf(fabColor));
        int iconColor = androidx.core.graphics.ColorUtils.calculateLuminance(fabColor) > 0.5
                ? Color.parseColor("#111318")
                : Color.WHITE;
        mGenericPlayButton.setImageTintList(ColorStateList.valueOf(iconColor));
    }

    private void applyThemeToDetailsPage(boolean isDark) {
        if (mRoot == null)
            return;

        if (mHeroShimmerScan != null) {
            mHeroShimmerScan.setLightMode(!isDark);
        }

        int textPrimary = isDark ? Color.WHITE : Color.parseColor("#111318");
        int textSecondary = isDark ? Color.parseColor("#D0D5DD") : Color.parseColor("#5A6070");
        int textMuted = isDark ? Color.parseColor("#8E929B") : Color.parseColor("#7A808C");

        // 1. Title & Episode Name
        if (mInfuseHeroTitle != null) {
            mInfuseHeroTitle.setTextColor(textPrimary);
            if (isDark) {
                mInfuseHeroTitle.setShadowLayer(6, 0, 2, Color.parseColor("#80000000"));
            } else {
                mInfuseHeroTitle.setShadowLayer(0, 0, 0, 0);
            }
        }
        if (mInfuseEpisodeName != null) {
            mInfuseEpisodeName.setTextColor(isDark ? Color.parseColor("#E8E8ED") : Color.parseColor("#20232A"));
        }

        // 2. Metadata text line
        if (mInfuseMetaDuration != null)
            mInfuseMetaDuration.setTextColor(textSecondary);
        if (mInfuseMetaDate != null)
            mInfuseMetaDate.setTextColor(textSecondary);
        if (mInfuseMetaAge != null) {
            mInfuseMetaAge.setTextColor(textSecondary);
            mInfuseMetaAge
                    .setBackgroundResource(isDark ? R.drawable.glass_meta_pill : R.drawable.glass_meta_pill_light);
        }
        if (mInfuseMetaResolution != null)
            mInfuseMetaResolution.setTextColor(textSecondary);
        if (mInfuseMetaGenre != null)
            mInfuseMetaGenre.setTextColor(textSecondary);

        // 3. Play Pill Button (White pill button for Play, Resume background for
        // resumable)
        if (mInfusePlayButton != null) {
            updateInfusePlayButton(mCurrentVideo);
        }

        // 3b. Audio Language Pills (Theme adapted)
        if (mInfuseAudioLanguagesContainer != null) {
            int audioPillBg = isDark ? R.drawable.glass_audio_lang_pill : R.drawable.glass_audio_lang_pill_light;
            int audioPillText = isDark ? Color.WHITE : Color.parseColor("#111318");
            for (int i = 0; i < mInfuseAudioLanguagesContainer.getChildCount(); i++) {
                View child = mInfuseAudioLanguagesContainer.getChildAt(i);
                if (child instanceof TextView) {
                    TextView tv = (TextView) child;
                    boolean isOrig = Boolean.TRUE.equals(tv.getTag());
                    if (isOrig) {
                        tv.setBackground(createOriginalAudioPillDrawable(isDark));
                    } else {
                        tv.setBackgroundResource(audioPillBg);
                    }
                    tv.setTextColor(audioPillText);
                }
            }
        }

        // 4. Action Buttons (Eye/Watched, Download, Bookmark, Favorite/Star,
        // Delete/Trash)
        int actionIconColor = isDark ? Color.WHITE : Color.parseColor("#2E333D");
        if (mInfuseActionWatched != null)
            mInfuseActionWatched.setColorFilter(actionIconColor);
        if (mInfuseActionDownload != null)
            updateInfuseDownloadButton();
        if (mInfuseActionBookmark != null)
            mInfuseActionBookmark.setColorFilter(actionIconColor);
        if (mInfuseActionStar != null)
            updateInfuseStarButton();
        if (mInfuseActionTrash != null)
            mInfuseActionTrash.setColorFilter(actionIconColor);

        // 5. Synopsis
        if (mInfuseSynopsis != null) {
            mInfuseSynopsis.setTextColor(isDark ? Color.parseColor("#D0D5DD") : Color.parseColor("#3A3F4D"));
        }

        // 6. Rating Badges text
        if (mInfuseBadgeImdb != null)
            mInfuseBadgeImdb.setTextColor(textPrimary);
        if (mInfuseBadgeTmdb != null)
            mInfuseBadgeTmdb.setTextColor(textPrimary);
        if (mInfuseBadgeRt != null)
            mInfuseBadgeRt.setTextColor(textPrimary);
        if (mInfuseBadgePopcorn != null)
            mInfuseBadgePopcorn.setTextColor(textPrimary);
        if (mInfuseBadgeMeta != null)
            mInfuseBadgeMeta.setTextColor(textPrimary);

        // 7. TV Show Seasons & Section Headers
        if (mTvSeasonTitle != null)
            mTvSeasonTitle.setTextColor(textPrimary);
        if (mIvSeasonDropdownArrow != null)
            mIvSeasonDropdownArrow.setColorFilter(textPrimary);
        if (mBtnViewAllEpisodes != null)
            mBtnViewAllEpisodes.setTextColor(textMuted);

        // 7b. Collection Movies Section Headers
        if (mCollectionMoviesHeader != null)
            mCollectionMoviesHeader.setTextColor(textPrimary);
        if (mCollectionMoviesCounter != null)
            mCollectionMoviesCounter.setTextColor(textMuted);
        if (mCollectionMoviesAdapter != null) {
            mCollectionMoviesAdapter.notifyDataSetChanged();
        }

        TextView castHeader = (TextView) mRoot.findViewById(R.id.lucent_cast_header);
        if (castHeader != null)
            castHeader.setTextColor(textPrimary);

        TextView genreHeader = (TextView) mRoot.findViewById(R.id.lucent_genre_header);
        if (genreHeader != null)
            genreHeader.setTextColor(textPrimary);

        if (mLucentSourceWidgetTitle != null)
            mLucentSourceWidgetTitle.setTextColor(textPrimary);
        if (mSourceWidgetAdapter != null)
            mSourceWidgetAdapter.notifyDataSetChanged();

        if (mLucentGenreContainer != null) {
            int genrePillBg = isDark ? R.drawable.glass_genre_pill : R.drawable.glass_genre_pill_light;
            int genrePillText = isDark ? Color.WHITE : Color.parseColor("#111318");
            for (int i = 0; i < mLucentGenreContainer.getChildCount(); i++) {
                View child = mLucentGenreContainer.getChildAt(i);
                if (child instanceof TextView) {
                    TextView tv = (TextView) child;
                    tv.setBackgroundResource(genrePillBg);
                    tv.setTextColor(genrePillText);
                }
            }
        }
        if (mEpisodeBatchContainer != null) {
            for (int i = 0; i < mEpisodeBatchContainer.getChildCount(); i++) {
                View child = mEpisodeBatchContainer.getChildAt(i);
                if (child instanceof TextView) {
                    styleEpisodeBatchPill((TextView) child, i == mCurrentSelectedBatchIndex, isDark);
                }
            }
        }

        // 8. File Info section text colors
        if (mFileNameTextView != null)
            mFileNameTextView.setTextColor(textPrimary);
        if (mFilePathTextView != null)
            mFilePathTextView.setTextColor(textSecondary);
        int[] fileLabels = new int[] {
                R.id.filesize, R.id.video_quality_line, R.id.audio_track,
                R.id.video_bitrate_text, R.id.video_fps_text, R.id.video_bitdepth_text, R.id.duration
        };
        for (int id : fileLabels) {
            TextView tv = (TextView) mRoot.findViewById(id);
            if (tv != null)
                tv.setTextColor(textSecondary);
        }

        // 9. Toolbar / Navigation icon
        if (mTitleBar != null && mTitleBar.getNavigationIcon() != null) {
            mTitleBar.getNavigationIcon().setTint(textPrimary);
        }

        // Refresh episodes adapter if active
        if (mEpisodesAdapter != null) {
            mEpisodesAdapter.notifyDataSetChanged();
        }
    }

    private void updateInfuseDownloadButton() {
        if (mInfuseActionDownload == null || mCurrentVideo == null || getActivity() == null)
            return;
        boolean isDownloaded = LucentDownloadManager.getInstance().isDownloaded(getActivity(), mCurrentVideo);
        boolean isDownloading = LucentDownloadManager.getInstance().isDownloading(mCurrentVideo.getId());
        if (isDownloaded) {
            mInfuseActionDownload.setImageResource(R.drawable.ic_download_complete);
            mInfuseActionDownload.setColorFilter(Color.parseColor("#3EA6FF"));
        } else if (isDownloading) {
            mInfuseActionDownload.setImageResource(R.drawable.ic_download_stop_square);
            mInfuseActionDownload.setColorFilter(Color.parseColor("#3EA6FF"));
        } else {
            mInfuseActionDownload.setImageResource(R.drawable.ic_youtube_download);
            boolean isDark = ThemeManager.getInstance(getActivity()).isBlackTheme();
            int iconColor = isDark ? Color.WHITE : Color.parseColor("#2E333D");
            mInfuseActionDownload.setColorFilter(iconColor);
        }
    }

    private void updateInfuseStarButton() {
        if (mInfuseActionStar == null || getActivity() == null)
            return;
        boolean isFav = mCurrentVideo != null
                && com.archos.mediacenter.video.browser.LucentFavoritesManager.getInstance().isFavorite(getActivity(),
                        mCurrentVideo);
        if (isFav) {
            mInfuseActionStar.setImageResource(R.drawable.ic_star_filled);
            mInfuseActionStar.setColorFilter(Color.parseColor("#F59E0B"));
        } else {
            mInfuseActionStar.setImageResource(R.drawable.ic_star_outline);
            boolean isDark = ThemeManager.getInstance(getActivity()).isBlackTheme();
            int iconColor = isDark ? Color.WHITE : Color.parseColor("#2E333D");
            mInfuseActionStar.setColorFilter(iconColor);
        }
    }

    private final LucentDownloadManager.DownloadListener mInfoDownloadListener = new LucentDownloadManager.DownloadListener() {
        @Override
        public void onDownloadProgress(LucentDownloadTask task) {
        }

    @Override public void onDownloadStatusChanged(LucentDownloadTask task){updateDownloadUI();}

    @Override public void onDownloadCompleted(LucentDownloadTask task){updateDownloadUI();}

    @Override public void onDownloadFailed(LucentDownloadTask task,String error){updateDownloadUI();}

    @Override public void onDownloadsChanged(){updateDownloadUI();}

    private void updateDownloadUI(){if(getActivity()==null)return;getActivity().runOnUiThread(()->{updateInfuseDownloadButton();if(mEpisodesAdapter!=null){mEpisodesAdapter.notifyDataSetChanged();}});}};

    private void updateTechnicalInfoVisibility() {
        if (mTechnicalDisplayInfoRow == null || mTechnicalInfoTextView == null) {
            return;
        }
        if (mIsLaunchFromPlayer) {
            String hdrMode = Player.getHdr(getContext());
            List<String> displayLines = new ArrayList<>();
            displayLines.add(
                    getString(R.string.supported_refresh_rates) + " " + CustomApplication.getSupportedRefreshRates()
                            + " \u2192 " + Player.getRefreshRate() + " / " + Player.getFps());
            displayLines.add(
                    getString(R.string.hdr_capability) + " " + CodecDiscovery.getHdrScreenCapabilities(getContext())
                            + (hdrMode.isEmpty() ? "" : " \u2192 " + hdrMode));
            int maxAudioChannelCount = CustomApplication.getMaxAudioChannelCount();
            if (maxAudioChannelCount > 0) {
                displayLines.add(getString(R.string.max_audio_channels) + " " + maxAudioChannelCount);
            }
            setTextOrHideContainer(mTechnicalInfoTextView, TextUtils.join("\n", displayLines),
                    mTechnicalDisplayInfoRow);

            List<String> hdmiLines = new ArrayList<>();
            String hdmiAudioCodecs = CustomApplication
                    .getSupportedAudioCodecs(CustomApplication.getHdmiOnlyAudioCodecsFlag());
            if (!hdmiAudioCodecs.isEmpty()) {
                hdmiLines.add(getString(R.string.hdmi_audio_capabilities) + " " + hdmiAudioCodecs);
            }
            if (CustomApplication.isSpdifConnected()) {
                String spdifAudioCodecs = CustomApplication
                        .getSupportedAudioCodecs(CustomApplication.getSpdifOnlyAudioCodecsFlag());
                if (!spdifAudioCodecs.isEmpty()) {
                    hdmiLines.add(getString(R.string.spdif_audio_capabilities) + " " + spdifAudioCodecs);
                }
            }
            setTextOrHideContainer(mTechnicalHdmiInfoTextView, TextUtils.join("\n", hdmiLines), mTechnicalHdmiInfoRow);

            String mediaCodecAudioCodecs = CustomApplication
                    .getSupportedAudioCodecs(CustomApplication.getMediaCodecAudioCapabilitiesFlag());
            setTextOrHideContainer(mTechnicalMediaCodecInfoTextView,
                    mediaCodecAudioCodecs.isEmpty() ? null
                            : getString(R.string.mediacodec_audio_capabilities) + ": " + mediaCodecAudioCodecs,
                    mTechnicalMediaCodecInfoRow);

            setTextOrHideContainer(mTechnicalSpatializationInfoTextView,
                    getString(R.string.spatialization_capabilities) + ": "
                            + CodecDiscovery.getSpatializerCapabilitiesDescription(getContext(),
                                    CustomApplication.getSpatializerCapabilities()),
                    mTechnicalSpatializationInfoRow);
        } else {
            mTechnicalDisplayInfoRow.setVisibility(View.GONE);
            mTechnicalHdmiInfoRow.setVisibility(View.GONE);
            mTechnicalMediaCodecInfoRow.setVisibility(View.GONE);
            mTechnicalSpatializationInfoRow.setVisibility(View.GONE);
        }
    }

    private void setBackground() {
        Context ctx = getContext() != null ? getContext() : getActivity();
        boolean isDark = ctx != null ? ThemeManager.getInstance(ctx).isBlackTheme() : true;
        int translucentGlassColor = isDark ? Color.parseColor("#801C1E26") : Color.parseColor("#E0E5EC");
        mButtonsContainer.setCardBackgroundColor(translucentGlassColor);
        mFileInfoContainer.setCardBackgroundColor(Color.TRANSPARENT);
        mFileInfoContainer.setCardElevation(0f);
        mSubtitleContainer.setCardBackgroundColor(translucentGlassColor);
        ((CardView) mScrapDetailsCard).setCardBackgroundColor(translucentGlassColor);
        mScrapTrailersContainer.setCardBackgroundColor(translucentGlassColor);
        ((CardView) mPosterImageView.getParent().getParent()).setCardBackgroundColor(Color.TRANSPARENT);
        mScraperPlotContainer.setCardBackgroundColor(translucentGlassColor);
        mActionButtonsContainer.setCardBackgroundColor(Color.TRANSPARENT);
        if (mNavActionButtonsContainer != null)
            mNavActionButtonsContainer.setCardBackgroundColor(Color.TRANSPARENT);
        if (mSecondaryTitleBar != null)
            mTitleBarContent.setBackgroundColor(Color.TRANSPARENT);
        if (!mIsLaunchFromPlayer)
            mRoot.setBackgroundColor(mCurrentPageThemeColor);
        else
            mRoot.setBackgroundColor(Color.argb(204, Color.red(mCurrentPageThemeColor),
                    Color.green(mCurrentPageThemeColor), Color.blue(mCurrentPageThemeColor)));
        if (mGenericPlayButton != null)
            updateFloatingPlayButtonTint(mCurrentPageThemeColor);
    }

    private void setCurrentVideo(Video video) {
        updateWatchedStatus(); // independant of current video
        if (log.isDebugEnabled())
            log.debug("setCurrentVideo: mCurrentVideo.getFilePath()={}",
                    ((mCurrentVideo != null) ? mCurrentVideo.getFilePath() : "null"));
        if (shouldChangeVideo(mCurrentVideo, video)) {
            if (log.isDebugEnabled())
                log.debug("setCurrentVideo: should change video");
            clearOverflowMenu();

            Video oldVideo = mCurrentVideo;
            mCurrentVideo = video;
            if (video instanceof com.archos.mediacenter.video.browser.adapters.object.Movie) {
                long oid = ((com.archos.mediacenter.video.browser.adapters.object.Movie) video).getOnlineId();
                if (oid > 0)
                    mOnlineId = oid;
            }
            mNextEpisode = null;
            mNextEpisodeButton.setVisibility(View.GONE);
            mShowId = -1;
            mListEpisodesButton.setVisibility(View.GONE);
            if (mNavActionButtonsContainer != null)
                mNavActionButtonsContainer.setVisibility(View.GONE);
            String name = null;
            if (video instanceof Episode) {
                if (log.isDebugEnabled())
                    log.debug("setCurrentVideo: new video and it is an episode");
                Episode episode = (Episode) video;
                if (episode.getName() != null) {
                    setTextOrHideContainer(mEpisodeTitleView, episode.getName(), mEpisodeTitleView);
                    if (mSecondaryEpisodeTitleView != null)
                        setTextOrHideContainer(mSecondaryEpisodeTitleView, episode.getName(),
                                mSecondaryEpisodeTitleView);
                }
                if (((Episode) video).getShowName() != null) {
                    name = episode.getShowName();
                }
                setTextOrHideContainer(mEpisodeSeasonView, getContext().getString(R.string.leanback_episode_SXEX_code,
                        episode.getSeasonNumber(), episode.getEpisodeNumber()), mEpisodeSeasonView);
                if (log.isDebugEnabled())
                    log.debug("setCurrentVideo: {}-s{}e{} {}", name, episode.getSeasonNumber(),
                            episode.getEpisodeNumber(), episode.getName());

                if (mSecondaryEpisodeSeasonView != null)
                    setTextOrHideContainer(
                            mSecondaryEpisodeSeasonView, getContext().getString(R.string.leanback_episode_SXEX_code,
                                    episode.getSeasonNumber(), episode.getEpisodeNumber()),
                            mSecondaryEpisodeSeasonView);
            } else {
                if (log.isDebugEnabled())
                    log.debug("setCurrentVideo: new video and it is NOT an episode");
                if (video.getName() != null)
                    name = video.getName();
                mEpisodeSeasonView.setVisibility(View.GONE);
                if (mSecondaryEpisodeSeasonView != null)
                    mSecondaryEpisodeSeasonView.setVisibility(View.GONE);
                mEpisodeTitleView.setVisibility(View.GONE);
                if (mSecondaryEpisodeTitleView != null)
                    mSecondaryEpisodeTitleView.setVisibility(View.GONE);
            }

            if (name != null) {
                if (name.length() > 30) {
                    mTitleTextView.setTextSize(TypedValue.COMPLEX_UNIT_PX,
                            getResources().getDimension(R.dimen.video_info_big_text));
                    if (mSecondaryTitleTextView != null)
                        mSecondaryTitleTextView.setTextSize(TypedValue.COMPLEX_UNIT_PX,
                                getResources().getDimension(R.dimen.video_info_big_text));
                } else {
                    mTitleTextView.setTextSize(TypedValue.COMPLEX_UNIT_PX,
                            getResources().getDimension(R.dimen.video_info_very_big_text));
                    if (mSecondaryTitleTextView != null)
                        mSecondaryTitleTextView.setTextSize(TypedValue.COMPLEX_UNIT_PX,
                                getResources().getDimension(R.dimen.video_info_very_big_text));

                }
                mTitleTextView.setText(name);
                if (mSecondaryTitleTextView != null)
                    mSecondaryTitleTextView.setText(name);
            }

            // fill usual info

            mFileNameTextView.setText(video.getFilenameNonCryptic());
            mFilePathTextView.setText(VideoInfoCommonClass.getParentPath(video));

            updateActionButtons();

            // picasso should be executed in a separated thread however we don't want
            // fragment to be displayed before fragment loads
            if (oldVideo == null || oldVideo.getPosterUri() == null
                    || !oldVideo.getPosterUri().equals(mCurrentVideo.getPosterUri()))
                getThumbnailSync(mCurrentVideo);

            if (mBitmap != null) {
                mPosterImageView.setImageBitmap(mBitmap);
                mPosterImageView.setScaleType(ImageView.ScaleType.FIT_CENTER);
            } else {
                mPosterImageView.setImageDrawable(
                        ContextCompat.getDrawable(getActivity(), R.drawable.filetype_new_video_poster));
                mPosterImageView.setScaleType(ImageView.ScaleType.FIT_CENTER);

            }
            setBackground();
            applyInitialDataSynchronously(mCurrentVideo);
            // execute async task BEFORE xml parsing
            startAsyncTasks();
            if (!mIsLaunchFromPlayer && !FileUtils.isLocal(video.getFileUri())
                    && UriUtils.isCompatibleWithRemoteDB(video.getFileUri())) {
                if (log.isDebugEnabled())
                    log.debug("addParseListener");
                XmlDb.getInstance().addParseListener(this);
                XmlDb.getInstance().parseXmlLocation(video.getFileUri());
            }
            if (mFullScraperTagsTask != null)
                mFullScraperTagsTask.cancel();
            if (mCurrentVideo.hasScraperData()) {
                mFullScraperTagsTask = new FullScraperTagsTask(getActivity());
                mFullScraperTagsTask.execute(mCurrentVideo);
            }
            if (mThumbnailTask != null)
                mThumbnailTask.cancel();
            mThumbnailTask = new ThumbnailAsyncTask();
            mThumbnailTask.execute(mCurrentVideo);
            if (mVideoMetadateCache.containsKey(video.getFilePath())) {
                setFileInfo(mVideoMetadateCache.get(video.getFilePath()));
            }
            updateGenericButtonAction();
            if (!mCurrentVideo.isLocalFile() && UriUtils.isImplementedByFileCore(mCurrentVideo.getFileUri()))
                addMenu(0, R.string.copy_on_device, 0, R.string.copy_on_device);

            if (video.isIndexed()) {
                goToIndexed();
                if (video.hasScraperData()) {
                    goToScraped();
                } else
                    goToNotScraped();
            } else {
                goToNotIndexed();
                requestIndexAndScrap();
            }
            if (!mIsLaunchFromPlayer && mCurrentVideo.locationSupportsDelete())
                addMenu(0, R.string.delete, DELETE_GROUP, R.string.delete);
            if (!mSourceWidgetLoaded || mSourceWidgetItems.isEmpty()) {
                mSourceWidgetLoaded = false;
                loadSourceWidgetData();
            }
            prewarmCurrentVideoStream(mCurrentVideo);
        } else {
            if (log.isDebugEnabled())
                log.debug("setCurrentVideo: should not change video");
        }
    }

    private void prewarmCurrentVideoStream(final Video video) {
        if (video == null || video.isLocalFile() || mIsLaunchFromPlayer) return;
        final Context ctx = getContext();
        if (ctx == null) return;
        final Context appCtx = ctx.getApplicationContext();
        final Uri rawUri = video.getStreamingUri() != null ? video.getStreamingUri() : video.getFileUri();
        if (rawUri == null) return;
        final String rawStr = rawUri.toString();
        if (rawStr.contains("#season") || rawStr.contains("/season_") || rawStr.contains("/shows/show_")) return;
        AsyncTask.THREAD_POOL_EXECUTOR.execute(() -> {
            try {
                String resolved = VideoInfoCommonClass.resolveAuthenticatedStreamPath(appCtx, rawStr, null);
                VideoInfoCommonClass.ensureAuthHeadersForHttp(appCtx, resolved, null);
                com.archos.filecorelibrary.StreamOverHttp.prewarmAsync(Uri.parse(resolved));
            } catch (Throwable ignored) {
            }
        });
    }

    private static class OverflowMenuItem {
        final int id;
        final int titleRes;

        OverflowMenuItem(int id, int titleRes) {
            this.id = id;
            this.titleRes = titleRes;
        }
    }

    private final List<OverflowMenuItem> mOverflowMenuItems = new ArrayList<>();
    private static final int OVERFLOW_TRIGGER_ID = 0x7F009999;
    private static final int MENU_EDIT_METADATA = 0x7F009001;
    private static final int MENU_DOWNLOAD_ACTION = 0x7F009002;
    private static final int MENU_DOWNLOAD_CURRENT_SEASON = 0x7F009003;
    private static final int MENU_DOWNLOAD_ALL_SEASONS = 0x7F009004;
    private static final int MENU_WATCHED_SUBMENU = 0x7F009005;
    private static final int MENU_UNWATCHED_SUBMENU = 0x7F00900F;
    private static final int MENU_SEASON_WATCHED = 0x7F009006;
    private static final int MENU_SEASON_UNWATCHED = 0x7F009007;
    private static final int MENU_SHOW_WATCHED = 0x7F009008;
    private static final int MENU_SHOW_UNWATCHED = 0x7F009009;
    private static final int MENU_RESCAN = 0x7F00900A;
    private static final int MENU_CHANGE_LOGO = 0x7F00900B;
    private static final int MENU_ADD_TO_SUBMENU = 0x7F00900C;
    private static final int MENU_ADD_FAVORITE = 0x7F00900D;
    private static final int MENU_ADD_BOOKMARK = 0x7F00900E;

    private void clearOverflowMenu() {
        mOverflowMenuItems.clear();
        if (mTitleBar != null) {
            mTitleBar.getMenu().clear();
        }
    }

    private void ensureOverflowTrigger() {
        if (mTitleBar == null)
            return;
        android.view.Menu menu = mTitleBar.getMenu();
        if (menu.findItem(OVERFLOW_TRIGGER_ID) == null) {
            MenuItem trigger = menu.add(0, OVERFLOW_TRIGGER_ID, 0, "");
            trigger.setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
            Drawable overflowIcon = mTitleBar.getOverflowIcon();
            if (overflowIcon != null) {
                trigger.setIcon(overflowIcon);
            } else {
                trigger.setIcon(R.drawable.ic_infuse_more_horiz);
            }
            androidx.core.view.MenuItemCompat.setContentDescription(trigger, "More options");
        }
    }

    private void addMenu(int i, int i2, int i3, int i4) {
        for (int idx = 0; idx < mOverflowMenuItems.size(); idx++) {
            if (mOverflowMenuItems.get(idx).id == i2) {
                mOverflowMenuItems.set(idx, new OverflowMenuItem(i2, i4));
                ensureOverflowTrigger();
                return;
            }
        }
        mOverflowMenuItems.add(new OverflowMenuItem(i2, i4));
        ensureOverflowTrigger();
    }

    private int getOverflowMenuIconRes(int menuItemId) {
        if (menuItemId == R.string.copy_on_device) {
            return R.drawable.ic_infuse_download;
        }
        if (menuItemId == R.string.mark_as_watched) {
            return R.drawable.ic_infuse_eye;
        }
        if (menuItemId == R.string.mark_as_not_watched) {
            return R.drawable.ic_infuse_eye_off;
        }
        if (menuItemId == R.string.delete || menuItemId == R.string.video_browser_unindex_file
                || menuItemId == R.string.scrap_remove) {
            return R.drawable.ic_infuse_trash;
        }
        return 0;
    }

    private void showOverflowLiquidGlassMenu() {
        if (getActivity() == null || mTitleBar == null || mCurrentVideo == null)
            return;
        View anchor = mTitleBar.findViewById(OVERFLOW_TRIGGER_ID);
        if (anchor == null) {
            anchor = mTitleBar;
        }
        final View finalAnchor = anchor;
        final boolean isSeries = (mCurrentVideo instanceof Episode || mShowId > 0);
        LiquidGlassMenu popup = new LiquidGlassMenu(getActivity(), finalAnchor);

        popup.add(MENU_DOWNLOAD_ACTION, "Download", R.drawable.ic_infuse_download);
        if (isSeries) {
            popup.add(MENU_WATCHED_SUBMENU, "Mark as Watched", R.drawable.ic_infuse_eye);
            popup.add(MENU_UNWATCHED_SUBMENU, "Mark as Unwatched", R.drawable.ic_infuse_eye_off);
        } else {
            popup.add(R.string.mark_as_watched, "Mark as Watched", R.drawable.ic_infuse_eye);
            popup.add(R.string.mark_as_not_watched, "Mark as Unwatched", R.drawable.ic_infuse_eye_off);
        }
        popup.add(MENU_RESCAN, "Rescan", R.drawable.ic_lucent_cloud);
        popup.add(R.string.menu_change_hero_poster, "Change poster", R.drawable.ic_action_thumbnail);
        popup.add(MENU_CHANGE_LOGO, "Change Logo", R.drawable.ic_file_video);
        popup.add(R.string.nfo_export_button, "Export .nfo", R.drawable.ic_action_share);
        popup.add(MENU_ADD_TO_SUBMENU, "Add to", R.drawable.ic_infuse_star);
        if (!mIsLaunchFromPlayer && mCurrentVideo.locationSupportsDelete()) {
            popup.add(R.string.delete, "Delete", R.drawable.ic_infuse_trash);
        }

        popup.setOnMenuItemClickListener(item -> {
            int id = item.getItemId();
            if (isSeries && id == MENU_DOWNLOAD_ACTION) {
                showSeriesDownloadSubMenu(finalAnchor);
                return true;
            }
            if (isSeries && id == MENU_WATCHED_SUBMENU) {
                showSeriesWatchedSubMenu(finalAnchor, true);
                return true;
            }
            if (isSeries && id == MENU_UNWATCHED_SUBMENU) {
                showSeriesWatchedSubMenu(finalAnchor, false);
                return true;
            }
            if (id == MENU_ADD_TO_SUBMENU) {
                showAddToSubMenu(finalAnchor, isSeries);
                return true;
            }
            return onMenuItemClick(item);
        });
        popup.show();
    }

    private void showSeriesDownloadSubMenu(View anchor) {
        if (getActivity() == null)
            return;
        LiquidGlassMenu sub = new LiquidGlassMenu(getActivity(), anchor);
        sub.add(MENU_DOWNLOAD_CURRENT_SEASON, "Download Current Season", R.drawable.ic_infuse_download);
        sub.add(MENU_DOWNLOAD_ALL_SEASONS, "Download All Seasons", R.drawable.ic_infuse_download);
        sub.setOnMenuItemClickListener(this::onMenuItemClick);
        sub.show();
    }

    private void showSeriesWatchedSubMenu(View anchor, boolean watched) {
        if (getActivity() == null)
            return;
        LiquidGlassMenu sub = new LiquidGlassMenu(getActivity(), anchor);
        if (watched) {
            sub.add(MENU_SEASON_WATCHED, "Current Season", R.drawable.ic_infuse_eye);
            sub.add(MENU_SHOW_WATCHED, "All Seasons", R.drawable.ic_infuse_eye);
        } else {
            sub.add(MENU_SEASON_UNWATCHED, "Current Season", R.drawable.ic_infuse_eye_off);
            sub.add(MENU_SHOW_UNWATCHED, "All Seasons", R.drawable.ic_infuse_eye_off);
        }
        sub.setOnMenuItemClickListener(this::onMenuItemClick);
        sub.show();
    }

    private void showAddToSubMenu(View anchor, boolean isSeries) {
        if (getActivity() == null)
            return;
        boolean isFav = isSeries && mShowId > 0
                ? com.archos.mediacenter.video.browser.LucentFavoritesManager.getInstance()
                        .isShowFavorite(getActivity(), mShowId)
                : (mCurrentVideo != null && com.archos.mediacenter.video.browser.LucentFavoritesManager.getInstance()
                        .isFavorite(getActivity(), mCurrentVideo));
        LiquidGlassMenu sub = new LiquidGlassMenu(getActivity(), anchor);
        sub.add(MENU_ADD_FAVORITE, isFav ? "Remove from Favorites" : "Add to Favorites", R.drawable.ic_infuse_star);
        sub.add(MENU_ADD_BOOKMARK, "Add to Bookmarks", R.drawable.ic_infuse_bookmark);
        sub.setOnMenuItemClickListener(this::onMenuItemClick);
        sub.show();
    }

    private void getThumbnailSync(final Video video) {
        Thread t = new Thread() {
            public void run() {
                getThumbnail(video, false);
            }

        };
        t.start();
        try {
            t.join();
        } catch (InterruptedException e) {
            e.printStackTrace();
        }
    }

    private Bitmap getThumbnail(Video video, boolean createThumbnail) {
        mBitmap = null;
        Uri imageUri = null;
        boolean hasTriedThumb = false;
        if (video.isIndexed()) {
            if (video.hasScraperData() && video.getPosterUri() != null) {
                imageUri = video.getPosterUri();
            }
            if (imageUri == null) {
                if (!createThumbnail)
                    imageUri = ThumbnailRequestHandler.buildUriNoThumbCreation(video.getId()); // Thumbnail
                else {
                    imageUri = ThumbnailRequestHandler.buildUri(video.getId()); // Thumbnail
                }
                hasTriedThumb = true;
            }

        }
        if (imageUri != null) {
            try {
                mBitmap = Picasso.get()
                        .load(imageUri)
                        .resize(getResources().getDimensionPixelSize(R.dimen.video_info_poster_width),
                                getResources().getDimensionPixelSize(R.dimen.video_info_poster_height))
                        .centerCrop()
                        .get();
            } catch (IOException e) {
                e.printStackTrace();
            }
            if (mBitmap == null && !hasTriedThumb) {
                // try with thumb
                if (!createThumbnail)
                    imageUri = ThumbnailRequestHandler.buildUriNoThumbCreation(video.getId()); // Thumbnail
                else {
                    imageUri = ThumbnailRequestHandler.buildUri(video.getId()); // Thumbnail
                }
                if (imageUri != null) {
                    try {
                        mBitmap = Picasso.get()
                                .load(imageUri)
                                .resize(getResources().getDimensionPixelSize(R.dimen.video_info_poster_width),
                                        getResources().getDimensionPixelSize(R.dimen.video_info_poster_height))
                                .centerCrop()
                                .get();
                    } catch (IOException e) {
                        e.printStackTrace();
                    }
                }
            }
            if (mBitmap != null) {
                Palette palette = Palette.from(mBitmap).generate();
                int defaultColor = ThemeManager.getInstance(getActivity()).getDetailsPrimaryColor();
                if (video.hasScraperData() && video.getPosterUri() != null)
                    mColor = palette.getDarkVibrantColor(defaultColor);
                else
                    mColor = defaultColor;
            }

        }
        return mBitmap;
    }

    private boolean shouldChangeVideo(Video v1, Video v2) {
        if (log.isDebugEnabled())
            log.debug("shouldChangeVideo: called on videos {} and {}", ((v1 == null) ? "null" : v1.getFilePath()),
                    ((v2 == null) ? "null" : v2.getFilePath()));
        if (v1 == null || v2 == null) {
            if (log.isDebugEnabled())
                log.debug("foundDifferencesRequiringDetailsUpdate null");
            return true;
        }
        if (v1.getClass() != v2.getClass()) {
            if (log.isDebugEnabled())
                log.debug("foundDifferencesRequiringDetailsUpdate class");
            return true;
        }
        if (v1.getId() != v2.getId()) {
            if (log.isDebugEnabled())
                log.debug("foundDifferencesRequiringDetailsUpdate id");
            return true;
        }
        if (v1.hasScraperData() != v2.hasScraperData()) {
            if (log.isDebugEnabled())
                log.debug("foundDifferencesRequiringDetailsUpdate hasScraperData");
            return true;
        }
        if (v1.getResumeMs() != v2.getResumeMs()) {
            if (log.isDebugEnabled())
                log.debug("foundDifferencesRequiringDetailsUpdate resumeMs");
            return true;
        }
        if (v1.isWatched() != v2.isWatched()) {
            if (log.isDebugEnabled())
                log.debug("foundDifferencesRequiringDetailsUpdate isWatched");
            return true;
        }
        if (v1.isUserHidden() != v2.isUserHidden()) {
            if (log.isDebugEnabled())
                log.debug("foundDifferencesRequiringDetailsUpdate isUserHidden");
            return true;
        }
        if (v1.getPosterUri() != null && !v1.getPosterUri().equals(v2.getPosterUri())
                || v2.getPosterUri() != null && !v2.getPosterUri().equals(v1.getPosterUri())) {
            if (log.isDebugEnabled())
                log.debug("foundDifferencesRequiringDetailsUpdate getPosterUri");
            return true;
        }
        // if (v1.subtitleCount() != v2.subtitleCount())
        // {log.debug("foundDifferencesRequiringDetailsUpdate subtitleCount"); return
        // true;}
        // if (v1.externalSubtitleCountexternalSubtitleCount() !=
        // v2.externalSubtitleCount())
        // {log.debug("foundDifferencesRequiringDetailsUpdate externalSubtitleCount");
        // return true;}
        return false;
    }

    private void goToNotIndexed() {
        if (UriUtils.isIndexable(mCurrentVideo.getFileUri())) {
            mIndexButton.setVisibility(View.VISIBLE);
            mButtonsContainer.setVisibility(View.VISIBLE);
        } else
            mButtonsContainer.setVisibility(View.GONE);
        mScraperContainer.setVisibility(View.GONE);
        mScrapButton.setVisibility(View.GONE);
        mScraperPlotContainer.setVisibility(View.GONE);
    }

    private void goToIndexed() {
        if (log.isDebugEnabled())
            log.debug("goToIndexed");
        if (mCurrentVideo.hasScraperData())
            mButtonsContainer.setVisibility(View.GONE);
        mIndexButton.setVisibility(View.GONE);
        mScraperContainer.setVisibility(View.GONE);
        if (mCurrentVideo.isWatched())
            addMenu(0, R.string.mark_as_not_watched, 0, R.string.mark_as_not_watched);

        else
            addMenu(0, R.string.mark_as_watched, 0, R.string.mark_as_watched);
        addMenu(0, R.string.video_browser_unindex_file, DELETE_GROUP, R.string.video_browser_unindex_file);
    }

    public void requestIndexAndScrap() {
        if (log.isDebugEnabled())
            log.debug("requestIndexAndScrap");
        if (!PrivateMode.isActive()) {

            if (mCurrentVideo.getId() == -1 && mCurrentVideo.getFileUri() != null
                    && !mCurrentVideo.getFileUri().equals(mLastIndexed)) {
                mLastIndexed = mCurrentVideo.getFileUri();
                if (UriUtils.isIndexable(mCurrentVideo.getFileUri())) {
                    final Uri uri = mCurrentVideo.getFileUri();
                    new Thread() {
                        public void run() {
                            if (!VideoStoreImportImpl.isNoMediaPath(uri)) {
                                if (log.isDebugEnabled())
                                    log.debug(
                                            "requestIndexAndScrap: isNoMediaPath asking VideoStore.requestIndexing {}",
                                            uri);
                                VideoStore.requestIndexing(uri, getActivity(), false);
                            }
                        }
                    }.start();
                }
            }
        }
    }

    private void goToNotScraped() {
        if (log.isDebugEnabled())
            log.debug("goToNotScraped");
        mButtonsContainer.setVisibility(View.VISIBLE);
        mScraperContainer.setVisibility(View.GONE);
        mScrapButton.setVisibility(View.VISIBLE);
        mScraperPlotContainer.setVisibility(View.GONE);
        mColor = ThemeManager.getInstance(getActivity()).getDetailsPrimaryColor();
    }

    private void goToScraped() {
        if (log.isDebugEnabled())
            log.debug("goToScraped");
        mButtonsContainer.setVisibility(View.GONE);
        mScrapButton.setVisibility(View.GONE);
        mScraperContainer.setVisibility(View.VISIBLE);
        mScraperPlotContainer.setVisibility(View.VISIBLE);

        boolean isTablet = (getResources().getConfiguration().smallestScreenWidthDp >= 600);
        boolean isMobilePortrait = mIsPortraitMode && !isTablet;

        // 1. Dynamic Hero Artwork: "Change hero poster" (mobile portrait) or "Change
        // hero backdrop" (tablet/landscape)
        int heroMenuRes = isMobilePortrait ? R.string.menu_change_hero_poster : R.string.menu_change_hero_backdrop;
        addMenu(0, heroMenuRes, 0, heroMenuRes);

        // 2. Change Thumbnail of Movie (changes poster in library / scraper store)
        addMenu(0, R.string.menu_change_thumbnail, 0, R.string.menu_change_thumbnail);

        addMenu(0, R.string.nfo_export_button, 0, R.string.nfo_export_button);
        addMenu(0, R.string.scrap_remove, DELETE_GROUP, R.string.scrap_remove);
    }

    private void setVisibilityFileError() {
        mFileError.setVisibility(View.VISIBLE);
        mFileInfoContainerLoading.setVisibility(View.GONE);
        mFileInfoAudioVideoContainer.setVisibility(View.GONE);
        mDuration.setVisibility(View.GONE);
        mFileSize.setVisibility(View.GONE);
        if (mInfuseAudioLanguagesScroll != null)
            mInfuseAudioLanguagesScroll.setVisibility(View.GONE);
    }

    private static String formatDurationHrMin(long durationMs) {
        if (durationMs <= 0)
            return "";
        long totalMinutes = Math.round(durationMs / 60000.0);
        long hours = totalMinutes / 60;
        long minutes = totalMinutes % 60;
        if (hours > 0) {
            return hours + " hr " + minutes + " min";
        } else {
            return minutes + " min";
        }
    }

    private String getResolutionString(VideoMetadata videoMetadata) {
        int w = 0, h = 0;
        if (videoMetadata != null) {
            w = videoMetadata.getVideoWidth();
            h = videoMetadata.getVideoHeight();
        }
        if ((w <= 0 || h <= 0) && mCurrentVideo != null) {
            if (mCurrentVideo.getMetadata() != null) {
                w = mCurrentVideo.getMetadata().getVideoWidth();
                h = mCurrentVideo.getMetadata().getVideoHeight();
            }
        }
        // Check width first (since width is standard: 3840 for 4K, 1920 for 1080p, 1280
        // for 720p)
        // while widescreen films crop height (e.g. 1920x800 is 1080p, 3840x1600 is 4K)
        if (w >= 3800 || h >= 1600)
            return "4K";
        if (w >= 1700 || h >= 800)
            return "1080p";
        if (w >= 1200 || h >= 500)
            return "720p";
        if (w > 0 || h > 0)
            return "SD";

        if (mCurrentVideo != null) {
            int def = mCurrentVideo.getNormalizedDefinition();
            if (def == VideoStore.Video.VideoColumns.ARCHOS_DEFINITION_4K)
                return "4K";
            if (def == VideoStore.Video.VideoColumns.ARCHOS_DEFINITION_1080P)
                return "1080p";
            if (def == VideoStore.Video.VideoColumns.ARCHOS_DEFINITION_720P)
                return "720p";
            if (def == VideoStore.Video.VideoColumns.ARCHOS_DEFINITION_SD)
                return "SD";
        }
        return "1080p";
    }

    private void setFileInfo(VideoMetadata videoMetadata) {
        if (log.isDebugEnabled())
            log.debug("setFileInfo");
        // Special error case (99.9% of the time it happens when the specified file is
        // not reachable)
        if (videoMetadata == null) {
            setVisibilityFileError();
        } else {
            if (videoMetadata.getFileSize() == 0 && videoMetadata.getVideoTrack() == null
                    && videoMetadata.getAudioTrackNb() == 0) {
                // sometimes metadata are set to zero but the file is there, can be due to
                // libavosjni not loaded
                setVisibilityFileError();
            } else {
                mFileError.setVisibility(View.GONE);
                if (mVideoTrackTextView != null && videoMetadata.getVideoTrack() != null) {
                    mVideoTrackTextView
                            .setText(VideoInfoCommonClass.getVideoTrackString(videoMetadata, getResources()));
                }
                if (mFileInfoAudioVideoContainer != null)
                    mFileInfoAudioVideoContainer.setVisibility(View.VISIBLE);
                if (mFileInfoContainerLoading != null)
                    mFileInfoContainerLoading.setVisibility(View.GONE);
                if (mDuration != null) {
                    mDuration.setText(MediaUtils.formatTime(videoMetadata.getDuration()));
                }

                // Audio Language Pills (Above Play Button, below Meta Line)
                populateAudioLanguagePills(videoMetadata);

                // 3. Size & Quality: size qualitty(like H. 264 (1080p))
                if (mFileSize != null) {
                    if (videoMetadata.getFileSize() > 0) {
                        mFileSize.setText(Formatter.formatFileSize(getActivity(), videoMetadata.getFileSize()));
                        mFileSize.setVisibility(View.VISIBLE);
                    } else {
                        mFileSize.setVisibility(View.GONE);
                    }
                }
                String quality = "";
                String resStr = getResolutionString(videoMetadata);
                if (mVideoQualityLine != null) {
                    if (videoMetadata.getVideoTrack() != null) {
                        VideoMetadata.VideoTrack vt = videoMetadata.getVideoTrack();
                        String fmt = vt.format;
                        if (fmt != null && !fmt.isEmpty()) {
                            if (fmt.equalsIgnoreCase("h264") || fmt.equalsIgnoreCase("avc"))
                                fmt = "H.264";
                            else if (fmt.equalsIgnoreCase("hevc") || fmt.equalsIgnoreCase("h265"))
                                fmt = "HEVC";
                            else if (fmt.equalsIgnoreCase("mpeg4") || fmt.equalsIgnoreCase("mp4v"))
                                fmt = "MPEG-4";
                            else if (fmt.equalsIgnoreCase("vp9"))
                                fmt = "VP9";
                            else if (fmt.equalsIgnoreCase("av1"))
                                fmt = "AV1";
                        } else {
                            fmt = "Video";
                        }
                        if (!resStr.isEmpty()) {
                            quality = fmt + " (" + resStr + ")";
                        } else if (videoMetadata.getVideoWidth() > 0 && videoMetadata.getVideoHeight() > 0) {
                            quality = fmt + " (" + videoMetadata.getVideoWidth() + "x" + videoMetadata.getVideoHeight()
                                    + ")";
                        } else {
                            quality = fmt;
                        }
                    }
                    if (!quality.isEmpty()) {
                        mVideoQualityLine.setText(quality);
                        mVideoQualityLine.setVisibility(View.VISIBLE);
                    } else {
                        mVideoQualityLine.setVisibility(View.GONE);
                    }
                }

                // Infuse Header meta updates
                if (mInfuseMetaResolution != null) {
                    mInfuseMetaResolution.setText(resStr);
                    mInfuseMetaResolution.setVisibility(resStr.isEmpty() ? View.GONE : View.VISIBLE);
                }
                if (mInfuseMetaDuration != null) {
                    if (!(mCurrentVideo instanceof Episode) && videoMetadata.getDuration() > 0) {
                        mInfuseMetaDuration.setText(formatDurationHrMin(videoMetadata.getDuration()));
                        mInfuseMetaDuration.setVisibility(View.VISIBLE);
                    } else if (mCurrentVideo instanceof Episode) {
                        if (mOnlineId > 0 && (mInfuseMetaDuration.getVisibility() != View.VISIBLE
                                || TextUtils.isEmpty(mInfuseMetaDuration.getText()))) {
                            updateSeriesTotalDuration(mOnlineId);
                        }
                    } else {
                        mInfuseMetaDuration.setVisibility(View.GONE);
                    }
                }
                String decoder = VideoInfoCommonClass.getDecoder(videoMetadata, getResources(), mPlayerType);
                setTextOrHideContainer(mDecoderTextView, decoder, mDecoderTextView);

                // 4. Audios (clean language + technical specs, no release group prefixes)
                CharSequence audiotrack = formatCleanAudioTracks(videoMetadata);
                setTextOrHideContainer(mAudioTrackTextView, audiotrack, mRoot.findViewById(R.id.audio_row));

                // 5. Mbps & fps: Mbps fbs
                double mbps = 0;
                if (videoMetadata.getVideoTrack() != null && videoMetadata.getVideoTrack().bitRate > 0) {
                    int br = videoMetadata.getVideoTrack().bitRate;
                    if (br > 500000) {
                        mbps = br / 1000000.0;
                    } else {
                        mbps = br / 1000.0;
                    }
                } else if (videoMetadata.getFileSize() > 0 && videoMetadata.getDuration() > 0) {
                    double durSec = videoMetadata.getDuration() / 1000.0;
                    mbps = (videoMetadata.getFileSize() * 8.0) / (durSec * 1000000.0);
                }

                String fpsStr = "";
                if (videoMetadata.getVideoTrack() != null) {
                    VideoMetadata.VideoTrack vt = videoMetadata.getVideoTrack();
                    if (vt.fpsRate > 0 && vt.fpsScale > 0) {
                        java.text.NumberFormat nf = new java.text.DecimalFormat("#0.###");
                        double dFps = (double) vt.fpsRate / (double) vt.fpsScale;
                        fpsStr = nf.format(dFps) + " fps";
                    } else if (vt.fps > 0) {
                        fpsStr = vt.fps + " fps";
                    }
                }

                if (mVideoBitrateText != null) {
                    if (mbps > 0) {
                        mVideoBitrateText.setText(String.format(Locale.getDefault(), "%.1f Mbps", mbps));
                        mVideoBitrateText.setVisibility(View.VISIBLE);
                    } else {
                        mVideoBitrateText.setVisibility(View.GONE);
                    }
                }
                if (mVideoFpsText != null) {
                    if (!fpsStr.isEmpty()) {
                        mVideoFpsText.setText(fpsStr);
                        mVideoFpsText.setVisibility(View.VISIBLE);
                    } else {
                        mVideoFpsText.setVisibility(View.GONE);
                    }
                }

                String bitDepth = "";
                if (videoMetadata.getVideoTrack() != null) {
                    VideoMetadata.VideoTrack vt = videoMetadata.getVideoTrack();
                    if (vt.colorTrc == 16 || vt.colorTrc == 18 || vt.profile == 110 || vt.profile == 122
                            || vt.profile == 144 || vt.profile == 2) {
                        bitDepth = "10-bit";
                    } else {
                        bitDepth = "8-bit";
                    }
                }
                if (mVideoBitDepthText != null) {
                    if (!bitDepth.isEmpty()) {
                        mVideoBitDepthText.setText(bitDepth);
                        mVideoBitDepthText.setVisibility(View.VISIBLE);
                    } else {
                        mVideoBitDepthText.setVisibility(View.GONE);
                    }
                }

                // Cache video technical file info persistently for instant zero-latency
                // rendering
                if (mCurrentVideo != null && mCurrentVideo.getFilePath() != null && getActivity() != null) {
                    List<String> langs = new ArrayList<>();
                    if (videoMetadata != null) {
                        int cnt = videoMetadata.getAudioTrackNb();
                        for (int i = 0; i < cnt; i++) {
                            VideoMetadata.AudioTrack t = videoMetadata.getAudioTrack(i);
                            String cl = getCleanLanguageLabel(t.language, t.name);
                            if (cl != null && !cl.isEmpty() && !langs.contains(cl)) {
                                langs.add(cl);
                            }
                        }
                    }
                    LucentArtworkCache.saveVideoFileInfo(
                            getActivity(),
                            mCurrentVideo.getFilePath(),
                            new LucentArtworkCache.VideoFileInfo(
                                    langs,
                                    quality,
                                    resStr,
                                    mbps,
                                    fpsStr,
                                    bitDepth,
                                    videoMetadata != null ? videoMetadata.getFileSize() : 0,
                                    videoMetadata != null ? videoMetadata.getDuration() : 0,
                                    audiotrack != null ? audiotrack.toString() : ""));

                    Context currentCtx = getActivity();
                    if (currentCtx != null && mCurrentVideo != null && mCurrentVideo.getFilePath() != null
                            && !langs.isEmpty()) {
                        int subTracks = (videoMetadata != null) ? videoMetadata.getSubtitleTrackNb() : -1;
                        com.archos.mediacenter.video.sync.FirebaseSyncManager.getInstance(currentCtx)
                                .pushMediaStreamsToCloud(mCurrentVideo.getFilePath(), langs, subTracks);
                    }

                    final String finalRes = resStr;
                    final int finalW = (videoMetadata != null) ? videoMetadata.getVideoWidth() : 0;
                    final int finalH = (videoMetadata != null) ? videoMetadata.getVideoHeight() : 0;
                    final long videoId = (mCurrentVideo != null) ? mCurrentVideo.getId() : -1;
                    if (videoId > 0 && (finalW > 0 || !finalRes.isEmpty())) {
                        new Thread(() -> {
                            try {
                                Context ctx = getActivity();
                                if (ctx != null) {
                                    ContentValues cv = new ContentValues();
                                    if (!finalRes.isEmpty()) {
                                        cv.put(VideoStore.Video.VideoColumns.RESOLUTION, finalRes);
                                    }
                                    if (finalW > 0) {
                                        cv.put(VideoStore.Video.VideoColumns.WIDTH, finalW);
                                    }
                                    if (finalH > 0) {
                                        cv.put(VideoStore.Video.VideoColumns.HEIGHT, finalH);
                                    }
                                    ctx.getContentResolver().update(
                                            VideoStore.Video.Media.EXTERNAL_CONTENT_URI,
                                            cv,
                                            VideoStore.Video.VideoColumns._ID + "=?",
                                            new String[] { String.valueOf(videoId) });
                                }
                            } catch (Exception ignored) {
                            }
                        }).start();
                    }
                }
            }
        }
    }

    private void updateSubtitleInfo(VideoMetadata videoMetadata, List<SubtitleManager.SubtitleFile> externalSubs) {
        if (log.isDebugEnabled())
            log.debug("updateSubtitleInfo: metadata={}, externalSubs={}", (videoMetadata != null),
                    (externalSubs != null ? externalSubs.size() : "null"));
        // Subtitles tracks info
        int subtitleTrackNb = videoMetadata != null ? videoMetadata.getSubtitleTrackNb() : 0;
        if (log.isDebugEnabled())
            log.debug("updateSubtitleInfo: subtitleTrackNb={}", subtitleTrackNb);

        if (subtitleTrackNb > 0 || externalSubs != null && externalSubs.size() > 0) {
            if (log.isDebugEnabled())
                log.debug("updateAudioVideoInfo: subtitle");
            ArrayList<CharSequence> lines = new ArrayList<>();
            boolean isRtl = getContext() != null
                    && getContext().getResources().getConfiguration().getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
            String dirMarker = isRtl ? "\u200F" : "\u200E";
            int totSubs = 0;
            if (videoMetadata != null) {
                VideoMetadata.SubtitleTrack subTrack = null;
                for (int i = 0; i < subtitleTrackNb; ++i) {
                    subTrack = videoMetadata.getSubtitleTrack(i);
                    if (!videoMetadata.getSubtitleTrack(i).isExternal) { // manage external subs with sub manager
                        if (log.isDebugEnabled())
                            log.debug("updateSubtitleInfo: int subtitleTrack {} {} {} {}", i, subTrack.name,
                                    subTrack.language, subTrack.format);
                        String format = VideoUtils.getSubtitleFormatLabel(getContext(), subTrack.format);
                        lines.add(dirMarker + (totSubs + 1) + ": "
                                + StringUtils.removeHtmlTags(generateTrackName(getContext(), subTrack.name,
                                        subTrack.language, format, subTrack.disposition, false)));
                        totSubs++;
                    }
                }
            }
            if (externalSubs != null) {
                for (SubtitleManager.SubtitleFile sub : externalSubs) {
                    lines.add(dirMarker + (totSubs + 1) + ": " + replaceLanguageCodeInString(getContext(), sub.mName));
                    totSubs++;
                }
            }
            if (log.isDebugEnabled())
                log.debug("updateSubtitleInfo: showing subtitle track with {} lines", lines.size());
            mSubtitleTrack.setVisibility(View.VISIBLE);
            mSubtitleTrack.setText(TextUtils.join("\n", lines));
        } else {
            if (log.isDebugEnabled())
                log.debug("updateSubtitleInfo: hiding subtitle track (no subtitles found)");
            mSubtitleTrack.setVisibility(View.GONE);
        }
    }

    @Override
    public void onClick(View view) {
        if (log.isDebugEnabled())
            log.debug("onClick");
        if (view == mPlayButton || view == mResumeLocalButton || view == mRemoteResumeButton
                || view == mInfusePlayButton) {
            if (mCurrentVideo == null && mIsCollection && !mCollectionMoviesList.isEmpty()) {
                Movie toPlay = null;
                for (Movie m : mCollectionMoviesList) {
                    if (!m.isWatched()) {
                        toPlay = m;
                        break;
                    }
                }
                if (toPlay == null)
                    toPlay = mCollectionMoviesList.get(0);
                selectCollectionMovie(toPlay);
            }
            if (mCurrentVideo == null)
                return;
            int resume = 0;
            int resumePos = -1;
            if (view == mResumeLocalButton
                    || (view == mInfusePlayButton && mCurrentVideo != null && mCurrentVideo.getResumeMs() > 0)) {
                resume = PlayerService.RESUME_FROM_LOCAL_POS;
                resumePos = mCurrentVideo.getResumeMs();
                if (log.isDebugEnabled())
                    log.debug("onClick: resume from local resumePos={}", resumePos);
            } else if (view == mRemoteResumeButton
                    || (view == mInfusePlayButton && mCurrentVideo != null && mCurrentVideo.getRemoteResumeMs() > 0)) {
                resume = PlayerService.RESUME_FROM_REMOTE_POS;
                resumePos = mCurrentVideo.getRemoteResumeMs();
                if (log.isDebugEnabled())
                    log.debug("onClick: resume from remote resumePos={}", resumePos);
            } else {
                resume = PlayerService.RESUME_NO;
            }
            mIsLeavingPlayerActivity = true;
            VideoMetadata mMetadata = mCurrentVideo.getMetadata();
            isFilePlayable = true;
            if (mMetadata != null) {
                if (mMetadata.getFileSize() == 0 && mMetadata.getVideoTrack() == null
                        && mMetadata.getAudioTrackNb() == 0) {
                    // sometimes metadata are set to zero but the file is there, can be due to
                    // libavosjni not loaded
                    isFilePlayable = false;
                }
            }
            if (isFilePlayable) {
                if (log.isDebugEnabled())
                    log.debug("onClick: startVideo resumePos={}", resumePos);
                // note to self: resumePos only used for external player...
                // real resume for local file is VideoDbInfo.resume
                setupPlaybackQueue(mCurrentVideo);
                PlayUtils.startVideo(
                        getActivity(),
                        mCurrentVideo,
                        resume,
                        false,
                        resumePos,
                        this,
                        getActivity().getIntent().getLongExtra(VideoInfoActivity.EXTRA_PLAYLIST_ID, -1));
            } else {
                Toast.makeText(getActivity(), R.string.player_err_cantplayvideo, Toast.LENGTH_SHORT).show();
            }
        } else if (view == mNextEpisodeButton && mNextEpisode != null) {
            VideoInfoActivity.startInstance(getActivity(), mNextEpisode,
                    mNextEpisode.getFileUri(), mNextEpisode.getId());
            getActivity().finish();
        } else if (view == mListEpisodesButton && mShowId >= 0) {
            Intent intent = new Intent(getActivity(), MainActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            intent.setAction(Intent.ACTION_VIEW);
            intent.setData(Uri.parse("show:///" + mShowId));
            startActivity(intent);
            getActivity().finish();
        } else if (view == mIndexButton) {
            if (log.isDebugEnabled())
                log.debug("onClick: mIndexButton {}", mCurrentVideo.getFileUri());
            VideoStore.requestIndexing(mCurrentVideo.getFileUri(), getActivity());

        } else if (view == mScrapButton) {
            if (log.isDebugEnabled())
                log.debug("onClick: mScrapButton {}", mCurrentVideo.getFileUri());
            Intent intent = new Intent(getActivity(), VideoInfoScraperActivity.class);
            intent.putExtra(VideoInfoScraperActivity.EXTRA_VIDEO, mCurrentVideo);
            startActivity(intent);
        } else if (view == mFileInfoHeader) {
            // toogleVisibility(mFileInfoHeader, mFileInfoContent);
        } else if (view == mSubtitleHeader) {
            // toogleVisibility(mSubtitleHeader, mSubtitleContent);
        } else if (view == mSubtitleDownloadButton) {

            Intent intent = new Intent(Intent.ACTION_MAIN);
            intent.setClass(getActivity(), SubtitlesDownloaderActivity2.class);
            intent.putExtra(SubtitlesDownloaderActivity2.FILE_URL, mCurrentVideo.getFilePath());
            if (mCurrentVideo != null && mCurrentVideo.getName() != null) {
                intent.putExtra(SubtitlesDownloaderActivity2.FILE_NAME, mCurrentVideo.getName());
            }
            subtitleLauncher.launch(intent);
        } else if (view == mTMDBIcon) {
            // Format TMDB URL with movie ID and preferred language
            final String language, tmdbUrl;
            if (mIsVideoMovie) {
                language = Scraper.getLanguage(getActivity());
                tmdbUrl = String.format(Locale.ROOT, getResources().getString(R.string.tmdb_movie_title_url),
                        Long.toString(mTMDBId), language);
            } else {
                language = Scraper.getLanguage(getActivity());
                tmdbUrl = String.format(Locale.ROOT, getResources().getString(R.string.tmdb_tvshow_title_url),
                        Long.toString(mOnlineId), language);
            }
            if (log.isDebugEnabled())
                log.debug("onClick: mTMDBId={}, tmdbUrl={}", mTMDBId, tmdbUrl);
            // Breaks AndroidTV acceptance
            Intent it = new Intent(Intent.ACTION_VIEW, Uri.parse(tmdbUrl));
            startActivity(it);
            // WebUtils.openWebLink(getActivity(), tmdbUrl);
        } else if (view == mTVDBIcon) {
            final String language;
            // Format TVDB URL with movie ID and preferred language
            language = Scraper.getLanguage(getActivity());
            final String tvdbUrl = String.format(Locale.ROOT, getResources().getString(R.string.tvdb_title_url),
                    Long.toString(mTVDBId), language);
            // Breaks AndroidTV acceptance
            Intent it = new Intent(Intent.ACTION_VIEW, Uri.parse(tvdbUrl));
            startActivity(it);
            // WebUtils.openWebLink(getActivity(), tvdbUrl);
        } else if (view == mIMDBIcon) {
            final String imdbUrl = getResources().getString(R.string.imdb_title_url) + mIMDBId;
            // Breaks AndroidTV acceptance but required to open link in app instead of
            // browser
            Intent it = new Intent(Intent.ACTION_VIEW, Uri.parse(imdbUrl));
            startActivity(it);
            // WebUtils.openWebLink(getActivity(), imdbUrl);
        } else if (view == mPosterImageView) {
            if (!mCurrentVideo.hasScraperData())
                return;
            selectNewPoster();

        }
    }

    private void selectNewPoster() {
        Intent intent = new Intent(getActivity(), VideoInfoPosterBackdropActivity.class);
        intent.putExtra(VideoInfoPosterBackdropActivity.EXTRA_VIDEO, mCurrentVideo);
        intent.putExtra(VideoInfoPosterBackdropActivity.EXTRA_CHOOSE_BACKDROP, false);
        posterLauncher.launch(intent);
    }

    /**
     * Implements PlayUtils.SubtitleDownloadListener
     */
    @Override
    public void onDownloadStart(final SubtitleManager downloader) {
        mDownloadingSubs = true;
        new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
            @Override
            public void run() {
                if (mDownloadingSubs)
                    showSubtitleDialog(downloader);
            }
        }, DIALOG_LAUNCH_DELAY_MS);
    }

    /**
     * Implements PlayUtils.SubtitleDownloadListener
     */
    @Override
    public void onDownloadEnd() {
        mDownloadingSubs = false;
        if (mDialogRetrieveSubtitles != null)
            mDialogRetrieveSubtitles.dismiss();
    }

    public void showSubtitleDialog(SubtitleManager downloader) {
        mDialogRetrieveSubtitles = new DialogRetrieveSubtitles();
        mDialogRetrieveSubtitles.show(getParentFragmentManager(), null);
        mDialogRetrieveSubtitles.setDownloader(downloader);
    }

    @Override
    public void onParseFail(XmlDb.ParseResult parseResult) {
        if (log.isDebugEnabled())
            log.debug("onParseFail");
        if (log.isDebugEnabled())
            log.debug("onParseFail");
        XmlDb.getInstance().removeParseListener(this);
    }

    @Override
    public void onParseOk(XmlDb.ParseResult result) {
        if (log.isDebugEnabled())
            log.debug("onParseOk");
        XmlDb.getInstance().removeParseListener(this);
        if (log.isDebugEnabled())
            log.debug("onParseOk");
        XmlDb xmlDb = XmlDb.getInstance();
        // xmlDb.removeParseListener(this);
        if (getActivity() == null) { // too late
            if (log.isDebugEnabled())
                log.debug("getActivity is null, leaving");
            return;
        }
        VideoDbInfo videoInfo = null;
        if (result.success) {
            if (log.isDebugEnabled())
                log.debug("result.success");
            videoInfo = xmlDb.getEntry(mCurrentVideo.getFileUri());
            if (videoInfo != null) {
                if (log.isDebugEnabled())
                    log.debug("videoInfo!=null {}", videoInfo.resume);
                mCurrentVideo.setRemoteResumeMs(videoInfo.resume);
                updateActionButtons();
            }
        }
    }

    @Override
    public boolean onMenuItemClick(MenuItem item) {
        if (log.isDebugEnabled())
            log.debug("onMenuItemClick: {}", item.getItemId());
        int menuItemId = item.getItemId();
        if (menuItemId == OVERFLOW_TRIGGER_ID) {
            showOverflowLiquidGlassMenu();
            return true;
        }
        if (menuItemId == MENU_DOWNLOAD_ACTION) {
            if (mInfuseActionDownload != null) {
                mInfuseActionDownload.performClick();
            } else if (getActivity() != null && mCurrentVideo != null) {
                LucentDownloadManager.getInstance().downloadVideo(getActivity(), mCurrentVideo);
                Toast.makeText(getActivity(), "Download started", Toast.LENGTH_SHORT).show();
            }
            return true;
        } else if (menuItemId == MENU_DOWNLOAD_CURRENT_SEASON) {
            downloadCurrentSeason();
            return true;
        } else if (menuItemId == MENU_DOWNLOAD_ALL_SEASONS) {
            downloadAllSeasons();
            return true;
        } else if (menuItemId == MENU_SEASON_WATCHED) {
            markSeasonOrShowWatched(false, true);
            return true;
        } else if (menuItemId == MENU_SEASON_UNWATCHED) {
            markSeasonOrShowWatched(false, false);
            return true;
        } else if (menuItemId == MENU_SHOW_WATCHED) {
            markSeasonOrShowWatched(true, true);
            return true;
        } else if (menuItemId == MENU_SHOW_UNWATCHED) {
            markSeasonOrShowWatched(true, false);
            return true;
        } else if (menuItemId == MENU_RESCAN) {
            rescanCurrentVideo();
            return true;
        } else if (menuItemId == MENU_CHANGE_LOGO) {
            long onlineIdToUse = mTMDBId > 0 ? mTMDBId : (mTags != null ? mTags.getOnlineId() : -1);
            if (onlineIdToUse <= 0)
                onlineIdToUse = mOnlineId;
            boolean isMovieTag = !(mCurrentVideo instanceof Episode || mShowId > 0);
            Intent intent = new Intent(getActivity(), VideoInfoPosterBackdropActivity.class);
            intent.putExtra(VideoInfoPosterBackdropActivity.EXTRA_IS_HERO, true);
            intent.putExtra(VideoInfoPosterBackdropActivity.EXTRA_IS_LOGO, true);
            intent.putExtra(VideoInfoPosterBackdropActivity.EXTRA_ONLINE_ID, onlineIdToUse);
            intent.putExtra(VideoInfoPosterBackdropActivity.EXTRA_IS_MOVIE, isMovieTag);
            logoArtworkLauncher.launch(intent);
            return true;
        } else if (menuItemId == MENU_ADD_FAVORITE) {
            if (getActivity() != null) {
                boolean isSeries = (mCurrentVideo instanceof Episode || mShowId > 0);
                boolean nowFav = isSeries && mShowId > 0
                        ? com.archos.mediacenter.video.browser.LucentFavoritesManager.getInstance()
                                .toggleShowFavorite(getActivity(), mShowId)
                        : (mCurrentVideo != null && com.archos.mediacenter.video.browser.LucentFavoritesManager
                                .getInstance().toggleFavorite(getActivity(), mCurrentVideo));
                Toast.makeText(getActivity(), nowFav ? "Added to Favorites" : "Removed from Favorites",
                        Toast.LENGTH_SHORT).show();
                updateInfuseStarButton();
            }
            return true;
        } else if (menuItemId == MENU_ADD_BOOKMARK) {
            if (getActivity() != null) {
                Toast.makeText(getActivity(), "Saved to Bookmarks", Toast.LENGTH_SHORT).show();
            }
            return true;
        }
        if (menuItemId == R.string.video_browser_unindex_file) {
            DbUtils.markAsHiddenByUser(getActivity(), mCurrentVideo);
        } else if (menuItemId == R.string.scrap_remove) {
            DbUtils.deleteScraperInfo(getActivity(), mCurrentVideo);
        } else if (menuItemId == R.string.menu_change_hero_poster || menuItemId == R.string.menu_change_hero_backdrop) {
            boolean isTablet = (getResources().getConfiguration().smallestScreenWidthDp >= 600);
            boolean isMobilePortrait = mIsPortraitMode && !isTablet;
            long onlineIdToUse = mTMDBId > 0 ? mTMDBId : (mTags != null ? mTags.getOnlineId() : -1);
            boolean isMovieTag = (mTags instanceof MovieTags);

            Intent intent = new Intent(getActivity(), VideoInfoPosterBackdropActivity.class);
            intent.putExtra(VideoInfoPosterBackdropActivity.EXTRA_IS_HERO, true);
            intent.putExtra(VideoInfoPosterBackdropActivity.EXTRA_IS_POSTER, isMobilePortrait);
            intent.putExtra(VideoInfoPosterBackdropActivity.EXTRA_ONLINE_ID, onlineIdToUse);
            intent.putExtra(VideoInfoPosterBackdropActivity.EXTRA_IS_MOVIE, isMovieTag);
            heroArtworkLauncher.launch(intent);
        } else if (menuItemId == R.string.menu_change_thumbnail || menuItemId == R.string.info_menu_poster_select) {
            selectNewPoster();
        } else if (menuItemId == R.string.info_menu_backdrop_select) {
            Intent intent = new Intent(getActivity(), VideoInfoPosterBackdropActivity.class);
            intent.putExtra(VideoInfoPosterBackdropActivity.EXTRA_VIDEO, mCurrentVideo);
            intent.putExtra(VideoInfoPosterBackdropActivity.EXTRA_CHOOSE_BACKDROP, true);
            backdropLauncher.launch(intent);
        } else if (menuItemId == R.string.delete) {
            deleteFile_async(mCurrentVideo);
            if (log.isDebugEnabled())
                log.debug("onMenuItemClick: deleteUris {}",
                        ((deleteUrisList != null) ? Arrays.toString(deleteUrisList.toArray()) : null));
        } else if (menuItemId == R.string.nfo_export_button) {
            NfoWriter.ExportContext exportContext = new NfoWriter.ExportContext();
            try {
                NfoWriter.export(mCurrentVideo.getFileUri(), mTags, exportContext);
                Toast.makeText(getActivity(), R.string.nfo_export_exporting, Toast.LENGTH_LONG).show();
            } catch (IOException e) {
                e.printStackTrace();
            }
        } else if (menuItemId == R.string.info_menu_poster_select) {
            selectNewPoster();
        } else if (menuItemId == R.string.mark_as_not_watched) {
            if (mCurrentVideo != null) {
                DbUtils.markAsNotRead(getActivity(), mCurrentVideo);
                applyWatchedStateChange(false);
            }
        } else if (menuItemId == R.string.mark_as_watched) {
            if (mCurrentVideo != null) {
                DbUtils.markAsRead(getActivity(), mCurrentVideo);
                applyWatchedStateChange(true);
            }
        } else if (menuItemId == R.string.copy_on_device) {

            List<Uri> list = new ArrayList<Uri>();
            list.add(mCurrentVideo.getFileUri());
            if (FileManagerService.fileManagerService == null) {
                if (log.isDebugEnabled())
                    log.debug(
                            "onMenuItemClick download video: binding FileManagerService since FileManagerService.fileManagerService==null");
                isFileManagerServiceBound = getContext().bindService(new Intent(getContext(), FileManagerService.class),
                        new ServiceConnection() {
                            @Override
                            public void onServiceConnected(ComponentName name, IBinder service) {
                                if (log.isDebugEnabled())
                                    log.debug("onMenuItemClick: FileManagerService connected");
                                FileManagerService.fileManagerService.copyUri(list, Uri.fromFile(
                                        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES)));
                                mPasteDialog = new Paste(getActivity());
                                mPasteDialog.show();
                            }

                            @Override
                            public void onServiceDisconnected(ComponentName name) {
                                if (log.isDebugEnabled())
                                    log.debug("onMenuItemClick: FileManagerService disconnected");
                            }
                        }, Context.BIND_AUTO_CREATE);
            } else {
                if (log.isDebugEnabled())
                    log.debug("onMenuItemClick: FileManagerService exists, download video and show paste dialog..");
                FileManagerService.fileManagerService.copyUri(list,
                        Uri.fromFile(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES)));
                mPasteDialog = new Paste(getActivity());
                mPasteDialog.show();
            }
        }

        return true;
    }

    public void startAsyncTasks() {
        if (log.isDebugEnabled())
            log.debug("startAsyncTasks with {}", mCurrentVideo.getFilePath());
        // do not execute file info task when torrent file
        String getLastPathSegment = FileUtils.getName(mCurrentVideo.getFileUri());
        if ((mCurrentVideo.getFileUri() != null &&
                getLastPathSegment != null &&
                !getLastPathSegment.endsWith("torrent")) ||
                mIsLaunchFromPlayer) {
            if (log.isDebugEnabled())
                log.debug("startAsyncTasks not a torrent or mIsLaunchFromPlayer starting VideoInfoTask for {}",
                        mCurrentVideo.getFilePath());
            if (mVideoInfoTask != null)
                mVideoInfoTask.cancel();
            mVideoInfoTask = new VideoInfoTask();
            mVideoInfoTask.execute(mCurrentVideo);
        } else {
            if (log.isDebugEnabled())
                log.debug("startAsyncTasks torrent and not mIsLaunchFromPlayer removing views {}",
                        mCurrentVideo.getFilePath());
            if (log.isDebugEnabled())
                log.debug("startAsyncTasks: hiding file info views for torrent file");
            mFileInfoAudioVideoContainer.setVisibility(View.GONE);
            mFileError.setVisibility(View.GONE);
            mFileInfoContainerLoading.setVisibility(View.GONE);
            if (log.isDebugEnabled())
                log.debug("startAsyncTasks: file info loading container visibility set to GONE");
        }
        if (mSubtitleFilesListerTask != null)
            mSubtitleFilesListerTask.cancel();
        mSubtitleFilesListerTask = new SubtitleFilesListerTask(getActivity());
        mSubtitleFilesListerTask.execute(mCurrentVideo);
    }

    @Override
    public void onScrollChanged(int scroll, boolean b, boolean b1) {
        updateHeaderBackground(scroll, true);

        // Smoothly scroll the hero section up with the content
        if (mApplicationBackdrop != null) {
            float translationY = Math.round(-Math.max(0, scroll) * 0.65f);
            mApplicationBackdrop.setTranslationY(translationY);
            if (mBackdropVignette != null) {
                mBackdropVignette.setTranslationY(translationY);
            }
            if (mHeroShimmerScan != null) {
                mHeroShimmerScan.setTranslationY(translationY);
            }
            // Smoothly fade out as it scrolls far up
            float alpha = Math.max(0f, 1.0f - (Math.max(0, scroll) / 850f));
            mApplicationBackdrop.setAlpha(alpha);
            if (mBackdropVignette != null) {
                // Vignette bottom MUST stay 100% opaque to permanently dissolve the poster
                // bottom seamlessly into the page
                mBackdropVignette.setAlpha(1.0f);
            }
            if (mHeroShimmerScan != null) {
                mHeroShimmerScan.setAlpha(alpha);
            }
        }
    }

    private void updateHeaderBackground(int scroll, boolean animate) {
        // belt and suspenders to be sure that mHeaderHeight is not null
        float coeff = 1;
        if (mHeaderHeight != 0)
            coeff = (float) scroll / (float) mHeaderHeight;
        else {
            if (log.isDebugEnabled())
                log.debug("updateHeaderBackground Warning mHeaderHeight is null!!! Generating stacktrace...",
                        new Exception());
            coeff = 1;
        }
        if (coeff > 1)
            coeff = 1;
        if (coeff < 0)
            coeff = 0;
        int alpha = (int) (coeff * 255);
        if (mTitleBar != null) {
            mTitleBar.setBackgroundColor(Color.TRANSPARENT);
            ViewCompat.setElevation(mTitleBar, 0);
        }
        if (!mIsLaunchFromPlayer && scroll >= (!mIsPortraitMode ? -mHeaderHeight : 0)
                + getResources().getDimension(R.dimen.video_info_poster_height)
                + getResources().getDimension(R.dimen.video_info_margin_half)) {
            mFABManager.showFAB(animate);
        } else if (!mIsLaunchFromPlayer) {
            mFABManager.hideFAB(animate);
        }

        if (!mIsPortraitMode) {
            Rect bounds = new Rect();
            mTitleBar.getDrawingRect(bounds);
            bounds.top = bounds.top - (bounds.bottom - bounds.top) / 2;
            Rect scrollBounds = new Rect(mScrollView.getScrollX(), mScrollView.getScrollY(),
                    mScrollView.getScrollX() + mScrollView.getWidth(),
                    mScrollView.getScrollY() + mScrollView.getHeight());

            if (Rect.intersects(scrollBounds, bounds) || scroll == 0) // when titlebar is displayed, hide secondary bar
            {
                if (mTitleBarContent.getAnimation() != null)
                    mTitleBarContent.getAnimation().cancel();
                ViewCompat.setElevation(mToolbarContainer, 0);
                mToolbarContainer.setBackgroundColor(ContextCompat.getColor(getContext(), R.color.transparent));
                mTitleBarContent.setAnimation(null);
                mTitleBarContent.setVisibility(View.GONE);
            } else if (mTitleBarContent.getVisibility() != View.VISIBLE) {
                mTitleBarContent.setVisibility(View.VISIBLE);
                if (mTitleBarContent.getAnimation() != mToolbarShowAnimation) {
                    if (mTitleBarContent.getAnimation() != null)
                        mTitleBarContent.getAnimation().cancel();
                    if (animate) {
                        mTitleBarContent.startAnimation(mToolbarShowAnimation);
                    } else
                        onAnimationEnd(mToolbarShowAnimation);
                }
            }
        }
    }

    @Override
    public void onAnimationEnd(Animation animation) {
        ViewCompat.setElevation(mToolbarContainer, 5);
        mToolbarContainer.setBackgroundColor(mColor); // elevation needs a background color
    }

    private void onSubtitleResult() {
        if (log.isDebugEnabled())
            log.debug("onSubtitleResult: get RESULT_OK from SubtitlesDownloaderActivity");
        if (mSubtitleFilesListerTask != null)
            mSubtitleFilesListerTask.cancel();
        mSubtitleListCache.remove(mCurrentVideo.getFilePath());
        mSubtitleFilesListerTask = new SubtitleFilesListerTask(getActivity());
        mSubtitleFilesListerTask.execute(mCurrentVideo);
    }

    private void onBackdropResult() {
        if (mFullScraperTagsTask != null)
            mFullScraperTagsTask.cancel();
        mFullScraperTagsTask = new FullScraperTagsTask(getActivity());
        mFullScraperTagsTask.execute(mCurrentVideo);
    }

    private void onPosterResult() {
        if (mFullScraperTagsTask != null)
            mFullScraperTagsTask.cancel();
        mFullScraperTagsTask = new FullScraperTagsTask(getActivity());
        mFullScraperTagsTask.execute(mCurrentVideo);
    }

    @Override
    public void startActivityWithResultListener(Intent intent) {
        if (log.isDebugEnabled())
            log.debug("startActivityWithResultListener");
        playLauncher.launch(intent);
    }

    // retrieve info on file such as codecs, etc
    private class VideoInfoTask {
        private final ExecutorService executor = Executors.newSingleThreadExecutor();
        private final Handler handler = new Handler(Looper.getMainLooper());
        private volatile boolean isCancelled = false;

        void execute(Video video) {
            mFileInfoAudioVideoContainer.setVisibility(View.GONE);
            mFileError.setVisibility(View.GONE);
            mFileInfoContainerLoading.setVisibility(View.VISIBLE);

            executor.execute(() -> {
                VideoMetadata result = null;
                try {
                    if (isCancelled || Thread.currentThread().isInterrupted())
                        return;
                    result = doWork(video);
                } catch (Exception e) {
                    log.error("VideoInfoTask failed", e);
                } finally {
                    executor.shutdown();
                }
                if (isCancelled)
                    return;
                final VideoMetadata finalResult = result;
                final Video targetVideo = video;
                handler.post(() -> {
                    if (isCancelled || !isAdded())
                        return;
                    if (log.isDebugEnabled())
                        log.debug("VideoInfoTask onPostExecute");
                    if (targetVideo != null)
                        targetVideo.setMetadata(finalResult);
                    if (mCurrentVideo != null && targetVideo != null && mCurrentVideo.getId() == targetVideo.getId()) {
                        setFileInfo(finalResult);
                    }
                });
            });
        }

        @SuppressWarnings("deprecation") // Bundle.get(key): headersBundle is an untyped String passthrough from
                                         // external app intent — instanceof guard used
        private VideoMetadata doWork(Video video) {
            if (mIsLaunchFromPlayer && mVideoMetadataFromPlayer != null
                    && mVideoMetadataFromPlayer.getVideoTrack() != null)
                return mVideoMetadataFromPlayer;
            String startingPath = video.getFilePath();
            if (log.isDebugEnabled())
                log.debug("VideoInfoTask doInBackground for {}", startingPath);
            if (mVideoMetadateCache.containsKey(startingPath)) {
                VideoMetadata cached = mVideoMetadateCache.get(startingPath);
                long currentSize = video != null ? video.getSize() : 0;
                long cachedSize = cached != null ? cached.getFileSize() : 0;
                // If file was replaced/re-uploaded (file size changed), invalidate cache &
                // re-extract fresh metadata
                if (cached != null && currentSize > 0 && cachedSize > 0 && currentSize != cachedSize) {
                    if (log.isDebugEnabled())
                        log.debug("VideoInfoTask: file size changed (cached={}, current={}), re-reading metadata",
                                cachedSize, currentSize);
                    mVideoMetadateCache.remove(startingPath);
                } else if (cached != null) {
                    if (log.isDebugEnabled())
                        log.debug("VideoInfoTask doInBackground, metadata retrieved from cache {}", startingPath);
                    return cached;
                }
            }
            // Pick up any HTTP headers forwarded from the external player intent (e.g.
            // Stremio/debrid)
            android.os.Bundle headersBundle = getActivity() != null
                    ? getActivity().getIntent().getBundleExtra("headers")
                    : null;
            java.util.Map<String, String> headers = null;
            if (headersBundle != null && !headersBundle.isEmpty()) {
                headers = new java.util.HashMap<>();
                for (String key : headersBundle.keySet()) {
                    Object val = headersBundle.get(key);
                    if (val instanceof String)
                        headers.put(key, (String) val);
                }
                if (log.isDebugEnabled())
                    log.debug("VideoInfoTask: using {} HTTP headers from intent", headers.size());
            } else {
                if (log.isDebugEnabled())
                    log.debug("VideoInfoTask: no HTTP headers in activity intent");
            }
            VideoMetadata videoMetaData = VideoInfoCommonClass.retrieveMetadata(video, getActivity(), headers);
            if (video != null && video.isIndexed()) {
                if (log.isDebugEnabled())
                    log.debug("VideoInfoTask doInBackground, saving {}", startingPath);
                videoMetaData.save(getActivity(), startingPath);
                if (log.isDebugEnabled())
                    log.debug("VideoInfoTask doInBackground, saved {}", startingPath);
            }
            mVideoMetadateCache.put(startingPath, videoMetaData);
            if (log.isDebugEnabled())
                log.debug("VideoInfoTask doInBackground, set MetaData {}", startingPath);
            video.setMetadata(videoMetaData);
            return videoMetaData;
        }

        void cancel() {
            isCancelled = true;
            executor.shutdownNow();
        }
    }

    private class SubtitleFilesListerTask {
        private final ExecutorService executor = Executors.newSingleThreadExecutor();
        private final Handler handler = new Handler(Looper.getMainLooper());
        private volatile boolean isCancelled = false;
        private final Activity mActivity;

        SubtitleFilesListerTask(Activity activity) {
            mActivity = activity;
        }

        void execute(Video video) {
            executor.execute(() -> {
                List<SubtitleManager.SubtitleFile> result = null;
                try {
                    if (isCancelled || Thread.currentThread().isInterrupted())
                        return;
                    if (mSubtitleListCache.containsKey(video.getFilePath())) {
                        result = mSubtitleListCache.get(video.getFilePath());
                    } else {
                        SubtitleManager lister = new SubtitleManager(mActivity, null);
                        if (log.isDebugEnabled())
                            log.debug("SubtitleFilesListerTask:doInBackground listLocalAndRemotesSubtitles");
                        result = lister.listLocalAndRemotesSubtitles(video.getFileUri(), true);
                        mSubtitleListCache.put(video.getFilePath(), result);
                    }
                } catch (Exception e) {
                    log.error("SubtitleFilesListerTask failed", e);
                } finally {
                    executor.shutdown();
                }
                if (isCancelled || result == null)
                    return;
                final List<SubtitleManager.SubtitleFile> finalResult = result;
                handler.post(() -> {
                    if (isCancelled)
                        return;
                    // Cache the subtitle files for this video to avoid re-enumeration on playback
                    // Only cache for local files - remote files (SMB, FTP, etc.) require local
                    // copying during playback
                    // Cache is invalidated when exiting this fragment
                    // See: https://github.com/nova-video-player/aos-AVP/issues/1605
                    if (FileUtils.isLocal(mCurrentVideo.getFileUri())) {
                        SubtitleManager.cacheSubtitleFiles(mCurrentVideo.getFileUri(), finalResult);
                        if (log.isDebugEnabled())
                            log.debug("SubtitleFilesListerTask: cached {} subtitles for local file {}",
                                    finalResult.size(), mCurrentVideo.getFileUri());
                    } else {
                        if (log.isDebugEnabled())
                            log.debug(
                                    "SubtitleFilesListerTask: skipping cache for remote file (requires local copy): {}",
                                    mCurrentVideo.getFileUri());
                    }
                    updateSubtitleInfo(mCurrentVideo.getMetadata(), finalResult);
                });
            });
        }

        void cancel() {
            isCancelled = true;
            executor.shutdownNow();
        }
    }

    @Override
    public void onViewStateRestored(@Nullable Bundle savedInstanceState) {
        if (log.isDebugEnabled())
            log.debug("onViewStateRestored");
        super.onViewStateRestored(savedInstanceState);
        // seems that at this point mHeaderHeight is null even if force measured via
        // updateHeaderHeight(), thus do not do it here
        // updateHeaderBackground(mScrollView.getCurrentScrollY(), false );
    }

    @Override
    public void onDetach() {
        if (log.isDebugEnabled())
            log.debug("onDetach");
        super.onDetach();
        if (mVideoInfoTask != null)
            mVideoInfoTask.cancel();
        if (mThumbnailTask != null)
            mThumbnailTask.cancel();
        if (mSubtitleFilesListerTask != null)
            mSubtitleFilesListerTask.cancel();
        if (mFullScraperTagsTask != null)
            mFullScraperTagsTask.cancel();
        removeNetworkListener();
    }

    @Override
    public Loader<Cursor> onCreateLoader(int id, Bundle args) {
        if (log.isDebugEnabled())
            log.debug("onCreateLoader for id={}", id);

        // If we don't have the video object
        if (mCurrentVideo == null) {
            if (log.isDebugEnabled())
                log.debug("onCreateLoader, current video object null, searching");
            if (mVideoIdFromPlayer != -1) {
                if (log.isDebugEnabled())
                    log.debug("onCreateLoader, mVideoIdFromPlayer!=-1, SingleVideoLoader on mVideoIdFromPlayer={}",
                            mVideoIdFromPlayer);
                return new SingleVideoLoader(getActivity(), mVideoIdFromPlayer).getV4CursorLoader(true, false);
            }
            if (mPath != null) {
                if (log.isDebugEnabled())
                    log.debug("onCreateLoader, mVideoIdFromPlayer==-1, SingleVideoLoader on mPath={}", mPath);
                return new SingleVideoLoader(getActivity(), mPath).getV4CursorLoader(true, false);
            }
        } else {
            if (mCurrentVideo.isIndexed()) {
                if (log.isDebugEnabled())
                    log.debug("onCreateLoader, dealing with non indexed video id {}", mCurrentVideo.getId());
                return new MultipleVideoLoader(getActivity(), mCurrentVideo.getId()).getV4CursorLoader(true, false);
            } else {
                if (log.isDebugEnabled())
                    log.debug("onCreateLoader, dealing with idexed video path {}", mCurrentVideo.getFilePath());
                return new MultipleVideoLoader(getActivity(), mCurrentVideo.getFilePath()).getV4CursorLoader(true,
                        false);
            }
        }
        return null;
    }

    private void updateSourceList() {
        if (mVideoBadgePresenter == null)
            mVideoBadgePresenter = new VideoBadgePresenter(getActivity());
        mVideoBadgePresenter.setSelectedBackgroundColor(mColor);
        if (log.isDebugEnabled())
            log.debug("updateSourceList, mCurrentVideo.getFileUri()={}", mCurrentVideo.getFileUri());
        mVideoBadgePresenter.setSelectedUri(mCurrentVideo.getFileUri());
        mSourceLayout.removeAllViews();
        if (mVideoList.size() > 1) {
            for (final Video video : mVideoList) {
                if (log.isDebugEnabled())
                    log.debug("updateSourceList, mVideoList.size()>1 video.getFilepath()={}", video.getFilePath());
                View view = mVideoBadgePresenter.getView(mSourceLayout, video, null);
                mVideoBadgePresenter.bindView(view, video, null, 0);
                mSourceLayout.addView(view);
                view.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View view) {
                        setSelectedSource(video);
                    }
                });
            }
        }
    }

    private void setSelectedSource(Video video) {
        if (log.isDebugEnabled())
            log.debug("setSelectedSource video.getFilepath()={}", video.getFilePath());
        setCurrentVideo(video);
        LoaderManager.getInstance(this).restartLoader(1, null, this);
    }

    @Override
    public void onLoadFinished(Loader loader, Cursor cursor) {
        Video oldVideoObject = mCurrentVideo;
        Video newVideo = null;
        List<Video> oldVideoList = new ArrayList<>(mVideoList);
        mVideoList.clear();

        // Getting an empty cursor here means that the video is not indexed
        if (cursor.getCount() < 1) {
            // we're changing from indexed case to non-indexed case (user probably unindexed
            // file some milliseconds ago)
            if (oldVideoObject != null) {
                if (log.isDebugEnabled())
                    log.debug("onLoadFinished: {}", ((oldVideoObject == null) ? "null" : oldVideoObject.getFilePath()));
                // building a new unindexed video object using the Uri and name we had in the
                // previous video object
                newVideo = new NonIndexedVideo(oldVideoObject.getStreamingUri(), oldVideoObject.getFileUri(),
                        oldVideoObject.getName(), oldVideoObject.getPosterUri());

                // If the video was indexed we did a query based on its ID.
                // It is not indexed anymore hence we need to change our query and have it based
                // on the path now
                // (else a new indexing would need to no cursor loader update callback)
                if (oldVideoObject.isIndexed()) {
                    LoaderManager.getInstance(this).restartLoader(1, null, this);
                }
            }
            // If we have no Video object (case it's launched from player with path only)
            else {
                newVideo = new NonIndexedVideo(mPath); // TODO corner case BUG: gte only cryptic name from url for
                                                       // non-indexed UPnP when Details are opened from player
                if (log.isDebugEnabled())
                    log.debug("onLoadFinished: {}", ((newVideo == null) ? "null" : newVideo.getFilePath()));
            }

            // TODO remove sources list
        } else {
            if (log.isDebugEnabled())
                log.debug("onLoadFinished: found {} videos", cursor.getCount());
            // Build video objects from the new cursor data

            cursor.moveToFirst();
            newVideo = null;
            VideoCursorMapper cursorMapper = new VideoCursorMapper();
            cursorMapper.bindColumns(cursor);
            do {

                Video video = (Video) cursorMapper.publicBind(cursor);
                if (log.isDebugEnabled())
                    log.debug("onLoadFinished: {}", ((video == null) ? "null" : video.getFilePath()));
                int onlineIdColumn = cursor.getColumnIndex(VideoStore.Video.VideoColumns.SCRAPER_ONLINE_ID);
                mOnlineId = onlineIdColumn >= 0 ? cursor.getLong(onlineIdColumn) : -1;
                if (log.isDebugEnabled())
                    log.debug("online id {}", mOnlineId);
                mVideoList.add(video);
                video.setMetadata(mVideoMetadateCache.get(video.getFilePath()));
                if (log.isDebugEnabled())
                    log.debug("found video : {}", video.getFileUri());
                if (!mSelectCurrentVideo) { // get most advanced video
                    if (video.getLastPlayed() > 0 && newVideo == null
                            || newVideo != null && video.getLastPlayed() > newVideo.getLastPlayed()) {
                        newVideo = video;
                    }
                } else if (oldVideoObject != null && video.getFileUri().equals(oldVideoObject.getFileUri())) {
                    newVideo = video;
                }
            } while (cursor.moveToNext());
            Collections.sort(mVideoList, new SortByFavoriteSources(oldVideoList));
            mSelectCurrentVideo = true;
            if (newVideo == null)
                newVideo = mVideoList.get(0);
        }
        // Keep the video decoder metadata if we already have it (we don't want to
        // compute it again, it can be long)
        VideoMetadata alreadyComputedVideoMetadata = null;
        if (newVideo.getFileUri() != null)
            alreadyComputedVideoMetadata = mVideoMetadateCache.get(newVideo.getFileUri().toString());
        // Keep the video decoder metadata if we already have it
        newVideo.setMetadata(alreadyComputedVideoMetadata); // may be null (fyi)
        if ((mCurrentVideo instanceof Episode || !mSeasonEpisodesMap.isEmpty()) && mSelectedEpisodeId > 0) {
            if (newVideo != null && newVideo.getId() != mSelectedEpisodeId) {
                if (log.isDebugEnabled())
                    log.debug("onLoadFinished: ignoring switch away from selected episode {}", mSelectedEpisodeId);
                return;
            }
        }
        if (log.isDebugEnabled())
            log.debug("onLoadFinished: setCurrentVideo {}", ((newVideo == null) ? "null" : newVideo.getFilePath()));
        setCurrentVideo(newVideo);

        updateSourceList();
    }

    private void updateWatchedStatus() {
        mWatchedStatus = false;
        if ((mVideoList == null || mVideoList.size() == 0)) {
            if (mCurrentVideo != null) {
                if (log.isDebugEnabled())
                    log.debug("updateWatchedStatus for mCurrentVideo={}", mCurrentVideo.getFilePath());
                mWatchedStatus = mCurrentVideo.isWatched();
            }
        } else {
            for (Video video : mVideoList) {
                mWatchedStatus = video.isWatched();
                if (log.isDebugEnabled())
                    log.debug("updateWatchedStatus for multiple videos, video={}", video.getFilePath());
                if (mWatchedStatus)
                    break;
            }
        }
        mWatchedView.setVisibility(mWatchedStatus ? View.VISIBLE : View.GONE);
    }

    @Override
    public void onLoaderReset(Loader loader) {
        if (log.isDebugEnabled())
            log.debug("onLoaderReset, do nothing?");
    }

    private class ThumbnailAsyncTask {
        private final ExecutorService executor = Executors.newSingleThreadExecutor();
        private final Handler handler = new Handler(Looper.getMainLooper());
        private volatile boolean isCancelled = false;

        void execute(Video video) {
            executor.execute(() -> {
                Pair<Bitmap, Video> result = null;
                try {
                    if (isCancelled || Thread.currentThread().isInterrupted())
                        return;
                    result = new Pair<>(getThumbnail(video, true), video);
                } catch (Exception e) {
                    log.error("ThumbnailAsyncTask failed", e);
                } finally {
                    executor.shutdown();
                }
                if (isCancelled || result == null)
                    return;
                final Pair<Bitmap, Video> finalResult = result;
                handler.post(() -> {
                    if (isCancelled)
                        return;
                    if (finalResult.second == mCurrentVideo) {
                        if (finalResult.first != null) {
                            mPosterImageView.setImageBitmap(finalResult.first);
                            mPosterImageView.setScaleType(ImageView.ScaleType.FIT_CENTER);
                        } else {
                            mPosterImageView.setImageDrawable(
                                    ContextCompat.getDrawable(getContext(), R.drawable.filetype_new_video_poster));
                            mPosterImageView.setScaleType(ImageView.ScaleType.FIT_CENTER);
                        }
                        setBackground();
                        updateSourceList();
                    }
                });
            });
        }

        void cancel() {
            isCancelled = true;
            executor.shutdownNow();
        }
    }

    private class FullScraperTagsTask {
        private final ExecutorService executor = Executors.newSingleThreadExecutor();
        private final Handler handler = new Handler(Looper.getMainLooper());
        private volatile boolean isCancelled = false;
        private final Activity mActivity;
        private List<ScraperTrailer> mTrailers;
        private Episode mNextEpisodeResult;
        private long mShowIdResult = -1;

        FullScraperTagsTask(Activity activity) {
            mActivity = activity;
        }

        private Activity getActivity() {
            return mActivity;
        }

        void execute(Video video) {
            mTags = null;

            executor.execute(() -> {
                BaseTags result = null;
                try {
                    if (isCancelled || Thread.currentThread().isInterrupted())
                        return;
                    result = video.getFullScraperTags(getActivity());
                    if (result instanceof EpisodeTags) {
                        // Match the TV details screen: look for the next episode in this show.
                        if (Looper.myLooper() == null)
                            Looper.prepare();
                        CursorLoader loader = new NextEpisodeLoader(getActivity(), (EpisodeTags) result);
                        Cursor cursor = loader.loadInBackground();
                        if (cursor != null) {
                            if (cursor.moveToFirst()) {
                                mNextEpisodeResult = (Episode) new CompatibleCursorMapperConverter(
                                        new VideoCursorMapper()).convert(cursor);
                            }
                            cursor.close();
                        }
                        // Match the TV details screen: allow navigating to the show's season list.
                        mShowIdResult = ((EpisodeTags) result).getShowId();
                    }
                    if (result != null && !isCancelled)
                        mTrailers = result.getAllTrailersInDb(getActivity());
                    else
                        mTrailers = null;
                } catch (Exception e) {
                    log.error("FullScraperTagsTask failed", e);
                } finally {
                    executor.shutdown();
                }
                if (isCancelled)
                    return;
                final BaseTags finalTags = result;
                final List<ScraperTrailer> finalTrailers = mTrailers;
                handler.post(() -> {
                    if (isCancelled || !isAdded() || isDetached())
                        return;
                    mTags = finalTags;
                    if (mTvSeasonTitle != null && isMiniseriesShow()) {
                        mTvSeasonTitle.setText("Miniseries");
                        if (mIvSeasonDropdownArrow != null) {
                            mIvSeasonDropdownArrow.setVisibility(View.GONE);
                        }
                    }
                    mNextEpisode = mNextEpisodeResult;
                    mNextEpisodeButton.setVisibility(mNextEpisode != null ? View.VISIBLE : View.GONE);
                    mShowId = mShowIdResult;
                    if (mShowId > 0 && mSeasonEpisodesMap.isEmpty()) {
                        loadShowEpisodes(mShowId, mCurrentVideo != null ? mCurrentVideo.getId() : -1);
                    }
                    android.util.Log.e("LUCENT_COLL",
                            "finalTags: " + finalTags + ", isMovieTags=" + (finalTags instanceof MovieTags));
                    if (finalTags instanceof MovieTags) {
                        int collId = ((MovieTags) finalTags).getCollectionId();
                        android.util.Log.e("LUCENT_COLL",
                                "MovieTags collId=" + collId + ", name=" + ((MovieTags) finalTags).getCollectionName());
                        if (collId > 0) {
                            boolean collChanged = (mCollectionId != collId);
                            mCollectionId = collId;
                            String collName = ((MovieTags) finalTags).getCollectionName();
                            if (collName != null && !collName.isEmpty() && (mCollectionTitle == null || collChanged)) {
                                mCollectionTitle = collName;
                            }
                            if (mCollectionMoviesList.isEmpty() || collChanged) {
                                loadCollectionMovies(collId, mCurrentVideo != null ? mCurrentVideo.getId() : -1);
                            }
                        } else if (!mIsCollection) {
                            if (mLucentCollectionMoviesSection != null) {
                                mLucentCollectionMoviesSection.setVisibility(View.GONE);
                            }
                        }
                    }
                    mListEpisodesButton.setVisibility(mShowId >= 0 ? View.VISIBLE : View.GONE);
                    if (mNavActionButtonsContainer != null && !mIsLaunchFromPlayer) {
                        mNavActionButtonsContainer
                                .setVisibility((mNextEpisode != null || mShowId >= 0) ? View.VISIBLE : View.GONE);
                    }
                    if (finalTags != null) {
                        // Plot & Genres
                        final String plot = finalTags.getPlot();
                        if (!mIsLaunchFromPlayer) {
                            boolean isTablet = (getResources().getConfiguration().smallestScreenWidthDp >= 600);
                            boolean isMobilePortrait = mIsPortraitMode && !isTablet;
                            boolean isMovieTag = (finalTags instanceof MovieTags);
                            long onlineIdToUse = isMovieTag
                                    ? (finalTags.getOnlineId() > 0 ? finalTags.getOnlineId() : mOnlineId)
                                    : (mOnlineId > 0 ? mOnlineId : finalTags.getOnlineId());
                            String artType = isMovieTag ? "movie" : "tv";

                            ScraperImage heroImage = null;
                            if (isMobilePortrait) {
                                // Mobile portrait: check persistent artwork cache first for instant 0ms
                                // textless poster
                                String cachedHero = LucentArtworkCache.getHeroUrl(getActivity(), artType, onlineIdToUse,
                                        true);
                                int cachedColor = LucentArtworkCache.getThemeColor(getActivity(), artType,
                                        onlineIdToUse);
                                if (cachedColor != 0) {
                                    applyPageThemeColor(cachedColor);
                                }
                                if (cachedHero != null) {
                                    if (mHeroShimmerScan != null)
                                        mHeroShimmerScan.stopScan();
                                    mHeroPicassoTarget = new com.squareup.picasso.Target() {
                                        @Override
                                        public void onBitmapLoaded(Bitmap bitmap, Picasso.LoadedFrom from) {
                                            if (mHeroShimmerScan != null)
                                                mHeroShimmerScan.stopScan();
                                            if (mApplicationBackdrop != null && bitmap != null
                                                    && !bitmap.isRecycled()) {
                                                mApplicationBackdrop.setImageBitmap(bitmap);
                                                mApplicationBackdrop.setAlpha(1.0f);
                                                boolean isDark = ThemeManager
                                                        .getInstance(
                                                                getActivity() != null ? getActivity() : getContext())
                                                        .isBlackTheme();
                                                int dominantColor = BackdropColorExtractor.extractDominantColor(bitmap,
                                                        isDark);
                                                applyPageThemeColor(dominantColor);
                                                LucentArtworkCache.setThemeColor(getActivity(), artType, onlineIdToUse,
                                                        dominantColor);
                                            }
                                        }

                                        @Override
                                        public void onBitmapFailed(Exception e, Drawable errorDrawable) {
                                            if (mHeroShimmerScan != null)
                                                mHeroShimmerScan.stopScan();
                                        }

                                        @Override
                                        public void onPrepareLoad(Drawable placeHolderDrawable) {
                                        }
                                    };
                                    Picasso.get().load(cachedHero).into(mHeroPicassoTarget);
                                } else {
                                    // NEVER show default scraped poster with title text!
                                    // Clear backdrop to keep clean until loadMovieLogo() fetches the textless
                                    // poster
                                    mApplicationBackdrop.setImageDrawable(null);
                                    if (mHeroShimmerScan != null)
                                        mHeroShimmerScan.startScan();
                                }
                            } else {
                                // Big screen (tablet or landscape): check cached backdrop first
                                String cachedHero = LucentArtworkCache.getHeroUrl(getActivity(), artType, onlineIdToUse,
                                        false);
                                int cachedColor = LucentArtworkCache.getThemeColor(getActivity(), artType,
                                        onlineIdToUse);
                                if (cachedColor != 0) {
                                    applyPageThemeColor(cachedColor);
                                }
                                if (cachedHero != null) {
                                    if (mHeroShimmerScan != null)
                                        mHeroShimmerScan.stopScan();
                                    mHeroPicassoTarget = new com.squareup.picasso.Target() {

        @Override
        public void onBitmapLoaded(Bitmap bitmap, Picasso.LoadedFrom from) {
            if (mHeroShimmerScan != null)
                mHeroShimmerScan.stopScan();
            if (mApplicationBackdrop != null && bitmap != null
                    && !bitmap.isRecycled()) {
                mApplicationBackdrop.setImageBitmap(bitmap);
                mApplicationBackdrop.setAlpha(1.0f);
                boolean isDark = ThemeManager
                        .getInstance(
                                getActivity() != null ? getActivity() : getContext())
                        .isBlackTheme();
                int dominantColor = BackdropColorExtractor.extractDominantColor(bitmap,
                        isDark);
                applyPageThemeColor(dominantColor);
                LucentArtworkCache.setThemeColor(getActivity(), artType, onlineIdToUse,
                        dominantColor);
            }
        }

        @Override
        public void onBitmapFailed(Exception e, Drawable errorDrawable) {
            if (mHeroShimmerScan != null)
                mHeroShimmerScan.stopScan();
        }

        @Override
        public void onPrepareLoad(Drawable placeHolderDrawable) {
        }
    };Picasso.get().load(cachedHero).into(mHeroPicassoTarget);}else{

    List<ScraperImage> backdrops = finalTags.getBackdrops();if((backdrops==null||backdrops.isEmpty())&&

    getActivity() != null) {
                                        backdrops = finalTags.getAllBackdropsInDb(getActivity());
                                    }
                                    if ((backdrops == null || backdrops.isEmpty())
                                            && finalTags instanceof EpisodeTags) {
                                        ShowTags showTags = ((EpisodeTags) finalTags).getShowTags();
                                        if (showTags != null) {
                                            backdrops = showTags.getBackdrops();
                                            if ((backdrops == null || backdrops.isEmpty()) && getActivity() != null) {
                                                backdrops = showTags.getAllBackdropsInDb(getActivity());
                                            }
                                        }
                                    }
                                    if (backdrops != null && !backdrops.isEmpty()) {
                                        for (ScraperImage b : backdrops) {
                                            String lang = b.getLanguage();
                                            if (lang == null || lang.isEmpty() || "null".equalsIgnoreCase(lang)
                                                    || "xx".equalsIgnoreCase(lang) || "zxx".equalsIgnoreCase(lang)
                                                    || "none".equalsIgnoreCase(lang)) {
                                                heroImage = b;
                                                break;
                                            }
                                        }
                                    }
                                    if (heroImage == null) {
                                        heroImage = finalTags.getDefaultBackdrop();
                                    }
                                    if (heroImage != null) {
                                        String newHeroUrl = heroImage.getLargeUrl();
                                        if (newHeroUrl == null || !newHeroUrl.equals(mCurrentBackdropUrl)) {
                                            mBackgroundSetter.set(mApplicationBackdrop, mBackgroundLoader, heroImage);
                                            mCurrentBackdropUrl = newHeroUrl;
                                        }
                                    }
                                }}}

    String genres = null;if(finalTags instanceof VideoTags){mIsVideoMovie=null;genres=((VideoTags)finalTags).getGenresFormatted(getActivity());
                        }if((genres==null||genres.isEmpty())&&finalTags instanceof EpisodeTags)

    {
        ShowTags showTags = ((EpisodeTags) finalTags).getShowTags();
        if (showTags != null) {
            genres = showTags.getGenresFormatted();
        }
    }if((genres==null||genres.isEmpty())&&mShowId>0&&

    getActivity() != null) {
                            try (Cursor gc = getActivity().getContentResolver().query(
                                    ContentUris.withAppendedId(ScraperStore.Show.URI.ID, mShowId),
                                    new String[] { ScraperStore.Show.GERNES_FORMATTED },
                                    null, null, null)) {
                                if (gc != null && gc.moveToFirst()) {
                                    genres = gc.getString(0);
                                }
                            } catch (Exception ignored) {
                            }
                        }
                        boolean isMovie = (finalTags instanceof MovieTags);
                        if ((genres == null || genres.isEmpty()) && isMovie && getActivity() != null) {
                            long movId = ((MovieTags) finalTags).getId();
                            if (movId > 0) {
                                try (Cursor mc = getActivity().getContentResolver().query(
                                        ContentUris.withAppendedId(ScraperStore.Movie.URI.ID, movId),
                                        new String[] { ScraperStore.Movie.GERNES_FORMATTED },
                                        null, null, null)) {
                                    if (mc != null && mc.moveToFirst()) {
                                        genres = mc.getString(0);
                                    }
                                } catch (Exception ignored) {
                                }
                            }
                        }
                        long onlineIdVal = finalTags != null ? finalTags.getOnlineId() : -1L;
                        if ((genres == null || genres.isEmpty()) && onlineIdVal > 0 && getActivity() != null) {
                            genres = LucentArtworkCache.getGenres(getActivity(), isMovie ? "movie" : "tv", onlineIdVal);
                        }
                        setTextOrHideContainer(mPlotTextView, plot, mPlotTextView);
                        setTextOrHideContainer(mGenreTextView, genres, mGenreTextView);
                        // Cast - use spannable formatting with reduced alpha for character names
                        int castTextColor = mCastTextView.getCurrentTextColor();
                        CharSequence cast = finalTags.getSpannableActorsFormatted(castTextColor);
                        // If cast is null and this is an episode, get the cast of the Show
                        String studio = null;
                        if (cast == null & finalTags instanceof EpisodeTags) {
                            ShowTags showTags = ((EpisodeTags) finalTags).getShowTags();
                            cast = showTags != null ? showTags.getSpannableActorsFormatted(castTextColor) : null;
                        }
                        setTextOrHideContainer(mCastTextView, cast, mCastTextView, mCastTextViewTitle);
                        setTextOrHideContainer(mScrapDirector, finalTags.getDirectorsFormatted(), mScrapDirector,
                                mScrapDirectorTitle);
                        setTextOrHideContainer(mScrapWriter, finalTags.getWritersFormatted(), mScrapWriter,
                                mScrapWriterTitle);
                        String date = null;
                        if (finalTags instanceof EpisodeTags) {
                            mIsVideoMovie = false;
                            mTVDBIcon.setVisibility(View.GONE);
                            if (((EpisodeTags) finalTags).getAired() != null
                                    && ((EpisodeTags) finalTags).getAired().getTime() > 0) {
                                // Display the aired date of the current episode formatted as "12 Jun 2021"
                                date = formatReleaseDate(((EpisodeTags) finalTags).getAired(), 0);
                            } else if (((EpisodeTags) finalTags).getShowTags() != null
                                    && ((EpisodeTags) finalTags).getShowTags().getPremiered() != null
                                    && ((EpisodeTags) finalTags).getShowTags().getPremiered().getTime() > 0) {
                                // Aired date not available => try premiered date
                                date = formatReleaseDate(((EpisodeTags) finalTags).getShowTags().getPremiered(), 0);
                            }
                            if (((EpisodeTags) finalTags).getShowTags() != null)
                                studio = ((EpisodeTags) finalTags).getShowTags().getStudiosFormatted();
                            mTMDBIcon.setVisibility(mOnlineId >= 0 ? View.VISIBLE : View.GONE);
                            mTMDBId = mOnlineId;
                            if (log.isDebugEnabled())
                                log.debug("FullScraperTagsTask:onPostExecute: mTMDBId={}", mTMDBId);
                        } else if (finalTags instanceof MovieTags) {
                            mIsVideoMovie = true;
                            mTVDBIcon.setVisibility(View.GONE);
                            mTMDBIcon.setVisibility(finalTags.getOnlineId() >= 0 ? View.VISIBLE : View.GONE);
                            mTMDBId = finalTags.getOnlineId();
                            String relDate = ((MovieTags) finalTags).getReleaseDate();
                            if ((relDate == null || relDate.trim().isEmpty()) && getActivity() != null) {
                                long movId = ((MovieTags) finalTags).getId();
                                if (movId > 0) {
                                    try (Cursor rc = getActivity().getContentResolver().query(
                                            ContentUris.withAppendedId(ScraperStore.Movie.URI.ID, movId),
                                            new String[] { ScraperStore.Movie.RELEASE_DATE },
                                            null, null, null)) {
                                        if (rc != null && rc.moveToFirst()) {
                                            relDate = rc.getString(0);
                                        }
                                    } catch (Exception ignored) {
                                    }
                                }
                            }
                            String formattedMovieDate = formatReleaseDate(relDate, ((MovieTags) finalTags).getYear());
                            date = (!formattedMovieDate.isEmpty()) ? formattedMovieDate
                                    : (((MovieTags) finalTags).getYear() + "");
                            studio = ((MovieTags) finalTags).getStudiosFormatted();
                            if (log.isDebugEnabled())
                                log.debug("FullScraperTagsTask:onPostExecute: mTMDBId={}", mTMDBId);
                        }
                        // set content rating
                        if (finalTags.getContentRating() == null || finalTags.getContentRating().isEmpty()) {
                            mScrapContentRating.setVisibility(View.GONE);
                            mScrapContentRatingContainer.setVisibility(View.GONE);
                        } else {
                            setTextOrHideContainer(mScrapContentRating, finalTags.getContentRating());
                        }
                        long onlineIdToUse = mTMDBId > 0 ? mTMDBId : (finalTags != null ? finalTags.getOnlineId() : -1);
                        boolean isMovieTag = (finalTags instanceof MovieTags);
                        if (!isMovieTag) {
                            if (finalTags instanceof EpisodeTags && ((EpisodeTags) finalTags).getShowTags() != null) {
                                long sOnlineId = ((EpisodeTags) finalTags).getShowTags().getOnlineId();
                                if (sOnlineId > 0)
                                    onlineIdToUse = sOnlineId;
                            }
                            if (onlineIdToUse <= 0 && mOnlineId > 0) {
                                onlineIdToUse = mOnlineId;
                            }
                            if (onlineIdToUse <= 0 && mCurrentVideo instanceof Episode) {
                                onlineIdToUse = ((Episode) mCurrentVideo).getOnlineId();
                            }
                        }
                        mIMDBId = finalTags.getImdbId();
                        if ((mIMDBId == null || mIMDBId.isEmpty()) && !isMovieTag && finalTags instanceof EpisodeTags) {
                            EpisodeTags et = (EpisodeTags) finalTags;
                            if (et.getShowTags() != null && et.getShowTags().getImdbId() != null) {
                                mIMDBId = et.getShowTags().getImdbId();
                            }
                        }
                        if ((mIMDBId == null || mIMDBId.isEmpty()) && onlineIdToUse > 0 && getActivity() != null) {
                            mIMDBId = LucentArtworkCache.getImdbId(getActivity(), isMovieTag ? "movie" : "tv",
                                    onlineIdToUse);
                        }
                        if (mIMDBId != null && !mIMDBId.isEmpty() && getActivity() != null) {
                            LucentArtworkCache.setImdbId(getActivity(), isMovieTag ? "movie" : "tv", onlineIdToUse,
                                    mIMDBId);
                        }
                        if (mIMDBId == null || mIMDBId.isEmpty())
                            mIMDBIcon.setVisibility(View.GONE);
                        setTextOrHideContainer(mScrapStudio, studio, mScrapStudioContainer);
                        setTextOrHideContainer(mScrapYear, date, mScrapYear);
                        setTextOrHideContainer(mScrapDuration, MediaUtils.formatTime(mCurrentVideo.getDurationMs()),
                                mScrapDuration);
                        setTextOrHideContainer(mScrapRating, String.valueOf(finalTags.getRating()), mScrapRating);
                        if (finalTags.getRating() == 0)
                            mScrapRating.setVisibility(View.GONE);

                        if (finalTags instanceof MovieTags) {
                            mOriginalLanguage = ((MovieTags) finalTags).getOriginalLanguage();
                        } else if (finalTags instanceof EpisodeTags
                                && ((EpisodeTags) finalTags).getShowTags() != null) {
                            mOriginalLanguage = ((EpisodeTags) finalTags).getShowTags().getOriginalLanguage();
                        }
                        if (mOriginalLanguage != null && !mOriginalLanguage.isEmpty()
                                && mInfuseAudioLanguagesContainer != null
                                && mInfuseAudioLanguagesContainer.getChildCount() > 0) {
                            List<String> existingLangs = new ArrayList<>();
                            for (int i = 0; i < mInfuseAudioLanguagesContainer.getChildCount(); i++) {
                                View child = mInfuseAudioLanguagesContainer.getChildAt(i);
                                if (child instanceof TextView) {
                                    existingLangs.add(((TextView) child).getText().toString());
                                }
                            }
                            if (!existingLangs.isEmpty()) {
                                renderAudioLanguagePills(existingLangs);
                            }
                        }

                        String heroFallbackTitle = "";
                        if (isMovieTag) {
                            heroFallbackTitle = (mCurrentVideo != null) ? mCurrentVideo.getName() : "";
                        } else {
                            if (finalTags instanceof EpisodeTags && ((EpisodeTags) finalTags).getShowTags() != null) {
                                heroFallbackTitle = ((EpisodeTags) finalTags).getShowTags().getTitle();
                            } else if (mCurrentVideo instanceof Episode) {
                                heroFallbackTitle = ((Episode) mCurrentVideo).getShowName();
                            }
                            if (heroFallbackTitle == null || heroFallbackTitle.isEmpty()) {
                                if (mShowId > 0 && getActivity() != null) {
                                    try (Cursor sc = getActivity().getContentResolver().query(
                                            ContentUris.withAppendedId(ScraperStore.Show.URI.ID, mShowId),
                                            new String[] { ScraperStore.Show.NAME }, null, null, null)) {
                                        if (sc != null && sc.moveToFirst()) {
                                            String sTitle = sc.getString(0);
                                            if (sTitle != null && !sTitle.trim().isEmpty())
                                                heroFallbackTitle = sTitle.trim();
                                        }
                                    } catch (Throwable ignored) {
                                    }
                                }
                            }
                            if (heroFallbackTitle == null)
                                heroFallbackTitle = "";
                        }

                        // Populate Infuse Header components in exact sequence:
                        // duration -> year -> classified rating -> resolution -> genre
                        float initialRating = 0f;
                        if (!isMovieTag && finalTags instanceof EpisodeTags
                                && ((EpisodeTags) finalTags).getShowTags() != null) {
                            initialRating = ((EpisodeTags) finalTags).getShowTags().getRating();
                        } else if (finalTags != null) {
                            initialRating = finalTags.getRating();
                        }
                        if (initialRating <= 0 && onlineIdToUse > 0 && getActivity() != null) {
                            initialRating = LucentArtworkCache.getTmdbRating(getActivity(), isMovieTag ? "movie" : "tv",
                                    onlineIdToUse);
                        }
                        loadMovieLogo(onlineIdToUse, isMovieTag, heroFallbackTitle,
                                mIMDBId, date, initialRating, finalTags.getActors(), finalTags.getDirectors());

                        if (mInfuseEpisodeName != null) {
                            if (isMovieTag) {
                                mInfuseEpisodeName.setVisibility(View.GONE);
                            } else if (mCurrentVideo instanceof Episode) {
                                mInfuseEpisodeName.setText(formatEpisodeTitle((Episode) mCurrentVideo));
                                mInfuseEpisodeName.setVisibility(View.VISIBLE);
                            }
                        }

                        // 1. Duration (e.g. 2 hr 25 min) - Movies show movie duration; Series shows sum
                        // of all episodes across all seasons
                        if (mInfuseMetaDuration != null) {
                            if (isMovieTag) {
                                long durMs = mCurrentVideo != null ? mCurrentVideo.getDurationMs() : 0;
                                String durStr = formatDurationHrMin(durMs);
                                if (!durStr.isEmpty()) {
                                    mInfuseMetaDuration.setText(durStr);
                                    mInfuseMetaDuration.setVisibility(View.VISIBLE);
                                } else {
                                    mInfuseMetaDuration.setVisibility(View.GONE);
                                }
                            } else {
                                updateSeriesTotalDuration(onlineIdToUse);
                            }
                        }

                        // 2. Year / Full Release Date / Series Air Range
                        if (mInfuseMetaDate != null) {
                            String displayDate;
                            if (isMovieTag) {
                                displayDate = formatFullReleaseDate(date, ((MovieTags) finalTags).getYear());
                            } else {
                                long sOnlineId = onlineIdToUse;
                                int sStartYear = 0;
                                if (finalTags instanceof EpisodeTags
                                        && ((EpisodeTags) finalTags).getShowTags() != null) {
                                    ShowTags st = ((EpisodeTags) finalTags).getShowTags();
                                    if (st.getPremiered() != null) {
                                        java.util.Calendar cal = java.util.Calendar.getInstance();
                                        cal.setTime(st.getPremiered());
                                        sStartYear = cal.get(java.util.Calendar.YEAR);
                                    }
                                }
                                displayDate = LucentArtworkCache.getSeriesYearRange(getActivity(), sOnlineId,
                                        sStartYear);
                                if (displayDate == null || displayDate.isEmpty()) {
                                    displayDate = formatYear(date, sStartYear);
                                }
                                if (sOnlineId > 0 && getActivity() != null) {
                                    final long fetchShowId = sOnlineId;
                                    final int fallbackYr = sStartYear;
                                    final Context fCtx = getActivity().getApplicationContext();
                                    android.os.AsyncTask.execute(() -> {
                                        try {
                                            String tmdbKey = com.archos.mediacenter.video.sync.TmdbCatalogClient
                                                    .getTmdbApiKey(fCtx);
                                            if (tmdbKey == null || tmdbKey.isEmpty())
                                                return;
                                            java.util.Map<String, Object> doc = com.archos.mediacenter.video.sync.TmdbCatalogClient
                                                    .fetchShowCatalogDoc(fetchShowId, tmdbKey);
                                            if (doc != null && getActivity() != null) {
                                                Object fAirObj = doc.get("releaseDate");
                                                if (fAirObj == null)
                                                    fAirObj = doc.get("first_air_date");
                                                String fAir = fAirObj != null ? String.valueOf(fAirObj) : null;

                                                Object lAirObj = doc.get("lastAirDate");
                                                if (lAirObj == null)
                                                    lAirObj = doc.get("last_air_date");
                                                String lAir = lAirObj != null ? String.valueOf(lAirObj) : null;

                                                Object statObj = doc.get("status");
                                                String stat = statObj != null ? String.valueOf(statObj) : null;

                                                Object origLangObj = doc.get("originalLanguage");
                                                if (origLangObj == null)
                                                    origLangObj = doc.get("original_language");
                                                String fetchedOrigLang = origLangObj != null ? String.valueOf(origLangObj) : null;

                                                LucentArtworkCache.setSeriesAirDates(fCtx, fetchShowId, fAir, lAir,
                                                        stat);
                                                updateSeasonNamesFromObject(doc.get("seasons"));
                                                String updatedRange = LucentArtworkCache.formatSeriesYearRange(fAir,
                                                        lAir, stat, fallbackYr);
                                                getActivity().runOnUiThread(() -> {
                                                    if (updatedRange != null && !updatedRange.isEmpty() && mInfuseMetaDate != null) {
                                                        mInfuseMetaDate.setText(updatedRange);
                                                        mInfuseMetaDate.setVisibility(View.VISIBLE);
                                                    }
                                                    refreshCurrentSeasonTitle();
                                                    if (fetchedOrigLang != null && !fetchedOrigLang.isEmpty()
                                                            && !"und".equalsIgnoreCase(fetchedOrigLang)
                                                            && (mOriginalLanguage == null || mOriginalLanguage.isEmpty()
                                                                    || "und".equalsIgnoreCase(mOriginalLanguage))) {
                                                        applyFetchedOriginalLanguage(fetchedOrigLang);
                                                    }
                                                });
                                            }
                                        } catch (Throwable ignored) {
                                        }
                                    });
                                }
                            }
                            if (displayDate != null && !displayDate.isEmpty()) {
                                mInfuseMetaDate.setText(displayDate);
                                mInfuseMetaDate.setVisibility(View.VISIBLE);
                            } else {
                                mInfuseMetaDate.setVisibility(View.GONE);
                            }
                        }

                        // 3. Classified Rating (e.g. PG-13, U/A 16+)
                        String contentRating = finalTags.getContentRating();
                        if (contentRating == null || contentRating.trim().isEmpty()
                                || "NR".equalsIgnoreCase(contentRating.trim())) {
                            String cachedCert = LucentArtworkCache.getContentRating(getActivity(),
                                    isMovieTag ? "movie" : "tv", onlineIdToUse);
                            if (cachedCert != null && !cachedCert.isEmpty()) {
                                contentRating = cachedCert;
                            }
                        }
                        if (mInfuseMetaAge != null) {
                            if (contentRating != null && !contentRating.trim().isEmpty()) {
                                mInfuseMetaAge.setText(contentRating.trim());
                                mInfuseMetaAge.setVisibility(View.VISIBLE);
                            } else {
                                mInfuseMetaAge.setVisibility(View.GONE);
                            }
                        }

                        // 4. Resolution (e.g. 1080p, 4K)
                        if (mInfuseMetaResolution != null) {
                            String resStr = getResolutionString(null);
                            mInfuseMetaResolution.setText(resStr);
                            mInfuseMetaResolution.setVisibility(resStr.isEmpty() ? View.GONE : View.VISIBLE);
                        }

                        // 5. Genre (e.g. Adventure, Fantasy - with single-line ellipsis if long)
                        if (mInfuseMetaGenre != null) {
                            if (genres != null && !genres.isEmpty()) {
                                mInfuseMetaGenre.setText(genres);
                                mInfuseMetaGenre.setSingleLine(true);
                                mInfuseMetaGenre.setEllipsize(TextUtils.TruncateAt.END);
                                mInfuseMetaGenre.setVisibility(View.VISIBLE);
                                String artTypeGenre = (finalTags instanceof MovieTags) ? "movie" : "tv";
                                long idToUseGenre = (finalTags != null && finalTags.getOnlineId() > 0)
                                        ? finalTags.getOnlineId()
                                        : mOnlineId;
                                LucentArtworkCache.setGenres(getActivity(), artTypeGenre, idToUseGenre, genres);
                            } else {
                                mInfuseMetaGenre.setVisibility(View.GONE);
                            }
                        }

                        // Play Button
                        updateInfusePlayButton(mCurrentVideo);

                        // Synopsis / Details
                        if (mInfuseSynopsis != null) {
                            mInfuseSynopsis.setText(plot != null ? plot : "");
                            mInfuseSynopsis.setVisibility(plot != null && !plot.isEmpty() ? View.VISIBLE : View.GONE);
                            mInfuseSynopsis.setMaxLines(2);
                            mInfuseSynopsis.setEllipsize(TextUtils.TruncateAt.END);
                            mIsSynopsisExpanded = false;
                        }

                        // Critic Ratings (Instant local / cached update)
                        LucentArtworkCache.CriticRatings initialRatings = null;
                        int relYear = mCurrentVideo instanceof com.archos.mediacenter.video.browser.adapters.object.Movie
                                ? ((com.archos.mediacenter.video.browser.adapters.object.Movie) mCurrentVideo)
                                        .getYear()
                                : 0;
                        if (getActivity() != null && ((mIMDBId != null && !mIMDBId.isEmpty()) || mOnlineId > 0)) {
                            initialRatings = LucentArtworkCache.getRatings(getActivity(), mOnlineId, mIMDBId, relYear);
                            if (initialRatings == null) {
                                initialRatings = LucentArtworkCache.getStaleRatings(getActivity(), mOnlineId, mIMDBId);
                            }
                        }
                        mSeriesCriticRatings = initialRatings;
                        updateCriticRatings(initialRatings, finalTags.getRating());

                        // Genre Pills
                        populateGenrePills(genres);

                        // Cast & Crew (Instant cached population from LucentArtworkCache or DB tags)
                        String castType = isMovieTag ? "movie" : "tv";
                        List<String[]> cachedCast = LucentArtworkCache.getCast(getActivity(), castType, onlineIdToUse);
                        if (cachedCast != null && !cachedCast.isEmpty()) {
                            List<CastMember> cmList = new ArrayList<>();
                            for (String[] c : cachedCast) {
                                cmList.add(new CastMember(c[0], c[1], c[2]));
                            }
                            mSeriesCastMembers = cmList;
                            if (!(mCurrentVideo instanceof Episode)) {
                                populateCastAndCrew(cmList, null, null);
                            }
                        } else {
                            if (!(mCurrentVideo instanceof Episode)) {
                                populateCastAndCrew(null, finalTags.getActors(), finalTags.getDirectors());
                            }
                        }
                        if ((plot == null || plot.isEmpty()) && (studio == null || studio.isEmpty())
                                && (date == null || date.isEmpty()) && mCurrentVideo.getDurationMs() == 0
                                && finalTags.getRating() == 0 && (genres == null || genres.isEmpty()))
                            mScraperPlotContainer.setVisibility(View.GONE);
                        mScrapTrailers = (LinearLayout) mScraperContainer.findViewById(R.id.trailer_layout);
                        mScrapTrailers.removeAllViews();
                        if (finalTrailers != null && !finalTrailers.isEmpty()) {
                            mScrapTrailersContainer.setVisibility(View.VISIBLE);
                            for (final ScraperTrailer trailer : finalTrailers) {
                                Button button = new Button(getContext());
                                button.setOnClickListener(new View.OnClickListener() {
                                    @Override
                                    public void onClick(View view) {
                                        // Breaks AndroidTV acceptance but required to open link in app instead of
                                        // browser
                                        Intent browserIntent = new Intent(Intent.ACTION_VIEW, trailer.getUrl());
                                        startActivity(browserIntent);
                                        // WebUtils.openWebLink(getActivity(), trailer.getUrl().toString());
                                    }
                                });
                                button.setText(trailer.mName);
                                int iconRes = TrailerServiceIconFactory.getIconForService(trailer.mSite);
                                if (iconRes > 0 && getContext() != null) {
                                    Drawable img = ContextCompat.getDrawable(getContext(), iconRes);
                                    if (img != null) {
                                        img.setBounds(0, 0, 60, 60);
                                        button.setCompoundDrawablePadding(10);
                                        button.setCompoundDrawables(img, null, null, null);
                                    }
                                }
                                button.setLayoutParams(
                                        new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT,
                                                LinearLayout.LayoutParams.WRAP_CONTENT));
                                button.setBackgroundResource(R.drawable.transparent_ripple);
                                button.setTextAlignment(View.TEXT_ALIGNMENT_TEXT_START);
                                mScrapTrailers.addView(button);
                            }
                        } else {
                            mScrapTrailersContainer.setVisibility(View.GONE);
                        }
                    }else

    { // tag is null
        mScrapContentRating.setVisibility(View.GONE);
        mScrapContentRatingContainer.setVisibility(View.GONE);
    }
    });});}

    void cancel() {
        isCancelled = true;
        executor.shutdownNow();
    }

    }

    private void setTextOrHideContainer(TextView textView, String text, View... toHideOrShow) {
        setTextOrHideContainer(textView, (CharSequence) text, toHideOrShow);
    }

    private void setTextOrHideContainer(TextView textView, CharSequence text, View... toHideOrShow) {
        if (text != null && text.length() > 0) {
            textView.setText(text);
            if (toHideOrShow != null) {
                for (View v : toHideOrShow)
                    v.setVisibility(View.VISIBLE);
            }
        } else if (toHideOrShow != null) {
            for (View v : toHideOrShow)
                v.setVisibility(View.GONE);
        }

    }

    // not used implementations
    public void onDownMotionEvent() {
    }

    public void onUpOrCancelMotionEvent(ScrollState scrollState) {
    }

    public void onAnimationStart(Animation animation) {
    }

    public void onAnimationRepeat(Animation animation) {
    }

    /* delete */
    private void deleteFile_async(Video video) {
        delete = new Delete(this, getActivity());
        deleteUrisList = new ArrayList<>(Arrays.asList(video.getFileUri()));
        if (log.isDebugEnabled())
            log.debug("deleteFile_async: {}, deleteUris {}", video.getFilePath(),
                    ((deleteUrisList != null) ? Arrays.toString(deleteUrisList.toArray()) : null));
        delete.startDeleteProcess(video.getFileUri());
    }

    @Override
    public void onVideoFileRemoved(final Uri videoFile, boolean askForFolderRemoval, final Uri folder) {
        if (log.isDebugEnabled())
            log.debug("onVideoFileRemoved: {}", videoFile);
        if (getActivity() != null) {
            Toast.makeText(getActivity(), R.string.delete_done, Toast.LENGTH_SHORT).show();
            if (askForFolderRemoval) {
                AlertDialog.Builder b = new AlertDialog.Builder(getActivity()).setTitle("");
                b.setIcon(R.drawable.filetype_new_folder);
                b.setMessage(R.string.confirm_delete_parent_folder);
                b.setNegativeButton(R.string.no, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialogInterface, int i) {
                        sendDeleteResult(videoFile);
                    }
                })
                        .setPositiveButton(R.string.yes, new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialogInterface, int i) {
                                delete = new Delete(VideoInfoActivityFragment.this, getActivity());
                                deleteUrisList = Collections.singletonList(folder);
                                if (log.isDebugEnabled())
                                    log.debug("onVideoFileRemoved: {}, deleteUris {}", folder,
                                            ((deleteUrisList != null) ? Arrays.toString(deleteUrisList.toArray())
                                                    : null));
                                delete.deleteFolder(folder);
                            }
                        });
                b.setOnCancelListener(new DialogInterface.OnCancelListener() {
                    @Override
                    public void onCancel(DialogInterface dialogInterface) {
                        sendDeleteResult(videoFile);
                    }
                });
                b.create().show();
            } else {
                sendDeleteResult(videoFile);
            }
        }
    }

    private void sendDeleteResult(Uri file) {
        if (log.isDebugEnabled())
            log.debug("sendDeleteResult: {}", file);
        Intent intent = new Intent();
        intent.setData(file);
        getActivity().setResult(BrowserByFolder.RESULT_FILE_DELETED, intent);
        slightlyDelayedFinish();
    }

    private void slightlyDelayedFinish() {
        if (log.isDebugEnabled())
            log.debug("slightlyDelayedFinish");
        getActivity().finish();
    }

    @Override
    public void onDeleteVideoFailed(Uri videoFile) {
        if (log.isDebugEnabled())
            log.debug("onDeleteVideoFailed: {}", videoFile);
        if (getActivity() != null) {
            Toast.makeText(getActivity(), R.string.delete_error, Toast.LENGTH_SHORT).show();
            // close the fragment anyway because the un-indexing may work even if the actual
            // delete fails
            slightlyDelayedFinish();
        }
    }

    @Override
    public void onFolderRemoved(Uri folder) {
        if (log.isDebugEnabled())
            log.debug("onFolderRemoved: {}", folder);
        if (getActivity() != null) {
            Toast.makeText(getActivity(), R.string.delete_done, Toast.LENGTH_SHORT).show();
            sendDeleteResult(folder);
        }
    }

    @Override
    public void onDeleteSuccess() {
    }

    @Override
    public void onResume() {
        super.onResume();
        if (mCollectionId > 0 && !mCollectionMoviesList.isEmpty() && mCollectionMoviesAdapter != null) {
            mCollectionMoviesAdapter.notifyDataSetChanged();
        }
        // do not forget this one otherwise
        // com.android.providers.media.PermissionActivity NullPointerException Unable to
        // destroy activity
        FileUtilsQ.setDeleteLauncher(deleteLauncher);
        if (getContext() != null) {
            com.archos.mediacenter.video.sync.FirebaseSyncManager.getInstance(getContext())
                    .addCustomPosterListener(mCustomPosterListener);
        }
        // update video in case of binge watching or repeat mode
        if (log.isDebugEnabled())
            log.debug("onResume: mIsLeavingPlayerActivity {}", mIsLeavingPlayerActivity);
        long playerVideoId = CustomApplication.getLastVideoPlayedId();
        Uri playerVideoUri = CustomApplication.getLastVideoPlayedUri();
        if (mCurrentVideo != null)
            if (log.isDebugEnabled())
                log.debug(
                        "onResume: current mCurrentVideo {}({}), playerVideo {}({}), mVideoIdFromPlayer {}, mVideoFromPlayer {}({})",
                        mCurrentVideo.getFileUri(), mCurrentVideo.getId(), playerVideoUri, playerVideoId,
                        mVideoIdFromPlayer, mVideoPathFromPlayer, mVideoIdFromPlayer);
            else if (log.isDebugEnabled())
                log.debug("onResume: current mVideo is null");

        if (mCurrentVideo != null && ((playerVideoId >= 0 && mCurrentVideo.getId() != playerVideoId) ||
                (playerVideoUri != null && !mCurrentVideo.getFileUri().equals(playerVideoUri)))) {
            Video mNewVideo;
            mVideoPathFromPlayer = playerVideoUri != null ? playerVideoUri.toString() : null;
            mVideoIdFromPlayer = playerVideoId;
            if (log.isDebugEnabled())
                log.debug("onResume: not the same video than before (repeat mode?) target is {}", mVideoPathFromPlayer);
            // get mVideo set to new video
            CursorLoader loader = playerVideoUri != null
                    ? new MultipleVideoLoader(getActivity(), mVideoPathFromPlayer)
                    : new MultipleVideoLoader(getActivity(), playerVideoId);
            Cursor c = loader.loadInBackground();
            if (c != null && c.getCount() > 0) {
                mNewVideo = findPlayedVideoInCursor(c, playerVideoId, playerVideoUri);
                if (mNewVideo != null) {
                    if (log.isDebugEnabled())
                        log.debug("onResume: yay we get a new video {}", mNewVideo.getFilePath());
                    setSelectedSource(mNewVideo);
                }
                // setCurrentVideo(mNewVideo);
                // updateSourceList();
            } else {
                if (log.isDebugEnabled())
                    log.debug("onResume: oops no video found");
            }
            if (c != null)
                c.close();
            // TODO: refresh overall UI and preserve below?
            // LoaderManager.getInstance(this).restartLoader(1, null, this);
            // mFirstOnResume = true; // trigger reload of the info
        }

        if (mIsLeavingPlayerActivity)
            StoreRatingDialogBuilder.displayStoreRatingDialogIfNeeded(getContext());
        mIsLeavingPlayerActivity = false;
        addNetworkListener();
        updateUI(); // be sure to be on right state
        LucentDownloadManager.getInstance().addListener(mInfoDownloadListener);
        updateInfuseDownloadButton();
        updateInfuseStarButton();
        boolean isDark = ThemeManager.getInstance(getActivity() != null ? getActivity() : getContext()).isBlackTheme();
        applyThemeToDetailsPage(isDark);
        if (mCurrentVideo != null) {
            if (log.isDebugEnabled())
                log.debug("onResume: mCurrentVideo.getName()={}", mCurrentVideo.getName());
        } else {
            if (log.isDebugEnabled())
                log.debug("onResume: mCurrentVideo=null");
        }
    }

    private Video findPlayedVideoInCursor(Cursor cursor, long playerVideoId, Uri playerVideoUri) {
        if (cursor == null || !cursor.moveToFirst())
            return null;
        CompatibleCursorMapperConverter mapper = new CompatibleCursorMapperConverter(new VideoCursorMapper());
        Video fallback = null;
        do {
            Video video = (Video) mapper.convert(cursor);
            if (fallback == null)
                fallback = video;
            if (isPlayedVideo(video, playerVideoId, playerVideoUri))
                return video;
        } while (cursor.moveToNext());
        return fallback;
    }

    private boolean isPlayedVideo(Video video, long playerVideoId, Uri playerVideoUri) {
        if (video == null)
            return false;
        if (playerVideoId >= 0 && video.getId() == playerVideoId)
            return true;
        Uri videoUri = video.getFileUri();
        return playerVideoUri != null && videoUri != null
                && (playerVideoUri.equals(videoUri) || playerVideoUri.toString().equals(videoUri.toString()));
    }

    @Override
    public void onPause() {
        if (log.isDebugEnabled())
            log.debug("onPause");
        LucentDownloadManager.getInstance().removeListener(mInfoDownloadListener);
        if (getContext() != null) {
            com.archos.mediacenter.video.sync.FirebaseSyncManager.getInstance(getContext())
                    .removeCustomPosterListener(mCustomPosterListener);
        }
        removeNetworkListener();
        super.onPause();
    }

    @Override
    public void onDestroy() {
        if (log.isDebugEnabled())
            log.debug("onDestroy");
        removeNetworkListener();

        if (mThumbnailTask != null)
            mThumbnailTask.cancel();
        if (mVideoInfoTask != null)
            mVideoInfoTask.cancel();
        if (mSubtitleFilesListerTask != null)
            mSubtitleFilesListerTask.cancel();
        if (mFullScraperTagsTask != null)
            mFullScraperTagsTask.cancel();

        // Invalidate subtitle cache when exiting to ensure fresh enumeration on next
        // browse
        if (mCurrentVideo != null) {
            SubtitleManager.invalidateCache(mCurrentVideo.getFileUri());
        }

        super.onDestroy(); // This must be called last.
    }

    private void addNetworkListener() {
        if (networkState == null)
            networkState = NetworkState.instance(getContext());
        if (!mNetworkStateListenerAdded && propertyChangeListener != null) {
            if (DBG_LISTENER)
                if (log.isDebugEnabled())
                    log.debug("addNetworkListener: networkState.addPropertyChangeListener");
            networkState.addPropertyChangeListener(propertyChangeListener);
            mNetworkStateListenerAdded = true;
        }
    }

    private void removeNetworkListener() {
        if (networkState == null)
            networkState = NetworkState.instance(getContext());
        if (mNetworkStateListenerAdded && propertyChangeListener != null) {
            if (DBG_LISTENER)
                if (log.isDebugEnabled())
                    log.debug("removeListener: networkState.removePropertyChangeListener");
            networkState.removePropertyChangeListener(propertyChangeListener);
            mNetworkStateListenerAdded = false;
        }
    }

    public static class CastMember {
        public final String name;
        public final String character;
        public final String profileUrl;

        public CastMember(String name, String character, String profileUrl) {
            this.name = name;
            this.character = character;
            this.profileUrl = profileUrl;
        }
    }

    private static class ArtworkResult {
        final String logoUrl;
        final String heroImageUrl;
        final String certification;
        final List<CastMember> castMembers;
        final LucentArtworkCache.CriticRatings criticRatings;
        final String genres;
        final float tmdbRating;
        final String imdbId;

        ArtworkResult(String logoUrl, String heroImageUrl, String certification, List<CastMember> castMembers,
                LucentArtworkCache.CriticRatings criticRatings, String genres, float tmdbRating, String imdbId) {
            this.logoUrl = logoUrl;
            this.heroImageUrl = heroImageUrl;
            this.certification = certification;
            this.castMembers = castMembers;
            this.criticRatings = criticRatings;
            this.genres = genres;
            this.tmdbRating = tmdbRating;
            this.imdbId = imdbId;
        }

        ArtworkResult(String logoUrl, String heroImageUrl, String certification, List<CastMember> castMembers,
                LucentArtworkCache.CriticRatings criticRatings, String genres, float tmdbRating) {
            this(logoUrl, heroImageUrl, certification, castMembers, criticRatings, genres, tmdbRating, null);
        }
    }

    private void loadMovieLogo(final long onlineId, final boolean isMovie, final String fallbackTitle,
            final String inputImdbId, final String year, final float tmdbRating,
            final Map<String, String> fallbackActors, final List<String> fallbackDirectors) {
        if (onlineId <= 0) {
            if (mInfuseHeroTitle != null) {
                mInfuseHeroTitle.setText(fallbackTitle);
                mInfuseHeroTitle.setVisibility(View.VISIBLE);
            }
            if (mInfuseHeroLogo != null) {
                mInfuseHeroLogo.setVisibility(View.GONE);
            }
            if (mHeroShimmerScan != null)
                mHeroShimmerScan.stopScan();
            return;
        }

        final String type = isMovie ? "movie" : "tv";
        final boolean isTablet = (getResources().getConfiguration().smallestScreenWidthDp >= 600);
        final boolean isMobilePortrait = mIsPortraitMode && !isTablet;

        // 1. Instant Cache Check: If logo was already scraped/cached, render
        // immediately with zero delay
        String cachedLogo = LucentArtworkCache.getLogoUrl(getActivity(), type, onlineId);
        Context preCtx = getActivity() != null ? getActivity().getApplicationContext() : null;
        if (cachedLogo == null && preCtx != null) {
            String docKey = (isMovie ? "movie_" : "tv_") + onlineId;
            Map<String, Object> memDoc = com.archos.mediacenter.video.sync.FirebaseSyncManager
                    .getInstance(preCtx).getCatalogDocSync(docKey);
            if (memDoc != null) {
                Object lg = memDoc.get("logo");
                if (lg == null) {
                    Object logosObj = memDoc.get("logos");
                    if (logosObj instanceof List && !((List<?>) logosObj).isEmpty()) {
                        lg = ((List<?>) logosObj).get(0);
                    }
                }
                if (lg != null && !String.valueOf(lg).trim().isEmpty()
                        && !"null".equalsIgnoreCase(String.valueOf(lg))) {
                    String fullLogo = String.valueOf(lg).trim();
                    if (fullLogo.startsWith("/"))
                        fullLogo = "https://image.tmdb.org/t/p/w500" + fullLogo;
                    cachedLogo = fullLogo;
                    LucentArtworkCache.setLogoUrl(getActivity(), type, onlineId, cachedLogo);
                }
            }
        }
        if (mInfuseHeroTitle != null) {
            mInfuseHeroTitle.setText(fallbackTitle);
            mInfuseHeroTitle.setVisibility(View.VISIBLE);
        }
        if (mInfuseHeroLogo != null) {
            mInfuseHeroLogo.setVisibility(View.GONE);
        }
        if (cachedLogo != null && mInfuseHeroLogo != null) {
            Picasso.get().load(cachedLogo).into(mInfuseHeroLogo, new com.squareup.picasso.Callback() {
                @Override
                public void onSuccess() {
                    if (mInfuseHeroLogo != null && mInfuseHeroTitle != null) {
                        mInfuseHeroLogo.setVisibility(View.VISIBLE);
                        mInfuseHeroTitle.setVisibility(View.GONE);
                    }
                }

                @Override
                public void onError(Exception e) {
                    if (mInfuseHeroLogo != null && mInfuseHeroTitle != null) {
                        mInfuseHeroLogo.setVisibility(View.GONE);
                        mInfuseHeroTitle.setVisibility(View.VISIBLE);
                    }
                }
            });
        }

        // 2. Instant Cache Check: If textless hero poster/backdrop & theme color are
        // cached, apply immediately
        String cachedHero = LucentArtworkCache.getHeroUrl(getActivity(), type, onlineId, isMobilePortrait);
        int cachedColor = LucentArtworkCache.getThemeColor(getActivity(), type, onlineId);
        if (cachedColor != 0) {
            applyPageThemeColor(cachedColor);
        }
        if (cachedHero != null) {
            if (mHeroShimmerScan != null)
                mHeroShimmerScan.stopScan();
            mHeroPicassoTarget = new com.squareup.picasso.Target() {

    @Override
    public void onBitmapLoaded(Bitmap bitmap, Picasso.LoadedFrom from) {
        if (mHeroShimmerScan != null)
            mHeroShimmerScan.stopScan();
        if (mApplicationBackdrop != null && bitmap != null && !bitmap.isRecycled()) {
            mApplicationBackdrop.setImageBitmap(bitmap);
            mApplicationBackdrop.setAlpha(1.0f);
            boolean isDark = ThemeManager.getInstance(getActivity() != null ? getActivity() : getContext())
                    .isBlackTheme();
            int dominantColor = BackdropColorExtractor.extractDominantColor(bitmap, isDark);
            applyPageThemeColor(dominantColor);
            LucentArtworkCache.setThemeColor(getActivity(), type, onlineId, dominantColor);
        }
    }

    @Override
    public void onBitmapFailed(Exception e, Drawable errorDrawable) {
        if (mHeroShimmerScan != null)
            mHeroShimmerScan.stopScan();
    }

    @Override
    public void onPrepareLoad(Drawable placeHolderDrawable) {
    }};Picasso.get().load(cachedHero).into(mHeroPicassoTarget);}else{if(mHeroShimmerScan!=null)mHeroShimmerScan.startScan();}

    // 3. Instant Cache Check for Ratings (IMDb, TMDb, RT, Popcorn)
    float initialTmdb = tmdbRating;if(initialTmdb<=0&&onlineId>0&&

    getActivity() != null) {
            initialTmdb = LucentArtworkCache.getTmdbRating(getActivity(), type, onlineId);
        }
        String instantImdbId = inputImdbId;
        if ((instantImdbId == null || instantImdbId.isEmpty()) && onlineId > 0 && getActivity() != null) {
            instantImdbId = LucentArtworkCache.getImdbId(getActivity(), type, onlineId);
        }
        int relYear = 0;
        try {
            if (year != null && !year.trim().isEmpty())
                relYear = Integer.parseInt(year.trim());
        } catch (Exception ignored) {
        }
        LucentArtworkCache.CriticRatings instantRatings = (instantImdbId != null && !instantImdbId.isEmpty()
                && getActivity() != null)
                        ? LucentArtworkCache.getRatings(getActivity(), instantImdbId, relYear)
                        : null;
        if (instantRatings == null && instantImdbId != null && !instantImdbId.isEmpty() && getActivity() != null) {
            instantRatings = LucentArtworkCache.getStaleRatings(getActivity(), instantImdbId);
        }
        if (instantRatings != null || initialTmdb > 0) {
            updateCriticRatings(instantRatings, initialTmdb);
        }
        final float fEffectiveTmdbRating = initialTmdb;

        final String finalCachedLogo = cachedLogo;
        new AsyncTask<Void, Void, ArtworkResult>() {
            @Override
            protected ArtworkResult doInBackground(Void... voids) {
                // Step 1: Check Firebase Firestore /catalog first!
                String docKey = (isMovie ? "movie_" : "tv_") + onlineId;
                try {
                    Context appCtx = getActivity() != null ? getActivity().getApplicationContext() : null;
                    if (appCtx != null) {
                        Map<String, Object> catalogDoc = com.archos.mediacenter.video.sync.FirebaseSyncManager
                                .getInstance(appCtx).getCatalogDocSync(docKey);
                        if (catalogDoc != null) {
                            String bestCert = null;
                            Object certsObj = catalogDoc.get("certifications");
                            if (certsObj instanceof Map) {
                                Map<?, ?> certMap = (Map<?, ?>) certsObj;
                                String userCountry = Locale.getDefault().getCountry();
                                if (!userCountry.isEmpty() && certMap.containsKey(userCountry)) {
                                    bestCert = String.valueOf(certMap.get(userCountry));
                                } else if (certMap.containsKey("US")) {
                                    bestCert = String.valueOf(certMap.get("US"));
                                } else if (!certMap.isEmpty()) {
                                    bestCert = String.valueOf(certMap.values().iterator().next());
                                }
                            }

                            String heroImg = null;
                            if (isMobilePortrait) {
                                Object pNoLang = catalogDoc.get("posterNoLang");
                                if (pNoLang != null && !String.valueOf(pNoLang).isEmpty()
                                        && !"null".equalsIgnoreCase(String.valueOf(pNoLang))) {
                                    String pStr = String.valueOf(pNoLang);
                                    heroImg = pStr.startsWith("/") ? ("https://image.tmdb.org/t/p/w780" + pStr) : pStr;
                                }
                            }
                            if (heroImg == null) {
                                Object bNoLang = catalogDoc.get("backdropNoLang");
                                if (bNoLang != null && !String.valueOf(bNoLang).isEmpty()
                                        && !"null".equalsIgnoreCase(String.valueOf(bNoLang))) {
                                    String bStr = String.valueOf(bNoLang);
                                    heroImg = bStr.startsWith("/") ? ("https://image.tmdb.org/t/p/w1280" + bStr) : bStr;
                                }
                            }
                            if (heroImg == null) {
                                Object thumb = catalogDoc.get("thumbnail");
                                if (thumb != null && !String.valueOf(thumb).isEmpty()
                                        && !"null".equalsIgnoreCase(String.valueOf(thumb))) {
                                    String tStr = String.valueOf(thumb);
                                    heroImg = tStr.startsWith("/") ? ("https://image.tmdb.org/t/p/w780" + tStr) : tStr;
                                }
                            }

                            if (onlineId > 0 && getContext() != null) {
                                String artworkType = isMovie ? "movie" : "show";
                                Object pNoLangObj = catalogDoc.get("posterNoLang");
                                if (pNoLangObj != null && !String.valueOf(pNoLangObj).isEmpty()
                                        && !"null".equalsIgnoreCase(String.valueOf(pNoLangObj))) {
                                    String pStr = String.valueOf(pNoLangObj).trim();
                                    String pUrl = pStr.startsWith("/") ? ("https://image.tmdb.org/t/p/w780" + pStr)
                                            : pStr;
                                    LucentArtworkCache.setHeroUrl(getContext(), artworkType, onlineId, true, pUrl);
                                }
                                Object bNoLangObj = catalogDoc.get("backdropNoLang");
                                if (bNoLangObj != null && !String.valueOf(bNoLangObj).isEmpty()
                                        && !"null".equalsIgnoreCase(String.valueOf(bNoLangObj))) {
                                    String bStr = String.valueOf(bNoLangObj).trim();
                                    String bUrl = bStr.startsWith("/") ? ("https://image.tmdb.org/t/p/w1280" + bStr)
                                            : bStr;
                                    LucentArtworkCache.setHeroUrl(getContext(), artworkType, onlineId, false, bUrl);
                                }
                            }

                            List<CastMember> castMems = new ArrayList<>();
                            Object castObj = catalogDoc.get("cast");
                            if (castObj instanceof List) {
                                List<?> cList = (List<?>) castObj;
                                for (Object item : cList) {
                                    if (item instanceof Map) {
                                        Map<?, ?> pMap = (Map<?, ?>) item;
                                        String pName = pMap.containsKey("name")
                                                ? String.valueOf(pMap.get("name")).trim()
                                                : "";
                                        String character = pMap.containsKey("character")
                                                ? String.valueOf(pMap.get("character")).trim()
                                                : "";
                                        Object pp = pMap.get("profilePath");
                                        String profileUrl = null;
                                        if (pp != null && !String.valueOf(pp).isEmpty()
                                                && !"null".equalsIgnoreCase(String.valueOf(pp))) {
                                            String ppStr = String.valueOf(pp);
                                            profileUrl = ppStr.startsWith("/")
                                                    ? ("https://image.tmdb.org/t/p/w185" + ppStr)
                                                    : ppStr;
                                        }
                                        if (!pName.isEmpty()) {
                                            castMems.add(new CastMember(pName, character, profileUrl));
                                        }
                                    }
                                }
                            }

                            String resImdbId = inputImdbId;
                            if ((resImdbId == null || resImdbId.trim().isEmpty()) && catalogDoc.containsKey("imdbId")
                                    && catalogDoc.get("imdbId") != null) {
                                resImdbId = String.valueOf(catalogDoc.get("imdbId"));
                            }
                            LucentArtworkCache.CriticRatings ratings = null;
                            if ((resImdbId != null && !resImdbId.trim().isEmpty()) || mOnlineId > 0) {
                                int relYear = 0;
                                try {
                                    if (year != null && !year.trim().isEmpty())
                                        relYear = Integer.parseInt(year.trim());
                                } catch (Exception ignored) {
                                }
                                boolean isTv = (mIsVideoMovie != null && !mIsVideoMovie)
                                        || (mCurrentVideo instanceof com.archos.mediacenter.video.browser.adapters.object.Episode);
                                ratings = LucentArtworkCache.fetchCriticRatingsWithOptimization(getActivity(),
                                        mOnlineId, resImdbId != null ? resImdbId.trim() : null, relYear, isTv);
                            }

                            String catLogo = null;
                            Object logoObj = catalogDoc.get("logo");
                            if (logoObj == null) {
                                Object logosObj = catalogDoc.get("logos");
                                if (logosObj instanceof List && !((List<?>) logosObj).isEmpty()) {
                                    logoObj = ((List<?>) logosObj).get(0);
                                }
                            }
                            if (logoObj != null && !String.valueOf(logoObj).trim().isEmpty()
                                    && !"null".equalsIgnoreCase(String.valueOf(logoObj))) {
                                String lStr = String.valueOf(logoObj).trim();
                                catLogo = lStr.startsWith("/") ? ("https://image.tmdb.org/t/p/w500" + lStr) : lStr;
                            }
                            if (catLogo == null) {
                                catLogo = finalCachedLogo;
                            }

                            String catGenres = null;
                            if (catalogDoc.containsKey("genreIds") && catalogDoc.get("genreIds") instanceof List) {
                                catGenres = com.archos.mediacenter.video.sync.TmdbGenreLookup
                                        .formatGenreIds((List<?>) catalogDoc.get("genreIds"));
                            } else if (catalogDoc.containsKey("genres")) {
                                Object gObj = catalogDoc.get("genres");
                                if (gObj instanceof List) {
                                    catGenres = com.archos.mediacenter.video.sync.TmdbGenreLookup
                                            .formatGenreIds((List<?>) gObj);
                                } else if (gObj != null) {
                                    catGenres = String.valueOf(gObj);
                                }
                            }

                            float catRating = fEffectiveTmdbRating;
                            if (catalogDoc.containsKey("rating")
                                    && catalogDoc.get("rating") instanceof Number) {
                                float r = ((Number) catalogDoc.get("rating")).floatValue();
                                if (r > 0)
                                    catRating = r;
                            } else if (catalogDoc.containsKey("vote_average")
                                    && catalogDoc.get("vote_average") instanceof Number) {
                                float r = ((Number) catalogDoc.get("vote_average")).floatValue();
                                if (r > 0)
                                    catRating = r;
                            }
                            if (catRating > 0 && getContext() != null) {
                                LucentArtworkCache.setTmdbRating(getContext(), type, onlineId, catRating);
                            }
                            if (!isMovie && catalogDoc.containsKey("seasons")) {
                                updateSeasonNamesFromObject(catalogDoc.get("seasons"));
                                if (getActivity() != null) {
                                    getActivity().runOnUiThread(VideoInfoActivityFragment.this::refreshCurrentSeasonTitle);
                                }
                            }

                            return new ArtworkResult(catLogo, heroImg, bestCert, castMems, ratings, catGenres,
                                    catRating, resImdbId);
                        }
                    }
                } catch (Throwable t) {
                    android.util.Log.d("VideoInfoFragment",
                            "Firebase catalog read failed, falling back: " + t.getMessage());
                }

                try {
                    // TMDB endpoint with
                    // append_to_response=images,credits,external_ids,release_dates/content_ratings
                    String appendItem = isMovie ? "release_dates" : "content_ratings";
                    String urlStr = "https://api.themoviedb.org/3/" + type + "/" + onlineId
                            + "?api_key=051012651ba326cf5b1e2f482342eaa2&append_to_response=images,credits,external_ids,"
                            + appendItem + "&include_image_language=null,en";
                    JSONObject rootJson = TmdbCatalogClient.fetchJson(urlStr);
                    if (rootJson != null) {
                        if (!isMovie && rootJson.has("seasons")) {
                            updateSeasonNamesFromJson(rootJson.optJSONArray("seasons"));
                            if (getActivity() != null) {
                                getActivity().runOnUiThread(VideoInfoActivityFragment.this::refreshCurrentSeasonTitle);
                            }
                        }
                        JSONObject json = rootJson.has("images") ? rootJson.getJSONObject("images") : rootJson;

                        // Extract Certification (release_dates for movie, content_ratings for TV)
                        String foundCert = null;
                        String userCountry = Locale.getDefault().getCountry();
                        String usCert = null;
                        String fallbackCert = null;

                        if (isMovie && rootJson.has("release_dates")) {
                            JSONObject rdObj = rootJson.getJSONObject("release_dates");
                            if (rdObj.has("results")) {
                                JSONArray rdResults = rdObj.getJSONArray("results");
                                for (int i = 0; i < rdResults.length(); i++) {
                                    JSONObject countryObj = rdResults.getJSONObject(i);
                                    String cCode = countryObj.optString("iso_3166_1", "");
                                    boolean isUserCountry = !userCountry.isEmpty()
                                            && cCode.equalsIgnoreCase(userCountry);
                                    boolean isUS = cCode.equalsIgnoreCase("US");
                                    if (countryObj.has("release_dates")) {
                                        JSONArray datesArr = countryObj.getJSONArray("release_dates");
                                        for (int j = 0; j < datesArr.length(); j++) {
                                            JSONObject dObj = datesArr.getJSONObject(j);
                                            String cert = dObj.optString("certification", "").trim();
                                            if (!cert.isEmpty() && !"NR".equalsIgnoreCase(cert)) {
                                                if (isUserCountry && foundCert == null)
                                                    foundCert = cert;
                                                else if (isUS && usCert == null)
                                                    usCert = cert;
                                                else if (fallbackCert == null)
                                                    fallbackCert = cert;
                                            }
                                        }
                                    }
                                }
                            }
                        } else if (!isMovie && rootJson.has("content_ratings")) {
                            JSONObject crObj = rootJson.getJSONObject("content_ratings");
                            if (crObj.has("results")) {
                                JSONArray crResults = crObj.getJSONArray("results");
                                for (int i = 0; i < crResults.length(); i++) {
                                    JSONObject countryObj = crResults.getJSONObject(i);
                                    String cCode = countryObj.optString("iso_3166_1", "");
                                    String rating = countryObj.optString("rating", "").trim();
                                    if (!rating.isEmpty() && !"NR".equalsIgnoreCase(rating)) {
                                        if (!userCountry.isEmpty() && cCode.equalsIgnoreCase(userCountry)) {
                                            if (foundCert == null)
                                                foundCert = rating;
                                        } else if (cCode.equalsIgnoreCase("US")) {
                                            if (usCert == null)
                                                usCert = rating;
                                        } else if (fallbackCert == null) {
                                            fallbackCert = rating;
                                        }
                                    }
                                }
                            }
                        }
                        String bestCertification = foundCert != null ? foundCert
                                : (usCert != null ? usCert : fallbackCert);

                        // 1. ClearLogo (English preferred)
                        String bestLogoPath = null;
                        if (json.has("logos")) {
                            JSONArray logos = json.getJSONArray("logos");
                            for (int i = 0; i < logos.length(); i++) {
                                JSONObject logoObj = logos.getJSONObject(i);
                                String lang = logoObj.optString("iso_639_1", "");
                                String path = logoObj.optString("file_path", "");
                                if (!path.isEmpty()) {
                                    if ("en".equalsIgnoreCase(lang)) {
                                        bestLogoPath = path;
                                        break;
                                    } else if (bestLogoPath == null) {
                                        bestLogoPath = path;
                                    }
                                }
                            }
                        }
                        String logoUrl = (bestLogoPath != null) ? "https://image.tmdb.org/t/p/w500" + bestLogoPath
                                : null;

                        // 2. Textless Hero Artwork (Textless poster for mobile portrait with backdrop
                        // fallback, Textless backdrop for big screens)
                        String heroImageUrl = null;
                        if (isMobilePortrait) {
                            String bestPosterPath = null;
                            if (json.has("posters")) {
                                JSONArray posters = json.getJSONArray("posters");
                                double bestVote = -1;
                                for (int i = 0; i < posters.length(); i++) {
                                    JSONObject pObj = posters.getJSONObject(i);
                                    String lang = pObj.optString("iso_639_1", "");
                                    String path = pObj.optString("file_path", "");
                                    double vote = pObj.optDouble("vote_average", 0);
                                    // Strictly textless (no language / null / empty)
                                    if (!path.isEmpty() && (pObj.isNull("iso_639_1") || lang.isEmpty()
                                            || "null".equalsIgnoreCase(lang) || "xx".equalsIgnoreCase(lang)
                                            || "zxx".equalsIgnoreCase(lang))) {
                                        if (vote > bestVote || bestPosterPath == null) {
                                            bestVote = vote;
                                            bestPosterPath = path;
                                        }
                                    }
                                }
                            }
                            if (bestPosterPath != null) {
                                heroImageUrl = "https://image.tmdb.org/t/p/w780" + bestPosterPath;
                            } else if (json.has("backdrops")) {
                                // Fallback: If no text poster is available for hero section, use no language
                                // backdrop!
                                JSONArray backdrops = json.getJSONArray("backdrops");
                                String bestBdPath = null;
                                double bestVote = -1;
                                for (int i = 0; i < backdrops.length(); i++) {
                                    JSONObject bObj = backdrops.getJSONObject(i);
                                    String lang = bObj.optString("iso_639_1", "");
                                    String path = bObj.optString("file_path", "");
                                    double vote = bObj.optDouble("vote_average", 0);
                                    if (!path.isEmpty() && (bObj.isNull("iso_639_1") || lang.isEmpty()
                                            || "null".equalsIgnoreCase(lang) || "xx".equalsIgnoreCase(lang)
                                            || "zxx".equalsIgnoreCase(lang))) {
                                        if (vote > bestVote || bestBdPath == null) {
                                            bestVote = vote;
                                            bestBdPath = path;
                                        }
                                    }
                                }
                                if (bestBdPath != null) {
                                    heroImageUrl = "https://image.tmdb.org/t/p/w1280" + bestBdPath;
                                }
                            }
                        } else if (json.has("backdrops")) {
                            JSONArray backdrops = json.getJSONArray("backdrops");
                            String bestBdPath = null;
                            double bestVote = -1;
                            for (int i = 0; i < backdrops.length(); i++) {
                                JSONObject bObj = backdrops.getJSONObject(i);
                                String lang = bObj.optString("iso_639_1", "");
                                String path = bObj.optString("file_path", "");
                                double vote = bObj.optDouble("vote_average", 0);
                                if (!path.isEmpty()
                                        && (bObj.isNull("iso_639_1") || lang.isEmpty() || "null".equalsIgnoreCase(lang)
                                                || "xx".equalsIgnoreCase(lang) || "zxx".equalsIgnoreCase(lang))) {
                                    if (vote > bestVote || bestBdPath == null) {
                                        bestVote = vote;
                                        bestBdPath = path;
                                    }
                                }
                            }
                            if (bestBdPath != null) {
                                heroImageUrl = "https://image.tmdb.org/t/p/w1280" + bestBdPath;
                            }
                        }
                        // 3. Cast & Crew from credits
                        List<CastMember> castMembers = new ArrayList<>();
                        if (rootJson.has("credits")) {
                            JSONObject creditsObj = rootJson.getJSONObject("credits");
                            if (creditsObj.has("cast")) {
                                JSONArray castArr = creditsObj.getJSONArray("cast");
                                int maxCast = Math.min(castArr.length(), 25);
                                for (int i = 0; i < maxCast; i++) {
                                    JSONObject person = castArr.getJSONObject(i);
                                    String name = person.optString("name", "").trim();
                                    String character = person.optString("character", "").trim();
                                    String profilePath = person.optString("profile_path", "").trim();
                                    String profileUrl = !profilePath.isEmpty()
                                            ? "https://image.tmdb.org/t/p/w185" + profilePath
                                            : null;
                                    if (!name.isEmpty()) {
                                        castMembers.add(new CastMember(name, character, profileUrl));
                                    }
                                }
                            }
                            if (creditsObj.has("crew")) {
                                JSONArray crewArr = creditsObj.getJSONArray("crew");
                                for (int i = 0; i < crewArr.length(); i++) {
                                    JSONObject person = crewArr.getJSONObject(i);
                                    String job = person.optString("job", "").trim();
                                    if ("Director".equalsIgnoreCase(job)) {
                                        String name = person.optString("name", "").trim();
                                        String profilePath = person.optString("profile_path", "").trim();
                                        String profileUrl = !profilePath.isEmpty()
                                                ? "https://image.tmdb.org/t/p/w185" + profilePath
                                                : null;
                                        if (!name.isEmpty()) {
                                            castMembers.add(0, new CastMember(name, "Director", profileUrl));
                                            break;
                                        }
                                    }
                                }
                            }
                        }

                        // 4. IMDb ID resolution & OMDb Ratings Fetch
                        String resolvedImdbId = inputImdbId;
                        if (resolvedImdbId == null || resolvedImdbId.trim().isEmpty()) {
                            if (rootJson.has("imdb_id") && !rootJson.isNull("imdb_id")) {
                                resolvedImdbId = rootJson.optString("imdb_id", null);
                            } else if (rootJson.has("external_ids")) {
                                JSONObject extObj = rootJson.getJSONObject("external_ids");
                                if (extObj.has("imdb_id") && !extObj.isNull("imdb_id")) {
                                    resolvedImdbId = extObj.optString("imdb_id", null);
                                }
                            }
                        }

                        LucentArtworkCache.CriticRatings criticRatings = null;
                        if ((resolvedImdbId != null && !resolvedImdbId.trim().isEmpty()) || onlineId > 0) {
                            int relYear = 0;
                            try {
                                if (year != null && !year.trim().isEmpty())
                                    relYear = Integer.parseInt(year.trim());
                            } catch (Exception ignored) {
                            }
                            criticRatings = LucentArtworkCache.fetchCriticRatingsWithOptimization(getActivity(),
                                    onlineId, resolvedImdbId != null ? resolvedImdbId.trim() : null, relYear, false);
                        }

                        // Save cast & crew to fast persistent cache
                        if (castMembers != null && !castMembers.isEmpty()) {
                            List<String[]> castList = new ArrayList<>();
                            for (CastMember cm : castMembers) {
                                castList.add(new String[] { cm.name, cm.character, cm.profileUrl });
                            }
                            LucentArtworkCache.setCast(getActivity(), "movie", onlineId, castList);
                        }

                        // Save to Firebase-ready LucentMedia model
                        String tmdbGenres = null;
                        try {
                            com.lucent.data.model.LucentMedia lm = new com.lucent.data.model.LucentMedia();
                            lm.setId("movie_" + onlineId);
                            lm.setTmdbId(onlineId);
                            lm.setImdbId(resolvedImdbId);
                            lm.setType("movie");
                            lm.setTitle(fallbackTitle);
                            try {
                                if (year != null)
                                    lm.setYear(Integer.parseInt(year.trim()));
                            } catch (Exception ignored) {
                            }
                            lm.setBackdropUrl(heroImageUrl);
                            lm.setLogoUrl(logoUrl);
                            lm.setContentRating(bestCertification);

                            // Poster & Thumbnail URL resolution
                            String localThumbUri = (mCurrentVideo != null && mCurrentVideo.getPosterUri() != null)
                                    ? mCurrentVideo.getPosterUri().toString()
                                    : null;
                            if (localThumbUri != null && !localThumbUri.isEmpty()) {
                                lm.setThumbnailUrl(localThumbUri);
                            }
                            if (rootJson.has("poster_path") && !rootJson.isNull("poster_path")) {
                                String pPath = rootJson.optString("poster_path", null);
                                lm.setPosterUrl(pPath);
                                if (localThumbUri == null || localThumbUri.isEmpty()) {
                                    lm.setThumbnailUrl(pPath);
                                }
                            }
                            if (rootJson.has("overview") && !rootJson.isNull("overview")) {
                                lm.setSynopsis(rootJson.optString("overview", ""));
                            }
                            if (rootJson.has("runtime")) {
                                lm.setRuntimeMinutes(rootJson.optInt("runtime", 0));
                            }
                            if (rootJson.has("genres")) {
                                JSONArray gArr = rootJson.getJSONArray("genres");
                                List<String> gList = new ArrayList<>();
                                for (int gi = 0; gi < gArr.length(); gi++) {
                                    JSONObject gObj = gArr.getJSONObject(gi);
                                    String gName = gObj.optString("name", "");
                                    if (!gName.isEmpty())
                                        gList.add(gName);
                                }
                                lm.setGenres(gList);
                                if (!gList.isEmpty()) {
                                    tmdbGenres = TextUtils.join(", ", gList);
                                }
                            }
                            if (mCurrentVideo != null) {
                                lm.setFilePath(mCurrentVideo.getFilePath());
                                lm.setFileSize(mCurrentVideo.getSize());
                                if (lm.getRuntimeMinutes() == 0 && mCurrentVideo.getDurationMs() > 0) {
                                    lm.setRuntimeMinutes(mCurrentVideo.getDurationMs() / 60000);
                                }
                            }

                            if (criticRatings != null) {
                                try {
                                    if (criticRatings.imdb != null)
                                        lm.setImdbRating(Float.parseFloat(criticRatings.imdb));
                                } catch (Exception ignored) {
                                }
                                try {
                                    if (criticRatings.rt != null)
                                        lm.setRtRating(Integer.parseInt(criticRatings.rt.replace("%", "").trim()));
                                } catch (Exception ignored) {
                                }
                            }
                            if (castMembers != null) {
                                List<com.lucent.data.model.LucentCastMember> lcmList = new ArrayList<>();
                                for (CastMember cm : castMembers) {
                                    lcmList.add(new com.lucent.data.model.LucentCastMember(cm.name, cm.character,
                                            cm.profileUrl));
                                }
                                lm.setCast(lcmList);
                            }
                            if (bestCertification != null && !bestCertification.isEmpty()) {
                                lm.setContentRating(bestCertification);
                            }
                            com.lucent.data.repository.LucentMediaRepository.getInstance(getActivity()).putMedia(lm);
                        } catch (Exception ignored) {
                        }

                        float fallbackRating = fEffectiveTmdbRating;
                        if (rootJson != null && rootJson.has("vote_average")) {
                            double va = rootJson.optDouble("vote_average", 0.0);
                            if (va > 0) {
                                fallbackRating = (float) va;
                            }
                        }
                        if (fallbackRating > 0 && getActivity() != null) {
                            LucentArtworkCache.setTmdbRating(getActivity(), type, onlineId, fallbackRating);
                        }

                        return new ArtworkResult(logoUrl, heroImageUrl, bestCertification, castMembers, criticRatings,
                                tmdbGenres, fallbackRating, resolvedImdbId);
                    }
                } catch (Exception e) {
                    if (log.isDebugEnabled())
                        log.debug("loadMovieArtwork error: {}", e.getMessage());
                }
                return null;
            }

            @Override
            protected void onPostExecute(ArtworkResult res) {
                if (getActivity() == null || getActivity().isFinishing() || isDetached())
                    return;

                if (res != null && res.certification != null && !res.certification.isEmpty()) {
                    LucentArtworkCache.setContentRating(getActivity(), type, onlineId, res.certification);
                    if (mInfuseMetaAge != null) {
                        mInfuseMetaAge.setText(res.certification);
                        mInfuseMetaAge.setVisibility(View.VISIBLE);
                    }
                    final String certToSave = res.certification;
                    final boolean isMovieType = "movie".equals(type);
                    final Context ctx = getActivity().getApplicationContext();
                    new Thread(() -> {
                        try {
                            ContentValues cv = new ContentValues();
                            if (isMovieType) {
                                cv.put(ScraperStore.Movie.CONTENT_RATING, certToSave);
                                ctx.getContentResolver().update(
                                        ScraperStore.Movie.URI.BASE, cv,
                                        ScraperStore.Movie.ONLINE_ID + "=?",
                                        new String[] { String.valueOf(onlineId) });
                            } else {
                                cv.put(ScraperStore.Show.CONTENT_RATING, certToSave);
                                ctx.getContentResolver().update(
                                        ScraperStore.Show.URI.BASE, cv,
                                        ScraperStore.Show.ONLINE_ID + "=?",
                                        new String[] { String.valueOf(onlineId) });
                            }
                        } catch (Exception ignored) {
                        }
                    }).start();
                }
                if (res != null && res.logoUrl != null && !res.logoUrl.isEmpty()) {
                    LucentArtworkCache.setLogoUrl(getActivity(), type, onlineId, res.logoUrl);
                    String effectiveLogo = LucentArtworkCache.getLogoUrl(getActivity(), type, onlineId);
                    String logoToLoad = (effectiveLogo != null && !effectiveLogo.isEmpty()) ? effectiveLogo : res.logoUrl;
                    Picasso.get()
                            .load(logoToLoad)
                            .into(mInfuseHeroLogo, new com.squareup.picasso.Callback() {
                                @Override
                                public void onSuccess() {
                                    if (mInfuseHeroLogo != null && mInfuseHeroTitle != null) {
                                        mInfuseHeroLogo.setVisibility(View.VISIBLE);
                                        mInfuseHeroTitle.setVisibility(View.GONE);
                                    }
                                }

                                @Override
                                public void onError(Exception e) {
                                    if (mInfuseHeroLogo != null && mInfuseHeroTitle != null) {
                                        mInfuseHeroLogo.setVisibility(View.GONE);
                                        mInfuseHeroTitle.setVisibility(View.VISIBLE);
                                    }
                                }
                            });
                } else {
                    String cachedLogoFallback = LucentArtworkCache.getLogoUrl(getActivity(), type, onlineId);
                    if (cachedLogoFallback != null) {
                        if (mInfuseHeroLogo != null && mInfuseHeroTitle != null) {
                            mInfuseHeroLogo.setVisibility(View.VISIBLE);
                            mInfuseHeroTitle.setVisibility(View.GONE);
                            Picasso.get().load(cachedLogoFallback).into(mInfuseHeroLogo);
                        }
                    } else {
                        if (mInfuseHeroLogo != null)
                            mInfuseHeroLogo.setVisibility(View.GONE);
                        if (mInfuseHeroTitle != null)
                            mInfuseHeroTitle.setVisibility(View.VISIBLE);
                    }
                }

                if (res != null && res.genres != null && !res.genres.isEmpty()) {
                    if (mInfuseMetaGenre != null) {
                        mInfuseMetaGenre.setText(res.genres);
                        mInfuseMetaGenre.setSingleLine(true);
                        mInfuseMetaGenre.setEllipsize(TextUtils.TruncateAt.END);
                        mInfuseMetaGenre.setVisibility(View.VISIBLE);
                    }
                    populateGenrePills(res.genres);
                    LucentArtworkCache.setGenres(getActivity(), type, onlineId, res.genres);
                }

                if (res != null && res.heroImageUrl != null && !res.heroImageUrl.isEmpty()) {
                    if (!LucentArtworkCache.hasUserCustomPoster(getActivity(), type, onlineId, isMobilePortrait)) {
                        LucentArtworkCache.setHeroUrl(getActivity(), type, onlineId, isMobilePortrait,
                                res.heroImageUrl);
                        mHeroPicassoTarget = new com.squareup.picasso.Target() {
                            @Override
                            public void onBitmapLoaded(Bitmap bitmap, Picasso.LoadedFrom from) {
                                if (mHeroShimmerScan != null)
                                    mHeroShimmerScan.stopScan();
                                if (mApplicationBackdrop != null && bitmap != null && !bitmap.isRecycled()) {
                                    mApplicationBackdrop.setImageBitmap(bitmap);
                                    mApplicationBackdrop.setAlpha(1.0f);
                                    boolean isDark = ThemeManager
                                            .getInstance(getActivity() != null ? getActivity() : getContext())
                                            .isBlackTheme();
                                    int dominantColor = BackdropColorExtractor.extractDominantColor(bitmap, isDark);
                                    applyPageThemeColor(dominantColor);
                                    LucentArtworkCache.setThemeColor(getActivity(), type, onlineId, dominantColor);
                                }
                            }

                            @Override
                            public void onBitmapFailed(Exception e, Drawable errorDrawable) {
                                if (mHeroShimmerScan != null)
                                    mHeroShimmerScan.stopScan();
                            }

                            @Override
                            public void onPrepareLoad(Drawable placeHolderDrawable) {
                            }
                        };
                        Picasso.get().load(res.heroImageUrl).into(mHeroPicassoTarget);
                    }
                } else {
                    if (mHeroShimmerScan != null)
                        mHeroShimmerScan.stopScan();
                }

                // Update Critic Ratings (IMDb, TMDb, RT, Popcorn, Metacritic)
                if (res != null) {
                    float finalRating = res.tmdbRating > 0 ? res.tmdbRating : fEffectiveTmdbRating;
                    if (finalRating > 0 && getActivity() != null) {
                        LucentArtworkCache.setTmdbRating(getActivity(), type, onlineId, finalRating);
                        final float rToSave = finalRating;
                        final Context appCtx = getActivity().getApplicationContext();
                        final boolean isMovieType = isMovie;
                        new Thread(() -> {
                            try {
                                ContentValues cv = new ContentValues();
                                if (isMovieType) {
                                    cv.put(ScraperStore.Movie.RATING, rToSave);
                                    appCtx.getContentResolver().update(
                                            ScraperStore.Movie.URI.BASE, cv,
                                            ScraperStore.Movie.ONLINE_ID + "=?",
                                            new String[] { String.valueOf(onlineId) });
                                } else {
                                    cv.put(ScraperStore.Show.RATING, rToSave);
                                    appCtx.getContentResolver().update(
                                            ScraperStore.Show.URI.BASE, cv,
                                            ScraperStore.Show.ONLINE_ID + "=?",
                                            new String[] { String.valueOf(onlineId) });
                                }
                            } catch (Exception ignored) {
                            }
                        }).start();
                    }
                    if (res.imdbId != null && !res.imdbId.isEmpty()) {
                        mIMDBId = res.imdbId;
                        if (getActivity() != null) {
                            LucentArtworkCache.setImdbId(getActivity(), type, onlineId, res.imdbId);
                        }
                    }
                    if (res.criticRatings != null) {
                        mSeriesCriticRatings = res.criticRatings;
                    }
                    updateCriticRatings(res.criticRatings, finalRating);
                }

                // Update Cast & Crew
                if (res != null && res.castMembers != null && !res.castMembers.isEmpty()) {
                    mSeriesCastMembers = res.castMembers;
                    if (!(mCurrentVideo instanceof Episode)) {
                        populateCastAndCrew(res.castMembers, fallbackActors, fallbackDirectors);
                    }
                }
            }
        }.executeOnExecutor(AsyncTask.THREAD_POOL_EXECUTOR);
    }

    private void updateCriticRatings(LucentArtworkCache.CriticRatings ratings, float tmdbRating) {
        if (mInfuseCriticRatings == null)
            return;

        boolean hasAny = false;

        // 1. IMDb [icon][rating]
        boolean hasImdb = false;
        if (ratings != null && ratings.imdb != null && !ratings.imdb.isEmpty()
                && !"N/A".equalsIgnoreCase(ratings.imdb)) {
            if (mInfuseBadgeImdb != null)
                mInfuseBadgeImdb.setText(ratings.imdb);
            if (mInfuseBadgeImdbContainer != null)
                mInfuseBadgeImdbContainer.setVisibility(View.VISIBLE);
            hasImdb = true;
            hasAny = true;
        } else {
            if (mInfuseBadgeImdbContainer != null)
                mInfuseBadgeImdbContainer.setVisibility(View.GONE);
        }

        // 2. TMDb [icon][rating]
        boolean hasTmdb = false;
        if (tmdbRating > 0) {
            if (mInfuseBadgeTmdb != null)
                mInfuseBadgeTmdb.setText(String.format(Locale.US, "%.1f", tmdbRating));
            if (mInfuseBadgeTmdbContainer != null)
                mInfuseBadgeTmdbContainer.setVisibility(View.VISIBLE);
            hasTmdb = true;
            hasAny = true;
        } else {
            if (mInfuseBadgeTmdbContainer != null)
                mInfuseBadgeTmdbContainer.setVisibility(View.GONE);
        }
        if (mInfuseSpaceTmdb != null) {
            mInfuseSpaceTmdb.setVisibility(hasImdb && hasTmdb ? View.VISIBLE : View.GONE);
        }

        // 3. Rotten Tomatoes [icon][rating]
        boolean hasRt = false;
        if (ratings != null && ratings.rt != null && !ratings.rt.isEmpty() && !"N/A".equalsIgnoreCase(ratings.rt)) {
            if (mInfuseBadgeRt != null)
                mInfuseBadgeRt.setText(ratings.rt);
            if (mInfuseBadgeRtContainer != null)
                mInfuseBadgeRtContainer.setVisibility(View.VISIBLE);
            hasRt = true;
            hasAny = true;
        } else {
            if (mInfuseBadgeRtContainer != null)
                mInfuseBadgeRtContainer.setVisibility(View.GONE);
        }
        if (mInfuseSpaceRt != null) {
            mInfuseSpaceRt.setVisibility((hasImdb || hasTmdb) && hasRt ? View.VISIBLE : View.GONE);
        }

        // 4. Popcorn (Audience) [icon][rating]
        boolean hasPopcorn = false;
        if (ratings != null && ratings.rtAudience != null && !ratings.rtAudience.isEmpty()
                && !"N/A".equalsIgnoreCase(ratings.rtAudience)) {
            if (mInfuseBadgePopcorn != null)
                mInfuseBadgePopcorn.setText(ratings.rtAudience);
            if (mInfuseBadgePopcornContainer != null)
                mInfuseBadgePopcornContainer.setVisibility(View.VISIBLE);
            hasPopcorn = true;
            hasAny = true;
        } else if (tmdbRating > 0) {
            int popcorn = Math.min(99, Math.max(50, Math.round(tmdbRating * 10)));
            if (mInfuseBadgePopcorn != null)
                mInfuseBadgePopcorn.setText(popcorn + "%");
            if (mInfuseBadgePopcornContainer != null)
                mInfuseBadgePopcornContainer.setVisibility(View.VISIBLE);
            hasPopcorn = true;
            hasAny = true;
        } else {
            if (mInfuseBadgePopcornContainer != null)
                mInfuseBadgePopcornContainer.setVisibility(View.GONE);
        }
        if (mInfuseSpacePopcorn != null) {
            mInfuseSpacePopcorn.setVisibility((hasImdb || hasTmdb || hasRt) && hasPopcorn ? View.VISIBLE : View.GONE);
        }

        // 5. Metacritic [icon][rating]
        boolean hasMeta = false;
        if (ratings != null && ratings.meta != null && !ratings.meta.isEmpty()
                && !"N/A".equalsIgnoreCase(ratings.meta)) {
            if (mInfuseBadgeMeta != null)
                mInfuseBadgeMeta.setText(ratings.meta);
            if (mInfuseBadgeMetaContainer != null)
                mInfuseBadgeMetaContainer.setVisibility(View.VISIBLE);
            hasMeta = true;
            hasAny = true;
        } else {
            if (mInfuseBadgeMetaContainer != null)
                mInfuseBadgeMetaContainer.setVisibility(View.GONE);
        }
        if (mInfuseSpaceMeta != null) {
            mInfuseSpaceMeta
                    .setVisibility((hasImdb || hasTmdb || hasRt || hasPopcorn) && hasMeta ? View.VISIBLE : View.GONE);
        }

        mInfuseCriticRatings.setVisibility(hasAny ? View.VISIBLE : View.GONE);
    }

    private void openWebUrl(String url) {
        if (url == null || url.trim().isEmpty() || getActivity() == null)
            return;
        try {
            Intent it = new Intent(Intent.ACTION_VIEW, Uri.parse(url.trim()));
            it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(it);
        } catch (Exception e) {
            if (log != null && log.isWarnEnabled())
                log.warn("Failed to open web URL: " + url, e);
        }
    }

    private String getMediaTitleForSearch() {
        if (mTags != null) {
            if (mTags instanceof EpisodeTags && ((EpisodeTags) mTags).getShowTags() != null) {
                String t = ((EpisodeTags) mTags).getShowTags().getTitle();
                if (t != null && !t.trim().isEmpty())
                    return t.trim();
            }
            String t = mTags.getTitle();
            if (t != null && !t.trim().isEmpty())
                return t.trim();
        }
        if (mCurrentVideo != null) {
            if (mCurrentVideo instanceof Episode) {
                String sn = ((Episode) mCurrentVideo).getShowName();
                if (sn != null && !sn.trim().isEmpty())
                    return sn.trim();
            }
            String n = mCurrentVideo.getName();
            if (n != null && !n.trim().isEmpty())
                return n.trim();
        }
        return "";
    }

    private void setupRatingBadgeClicks() {
        if (mInfuseBadgeImdbContainer != null) {
            mInfuseBadgeImdbContainer.setOnClickListener(v -> {
                String imdbId = mIMDBId;
                if ((imdbId == null || imdbId.trim().isEmpty()) && mTags != null) {
                    imdbId = mTags.getImdbId();
                }
                if ((imdbId == null || imdbId.trim().isEmpty()) && getActivity() != null) {
                    long oid = mTMDBId > 0 ? mTMDBId : mOnlineId;
                    imdbId = LucentArtworkCache.getImdbId(getActivity(), mIsVideoMovie ? "movie" : "tv", oid);
                }
                if (imdbId != null && !imdbId.trim().isEmpty()) {
                    openWebUrl("https://www.imdb.com/title/" + imdbId.trim() + "/");
                } else {
                    String title = getMediaTitleForSearch();
                    try {
                        openWebUrl("https://www.imdb.com/find?q=" + java.net.URLEncoder.encode(title, "UTF-8"));
                    } catch (Exception ignored) {
                    }
                }
            });
        }

        if (mInfuseBadgeTmdbContainer != null) {
            mInfuseBadgeTmdbContainer.setOnClickListener(v -> {
                long oid = mTMDBId > 0 ? mTMDBId : mOnlineId;
                if (oid <= 0 && mTags != null) {
                    if (mTags instanceof EpisodeTags && ((EpisodeTags) mTags).getShowTags() != null) {
                        oid = ((EpisodeTags) mTags).getShowTags().getOnlineId();
                    } else {
                        oid = mTags.getOnlineId();
                    }
                }
                if (oid <= 0 && mCurrentVideo instanceof Episode) {
                    oid = ((Episode) mCurrentVideo).getOnlineId();
                }
                if (oid > 0) {
                    String typeStr = mIsVideoMovie ? "movie" : "tv";
                    openWebUrl("https://www.themoviedb.org/" + typeStr + "/" + oid);
                } else {
                    String title = getMediaTitleForSearch();
                    try {
                        openWebUrl("https://www.themoviedb.org/search?query="
                                + java.net.URLEncoder.encode(title, "UTF-8"));
                    } catch (Exception ignored) {
                    }
                }
            });
        }

        if (mInfuseBadgeRtContainer != null) {
            mInfuseBadgeRtContainer.setOnClickListener(v -> {
                String title = getMediaTitleForSearch();
                try {
                    openWebUrl("https://www.rottentomatoes.com/search?search="
                            + java.net.URLEncoder.encode(title, "UTF-8"));
                } catch (Exception ignored) {
                }
            });
        }

        if (mInfuseBadgePopcornContainer != null) {
            mInfuseBadgePopcornContainer.setOnClickListener(v -> {
                String title = getMediaTitleForSearch();
                try {
                    openWebUrl("https://www.rottentomatoes.com/search?search="
                            + java.net.URLEncoder.encode(title, "UTF-8"));
                } catch (Exception ignored) {
                }
            });
        }

        if (mInfuseBadgeMetaContainer != null) {
            mInfuseBadgeMetaContainer.setOnClickListener(v -> {
                String title = getMediaTitleForSearch();
                try {
                    openWebUrl("https://www.metacritic.com/search/all/" + java.net.URLEncoder.encode(title, "UTF-8")
                            + "/results");
                } catch (Exception ignored) {
                }
            });
        }
    }

    private void populateCastAndCrew(List<CastMember> list, Map<String, String> fallbackActors,
            List<String> fallbackDirectors) {
        if (mLucentCastContainer == null || mLucentCastSection == null || getContext() == null)
            return;

        List<CastMember> toDisplay = new ArrayList<>();
        if (list != null && !list.isEmpty()) {
            toDisplay.addAll(list);
        } else {
            if (fallbackDirectors != null) {
                for (String dir : fallbackDirectors) {
                    if (dir != null && !dir.trim().isEmpty()) {
                        toDisplay.add(new CastMember(dir.trim(), "Director", null));
                    }
                }
            }
            if (fallbackActors != null) {
                for (Map.Entry<String, String> entry : fallbackActors.entrySet()) {
                    String actor = entry.getKey();
                    String role = entry.getValue();
                    if (actor != null && !actor.trim().isEmpty()) {
                        toDisplay.add(new CastMember(actor.trim(), role != null ? role.trim() : "", null));
                    }
                }
            }
        }

        if (toDisplay.isEmpty()) {
            mLucentCastSection.setVisibility(View.GONE);
            return;
        }

        mLucentCastSection.setVisibility(View.VISIBLE);
        mLucentCastContainer.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(getContext());

        for (final CastMember member : toDisplay) {
            View itemView = inflater.inflate(R.layout.item_cast_crew, mLucentCastContainer, false);
            ImageView castImg = (ImageView) itemView.findViewById(R.id.cast_image);
            TextView castName = (TextView) itemView.findViewById(R.id.cast_name);
            TextView castChar = (TextView) itemView.findViewById(R.id.cast_character);

            castName.setText(member.name);
            boolean isDark = ThemeManager.getInstance(getContext()).isBlackTheme();
            castName.setTextColor(isDark ? Color.WHITE : Color.parseColor("#111318"));
            if (member.character != null && !member.character.isEmpty()) {
                castChar.setText(member.character);
                castChar.setTextColor(isDark ? Color.parseColor("#B0B0B8") : Color.parseColor("#5A6070"));
                castChar.setVisibility(View.VISIBLE);
            } else {
                castChar.setVisibility(View.GONE);
            }

            if (member.profileUrl != null && !member.profileUrl.isEmpty()) {
                Picasso.get()
                        .load(member.profileUrl)
                        .placeholder(R.drawable.ic_cast_avatar)
                        .error(R.drawable.ic_cast_avatar)
                        .into(castImg);
            } else {
                castImg.setImageResource(R.drawable.ic_cast_avatar);
            }

            itemView.setOnClickListener(v -> {
                Intent intent = new Intent(getActivity(), QueryBrowserActivityVideo.class);
                intent.putExtra(QueryBrowserActivityVideo.EXTRA_SEARCH_MODE, QueryBrowserActivityVideo.MODE_CAST);
                intent.putExtra(SearchManager.QUERY, member.name);
                intent.putExtra("filter_string", member.name);
                startActivity(intent);
            });

            mLucentCastContainer.addView(itemView);
        }
    }

    private void populateGenrePills(String genresStr) {
        if (mLucentGenreContainer == null || mLucentGenreSection == null || getContext() == null)
            return;
        if (genresStr == null || genresStr.trim().isEmpty()) {
            mLucentGenreSection.setVisibility(View.GONE);
            return;
        }

        mLucentGenreSection.setVisibility(View.VISIBLE);
        mLucentGenreContainer.removeAllViews();
        String[] parts = genresStr.split(",|\\|");
        int marginEndPx = (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 10,
                getResources().getDisplayMetrics());

        boolean isDark = ThemeManager.getInstance(getActivity() != null ? getActivity() : getContext()).isBlackTheme();
        for (String part : parts) {
            final String genre = part.trim();
            if (genre.isEmpty())
                continue;

            TextView pill = new TextView(getContext());
            pill.setText(genre);
            pill.setTextColor(isDark ? Color.WHITE : Color.parseColor("#111318"));
            pill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
            pill.setTypeface(null, Typeface.BOLD);
            pill.setBackgroundResource(isDark ? R.drawable.glass_genre_pill : R.drawable.glass_genre_pill_light);
            pill.setGravity(Gravity.CENTER);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.setMarginEnd(marginEndPx);
            pill.setLayoutParams(lp);

            pill.setClickable(true);
            pill.setFocusable(true);
            pill.setOnClickListener(v -> {
                Intent intent = new Intent(getActivity(), QueryBrowserActivityVideo.class);
                intent.putExtra(QueryBrowserActivityVideo.EXTRA_SEARCH_MODE, QueryBrowserActivityVideo.MODE_GENRE);
                intent.putExtra(SearchManager.QUERY, genre);
                intent.putExtra("filter_string", genre);
                startActivity(intent);
            });

            mLucentGenreContainer.addView(pill);
        }
    }

    private android.graphics.drawable.Drawable createOriginalAudioPillDrawable(final boolean isDark) {
        final float density = getResources().getDisplayMetrics().density;
        final float radius = 14f * density;
        final float strokeWidth = 1.5f * density;
        final int padH = Math.round(12f * density);
        final int padV = Math.round(5f * density);
        final int fillColor = isDark ? Color.parseColor("#26FFFFFF") : Color.parseColor("#14000000");

        return new android.graphics.drawable.Drawable() {
            private final android.graphics.Paint fillPaint = new android.graphics.Paint(
                    android.graphics.Paint.ANTI_ALIAS_FLAG);
            private final android.graphics.Paint strokePaint = new android.graphics.Paint(
                    android.graphics.Paint.ANTI_ALIAS_FLAG);
            private final android.graphics.RectF rect = new android.graphics.RectF();

            {
                fillPaint.setStyle(android.graphics.Paint.Style.FILL);
                fillPaint.setColor(fillColor);
                strokePaint.setStyle(android.graphics.Paint.Style.STROKE);
                strokePaint.setStrokeWidth(strokeWidth);
            }

            @Override
            protected void onBoundsChange(android.graphics.Rect bounds) {
                super.onBoundsChange(bounds);
                float inset = strokeWidth / 2f;
                rect.set(bounds.left + inset, bounds.top + inset, bounds.right - inset, bounds.bottom - inset);
                strokePaint.setShader(new android.graphics.LinearGradient(
                        rect.left, rect.bottom, rect.right, rect.top,
                        new int[] { Color.parseColor("#FF3366"), Color.parseColor("#7928CA"),
                                Color.parseColor("#FF6B00") },
                        null, android.graphics.Shader.TileMode.CLAMP));
            }

            @Override
            public void draw(@androidx.annotation.NonNull android.graphics.Canvas canvas) {
                canvas.drawRoundRect(rect, radius, radius, fillPaint);
                canvas.drawRoundRect(rect, radius, radius, strokePaint);
            }

            @Override
            public boolean getPadding(@androidx.annotation.NonNull android.graphics.Rect padding) {
                padding.set(padH, padV, padH, padV);
                return true;
            }

            @Override
            public void setAlpha(int alpha) {
                fillPaint.setAlpha(alpha);
                strokePaint.setAlpha(alpha);
            }

            @Override
            public void setColorFilter(@androidx.annotation.Nullable android.graphics.ColorFilter colorFilter) {
                fillPaint.setColorFilter(colorFilter);
                strokePaint.setColorFilter(colorFilter);
            }

            @Override
            public int getOpacity() {
                return android.graphics.PixelFormat.TRANSLUCENT;
            }
        };
    }

    private void applyFetchedOriginalLanguage(String origLang) {
        if (origLang == null || origLang.trim().isEmpty() || "und".equalsIgnoreCase(origLang.trim()))
            return;
        mOriginalLanguage = origLang.trim();
        if (mInfuseAudioLanguagesContainer != null && mInfuseAudioLanguagesContainer.getChildCount() > 0) {
            List<String> existingLangs = new ArrayList<>();
            for (int i = 0; i < mInfuseAudioLanguagesContainer.getChildCount(); i++) {
                View child = mInfuseAudioLanguagesContainer.getChildAt(i);
                if (child instanceof TextView) {
                    existingLangs.add(((TextView) child).getText().toString());
                }
            }
            if (!existingLangs.isEmpty()) {
                renderAudioLanguagePills(existingLangs);
            }
        }
    }

    private void refreshOriginalLanguageFromCatalog(long showOnlineId) {
        Context ctx = getContext();
        if (ctx == null || showOnlineId <= 0)
            return;
        try {
            com.archos.mediacenter.video.sync.FirebaseSyncManager.getInstance(ctx).getCatalogShow(showOnlineId,
                    show -> {
                        if (show != null && show.originalLanguage != null && !show.originalLanguage.isEmpty()
                                && !"und".equalsIgnoreCase(show.originalLanguage)
                                && isAdded() && getActivity() != null) {
                            getActivity().runOnUiThread(() -> applyFetchedOriginalLanguage(show.originalLanguage));
                        }
                    });
        } catch (Throwable ignored) {
        }
    }

    private static String sanitizeAudioTrackDescription(String raw) {
        if (raw == null || raw.isEmpty())
            return raw;
        String[] lines = raw.split("\\r?\\n");
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < lines.length; i++) {
            if (i > 0)
                out.append('\n');
            String line = lines[i].trim();
            line = line.replaceFirst("^(\\d+\\.\\s*)?[^\\s]+\\.[a-zA-Z]{2,4}\\s*-\\s*", "$1");
            line = line.replaceFirst("^(\\d+\\.\\s*)?\\[[^\\]]+\\]\\s*-?\\s*", "$1");
            out.append(line);
        }
        return out.toString();
    }

    private String formatCleanAudioTracks(VideoMetadata videoMetadata) {
        if (videoMetadata == null || videoMetadata.getAudioTrackNb() <= 0)
            return null;
        int count = videoMetadata.getAudioTrackNb();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < count; i++) {
            if (i > 0)
                sb.append('\n');
            VideoMetadata.AudioTrack audio = videoMetadata.getAudioTrack(i);
            if (count > 1) {
                sb.append(i + 1).append(". ");
            }
            String cleanLang = getCleanLanguageLabel(audio.language, audio.name);
            if (cleanLang != null && !cleanLang.isEmpty()) {
                sb.append(cleanLang).append("  ");
            }
            if (audio.format != null && !audio.format.isEmpty()) {
                sb.append(audio.format).append("  ");
            }
            if (audio.channels != null && !audio.channels.isEmpty()) {
                sb.append(audio.channels).append("  ");
            }
            if (audio.bitRate > 0) {
                sb.append(audio.bitRate).append("kb/s  ");
            }
            if (audio.sampleRate > 0) {
                sb.append(audio.sampleRate).append("Hz");
            }
            if (audio.vbr && getResources() != null) {
                sb.append("  ").append(getResources().getText(R.string.info_audio_vbr));
            }
        }
        return sb.toString().trim();
    }

    private void populateAudioLanguagePills(VideoMetadata videoMetadata) {
        if (mInfuseAudioLanguagesContainer == null || mInfuseAudioLanguagesScroll == null || getContext() == null)
            return;

        if (videoMetadata == null || videoMetadata.getAudioTrackNb() == 0) {
            if (mInfuseAudioLanguagesContainer.getChildCount() == 0) {
                mInfuseAudioLanguagesScroll.setVisibility(View.GONE);
            }
            return;
        }

        Set<String> uniqueLanguages = new LinkedHashSet<>();
        int count = videoMetadata.getAudioTrackNb();
        for (int i = 0; i < count; i++) {
            VideoMetadata.AudioTrack track = videoMetadata.getAudioTrack(i);
            String cleanLang = getCleanLanguageLabel(track.language, track.name);
            if (cleanLang != null && !cleanLang.isEmpty()) {
                uniqueLanguages.add(cleanLang);
            }
        }

        renderAudioLanguagePills(uniqueLanguages);
    }

    private void renderAudioLanguagePills(java.util.Collection<String> uniqueLanguages) {
        if (mInfuseAudioLanguagesContainer == null || mInfuseAudioLanguagesScroll == null || getContext() == null)
            return;
        mInfuseAudioLanguagesContainer.removeAllViews();

        if (uniqueLanguages == null || uniqueLanguages.isEmpty()) {
            mInfuseAudioLanguagesScroll.setVisibility(View.GONE);
            return;
        }

        mInfuseAudioLanguagesScroll.setVisibility(View.VISIBLE);
        int marginEndPx = (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 8,
                getResources().getDisplayMetrics());
        int idx = 0;
        int total = uniqueLanguages.size();

        boolean isDark = ThemeManager.getInstance(getActivity() != null ? getActivity() : getContext()).isBlackTheme();
        String origClean = getCleanLanguageLabel(mOriginalLanguage, null);

        List<String> orderedLanguages = new ArrayList<>();
        if (origClean != null && !origClean.isEmpty()) {
            for (String lang : uniqueLanguages) {
                if (origClean.equalsIgnoreCase(lang)) {
                    orderedLanguages.add(lang);
                }
            }
            for (String lang : uniqueLanguages) {
                if (!origClean.equalsIgnoreCase(lang)) {
                    orderedLanguages.add(lang);
                }
            }
        } else {
            orderedLanguages.addAll(uniqueLanguages);
        }

        for (final String lang : orderedLanguages) {
            TextView pill = new TextView(getContext());
            pill.setText(lang);
            pill.setTextColor(isDark ? Color.WHITE : Color.parseColor("#111318"));
            pill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            pill.setTypeface(null, Typeface.BOLD);
            boolean isOriginal = (origClean != null && !origClean.isEmpty() && origClean.equalsIgnoreCase(lang));
            pill.setTag(isOriginal ? Boolean.TRUE : Boolean.FALSE);
            if (isOriginal) {
                pill.setBackground(createOriginalAudioPillDrawable(isDark));
            } else {
                pill.setBackgroundResource(
                        isDark ? R.drawable.glass_audio_lang_pill : R.drawable.glass_audio_lang_pill_light);
            }
            pill.setGravity(Gravity.CENTER);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            if (idx < total - 1) {
                lp.setMarginEnd(marginEndPx);
            }
            pill.setLayoutParams(lp);

            mInfuseAudioLanguagesContainer.addView(pill);
            idx++;
        }
    }

    private void applyVideoFileInfo(LucentArtworkCache.VideoFileInfo info) {
        if (info == null || getContext() == null)
            return;
        if (info.languages != null && !info.languages.isEmpty()) {
            renderAudioLanguagePills(info.languages);
        }
        if (mInfuseMetaResolution != null && info.resolution != null && !info.resolution.isEmpty()) {
            mInfuseMetaResolution.setText(info.resolution);
            mInfuseMetaResolution.setVisibility(View.VISIBLE);
        }
        if (mFileSize != null && info.fileSize > 0 && getActivity() != null) {
            mFileSize.setText(Formatter.formatFileSize(getActivity(), info.fileSize));
            mFileSize.setVisibility(View.VISIBLE);
        }
        if (mVideoQualityLine != null && info.quality != null && !info.quality.isEmpty()) {
            mVideoQualityLine.setText(info.quality);
            mVideoQualityLine.setVisibility(View.VISIBLE);
        }
        if (mAudioTrackTextView != null && info.audioTrackDescription != null
                && !info.audioTrackDescription.isEmpty()) {
            mAudioTrackTextView.setText(sanitizeAudioTrackDescription(info.audioTrackDescription));
            View audioRow = mRoot != null ? mRoot.findViewById(R.id.audio_row) : null;
            if (audioRow != null)
                audioRow.setVisibility(View.VISIBLE);
        }
        if (mVideoBitrateText != null) {
            if (info.bitrateMbps > 0) {
                mVideoBitrateText.setText(String.format(Locale.getDefault(), "%.1f Mbps", info.bitrateMbps));
                mVideoBitrateText.setVisibility(View.VISIBLE);
            } else {
                mVideoBitrateText.setVisibility(View.GONE);
            }
        }
        if (mVideoFpsText != null) {
            if (info.fps != null && !info.fps.isEmpty()) {
                mVideoFpsText.setText(info.fps);
                mVideoFpsText.setVisibility(View.VISIBLE);
            } else {
                mVideoFpsText.setVisibility(View.GONE);
            }
        }
        if (mVideoBitDepthText != null) {
            if (info.bitDepth != null && !info.bitDepth.isEmpty()) {
                mVideoBitDepthText.setText(info.bitDepth);
                mVideoBitDepthText.setVisibility(View.VISIBLE);
            } else {
                mVideoBitDepthText.setVisibility(View.GONE);
            }
        }
    }

    private void applyInitialDataSynchronously(Video video) {
        if (video == null || getContext() == null)
            return;

        // 1. Title
        String title = null;
        if (video instanceof Episode) {
            Episode ep = (Episode) video;
            if (ep.getShowName() != null && !ep.getShowName().trim().isEmpty()) {
                title = ep.getShowName();
            }
            if (title == null && getActivity() != null) {
                if (mShowId > 0) {
                    try (Cursor sc = getActivity().getContentResolver().query(
                            ContentUris.withAppendedId(ScraperStore.Show.URI.ID, mShowId),
                            new String[] { ScraperStore.Show.NAME }, null, null, null)) {
                        if (sc != null && sc.moveToFirst()) {
                            String sTitle = sc.getString(0);
                            if (sTitle != null && !sTitle.trim().isEmpty())
                                title = sTitle.trim();
                        }
                    } catch (Throwable ignored) {
                    }
                }
                if (title == null && ep.getEpisodeId() > 0) {
                    try (Cursor sc = getActivity().getContentResolver().query(
                            VideoStore.Video.Media.EXTERNAL_CONTENT_URI,
                            new String[] { VideoStore.Video.VideoColumns.SCRAPER_TITLE },
                            VideoStore.Video.VideoColumns.SCRAPER_EPISODE_ID + "=?",
                            new String[] { String.valueOf(ep.getEpisodeId()) }, null)) {
                        if (sc != null && sc.moveToFirst()) {
                            String sTitle = sc.getString(0);
                            if (sTitle != null && !sTitle.trim().isEmpty())
                                title = sTitle.trim();
                        }
                    } catch (Throwable ignored) {
                    }
                }
            }
        }
        if (title == null) {
            title = video.getName();
        }
        if (mInfuseHeroTitle != null && title != null && !title.isEmpty()) {
            mInfuseHeroTitle.setText(title);
            mInfuseHeroTitle.setVisibility(View.VISIBLE);
        }

        // 2. Movie/Series specific details from database object
        int year = 0;
        String plot = null;
        float rating = 0;
        long onlineId = mOnlineId;
        if (video instanceof com.archos.mediacenter.video.browser.adapters.object.Movie) {
            com.archos.mediacenter.video.browser.adapters.object.Movie m = (com.archos.mediacenter.video.browser.adapters.object.Movie) video;
            year = m.getYear();
            plot = m.getDescriptionBody();
            rating = m.getRating();
            if (onlineId <= 0) {
                onlineId = m.getOnlineId();
                if (onlineId > 0)
                    mOnlineId = onlineId;
            }
            if (mInfuseEpisodeName != null) {
                mInfuseEpisodeName.setVisibility(View.GONE);
            }
            if (mLucentEpisodesSection != null) {
                mLucentEpisodesSection.setVisibility(View.GONE);
            }
            if (!mIsCollection && mLucentCollectionMoviesSection != null) {
                mLucentCollectionMoviesSection.setVisibility(View.GONE);
            }
        } else if (video instanceof Episode) {
            Episode ep = (Episode) video;
            plot = ep.getDescriptionBody();
            rating = ep.getEpisodeRating();
            if (ep.getEpisodeDate() > 0) {
                java.util.Calendar cal = java.util.Calendar.getInstance();
                cal.setTimeInMillis(ep.getEpisodeDate());
                year = cal.get(java.util.Calendar.YEAR);
            }

            if (mInfuseEpisodeName != null) {
                mInfuseEpisodeName.setText(formatEpisodeTitle(ep));
                mInfuseEpisodeName.setVisibility(View.VISIBLE);
            }

            // Find showId
            long showId = mShowId;
            if (showId <= 0 && getActivity() != null) {
                long episodeId = ep.getEpisodeId();
                if (episodeId > 0) {
                    try (Cursor c = getActivity().getContentResolver().query(
                            VideoStore.Video.Media.EXTERNAL_CONTENT_URI,
                            new String[] { VideoStore.Video.VideoColumns.SCRAPER_SHOW_ID },
                            VideoStore.Video.VideoColumns.SCRAPER_EPISODE_ID + "=?",
                            new String[] { String.valueOf(episodeId) },
                            null)) {
                        if (c != null && c.moveToFirst()) {
                            showId = c.getLong(0);
                        }
                    } catch (Exception ignored) {
                    }
                }
            }
            if (showId <= 0 && video.getId() > 0 && getActivity() != null) {
                try (Cursor c = getActivity().getContentResolver().query(
                        VideoStore.Video.Media.EXTERNAL_CONTENT_URI,
                        new String[] { VideoStore.Video.VideoColumns.SCRAPER_SHOW_ID },
                        VideoStore.Video.VideoColumns._ID + "=?",
                        new String[] { String.valueOf(video.getId()) },
                        null)) {
                    if (c != null && c.moveToFirst()) {
                        showId = c.getLong(0);
                    }
                } catch (Exception ignored) {
                }
            }
            if (showId <= 0 && onlineId > 0 && getActivity() != null) {
                try (Cursor sc = getActivity().getContentResolver().query(
                        Uri.parse("content://" + VideoStore.AUTHORITY + "/raw/show"),
                        new String[] { "_id" },
                        "s_online_id = ?",
                        new String[] { String.valueOf(onlineId) }, null)) {
                    if (sc != null && sc.moveToFirst()) {
                        showId = sc.getLong(0);
                    }
                } catch (Exception ignored) {
                }
            }
            if (showId > 0 || onlineId > 0) {
                if (showId > 0)
                    mShowId = showId;
                if (onlineId > 0)
                    mOnlineId = onlineId;
                if (onlineId <= 0 && showId > 0 && getActivity() != null) {
                    try (Cursor sc = getActivity().getContentResolver().query(
                            ContentUris.withAppendedId(ScraperStore.Show.URI.ONLINE_ID, showId),
                            new String[] { ScraperStore.Show.ONLINE_ID },
                            null, null, null)) {
                        if (sc != null && sc.moveToFirst()) {
                            long showOnlineId = sc.getLong(0);
                            if (showOnlineId > 0) {
                                onlineId = showOnlineId;
                                mOnlineId = showOnlineId;
                            }
                        }
                    } catch (Exception ignored) {
                    }
                }
                if (mSeasonEpisodesMap.isEmpty()) {
                    loadShowEpisodes(showId > 0 ? showId : mShowId, ep.getId());
                }
            }
        }

        String initialDate = null;
        if (video instanceof Episode) {
            Episode ep = (Episode) video;
            if (ep.getEpisodeDate() > 0) {
                initialDate = formatReleaseDate(ep.getEpisodeDate(), 0);
            }
            if (initialDate == null || initialDate.isEmpty()) {
                initialDate = ep.getEpisodeDateFormatted();
            }
        } else if (video instanceof com.archos.mediacenter.video.browser.adapters.object.Movie) {
            long movieId = ((com.archos.mediacenter.video.browser.adapters.object.Movie) video).getMovieId();
            if (movieId > 0 && getActivity() != null) {
                try (Cursor mc = getActivity().getContentResolver().query(
                        ContentUris.withAppendedId(ScraperStore.Movie.URI.ID, movieId),
                        new String[] { ScraperStore.Movie.RELEASE_DATE },
                        null, null, null)) {
                    if (mc != null && mc.moveToFirst()) {
                        String rDate = mc.getString(0);
                        initialDate = formatReleaseDate(rDate, year);
                    }
                } catch (Exception ignored) {
                }
            }
            if ((initialDate == null || initialDate.isEmpty()) && video.getId() > 0 && getActivity() != null) {
                try (Cursor vc = getActivity().getContentResolver().query(
                        VideoStore.Video.Media.EXTERNAL_CONTENT_URI,
                        new String[] { VideoStore.Video.VideoColumns.SCRAPER_M_RELEASE_DATE },
                        VideoStore.Video.VideoColumns._ID + "=?",
                        new String[] { String.valueOf(video.getId()) },
                        null)) {
                    if (vc != null && vc.moveToFirst()) {
                        String rDate = vc.getString(0);
                        initialDate = formatReleaseDate(rDate, year);
                    }
                } catch (Exception ignored) {
                }
            }
        }
        if (video instanceof Episode) {
            long sOnlineId = mOnlineId > 0 ? mOnlineId : mShowId;
            String sRange = LucentArtworkCache.getSeriesYearRange(getActivity(), sOnlineId, year);
            if (sRange != null && !sRange.isEmpty()) {
                initialDate = sRange;
            } else {
                initialDate = formatYear(initialDate, year);
            }
        } else {
            initialDate = formatFullReleaseDate(initialDate, year);
        }

        if (mInfuseMetaDate != null) {
            if (initialDate != null && !initialDate.isEmpty()) {
                mInfuseMetaDate.setText(initialDate);
                mInfuseMetaDate.setVisibility(View.VISIBLE);
            } else {
                mInfuseMetaDate.setVisibility(View.GONE);
            }
        }
        if (mInfuseMetaDuration != null) {
            if (!(video instanceof Episode) && video.getDurationMs() > 0) {
                mInfuseMetaDuration.setText(formatDurationHrMin(video.getDurationMs()));
                mInfuseMetaDuration.setVisibility(View.VISIBLE);
            } else if (video instanceof Episode) {
                if (mOnlineId > 0 && (mInfuseMetaDuration.getVisibility() != View.VISIBLE
                        || TextUtils.isEmpty(mInfuseMetaDuration.getText()))) {
                    updateSeriesTotalDuration(mOnlineId);
                }
            } else {
                mInfuseMetaDuration.setVisibility(View.GONE);
            }
        }
        if (mInfuseSynopsis != null && plot != null && !plot.isEmpty()) {
            mInfuseSynopsis.setText(plot);
            mInfuseSynopsis.setVisibility(View.VISIBLE);
            mInfuseSynopsis.setMaxLines(2);
            mInfuseSynopsis.setEllipsize(TextUtils.TruncateAt.END);
            mIsSynopsisExpanded = false;
        }

        // Resolution (Immediate from DB definition / cached info)
        String initialRes = null;
        if (video != null) {
            int def = video.getNormalizedDefinition();
            if (def == VideoStore.Video.VideoColumns.ARCHOS_DEFINITION_4K) {
                initialRes = "4K";
            } else if (def == VideoStore.Video.VideoColumns.ARCHOS_DEFINITION_1080P) {
                initialRes = "1080p";
            } else if (def == VideoStore.Video.VideoColumns.ARCHOS_DEFINITION_720P) {
                initialRes = "720p";
            } else if (def == VideoStore.Video.VideoColumns.ARCHOS_DEFINITION_SD) {
                initialRes = "SD";
            }
        }
        if (initialRes == null || initialRes.isEmpty()) {
            LucentArtworkCache.VideoFileInfo cachedFi = LucentArtworkCache.getVideoFileInfo(getActivity(),
                    video.getFilePath(), video.getSize());
            if (cachedFi != null && cachedFi.resolution != null && !cachedFi.resolution.isEmpty()) {
                initialRes = cachedFi.resolution;
            }
        }
        if (initialRes == null || initialRes.isEmpty()) {
            initialRes = getResolutionString(video.getMetadata());
        }
        if (mInfuseMetaResolution != null && initialRes != null && !initialRes.isEmpty()) {
            mInfuseMetaResolution.setText(initialRes);
            mInfuseMetaResolution.setVisibility(View.VISIBLE);
        }

        // 3. Play button state
        updateInfusePlayButton(video);

        // 4. Hero Backdrop / Shimmer / Logo / Cert / Ratings / Cast
        boolean isTablet = (getResources().getConfiguration().smallestScreenWidthDp >= 600);
        boolean isMobilePortrait = mIsPortraitMode && !isTablet;
        String artType = (video instanceof Episode) ? "tv" : "movie";

        if (onlineId > 0) {
            int cachedColor = LucentArtworkCache.getThemeColor(getActivity(), artType, onlineId);
            if (cachedColor != 0) {
                applyPageThemeColor(cachedColor);
            }
            String cachedHero = LucentArtworkCache.getHeroUrl(getActivity(), artType, onlineId, isMobilePortrait);
            if (cachedHero != null) {
                if (mHeroShimmerScan != null)
                    mHeroShimmerScan.stopScan();
                if (mApplicationBackdrop != null) {
                    Picasso.get().load(cachedHero).into(mApplicationBackdrop);
                    mApplicationBackdrop.setAlpha(1.0f);
                }
            } else {
                if (mHeroShimmerScan != null)
                    mHeroShimmerScan.startScan();
            }

            String cachedLogo = LucentArtworkCache.getLogoUrl(getActivity(), artType, onlineId);
            Context directCtx = getActivity() != null ? getActivity().getApplicationContext() : null;
            if (cachedLogo == null && onlineId > 0 && directCtx != null) {
                String docKey = (artType.equals("movie") ? "movie_" : "tv_") + onlineId;
                Map<String, Object> catDoc = com.archos.mediacenter.video.sync.FirebaseSyncManager
                        .getInstance(directCtx).getCatalogDocSync(docKey);
                if (catDoc != null) {
                    Object lg = catDoc.get("logo");
                    if (lg == null) {
                        Object logosObj = catDoc.get("logos");
                        if (logosObj instanceof List && !((List<?>) logosObj).isEmpty()) {
                            lg = ((List<?>) logosObj).get(0);
                        }
                    }
                    if (lg != null && !String.valueOf(lg).trim().isEmpty()
                            && !"null".equalsIgnoreCase(String.valueOf(lg))) {
                        String fullLogo = String.valueOf(lg).trim();
                        if (fullLogo.startsWith("/"))
                            fullLogo = "https://image.tmdb.org/t/p/w500" + fullLogo;
                        cachedLogo = fullLogo;
                        LucentArtworkCache.setLogoUrl(getActivity(), artType, onlineId, cachedLogo);
                    }
                }
            }
            if (cachedLogo != null && mInfuseHeroLogo != null) {
                Picasso.get().load(cachedLogo).into(mInfuseHeroLogo);
                mInfuseHeroLogo.setVisibility(View.VISIBLE);
                if (mInfuseHeroTitle != null)
                    mInfuseHeroTitle.setVisibility(View.GONE);
            }

            String cachedCert = LucentArtworkCache.getContentRating(getActivity(), artType, onlineId);
            if (cachedCert != null && mInfuseMetaAge != null) {
                mInfuseMetaAge.setText(cachedCert);
                mInfuseMetaAge.setVisibility(View.VISIBLE);
            }

            if ((mOriginalLanguage == null || mOriginalLanguage.isEmpty()
                    || "und".equalsIgnoreCase(mOriginalLanguage)) && video.getId() > 0 && getActivity() != null) {
                try (Cursor lc = getActivity().getContentResolver().query(
                        VideoStore.Video.Media.EXTERNAL_CONTENT_URI,
                        new String[] { VideoStore.Video.VideoColumns.SCRAPER_ORIGINAL_LANGUAGE },
                        VideoStore.Video.VideoColumns._ID + "=?",
                        new String[] { String.valueOf(video.getId()) }, null)) {
                    if (lc != null && lc.moveToFirst()) {
                        mOriginalLanguage = lc.getString(0);
                    }
                } catch (Throwable ignored) {
                }
            }
            if ((mOriginalLanguage == null || mOriginalLanguage.isEmpty()
                    || "und".equalsIgnoreCase(mOriginalLanguage)) && video instanceof Episode && onlineId > 0) {
                refreshOriginalLanguageFromCatalog(onlineId);
            }

            // Genres (Immediate cached / direct DB query)
            String initialGenres = null;
            if (onlineId > 0) {
                initialGenres = LucentArtworkCache.getGenres(getActivity(), artType, onlineId);
            }
            if (initialGenres == null || initialGenres.isEmpty()) {
                if (video instanceof com.archos.mediacenter.video.browser.adapters.object.Movie) {
                    long movieId = ((com.archos.mediacenter.video.browser.adapters.object.Movie) video).getMovieId();
                    if (movieId > 0 && getActivity() != null) {
                        try (Cursor c = getActivity().getContentResolver().query(
                                ContentUris.withAppendedId(ScraperStore.Movie.URI.ID, movieId),
                                new String[] { ScraperStore.Movie.GERNES_FORMATTED },
                                null, null, null)) {
                            if (c != null && c.moveToFirst()) {
                                initialGenres = c.getString(0);
                            }
                        } catch (Exception ignored) {
                        }
                    }
                } else if (video instanceof Episode) {
                    long showId = mShowId;
                    if (showId <= 0) {
                        long episodeId = ((Episode) video).getEpisodeId();
                        if (episodeId > 0 && getActivity() != null) {
                            try (Cursor c = getActivity().getContentResolver().query(
                                    VideoStore.Video.Media.EXTERNAL_CONTENT_URI,
                                    new String[] { VideoStore.Video.VideoColumns.SCRAPER_SHOW_ID },
                                    VideoStore.Video.VideoColumns.SCRAPER_EPISODE_ID + "=?",
                                    new String[] { String.valueOf(episodeId) },
                                    null)) {
                                if (c != null && c.moveToFirst()) {
                                    showId = c.getLong(0);
                                }
                            } catch (Exception ignored) {
                            }
                        }
                    }
                    if (showId > 0 && getActivity() != null) {
                        try (Cursor gc = getActivity().getContentResolver().query(
                                ContentUris.withAppendedId(ScraperStore.Show.URI.ID, showId),
                                new String[] { ScraperStore.Show.GERNES_FORMATTED },
                                null, null, null)) {
                            if (gc != null && gc.moveToFirst()) {
                                initialGenres = gc.getString(0);
                            }
                        } catch (Exception ignored) {
                        }
                    }
                }
                if ((initialGenres == null || initialGenres.isEmpty()) && onlineId > 0 && directCtx != null) {
                    String docKey = (artType.equals("movie") ? "movie_" : "tv_") + onlineId;
                    Map<String, Object> catDoc = com.archos.mediacenter.video.sync.FirebaseSyncManager
                            .getInstance(directCtx).getCatalogDocSync(docKey);
                    if (catDoc != null) {
                        if (catDoc.containsKey("genreIds") && catDoc.get("genreIds") instanceof List) {
                            initialGenres = com.archos.mediacenter.video.sync.TmdbGenreLookup
                                    .formatGenreIds((List<?>) catDoc.get("genreIds"));
                        } else if (catDoc.containsKey("genres")) {
                            Object gObj = catDoc.get("genres");
                            if (gObj instanceof List)
                                initialGenres = com.archos.mediacenter.video.sync.TmdbGenreLookup
                                        .formatGenreIds((List<?>) gObj);
                            else if (gObj != null)
                                initialGenres = String.valueOf(gObj);
                        }
                    }
                }
                if (initialGenres != null && !initialGenres.isEmpty() && onlineId > 0) {
                    LucentArtworkCache.setGenres(getActivity(), artType, onlineId, initialGenres);
                }
            }
            if (initialGenres != null && !initialGenres.isEmpty()) {
                if (mInfuseMetaGenre != null) {
                    mInfuseMetaGenre.setText(initialGenres);
                    mInfuseMetaGenre.setSingleLine(true);
                    mInfuseMetaGenre.setEllipsize(TextUtils.TruncateAt.END);
                    mInfuseMetaGenre.setVisibility(View.VISIBLE);
                }
                populateGenrePills(initialGenres);
            }

            if (mIMDBId == null || mIMDBId.isEmpty()) {
                mIMDBId = LucentArtworkCache.getImdbId(getActivity(), artType, onlineId);
            }
            if (mIMDBId != null && !mIMDBId.isEmpty()) {
                LucentArtworkCache.CriticRatings r = LucentArtworkCache.getRatings(getActivity(), mIMDBId, year);
                if (r == null)
                    r = LucentArtworkCache.getStaleRatings(getActivity(), mIMDBId);
                mSeriesCriticRatings = r;
                updateCriticRatings(r, rating);
            }

            List<String[]> cachedCast = LucentArtworkCache.getCast(getActivity(), artType, onlineId);
            if (cachedCast != null && !cachedCast.isEmpty()) {
                List<CastMember> cmList = new ArrayList<>();
                for (String[] c : cachedCast) {
                    cmList.add(new CastMember(c[0], c[1], c[2]));
                }
                mSeriesCastMembers = cmList;
                if (!(video instanceof Episode)) {
                    populateCastAndCrew(cmList, null, null);
                }
            }
        } else {
            if (mHeroShimmerScan != null)
                mHeroShimmerScan.startScan();
        }

        // 5. File Info & Audio Language Pills from persistent cache
        LucentArtworkCache.VideoFileInfo fileInfo = LucentArtworkCache.getVideoFileInfo(getActivity(),
                video.getFilePath(), video.getSize());
        if (fileInfo != null) {
            applyVideoFileInfo(fileInfo);
        }
    }

    public static String getCleanLanguageLabel(String langCode, String trackName) {
        // 1. Try ISO language code first (e.g. "hin", "eng", "hi", "en", "fra", "spa",
        // "tam", "tel")
        if (langCode != null && !langCode.trim().isEmpty() && !"und".equalsIgnoreCase(langCode.trim())) {
            String trimmed = langCode.trim().toLowerCase(Locale.ROOT);
            try {
                Locale loc = new Locale(trimmed);
                String display = loc.getDisplayLanguage(Locale.ENGLISH);
                if (display != null && !display.isEmpty() && !display.equalsIgnoreCase(trimmed)) {
                    return capitalize(display);
                }
            } catch (Exception ignored) {
            }
            if (trimmed.equals("hin") || trimmed.equals("hi"))
                return "Hindi";
            if (trimmed.equals("eng") || trimmed.equals("en"))
                return "English";
            if (trimmed.equals("tam") || trimmed.equals("ta"))
                return "Tamil";
            if (trimmed.equals("tel") || trimmed.equals("te"))
                return "Telugu";
            if (trimmed.equals("kan") || trimmed.equals("kn"))
                return "Kannada";
            if (trimmed.equals("mal") || trimmed.equals("ml"))
                return "Malayalam";
            if (trimmed.equals("pan") || trimmed.equals("pa") || trimmed.equals("pun"))
                return "Punjabi";
            if (trimmed.equals("ben") || trimmed.equals("bn"))
                return "Bengali";
            if (trimmed.equals("mar") || trimmed.equals("mr"))
                return "Marathi";
            if (trimmed.equals("guj") || trimmed.equals("gu"))
                return "Gujarati";
            if (trimmed.equals("urd") || trimmed.equals("ur"))
                return "Urdu";
            if (trimmed.equals("spa") || trimmed.equals("es"))
                return "Spanish";
            if (trimmed.equals("fra") || trimmed.equals("fre") || trimmed.equals("fr"))
                return "French";
            if (trimmed.equals("deu") || trimmed.equals("ger") || trimmed.equals("de"))
                return "German";
            if (trimmed.equals("ita") || trimmed.equals("it"))
                return "Italian";
            if (trimmed.equals("jpn") || trimmed.equals("ja"))
                return "Japanese";
            if (trimmed.equals("kor") || trimmed.equals("ko"))
                return "Korean";
            if (trimmed.equals("zho") || trimmed.equals("chi") || trimmed.equals("zh"))
                return "Chinese";
            if (trimmed.equals("rus") || trimmed.equals("ru"))
                return "Russian";
            if (trimmed.equals("por") || trimmed.equals("pt"))
                return "Portuguese";
            if (trimmed.equals("ara") || trimmed.equals("ar"))
                return "Arabic";
        }

        // 2. Fallback to track name heuristic matching (e.g., "hi_movieverse", "Hindi
        // AAC1", "English DD5.1")
        if (trackName != null && !trackName.trim().isEmpty()) {
            String lower = trackName.toLowerCase(Locale.ROOT);
            if (lower.contains("hindi") || lower.matches(".*\\bhi\\b.*") || lower.startsWith("hi_")
                    || lower.contains("_hi_") || lower.contains(".hi."))
                return "Hindi";
            if (lower.contains("english") || lower.matches(".*\\ben\\b.*") || lower.startsWith("en_")
                    || lower.contains("_en_") || lower.contains(".en."))
                return "English";
            if (lower.contains("tamil") || lower.matches(".*\\btam\\b.*") || lower.startsWith("ta_"))
                return "Tamil";
            if (lower.contains("telugu") || lower.matches(".*\\btel\\b.*") || lower.startsWith("te_"))
                return "Telugu";
            if (lower.contains("kannada") || lower.matches(".*\\bkan\\b.*"))
                return "Kannada";
            if (lower.contains("malayalam") || lower.matches(".*\\bmal\\b.*"))
                return "Malayalam";
            if (lower.contains("punjabi") || lower.matches(".*\\bpun\\b.*"))
                return "Punjabi";
            if (lower.contains("bengali") || lower.matches(".*\\bben\\b.*"))
                return "Bengali";
            if (lower.contains("marathi") || lower.matches(".*\\bmar\\b.*"))
                return "Marathi";
            if (lower.contains("gujarati") || lower.matches(".*\\bguj\\b.*"))
                return "Gujarati";
            if (lower.contains("urdu") || lower.matches(".*\\burd\\b.*"))
                return "Urdu";
            if (lower.contains("spanish") || lower.contains("espanol") || lower.startsWith("es_"))
                return "Spanish";
            if (lower.contains("french") || lower.contains("francais") || lower.startsWith("fr_"))
                return "French";
            if (lower.contains("german") || lower.contains("deutsch") || lower.startsWith("de_"))
                return "German";
            if (lower.contains("italian") || lower.contains("italiano") || lower.startsWith("it_"))
                return "Italian";
            if (lower.contains("japanese") || lower.startsWith("ja_") || lower.contains("jap"))
                return "Japanese";
            if (lower.contains("korean") || lower.startsWith("ko_") || lower.contains("kor"))
                return "Korean";
            if (lower.contains("chinese") || lower.startsWith("zh_"))
                return "Chinese";
            if (lower.contains("russian") || lower.startsWith("ru_"))
                return "Russian";
            if (lower.contains("portuguese") || lower.startsWith("pt_"))
                return "Portuguese";
            if (lower.contains("arabic") || lower.startsWith("ar_"))
                return "Arabic";

            String cleaned = trackName.replaceAll(
                    "(?i)(aac\\d*|ac3|dts(-hd)?|eac3|ddp?|5\\.1|7\\.1|2\\.0|stereo|ch|kbps|truehd|atmos|movieverse)",
                    "").trim();
            if (!cleaned.isEmpty() && cleaned.length() < 20) {
                return capitalize(cleaned);
            }
        }

        return null;
    }

    private void applyWatchedStateChange(boolean watched) {
        if (mCurrentVideo != null) {
            mCurrentVideo.setWatched(watched);
            mCurrentVideo.setResumeMs(0);
        }
        updateWatchedStatus();
        if (mEpisodesAdapter != null) {
            mEpisodesAdapter.notifyDataSetChanged();
        }
        updateInfusePlayButton(mCurrentVideo);
    }

    private void updateInfusePlayButton(Video video) {
        if (mInfusePlayButton == null || mInfusePlayText == null)
            return;
        ViewCompat.setElevation(mInfusePlayButton, dpToPx(2));
        int resumeMs = 0;
        if (video != null) {
            if (video.getResumeMs() > 0)
                resumeMs = video.getResumeMs();
            else if (video.getRemoteResumeMs() > 0)
                resumeMs = video.getRemoteResumeMs();
        }
        int durationMs = video != null ? video.getDurationMs() : 0;
        if (resumeMs > 0) {
            mInfusePlayButton.setBackgroundResource(R.drawable.glass_infuse_play_resume_bg);
            mInfusePlayText.setTextColor(Color.parseColor("#1C1D21"));
            mInfusePlayText.setShadowLayer(0, 0, 0, 0);

            int totalSeconds = resumeMs / 1000;
            int hours = totalSeconds / 3600;
            int minutes = (totalSeconds % 3600) / 60;
            int seconds = totalSeconds % 60;
            String timeStr = String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds);

            SpannableStringBuilder ssb = new SpannableStringBuilder();
            ssb.append("Resume ");
            ssb.setSpan(new StyleSpan(Typeface.BOLD), 0, ssb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            int timeStart = ssb.length();
            ssb.append(timeStr);
            ssb.setSpan(new StyleSpan(Typeface.NORMAL), timeStart, ssb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);

            mInfusePlayText.setText(ssb);

            float fraction = durationMs > 0 ? Math.max(0.02f, Math.min(1.0f, (float) resumeMs / durationMs)) : 0.05f;
            final int level = Math.round(fraction * 10000);

            Drawable bg = mInfusePlayButton.getBackground();
            if (bg instanceof RippleDrawable) {
                Drawable clip = ((RippleDrawable) bg).findDrawableByLayerId(R.id.resume_progress_clip);
                if (clip != null) {
                    clip.setLevel(level);
                }
            }
            mInfusePlayButton.post(() -> {
                Drawable b = mInfusePlayButton.getBackground();
                if (b instanceof RippleDrawable) {
                    Drawable clip = ((RippleDrawable) b).findDrawableByLayerId(R.id.resume_progress_clip);
                    if (clip != null) {
                        clip.setLevel(level);
                    }
                }
                mInfusePlayButton.invalidate();
            });

            if (mInfusePlayProgressFill != null) {
                mInfusePlayProgressFill.setVisibility(View.GONE);
            }
        } else {
            boolean isWatched = (video != null && video.isWatched());
            mInfusePlayButton.setBackgroundResource(
                    isWatched ? R.drawable.glass_infuse_hero_play : R.drawable.glass_infuse_hero_play_unwatched);
            mInfusePlayText.setTextColor(Color.parseColor("#1C1D21"));
            SpannableStringBuilder ssb = new SpannableStringBuilder("Play");
            ssb.setSpan(new StyleSpan(Typeface.BOLD), 0, ssb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            mInfusePlayText.setText(ssb);
            mInfusePlayText.setShadowLayer(0, 0, 0, 0);
            if (mInfusePlayProgressFill != null) {
                mInfusePlayProgressFill.setVisibility(View.GONE);
            }
        }
    }

    private static String capitalize(String str) {
        if (str == null || str.isEmpty())
            return "";
        return Character.toUpperCase(str.charAt(0)) + str.substring(1);
    }

    private static String formatEpisodeTitle(Episode ep) {
        if (ep == null)
            return "";
        String epName = ep.getEpisodeName();
        int season = ep.getSeasonNumber();
        int episode = ep.getEpisodeNumber();
        if (epName != null && !epName.trim().isEmpty()) {
            return String.format(Locale.US, "S%02d • E%02d - %s", season, episode, epName.trim());
        } else {
            return String.format(Locale.US, "S%02d • E%02d", season, episode);
        }
    }

    private static final SimpleDateFormat S_DISPLAY_DATE_FORMAT = new SimpleDateFormat("d MMM yyyy", Locale.US);

    public static String formatFullReleaseDate(String dateStr, int fallbackYear) {
        if (dateStr != null && !dateStr.trim().isEmpty()) {
            String s = dateStr.trim();
            try {
                long val = Long.parseLong(s);
                if (val > 3000) {
                    java.util.Calendar cal = java.util.Calendar.getInstance();
                    cal.setTimeInMillis(val > 10000000000L ? val : val * 1000L);
                    return S_DISPLAY_DATE_FORMAT.format(cal.getTime());
                } else if (val >= 1800 && val <= 2100) {
                    return String.valueOf(val);
                }
            } catch (Exception ignored) {
            }

            try {
                SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
                Date d = sdf.parse(s);
                if (d != null) {
                    return S_DISPLAY_DATE_FORMAT.format(d);
                }
            } catch (Exception ignored) {
            }

            try {
                SimpleDateFormat sdf = new SimpleDateFormat("d MMM yyyy", Locale.US);
                Date d = sdf.parse(s);
                if (d != null) {
                    return S_DISPLAY_DATE_FORMAT.format(d);
                }
            } catch (Exception ignored) {
            }
        }
        if (fallbackYear > 0) {
            return String.valueOf(fallbackYear);
        }
        return "";
    }

    public static String formatYear(String dateStr, int fallbackYear) {
        if (dateStr != null && !dateStr.trim().isEmpty()) {
            String s = dateStr.trim();
            try {
                long val = Long.parseLong(s);
                if (val > 3000) {
                    java.util.Calendar cal = java.util.Calendar.getInstance();
                    cal.setTimeInMillis(val > 10000000000L ? val : val * 1000L);
                    return String.valueOf(cal.get(java.util.Calendar.YEAR));
                } else if (val > 0) {
                    return String.valueOf(val);
                }
            } catch (Exception ignored) {
            }

            try {
                SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
                Date d = sdf.parse(s);
                if (d != null) {
                    java.util.Calendar cal = java.util.Calendar.getInstance();
                    cal.setTime(d);
                    return String.valueOf(cal.get(java.util.Calendar.YEAR));
                }
            } catch (Exception ignored) {
            }

            try {
                SimpleDateFormat sdf = new SimpleDateFormat("d MMM yyyy", Locale.US);
                Date d = sdf.parse(s);
                if (d != null) {
                    java.util.Calendar cal = java.util.Calendar.getInstance();
                    cal.setTime(d);
                    return String.valueOf(cal.get(java.util.Calendar.YEAR));
                }
            } catch (Exception ignored) {
            }

            java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\b(19\\d{2}|20\\d{2})\\b").matcher(s);
            if (m.find()) {
                return m.group(1);
            }
        }
        if (fallbackYear > 0) {
            return String.valueOf(fallbackYear);
        }
        return "";
    }

    private static String formatReleaseDate(Date date, int fallbackYear) {
        if (date != null && date.getTime() > 0) {
            try {
                return S_DISPLAY_DATE_FORMAT.format(date);
            } catch (Exception ignored) {
            }
        }
        if (fallbackYear > 0) {
            return String.valueOf(fallbackYear);
        }
        return "";
    }

    private static String formatReleaseDate(long timeMs, int fallbackYear) {
        if (timeMs > 0) {
            try {
                return S_DISPLAY_DATE_FORMAT.format(new Date(timeMs));
            } catch (Exception ignored) {
            }
        }
        if (fallbackYear > 0) {
            return String.valueOf(fallbackYear);
        }
        return "";
    }

    private static String formatReleaseDate(String dateStr, int fallbackYear) {
        if (dateStr != null && !dateStr.trim().isEmpty()) {
            String s = dateStr.trim();
            try {
                long val = Long.parseLong(s);
                if (val > 3000) {
                    java.util.Calendar cal = java.util.Calendar.getInstance();
                    cal.setTimeInMillis(val > 10000000000L ? val : val * 1000L);
                    return S_DISPLAY_DATE_FORMAT.format(cal.getTime());
                }
            } catch (Exception ignored) {
            }
            try {
                SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
                Date d = sdf.parse(s);
                if (d != null) {
                    return S_DISPLAY_DATE_FORMAT.format(d);
                }
            } catch (Exception ignored) {
                return formatYear(s, fallbackYear);
            }
        }
        if (fallbackYear > 0) {
            return String.valueOf(fallbackYear);
        }
        return "";
    }

    private void selectEpisode(Episode ep) {
        selectEpisode(ep, false);
    }

    private void selectEpisode(Episode ep, boolean smoothScroll) {
        if (ep == null)
            return;
        if (smoothScroll) {
            mAutoSelectDefaultEpisode = false;
            mAutoSelectConsumed = true;
        }
        mCurrentVideo = ep;
        mSelectedEpisodeId = ep.getId();

        // 1. Episode title just below series title/logo: S01 • E02 - Name
        if (mInfuseEpisodeName != null) {
            mInfuseEpisodeName.setText(formatEpisodeTitle(ep));
            mInfuseEpisodeName.setVisibility(View.VISIBLE);
        }

        // 2. Duration per episode (with fallback to show default / cached info)
        long durMs = ep.getDurationMs();
        if (durMs <= 0) {
            LucentArtworkCache.VideoFileInfo cachedFi = LucentArtworkCache.getVideoFileInfo(getActivity(),
                    ep.getFilePath(), ep.getSize());
            if (cachedFi != null && cachedFi.durationMs > 0) {
                durMs = cachedFi.durationMs;
                ep.setDuration((int) durMs);
            } else if (mDefaultShowEpisodeDuration > 0) {
                durMs = mDefaultShowEpisodeDuration;
            }
        }
        if (mInfuseMetaDuration != null && (mInfuseMetaDuration.getVisibility() != View.VISIBLE
                || TextUtils.isEmpty(mInfuseMetaDuration.getText())) && mOnlineId > 0) {
            updateSeriesTotalDuration(mOnlineId);
        }

        // Asynchronously probe duration if episode duration is not known yet
        if (ep.getDurationMs() <= 0 && ep.getFilePath() != null && getActivity() != null) {
            final long epVideoId = ep.getId();
            final String filePath = ep.getFilePath();
            AsyncTask.THREAD_POOL_EXECUTOR.execute(() -> {
                long probedMs = 0;
                try {
                    android.media.MediaMetadataRetriever retriever = new android.media.MediaMetadataRetriever();
                    if (filePath.startsWith("http://") || filePath.startsWith("https://")) {
                        retriever.setDataSource(filePath, new java.util.HashMap<>());
                    } else if (filePath.startsWith("content://") || filePath.startsWith("file://")) {
                        Context c = getContext();
                        if (c != null)
                            retriever.setDataSource(c, Uri.parse(filePath));
                    } else {
                        retriever.setDataSource(filePath);
                    }
                    String dur = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION);
                    if (dur != null)
                        probedMs = Long.parseLong(dur);
                    retriever.release();
                } catch (Throwable ignored) {
                }
                if (probedMs > 0) {
                    final long finalDur = probedMs;
                    ep.setDuration((int) finalDur);
                    if (mDefaultShowEpisodeDuration <= 0) {
                        mDefaultShowEpisodeDuration = finalDur;
                    }
                    Context c = getActivity();
                    if (c != null && epVideoId > 0) {
                        try {
                            ContentValues cv = new ContentValues();
                            cv.put(VideoStore.Video.VideoColumns.DURATION, (int) finalDur);
                            c.getContentResolver().update(
                                    VideoStore.Video.Media.EXTERNAL_CONTENT_URI,
                                    cv,
                                    VideoStore.Video.VideoColumns._ID + "=?",
                                    new String[] { String.valueOf(epVideoId) });
                        } catch (Exception ignored) {
                        }
                    }
                    if (isAdded() && getActivity() != null) {
                        getActivity().runOnUiThread(() -> {
                            if (mCurrentVideo != null && mCurrentVideo.getId() == epVideoId) {
                                if (mInfuseMetaDuration != null) {
                                    mInfuseMetaDuration.setVisibility(View.GONE);
                                }
                            }
                        });
                    }
                }
            });
        }

        // 3. Series Year Range (avoids flashing full episode date before updateMetadata
        // runs)
        if (mInfuseMetaDate != null) {
            long sOnlineId = mOnlineId > 0 ? mOnlineId : mShowId;
            String displayDate = LucentArtworkCache.getSeriesYearRange(getActivity(), sOnlineId, 0);
            if (displayDate == null || displayDate.isEmpty()) {
                String epDate = null;
                if (ep.getEpisodeDate() > 0) {
                    epDate = formatReleaseDate(ep.getEpisodeDate(), 0);
                }
                if (epDate == null || epDate.isEmpty()) {
                    epDate = ep.getEpisodeDateFormatted();
                }
                displayDate = formatYear(epDate, 0);
            }
            if (displayDate != null && !displayDate.isEmpty()) {
                mInfuseMetaDate.setText(displayDate);
                mInfuseMetaDate.setVisibility(View.VISIBLE);
            } else {
                mInfuseMetaDate.setVisibility(View.GONE);
            }
        }

        // 4. Resolution per episode
        if (mInfuseMetaResolution != null) {
            String resStr = getResolutionString(ep.getMetadata());
            if (resStr.isEmpty()) {
                int def = ep.getGuessedDefinition();
                if (def == 2)
                    resStr = "1080p";
                else if (def == 1)
                    resStr = "720p";
                else if (def == 3)
                    resStr = "4K";
                else if (def == 0)
                    resStr = "SD";
            }
            if (!resStr.isEmpty()) {
                mInfuseMetaResolution.setText(resStr);
                mInfuseMetaResolution.setVisibility(View.VISIBLE);
            } else {
                mInfuseMetaResolution.setVisibility(View.GONE);
            }
        }

        // 5. Episode Content Rating / Age badge (e.g. TV-MA, PG-13)
        String epAge = ep.getContentRating();
        if (epAge == null || epAge.trim().isEmpty()) {
            if (mTags != null && mTags.getContentRating() != null && !mTags.getContentRating().trim().isEmpty()) {
                epAge = mTags.getContentRating().trim();
            } else if (getActivity() != null) {
                epAge = LucentArtworkCache.getContentRating(getActivity(), "tv", mOnlineId);
            }
        }
        if (mInfuseMetaAge != null) {
            if (epAge != null && !epAge.trim().isEmpty()) {
                mInfuseMetaAge.setText(epAge.trim());
                mInfuseMetaAge.setVisibility(View.VISIBLE);
            } else {
                mInfuseMetaAge.setVisibility(View.GONE);
            }
        }

        // 6. Episode Ratings (TMDb episode rating + Critic ratings per episode)
        float epRating = ep.getEpisodeRating();
        if (epRating <= 0 && mTags != null && mTags.getRating() > 0) {
            epRating = mTags.getRating();
        }
        final float finalEpRating = epRating;
        final long currentEpId = ep.getId();

        LucentArtworkCache.CriticRatings epCritic = null;
        if (mIMDBId != null && !mIMDBId.isEmpty() && getActivity() != null) {
            epCritic = LucentArtworkCache.getEpisodeRatings(getActivity(), mIMDBId, ep.getSeasonNumber(),
                    ep.getEpisodeNumber());
        }
        if (epCritic != null) {
            updateCriticRatings(epCritic, finalEpRating);
        } else {
            updateCriticRatings(mSeriesCriticRatings, finalEpRating);
            if (mIMDBId != null && !mIMDBId.isEmpty() && getActivity() != null) {
                LucentArtworkCache.fetchEpisodeRatingsAsync(getActivity(), mIMDBId, ep.getSeasonNumber(),
                        ep.getEpisodeNumber(), ratings -> {
                            if (ratings != null && isAdded() && getActivity() != null) {
                                getActivity().runOnUiThread(() -> {
                                    if (mCurrentVideo != null && mCurrentVideo.getId() == currentEpId) {
                                        updateCriticRatings(ratings, finalEpRating);
                                    }
                                });
                            }
                        });
            }
        }

        // 7. Episode synopsis
        String epPlot = ep.getDescriptionBody();
        if (epPlot != null && !epPlot.trim().isEmpty()) {
            if (mInfuseSynopsis != null) {
                mInfuseSynopsis.setText(epPlot);
                mInfuseSynopsis.setVisibility(View.VISIBLE);
                mInfuseSynopsis.setMaxLines(2);
                mInfuseSynopsis.setEllipsize(TextUtils.TruncateAt.END);
                mIsSynopsisExpanded = false;
            }
        }

        // 8. Update play button for this episode
        updateInfusePlayButton(ep);

        // 9. Update watched status & action buttons
        updateWatchedStatus();
        updateActionButtons();
        updateGenericButtonAction();
        updateInfuseDownloadButton();
        updateInfuseStarButton();

        // 10. Update bottom file name & path
        if (mFileNameTextView != null) {
            mFileNameTextView.setText(ep.getFilenameNonCryptic());
        }
        if (mFilePathTextView != null) {
            mFilePathTextView.setText(VideoInfoCommonClass.getParentPath(ep));
        }

        // 11. Update bottom file info (size, quality line, audio tracks, bitrate, fps,
        // language pills)
        if (mFileSize != null && ep.getSize() > 0 && getActivity() != null) {
            mFileSize.setText(android.text.format.Formatter.formatFileSize(getActivity(), ep.getSize()));
            mFileSize.setVisibility(View.VISIBLE);
        }
        if (ep.getMetadata() != null) {
            setFileInfo(ep.getMetadata());
        } else if (mVideoMetadateCache.containsKey(ep.getFilePath())) {
            setFileInfo(mVideoMetadateCache.get(ep.getFilePath()));
        } else {
            LucentArtworkCache.VideoFileInfo fileInfo = LucentArtworkCache.getVideoFileInfo(getActivity(),
                    ep.getFilePath(), ep.getSize());
            if (fileInfo != null) {
                applyVideoFileInfo(fileInfo);
            }
        }

        // 12. Trigger asynchronous metadata inspection for this episode file
        startAsyncTasks();

        // 13. Auto-scroll episode card to left/start
        final int targetPos = mCurrentSeasonEpisodes.indexOf(ep);
        if (targetPos >= 0 && mEpisodesRecyclerView != null) {
            scrollEpisodeToStart(targetPos, smoothScroll);
        }

        // 14. Update adapter highlight
        if (mEpisodesAdapter != null) {
            mEpisodesAdapter.notifyDataSetChanged();
        }
        if (mSourceWidgetAdapter != null) {
            mSourceWidgetAdapter.notifyDataSetChanged();
        }

        // 15. Episode-specific Cast & Crew (Director, Guest Stars, Episode Cast)
        final long epCastVideoId = ep.getId();
        if (mOnlineId > 0 && getActivity() != null) {
            List<String[]> cachedEpCast = LucentArtworkCache.getEpisodeCast(getActivity(), mOnlineId,
                    ep.getSeasonNumber(), ep.getEpisodeNumber());
            if (cachedEpCast != null && !cachedEpCast.isEmpty()) {
                List<CastMember> cmList = new ArrayList<>();
                for (String[] c : cachedEpCast) {
                    cmList.add(new CastMember(c[0], c[1], c[2]));
                }
                populateCastAndCrew(cmList, null, null);
            } else {
                if (mSeriesCastMembers != null && !mSeriesCastMembers.isEmpty()) {
                    populateCastAndCrew(mSeriesCastMembers, null, null);
                }
                LucentArtworkCache.fetchEpisodeCastAsync(getActivity(), mOnlineId, ep.getSeasonNumber(),
                        ep.getEpisodeNumber(), epCast -> {
                            if (epCast != null && !epCast.isEmpty() && isAdded() && getActivity() != null) {
                                getActivity().runOnUiThread(() -> {
                                    if (mCurrentVideo != null && mCurrentVideo.getId() == epCastVideoId) {
                                        List<CastMember> cmList = new ArrayList<>();
                                        for (String[] c : epCast) {
                                            cmList.add(new CastMember(c[0], c[1], c[2]));
                                        }
                                        populateCastAndCrew(cmList, null, null);
                                    }
                                });
                            }
                        });
            }
        }
    }

    private void scrollEpisodeToStart(final int targetPos, final boolean smooth) {
        if (mEpisodesRecyclerView == null || targetPos < 0)
            return;
        final int posToScroll = (targetPos <= 1) ? 0 : targetPos;
        mEpisodesRecyclerView.post(() -> {
            if (mEpisodesRecyclerView == null)
                return;
            RecyclerView.LayoutManager lm = mEpisodesRecyclerView.getLayoutManager();
            if (lm == null)
                return;
            if (smooth && getActivity() != null) {
                try {
                    LinearSmoothScroller smoothScroller = new LinearSmoothScroller(getActivity()) {
                        @Override
                        protected int getHorizontalSnapPreference() {
                            return SNAP_TO_START;
                        }
                    };
                    smoothScroller.setTargetPosition(posToScroll);
                    lm.startSmoothScroll(smoothScroller);
                    return;
                } catch (Exception ignored) {
                }
            }
            if (lm instanceof LinearLayoutManager) {
                ((LinearLayoutManager) lm).scrollToPositionWithOffset(posToScroll, 0);
            } else {
                mEpisodesRecyclerView.scrollToPosition(posToScroll);
            }
        });
    }

    private int dpToPx(int dp) {
        if (getContext() == null || getResources() == null)
            return dp;
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp, getResources().getDisplayMetrics());
    }

    private static final int EPISODE_BATCH_SIZE = 10;

    private boolean isDetailDarkTheme() {
        Context ctx = getActivity() != null ? getActivity() : getContext();
        return ctx == null || ThemeManager.getInstance(ctx).isBlackTheme();
    }

    private void styleEpisodeBatchPill(TextView pill, boolean selected, boolean isDark) {
        if (selected) {
            pill.setBackgroundResource(isDark
                    ? R.drawable.episode_batch_pill_selected
                    : R.drawable.episode_batch_pill_selected_light);
            pill.setTextColor(isDark ? Color.WHITE : Color.parseColor("#111318"));
        } else {
            pill.setBackgroundResource(isDark
                    ? R.drawable.episode_batch_pill_unselected
                    : R.drawable.episode_batch_pill_unselected_light);
            pill.setTextColor(isDark ? Color.parseColor("#C0C0C5") : Color.parseColor("#66111318"));
        }
    }

    private void updateEpisodeBatchPills(int totalEpisodes) {
        if (mEpisodeBatchScroll == null || mEpisodeBatchContainer == null) {
            return;
        }
        mEpisodeBatchContainer.removeAllViews();
        mCurrentSelectedBatchIndex = -1;

        if (totalEpisodes <= EPISODE_BATCH_SIZE) {
            mEpisodeBatchScroll.setVisibility(View.GONE);
            return;
        }

        mEpisodeBatchScroll.setVisibility(View.VISIBLE);
        final int batchSize = EPISODE_BATCH_SIZE;
        int numBatches = (totalEpisodes + batchSize - 1) / batchSize;

        Context context = getContext();
        if (context == null)
            return;
        boolean isDark = isDetailDarkTheme();

        for (int i = 0; i < numBatches; i++) {
            final int batchIndex = i;
            int startEp = i * batchSize + 1;
            int endEp = Math.min((i + 1) * batchSize, totalEpisodes);
            String label = (startEp == endEp) ? String.valueOf(startEp) : (startEp + "-" + endEp);

            TextView pill = new TextView(context);
            pill.setText(label);
            pill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            pill.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            pill.setGravity(Gravity.CENTER);

            int padH = dpToPx(16);
            int padV = dpToPx(7);
            pill.setPadding(padH, padV, padH, padV);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) {
                lp.setMarginStart(dpToPx(8));
            }
            pill.setLayoutParams(lp);

            styleEpisodeBatchPill(pill, i == 0, isDark);

            pill.setOnClickListener(v -> {
                highlightBatchPill(batchIndex);
                int targetPos = batchIndex * batchSize;
                if (targetPos < mCurrentSeasonEpisodes.size()) {
                    mPendingBatchTargetPos = -1;
                    scrollEpisodeToStart(targetPos, true);
                } else {
                    mPendingBatchTargetPos = targetPos;
                    checkFetchMoreEpisodes(targetPos);
                }
            });

            mEpisodeBatchContainer.addView(pill);
        }
        mCurrentSelectedBatchIndex = 0;

        if (mEpisodesRecyclerView != null && mEpisodeScrollListener == null) {
            mEpisodeScrollListener = new RecyclerView.OnScrollListener() {
                @Override
                public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                    super.onScrolled(recyclerView, dx, dy);
                    RecyclerView.LayoutManager lm = recyclerView.getLayoutManager();
                    if (lm instanceof LinearLayoutManager) {
                        int firstVisible = ((LinearLayoutManager) lm).findFirstVisibleItemPosition();
                        if (firstVisible >= 0) {
                            int activeBatch = firstVisible / batchSize;
                            highlightBatchPill(activeBatch);
                        }
                        int lastVisible = ((LinearLayoutManager) lm).findLastVisibleItemPosition();
                        int totalItems = mCurrentSeasonEpisodes.size();
                        if (totalItems > 0 && lastVisible >= totalItems - 3) {
                            checkFetchMoreEpisodes();
                        }
                    }
                }
            };
            mEpisodesRecyclerView.addOnScrollListener(mEpisodeScrollListener);
        }
    }

    private void recordSeasonFetchResult(String seasonKey, int totalInSeason, boolean hasMore) {
        if (totalInSeason > 0) {
            Integer prev = mSeasonTotalEpisodesMap.get(seasonKey);
            mSeasonTotalEpisodesMap.put(seasonKey, prev != null ? Math.max(prev, totalInSeason) : totalInSeason);
        }
        if (!hasMore) {
            mFullyLoadedSeasons.add(seasonKey);
        }
    }

    private void checkFetchMoreEpisodes() {
        checkFetchMoreEpisodes(-1);
    }

    private void checkFetchMoreEpisodes(final int targetPos) {
        if (mIsLoadingMoreEpisodes)
            return;
        final int season = mCurrentSeasonNumber;
        final long onlineId = mOnlineId;
        final String seasonKey = onlineId + "_s" + season;
        if (mFullyLoadedSeasons.contains(seasonKey))
            return;
        if (onlineId <= 0 || season <= 0 || getContext() == null)
            return;

        int contiguousCount = 0;
        for (Episode ep : mCurrentSeasonEpisodes) {
            int epNum = ep.getEpisodeNumber();
            if (epNum == contiguousCount + 1) {
                contiguousCount++;
            } else if (epNum > contiguousCount + 1) {
                break;
            }
        }
        final int nextOffset = contiguousCount + 1;
        final int limit = targetPos >= contiguousCount ? Math.max(25, (targetPos - contiguousCount) + 25) : 25;
        if (targetPos < 0) {
            mPreserveEpisodeScrollPosition = true;
        }

        mIsLoadingMoreEpisodes = true;
        com.archos.mediacenter.video.sync.FirebaseSyncManager.getInstance(getContext())
                .fetchEpisodesForShowSeasonPaged(onlineId, season, nextOffset, limit,
                        (fetchedCount, totalInSeason, hasMore) -> {
                            if (isAdded() && getActivity() != null) {
                                getActivity().runOnUiThread(() -> {
                                    mIsLoadingMoreEpisodes = false;
                                    recordSeasonFetchResult(seasonKey, totalInSeason, hasMore);
                                    if (fetchedCount > 0) {
                                        loadShowEpisodes(mShowId > 0 ? mShowId : onlineId, mSelectedEpisodeId);
                                    } else {
                                        mPendingBatchTargetPos = -1;
                                        mPreserveEpisodeScrollPosition = false;
                                    }
                                });
                            } else {
                                mIsLoadingMoreEpisodes = false;
                            }
                        });
    }

    private void highlightBatchPill(int batchIndex) {
        if (mEpisodeBatchContainer == null || mCurrentSelectedBatchIndex == batchIndex)
            return;
        int childCount = mEpisodeBatchContainer.getChildCount();
        if (batchIndex < 0 || batchIndex >= childCount)
            return;
        mCurrentSelectedBatchIndex = batchIndex;
        boolean isDark = isDetailDarkTheme();

        for (int i = 0; i < childCount; i++) {
            View child = mEpisodeBatchContainer.getChildAt(i);
            if (child instanceof TextView) {
                TextView tv = (TextView) child;
                boolean selected = (i == batchIndex);
                styleEpisodeBatchPill(tv, selected, isDark);
                if (selected && mEpisodeBatchScroll != null) {
                    final View activePill = tv;
                    mEpisodeBatchScroll.post(() -> {
                        int scrollX = activePill.getLeft() - dpToPx(16);
                        mEpisodeBatchScroll.smoothScrollTo(Math.max(0, scrollX), 0);
                    });
                }
            }
        }
    }

    private boolean isMiniseriesShow() {
        if (mSeasonNumbers.size() > 1)
            return false;
        if (mIsMiniseries)
            return true;
        if (mTMDBId > 0
                && com.archos.mediacenter.video.utils.MiniseriesHelper.isMiniseries(mTMDBId, null, null, null)) {
            return true;
        }
        if (mTags instanceof EpisodeTags) {
            ShowTags st = ((EpisodeTags) mTags).getShowTags();
            if (st != null) {
                if (com.archos.mediacenter.video.utils.MiniseriesHelper.isMiniseries(st.getOnlineId(), st.getTitle(),
                        st.getGenresFormatted(), null)) {
                    return true;
                }
            }
        }
        return false;
    }

    private String getSeasonDisplayLabel(int seasonNumber) {
        String name = mSeasonNamesMap.get(seasonNumber);
        if (name != null && !name.trim().isEmpty() && !"null".equalsIgnoreCase(name.trim())) {
            return name.trim();
        }
        return seasonNumber == 0 ? "Specials" : ("Season " + seasonNumber);
    }

    private void refreshCurrentSeasonTitle() {
        if (mTvSeasonTitle != null && !isMiniseriesShow() && mCurrentSeasonNumber >= 0) {
            mTvSeasonTitle.setText(getSeasonDisplayLabel(mCurrentSeasonNumber));
        }
    }

    private void putSeasonNameIfValid(int seasonNumber, Object nameObj) {
        if (seasonNumber < 0 || nameObj == null) {
            return;
        }
        String sName = String.valueOf(nameObj).trim();
        if (!sName.isEmpty() && !"null".equalsIgnoreCase(sName)) {
            mSeasonNamesMap.put(seasonNumber, sName);
        }
    }

    private void updateSeasonNamesFromObject(Object seasonsObj) {
        if (seasonsObj instanceof List<?>) {
            for (Object item : (List<?>) seasonsObj) {
                if (item instanceof Map<?, ?>) {
                    Map<?, ?> map = (Map<?, ?>) item;
                    Object numObj = map.containsKey("seasonNumber") ? map.get("seasonNumber")
                            : map.get("season_number");
                    if (numObj instanceof Number) {
                        putSeasonNameIfValid(((Number) numObj).intValue(), map.get("name"));
                    }
                }
            }
        } else if (seasonsObj instanceof Map<?, ?>) {
            for (Map.Entry<?, ?> entry : ((Map<?, ?>) seasonsObj).entrySet()) {
                if (entry.getValue() instanceof Map<?, ?>) {
                    Map<?, ?> map = (Map<?, ?>) entry.getValue();
                    int sNum = -1;
                    Object numObj = map.containsKey("seasonNumber") ? map.get("seasonNumber")
                            : map.get("season_number");
                    if (numObj instanceof Number) {
                        sNum = ((Number) numObj).intValue();
                    } else if (entry.getKey() != null) {
                        try {
                            sNum = Integer.parseInt(String.valueOf(entry.getKey()));
                        } catch (NumberFormatException ignored) {
                        }
                    }
                    putSeasonNameIfValid(sNum, map.get("name"));
                }
            }
        }
    }

    private void updateSeasonNamesFromJson(JSONArray seasonsArr) {
        if (seasonsArr == null) {
            return;
        }
        for (int i = 0; i < seasonsArr.length(); i++) {
            JSONObject sObj = seasonsArr.optJSONObject(i);
            if (sObj != null) {
                int sNum = sObj.optInt("season_number", 0);
                if (sNum >= 1 && !sObj.isNull("name")) {
                    putSeasonNameIfValid(sNum, sObj.optString("name", null));
                }
            }
        }
    }

    private void updateSeasonView(int seasonNumber, Episode targetEpisode) {
        mCurrentSeasonNumber = seasonNumber;
        boolean isMini = isMiniseriesShow();
        if (mTvSeasonTitle != null) {
            if (isMini) {
                mTvSeasonTitle.setText("Miniseries");
            } else {
                mTvSeasonTitle.setText(getSeasonDisplayLabel(seasonNumber));
            }
        }
        if (mIvSeasonDropdownArrow != null) {
            mIvSeasonDropdownArrow.setVisibility(!isMini && mSeasonNumbers.size() > 1 ? View.VISIBLE : View.GONE);
        }
        // Silently prefetch the next season in the background so switching seasons is instant
        if (!isMini && mOnlineId > 0 && seasonNumber > 0) {
            int nextSeason = seasonNumber + 1;
            if (mSeasonNumbers.contains(nextSeason) && getContext() != null) {
                com.archos.mediacenter.video.sync.FirebaseSyncManager fsm =
                        com.archos.mediacenter.video.sync.FirebaseSyncManager.getInstance(getContext());
                if (!fsm.isSeasonFullyFetched(mOnlineId, nextSeason)) {
                    fsm.fetchEpisodesForShowSeasonPaged(mOnlineId, nextSeason, 1, Integer.MAX_VALUE, (com.archos.mediacenter.video.sync.FirebaseSyncManager.EpisodeFetchCallback) null);
                }
            }
        }
        if (mBtnSeasonSelector != null) {
            mBtnSeasonSelector.setOnClickListener(v -> {
                if (mSeasonNumbers.size() > 1 && getActivity() != null) {
                    LiquidGlassMenu popup = new LiquidGlassMenu(getActivity(), mBtnSeasonSelector);
                    for (int s : mSeasonNumbers) {
                        android.view.MenuItem mi = popup.add(s, getSeasonDisplayLabel(s), R.drawable.ic_infuse_dock_play);
                        if (s == mCurrentSeasonNumber) {
                            mi.setChecked(true);
                        }
                    }
                    popup.setOnMenuItemClickListener(item -> {
                        int chosenSeason = item.getItemId();
                        final long targetOnlineId = mOnlineId;
                        final long finalShowId = mShowId;
                        mCurrentSeasonNumber = chosenSeason;
                        mUserSelectedSeason = true;
                        mSelectedEpisodeId = -1;
                        List<Episode> eps = mSeasonEpisodesMap.get(chosenSeason);
                        final String sKey = targetOnlineId + "_s" + chosenSeason;
                        boolean hasCachedEpisodes = (eps != null && !eps.isEmpty()
                                && mFetchedSeasonKeys.contains(sKey));

                        if (hasCachedEpisodes || targetOnlineId <= 0 || getContext() == null) {
                            if (mEpisodesAdapter != null) {
                                mEpisodesAdapter.setLoadingSkeleton(false);
                            }
                            Episode firstEp = (eps != null && !eps.isEmpty()) ? eps.get(0) : null;
                            updateSeasonView(chosenSeason, firstEp);
                        } else {
                            if (mEpisodesAdapter != null) {
                                mEpisodesAdapter.setLoadingSkeleton(true);
                            }
                            if (mBtnViewAllEpisodes != null) {
                                mBtnViewAllEpisodes.setText("Loading...");
                            }
                            if (mEpisodeBatchScroll != null) {
                                mEpisodeBatchScroll.setVisibility(View.GONE);
                            }
                            if (mTvSeasonTitle != null) {
                                mTvSeasonTitle.setText(getSeasonDisplayLabel(chosenSeason));
                            }

                            mFetchedSeasonKeys.add(sKey);
                            com.archos.mediacenter.video.sync.FirebaseSyncManager.getInstance(getContext())
                                    .fetchEpisodesForShowSeasonPaged(targetOnlineId, chosenSeason, 1, 25,
                                            (fetchedCount, totalInSeason, hasMore) -> {
                                                if (isAdded() && getActivity() != null) {
                                                    getActivity().runOnUiThread(() -> {
                                                        recordSeasonFetchResult(sKey, totalInSeason, hasMore);
                                                        if (mEpisodesAdapter != null) {
                                                            mEpisodesAdapter.setLoadingSkeleton(false);
                                                        }
                                                        loadShowEpisodes(finalShowId > 0 ? finalShowId
                                                                : (mShowId > 0 ? mShowId : mOnlineId), -1);
                                                    });
                                                }
                                            });
                        }
                        return true;
                    });
                    popup.show();
                }
            });
        }

        mCurrentSeasonEpisodes.clear();
        List<Episode> eps = mSeasonEpisodesMap.get(seasonNumber);
        if (eps != null) {
            mCurrentSeasonEpisodes.addAll(eps);
        }

        if (mEpisodesAdapter != null && !mEpisodesAdapter.isLoadingSkeleton()) {
            int loadedCount = eps != null ? eps.size() : 0;
            String seasonKey = mOnlineId + "_s" + seasonNumber;
            Integer knownTotal = mSeasonTotalEpisodesMap.get(seasonKey);
            int totalEpisodes = Math.max(loadedCount, knownTotal != null ? knownTotal : 0);
            updateEpisodeBatchPills(totalEpisodes);

            if (mBtnViewAllEpisodes != null) {
                String countText = totalEpisodes > 1 ? (totalEpisodes + " episodes") : (totalEpisodes + " episode");
                mBtnViewAllEpisodes.setText(countText);
                mBtnViewAllEpisodes.setOnClickListener(v -> {
                    if (mSeasonNumbers.size() > 1 && mBtnSeasonSelector != null) {
                        mBtnSeasonSelector.performClick();
                    }
                });
            }

            mEpisodesAdapter.notifyDataSetChanged();

            if (!mFullyLoadedSeasons.contains(seasonKey) && mOnlineId > 0 && !mCurrentSeasonEpisodes.isEmpty()) {
                int contiguousCount = 0;
                for (Episode epItem : mCurrentSeasonEpisodes) {
                    int epNum = epItem.getEpisodeNumber();
                    if (epNum == contiguousCount + 1) {
                        contiguousCount++;
                    } else if (epNum > contiguousCount + 1) {
                        if (contiguousCount > 0 || mCurrentSeasonEpisodes.size() < 25) {
                            checkFetchMoreEpisodes(contiguousCount);
                        }
                        break;
                    }
                }
            }
        }

        Episode toSelect = targetEpisode;
        if (toSelect == null || toSelect.getSeasonNumber() != seasonNumber) {
            toSelect = !mCurrentSeasonEpisodes.isEmpty() ? mCurrentSeasonEpisodes.get(0) : null;
        }

        if (toSelect != null) {
            selectEpisode(toSelect, false);

            if (mPendingBatchTargetPos >= 0 && mPendingBatchTargetPos < mCurrentSeasonEpisodes.size()) {
                int scrollTarget = mPendingBatchTargetPos;
                mPendingBatchTargetPos = -1;
                mPreserveEpisodeScrollPosition = false;
                if (mEpisodesRecyclerView != null) {
                    scrollEpisodeToStart(scrollTarget, true);
                    highlightBatchPill(scrollTarget / EPISODE_BATCH_SIZE);
                }
            } else if (mPreserveEpisodeScrollPosition) {
                mPreserveEpisodeScrollPosition = false;
            } else {
                final int targetPos = mCurrentSeasonEpisodes.indexOf(toSelect);
                if (targetPos >= 0 && mEpisodesRecyclerView != null) {
                    scrollEpisodeToStart(targetPos, false);
                    highlightBatchPill(targetPos / EPISODE_BATCH_SIZE);
                }
            }
        }
    }

    private void updateSeriesTotalDuration(long showOnlineId) {
        if (showOnlineId <= 0 || mInfuseMetaDuration == null)
            return;

        Context ctx = getContext();
        if (ctx == null)
            return;

        // 1. Check artwork cache
        long cachedDur = LucentArtworkCache.getSeriesTotalDuration(ctx, showOnlineId);
        if (cachedDur > 0) {
            mInfuseMetaDuration.setText(formatDurationHrMin(cachedDur));
            mInfuseMetaDuration.setVisibility(View.VISIBLE);
            return;
        }

        // 2. Query FirebaseSyncManager catalog show
        try {
            com.archos.mediacenter.video.sync.FirebaseSyncManager.getInstance(ctx).getCatalogShow(showOnlineId,
                    show -> {
                        if (show != null && isAdded() && getActivity() != null) {
                            long totalMs = show.getTotalRuntimeMs();
                            if (totalMs > 0) {
                                LucentArtworkCache.setSeriesTotalDuration(getActivity(), showOnlineId, totalMs);
                                getActivity().runOnUiThread(() -> {
                                    if (mInfuseMetaDuration != null
                                            && (mCurrentVideo instanceof Episode || mShowId > 0)) {
                                        mInfuseMetaDuration.setText(formatDurationHrMin(totalMs));
                                        mInfuseMetaDuration.setVisibility(View.VISIBLE);
                                    }
                                });
                                return;
                            }
                        }

                        // 3. Fallback: TMDB TV lookup in background
                        fetchSeriesTotalDurationFromTmdb(showOnlineId);
                    });
        } catch (Throwable t) {
            fetchSeriesTotalDurationFromTmdb(showOnlineId);
        }
    }

    private void fetchSeriesTotalDurationFromTmdb(long showOnlineId) {
        AsyncTask.THREAD_POOL_EXECUTOR.execute(() -> {
            long totalMs = 0;
            try {
                String urlStr = "https://api.themoviedb.org/3/tv/" + showOnlineId
                        + "?api_key=051012651ba326cf5b1e2f482342eaa2";
                JSONObject root = TmdbCatalogClient.fetchJson(urlStr);
                if (root != null) {
                    int numEpisodes = root.optInt("number_of_episodes", 0);
                    int epRuntime = 0;
                    JSONArray runtimes = root.optJSONArray("episode_run_time");
                    if (runtimes != null && runtimes.length() > 0) {
                        epRuntime = runtimes.optInt(0, 0);
                    }
                    if (epRuntime <= 0 && mDefaultShowEpisodeDuration > 0) {
                        epRuntime = (int) (mDefaultShowEpisodeDuration / (60 * 1000L));
                    }
                    if (numEpisodes > 0 && epRuntime > 0) {
                        totalMs = (long) numEpisodes * (long) epRuntime * 60 * 1000L;
                    }
                }
            } catch (Throwable ignored) {
            }

            // Fallback: local sum of available episodes if online lookup gave nothing
            if (totalMs <= 0 && !mSeasonEpisodesMap.isEmpty()) {
                for (List<Episode> eps : mSeasonEpisodesMap.values()) {
                    if (eps != null) {
                        for (Episode ep : eps) {
                            if (ep.getDurationMs() > 0) {
                                totalMs += ep.getDurationMs();
                            }
                        }
                    }
                }
            }

            if (totalMs > 0 && isAdded() && getActivity() != null) {
                final long finalTotalMs = totalMs;
                LucentArtworkCache.setSeriesTotalDuration(getActivity(), showOnlineId, finalTotalMs);
                getActivity().runOnUiThread(() -> {
                    if (mInfuseMetaDuration != null && (mCurrentVideo instanceof Episode || mShowId > 0)) {
                        mInfuseMetaDuration.setText(formatDurationHrMin(finalTotalMs));
                        mInfuseMetaDuration.setVisibility(View.VISIBLE);
                    }
                });
            }
        });
    }

    private void loadShowEpisodes(long showId, long targetEpisodeId) {
        if (showId <= 0 && mOnlineId > 0 && getActivity() != null) {
            try (Cursor sc = getActivity().getContentResolver().query(
                    Uri.parse("content://" + VideoStore.AUTHORITY + "/raw/show"),
                    new String[] { "_id" },
                    "s_online_id = ?",
                    new String[] { String.valueOf(mOnlineId) }, null)) {
                if (sc != null && sc.moveToFirst()) {
                    showId = sc.getLong(0);
                    mShowId = showId;
                }
            } catch (Throwable ignored) {
            }
        }
        if (getActivity() == null || (showId <= 0 && mOnlineId <= 0))
            return;
        final long finalShowId = showId;
        new AsyncTask<Void, Void, List<Episode>>() {
            private long resolvedOnlineId = -1;
            private final List<Integer> availableSeasons = new ArrayList<>();

            @Override
            protected List<Episode> doInBackground(Void... voids) {
                List<Episode> list = new ArrayList<>();
                Context ctx = getContext();
                if (ctx == null)
                    return list;
                Uri uri = VideoStore.Video.Media.EXTERNAL_CONTENT_URI;
                long queryOnlineId = mOnlineId > 0 ? mOnlineId : -1L;
                String selection;
                String[] selectionArgs;
                if (finalShowId > 0 && queryOnlineId > 0) {
                    selection = "((" + VideoStore.Video.VideoColumns.SCRAPER_SHOW_ID + " > 0 AND "
                            + VideoStore.Video.VideoColumns.SCRAPER_SHOW_ID + "=?) OR ("
                            + VideoStore.Video.VideoColumns.SCRAPER_S_ONLINE_ID + " > 0 AND "
                            + VideoStore.Video.VideoColumns.SCRAPER_S_ONLINE_ID + "=?)) AND "
                            + VideoStore.MediaColumns.DATA + " NOT LIKE '%/season/_%' ESCAPE '/' AND "
                            + VideoStore.MediaColumns.DATA + " NOT LIKE '%#season%' AND "
                            + VideoStore.MediaColumns.DATA + " NOT LIKE '%/shows/show_%'";
                    selectionArgs = new String[] { String.valueOf(finalShowId), String.valueOf(queryOnlineId) };
                } else if (finalShowId > 0) {
                    selection = VideoStore.Video.VideoColumns.SCRAPER_SHOW_ID + "=? AND "
                            + VideoStore.MediaColumns.DATA + " NOT LIKE '%/season/_%' ESCAPE '/' AND "
                            + VideoStore.MediaColumns.DATA + " NOT LIKE '%#season%' AND "
                            + VideoStore.MediaColumns.DATA + " NOT LIKE '%/shows/show_%'";
                    selectionArgs = new String[] { String.valueOf(finalShowId) };
                } else {
                    selection = VideoStore.Video.VideoColumns.SCRAPER_S_ONLINE_ID + "=? AND "
                            + VideoStore.MediaColumns.DATA + " NOT LIKE '%/season/_%' ESCAPE '/' AND "
                            + VideoStore.MediaColumns.DATA + " NOT LIKE '%#season%' AND "
                            + VideoStore.MediaColumns.DATA + " NOT LIKE '%/shows/show_%'";
                    selectionArgs = new String[] { String.valueOf(queryOnlineId) };
                }
                String sortOrder = VideoStore.Video.VideoColumns.SCRAPER_E_SEASON + " ASC, "
                        + VideoStore.Video.VideoColumns.SCRAPER_E_EPISODE + " ASC";
                try (Cursor cursor = ctx.getContentResolver().query(uri, VideoLoader.mProjection, selection,
                        selectionArgs, sortOrder)) {
                    if (cursor != null && cursor.moveToFirst()) {
                        VideoCursorMapper mapper = new VideoCursorMapper();
                        mapper.bindColumns(cursor);
                        do {
                            Video v = (Video) mapper.bind(cursor);
                            if (v instanceof Episode ep) {
                                String fUri = ep.getFileUri() != null ? ep.getFileUri().toString() : "";
                                if (!fUri.contains("/season_") && !fUri.contains("#season")
                                        && !fUri.contains("/shows/show_")) {
                                    list.add(ep);
                                }
                            } else if (v != null) {
                                int seasonIdx = cursor.getColumnIndex(VideoStore.Video.VideoColumns.SCRAPER_E_SEASON);
                                if (seasonIdx < 0)
                                    seasonIdx = cursor.getColumnIndex("e_season");
                                int epNumIdx = cursor.getColumnIndex(VideoStore.Video.VideoColumns.SCRAPER_E_EPISODE);
                                if (epNumIdx < 0)
                                    epNumIdx = cursor.getColumnIndex("e_episode");
                                int season = (seasonIdx >= 0 && !cursor.isNull(seasonIdx)) ? cursor.getInt(seasonIdx)
                                        : 1;
                                int epNum = (epNumIdx >= 0 && !cursor.isNull(epNumIdx)) ? cursor.getInt(epNumIdx) : 1;
                                String title = v.getName();
                                String fUri = v.getFileUri() != null ? v.getFileUri().toString() : "";
                                if (!fUri.contains("/season_") && !fUri.contains("#season")
                                        && !fUri.contains("/shows/show_")) {
                                    Episode fallbackEp = new Episode(
                                            v.getId(),
                                            v.getId(),
                                            season,
                                            epNum,
                                            title,
                                            0L,
                                            0f,
                                            null,
                                            null,
                                            null,
                                            fUri,
                                            v.getPosterUri(),
                                            v.getPosterUri(),
                                            (int) v.getDurationMs(),
                                            0, 0, 0, false, false, false, false,
                                            queryOnlineId > 0 ? queryOnlineId : -1L,
                                            0L, 0, 0, null, null, null, null, -1, 1, 0L);
                                    list.add(fallbackEp);
                                }
                            }
                        } while (cursor.moveToNext());
                    }

                    // Check if show is marked as a miniseries in scraper data
                    try {
                        String sSel = finalShowId > 0 ? (VideoStore.Video.VideoColumns.SCRAPER_SHOW_ID + "=?")
                                : (VideoStore.Video.VideoColumns.SCRAPER_S_ONLINE_ID + "=?");
                        String[] sArgs = finalShowId > 0 ? new String[] { String.valueOf(finalShowId) }
                                : new String[] { String.valueOf(queryOnlineId) };
                        try (Cursor showCur = ctx.getContentResolver().query(uri,
                                new String[] {
                                        VideoStore.Video.VideoColumns.SCRAPER_S_GENRES,
                                        VideoStore.Video.VideoColumns.SCRAPER_S_PLOT,
                                        VideoStore.Video.VideoColumns.SCRAPER_TITLE,
                                        VideoStore.Video.VideoColumns.SCRAPER_S_ONLINE_ID
                                },
                                sSel, sArgs, null)) {
                            if (showCur != null && showCur.moveToFirst()) {
                                String genres = showCur.getString(0);
                                String plot = showCur.getString(1);
                                String title = showCur.getString(2);
                                long onlineId = !showCur.isNull(3) ? showCur.getLong(3) : -1L;
                                resolvedOnlineId = onlineId;
                                mIsMiniseries = com.archos.mediacenter.video.utils.MiniseriesHelper.isMiniseries(
                                        onlineId,
                                        title, genres, plot);
                            }
                        }
                    } catch (Exception ignored) {
                    }

                    // Query available seasons from episode table stubs
                    if (finalShowId > 0) {
                        try (Cursor sCur = ctx.getContentResolver().query(
                                Uri.parse("content://" + VideoStore.AUTHORITY + "/raw/episode"),
                                new String[] { "DISTINCT " + ScraperStore.Episode.SEASON },
                                ScraperStore.Episode.SHOW + " = ?",
                                new String[] { String.valueOf(finalShowId) },
                                ScraperStore.Episode.SEASON + " ASC")) {
                            if (sCur != null && sCur.moveToFirst()) {
                                do {
                                    int sNum = sCur.getInt(0);
                                    if (sNum > 0 && !availableSeasons.contains(sNum)) {
                                        availableSeasons.add(sNum);
                                    }
                                } while (sCur.moveToNext());
                            }
                        } catch (Throwable ignored) {
                        }
                    }

                    // Also query distinct seasons from video table for this show
                    try {
                        String vSel;
                        String[] vArgs;
                        long effOnlineId = queryOnlineId > 0 ? queryOnlineId : resolvedOnlineId;
                        if (finalShowId > 0 && effOnlineId > 0) {
                            vSel = "((" + VideoStore.Video.VideoColumns.SCRAPER_SHOW_ID + " > 0 AND "
                                    + VideoStore.Video.VideoColumns.SCRAPER_SHOW_ID + " = ?) OR ("
                                    + VideoStore.Video.VideoColumns.SCRAPER_S_ONLINE_ID + " > 0 AND "
                                    + VideoStore.Video.VideoColumns.SCRAPER_S_ONLINE_ID + " = ?))";
                            vArgs = new String[] { String.valueOf(finalShowId), String.valueOf(effOnlineId) };
                        } else if (finalShowId > 0) {
                            vSel = VideoStore.Video.VideoColumns.SCRAPER_SHOW_ID + " = ?";
                            vArgs = new String[] { String.valueOf(finalShowId) };
                        } else {
                            vSel = VideoStore.Video.VideoColumns.SCRAPER_S_ONLINE_ID + " = ?";
                            vArgs = new String[] { String.valueOf(effOnlineId) };
                        }
                        try (Cursor vCur = ctx.getContentResolver().query(uri,
                                new String[] { "DISTINCT " + VideoStore.Video.VideoColumns.SCRAPER_E_SEASON },
                                vSel, vArgs, VideoStore.Video.VideoColumns.SCRAPER_E_SEASON + " ASC")) {
                            if (vCur != null && vCur.moveToFirst()) {
                                do {
                                    int sNum = vCur.getInt(0);
                                    if (sNum > 0 && !availableSeasons.contains(sNum)) {
                                        availableSeasons.add(sNum);
                                    }
                                } while (vCur.moveToNext());
                            }
                        }
                    } catch (Throwable ignored) {
                    }
                } catch (Exception e) {
                    log.error("loadShowEpisodes query failed for showId=" + finalShowId, e);
                }
                return list;
            }

            @Override
            protected void onPostExecute(List<Episode> episodes) {
                if (!isAdded())
                    return;

                if (resolvedOnlineId > 0 && mOnlineId <= 0) {
                    mOnlineId = resolvedOnlineId;
                }
                final long targetOnlineId = mOnlineId > 0 ? mOnlineId : resolvedOnlineId;

                mSeasonEpisodesMap.clear();
                mSeasonNumbers.clear();

                long detectedDuration = 0;
                if (episodes != null) {
                    for (Episode ep : episodes) {
                        if (ep.getDurationMs() > 0 && detectedDuration <= 0) {
                            detectedDuration = ep.getDurationMs();
                        }
                        int season = ep.getSeasonNumber();
                        if (!mSeasonEpisodesMap.containsKey(season)) {
                            mSeasonEpisodesMap.put(season, new ArrayList<>());
                        }
                        mSeasonEpisodesMap.get(season).add(ep);
                        if (!mSeasonNumbers.contains(season)) {
                            mSeasonNumbers.add(season);
                        }
                    }
                    for (List<Episode> epList : mSeasonEpisodesMap.values()) {
                        Collections.sort(epList, (a, b) -> Integer.compare(a.getEpisodeNumber(), b.getEpisodeNumber()));
                    }
                }
                if (detectedDuration > 0) {
                    mDefaultShowEpisodeDuration = detectedDuration;
                }

                // Merge available seasons from SQLite stubs
                for (int s : availableSeasons) {
                    if (!mSeasonNumbers.contains(s)) {
                        mSeasonNumbers.add(s);
                    }
                }
                Collections.sort(mSeasonNumbers);
                if (mSeasonNumbers.isEmpty()) {
                    mSeasonNumbers.add(1);
                }

                // Determine active season
                int activeSeason = 1;
                if (mCurrentSeasonNumber > 0 && mSeasonNumbers.contains(mCurrentSeasonNumber)) {
                    activeSeason = mCurrentSeasonNumber;
                } else if (targetEpisodeId > 0 && episodes != null) {
                    for (Episode ep : episodes) {
                        if (ep.getId() == targetEpisodeId) {
                            activeSeason = ep.getSeasonNumber();
                            break;
                        }
                    }
                } else if (mSelectedEpisodeId > 0 && episodes != null) {
                    for (Episode ep : episodes) {
                        if (ep.getId() == mSelectedEpisodeId) {
                            activeSeason = ep.getSeasonNumber();
                            break;
                        }
                    }
                } else if (mCurrentVideo instanceof Episode) {
                    int cvSeason = ((Episode) mCurrentVideo).getSeasonNumber();
                    if (mSeasonNumbers.contains(cvSeason)) {
                        activeSeason = cvSeason;
                    } else if (!mSeasonNumbers.isEmpty()) {
                        activeSeason = mSeasonNumbers.get(0);
                    }
                } else if (!mSeasonNumbers.isEmpty()) {
                    activeSeason = mSeasonNumbers.get(0);
                }
                if (!mUserSelectedSeason) {
                    List<Episode> curEps = mSeasonEpisodesMap.get(activeSeason);
                    if ((curEps == null || curEps.isEmpty()) && !mSeasonEpisodesMap.isEmpty()) {
                        for (int s : mSeasonNumbers) {
                            List<Episode> cand = mSeasonEpisodesMap.get(s);
                            if (cand != null && !cand.isEmpty()) {
                                activeSeason = s;
                                break;
                            }
                        }
                    }
                }
                mCurrentSeasonNumber = activeSeason;

                List<Episode> activeSeasonEpisodes = mSeasonEpisodesMap.get(activeSeason);
                boolean hasRealEpisodes = (activeSeasonEpisodes != null && !activeSeasonEpisodes.isEmpty());
                final String seasonKey = targetOnlineId + "_s" + activeSeason;

                if (targetOnlineId > 0 && !mFetchedSeasonKeys.contains(seasonKey)) {
                    if (mEpisodesAdapter != null && !hasRealEpisodes) {
                        mEpisodesAdapter.setLoadingSkeleton(true);
                    }
                    if (mBtnViewAllEpisodes != null && !hasRealEpisodes) {
                        mBtnViewAllEpisodes.setText("Loading...");
                    }
                    // Check SQLite and fetch 1-25 from Firestore if missing
                    mFetchedSeasonKeys.add(seasonKey);
                    Context ctx = getContext();
                    if (ctx != null) {
                        com.archos.mediacenter.video.sync.FirebaseSyncManager.getInstance(ctx)
                                .fetchEpisodesForShowSeasonPaged(targetOnlineId, activeSeason, 1, 25,
                                        (fetchedCount, totalInSeason, hasMore) -> {
                                            if (isAdded() && getActivity() != null) {
                                                getActivity().runOnUiThread(() -> {
                                                    recordSeasonFetchResult(seasonKey, totalInSeason, hasMore);
                                                    if (mEpisodesAdapter != null) {
                                                        mEpisodesAdapter.setLoadingSkeleton(false);
                                                    }
                                                    if (fetchedCount > 0 || totalInSeason > 0) {
                                                        loadShowEpisodes(mShowId > 0 ? mShowId : finalShowId, -1);
                                                    } else {
                                                        updateSeasonView(mCurrentSeasonNumber, null);
                                                    }
                                                });
                                            }
                                        });
                    }
                } else {
                    if (mEpisodesAdapter != null) {
                        mEpisodesAdapter.setLoadingSkeleton(false);
                    }
                }

                if (targetOnlineId > 0
                        && !mFetchedShowsOnDemand.contains(targetOnlineId)) {
                    mFetchedShowsOnDemand.add(targetOnlineId);
                    Context ctx = getContext();
                    if (ctx != null) {
                        com.archos.mediacenter.video.sync.FirebaseSyncManager.getInstance(ctx)
                                .ensureShowDocSynced(targetOnlineId, () -> {
                                    if (isAdded() && getActivity() != null) {
                                        loadShowEpisodes(mShowId > 0 ? mShowId : finalShowId, -1);
                                    }
                                });
                    }
                }

                if (mEpisodesRecyclerView != null)
                    mEpisodesRecyclerView.setVisibility(View.VISIBLE);
                if (mBtnSeasonSelector != null)
                    mBtnSeasonSelector.setVisibility(View.VISIBLE);
                if (mLucentEpisodesSection != null)
                    mLucentEpisodesSection.setVisibility(View.VISIBLE);

                Episode toSelect = null;
                if (!mAutoSelectConsumed && getActivity() != null && getActivity().getIntent() != null) {
                    mAutoSelectDefaultEpisode = getActivity().getIntent().getBooleanExtra(
                            VideoInfoActivity.EXTRA_AUTO_SELECT_DEFAULT_EPISODE, false);
                }
                boolean useDefaultSeriesSelection = mAutoSelectDefaultEpisode && !mAutoSelectConsumed && hasRealEpisodes;
                if (useDefaultSeriesSelection) {
                    Episode defaultEpisode = com.archos.mediacenter.video.browser.LucentHomeFragment
                            .findDefaultEpisodeForShow(activeSeasonEpisodes);
                    toSelect = defaultEpisode != null ? defaultEpisode : activeSeasonEpisodes.get(0);
                    if (activeSeasonEpisodes.size() > 1) {
                        mAutoSelectConsumed = true;
                    }
                } else {
                    long effectiveTargetId = (targetEpisodeId > 0) ? targetEpisodeId : mSelectedEpisodeId;
                    if (effectiveTargetId > 0 && episodes != null) {
                        for (Episode ep : episodes) {
                            if (ep.getId() == effectiveTargetId && ep.getSeasonNumber() == activeSeason) {
                                toSelect = ep;
                                break;
                            }
                        }
                    }
                    if (toSelect == null && hasRealEpisodes) {
                        Episode defaultEpisode = com.archos.mediacenter.video.browser.LucentHomeFragment
                                .findDefaultEpisodeForShow(activeSeasonEpisodes);
                        toSelect = defaultEpisode != null ? defaultEpisode : activeSeasonEpisodes.get(0);
                    }
                }

                if (toSelect != null) {
                    mSelectedEpisodeId = toSelect.getId();
                    mCurrentVideo = toSelect;
                }

                updateSeasonView(activeSeason, toSelect);

                if (mOnlineId > 0) {
                    updateSeriesTotalDuration(mOnlineId);
                }
            }
        }.executeOnExecutor(AsyncTask.THREAD_POOL_EXECUTOR);
    }

    private class EpisodeAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
        private static final int TYPE_EPISODE = 0;
        private static final int TYPE_SKELETON = 1;
        private boolean mIsLoadingSkeleton = false;

        public void setLoadingSkeleton(boolean loading) {
            if (mIsLoadingSkeleton != loading) {
                mIsLoadingSkeleton = loading;
                notifyDataSetChanged();
            }
        }

        public boolean isLoadingSkeleton() {
            return mIsLoadingSkeleton;
        }

        @Override
        public int getItemViewType(int position) {
            return mIsLoadingSkeleton ? TYPE_SKELETON : TYPE_EPISODE;
        }

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            if (viewType == TYPE_SKELETON) {
                View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.lucent_item_episode_skeleton, parent,
                        false);
                return new SkeletonViewHolder(v);
            }
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.lucent_item_episode_card, parent, false);
            return new EpisodeViewHolder(v);
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder rawHolder, int position) {
            if (rawHolder instanceof SkeletonViewHolder) {
                return;
            }
            EpisodeViewHolder holder = (EpisodeViewHolder) rawHolder;
            Episode ep = mCurrentSeasonEpisodes.get(position);
            boolean isSelected = (ep.getId() == mSelectedEpisodeId);
            holder.cardContainer.setBackgroundResource(isSelected ? R.drawable.lucent_episode_card_border_selected
                    : R.drawable.lucent_episode_card_border_normal);

            String epNumName = ep.getEpisodeNumber() + ". "
                    + (ep.getEpisodeName() != null ? ep.getEpisodeName() : "Episode " + ep.getEpisodeNumber());
            holder.title.setText(epNumName);
            boolean isDark = ThemeManager.getInstance(holder.itemView.getContext()).isBlackTheme();
            holder.title.setTextColor(isDark ? Color.parseColor("#E0E0E6") : Color.parseColor("#111318"));

            LucentHomeFragment.bindProgressAndBadge(holder.progressBar, holder.unwatchedBadge, ep);

            if (holder.downloadBadge != null && holder.downloadIcon != null) {
                Context ctx = holder.itemView.getContext();
                boolean isEpDownloaded = LucentDownloadManager.getInstance().isDownloaded(ctx, ep);
                boolean isEpDownloading = LucentDownloadManager.getInstance().isDownloading(ep.getId());
                if (isEpDownloaded) {
                    holder.downloadBadge.setVisibility(View.VISIBLE);
                    holder.downloadIcon.setImageResource(R.drawable.ic_download_complete);
                    holder.downloadIcon.setColorFilter(Color.parseColor("#3EA6FF"));
                } else if (isEpDownloading) {
                    holder.downloadBadge.setVisibility(View.VISIBLE);
                    holder.downloadIcon.setImageResource(R.drawable.ic_download_stop_square);
                    holder.downloadIcon.setColorFilter(Color.parseColor("#3EA6FF"));
                } else {
                    holder.downloadBadge.setVisibility(View.GONE);
                }
            }

            Uri picUri = ep.getPictureUri();
            if (picUri != null) {
                Picasso.get().load(picUri)
                        .placeholder(R.drawable.filetype_new_video)
                        .error(R.drawable.filetype_new_video)
                        .into(holder.thumbnail);
            } else {
                Uri posterUri = ep.getPosterUri();
                if (posterUri != null) {
                    Picasso.get().load(posterUri)
                            .placeholder(R.drawable.filetype_new_video)
                            .error(R.drawable.filetype_new_video)
                            .into(holder.thumbnail);
                } else {
                    holder.thumbnail.setImageResource(R.drawable.filetype_new_video);
                }
            }

            holder.itemView.setOnClickListener(v -> selectEpisode(ep, true));
            holder.itemView.setOnLongClickListener(v -> {
                LucentItemActionDialog.show(v.getContext(), ep, () -> {
                    if (isAdded() && getActivity() != null) {
                        mSelectedEpisodeId = ep.getId();
                        selectEpisode(ep, false);
                        loadShowEpisodes(mShowId, ep.getId());
                    }
                });
                return true;
            });

            if (holder.duration != null) {
                long durMs = ep.getDurationMs();
                if (durMs <= 0 && ep.getMetadata() != null) {
                    durMs = ep.getMetadata().getDuration();
                }
                if (durMs > 0) {
                    long minutes = Math.round((double) durMs / (60 * 1000.0));
                    if (minutes < 60) {
                        holder.duration.setText(minutes + " min");
                    } else {
                        long hr = minutes / 60;
                        long remMin = minutes % 60;
                        if (remMin > 0) {
                            holder.duration.setText(hr + " hr " + remMin + " min");
                        } else {
                            holder.duration.setText(hr + " hr");
                        }
                    }
                    holder.duration.setVisibility(View.VISIBLE);
                } else {
                    holder.duration.setVisibility(View.GONE);
                }
            }
        }

        @Override
        public int getItemCount() {
            if (mIsLoadingSkeleton) {
                return 6;
            }
            return mCurrentSeasonEpisodes.size();
        }
    }

    private static class SkeletonViewHolder extends RecyclerView.ViewHolder {
        final android.animation.ObjectAnimator pulseAnim;

        SkeletonViewHolder(View itemView) {
            super(itemView);
            pulseAnim = android.animation.ObjectAnimator.ofFloat(itemView, "alpha", 0.35f, 0.9f);
            pulseAnim.setDuration(750);
            pulseAnim.setRepeatMode(android.animation.ObjectAnimator.REVERSE);
            pulseAnim.setRepeatCount(android.animation.ObjectAnimator.INFINITE);
            pulseAnim.start();
        }
    }

    private static class EpisodeViewHolder extends RecyclerView.ViewHolder {
        View cardContainer;
        ImageView thumbnail;
        ImageView unwatchedBadge;
        ProgressBar progressBar;
        TextView title;
        TextView duration;
        View downloadBadge;
        ImageView downloadIcon;

        EpisodeViewHolder(View itemView) {
            super(itemView);
            cardContainer = itemView.findViewById(R.id.episode_card_container);
            thumbnail = itemView.findViewById(R.id.episode_thumbnail);
            unwatchedBadge = itemView.findViewById(R.id.episode_unwatched_badge);
            progressBar = itemView.findViewById(R.id.episode_progress_bar);
            title = itemView.findViewById(R.id.episode_title);
            duration = itemView.findViewById(R.id.episode_duration);
            downloadBadge = itemView.findViewById(R.id.episode_download_badge);
            downloadIcon = itemView.findViewById(R.id.episode_download_icon);
        }
    }

    // ==========================================
    // Collection Movies Integration (Same Pattern as Series Episodes)
    // ==========================================

    private static class CollectionData {
        final List<Movie> movies = new ArrayList<>();
        String title;
        String description;
        String localPosterFile;
        String localBackdropFile;
        String heroImageUrl;
    }

    private void loadCollectionMovies(long collectionId, long targetMovieId) {
        android.util.Log.e("LUCENT_COLL",
                "loadCollectionMovies called: collId=" + collectionId + ", targetMovieId=" + targetMovieId);
        if (getActivity() == null || collectionId <= 0)
            return;

        // Check artwork cache first for instant display
        String cachedHero = LucentArtworkCache.getHeroUrl(getContext(), "collection", collectionId, true);
        int cachedColor = LucentArtworkCache.getThemeColor(getContext(), "collection", collectionId);
        if (cachedHero != null && mApplicationBackdrop != null) {
            Picasso.get().load(cachedHero).into(mApplicationBackdrop);
            mApplicationBackdrop.setAlpha(1.0f);
            if (mHeroShimmerScan != null) {
                mHeroShimmerScan.stopScan();
            }
        } else {
            if (mHeroShimmerScan != null) {
                mHeroShimmerScan.startScan();
            }
        }
        if (cachedColor != 0) {
            applyPageThemeColor(cachedColor);
        }

        new AsyncTask<Void, Void, CollectionData>() {
            @Override
            protected CollectionData doInBackground(Void... voids) {
                CollectionData result = new CollectionData();
                Context ctx = getContext();
                if (ctx == null)
                    return result;

                // 1. Query member movies in this collection from local DB
                Uri uri = VideoStore.Video.Media.EXTERNAL_CONTENT_URI;
                String selection = VideoStore.Video.VideoColumns.SCRAPER_MOVIE_ID + " IS NOT NULL AND ("
                        + VideoStore.Video.VideoColumns.SCRAPER_C_ID + " = ? OR "
                        + VideoStore.Video.VideoColumns.SCRAPER_C_ID + " = " + collectionId + ")";
                String[] selectionArgs = new String[] { String.valueOf(collectionId) };
                String sortOrder = VideoStore.Video.VideoColumns.SCRAPER_M_YEAR + " ASC, "
                        + VideoStore.Video.VideoColumns.SCRAPER_TITLE + " ASC";
                android.util.Log.e("LUCENT_COLL",
                        "Querying URI=" + uri + ", sel=" + selection + ", args=" + String.valueOf(collectionId));
                try (Cursor cursor = ctx.getContentResolver().query(uri, VideoLoader.mProjection, selection,
                        selectionArgs, sortOrder)) {
                    android.util.Log.e("LUCENT_COLL",
                            "cursor=" + cursor + ", count=" + (cursor != null ? cursor.getCount() : "null"));
                    if (cursor != null && cursor.moveToFirst()) {
                        VideoCursorMapper mapper = new VideoCursorMapper();
                        mapper.bindColumns(cursor);
                        do {
                            Video v = (Video) mapper.bind(cursor);
                            android.util.Log.e("LUCENT_COLL",
                                    "Found video: " + (v != null
                                            ? (v.getClass().getSimpleName() + " " + v.getName() + " id=" + v.getId())
                                            : "null"));
                            if (v instanceof Movie) {
                                result.movies.add((Movie) v);
                            }
                        } while (cursor.moveToNext());
                    }
                } catch (Exception e) {
                    android.util.Log.e("LUCENT_COLL",
                            "loadCollectionMovies query movies failed for collectionId=" + collectionId, e);
                    log.error("loadCollectionMovies query movies failed for collectionId=" + collectionId, e);
                }
                android.util.Log.e("LUCENT_COLL", "Movies loaded count=" + result.movies.size());

                // 2. Query collection details from local DB (description, local poster, local
                // backdrop, title)
                try (Cursor cColl = ctx.getContentResolver().query(uri,
                        new String[] {
                                VideoStore.Video.VideoColumns.SCRAPER_C_NAME,
                                VideoStore.Video.VideoColumns.SCRAPER_C_DESCRIPTION,
                                VideoStore.Video.VideoColumns.SCRAPER_C_POSTER_LARGE_FILE,
                                VideoStore.Video.VideoColumns.SCRAPER_C_BACKDROP_LARGE_FILE
                        },
                        selection, selectionArgs, null)) {
                    if (cColl != null && cColl.moveToFirst()) {
                        result.title = cColl.getString(0);
                        result.description = cColl.getString(1);
                        result.localPosterFile = cColl.getString(2);
                        result.localBackdropFile = cColl.getString(3);
                    }
                } catch (Exception e) {
                    log.error("loadCollectionMovies query coll details failed", e);
                }

                // 3. TMDB Collection Artwork & Overview Lookup
                // Hierarchy requested:
                // 1) Collection no language poster
                // 2) If not available, collection no language backdrop
                // 3) If still not available, any collection poster (same as series/movies)
                // 4) If still not available, any backdrop / local poster / member movie poster
                try {
                    String urlStr = "https://api.themoviedb.org/3/collection/" + collectionId
                            + "?api_key=051012651ba326cf5b1e2f482342eaa2&append_to_response=images&include_image_language=null,en";
                    JSONObject root = TmdbCatalogClient.fetchJson(urlStr);
                    if (root != null) {
                        if (result.description == null || result.description.isEmpty()) {
                            result.description = root.optString("overview", "");
                        }
                        if (result.title == null || result.title.isEmpty()) {
                            result.title = root.optString("name", "");
                        }

                        JSONObject images = root.has("images") ? root.getJSONObject("images") : root;

                        String noLangPosterPath = null;
                        double bestPosterVote = -1;
                        String anyPosterPath = null;
                        double bestAnyPosterVote = -1;

                        if (images.has("posters")) {
                            JSONArray posters = images.getJSONArray("posters");
                            for (int i = 0; i < posters.length(); i++) {
                                JSONObject pObj = posters.getJSONObject(i);
                                String lang = pObj.optString("iso_639_1", "");
                                String path = pObj.optString("file_path", "");
                                double vote = pObj.optDouble("vote_average", 0);
                                if (!path.isEmpty()) {
                                    if (pObj.isNull("iso_639_1") || lang.isEmpty()
                                            || "null".equalsIgnoreCase(lang) || "xx".equalsIgnoreCase(lang)
                                            || "zxx".equalsIgnoreCase(lang)) {
                                        if (vote > bestPosterVote || noLangPosterPath == null) {
                                            bestPosterVote = vote;
                                            noLangPosterPath = path;
                                        }
                                    }
                                    if (vote > bestAnyPosterVote || anyPosterPath == null) {
                                        bestAnyPosterVote = vote;
                                        anyPosterPath = path;
                                    }
                                }
                            }
                        }

                        String noLangBackdropPath = null;
                        double bestBdVote = -1;
                        String anyBackdropPath = null;
                        double bestAnyBdVote = -1;

                        if (images.has("backdrops")) {
                            JSONArray backdrops = images.getJSONArray("backdrops");
                            for (int i = 0; i < backdrops.length(); i++) {
                                JSONObject bObj = backdrops.getJSONObject(i);
                                String lang = bObj.optString("iso_639_1", "");
                                String path = bObj.optString("file_path", "");
                                double vote = bObj.optDouble("vote_average", 0);
                                if (!path.isEmpty()) {
                                    if (bObj.isNull("iso_639_1") || lang.isEmpty()
                                            || "null".equalsIgnoreCase(lang) || "xx".equalsIgnoreCase(lang)
                                            || "zxx".equalsIgnoreCase(lang)) {
                                        if (vote > bestBdVote || noLangBackdropPath == null) {
                                            bestBdVote = vote;
                                            noLangBackdropPath = path;
                                        }
                                    }
                                    if (vote > bestAnyBdVote || anyBackdropPath == null) {
                                        bestAnyBdVote = vote;
                                        anyBackdropPath = path;
                                    }
                                }
                            }
                        }

                        // Hierarchy requested:
                        // 1. Collection no language poster
                        // 2. If not available, collection no language backdrop
                        // 3. If still not available, any collection poster
                        // 4. Any backdrop
                        if (noLangPosterPath != null) {
                            result.heroImageUrl = "https://image.tmdb.org/t/p/w780" + noLangPosterPath;
                        } else if (noLangBackdropPath != null) {
                            result.heroImageUrl = "https://image.tmdb.org/t/p/w1280" + noLangBackdropPath;
                        } else if (anyPosterPath != null) {
                            result.heroImageUrl = "https://image.tmdb.org/t/p/w780" + anyPosterPath;
                        } else if (root.has("poster_path") && !root.isNull("poster_path")) {
                            result.heroImageUrl = "https://image.tmdb.org/t/p/w780" + root.getString("poster_path");
                        } else if (anyBackdropPath != null) {
                            result.heroImageUrl = "https://image.tmdb.org/t/p/w1280" + anyBackdropPath;
                        } else if (root.has("backdrop_path") && !root.isNull("backdrop_path")) {
                            result.heroImageUrl = "https://image.tmdb.org/t/p/w1280" + root.getString("backdrop_path");
                        }
                        try {
                            android.content.ContentValues collValues = new android.content.ContentValues();
                            collValues.put(com.archos.mediaprovider.video.ScraperStore.MovieCollections.ID,
                                    collectionId);
                            if (result.title != null && !result.title.isEmpty()) {
                                collValues.put(com.archos.mediaprovider.video.ScraperStore.MovieCollections.NAME,
                                        result.title);
                                com.archos.mediacenter.video.utils.LucentArtworkCache.setCollectionTitle(ctx,
                                        collectionId, result.title);
                            }
                            if (result.description != null && !result.description.isEmpty()) {
                                collValues.put(com.archos.mediaprovider.video.ScraperStore.MovieCollections.DESCRIPTION,
                                        result.description);
                            }
                            // Official collection thumbnail from /catalog/collection_{id} -> posterPath
                            java.util.Map<String, Object> collDoc = com.archos.mediacenter.video.sync.FirebaseSyncManager
                                    .getInstance(ctx).getCatalogDocSync("collection_" + collectionId);
                            String targetPoster = null;
                            if (collDoc != null && collDoc.get("posterPath") != null) {
                                targetPoster = String.valueOf(collDoc.get("posterPath")).trim();
                            }
                            if (targetPoster == null || targetPoster.isEmpty()
                                    || "null".equalsIgnoreCase(targetPoster)) {
                                if (root.has("poster_path") && !root.isNull("poster_path")) {
                                    targetPoster = root.getString("poster_path").trim();
                                } else {
                                    targetPoster = anyPosterPath != null ? anyPosterPath : noLangPosterPath;
                                }
                            }
                            if (targetPoster != null && !targetPoster.isEmpty()) {
                                String pUrl = targetPoster.startsWith("http") ? targetPoster
                                        : ("https://image.tmdb.org/t/p/w500" + targetPoster);
                                collValues.put(
                                        com.archos.mediaprovider.video.ScraperStore.MovieCollections.POSTER_LARGE_URL,
                                        pUrl);
                                collValues.put(
                                        com.archos.mediaprovider.video.ScraperStore.MovieCollections.POSTER_LARGE_FILE,
                                        pUrl);
                                collValues.put(
                                        com.archos.mediaprovider.video.ScraperStore.MovieCollections.POSTER_THUMB_URL,
                                        pUrl);
                                collValues.put(
                                        com.archos.mediaprovider.video.ScraperStore.MovieCollections.POSTER_THUMB_FILE,
                                        pUrl);
                                com.archos.mediacenter.video.utils.LucentArtworkCache.setCollectionThumbnail(ctx,
                                        collectionId, pUrl);
                            }
                            String bdToSave = noLangBackdropPath != null ? noLangBackdropPath : anyBackdropPath;
                            if (bdToSave != null) {
                                String bUrl = "https://image.tmdb.org/t/p/w1280" + bdToSave;
                                collValues.put(
                                        com.archos.mediaprovider.video.ScraperStore.MovieCollections.BACKDROP_LARGE_URL,
                                        bUrl);
                                collValues.put(
                                        com.archos.mediaprovider.video.ScraperStore.MovieCollections.BACKDROP_LARGE_FILE,
                                        bUrl);
                                collValues.put(
                                        com.archos.mediaprovider.video.ScraperStore.MovieCollections.BACKDROP_THUMB_URL,
                                        bUrl);
                                collValues.put(
                                        com.archos.mediaprovider.video.ScraperStore.MovieCollections.BACKDROP_THUMB_FILE,
                                        bUrl);
                            }
                            int updated = ctx.getContentResolver().update(
                                    com.archos.mediaprovider.video.ScraperStore.MovieCollections.URI.BASE, collValues,
                                    com.archos.mediaprovider.video.ScraperStore.MovieCollections.ID + " = ?",
                                    new String[] { String.valueOf(collectionId) });
                            if (updated == 0) {
                                ctx.getContentResolver().insert(
                                        com.archos.mediaprovider.video.ScraperStore.MovieCollections.URI.BASE,
                                        collValues);
                            }
                        } catch (Throwable t) {
                            log.warn("Failed caching collection metadata: " + t.getMessage());
                        }
                    }
                } catch (Exception e) {
                    log.warn("loadCollectionMovies TMDB fetch error: " + e.getMessage());
                }

                // Fallbacks if TMDB online lookup didn't find image
                if (result.heroImageUrl == null) {
                    if (result.localPosterFile != null && !result.localPosterFile.isEmpty()) {
                        result.heroImageUrl = result.localPosterFile.startsWith("http") ? result.localPosterFile
                                : ("file://" + result.localPosterFile);
                    } else if (result.localBackdropFile != null && !result.localBackdropFile.isEmpty()) {
                        result.heroImageUrl = result.localBackdropFile.startsWith("http") ? result.localBackdropFile
                                : ("file://" + result.localBackdropFile);
                    } else if (!result.movies.isEmpty()) {
                        Movie m0 = result.movies.get(0);
                        if (m0.getPosterUri() != null) {
                            result.heroImageUrl = m0.getPosterUri().toString();
                        }
                    }
                }

                if (result.heroImageUrl != null) {
                    LucentArtworkCache.setHeroUrl(ctx, "collection", collectionId, true, result.heroImageUrl);
                    LucentArtworkCache.setCollectionThumbnail(ctx, collectionId, result.heroImageUrl);
                }

                return result;
            }

            @Override
            protected void onPostExecute(CollectionData data) {
                android.util.Log.e("LUCENT_COLL", "onPostExecute: isAdded=" + isAdded() + ", data="
                        + (data != null ? data.movies.size() : "null"));
                if (!isAdded() || data == null || data.movies.isEmpty())
                    return;

                // When opened from a regular Movie (not a Collection card), only show collection if >1 movie exists in library
                if (!mIsCollection && data.movies.size() <= 1) {
                    mCollectionMoviesList.clear();
                    if (mLucentCollectionMoviesSection != null) {
                        mLucentCollectionMoviesSection.setVisibility(View.GONE);
                    }
                    return;
                }

                mCollectionMoviesList.clear();
                mCollectionMoviesList.addAll(data.movies);

                // Show collection movies section right where episodes section is
                if (mLucentCollectionMoviesSection != null) {
                    mLucentCollectionMoviesSection.setVisibility(View.VISIBLE);
                }
                if (mLucentEpisodesSection != null) {
                    mLucentEpisodesSection.setVisibility(View.GONE);
                }

                if (data.title != null && !data.title.isEmpty()) {
                    mCollectionTitle = data.title;
                }
                if (mCollectionMoviesHeader != null) {
                    if (data.title != null && !data.title.isEmpty()) {
                        mCollectionMoviesHeader.setText(data.title);
                    } else if (mCollectionTitle != null && !mCollectionTitle.isEmpty()) {
                        mCollectionMoviesHeader.setText(mCollectionTitle);
                    } else {
                        mCollectionMoviesHeader.setText("Movies");
                    }
                }
                if (mCollectionMoviesCounter != null) {
                    int count = data.movies.size();
                    String countStr = count > 1 ? (count + " movies") : (count + " movie");
                    mCollectionMoviesCounter.setText(countStr);
                }

                if (mCollectionMoviesAdapter != null) {
                    mCollectionMoviesAdapter.notifyDataSetChanged();
                }

                // If a specific target movie was requested, select it (skip redundant reload if already active in movie mode)
                if (targetMovieId > 0) {
                    for (Movie m : data.movies) {
                        if (m.getId() == targetMovieId) {
                            if (mIsCollection || mCurrentVideo == null || mCurrentVideo.getId() != targetMovieId) {
                                selectCollectionMovie(m);
                            }
                            return;
                        }
                    }
                }

                // If opened as collection without specific target, auto-select first movie!
                if (!data.movies.isEmpty()) {
                    selectCollectionMovie(data.movies.get(0));
                    return;
                }

                setupCollectionHeroView(data);
            }
        }.executeOnExecutor(AsyncTask.THREAD_POOL_EXECUTOR);
    }

    private void setupCollectionHeroView(CollectionData data) {
        if (!isAdded())
            return;

        String title = (data.title != null && !data.title.isEmpty()) ? data.title : mCollectionTitle;
        if (title == null || title.isEmpty())
            title = "Collection";

        // 1. Hero Title
        if (mInfuseHeroTitle != null) {
            mInfuseHeroTitle.setText(title);
            mInfuseHeroTitle.setVisibility(View.VISIBLE);
        }
        if (mTitleTextView != null) {
            mTitleTextView.setText(title);
        }
        if (mSecondaryTitleTextView != null) {
            mSecondaryTitleTextView.setText(title);
        }

        // 2. Collection pill
        if (mInfuseMetaGenre != null) {
            mInfuseMetaGenre.setText("COLLECTION");
            mInfuseMetaGenre.setVisibility(View.VISIBLE);
        }

        // 3. Total Duration across all movies in collection
        long totalDurationMs = 0;
        for (Movie m : data.movies) {
            long d = m.getDurationMs();
            if (d <= 0 && m.getMetadata() != null) {
                d = m.getMetadata().getDuration();
            }
            if (d <= 0 && getActivity() != null) {
                LucentArtworkCache.VideoFileInfo info = LucentArtworkCache.getVideoFileInfo(getActivity(),
                        m.getFilePath(), m.getSize());
                if (info != null && info.durationMs > 0) {
                    d = info.durationMs;
                }
            }
            if (d > 0) {
                totalDurationMs += d;
            }
        }
        if (mInfuseMetaDuration != null) {
            if (totalDurationMs > 0) {
                mInfuseMetaDuration.setText(formatDurationHrMin(totalDurationMs));
                mInfuseMetaDuration.setVisibility(View.VISIBLE);
            } else {
                mInfuseMetaDuration.setVisibility(View.GONE);
            }
        }

        // 3b. Total movies collection pill in place of audio languages
        if (mInfuseAudioLanguagesContainer != null && mInfuseAudioLanguagesScroll != null && getContext() != null) {
            mInfuseAudioLanguagesContainer.removeAllViews();
            int count = data.movies.size();
            String collPillText = count + (count > 1 ? " Movies Collection" : " Movie Collection");

            boolean isDark = ThemeManager.getInstance(getActivity() != null ? getActivity() : getContext())
                    .isBlackTheme();
            TextView pill = new TextView(getContext());
            pill.setText(collPillText);
            pill.setTextColor(isDark ? Color.WHITE : Color.parseColor("#111318"));
            pill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            pill.setTypeface(null, Typeface.BOLD);
            pill.setBackgroundResource(
                    isDark ? R.drawable.glass_audio_lang_pill : R.drawable.glass_audio_lang_pill_light);
            pill.setGravity(Gravity.CENTER);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            pill.setLayoutParams(lp);

            mInfuseAudioLanguagesContainer.addView(pill);
            mInfuseAudioLanguagesScroll.setVisibility(View.VISIBLE);
        }

        // 4. Release Year Span
        if (mInfuseMetaDate != null) {
            int minYear = Integer.MAX_VALUE;
            int maxYear = 0;
            for (Movie m : data.movies) {
                int y = m.getYear();
                if (y > 0) {
                    if (y < minYear)
                        minYear = y;
                    if (y > maxYear)
                        maxYear = y;
                }
            }
            if (minYear <= maxYear && minYear < Integer.MAX_VALUE) {
                String yearStr = (minYear == maxYear) ? String.valueOf(minYear) : (minYear + " - " + maxYear);
                mInfuseMetaDate.setText(yearStr);
                mInfuseMetaDate.setVisibility(View.VISIBLE);
            } else {
                mInfuseMetaDate.setVisibility(View.GONE);
            }
        }

        // 5. Hide Resolution in collection overview
        if (mInfuseMetaResolution != null) {
            mInfuseMetaResolution.setVisibility(View.GONE);
        }

        // 6. Collection Synopsis / Plot
        if (mInfuseSynopsis != null) {
            String plot = data.description;
            if (plot != null && !plot.trim().isEmpty()) {
                mInfuseSynopsis.setText(plot.trim());
                mInfuseSynopsis.setVisibility(View.VISIBLE);
                mInfuseSynopsis.setMaxLines(2);
                mInfuseSynopsis.setEllipsize(TextUtils.TruncateAt.END);
                mIsSynopsisExpanded = false;
            } else {
                mInfuseSynopsis.setVisibility(View.GONE);
            }
        }

        // 7. Infuse Play Button: "Play Collection"
        if (mInfusePlayButton != null && mInfusePlayText != null) {
            mInfusePlayButton.setBackgroundResource(R.drawable.glass_infuse_hero_play);
            mInfusePlayText.setTextColor(Color.parseColor("#1C1D21"));
            SpannableStringBuilder ssb = new SpannableStringBuilder("Play Collection");
            ssb.setSpan(new StyleSpan(Typeface.BOLD), 0, ssb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            mInfusePlayText.setText(ssb);
            mInfusePlayText.setShadowLayer(0, 0, 0, 0);
            if (mInfusePlayProgressFill != null) {
                mInfusePlayProgressFill.setVisibility(View.GONE);
            }
        }

        // 8. Hide single-video specific sections while in collection overview
        if (mInfuseCriticRatings != null)
            mInfuseCriticRatings.setVisibility(View.GONE);
        if (mLucentCastSection != null)
            mLucentCastSection.setVisibility(View.GONE);
        if (mFileInfoContainer != null)
            mFileInfoContainer.setVisibility(View.GONE);
        if (mActionButtonsContainer != null)
            mActionButtonsContainer.setVisibility(View.GONE);
        if (mNavActionButtonsContainer != null)
            mNavActionButtonsContainer.setVisibility(View.GONE);
        if (mFileSize != null)
            mFileSize.setVisibility(View.GONE);

        // 9. Load Collection Artwork & Apply Theme Tint
        if (data.heroImageUrl != null && mApplicationBackdrop != null) {
            Picasso.get().load(Uri.parse(data.heroImageUrl)).into(new com.squareup.picasso.Target() {
                @Override
                public void onBitmapLoaded(Bitmap bitmap, Picasso.LoadedFrom from) {
                    if (mApplicationBackdrop != null && bitmap != null && !bitmap.isRecycled()) {
                        mApplicationBackdrop.setImageBitmap(bitmap);
                        mApplicationBackdrop.setAlpha(1.0f);
                        boolean isDark = ThemeManager.getInstance(getActivity() != null ? getActivity() : getContext())
                                .isBlackTheme();
                        int dominantColor = BackdropColorExtractor.extractDominantColor(bitmap, isDark);
                        applyPageThemeColor(dominantColor);
                        if (getActivity() != null) {
                            LucentArtworkCache.setThemeColor(getActivity(), "collection", mCollectionId, dominantColor);
                        }
                    }
                }

                @Override
                public void onBitmapFailed(Exception e, Drawable errorDrawable) {
                }

                @Override
                public void onPrepareLoad(Drawable placeHolderDrawable) {
                }
            });
        }
    }

    private void selectCollectionMovie(Movie movie) {
        if (movie == null || !isAdded())
            return;

        if (mCurrentVideo != null && movie.getId() == mCurrentVideo.getId())
            return;

        mCurrentVideo = movie;

        // Restore single-video sections that were hidden in collection overview
        if (mFileInfoContainer != null) {
            mFileInfoContainer.setVisibility(View.VISIBLE);
        }
        if (mActionButtonsContainer != null && !mIsLaunchFromPlayer) {
            mActionButtonsContainer.setVisibility(View.VISIBLE);
        }
        if (mInfuseCriticRatings != null) {
            mInfuseCriticRatings.setVisibility(View.VISIBLE);
        }
        if (mLucentCastSection != null) {
            mLucentCastSection.setVisibility(View.VISIBLE);
        }

        long onlineId = movie.getOnlineId();
        String imdbId = null;
        String relDate = null;
        String contentRating = movie.getContentRating();
        String genres = null;
        String backdropUrl = null;
        String origLang = null;

        if (getActivity() != null && movie.getMovieId() > 0) {
            try (Cursor sc = getActivity().getContentResolver().query(
                    ContentUris.withAppendedId(ScraperStore.Movie.URI.ID, movie.getMovieId()),
                    new String[] {
                            ScraperStore.Movie.ONLINE_ID,
                            ScraperStore.Movie.IMDB_ID,
                            ScraperStore.Movie.RELEASE_DATE,
                            ScraperStore.Movie.CONTENT_RATING,
                            ScraperStore.Movie.GERNES_FORMATTED,
                            ScraperStore.Movie.BACKDROP_URL,
                            ScraperStore.Movie.ORIGINAL_LANGUAGE
                    },
                    null, null, null)) {
                if (sc != null && sc.moveToFirst()) {
                    if (onlineId <= 0)
                        onlineId = sc.getLong(0);
                    imdbId = sc.getString(1);
                    relDate = sc.getString(2);
                    if (contentRating == null || contentRating.isEmpty())
                        contentRating = sc.getString(3);
                    genres = sc.getString(4);
                    backdropUrl = sc.getString(5);
                    origLang = sc.getString(6);
                }
            } catch (Exception ignored) {
            }
        }
        if (onlineId > 0) {
            mOnlineId = onlineId;
            mTMDBId = onlineId;
        }
        if (imdbId != null && !imdbId.isEmpty()) {
            mIMDBId = imdbId;
        }
        if (origLang != null && !origLang.isEmpty()) {
            mOriginalLanguage = origLang;
        }

        // 1. Movie Logo / Title with smooth transition
        String cachedLogo = (onlineId > 0 && getActivity() != null)
                ? LucentArtworkCache.getLogoUrl(getActivity(), "movie", onlineId)
                : null;
        if (cachedLogo != null && !cachedLogo.isEmpty()) {
            if (mInfuseHeroTitle != null) {
                mInfuseHeroTitle.setVisibility(View.GONE);
            }
            if (mInfuseHeroLogo != null) {
                mInfuseHeroLogo.setVisibility(View.VISIBLE);
                Picasso.get().load(cachedLogo).into(mInfuseHeroLogo);
            }
        } else {
            if (mInfuseHeroLogo != null) {
                mInfuseHeroLogo.setVisibility(View.GONE);
            }
            if (mInfuseHeroTitle != null) {
                mInfuseHeroTitle.setText(movie.getName());
                mInfuseHeroTitle.setVisibility(View.VISIBLE);
            }
        }
        if (mTitleTextView != null) {
            mTitleTextView.setText(movie.getName());
        }
        if (mSecondaryTitleTextView != null) {
            mSecondaryTitleTextView.setText(movie.getName());
        }

        // 2. Duration
        if (mInfuseMetaDuration != null) {
            long durMs = movie.getDurationMs();
            String durStr = formatDurationHrMin(durMs);
            if (!durStr.isEmpty()) {
                mInfuseMetaDuration.setText(durStr);
                mInfuseMetaDuration.setVisibility(View.VISIBLE);
            } else {
                mInfuseMetaDuration.setVisibility(View.GONE);
            }
        }

        // 3. Full Release Date
        if (mInfuseMetaDate != null) {
            int year = movie.getYear();
            String fullDate = formatFullReleaseDate(relDate, year);
            if (fullDate != null && !fullDate.isEmpty()) {
                mInfuseMetaDate.setText(fullDate);
                mInfuseMetaDate.setVisibility(View.VISIBLE);
            } else {
                mInfuseMetaDate.setVisibility(View.GONE);
            }
        }

        // 4. Age / Content Rating
        if (mInfuseMetaAge != null) {
            if (contentRating == null || contentRating.trim().isEmpty()
                    || "NR".equalsIgnoreCase(contentRating.trim())) {
                contentRating = LucentArtworkCache.getContentRating(getActivity(), "movie", onlineId);
            }
            if (contentRating != null && !contentRating.trim().isEmpty()) {
                mInfuseMetaAge.setText(contentRating.trim());
                mInfuseMetaAge.setVisibility(View.VISIBLE);
            } else {
                mInfuseMetaAge.setVisibility(View.GONE);
            }
        }

        // 5. Resolution
        if (mInfuseMetaResolution != null) {
            String resStr = getResolutionString(movie.getMetadata());
            if (resStr.isEmpty()) {
                int def = movie.getGuessedDefinition();
                if (def == 2)
                    resStr = "1080p";
                else if (def == 1)
                    resStr = "720p";
                else if (def == 3)
                    resStr = "4K";
                else if (def == 0)
                    resStr = "SD";
            }
            if (!resStr.isEmpty()) {
                mInfuseMetaResolution.setText(resStr);
                mInfuseMetaResolution.setVisibility(View.VISIBLE);
            } else {
                mInfuseMetaResolution.setVisibility(View.GONE);
            }
        }

        // 6. Genres
        if (genres == null || genres.isEmpty()) {
            genres = LucentArtworkCache.getGenres(getActivity(), "movie", onlineId);
        }
        if (mInfuseMetaGenre != null) {
            if (genres != null && !genres.isEmpty()) {
                mInfuseMetaGenre.setText(genres);
                mInfuseMetaGenre.setVisibility(View.VISIBLE);
            } else if (mCollectionTitle != null && !mCollectionTitle.isEmpty()) {
                mInfuseMetaGenre.setText(mCollectionTitle);
                mInfuseMetaGenre.setVisibility(View.VISIBLE);
            } else {
                mInfuseMetaGenre.setVisibility(View.GONE);
            }
        }
        if (genres != null && !genres.isEmpty()) {
            populateGenrePills(genres);
        }

        // 7. Critic Ratings
        if (getActivity() != null) {
            LucentArtworkCache.CriticRatings ratings = LucentArtworkCache.getRatings(getActivity(), mOnlineId, mIMDBId,
                    movie.getYear());
            if (ratings == null) {
                ratings = LucentArtworkCache.getStaleRatings(getActivity(), mOnlineId, mIMDBId);
            }
            float tmdbRating = movie.getRating();
            if (ratings != null) {
                updateCriticRatings(ratings, tmdbRating);
            } else if (tmdbRating > 0) {
                updateCriticRatings(new LucentArtworkCache.CriticRatings(
                        String.format(Locale.US, "%.1f", tmdbRating), null, null), tmdbRating);
            }
        }

        // 8. Cast & Crew (Instant from cache if available)
        if (getActivity() != null && onlineId > 0) {
            List<String[]> cachedCast = LucentArtworkCache.getCast(getActivity(), "movie", onlineId);
            if (cachedCast != null && !cachedCast.isEmpty()) {
                List<CastMember> castList = new ArrayList<>();
                for (String[] arr : cachedCast) {
                    if (arr != null && arr.length >= 3) {
                        castList.add(new CastMember(arr[0], arr[1], arr[2]));
                    }
                }
                populateCastAndCrew(castList, null, null);
            }
        }

        // 9. Synopsis
        String plot = movie.getDescriptionBody();
        if (mInfuseSynopsis != null) {
            mInfuseSynopsis.setText(plot != null ? plot : "");
            mInfuseSynopsis.setVisibility(plot != null && !plot.isEmpty() ? View.VISIBLE : View.GONE);
            mInfuseSynopsis.setMaxLines(2);
            mInfuseSynopsis.setEllipsize(TextUtils.TruncateAt.END);
            mIsSynopsisExpanded = false;
        }

        // 10. Play Button
        updateInfusePlayButton(movie);

        // 11. Watched status & action buttons
        updateWatchedStatus();
        updateActionButtons();
        updateGenericButtonAction();

        // 12. Bottom File Info & Technical Details
        if (mFileNameTextView != null) {
            mFileNameTextView.setText(movie.getFilenameNonCryptic());
        }
        if (mFilePathTextView != null) {
            mFilePathTextView.setText(VideoInfoCommonClass.getParentPath(movie));
        }
        if (mFileSize != null && movie.getSize() > 0 && getActivity() != null) {
            mFileSize.setText(android.text.format.Formatter.formatFileSize(getActivity(), movie.getSize()));
            mFileSize.setVisibility(View.VISIBLE);
        }
        if (movie.getMetadata() != null) {
            setFileInfo(movie.getMetadata());
        } else if (mVideoMetadateCache.containsKey(movie.getFilePath())) {
            setFileInfo(mVideoMetadateCache.get(movie.getFilePath()));
        } else if (getActivity() != null) {
            LucentArtworkCache.VideoFileInfo fileInfo = LucentArtworkCache.getVideoFileInfo(getActivity(),
                    movie.getFilePath(), movie.getSize());
            if (fileInfo != null) {
                applyVideoFileInfo(fileInfo);
            } else {
                if (mInfuseAudioLanguagesContainer != null)
                    mInfuseAudioLanguagesContainer.removeAllViews();
                if (mInfuseAudioLanguagesScroll != null)
                    mInfuseAudioLanguagesScroll.setVisibility(View.GONE);
            }
        }
        startAsyncTasks();

        // 13. Hero Backdrop & Smooth Crossfade Transition
        boolean isTablet = (getResources().getConfiguration().smallestScreenWidthDp >= 600);
        boolean isMobilePortrait = mIsPortraitMode && !isTablet;
        String heroUrl = (backdropUrl != null && !backdropUrl.isEmpty()) ? backdropUrl
                : LucentArtworkCache.getHeroUrl(getContext(), "movie", onlineId, isMobilePortrait);
        if (heroUrl == null || heroUrl.isEmpty()) {
            Uri posterUri = movie.getPosterUri();
            if (posterUri == null && movie.getId() >= 0) {
                posterUri = ThumbnailRequestHandler.buildUri(movie.getId());
            }
            if (posterUri != null)
                heroUrl = posterUri.toString();
        }

        if (heroUrl != null && mApplicationBackdrop != null) {
            final String finalHeroUrl = heroUrl;
            mApplicationBackdrop.animate().alpha(0.35f).setDuration(150).withEndAction(() -> {
                Picasso.get().load(Uri.parse(finalHeroUrl)).into(new com.squareup.picasso.Target() {
                    @Override
                    public void onBitmapLoaded(Bitmap bitmap, Picasso.LoadedFrom from) {
                        if (mApplicationBackdrop != null && bitmap != null && !bitmap.isRecycled()) {
                            mApplicationBackdrop.setImageBitmap(bitmap);
                            mApplicationBackdrop.animate().alpha(1.0f).setDuration(250).start();
                            boolean isDark = ThemeManager
                                    .getInstance(getActivity() != null ? getActivity() : getContext()).isBlackTheme();
                            int dominantColor = BackdropColorExtractor.extractDominantColor(bitmap, isDark);
                            applyPageThemeColor(dominantColor);
                        }
                    }

                    @Override
                    public void onBitmapFailed(Exception e, Drawable errorDrawable) {
                        if (mApplicationBackdrop != null) {
                            mApplicationBackdrop.animate().alpha(1.0f).setDuration(150).start();
                        }
                    }

                    @Override
                    public void onPrepareLoad(Drawable placeHolderDrawable) {
                    }
                });
            }).start();
        }

        // 14. Run FullScraperTagsTask for this movie to get complete details
        if (mFullScraperTagsTask != null) {
            mFullScraperTagsTask.cancel();
        }
        if (getActivity() != null) {
            mFullScraperTagsTask = new FullScraperTagsTask(getActivity());
            mFullScraperTagsTask.execute(movie);
            LoaderManager.getInstance(this).restartLoader(1, null, this);
        }

        // 15. Highlight selected card in adapter immediately
        if (mCollectionMoviesAdapter != null) {
            mCollectionMoviesAdapter.notifyDataSetChanged();
        }
        if (mSourceWidgetAdapter != null) {
            mSourceWidgetAdapter.notifyDataSetChanged();
        }

        // 16. Smoothly scroll selected card into view
        int pos = mCollectionMoviesList.indexOf(movie);
        if (pos >= 0 && mCollectionMoviesRecycler != null) {
            mCollectionMoviesRecycler.smoothScrollToPosition(pos);
        }
    }

    private class CollectionMoviesAdapter extends RecyclerView.Adapter<CollectionMoviesAdapter.MovieViewHolder> {

        @NonNull
        @Override
        public MovieViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.lucent_item_poster_card, parent, false);
            return new MovieViewHolder(v);
        }

        @Override
        public void onBindViewHolder(@NonNull MovieViewHolder holder, int position) {
            Movie movie = mCollectionMoviesList.get(position);
            Context context = holder.itemView.getContext();

            boolean isSelected = (mCurrentVideo != null && movie.getId() == mCurrentVideo.getId());
            if (holder.cardContainer != null) {
                holder.cardContainer.setBackgroundResource(isSelected
                        ? R.drawable.lucent_episode_card_border_selected
                        : R.drawable.lucent_episode_card_border_normal);
            }

            boolean isIncognito = PrivateMode.isActive();
            boolean isDark = ThemeManager.getInstance(context).isBlackTheme();

            if (holder.cardView != null) {
                if (isIncognito) {
                    holder.cardView.setCardBackgroundColor(0xFF121214);
                } else if (isDark) {
                    holder.cardView.setCardBackgroundColor(0xFF1E2029);
                } else {
                    holder.cardView.setCardBackgroundColor(0xFFFFFFFF);
                }
            }

            holder.title.setText(movie.getName());
            if (isIncognito) {
                holder.title.setTextColor(Color.WHITE);
                holder.subtitle.setTextColor(0xFFA1A1AA);
            } else if (isDark) {
                holder.title.setTextColor(Color.WHITE);
                holder.subtitle.setTextColor(0xFF8E929B);
            } else {
                holder.title.setTextColor(0xFF111318);
                holder.subtitle.setTextColor(0xFF5A6070);
            }

            int year = movie.getYear();
            if (year > 0) {
                holder.subtitle.setText(String.valueOf(year));
            } else {
                holder.subtitle.setText("");
            }

            LucentHomeFragment.bindProgressAndBadge(holder.progressBar, holder.unwatchedBadge, movie);

            Uri posterUri = movie.getPosterUri();
            if (posterUri == null && movie.getId() >= 0) {
                posterUri = ThumbnailRequestHandler.buildUri(movie.getId());
            }
            if (posterUri != null) {
                Picasso.get().load(posterUri)
                        .placeholder(R.drawable.filetype_new_video)
                        .error(R.drawable.filetype_new_video)
                        .into(holder.poster);
            } else {
                holder.poster.setImageResource(R.drawable.filetype_new_video);
            }

            // INSTANTLY SELECT AND CHANGE WITHIN THE SAME PAGE
            holder.itemView.setOnClickListener(v -> selectCollectionMovie(movie));
            holder.itemView.setOnLongClickListener(v -> {
                LucentItemActionDialog.show(v.getContext(), movie, () -> {
                    if (isAdded() && getActivity() != null) {
                        androidx.loader.app.LoaderManager.getInstance(VideoInfoActivityFragment.this)
                                .restartLoader(LOADER_COLLECTION_MOVIES, null, VideoInfoActivityFragment.this);
                    }
                });
                return true;
            });
        }

        @Override
        public int getItemCount() {
            return mCollectionMoviesList.size();
        }

        class MovieViewHolder extends RecyclerView.ViewHolder {
            View cardContainer;
            CardView cardView;
            ImageView poster;
            ImageView unwatchedBadge;
            ProgressBar progressBar;
            TextView title;
            TextView subtitle;

            MovieViewHolder(@NonNull View itemView) {
                super(itemView);
                cardContainer = itemView.findViewById(R.id.movie_card_container);
                cardView = itemView.findViewById(R.id.card_view);
                poster = itemView.findViewById(R.id.card_poster);
                unwatchedBadge = itemView.findViewById(R.id.card_unwatched_badge);
                progressBar = itemView.findViewById(R.id.card_progress_bar);
                title = itemView.findViewById(R.id.card_title);
                subtitle = itemView.findViewById(R.id.card_subtitle);
            }
        }
    }

    // ==========================================
    // Source Widget Section (Below Genre, Above File Info)
    // ==========================================
    private static String formatDurationMinSec(int ms) {
        int totalSec = ms / 1000;
        int h = totalSec / 3600;
        int m = (totalSec % 3600) / 60;
        int s = totalSec % 60;
        if (h > 0) {
            return String.format(Locale.ROOT, "%d:%02d:%02d", h, m, s);
        }
        return String.format(Locale.ROOT, "%02d:%02d", m, s);
    }

    private void loadSourceWidgetData() {
        if (getContext() == null)
            return;
        if (mCurrentVideo == null && mSourceWidgetId == null) {
            return;
        }
        if (mSourceWidgetLoaded)
            return;
        mSourceWidgetLoaded = true;

        final Context appContext = getContext().getApplicationContext();
        String widgetId = mSourceWidgetId;
        String widgetTitle = mSourceWidgetTitle;

        if (widgetId == null || widgetId.isEmpty()) {
            boolean isEpisode = (mCurrentVideo instanceof Episode);
            if (isEpisode) {
                widgetId = LucentWidgetManager.ID_TVSHOWS;
                widgetTitle = "TV Shows";
            } else {
                widgetId = LucentWidgetManager.ID_RECENTLY_ADDED;
                widgetTitle = "Recently Added";
            }
        }

        if (widgetTitle == null || widgetTitle.isEmpty()) {
            switch (widgetId) {
                case LucentWidgetManager.ID_RESUME -> widgetTitle = "Currently Watching";
                case LucentWidgetManager.ID_RECENTLY_ADDED -> widgetTitle = "Recently Added";
                case LucentWidgetManager.ID_MOVIES -> widgetTitle = "Movies";
                case LucentWidgetManager.ID_TVSHOWS -> widgetTitle = "TV Shows";
                case LucentWidgetManager.ID_ANIME -> widgetTitle = "Anime";
                case LucentWidgetManager.ID_TOP_RATED -> widgetTitle = "Top Rated Films";
                case LucentWidgetManager.ID_UNWATCHED -> widgetTitle = "Unwatched";
                case LucentWidgetManager.ID_GENRES -> widgetTitle = "Genres";
                default -> widgetTitle = "Recently Added";
            }
        }

        mEffectiveSourceWidgetId = widgetId;
        mEffectiveSourceWidgetTitle = widgetTitle;

        final String finalWidgetId = widgetId;
        final String finalWidgetTitle = widgetTitle;

        Executors.newSingleThreadExecutor().execute(() -> {
            if (Looper.myLooper() == null) {
                Looper.prepare();
            }
            List<Object> items = new ArrayList<>();
            try {
                switch (finalWidgetId) {
                    case LucentWidgetManager.ID_RESUME -> {
                        WatchingUpNextLoader loader = new WatchingUpNextLoader(appContext);
                        Cursor cursor = loader.loadInBackground();
                        if (cursor != null) {
                            if (cursor.moveToFirst()) {
                                VideoCursorMapper mapper = new VideoCursorMapper();
                                mapper.bindColumns(cursor);
                                do {
                                    Video v = (Video) mapper.bind(cursor);
                                    if (v != null && (v.getResumeMs() > 0 || v.getRemoteResumeMs() > 0)) {
                                        items.add(v);
                                    }
                                } while (cursor.moveToNext());
                            }
                            cursor.close();
                        }
                    }
                    case LucentWidgetManager.ID_RECENTLY_ADDED -> {
                        Map<String, Tvshow> tvMap = new HashMap<>();
                        try {
                            AllTvshowsLoader tvLoader = new AllTvshowsLoader(appContext);
                            Cursor tvCursor = tvLoader.loadInBackground();
                            if (tvCursor != null) {
                                if (tvCursor.moveToFirst()) {
                                    TvshowCursorMapper tvMapper = new TvshowCursorMapper();
                                    tvMapper.bindColumns(tvCursor);
                                    do {
                                        Tvshow show = (Tvshow) tvMapper.bind(tvCursor);
                                        if (show != null && show.getName() != null) {
                                            tvMap.put(show.getName().toLowerCase(Locale.ROOT).trim(), show);
                                        }
                                    } while (tvCursor.moveToNext());
                                }
                                tvCursor.close();
                            }
                        } catch (Throwable ignored) {
                        }

                        LastAddedLoader loader = new LastAddedLoader(appContext);
                        Cursor cursor = loader.loadInBackground();
                        Set<String> seenShowNames = new HashSet<>();
                        if (cursor != null) {
                            if (cursor.moveToFirst()) {
                                VideoCursorMapper mapper = new VideoCursorMapper();
                                mapper.bindColumns(cursor);
                                do {
                                    Video v = (Video) mapper.bind(cursor);
                                    if (v == null)
                                        continue;
                                    if (v instanceof Episode ep) {
                                        String showName = ep.getShowName();
                                        if (showName != null && !showName.trim().isEmpty()) {
                                            String key = showName.toLowerCase(Locale.ROOT).trim();
                                            if (seenShowNames.add(key)) {
                                                Tvshow matched = tvMap.get(key);
                                                if (matched != null) {
                                                    items.add(matched);
                                                } else {
                                                    Tvshow collective = new Tvshow(
                                                            ep.getId(),
                                                            showName,
                                                            ep.getPosterUri() != null ? ep.getPosterUri()
                                                                    : ep.getFileUri(),
                                                            1, 1, ep.isWatched() ? 1 : 0,
                                                            ep.getFilePath());
                                                    items.add(collective);
                                                }
                                            }
                                        }
                                    } else {
                                        items.add(v);
                                    }
                                } while (cursor.moveToNext());
                            }
                            cursor.close();
                        }
                    }
                    case LucentWidgetManager.ID_MOVIES -> {
                        MoviesLoader loader = new MoviesLoader(appContext, true, VideoLoader.ALLVIDEO_THROTTLE,
                                VideoLoader.ALLVIDEO_THROTTLE_DELAY);
                        Cursor cursor = loader.loadInBackground();
                        if (cursor != null) {
                            if (cursor.moveToFirst()) {
                                VideoCursorMapper mapper = new VideoCursorMapper();
                                mapper.bindColumns(cursor);
                                do {
                                    Video v = (Video) mapper.bind(cursor);
                                    if (v != null)
                                        items.add(v);
                                } while (cursor.moveToNext());
                            }
                            cursor.close();
                        }
                    }
                    case LucentWidgetManager.ID_TVSHOWS -> {
                        AllTvshowsLoader loader = new AllTvshowsLoader(appContext);
                        Cursor cursor = loader.loadInBackground();
                        if (cursor != null) {
                            if (cursor.moveToFirst()) {
                                TvshowCursorMapper mapper = new TvshowCursorMapper();
                                mapper.bindColumns(cursor);
                                do {
                                    Tvshow show = (Tvshow) mapper.bind(cursor);
                                    if (show != null)
                                        items.add(show);
                                } while (cursor.moveToNext());
                            }
                            cursor.close();
                        }
                    }
                    case LucentWidgetManager.ID_ANIME -> {
                        AnimesNShowsLoader loader = new AnimesNShowsLoader(appContext);
                        Cursor cursor = loader.loadInBackground();
                        if (cursor != null) {
                            if (cursor.moveToFirst()) {
                                AnimesNShowsMapper mapper = new AnimesNShowsMapper();
                                mapper.bindColumns(cursor);
                                do {
                                    Base b = (Base) mapper.bind(cursor);
                                    if (b != null)
                                        items.add(b);
                                } while (cursor.moveToNext());
                            }
                            cursor.close();
                        }
                    }
                    case LucentWidgetManager.ID_TOP_RATED -> {
                        MoviesLoader loader = new MoviesLoader(appContext,
                                VideoStore.Video.VideoColumns.SCRAPER_RATING + " DESC LIMIT 50", true, true, false, 0);
                        Cursor cursor = loader.loadInBackground();
                        if (cursor != null) {
                            if (cursor.moveToFirst()) {
                                VideoCursorMapper mapper = new VideoCursorMapper();
                                mapper.bindColumns(cursor);
                                do {
                                    Video v = (Video) mapper.bind(cursor);
                                    if (v != null)
                                        items.add(v);
                                } while (cursor.moveToNext());
                            }
                            cursor.close();
                        }
                    }
                    case LucentWidgetManager.ID_UNWATCHED -> {
                        MoviesLoader loader = new MoviesLoader(appContext, MoviesLoader.DEFAULT_SORT, false, true,
                                false, 0);
                        Cursor cursor = loader.loadInBackground();
                        if (cursor != null) {
                            if (cursor.moveToFirst()) {
                                VideoCursorMapper mapper = new VideoCursorMapper();
                                mapper.bindColumns(cursor);
                                do {
                                    Video v = (Video) mapper.bind(cursor);
                                    if (v != null)
                                        items.add(v);
                                } while (cursor.moveToNext());
                            }
                            cursor.close();
                        }
                    }
                    case LucentWidgetManager.ID_GENRES -> {
                        String genreName = null;
                        if (mInfuseMetaGenre != null && mInfuseMetaGenre.getText() != null) {
                            genreName = mInfuseMetaGenre.getText().toString();
                        }
                        if (genreName != null && !genreName.trim().isEmpty()
                                && !genreName.equalsIgnoreCase("COLLECTION")) {
                            String firstGenre = genreName.split(",|\\|")[0].trim();
                            GenreContentLoader loader = new GenreContentLoader(appContext, -1, firstGenre);
                            Cursor cursor = loader.loadInBackground();
                            if (cursor != null) {
                                if (cursor.moveToFirst()) {
                                    AnimesNShowsMapper mapper = new AnimesNShowsMapper();
                                    mapper.publicBindColumns(cursor);
                                    do {
                                        Object obj = mapper.publicBind(cursor);
                                        if (obj != null)
                                            items.add(obj);
                                    } while (cursor.moveToNext());
                                }
                                cursor.close();
                            }
                        }
                    }
                    default -> {
                        LastAddedLoader loader = new LastAddedLoader(appContext);
                        Cursor cursor = loader.loadInBackground();
                        if (cursor != null) {
                            if (cursor.moveToFirst()) {
                                VideoCursorMapper mapper = new VideoCursorMapper();
                                mapper.bindColumns(cursor);
                                do {
                                    Video v = (Video) mapper.bind(cursor);
                                    if (v != null)
                                        items.add(v);
                                } while (cursor.moveToNext());
                            }
                            cursor.close();
                        }
                    }
                }

                if (items.isEmpty()) {
                    try {
                        LastAddedLoader fallbackLoader = new LastAddedLoader(appContext);
                        Cursor fallbackCursor = fallbackLoader.loadInBackground();
                        if (fallbackCursor != null) {
                            if (fallbackCursor.moveToFirst()) {
                                VideoCursorMapper mapper = new VideoCursorMapper();
                                mapper.bindColumns(fallbackCursor);
                                do {
                                    Video v = (Video) mapper.bind(fallbackCursor);
                                    if (v != null)
                                        items.add(v);
                                } while (fallbackCursor.moveToNext());
                            }
                            fallbackCursor.close();
                        }
                    } catch (Throwable ignored) {
                    }
                }
            } catch (Throwable t) {
                Log.e("VideoInfoFragment", "Error loading source widget data", t);
            }

            if (getActivity() == null)
                return;
            getActivity().runOnUiThread(() -> {
                if (!isAdded() || getContext() == null)
                    return;
                if (items.isEmpty()) {
                    if (mLucentSourceWidgetSection != null) {
                        mLucentSourceWidgetSection.setVisibility(View.GONE);
                    }
                    return;
                }
                mSourceWidgetItems.clear();
                mSourceWidgetItems.addAll(items);
                String displayTitle = finalWidgetTitle;
                if (finalWidgetId.equals(LucentWidgetManager.ID_GENRES)) {
                    String g = (mInfuseMetaGenre != null && mInfuseMetaGenre.getText() != null)
                            ? mInfuseMetaGenre.getText().toString()
                            : null;
                    if (g != null && !g.trim().isEmpty() && !g.equalsIgnoreCase("COLLECTION")) {
                        displayTitle = "More in " + g.split(",|\\|")[0].trim();
                    }
                }
                if (mLucentSourceWidgetTitle != null) {
                    mLucentSourceWidgetTitle.setText(displayTitle);
                }
                if (mLucentSourceWidgetSection != null) {
                    mLucentSourceWidgetSection.setVisibility(View.VISIBLE);
                }
                if (mSourceWidgetAdapter != null) {
                    mSourceWidgetAdapter.notifyDataSetChanged();
                }

                // Keep carousel aligned from index 0 matching all other detail carousels
                if (mLucentSourceWidgetRecycler != null) {
                    mLucentSourceWidgetRecycler.post(() -> {
                        if (mLucentSourceWidgetRecycler != null) {
                            mLucentSourceWidgetRecycler.scrollToPosition(0);
                        }
                    });
                }
            });
        });
    }

    private void onSourceWidgetItemClick(Object item) {
        if (item == null || getContext() == null)
            return;
        if (item instanceof Collection coll) {
            VideoInfoActivity.startInstanceForCollection(getContext(), coll.getCollectionId(), coll.getName(),
                    mEffectiveSourceWidgetId, mEffectiveSourceWidgetTitle);
        } else if (item instanceof Tvshow show) {
            if (mCurrentVideo instanceof Episode ep
                    && ((mShowId > 0 && show.getTvshowId() == mShowId) || (ep.getShowName() != null
                            && show.getName() != null && ep.getShowName().equalsIgnoreCase(show.getName())))) {
                return;
            }
            Episode bestEp = LucentHomeFragment.findBestEpisodeForShow(getContext(), show.getTvshowId());
            if (bestEp != null) {
                VideoInfoActivity.startInstance(getContext(), bestEp, bestEp.getFileUri(), bestEp.getId(),
                        mEffectiveSourceWidgetId, mEffectiveSourceWidgetTitle);
            }
        } else if (item instanceof Video video) {
            if (mCurrentVideo != null && video.getId() == mCurrentVideo.getId()) {
                return;
            }
            VideoInfoActivity.startInstance(getContext(), video, video.getFileUri(), video.getId(),
                    mEffectiveSourceWidgetId, mEffectiveSourceWidgetTitle);
        }
    }

    private class SourceWidgetAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
        private static final int TYPE_POSTER = 0;
        private static final int TYPE_RESUME = 1;

        @Override
        public int getItemViewType(int position) {
            if (LucentWidgetManager.ID_RESUME.equals(mEffectiveSourceWidgetId)) {
                return TYPE_RESUME;
            }
            return TYPE_POSTER;
        }

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            if (viewType == TYPE_RESUME) {
                View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.lucent_item_resume_card, parent,
                        false);
                return new SourceResumeViewHolder(v);
            } else {
                View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.lucent_item_poster_card, parent,
                        false);
                return new SourcePosterViewHolder(v);
            }
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder rawHolder, int position) {
            Object obj = mSourceWidgetItems.get(position);
            Context context = rawHolder.itemView.getContext();
            boolean isDark = ThemeManager.getInstance(context).isBlackTheme();
            boolean isIncognito = PrivateMode.isActive();

            if (rawHolder instanceof SourcePosterViewHolder holder) {
                boolean isSelected = false;
                if (obj instanceof Video v && mCurrentVideo != null && v.getId() == mCurrentVideo.getId()) {
                    isSelected = true;
                } else if (obj instanceof Tvshow s && mCurrentVideo instanceof Episode ep
                        && ((mShowId > 0 && s.getTvshowId() == mShowId) || (ep.getShowName() != null
                                && s.getName() != null && ep.getShowName().equalsIgnoreCase(s.getName())))) {
                    isSelected = true;
                }

                if (holder.cardContainer != null) {
                    holder.cardContainer.setBackgroundResource(isSelected
                            ? R.drawable.lucent_episode_card_border_selected
                            : R.drawable.lucent_episode_card_border_normal);
                }

                String titleText = "";
                String subText = "";
                Uri posterUri = null;
                boolean isCollection = false;
                boolean isWatched = false;
                int progressPct = 0;

                if (obj instanceof Collection coll) {
                    isCollection = true;
                    titleText = coll.getName() != null ? coll.getName() : "";
                    int count = coll.getMovieCollectionCount() > 0 ? coll.getMovieCollectionCount() : coll.getCollectionCount();
                    subText = count > 1 ? (count + " Movies") : "Collection";
                    posterUri = coll.getPosterUri();
                    isWatched = coll.isTraktSeen();
                } else if (obj instanceof Tvshow show) {
                    titleText = show.getName() != null ? show.getName() : "";
                    subText = show.getSubtitleWithRating() != null ? show.getSubtitleWithRating() : "";
                    posterUri = show.getPosterUri();
                    isWatched = show.isWatched();
                } else if (obj instanceof Video video) {
                    titleText = video.getName() != null ? video.getName() : "";
                    if (video instanceof Episode ep) {
                        subText = "S" + ep.getSeasonNumber() + ":E" + ep.getEpisodeNumber();
                    } else if (video instanceof Movie m) {
                        subText = LucentHomeFragment.formatMovieSubtitle(m.getYear(), m.getRating());
                    }
                    posterUri = video.getPosterUri();
                    isWatched = video.isWatched();
                    if (video.getDurationMs() > 0 && video.getResumeMs() > 0) {
                        progressPct = Math.min(100, (int) ((video.getResumeMs() * 100L) / video.getDurationMs()));
                    }
                }

                int primaryColor = isIncognito ? Color.WHITE : (isDark ? Color.WHITE : Color.parseColor("#111318"));
                int secondaryColor = isIncognito ? Color.parseColor("#9A9FA8") : (isDark ? Color.parseColor("#8E929B") : Color.parseColor("#66111318"));
                if (holder.title != null) {
                    holder.title.setText(titleText);
                    holder.title.setTextColor(primaryColor);
                }
                if (holder.subtitle != null) {
                    holder.subtitle.setText(subText);
                    holder.subtitle.setTextColor(secondaryColor);
                }
                if (holder.collectionBadge != null) {
                    holder.collectionBadge.setVisibility(isCollection ? View.VISIBLE : View.GONE);
                }
                if (holder.unwatchedBadge != null) {
                    holder.unwatchedBadge.setVisibility(!isCollection && !isWatched && progressPct == 0 ? View.VISIBLE : View.GONE);
                }
                if (holder.progressBar != null) {
                    if (progressPct > 0 && !isWatched) {
                        holder.progressBar.setVisibility(View.VISIBLE);
                        holder.progressBar.setProgress(progressPct);
                    } else {
                        holder.progressBar.setVisibility(View.GONE);
                    }
                }
                if (holder.poster != null) {
                    if (posterUri != null) {
                        Picasso.get().load(posterUri).placeholder(R.drawable.filetype_new_video)
                                .error(R.drawable.filetype_new_video).fit().centerCrop().into(holder.poster);
                    } else {
                        holder.poster.setImageResource(R.drawable.filetype_new_video);
                    }
                }
                holder.itemView.setOnClickListener(v -> onSourceWidgetItemClick(obj));
            } else if (rawHolder instanceof SourceResumeViewHolder holder && obj instanceof Video video) {
                String titleText = video.getName() != null ? video.getName() : "";
                String subText = video instanceof Episode ep
                        ? ("S" + ep.getSeasonNumber() + ":E" + ep.getEpisodeNumber())
                        : (video.getYear() > 0 ? String.valueOf(video.getYear()) : "");
                int primaryColor = isIncognito ? Color.WHITE : (isDark ? Color.WHITE : Color.parseColor("#111318"));
                int secondaryColor = isIncognito ? Color.parseColor("#9A9FA8") : (isDark ? Color.parseColor("#8E929B") : Color.parseColor("#66111318"));
                if (holder.title != null) {
                    holder.title.setText(titleText);
                    holder.title.setTextColor(primaryColor);
                }
                if (holder.subtitle != null) {
                    holder.subtitle.setText(subText);
                    holder.subtitle.setTextColor(secondaryColor);
                }
                if (holder.progressBar != null) {
                    int pct = (video.getDurationMs() > 0 && video.getResumeMs() > 0)
                            ? Math.min(100, (int) ((video.getResumeMs() * 100L) / video.getDurationMs()))
                            : 0;
                    holder.progressBar.setProgress(pct);
                }
                if (holder.backdrop != null) {
                    Uri posterUri = video.getPosterUri();
                    if (posterUri != null) {
                        Picasso.get().load(posterUri).placeholder(R.drawable.filetype_new_video)
                                .error(R.drawable.filetype_new_video).fit().centerCrop().into(holder.backdrop);
                    } else {
                        holder.backdrop.setImageResource(R.drawable.filetype_new_video);
                    }
                }
                holder.itemView.setOnClickListener(v -> onSourceWidgetItemClick(video));
            }
        }

        @Override
        public int getItemCount() {
            return mSourceWidgetItems.size();
        }
    }

    private static class SourcePosterViewHolder extends RecyclerView.ViewHolder {
        final View cardContainer;
        final ImageView poster;
        final ImageView unwatchedBadge;
        final ImageView collectionBadge;
        final ProgressBar progressBar;
        final TextView title;
        final TextView subtitle;

        SourcePosterViewHolder(View v) {
            super(v);
            cardContainer = v.findViewById(R.id.movie_card_container);
            poster = v.findViewById(R.id.card_poster);
            unwatchedBadge = v.findViewById(R.id.card_unwatched_badge);
            collectionBadge = v.findViewById(R.id.card_collection_badge);
            progressBar = v.findViewById(R.id.card_progress_bar);
            title = v.findViewById(R.id.card_title);
            subtitle = v.findViewById(R.id.card_subtitle);
        }
    }

    private static class SourceResumeViewHolder extends RecyclerView.ViewHolder {
        final ImageView backdrop;
        final TextView timeRemaining;
        final ProgressBar progressBar;
        final TextView title;
        final TextView subtitle;

        SourceResumeViewHolder(View v) {
            super(v);
            backdrop = v.findViewById(R.id.card_backdrop);
            timeRemaining = v.findViewById(R.id.card_time_remaining);
            progressBar = v.findViewById(R.id.card_progress_bar);
            title = v.findViewById(R.id.card_title);
            subtitle = v.findViewById(R.id.card_subtitle);
        }
    }
}