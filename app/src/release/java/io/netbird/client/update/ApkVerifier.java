package io.netbird.client.update;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.content.pm.SigningInfo;
import android.os.Build;
import android.util.Log;

import androidx.core.content.pm.PackageInfoCompat;

import java.io.File;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashSet;
import java.util.Set;

/**
 * Reads package name, version and signing certificates from the installed app and from a downloaded
 * file, and hands them to {@link UpdateLogic#verifyArchive}.
 */
final class ApkVerifier {

    private ApkVerifier() {
    }

    /**
     * Checks a downloaded file against this app.
     *
     * @param context any context
     * @param apk the downloaded file
     * @return {@link UpdateLogic.Verdict#OK} only if it is this package, signed with the same
     *         certificates as the installed app, and has a higher versionCode
     */
    @SuppressWarnings("deprecation") // GET_SIGNATURES is the only way to read certificates below API 28
    static UpdateLogic.Verdict verify(Context context, File apk) {
        PackageManager pm = context.getPackageManager();
        int flags = Build.VERSION.SDK_INT >= 28
                ? PackageManager.GET_SIGNING_CERTIFICATES | PackageManager.GET_SIGNATURES
                : PackageManager.GET_SIGNATURES;
        try {
            PackageInfo own = pm.getPackageInfo(context.getPackageName(), flags);
            PackageInfo archive = pm.getPackageArchiveInfo(apk.getAbsolutePath(), flags);
            if (archive == null) {
                Log.w("NBUpdater", "verify: the file is not a readable APK");
                return UpdateLogic.Verdict.WRONG_PACKAGE;
            }
            Set<String> ownCerts = certificates(own);
            Set<String> archiveCerts = certificates(archive);
            long ownCode = PackageInfoCompat.getLongVersionCode(own);
            long archiveCode = PackageInfoCompat.getLongVersionCode(archive);
            UpdateLogic.Verdict verdict = UpdateLogic.verifyArchive(
                    own.packageName, ownCerts, ownCode, archive.packageName, archiveCerts, archiveCode);
            Log.d("NBUpdater", "verify: package " + own.packageName + " vs " + archive.packageName
                    + ", certs match=" + ownCerts.equals(archiveCerts) + " (" + ownCerts.size() + "/" + archiveCerts.size()
                    + "), versionCode " + ownCode + " -> " + archiveCode + ", verdict=" + verdict);
            return verdict;
        } catch (PackageManager.NameNotFoundException | NoSuchAlgorithmException e) {
            return UpdateLogic.Verdict.WRONG_PACKAGE;
        }
    }

    /**
     * @param context any context
     * @return the installed app's versionName, or an empty string if it cannot be read
     */
    static String installedVersionName(Context context) {
        try {
            String name = context.getPackageManager().getPackageInfo(context.getPackageName(), 0).versionName;
            return name == null ? "" : name;
        } catch (PackageManager.NameNotFoundException e) {
            return "";
        }
    }

    @SuppressWarnings("deprecation")
    private static Set<String> certificates(PackageInfo info) throws NoSuchAlgorithmException {
        Signature[] signers = null;
        if (Build.VERSION.SDK_INT >= 28) {
            SigningInfo si = info.signingInfo;
            if (si != null) signers = si.getApkContentsSigners();
        }
        if (signers == null) signers = info.signatures;
        Set<String> out = new HashSet<>();
        if (signers == null) return out;
        for (Signature s : signers) {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(s.toByteArray());
            StringBuilder hex = new StringBuilder();
            for (byte b : digest) hex.append(String.format("%02X", b));
            out.add(hex.toString());
        }
        return out;
    }
}
