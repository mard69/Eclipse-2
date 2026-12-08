package io.github.somilkhan.instaeclipse2.utils.feature;

import java.lang.reflect.Field;

import io.github.somilkhan.instaeclipse2.R;

/**
 * The "Extras" section: on/off features listed in one place so both settings UIs, settings
 * save/load, backup and the feature status tracker pick them up without per-feature wiring.
 * Each entry's flag is a {@code boolean} field of {@link FeatureFlags} with the same name, which
 * is also its pref key, backup key and {@link FeatureStatusTracker} key.
 */
public final class ExtrasFeatures {

    public static final class Entry {
        public final String flag;
        public final int label;
        public final int icon;

        Entry(String flag, int label, int icon) {
            this.flag = flag;
            this.label = label;
            this.icon = icon;
        }
    }

    // Eclipse 2 Minimal (v7): every Extras feature was removed.
    public static final Entry[] ALL = {};

    private ExtrasFeatures() {}

    public static String[] flags() {
        String[] out = new String[ALL.length];
        for (int i = 0; i < ALL.length; i++) out[i] = ALL[i].flag;
        return out;
    }

    /** The entry for {@code flag}, or null if it isn't an Extras feature. */
    public static Entry entry(String flag) {
        for (Entry e : ALL) if (e.flag.equals(flag)) return e;
        return null;
    }

    public static boolean get(String flag) {
        try {
            return field(flag).getBoolean(null);
        } catch (Throwable t) {
            return false;
        }
    }

    public static void set(String flag, boolean value) {
        try {
            field(flag).setBoolean(null, value);
        } catch (Throwable ignored) {}
    }

    private static Field field(String flag) throws NoSuchFieldException {
        return FeatureFlags.class.getField(flag);
    }
}
