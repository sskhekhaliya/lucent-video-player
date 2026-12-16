package com.archos.mediacenter.video.browser;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.FragmentActivity;

import com.archos.filecorelibrary.FileEditor;
import com.archos.filecorelibrary.FileEditorFactory;
import com.archos.mediacenter.video.browser.download.LucentDownloadTask;
import com.archos.filecorelibrary.FileUtils;
import com.archos.mediacenter.video.R;
import com.archos.mediacenter.video.browser.BrowserByIndexedVideos.lists.ListDialog;
import com.archos.mediacenter.video.browser.adapters.mappers.VideoCursorMapper;
import com.archos.mediacenter.video.browser.adapters.object.Base;
import com.archos.mediacenter.video.browser.adapters.object.Collection;
import com.archos.mediacenter.video.browser.adapters.object.Episode;
import com.archos.mediacenter.video.browser.adapters.object.Movie;
import com.archos.mediacenter.video.browser.adapters.object.Tvshow;
import com.archos.mediacenter.video.browser.adapters.object.Video;
import com.archos.mediacenter.video.browser.download.LucentDownloadManager;
import com.archos.mediacenter.video.browser.loader.VideoLoader;
import com.archos.mediacenter.video.info.VideoInfoActivity;
import com.archos.mediacenter.video.info.VideoInfoPosterBackdropActivity;
import com.archos.mediacenter.video.player.PlayerActivity;
import com.archos.mediacenter.video.sync.FirebaseSyncManager;
import com.archos.mediacenter.video.utils.DbUtils;
import com.archos.mediacenter.video.utils.PlayUtils;
import com.archos.mediacenter.video.utils.ThemeManager;
import com.archos.mediacenter.video.picasso.ThumbnailRequestHandler;
import com.archos.mediaprovider.NetworkScanner;
import com.archos.mediaprovider.video.VideoStore;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.squareup.picasso.Picasso;

import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import java.util.ArrayList;
import java.util.List;

public class LucentItemActionDialog {

    public static void show(@NonNull Context context, @NonNull Object item, @Nullable Runnable onDataChanged) {
        show(context, item, false, onDataChanged);
    }

    public static void show(@NonNull Context context, @NonNull Object item, boolean isFromCurrentlyWatching,
            @Nullable Runnable onDataChanged) {
        if (!(context instanceof Activity) && context.getApplicationContext() == null) {
            return;
        }

        BottomSheetDialog dialog = new BottomSheetDialog(context, R.style.LucentBottomSheetDialogTheme);
        View root = LayoutInflater.from(context).inflate(R.layout.dialog_lucent_item_action, null);
        dialog.setContentView(root);

        boolean isDark = ThemeManager.getInstance(context).isBlackTheme();
        int bgColor = isDark ? 0xFF16181F : 0xFFFFFFFF;

        if (dialog.getWindow() != null) {
            Window window = dialog.getWindow();
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
            window.clearFlags(WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION);
            window.setStatusBarColor(Color.TRANSPARENT);
            window.setNavigationBarColor(bgColor);
            androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                window.setNavigationBarContrastEnforced(false);
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !isDark) {
                window.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
            }
        }

