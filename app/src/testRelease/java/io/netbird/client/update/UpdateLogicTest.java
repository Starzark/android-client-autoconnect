package io.netbird.client.update;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

public class UpdateLogicTest {

    private static final String PKG = "io.github.starzark.netbird.autoconnect";
    private static final String BASE = UpdateLogic.DOWNLOAD_PREFIX;

    private static ReleaseInfo.Asset apk(String tag) {
        String name = "netbird-" + tag + ".apk";
        return new ReleaseInfo.Asset(name, BASE + tag + "/" + name, 1000);
    }

    private static ReleaseInfo release(String tag, boolean draft, boolean pre, ReleaseInfo.Asset... assets) {
        return new ReleaseInfo(tag, draft, pre, Arrays.asList(assets));
    }

    private static Set<String> certs(String... c) {
        return new HashSet<>(Arrays.asList(c));
    }

    // --- version comparison

    @Test
    public void parsesTheTagScheme() {
        assertEquals(Arrays.toString(new int[]{0, 6, 5, 2}), Arrays.toString(UpdateLogic.parseVersion("v0.6.5-ac.2")));
        assertNull(UpdateLogic.parseVersion("v0.6.5"));
        assertNull(UpdateLogic.parseVersion("development"));
        assertNull(UpdateLogic.parseVersion(null));
    }

    @Test
    public void newerTagIsDetected() {
        assertTrue(UpdateLogic.isNewer("v0.6.5-ac.3", "v0.6.5-ac.2"));
        assertTrue(UpdateLogic.isNewer("v0.6.6-ac.1", "v0.6.5-ac.9"));
        assertTrue(UpdateLogic.isNewer("v0.7.0-ac.1", "v0.6.99-ac.1"));
        assertTrue(UpdateLogic.isNewer("v1.0.0-ac.1", "v0.9.9-ac.9"));
    }

    @Test
    public void numbersCompareNumericallyNotAsText() {
        assertTrue(UpdateLogic.isNewer("v0.6.5-ac.10", "v0.6.5-ac.9"));
        assertFalse(UpdateLogic.isNewer("v0.6.5-ac.9", "v0.6.5-ac.10"));
    }

    @Test
    public void sameOrOlderTagIsNotNewer() {
        assertFalse(UpdateLogic.isNewer("v0.6.5-ac.2", "v0.6.5-ac.2"));
        assertFalse(UpdateLogic.isNewer("v0.6.5-ac.1", "v0.6.5-ac.2"));
        assertFalse(UpdateLogic.isNewer("v0.6.4-ac.9", "v0.6.5-ac.1"));
    }

    @Test
    public void unreadableNamesAreNeverNewer() {
        assertFalse(UpdateLogic.isNewer("v0.6.6", "v0.6.5-ac.1"));
        assertFalse(UpdateLogic.isNewer("v0.6.6-ac.1", "development"));
        assertFalse(UpdateLogic.isNewer(null, "v0.6.5-ac.1"));
    }

    // --- asset selection

    @Test
    public void assetNamedAfterTheTagIsPreferred() {
        ReleaseInfo.Asset wanted = apk("v0.6.5-ac.3");
        ReleaseInfo.Asset other = new ReleaseInfo.Asset("other.apk", BASE + "v0.6.5-ac.3/other.apk", 5);
        assertSame(wanted, UpdateLogic.selectApk(release("v0.6.5-ac.3", false, false, other, wanted)));
    }

    @Test
    public void aLoneApkIsTakenWhateverItsName() {
        ReleaseInfo.Asset lone = new ReleaseInfo.Asset("x.apk", BASE + "v0.6.5-ac.3/x.apk", 5);
        ReleaseInfo.Asset license = new ReleaseInfo.Asset("LICENSE", BASE + "v0.6.5-ac.3/LICENSE", 5);
        assertSame(lone, UpdateLogic.selectApk(release("v0.6.5-ac.3", false, false, license, lone)));
    }

    @Test
    public void ambiguousOrMissingApkSelectsNothing() {
        ReleaseInfo.Asset a = new ReleaseInfo.Asset("a.apk", BASE + "t/a.apk", 5);
        ReleaseInfo.Asset b = new ReleaseInfo.Asset("b.apk", BASE + "t/b.apk", 5);
        assertNull(UpdateLogic.selectApk(release("v0.6.5-ac.3", false, false, a, b)));
        assertNull(UpdateLogic.selectApk(release("v0.6.5-ac.3", false, false)));
    }

    @Test
    public void assetsFromOtherLocationsAreIgnored() {
        ReleaseInfo.Asset foreign = new ReleaseInfo.Asset("netbird-v0.6.5-ac.3.apk",
                "https://example.com/netbird-v0.6.5-ac.3.apk", 5);
        ReleaseInfo.Asset plainHttp = new ReleaseInfo.Asset("netbird-v0.6.5-ac.3.apk",
                "http://github.com/Starzark/android-client-autoconnect/releases/download/v0.6.5-ac.3/a.apk", 5);
        ReleaseInfo.Asset otherRepo = new ReleaseInfo.Asset("netbird-v0.6.5-ac.3.apk",
                "https://github.com/someone/else/releases/download/v0.6.5-ac.3/a.apk", 5);
        assertNull(UpdateLogic.selectApk(release("v0.6.5-ac.3", false, false, foreign, plainHttp, otherRepo)));
    }

