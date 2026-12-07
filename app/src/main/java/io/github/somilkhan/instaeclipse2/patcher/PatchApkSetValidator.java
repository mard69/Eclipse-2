package io.github.somilkhan.instaeclipse2.patcher;

import java.io.File;
import java.util.Locale;

/** Small helpers for enforcing the patcher's normalized one-base/many-splits file contract. */
final class PatchApkSetValidator {
    private PatchApkSetValidator() {}

    static boolean isSplitFile(File apk) {
        return apk != null && apk.getName().toLowerCase(Locale.ROOT).startsWith("split_");
    }

    static int countBaseFiles(Iterable<File> files) {
        int count = 0;
        if (files == null) return count;
        for (File file : files) {
            if (!isSplitFile(file)) count++;
        }
        return count;
    }
}
