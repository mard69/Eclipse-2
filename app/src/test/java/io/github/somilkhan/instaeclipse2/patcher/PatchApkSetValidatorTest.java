package io.github.somilkhan.instaeclipse2.patcher;

import org.junit.Test;

import java.io.File;
import java.util.Arrays;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class PatchApkSetValidatorTest {
    @Test public void recognizesNormalizedBaseAndSplitNames() {
        assertFalse(PatchApkSetValidator.isSplitFile(new File("base.apk")));
        assertFalse(PatchApkSetValidator.isSplitFile(new File("com.instagram.android.apk")));
        assertTrue(PatchApkSetValidator.isSplitFile(new File("split_config.xxhdpi.apk")));
        assertTrue(PatchApkSetValidator.isSplitFile(new File("SPLIT_feature.apk")));
    }

    @Test public void countsExactlyOneBaseInAWellFormedSet() {
        assertEquals(1, PatchApkSetValidator.countBaseFiles(Arrays.asList(
                new File("base.apk"), new File("split_config.en.apk"),
                new File("split_config.arm64_v8a.apk"))));
    }

    @Test public void exposesAmbiguousBaseCandidatesToCaller() {
        assertEquals(2, PatchApkSetValidator.countBaseFiles(Arrays.asList(
                new File("base.apk"), new File("feature_on_demand.apk"))));
        assertEquals(0, PatchApkSetValidator.countBaseFiles(Arrays.asList(
                new File("split_config.en.apk"), new File("split_config.xxhdpi.apk"))));
    }
}
