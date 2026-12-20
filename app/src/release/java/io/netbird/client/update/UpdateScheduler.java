package io.netbird.client.update;

import android.content.Context;

import androidx.work.Constraints;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;

import java.util.concurrent.TimeUnit;

/**
 * Keeps the daily check scheduled exactly when the user setting is on.
 */
final class UpdateScheduler {

    private static final String WORK_NAME = "nb-update-check";

    private UpdateScheduler() {
    }

    /**
     * Schedules the daily check, needing a network connection, or cancels it, following the setting.
     *
     * @param context any context
     */
    static void apply(Context context) {
        WorkManager wm = WorkManager.getInstance(context);
        if (new UpdatePrefs(context).isAutoCheck()) {
            wm.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP,
                    new PeriodicWorkRequest.Builder(UpdateCheckWorker.class, 1, TimeUnit.DAYS)
                            .setConstraints(new Constraints.Builder()
                                    .setRequiredNetworkType(NetworkType.CONNECTED).build())
                            .build());
        } else {
            wm.cancelUniqueWork(WORK_NAME);
        }
    }
}
