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

package com.archos.mediacenter.video.player;

import static androidx.core.content.ContextCompat.getDrawable;

import android.app.Activity;
import android.annotation.SuppressLint;
import android.animation.Animator;
import android.animation.Animator.AnimatorListener;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.view.animation.LinearInterpolator;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.SharedPreferences.Editor;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.AnimationDrawable;
import android.graphics.drawable.Drawable;
import android.media.AudioManager;
import android.net.TrafficStats;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.os.SystemClock;
import androidx.preference.PreferenceManager;
import androidx.appcompat.app.ActionBar;

import com.archos.mediacenter.video.leanback.overlay.Clock;

import android.text.format.DateFormat;
import android.util.DisplayMetrics;
import android.view.GestureDetector;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.View.OnFocusChangeListener;
import android.widget.ProgressBar;
import android.view.View.OnGenericMotionListener;
import android.view.View.OnTouchListener;
import android.view.ViewGroup;
import android.view.Window;

import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.RelativeLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import com.archos.mediacenter.utils.RepeatingImageButton;
import com.archos.mediacenter.utils.MediaUtils;
import com.archos.mediacenter.video.R;
import com.archos.mediacenter.video.player.tvmenu.TVCardDialog;
import com.archos.mediacenter.video.player.tvmenu.TVCardView;
import com.archos.mediacenter.video.player.tvmenu.TVMenuAdapter;
import com.archos.mediacenter.video.player.tvmenu.TVUtils;
import com.archos.mediacenter.video.utils.MiscUtils;
import com.archos.mediacenter.video.utils.VideoPreferencesCommon;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Formatter;
import java.util.Locale;

import com.archos.environment.ArchosFeatures;
import static com.archos.environment.ArchosFeatures.isChromeOS;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * A view containing controls for a MediaPlayer. Typically contains the
 * buttons like "Play/Pause", "Rewind", "Fast Forward" and a progress
 * slider. It takes care of synchronizing the controls with the state
 * of the MediaPlayer.
 * <p>
 * The way to use this class is to instantiate it programatically.
 * The PlayerController will create a default set of controls
 * and put them in a window floating above your application. Specifically,
 * the controls will float above the view specified with setAnchorView().
 * The window will disappear if left idle for three seconds and reappear
 * when the user touches the anchor view.
 * <p>
 * Functions like show() and hide() have no effect when PlayerController
 * is created in an xml layout.
 *
 * PlayerController will hide and
 * show the buttons according to these rules:
 * </ul>
 * <li>The "previous" and "next" buttons are hidden until setPrevNextListeners()
 * has been called
 * <li>The "previous" and "next" buttons are visible but disabled if
 * setPrevNextListeners() was called with null listeners
 * <li>The "rewind" and "fastforward" buttons are shown unless requested
 * otherwise by using the PlayerController(Context, boolean) constructor
 * with the boolean set to false
 * </ul>
 */

