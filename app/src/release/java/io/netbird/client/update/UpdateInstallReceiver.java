package io.netbird.client.update;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.util.Log;

import androidx.core.content.IntentCompat;

/**
 * Receives the results of the install session. It has no screen: it passes the status to
 * {@link UpdateController}, which ignores it unless this process started the install, so the success
 * message that arrives after the app was replaced does nothing.
 */
public final class UpdateInstallReceiver extends BroadcastReceiver {

    /**
     * Handles one installer status.
     *
     * @param context receiver context
     * @param intent the status broadcast from {@link PackageInstaller}
     */
    @Override
    public void onReceive(Context context, Intent intent) {
        if (!UpdateInstaller.ACTION_INSTALL_STATUS.equals(intent.getAction())) return;
        int status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        String message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
        Log.d("NBUpdater", "install status: session=" + intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1)
                + " status=" + status + " message=" + message);
        UpdateController.get().onInstallStatus(context.getApplicationContext(), status, message,
                IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent.class));
    }
}
