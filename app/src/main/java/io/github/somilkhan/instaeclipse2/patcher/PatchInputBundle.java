package io.github.somilkhan.instaeclipse2.patcher;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;

/**
 * Safely stages an Instagram APK or an APKM/APKS/XAPK bundle for the patch pipeline.
 *
 * This class deliberately does not patch or install anything. It only turns a user-selected
 * document into a bounded, validated set of APK files. Package/version/signature validation
 * happens in the next pipeline stage before the LSPatch engine is invoked.
 */
public final class PatchInputBundle {
    public static final String TARGET_PACKAGE = "com.instagram.android";
    private static final long MAX_TOTAL_BYTES = 1_500L * 1024L * 1024L;
    private static final long MAX_APK_BYTES = 700L * 1024L * 1024L;
    private static final int MAX_APK_COUNT = 32;
    private static final int MAX_ZIP_ENTRIES = 512;

    private PatchInputBundle() {}

    public static PatchInputSet extract(File source, String displayName, File outputDirectory)
            throws IOException {
        if (source == null || !source.isFile() || !source.canRead()) {
            throw new IOException("The selected file cannot be read.");
        }
        if (displayName == null || displayName.trim().isEmpty()) {
            throw new IOException("The selected file has no name.");
        }
        String lowerName = displayName.toLowerCase(Locale.ROOT);
        if (!(lowerName.endsWith(".apk") || lowerName.endsWith(".apks")
                || lowerName.endsWith(".apkm") || lowerName.endsWith(".xapk"))) {
            throw new IOException("Choose an APK, APKM, APKS or XAPK file.");
        }

        if (outputDirectory == null) throw new IOException("Missing patch workspace.");
        if (!outputDirectory.exists() && !outputDirectory.mkdirs()) {
            throw new IOException("Could not create the patch workspace.");
        }
        if (!outputDirectory.isDirectory()) throw new IOException("Patch workspace is not a directory.");

        clearApkFiles(outputDirectory);
        List<File> apkFiles = new ArrayList<>();
        long totalBytes = 0L;

        if (lowerName.endsWith(".apk")) {
            File target = new File(outputDirectory, "base.apk");
            long copied;
            try (FileInputStream input = new FileInputStream(source)) {
                copied = copyBounded(input, target, MAX_APK_BYTES);
            }
            totalBytes += copied;
            validateApkArchive(target);
            apkFiles.add(target);
        } else {
            Set<String> names = new HashSet<>();
            int entriesSeen = 0;
            try (ZipInputStream zip = new ZipInputStream(new BufferedInputStream(new FileInputStream(source)))) {
                ZipEntry entry;
                while ((entry = zip.getNextEntry()) != null) {
                    if (++entriesSeen > MAX_ZIP_ENTRIES) {
                        throw new IOException("The bundle contains too many entries.");
                    }
                    if (entry.isDirectory() || !entry.getName().toLowerCase(Locale.ROOT).endsWith(".apk")) {
                        zip.closeEntry();
                        continue;
                    }
                    if (apkFiles.size() >= MAX_APK_COUNT) {
                        throw new IOException("The bundle contains too many APK splits.");
                    }

                    String safeName = safeApkName(entry.getName());
                    // LSPatch identifies non-base APKs by the "split_" prefix. APKM/APKS
                    // usually already use it; XAPK commonly calls these config.*.apk.
                    if (!isBaseCandidateName(safeName) && !safeName.toLowerCase(Locale.ROOT).startsWith("split_")) {
                        safeName = "split_" + safeName;
                    }
                    if (!names.add(safeName.toLowerCase(Locale.ROOT))) {
                        throw new IOException("The bundle contains duplicate APK filenames.");
                    }
                    File target = new File(outputDirectory, safeName);
                    long copied = copyBounded(zip, target, Math.min(MAX_APK_BYTES, MAX_TOTAL_BYTES - totalBytes));
                    totalBytes += copied;
                    if (totalBytes > MAX_TOTAL_BYTES) {
                        throw new IOException("The selected bundle is too large to patch safely.");
                    }
                    validateApkArchive(target);
                    apkFiles.add(target);
                    zip.closeEntry();
                }
            }
        }

        if (apkFiles.isEmpty()) throw new IOException("No APK files were found in the selected bundle.");
        int baseCandidates = 0;
        for (File apk : apkFiles) {
            if (isBaseCandidate(apk)) baseCandidates++;
        }
        if (baseCandidates == 0) {
            throw new IOException("This split bundle has no base APK. Select the complete APK bundle.");
        }
        if (baseCandidates > 1) {
            throw new IOException("This bundle has ambiguous base APKs. Select a bundle with exactly one base.");
        }

        Collections.sort(apkFiles, (a, b) -> {
            boolean aBase = isBaseCandidate(a);
            boolean bBase = isBaseCandidate(b);
            if (aBase && !bBase) return -1;
            if (bBase && !aBase) return 1;
            return a.getName().compareToIgnoreCase(b.getName());
        });
        return new PatchInputSet(apkFiles, totalBytes, false);
    }

