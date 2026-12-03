# Hand-reviewed MyInsta 27.1.1 -> Eclipse 2 parity mapping (Phase 3).
# Key: MyInsta settings item id (from the APK's i18n catalog; names only, no code or assets).
# Value: (status, eclipse_impl, decision, reason)
#   status: existing | partial | missing | duplicate | incompatible | container | branding
#   eclipse_impl: registry feature id(s) and/or pref keys ("-" when none)
#   decision: keep | improve | replace | port | defer | reject | n/a
# Rows whose decision is defer/reject must give a reason that names the blocker.

C = ("container", "-", "n/a", "MyInsta settings page/group, not a feature; its items are rows of their own")
B = ("branding", "-", "n/a", "MyInsta branding/credits/version text; Eclipse 2 keeps its own branding (handoff: no MyInsta assets)")

def D(impl="-", why=""):  # missing, deferred
    return ("missing", impl, "defer", why)

ANALYZER = "needs Analyzer v2 (automated list paging): account-safety risk, owner decision + device testing required"
HISTORY = "needs a local History store + viewer UI (new feature area, >1,500 lines); planned for a release after 0.10.0"
FOLD = "no foldable/flip device or emulator profile for verification; layout work is device-specific"
MEDIA_CENTER = "needs a downloads database + browser UI (new feature area); planned for a release after 0.10.0"
FILTER = "needs a feed-item filter on the HideSuggestedFeedItems path + list editor UI; not resolved on 457 yet"
LIKEP = "LikeUndo covers feed/reels with a fixed 4 s window; per-area delay needs extra like-sender lookups on 457"
UNSENT = "KeepUnsentMessages keeps text/media generally; per-type switches need resolver changes + device test"
SMALL = "low impact; needs a new 457 lookup and device test; queued for a release after 0.10.0"

