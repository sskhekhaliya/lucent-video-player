package com.archos.mediacenter.video.browser.download;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.media.MediaScannerConnection;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;
import android.text.format.Formatter;

import androidx.core.app.NotificationCompat;

import com.archos.filecorelibrary.FileEditor;
import com.archos.filecorelibrary.FileEditorFactory;
import com.archos.mediacenter.video.R;
import com.archos.mediacenter.video.browser.MainActivity;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class LucentDownloadService extends Service {
    private static final Logger log = LoggerFactory.getLogger(LucentDownloadService.class);

    public static final String ACTION_START = "com.archos.mediacenter.video.download.START";
    public static final String ACTION_CANCEL_TASK = "com.archos.mediacenter.video.download.CANCEL_TASK";
    public static final String ACTION_CANCEL_ALL = "com.archos.mediacenter.video.download.CANCEL_ALL";
    public static final String EXTRA_TASK_ID = "extra_task_id";

    private static final String NOTIF_CHANNEL_ID = "lucent_downloads_channel";
    private static final String NOTIF_CHANNEL_NAME = "Downloads";
    private static final int NOTIF_PROGRESS_ID = 901;
    private static final int NOTIF_COMPLETE_ID = 902;

    private NotificationManager mNotificationManager;
    private NotificationCompat.Builder mNotifBuilder;
    private PowerManager.WakeLock mWakeLock;
    private final ExecutorService mExecutor = Executors.newSingleThreadExecutor();

    private volatile boolean mIsRunning = false;
    private volatile LucentDownloadTask mCurrentTask = null;
    private volatile boolean mCurrentTaskCancelled = false;

    private static volatile LucentDownloadService sInstance = null;

    public static LucentDownloadService getInstance() {
        return sInstance;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        sInstance = this;
        mNotificationManager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    NOTIF_CHANNEL_ID,
                    NOTIF_CHANNEL_NAME,
                    NotificationManager.IMPORTANCE_LOW
            );
            channel.setDescription("Lucent background downloads");
            channel.enableLights(false);
            channel.enableVibration(false);
            if (mNotificationManager != null) {
                mNotificationManager.createNotificationChannel(channel);
            }
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null) {
            String action = intent.getAction();
            if (ACTION_CANCEL_TASK.equals(action)) {
                String taskId = intent.getStringExtra(EXTRA_TASK_ID);
                if (taskId != null) {
                    cancelTask(taskId);
                }
                return START_NOT_STICKY;
            } else if (ACTION_CANCEL_ALL.equals(action)) {
                cancelAll();
                return START_NOT_STICKY;
            }
        }

        checkAndRunNext();
        return START_NOT_STICKY;
    }

    private synchronized void checkAndRunNext() {
        if (mIsRunning) return;
        LucentDownloadTask nextTask = LucentDownloadManager.getInstance().peekNextTask();
        if (nextTask == null) {
            stopSelf();
            return;
        }

        mIsRunning = true;
        acquireWakeLock();
        mExecutor.execute(this::runDownloadLoop);
    }

    private void runDownloadLoop() {
        while (true) {
            LucentDownloadTask task = LucentDownloadManager.getInstance().pollNextTask();
            if (task == null) {
                break;
            }

            mCurrentTask = task;
            mCurrentTaskCancelled = false;
            executeDownload(task);
            mCurrentTask = null;
        }

        releaseWakeLock();
        removeProgressNotification();
        mIsRunning = false;
        stopSelf();
    }

    private void executeDownload(LucentDownloadTask task) {
        task.status = LucentDownloadTask.Status.CONNECTING;
        LucentDownloadManager.getInstance().notifyStatus(task);
        showProgressNotification(task, 0, -1, 0);

        File destFile = task.destFile;
        File parentDir = destFile.getParentFile();
        if (parentDir != null && !parentDir.exists()) {
            parentDir.mkdirs();
        }

        File partFile = new File(destFile.getAbsolutePath() + ".download");
        InputStream in = null;
        OutputStream out = null;

        try {
            FileEditor sourceEditor = FileEditorFactory.getFileEditorForUrl(task.sourceUri, this);

            in = sourceEditor.getInputStream();
            if (in == null) {
                throw new Exception("Unable to open input stream for: " + task.sourceUri);
            }

            long length = sourceEditor.length();
            if (length <= 0 && task.totalBytes > 0) {
                length = task.totalBytes;
            }
            if (length <= 0) {
                try {
                    com.archos.filecorelibrary.MetaFile2 mf = com.archos.filecorelibrary.MetaFile2Factory.getMetaFileForUrl(task.sourceUri);
                    if (mf != null && mf.length() > 0) {
                        length = mf.length();
                    }
                } catch (Throwable ignored) {}
            }
            if (length <= 0 && task.videoId > 0) {
                try (android.database.Cursor c = getContentResolver().query(
                        android.content.ContentUris.withAppendedId(com.archos.mediaprovider.video.VideoStore.Video.Media.EXTERNAL_CONTENT_URI, task.videoId),
                        new String[]{com.archos.mediaprovider.video.VideoStore.MediaColumns.SIZE}, null, null, null)) {
                    if (c != null && c.moveToFirst()) {
                        long sz = c.getLong(0);
                        if (sz > 0) length = sz;
                    }
                } catch (Throwable ignored) {}
            }
            task.totalBytes = length;

            out = new FileOutputStream(partFile);
            task.status = LucentDownloadTask.Status.DOWNLOADING;
            LucentDownloadManager.getInstance().notifyStatus(task);

            byte[] buffer = new byte[64 * 1024]; // 64KB
            long bytesCopied = 0;
            int read;
            long lastNotify = System.currentTimeMillis();
            long lastBytes = 0;

            while ((read = in.read(buffer)) != -1) {
                if (mCurrentTaskCancelled) {
                    throw new InterruptedException("Cancelled by user");
                }
                out.write(buffer, 0, read);
                bytesCopied += read;
                task.downloadedBytes = bytesCopied;

                long now = System.currentTimeMillis();
                long elapsed = now - lastNotify;
                if (elapsed >= 700) {
                    long bytesDelta = bytesCopied - lastBytes;
                    long speed = (elapsed > 0) ? (bytesDelta * 1000 / elapsed) : 0;
                    task.speedBytesPerSec = speed;

                    int percent = (length > 0) ? (int) ((bytesCopied * 100) / length) : -1;
                    task.progressPercent = Math.max(0, Math.min(100, percent));

                    showProgressNotification(task, bytesCopied, length, percent);
                    LucentDownloadManager.getInstance().notifyProgress(task);

                    lastNotify = now;
                    lastBytes = bytesCopied;
                }
            }

            out.flush();
            out.close();
            out = null;
            in.close();
            in = null;

            if (mCurrentTaskCancelled) {
                throw new InterruptedException("Cancelled by user");
            }

            // Successfully finished: rename .download -> destFile
            if (partFile.exists()) {
                if (destFile.exists()) {
                    destFile.delete();
                }
                partFile.renameTo(destFile);
            }

            task.status = LucentDownloadTask.Status.COMPLETED;
            task.downloadedBytes = task.totalBytes;
            task.progressPercent = 100;

            // Media scan so system & app recognize the new downloaded file immediately
            MediaScannerConnection.scanFile(this, new String[]{destFile.getAbsolutePath()}, null, null);

            LucentDownloadManager.getInstance().notifyCompleted(task);
            showCompleteNotification(task);

        } catch (InterruptedException ie) {
            log.info("Download cancelled: {}", task.title);
            task.status = LucentDownloadTask.Status.CANCELLED;
            if (partFile.exists()) {
                partFile.delete();
            }
            LucentDownloadManager.getInstance().notifyCancelled(task);
        } catch (Throwable t) {
            log.error("Download error for: " + task.title, t);
            task.status = LucentDownloadTask.Status.FAILED;
            task.errorMessage = t.getMessage();
            if (partFile.exists()) {
                partFile.delete();
            }
            LucentDownloadManager.getInstance().notifyFailed(task, t.getMessage());
        } finally {
            try {
                if (out != null) out.close();
            } catch (Exception ignored) {}
            try {
                if (in != null) in.close();
            } catch (Exception ignored) {}
        }
    }

    private void showProgressNotification(LucentDownloadTask task, long currentBytes, long totalBytes, int percent) {
        if (mNotificationManager == null) return;

        Intent cancelIntent = new Intent(this, LucentDownloadService.class);
        cancelIntent.setAction(ACTION_CANCEL_TASK);
        cancelIntent.putExtra(EXTRA_TASK_ID, task.id);
        PendingIntent cancelPendingIntent = PendingIntent.getService(this, task.id.hashCode(), cancelIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Intent openIntent = new Intent(this, MainActivity.class);
        PendingIntent openPendingIntent = PendingIntent.getActivity(this, 0, openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        String title;
        if (task.seasonNumber > 0 || task.episodeNumber > 0) {
            String epLabel = String.format(java.util.Locale.US, "S%02dE%02d", Math.max(1, task.seasonNumber), Math.max(1, task.episodeNumber));
            if (task.groupTitle != null && !task.groupTitle.trim().isEmpty()) {
                String sub = (task.title != null && !task.title.equalsIgnoreCase(task.groupTitle)) ? (" • " + task.title) : "";
                title = "Downloading " + task.groupTitle + " • " + epLabel + sub;
            } else {
                title = "Downloading " + epLabel + (task.title != null ? " • " + task.title : "");
            }
        } else {
            String name = task.title != null ? task.title : (task.groupTitle != null ? task.groupTitle : "Video");
            name = name.replaceAll("(?i)•\\s*S00E00\\s*•?", "").replaceAll("(?i)S00E00", "").trim();
            if (task.groupTitle != null && !task.groupTitle.trim().isEmpty() && !name.toLowerCase(java.util.Locale.ROOT).contains(task.groupTitle.toLowerCase(java.util.Locale.ROOT))) {
                title = "Downloading " + task.groupTitle + " • " + name;
            } else {
                title = "Downloading " + name;
            }
        }

        String formattedCurrent = Formatter.formatShortFileSize(this, currentBytes);
        String subText;
        if (totalBytes > 0) {
            String formattedTotal = Formatter.formatShortFileSize(this, totalBytes);
            subText = formattedCurrent + " / " + formattedTotal + " (" + percent + "%)";
        } else {
            subText = formattedCurrent;
        }

        if (task.speedBytesPerSec > 0) {
            subText += " • " + Formatter.formatShortFileSize(this, task.speedBytesPerSec) + "/s";
        }

        mNotifBuilder = new NotificationCompat.Builder(this, NOTIF_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_youtube_download)
                .setContentTitle(title)
                .setContentText(subText)
                .setContentIntent(openPendingIntent)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .addAction(0, "Cancel", cancelPendingIntent);

        if (percent >= 0) {
            mNotifBuilder.setProgress(100, percent, false);
        } else {
            mNotifBuilder.setProgress(0, 0, true);
        }

        mNotificationManager.notify(NOTIF_PROGRESS_ID, mNotifBuilder.build());
    }

    private void showCompleteNotification(LucentDownloadTask task) {
        if (mNotificationManager == null) return;
        Intent openIntent = new Intent(this, MainActivity.class);
        PendingIntent openPendingIntent = PendingIntent.getActivity(this, 0, openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        NotificationCompat.Builder compBuilder = new NotificationCompat.Builder(this, NOTIF_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_download_complete)
                .setContentTitle("Download Complete")
                .setContentText(task.title + " is ready for offline viewing.")
                .setContentIntent(openPendingIntent)
                .setAutoCancel(true)
                .setOngoing(false);

        int notifId = NOTIF_COMPLETE_ID + (task.id != null ? Math.abs(task.id.hashCode() % 10000) : 0);
        mNotificationManager.notify(notifId, compBuilder.build());
    }

    private void removeProgressNotification() {
        if (mNotificationManager != null) {
            mNotificationManager.cancel(NOTIF_PROGRESS_ID);
        }
    }

    public void cancelTask(String taskId) {
        if (mCurrentTask != null && mCurrentTask.id.equals(taskId)) {
            mCurrentTaskCancelled = true;
        } else {
            LucentDownloadManager.getInstance().removeQueuedTask(taskId);
        }
    }

    public void cancelAll() {
        mCurrentTaskCancelled = true;
        LucentDownloadManager.getInstance().clearQueue();
        removeProgressNotification();
    }

    private void acquireWakeLock() {
        if (mWakeLock == null) {
            PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
            if (pm != null) {
                mWakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Lucent:DownloadWakeLock");
            }
        }
        if (mWakeLock != null && !mWakeLock.isHeld()) {
            mWakeLock.acquire(60 * 60 * 1000L); // 1 hour safety timeout
        }
    }

    private void releaseWakeLock() {
        if (mWakeLock != null && mWakeLock.isHeld()) {
            try {
                mWakeLock.release();
            } catch (Throwable ignored) {}
        }
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onDestroy() {
        sInstance = null;
        releaseWakeLock();
        removeProgressNotification();
        super.onDestroy();
    }
}
