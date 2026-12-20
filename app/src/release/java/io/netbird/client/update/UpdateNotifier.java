package io.netbird.client.update;

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.annotation.StringRes;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import io.netbird.client.R;

/**
 * The two notifications the updater posts: an update is available, and a download was rejected.
 */
final class UpdateNotifier {

    private static final String CHANNEL = "app_updates";
    private static final int ID_AVAILABLE = 0x7570;
    private static final int ID_REJECTED = 0x7571;
    private static final int ID_READY = 0x7572;

    private UpdateNotifier() {
    }

    /**
     * Announces a new release, with an Update action that opens the update screen and starts the download.
     *
     * @param context any context
     * @param tag the release tag
     */
    static void notifyAvailable(Context context, String tag) {
        if (!canNotify(context)) return;
        PendingIntent open = PendingIntent.getActivity(context, 1,
                UpdateActivity.intent(context, false), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        PendingIntent update = PendingIntent.getActivity(context, 2,
                UpdateActivity.intent(context, true), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        NotificationCompat.Builder b = builder(context)
                .setContentTitle(context.getString(R.string.update_notification_title, tag))
                .setContentText(context.getString(R.string.update_notification_text))
                .setContentIntent(open)
                .addAction(0, context.getString(R.string.update_action_update), update);
        NotificationManagerCompat.from(context).notify(ID_AVAILABLE, b.build());
    }

    /**
     * Tells the user a downloaded and verified update is waiting to be installed.
     *
     * @param context any context
     * @param tag the release tag
     */
    static void notifyReady(Context context, String tag) {
        if (!canNotify(context)) return;
        PendingIntent open = PendingIntent.getActivity(context, 1,
                UpdateActivity.intent(context, false), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        NotificationCompat.Builder b = builder(context)
                .setContentTitle(context.getString(R.string.update_notification_ready_title, tag))
                .setContentText(context.getString(R.string.update_notification_ready_text))
                .setContentIntent(open);
        NotificationManagerCompat.from(context).notify(ID_READY, b.build());
    }

    /**
     * Offers the system's install confirmation as a notification, for when the update screen was left
     * while the installer was preparing.
     *
     * @param context any context
     * @param tag the release tag
     * @param confirm the system's confirmation screen
     */
    static void notifyConfirm(Context context, String tag, Intent confirm) {
        if (!canNotify(context)) return;
        PendingIntent open = PendingIntent.getActivity(context, 3, confirm,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        NotificationCompat.Builder b = builder(context)
                .setContentTitle(context.getString(R.string.update_notification_ready_title, tag))
                .setContentText(context.getString(R.string.update_notification_ready_text))
                .setContentIntent(open);
        NotificationManagerCompat.from(context).notify(ID_READY, b.build());
    }

    /**
     * Tells the user a downloaded file was deleted instead of installed.
     *
     * @param context any context
     * @param reason the string resource explaining why
     */
    static void notifyRejected(Context context, @StringRes int reason) {
        if (!canNotify(context)) return;
        PendingIntent open = PendingIntent.getActivity(context, 1,
                UpdateActivity.intent(context, false), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        NotificationCompat.Builder b = builder(context)
                .setContentTitle(context.getString(R.string.update_notification_rejected_title))
                .setContentText(context.getString(reason))
                .setStyle(new NotificationCompat.BigTextStyle().bigText(context.getString(reason)))
                .setContentIntent(open);
        NotificationManagerCompat.from(context).notify(ID_REJECTED, b.build());
    }

    private static NotificationCompat.Builder builder(Context context) {
        NotificationManager nm = context.getSystemService(NotificationManager.class);
        if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(new NotificationChannel(CHANNEL,
                    context.getString(R.string.update_notification_channel), NotificationManager.IMPORTANCE_DEFAULT));
        }
        return new NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_update)
                .setAutoCancel(true);
    }

    private static boolean canNotify(Context context) {
        return Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
    }
}
