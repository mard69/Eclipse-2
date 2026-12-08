package io.github.somilkhan.instaeclipse2.utils.feature;

import io.github.somilkhan.instaeclipse2.R;

public class FeatureManager {

    public static void refreshFeatureStatus() {
        // Eclipse 2 Minimal (v11, InstaEclipse whole copy): the v1–v10 view-once
        // row / auto-save features are removed — their hooks are never installed,
        // their switches are gone from both settings UIs, and their flags are
        // never loaded from prefs, so a removed feature cannot turn itself back
        // on. The InstaEclipse view-once system is registered instead: DM media
        // download (the SAVE_MEDIA interception that writes the file), Keep
        // Disappearing Messages (the ephemeral keep) and Hide View Once Opened
        // (the seen-report suppression).
        if (FeatureFlags.enableDmMediaDownload) {
            FeatureStatusTracker.setEnabled("DmMediaDownload", R.string.ig_dialog_downloader_dm_media);
        } else {
            FeatureStatusTracker.setDisabled("DmMediaDownload");
        }

        if (FeatureFlags.keepEphemeralMessages) {
            FeatureStatusTracker.setEnabled("KeepEphemeralMessages", R.string.ig_dialog_ghost_keep_disappearing);
        } else {
            FeatureStatusTracker.setDisabled("KeepEphemeralMessages");
        }

        if (FeatureFlags.isGhostViewOnce) {
            FeatureStatusTracker.setEnabled("GhostViewOnce", R.string.ig_dialog_ghost_hide_view_once);
        } else {
            FeatureStatusTracker.setDisabled("GhostViewOnce");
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
