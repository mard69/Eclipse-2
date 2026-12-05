package io.github.somilkhan.instaeclipse2.patcher;

import java.util.Locale;

/** Selects an LSPatch built-in key in the format expected by the current JCA runtime. */
final class PatchKeystoreResources {
    static final String DEFAULT_KEYSTORE_RESOURCE = "assets/keystore";
    static final String ANDROID_BKS_RESOURCE = "lspatch-keystores/keystore.bks";

    private PatchKeystoreResources() {}

    static String forDefaultType(String defaultType) {
        if (defaultType == null) {
            throw new IllegalStateException("Android did not report a default signing keystore type.");
        }
        switch (defaultType.trim().toUpperCase(Locale.ROOT)) {
            case "BKS":
                return ANDROID_BKS_RESOURCE;
            case "JKS":
                return DEFAULT_KEYSTORE_RESOURCE;
            default:
                throw new IllegalStateException(
                        "No bundled signing keystore matches the default type " + defaultType + ".");
        }
    }
}
