package io.github.somilkhan.instaeclipse2.utils.core;

import io.github.somilkhan.instaeclipse2.utils.feature.ExtrasFeatures;
import android.content.Context;
import android.content.SharedPreferences;

import io.github.somilkhan.instaeclipse2.utils.feature.FeatureFlags;
import io.github.somilkhan.instaeclipse2.utils.feature.FeatureManager;

public class SettingsManager {
    /**
     * Own file name. Inside Instagram's data dir "instaeclipse_prefs" is also the original
     * InstaEclipse's settings file, so with both modules installed they overwrote each other.
     */
    public static final String PREF_NAME = "eclipse2_prefs";
    static final String LEGACY_PREF_NAME = "instaeclipse_prefs";
    private static SharedPreferences prefs;
    private static Boolean appliedHideState;
    private static boolean hostProcess;
    /** Application context, for pushing in-app changes to the companion (CompanionSync). */
    private static Context appContext;

    public static void init(Context context) {
        hostProcess = context != null && CommonUtils.SUPPORTED_PACKAGES.contains(context.getPackageName());
        if (appContext == null && context != null) {
            appContext = context.getApplicationContext() != null ? context.getApplicationContext() : context;
        }
        if (prefs == null) {
            prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
            // Companion only: carry settings over from builds that used the old name. Inside
            // Instagram the old file may belong to the original module, and CompanionSync.pull
            // refills ours from the companion anyway.
            if (!hostProcess && prefs.getAll().isEmpty()) migrateLegacy(context, prefs);
        }
    }

    @SuppressWarnings("unchecked")
    private static void migrateLegacy(Context context, SharedPreferences target) {
        try {
            java.util.Map<String, ?> old = context.getSharedPreferences(LEGACY_PREF_NAME, Context.MODE_PRIVATE).getAll();
            if (old.isEmpty()) return;
            SharedPreferences.Editor e = target.edit();
            for (java.util.Map.Entry<String, ?> en : old.entrySet()) {
                Object v = en.getValue();
                String k = en.getKey();
                if (v instanceof Boolean) e.putBoolean(k, (Boolean) v);
                else if (v instanceof Integer) e.putInt(k, (Integer) v);
                else if (v instanceof Long) e.putLong(k, (Long) v);
                else if (v instanceof Float) e.putFloat(k, (Float) v);
                else if (v instanceof String) e.putString(k, (String) v);
                else if (v instanceof java.util.Set) e.putStringSet(k, (java.util.Set<String>) v);
            }
            e.apply();
        } catch (Throwable ignored) {
        }
    }

