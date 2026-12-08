package io.github.somilkhan.instaeclipse2.utils.feature;

/**
 * Eclipse 2 Minimal (v7): the catalog is empty — every catalog feature
 * (Glass dialogs, composer buttons, fullscreen bars, declutter, gestures, ...)
 * was removed. Only the view-once save, custom theme and Hide Notes remain,
 * and none of them is a catalog feature.
 */
final class CatalogEntries {
    private CatalogEntries() {}

    static FeatureCatalog.Entry[] build() {
        return new FeatureCatalog.Entry[0];
    }
}
