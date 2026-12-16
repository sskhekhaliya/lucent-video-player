package com.archos.mediacenter.video.player;

import android.content.ContentUris;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.archos.mediacenter.utils.videodb.VideoDbInfo;
import com.archos.mediacenter.video.browser.adapters.mappers.VideoCursorMapper;
import com.archos.mediacenter.video.browser.adapters.object.Episode;
import com.archos.mediacenter.video.browser.adapters.object.Video;
import com.archos.mediacenter.video.browser.loader.VideoLoader;
import com.archos.mediacenter.video.browser.loader.WatchingUpNextLoader;
import com.archos.mediacenter.video.sync.FirebaseSyncManager;
import com.archos.mediaprovider.video.ScraperStore;
import com.archos.mediaprovider.video.VideoStore;
import com.archos.mediascraper.BaseTags;

import java.util.ArrayList;
import java.util.List;

public class PlaybackQueueHelper {
    private static final String TAG = "PlaybackQueueHelper";
    private static volatile long sLastFetchedShowOnlineId = -1L;

    public static void prepareQueueForVideo(Context context, Video video) {
        if (context == null || video == null) return;

        PlaybackQueue queue = PlaybackQueue.getInstance();
        PlaybackQueueItem cur = queue.getCurrentItem();
        boolean alreadyMatches = cur != null && (cur.getId() == video.getId()
                || (video.getFileUri() != null && video.getFileUri().equals(cur.getFileUri())))
                && queue.getCount() > 1;
        if (alreadyMatches && !(video instanceof Episode)) {
            return;
        }

        try {
            long showId = -1;
            long onlineId = -1;
            long collectionId = -1;
            boolean isShow = (video instanceof Episode);

            if (video instanceof Episode ep) {
                if (ep.getEpisodeId() > 0) {
                    try (Cursor c = context.getContentResolver().query(
                            ContentUris.withAppendedId(ScraperStore.Episode.URI.SHOW, ep.getEpisodeId()),
                            new String[] { ScraperStore.Episode.SHOW },
                            null, null, null)) {
                        if (c != null && c.moveToFirst()) {
                            showId = c.getLong(0);
                        }
                    } catch (Exception ignored) {}
                }
            }

            if (video.getId() > 0) {
                try (Cursor c = context.getContentResolver().query(
                        VideoStore.Video.Media.EXTERNAL_CONTENT_URI,
                        new String[] {
                            VideoStore.Video.VideoColumns.ARCHOS_MEDIA_SCRAPER_TYPE,
                            VideoStore.Video.VideoColumns.SCRAPER_SHOW_ID,
                            VideoStore.Video.VideoColumns.SCRAPER_S_ONLINE_ID,
                            VideoStore.Video.VideoColumns.SCRAPER_C_ID
                        },
                        VideoStore.Video.VideoColumns._ID + "=?",
                        new String[] { String.valueOf(video.getId()) },
                        null)) {
                    if (c != null && c.moveToFirst()) {
                        int scraperType = c.getInt(0);
                        if (scraperType == BaseTags.TV_SHOW) {
                            isShow = true;
                            if (showId <= 0) showId = c.getLong(1);
                            if (!c.isNull(2)) onlineId = c.getLong(2);
                        } else if (scraperType == BaseTags.MOVIE) {
                            if (!c.isNull(3)) collectionId = c.getLong(3);
                        }
                    }
                } catch (Exception ignored) {}
            }

            if (!isShow && collectionId <= 0 && video.getFileUri() != null) {
                try (Cursor c = context.getContentResolver().query(
                        VideoStore.Video.Media.EXTERNAL_CONTENT_URI,
                        new String[] {
                            VideoStore.Video.VideoColumns.ARCHOS_MEDIA_SCRAPER_TYPE,
                            VideoStore.Video.VideoColumns.SCRAPER_SHOW_ID,
                            VideoStore.Video.VideoColumns.SCRAPER_S_ONLINE_ID,
                            VideoStore.Video.VideoColumns.SCRAPER_C_ID
                        },
                        VideoStore.MediaColumns.DATA + "=?",
                        new String[] { video.getFileUri().toString() },
                        null)) {
                    if (c != null && c.moveToFirst()) {
                        int scraperType = c.getInt(0);
                        if (scraperType == BaseTags.TV_SHOW) {
                            isShow = true;
                            if (showId <= 0) showId = c.getLong(1);
                            if (!c.isNull(2)) onlineId = c.getLong(2);
                        } else if (scraperType == BaseTags.MOVIE) {
                            if (!c.isNull(3)) collectionId = c.getLong(3);
                        }
                    }
                } catch (Exception ignored) {}
            }

            if (isShow && (showId > 0 || onlineId > 0)) {
                if (alreadyMatches) {
                    triggerBackgroundShowEpisodeSync(context, showId, onlineId, video.getId(), video.getFileUri());
                } else {
                    populateShowQueue(context, showId, onlineId, video.getId(), video.getFileUri());
                }
                return;
            }
            if (alreadyMatches) {
                return;
            }

            if (collectionId > 0) {
                populateMovieCollectionQueue(context, collectionId, video.getId(), video.getFileUri());
                return;
            }

            // Fallback for Movie / other
            populateMovieContinueWatchingQueue(context, video.getId(), video.getFileUri(), video, null);
        } catch (Exception e) {
            Log.e(TAG, "Error in prepareQueueForVideo: " + e.getMessage(), e);
            PlaybackQueueItem single = PlaybackQueueItem.fromVideo(video);
            if (single != null) {
                List<PlaybackQueueItem> singleList = new ArrayList<>();
                singleList.add(single);
                queue.setQueue(singleList, 0);
            }
        }
    }

