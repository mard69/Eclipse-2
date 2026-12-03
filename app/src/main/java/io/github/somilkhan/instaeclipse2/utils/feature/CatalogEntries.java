package io.github.somilkhan.instaeclipse2.utils.feature;

import static io.github.somilkhan.instaeclipse2.utils.feature.FeatureCatalog.*;

import io.github.somilkhan.instaeclipse2.R;

/**
 * Every catalog feature, one line each, grouped by menu section. Entries added in
 * {@link FeatureCatalog#CURRENT_RELEASE} show a "New" badge in the menu.
 *
 * <p>Keys are stable pref keys: never rename one without adding a {@link FeatureCatalog#LEGACY} alias.
 */
final class CatalogEntries {
    private CatalogEntries() {}

    static Entry[] build() {
        return flatten(
                // ---- Messages: composer buttons ----
                hook("HideComposerButtons",
                bool("hide_composer_camera", S_MESSAGES, R.string.cat_hide_composer_camera, R.string.cat_hide_composer_camera_s, R.drawable.ic_mi_hide_composer_camera),
                bool("hide_composer_gallery", S_MESSAGES, R.string.cat_hide_composer_gallery, R.string.cat_hide_composer_gallery_s, R.drawable.ic_mi_hide_composer_gallery),
                bool("hide_composer_voice", S_MESSAGES, R.string.cat_hide_composer_voice, R.string.cat_hide_composer_voice_s, R.drawable.ic_mi_hide_composer_voice),
                bool("hide_composer_sticker", S_MESSAGES, R.string.cat_hide_composer_sticker, R.string.cat_hide_composer_sticker_s, R.drawable.ic_mi_hide_composer_sticker)),
                hook("FullscreenBars",
                bool("fullscreen_home", S_FEED, R.string.cat_fullscreen_home, R.string.cat_fullscreen_home_s, R.drawable.ic_mi_fullscreen_home),
                bool("fullscreen_reels", S_REELS, R.string.cat_fullscreen_reels, R.string.cat_fullscreen_reels_s, R.drawable.ic_mi_fullscreen_reels)),
                hook("SkipRecentSearches", bool("privacy_recent_searches", S_PRIVACY, R.string.cat_privacy_recent_searches, R.string.cat_privacy_recent_searches_s, R.drawable.ic_mi_privacy_recent_searches)),
                hook("SplitMediaByType",
                bool("split_media_by_type", S_DOWNLOADS, R.string.cat_split_media_by_type, R.string.cat_split_media_by_type_s, R.drawable.ic_mi_split_media_by_type),
                text("download_name_template", null, S_DOWNLOADS, R.string.cat_download_name_template, R.string.cat_download_name_template_s, R.drawable.ic_ui_edit)),
                hook("ActiveTime",
                bool("exact_active_time", S_MESSAGES, R.string.cat_exact_active_time, R.string.cat_exact_active_time_s, R.drawable.ic_mi_exact_active_time),
                bool("accurate_active_status", S_MESSAGES, R.string.cat_accurate_active_status, R.string.cat_accurate_active_status_s, R.drawable.ic_mi_accurate_active_status)),
                hook("HideNoteReshare", bool("hide_note_reshare", S_MESSAGES, R.string.cat_hide_note_reshare, R.string.cat_hide_note_reshare_s, R.drawable.ic_mi_hide_note_reshare)),

                // ---- Profiles: tabs ----
                hook("HideProfileTabs",
                bool("hide_profile_reels_tab", S_PROFILES, R.string.cat_hide_profile_reels_tab, R.string.cat_hide_profile_reels_tab_s, R.drawable.ic_mi_hide_profile_reels_tab),
                bool("hide_profile_reposts_tab", S_PROFILES, R.string.cat_hide_profile_reposts_tab, R.string.cat_hide_profile_reposts_tab_s, R.drawable.ic_mi_hide_profile_reposts_tab),
                bool("hide_profile_tagged_tab", S_PROFILES, R.string.cat_hide_profile_tagged_tab, R.string.cat_hide_profile_tagged_tab_s, R.drawable.ic_mi_hide_profile_tagged_tab)),
                hook("HideProfileNoteBubble", bool("hide_profile_note_bubble", S_PROFILES, R.string.cat_hide_profile_note_bubble, R.string.cat_hide_profile_note_bubble_s, R.drawable.ic_mi_hide_profile_note_bubble)),

                // ---- Gestures ----
                hook("DisablePullToRefresh", bool("disable_pull_to_refresh", S_GESTURES, R.string.cat_disable_pull_to_refresh, R.string.cat_disable_pull_to_refresh_s, R.drawable.ic_mi_disable_pull_to_refresh)),
                hook("DisableSwipeNavigation", bool("disable_swipe_to_navigate", S_GESTURES, R.string.cat_disable_swipe_to_navigate, R.string.cat_disable_swipe_to_navigate_s, R.drawable.ic_mi_disable_swipe_to_navigate)),
                hook("KeepHomeOnRetap", bool("disable_home_retap_refresh", S_GESTURES, R.string.cat_disable_home_retap_refresh, R.string.cat_disable_home_retap_refresh_s, R.drawable.ic_mi_disable_home_retap_refresh)),
                hook("BackLeavesHome", bool("back_leaves_home", S_GESTURES, R.string.cat_back_leaves_home, R.string.cat_back_leaves_home_s, R.drawable.ic_mi_back_leaves_home)),
                hook("DisablePinchZoom", bool("disable_pinch_zoom", S_GESTURES, R.string.cat_disable_pinch_zoom, R.string.cat_disable_pinch_zoom_s, R.drawable.ic_mi_disable_pinch_zoom)),
                hook("DisableLongPressPreview", bool("disable_long_press_preview", S_GESTURES, R.string.cat_disable_long_press_preview, R.string.cat_disable_long_press_preview_s, R.drawable.ic_mi_disable_long_press_preview)),
                hook("ConfirmRefresh", bool("confirm_refresh", S_GESTURES, R.string.cat_confirm_refresh, R.string.cat_confirm_refresh_s, R.drawable.ic_mi_confirm_refresh)),
                hook("DisableStorySwipeReply", bool("disable_story_swipe_reply", S_GESTURES, R.string.cat_disable_story_swipe_reply, R.string.cat_disable_story_swipe_reply_s, R.drawable.ic_mi_disable_story_swipe_reply)),
                hook("ForceReelQuality",
                        bool("data_saver_mobile", S_REELS, R.string.cat_data_saver_mobile, R.string.cat_data_saver_mobile_s, R.drawable.ic_mi_data_saver_mobile),
                        number("data_saver_max_height", "data_saver_mobile", S_REELS, R.string.cat_data_saver_height, R.string.cat_data_saver_height_s, R.drawable.ic_ui_movie, 480, 240, 1080, 120)),
                hook("DisableHdrBoost", bool("disable_hdr_boost", S_REELS, R.string.cat_disable_hdr_boost, R.string.cat_disable_hdr_boost_s, R.drawable.ic_mi_disable_hdr_boost)),
                hook("CommentsWithoutKeyboard", bool("comments_without_keyboard", S_LIKES, R.string.cat_comments_without_keyboard, R.string.cat_comments_without_keyboard_s, R.drawable.ic_mi_comments_without_keyboard)),
                hook("SecretVoiceNotes", bool("secret_voice_notes", S_GHOST, R.string.cat_secret_voice_notes, R.string.cat_secret_voice_notes_s, R.drawable.ic_mi_secret_voice_notes)),
                hook("BlendVisits", bool("hide_blend_visits", S_PRIVACY, R.string.cat_hide_blend_visits, R.string.cat_hide_blend_visits_s, R.drawable.ic_mi_hide_blend_visits)),
                hook("HideInterestPrompt", bool("hide_interest_prompt", S_FEED, R.string.cat_hide_interest_prompt, R.string.cat_hide_interest_prompt_s, R.drawable.ic_mi_hide_interest_prompt)),

                // ---- Content filters (feed parser) ----
                hook("ContentFilter",
                bool("hide_chosen_accounts", S_FILTER, R.string.cat_hide_chosen_accounts, R.string.cat_hide_chosen_accounts_s, R.drawable.ic_mi_hide_chosen_accounts),
                text("content_filter_accounts", "hide_chosen_accounts", S_FILTER, R.string.cat_content_filter_accounts, R.string.cat_content_filter_accounts_s, R.drawable.ic_mi_content_filter_accounts),
                bool("hide_caption_words", S_FILTER, R.string.cat_hide_caption_words, R.string.cat_hide_caption_words_s, R.drawable.ic_mi_hide_caption_words),
                text("content_filter_words", "hide_caption_words", S_FILTER, R.string.cat_content_filter_words, R.string.cat_content_filter_words_s, R.drawable.ic_mi_content_filter_words),
                bool("hide_ai_labeled", S_FILTER, R.string.cat_hide_ai_labeled, R.string.cat_hide_ai_labeled_s, R.drawable.ic_mi_hide_ai_labeled),
                bool("hide_paid_partnerships", S_FILTER, R.string.cat_hide_paid_partnerships, R.string.cat_hide_paid_partnerships_s, R.drawable.ic_mi_hide_paid_partnerships)),

                BatchEntries.build());
    }
}
