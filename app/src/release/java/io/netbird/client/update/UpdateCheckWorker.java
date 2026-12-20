package io.netbird.client.update;

import android.content.Context;

import android.util.Log;

import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import org.json.JSONException;

import java.io.IOException;

/**
 * The daily check: asks GitHub for the latest release and, if it is newer, notifies the user once.
 * It never downloads anything; that happens on the update screen.
 */
public final class UpdateCheckWorker extends Worker {

    public UpdateCheckWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    /**
     * Runs one check.
     *
     * @return success, or retry after a network error
     */
    @NonNull
    @Override
    public Result doWork() {
        Context context = getApplicationContext();
        UpdatePrefs prefs = new UpdatePrefs(context);
        if (!prefs.isAutoCheck()) return Result.success();
        try {
            ReleaseInfo release = GitHubClient.fetchLatest("NB-AutoConnect/" + ApkVerifier.installedVersionName(context));
            Log.d("NBUpdater", "daily check: latest=" + (release == null ? "none" : release.tag)
                    + " installed=" + ApkVerifier.installedVersionName(context)
                    + " offer=" + UpdateLogic.shouldOffer(release, ApkVerifier.installedVersionName(context)));
            if (UpdateLogic.shouldOffer(release, ApkVerifier.installedVersionName(context))) {
                ReleaseInfo.Asset asset = UpdateLogic.selectApk(release);
                UpdateController.recordOffer(context, release.tag, asset.url, asset.size);
                if (!release.tag.equals(prefs.notifiedTag())) {
                    UpdateNotifier.notifyAvailable(context, release.tag);
                    prefs.setNotifiedTag(release.tag);
                }
            }
            return Result.success();
        } catch (IOException e) {
            Log.w("NBUpdater", "daily check failed, will retry: " + e);
            return Result.retry();
        } catch (JSONException e) {
            Log.w("NBUpdater", "daily check: unreadable answer: " + e);
            return Result.success();
        }
    }
}
