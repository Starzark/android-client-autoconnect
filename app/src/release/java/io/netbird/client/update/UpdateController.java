package io.netbird.client.update;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.StringRes;

import org.json.JSONException;

import java.io.File;
import java.io.IOException;
import java.util.concurrent.CopyOnWriteArraySet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import io.netbird.client.R;

/**
 * Holds what the update screen shows and runs the check, download and verification on a worker
 * thread. It lives for the process, so the screen can be rotated or left while a download runs.
 */
final class UpdateController {

    /** Where the update flow stands. */
    enum State { IDLE, CHECKING, UP_TO_DATE, AVAILABLE, DOWNLOADING, VERIFYING, READY, INSTALLING, ERROR }

    /** Told on the main thread whenever the state changes. */
    interface Listener {
        void onUpdateStateChanged();
    }

    private static final UpdateController INSTANCE = new UpdateController();

    private final Handler main = new Handler(Looper.getMainLooper());
    // shortcut: one thread runs check, download and install in turn; a stalled download delays a check, fine for a manual screen.
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final CopyOnWriteArraySet<Listener> listeners = new CopyOnWriteArraySet<>();

    private volatile State state = State.IDLE;
    private volatile int progress;
    private volatile String tag;
    private volatile long sizeBytes;
    private volatile int errorRes;
    private volatile String errorDetail;
    private volatile File readyFile;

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

    void addListener(Listener l) { listeners.add(l); }

    void removeListener(Listener l) { listeners.remove(l); }

    /**
     * Loads the release found by an earlier check, if it is still newer than the installed app, so
     * the screen can offer it without asking GitHub again.
     *
     * @param context any context
     */
    synchronized void restore(Context context) {
        if (state != State.IDLE) return;
        UpdatePrefs prefs = new UpdatePrefs(context);
        String offered = prefs.offerTag();
        if (offered != null && UpdateLogic.isNewer(offered, ApkVerifier.installedVersionName(context))) {
            tag = offered;
            sizeBytes = prefs.offerSize();
            state = State.AVAILABLE;
        } else if (offered != null) {
            prefs.clearOffer();
        }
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
                if (UpdateLogic.shouldOffer(release, installed)) {
                    ReleaseInfo.Asset asset = UpdateLogic.selectApk(release);
                    prefs.saveOffer(release.tag, asset.url, asset.size);
                    tag = release.tag;
                    sizeBytes = asset.size;
                    set(State.AVAILABLE);
                } else {
                    prefs.clearOffer();
                    set(State.UP_TO_DATE);
                }
            } catch (IOException | JSONException | RuntimeException e) {
                fail(R.string.update_error_network, null);
            }
        });
    }

    /**
     * Downloads the offered release and verifies it. Ends in READY, or in ERROR with the file deleted.
     *
     * @param context any context
     */
    void download(Context context) {
        Context app = context.getApplicationContext();
        UpdatePrefs prefs = new UpdatePrefs(app);
        String offeredTag = prefs.offerTag();
        String url = prefs.offerUrl();
        long size = prefs.offerSize();
        synchronized (this) {
            if (isBusy() || offeredTag == null || url == null || UpdateLogic.parseVersion(offeredTag) == null) return;
            tag = offeredTag;
            sizeBytes = size;
            progress = 0;
            set(State.DOWNLOADING);
        }
        io.execute(() -> {
            File dir = new File(app.getCacheDir(), "updates");
            File done = new File(dir, "update-" + offeredTag + ".apk");
            File part = new File(dir, "update-" + offeredTag + ".apk.part");
            try {
                prepareDir(dir, done.getName(), part.getName());
                if (!done.exists()) {
                    GitHubClient.download(url, part, userAgent(app), size, (d, total) -> {
                        progress = total > 0 ? (int) (d * 100 / total) : -1;
                        notifyListeners();
                    });
                    if (!part.renameTo(done)) throw new IOException("Cannot rename " + part);
                }
                set(State.VERIFYING);
                UpdateLogic.Verdict verdict = ApkVerifier.verify(app, done);
                if (verdict != UpdateLogic.Verdict.OK) {
                    reject(app, done, verdict);
                    return;
                }
                readyFile = done;
                set(State.READY);
            } catch (IOException | RuntimeException e) {
                fail(R.string.update_error_network, null);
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
                reject(app, file, verdict);
                return;
            }
            try {
                UpdateInstaller.commit(app, file);
            } catch (IOException | RuntimeException e) {
                fail(R.string.update_error_install, e.getMessage());
            }
        });
    }

    /**
     * Applies the outcome the system installer reported for the session.
     *
     * @param status a {@code PackageInstaller.STATUS_*} value
     * @param message the installer's message, may be null
     * @param userCancelled whether the user declined the confirmation
     */
    void onInstallResult(int status, String message, boolean userCancelled) {
        if (userCancelled) {
            set(readyFile != null && readyFile.exists() ? State.READY : State.IDLE);
        } else if (status == android.content.pm.PackageInstaller.STATUS_SUCCESS) {
            set(State.UP_TO_DATE);
        } else {
            fail(R.string.update_error_install, message);
        }
    }

    private void reject(Context app, File file, UpdateLogic.Verdict verdict) {
        if (!file.delete()) file.deleteOnExit();
        readyFile = null;
        int res = verdict == UpdateLogic.Verdict.NOT_NEWER
                ? R.string.update_error_not_newer : R.string.update_error_rejected;
        UpdateNotifier.notifyRejected(app, res);
        fail(res, null);
    }

    private void prepareDir(File dir, String keepDone, String keepPart) throws IOException {
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("Cannot create " + dir);
        File[] old = dir.listFiles();
        if (old == null) return;
        for (File f : old) {
            if (!f.getName().equals(keepDone) && !f.getName().equals(keepPart) && !f.delete()) {
                f.deleteOnExit();
            }
        }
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