public class PlayerController implements View.OnTouchListener, OnGenericMotionListener,
        GestureDetector.OnGestureListener, GestureDetector.OnDoubleTapListener {
    private static final Logger log = LoggerFactory.getLogger(PlayerController.class);
    private static final boolean DBG_ALWAYS_SHOW = false;

    private static final int MSG_FADE_OUT = 1;
    private static final int MSG_SHOW_PROGRESS = 2;
    private static final int MSG_SEEK = 3;
    private static final int MSG_SEEK_RESUME = 4;
    private static final int MSG_SWITCH_VIDEO_FORMAT = 5;
    private static final int MSG_HIDE_SYSTEM_BAR = 6;
    private static final int MSG_OVERLAY_FADE_OUT = 7;
    private static final int MSG_SWITCH_FULLSCREEN_WITH_CUTOUT = 8;
    private static final int MSG_COMMIT_SHORT_SEEK = 9;
    private static final int SHORT_SEEK_DEBOUNCE_MS = 160;

    // introducing states to inform listeners/player that it is in some specific
    // state
    public static final int STATE_NORMAL = 0;
    public static final int STATE_SEEK = 1;
    public static final int STATE_OTHER = 42;

    public static final int SEEK_LONG_INIT_DELAY = 200;
    public static final int SEEK_LONG_DELAY = 50;
    private static final int SEEK_ACCEL_MSECS[] = { 10000, 20000, 40000, 60000 };
    private static final int SEEK_SHORT_MSEC = SEEK_ACCEL_MSECS[0];
    private static final int SEEK_ACCEL_PERMIL[] = { 10, 20, 40, 80 };
    private static final int SEEK_SHORT_PERMIL = SEEK_ACCEL_PERMIL[0];
    private static final int SEEK_ACCEL_STEPS[] = { 0, 3000, 6000, 9000 };

    private static final int SEEK_RESUME_DELAY = 80;
    public static final int SEEK_PROGRESS_THRESHOLD = 4;
    public static final int SEEK_PROGRESS_TIME_THRESHOLD = 10; // ms

    protected static final int SHOW_TIMEOUT = 3000;
    protected static final float SIDE_SIZE_RATIO = (float) 0.25;

    protected static final int FLAG_SIDE_CONTROL_BAR = 0x01;
    protected static final int FLAG_SIDE_SYSTEM_BAR = 0x02;
    protected static final int FLAG_SIDE_ACTION_BAR = 0x04;
    protected static final int FLAG_SIDE_VOLUME_BAR = 0x08;
    protected static final int FLAG_SIDE_UNLOCK_INSTRUCTIONS = 0X10;
    protected static final int FLAG_SIDE_ALL_EXCEPT_UNLOCK_INSTRUCTIONS = FLAG_SIDE_CONTROL_BAR | FLAG_SIDE_SYSTEM_BAR
            | FLAG_SIDE_ACTION_BAR | FLAG_SIDE_VOLUME_BAR;
    private static final int FLAG_SIDE_ALL = FLAG_SIDE_ALL_EXCEPT_UNLOCK_INSTRUCTIONS | FLAG_SIDE_UNLOCK_INSTRUCTIONS;
    private static final String PLAYER_HELP_OVERLAY_KEY = "play_help_overlay";

    private static final int STATUS_BAR_DISABLE_NOTIFICATION_ICONS = 0x00020000;
    private static final int STATUS_BAR_DISABLE_NOTIFICATION_ALERTS = 0x00040000;
    private static final int STATUS_BAR_DISABLE_NOTIFICATION_TICKER = 0x00080000;

    final private Context mContext;
    private IPlayerControl mPlayer;
    private Window mWindow;
    private int mLayoutWidth, mLayoutHeight;
    public int floatingPlayerSize;

    private int mActionBarHeight = 0;
    private int mSystemBarHeight = 0;
    private SurfaceController mSurfaceController;
    private Settings mSettings;
    private View mRootView, mControllerView, mControllerViewLeft, mControllerViewRight;
    private ViewGroup mPlayerView;
    private ActionBar mActionBar;

    private TextView mVideoTitle;

    // Modern Infuse HUD references
    private View mLucentTopBar;
    private View mLucentCenterControls;
    private TextView mLucentPlayerTitle;
    private TextView mLucentPlayerSubtitle;
    private ImageButton mLucentBtnClose;
    private ImageButton mLucentBtnPip;
    private ImageButton mLucentBtnSettings;
    private ImageButton mLucentBtnCast;
    private ImageButton mLucentBtnQueue;

    // Network speed tracker & Scrub HUD
    private View mNetworkSpeedContainer;
    private TextView mNetworkSpeedTextView;
    private long mLastRxBytes = 0;
    private long mLastRxTime = 0;
    private double mSmoothedSpeed = 0.0;
    private long mLastActiveSpeedTime = 0;

    private View mScrubHud;
    private TextView mScrubTvTime;
    private ProgressBar mScrubProgress;
    private TextView mScrubTvDelta;
    private ImageView mScrubIvArrows;
    private boolean mIsSlidingHorizontal = false;
    private long mSlideInitialSeekPos = 0;
    private long mTargetScrubMs = -1;
    private long mLastTapHideTime = 0;

    private View mControlBar;
    private View mControlBar2;
    private ImageButton mPauseButton;
    private ImageButton mPauseButton2;
    private View mPlayLoadingSpinner;
    private View mPlayLoadingSpinner2;
    private View mLucentTimelineBar;
    private View mLucentTimelineBar2;
    private View mLucentBottomActions;
    private boolean mIsLoading = false;
    private ImageButton mBackwardButton;
    private ImageButton mForwardButton;
    private ImageButton mFormatButton;
    private ImageButton mFullscreenWithCutoutButton;
    // private ImageButton mBackwardButton2;
    // private ImageButton mForwardButton2;
    // private ImageButton mFormatButton2;
    private TextView mOsdLeftTextView;
    private TextView mOsdRightTextView;
    private TextView mOsdTopCenterTextView;
    private boolean mIsSlidingVertical = false;
    private long mLastSlideTime = 0;
    private int mSlideInitialBrightness = 15;
    private int mSlideInitialVolume = 0;
    private ImageView mCentralPlayIcon;
    private float scrollGestureVertical = 0f;
    private float scrollGestureHorizontal = 0f;
    private final float BORDER_WIDTH = MiscUtils.dp2Px(24);
    private final float SCROLL_THRESHOLD = MiscUtils.dp2Px(16);
    private final float SCROLL_ANGLE = 30;
    private SeekBar mProgress;
    private SeekBar mProgress2;
    private TextView mEndTime, mCurrentTime;
    private TextView mEndTime2, mCurrentTime2;
    private SeekFramePreviewHelper mSeekFramePreviewHelper;
    private View mSeekState;
    private View mSeekState2;
    private TextView mClock;
    private SimpleDateFormat mDateFormat;
    private boolean splitView;

    private View mVolumeBar;
    private View mVolumeBar2;
    private SeekBar mVolumeLevel;
    private RepeatingImageButton mVolumeUpButton;
    private RepeatingImageButton mVolumeDownButton;
    private SeekBar mVolumeLevel2;
    private RepeatingImageButton mVolumeUpButton2;
    private RepeatingImageButton mVolumeDownButton2;

    private StringBuilder mFormatBuilder;
    private Formatter mFormatter;
    private boolean mEnabled;
    private boolean mDragging;
    private boolean mSeekComplete;
    private int mSeekKeyDirection;
    private int mBarXYIconResource = R.drawable.video_format_arrow_horizontal;

    private static boolean mControlBarShowing, mSystemBarShowing, mSystemBarGone, mActionBarShowing, mVolumeBarShowing,
            mNavigationBarShowing, mIsNavBarOnBottom, mIsGestureAreaShowing;
    private static int mGestureAreaHeight, mControlBarHeight;
    // Static handle to the live control bar view, so SubtitleManager can resolve
    // its parent
    // for getControlBarClearanceAbove(). Cleared in detachWindow() to avoid leaking
    // the view.
    @SuppressLint("StaticFieldLeak")
    private static View sControlBarView;
    // Tallest height control_bar reached since it was last shown. The bar's height
    // jitters while
    // visible (seek spinner toggling, end-time text with/without the clock glyph),
    // and subtitles
    // must not follow that jitter, so clearance is computed from this sticky value
    // instead.
    // Reset when the bar hides and on detach.
    private static int sControlBarMaxHeight = 0;

    private boolean mVolumeBarEnabled = false;

    private boolean mSeekWasPlaying;
    private boolean mIsStopped = true;
    private boolean mJoystickSeekingActive = false;
    private int mJoystickZone = MediaUtils.JOYSTICK_ZONE_CENTER;
    private int mSeekAccelStepCount = SEEK_ACCEL_STEPS.length;

    private AudioManager mAudioManager;
    private Toast mToast = null;
    private int mNextSeek;
    private int mSeekDir;
    private int mLongSeekTime;
    private int mLastRelativePosition;
    private int mLastSeek;
    private int mLastSeekTarget = -1;
    private long mLastSeekTargetTime = 0;
    private long mLastProgressTime;
    private int mLastProgress;
    private Rect mLastCrop = new Rect();
    private int mSystemUiVisibility;
    private WindowInsetsControllerCompat mInsetsController;
    private int UIMode;
    private int testSwitchView = 0;

    private TVMenuAdapter mTVMenuAdapter;
    private View mTVMenuView;
    private View mTVMenuView2;
    private boolean isTVMenuDisplayed;
    private View mTVMenuContainer;
    private View mTVMenuContainer2;
    private boolean manualVisibilityChange;
    private FrameLayout playerControllersContainer;
    private TVCardDialog tvCardDialog = null;

    private boolean isTVMode = false;
    private long mLastTouchEventTime = -1;
    private View mPlayPauseTouchZone;
    private boolean mPlayPauseOnTouchActivated = false;
    private static boolean mFullScreenWithCutout = true;

    private GestureDetector gestureDetector;
    private float currentBrightness;
    public static int pauseTimeout = 0;

    public interface Settings {
        void switchSubtitleTrack();

        void switchAudioTrack();

        void setSubtitleDelay(int delay);
    }

    public interface OnControlBarVisibilityListener {
        void onControlBarVisibilityChanged(boolean visible);
    }

    private OnControlBarVisibilityListener mOnControlBarVisibilityListener;

    public void setOnControlBarVisibilityListener(OnControlBarVisibilityListener listener) {
        mOnControlBarVisibilityListener = listener;
    }

    @SuppressLint("InflateParams") // mVideoTitle is detached view for ActionBar setCustomView
    @SuppressWarnings("deprecation") // setStatusBarColor: pre-API 35 fallback
    public PlayerController(Context context, Window window, ViewGroup playerView, SurfaceController surfaceController,
            Settings settings, ActionBar actionBar) {
        mContext = context;
        mSurfaceController = surfaceController;
        splitView = false;
        mSettings = settings;

        gestureDetector = new GestureDetector(mContext, this);
        UIMode = VideoEffect.getDefaultMode();
        mWindow = window;

        mAudioManager = (AudioManager) mContext.getSystemService(Context.AUDIO_SERVICE);
        LayoutInflater inflater = (LayoutInflater) mContext.getSystemService(Context.LAYOUT_INFLATER_SERVICE);

        mPlayerView = playerView;
        mActionBar = actionBar;

        mVideoTitle = (TextView) inflater.inflate(R.layout.video_title, null);
        // Default to GONE, enable it if you want it
        mVideoTitle.setVisibility(View.GONE);
        mActionBar.setDisplayShowCustomEnabled(true);
        mActionBar.setCustomView(mVideoTitle);
        manualVisibilityChange = false;

        mSystemUiVisibility = 0;
        WindowCompat.setDecorFitsSystemWindows(mWindow, false);
        // setStatusBarColor is deprecated and ignored on Android 15+ (edge-to-edge
        // enforced,
        // bar is already transparent there)
        if (Build.VERSION.SDK_INT < 35) {
            mWindow.setStatusBarColor(Color.TRANSPARENT); // FLAG_TRANSLUCENT_STATUS replacement: keep status bar
                                                          // transparent when visible
        }
        mInsetsController = WindowCompat.getInsetsController(mWindow, mWindow.getDecorView());
        mInsetsController.setSystemBarsBehavior(WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        // Do not hide bars here — old code only set LAYOUT_* flags + IMMERSIVE
        // behavior, not FULLSCREEN|HIDE_NAVIGATION.
        // Bars are hidden later via showSystemBar(false) / MSG_HIDE_SYSTEM_BAR.
        manualVisibilityChange = true;

        /*
         * Hack:
         * dispatch touch events to the VolumeBar that is under the ActionBar
         */
        setRecursiveOnTouchListener(new OnTouchListener() {

            @SuppressLint("ClickableViewAccessibility")
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                // TODO Auto-generated method stub
                if (mVolumeBar != null && event.getX() <= mVolumeBar.getWidth()) {
                    return mVolumeBar.dispatchTouchEvent(event);
                }
                return false;
            }
        }, MiscUtils.getActionBarView(mWindow));
        mActionBar.getCustomView().setOnTouchListener(new View.OnTouchListener() {

            @SuppressLint("ClickableViewAccessibility")
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                if (mVolumeBar != null && event.getX() <= mVolumeBar.getWidth()) {
                    return mVolumeBar.dispatchTouchEvent(event);
                }
                return false;
            }
        });
    }

    private boolean isInfoActivityDisplayed() {
        if (mContext instanceof PlayerActivity)
            return ((PlayerActivity) mContext).isInfoActivityDisplayed();
        return false;
    }

    public void reset() {
        mDragging = false;
        mSeekWasPlaying = false;
        mIsStopped = false;
        mSeekComplete = true;
        mLastRelativePosition = mNextSeek = mLastSeek = -1;
        mLastCrop.bottom = mLastCrop.left = mLastCrop.right = mLastCrop.top = -1;
        mActionBarShowing = mControlBarShowing = mVolumeBarShowing = mSystemBarGone = false;
        mSystemBarShowing = true;
        mSeekKeyDirection = 0;
        mLastProgressTime = mLastProgress = 0;
        if (mControlBar != null)
            mControlBar.setVisibility(View.INVISIBLE);
        if (mVolumeBar != null) {
            mVolumeBar.setVisibility(View.GONE);
        }
        if (mControlBar2 != null)
            mControlBar2.setVisibility(View.INVISIBLE);
        if (mVolumeBar2 != null) {
            mVolumeBar2.setVisibility(View.GONE);
        }
        if (mCentralPlayIcon != null) {
            mCentralPlayIcon.setVisibility(View.GONE);
        }
        if (mPlayPauseTouchZone != null) {
            mPlayPauseTouchZone.setVisibility(View.INVISIBLE);
        }
        if (mClock != null) {
            mClock.setText(getDateFormat().format(new Date()));
        }
    }

    public void addToMenuContainer(View v) {
        View container1 = mControllerViewLeft.findViewById(R.id.tv_menu_container);
        if (container1 != null && container1 instanceof FrameLayout) {
            ((FrameLayout) container1).addView(v);
        }
        TVCardDialog dialog = null;
        View cardView = v.findViewById(R.id.card_view);
        if (cardView instanceof TVCardDialog) {
            dialog = (TVCardDialog) cardView;
            // Keep the primary dialog on every TV layout. Previously this was assigned only
            // when a split-screen slave controller existed, leaving normal Android TV
            // playback
            // unable to dismiss the overlay through the predictive-back callback.
            tvCardDialog = dialog;
        }
        if (mControllerViewRight != null) {
            View container2 = mControllerViewRight.findViewById(R.id.tv_menu_container);
            if (container2 != null && container2 instanceof FrameLayout) {
                // then we have to inflate a slave view
                if (dialog != null) {
                    ((FrameLayout) container2).addView(dialog.createSlaveView());
                }
            }
        }
    }

    private void initMenuAdapter(View v) {
        mTVMenuView = v.findViewById(R.id.my_recycler_view);
        if (mTVMenuView != null) {
            mTVMenuAdapter = new TVMenuAdapter((FrameLayout) mTVMenuView, mContext, mWindow);
            mTVMenuAdapter.setOnFocusOutListener(new TVCardView.onFocusOutListener() {
                @Override
                public boolean onFocusOut(int keyCode) {
                    // TODO Auto-generated method stub
                    if (keyCode == KeyEvent.KEYCODE_DPAD_UP || keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
                        // showTVMenu(false);
                        return true;
                    }

                    return false;
                }
            });

        }
        showTVMenu(false);
    }

    /*
     * 
     * Init controller initialize what is in player_controller_inside.xml. Main view
     * means that this
     * part can have focus (for TV). Any secondary view will just reproduce the same
     * visual behavior
     * for split view, like side by side
     * 
     */

    private void initControllerView(View v, boolean isMainView) {
        // next TV menu

        View mControlBar = v.findViewById(R.id.control_bar);

        if (mControlBar != null && isMainView) {
            mControlBar.setOnFocusChangeListener(new OnFocusChangeListener() {
                @Override
                public void onFocusChange(View v, boolean hasFocus) {
                    // TODO Auto-generated method stub
                }
            });
        }
        ImageButton mPauseButton = (ImageButton) v.findViewById(R.id.pause);
        if (mPauseButton != null) {

            mPauseButton.setOnClickListener(mPauseListener);
        }

        View playPauseTouchZone = v.findViewById(R.id.play_touch_zone);
        if (playPauseTouchZone != null && mPlayPauseOnTouchActivated)
            playPauseTouchZone.setOnClickListener(mPauseListener);

        // Find central play icon
        ImageView centralPlayIcon = (ImageView) v.findViewById(R.id.central_play_icon);
        if (log.isDebugEnabled())
            log.debug("initControllerView: looking for central_play_icon in v, found = {}", (centralPlayIcon != null));

        mForwardButton = (ImageButton) v.findViewById(R.id.forward);
        if (mForwardButton != null) {
            mForwardButton.setOnClickListener(mForwardListener);
            mForwardButton.setOnLongClickListener(mForwardLongListener);
        }

        mBackwardButton = (ImageButton) v.findViewById(R.id.backward);
        if (mBackwardButton != null) {
            mBackwardButton.setOnClickListener(mBackwardListener);
            mBackwardButton.setOnLongClickListener(mBackwardLongListener);
        }

        mFormatButton = (ImageButton) v.findViewById(R.id.format);
        if (mFormatButton != null) {
            mFormatButton.setOnClickListener(mFormatListener);
            updateFormat();
        }

        mOsdTopCenterTextView = v.findViewById(R.id.osd_top_center);

        ImageButton fullscreenWithCutoutButton = (ImageButton) v.findViewById(R.id.fullscreen_cutouts);
        if (fullscreenWithCutoutButton != null) {
            // If we have a Cutout, show the Fullscreen with Cutouts Button
            if (hasCutout()) {
                setFullscreenWithCutoutButtonIcon(mSurfaceController.mFullScreenWithCutout);
                fullscreenWithCutoutButton
                        .setVisibility((isTVMode || TVUtils.isTV(mContext)) ? View.GONE : View.VISIBLE);
                fullscreenWithCutoutButton.setOnClickListener(fullscreenWithCutoutListener);
            } else {
                fullscreenWithCutoutButton.setVisibility(View.GONE);
                fullscreenWithCutoutListener = null;
                fullscreenWithCutoutButton = null;
            }
        }

        SeekBar mProgress = (SeekBar) v.findViewById(R.id.seek_progress);
        if (mProgress != null) {
            mProgress.setThumb(null);
            mProgress.setSplitTrack(false);
            mProgress.setOnSeekBarChangeListener(mProgressListener);

            mProgress.setMax(1000);
        }

        View volumeBar = v.findViewById(R.id.volume_bar);

        if (isChromeOS(mContext)) {
            if (volumeBar != null)
                volumeBar.setVisibility(View.GONE);
            mControlBar.setPadding(0, 0, 0, 0);
            volumeBar = null;
        }

        final View finalVolumeBar = volumeBar;
        if (finalVolumeBar != null) {
            if (isMainView) {
                // mVolumeBar.setFocusable(true);
                finalVolumeBar.setOnFocusChangeListener(new OnFocusChangeListener() {
                    @Override
                    public void onFocusChange(View v, boolean hasFocus) {
                        // The focus display is handled by mPlayerController
                        int resId = hasFocus ? R.drawable.volume_bar_background_focused
                                : R.drawable.volume_bar_background;
                        finalVolumeBar.setBackgroundResource(resId);
                        if (mVolumeBar2 != null)
                            mVolumeBar2.setBackgroundResource(resId);

                    }
                });

            }
            mVolumeBarEnabled = true;
            SeekBar mVolumeLevel = (SeekBar) v.findViewById(R.id.volume_level);
            if (mVolumeLevel != null) {
                mVolumeLevel.setMax(mAudioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
                mVolumeLevel.setOnSeekBarChangeListener(mVolumeLevelListener);

            }
            RepeatingImageButton mVolumeUpButton = (RepeatingImageButton) v.findViewById(R.id.volume_up);
            mVolumeUpButton.setOnClickListener(mVolumeUpListener);
            mVolumeUpButton.setRepeatListener(mVolumeUpRepeatListener, 100);
            RepeatingImageButton mVolumeDownButton = (RepeatingImageButton) v.findViewById(R.id.volume_down);
            mVolumeDownButton.setOnClickListener(mVolumeDownListener);
            mVolumeDownButton.setRepeatListener(mVolumeDownRepeatListener, 100);

            if (isMainView) {

                this.mVolumeUpButton = mVolumeUpButton;
                this.mVolumeDownButton = mVolumeDownButton;
                this.mVolumeLevel = mVolumeLevel;
            } else {
                this.mVolumeUpButton2 = mVolumeUpButton;
                this.mVolumeDownButton2 = mVolumeDownButton;
                this.mVolumeLevel2 = mVolumeLevel;
            }

        } else {
            mVolumeBarEnabled = false;
        }
        View unlockInstructions = v.findViewById(R.id.unlock_instructions);
        View lock = null;

        if (isMainView) {
            this.mUnlockInstructions = unlockInstructions;
            this.mVolumeBar = volumeBar;
            this.mPlayPauseTouchZone = playPauseTouchZone;
            this.mCentralPlayIcon = centralPlayIcon;
            this.mControlBar = mControlBar;
            sControlBarView = mControlBar;
            if (mControlBar != null) {
                // control_bar is GONE until first shown, so its geometry is stale when
                // OnControlBarVisibilityListener fires on the first show. Re-notify once it
                // has really been laid out so subtitles clear the whole bar.
                // Deliberately NOT on every size change: the bar's height jitters during
                // playback and notifying each time makes the subtitles bounce. Notify only when
                // - the bar reaches a new maximum height (first layout, or it genuinely grew),
                // or
                // - it was merely translated (same height, e.g. nav bar hid/showed).
                mControlBar.addOnLayoutChangeListener((bar, l, t, r, b, ol, ot, or_, ob) -> {
                    int h = b - t;
                    int oh = ob - ot;
                    boolean grew = h > sControlBarMaxHeight;
                    if (grew)
                        sControlBarMaxHeight = h;
                    boolean translated = h > 0 && h == oh && t != ot;
                    if (grew || translated) {
                        // View.layout() sets isLaidOut() only AFTER it has called the layout-change
                        // listeners, so notifying here would make getControlBarClearanceAbove()
                        // see an un-laid-out bar and return 0. Defer until layout has completed.
                        bar.post(() -> {
                            if (bar == sControlBarView && mOnControlBarVisibilityListener != null)
                                mOnControlBarVisibilityListener.onControlBarVisibilityChanged(mControlBarShowing);
                        });
                    }
                });
            }
            this.mPauseButton = mPauseButton;
            this.mPlayLoadingSpinner = v.findViewById(R.id.play_loading_spinner);
            this.mLucentTimelineBar = v.findViewById(R.id.lucent_timeline_bar);
            this.mFormatButton = mFormatButton;
            this.mFullscreenWithCutoutButton = fullscreenWithCutoutButton;
            setFullscreenWithCutoutButtonIcon(mSurfaceController.mFullScreenWithCutout);
            this.mBackwardButton = mBackwardButton;
            this.mForwardButton = mForwardButton;
            this.mProgress = mProgress;
            if (this.mProgress != null && this.mProgress.getParent() instanceof android.view.ViewGroup) {
                android.view.ViewGroup vg = (android.view.ViewGroup) this.mProgress.getParent();
                vg.setClipChildren(false);
                vg.setClipToPadding(false);
            }
            mEndTime = (TextView) v.findViewById(R.id.time);
            mSeekState = v.findViewById(R.id.seek_state);
            mCurrentTime = (TextView) v.findViewById(R.id.time_current);
            if (mSeekFramePreviewHelper == null && mContext != null) {
                mSeekFramePreviewHelper = new SeekFramePreviewHelper(mContext);
            }
            if (mSeekFramePreviewHelper != null) {
                mSeekFramePreviewHelper.bindViews(v);
            }

            // Bind Modern Infuse HUD views
            mLucentTopBar = v.findViewById(R.id.lucent_top_bar);
            mLucentCenterControls = v.findViewById(R.id.lucent_center_controls);
            mLucentPlayerTitle = v.findViewById(R.id.lucent_player_title);
            mLucentPlayerSubtitle = v.findViewById(R.id.lucent_player_subtitle);
            mLucentBtnClose = v.findViewById(R.id.lucent_btn_close);
            mLucentBtnPip = v.findViewById(R.id.lucent_btn_pip);
            mLucentBtnSettings = v.findViewById(R.id.lucent_btn_settings);
            mLucentBtnCast = v.findViewById(R.id.lucent_btn_cast);
            mLucentBtnQueue = v.findViewById(R.id.lucent_btn_queue);
            mLucentBottomActions = v.findViewById(R.id.lucent_bottom_actions);

            mNetworkSpeedContainer = v.findViewById(R.id.lucent_network_speed_container);
            mNetworkSpeedTextView = (TextView) v.findViewById(R.id.lucent_tv_network_speed);
            mScrubHud = v.findViewById(R.id.lucent_scrub_hud);
            mScrubTvTime = (TextView) v.findViewById(R.id.lucent_scrub_tv_time);
            mScrubProgress = (ProgressBar) v.findViewById(R.id.lucent_scrub_progress);
            mScrubTvDelta = (TextView) v.findViewById(R.id.lucent_scrub_tv_delta);
            mScrubIvArrows = (ImageView) v.findViewById(R.id.lucent_scrub_iv_arrows);

            if (mLucentBtnClose != null) {
                mLucentBtnClose.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View view) {
                        if (mContext instanceof Activity) {
                            ((Activity) mContext).finish();
                        }
                    }
                });
            }

            if (mLucentBtnPip != null) {
                mLucentBtnPip.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View view) {
                        if (mContext instanceof PlayerActivity) {
                            ((PlayerActivity) mContext).startPictureInPicture();
                        }
                    }
                });
            }

            if (mLucentBtnSettings != null) {
                mLucentBtnSettings.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View view) {
                        if (mContext instanceof PlayerActivity) {
                            if (LucentPlaybackQueueDrawer.isOpen(mControllerViewLeft)) {
                                LucentPlaybackQueueDrawer.hide(mControllerViewLeft);
                            }
                            if (LucentPlayerSettingsDrawer.isOpen(mControllerViewLeft)) {
                                LucentPlayerSettingsDrawer.hide(mControllerViewLeft);
                            } else {
                                cancelFadeOut();
                                LucentPlayerSettingsDrawer.show(mControllerViewLeft, (PlayerActivity) mContext,
                                        Player.sPlayer);
                            }
                        }
                    }
                });
            }

            if (mLucentBtnCast != null) {
                mLucentBtnCast.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View view) {
                        Toast.makeText(mContext, "Cast: Searching for wireless displays...", Toast.LENGTH_SHORT).show();
                    }
                });
            }

            if (mLucentBtnQueue != null) {
                mLucentBtnQueue.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View view) {
                        android.util.Log.i("LucentQueue", "mLucentBtnQueue.onClick fired! mContext=" + mContext);
                        if (mContext instanceof PlayerActivity) {
                            if (LucentPlayerSettingsDrawer.isOpen(mControllerViewLeft)) {
                                LucentPlayerSettingsDrawer.hide(mControllerViewLeft);
                            }
                            if (LucentPlaybackQueueDrawer.isOpen(mControllerViewLeft)) {
                                android.util.Log.i("LucentQueue", "Queue drawer currently open, closing it.");
                                LucentPlaybackQueueDrawer.hide(mControllerViewLeft);
                            } else {
                                android.util.Log.i("LucentQueue", "Queue drawer closed, opening it.");
                                cancelFadeOut();
                                LucentPlaybackQueueDrawer.show(mControllerViewLeft, (PlayerActivity) mContext);
                            }
                        } else {
                            android.util.Log.e("LucentQueue", "mContext is not PlayerActivity: " + mContext);
                        }
                    }
                });
            } else {
                android.util.Log.e("LucentQueue", "mLucentBtnQueue is null in initControllerView!");
            }

            if (mVideoTitle != null && mVideoTitle.getText() != null && mLucentPlayerTitle != null) {
                mLucentPlayerTitle.setText(mVideoTitle.getText());
            }

            // The clock is only for actual leanback devices
            if (mContext.getPackageManager().hasSystemFeature(PackageManager.FEATURE_LEANBACK)
                    || isChromeOS(mContext)) {
                if (log.isDebugEnabled())
                    log.debug("initControllerView: FEATURE_LEANBACK");
                mClock = (TextView) v.findViewById(R.id.clock);
                if (mClock != null) {
                    // in the player we change the typeface and add shadow to improve visibility
                    // over the video plane
                    mClock.setShadowLayer(2, 0, 0, Color.BLACK);
                    mClock.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
                    mClock.setTextColor(Color.WHITE);
                    if (DateFormat.is24HourFormat(mContext)) {
                        mDateFormat = new SimpleDateFormat("HH:mm", Locale.getDefault());
                    } else {
                        mDateFormat = new SimpleDateFormat("h:mm", Locale.getDefault());
                    }
                    updateClock();
                }
            } else if (log.isDebugEnabled())
                log.debug("initControllerView: no FEATURE_LEANBACK");
        } else {
            this.mUnlockInstructions2 = unlockInstructions;
            this.mVolumeBar2 = mVolumeBar;
            this.mControlBar2 = mControlBar;
            this.mPauseButton2 = mPauseButton;
            this.mPlayLoadingSpinner2 = v.findViewById(R.id.play_loading_spinner);
            this.mLucentTimelineBar2 = v.findViewById(R.id.lucent_timeline_bar);
            // this.mFormatButton2=mFormatButton;
            // this.mBackwardButton2=mBackwardButton;
            this.mProgress2 = mProgress;
            // this.mForwardButton2=mForwardButton ;
            mCurrentTime2 = (TextView) v.findViewById(R.id.time_current);
            mEndTime2 = (TextView) v.findViewById(R.id.time);
            mSeekState2 = v.findViewById(R.id.seek_state);
        }

        updateVolumeBar();
        updateLucentVolumePill();
        mFormatBuilder = new StringBuilder();
        mFormatter = new Formatter(mFormatBuilder, Locale.getDefault());

        mActionBar.hide();

        if (mIsLocked)
            lock();
    }

    public void updateLucentVolumePill() {
        // Volume slider removed from HUD, handled by swipe OSD
    }

    public void setSizes(int displayWidth, int displayHeight, int layoutWidth, int layoutHeight) {
        mLayoutWidth = ViewGroup.LayoutParams.MATCH_PARENT;
        mLayoutHeight = ViewGroup.LayoutParams.MATCH_PARENT;
        mSystemBarHeight = 0;
        if (log.isDebugEnabled())
            log.debug("CONFIG setSizes MATCH_PARENT display: {}x{}", displayWidth, displayHeight);
        if (mControllerView != null) {
            if (log.isDebugEnabled())
                log.debug("CONFIG setSizes, mControllerView != null, recreate whole layout");
            detachWindow();
            attachWindow();
        } else {
            if (log.isDebugEnabled())
                log.debug("CONFIG setSizes, mControllerView == null, doing nothing");
        }
    }

    // setOnSystemUiVisibilityChangeListener is the only reliable way to track
    // transient bar visibility;
    // no WindowInsetsControllerCompat equivalent exists for this use case.
    @SuppressLint("InflateParams") // Controller views are detached before being added with custom
                                   // RelativeLayout.LayoutParams to mPlayerView
    @SuppressWarnings("deprecation")
    private void attachWindow() {
        SharedPreferences mPreferences = PreferenceManager.getDefaultSharedPreferences(mContext);
        if (mPreferences != null)
            mFullScreenWithCutout = mPreferences.getBoolean("enable_cutout_mode_short_edges", true);

        if (log.isDebugEnabled())
            log.debug(
                    "CONFIG attachWindow getStatusBarHeight={}, getNavigationBarHeight={}, getActionBarHeight={}, getGestureAreaHeight={}, isGestureAreaDisplayed={}, ",
                    MiscUtils.getStatusBarHeight(mContext), MiscUtils.getNavigationBarHeight(mContext),
                    MiscUtils.getActionBarHeight(mContext),
                    MiscUtils.getGestureAreaHeight(mContext), MiscUtils.isGestureAreaDisplayed(mContext));

        if (mControllerView != null)
            return;
        LayoutInflater inflater = (LayoutInflater) mContext.getSystemService(Context.LAYOUT_INFLATER_SERVICE);
        int layoutID = R.layout.player_controller;
        mControllerView = inflater.inflate(layoutID, null);
        if (mControllerView == null)
            return;
        mControllerView.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);

        mControllerView.setOnTouchListener(this);
        mControllerView.setOnGenericMotionListener(this);
        // twice for sidebyside and topbottom view
        mControllerViewLeft = inflater.inflate(R.layout.player_controller_inside, null);
        if (mControllerViewLeft != null) {
            mControllerViewLeft.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
            mControllerViewLeft.setOnTouchListener(this);
            mOsdLeftTextView = mControllerViewLeft.findViewById(R.id.osd_left);
            mOsdRightTextView = mControllerViewLeft.findViewById(R.id.osd_right);
            mOsdTopCenterTextView = mControllerViewLeft.findViewById(R.id.osd_top_center);
            mControllerViewLeft.setOnKeyListener(new View.OnKeyListener() {
                @Override
                public boolean onKey(View v, int keyCode, KeyEvent event) {
                    // TODO Auto-generated method stub
                    return PlayerController.this.onKey(keyCode, event);
                }
            });
        }

        initControllerView(mControllerViewLeft, true);
        if (mControllerViewLeft != null) {
            mControllerViewLeft.setOnKeyListener(new View.OnKeyListener() {

                @Override
                public boolean onKey(View v, int keyCode, KeyEvent event) {
                    // TODO Auto-generated method stub
                    return PlayerController.this.onKey(keyCode, event);
                }
            });
        }

        if (mControllerView == null)
            return;

        playerControllersContainer = (FrameLayout) mControllerView.findViewById(R.id.playerControllersContainer);
        if (playerControllersContainer != null && mControllerViewLeft != null) {
            FrameLayout.LayoutParams lpLeft = new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT);
            playerControllersContainer.addView(mControllerViewLeft, lpLeft);
        }

        if (log.isDebugEnabled())
            log.debug("CONFIG attachWindow: MATCH_PARENT");
        RelativeLayout.LayoutParams params = new RelativeLayout.LayoutParams(
                RelativeLayout.LayoutParams.MATCH_PARENT,
                RelativeLayout.LayoutParams.MATCH_PARENT);
        params.setMargins(0, 0, 0, 0);
        mPlayerView.addView(mControllerView, params);
        if (log.isDebugEnabled())
            log.debug("CONFIG attachWindow, adjustControllerViewForInsets();");

        if (mControllerView != null) {
            mRootView = mControllerView.getRootView();
            // note OnApplyWindowInsetsListener does not update when navigation bar fades
            // away, OnGlobalLayoutListener or addOnPreDrawListener are constantly
            // triggering -> only setOnSystemUiVisibilityChangeListener works
            // however setOnSystemUiVisibilityChangeListener is unreliable on Android 6.0
            // thus use addOnLayoutChangeListener
            // in reality we need to do combination of setOnApplyWindowInsetsListener to get
            // insets but not updated when UI mode changes and thus combine with
            // setOnSystemUiVisibilityChangeListener

            // insets observer is needed for rotation
            mControllerView.setOnApplyWindowInsetsListener((v, insets) -> {
                if (log.isDebugEnabled())
                    log.debug("attachWindow, onApplyWindowInsetsListener");
                adjustView();
                return insets;
            });

            // ui visibility listener is needed for UI mode changes
            // No WindowInsetsControllerCompat equivalent for transient bar visibility
            // tracking;
            // setOnSystemUiVisibilityChangeListener remains the only reliable option here.
            // noinspection deprecation
            mRootView.setOnSystemUiVisibilityChangeListener(visibility -> {
                // noinspection deprecation
                mNavigationBarShowing = (visibility & View.SYSTEM_UI_FLAG_HIDE_NAVIGATION) == 0;
                // noinspection deprecation
                mSystemBarShowing = (visibility & View.SYSTEM_UI_FLAG_FULLSCREEN) == 0;
                // SYSTEM_UI_FLAG_LOW_PROFILE is no longer set by WindowInsetsControllerCompat;
                // mActionBarShowing is tracked directly by showActionBar(), so skip update
                // here.
                mIsNavBarOnBottom = MiscUtils.isNavigationBarOnBottom(mRootView, mContext);
                mIsGestureAreaShowing = MiscUtils.isGestureAreaDisplayed(mContext);
                mGestureAreaHeight = MiscUtils.getGestureAreaHeight(mContext);
                // assume that controlBar (seek bar + controls) is visible if
                // mNavigationBarShowing || mIsGestureAreaShowing
                mControlBarHeight = (mNavigationBarShowing || mIsGestureAreaShowing ? mControlBar.getHeight() : 0);
                if (log.isDebugEnabled())
                    log.debug(
                            "attachWindow, setOnSystemUiVisibilityChangeListener: mNavigationBarShowing={}, mSystemBarShowing={}, mActionBarShowing={}, mControlBarShowing={}, mIsNavBarOnBottom={}, mIsGestureAreaShowing={}",
                            mNavigationBarShowing, mSystemBarShowing, mActionBarShowing, mControlBarShowing,
                            mIsNavBarOnBottom, mIsGestureAreaShowing);
                adjustView();
            });

        }
        if (log.isDebugEnabled())
            log.debug("CONFIG attachWindow, mPlayerView.addView");

        initMenuAdapter(mControllerViewLeft);
        switchMode(TVUtils.isTV(mContext));
        setUIMode(UIMode);

        // help overlay
        if (mContext instanceof PlayerActivity) {
            if (((PlayerActivity) mContext).isPluggedOnTv()) {
                mPreferences = mContext.getSharedPreferences(MediaUtils.SHARED_PREFERENCES_NAME, mContext.MODE_PRIVATE);
                if (!mPreferences.getBoolean(PLAYER_HELP_OVERLAY_KEY, false)) {
                    showHelpOverlay(mControllerViewLeft);
                    if (mControllerViewRight != null && UIMode != VideoEffect.NORMAL_2D_MODE) {
                        showHelpOverlay(mControllerViewRight);
                    }
                    Editor ed = mPreferences.edit();
                    ed.putBoolean(PLAYER_HELP_OVERLAY_KEY, true);
                    ed.apply();
                    sendOverlayFadeOut(6000);
                }
            }
        }
        showControlBar(mControlBarShowing);
    }

    private void adjustView() {
        if (mControlBar != null) {
            mControlBarHeight = (mNavigationBarShowing || mIsGestureAreaShowing ? mControlBar.getHeight() : 0);
        }
        if (mControllerView != null) {
            ViewGroup.LayoutParams lp = mControllerView.getLayoutParams();
            if (lp instanceof RelativeLayout.LayoutParams) {
                RelativeLayout.LayoutParams rlp = (RelativeLayout.LayoutParams) lp;
                rlp.width = RelativeLayout.LayoutParams.MATCH_PARENT;
                rlp.height = RelativeLayout.LayoutParams.MATCH_PARENT;
                rlp.setMargins(0, 0, 0, 0);
                mControllerView.setLayoutParams(rlp);
            }
        }
    }

    public static int getControlBarCurrentHeight() {
        return mControlBarHeight;
    }

    /**
     * Pixels the on-screen control bar reaches above the bottom edge of the given
     * reference
     * view, or 0 if the bar is not currently shown (or not laid out yet).
     *
     * Unlike getControlBarCurrentHeight() (0 unless the nav bar / gesture area
     * happens to be
     * showing, so unreliable on TV) this measures control_bar's real on-screen top
     * edge, so it
     * is correct for every layout variant. The bar's height is NOT a fixed dimen:
     * - land / sw500dp-notouch / sw600dp: a single row, sized by
     * player2014_bar_width.
     * - default (portrait phone): a vertical LinearLayout (wrap_content) holding
     * the seek
     * bar + time row AND the button row, well over 100dp tall, and never using
     * player2014_bar_width at all.
     * control_bar's top is the top of everything in it (seek bar, times, buttons),
     * so the
     * distance from there to the reference view's bottom is the clearance text
     * subtitles need.
     *
     * The bar is GONE until first shown, so its position is only valid after its
     * first layout.
     * This returns 0 until then; initControllerView() registers a layout listener
     * that
     * re-notifies OnControlBarVisibilityListener once the bar has actually been
     * laid out, so
     * SubtitleManager recomputes with fresh geometry.
     *
     * Tracks only the main pane's bar (sControlBarView is set from the isMainView
     * branch of
     * initControllerView()). splitView/mControlBar2 is private to PlayerController,
     * so there
     * is no second SubtitleManager/SubtitleEngine instance that could ask for
     * clearance
     * against the secondary pane's bar. If a future change wires subtitles into
     * split-view,
     * this will need its own reference per pane.
     */
    public static int getControlBarClearanceAbove(View reference) {
        if (!mControlBarShowing || reference == null || sControlBarView == null)
            return 0;
        if (sControlBarView.getVisibility() != View.VISIBLE
                || !sControlBarView.isLaidOut() || !reference.isLaidOut())
            return 0;
        int[] barLoc = new int[2];
        int[] refLoc = new int[2];
        sControlBarView.getLocationOnScreen(barLoc);
        reference.getLocationOnScreen(refLoc);
        // The bar is bottom-anchored, so derive its top from its bottom and the sticky
        // maximum
        // height. This ignores transient height jitter, which would otherwise move the
        // subtitles.
        int barBottom = barLoc[1] + sControlBarView.getHeight();
        int barTop = barBottom - Math.max(sControlBarView.getHeight(), sControlBarMaxHeight)
                + sControlBarView.getPaddingTop();
        int refBottom = refLoc[1] + reference.getHeight();
        return Math.max(refBottom - barTop, 0);
    }

    public static boolean isControlBarShowing() {
        return mControlBarShowing;
    }

    public static boolean isActionBarShowing() {
        return mActionBarShowing;
    }

    private void showHelpOverlay(View controllerView) {
        View overlay = controllerView.findViewById(R.id.help_overlay);
        if (overlay != null) {
            overlay.setAlpha(0);
            overlay.setVisibility(View.VISIBLE);
            overlay.animate().alpha(1);
            ImageView icon = (ImageView) overlay.findViewById(R.id.up_arrow_image);
            if (icon.getBackground() instanceof AnimationDrawable) {
                ((AnimationDrawable) icon.getBackground()).start();
            }
        }
    }

    private void detachWindow() {
        if (mControllerView == null)
            return;
        if (log.isDebugEnabled())
            log.debug("detachWindow");
        mPlayerView.removeView(mControllerView);
        mControllerView = null;
        mControllerViewLeft = null;
        mControllerViewRight = null;
        sControlBarView = null;
        sControlBarMaxHeight = 0;
    }

    public void setMediaPlayer(IPlayerControl player) {
        reset();

        mPlayer = player;
        updatePausePlay();
    }

    private void startLoadingSpinner() {
        if (mPlayLoadingSpinner != null) {
            mPlayLoadingSpinner.setVisibility(View.VISIBLE);
        }
        if (mPlayLoadingSpinner2 != null) {
            mPlayLoadingSpinner2.setVisibility(View.VISIBLE);
        }
    }

    private void stopLoadingSpinner() {
        if (mPlayLoadingSpinner != null) {
            mPlayLoadingSpinner.setVisibility(View.GONE);
        }
        if (mPlayLoadingSpinner2 != null) {
            mPlayLoadingSpinner2.setVisibility(View.GONE);
        }
    }

    public void setLoading(boolean loading) {
        mIsLoading = loading;
        if (loading) {
            cancelFadeOut();
            mControlBarShowing = true;
            startLoadingSpinner();
            if (mLucentCenterControls != null) {
                mLucentCenterControls.setVisibility(View.GONE);
            }
            // Keep timeline and name visible at bottom during loading
            if (mControlBar != null) {
                mControlBar.setVisibility(View.VISIBLE);
            }
            if (mControlBar2 != null) {
                mControlBar2.setVisibility(View.VISIBLE);
            }
            if (mLucentPlayerTitle != null) {
                mLucentPlayerTitle.setVisibility(View.VISIBLE);
            }
            if (mLucentPlayerSubtitle != null) {
                mLucentPlayerSubtitle.setVisibility(
                        mLucentPlayerSubtitle.getText() != null && mLucentPlayerSubtitle.getText().length() > 0
                                ? View.VISIBLE : View.GONE);
            }
            if (mLucentTimelineBar != null) {
                mLucentTimelineBar.setVisibility(View.VISIBLE);
            }
            if (mLucentTimelineBar2 != null) {
                mLucentTimelineBar2.setVisibility(View.VISIBLE);
            }
            // Hide controls (settings, queue in bottom actions, and top bar)
            if (mLucentBottomActions != null) {
                mLucentBottomActions.setVisibility(View.GONE);
            }
            if (mLucentTopBar != null) {
                mLucentTopBar.setVisibility(View.GONE);
            }
            if (mNetworkSpeedContainer != null) {
                mNetworkSpeedContainer.setVisibility(View.GONE);
            }
        } else {
            stopLoadingSpinner();
            if (mPauseButton != null) {
                mPauseButton.setVisibility(View.VISIBLE);
                if (mPauseButton.getParent() instanceof View) {
                    ((View) mPauseButton.getParent()).setVisibility(View.VISIBLE);
                }
            }
            if (mPauseButton2 != null) {
                mPauseButton2.setVisibility(View.VISIBLE);
                if (mPauseButton2.getParent() instanceof View) {
                    ((View) mPauseButton2.getParent()).setVisibility(View.VISIBLE);
                }
            }
            if (mBackwardButton != null && mBackwardButton.getParent() instanceof View) {
                ((View) mBackwardButton.getParent()).setVisibility(View.VISIBLE);
            }
            if (mForwardButton != null && mForwardButton.getParent() instanceof View) {
                ((View) mForwardButton.getParent()).setVisibility(View.VISIBLE);
            }
            if (mLucentBottomActions != null) {
                mLucentBottomActions.setVisibility(View.VISIBLE);
            }
            if (mLucentCenterControls != null) {
                mLucentCenterControls.setVisibility(mControlBarShowing ? View.VISIBLE : View.GONE);
            }
            if (mLucentTimelineBar != null) {
                mLucentTimelineBar.setVisibility(mControlBarShowing ? View.VISIBLE : View.GONE);
            }
            if (mLucentTimelineBar2 != null) {
                mLucentTimelineBar2.setVisibility(mControlBarShowing ? View.VISIBLE : View.GONE);
            }
            if (mControlBar != null) {
                mControlBar.setVisibility(mControlBarShowing ? View.VISIBLE : View.GONE);
            }
            if (mControlBar2 != null) {
                mControlBar2.setVisibility(mControlBarShowing ? View.VISIBLE : View.GONE);
            }
            if (mLucentTopBar != null) {
                mLucentTopBar.setVisibility(mControlBarShowing ? View.VISIBLE : View.GONE);
            }
            if (mControlBarShowing) {
                sendFadeOut(SHOW_TIMEOUT);
            }
        }
        updatePauseButton();
    }

    public boolean isLoading() {
        return mIsLoading;
    }

    /**
     * Disable pause or seek buttons if the stream cannot be paused or seeked.
     * This requires the control interface to be a MediaControlExt
     */
    private void updatePauseButton() {
        if (mSeekState == null || mPauseButton == null || mFormatButton == null)
            return;
        if (mIsLoading) {
            startLoadingSpinner();
        } else {
            stopLoadingSpinner();
            if (mLucentTimelineBar != null && mControlBarShowing) {
                mLucentTimelineBar.setVisibility(View.VISIBLE);
            }
            if (mLucentTimelineBar2 != null && mControlBarShowing) {
                mLucentTimelineBar2.setVisibility(View.VISIBLE);
            }
        }
        if (mIsLoading) {
            mSeekState.setVisibility(View.VISIBLE);
        } else {
            mSeekState.setVisibility(View.GONE);
        }
        if (mPauseButton != null) {
            boolean canPause = Player.sPlayer != null && Player.sPlayer.canPause();
            mPauseButton.setEnabled(mEnabled && canPause);
            if (mPauseButton2 != null)
                mPauseButton2.setEnabled(mEnabled && canPause);
        }
        if (mFormatButton != null) {
            mFormatButton.setEnabled(mEnabled);
        }
    }

    private void updateButtons() {
        if (mIsStopped)
            return;
        updatePauseButton();

        boolean canSeekBackward = Player.sPlayer != null && Player.sPlayer.canSeekBackward();
        boolean canSeekForward = Player.sPlayer != null && Player.sPlayer.canSeekForward();

        if (mBackwardButton != null) {
            mBackwardButton.setEnabled(mEnabled && canSeekBackward);
        }
        if (mForwardButton != null) {
            mForwardButton.setEnabled(mEnabled && canSeekForward);
        }
        if (mProgress != null) {
            mProgress.setEnabled(mEnabled && (canSeekForward || canSeekBackward));
        }
    }

    public boolean isShowing() {
        return mControlBarShowing || mActionBarShowing || mVolumeBarShowing;
    }

    private void setVisibility(final View view, boolean show, boolean doAnim) {
        if (mIsStopped)
            return;
        if (show)
            view.setVisibility(View.VISIBLE);
        else
            view.setVisibility(View.GONE);
    }

    private void showActionBar(boolean show) {
        if (!isTVMode && !TVUtils.isTV(mContext)) {
            if (mActionBar != null && mActionBar.isShowing()) {
                mActionBar.hide();
            }
            mActionBarShowing = false;
            return;
        }
        if (isTVMode || TVUtils.isTV(mContext)) {
            if (!mControlBarShowing || Player.sPlayer == null)
                show = false;
        }
        if (mActionBarShowing != show || mActionBar.isShowing() != show) {
            if (show)
                mActionBar.show();
            else
                mActionBar.hide();
        }
        mActionBarShowing = show;
    }

    public View getVolumeBar() {
        return mVolumeBar;
    }

    public View getControlBar() {
        return mControlBar;
    }

    protected void showSystemBar(boolean show) {
        if (log.isDebugEnabled())
            log.debug("showSystemBar {}", show);
        if (mInsetsController != null) {
            // Keep Android OS status bar always hidden (VidHub style)
            mInsetsController.hide(WindowInsetsCompat.Type.statusBars());
            if (show) {
                mInsetsController.show(WindowInsetsCompat.Type.navigationBars());
                mNavigationBarShowing = true;
            } else {
                mInsetsController.hide(WindowInsetsCompat.Type.navigationBars());
                mNavigationBarShowing = false;
            }
        }
        manualVisibilityChange = true;
        mSystemBarGone = false;
        if (!show)
            mHandler.sendEmptyMessageDelayed(MSG_HIDE_SYSTEM_BAR, 1000);
        mSystemBarShowing = show;
    }

    private void showControlBar(boolean show) {
        if (log.isDebugEnabled())
            log.debug("showControlBar {}", show);
        if (mControlBar != null && (mControlBarShowing != show
                || mControlBar.getVisibility() != (show ? View.VISIBLE : View.GONE))) {
            if (log.isDebugEnabled())
                log.debug("showControlBar {}", String.valueOf(show));
            mControlBarShowing = show;
            if (!show)
                sControlBarMaxHeight = 0;
            adjustView();
            if (mIsLoading) {
                setVisibility(mControlBar, true, true);
                if (mLucentPlayerTitle != null) mLucentPlayerTitle.setVisibility(View.VISIBLE);
                if (mLucentPlayerSubtitle != null) {
                    mLucentPlayerSubtitle.setVisibility(
                            mLucentPlayerSubtitle.getText() != null && mLucentPlayerSubtitle.getText().length() > 0
                                    ? View.VISIBLE : View.GONE);
                }
                if (mLucentTimelineBar != null) mLucentTimelineBar.setVisibility(View.VISIBLE);
                if (mLucentTimelineBar2 != null) mLucentTimelineBar2.setVisibility(View.VISIBLE);
                if (mLucentBottomActions != null) mLucentBottomActions.setVisibility(View.GONE);
                if (mLucentTopBar != null) setVisibility(mLucentTopBar, false, true);
                if (mNetworkSpeedContainer != null) setVisibility(mNetworkSpeedContainer, false, true);
                if (mLucentCenterControls != null) setVisibility(mLucentCenterControls, false, true);
                startLoadingSpinner();
                return;
            }
            setVisibility(mControlBar, show, true);
            if (mLucentPlayerTitle != null) {
                mLucentPlayerTitle.setVisibility(show ? View.VISIBLE : View.GONE);
            }
            if (mLucentPlayerSubtitle != null) {
                boolean hasSub = mLucentPlayerSubtitle.getText() != null && mLucentPlayerSubtitle.getText().length() > 0;
                mLucentPlayerSubtitle.setVisibility((show && hasSub) ? View.VISIBLE : View.GONE);
            }
            if (mLucentTimelineBar != null) {
                mLucentTimelineBar.setVisibility(show ? View.VISIBLE : View.GONE);
            }
            if (mLucentTimelineBar2 != null) {
                mLucentTimelineBar2.setVisibility(show ? View.VISIBLE : View.GONE);
            }
            if (mLucentBottomActions != null) {
                mLucentBottomActions.setVisibility(show ? View.VISIBLE : View.GONE);
            }
            if (mLucentTopBar != null)
                setVisibility(mLucentTopBar, show, true);
            if (mNetworkSpeedContainer != null)
                setVisibility(mNetworkSpeedContainer, show, true);
            if (show) {
                updateNetworkSpeed();
            }
            if (mLucentCenterControls != null)
                setVisibility(mLucentCenterControls, show, true);
            if (show) {
                updateLucentVolumePill();
            }
            if (mPlayPauseTouchZone != null) {
                setVisibility(mPlayPauseTouchZone, show, false);
            }
            if (mControlBar2 != null && splitView) {
                setVisibility(mControlBar2, show, true);
            }

            if (mClock != null) {
                setVisibility(mClock, show && !splitView, true);
            }

            if (show) {
                setProgress();

                updateButtons();
                updatePausePlay();
                updateFormat();
            }

            if (mOnControlBarVisibilityListener != null) {
                mOnControlBarVisibilityListener.onControlBarVisibilityChanged(show);
            }
        }
    }

    private void showVolumeBar(boolean show) {
        if (log.isDebugEnabled())
            log.debug("showVolumeBar {}", show);
        if (mVolumeBarEnabled && mVolumeBarShowing != show) {
            if (log.isDebugEnabled())
                log.debug("showVolumeBar, volume2");
            setVisibility(mVolumeBar, show, true);
            if (mVolumeBar2 != null && splitView) {
                setVisibility(mVolumeBar2, show, true);
                if (log.isDebugEnabled())
                    log.debug("showVolumeBar, showing volume bar2");
            }
            mVolumeBarShowing = show;
        }
    }

    /**
     * Show the controller on screen. It will go away
     * automatically after 3 seconds of inactivity.
     */
    public void show() {
        show(FLAG_SIDE_ALL_EXCEPT_UNLOCK_INSTRUCTIONS, SHOW_TIMEOUT);
    }

    private void setOSDVisibility(boolean visible, int flags) {
        if (log.isDebugEnabled())
            log.debug("setOSDVisibility, visiblity {}", flags);
        if ((flags & FLAG_SIDE_CONTROL_BAR) != 0) {
            showControlBar(visible);
            // On phone we don't know how to display control bar without volume bar nicely,
            // so force volume bar

        }
        if ((flags & FLAG_SIDE_SYSTEM_BAR) != 0) {
            showSystemBar(visible);
        }
        if ((flags & FLAG_SIDE_ACTION_BAR) != 0) {
            showActionBar(visible);
        }
        if ((flags & FLAG_SIDE_VOLUME_BAR) != 0) {
            if (log.isDebugEnabled())
                log.debug("setOSDVisibility, volume");
            showVolumeBar(visible);
        }
        if ((flags & FLAG_SIDE_UNLOCK_INSTRUCTIONS) != 0) {
            showUnlockInstructions(visible);
        }
        if (!visible && mCentralPlayIcon != null)
            mCentralPlayIcon.setVisibility(View.GONE);
    }

    /**
     * Show the controller on screen. It will go away
     * automatically after 'timeout' milliseconds of inactivity.
     * 
     * @param timeout The timeout in milliseconds. Use 0 to show
     *                the controller until hide() is called.
     */
    private void show(int flags, int timeout) {
        if (log.isDebugEnabled())
            log.debug("show({}, {})", flags, timeout);
        if (mIsStopped)
            return;

        // cause the progress bar to be updated even if mShowing
        // was already true. This happens, for example, if we're
        // paused with the progress bar showing the user hits play.
        mHandler.removeMessages(MSG_SHOW_PROGRESS);
        mHandler.sendEmptyMessage(MSG_SHOW_PROGRESS);
        mHandler.removeMessages(MSG_FADE_OUT);

        if (mHandler.hasMessages(MSG_HIDE_SYSTEM_BAR)) {
            mHandler.removeMessages(MSG_HIDE_SYSTEM_BAR);
            flags |= FLAG_SIDE_SYSTEM_BAR;
        }
        setOSDVisibility(true, flags);

        if ((timeout == 5000) || (timeout != 0 && Player.sPlayer.isPlaying())) {
            sendFadeOut(timeout);
        }
    }

    private void sendFadeOut(int timeout) {
        if (LucentPlayerSettingsDrawer.isOpen(mControllerViewLeft) || LucentPlaybackQueueDrawer.isOpen(mControllerViewLeft)) {
            return;
        }
        if (mIsLoading) {
            return;
        }
        mHandler.removeMessages(MSG_FADE_OUT);
        mHandler.sendMessageDelayed(mHandler.obtainMessage(MSG_FADE_OUT), timeout);
    }

    private void sendOverlayFadeOut(int timeout) {
        if (LucentPlayerSettingsDrawer.isOpen(mControllerViewLeft) || LucentPlaybackQueueDrawer.isOpen(mControllerViewLeft)) {
            return;
        }
        mHandler.removeMessages(MSG_FADE_OUT);
        mHandler.sendMessageDelayed(mHandler.obtainMessage(MSG_OVERLAY_FADE_OUT), timeout);
    }

    private void cancelFadeOut() {
        mHandler.removeMessages(MSG_FADE_OUT);
    }

    public void hide() {
        hide(FLAG_SIDE_ALL);
    }

    /**
     * Remove the controller from the screen.
     */
    public void hide(int flags) {
        if (LucentPlayerSettingsDrawer.isOpen(mControllerViewLeft)) {
            LucentPlayerSettingsDrawer.hide(mControllerViewLeft);
        }
        if (LucentPlaybackQueueDrawer.isOpen(mControllerViewLeft)) {
            LucentPlaybackQueueDrawer.hide(mControllerViewLeft);
        }
        if (log.isDebugEnabled())
            log.debug("hide({})", flags);
        if (mIsStopped || DBG_ALWAYS_SHOW)
            return;

        setOSDVisibility(false, flags);

        if (!isShowing()) {
            mHandler.removeMessages(MSG_FADE_OUT);
        }
    }

    public void updateBookmarkToast(int position) {
        updateToast(mContext.getResources().getText(R.string.player_bookmark_set) + " " +
                stringForTime(position));
    }

    public void updateToast(int resId) {
        if (mToast == null) {
            mToast = Toast.makeText(mContext, resId, Toast.LENGTH_SHORT);
        } else {
            mToast.cancel();
            mToast = Toast.makeText(mContext, resId, Toast.LENGTH_SHORT);
        }
        mToast.show();

    }

    public void updateToast(CharSequence text) {
        if (Player.sPlayer.isInPlaybackState()) {
            if (mToast == null) {
                mToast = Toast.makeText(mContext, text, Toast.LENGTH_SHORT);
            } else {
                mToast.cancel();
                mToast = Toast.makeText(mContext, text, Toast.LENGTH_SHORT);
            }
            mToast.show();
        }
    }

    public void cancelToast() {
        if (mToast != null) {
            if (log.isDebugEnabled())
                log.debug("cancelToast: canceling toast");
            mToast.cancel();
        }
    }

    private final int getSeekAccelStep(int time) {
        int i;

        for (i = SEEK_ACCEL_STEPS.length - 1; i >= 0; i--) {
            if (time >= SEEK_ACCEL_STEPS[i])
                break;
        }
        return i;
    }

    public boolean isSeekPressed() {
        return mSeekKeyDirection != 0 || mJoystickSeekingActive ||
                (mForwardButton != null && mForwardButton.isPressed()) ||
                (mBackwardButton != null && mBackwardButton.isPressed());
    }

    private final Handler mHandler = new Handler(Looper.getMainLooper()) {
        @Override
        public void handleMessage(Message msg) {
            int pos;
            switch (msg.what) {
                case MSG_FADE_OUT:
                    if (log.isDebugEnabled())
                        log.debug("Handle: MSG_FADE_OUT");
                    hide();
                    break;
                case MSG_SHOW_PROGRESS:
                    if (log.isDebugEnabled())
                        log.debug("Handle: MSG_SHOW_PROGRESS");
                    pos = setProgress();
                    if (!mDragging && mControlBarShowing && Player.sPlayer.isPlaying()) {
                        msg = obtainMessage(MSG_SHOW_PROGRESS);
                        sendMessageDelayed(msg, 1000 - (pos % 1000));
                    }
                    break;
                case MSG_SEEK:
                    if (log.isDebugEnabled())
                        log.debug("Handle: MSG_SEEK");
                    if (mNextSeek >= 0) {
                        boolean stop = false;

                        int step;
                        if (mJoystickSeekingActive) {
                            // Seeking with a joystick => set either a slow or a fast seeking speed
                            // depending on
                            // how much the joystick is moved. Make slow speed match the first acceleration
                            // step
                            // and fast speed match the last acceleration step.
                            step = (mJoystickZone == MediaUtils.JOYSTICK_ZONE_FAR_LEFT
                                    || mJoystickZone == MediaUtils.JOYSTICK_ZONE_FAR_RIGHT) ? mSeekAccelStepCount - 1
                                            : 0;
                        } else {
                            // Seeking with keys => make seeking accelerate while keeping the key pressed a
                            // long time
                            step = getSeekAccelStep(mLongSeekTime);
                        }

                        if (mLastRelativePosition == -1) {
                            do {
                                mNextSeek += SEEK_ACCEL_MSECS[step] * mSeekDir;
                            } while ((mSeekDir > 0) ? (mNextSeek <= Player.sPlayer.getCurrentPosition())
                                    : (mNextSeek >= Player.sPlayer.getCurrentPosition()));

                            if (mNextSeek < 0) {
                                /* beginning of the video, don't seek anymore */
                                mNextSeek = 0;
                                stop = true;
                            } else if (mNextSeek >= Player.sPlayer.getDuration() - 2000) {
                                /* end of the video, don't seek anymore */
                                mNextSeek = Player.sPlayer.getDuration() - 2000;
                                stop = true;
                            }
                        } else {
                            do {
                                mNextSeek += SEEK_ACCEL_PERMIL[step] * mSeekDir;
                            } while ((mSeekDir > 0) ? (mNextSeek <= Player.sPlayer.getRelativePosition())
                                    : (mNextSeek >= Player.sPlayer.getRelativePosition()));

                            if (mNextSeek < 0) {
                                /* beginning of the video, don't seek anymore */
                                mNextSeek = 0;
                                stop = true;
                            } else if (mNextSeek >= 1000) {
                                /* end of the video, don't seek anymore */
                                mNextSeek = 980;
                                stop = true;
                            }
                        }
                        if (mSeekComplete && isSeekPressed()) {
                            mSeekComplete = false;
                            if (log.isDebugEnabled())
                                log.debug("current pos is {} seek to {}", Player.sPlayer.getCurrentPosition(),
                                        mNextSeek);
                            Player.sPlayer.seekTo((int) mNextSeek);
                            updatePauseButton();
                        }
                        mLongSeekTime += SEEK_LONG_DELAY;
                        if (stop) {
                            mNextSeek = -1;
                        }
                    }
                    if (isSeekPressed()) {
                        mHandler.sendMessageDelayed(mHandler.obtainMessage(MSG_SEEK),
                                SEEK_LONG_DELAY);
                    } else {
                        mDragging = false;
                        if (mNextSeek > 0 && mLongSeekTime > 2 * SEEK_LONG_DELAY) {
                            mSeekComplete = false;
                            if (log.isDebugEnabled())
                                log.debug("current pos is {} seek to {}", Player.sPlayer.getCurrentPosition(),
                                        mNextSeek);
                            Player.sPlayer.seekTo((int) mNextSeek);
                            updatePauseButton();
                        }
                        if (mSeekComplete && !mDragging) {
                            onSeekAndDraggingComplete();
                        }

                    }
                    setProgress();
                    break;
                case MSG_SEEK_RESUME:
                    if (mSeekWasPlaying) {
                        if (log.isDebugEnabled())
                            log.debug("Handle: MSG_SEEK_RESUME");
                        Player.sPlayer.start(PlayerController.STATE_SEEK);
                        mSeekWasPlaying = false;
                    }
                    updatePausePlay();
                    updateButtons();
                    show(FLAG_SIDE_CONTROL_BAR, SHOW_TIMEOUT);
                    break;
                case MSG_SWITCH_FULLSCREEN_WITH_CUTOUT:
                    if (!mSurfaceController.mFullScreenWithCutout && mSurfaceController.mCutBothSidesX) {
                        // Go to Fullscreen with Cutout
                        mSurfaceController.mFullScreenWithCutout = true;
                        mSurfaceController.mCutBothSidesX = true;
                    } else if (mSurfaceController.mFullScreenWithCutout && mSurfaceController.mCutBothSidesX) {
                        // Go to Fullscreen with Cutouts off
                        mSurfaceController.mFullScreenWithCutout = false;
                        mSurfaceController.mCutBothSidesX = false;
                    } else if (!mSurfaceController.mFullScreenWithCutout && !mSurfaceController.mCutBothSidesX) {
                        // Go to Fullscreen with Cutouts off (euqal size)
                        mSurfaceController.mFullScreenWithCutout = false;
                        mSurfaceController.mCutBothSidesX = true;
                    } else {
                        // Invalid combo fallback → reset to normal
                        mSurfaceController.mFullScreenWithCutout = false;
                        mSurfaceController.mCutBothSidesX = false;
                    }

                    setFullscreenWithCutoutButtonIcon(mSurfaceController.mFullScreenWithCutout);
                    mSurfaceController.updateSurface();
                    break;
                case MSG_COMMIT_SHORT_SEEK:
                    if (!mIsStopped && Player.sPlayer != null && mNextSeek >= 0) {
                        mLastSeekTarget = mNextSeek;
                        mLastSeekTargetTime = SystemClock.elapsedRealtime();
                        Player.sPlayer.seekTo(mNextSeek);
                        updatePauseButton();
                        mHandler.removeMessages(MSG_SHOW_PROGRESS);
                        mHandler.sendEmptyMessageDelayed(MSG_SHOW_PROGRESS, 50);
                    }
                    break;
                case MSG_SWITCH_VIDEO_FORMAT:
                    if (log.isDebugEnabled())
                        log.debug("Handle: MSG_SWITCH_VIDEO_FORMAT");
                    mSurfaceController.switchVideoFormat();
                    updateFormat();
                    break;
                case MSG_HIDE_SYSTEM_BAR:
                    if (log.isDebugEnabled())
                        log.debug("Handle: MSG_HIDE_SYSTEM_BAR");
                    mInsetsController.hide(WindowInsetsCompat.Type.navigationBars());
                    mNavigationBarShowing = false;
                    manualVisibilityChange = true;
                    break;
                case MSG_OVERLAY_FADE_OUT:
                    if (log.isDebugEnabled())
                        log.debug("Handle: MSG_OVERLAY_FADE_OUT");
                    final View overlay1 = mControllerViewLeft.findViewById(R.id.help_overlay);
                    if (overlay1 != null) {
                        overlay1.animate().alpha(0).setListener(new AnimatorListener() {
                            public void onAnimationStart(Animator animation) {
                            }

                            public void onAnimationRepeat(Animator animation) {
                            }

                            public void onAnimationEnd(Animator animation) {
                                if (overlay1 != null) {
                                    overlay1.setVisibility(View.GONE);
                                }
                            }

                            public void onAnimationCancel(Animator animation) {
                            }
                        });
                        if (log.isDebugEnabled())
                            log.debug("hidding 1");
                    }
                    if (mControllerViewRight != null) {
                        final View overlay2 = mControllerViewRight.findViewById(R.id.help_overlay);
                        if (overlay2 != null) {
                            overlay2.animate().alpha(0).setListener(new AnimatorListener() {
                                public void onAnimationStart(Animator animation) {
                                }

                                public void onAnimationRepeat(Animator animation) {
                                }

                                public void onAnimationEnd(Animator animation) {
                                    if (overlay2 != null) {
                                        overlay2.setVisibility(View.GONE);
                                    }
                                }

                                public void onAnimationCancel(Animator animation) {
                                }
                            });
                            if (log.isDebugEnabled())
                                log.debug("hidding 2");
                        }
                    }
            }
        }

    };

    private String stringForTime(int timeMs) {
        int totalSeconds = timeMs / 1000;

        int seconds = totalSeconds % 60;
        int minutes = (totalSeconds / 60) % 60;
        int hours = totalSeconds / 3600;

        mFormatBuilder.setLength(0);
        if (hours > 0) {
            return mFormatter.format("%d:%02d:%02d", hours, minutes, seconds).toString();
        } else {
            return mFormatter.format("%02d:%02d", minutes, seconds).toString();
        }
    }

    private int setProgress() {
        if (mIsStopped) {
            return 0;
        }
        updateNetworkSpeed();
        int rawPosition = Player.sPlayer != null ? Player.sPlayer.getCurrentPosition() : 0;
        int position;
        if (mNextSeek != -1) {
            position = mNextSeek;
        } else if (mLastSeekTarget != -1 && SystemClock.elapsedRealtime() - mLastSeekTargetTime < 750) {
            if (mSeekDir > 0) {
                position = Math.max(rawPosition, mLastSeekTarget);
            } else if (mSeekDir < 0) {
                position = Math.min(rawPosition, mLastSeekTarget);
            } else {
                position = rawPosition;
            }
        } else {
            mLastSeekTarget = -1;
            position = rawPosition;
        }
        if (position < 0) {
            position = 0;
        }
        if (mIsLoading && Player.sPlayer != null && Player.sPlayer.isPlaying() && (rawPosition > 0 || mSeekComplete)) {
            setLoading(false);
        }
        int duration = Player.sPlayer.getDuration();
        if (log.isDebugEnabled())
            log.debug("setProgress player position/duration={}/{}", position, duration);
        CharSequence endText = "";
        CharSequence currentText = "";

        if (mProgress != null) {
            int currentPos = 0;
            if (duration > 0) {
                // use long to avoid overflow
                long pos = 1000L * position / duration;
                currentPos = (int) pos;
                mProgress.setProgress(currentPos);
                if (mProgress2 != null)
                    mProgress2.setProgress(currentPos);
                currentText = stringForTime(position);
                if (log.isDebugEnabled())
                    log.debug("setProgress player currentText={}", currentText);

                int remaining = duration - position > 0 ? duration - position : 0;
                endText = "-" + stringForTime(remaining);
            } else {
                if (mDragging || !mSeekComplete) {
                    if (mLastRelativePosition != -1 && position <= 1000) {
                        currentPos = position;
                        mProgress.setProgress(position);
                        if (mProgress2 != null)
                            mProgress2.setProgress(position);
                        currentText = String.valueOf(position / 10) + "%";
                    } else {
                        currentText = stringForTime(position);
                    }
                } else {
                    int relativePosition = Player.sPlayer.getRelativePosition();
                    if (relativePosition != mLastRelativePosition && relativePosition >= 0) {
                        mLastRelativePosition = relativePosition;
                        currentPos = mLastRelativePosition;
                        mProgress.setProgress(mLastRelativePosition);
                        if (mProgress2 != null)
                            mProgress2.setProgress(mLastRelativePosition);
                    }
                    currentText = stringForTime(position);
                }
            }
            if (Player.sPlayer != null && Player.sPlayer.isLocalVideo()) {
                mProgress.setSecondaryProgress(1000);
                if (mProgress2 != null)
                    mProgress2.setSecondaryProgress(1000);
            } else {
                long bufferLeadMs = 25000L; // 25s forward matching VidHub buffer lead
                long bufferedTarget = (duration > 0) ? Math.min((long) duration, (long) position + bufferLeadMs) : 0;
                int calculatedSec = (duration > 0) ? (int) (1000L * bufferedTarget / duration) : currentPos;
                int bufferPosition = Player.sPlayer != null ? Player.sPlayer.getBufferPosition() : 0;
                if (bufferPosition > 0) {
                    calculatedSec = Math.max(calculatedSec, bufferPosition);
                }
                int secPos = Math.max(currentPos, calculatedSec);
                secPos = Math.min(1000, secPos);
                mProgress.setSecondaryProgress(secPos);
                if (mProgress2 != null)
                    mProgress2.setSecondaryProgress(secPos);
            }
        }

        if (mEndTime != null) {
            mEndTime.setText(endText);
            if (mEndTime2 != null)
                mEndTime2.setText(endText);
        }
        if (mCurrentTime != null) {
            mCurrentTime.setText(currentText);
            if (mCurrentTime2 != null)
                mCurrentTime2.setText(currentText);
        }
        updateClock();

        return position;
    }

    public void updatePausePlay() {
        if (mPauseButton == null)
            return;

        if (mSeekWasPlaying || Player.sPlayer.isPlaying()) {
            if (log.isDebugEnabled())
                log.debug("updatePausePlay: video is playing, hiding central play icon");
            mPauseButton.setImageResource(R.drawable.ic_player_pause_crisp);
            if (mPauseButton2 != null)
                mPauseButton2.setImageResource(R.drawable.ic_player_pause_crisp);
            // Hide central play icon when playing
            if (mCentralPlayIcon != null) {
                mCentralPlayIcon.setVisibility(View.GONE);
                if (mPlayPauseTouchZone != null)
                    mPlayPauseTouchZone.setVisibility(View.INVISIBLE);
            }
        } else {
            if (log.isDebugEnabled())
                log.debug("updatePausePlay: video is paused, showing central play icon (locked={})", mIsLocked);
            mPauseButton.setImageResource(R.drawable.ic_player_play_crisp);
            if (mPauseButton2 != null)
                mPauseButton2.setImageResource(R.drawable.ic_player_play_crisp);
            // Show central play icon when paused, but only if not locked
            if (mCentralPlayIcon != null && !mIsLocked && !isTVMode) {
                if (log.isDebugEnabled())
                    log.debug("updatePausePlay: making play touch zone and central icon visible");
                mPlayPauseTouchZone.setVisibility(View.VISIBLE);
                mCentralPlayIcon.setVisibility(View.VISIBLE);
            } else {
                if (log.isDebugEnabled())
                    log.debug("updatePausePlay: central play icon is null or device is locked");
            }
        }
    }

    public int getFormatIconRes(int fmt) {
        return switch (fmt) {
            case SurfaceController.VideoFormat.STRETCH_XY -> R.drawable.ic_player_format_crop;
            case SurfaceController.VideoFormat.FULL_SCREEN -> R.drawable.ic_player_format_stretch;
            case SurfaceController.VideoFormat.FORCE169 -> R.drawable.ic_player_format_16_9;
            case SurfaceController.VideoFormat.FORCE43 -> R.drawable.ic_player_format_4_3;
            default -> R.drawable.ic_player_format_fit;
        };
    }

    public void updateFormat() {
        if (mFormatButton == null || mSurfaceController == null)
            return;
        int currentFmt = mSurfaceController.getCurrentVideoFormat();
        mFormatButton.setImageResource(getFormatIconRes(currentFmt));
    }

    public void setStretchXYIcon() {
        updateFormat();
    }

    private void doPauseResume() {
        if (mIsStopped)
            return;
        if (log.isDebugEnabled())
            log.debug("doPauseResume: {} - {}", Player.sPlayer.isPlaying(), mSeekWasPlaying);
        if (mNextSeek != -1) {
            mSeekWasPlaying = !mSeekWasPlaying;
        } else {
            if (Player.sPlayer.isPlaying()) {
                show(FLAG_SIDE_CONTROL_BAR, pauseTimeout);
                Player.sPlayer.pause(PlayerController.STATE_NORMAL);
            } else {
                Player.sPlayer.start(PlayerController.STATE_NORMAL);
                show(FLAG_SIDE_CONTROL_BAR, SHOW_TIMEOUT);
            }
            // setVisibility(mAdView, !Player.sPlayer.isPlaying(), true);
        }
        updatePausePlay();
    }

    public void setEnabled(boolean enabled) {
        if (mControllerView == null)
            return;
        mEnabled = enabled;
        updateButtons();
    }

    public void setVideoTitleEnabled(boolean enable) {
        if (mVideoTitle != null) {
            if (enable) {
                mVideoTitle.setVisibility(View.VISIBLE);

            } else {
                mVideoTitle.setVisibility(View.GONE);
            }
        }
    }

    public void setVideoTitle(String title) {
        if (mVideoTitle != null && title != null && !title.isEmpty()) {
            mVideoTitle.setText(title);
        }
        if (mLucentPlayerTitle != null && title != null && !title.isEmpty()) {
            mLucentPlayerTitle.setText(title);
        }
    }

    public void setVideoSubtitle(String subtitle) {
        if (mLucentPlayerSubtitle != null) {
            if (subtitle != null && !subtitle.isEmpty()) {
                mLucentPlayerSubtitle.setText(subtitle);
                mLucentPlayerSubtitle.setVisibility(View.VISIBLE);
            } else {
                mLucentPlayerSubtitle.setText("");
                mLucentPlayerSubtitle.setVisibility(View.GONE);
            }
        }
    }

    public void start() {
        if (log.isDebugEnabled())
            log.debug("start");
        mIsStopped = false;
        attachWindow();
        setEnabled(true);
        if (mSeekFramePreviewHelper != null && Player.sPlayer != null) {
            mSeekFramePreviewHelper.warmup(Player.sPlayer.getUri(), Player.sPlayer.getDuration());
        }
        if (DBG_ALWAYS_SHOW)
            show(FLAG_SIDE_ALL_EXCEPT_UNLOCK_INSTRUCTIONS, 0);
    }

    public void stop() {
        if (mSeekFramePreviewHelper != null) {
            mSeekFramePreviewHelper.hidePreview();
            mSeekFramePreviewHelper.release();
        }
        if (log.isDebugEnabled())
            log.debug("stop");

        if (mIsStopped)
            return;
        mIsStopped = true;

        stopLoadingSpinner();
        mHandler.removeCallbacksAndMessages(null);
        if (hideOsdHandler != null)
            hideOsdHandler.removeCallbacksAndMessages(hideOsdRunnable);

        mPlayer = null;
        cancelToast();
        detachWindow();
    }

    public void onWindowFocusChanged(boolean hasFocus) {
        if (log.isDebugEnabled())
            log.debug("onWindowFocusChanged: {}", hasFocus);
        if (!mIsStopped) {
            /* volume can be changed by an other application: update it */
            if (hasFocus) {
                updateVolumeBar();
                if (mActionBarShowing)
                    show(FLAG_SIDE_ACTION_BAR, SHOW_TIMEOUT);
            } else {
                /* notification panel is showing, don't hide the status bar */
                if (mActionBarShowing)
                    show(FLAG_SIDE_ACTION_BAR, 0);
            }
        }
    }

    private void onSeekAndDraggingComplete() {
        if (log.isDebugEnabled())
            log.debug("onSeekAndDraggingComplete: {}", mSeekWasPlaying);
        if (mIsStopped)
            return;
        mNextSeek = -1;
        if (mSeekWasPlaying) {
            mHandler.removeMessages(MSG_SEEK_RESUME);
            mHandler.sendMessageDelayed(mHandler.obtainMessage(MSG_SEEK_RESUME), SEEK_RESUME_DELAY);
        } else {
            updatePausePlay();
            updateButtons();
            mHandler.removeMessages(MSG_SHOW_PROGRESS);
            mHandler.sendEmptyMessage(MSG_SHOW_PROGRESS);
        }
    }

    public void onAllSeekComplete() {
        if (log.isDebugEnabled())
            log.debug("onAllSeekComplete");
        if (mIsStopped)
            return;

        if (mIsLoading) {
            setLoading(false);
        }

        mSeekComplete = true;
        if (mSeekComplete && !mDragging) {
            onSeekAndDraggingComplete();
        }
    }

    public void onBufferingUpdate(int percent) {
        if (mProgress != null && percent > 0) {
            int currentPos = mProgress.getProgress();
            int secondary = Math.max(currentPos, Math.min(1000, percent * 10));
            int existingSec = mProgress.getSecondaryProgress();
            if (secondary > existingSec) {
                mProgress.setSecondaryProgress(secondary);
                if (mProgress2 != null) {
                    mProgress2.setSecondaryProgress(secondary);
                }
            }
        }
    }

    public void onSeekComplete() {
        if (log.isDebugEnabled())
            log.debug("onSeekComplete");
        setProgress();
    }

    public void resumePosition(int position, boolean playOnResume) {
        if (log.isDebugEnabled())
            log.debug("resumePositionresumePosition: {} pos: {}", playOnResume, position);
        if (position > 0) {
            mSeekWasPlaying = playOnResume;
            if (Player.sPlayer.getCurrentPosition() > 0) {
                /*
                 * case where mPlayer started at a time, no need to re-seek
                 */
                mHandler.removeMessages(MSG_SEEK_RESUME);
                mHandler.sendMessage(mHandler.obtainMessage(MSG_SEEK_RESUME));
            } else {
                mSeekComplete = false;
                Player.sPlayer.seekTo(position);
                show(FLAG_SIDE_CONTROL_BAR, 0);
            }
        } else {
            if (playOnResume) {
                Player.sPlayer.start(PlayerController.STATE_SEEK);
                updatePausePlay();
                hide();
            } else {
                show(FLAG_SIDE_CONTROL_BAR, 0);
                updatePausePlay();
            }
        }
    }

    private void setNextSeekPos(int way) {
        if (log.isDebugEnabled())
            log.debug("setNextSeekPos {}", way);
        mSeekDir = way;
        if (mLastRelativePosition == -1) {
            int curPos = Player.sPlayer != null ? Player.sPlayer.getCurrentPosition() : 0;
            int duration = Player.sPlayer != null ? Player.sPlayer.getDuration() : 0;
            if (mNextSeek == -1) {
                mNextSeek = curPos;
            }
            do {
                mNextSeek += way * SEEK_SHORT_MSEC;
            } while ((mSeekDir > 0) ? (mNextSeek <= curPos)
                    : (mNextSeek >= curPos));
            if (mNextSeek < 0)
                mNextSeek = 0;
            if (duration > 0 && mNextSeek > duration)
                mNextSeek = duration;
        } else {
            int curRel = Player.sPlayer != null ? Player.sPlayer.getRelativePosition() : 0;
            if (mNextSeek == -1) {
                mNextSeek = mLastRelativePosition = curRel;
            }
            do {
                mNextSeek += way * SEEK_SHORT_PERMIL;
            } while ((mSeekDir > 0) ? (mNextSeek <= curRel)
                    : (mNextSeek >= curRel));
            if (mNextSeek < 0)
                mNextSeek = 0;
            if (mNextSeek > 1000)
                mNextSeek = 1000;
        }
    }

    private void onSeek(int way, boolean longPress) {
        if (log.isDebugEnabled())
            log.debug("onSeek {}", way);
        cancelFadeOut();
        mHandler.removeMessages(MSG_SHOW_PROGRESS);
        mHandler.removeMessages(MSG_SEEK_RESUME);
        mHandler.removeMessages(MSG_SEEK);
        mHandler.removeMessages(MSG_COMMIT_SHORT_SEEK);

        if (longPress) {
            if (!mSeekWasPlaying) {
                if (Player.sPlayer != null && Player.sPlayer.isPlaying()) {
                    mSeekWasPlaying = true;
                    Player.sPlayer.pause(PlayerController.STATE_SEEK);
                }
            }
        }

        mLongSeekTime = 0;
        mDragging = longPress;
        mSeekComplete = false;
        setNextSeekPos(way);
        mLastSeekTarget = mNextSeek;
        mLastSeekTargetTime = SystemClock.elapsedRealtime();

        if (longPress) {
            if (Player.sPlayer != null) {
                Player.sPlayer.seekTo(mNextSeek);
            }
            updatePauseButton();
            mHandler.sendMessageDelayed(mHandler.obtainMessage(MSG_SEEK), SEEK_LONG_INIT_DELAY);
        } else {
            // Coalesce rapid +10s/-10s taps into a single seekTo while updating UI immediately
            mHandler.sendEmptyMessageDelayed(MSG_COMMIT_SHORT_SEEK, SHORT_SEEK_DEBOUNCE_MS);
            sendFadeOut(SHOW_TIMEOUT);
        }
        setProgress();
    }

    // There are two scenarios that can trigger the seekbar listener to trigger:
    //
    // The first is the user using the touchpad to adjust the posititon of the
    // seekbar's thumb. In this case onStartTrackingTouch is called followed by
    // a number of onProgressChanged notifications, concluded by
    // onStopTrackingTouch.
    // We're setting the field "mDragging" to true for the duration of the dragging
    // session to avoid jumps in the position in case of ongoing playback.
    //
    // The second scenario involves the user operating the scroll ball, in this
    // case there WON'T BE onStartTrackingTouch/onStopTrackingTouch notifications,
    // we will simply apply the updated position without suspending regular updates.
    private SeekBar.OnSeekBarChangeListener mProgressListener = new SeekBar.OnSeekBarChangeListener() {
        public void onStartTrackingTouch(SeekBar bar) {
            if (log.isDebugEnabled())
                log.debug("onStartTrackingTouch");
            if (mIsStopped)
                return;
            show(FLAG_SIDE_CONTROL_BAR, 0);
            mHandler.removeMessages(MSG_SHOW_PROGRESS);
            mHandler.removeMessages(MSG_SEEK_RESUME);
            mHandler.removeMessages(MSG_COMMIT_SHORT_SEEK);

            mDragging = true;
            mSeekComplete = false;

            // By removing these pending progress messages we make sure
            // that a) we won't update the progress while the user adjusts
            // the seekbar and b) once the user is done dragging the thumb
            // we will post one of these messages to the queue again and
            // this ensures that there will be exactly one message queued up.
            if (!mSeekWasPlaying) {
                if (Player.sPlayer.isPlaying()) {
                    mSeekWasPlaying = true;
                    Player.sPlayer.pause(PlayerController.STATE_SEEK);
                }
            }

            if (bar != null && mSeekFramePreviewHelper != null) {
                long dur = Player.sPlayer.getDuration();
                long pos = dur > 0 ? (dur * bar.getProgress()) / 1000L : 0L;
                mSeekFramePreviewHelper.onStartScrub(bar, pos, stringForTime((int) pos), Player.sPlayer.getUri());
            }
        }

        public void onProgressChanged(SeekBar bar, int progress, boolean fromuser) {
            if (!fromuser || mIsStopped) {
                // We're not interested in programmatically generated changes to
                // the progress bar's position.
                return;
            }

            long duration = Player.sPlayer.getDuration();
            long newposition;
            CharSequence currentText;
            CharSequence endText;

            if (duration > 0) {
                newposition = (duration * progress) / 1000L;
                currentText = stringForTime((int) newposition);
                endText = stringForTime((int) (duration - newposition));
            } else {
                newposition = progress;
                mLastRelativePosition = Player.sPlayer.getRelativePosition();
                if (newposition >= 0) {
                    currentText = String.valueOf(newposition / 10) + "%";
                } else {
                    currentText = stringForTime((int) newposition);
                }
                endText = "";
            }

            long currentProgressTime = System.currentTimeMillis();

            // don't try to seek too much
            if (Player.sPlayer.isLocalVideo() &&
                    (currentProgressTime - mLastProgressTime > SEEK_PROGRESS_TIME_THRESHOLD) &&
                    (Math.abs(progress - mLastProgress) > SEEK_PROGRESS_THRESHOLD)) {
                mSeekComplete = false;
                Player.sPlayer.seekTo((int) newposition);
                updatePauseButton();
                mLastSeek = (int) newposition;
                mLastProgressTime = currentProgressTime;
                mLastProgress = progress;
            }
            mNextSeek = (int) newposition;

            if (mEndTime != null) {
                mEndTime.setText(endText);
            }
            if (mCurrentTime != null) {
                mCurrentTime.setText(currentText);
            }
            if (mSeekFramePreviewHelper != null) {
                mSeekFramePreviewHelper.onScrubProgress(bar, progress, newposition, currentText, Player.sPlayer.getUri());
            }
        }

        public void onStopTrackingTouch(SeekBar bar) {
            if (mIsStopped)
                return;
            mDragging = false;
            if (mSeekFramePreviewHelper != null) {
                mSeekFramePreviewHelper.onStopScrub(bar);
            }

            if (mNextSeek != -1 && mNextSeek != mLastSeek) {
                Player.sPlayer.seekTo(mNextSeek);
                updatePauseButton();
            }
            mLastSeek = -1;

            if (mSeekComplete && !mDragging) {
                onSeekAndDraggingComplete();
            }
            show(FLAG_SIDE_CONTROL_BAR, SHOW_TIMEOUT);
        }
    };

    private View.OnClickListener mPauseListener = new View.OnClickListener() {
        public void onClick(View v) {
            try {
                v.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP);
            } catch (Exception ignored) {
            }
            v.animate().cancel();
            v.setScaleX(0.82f);
            v.setScaleY(0.82f);
            v.animate()
                    .scaleX(1.0f)
                    .scaleY(1.0f)
                    .setDuration(220)
                    .setInterpolator(new android.view.animation.OvershootInterpolator(2.0f))
                    .start();
            doPauseResume();
        }
    };

    private View.OnClickListener mBackwardListener = new View.OnClickListener() {
        public void onClick(View v) {
            if (mIsSlidingVertical || (SystemClock.elapsedRealtime() - mLastSlideTime < 600)) {
                return;
            }
            try {
                v.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP);
            } catch (Exception ignored) {
            }
            v.animate().cancel();
            v.setScaleX(0.85f);
            v.setScaleY(0.85f);
            v.animate()
                    .scaleX(1.0f)
                    .scaleY(1.0f)
                    .setDuration(220)
                    .setInterpolator(new android.view.animation.DecelerateInterpolator())
                    .start();
            onSeek(-1, false);
        }
    };

    private View.OnLongClickListener mBackwardLongListener = new View.OnLongClickListener() {
        public boolean onLongClick(View v) {
            if (mIsSlidingVertical || (SystemClock.elapsedRealtime() - mLastSlideTime < 600)) {
                return false;
            }
            if (!mIsStopped) {
                onSeek(-1, true);
                return true;
            } else {
                return false;
            }
        }
    };

    private View.OnClickListener mForwardListener = new View.OnClickListener() {
        public void onClick(View v) {
            if (mIsSlidingVertical || (SystemClock.elapsedRealtime() - mLastSlideTime < 600)) {
                return;
            }
            try {
                v.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP);
            } catch (Exception ignored) {
            }
            v.animate().cancel();
            v.setScaleX(0.85f);
            v.setScaleY(0.85f);
            v.animate()
                    .scaleX(1.0f)
                    .scaleY(1.0f)
                    .setDuration(220)
                    .setInterpolator(new android.view.animation.DecelerateInterpolator())
                    .start();
            onSeek(1, false);
        }
    };

    private View.OnLongClickListener mForwardLongListener = new View.OnLongClickListener() {
        public boolean onLongClick(View v) {
            if (mIsSlidingVertical || (SystemClock.elapsedRealtime() - mLastSlideTime < 600)) {
                return false;
            }
            if (!mIsStopped) {
                onSeek(1, true);
                return true;
            } else {
                return false;
            }
        }
    };

    private View.OnClickListener mFormatListener = new View.OnClickListener() {
        public void onClick(View v) {
            if (!mIsStopped && mSurfaceController != null) {
                sendFadeOut(SHOW_TIMEOUT);
                String fmtName = mSurfaceController.switchVideoFormat();
                updateFormat();
                int currentFmt = mSurfaceController.getCurrentVideoFormat();
                Drawable fmtIcon = getDrawable(mContext, getFormatIconRes(currentFmt));
                showTopCenterOSD(fmtIcon, fmtName);
            }
        }
    };

    private View.OnClickListener fullscreenWithCutoutListener = new View.OnClickListener() {
        public void onClick(View v) {
            if (!mIsStopped) {
                sendFadeOut(SHOW_TIMEOUT);
                /* video format change can take long time: exec asynchronously */
                mHandler.removeMessages(MSG_SWITCH_FULLSCREEN_WITH_CUTOUT);
                mHandler.sendMessage(mHandler.obtainMessage(MSG_SWITCH_FULLSCREEN_WITH_CUTOUT));
            }
        }
    };

    private void setMusicVolume(int index) {
        // nvidia shield on android 7 has only one global volume that merged
        // mute and DND state (the latter needs a specific permission)
        try {
            mAudioManager.setStreamVolume(AudioManager.STREAM_MUSIC, index, 0);

            /*
             * Since android jb 4.3, the safe volume warning dialog is displayed only with
             * FLAG_SHOW_UI flag.
             * We don't want to always show the default ui volume, so show it only when
             * volume is not set.
             */
            int newIndex = mAudioManager.getStreamVolume(AudioManager.STREAM_MUSIC);
            if (index != newIndex)
                mAudioManager.setStreamVolume(AudioManager.STREAM_MUSIC, index, AudioManager.FLAG_SHOW_UI);

            setVolumeBarMuteUI(index == 0);
        } catch (SecurityException ignored) {
        }
    }

    private void changeVolumeBy(int amount) {
        if (mIsStopped || mVolumeLevel == null)
            return;
        mVolumeLevel.incrementProgressBy(amount);
        if (mVolumeLevel2 != null)
            mVolumeLevel2.setProgress(mVolumeLevel.getProgress());
        setMusicVolume(mVolumeLevel.getProgress());
        show(FLAG_SIDE_VOLUME_BAR, Player.sPlayer.isPlaying() ? SHOW_TIMEOUT : 0);
    }

    private void updateVolumeBar() {
        if (mVolumeLevel != null && mAudioManager != null) {
            int volume = mAudioManager.getStreamVolume(AudioManager.STREAM_MUSIC);
            mVolumeLevel.setProgress(volume);
            if (mVolumeLevel2 != null)
                mVolumeLevel2.setProgress(volume);
            setVolumeBarMuteUI(volume == 0);
        }
    }

    private SeekBar.OnSeekBarChangeListener mVolumeLevelListener = new SeekBar.OnSeekBarChangeListener() {
        public void onProgressChanged(SeekBar bar, int progress, boolean fromuser) {
            if (!fromuser || mAudioManager == null)
                return;

            setMusicVolume(progress);
            // updating secondary volume view

            updateVolumeBar();
        }

        public void onStartTrackingTouch(SeekBar seekBar) {
            show(FLAG_SIDE_VOLUME_BAR, 0);
        }

        public void onStopTrackingTouch(SeekBar seekBar) {
            show(FLAG_SIDE_VOLUME_BAR, SHOW_TIMEOUT);
        }
    };

    private View.OnClickListener mVolumeUpListener = new View.OnClickListener() {
        public void onClick(View v) {
            changeVolumeBy(1);
        }
    };

    private View.OnClickListener mVolumeDownListener = new View.OnClickListener() {
        public void onClick(View v) {
            changeVolumeBy(-1);
        }
    };

    private RepeatingImageButton.RepeatListener mVolumeUpRepeatListener = new RepeatingImageButton.RepeatListener() {
        public void onRepeat(View v, long howlong, int repcnt) {
            changeVolumeBy(1);
        }
    };

    private RepeatingImageButton.RepeatListener mVolumeDownRepeatListener = new RepeatingImageButton.RepeatListener() {
        public void onRepeat(View v, long howlong, int repcnt) {
            changeVolumeBy(-1);
        }
    };

    private void toggleMediaControlsVisiblity(int flags) {
        if (mControlBarShowing || LucentPlayerSettingsDrawer.isOpen(mControllerViewLeft)
                || LucentPlaybackQueueDrawer.isOpen(mControllerViewLeft)) {
            hide();
        } else {
            show(flags, SHOW_TIMEOUT);
        }
    }

    public void showControlBar() {
        show(FLAG_SIDE_CONTROL_BAR | FLAG_SIDE_ACTION_BAR | FLAG_SIDE_SYSTEM_BAR, SHOW_TIMEOUT);
    }

    // this will be sent by activity
    public boolean onTouch(MotionEvent event) {
        if (event == null)
            return false;
        if (isTVMenuDisplayed)
            mLastTouchEventTime = event.getEventTime();
        return false;
    }

    @SuppressLint("ClickableViewAccessibility")
    public boolean onTouch(View v, MotionEvent event) {
        if (event == null)
            return false;
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            if (mIsSlidingVertical) {
                mLastSlideTime = SystemClock.elapsedRealtime();
                mIsSlidingVertical = false;
                PlayerBrightnessManager.getInstance().saveBrightnessLevel(mContext);
                if (hideOsdHandler != null && hideOsdRunnable != null) {
                    hideOsdHandler.removeCallbacks(hideOsdRunnable);
                    hideOsdHandler.postDelayed(hideOsdRunnable, 1000);
                }
            }
            if (mIsSlidingHorizontal) {
                mLastSlideTime = SystemClock.elapsedRealtime();
                mIsSlidingHorizontal = false;
                if (mScrubHud != null) {
                    mScrubHud.setVisibility(View.GONE);
                }
                if (Player.sPlayer != null && mTargetScrubMs >= 0) {
                    Player.sPlayer.seekTo((int) mTargetScrubMs);
                    mLastSeekTarget = (int) mTargetScrubMs;
                    mLastSeekTargetTime = SystemClock.elapsedRealtime();
                    setProgress();
                }
                mTargetScrubMs = -1;
            }
        }
        return gestureDetector.onTouchEvent(event);
    }

    @Override
    public boolean onSingleTapConfirmed(MotionEvent event) {
        if (event == null)
            return false;
        if (SystemClock.elapsedRealtime() - mLastTapHideTime < 600) {
            // Already handled and hidden immediately by onSingleTapUp
            return true;
        }
        if (log.isDebugEnabled())
            log.debug("onSingleTapConfirmed");
        if (isTVMenuDisplayed)
            mLastTouchEventTime = event.getEventTime();
        if (mControllerViewLeft != null) {
            View overlay = mControllerViewLeft.findViewById(R.id.help_overlay);
            if (event.getAction() == KeyEvent.ACTION_DOWN && overlay != null
                    && overlay.getVisibility() == View.VISIBLE) {
                sendOverlayFadeOut(0);
                return true;
            }
        }

        if (mControllerView == null) {
            return false;
        }
        if (isTVMenuDisplayed) {
            showTVMenu(false);
            return false;
        }

        if (mIsLocked) {
            showUnlockInstructions(true);
            return true;
        }

        if (mActionBarShowing && event.getY() < mActionBarHeight) {
            mWindow.superDispatchTouchEvent(event);
            return true;
        }

        if ((event.getButtonState() & MotionEvent.BUTTON_SECONDARY) != 0) {
            if (log.isDebugEnabled())
                log.debug("onSingleTapConfirmed: BUTTON_SECONDARY");
            return false;
        }

        int flags = FLAG_SIDE_ALL_EXCEPT_UNLOCK_INSTRUCTIONS;

        if (!mVolumeBarEnabled) {
            flags &= ~FLAG_SIDE_VOLUME_BAR;
        }
        if (mIsStopped || !Player.sPlayer.isInPlaybackState()) {
            flags &= ~(FLAG_SIDE_CONTROL_BAR);
        }

        toggleMediaControlsVisiblity(flags);

        switchMode(false);
        return true;
    }

    private boolean isTouchInCentralZone(MotionEvent event) {
        if (mControllerView == null)
            return false;

        int viewWidth = mControllerView.getWidth();
        int viewHeight = mControllerView.getHeight();

        // Define central zone as middle third horizontally and Vertically.
        float centralZoneLeft = viewWidth / 3.0f;
        float centralZoneRight = viewWidth * 2.0f / 3.0f;
        float centralZoneTop = viewHeight / 4.0f;
        float centralZoneBottom = viewHeight * 3.0f / 4.0f;

        float touchX = event.getX();
        float touchY = event.getY();

        return (touchX >= centralZoneLeft && touchX <= centralZoneRight)
                && (touchY >= centralZoneTop && touchY <= centralZoneBottom);
    }

    private void handleCentralZoneTouch() {
        if (mIsStopped || !Player.sPlayer.isInPlaybackState()) {
            // If not in playback state, just toggle OSD visibility
            int flags = FLAG_SIDE_ALL_EXCEPT_UNLOCK_INSTRUCTIONS;
            if (!mVolumeBarEnabled) {
                flags &= ~FLAG_SIDE_VOLUME_BAR;
            }
            toggleMediaControlsVisiblity(flags);
            return;
        }

        // Central zone behavior: always toggle play/pause, show OSD when pausing, hide
        // when resuming
        if (Player.sPlayer.isPlaying()) {
            // Update the controls visibility 1st, so the Fadeout takes effect.
            int flags = FLAG_SIDE_ALL_EXCEPT_UNLOCK_INSTRUCTIONS;
            if (!mVolumeBarEnabled) {
                flags &= ~FLAG_SIDE_VOLUME_BAR;
            }
            show(flags, pauseTimeout);

            // If playing, pause and show controls (keep them visible)
            Player.sPlayer.pause(PlayerController.STATE_NORMAL);
            updatePausePlay();
        } else {
            // If paused, resume and hide controls
            Player.sPlayer.start(PlayerController.STATE_NORMAL);
            updatePausePlay();
            hide();
        }
    }

    @Override
    public boolean onDown(MotionEvent e) {
        if (e != null) {
            mSlideInitialBrightness = PlayerBrightnessManager.getLinearBrightness(mWindow);
            mSlideInitialVolume = mAudioManager.getStreamVolume(AudioManager.STREAM_MUSIC);
        }
        mIsSlidingVertical = false;
        mIsSlidingHorizontal = false;
        mTargetScrubMs = -1;
        scrollGestureVertical = 0f;
        scrollGestureHorizontal = 0f;
        return false;
    }

    @Override
    public void onShowPress(MotionEvent e) {
    }

    @Override
    public boolean onSingleTapUp(MotionEvent e) {
        if (mControlBarShowing || LucentPlayerSettingsDrawer.isOpen(mControllerViewLeft)
                || LucentPlaybackQueueDrawer.isOpen(mControllerViewLeft)) {
            mLastTapHideTime = SystemClock.elapsedRealtime();
            hide();
            return true;
        }
        return false;
    }

    public boolean onScroll(MotionEvent e1, MotionEvent e2, float distanceX, float distanceY) {
        if (e1 == null || e2 == null)
            return false;

        if (mIsLocked) {
            showUnlockInstructions(true);
            return true;
        }

        DisplayMetrics displayMetrics = mContext.getResources().getDisplayMetrics();
        int screenWidth = displayMetrics.widthPixels;
        int screenHeight = displayMetrics.heightPixels;

        // Exclude extreme borders
        float edgeMargin = MiscUtils.dp2Px(16);
        if (e1.getY() < edgeMargin || e1.getX() < edgeMargin ||
                e1.getY() > screenHeight - edgeMargin || e1.getX() > screenWidth - edgeMargin) {
            return false;
        }

        float totalDeltaY = e1.getY() - e2.getY(); // positive when dragging UP, negative when dragging DOWN
        float totalDeltaX = e2.getX() - e1.getX(); // positive when dragging RIGHT, negative when dragging LEFT

        if (!mIsSlidingVertical && !mIsSlidingHorizontal) {
            float absX = Math.abs(totalDeltaX);
            float absY = Math.abs(totalDeltaY);
            if (absY > MiscUtils.dp2Px(10) && absY > absX * 1.2f) {
                mIsSlidingVertical = true;
            } else if (absX > MiscUtils.dp2Px(12) && absX > absY * 1.2f) {
                mIsSlidingHorizontal = true;
                mSlideInitialSeekPos = Player.sPlayer != null ? Player.sPlayer.getCurrentPosition() : 0;
            } else {
                return false;
            }
        }

        if (mIsSlidingHorizontal) {
            mLastSlideTime = SystemClock.elapsedRealtime();
            int duration = Player.sPlayer != null ? Player.sPlayer.getDuration() : 0;
            if (duration <= 0)
                return true;

            float scrubFraction = totalDeltaX / (screenWidth * 0.75f);
            long scrubSpan = Math.min(300000L, Math.max(90000L, (long) (duration * 0.08f)));
            long deltaMs = (long) (scrubFraction * scrubSpan);
            long targetMs = Math.max(0, Math.min((long) duration, (long) mSlideInitialSeekPos + deltaMs));
            mTargetScrubMs = targetMs;

            if (mScrubHud != null) {
                mScrubHud.setVisibility(View.VISIBLE);
                if (mScrubTvTime != null) {
                    mScrubTvTime.setText(stringForTime((int) targetMs) + " / " + stringForTime(duration));
                }
                if (mScrubProgress != null) {
                    int prog = (int) (1000L * targetMs / duration);
                    mScrubProgress.setProgress(prog);
                }
                long absDelta = Math.abs(deltaMs);
                if (mScrubTvDelta != null) {
                    String sign = deltaMs >= 0 ? "+" : "-";
                    mScrubTvDelta.setText(sign + stringForDeltaTime(absDelta));
                }
                if (mScrubIvArrows != null) {
                    mScrubIvArrows.setImageResource(deltaMs >= 0 ? R.drawable.ic_scrub_forward : R.drawable.ic_scrub_rewind);
                }
            }
            return true;
        }

        mIsSlidingVertical = true;
        mLastSlideTime = SystemClock.elapsedRealtime();

        // Fraction of full travel (spanning ~65% of screen height from 0% to 100%)
        float travelFraction = totalDeltaY / (screenHeight * 0.65f);

        if (e1.getX() < screenWidth / 2f) {
            // Left half: Brightness
            int targetLevel = Math.round(mSlideInitialBrightness + travelFraction * 30f);
            targetLevel = Math.max(0, Math.min(30, targetLevel));
            PlayerBrightnessManager.setLinearBrightness(targetLevel, travelFraction >= 0, mWindow);
            int newBrightnessPct = Math.round((targetLevel * 100.0f) / 30.0f);
            Drawable brightnessIcon = getDrawable(mContext, R.drawable.ic_brightness);
            showTopCenterOSD(brightnessIcon, newBrightnessPct + "%");
        } else {
            // Right half: Volume
            int maxVolume = mAudioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
            int targetVolume = Math.round(mSlideInitialVolume + travelFraction * maxVolume);
            targetVolume = Math.max(0, Math.min(maxVolume, targetVolume));
            mAudioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetVolume, 0);
            int newVolumePct = maxVolume > 0 ? Math.round((targetVolume * 100.0f) / maxVolume) : 0;
            Drawable volumeIcon = getDrawable(mContext,
                    targetVolume == 0 ? R.drawable.ic_volume_off : R.drawable.ic_volume);
            showTopCenterOSD(volumeIcon, newVolumePct + "%");
            updateVolumeBar();
            updateLucentVolumePill();
        }

        return true;
    }

    @Override
    public void onLongPress(MotionEvent e) {
    }

    @Override
    public boolean onFling(MotionEvent e1, MotionEvent e2, float velocityX, float velocityY) {
        return false;
    }

    @Override
    public boolean onDoubleTap(MotionEvent e) {
        return false;
    }

    @Override
    public boolean onDoubleTapEvent(MotionEvent e) {

        if (mIsLocked) {
            showUnlockInstructions(true);
            return true;
        }

        if (mIsSlidingVertical || mIsSlidingHorizontal || (SystemClock.elapsedRealtime() - mLastSlideTime < 600)) {
            return true;
        }

        if (e.getAction() == MotionEvent.ACTION_UP) {
            if (log.isDebugEnabled())
                log.debug("onDoubleTapEvent");
            float x = e.getX();
            float y = e.getY();
            if (mControllerView == null)
                return false;
            float viewWidth = (float) mControllerView.getWidth();

            if (x < viewWidth / 2.5f) { // left region: rewind 10s
                if (Player.sPlayer != null && Player.sPlayer.canSeekBackward()) {
                    showTopCenterOSD(null, "-10");
                    onSeek(-1, false);
                }
            } else if (x > viewWidth - (viewWidth / 2.5f)) { // right region: forward 10s
                if (Player.sPlayer != null && Player.sPlayer.canSeekForward()) {
                    showTopCenterOSD(null, "+10");
                    onSeek(1, false);
                }
            }
        }
        return true;
    }

    @Override
    public boolean onGenericMotion(View v, MotionEvent event) {
        if (!isTVMenuDisplayed) {
            if (log.isDebugEnabled())
                log.debug("onGenericMotion : event={}", event);
            if (event.getActionButton() == MotionEvent.BUTTON_PRIMARY)
                return false;
            int action = event.getAction();

            if (action == MotionEvent.ACTION_HOVER_ENTER || action == MotionEvent.ACTION_HOVER_MOVE
                    || action == MotionEvent.ACTION_HOVER_EXIT) {
                // Ignore events sent by the remote control when it is in pointer mode
                return false;
            }

            show(FLAG_SIDE_ALL_EXCEPT_UNLOCK_INSTRUCTIONS, 3000);

            return true;
        }
        return false;
    }

    private Handler hideOsdHandler = new Handler(Looper.getMainLooper());
    private Runnable hideOsdRunnable = new Runnable() {
        @Override
        public void run() {
            if (log.isDebugEnabled())
                log.debug("hideOsdRunnable");
            if (mOsdTopCenterTextView != null)
                mOsdTopCenterTextView.setVisibility(View.GONE);
            if (mOsdLeftTextView != null)
                mOsdLeftTextView.setVisibility(View.GONE);
            if (mOsdRightTextView != null)
                mOsdRightTextView.setVisibility(View.GONE);
        }
    };

    private void updateNetworkSpeed() {
        if (mNetworkSpeedTextView == null)
            return;
        long currentBytes = TrafficStats.getUidRxBytes(android.os.Process.myUid());
        if (currentBytes == TrafficStats.UNSUPPORTED) {
            currentBytes = TrafficStats.getTotalRxBytes();
        }
        long now = SystemClock.elapsedRealtime();
        if (mLastRxBytes > 0 && mLastRxTime > 0 && now > mLastRxTime) {
            long deltaBytes = currentBytes - mLastRxBytes;
            long deltaMs = now - mLastRxTime;
            if (deltaBytes > 0 && deltaMs > 0) {
                double instantSpeed = (deltaBytes * 1000.0) / deltaMs;
                if (mSmoothedSpeed == 0.0) {
                    mSmoothedSpeed = instantSpeed;
                } else {
                    mSmoothedSpeed = 0.35 * instantSpeed + 0.65 * mSmoothedSpeed;
                }
                mLastActiveSpeedTime = now;
            } else if (now - mLastActiveSpeedTime < 3500) {
                // Graceful decay instead of instant drop to 0 on burst gaps
                mSmoothedSpeed *= 0.88;
            } else {
                mSmoothedSpeed = 0.0;
            }

            String speedText;
            if (mSmoothedSpeed >= 1024L * 1024L) {
                speedText = String.format(Locale.US, "%.1f MB/s", mSmoothedSpeed / (1024f * 1024f));
            } else if (mSmoothedSpeed >= 1024L) {
                speedText = String.format(Locale.US, "%d KB/s", (long) (mSmoothedSpeed / 1024L));
            } else {
                speedText = "0 KB/s";
            }
            mNetworkSpeedTextView.setText(speedText);
        }
        mLastRxBytes = currentBytes;
        mLastRxTime = now;
    }

    private String stringForDeltaTime(long ms) {
        long totalSeconds = ms / 1000;
        long minutes = totalSeconds / 60;
        long seconds = totalSeconds % 60;
        return String.format(Locale.US, "%02d:%02d", minutes, seconds);
    }

    public void showTopCenterOSD(Drawable icon, String text) {
        if (mOsdTopCenterTextView != null) {
            mOsdTopCenterTextView.setCompoundDrawablesWithIntrinsicBounds(icon, null, null, null);
            mOsdTopCenterTextView.setCompoundDrawablePadding(icon != null ? 12 : 0);
            mOsdTopCenterTextView.setText(text);
            mOsdTopCenterTextView.setVisibility(View.VISIBLE);
            hideOsdHandler.removeCallbacks(hideOsdRunnable);
            hideOsdHandler.postDelayed(hideOsdRunnable, 800);
        }
    }

    private void scrollIncrementalVolumeUpdate(boolean increase) {
        int maxVolume = mAudioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        int currentVolume = mAudioManager.getStreamVolume(AudioManager.STREAM_MUSIC);
        int newVolume;
        if (increase)
            newVolume = currentVolume + 1;
        else
            newVolume = currentVolume - 1;
        newVolume = Math.max(0, Math.min(newVolume, maxVolume)); // Constrain the value between 0 and maxVolume
        mAudioManager.setStreamVolume(AudioManager.STREAM_MUSIC, newVolume, 0);
        int newVolumePct = maxVolume > 0 ? Math.round((newVolume * 100.0f) / maxVolume) : 0;
        Drawable volumeIcon = getDrawable(mContext, newVolume == 0 ? R.drawable.ic_volume_off : R.drawable.ic_volume);
        showTopCenterOSD(volumeIcon, newVolumePct + "%");
        if (log.isDebugEnabled())
            log.debug("scrollIncrementalVolumeUpdate: increase={}, currentVolume={}, maxVolume={}, newVolume={}",
                    increase, currentVolume, maxVolume, newVolume);
        updateVolumeBar();
        updateLucentVolumePill();
    }

    private void scrollIncrementalBrightnessUpdate(boolean increase) {
        float currentBrightness = PlayerBrightnessManager.getBrightness(mWindow);
        int currentIntBrightness = PlayerBrightnessManager.getLinearBrightness(mWindow);
        int newIntBrightness;
        if (increase)
            newIntBrightness = currentIntBrightness + 1;
        else
            newIntBrightness = currentIntBrightness - 1;
        newIntBrightness = Math.max(0, Math.min(newIntBrightness, 30)); // Constrain the brightness between 0 and
                                                                        // maxBrightness
        PlayerBrightnessManager.setLinearBrightness(newIntBrightness, increase, mWindow);
        int newBrightnessPct = Math.round((newIntBrightness * 100.0f) / 30.0f);
        Drawable brightnessIcon = getDrawable(mContext, R.drawable.ic_brightness);
        showTopCenterOSD(brightnessIcon, newBrightnessPct + "%");
        if (log.isDebugEnabled())
            log.debug(
                    "scrollIncrementalBrightnessUpdate: increase={}, currentBrightness={}, maxBrightness={}, newBrightness={}",
                    increase, currentBrightness, 30, newIntBrightness);
    }

    public void showAudioSpeedOSD(float audioSpeed) {
        String speedText = String.format(Locale.getDefault(), "%.2fx", audioSpeed);
        if (mOsdRightTextView != null) {
            mOsdRightTextView.setText(speedText);
            mOsdRightTextView.setCompoundDrawablesWithIntrinsicBounds(null, null, null, null);
            mOsdRightTextView.setVisibility(View.VISIBLE);
            hideOsdHandler.removeCallbacks(hideOsdRunnable);
            hideOsdHandler.postDelayed(hideOsdRunnable, 300);
        }
        if (log.isDebugEnabled())
            log.debug("showAudioSpeedOSD: audioSpeed={}", audioSpeed);
    }

    public boolean hasFocus() {
        // TODO Auto-generated method stub
        return mControlBar.isFocused() || mVolumeBar.isFocused();
    }

    public boolean onKey(int keyCode, KeyEvent event) {
        if (log.isDebugEnabled())
            log.debug("onKey()");
        if (mLastTouchEventTime == event.getEventTime()) {
            return true;
        }
        if (mIsLocked) {
            showUnlockInstructions(true);
            return true;
        }
        if (TVUtils.isTV(mContext)) {
            switchMode(true);
        }

        if (isTVMenuDisplayed) {
            if (event.getAction() == KeyEvent.ACTION_DOWN && mTVMenuAdapter != null) {
                switch (keyCode) {
                    case KeyEvent.KEYCODE_ESCAPE:
                    case KeyEvent.KEYCODE_MENU:
                        showTVMenu(false);
                        return true;
                    case KeyEvent.KEYCODE_DPAD_LEFT:
                        mTVMenuAdapter.goToPrevious();
                        return true;
                    case KeyEvent.KEYCODE_DPAD_RIGHT:
                        mTVMenuAdapter.goToNext();
                        return true;
                    case KeyEvent.KEYCODE_DPAD_UP:
                        return false;
                    case KeyEvent.KEYCODE_DPAD_DOWN:
                        return false;
                }
            }
        }

        if (mControllerViewLeft != null) {
            View overlay = mControllerViewLeft.findViewById(R.id.help_overlay);

            if (event.getAction() == KeyEvent.ACTION_DOWN && overlay != null
                    && overlay.getVisibility() == View.VISIBLE) {
                sendOverlayFadeOut(0);
                return true;
            }

            if (keyCode == KeyEvent.KEYCODE_DPAD_UP
                    || (event.getAction() == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_MENU)) {
                if (!mTVMenuAdapter.isCreated() && mContext instanceof PlayerActivity) {
                    ((PlayerActivity) mContext).createPlayerTVMenu();
                }
                if (!isTVMenuDisplayed) {
                    showTVMenu(true);
                    if (log.isDebugEnabled())
                        log.debug("onKey, showing menu");
                    return true;
                }
            }
        }

        if (mVolumeBarEnabled) {
            final boolean passThroughHardwareVolumeKeys = ArchosFeatures.isAndroidTV(mContext);
            switch (keyCode) {
                case KeyEvent.KEYCODE_VOLUME_DOWN:
                    // Let framework handle TV+HDMI keys so CEC/ARC controls external sink.
                    if (passThroughHardwareVolumeKeys)
                        return false;
                    if (event.getAction() == KeyEvent.ACTION_DOWN) {
                        changeVolumeBy(-1);
                    }
                    return true;
                case KeyEvent.KEYCODE_D:
                    if (event.getAction() == KeyEvent.ACTION_DOWN) {
                        changeVolumeBy(-1);
                    }
                    return true;
                case KeyEvent.KEYCODE_VOLUME_UP:
                    if (passThroughHardwareVolumeKeys)
                        return false;
                    if (event.getAction() == KeyEvent.ACTION_DOWN) {
                        changeVolumeBy(1);
                    }
                    return true;
                case KeyEvent.KEYCODE_U:
                    if (event.getAction() == KeyEvent.ACTION_DOWN) {
                        changeVolumeBy(1);
                    }
                    return true;
                case KeyEvent.KEYCODE_VOLUME_MUTE:
                    if (passThroughHardwareVolumeKeys)
                        return false;
                    if (event.getAction() == KeyEvent.ACTION_DOWN) {
                        setMusicVolume(0);
                        // Show volume slider
                        show(FLAG_SIDE_VOLUME_BAR, Player.sPlayer.isPlaying() ? SHOW_TIMEOUT : 0);
                        return true;
                    }
                    return true;
            }
        }

        if (!mIsStopped && Player.sPlayer.isInPlaybackState()) {
            if (event.getAction() == KeyEvent.ACTION_DOWN) {
                switch (keyCode) {
                    case KeyEvent.KEYCODE_0:
                    case KeyEvent.KEYCODE_1:
                    case KeyEvent.KEYCODE_2:
                    case KeyEvent.KEYCODE_3:
                    case KeyEvent.KEYCODE_4:
                    case KeyEvent.KEYCODE_5:
                    case KeyEvent.KEYCODE_6:
                    case KeyEvent.KEYCODE_7:
                    case KeyEvent.KEYCODE_8:
                    case KeyEvent.KEYCODE_9:
                        seekToPercent((keyCode - KeyEvent.KEYCODE_0) * 10);
                        return true;

                    case KeyEvent.KEYCODE_MEDIA_PLAY:
                    case KeyEvent.KEYCODE_MEDIA_PAUSE:
                    case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
                        // Don't want to start music if the VideoPlayer is running
                        return true;
                    case KeyEvent.KEYCODE_DPAD_DOWN:
                        showControlBar();
                        if (log.isDebugEnabled())
                            log.debug("onKey: dpad down");
                        return true;
                    case KeyEvent.KEYCODE_MEDIA_FAST_FORWARD:
                    case KeyEvent.KEYCODE_DPAD_RIGHT:
                        if (log.isDebugEnabled())
                            log.debug("onKey: next");
                        if (Player.sPlayer.canSeekForward() && mSeekKeyDirection != 1) {
                            show(FLAG_SIDE_CONTROL_BAR | FLAG_SIDE_ACTION_BAR | FLAG_SIDE_SYSTEM_BAR, 0);
                            mSeekKeyDirection = 1;
                            onSeek(1, true);
                        }
                        return true;
                    case KeyEvent.KEYCODE_MEDIA_REWIND:
                    case KeyEvent.KEYCODE_DPAD_LEFT:
                        if (log.isDebugEnabled())
                            log.debug("onKey: previous");
                        if (Player.sPlayer.canSeekBackward() && mSeekKeyDirection != -1) {
                            show(FLAG_SIDE_CONTROL_BAR | FLAG_SIDE_ACTION_BAR | FLAG_SIDE_SYSTEM_BAR, 0);
                            mSeekKeyDirection = -1;
                            onSeek(-1, true);
                        }
                        return true;
                    case KeyEvent.KEYCODE_MEDIA_NEXT:
                    case KeyEvent.KEYCODE_MEDIA_PREVIOUS:
                        return true; // do nothing
                    case KeyEvent.KEYCODE_Z:
                        mSettings.setSubtitleDelay(-100);
                        return true;
                    case KeyEvent.KEYCODE_X:
                        mSettings.setSubtitleDelay(100);
                        return true;
                    case KeyEvent.KEYCODE_SLASH:
                        if (mVolumeBarEnabled)
                            changeVolumeBy(-1);
                        return true;
                    case KeyEvent.KEYCODE_STAR:
                        if (mVolumeBarEnabled)
                            changeVolumeBy(1);
                        return true;
                }
            } else if (event.getAction() == KeyEvent.ACTION_UP) {
                switch (keyCode) {
                    case KeyEvent.KEYCODE_MENU:
                        if (isTVMode || TVUtils.isTV(mContext)) {
                            return true;
                        }
                        if (Player.sPlayer.isBusy()) {
                            /* Don't show the menu if the MediaPlayer is busy */
                            return true;
                        }
                        if (!mActionBarShowing) {
                            showActionBar(true);
                            // don't consume, needs to trigger menu
                            return false;
                        }
                        break;
                    case KeyEvent.KEYCODE_MEDIA_PLAY:
                        if (log.isDebugEnabled())
                            log.debug("onKey: play");
                        if (!Player.sPlayer.isPlaying()) {
                            Player.sPlayer.start(PlayerController.STATE_NORMAL);
                            updatePausePlay();
                            show();
                        }
                        return true;
                    case KeyEvent.KEYCODE_MEDIA_PAUSE:
                        if (Player.sPlayer.isPlaying()) {
                            if (log.isDebugEnabled())
                                log.debug("onKey: pause");
                            Player.sPlayer.pause(PlayerController.STATE_NORMAL);
                            updatePausePlay();
                            show();
                        }
                        return true;
                    case KeyEvent.KEYCODE_DPAD_CENTER:
                    case KeyEvent.KEYCODE_ENTER:
                    case KeyEvent.KEYCODE_HEADSETHOOK:
                    case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
                    case KeyEvent.KEYCODE_P:
                    case KeyEvent.KEYCODE_SPACE:
                        if (Player.sPlayer.isPlaying()) {
                            if (log.isDebugEnabled())
                                log.debug("onKey: play/pause: pause");
                            Player.sPlayer.pause(PlayerController.STATE_NORMAL);
                            updatePausePlay();
                            show(FLAG_SIDE_CONTROL_BAR | FLAG_SIDE_ACTION_BAR | FLAG_SIDE_SYSTEM_BAR, pauseTimeout);
                        } else {
                            if (log.isDebugEnabled())
                                log.debug("onKey: play/pause: play");
                            Player.sPlayer.start(PlayerController.STATE_NORMAL);
                            updatePausePlay();
                            hide();
                        }
                        return true;
                    case KeyEvent.KEYCODE_MEDIA_STOP:
                        if (Player.sPlayer.isPlaying()) {
                            if (log.isDebugEnabled())
                                log.debug("onKey: stop, thus pause");
                            Player.sPlayer.pause(PlayerController.STATE_NORMAL);
                            updatePausePlay();
                            show();
                            Player.sPlayer.finishActivity();
                        }
                        return true;
                    case KeyEvent.KEYCODE_MEDIA_FAST_FORWARD:
                    case KeyEvent.KEYCODE_DPAD_RIGHT:
                    case KeyEvent.KEYCODE_MEDIA_REWIND:
                    case KeyEvent.KEYCODE_DPAD_LEFT:
                        mSeekKeyDirection = 0;
                        if (log.isDebugEnabled())
                            log.debug("onKey, button up");
                        return true;
                    case KeyEvent.KEYCODE_O:
                    case KeyEvent.KEYCODE_PROG_RED:
                        if (isShowing())
                            hide();
                        else
                            show(FLAG_SIDE_ALL_EXCEPT_UNLOCK_INSTRUCTIONS, 0);
                        return true;
                    case KeyEvent.KEYCODE_F:
                    case KeyEvent.KEYCODE_PROG_GREEN:
                        mSurfaceController.switchVideoFormat();
                        return true;
                    case KeyEvent.KEYCODE_J:
                    case KeyEvent.KEYCODE_S:
                    case KeyEvent.KEYCODE_PROG_YELLOW:
                        mSettings.switchSubtitleTrack();
                        return true;
                    case KeyEvent.KEYCODE_POUND:
                    case KeyEvent.KEYCODE_A:
                    case KeyEvent.KEYCODE_PROG_BLUE:
                        mSettings.switchAudioTrack();
                        return true;
                    case KeyEvent.KEYCODE_CHANNEL_DOWN:
                    case KeyEvent.KEYCODE_MEDIA_PREVIOUS:
                    case KeyEvent.KEYCODE_G:
                        if (VideoPreferencesCommon.isAudioSpeedEnabled(mContext)) {
                            PlayerService.sPlayerService.decrementAudioSpeed();
                            showAudioSpeedOSD(PlayerService.sPlayerService.getAudioSpeed());
                        }
                        return true;
                    case KeyEvent.KEYCODE_CHANNEL_UP:
                    case KeyEvent.KEYCODE_MEDIA_NEXT:
                    case KeyEvent.KEYCODE_H:
                        if (VideoPreferencesCommon.isAudioSpeedEnabled(mContext)) {
                            PlayerService.sPlayerService.incrementAudioSpeed();
                            showAudioSpeedOSD(PlayerService.sPlayerService.getAudioSpeed());
                        }
                        return true;
                }
            }
        }

        return false;
    }

    Toast mSeekToast = null;

    private void seekToPercent(int percent) {
        if (mSeekToast != null)
            mSeekToast.cancel();
        if (Player.sPlayer.canSeekForward() && Player.sPlayer.canSeekBackward()) {
            Player.sPlayer.seekTo(Player.sPlayer.getDuration() / 100 * percent);
            mSeekToast = Toast.makeText(mContext,
                    mContext.getString(R.string.seek_to_percentage, String.valueOf(percent)), Toast.LENGTH_SHORT);
            mSeekToast.show();
        }
    }

    private boolean hasCutout() {
        if (mContext instanceof PlayerActivity) {
            PlayerActivity playerActivity = (PlayerActivity) mContext;
            return (playerActivity.mCutoutLeft + playerActivity.mCutoutRight + playerActivity.mCutoutTop
                    + playerActivity.mCutoutBottom > 0);
        }
        return false;
    }

    private void switchMode(boolean tv) {
        if (TVUtils.isTV(mContext)) {
            tv = true;
        } else {
            tv = false;
        }
        isTVMode = tv;
        // for view not to be split before window attached
        if (mControllerViewLeft != null) {
            if (tv) {
                if (!mControlBarShowing)
                    setUIMode(UIMode);
            } else {
                setNormalMode();
                showTVMenu(false);
            }
            // hide action menu
            // hide button (pause, etc)
            if (mControllerViewLeft.findViewById(R.id.pause) != null)
                mControllerViewLeft.findViewById(R.id.pause).setVisibility(tv ? View.INVISIBLE : View.VISIBLE);
            if (mControllerViewLeft.findViewById(R.id.backward) != null)
                mControllerViewLeft.findViewById(R.id.backward).setVisibility(tv ? View.GONE : View.VISIBLE);
            if (mControllerViewLeft.findViewById(R.id.forward) != null)
                mControllerViewLeft.findViewById(R.id.forward).setVisibility(tv ? View.GONE : View.VISIBLE);
            if (mControllerViewLeft.findViewById(R.id.format) != null)
                mControllerViewLeft.findViewById(R.id.format).setVisibility(View.VISIBLE);
            if (mControllerViewLeft.findViewById(R.id.fullscreen_cutouts) != null)
                mControllerViewLeft.findViewById(R.id.fullscreen_cutouts)
                        .setVisibility((tv || !hasCutout()) ? View.GONE : View.VISIBLE);
            if (mControllerViewRight != null) {
                if (mControllerViewRight.findViewById(R.id.pause) != null)
                    mControllerViewRight.findViewById(R.id.pause).setVisibility(tv ? View.INVISIBLE : View.VISIBLE);
                if (mControllerViewRight.findViewById(R.id.backward) != null)
                    mControllerViewRight.findViewById(R.id.backward).setVisibility(tv ? View.GONE : View.VISIBLE);
                if (mControllerViewRight.findViewById(R.id.forward) != null)
                    mControllerViewRight.findViewById(R.id.forward).setVisibility(tv ? View.GONE : View.VISIBLE);
                if (mControllerViewRight.findViewById(R.id.format) != null)
                    mControllerViewRight.findViewById(R.id.format).setVisibility(View.VISIBLE);
                if (mControllerViewRight.findViewById(R.id.fullscreen_cutouts) != null)
                    mControllerViewRight.findViewById(R.id.fullscreen_cutouts)
                            .setVisibility((tv || !hasCutout()) ? View.GONE : View.VISIBLE);
            }

        }

        if (mContext instanceof PlayerActivity)
            ((PlayerActivity) mContext).switchMode(tv);
    }

    private void setVolumeBarMuteUI(boolean mute) {
        if (mVolumeBar == null)
            return; // better safe than...
        if (mute) {
            mVolumeBar.setAlpha(0.5f);
        } else {
            mVolumeBar.setAlpha(1.0f);
        }
    }

    public void handleJoystickEvent(int joystickZone) {
        if (mControllerView == null)
            return;
        mJoystickZone = joystickZone;

        if ((mJoystickZone == MediaUtils.JOYSTICK_ZONE_RIGHT || mJoystickZone == MediaUtils.JOYSTICK_ZONE_FAR_RIGHT)
                && !mJoystickSeekingActive) {
            // Only call onSeek() once when starting to seek but set longPress=true so that
            // the seek event will be sent periodically until the joystick is released
            if (log.isDebugEnabled())
                log.debug("handleJoystickEvent, Joystick moved to the right => start seeking forward");
            if (mControlBar.isFocused()) {
                mJoystickSeekingActive = true;
                onSeek(1, true);
            }
        } else if ((mJoystickZone == MediaUtils.JOYSTICK_ZONE_LEFT
                || mJoystickZone == MediaUtils.JOYSTICK_ZONE_FAR_LEFT) && !mJoystickSeekingActive) {
            // Only call onSeek() once when starting to seek but set longPress=true so that
            // the seek event will be sent periodically until the joystick is released
            if (log.isDebugEnabled())
                log.debug("handleJoystickEvent, Joystick moved to the left => start seeking backward");
            if (mControlBar.isFocused()) {
                mJoystickSeekingActive = true;
                onSeek(-1, true);
            }
        } else if (mJoystickZone == MediaUtils.JOYSTICK_ZONE_CENTER && mJoystickSeekingActive) {
            // The joystick is released (i.e. is back in the dead zone)
            if (log.isDebugEnabled())
                log.debug("handleJoystickEvent, Joystick released => stop seeking");
            mJoystickSeekingActive = false;
            mSeekKeyDirection = 0;
        }
    }

    // STATUS_BAR_DISABLE_* are internal system flags with no public API
    // replacement;
    // they have no effect for regular (non-system) apps on modern Android.
    @SuppressWarnings("deprecation")
    public void enableAllNotifications() {
        if (log.isDebugEnabled())
            log.debug("Enable all notifications");
        mSystemUiVisibility = mPlayerView.getSystemUiVisibility();
        mSystemUiVisibility &= ~STATUS_BAR_DISABLE_NOTIFICATION_ICONS;
        mSystemUiVisibility &= ~STATUS_BAR_DISABLE_NOTIFICATION_TICKER;
        mSystemUiVisibility &= ~STATUS_BAR_DISABLE_NOTIFICATION_ALERTS;
        mPlayerView.setSystemUiVisibility(mSystemUiVisibility);
        manualVisibilityChange = true;
    }

    @SuppressWarnings("deprecation")
    public void enableNotificationAlerts() {
        if (log.isDebugEnabled())
            log.debug("Enable notification alerts only");
        mSystemUiVisibility = mPlayerView.getSystemUiVisibility();
        mSystemUiVisibility |= STATUS_BAR_DISABLE_NOTIFICATION_ICONS;
        mSystemUiVisibility |= STATUS_BAR_DISABLE_NOTIFICATION_TICKER;
        mSystemUiVisibility &= ~STATUS_BAR_DISABLE_NOTIFICATION_ALERTS;
        mPlayerView.setSystemUiVisibility(mSystemUiVisibility);
        manualVisibilityChange = true;
    }

    @SuppressWarnings("deprecation")
    public void disableNotifications() {
        if (log.isDebugEnabled())
            log.debug("Disable all notifications");
        mSystemUiVisibility = mPlayerView.getSystemUiVisibility();
        mSystemUiVisibility |= STATUS_BAR_DISABLE_NOTIFICATION_ICONS;
        mSystemUiVisibility |= STATUS_BAR_DISABLE_NOTIFICATION_TICKER;
        mSystemUiVisibility |= STATUS_BAR_DISABLE_NOTIFICATION_ALERTS;
        mPlayerView.setSystemUiVisibility(mSystemUiVisibility);
        manualVisibilityChange = true;
    }

    private void setRecursiveOnTouchListener(OnTouchListener t, View v) {
        for (int i = 0; i < ((ViewGroup) v).getChildCount(); ++i) {
            View nextChild = ((ViewGroup) v).getChildAt(i);
            nextChild.setOnTouchListener(t);
        }
    }

    @SuppressLint("InflateParams") // Controller view is inflated then added into playerControllersContainer
    private void inflateRightView() {
        LayoutInflater inflater = (LayoutInflater) mContext.getSystemService(Context.LAYOUT_INFLATER_SERVICE);
        mControllerViewRight = inflater.inflate(R.layout.player_controller_inside, null);
        if (mControllerViewRight != null) {
            mControllerViewRight.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        }
        initControllerView(mControllerViewRight, false);
        playerControllersContainer.addView(mControllerViewRight);
        mTVMenuView2 = mControllerViewRight.findViewById(R.id.my_recycler_view);
        if (mTVMenuAdapter != null && !mTVMenuAdapter.hasSlaverView())
            mTVMenuAdapter.initializeSlaveView((FrameLayout) mTVMenuView2);
    }

    public void setSideBySide() {
        // TODO Auto-generated method stub
        if (mControllerViewLeft != null) {
            if (mControllerViewRight == null) {
                inflateRightView();
                mTVMenuAdapter.refocus();
            }
            PlayerControlsRelativeLayout plc = (PlayerControlsRelativeLayout) mControllerViewLeft
                    .findViewById(R.id.playerControllers);
            PlayerControlsRelativeLayout plc2 = (PlayerControlsRelativeLayout) mControllerViewRight
                    .findViewById(R.id.playerControllers);
            // right menu initialization

            if (plc != null && plc2 != null) {
                splitView = true;
                plc.setSideBySide(true, 1);
                plc2.setSideBySide(true, 2);
                if (mControlBar2 != null && mControlBar != null)
                    setVisibility(mControlBar2, mControlBar.getVisibility() == View.VISIBLE, true);
                if (mVolumeBar2 != null && mVolumeBar != null)
                    setVisibility(mVolumeBar2, mVolumeBar.getVisibility() == View.VISIBLE, true);
                if (mTVMenuView2 != null)
                    setVisibility(mTVMenuView2, isTVMenuDisplayed, true);
                if (mControllerViewRight != null)
                    mControllerViewRight.setVisibility(View.VISIBLE);

            }
        }

    }

    public void setTopBottom() {
        if (mControllerViewLeft != null) {
            if (mControllerViewRight == null) {
                inflateRightView();
                mTVMenuAdapter.refocus();
            }
            PlayerControlsRelativeLayout plc = (PlayerControlsRelativeLayout) mControllerViewLeft
                    .findViewById(R.id.playerControllers);
            PlayerControlsRelativeLayout plc2 = (PlayerControlsRelativeLayout) mControllerViewRight
                    .findViewById(R.id.playerControllers);
            if (plc != null && plc2 != null) {
                splitView = true;
                plc.setTopBottom(true, 1);
                plc2.setTopBottom(true, 2);
                if (mControlBar2 != null && mControlBar != null)
                    setVisibility(mControlBar2, mControlBar.getVisibility() == View.VISIBLE, true);
                if (mVolumeBar2 != null && mVolumeBar != null)
                    setVisibility(mVolumeBar2, mVolumeBar.getVisibility() == View.VISIBLE, true);
                if (mTVMenuView2 != null)
                    setVisibility(mTVMenuView2, isTVMenuDisplayed, true);
                if (mControllerViewRight != null)
                    mControllerViewRight.setVisibility(View.VISIBLE);

            }
        }
    }

    public void setNormalMode() {
        if (mControllerViewLeft != null && mControllerViewRight != null) {
            PlayerControlsRelativeLayout plc = (PlayerControlsRelativeLayout) mControllerViewLeft
                    .findViewById(R.id.playerControllers);
            PlayerControlsRelativeLayout plc2 = (PlayerControlsRelativeLayout) mControllerViewRight
                    .findViewById(R.id.playerControllers);
            if (plc != null && plc2 != null) {
                plc.setSideBySide(false, 1);
                plc2.setSideBySide(false, 2);
            }
            splitView = false;
            if (mControllerViewRight != null) {
                if (mControlBar2 != null)
                    mControlBar2.setVisibility(View.GONE);
                if (mVolumeBar2 != null)
                    mVolumeBar2.setVisibility(View.GONE);
                if (mTVMenuView2 != null)
                    mTVMenuView2.setVisibility(View.GONE);
                if (mControllerViewRight != null)
                    mControllerViewRight.setVisibility(View.GONE);
                mControllerViewRight = null;
                mControlBar2 = null;
                mVolumeBar2 = null;
                mTVMenuView2 = null;
                mTVMenuAdapter.removeSlaveViews();
                playerControllersContainer.removeView(mControllerViewRight);

            }
        }
    }

    public void setUIMode(int mode) {
        UIMode = mode;
        if (log.isDebugEnabled())
            log.debug("setUIMode, setting ui mode {}", mode);
        // TODO Auto-generated method stub
        if (mode == VideoEffect.SBS_MODE) {
            if (!mControlBarShowing)
                setSideBySide();
        } else if (mode == VideoEffect.TB_MODE) {
            if (!mControlBarShowing)
                setTopBottom();
        } else {
            setNormalMode();
        }
    }

    public void showTVMenu(boolean show) {
        if (show && mContext instanceof PlayerActivity) {
            ((PlayerActivity) mContext).refreshPlayModeIntroSummary();
        }
        if (mTVMenuView != null) {
            mTVMenuView.setVisibility(show ? View.VISIBLE : View.GONE);
            if (show && !isTVMenuDisplayed) {
                isTVMenuDisplayed = show;
                showControlBar(false);
                mTVMenuAdapter.focusStart();
            } else if (!show && isTVMenuDisplayed) {
                mTVMenuAdapter.hideAnimation();
            } else if (show && isTVMenuDisplayed) {
                mTVMenuAdapter.refocus();
            }
            if (mClock != null) {
                setVisibility(mClock, show && !splitView, true);
            }
        }
        if (mTVMenuView2 != null) {
            mTVMenuView2.setVisibility(show && splitView ? View.VISIBLE : View.GONE);
        }
        if (show) {
            mSeekKeyDirection = 0;
            hide();
        } else {
            // destroy dialogs
            dismissTVCardDialog(true);
        }
        isTVMenuDisplayed = show;
    }

    private boolean dismissTVCardDialog() {
        return dismissTVCardDialog(false);
    }

    /**
     * @param force close the card whatever its levels (the TV menu is going away);
     *              otherwise Back
     *              first lets a card with several levels go up one, and the card
     *              stays active.
     */
    private boolean dismissTVCardDialog(boolean force) {
        if (tvCardDialog == null || tvCardDialog.getVisibility() != View.VISIBLE)
            return false;
        log.info("Back navigation: active TV card dialog found");
        TVCardDialog dialog = tvCardDialog;
        tvCardDialog = null;
        if (force) {
            dialog.handleBackPressed();
        } else if (dialog.handleBack()) {
            tvCardDialog = dialog;
        }
        return true;
    }

    public boolean handleBackPressed() {
        if (LucentPlaybackQueueDrawer.isOpen(mControllerViewLeft)) {
            LucentPlaybackQueueDrawer.hide(mControllerViewLeft);
            return true;
        }
        if (LucentPlayerSettingsDrawer.isOpen(mControllerViewLeft)) {
            LucentPlayerSettingsDrawer.hide(mControllerViewLeft);
            return true;
        }
        log.info("Back navigation: TV menu displayed={}, card dialog active={}",
                isTVMenuDisplayed,
                tvCardDialog != null && tvCardDialog.getVisibility() == View.VISIBLE);
        if (dismissTVCardDialog())
            return true;
        if (isTVMenuDisplayed) {
            showTVMenu(false);
            return true;
        }
        return false;
    }

    public boolean isTVMenuDisplayed() {
        // TODO Auto-generated method stub
        return isTVMenuDisplayed;
    }

    public TVMenuAdapter getTVMenuAdapter() {
        return mTVMenuAdapter;
    }

    private SimpleDateFormat getDateFormat() {
        if (mDateFormat == null) {
            if (DateFormat.is24HourFormat(mContext)) {
                mDateFormat = new SimpleDateFormat("HH:mm", Locale.getDefault());
            } else {
                mDateFormat = new SimpleDateFormat("h:mm", Locale.getDefault());
            }
        }
        return mDateFormat;
    }

    public void updateClock() {
        if (mClock != null) {
            long now = System.currentTimeMillis();
            String currentClockText = getDateFormat().format(new Date(now));
            if (Player.sPlayer != null && (Player.sPlayer.isPlaying() || Player.sPlayer.isPaused())) {
                int duration = Player.sPlayer.getDuration();
                int position = Player.sPlayer.getCurrentPosition();
                float speed = PlayerService.sPlayerService != null ? PlayerService.sPlayerService.getAudioSpeed()
                        : 1.0f;
                if (speed <= 0f)
                    speed = 1.0f;

                if (duration > 0 && duration > position) {
                    long remainingMs = (long) ((duration - position) / speed);
                    String endClockText = getDateFormat().format(new Date(now + remainingMs));
                    mClock.setText(Clock.formatTimeWithArrow(currentClockText, endClockText));
                    return;
                }
            }
            mClock.setText(currentClockText);
        }
    }

    private View mUnlockInstructions;
    private View mUnlockInstructions2;
    private boolean mIsLocked;

    public void lock() {
        mIsLocked = true;
        // Hide central play icon when locked
        if (mCentralPlayIcon != null) {
            mCentralPlayIcon.setVisibility(View.GONE);
            if (mPlayPauseTouchZone != null)
                mPlayPauseTouchZone.setVisibility(View.INVISIBLE);
        }
        hide();
        showUnlockInstructions(true);
    }

    private void unlockScreen() {
        mIsLocked = false;
        if (mUnlockInstructions != null) {
            mUnlockInstructions.setVisibility(View.GONE);
        }
        if (mUnlockInstructions2 != null) {
            mUnlockInstructions2.setVisibility(View.GONE);
        }
        // Restore central play icon if video is paused
        updatePausePlay();
        show();
    }

    private void setupUnlockWidget(final View container) {
        if (container == null) return;
        final View track = container.findViewById(R.id.unlock_slider_track);
        final View thumb = container.findViewById(R.id.unlock_button);
        final TextView text = (TextView) container.findViewById(R.id.unlock_text);
        if (thumb != null) {
            thumb.setTranslationX(0);
        }
        if (text != null) {
            text.setAlpha(1.0f);
        }
        if (track == null || thumb == null) {
            if (thumb != null) {
                thumb.setOnLongClickListener(v -> {
                    unlockScreen();
                    return true;
                });
            }
            return;
        }

        View.OnTouchListener touchListener = new View.OnTouchListener() {
            private float mStartX;
            private boolean mIsDragging = false;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        mStartX = event.getRawX();
                        mIsDragging = true;
                        cancelFadeOut();
                        return true;

                    case MotionEvent.ACTION_MOVE:
                        if (!mIsDragging) return false;
                        float deltaX = event.getRawX() - mStartX;
                        if (deltaX < 0) deltaX = 0;
                        int maxSlide = track.getWidth() - thumb.getWidth() - track.getPaddingStart() - track.getPaddingEnd();
                        if (maxSlide <= 0) {
                            maxSlide = (int) (170 * container.getResources().getDisplayMetrics().density);
                        }
                        if (deltaX > maxSlide) deltaX = maxSlide;
                        thumb.setTranslationX(deltaX);
                        if (text != null) {
                            float progress = deltaX / (float) maxSlide;
                            text.setAlpha(Math.max(0f, 1f - progress * 1.5f));
                        }
                        if (deltaX >= maxSlide * 0.85f) {
                            mIsDragging = false;
                            unlockScreen();
                            return true;
                        }
                        return true;

                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        if (mIsDragging) {
                            mIsDragging = false;
                            float endDelta = event.getRawX() - mStartX;
                            int maxS = track.getWidth() - thumb.getWidth() - track.getPaddingStart() - track.getPaddingEnd();
                            if (maxS <= 0) {
                                maxS = (int) (170 * container.getResources().getDisplayMetrics().density);
                            }
                            if (endDelta >= maxS * 0.75f) {
                                unlockScreen();
                            } else {
                                if (endDelta < 15) {
                                    float bounceDist = 28 * container.getResources().getDisplayMetrics().density;
                                    thumb.animate().translationX(bounceDist).setDuration(130).withEndAction(() -> {
                                        thumb.animate().translationX(0).setDuration(130).start();
                                    }).start();
                                } else {
                                    thumb.animate().translationX(0).setDuration(200).start();
                                }
                                if (text != null) {
                                    text.animate().alpha(1.0f).setDuration(200).start();
                                }
                                sendFadeOut(SHOW_TIMEOUT);
                            }
                        }
                        return true;
                }
                return false;
            }
        };

        track.setOnTouchListener(touchListener);
        thumb.setOnTouchListener(touchListener);

        View.OnLongClickListener fallbackListener = v -> {
            unlockScreen();
            return true;
        };
        track.setOnLongClickListener(fallbackListener);
        thumb.setOnLongClickListener(fallbackListener);
    }

    public void showUnlockInstructions(boolean visible) {
        if (visible) {
            if (mUnlockInstructions != null) {
                mUnlockInstructions.setVisibility(View.VISIBLE);
                setupUnlockWidget(mUnlockInstructions);
                sendFadeOut(SHOW_TIMEOUT);
            }

            if (mUnlockInstructions2 != null) {
                mUnlockInstructions2.setVisibility(View.VISIBLE);
                setupUnlockWidget(mUnlockInstructions2);
            }
        } else {
            if (mUnlockInstructions != null)
                mUnlockInstructions.setVisibility(View.GONE);
            if (mUnlockInstructions2 != null)
                mUnlockInstructions2.setVisibility(View.GONE);
        }
    }

    public void setFullscreenWithCutoutButtonIcon(boolean isFullscreenWithCutout) {
        if (mFullscreenWithCutoutButton != null) {
            mFullscreenWithCutoutButton.setImageResource(isFullscreenWithCutout ? R.drawable.video_fullscreen_cutout_on
                    : mSurfaceController.mCutBothSidesX ? R.drawable.video_fullscreen_cutout_off_equal
                            : R.drawable.video_fullscreen_cutout_off);
            mFullscreenWithCutoutButton
                    .setVisibility((isTVMode || TVUtils.isTV(mContext) || !hasCutout()) ? View.GONE : View.VISIBLE);
        }
    }
}
