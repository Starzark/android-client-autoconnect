package io.netbird.client.update;

import android.app.DownloadManager;
import android.content.Context;
import android.content.Intent;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.util.Log;

import androidx.annotation.StringRes;

import org.json.JSONException;

import java.io.File;
import java.io.IOException;
import java.util.concurrent.CopyOnWriteArraySet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import io.netbird.client.R;

/**
 * Holds what the update screen shows and runs the check, the download and the verification. The APK
 * is downloaded by the system DownloadManager, so the download survives this process: its id is kept
 * in {@link UpdatePrefs}, and the result is picked up from the completion broadcast or, at the
 * latest, when the update screen is opened again.
 */
final class UpdateController {

    /** Where the update flow stands. */
    enum State { IDLE, CHECKING, UP_TO_DATE, AVAILABLE, DOWNLOADING, VERIFYING, READY, INSTALLING, ERROR }

    /** Told on the main thread whenever the state changes. */
    interface Listener {
        void onUpdateStateChanged();
    }

    private static final UpdateController INSTANCE = new UpdateController();
    private static final String TAG = "NBUpdater";
    private static final String TAG = "NBUpdater";
    private static final String DOWNLOAD_DIR = "updates";
    private static final long POLL_MS = 500;

    private final Handler main = new Handler(Looper.getMainLooper());
    // shortcut: one thread runs check, verify and install in turn; a long verify delays a check, fine for a manual screen.
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final CopyOnWriteArraySet<Listener> listeners = new CopyOnWriteArraySet<>();

    private volatile State state = State.IDLE;
    private volatile int progress = -1;
    private volatile String tag;
    private volatile long sizeBytes;
    private volatile int errorRes;
    private volatile String errorDetail;
    private volatile File readyFile;
    private volatile int lastLoggedDecile = -1;

    private UpdateController() {
    }

    /** @return the shared controller */
    static UpdateController get() {
        return INSTANCE;
    }

    State state() { return state; }

    /** @return download progress in percent, or -1 while the size is unknown */
    int progress() { return progress; }

    /** @return the tag on offer, or null */
    String tag() { return tag; }

    /** @return the size of the offered APK in bytes */
    long sizeBytes() { return sizeBytes; }

    /** @return the string resource describing the last error */
    @StringRes int errorRes() { return errorRes; }

    /** @return text for the "%1$s" in the error string, or null */
    String errorDetail() { return errorDetail; }

    /** @return true while at least one update screen is showing */
    boolean hasListeners() { return !listeners.isEmpty(); }

    void addListener(Listener l) { listeners.add(l); }

    void removeListener(Listener l) { listeners.remove(l); }

    /**
     * Loads what an earlier check found, and what the DownloadManager did since, so the screen can
     * pick up a running or finished download. An offer that is no longer newer than the installed app
     * is dropped together with its download.
     *
     * @param context any context
     */
    void restore(Context context) {
        Context app = context.getApplicationContext();
        UpdatePrefs prefs = new UpdatePrefs(app);
        synchronized (this) {
            if (state != State.IDLE) return;
            String offered = prefs.offerTag();
            if (offered == null || !UpdateLogic.isNewer(offered, ApkVerifier.installedVersionName(app))) {
                if (offered != null || prefs.downloadId() >= 0) io.execute(() -> discard(app));
                return;
            }
            tag = offered;
            sizeBytes = prefs.offerSize();
            if (prefs.downloadId() >= 0) {
                progress = -1;
                state = State.DOWNLOADING;
                io.execute(() -> syncDownload(app));
            } else {
                state = State.AVAILABLE;
            }
        }
        notifyListeners();
    }

    /**
     * Stores the release on offer. A download that belongs to an older offer is removed first, so its
     * file can never be mistaken for the new one.
     *
     * @param context any context
     * @param newTag the release tag
     * @param url the APK URL
     * @param size the APK size in bytes
     */
    static void recordOffer(Context context, String newTag, String url, long size) {
        Context app = context.getApplicationContext();
        UpdatePrefs prefs = new UpdatePrefs(app);
        if (!newTag.equals(prefs.offerTag())) INSTANCE.discard(app);
        prefs.saveOffer(newTag, url, size);
    }