        dialog.setOnShowListener(d -> {
            View bottomSheet = dialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (bottomSheet != null) {
                android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
                bg.setColor(bgColor);
                float radius = 16 * root.getResources().getDisplayMetrics().density;
                bg.setCornerRadii(new float[] { radius, radius, radius, radius, 0, 0, 0, 0 });
                bottomSheet.setBackground(bg);
                bottomSheet.setFitsSystemWindows(false);
                bottomSheet.setPadding(0, 0, 0, 0);

                BottomSheetBehavior<View> behavior = BottomSheetBehavior.from(bottomSheet);
                behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
                behavior.setSkipCollapsed(true);
            }
            View container = dialog.findViewById(com.google.android.material.R.id.container);
            if (container != null) {
                container.setFitsSystemWindows(false);
                container.setPadding(0, 0, 0, 0);
                ViewCompat.setOnApplyWindowInsetsListener(container, (v, insets) -> insets);
            }
            View coordinator = dialog.findViewById(com.google.android.material.R.id.coordinator);
            if (coordinator != null) {
                coordinator.setFitsSystemWindows(false);
                coordinator.setPadding(0, 0, 0, 0);
                ViewCompat.setOnApplyWindowInsetsListener(coordinator, (v, insets) -> insets);
            }
        });

        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            int navBarHeight = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom;
            if (navBarHeight <= 0) {
                navBarHeight = insets.getInsets(WindowInsetsCompat.Type.systemBars()).bottom;
            }
            if (navBarHeight <= 0) {
                navBarHeight = (int) (32 * v.getResources().getDisplayMetrics().density);
            }
            int basePad = (int) (16 * v.getResources().getDisplayMetrics().density);
            v.setPadding(v.getPaddingLeft(), v.getPaddingTop(), v.getPaddingRight(), navBarHeight + basePad);
            return insets;
        });
        ViewCompat.requestApplyInsets(root);

        applyTheme(root, isDark);

        ImageView posterView = root.findViewById(R.id.action_poster);
        TextView titleView = root.findViewById(R.id.action_title);
        TextView subtitleView = root.findViewById(R.id.action_subtitle);
        View btnClose = root.findViewById(R.id.action_btn_close);

        btnClose.setOnClickListener(v -> dialog.dismiss());

        View rowPlay = root.findViewById(R.id.row_play);
        View rowSeeDetails = root.findViewById(R.id.row_see_details);
        View rowShare = root.findViewById(R.id.row_share);
        View rowDownload = root.findViewById(R.id.row_download);
        ImageView iconDownload = root.findViewById(R.id.icon_download);
        ImageView iconDownloadStop = root.findViewById(R.id.icon_download_stop);
        ProgressBar progressDownload = root.findViewById(R.id.progress_download);
        ProgressBar progressDownloadCircle = root.findViewById(R.id.progress_download_circle);
        TextView textDownload = root.findViewById(R.id.text_download);
        View rowFavorite = root.findViewById(R.id.row_favorite);
        TextView textFavorite = root.findViewById(R.id.text_favorite);
        ImageView iconFavorite = root.findViewById(R.id.icon_favorite);
        View rowThumbnail = root.findViewById(R.id.row_thumbnail);
        View rowRescan = root.findViewById(R.id.row_rescan);
        View rowAddToWatching = root.findViewById(R.id.row_add_to_watching);
        View rowMarkWatched = root.findViewById(R.id.row_mark_watched);
        TextView textMarkWatched = root.findViewById(R.id.text_mark_watched);
        ImageView iconMarkWatched = root.findViewById(R.id.icon_mark_watched);
        View rowMarkUnwatched = root.findViewById(R.id.row_mark_unwatched);
        TextView textMarkUnwatched = root.findViewById(R.id.text_mark_unwatched);
        if (rowMarkUnwatched != null) {
            rowMarkUnwatched.setVisibility(View.GONE);
        }
        View rowPlaylist = root.findViewById(R.id.row_playlist);
        View rowCollection = root.findViewById(R.id.row_collection);
        View rowDelete = root.findViewById(R.id.row_delete);
        TextView textDelete = root.findViewById(R.id.text_delete);

        if (item instanceof Video video) {
            if (rowRescan != null) {
                rowRescan.setVisibility(View.VISIBLE);
                rowRescan.setOnClickListener(v -> {
                    dialog.dismiss();
                    runRescanAction(context, () -> {
                        android.net.Uri uri = video.getFileUri();
                        if (uri != null) {
                            com.archos.mediaprovider.video.VideoStore.requestIndexing(uri,
                                    context.getApplicationContext(), true);
                            return FirebaseSyncManager.getInstance(context.getApplicationContext())
                                    .rescrapeSingleVideo(uri, video.getId());
                        }
                        return false;
                    }, onDataChanged);
                });
            }
            setupForVideo(context, dialog, video, isFromCurrentlyWatching, posterView, titleView, subtitleView,
                    rowPlay, rowSeeDetails, rowShare, rowDownload, iconDownload, iconDownloadStop, progressDownload,
                    progressDownloadCircle, textDownload,
                    rowFavorite, textFavorite, iconFavorite,
                    rowThumbnail, rowAddToWatching, rowMarkWatched, textMarkWatched, iconMarkWatched,
                    rowMarkUnwatched, textMarkUnwatched,
                    rowPlaylist, rowCollection, rowDelete, textDelete, onDataChanged);
        } else if (item instanceof Tvshow tvshow) {
            if (rowRescan != null) {
                rowRescan.setVisibility(View.VISIBLE);
                rowRescan.setOnClickListener(v -> {
                    dialog.dismiss();
                    runRescanAction(context, () -> FirebaseSyncManager.getInstance(context.getApplicationContext())
                            .rescrapeShow(tvshow.getTvshowId(), tvshow.getOnlineId()) > 0, onDataChanged);
                });
            }
            setupForTvshow(context, dialog, tvshow, isFromCurrentlyWatching, posterView, titleView, subtitleView,
                    rowPlay, rowSeeDetails, rowShare, rowDownload, iconDownload, iconDownloadStop, progressDownload,
                    progressDownloadCircle, textDownload,
                    rowFavorite, textFavorite, iconFavorite,
                    rowThumbnail, rowAddToWatching, rowMarkWatched, textMarkWatched, iconMarkWatched,
                    rowMarkUnwatched, textMarkUnwatched,
                    rowPlaylist, rowCollection, rowDelete, textDelete, onDataChanged);
        } else if (item instanceof Collection collection) {
            if (rowRescan != null) {
                rowRescan.setVisibility(View.GONE);
            }
            setupForCollection(context, dialog, collection, isFromCurrentlyWatching, posterView, titleView,
                    subtitleView,
                    rowPlay, rowSeeDetails, rowShare, rowDownload, iconDownload, iconDownloadStop, progressDownload,
                    progressDownloadCircle, textDownload,
                    rowFavorite, textFavorite, iconFavorite,
                    rowThumbnail, rowAddToWatching, rowMarkWatched, textMarkWatched, iconMarkWatched,
                    rowMarkUnwatched, textMarkUnwatched,
                    rowPlaylist, rowCollection, rowDelete, textDelete, onDataChanged);
        }

        LucentDownloadManager.DownloadListener liveDownloadListener = new LucentDownloadManager.DownloadListener() {
            @Override
            public void onDownloadProgress(LucentDownloadTask task) {
                if (!dialog.isShowing())
                    return;
                boolean matches = false;
                if (item instanceof Video v && v.getId() == task.videoId)
                    matches = true;
                else if (item instanceof Tvshow s && s.getName() != null
                        && s.getName().equalsIgnoreCase(task.groupTitle))
                    matches = true;
                else if (item instanceof Collection c && c.getName() != null
                        && c.getName().equalsIgnoreCase(task.groupTitle))
                    matches = true;
                if (matches) {
                    if (progressDownloadCircle != null) {
                        progressDownloadCircle.setProgress(Math.max(1, task.progressPercent));
                    }
                    if (textDownload != null) {
                        textDownload.setText("Downloading (" + task.progressPercent + "%)...");
                    }
                }
            }

            @Override
            public void onDownloadStatusChanged(LucentDownloadTask task) {
            }

            @Override
            public void onDownloadCompleted(LucentDownloadTask task) {
            }

            @Override
            public void onDownloadFailed(LucentDownloadTask task, String error) {
            }
        };
        LucentDownloadManager.getInstance().addListener(liveDownloadListener);
        dialog.setOnDismissListener(d -> LucentDownloadManager.getInstance().removeListener(liveDownloadListener));

        dialog.show();
    }

    private static void setupForVideo(Context context, BottomSheetDialog dialog, Video video,
            boolean isFromCurrentlyWatching,
            ImageView posterView, TextView titleView, TextView subtitleView,
            View rowPlay, View rowSeeDetails, View rowShare, View rowDownload, ImageView iconDownload,
            ImageView iconDownloadStop, ProgressBar progressDownload,
            ProgressBar progressDownloadCircle, TextView textDownload,
            View rowFavorite, TextView textFavorite, ImageView iconFavorite,
            View rowThumbnail, View rowAddToWatching,
            View rowMarkWatched, TextView textMarkWatched, ImageView iconMarkWatched,
            View rowMarkUnwatched, TextView textMarkUnwatched,
            View rowPlaylist, View rowCollection, View rowDelete, TextView textDelete,
            Runnable onDataChanged) {
        String name = video.getName();
        titleView.setText(name != null ? name : "Video");

        if (video instanceof Episode ep) {
            String epStr = "S" + ep.getSeasonNumber() + ":E" + ep.getEpisodeNumber();
            if (ep.getEpisodeName() != null && !ep.getEpisodeName().isEmpty()) {
                epStr += " • " + ep.getEpisodeName();
            }
            subtitleView.setText(epStr);
        } else if (video instanceof Movie m) {
            int year = m.getYear();
            String sub = year > 0 ? ("Movie • " + year) : "Movie";
            if (m.getRating() > 0) {
                sub += " • ★ " + String.format(java.util.Locale.US, "%.1f", m.getRating());
            }
            subtitleView.setText(sub);
        } else {
            subtitleView.setText("Video");
        }

        Uri posterUri = video.getPosterUri();
        if (posterUri == null && video.getId() >= 0) {
            posterUri = ThumbnailRequestHandler.buildUri(video.getId());
        }
        if (posterUri != null) {
            Picasso.get().load(posterUri).placeholder(R.drawable.filetype_new_video)
                    .error(R.drawable.filetype_new_video).into(posterView);
        } else {
            posterView.setImageResource(R.drawable.filetype_new_video);
        }

        // 1. Play
        rowPlay.setOnClickListener(v -> {
            dialog.dismiss();
            PlayUtils.startVideo(context, video, video.getResumeMs(), false, -1, null, -1);
        });

        // 1b. See Details
        if (rowSeeDetails != null) {
            rowSeeDetails.setVisibility(View.VISIBLE);
            rowSeeDetails.setOnClickListener(v -> {
                dialog.dismiss();
                VideoInfoActivity.startInstance(context, video, video.getFileUri(), video.getId());
            });
        }

        // 2. Share
        rowShare.setOnClickListener(v -> {
            dialog.dismiss();
            Toast.makeText(context, "Sharing will be supported in an upcoming update", Toast.LENGTH_SHORT).show();
        });

        // 3. Download (YouTube style progress)
        int iconThemeColor = ThemeManager.getInstance(context).isBlackTheme() ? 0xFFFFFFFF : 0xFF2D3139;
        boolean isDownloaded = LucentDownloadManager.getInstance().isDownloaded(context, video);
        boolean isDownloading = LucentDownloadManager.getInstance().isDownloading(video.getId());

        if (isDownloaded) {
            iconDownload.setImageResource(R.drawable.ic_download_complete);
            iconDownload.setColorFilter(Color.parseColor("#3EA6FF"));
            if (iconDownloadStop != null)
                iconDownloadStop.setVisibility(View.GONE);
            if (progressDownloadCircle != null)
                progressDownloadCircle.setVisibility(View.GONE);
            iconDownload.setVisibility(View.VISIBLE);
            textDownload.setText("Downloaded");
        } else if (isDownloading) {
            int prog = LucentDownloadManager.getInstance().getDownloadProgress(video.getId());
            iconDownload.setVisibility(View.GONE);
            if (progressDownloadCircle != null) {
                progressDownloadCircle.setVisibility(View.VISIBLE);
                progressDownloadCircle.setProgress(Math.max(1, prog));
            }
            if (iconDownloadStop != null) {
                iconDownloadStop.setVisibility(View.VISIBLE);
            }
            textDownload.setText("Downloading (" + prog + "%)...");
        } else {
            iconDownload.setImageResource(R.drawable.ic_youtube_download);
            iconDownload.setColorFilter(iconThemeColor);
            if (iconDownloadStop != null)
                iconDownloadStop.setVisibility(View.GONE);
            if (progressDownloadCircle != null)
                progressDownloadCircle.setVisibility(View.GONE);
            iconDownload.setVisibility(View.VISIBLE);
            textDownload.setText("Download");
        }

        rowDownload.setOnClickListener(v -> {
            if (isDownloaded) {
                Toast.makeText(context, "Already downloaded for offline viewing", Toast.LENGTH_SHORT).show();
                dialog.dismiss();
                return;
            }
            if (isDownloading) {
                LucentDownloadManager.getInstance().cancelDownload(context, video.getId());
                Toast.makeText(context, "Download cancelled", Toast.LENGTH_SHORT).show();
                dialog.dismiss();
                return;
            }
            if (video.getFileUri() != null) {
                if (iconDownload != null)
                    iconDownload.setVisibility(View.GONE);
                if (progressDownloadCircle != null) {
                    progressDownloadCircle.setVisibility(View.VISIBLE);
                    progressDownloadCircle.setProgress(5);
                }
                if (iconDownloadStop != null) {
                    iconDownloadStop.setVisibility(View.VISIBLE);
                }
                textDownload.setText("Downloading...");
                LucentDownloadManager.getInstance().downloadVideo(context, video);
                Toast.makeText(context, "Download started", Toast.LENGTH_SHORT).show();
                new Handler(Looper.getMainLooper()).postDelayed(() -> dialog.dismiss(), 600);
            } else {
                Toast.makeText(context, "Cannot locate file to download", Toast.LENGTH_SHORT).show();
            }
        });

        // 3b. Favorite (Outline when unstarred, solid filled when starred)
        boolean isFav = LucentFavoritesManager.getInstance().isFavorite(context, video);
        textFavorite.setText(isFav ? "Remove from Favorites" : "Add to Favorites");
        if (isFav) {
            iconFavorite.setImageResource(R.drawable.ic_star_filled);
            iconFavorite.setColorFilter(Color.parseColor("#F59E0B"));
        } else {
            iconFavorite.setImageResource(R.drawable.ic_star_outline);
            iconFavorite.setColorFilter(ThemeManager.getInstance(context).isBlackTheme() ? 0xFFFFFFFF : 0xFF2D3139);
        }
        rowFavorite.setOnClickListener(v -> {
            boolean nowFav = LucentFavoritesManager.getInstance().toggleFavorite(context, video);
            if (nowFav) {
                iconFavorite.setImageResource(R.drawable.ic_star_filled);
                iconFavorite.setColorFilter(Color.parseColor("#F59E0B"));
                textFavorite.setText("Remove from Favorites");
            } else {
                iconFavorite.setImageResource(R.drawable.ic_star_outline);
                iconFavorite.setColorFilter(ThemeManager.getInstance(context).isBlackTheme() ? 0xFFFFFFFF : 0xFF2D3139);
                textFavorite.setText("Add to Favorites");
            }
            Toast.makeText(context, nowFav ? "Added to Favorites" : "Removed from Favorites", Toast.LENGTH_SHORT)
                    .show();
            dialog.dismiss();
            if (onDataChanged != null) {
                onDataChanged.run();
            }
        });

        // 4. Change Thumbnail
        if (isFromCurrentlyWatching) {
            rowThumbnail.setVisibility(View.GONE);
        } else {
            rowThumbnail.setVisibility(View.VISIBLE);
            rowThumbnail.setOnClickListener(v -> {
                dialog.dismiss();
                Intent intent = new Intent(context, VideoInfoPosterBackdropActivity.class);
                intent.putExtra(VideoInfoPosterBackdropActivity.EXTRA_VIDEO, video);
                intent.putExtra(VideoInfoPosterBackdropActivity.EXTRA_CHOOSE_BACKDROP, false);
                context.startActivity(intent);
            });
        }

        // 5. Watching: "Remove from Watching" vs "Add to Watching"
        boolean isCurrentlyWatching = isFromCurrentlyWatching;
        if (!isCurrentlyWatching) {
            try {
                isCurrentlyWatching = FirebaseSyncManager.getInstance(context).isCurrentlyWatching(video);
            } catch (Throwable ignored) {
            }
        }
        TextView textAddToWatching = dialog.findViewById(R.id.text_add_to_watching);
        if (isCurrentlyWatching) {
            rowAddToWatching.setVisibility(View.VISIBLE);
            if (textAddToWatching != null) {
                textAddToWatching.setText("Remove from Watching");
            }
            rowAddToWatching.setOnClickListener(v -> {
                dialog.dismiss();
                try {
                    FirebaseSyncManager fsm = FirebaseSyncManager.getInstance(context);
                    ContentValues cv = new ContentValues();
                    cv.put(VideoStore.Video.VideoColumns.ARCHOS_HIDDEN_BY_USER, 1);
                    cv.put(VideoStore.Video.VideoColumns.BOOKMARK, -1);
                    context.getContentResolver().update(VideoStore.Video.Media.EXTERNAL_CONTENT_URI, cv,
                            VideoStore.Video.VideoColumns._ID + "=?", new String[] { Long.toString(video.getId()) });
                    if (video.getFileUri() != null) {
                        fsm.pushWatchProgress(
                                video.getFileUri(), 0, video.getDurationMs(),
                                System.currentTimeMillis() / 1000L, 1);
                    }
                    fsm.deleteFromCurrentlyWatching(video);
                } catch (Throwable ignored) {
                }
                Toast.makeText(context, "Removed from Watching", Toast.LENGTH_SHORT).show();
                if (onDataChanged != null)
                    onDataChanged.run();
            });
        } else {
            rowAddToWatching.setVisibility(View.VISIBLE);
            if (textAddToWatching != null) {
                textAddToWatching.setText("Add to Watching");
            }
            rowAddToWatching.setOnClickListener(v -> {
                dialog.dismiss();
                ContentValues cv = new ContentValues();
                cv.put(VideoStore.Video.VideoColumns.BOOKMARK, 1000);
                cv.put(VideoStore.Video.VideoColumns.ARCHOS_LAST_TIME_PLAYED, System.currentTimeMillis() / 1000L);
                cv.put(VideoStore.Video.VideoColumns.ARCHOS_TRAKT_SEEN, 0);
                cv.put(VideoStore.Video.VideoColumns.ARCHOS_HIDDEN_BY_USER, 0);
                context.getContentResolver().update(VideoStore.Video.Media.EXTERNAL_CONTENT_URI, cv,
                        VideoStore.Video.VideoColumns._ID + "=?", new String[] { Long.toString(video.getId()) });
                video.setResumeMs(1000);
                try {
                    if (video.getFileUri() != null) {
                        FirebaseSyncManager.getInstance(context).pushWatchProgress(video.getFileUri(),
                                1000, video.getDurationMs(), System.currentTimeMillis() / 1000L);
                    }
                } catch (Throwable ignored) {
                }
                Toast.makeText(context, "Added to Currently Watching", Toast.LENGTH_SHORT).show();
                if (onDataChanged != null)
                    onDataChanged.run();
            });
        }

        // 7. Marked as Watched / Unwatched
        boolean isWatched = (video.isWatched() || video.getResumeMs() == PlayerActivity.LAST_POSITION_END);
        textMarkWatched.setText(isWatched ? "Mark as Unwatched" : "Mark as Watched");
        rowMarkWatched.setOnClickListener(v -> {
            dialog.dismiss();
            if (isWatched) {
                DbUtils.markAsNotRead(context, video);
                Toast.makeText(context, "Marked as unwatched", Toast.LENGTH_SHORT).show();
            } else {
                DbUtils.markAsRead(context, video);
                try {
                    FirebaseSyncManager.getInstance(context).deleteFromCurrentlyWatching(video);
                } catch (Throwable ignored) {
                }
                Toast.makeText(context, "Marked as watched", Toast.LENGTH_SHORT).show();
            }
            if (onDataChanged != null)
                onDataChanged.run();
        });

        // 8. Playlist
        rowPlaylist.setOnClickListener(v -> {
            dialog.dismiss();
            if (context instanceof FragmentActivity fa) {
                Bundle args = new Bundle();
                args.putSerializable(ListDialog.EXTRA_VIDEO, video);
                ListDialog ld = new ListDialog();
                ld.setArguments(args);
                ld.show(fa.getSupportFragmentManager(), "ListDialog");
            }
        });

        // 9. Collection
        rowCollection.setOnClickListener(v -> {
            dialog.dismiss();
            long collId = -1;
            String collName = null;
            Cursor c = context.getContentResolver().query(VideoStore.Video.Media.EXTERNAL_CONTENT_URI,
                    new String[] { VideoStore.Video.VideoColumns.SCRAPER_C_ID,
                            VideoStore.Video.VideoColumns.SCRAPER_C_NAME },
                    VideoStore.Video.VideoColumns._ID + "=?", new String[] { Long.toString(video.getId()) }, null);
            if (c != null) {
                try {
                    if (c.moveToFirst()) {
                        collId = !c.isNull(0) ? c.getLong(0) : -1L;
                        collName = !c.isNull(1) ? c.getString(1) : null;
                    }
                } finally {
                    c.close();
                }
            }
            if (collId > 0) {
                VideoInfoActivity.startInstanceForCollection(context, collId, collName, null, null);
            } else {
                Toast.makeText(context, "No movie collection associated with this title", Toast.LENGTH_SHORT).show();
            }
        });

        // 10. Delete
        textDelete.setText("Delete");
        rowDelete.setOnClickListener(v -> {
            dialog.dismiss();
            confirmAndDeleteSingleVideo(context, video, onDataChanged);
        });
    }

    private static void setupForTvshow(Context context, BottomSheetDialog dialog, Tvshow tvshow,
            boolean isFromCurrentlyWatching,
            ImageView posterView, TextView titleView, TextView subtitleView,
            View rowPlay, View rowSeeDetails, View rowShare, View rowDownload, ImageView iconDownload,
            ImageView iconDownloadStop, ProgressBar progressDownload,
            ProgressBar progressDownloadCircle, TextView textDownload,
            View rowFavorite, TextView textFavorite, ImageView iconFavorite,
            View rowThumbnail, View rowAddToWatching,
            View rowMarkWatched, TextView textMarkWatched, ImageView iconMarkWatched,
            View rowMarkUnwatched, TextView textMarkUnwatched,
            View rowPlaylist, View rowCollection, View rowDelete, TextView textDelete,
            Runnable onDataChanged) {
        titleView.setText(tvshow.getName() != null ? tvshow.getName() : "TV Series");
        subtitleView.setText(tvshow.getSubtitleWithRating() != null ? tvshow.getSubtitleWithRating() : "TV Series");

        Uri posterUri = tvshow.getPosterUri();
        if (posterUri == null && tvshow.getTvshowId() >= 0) {
            posterUri = ThumbnailRequestHandler.buildUri(tvshow.getTvshowId());
        }
        if (posterUri != null) {
            Picasso.get().load(posterUri).placeholder(R.drawable.filetype_new_video)
                    .error(R.drawable.filetype_new_video).into(posterView);
        } else {
            posterView.setImageResource(R.drawable.filetype_new_video);
        }

        // 1. Play (play first unwatched or first episode)
        rowPlay.setOnClickListener(v -> {
            dialog.dismiss();
            Video firstEp = getFirstEpisodeForShow(context, tvshow.getTvshowId());
            if (firstEp != null) {
                PlayUtils.startVideo(context, firstEp, firstEp.getResumeMs(), false, -1, null, -1);
            } else {
                Toast.makeText(context, "No episodes available to play", Toast.LENGTH_SHORT).show();
            }
        });

        // 1b. See Details
        if (rowSeeDetails != null) {
            rowSeeDetails.setVisibility(View.VISIBLE);
            rowSeeDetails.setOnClickListener(v -> {
                dialog.dismiss();
                Video firstEp = getFirstEpisodeForShow(context, tvshow.getTvshowId());
                if (firstEp != null) {
                    VideoInfoActivity.startInstance(context, firstEp, firstEp.getFileUri(), firstEp.getId());
                } else {
                    Toast.makeText(context, "No episodes available for this show", Toast.LENGTH_SHORT).show();
                }
            });
        }

        // 2. Share
        rowShare.setOnClickListener(v -> {
            dialog.dismiss();
            Toast.makeText(context, "Sharing will be supported in an upcoming update", Toast.LENGTH_SHORT).show();
        });

        // 3. Download (download complete series with YouTube progress)
        int iconThemeColor = ThemeManager.getInstance(context).isBlackTheme() ? 0xFFFFFFFF : 0xFF2D3139;
        boolean isShowDownloaded = LucentDownloadManager.getInstance().isDownloaded(tvshow);
        boolean isShowDownloading = LucentDownloadManager.getInstance().isDownloadingShow(tvshow.getName());

        if (isShowDownloaded) {
            iconDownload.setImageResource(R.drawable.ic_download_complete);
            iconDownload.setColorFilter(Color.parseColor("#3EA6FF"));
            if (iconDownloadStop != null)
                iconDownloadStop.setVisibility(View.GONE);
            if (progressDownloadCircle != null)
                progressDownloadCircle.setVisibility(View.GONE);
            iconDownload.setVisibility(View.VISIBLE);
            textDownload.setText("Series Downloaded");
        } else if (isShowDownloading) {
            int prog = LucentDownloadManager.getInstance().getShowProgress(tvshow.getName());
            iconDownload.setVisibility(View.GONE);
            if (progressDownloadCircle != null) {
                progressDownloadCircle.setVisibility(View.VISIBLE);
                progressDownloadCircle.setProgress(Math.max(1, prog));
            }
            if (iconDownloadStop != null) {
                iconDownloadStop.setVisibility(View.VISIBLE);
            }
            textDownload.setText("Downloading Series (" + prog + "%)...");
        } else {
            iconDownload.setImageResource(R.drawable.ic_youtube_download);
            iconDownload.setColorFilter(iconThemeColor);
            if (iconDownloadStop != null)
                iconDownloadStop.setVisibility(View.GONE);
            if (progressDownloadCircle != null)
                progressDownloadCircle.setVisibility(View.GONE);
            iconDownload.setVisibility(View.VISIBLE);
            textDownload.setText("Download Series");
        }

        rowDownload.setOnClickListener(v -> {
            if (isShowDownloaded) {
                Toast.makeText(context, "Series already downloaded", Toast.LENGTH_SHORT).show();
                dialog.dismiss();
                return;
            }
            if (isShowDownloading) {
                LucentDownloadManager.getInstance().cancelShow(context, tvshow.getName());
                Toast.makeText(context, "Download cancelled", Toast.LENGTH_SHORT).show();
                dialog.dismiss();
                return;
            }
            if (iconDownload != null)
                iconDownload.setVisibility(View.GONE);
            if (progressDownloadCircle != null) {
                progressDownloadCircle.setVisibility(View.VISIBLE);
                progressDownloadCircle.setProgress(5);
            }
            if (iconDownloadStop != null) {
                iconDownloadStop.setVisibility(View.VISIBLE);
            }
            textDownload.setText("Downloading Series...");
            LucentDownloadManager.getInstance().downloadTvshow(context, tvshow);
            Toast.makeText(context, "Download started", Toast.LENGTH_SHORT).show();
            new Handler(Looper.getMainLooper()).postDelayed(() -> dialog.dismiss(), 600);
        });

        // 3b. Favorite (Outline when unstarred, solid filled when starred)
        boolean isFav = LucentFavoritesManager.getInstance().isFavorite(context, tvshow);
        textFavorite.setText(isFav ? "Remove from Favorites" : "Add to Favorites");
        if (isFav) {
            iconFavorite.setImageResource(R.drawable.ic_star_filled);
            iconFavorite.setColorFilter(Color.parseColor("#F59E0B"));
        } else {
            iconFavorite.setImageResource(R.drawable.ic_star_outline);
            iconFavorite.setColorFilter(ThemeManager.getInstance(context).isBlackTheme() ? 0xFFFFFFFF : 0xFF2D3139);
        }
        rowFavorite.setOnClickListener(v -> {
            boolean nowFav = LucentFavoritesManager.getInstance().toggleFavorite(context, tvshow);
            if (nowFav) {
                iconFavorite.setImageResource(R.drawable.ic_star_filled);
                iconFavorite.setColorFilter(Color.parseColor("#F59E0B"));
                textFavorite.setText("Remove from Favorites");
            } else {
                iconFavorite.setImageResource(R.drawable.ic_star_outline);
                iconFavorite.setColorFilter(ThemeManager.getInstance(context).isBlackTheme() ? 0xFFFFFFFF : 0xFF2D3139);
                textFavorite.setText("Add to Favorites");
            }
            Toast.makeText(context, nowFav ? "Added to Favorites" : "Removed from Favorites", Toast.LENGTH_SHORT)
                    .show();
            dialog.dismiss();
            if (onDataChanged != null) {
                onDataChanged.run();
            }
        });

        // 4. Change Thumbnail
        if (isFromCurrentlyWatching) {
            rowThumbnail.setVisibility(View.GONE);
        } else {
            rowThumbnail.setVisibility(View.VISIBLE);
            rowThumbnail.setOnClickListener(v -> {
                dialog.dismiss();
                Intent intent = new Intent(context, VideoInfoPosterBackdropActivity.class);
                intent.putExtra(VideoInfoPosterBackdropActivity.EXTRA_VIDEO, tvshow);
                intent.putExtra(VideoInfoPosterBackdropActivity.EXTRA_CHOOSE_BACKDROP, false);
                context.startActivity(intent);
            });
        }

        // Add / Remove from Watching
        boolean isCurrentlyWatching = isFromCurrentlyWatching;
        if (!isCurrentlyWatching) {
            try {
                isCurrentlyWatching = FirebaseSyncManager.getInstance(context).isCurrentlyWatching(tvshow);
            } catch (Throwable ignored) {
            }
        }

        rowAddToWatching.setVisibility(View.VISIBLE);
        TextView textAddToWatching = dialog.findViewById(R.id.text_add_to_watching);
        if (isCurrentlyWatching) {
            if (textAddToWatching != null) {
                textAddToWatching.setText("Remove from Watching");
            }
            rowAddToWatching.setOnClickListener(v -> {
                dialog.dismiss();
                try {
                    FirebaseSyncManager fsm = FirebaseSyncManager.getInstance(context);
                    if (tvshow.getOnlineId() > 0) {
                        fsm.deleteFromCurrentlyWatching("show_" + tvshow.getOnlineId());
                    }
                    if (tvshow.getTvshowId() > 0) {
                        ContentValues cv = new ContentValues();
                        cv.put(VideoStore.Video.VideoColumns.ARCHOS_HIDDEN_BY_USER, 1);
                        cv.put(VideoStore.Video.VideoColumns.BOOKMARK, -1);
                        context.getContentResolver().update(VideoStore.Video.Media.EXTERNAL_CONTENT_URI, cv,
                                "_id IN (SELECT video_id FROM episode e JOIN show s ON e.show_episode=s._id WHERE s._id=?)",
                                new String[] { String.valueOf(tvshow.getTvshowId()) });
                    }
                } catch (Throwable ignored) {
                }
                Toast.makeText(context, "Removed from Watching", Toast.LENGTH_SHORT).show();
                if (onDataChanged != null)
                    onDataChanged.run();
            });
        } else {
            if (textAddToWatching != null) {
                textAddToWatching.setText("Add to Watching");
            }
            rowAddToWatching.setOnClickListener(v -> {
                dialog.dismiss();
                try {
                    FirebaseSyncManager.getInstance(context).addToCurrentlyWatching(tvshow);
                } catch (Throwable ignored) {
                }
                Toast.makeText(context, "Added to Currently Watching", Toast.LENGTH_SHORT).show();
                if (onDataChanged != null)
                    onDataChanged.run();
            });
        }

        // 6. Mark All as Watched & Mark All as Unwatched (always show both for series)
        textMarkWatched.setText("Mark All as Watched");
        rowMarkWatched.setOnClickListener(v -> {
            dialog.dismiss();
            DbUtils.markAsRead(context, tvshow);
            Toast.makeText(context, "Series marked as watched", Toast.LENGTH_SHORT).show();
            if (onDataChanged != null)
                onDataChanged.run();
        });
        if (rowMarkUnwatched != null) {
            rowMarkUnwatched.setVisibility(View.VISIBLE);
            if (textMarkUnwatched != null) {
                textMarkUnwatched.setText("Mark All as Unwatched");
            }
            rowMarkUnwatched.setOnClickListener(v -> {
                dialog.dismiss();
                DbUtils.markAsNotRead(context, tvshow);
                Toast.makeText(context, "Series marked as unwatched", Toast.LENGTH_SHORT).show();
                if (onDataChanged != null)
                    onDataChanged.run();
            });
        }

        // 7. Playlist (add first episode / show to playlist)
        rowPlaylist.setOnClickListener(v -> {
            dialog.dismiss();
            Video firstEp = getFirstEpisodeForShow(context, tvshow.getTvshowId());
            if (firstEp != null && context instanceof FragmentActivity fa) {
                Bundle args = new Bundle();
                args.putSerializable(ListDialog.EXTRA_VIDEO, firstEp);
                ListDialog ld = new ListDialog();
                ld.setArguments(args);
                ld.show(fa.getSupportFragmentManager(), "ListDialog");
            } else {
                Toast.makeText(context, "No episodes available for playlist", Toast.LENGTH_SHORT).show();
            }
        });

        // 8. Collection / Series details
        rowCollection.setOnClickListener(v -> {
            dialog.dismiss();
            Video firstEp = getFirstEpisodeForShow(context, tvshow.getTvshowId());
            if (firstEp != null) {
                VideoInfoActivity.startInstance(context, firstEp, firstEp.getFileUri(), firstEp.getId());
            } else {
                Toast.makeText(context, "No episodes available for this show", Toast.LENGTH_SHORT).show();
            }
        });

        // 9. Delete (delete all episodes of series from server with permission check)
        textDelete.setText("Delete Series");
        rowDelete.setOnClickListener(v -> {
            dialog.dismiss();
            confirmAndDeleteSeries(context, tvshow, onDataChanged);
        });
    }

    private static void setupForCollection(Context context, BottomSheetDialog dialog, Collection collection,
            boolean isFromCurrentlyWatching,
            ImageView posterView, TextView titleView, TextView subtitleView,
            View rowPlay, View rowSeeDetails, View rowShare, View rowDownload, ImageView iconDownload,
            ImageView iconDownloadStop, ProgressBar progressDownload,
            ProgressBar progressDownloadCircle, TextView textDownload,
            View rowFavorite, TextView textFavorite, ImageView iconFavorite,
            View rowThumbnail, View rowAddToWatching,
            View rowMarkWatched, TextView textMarkWatched, ImageView iconMarkWatched,
            View rowMarkUnwatched, TextView textMarkUnwatched,
            View rowPlaylist, View rowCollection, View rowDelete, TextView textDelete,
            Runnable onDataChanged) {
        titleView.setText(collection.getName() != null ? collection.getName() : "Collection");
        int count = collection.getMovieCollectionCount() > 0 ? collection.getMovieCollectionCount()
                : collection.getCollectionCount();
        subtitleView.setText(count > 1 ? (count + " Movies") : "Movie Collection");

        Uri posterUri = collection.getPosterUri();
        if (posterUri == null)
            posterUri = collection.getBackdropUri();
        if (posterUri != null) {
            Picasso.get().load(posterUri).placeholder(R.drawable.filetype_new_video)
                    .error(R.drawable.filetype_new_video).into(posterView);
        } else {
            posterView.setImageResource(R.drawable.filetype_new_video);
        }

        // 1. Play (play first unwatched or first movie)
        rowPlay.setOnClickListener(v -> {
            dialog.dismiss();
            Video firstMovie = getFirstMovieForCollection(context, collection.getCollectionId());
            if (firstMovie != null) {
                PlayUtils.startVideo(context, firstMovie, firstMovie.getResumeMs(), false, -1, null, -1);
            } else {
                Toast.makeText(context, "No movies available to play", Toast.LENGTH_SHORT).show();
            }
        });

        // 1b. See Details
        if (rowSeeDetails != null) {
            rowSeeDetails.setVisibility(View.VISIBLE);
            rowSeeDetails.setOnClickListener(v -> {
                dialog.dismiss();
                VideoInfoActivity.startInstanceForCollection(context, collection.getCollectionId(),
                        collection.getName());
            });
        }

        // 2. Share
        rowShare.setOnClickListener(v -> {
            dialog.dismiss();
            Toast.makeText(context, "Sharing will be supported in an upcoming update", Toast.LENGTH_SHORT).show();
        });

        // 3. Download (download complete collection with YouTube progress)
        int iconThemeColor = ThemeManager.getInstance(context).isBlackTheme() ? 0xFFFFFFFF : 0xFF2D3139;
        boolean isCollDownloaded = LucentDownloadManager.getInstance().isDownloaded(collection);
        boolean isCollDownloading = LucentDownloadManager.getInstance().isDownloadingCollection(collection.getName());

        if (isCollDownloaded) {
            iconDownload.setImageResource(R.drawable.ic_download_complete);
            iconDownload.setColorFilter(Color.parseColor("#3EA6FF"));
            if (iconDownloadStop != null)
                iconDownloadStop.setVisibility(View.GONE);
            if (progressDownloadCircle != null)
                progressDownloadCircle.setVisibility(View.GONE);
            iconDownload.setVisibility(View.VISIBLE);
            textDownload.setText("Collection Downloaded");
        } else if (isCollDownloading) {
            int prog = LucentDownloadManager.getInstance().getCollectionProgress(collection.getName());
            iconDownload.setVisibility(View.GONE);
            if (progressDownloadCircle != null) {
                progressDownloadCircle.setVisibility(View.VISIBLE);
                progressDownloadCircle.setProgress(Math.max(1, prog));
            }
            if (iconDownloadStop != null) {
                iconDownloadStop.setVisibility(View.VISIBLE);
            }
            textDownload.setText("Downloading Collection (" + prog + "%)...");
        } else {
            iconDownload.setImageResource(R.drawable.ic_youtube_download);
            iconDownload.setColorFilter(iconThemeColor);
            if (iconDownloadStop != null)
                iconDownloadStop.setVisibility(View.GONE);
            if (progressDownloadCircle != null)
                progressDownloadCircle.setVisibility(View.GONE);
            iconDownload.setVisibility(View.VISIBLE);
            textDownload.setText("Download Collection");
        }

        rowDownload.setOnClickListener(v -> {
            if (isCollDownloaded) {
                Toast.makeText(context, "Collection already downloaded", Toast.LENGTH_SHORT).show();
                dialog.dismiss();
                return;
            }
            if (isCollDownloading) {
                LucentDownloadManager.getInstance().cancelCollection(context, collection.getName());
                Toast.makeText(context, "Download cancelled", Toast.LENGTH_SHORT).show();
                dialog.dismiss();
                return;
            }
            if (iconDownload != null)
                iconDownload.setVisibility(View.GONE);
            if (progressDownloadCircle != null) {
                progressDownloadCircle.setVisibility(View.VISIBLE);
                progressDownloadCircle.setProgress(5);
            }
            if (iconDownloadStop != null) {
                iconDownloadStop.setVisibility(View.VISIBLE);
            }
            textDownload.setText("Downloading Collection...");
            LucentDownloadManager.getInstance().downloadCollection(context, collection);
            Toast.makeText(context, "Download started", Toast.LENGTH_SHORT).show();
            new Handler(Looper.getMainLooper()).postDelayed(() -> dialog.dismiss(), 600);
        });

        // 3b. Favorite (Outline when unstarred, solid filled when starred)
        boolean isFav = LucentFavoritesManager.getInstance().isFavorite(context, collection);
        textFavorite.setText(isFav ? "Remove from Favorites" : "Add to Favorites");
        if (isFav) {
            iconFavorite.setImageResource(R.drawable.ic_star_filled);
            iconFavorite.setColorFilter(Color.parseColor("#F59E0B"));
        } else {
            iconFavorite.setImageResource(R.drawable.ic_star_outline);
            iconFavorite.setColorFilter(ThemeManager.getInstance(context).isBlackTheme() ? 0xFFFFFFFF : 0xFF2D3139);
        }
        rowFavorite.setOnClickListener(v -> {
            boolean nowFav = LucentFavoritesManager.getInstance().toggleFavorite(context, collection);
            if (nowFav) {
                iconFavorite.setImageResource(R.drawable.ic_star_filled);
                iconFavorite.setColorFilter(Color.parseColor("#F59E0B"));
                textFavorite.setText("Remove from Favorites");
            } else {
                iconFavorite.setImageResource(R.drawable.ic_star_outline);
                iconFavorite.setColorFilter(ThemeManager.getInstance(context).isBlackTheme() ? 0xFFFFFFFF : 0xFF2D3139);
                textFavorite.setText("Add to Favorites");
            }
            Toast.makeText(context, nowFav ? "Added to Favorites" : "Removed from Favorites", Toast.LENGTH_SHORT)
                    .show();
            dialog.dismiss();
            if (onDataChanged != null) {
                onDataChanged.run();
            }
        });

        // 4. Change Thumbnail
        if (isFromCurrentlyWatching) {
            rowThumbnail.setVisibility(View.GONE);
        } else {
            rowThumbnail.setVisibility(View.VISIBLE);
            rowThumbnail.setOnClickListener(v -> {
                dialog.dismiss();
                Intent intent = new Intent(context, VideoInfoPosterBackdropActivity.class);
                intent.putExtra(VideoInfoPosterBackdropActivity.EXTRA_VIDEO, collection);
                intent.putExtra(VideoInfoPosterBackdropActivity.EXTRA_CHOOSE_BACKDROP, false);
                context.startActivity(intent);
            });
        }

        // Add to Watching: not applicable for collection cards
        rowAddToWatching.setVisibility(View.GONE);

        // 6. Marked as Watched / Unwatched (mark all movies in this collection)
        boolean isWatched = collection.isTraktSeen();
        textMarkWatched.setText(isWatched ? "Mark All as Unwatched" : "Mark All as Watched");
        rowMarkWatched.setOnClickListener(v -> {
            dialog.dismiss();
            if (isWatched) {
                DbUtils.markAsNotRead(context, collection);
                Toast.makeText(context, "Collection marked as unwatched", Toast.LENGTH_SHORT).show();
            } else {
                DbUtils.markAsRead(context, collection);
                Toast.makeText(context, "Collection marked as watched", Toast.LENGTH_SHORT).show();
            }
            if (onDataChanged != null)
                onDataChanged.run();
        });

        // 7. Playlist (add first movie to playlist)
        rowPlaylist.setOnClickListener(v -> {
            dialog.dismiss();
            Video firstMovie = getFirstMovieForCollection(context, collection.getCollectionId());
            if (firstMovie != null && context instanceof FragmentActivity fa) {
                Bundle args = new Bundle();
                args.putSerializable(ListDialog.EXTRA_VIDEO, firstMovie);
                ListDialog ld = new ListDialog();
                ld.setArguments(args);
                ld.show(fa.getSupportFragmentManager(), "ListDialog");
            } else {
                Toast.makeText(context, "No movies available for playlist", Toast.LENGTH_SHORT).show();
            }
        });

        // 8. Collection
        rowCollection.setOnClickListener(v -> {
            dialog.dismiss();
            VideoInfoActivity.startInstanceForCollection(context, collection.getCollectionId(),
                    collection.getName(), null, null);
        });

        // 9. Delete (delete all movies in collection from server with permission check)
        textDelete.setText("Delete Collection");
        rowDelete.setOnClickListener(v -> {
            dialog.dismiss();
            confirmAndDeleteCollection(context, collection, onDataChanged);
        });
    }

    private static void confirmAndDeleteSingleVideo(Context context, Video video, Runnable onDataChanged) {
        new AlertDialog.Builder(context)
                .setTitle("Delete File?")
                .setMessage("Are you sure you want to delete \"" + video.getName()
                        + "\" from the server? This cannot be undone.")
                .setPositiveButton("Delete", (d, w) -> {
                    new Thread(() -> {
                        Uri uri = video.getFileUri();
                        if (uri == null) {
                            new Handler(Looper.getMainLooper()).post(
                                    () -> Toast.makeText(context, "Cannot locate file URI", Toast.LENGTH_SHORT).show());
                            return;
                        }
                        try {
                            FileEditor editor = FileEditorFactory.getFileEditorForUrl(uri, context);
                            editor.delete();
                            NetworkScanner.removeVideos(context, uri);
                            try {
                                context.getContentResolver().delete(VideoStore.Video.Media.EXTERNAL_CONTENT_URI,
                                        VideoStore.Video.VideoColumns._ID + "=?",
                                        new String[] { Long.toString(video.getId()) });
                            } catch (Throwable ignored) {
                            }
                            new Handler(Looper.getMainLooper()).post(() -> {
                                Toast.makeText(context, "Deleted successfully", Toast.LENGTH_SHORT).show();
                                if (onDataChanged != null)
                                    onDataChanged.run();
                            });
                        } catch (Exception e) {
                            new Handler(Looper.getMainLooper()).post(() -> {
                                Toast.makeText(context, "Permission denied: Cannot delete file from server",
                                        Toast.LENGTH_LONG).show();
                            });
                        }
                    }).start();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private static void confirmAndDeleteSeries(Context context, Tvshow tvshow, Runnable onDataChanged) {
        new AlertDialog.Builder(context)
                .setTitle("Delete Series?")
                .setMessage("Are you sure you want to delete all episodes of \"" + tvshow.getName()
                        + "\" from the server? This cannot be undone.")
                .setPositiveButton("Delete", (d, w) -> {
                    new Thread(() -> {
                        List<Uri> uris = DbUtils.getVideoUrisForShow(context, tvshow.getTvshowId());
                        if (uris.isEmpty()) {
                            new Handler(Looper.getMainLooper()).post(() -> Toast
                                    .makeText(context, "No files found to delete", Toast.LENGTH_SHORT).show());
                            return;
                        }
                        boolean anyFailed = false;
                        for (Uri u : uris) {
                            try {
                                FileEditor editor = FileEditorFactory.getFileEditorForUrl(u, context);
                                editor.delete();
                                NetworkScanner.removeVideos(context, u);
                            } catch (Exception e) {
                                anyFailed = true;
                            }
                        }
                        final boolean failed = anyFailed;
                        new Handler(Looper.getMainLooper()).post(() -> {
                            if (failed) {
                                Toast.makeText(context, "Permission denied: Could not delete all files from server",
                                        Toast.LENGTH_LONG).show();
                            } else {
                                Toast.makeText(context, "Series deleted successfully", Toast.LENGTH_SHORT).show();
                            }
                            if (onDataChanged != null)
                                onDataChanged.run();
                        });
                    }).start();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private static void confirmAndDeleteCollection(Context context, Collection collection, Runnable onDataChanged) {
        new AlertDialog.Builder(context)
                .setTitle("Delete Collection?")
                .setMessage("Are you sure you want to delete all movies in \"" + collection.getName()
                        + "\" from the server? This cannot be undone.")
                .setPositiveButton("Delete", (d, w) -> {
                    new Thread(() -> {
                        List<Uri> uris = DbUtils.getVideoUrisForCollection(context, collection.getCollectionId());
                        if (uris.isEmpty()) {
                            new Handler(Looper.getMainLooper()).post(() -> Toast
                                    .makeText(context, "No files found to delete", Toast.LENGTH_SHORT).show());
                            return;
                        }
                        boolean anyFailed = false;
                        for (Uri u : uris) {
                            try {
                                FileEditor editor = FileEditorFactory.getFileEditorForUrl(u, context);
                                editor.delete();
                                NetworkScanner.removeVideos(context, u);
                            } catch (Exception e) {
                                anyFailed = true;
                            }
                        }
                        final boolean failed = anyFailed;
                        new Handler(Looper.getMainLooper()).post(() -> {
                            if (failed) {
                                Toast.makeText(context, "Permission denied: Could not delete all files from server",
                                        Toast.LENGTH_LONG).show();
                            } else {
                                Toast.makeText(context, "Collection deleted successfully", Toast.LENGTH_SHORT).show();
                            }
                            if (onDataChanged != null)
                                onDataChanged.run();
                        });
                    }).start();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private static Video getFirstEpisodeForShow(Context context, long showId) {
        Cursor c = context.getContentResolver().query(VideoStore.Video.Media.EXTERNAL_CONTENT_URI,
                VideoLoader.mProjection,
                "_id IN (SELECT video_id FROM episode e JOIN show s ON e.show_episode=s._id WHERE s._id=?)",
                new String[] { Long.toString(showId) },
                "Archos_traktSeen ASC, e_season ASC, e_episode ASC LIMIT 1");
        if (c != null) {
            try {
                if (c.moveToFirst()) {
                    VideoCursorMapper mapper = new VideoCursorMapper();
                    mapper.bindColumns(c);
                    return (Video) mapper.bind(c);
                }
            } finally {
                c.close();
            }
        }
        return null;
    }

    private static Video getFirstMovieForCollection(Context context, long collId) {
        Cursor c = context.getContentResolver().query(VideoStore.Video.Media.EXTERNAL_CONTENT_URI,
                VideoLoader.mProjection,
                "_id IN (SELECT video_id FROM movie m WHERE m.m_coll_id=?)",
                new String[] { Long.toString(collId) },
                "Archos_traktSeen ASC, m_year ASC LIMIT 1");
        if (c != null) {
            try {
                if (c.moveToFirst()) {
                    VideoCursorMapper mapper = new VideoCursorMapper();
                    mapper.bindColumns(c);
                    return (Video) mapper.bind(c);
                }
            } finally {
                c.close();
            }
        }
        return null;
    }

    private static void applyTheme(View root, boolean isDark) {
        int bgColor = isDark ? 0xFF16181F : 0xFFFFFFFF;
        int textPrimary = isDark ? 0xFFFFFFFF : 0xFF111318;
        int textSecondary = isDark ? 0xFF8E929B : 0xFF5A6070;
        int rowTextColor = isDark ? 0xFFE5E7EB : 0xFF1F2937;
        int iconTint = isDark ? 0xFFFFFFFF : 0xFF2D3139;
        int dividerColor = isDark ? 0x1FFFFFFF : 0x1A000000;

        View dialogRoot = root.findViewById(R.id.action_dialog_root);
        if (dialogRoot != null) {
            android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
            bg.setColor(bgColor);
            float radius = 16 * root.getResources().getDisplayMetrics().density;
            bg.setCornerRadii(new float[] { radius, radius, radius, radius, 0, 0, 0, 0 });
            dialogRoot.setBackground(bg);
        }

        TextView titleView = root.findViewById(R.id.action_title);
        if (titleView != null)
            titleView.setTextColor(textPrimary);

        TextView subtitleView = root.findViewById(R.id.action_subtitle);
        if (subtitleView != null)
            subtitleView.setTextColor(textSecondary);

        View divider = root.findViewById(R.id.action_divider);
        if (divider != null)
            divider.setBackgroundColor(dividerColor);

        int[] textIds = {
                R.id.text_play, R.id.text_see_details, R.id.text_share, R.id.text_download, R.id.text_favorite,
                R.id.text_thumbnail, R.id.text_rescan, R.id.text_add_to_watching,
                R.id.text_mark_watched, R.id.text_mark_unwatched, R.id.text_playlist, R.id.text_collection
        };
        for (int id : textIds) {
            TextView tv = root.findViewById(id);
            if (tv != null)
                tv.setTextColor(rowTextColor);
        }

        int[] iconIds = {
                R.id.icon_play, R.id.icon_see_details, R.id.icon_share, R.id.icon_download, R.id.icon_favorite,
                R.id.icon_thumbnail, R.id.icon_rescan, R.id.icon_add_to_watching,
                R.id.icon_mark_watched, R.id.icon_mark_unwatched, R.id.icon_playlist, R.id.icon_collection
        };
        for (int id : iconIds) {
            ImageView iv = root.findViewById(id);
            if (iv != null)
                iv.setColorFilter(iconTint);
        }
    }

    private static void runRescanAction(Context context, java.util.concurrent.Callable<Boolean> task,
            Runnable onDataChanged) {
        if (context == null)
            return;
        Toast.makeText(context, "Rescanning...", Toast.LENGTH_SHORT).show();
        Context appCtx = context.getApplicationContext();
        android.os.Handler mainHandler = new android.os.Handler(android.os.Looper.getMainLooper());
        java.util.concurrent.Executors.newSingleThreadExecutor().execute(() -> {
            boolean ok = false;
            try {
                ok = Boolean.TRUE.equals(task.call());
            } catch (Throwable ignored) {
            }
            boolean finalOk = ok;
            mainHandler.post(() -> {
                Toast.makeText(appCtx, finalOk ? "Rescan complete" : "No new match found", Toast.LENGTH_SHORT).show();
                if (onDataChanged != null) {
                    onDataChanged.run();
                }
            });
        });
    }
}