    public static void populateQueueForVideoDbInfo(Context context, VideoDbInfo info) {
        if (context == null || info == null) return;

        try {
            if (info.isShow) {
                long showId = -1;
                long onlineId = -1;
                if (info.scraperShowId != null) {
                    try {
                        onlineId = Long.parseLong(info.scraperShowId);
                    } catch (Exception ignored) {}
                }
                if (info.id > 0) {
                    try (Cursor c = context.getContentResolver().query(
                            VideoStore.Video.Media.EXTERNAL_CONTENT_URI,
                            new String[] {
                                VideoStore.Video.VideoColumns.SCRAPER_SHOW_ID,
                                VideoStore.Video.VideoColumns.SCRAPER_S_ONLINE_ID
                            },
                            VideoStore.Video.VideoColumns._ID + "=?",
                            new String[] { String.valueOf(info.id) },
                            null)) {
                        if (c != null && c.moveToFirst()) {
                            showId = c.getLong(0);
                            if (onlineId <= 0 && !c.isNull(1)) onlineId = c.getLong(1);
                        }
                    } catch (Exception ignored) {}
                }
                if (showId <= 0 && onlineId <= 0 && info.uri != null) {
                    try (Cursor c = context.getContentResolver().query(
                            VideoStore.Video.Media.EXTERNAL_CONTENT_URI,
                            new String[] {
                                VideoStore.Video.VideoColumns.SCRAPER_SHOW_ID,
                                VideoStore.Video.VideoColumns.SCRAPER_S_ONLINE_ID
                            },
                            VideoStore.MediaColumns.DATA + "=?",
                            new String[] { info.uri.toString() },
                            null)) {
                        if (c != null && c.moveToFirst()) {
                            showId = c.getLong(0);
                            if (onlineId <= 0 && !c.isNull(1)) onlineId = c.getLong(1);
                        }
                    } catch (Exception ignored) {}
                }

                if (showId > 0 || onlineId > 0) {
                    populateShowQueue(context, showId, onlineId, info.id, info.uri);
                    return;
                }
            } else {
                long collectionId = -1;
                if (info.id > 0) {
                    try (Cursor c = context.getContentResolver().query(
                            VideoStore.Video.Media.EXTERNAL_CONTENT_URI,
                            new String[] { VideoStore.Video.VideoColumns.SCRAPER_C_ID },
                            VideoStore.Video.VideoColumns._ID + "=?",
                            new String[] { String.valueOf(info.id) },
                            null)) {
                        if (c != null && c.moveToFirst() && !c.isNull(0)) {
                            collectionId = c.getLong(0);
                        }
                    } catch (Exception ignored) {}
                }
                if (collectionId <= 0 && info.uri != null) {
                    try (Cursor c = context.getContentResolver().query(
                            VideoStore.Video.Media.EXTERNAL_CONTENT_URI,
                            new String[] { VideoStore.Video.VideoColumns.SCRAPER_C_ID },
                            VideoStore.MediaColumns.DATA + "=?",
                            new String[] { info.uri.toString() },
                            null)) {
                        if (c != null && c.moveToFirst() && !c.isNull(0)) {
                            collectionId = c.getLong(0);
                        }
                    } catch (Exception ignored) {}
                }
                if (collectionId > 0) {
                    populateMovieCollectionQueue(context, collectionId, info.id, info.uri);
                    return;
                }
            }

            // Movie or other fallback
            populateMovieContinueWatchingQueue(context, info.id, info.uri, null, info);
        } catch (Exception e) {
            Log.e(TAG, "Error in populateQueueForVideoDbInfo: " + e.getMessage(), e);
        }
    }

