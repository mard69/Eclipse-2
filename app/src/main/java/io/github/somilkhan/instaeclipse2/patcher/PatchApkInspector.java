package io.github.somilkhan.instaeclipse2.patcher;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.content.pm.SigningInfo;
import android.os.Build;

import java.io.File;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** Checks parseable APK metadata; Android validates the complete split set at install time. */
public final class PatchApkInspector {
    private PatchApkInspector() {}

    public static Inspection inspect(Context context, PatchInputBundle.PatchInputSet input)
            throws IOException {
        if (context == null || input == null || input.getApkCount() == 0) {
            throw new IOException("No Instagram APKs were selected.");
        }

        PackageManager packageManager = context.getPackageManager();
        long expectedVersion = -1L;
        String expectedSigner = null;
        String expectedVersionName = null;
        int splitsNeedingInstallValidation = 0;
        if (PatchApkSetValidator.countBaseFiles(input.getApkFiles()) != 1) {
            throw new IOException("The selected APK set must contain exactly one base APK.");
        }

        for (File apk : input.getApkFiles()) {
            boolean splitApk = PatchApkSetValidator.isSplitFile(apk);
            PackageInfo info = readPackageInfo(packageManager, apk);

            // AOSP documents a split APK as a package component that is not meaningful
            // alone; getPackageArchiveInfo may therefore fail to parse one. For files
            // provided by PackageManager from the installed Instagram package, the OS has
            // already assembled the installed set. Do not extend that exception to
            // arbitrary user archives merely because an attacker chose a split_ filename.
            if (info == null) {
                if (mayAcceptUnparsedSplit(input, apk)) {
                    splitsNeedingInstallValidation++;
                    continue;
                }
                if (splitApk) {
                    throw new IOException("Android could not verify this split APK. Try using the installed Instagram source instead.");
                }
                throw new IOException("Android could not read the Instagram base APK.");
            }
            if (info.packageName == null
                    || !PatchInputBundle.TARGET_PACKAGE.equals(info.packageName)) {
                throw new IOException("Selected APK is not Instagram: " + apk.getName()
                        + (info.packageName == null ? "." : " (" + info.packageName + ")."));
            }
            long version = Build.VERSION.SDK_INT >= 28 ? info.getLongVersionCode() : info.versionCode;
            if (expectedVersion < 0L) {
                expectedVersion = version;
                expectedVersionName = info.versionName;
            } else if (expectedVersion != version) {
                throw new IOException("The selected APKs are from different Instagram versions.");
            }

            String signer = signerFingerprint(info);
            if (signer == null || signer.isEmpty()) {
                if (splitApk) {
                    splitsNeedingInstallValidation++;
                    continue;
                }
                throw new IOException("Could not verify the signing certificate for the Instagram base APK.");
            }
            if (expectedSigner == null) {
                expectedSigner = signer;
            } else if (!expectedSigner.equals(signer)) {
                throw new IOException("The selected APKs have different signing certificates.");
            }
        }

        if (expectedVersion < 0L || expectedSigner == null) {
            throw new IOException("The Instagram base APK could not be verified.");
        }

        return new Inspection(expectedVersion, expectedVersionName, expectedSigner,
                input.getApkCount(), input.getTotalBytes(), splitsNeedingInstallValidation);
    }


