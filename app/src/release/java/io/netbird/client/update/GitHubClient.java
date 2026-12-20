package io.netbird.client.update;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * The updater's own network code: one GET of this project's latest GitHub release. The APK itself is
 * fetched by the system DownloadManager, see {@link UpdateController}.
 */
final class GitHubClient {

    static final String LATEST_URL =
            "https://api.github.com/repos/Starzark/android-client-autoconnect/releases/latest";

    private static final int CONNECT_TIMEOUT_MS = 15_000;
    private static final int READ_TIMEOUT_MS = 30_000;
    private static final int MAX_JSON_BYTES = 1 << 20;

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
