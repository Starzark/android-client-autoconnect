package io.netbird.client.update;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * The updater's own settings and the release it last found, kept in a private preferences file.
 */
final class UpdatePrefs {

    private static final String FILE = "updater";
    private static final String KEY_AUTO = "auto_check";
    private static final String KEY_TAG = "offer_tag";
    private static final String KEY_URL = "offer_url";
    private static final String KEY_SIZE = "offer_size";
    private static final String KEY_DOWNLOAD = "download_id";
    private static final String KEY_NOTIFIED = "notified_tag";

    private final SharedPreferences prefs;

    UpdatePrefs(Context context) {
        prefs = context.getApplicationContext().getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    /** @return whether the daily background check is on; true until the user turns it off */
    boolean isAutoCheck() {
        return prefs.getBoolean(KEY_AUTO, true);
    }

    /**
     * Turns the daily background check on or off.
     *
     * @param on the new value
     */
    void setAutoCheck(boolean on) {
        prefs.edit().putBoolean(KEY_AUTO, on).apply();
    }

    /**
     * Remembers the release that is on offer so the screen can show it without another request.
     *
     * @param tag the release tag
     * @param url the APK download URL
     * @param size the APK size in bytes
     */
    void saveOffer(String tag, String url, long size) {
        prefs.edit().putString(KEY_TAG, tag).putString(KEY_URL, url).putLong(KEY_SIZE, size).apply();
    }

    /** Forgets the offered release. */
    void clearOffer() {
        prefs.edit().remove(KEY_TAG).remove(KEY_URL).remove(KEY_SIZE).apply();
    }

    /** @return the offered release tag, or null */
    String offerTag() {
        return prefs.getString(KEY_TAG, null);
    }

    /** @return the offered APK URL, or null */
    String offerUrl() {
        return prefs.getString(KEY_URL, null);
    }

    /** @return the offered APK size in bytes, or 0 */
    long offerSize() {
        return prefs.getLong(KEY_SIZE, 0);
    }

    /** @return the DownloadManager id of the running or finished download, or -1 */
    long downloadId() {
        return prefs.getLong(KEY_DOWNLOAD, -1);
    }

    /**
     * Remembers the DownloadManager id so a finished download is found again after the process died.
     *
     * @param id the id, or -1 to forget it
     */
    void setDownloadId(long id) {
        prefs.edit().putLong(KEY_DOWNLOAD, id).apply();
    }

    /** @return the last tag the user was notified about, or null */
    String notifiedTag() {
        return prefs.getString(KEY_NOTIFIED, null);
    }

    /**
     * Records that the user was notified about a tag, so the daily check does not repeat it.
     *
     * @param tag the tag that was announced
     */
    void setNotifiedTag(String tag) {
        prefs.edit().putString(KEY_NOTIFIED, tag).apply();
    }
}