    /**
     * Copies the installed Instagram base APK and split APKs into the same bounded staging area.
     * The PackageManager-provided source paths are used; no root or external storage permission is needed.
     */
    public static PatchInputSet stageInstalled(List<File> installedApks, File outputDirectory)
            throws IOException {
        if (installedApks == null || installedApks.isEmpty()) {
            throw new IOException("No installed Instagram APKs were found.");
        }
        if (installedApks.size() > MAX_APK_COUNT) {
            throw new IOException("The installed app contains too many APK splits.");
        }
        if (outputDirectory == null) throw new IOException("Missing patch workspace.");
        if (!outputDirectory.exists() && !outputDirectory.mkdirs()) {
            throw new IOException("Could not create the patch workspace.");
        }
        if (!outputDirectory.isDirectory()) throw new IOException("Patch workspace is not a directory.");
        clearApkFiles(outputDirectory);

        List<File> staged = new ArrayList<>();
        Set<String> names = new HashSet<>();
        long totalBytes = 0L;
        for (int i = 0; i < installedApks.size(); i++) {
            File source = installedApks.get(i);
            if (source == null || !source.isFile() || !source.canRead()) {
                throw new IOException("An installed Instagram APK source could not be read.");
            }
            String name = i == 0 ? "base.apk" : safeApkName(source.getName());
            if (i > 0 && !name.toLowerCase(Locale.ROOT).startsWith("split_")) {
                name = "split_" + name;
            }
            if (!names.add(name.toLowerCase(Locale.ROOT))) {
                throw new IOException("Installed Instagram contains duplicate split filenames.");
            }
            long remaining = MAX_TOTAL_BYTES - totalBytes;
            long copied;
            try (FileInputStream input = new FileInputStream(source)) {
                copied = copyBounded(input, new File(outputDirectory, name),
                        Math.min(MAX_APK_BYTES, remaining));
            }
            totalBytes += copied;
            validateApkArchive(new File(outputDirectory, name));
            staged.add(new File(outputDirectory, name));
        }
        return new PatchInputSet(staged, totalBytes, true);
    }

    private static void clearApkFiles(File directory) throws IOException {
        File[] old = directory.listFiles();
        if (old == null) throw new IOException("Could not inspect the patch workspace.");
        for (File file : old) {
            if (file.isFile() && file.getName().toLowerCase(Locale.ROOT).endsWith(".apk")
                    && !file.delete()) {
                throw new IOException("Could not clear an earlier patch workspace.");
            }
        }
    }

    private static String safeApkName(String entryName) throws IOException {
        String normalized = entryName.replace('\\', '/');
        int slash = normalized.lastIndexOf('/');
        String name = slash >= 0 ? normalized.substring(slash + 1) : normalized;
        if (name.isEmpty() || name.equals(".") || name.equals("..")
                || name.indexOf(':') >= 0 || name.indexOf(0) >= 0) {
            throw new IOException("The bundle contains an invalid APK filename.");
        }
        // ZIP bundles often nest APKs under folders. Flattening prevents path traversal.
        if (!name.toLowerCase(Locale.ROOT).endsWith(".apk")) {
            throw new IOException("Invalid APK entry in bundle.");
        }
        return name;
    }

    private static long copyBounded(InputStream input, File target, long limit) throws IOException {
        if (limit <= 0) {
            throw new IOException("The selected bundle exceeds the supported size limit.");
        }
        long copied = 0L;
        byte[] buffer = new byte[64 * 1024];
        try (BufferedOutputStream out = new BufferedOutputStream(new FileOutputStream(target))) {
            int read;
            while ((read = input.read(buffer)) != -1) {
                copied += read;
                if (copied > limit) throw new IOException("An APK in the selected bundle is too large.");
                out.write(buffer, 0, read);
            }
        } catch (IOException e) {
            // Do not leave a partial APK that could be mistaken for a valid input.
            //noinspection ResultOfMethodCallIgnored
            target.delete();
            throw e;
        }
        if (copied == 0) throw new IOException("The selected APK is empty.");
        return copied;
    }

    private static void validateApkArchive(File apk) throws IOException {
        try (ZipFile zip = new ZipFile(apk)) {
            if (zip.getEntry("AndroidManifest.xml") == null) {
                throw new IOException("A selected APK is missing AndroidManifest.xml.");
            }
        } catch (IOException e) {
            throw new IOException("A selected APK is damaged or is not a valid APK archive.", e);
        }
    }

    private static boolean isBaseCandidate(File file) {
        return isBaseCandidateName(file.getName());
    }

    private static boolean isBaseCandidateName(String fileName) {
        String name = fileName.toLowerCase(Locale.ROOT);
        // APKM/APKS use base.apk (or base-master.apk). XAPK commonly names its base after
        // the package and names configuration splits config.*.apk.
        return name.equals("base.apk") || name.equals("base-master.apk")
                || (!name.startsWith("split_") && !name.startsWith("config."));
    }

    public static final class PatchInputSet {
        private final List<File> apkFiles;
        private final long totalBytes;
        private final boolean fromInstalledPackage;

        private PatchInputSet(List<File> apkFiles, long totalBytes, boolean fromInstalledPackage) {
            this.apkFiles = Collections.unmodifiableList(new ArrayList<>(apkFiles));
            this.totalBytes = totalBytes;
            this.fromInstalledPackage = fromInstalledPackage;
        }

        public List<File> getApkFiles() { return apkFiles; }
        public File getBaseApk() { return apkFiles.get(0); }
        public long getTotalBytes() { return totalBytes; }
        public int getApkCount() { return apkFiles.size(); }
        boolean isFromInstalledPackage() { return fromInstalledPackage; }
    }
}
