package io.github.somilkhan.instaeclipse2.patcher;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class PatchInputBundleTest {
    @Rule public TemporaryFolder temporaryFolder = new TemporaryFolder();

    @Test public void stagesSingleApk() throws Exception {
        File source = fakeApk("instagram.apk");
        PatchInputBundle.PatchInputSet result = PatchInputBundle.extract(
                source, "instagram.apk", temporaryFolder.newFolder("single-out"));

        assertEquals(1, result.getApkCount());
        assertEquals("base.apk", result.getBaseApk().getName());
        assertTrue(result.getTotalBytes() > 0);
        assertTrue(!result.isFromInstalledPackage());
    }

    @Test public void stagesBaseAndSplitFromNestedApksBundle() throws Exception {
        File bundle = new File(temporaryFolder.getRoot(), "instagram.apks");
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(bundle))) {
            addApk(zip, "splits/base.apk");
            addApk(zip, "splits/split_config.arm64_v8a.apk");
            addApk(zip, "splits/split_config.xxhdpi.apk");
            zip.putNextEntry(new ZipEntry("toc.pb"));
            zip.write(new byte[]{1, 2, 3});
            zip.closeEntry();
        }

        PatchInputBundle.PatchInputSet result = PatchInputBundle.extract(
                bundle, "instagram.apks", temporaryFolder.newFolder("bundle-out"));

        assertEquals(3, result.getApkCount());
        assertEquals("base.apk", result.getBaseApk().getName());
        assertTrue(new File(result.getBaseApk().getParentFile(),
                "split_config.arm64_v8a.apk").isFile());
        assertTrue(new File(result.getBaseApk().getParentFile(),
                "split_config.xxhdpi.apk").isFile());
    }

    @Test public void stagesXapkWithPackageNamedBaseApk() throws Exception {
        File bundle = new File(temporaryFolder.getRoot(), "instagram.xapk");
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(bundle))) {
            addApk(zip, "com.instagram.android.apk");
            addApk(zip, "config.arm64_v8a.apk");
            addApk(zip, "config.xxhdpi.apk");
            zip.putNextEntry(new ZipEntry("manifest.json"));
            zip.write("{\"package_name\":\"com.instagram.android\"}".getBytes(java.nio.charset.StandardCharsets.UTF_8));
            zip.closeEntry();
        }

        PatchInputBundle.PatchInputSet result = PatchInputBundle.extract(
                bundle, "instagram.xapk", temporaryFolder.newFolder("xapk-out"));

        assertEquals(3, result.getApkCount());
        assertEquals("com.instagram.android.apk", result.getBaseApk().getName());
        assertTrue(new File(result.getBaseApk().getParentFile(),
                "split_config.arm64_v8a.apk").isFile());
        assertTrue(new File(result.getBaseApk().getParentFile(),
                "split_config.xxhdpi.apk").isFile());
    }

    @Test public void stagesInstalledBaseAndSplitsInInstallerOrder() throws Exception {
        File base = fakeApk("package-base.apk");
        File abi = fakeApk("split_config.arm64_v8a.apk");
        File density = fakeApk("split_config.xxhdpi.apk");

        PatchInputBundle.PatchInputSet result = PatchInputBundle.stageInstalled(
                java.util.Arrays.asList(base, abi, density),
                temporaryFolder.newFolder("installed-out"));

        assertEquals(3, result.getApkCount());
        assertEquals("base.apk", result.getApkFiles().get(0).getName());
        assertEquals("split_config.arm64_v8a.apk", result.getApkFiles().get(1).getName());
        assertEquals("split_config.xxhdpi.apk", result.getApkFiles().get(2).getName());
        assertTrue(result.isFromInstalledPackage());
        assertTrue(PatchApkInspector.mayAcceptUnparsedSplit(result, result.getApkFiles().get(1)));
    }

    @Test public void userBundleCannotBypassSplitMetadataValidationByFilename() throws Exception {
        File bundle = new File(temporaryFolder.getRoot(), "untrusted-split.apks");
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(bundle))) {
            addApk(zip, "base.apk");
            addApk(zip, "split_config.xxhdpi.apk");
        }
        PatchInputBundle.PatchInputSet result = PatchInputBundle.extract(bundle,
                "untrusted-split.apks", temporaryFolder.newFolder("untrusted-split-out"));
        assertTrue(!PatchApkInspector.mayAcceptUnparsedSplit(result, result.getApkFiles().get(1)));
    }

    @Test public void rejectsUnsupportedFileType() throws Exception {
        File source = temporaryFolder.newFile("instagram.zip");
        try {
            PatchInputBundle.extract(source, "instagram.zip", temporaryFolder.newFolder("bad-out"));
            fail("Expected unsupported extension to be rejected");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("Choose an APK"));
        }
    }

    @Test public void rejectsSplitBundleWithoutBaseApk() throws Exception {
        File bundle = new File(temporaryFolder.getRoot(), "missing-base.apks");
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(bundle))) {
            addApk(zip, "split_config.arm64_v8a.apk");
        }
        try {
            PatchInputBundle.extract(bundle, "missing-base.apks",
                    temporaryFolder.newFolder("missing-base-out"));
            fail("Expected incomplete split set to be rejected");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("no base APK"));
        }
    }

    @Test public void rejectsBundleWithAmbiguousBaseApks() throws Exception {
        File bundle = new File(temporaryFolder.getRoot(), "ambiguous.apks");
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(bundle))) {
            addApk(zip, "base.apk");
            addApk(zip, "feature_on_demand.apk");
        }
        try {
            PatchInputBundle.extract(bundle, "ambiguous.apks",
                    temporaryFolder.newFolder("ambiguous-out"));
            fail("Expected ambiguous base APK candidates to be rejected");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("ambiguous base APKs"));
        }
    }

    @Test public void rejectsCorruptApkArchiveInsideBundle() throws Exception {
        File bundle = new File(temporaryFolder.getRoot(), "corrupt.apks");
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(bundle))) {
            zip.putNextEntry(new ZipEntry("base.apk"));
            zip.write(new byte[]{1, 2, 3, 4});
            zip.closeEntry();
        }
        try {
            PatchInputBundle.extract(bundle, "corrupt.apks", temporaryFolder.newFolder("corrupt-out"));
            fail("Expected corrupt APK archive to be rejected");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("damaged"));
        }
    }

    @Test public void rejectsDuplicateNamesAfterNestedPathsAreFlattened() throws Exception {
        File bundle = new File(temporaryFolder.getRoot(), "duplicates.apks");
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(bundle))) {
            addApk(zip, "base.apk");
            addApk(zip, "nested/split_config.en.apk");
            addApk(zip, "split_config.en.apk");
        }
        try {
            PatchInputBundle.extract(bundle, "duplicates.apks", temporaryFolder.newFolder("duplicates-out"));
            fail("Expected duplicate normalized filename to be rejected");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("duplicate"));
        }
    }

    @Test public void flattensTraversalLikeEntryWithoutEscapingWorkspace() throws Exception {
        File bundle = new File(temporaryFolder.getRoot(), "traversal.xapk");
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(bundle))) {
            addApk(zip, "../../com.instagram.android.apk");
            addApk(zip, "../../config.xxhdpi.apk");
        }
        File out = temporaryFolder.newFolder("traversal-out");
        PatchInputBundle.PatchInputSet result = PatchInputBundle.extract(bundle, "traversal.xapk", out);
        assertEquals("com.instagram.android.apk", result.getBaseApk().getName());
        assertTrue(new File(out, "split_config.xxhdpi.apk").isFile());
        assertTrue(!new File(temporaryFolder.getRoot(), "com.instagram.android.apk").exists());
    }

    @Test public void clearsOldStagedApksBeforeExtractingNewInput() throws Exception {
        File out = temporaryFolder.newFolder("stale-out");
        File stale = new File(out, "split_config.old.apk");
        try (FileOutputStream output = new FileOutputStream(stale)) { output.write(1); }
        PatchInputBundle.extract(fakeApk("new.apk"), "new.apk", out);
        assertTrue(new File(out, "base.apk").isFile());
        assertTrue(!stale.exists());
    }

    private File fakeApk(String name) throws IOException {
        File apk = new File(temporaryFolder.getRoot(), name);
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(apk))) {
            zip.putNextEntry(new ZipEntry("AndroidManifest.xml"));
            zip.write(new byte[]{0x03, 0x00, 0x08, 0x00});
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry("classes.dex"));
            zip.write(new byte[]{0x64, 0x65, 0x78});
            zip.closeEntry();
        }
        return apk;
    }

    private void addApk(ZipOutputStream outer, String entryName) throws IOException {
        File apk = fakeApk("temp-" + entryName.substring(entryName.lastIndexOf('/') + 1));
        outer.putNextEntry(new ZipEntry(entryName));
        try (java.io.FileInputStream in = new java.io.FileInputStream(apk)) {
            byte[] buffer = new byte[4096];
            int read;
            while ((read = in.read(buffer)) != -1) outer.write(buffer, 0, read);
        }
        outer.closeEntry();
    }
}
