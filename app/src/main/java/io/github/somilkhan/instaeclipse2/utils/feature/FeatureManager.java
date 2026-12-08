package io.github.somilkhan.instaeclipse2.utils.feature;

import io.github.somilkhan.instaeclipse2.R;

public class FeatureManager {

    public static void refreshFeatureStatus() {
        // Eclipse 2 Minimal (v7): only the features the user keeps are registered.
        // Everything else was removed: its hook is never installed, its switch is
        // gone from both settings UIs, and its flag is never loaded from prefs,
        // so a removed feature cannot turn itself back on.
        // GhostViewOnceHook is an invisible dependency of auto-save (auto-save
        // lives inside its seen-reporter callback) — it is installed from
        // Module.java but has no user-facing switch and is not a registered
        // feature here.
        if (FeatureFlags.enableViewOnceDownload) {
            FeatureStatusTracker.setEnabled("ViewOnceDownload", R.string.ig_feat_view_once_download);
        } else {
            FeatureStatusTracker.setDisabled("ViewOnceDownload");
        }

        if (FeatureFlags.enableViewOnceAutoSave) {
            FeatureStatusTracker.setEnabled("ViewOnceAutoSave", R.string.ig_feat_view_once_auto_save);
        } else {
            FeatureStatusTracker.setDisabled("ViewOnceAutoSave");
        }

        if (FeatureFlags.customThemeEnabled) {
            FeatureStatusTracker.setEnabled("CustomTheme", R.string.theme_title);
        } else {
            FeatureStatusTracker.setDisabled("CustomTheme");
        }

        if (FeatureFlags.hideNotesTray) {
            FeatureStatusTracker.setEnabled("HideNotesTray", R.string.ig_feat_hide_notes);
        } else {
            FeatureStatusTracker.setDisabled("HideNotesTray");
        }

        // v8 restored: screenshot bypass (detection suppression + FLAG_SECURE
        // stripping) and permanent view-once save. Both are user switches,
        // OFF by default; the hooks themselves are gated on these flags.
        if (FeatureFlags.isGhostScreenshot) {
            FeatureStatusTracker.setEnabled("GhostScreenshot", R.string.ig_dialog_ghost_bypass_screenshot);
        } else {
            FeatureStatusTracker.setDisabled("GhostScreenshot");
        }

        if (FeatureFlags.allowScreenshots) {
            FeatureStatusTracker.setEnabled("AllowScreenshots", R.string.ig_dialog_ghost_allow_screenshots_dms);
        } else {
            FeatureStatusTracker.setDisabled("AllowScreenshots");
        }

        if (FeatureFlags.permanentViewMode) {
            FeatureStatusTracker.setEnabled("PermanentViewMode", R.string.ig_dialog_ghost_permanent_view_once);
        } else {
            FeatureStatusTracker.setDisabled("PermanentViewMode");
        }

        // A feature switched on since startup may need its on-demand hook now.
        io.github.somilkhan.instaeclipse2.utils.hooks.HookLoader.refresh();
    }

    /** Register a feature in the load toast when enabled, or drop it when off. */
    private static void reg(boolean enabled, String key, int labelResId) {
        if (enabled) FeatureStatusTracker.setEnabled(key, labelResId);
        else FeatureStatusTracker.setDisabled(key);
    }
}