    /** Checks output APKs; PackageInstaller remains the final complete split-set verifier. */
    public static void validatePatchedOutputs(Context context, List<File> outputs,
                                              long expectedVersionCode) throws IOException {
        if (context == null || outputs == null || outputs.isEmpty()) {
            throw new IOException("The patch engine did not return any APKs.");
        }
        String expectedSigner = null;
        boolean verifiedBase = false;
        if (PatchApkSetValidator.countBaseFiles(outputs) != 1) {
            throw new IOException("The patch engine must return exactly one base APK.");
        }
        for (File apk : outputs) {
            if (apk == null || !apk.isFile() || apk.length() == 0L) {
                throw new IOException("A patched APK is missing or empty.");
            }
            boolean splitApk = PatchApkSetValidator.isSplitFile(apk);
            PackageInfo info = readPackageInfo(context.getPackageManager(), apk);
            if (info == null) {
                // Output splits are produced from the exact input set and each is still
                // required to be a non-empty APK archive. PackageInstaller validates the
                // complete package/signer/version relationship at commit time.
                if (splitApk) continue;
                throw new IOException("The patch engine returned an unreadable Instagram base APK.");
            }
            if (!PatchInputBundle.TARGET_PACKAGE.equals(info.packageName)) {
                throw new IOException("The patch engine returned an APK that is not Instagram.");
            }
            long version = Build.VERSION.SDK_INT >= 28 ? info.getLongVersionCode() : info.versionCode;
            if (version != expectedVersionCode) {
                throw new IOException("The patched APK version does not match the selected Instagram build.");
            }
            String signer = signerFingerprint(info);
            if (signer == null || signer.isEmpty()) {
                if (splitApk) continue; // Do not claim per-split signer verification when Android omits it.
                throw new IOException("Could not verify the patched APK signing certificate.");
            }
            if (expectedSigner == null) expectedSigner = signer;
            else if (!expectedSigner.equals(signer)) {
                throw new IOException("The patched APK splits do not share one signing certificate.");
            }
            if (!splitApk) verifiedBase = true;
        }
        if (!verifiedBase || expectedSigner == null) {
            throw new IOException("The patched Instagram base APK could not be verified.");
        }
    }

    private static PackageInfo readPackageInfo(PackageManager packageManager, File apk)
            throws IOException {
        int flags = Build.VERSION.SDK_INT >= 28
                ? PackageManager.GET_SIGNING_CERTIFICATES
                : PackageManager.GET_SIGNATURES;
        try {
            return packageManager.getPackageArchiveInfo(apk.getAbsolutePath(), flags);
        } catch (RuntimeException e) {
            throw new IOException("Could not inspect " + apk.getName() + ".", e);
        }
    }

    static boolean mayAcceptUnparsedSplit(PatchInputBundle.PatchInputSet input, File apk) {
        return input != null && input.isFromInstalledPackage()
                && PatchApkSetValidator.isSplitFile(apk);
    }

    private static String signerFingerprint(PackageInfo info) throws IOException {
        Signature[] signatures;
        if (Build.VERSION.SDK_INT >= 28) {
            SigningInfo signingInfo = info.signingInfo;
            if (signingInfo == null) return null;
            signatures = signingInfo.getApkContentsSigners();
        } else {
            signatures = info.signatures;
        }
        if (signatures == null || signatures.length == 0) return null;

        List<String> fingerprints = new ArrayList<>();
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            for (Signature signature : signatures) {
                byte[] hash = digest.digest(signature.toByteArray());
                fingerprints.add(toHex(hash));
            }
        } catch (NoSuchAlgorithmException impossible) {
            throw new IOException("SHA-256 is not available on this device.", impossible);
        }
        Collections.sort(fingerprints);
        return String.join(",", fingerprints);
    }

    private static String toHex(byte[] bytes) {
        StringBuilder out = new StringBuilder(bytes.length * 2);
        for (byte value : bytes) out.append(String.format(Locale.ROOT, "%02x", value & 0xff));
        return out.toString();
    }

    public static final class Inspection {
        private final long versionCode;
        private final String versionName;
        private final String signerSha256;
        private final int apkCount;
        private final long totalBytes;
        private final int splitsNeedingInstallValidation;

        private Inspection(long versionCode, String versionName, String signerSha256,
                           int apkCount, long totalBytes, int splitsNeedingInstallValidation) {
            this.versionCode = versionCode;
            this.versionName = versionName;
            this.signerSha256 = signerSha256;
            this.apkCount = apkCount;
            this.totalBytes = totalBytes;
            this.splitsNeedingInstallValidation = splitsNeedingInstallValidation;
        }

        public long getVersionCode() { return versionCode; }
        public String getVersionName() { return versionName; }
        public String getSignerSha256() { return signerSha256; }
        public int getApkCount() { return apkCount; }
        public long getTotalBytes() { return totalBytes; }
        public int getSplitsNeedingInstallValidation() { return splitsNeedingInstallValidation; }
    }
}
