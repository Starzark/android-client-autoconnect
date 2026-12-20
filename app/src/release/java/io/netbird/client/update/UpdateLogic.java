package io.netbird.client.update;

import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The updater's decisions as pure functions: is a release newer, which asset to download, and
 * whether a downloaded file may be installed. Nothing here touches Android, so it is unit tested.
 */
final class UpdateLogic {

    /** Only files under this prefix are ever downloaded. */
    static final String DOWNLOAD_PREFIX =
            "https://github.com/Starzark/android-client-autoconnect/releases/download/";

    /** Why a downloaded file was accepted or turned away. */
    enum Verdict { OK, WRONG_PACKAGE, CERT_MISMATCH, NOT_NEWER }

    private static final Pattern TAG = Pattern.compile("^v?(\\d+)\\.(\\d+)\\.(\\d+)-ac\\.(\\d+)$");

    private UpdateLogic() {
    }

    /**
     * Tells whether a URL may be downloaded: only HTTPS files under this project's release downloads.
     *
     * @param url a download URL, may be null
     * @return true if the URL starts with {@link #DOWNLOAD_PREFIX}
     */
    static boolean isAllowedDownloadUrl(String url) {
        return url != null && url.startsWith(DOWNLOAD_PREFIX);
    }

    /**
     * Names the file a release is downloaded to. Only tags of the known scheme qualify, so the name
     * can never carry path characters.
     *
     * @param tag a release tag
     * @return the file name, or {@code null} if the tag does not follow the scheme
     */
    static String downloadFileName(String tag) {
        return parseVersion(tag) == null ? null : "update-" + tag.trim() + ".apk";
    }

    /**
     * Splits a release name such as {@code v0.6.5-ac.2} into its four numbers.
     *
     * @param name a release tag or an installed versionName
     * @return the numbers, or {@code null} if the name does not follow the {@code v<x>.<y>.<z>-ac.<n>} scheme
     */
    static int[] parseVersion(String name) {
        if (name == null) return null;
        Matcher m = TAG.matcher(name.trim());
        if (!m.matches()) return null;
        try {
            return new int[]{
                    Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)),
                    Integer.parseInt(m.group(3)), Integer.parseInt(m.group(4))};
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * Tells whether a release tag is newer than the installed version. The tag carries no
     * versionCode, so the two names are compared; an unreadable name on either side is never newer.
     *
     * @param releaseTag the tag of the release on GitHub
     * @param installedName the installed app's versionName
     * @return true only if both parse and the tag is strictly greater
     */
    static boolean isNewer(String releaseTag, String installedName) {
        int[] release = parseVersion(releaseTag);
        int[] installed = parseVersion(installedName);
        if (release == null || installed == null) return false;
        for (int i = 0; i < release.length; i++) {
            if (release[i] != installed[i]) return release[i] > installed[i];
        }
        return false;
    }

    /**
     * Picks the APK to download. The asset named after the tag wins; otherwise a lone
     * {@code .apk} is taken. Anything outside {@link #DOWNLOAD_PREFIX} is ignored.
     *
     * @param release the release to look in
     * @return the asset, or {@code null} if none qualifies or the choice is ambiguous
     */
    static ReleaseInfo.Asset selectApk(ReleaseInfo release) {
        ReleaseInfo.Asset only = null;
        int count = 0;
        for (ReleaseInfo.Asset a : release.assets) {
            if (a.name == null || a.url == null || !a.name.endsWith(".apk")) continue;
            if (!isAllowedDownloadUrl(a.url)) continue;
            if (a.name.equals("netbird-" + release.tag + ".apk")) return a;
            only = a;
            count++;
        }
        return count == 1 ? only : null;
    }

    /**
     * Decides whether a release should be offered to the user.
     *
     * @param release the latest release
     * @param installedName the installed app's versionName
     * @return true for a published, non-prerelease, newer release that has a usable APK
     */
    static boolean shouldOffer(ReleaseInfo release, String installedName) {
        return release != null && !release.draft && !release.prerelease
                && isNewer(release.tag, installedName) && selectApk(release) != null;
    }

    /**
     * Checks a downloaded APK against the installed app before it may be installed.
     *
     * @param ownPackage the installed app's package name
     * @param ownCerts SHA-256 fingerprints of the installed app's signing certificates
     * @param ownVersionCode the installed versionCode
     * @param archivePackage the package name read from the downloaded file
     * @param archiveCerts SHA-256 fingerprints of the downloaded file's signing certificates
     * @param archiveVersionCode the versionCode read from the downloaded file
     * @return {@link Verdict#OK}, or the first reason to reject the file
     */
    static Verdict verifyArchive(String ownPackage, Set<String> ownCerts, long ownVersionCode,
                                 String archivePackage, Set<String> archiveCerts, long archiveVersionCode) {
        if (ownPackage == null || !ownPackage.equals(archivePackage)) return Verdict.WRONG_PACKAGE;
        if (ownCerts == null || ownCerts.isEmpty() || archiveCerts == null || !ownCerts.equals(archiveCerts)) {
            return Verdict.CERT_MISMATCH;
        }
        if (archiveVersionCode <= ownVersionCode) return Verdict.NOT_NEWER;
        return Verdict.OK;
    }
}