    private static void populateMovieCollectionQueue(Context context, long collectionId, long targetVideoId, Uri targetUri) {
        com.archos.mediacenter.video.browser.loader.MovieCollectionLoader loader =
                new com.archos.mediacenter.video.browser.loader.MovieCollectionLoader(context, collectionId);
        List<PlaybackQueueItem> queueItems = new ArrayList<>();
        int currentIndex = 0;

        try (Cursor cursor = context.getContentResolver().query(loader.getUri(), loader.getProjection(), loader.getSelection(), loader.getSelectionArgs(), loader.getSortOrder())) {
            if (cursor != null && cursor.moveToFirst()) {
                VideoCursorMapper mapper = new VideoCursorMapper();
                mapper.bindColumns(cursor);
                do {
                    Video v = (Video) mapper.bind(cursor);
                    if (v != null) {
                        PlaybackQueueItem item = PlaybackQueueItem.fromVideo(v);
                        if (item != null) {
                            queueItems.add(item);
                            if ((targetVideoId > 0 && v.getId() == targetVideoId)
                                    || (targetUri != null && targetUri.equals(v.getFileUri()))) {
                                currentIndex = queueItems.size() - 1;
                            }
                        }
                    }
                } while (cursor.moveToNext());
            }
        } catch (Exception e) {
            Log.e(TAG, "populateMovieCollectionQueue error: " + e.getMessage(), e);
        }

        if (!queueItems.isEmpty()) {
            PlaybackQueue.getInstance().setQueue(queueItems, Math.max(0, currentIndex), "Collection");
            Log.i(TAG, "populateMovieCollectionQueue populated " + queueItems.size() + " movies, current=" + currentIndex);
        }
    }

    private static void populateShowQueue(Context context, long showId, long onlineId, long targetVideoId, Uri targetUri) {
        queryShowEpisodesIntoQueue(context, showId, onlineId, targetVideoId, targetUri);
        triggerBackgroundShowEpisodeSync(context, showId, onlineId, targetVideoId, targetUri);
    }

    private static int queryShowEpisodesIntoQueue(Context context, long showId, long onlineId, long targetVideoId, Uri targetUri) {
        Uri uri = VideoStore.Video.Media.EXTERNAL_CONTENT_URI;
        String baseSel;
        String[] selectionArgs;
        if (showId > 0) {
            baseSel = VideoStore.Video.VideoColumns.SCRAPER_SHOW_ID + " = ?";
            selectionArgs = new String[] { String.valueOf(showId) };
        } else {
            baseSel = VideoStore.Video.VideoColumns.SCRAPER_S_ONLINE_ID + " = ?";
            selectionArgs = new String[] { String.valueOf(onlineId) };
        }
        // Exclude synthetic season stubs (which have E0) so only real episodes appear in the queue
        String selection = baseSel
                + " AND " + VideoStore.MediaColumns.DATA + " NOT LIKE '%/season\\_%' ESCAPE '\\'"
                + " AND " + VideoStore.MediaColumns.DATA + " NOT LIKE '%#season%'"
                + " AND " + VideoStore.Video.VideoColumns.SCRAPER_E_EPISODE + " > 0";
        String sortOrder = VideoStore.Video.VideoColumns.SCRAPER_E_SEASON + " ASC, "
                + VideoStore.Video.VideoColumns.SCRAPER_E_EPISODE + " ASC";

        List<PlaybackQueueItem> queueItems = new ArrayList<>();
        int currentIndex = 0;

        try (Cursor cursor = context.getContentResolver().query(uri, VideoLoader.mProjection, selection, selectionArgs, sortOrder)) {
            if (cursor != null && cursor.moveToFirst()) {
                VideoCursorMapper mapper = new VideoCursorMapper();
                mapper.bindColumns(cursor);
                do {
                    Video v = (Video) mapper.bind(cursor);
                    if (v != null) {
                        PlaybackQueueItem item = PlaybackQueueItem.fromVideo(v);
                        if (item != null) {
                            queueItems.add(item);
                            if ((targetVideoId > 0 && v.getId() == targetVideoId)
                                    || (targetUri != null && targetUri.equals(v.getFileUri()))) {
                                currentIndex = queueItems.size() - 1;
                            }
                        }
                    }
                } while (cursor.moveToNext());
            }
        }

        if (!queueItems.isEmpty()) {
            final int finalIndex = Math.max(0, currentIndex);
            Runnable applyQueue = () -> PlaybackQueue.getInstance().setQueue(queueItems, finalIndex, "Episodes");
            if (Looper.myLooper() == Looper.getMainLooper()) {
                applyQueue.run();
            } else {
                new Handler(Looper.getMainLooper()).post(applyQueue);
            }
            Log.i(TAG, "queryShowEpisodesIntoQueue populated " + queueItems.size() + " episodes, current=" + finalIndex);
        }
        return queueItems.size();
    }