    /**
     * Looks at the download again; called when the screen comes back, since polling stops while it is away.
     *
     * @param context any context
     */
    void refresh(Context context) {
        Context app = context.getApplicationContext();
        if (state == State.DOWNLOADING) io.execute(() -> syncDownload(app));
    }

    /**
     * Asks GitHub for the latest release.
     *
     * @param context any context
     */
    void checkNow(Context context) {
        Context app = context.getApplicationContext();
        synchronized (this) {
            if (isBusy()) return;
            set(State.CHECKING);
        }
        io.execute(() -> {
            try {
                ReleaseInfo release = GitHubClient.fetchLatest(userAgent(app));
                String installed = ApkVerifier.installedVersionName(app);
                UpdatePrefs prefs = new UpdatePrefs(app);
                Log.d(TAG, "check: latest=" + (release == null ? "none" : release.tag
                        + (release.prerelease ? " (prerelease)" : "") + (release.draft ? " (draft)" : ""))
                        + " installed=" + installed + " offer=" + UpdateLogic.shouldOffer(release, installed));
                if (UpdateLogic.shouldOffer(release, installed)) {
                    ReleaseInfo.Asset asset = UpdateLogic.selectApk(release);
                    recordOffer(app, release.tag, asset.url, asset.size);
                    tag = release.tag;
                    sizeBytes = asset.size;
                    set(prefs.downloadId() >= 0 ? State.DOWNLOADING : State.AVAILABLE);
                    if (state == State.DOWNLOADING) syncDownload(app);
                } else {
                    discard(app);
                    set(State.UP_TO_DATE);
                }
            } catch (IOException | JSONException | RuntimeException e) {
                Log.w(TAG, "check failed: " + e);
                fail(R.string.update_error_network, null);
            }
        });
    }

    /**
     * Hands the offered release to the DownloadManager. The result is handled by
     * {@link #onDownloadComplete} or by polling while the screen is open.
     *
     * @param context any context
     */
    void download(Context context) {
        Context app = context.getApplicationContext();
        UpdatePrefs prefs = new UpdatePrefs(app);
        String offeredTag = prefs.offerTag();
        String url = prefs.offerUrl();
        String name = UpdateLogic.downloadFileName(offeredTag);
        synchronized (this) {
            if (isBusy() || name == null || !UpdateLogic.isAllowedDownloadUrl(url)) return;
            tag = offeredTag;
            sizeBytes = prefs.offerSize();
            progress = -1;
            set(State.DOWNLOADING);
        }
        io.execute(() -> {
            try {
                File dir = app.getExternalFilesDir(DOWNLOAD_DIR);
                if (dir == null) {
                    fail(R.string.update_error_install, "no storage available");
                    return;
                }
                DownloadManager dm = app.getSystemService(DownloadManager.class);
                File target = new File(dir, name);
                long existing = prefs.downloadId();
                if (existing >= 0 && statusOf(dm, existing) == DownloadManager.STATUS_SUCCESSFUL && target.exists()) {
                    Log.d(TAG, "download: id=" + existing + " already finished, verifying");
                    syncDownload(app);
                    return;
                }
                discard(app);
                dir.mkdirs();
                DownloadManager.Request request = new DownloadManager.Request(Uri.parse(url))
                        .setTitle(app.getString(R.string.app_name) + " " + offeredTag)
                        .setMimeType("application/vnd.android.package-archive")
                        .addRequestHeader("User-Agent", userAgent(app))
                        .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
                        .setDestinationInExternalFilesDir(app, DOWNLOAD_DIR, name);
                long id = dm.enqueue(request);
                prefs.setDownloadId(id);
                lastLoggedDecile = -1;
                Log.d(TAG, "download: enqueued id=" + id + " tag=" + offeredTag + " size=" + size + " file=" + name);
                scheduleSync(app);
            } catch (RuntimeException e) {
                Log.w(TAG, "download: could not start: " + e);
                fail(R.string.update_error_network, null);
            }
        });
    }

