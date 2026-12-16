package com.archos.mediacenter.video.sync;

import android.content.Context;
import androidx.annotation.NonNull;
import androidx.work.Constraints;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.ExistingWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.OneTimeWorkRequest;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.TimeUnit;

/**
 * Background worker that periodically fetches server catalog updates, metadata,
 * and pre-caches artwork while the app is in the background or closed.
 * Ensures the app has fresh content ready instantly when opened (Netflix/Instagram style).
 */
public class LucentBackgroundSyncWorker extends Worker {
    private static final Logger log = LoggerFactory.getLogger(LucentBackgroundSyncWorker.class);
    private static final String PERIODIC_WORK_NAME = "lucent_catalog_periodic_sync";
    private static final String ONE_TIME_WORK_NAME = "lucent_catalog_onetime_sync";

    public LucentBackgroundSyncWorker(@NonNull Context context, @NonNull WorkerParameters workerParams) {
        super(context, workerParams);
    }

    @NonNull
    @Override
    public Result doWork() {
        log.info("LucentBackgroundSyncWorker: Starting periodic background sync");
        try {
            boolean success = FirebaseSyncManager.getInstance(getApplicationContext()).performBackgroundSyncBlocking();
            log.info("LucentBackgroundSyncWorker: Sync finished with result: {}", success);
            return Result.success();
        } catch (Throwable t) {
            log.error("LucentBackgroundSyncWorker: Error during background sync", t);
            return Result.retry();
        }
    }

    /**
     * Cancels any previously scheduled periodic or one-time background sync workers.
     */
    public static void cancel(@NonNull Context context) {
        try {
            WorkManager.getInstance(context).cancelUniqueWork(PERIODIC_WORK_NAME);
            WorkManager.getInstance(context).cancelUniqueWork(ONE_TIME_WORK_NAME);
            log.info("LucentBackgroundSyncWorker cancelled");
        } catch (Throwable t) {
            log.warn("Failed cancelling LucentBackgroundSyncWorker: {}", t.getMessage());
        }
    }

    /**
     * Registers the recurring periodic background sync (every 6 hours on connected network).
     */
    public static void schedule(@NonNull Context context) {
        try {
            Constraints constraints = new Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build();

            PeriodicWorkRequest periodicWork = new PeriodicWorkRequest.Builder(
                    LucentBackgroundSyncWorker.class,
                    6, TimeUnit.HOURS)
                    .setConstraints(constraints)
                    .build();

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                    PERIODIC_WORK_NAME,
                    ExistingPeriodicWorkPolicy.UPDATE,
                    periodicWork);

            log.info("LucentBackgroundSyncWorker: Scheduled periodic work every 6 hours");
        } catch (Throwable t) {
            log.warn("Failed scheduling LucentBackgroundSyncWorker: {}", t.getMessage());
        }
    }

    /**
     * Enqueues an immediate one-time background sync when the app is backgrounded or network reconnects.
     */
    public static void runOnce(@NonNull Context context) {
        try {
            Constraints constraints = new Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build();

            OneTimeWorkRequest work = new OneTimeWorkRequest.Builder(LucentBackgroundSyncWorker.class)
                    .setConstraints(constraints)
                    .build();

            WorkManager.getInstance(context).enqueueUniqueWork(
                    ONE_TIME_WORK_NAME,
                    ExistingWorkPolicy.REPLACE,
                    work);

            log.info("LucentBackgroundSyncWorker: Enqueued one-time sync");
        } catch (Throwable t) {
            log.warn("Failed enqueueing one-time LucentBackgroundSyncWorker: {}", t.getMessage());
        }
    }
}