    private static void triggerBackgroundShowEpisodeSync(Context context, long showId, long onlineId, long targetVideoId, Uri targetUri) {
        if (context == null || onlineId <= 0 || sLastFetchedShowOnlineId == onlineId) {
            return;
        }
        sLastFetchedShowOnlineId = onlineId;
        final Context appCtx = context.getApplicationContext();
        try {
            FirebaseSyncManager.getInstance(appCtx).fetchEpisodesForShowSeasonPaged(
                    onlineId, 0, 1, Integer.MAX_VALUE, (fetchedCount, totalInSeason, hasMore) -> {
                        PlaybackQueueItem cur = PlaybackQueue.getInstance().getCurrentItem();
                        boolean stillSameVideo = cur == null
                                || (targetVideoId > 0 && cur.getId() == targetVideoId)
                                || (targetUri != null && targetUri.equals(cur.getFileUri()));
                        if (!stillSameVideo) {
                            return;
                        }
                        android.os.AsyncTask.execute(() -> {
                            long resolvedId = cur != null ? cur.getId() : targetVideoId;
                            Uri resolvedUri = cur != null && cur.getFileUri() != null ? cur.getFileUri() : targetUri;
                            queryShowEpisodesIntoQueue(appCtx, showId, onlineId, resolvedId, resolvedUri);
                        });
                    });
        } catch (Throwable t) {
            Log.w(TAG, "triggerBackgroundShowEpisodeSync failed: " + t.getMessage());
        }
    }

    private static void populateMovieContinueWatchingQueue(Context context, long targetVideoId, Uri targetUri, Video fallbackVideo, VideoDbInfo fallbackInfo) {
        List<PlaybackQueueItem> queueItems = new ArrayList<>();
        int currentIndex = 0;

        WatchingUpNextLoader loader = new WatchingUpNextLoader(context);
        try (Cursor cursor = context.getContentResolver().query(
                loader.getUri(), loader.getProjection(), loader.getSelection(), null, loader.getSortOrder())) {
            if (cursor != null && cursor.moveToFirst()) {
                VideoCursorMapper mapper = new VideoCursorMapper();
                mapper.bindColumns(cursor);
                do {
                    Video v = (Video) mapper.bind(cursor);
                    if (v != null) {
                        PlaybackQueueItem item = PlaybackQueueItem.fromVideo(v);
                        if (item != null) {
                            queueItems.add(item);
                            if ((targetVideoId > 0 && v.getId() == targetVideoId)
                                    || (targetUri != null && targetUri.equals(v.getFileUri()))) {
                                currentIndex = queueItems.size() - 1;
                            }
                        }
                    }
                } while (cursor.moveToNext());
            }
        } catch (Exception e) {
            Log.e(TAG, "populateMovieContinueWatchingQueue error: " + e.getMessage(), e);
        }

        boolean foundCurrent = false;
        for (int i = 0; i < queueItems.size(); i++) {
            PlaybackQueueItem item = queueItems.get(i);
            if ((targetVideoId > 0 && item.getId() == targetVideoId)
                    || (targetUri != null && targetUri.equals(item.getFileUri()))) {
                foundCurrent = true;
                currentIndex = i;
                break;
            }
        }

        if (!foundCurrent) {
            if (fallbackVideo != null) {
                PlaybackQueueItem single = PlaybackQueueItem.fromVideo(fallbackVideo);
                if (single != null) queueItems.add(0, single);
            } else if (fallbackInfo != null) {
                String title = fallbackInfo.scraperTitle != null ? fallbackInfo.scraperTitle
                        : (fallbackInfo.title != null ? fallbackInfo.title : "Current Video");
                String subtitle = fallbackInfo.isShow ? ("S" + fallbackInfo.scraperSeasonNr + ":E" + fallbackInfo.scraperEpisodeNr) : "";
                String poster = fallbackInfo.scraperCover;
                PlaybackQueueItem single = new PlaybackQueueItem(null, fallbackInfo.id, fallbackInfo.uri, title, subtitle, poster);
                queueItems.add(0, single);
            }
            currentIndex = 0;
        }

        if (!queueItems.isEmpty()) {
            PlaybackQueue.getInstance().setQueue(queueItems, Math.max(0, currentIndex), "Continue Watching");
            Log.i(TAG, "populateMovieContinueWatchingQueue populated " + queueItems.size() + " items, current=" + currentIndex);
        }
    }
}