    /**
     * Called when the DownloadManager says a download finished, also if this process was started for it.
     *
     * @param context any context
     * @param done run when the work is finished, for example to end a goAsync broadcast
     */
    void onDownloadComplete(Context context, Runnable done) {
        Context app = context.getApplicationContext();
        io.execute(() -> {
            try {
                syncDownload(app);
            } finally {
                done.run();
            }
        });
    }

    /**
     * Verifies the downloaded file once more and hands it to the system installer, which asks the user to confirm.
     *
     * @param context any context
     */
    void install(Context context) {
        Context app = context.getApplicationContext();
        File file = readyFile;
        synchronized (this) {
            if (state != State.READY || file == null || !file.exists()) return;
            set(State.INSTALLING);
        }
        io.execute(() -> {
            UpdateLogic.Verdict verdict = ApkVerifier.verify(app, file);
            if (verdict != UpdateLogic.Verdict.OK) {
                reject(app, verdict);
                return;
            }
            try {
                UpdateInstaller.commit(app, file);
            } catch (IOException | RuntimeException e) {
                Log.w(TAG, "install: session failed: " + e);
                fail(R.string.update_error_install, e.getMessage());
            }
        });
    }

    /**
     * Applies a status the system installer reported for the session this process started. A status
     * that arrives while no install is running here, for example the success message that reaches the
     * new process after the app was replaced, is logged and ignored and never opens any screen.
     *
     * @param app the application context
     * @param status a {@code PackageInstaller.STATUS_*} value
     * @param message the installer's message, may be null
     * @param confirm the system's confirmation screen for {@code STATUS_PENDING_USER_ACTION}, may be null
     */
    void onInstallStatus(Context app, int status, String message, Intent confirm) {
        if (state != State.INSTALLING) {
            Log.d(TAG, "install status " + status + " ignored: no install in progress in this process");
            return;
        }
        switch (status) {
            case android.content.pm.PackageInstaller.STATUS_PENDING_USER_ACTION:
                if (confirm == null) {
                    fail(R.string.update_error_install, message);
                } else if (hasListeners()) {
                    confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    app.startActivity(confirm);
                } else {
                    UpdateNotifier.notifyConfirm(app, tag, confirm);
                }
                break;
            case android.content.pm.PackageInstaller.STATUS_SUCCESS:
                set(State.UP_TO_DATE);
                break;
            case android.content.pm.PackageInstaller.STATUS_FAILURE_ABORTED:
                set(readyFile != null && readyFile.exists() ? State.READY : State.IDLE);
                break;
            default:
                fail(R.string.update_error_install, message);
                break;
        }
    }