    public static void saveAllFlags() {
        // Snapshot to stamp the keys this save changes (see CompanionSync).
        java.util.Map<String, ?> before = new java.util.HashMap<>(prefs.getAll());
        SharedPreferences.Editor editor = prefs.edit();

        editor.putBoolean("isDevEnabled", FeatureFlags.isDevEnabled);

        // Ghost Mode (isGhostModeEnabled mirrors the "Enable/disable all" switch)
        FeatureFlags.isGhostModeEnabled = FeatureFlags.ghostMasterState();
        editor.putBoolean("isGhostModeEnabled", FeatureFlags.isGhostModeEnabled);
        editor.putBoolean("isGhostSeen", FeatureFlags.isGhostSeen);
        editor.putBoolean("isGhostTyping", FeatureFlags.isGhostTyping);
        editor.putBoolean("isGhostScreenshot", FeatureFlags.isGhostScreenshot);
        editor.putBoolean("isGhostViewOnce", FeatureFlags.isGhostViewOnce);
        editor.putBoolean("isGhostStory", FeatureFlags.isGhostStory);
        editor.putBoolean("isGhostLive", FeatureFlags.isGhostLive);
        editor.putBoolean("allowScreenshots", FeatureFlags.allowScreenshots);
        editor.putBoolean("keepEphemeralMessages", FeatureFlags.keepEphemeralMessages);
        editor.putBoolean("permanentViewMode", FeatureFlags.permanentViewMode);
        editor.putBoolean("keepUnsentMessages", FeatureFlags.keepUnsentMessages);
        editor.putBoolean("autoClearCache", FeatureFlags.autoClearCache);
        editor.putInt("autoClearCacheSizeMb", FeatureFlags.autoClearCacheSizeMb);
        editor.putBoolean("removeMetaAI", FeatureFlags.removeMetaAI);
        editor.putBoolean("lockDirectMessages", FeatureFlags.lockDirectMessages);
        editor.putString("lockDirectPasscode", FeatureFlags.lockDirectPasscode);
        editor.putString("lockDirectSalt", FeatureFlags.lockDirectSalt);
        editor.putBoolean("lockDirectAlways", FeatureFlags.lockDirectAlways);
        editor.putBoolean("lockWholeApp", FeatureFlags.lockWholeApp);
        editor.putBoolean("hideSpecificChats", FeatureFlags.hideSpecificChats);
        editor.putBoolean("showHideChatButton", FeatureFlags.showHideChatButton);
        editor.putBoolean("showDeletedMessagesButton", FeatureFlags.showDeletedMessagesButton);
        editor.putBoolean("keepUnsentInChat", FeatureFlags.keepUnsentInChat);
        editor.putBoolean("downloaderUseOriginal", FeatureFlags.downloaderUseOriginal);
        editor.putInt("downloaderQualityMaxShortSide", FeatureFlags.downloaderQualityMaxShortSide);
        editor.putBoolean("downloaderCompatibility", FeatureFlags.downloaderCompatibility);
        editor.putBoolean("downloaderAllowFallback", FeatureFlags.downloaderAllowFallback);
        editor.putBoolean("lockUseFingerprint", FeatureFlags.lockUseFingerprint);

        // Quick Toggles
        editor.putBoolean("quickToggleSeen", FeatureFlags.quickToggleSeen);
        editor.putBoolean("quickToggleTyping", FeatureFlags.quickToggleTyping);
        editor.putBoolean("quickToggleScreenshot", FeatureFlags.quickToggleScreenshot);
        editor.putBoolean("quickToggleViewOnce", FeatureFlags.quickToggleViewOnce);
        editor.putBoolean("quickToggleStory", FeatureFlags.quickToggleStory);
        editor.putBoolean("quickToggleLive", FeatureFlags.quickToggleLive);
        editor.putBoolean("quickToggleEphemeral", FeatureFlags.quickToggleEphemeral);
        editor.putBoolean("quickTogglePermanentView", FeatureFlags.quickTogglePermanentView);
        editor.putBoolean("quickToggleAllowScreenshots", FeatureFlags.quickToggleAllowScreenshots);

        // Distraction Free
        editor.putBoolean("isExtremeMode", FeatureFlags.isExtremeMode);
        editor.putBoolean("isDistractionFree", FeatureFlags.isDistractionFree);
        editor.putBoolean("disableStories", FeatureFlags.disableStories);
        editor.putBoolean("disableFeed", FeatureFlags.disableFeed);
        editor.putBoolean("disableReels", FeatureFlags.disableReels);
        editor.putBoolean("disableReelsExceptDM", FeatureFlags.disableReelsExceptDM);
        editor.putBoolean("disableExplore", FeatureFlags.disableExplore);
        editor.putBoolean("disableComments", FeatureFlags.disableComments);

        // Clean Feed
        editor.putBoolean("hideSuggestionsInFeed", FeatureFlags.hideSuggestionsInFeed);
        editor.putBoolean("hideThreadsSuggestions", FeatureFlags.hideThreadsSuggestions);
        editor.putBoolean("hideLikedPosts", FeatureFlags.hideLikedPosts);
        editor.putBoolean("hideCommunityNotes", FeatureFlags.hideCommunityNotes);
        editor.putBoolean("followingOnlyFeed", FeatureFlags.followingOnlyFeed);
        editor.putBoolean("hidePlusUpsells", FeatureFlags.hidePlusUpsells);
        editor.putBoolean("expandCaptions", FeatureFlags.expandCaptions);
        editor.putBoolean("offerAudioDownload", FeatureFlags.offerAudioDownload);
        editor.putBoolean("enableVoiceDownload", FeatureFlags.enableVoiceDownload);
        editor.putBoolean("enableDmMediaDownload", FeatureFlags.enableDmMediaDownload);
        editor.putBoolean("offerCopyImage", FeatureFlags.offerCopyImage);
        editor.putBoolean("offerMediaInfo", FeatureFlags.offerMediaInfo);
        editor.putBoolean("offerPlaybackSpeed", FeatureFlags.offerPlaybackSpeed);
        editor.putBoolean("maxUploadQuality", FeatureFlags.maxUploadQuality);
        editor.putBoolean("forceReelScrubber", FeatureFlags.forceReelScrubber);
        editor.putBoolean("holdLeftSlowMotion", FeatureFlags.holdLeftSlowMotion);
        editor.putBoolean("keepEditHistory", FeatureFlags.keepEditHistory);
        editor.putBoolean("jumpToFirstMessage", FeatureFlags.jumpToFirstMessage);
        editor.putBoolean("translateMessages", FeatureFlags.translateMessages);
        editor.putBoolean("bulkUnsend", FeatureFlags.bulkUnsend);
        editor.putBoolean("chatExport", FeatureFlags.chatExport);
        editor.putBoolean("hideTabHome", FeatureFlags.hideTabHome);
        editor.putBoolean("hideTabReels", FeatureFlags.hideTabReels);
        editor.putBoolean("hideTabCreate", FeatureFlags.hideTabCreate);
        editor.putBoolean("hideTabMessages", FeatureFlags.hideTabMessages);
        editor.putBoolean("hideTabActivity", FeatureFlags.hideTabActivity);
        editor.putBoolean("hideTabProfile", FeatureFlags.hideTabProfile);
        editor.putBoolean("hideNotesTray", FeatureFlags.hideNotesTray);
        editor.putBoolean("hideDmBlend", FeatureFlags.hideDmBlend);
        editor.putBoolean("readReceiptChats", FeatureFlags.readReceiptChats);
        editor.putBoolean("hideThreadsButton", FeatureFlags.hideThreadsButton);

        // Ads
        editor.putBoolean("isAdBlockEnabled", FeatureFlags.isAdBlockEnabled);
        editor.putBoolean("isAnalyticsBlocked", FeatureFlags.isAnalyticsBlocked);
        editor.putBoolean("disableTrackingLinks", FeatureFlags.disableTrackingLinks);
        editor.putBoolean("openLinksExternally", FeatureFlags.openLinksExternally);

        // Misc
        editor.putBoolean("isMiscEnabled", FeatureFlags.isMiscEnabled);
        editor.putBoolean("disableStoryFlipping", FeatureFlags.disableStoryFlipping);
        editor.putBoolean("disableVideoAutoPlay", FeatureFlags.disableVideoAutoPlay);
        editor.putBoolean("spoofLastSeen", FeatureFlags.spoofLastSeen);
        editor.putBoolean("spoofLocation", FeatureFlags.spoofLocation);
        editor.putString("spoofLat", String.valueOf(FeatureFlags.spoofLat));
        editor.putString("spoofLng", String.valueOf(FeatureFlags.spoofLng));
        editor.putString("spoofLabel", FeatureFlags.spoofLabel);
        editor.putString("spoofRecent", FeatureFlags.spoofRecent);
        editor.putInt("forceReelQuality", FeatureFlags.forceReelQuality);
        editor.putBoolean("disableRepost", FeatureFlags.disableRepost);
        editor.putBoolean("hideShareCreateGroup", FeatureFlags.hideShareCreateGroup);
        editor.putBoolean("hideFeedShareButton", FeatureFlags.hideFeedShareButton);
        editor.putBoolean("hideFeedSaveButton", FeatureFlags.hideFeedSaveButton);
        editor.putBoolean("hideFeedRepostButton", FeatureFlags.hideFeedRepostButton);
        editor.putBoolean("hideFeedLikeCount", FeatureFlags.hideFeedLikeCount);
        editor.putBoolean("disableHighlights", FeatureFlags.disableHighlights);
        editor.putBoolean("hideHiddenRequests", FeatureFlags.hideHiddenRequests);
        editor.putBoolean("removeEmptyBottomSpace", FeatureFlags.removeEmptyBottomSpace);
        editor.putBoolean("hideStoryFollowButton", FeatureFlags.hideStoryFollowButton);
        editor.putBoolean("hideReelsFollowButton", FeatureFlags.hideReelsFollowButton);
        editor.putBoolean("loopStories", FeatureFlags.loopStories);
        editor.putBoolean("disableDisappearingSwipe", FeatureFlags.disableDisappearingSwipe);
        editor.putBoolean("hideChatCallButtons", FeatureFlags.hideChatCallButtons);
        editor.putBoolean("filterStoryTray", FeatureFlags.filterStoryTray);
        editor.putBoolean("customLikeAnimation", FeatureFlags.customLikeAnimation);
        editor.putBoolean("customStoryRingSize", FeatureFlags.customStoryRingSize);
        editor.putBoolean("resumeReels", FeatureFlags.resumeReels);
        editor.putBoolean("externalDownloader", FeatureFlags.externalDownloader);
        editor.putBoolean("markReadAfterReply", FeatureFlags.markReadAfterReply);
        editor.putString("storyFilterTypes", FeatureFlags.storyFilterTypes);
        editor.putString("storyFilterUsers", FeatureFlags.storyFilterUsers);
        editor.putString("likeAnimation", FeatureFlags.likeAnimation);
        editor.putString("externalDownloaderPackage", FeatureFlags.externalDownloaderPackage);
        editor.putString("focusLockUntil", FeatureFlags.focusLockUntil);
        editor.putInt("storyRingSizeDp", FeatureFlags.storyRingSizeDp);
        editor.putBoolean("exactTimestamps", FeatureFlags.exactTimestamps);
        editor.putBoolean("likeUndo", FeatureFlags.likeUndo);
        editor.putBoolean("profileFollowsYouLabel", FeatureFlags.profileFollowsYouLabel);
        editor.putBoolean("fancyBioFont", FeatureFlags.fancyBioFont);
        editor.putBoolean("copyProfileUsername", FeatureFlags.copyProfileUsername);
        editor.putBoolean("confirmFollow", FeatureFlags.confirmFollow);
        editor.putBoolean("confirmUnfollow", FeatureFlags.confirmUnfollow);
        editor.putBoolean("savedOnProfile", FeatureFlags.savedOnProfile);
        editor.putBoolean("lockSavedCollections", FeatureFlags.lockSavedCollections);
        editor.putString("lockedCollections", FeatureFlags.lockedCollections);
        editor.putBoolean("storyViewerSearch", FeatureFlags.storyViewerSearch);
        editor.putBoolean("storyLinks", FeatureFlags.storyLinks);
        editor.putBoolean("storyInfo", FeatureFlags.storyInfo);
        editor.putBoolean("commentSearch", FeatureFlags.commentSearch);
        editor.putBoolean("safePacing", FeatureFlags.safePacing);
        editor.putBoolean("followListExport", FeatureFlags.followListExport);
        editor.putBoolean("followersHistory", FeatureFlags.followersHistory);
        editor.putBoolean("showFollowerToast", FeatureFlags.showFollowerToast);
        editor.putBoolean("showFeatureToasts", FeatureFlags.showFeatureToasts);
        editor.putBoolean("enableStoryMentions", FeatureFlags.enableStoryMentions);
        editor.putBoolean("disableDiscoverPeople", FeatureFlags.disableDiscoverPeople);
        editor.putBoolean("removeBuildExpiredPopup", FeatureFlags.removeBuildExpiredPopup);
        editor.putBoolean("enableCopyComment", FeatureFlags.enableCopyComment);
        editor.putBoolean("enableCaptionCopy", FeatureFlags.enableCaptionCopy);
        editor.putBoolean("disableDoubleTapLike", FeatureFlags.disableDoubleTapLike);
        editor.putBoolean("enablePhotoZoom", FeatureFlags.enablePhotoZoom);
        editor.putBoolean("enablePostDownload", FeatureFlags.enablePostDownload);
        editor.putBoolean("enableStoryDownload", FeatureFlags.enableStoryDownload);
        editor.putBoolean("enableReelDownload", FeatureFlags.enableReelDownload);
        editor.putBoolean("enableProfileDownload", FeatureFlags.enableProfileDownload);
        editor.putBoolean("downloaderUsernameFolder", FeatureFlags.downloaderUsernameFolder);
        editor.putBoolean("downloaderAddTimestamp", FeatureFlags.downloaderAddTimestamp);
        editor.putBoolean("copyMediaLink", FeatureFlags.copyMediaLink);
        editor.putBoolean("saveInstants", FeatureFlags.saveInstants);
        editor.putBoolean("uploadInstants", FeatureFlags.uploadInstants);
        editor.putBoolean("cacheStories", FeatureFlags.cacheStories);
        editor.putBoolean("customFontEnabled", FeatureFlags.customFontEnabled);
        editor.putString("customFontPath", FeatureFlags.customFontPath);
        editor.putString("navTabOrder", FeatureFlags.navTabOrder);
        editor.putString("startupTab", FeatureFlags.startupTab);
        editor.putString("customShareDomain", FeatureFlags.customShareDomain);
        editor.putString("exactTimestampFormat", FeatureFlags.exactTimestampFormat);
        editor.putBoolean("customEmojiEnabled", FeatureFlags.customEmojiEnabled);
        editor.putString("customEmojiPath", FeatureFlags.customEmojiPath);
        editor.putString("downloaderCustomPath", FeatureFlags.downloaderCustomPath);
        editor.putString("downloaderCustomUri",  FeatureFlags.downloaderCustomUri);

        // Custom Theme
        editor.putBoolean("customThemeEnabled", FeatureFlags.customThemeEnabled);
        editor.putInt("themePresetId", FeatureFlags.themePresetId);
        editor.putInt("themeLightPresetId", FeatureFlags.themeLightPresetId);
        editor.putString("themePaletteJson", FeatureFlags.themePaletteJson);

        for (String flag : ExtrasFeatures.flags()) editor.putBoolean(flag, ExtrasFeatures.get(flag));
        io.github.somilkhan.instaeclipse2.utils.feature.CatalogPrefs.save(editor);

        editor.apply();
        stampChangedKeys(before);
        // Instagram -> companion: so the companion app shows what was just changed here.
        CompanionSync.pushAsync(appContext);

        FeatureManager.refreshFeatureStatus();
    }

