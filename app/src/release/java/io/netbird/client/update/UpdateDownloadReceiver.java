package io.netbird.client.update;

import android.app.DownloadManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * Picks up the DownloadManager's "download complete" broadcast for the update, verifies the file and,
 * if nobody is looking at the update screen, notifies the user that it is ready. The broadcast is
 * protected, so only the system can send it; the id is checked against the one this app started.
 */
public final class UpdateDownloadReceiver extends BroadcastReceiver {

    /**
     * Handles a finished download.
     *
     * @param context receiver context
     * @param intent the broadcast; anything but {@code ACTION_DOWNLOAD_COMPLETE} for our own download id is ignored
     */
    @Override
    public void onReceive(Context context, Intent intent) {
        if (!DownloadManager.ACTION_DOWNLOAD_COMPLETE.equals(intent.getAction())) return;
        long id = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1);
        if (id < 0 || id != new UpdatePrefs(context).downloadId()) return;
        PendingResult pending = goAsync();
        UpdateController.get().onDownloadComplete(context, pending::finish);
    }
}
