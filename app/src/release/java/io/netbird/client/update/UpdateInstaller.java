package io.netbird.client.update;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.os.Build;
import android.util.Log;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * Streams a verified APK into a {@link PackageInstaller} session. The session's results come back to
 * {@link UpdateInstallReceiver}, a receiver with no screen of its own; the system then asks the user to confirm.
 */
final class UpdateInstaller {

    /** Action of the broadcast the installer sends back to {@link UpdateInstallReceiver}. */
    static final String ACTION_INSTALL_STATUS = "io.netbird.client.update.INSTALL_STATUS";

    private UpdateInstaller() {
    }

    /**
     * Writes the file into a new install session and commits it.
     *
     * @param context any context
     * @param apk the verified APK
     * @throws IOException if the session cannot be created or written
     */
    static void commit(Context context, File apk) throws IOException {
        PackageInstaller installer = context.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params =
                new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setAppPackageName(context.getPackageName());
        int id = installer.createSession(params);
        Log.d("NBUpdater", "install: created session " + id);
        try (PackageInstaller.Session session = installer.openSession(id)) {
            try (InputStream in = new FileInputStream(apk);
                 OutputStream out = session.openWrite("update.apk", 0, apk.length())) {
                byte[] buf = new byte[64 * 1024];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                session.fsync(out);
            }
            Intent back = new Intent(context, UpdateInstallReceiver.class).setAction(ACTION_INSTALL_STATUS);
            // The system fills the status and the confirmation intent into this intent, so it has to be mutable.
            int flags = PendingIntent.FLAG_UPDATE_CURRENT
                    | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
            Log.d("NBUpdater", "install: session " + id + " written (" + apk.length() + " bytes), committing");
            session.commit(PendingIntent.getBroadcast(context, id, back, flags).getIntentSender());
        } catch (IOException | RuntimeException e) {
            installer.abandonSession(id);
            throw e;
        }
    }
}