    /**
     * isGhostModeEnabled is the Ghost Mode master switch: derive it from its child features and
     * fix a stale stored copy (older builds always saved false), so the prefs Instagram hands the
     * companion and the sync log agree with the switch. Not stamped: it is never a user choice.
     */
    private static void syncGhostMasterState() {
        boolean master = FeatureFlags.ghostMasterState();
        FeatureFlags.isGhostModeEnabled = master;
        if (!prefs.contains("isGhostModeEnabled") || prefs.getBoolean("isGhostModeEnabled", false) != master) {
            prefs.edit().putBoolean("isGhostModeEnabled", master).apply();
        }
    }

    /** Marks keys whose value this save changed, so an older companion value never overrides them. */
    private static void stampChangedKeys(java.util.Map<String, ?> before) {
        long now = System.currentTimeMillis();
        SharedPreferences.Editor e = null;
        for (java.util.Map.Entry<String, ?> entry : prefs.getAll().entrySet()) {
            String k = entry.getKey();
            if (k.startsWith("__")) continue;
            if (java.util.Objects.equals(before.get(k), entry.getValue())) continue;
            if (e == null) e = prefs.edit();
            e.putLong("__igts_" + k, now);
        }
        if (e != null) e.apply();
    }

    /**
     * Releases Extreme Mode once a timed Focus Lock is over. Idempotent, so it is safe on every
     * load in both processes; returns true when it changed something.
     */
    public static boolean expireFocusLock() {
        if (!io.github.somilkhan.instaeclipse2.utils.feature.FocusLock.isExpired(
                FeatureFlags.focusLockUntil, System.currentTimeMillis())) return false;
        FeatureFlags.isExtremeMode = false;
        FeatureFlags.focusLockUntil = "";
        if (prefs != null) prefs.edit().putBoolean("isExtremeMode", false).putString("focusLockUntil", "").apply();
        return true;
    }