    // --- what gets offered

    @Test
    public void aNewerPublishedReleaseIsOffered() {
        assertTrue(UpdateLogic.shouldOffer(release("v0.6.5-ac.3", false, false, apk("v0.6.5-ac.3")), "v0.6.5-ac.2"));
    }

    @Test
    public void prereleasesAreIgnored() {
        assertFalse(UpdateLogic.shouldOffer(release("v0.6.5-ac.3", false, true, apk("v0.6.5-ac.3")), "v0.6.5-ac.2"));
    }

    @Test
    public void draftsAreIgnored() {
        assertFalse(UpdateLogic.shouldOffer(release("v0.6.5-ac.3", true, false, apk("v0.6.5-ac.3")), "v0.6.5-ac.2"));
    }

    @Test
    public void currentOrOlderReleasesAreNotOffered() {
        assertFalse(UpdateLogic.shouldOffer(release("v0.6.5-ac.2", false, false, apk("v0.6.5-ac.2")), "v0.6.5-ac.2"));
        assertFalse(UpdateLogic.shouldOffer(release("v0.6.5-ac.1", false, false, apk("v0.6.5-ac.1")), "v0.6.5-ac.2"));
    }

    @Test
    public void aReleaseWithoutApkIsNotOffered() {
        assertFalse(UpdateLogic.shouldOffer(release("v0.6.5-ac.3", false, false), "v0.6.5-ac.2"));
        assertFalse(UpdateLogic.shouldOffer(null, "v0.6.5-ac.2"));
    }

    // --- what may be downloaded, and where to

    @Test
    public void onlyThisProjectsReleaseDownloadsAreAllowed() {
        assertTrue(UpdateLogic.isAllowedDownloadUrl(BASE + "v0.6.5-ac.3/netbird-v0.6.5-ac.3.apk"));
        assertFalse(UpdateLogic.isAllowedDownloadUrl("http://github.com/Starzark/android-client-autoconnect/releases/download/v1/a.apk"));
        assertFalse(UpdateLogic.isAllowedDownloadUrl("https://github.com/other/repo/releases/download/v1/a.apk"));
        assertFalse(UpdateLogic.isAllowedDownloadUrl("https://github.com.evil.example/Starzark/android-client-autoconnect/releases/download/v1/a.apk"));
        assertFalse(UpdateLogic.isAllowedDownloadUrl("file:///sdcard/a.apk"));
        assertFalse(UpdateLogic.isAllowedDownloadUrl(null));
    }

    @Test
    public void downloadFileNameNeverCarriesPathCharacters() {
        assertEquals("update-v0.6.5-ac.3.apk", UpdateLogic.downloadFileName("v0.6.5-ac.3"));
        assertNull(UpdateLogic.downloadFileName("../../etc/passwd"));
        assertNull(UpdateLogic.downloadFileName("v0.6.5-ac.3/../x"));
        assertNull(UpdateLogic.downloadFileName(null));
    }

    // --- verifying the download

    @Test
    public void matchingPackageCertAndNewerVersionIsAccepted() {
        assertEquals(UpdateLogic.Verdict.OK,
                UpdateLogic.verifyArchive(PKG, certs("AA"), 2, PKG, certs("AA"), 3));
    }

    @Test
    public void otherPackageIsRejected() {
        assertEquals(UpdateLogic.Verdict.WRONG_PACKAGE,
                UpdateLogic.verifyArchive(PKG, certs("AA"), 2, "io.netbird.client", certs("AA"), 3));
        assertEquals(UpdateLogic.Verdict.WRONG_PACKAGE,
                UpdateLogic.verifyArchive(PKG, certs("AA"), 2, null, certs("AA"), 3));
    }

    @Test
    public void otherCertificateIsRejected() {
        assertEquals(UpdateLogic.Verdict.CERT_MISMATCH,
                UpdateLogic.verifyArchive(PKG, certs("AA"), 2, PKG, certs("BB"), 3));
    }

    @Test
    public void extraOrMissingCertificatesAreRejected() {
        assertEquals(UpdateLogic.Verdict.CERT_MISMATCH,
                UpdateLogic.verifyArchive(PKG, certs("AA"), 2, PKG, certs("AA", "BB"), 3));
        assertEquals(UpdateLogic.Verdict.CERT_MISMATCH,
                UpdateLogic.verifyArchive(PKG, certs("AA", "BB"), 2, PKG, certs("AA"), 3));
    }

    @Test
    public void unsignedArchiveIsRejected() {
        assertEquals(UpdateLogic.Verdict.CERT_MISMATCH,
                UpdateLogic.verifyArchive(PKG, certs("AA"), 2, PKG, Collections.emptySet(), 3));
        assertEquals(UpdateLogic.Verdict.CERT_MISMATCH,
                UpdateLogic.verifyArchive(PKG, Collections.emptySet(), 2, PKG, Collections.emptySet(), 3));
    }

    @Test
    public void sameOrLowerVersionCodeIsRejected() {
        assertEquals(UpdateLogic.Verdict.NOT_NEWER,
                UpdateLogic.verifyArchive(PKG, certs("AA"), 2, PKG, certs("AA"), 2));
        assertEquals(UpdateLogic.Verdict.NOT_NEWER,
                UpdateLogic.verifyArchive(PKG, certs("AA"), 2, PKG, certs("AA"), 1));
    }
}