MAP = {
 "about_backup": C, "about_help": C, "about_settings": C, "advanced_settings": C, "analyzer_settings": C,
 "dev_settings": C, "discover_people_settings": C, "distraction_settings": C, "downloads_settings": C,
 "feed_settings": C, "foldable_settings": C, "ghost_mode_settings": C, "help_settings": C,
 "history_settings": C, "history_storage_settings": C, "instants_settings": C, "like_protection_settings": C,
 "messages_settings": C, "navigation_tabs_settings": C, "personalization_settings": C, "presentation": C,
 "privacy_settings": C, "profiles_settings": C, "reels_settings": C, "security_settings": C, "settings_page": C,
 "stories_settings": C, "suggested_content_settings": C, "unsent_settings": C, "update_settings": C,
 "restart": C, "risk": C,
 "build_variant": B, "insta_version_num": B, "version_num": B, "credits_features": B, "credits_team": B,
 "credits_translators": B, "original_credits": B, "original_myinsta": B, "project_developers": B,
 "project_maintainer": B, "support_myinsta": B,
 "project_discord": ("incompatible", "-", "reject", "Eclipse 2 has no Discord; owner: GitHub + Telegram only"),
 "project_telegram": ("missing", "HelpFragment Community card (RepoLinks.TELEGRAM_URL)", "port", "Telegram https://t.me/Eclipse2discussion; copies the link if no browser"),
 "project_releases": ("partial", "UpdateManagerActivity (RepoLinks.RELEASES_URL)", "improve", "Releases page button + in-app update manager"),
 "project_issues": ("existing", "RepoLinks (GitHub issues)", "keep", ""),
 "project_source": ("existing", "RepoLinks (GitHub) + Community Star button", "keep", "Star action opens the repo"),
 "project_wiki": D("docs/", "Eclipse docs live in the repo; a wiki is an owner/community decision"),
 "ota_official_source": ("partial", "UrlPolicy + RepoLinks", "improve", "only GitHub Releases of somilkhan/Eclipse-2 are trusted; other hosts are refused"),

 # Ghost / privacy
 "remove_seen_dms": ("existing", "GhostSeen", "keep", ""),
 "remove_typing_status": ("existing", "GhostTyping", "keep", ""),
 "remove_seen_stories": ("existing", "GhostStories", "keep", ""),
 "remove_seen_lives": ("existing", "GhostLive", "keep", "SILENT in 457 offline verify: device check required"),
 "remove_screenshot_notification": ("existing", "GhostScreenshot", "keep", ""),
 "hide_view_once_opened": ("existing", "GhostViewOnce", "keep", ""),
 "permanent_view_once_media": ("existing", "PermanentViewMode", "keep", ""),
 "unlimited_view_once_replays": ("partial", "PermanentViewMode", "keep", "replay covered by view-once unlock; replay-receipt path to confirm on device"),
 "allow_screenshots_dms": ("existing", "AllowScreenshots", "keep", ""),
 "ghostmod_status_navbar": D("isGhostModeEnabled, quickToggle*", SMALL),
 "ghostmod_status_quick_only": D("quickToggle*", "depends on the ghost status icon row"),
 "hide_active_status": ("partial", "SpoofLastSeen", "keep", "Eclipse freezes last seen; SILENT in 457 offline verify, device check required"),
 "accurate_active_status": ("existing", "ActiveTime (accurate_active_status)", "port", "ported in 0.10.0 batch 3 (catalog switch; presence label)"),
 "exact_active_time": ("existing", "ActiveTime (exact_active_time)", "port", "ported in 0.10.0 batch 3 (catalog switch; presence label)"),
 "secret_voice_notes": D("-", "needs the voice 'played' receipt sender on 457; not resolved yet"),
 "seen_after_reply": ("existing", "MarkReadAfterReply", "keep", ""),
 "seen_after_reacting": D("MarkReadAfterReply", "needs the reaction-sent callback on 457"),
 "local_read": D("ReadReceiptChats", "needs local-only read state in the inbox model; risky to fake"),
 "chat_seen_button": ("existing", "GhostSeen (GhostDMMarkAsReadHook, thread menu)", "keep", ""),
 "mark_chat_read": ("existing", "GhostSeen (GhostDMMarkAsReadHook)", "keep", ""),
 "story_mark_seen": ("partial", "GhostStories quick toggle", "keep", "explicit per-story 'mark seen' action deferred: needs story-menu insertion on 457"),
 "story_seen_after_interaction": D("GhostStories", "needs story like/reply success callback on 457"),
 "hide_blend_visits": ("partial", "HideDmBlend", "defer", "Eclipse hides Blend; suppressing the visit receipt needs the Blend visit request on 457"),
 "privacy_analytics": ("existing", "isAnalyticsBlocked (IGNetworkInterceptor)", "keep", "registry gap: not a separate registry feature yet"),
 "privacy_disableads": ("existing", "AdBlocker", "keep", ""),
 "privacy_cachebatch": D("-", SMALL),
 "privacy_recent_searches": ("existing", "SkipRecentSearches (privacy_recent_searches)", "port", "ported in 0.10.0 batch 3 (catalog switch)"),
 "clean_shared_links": ("existing", "DisableTrackingLinks", "keep", ""),
 "block_background_alarms": D("-", "blocking IG alarms can break notifications; needs device testing first"),
 "log_requests": ("partial", "ModuleLog / LogExport", "keep", "Eclipse logs module events, not request hostnames"),
 "diagnostic_report": ("existing", "CrashReporter + LogExport", "keep", ""),
 "myinsta_resume": D("CrashReporter", "needs crash-loop counter at module start + safe-mode UI; queued for Phase 4 QA"),

 # Locks
 "biometric_app": ("existing", "LockWholeApp (lockUseFingerprint)", "keep", ""),
 "biometric_app_grace": D("LockWholeApp", SMALL),
 "biometric_device_credential": D("LockWholeApp", "needs BiometricPrompt DEVICE_CREDENTIAL path + device test"),
 "biometric_direct_messages": ("existing", "LockDirectMessages", "keep", ""),
 "biometric_hidden_chats": ("partial", "HideSpecificChats + LockDirectMessages", "keep", "hidden chats sit behind the DM lock"),
 "biometric_settings": D("-", "companion-settings lock is new UI; queued for Phase 4"),
 "biometric_unsent": D("KeepUnsentMessages", "needs lock gate on the unsent log screen; queued for Phase 4"),
 "biometric_analyzer": D("-", ANALYZER), "security_analyzer": D("-", ANALYZER),
 "biometric_history": D("-", HISTORY), "security_history": D("-", HISTORY),
 "hidden_chats": ("existing", "HideSpecificChats", "keep", ""),
 "hidden_chats_enabled": ("existing", "HideSpecificChats", "keep", ""),

 # Relationship / follows
 "add_follows_indicator": ("existing", "ProfileFollowsYou + FollowListLabels (profileFollowsYouLabel)", "improve", "four inline states on the profile header, and Following-list rows that do not follow back are marked, which is MyInsta's own scope for the setting (FollowListLabels: IG row ids, relationship read off the row's user model, no DexKit). 457 fix: the viewed User is found by a bounded search from the fragment (ProfileUserFinder) because 457's UserDetailViewModel has no field of the User type, which is why the label never appeared on the owner's device. NONE now reads 'You don't follow each other' (it means neither direction)"),
 "follow_back_tracking": ("existing", "FollowersHistory", "keep", ""),
 "recent_unfollowers": ("existing", "FollowersHistory", "keep", ""),
 "analyzer_open": ("partial", "FollowersHistory + FollowListExport", "keep", "Eclipse compares lists you scroll yourself"),
 "analyzer_safety": ("partial", "safePacing (SafePacer)", "keep", ""),
 "analyzer_full_update": D("-", ANALYZER), "analyzer_quick_check": D("-", ANALYZER),
 "analyzer_full_ready_notify": D("-", ANALYZER), "analyzer_keep_changes": D("-", ANALYZER),
 "analyzer_keep_list": D("-", ANALYZER), "analyzer_own_actions": D("-", ANALYZER),
 "analyzer_profile_button": D("-", ANALYZER), "analyzer_profile_changes": D("-", ANALYZER),
 "analyzer_reminder": D("-", ANALYZER), "analyzer_update_log": D("-", ANALYZER),
 "analyzer_clear_account": D("FollowersHistory", ANALYZER),
 "confirm_follow": ("missing", "ConfirmFollow (confirmFollow)", "port", "ported: performClick gate on FollowButtonBase.getCurrentTextType() (FOLLOW/FOLLOW_BACK)"),
 "confirm_unfollow": ("missing", "ConfirmFollow (confirmUnfollow)", "port", "ported: same gate; FOLLOWING/UNFOLLOW and REQUESTED (cancel request)"),
 "confirm_calls": D("HideChatCallButtons", "needs call-start entry points on 457; queued for next batch"),
 "confirm_refresh": ("existing", "ConfirmRefresh (confirm_refresh)", "port", "ported in 0.10.0 batch 3 (catalog switch)"),

 # Feed / suggestions / focus
 "hide_suggested_posts": ("existing", "HideSuggestionsInFeed", "keep", "one toggle covers posts/reels/stories/other"),
 "hide_suggested_reels": ("partial", "HideSuggestionsInFeed", "keep", "covered by the single toggle"),
 "hide_suggested_stories": ("partial", "HideSuggestionsInFeed", "keep", "covered by the single toggle"),
 "hide_suggested_other": ("partial", "HideSuggestionsInFeed", "keep", "covered by the single toggle"),
 "hide_suggested_threads": ("existing", "HideThreadsSuggestions", "keep", ""),
 "hide_discover_home": ("partial", "DisableDiscoverPeople", "keep", "one toggle; SILENT in 457 offline verify"),
 "hide_discover_profile": ("partial", "DisableDiscoverPeople", "keep", "one toggle"),
 "hide_discover_follow_lists": ("partial", "DisableDiscoverPeople", "keep", "one toggle"),
 "hide_discover_inbox": D("DisableDiscoverPeople", SMALL), "hide_discover_news": D("DisableDiscoverPeople", SMALL),
 "hide_discover_reels": D("DisableDiscoverPeople", SMALL), "hide_discover_search": D("DisableDiscoverPeople", SMALL),
 "hide_discover_stories": D("DisableDiscoverPeople", SMALL),
 "hide_interest_prompt": ("existing", "HideInterestPrompt (hide_interest_prompt)", "port", "ported in 0.10.0 batch 2 (catalog switch)"), "hide_ai_labeled": ("existing", "ContentFilter (hide_ai_labeled)", "port", "ported in parity-complete batch C (feed filter on HideSuggestedFeedItems path)"), "hide_paid_partnerships": ("existing", "ContentFilter (hide_paid_partnerships)", "port", "ported in parity-complete batch C (feed filter on HideSuggestedFeedItems path)"),
 "hide_caption_words": ("existing", "ContentFilter (hide_caption_words)", "port", "ported in parity-complete batch C (feed filter on HideSuggestedFeedItems path)"), "hide_chosen_accounts": ("existing", "ContentFilter (hide_chosen_accounts)", "port", "ported in parity-complete batch C (feed filter on HideSuggestedFeedItems path)"),
 "content_filter_accounts": ("existing", "ContentFilter (content_filter_accounts)", "port", "ported in parity-complete batch C (feed filter on HideSuggestedFeedItems path)"), "content_filter_words": ("existing", "ContentFilter (content_filter_words)", "port", "ported in parity-complete batch C (feed filter on HideSuggestedFeedItems path)"),
 "remove_posts": ("existing", "isDistractionFree: disableFeed", "keep", ""),
 "remove_reels": ("existing", "isDistractionFree: disableReels", "keep", ""),
 "remove_explore": ("existing", "isDistractionFree: disableExplore", "keep", ""),
 "remove_comments": ("existing", "isDistractionFree: disableComments", "keep", ""),
 "remove_stories": ("existing", "hideStoriesTray (tray only); disableStories blocks stories entirely", "keep", "not duplicates: different scope, both kept"),
 "scroll_break": D("reelsAutoScroll", SMALL),
 "expand": None,
 "open_home_following": ("existing", "FollowingOnlyFeed / StartupTab", "keep", ""),
 "disable_home_retap_refresh": ("existing", "KeepHomeOnRetap (disable_home_retap_refresh)", "port", "ported in 0.10.0 batch 1 (catalog switch)"), "disable_pull_to_refresh": ("existing", "DisablePullToRefresh (disable_pull_to_refresh)", "port", "ported in 0.10.0 batch 1 (catalog switch)"),
 "feed_video_tap_pause": D("-", SMALL), "fullscreen_home": ("existing", "FullscreenBars (fullscreen_home)", "port", "ported in 0.10.0 batch 3 (catalog switch; system-bar hide, layout not re-framed)"), "fullscreen_reels": ("existing", "FullscreenBars (fullscreen_reels)", "port", "ported in 0.10.0 batch 3 (catalog switch; system-bar hide, layout not re-framed)"),
 "back_leaves_home": ("existing", "BackLeavesHome (back_leaves_home)", "port", "ported in 0.10.0 batch 1 (catalog switch)"), "comments_without_keyboard": ("existing", "CommentsWithoutKeyboard (comments_without_keyboard)", "port", "ported in 0.10.0 batch 2 (catalog switch)"), "comment_gif_name": D("-", SMALL),
 "disable_long_press_preview": ("existing", "DisableLongPressPreview (disable_long_press_preview)", "port", "ported in 0.10.0 batch 1 (catalog switch)"), "disable_pinch_zoom": ("existing", "DisablePinchZoom (disable_pinch_zoom)", "port", "ported in 0.10.0 batch 1 (catalog switch)"),
 "disable_swipe_to_navigate": ("existing", "DisableSwipeNavigation (disable_swipe_to_navigate)", "port", "ported in 0.10.0 batch 1 (catalog switch)"), "disable_story_swipe_reply": ("existing", "DisableStorySwipeReply (disable_story_swipe_reply)", "port", "ported in 0.10.0 batch 2 (catalog switch)"),
 "disable_hdr_boost": ("existing", "DisableHdrBoost (disable_hdr_boost)", "port", "ported in 0.10.0 batch 2 (catalog switch)"), "data_saver_mobile": ("existing", "ForceReelQuality (data_saver_mobile)", "port", "ported: metered-network check (ConnectivityManager) lowers the existing ForceReelQuality cap; same 457 hook"),
 "exact_post_dates": ("existing", "ExactTimestamps", "keep", ""),
 "exact_post_date_format": ("partial", "ExactTimestamps (TimestampFormat)", "keep", "fixed format; chooser deferred (low impact)"),
 "post_date_format": ("partial", "ExactTimestamps (TimestampFormat)", "keep", "fixed format"),
 "open_links_externally": ("existing", "OpenLinksExternally", "keep", ""),
 "link_handling": ("existing", "App menu action (link_handling)", "port", "ported in 0.10.0 batch 3 (opens Android Open by default settings)"),
 "improve_photo_viewing": ("existing", "highResolutionImages", "keep", ""),
 "copy_comments": ("existing", "CopyComment + CaptionCopy", "keep", ""),
 "remove_empty_space": ("existing", "RemoveEmptyBottomSpace", "keep", ""),
 "home_myinsta_icon": ("partial", "in-Instagram Eclipse menu entry", "improve", "Phase 3 menu redesign"),
 "home_toolbar_settings": D("hideTab*", SMALL),

 # Likes
 "disable_twotap_likes_posts": ("existing", "DisableDoubleTapLike", "keep", ""),
 "disable_twotap_likes_reels": ("existing", "DisableDoubleTapLike", "keep", "feed + reels in one toggle"),
 "disable_twotap_likes_comments": ("existing", "DisableDoubleTapLike (DoubleTapExtrasHook)", "keep", ""),
 "disable_twotap_reactions_dms": ("existing", "DisableDoubleTapLike (DoubleTapExtrasHook)", "keep", ""),
 "like_animation": ("existing", "CustomLikeAnimation", "keep", ""),
 "like_protection_enabled": ("partial", "LikeUndo", "keep", LIKEP),
 "like_protection_delay": ("partial", "LikeUndo", "defer", LIKEP),
 "like_protection_notice": ("partial", "LikeUndo", "keep", "undo notice exists"),
 "like_protection_feed": ("partial", "LikeUndo", "keep", ""),
 "like_protection_reels": ("partial", "LikeUndo", "keep", ""),
 "like_protection_comments": D("LikeUndo", LIKEP), "like_protection_direct": D("LikeUndo", LIKEP),
 "like_protection_notes": D("LikeUndo", LIKEP), "like_protection_other": D("LikeUndo", LIKEP),
 "like_protection_posts": D("LikeUndo", LIKEP), "like_protection_stories": D("LikeUndo", LIKEP),

 # Reels / stories / video
 "disable_reels_scrolling": ("existing", "reelsLockScroll", "keep", ""),
 "disable_swipe_to_camera": ("existing", "disableSwipeToCamera", "keep", ""),
 "reels_seekbar_enabled": ("existing", "forceReelScrubber", "keep", ""),
 "reels_quality_hold": ("partial", "ForceReelQuality", "keep", "global quality, no hold gesture"),
 "video_playback_quality": ("partial", "ForceReelQuality", "keep", "not in 457 offline report: device check"),
 "reels_pinch_zoom": D("PhotoZoom", SMALL),
 "find_reel_origin": D("ResumeReels", SMALL), "find_reel_origin_wait": D("ResumeReels", SMALL),
 "disable_video_autoplay": ("existing", "DisableVideoAutoPlay", "keep", ""),
 "disable_stories_flipping": ("existing", "DisableStoryFlipping", "keep", ""),
 "loop_story": ("existing", "LoopStories", "keep", ""),
 "stories_sound_autoplay": D("-", SMALL),
 "story_mentions_indicator": ("partial", "StoryMentions", "keep", "menu list exists; @ count badge deferred"),
 "view_story_mentions": ("existing", "StoryMentions", "keep", ""),
 "story_results": ("partial", "StoryInfo", "keep", "sticker results view to confirm on device"),
 "story_ring_scale_factor": ("existing", "CustomStoryRingSize", "keep", ""),
 "story_upload_quality": ("existing", "MaxUploadQuality", "keep", ""),
 "story_viewer_search": ("existing", "StoryViewerSearch", "keep", ""),
 "story_organizer_enabled": ("partial", "FilterStoryTray", "keep", "filter exists; sort/age/organizer options deferred"),
 "story_organizer_continuous": D("FilterStoryTray", SMALL), "story_organizer_count": D("FilterStoryTray", SMALL),
 "story_organizer_friends": D("FilterStoryTray", SMALL), "story_organizer_hours": D("FilterStoryTray", SMALL),
 "story_organizer_muted": D("FilterStoryTray", SMALL), "story_organizer_order": D("FilterStoryTray", SMALL),
 "story_organizer_seen": D("FilterStoryTray", SMALL),
 "highlight_cover_viewer": D("ProfileDownload", SMALL),
 "modded_pfp_viewing": ("existing", "ProfileDownload", "keep", ""),

 # Profiles UI
 "hide_profile_highlights": ("existing", "DisableHighlights", "keep", ""),
 "hide_home_highlights": ("partial", "DisableHighlights", "keep", ""),
 "hide_profile_note_bubble": ("existing", "HideProfileNoteBubble (hide_profile_note_bubble)", "port", "ported in 0.10.0 batch 2 (catalog switch)"), "hide_profile_reels_tab": ("existing", "HideProfileTabs (hide_profile_reels_tab)", "port", "ported in 0.10.0 batch 1 (catalog switch)"),
 "hide_profile_reposts_tab": ("existing", "HideProfileTabs (hide_profile_reposts_tab)", "port", "ported in 0.10.0 batch 1 (catalog switch)"), "hide_profile_tagged_tab": ("existing", "HideProfileTabs (hide_profile_tagged_tab)", "port", "ported in 0.10.0 batch 1 (catalog switch)"),
 "profile_select_place": ("partial", "SelectedMediaDownloads", "keep", "placement option deferred"),

 # Buttons / DM composer / calls
 "hide_repost_feed": ("existing", "HideFeedRepostButton", "keep", "DisableRepost (blocks the action) is a different behaviour, kept"),
 "hide_repost_posts": ("partial", "DisableRepost", "keep", ""), "hide_repost_reels": ("partial", "DisableRepost", "keep", ""),
 "hide_save_feed": ("existing", "HideFeedSaveButton", "keep", ""),
 "hide_save_posts": D("HideFeedSaveButton", "HideFeedSaveButton hides Save on the shared 457 UFI state; a per-surface split needs the UFI module name, which only a device run can confirm"), "hide_save_reels": D("HideFeedSaveButton", "HideFeedSaveButton hides Save on the shared 457 UFI state; a per-surface split needs the UFI module name, which only a device run can confirm"),
 "hide_share_group_button": ("existing", "HideShareCreateGroup", "keep", ""),
 "hide_header_call": ("existing", "HideChatCallButtons", "keep", ""),
 "hide_header_video_call": ("existing", "HideChatCallButtons", "keep", "one toggle for both"),
 "disable_calls": ("partial", "HideChatCallButtons", "defer", "hiding buttons exists; blocking incoming calls risks breaking call notifications"),
 "hide_composer_camera": ("existing", "HideComposerButtons (hide_composer_camera)", "port", "ported in 0.10.0 batch 1 (catalog switch)"), "hide_composer_gallery": ("existing", "HideComposerButtons (hide_composer_gallery)", "port", "ported in 0.10.0 batch 1 (catalog switch)"),
 "hide_composer_sticker": ("existing", "HideComposerButtons (hide_composer_sticker)", "port", "ported in 0.10.0 batch 1 (catalog switch)"), "hide_composer_voice": ("existing", "HideComposerButtons (hide_composer_voice)", "port", "ported in 0.10.0 batch 1 (catalog switch)"),
 "hide_meta_ai_direct": ("existing", "RemoveMetaAI", "keep", "one toggle"),
 "hide_meta_ai_search": ("existing", "RemoveMetaAI", "keep", "one toggle"),
 "hide_note_reshare": ("existing", "HideNoteReshare (hide_note_reshare)", "port", "ported in 0.10.0 batch 2 (catalog switch)"),
 "hide_notes_tray": ("existing", "HideNotesTray", "keep", ""),
 "chat_options_gallery": D("ThreadHeaderMenu", SMALL),
 "chat_options_place": ("partial", "ThreadHeaderMenu / ConversationMenuHook", "keep", "header placement only"),
 "jump_first_message": ("existing", "JumpToFirstMessage", "keep", ""),
 "unlimited_pinned_chats": D("-", "needs local pinned-thread store + inbox sort hook"),
 "conversation_sounds": D("-", "needs per-thread notification channel hook; device test required"),
 "online_alerts": D("-", "needs presence events on 457 + notifications"),
 "typing_alerts": D("GhostTyping", "needs incoming typing events on 457 + notifications"),
 "activity_alerts_chosen_only": D("-", "depends on online/typing alerts"),

 # Unsent
 "unsent_enabled": ("existing", "KeepUnsentMessages", "keep", ""),
 "unsent_log": ("existing", "KeepUnsentMessages (showDeletedMessagesButton)", "keep", ""),
 "unsent_inline": ("existing", "KeepUnsentMessages (keepUnsentInChat)", "keep", ""),
 "unsent_text": ("existing", "KeepUnsentMessages", "keep", ""),
 "unsent_photos": ("partial", "KeepUnsentMessages", "keep", UNSENT), "unsent_videos": ("partial", "KeepUnsentMessages", "keep", UNSENT),
 "unsent_audio": ("partial", "KeepUnsentMessages", "keep", UNSENT), "unsent_gifs": ("partial", "KeepUnsentMessages", "keep", UNSENT),
 "unsent_links": ("partial", "KeepUnsentMessages", "keep", UNSENT), "unsent_shares": ("partial", "KeepUnsentMessages", "keep", UNSENT),
 "unsent_stickers": ("partial", "KeepUnsentMessages", "keep", UNSENT),
 "unsent_once": ("partial", "KeepUnsentMessages + PermanentViewMode", "keep", UNSENT),
 "unsent_storage": ("partial", "UnsentRetentionState", "keep", ""),
 "unsent_notifications": D("KeepUnsentMessages", "needs notification channel + device test"),
 "unsent_preview": D("KeepUnsentMessages", "depends on unsent_notifications"),
 "unsent_own": D("KeepUnsentMessages", "needs own-unsend capture path on 457"),
 "unsent_other_accounts": D("KeepUnsentMessages", "needs multi-account session routing"),
 "keep_ephemeral": None,

 # Downloads
 "download_location": ("existing", "companion download folder (SafGrants)", "keep", ""),
 "download_advanced_menu": ("existing", "StoryDownloadChoicePolicy / MediaMenuFeatures", "keep", ""),
 "download_audio_extraction": ("existing", "offerAudioDownload", "keep", ""),
 "download_current_post": ("existing", "SelectedMediaDownloads", "keep", ""),
 "download_comment_media": ("existing", "CommentMedia", "keep", ""),
 "download_highlights": ("partial", "StoryDownload (HighlightTally)", "keep", "select-highlights deferred"),
 "download_prefer_compatible": ("existing", "downloaderCompatibility", "keep", ""),
 "download_open_external": ("existing", "ExternalDownloader", "keep", ""),
 "split_media_by_username": ("existing", "downloaderUsernameFolder", "keep", ""),
 "split_media_by_type": ("existing", "SplitMediaByType (split_media_by_type)", "port", "ported in 0.10.0 batch 3 (catalog switch)"),
 "download_name_format": ("partial", "downloaderUsernameFolder + downloaderAddTimestamp", "keep", "template editor deferred"),
 "download_keep_post_date": D("DownloadPublisher", SMALL),
 "download_result_toast": ("partial", "DownloadPublisher", "keep", ""),
 "download_show_in_gallery": ("partial", "DownloadPublisher (MediaStore)", "keep", "hide-from-gallery option deferred"),
 "download_feed_button": D("PostDownload", "needs an action-row button in the 457 feed UFI; menu download exists"),
 "download_reels_button": D("ReelDownload", "needs a Reels action-column button; menu download exists"),
 "download_story_button": D("StoryDownload", "needs a story-viewer button; menu download exists"),
 "download_collections": D("-", MEDIA_CENTER), "download_collections_manage": D("-", MEDIA_CENTER),
 "media_center": D("-", MEDIA_CENTER), "media_center_by_account": D("-", MEDIA_CENTER),
 "clear_media_cache": ("partial", "autoClearCache (CacheAutoClear)", "keep", "manual 'clear now' button deferred"),
 "media_cache_limit": ("existing", "autoClearCacheSizeMb", "keep", ""),
 "instants_download_button": ("existing", "SaveInstants", "keep", ""),
 "instants_gallery_upload": ("existing", "UploadInstants", "keep", ""),
 "instants_allow_screenshots": D("AllowScreenshots", SMALL), "instants_capture_preview": D("-", SMALL),
 "instants_new_ui": D("-", SMALL), "instants_photo_zoom": D("PhotoZoom", SMALL),
 "instants_swipe_navigation": D("-", SMALL),

 # Appearance
 "myinsta_themes": ("existing", "CustomTheme", "keep", ""),
 "myinsta_fonts": ("existing", "CustomFont + FancyBioFont", "keep", ""),
 "myinsta_emoji": ("existing", "CustomEmoji", "keep", ""),
 "myinsta_glass": D("CustomTheme", "large UI-material feature; not a parity blocker"),
 "app_icon": ("incompatible", "-", "reject", "a module cannot change Instagram's launcher icon without patching the APK"),

 # Navigation
 # (navigation_tabs_settings is a container; the tab hiding lives in hideTab*)

 # Backup / dev
 "backup_settings": ("existing", "SettingsBackupManager / SettingsRestore", "keep", ""),
 "settings_export": ("existing", "SettingsBackupManager", "keep", ""),
 "settings_import": ("existing", "SettingsRestore", "keep", ""),
 "developer_options": ("existing", "DevOptions", "keep", ""),
 "employee_stuff": ("partial", "DevOptions", "keep", ""),
 "backup_experiments": ("partial", "ConfigManager", "keep", ""),
 "category_backupexperiments": ("partial", "ConfigManager", "keep", ""),
 "category_restoreexperiments": ("existing", "ConfigManager.importConfigFromJson", "keep", ""),
 "restore_experiments": ("existing", "ConfigManager.importConfigFromJson", "keep", ""),
 "restore_merge_experiments": D("ConfigManager", "dev-only merge mode; low user value"),
 "restore_mergeoverwrite_experiments": D("ConfigManager", "dev-only merge mode; low user value"),
 "internal_extract": ("partial", "ConfigManager", "keep", ""),
 "extract_decrypted_names": D("ConfigManager", "dev-only report; low user value"),
 "extract_decrypted_names_new": D("ConfigManager", "dev-only report; low user value"),
 "internal_menu": ("incompatible", "-", "reject", "MyInsta member-role tooling; no Eclipse equivalent"),

 # Updates (Phase 5, A11)
 "ota_update": ("partial", "UpdateManagerActivity + UpdateRepository (GitHub Releases API)", "replace", "A11 update manager; version.json kept as fallback"),
 "auto_ota_update": ("partial", "UpdateChecker (6h cache, ETag) + ReminderPolicy", "replace", "Start-up check; 3-day snooze is a proposed default"),
 "ota_auto_install": ("missing", "ApkDownloader + ApkCheck + UpdateInstaller", "port", "SHA-256 + package + versionCode + signer check; install is always user-confirmed (no silent install)"),
 "ota_include_beta": ("missing", "UpdateController prerelease pref", "port", "GitHub prerelease channel, off by default"),
 "ota_status": ("partial", "UpdateManagerActivity status line", "replace", "states: checking, up to date, available, downloading, verified, failed, offline/rate-limited"), "ota_installed": ("existing", "companion About", "keep", ""),
 "ota_checked": ("missing", "UpdateRepository fetchedAt", "port", "Last checked time shown in the update manager"), "ota_release_notes": ("missing", "SafeMarkdown", "port", "release body from the API, safe Markdown subset (no HTML, https links only)"),
}
MAP = {k: v for k, v in MAP.items() if v is not None}