    /**
     * Reads the DownloadManager's record of the current download and moves the state along: progress
     * while it runs, verification when it succeeded, an error when it failed. Runs on the worker thread.
     */
    private void syncDownload(Context app) {
        UpdatePrefs prefs = new UpdatePrefs(app);
        long id = prefs.downloadId();
        String offered = prefs.offerTag();
        String name = UpdateLogic.downloadFileName(offered);
        File dir = app.getExternalFilesDir(DOWNLOAD_DIR);
        if (id < 0 || name == null || dir == null) return;
        tag = offered;
        sizeBytes = prefs.offerSize();

        DownloadManager dm = app.getSystemService(DownloadManager.class);
        try (Cursor c = dm.query(new DownloadManager.Query().setFilterById(id))) {
            if (c == null || !c.moveToFirst()) {
                Log.d(TAG, "download: id=" + id + " is gone from the DownloadManager");
                prefs.setDownloadId(-1);
                if (state == State.DOWNLOADING) set(State.AVAILABLE);
                return;
            }
            int status = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
            if (status == DownloadManager.STATUS_SUCCESSFUL) {
                Log.d(TAG, "download: id=" + id + " completed, status=SUCCESSFUL");
                verifyDownloaded(app, new File(dir, name));
            } else if (status == DownloadManager.STATUS_FAILED) {
                Log.w(TAG, "download: id=" + id + " completed, status=FAILED reason="
                        + c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON)));
                discard(app);
                fail(R.string.update_error_network, null);
            } else {
                long total = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES));
                long sofar = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR));
                if (total <= 0) total = sizeBytes;
                progress = total > 0 ? (int) (sofar * 100 / total) : -1;
                if (progress / 10 > lastLoggedDecile) {
                    lastLoggedDecile = progress / 10;
                    Log.d(TAG, "download: id=" + id + " progress=" + progress + "% (" + sofar + "/" + total + " bytes)");
                }
                if (state != State.DOWNLOADING) state = State.DOWNLOADING;
                notifyListeners();
                scheduleSync(app);
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "download: sync failed: " + e);
            fail(R.string.update_error_network, null);
        }
    }

    private void verifyDownloaded(Context app, File file) {
        synchronized (this) {
            if (state == State.VERIFYING || state == State.READY || state == State.INSTALLING) return;
            set(State.VERIFYING);
        }
        if (!file.exists()) {
            Log.w(TAG, "verify: downloaded file is missing");
            discard(app);
            fail(R.string.update_error_network, null);
            return;
        }
        UpdateLogic.Verdict verdict = ApkVerifier.verify(app, file);
        if (verdict != UpdateLogic.Verdict.OK) {
            reject(app, verdict);
            return;
        }
        Log.d(TAG, "verify: OK, ready to install " + tag);
        readyFile = file;
        set(State.READY);
        if (!hasListeners()) UpdateNotifier.notifyReady(app, tag);
    }

    /** Checks on the download again shortly, but only while a screen is there to show the progress. */
    private void scheduleSync(Context app) {
        main.postDelayed(() -> {
            if (state == State.DOWNLOADING && hasListeners()) io.execute(() -> syncDownload(app));
        }, POLL_MS);
    }

    /** Deletes the file and the DownloadManager record, then tells the user. */
    private void reject(Context app, UpdateLogic.Verdict verdict) {
        Log.w(TAG, "verify: REJECTED (" + verdict + "), file deleted");
        discard(app);
        int res = verdict == UpdateLogic.Verdict.NOT_NEWER
                ? R.string.update_error_not_newer : R.string.update_error_rejected;
        UpdateNotifier.notifyRejected(app, res);
        fail(res, null);
    }

    /** Removes the current download, its file and any leftovers; forgets the id. */
    private void discard(Context app) {
        UpdatePrefs prefs = new UpdatePrefs(app);
        long id = prefs.downloadId();
        if (id >= 0) {
            try {
                app.getSystemService(DownloadManager.class).remove(id);
            } catch (RuntimeException ignored) {
                // The record is gone or the provider is unavailable; the files below are removed regardless.
            }
            prefs.setDownloadId(-1);
        }
        readyFile = null;
        File dir = app.getExternalFilesDir(DOWNLOAD_DIR);
        File[] files = dir == null ? null : dir.listFiles();
        if (files != null) {
            for (File f : files) {
                if (!f.delete()) f.deleteOnExit();
            }
        }
    }

    private int statusOf(DownloadManager dm, long id) {
        try (Cursor c = dm.query(new DownloadManager.Query().setFilterById(id))) {
            if (c != null && c.moveToFirst()) return c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
        }
        return -1;
    }

    private boolean isBusy() {
        State s = state;
        return s == State.CHECKING || s == State.DOWNLOADING || s == State.VERIFYING || s == State.INSTALLING;
    }

    private static String userAgent(Context context) {
        return "NB-AutoConnect/" + ApkVerifier.installedVersionName(context);
    }

    private void fail(@StringRes int res, String detail) {
        errorRes = res;
        errorDetail = detail;
        set(State.ERROR);
    }

    private void set(State s) {
        state = s;
        notifyListeners();
    }

    private void notifyListeners() {
        main.post(() -> {
            for (Listener l : listeners) l.onUpdateStateChanged();
        });
    }
}