    public static void loadAllFlags(Context context) {
        if (prefs == null) {
            prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
            // Companion only: carry settings over from builds that used the old name. Inside
            // Instagram the old file may belong to the original module, and CompanionSync.pull
            // refills ours from the companion anyway.
            if (!hostProcess && prefs.getAll().isEmpty()) migrateLegacy(context, prefs);
        }

        // Eclipse 2 Minimal (v11, InstaEclipse whole copy): load the flags the
        // InstaEclipse view-once method needs — "Unlock View-Once/Twice" is loaded
        // below, and here the DM-media download switch (SAVE_MEDIA interception),
        // "Keep Disappearing Messages" (ephemeral keep) and "Hide View Once
        // Opened" (seen-report suppression). All OFF by default. The removed
        // v1–v10 view-once row / auto-save flags are never loaded, so a stale
        // stored pref can never turn the deleted technique back on.
        FeatureFlags.enableDmMediaDownload = prefs.getBoolean("enableDmMediaDownload", false);
        FeatureFlags.keepEphemeralMessages = prefs.getBoolean("keepEphemeralMessages", false);
        FeatureFlags.isGhostViewOnce = prefs.getBoolean("isGhostViewOnce", false);
        FeatureFlags.hideNotesTray = prefs.getBoolean("hideNotesTray", false);
        // v8 restored: screenshot bypass + permanent save. Both OFF by default
        // and never auto-enabled — the user turns them on himself.
        FeatureFlags.isGhostScreenshot = prefs.getBoolean("isGhostScreenshot", false);
        FeatureFlags.allowScreenshots = prefs.getBoolean("allowScreenshots", false);
        FeatureFlags.permanentViewMode = prefs.getBoolean("permanentViewMode", false);

        // Downloader options used by the view-once save paths.
        FeatureFlags.downloaderUseOriginal = prefs.getBoolean("downloaderUseOriginal", true);
        FeatureFlags.downloaderQualityMaxShortSide = prefs.getInt("downloaderQualityMaxShortSide", 0);
        FeatureFlags.downloaderCompatibility = prefs.getBoolean("downloaderCompatibility", false);
        FeatureFlags.downloaderAllowFallback = prefs.getBoolean("downloaderAllowFallback", false);
        FeatureFlags.downloaderUsernameFolder = prefs.getBoolean("downloaderUsernameFolder", false);
        FeatureFlags.downloaderAddTimestamp = prefs.getBoolean("downloaderAddTimestamp", false);
        FeatureFlags.offerAudioDownload = prefs.getBoolean("offerAudioDownload", false);
        FeatureFlags.downloaderCustomPath = prefs.getString("downloaderCustomPath", "");
        FeatureFlags.downloaderCustomUri = prefs.getString("downloaderCustomUri", "");

        // Custom Theme
        FeatureFlags.customThemeEnabled = prefs.getBoolean("customThemeEnabled", false);
        FeatureFlags.themePresetId = prefs.getInt("themePresetId", 1);
        // #251: "theme in dark mode only" is the default so a custom theme never breaks light mode
        // (a dark palette's surfaces/text are illegible on IG's light chrome). The old default was 0
        // ("same theme as dark mode"), which rendered light mode unreadable; migrate it to -1 once
        // so existing users are fixed, without overriding anyone who later re-selects it on purpose.
        FeatureFlags.themeLightPresetId = prefs.getInt("themeLightPresetId", -1);
        if (!prefs.getBoolean("themeLightMigratedV1", false)) {
            if (FeatureFlags.themeLightPresetId == 0) FeatureFlags.themeLightPresetId = -1;
            prefs.edit()
                    .putInt("themeLightPresetId", FeatureFlags.themeLightPresetId)
                    .putBoolean("themeLightMigratedV1", true)
                    .apply();
        }
        FeatureFlags.themePaletteJson = prefs.getString("themePaletteJson", "");

        for (String flag : ExtrasFeatures.flags()) ExtrasFeatures.set(flag, prefs.getBoolean(flag, false));
        io.github.somilkhan.instaeclipse2.utils.feature.CatalogPrefs.load(prefs);
        expireFocusLock();

        FeatureManager.refreshFeatureStatus();
    }

    private static double readDoublePref(SharedPreferences p, String key, double fallback) {
        try {
            return Double.parseDouble(p.getString(key, String.valueOf(fallback)));
        } catch (Throwable ignored) {
            return fallback;
        }
    }
}