# History (all one deferred area)
for k in ["history_clear_all", "history_clear_older", "history_clear_previews", "history_clear_type", "history_enabled",
          "history_expire_stories", "history_highlights", "history_keep_limit", "history_min_seconds", "history_open",
          "history_posts", "history_preview_space", "history_previews", "history_profile_shortcut", "history_profiles",
          "history_reels", "history_retention", "history_storage_keep_limit", "history_storage_retention",
          "history_storage_used", "history_stories"]:
    MAP.setdefault(k, D("-", HISTORY))
# Foldable (all one deferred area)
for k in ["foldable_cover_compact_bar", "foldable_cover_reels_fit", "foldable_direct_list_width", "foldable_direct_split",
          "foldable_feed_width", "foldable_fit_tall_media", "foldable_flex_avoid_fold", "foldable_flex_video",
          "foldable_flip_avoid_cameras", "foldable_flip_start_tab", "foldable_gestures", "foldable_glass",
          "foldable_inner_layout", "foldable_inner_rotation", "foldable_keep_place", "foldable_media_backdrop",
          "foldable_navigation", "foldable_side_comments", "foldable_story_neighbours"]:
    MAP.setdefault(k, D("-", FOLD))

# Parity-completion batches (docs/agent/PARITY_COMPLETION_PLAN.md): each batch owns one overrides file.
import importlib as _il, os as _os, sys as _sys
_sys.path.insert(0, _os.path.dirname(_os.path.abspath(__file__)))
for _f in sorted(_os.listdir(_os.path.join(_os.path.dirname(_os.path.abspath(__file__)), "overrides"))):
    if _f.endswith(".py") and not _f.startswith("_"):
        MAP.update(_il.import_module("overrides." + _f[:-3]).MAP)
