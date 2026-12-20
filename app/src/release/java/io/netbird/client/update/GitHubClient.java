package io.netbird.client.update;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * The updater's only network code: one GET of this project's latest GitHub release and the download
 * of its APK. GitHub answers the download with a redirect to its own asset storage; that is the one
 * other host a request can reach.
 */
final class GitHubClient {

    static final String LATEST_URL =
            "https://api.github.com/repos/Starzark/android-client-autoconnect/releases/latest";

    private static final int CONNECT_TIMEOUT_MS = 15_000;
    private static final int READ_TIMEOUT_MS = 30_000;
    private static final int MAX_JSON_BYTES = 1 << 20;

    /** Receives download progress. */
    interface ProgressListener {
        /**
         * @param done bytes on disk so far
         * @param total expected size in bytes, or 0 if unknown
         */
        void onProgress(long done, long total);
    }

    private GitHubClient() {
    }

    /**
     * Fetches the latest published release.
     *
     * @param userAgent value for the User-Agent header, which the GitHub API requires
     * @return the release, or null if the project has none yet (HTTP 404)
     * @throws IOException on a network error or an unexpected HTTP status
     * @throws JSONException if the answer is not the expected JSON
     */
    static ReleaseInfo fetchLatest(String userAgent) throws IOException, JSONException {
        HttpURLConnection c = open(LATEST_URL, userAgent);
        c.setRequestProperty("Accept", "application/vnd.github+json");
        try {
            int code = c.getResponseCode();
            if (code == HttpURLConnection.HTTP_NOT_FOUND) return null;
            if (code != HttpURLConnection.HTTP_OK) throw new IOException("GitHub answered HTTP " + code);
            return parse(readAll(c.getInputStream()));
        } finally {
            c.disconnect();
        }
    }

    /**
     * Reads the release fields the updater needs out of GitHub's JSON.
     *
     * @param json the body of a "release" API response
     * @return the parsed release
     * @throws JSONException if a required field is missing
     */
    static ReleaseInfo parse(String json) throws JSONException {
        JSONObject o = new JSONObject(json);
        List<ReleaseInfo.Asset> assets = new ArrayList<>();
        JSONArray arr = o.optJSONArray("assets");
        if (arr != null) {
            for (int i = 0; i < arr.length(); i++) {
                JSONObject a = arr.getJSONObject(i);
                assets.add(new ReleaseInfo.Asset(
                        a.optString("name", null), a.optString("browser_download_url", null), a.optLong("size", 0)));
            }
        }
        return new ReleaseInfo(o.getString("tag_name"), o.optBoolean("draft", false),
                o.optBoolean("prerelease", false), assets);
    }

    /**
     * Downloads an APK, continuing a partial file if one is there. The URL must lie under
     * {@link UpdateLogic#DOWNLOAD_PREFIX}, and the connection must still be HTTPS after redirects.
     *
     * @param url the asset URL
     * @param part the file to write to; kept on failure so a retry can resume
     * @param userAgent value for the User-Agent header
     * @param expectedSize the size GitHub reported, used for progress and a final length check; 0 skips the check
     * @param listener progress callback, may be null
     * @throws IOException on a network error, a refused URL or a wrong final size
     */
    static void download(String url, File part, String userAgent, long expectedSize,
                         ProgressListener listener) throws IOException {
        if (url == null || !url.startsWith(UpdateLogic.DOWNLOAD_PREFIX)) {
            throw new IOException("Refusing to download from " + url);
        }
        long have = part.exists() ? part.length() : 0;
        if (expectedSize > 0 && have > expectedSize) {
            if (!part.delete()) throw new IOException("Cannot reset " + part);
            have = 0;
        }
        HttpURLConnection c = open(url, userAgent);
        if (have > 0) c.setRequestProperty("Range", "bytes=" + have + "-");
        try {
            int code = c.getResponseCode();
            if (!"https".equals(c.getURL().getProtocol())) throw new IOException("Download left HTTPS");
            boolean append = code == HttpURLConnection.HTTP_PARTIAL;
            if (code != HttpURLConnection.HTTP_OK && !append) {
                if (code == 416 && !part.delete()) throw new IOException("Cannot reset " + part);
                throw new IOException("Download answered HTTP " + code);
            }
            long done = append ? have : 0;
            try (InputStream in = c.getInputStream(); OutputStream out = new FileOutputStream(part, append)) {
                byte[] buf = new byte[64 * 1024];
                int n;
                long lastReport = 0;
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                    done += n;
                    long now = System.currentTimeMillis();
                    if (listener != null && now - lastReport > 250) {
                        lastReport = now;
                        listener.onProgress(done, expectedSize);
                    }
                }
            }
            if (listener != null) listener.onProgress(done, expectedSize);
            if (expectedSize > 0 && part.length() != expectedSize) {
                if (!part.delete()) throw new IOException("Cannot reset " + part);
                throw new IOException("Downloaded " + part.length() + " bytes, expected " + expectedSize);
            }
        } finally {
            c.disconnect();
        }
    }

    private static HttpURLConnection open(String url, String userAgent) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(CONNECT_TIMEOUT_MS);
        c.setReadTimeout(READ_TIMEOUT_MS);
        c.setRequestProperty("User-Agent", userAgent);
        return c;
    }

    private static String readAll(InputStream in) throws IOException {
        try (InputStream is = in) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = is.read(buf)) > 0) {
                out.write(buf, 0, n);
                if (out.size() > MAX_JSON_BYTES) throw new IOException("Release answer too large");
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }
}
