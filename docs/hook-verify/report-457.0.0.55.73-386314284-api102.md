# hook-verify report (summary)

APK: `base.apk` — Instagram 457.0.0.55.73 (386314284), SHA-256 `1349762bcb17188091a6a55762039b4e4f5a102c08f80b94e5f5033dbe8d0be7`

This file keeps the step table and the feature status table only. The per-step hooked-method lists and logs (about 88 KB) are not committed; regenerate them with `IG_APK=<base.apk> tools/hook-verify/run.sh` (output: `tools/hook-verify/build/report.md`).

Re-run 2026-12-03 on `agent/integration` after DexKit moved to on-demand opening (`utils/core/Dex`,
243 query sites) and after the GestureHooks / MarkReadAfterReply lookups were cached: **114 steps,
OK=107, PARTIAL=1, FAIL=1 (both harness-only), NO-HOOK=5, ERROR=0; HOOKED=95 BROKEN=1 SILENT=9** —
status-for-status identical to this report, all 114 steps and the feature table. So the refactor
changed no lookup result offline. Timings in the table are from the earlier run; the harness opens
DexKit itself, so it does not measure the on-demand saving.

Results hold for this exact build only; a device running another build of the same major version can resolve different classes. Offline result, not a device result.

Status legend: **OK** = hooks installed and no failure lines; **PARTIAL** = some hooks installed but at least one sub-lookup logged a failure; **FAIL** = failure logged and nothing hooked; **NO-HOOK** = nothing hooked and nothing logged (usually a hook that installs lazily at runtime, or one that only hooks framework classes once an Activity exists); **ERROR** = install threw. **(harness)** = every failure line comes from the offline harness (stubbed Instagram code or mockable android.jar), not from a lookup; confirm on a device.

```
OK       HdrBoostControl                  hooks=0      101 ms
OK       CommentKeyboardControl           hooks=2       66 ms
OK       StartupTabHook                   hooks=4       58 ms
OK       LikeAnimationHook                hooks=2       95 ms
OK       CopyProfileUsernameHook          hooks=1       65 ms
OK       ConfirmFollowHook                hooks=1       74 ms
NO-HOOK  FeedVideoDownloadHook            hooks=0       88 ms
OK       FeedVideoDownloadHook.videoUrlCapture hooks=2     2608 ms
OK       PostDownloadContextMenuHook      hooks=5      837 ms
OK       StoryDownloadHook                hooks=14     956 ms
OK       ReelDownloadHook                 hooks=5      621 ms
OK       instagramUI                      hooks=5      200 ms
OK       DevOptionsUnlockHook             hooks=7      559 ms
OK       GhostDMSeenHook                  hooks=1      155 ms
OK       GhostDMMarkAsReadHook            hooks=1       52 ms
OK       GhostChannelMarkAsReadHook       hooks=1       51 ms
OK       GhostTypingIndicatorHook         hooks=1      150 ms
OK       GhostScreenshotDetectionHook     hooks=1      139 ms
OK       ScreenshotPermissionHook         hooks=2       55 ms
OK       GhostViewOnceHook                hooks=1      163 ms
OK       GhostStorySeenHook               hooks=6      165 ms
OK       KeepUnsentMessagesHook           hooks=7      691 ms
OK       UnsentThreadButtonHook           hooks=5       53 ms
OK       HideChatsHook                    hooks=3      256 ms
OK       CustomFontHook                   hooks=9       76 ms
OK       metaAi                           hooks=2       52 ms
OK       metaAi.reels                     hooks=8     1462 ms
OK       DisableRepostHook                hooks=2      360 ms
OK       LockDirectMessagesHook           hooks=1       52 ms
OK       HideSuggestedFeedItemsHook       hooks=2      489 ms
OK       AdBlocker                        hooks=1      163 ms
OK       TrackingLinkDisable              hooks=5       56 ms
OK       ExactTimestampHook               hooks=1      119 ms
OK       ExpandCaptionsHook               hooks=2      155 ms
OK       HideCommunityNotesHook           hooks=2       62 ms
OK       ReelsControlsHook                hooks=3      853 ms
OK       AccountLimitHook                 hooks=1      855 ms
OK       AirplaneModeHook                 hooks=3       55 ms
OK       HighResolutionImageHook          hooks=1      160 ms
OK       OnboardingPromptHook             hooks=1      147 ms
NO-HOOK  NotificationRegistrationHook     hooks=0       51 ms
OK       SwipeToCameraHook                hooks=1       54 ms
OK       FollowingOnlyFeedHook            hooks=5      157 ms
OK       ProfileFollowsYouHook            hooks=2      115 ms
OK       PlaybackSpeedHook                hooks=23     953 ms
OK       HideNotesTrayHook                hooks=1      163 ms
OK       FeedUfiButtonsHook               hooks=1       68 ms
OK       ProfileHighlightsHook            hooks=1       66 ms
OK       HideHiddenRequestsHook           hooks=1       51 ms
OK       BottomSpaceHook                  hooks=1      156 ms
OK       FollowButtonsHook.stories        hooks=1      245 ms
OK       FollowButtonsHook.reels          hooks=3       51 ms
OK       LoopStoryHook                    hooks=2      119 ms
OK       DisappearingSwipeHook            hooks=2      798 ms
OK       ChatCallButtonsHook              hooks=1       93 ms
OK       ComposerButtonsHook              hooks=1      112 ms
OK       ProfileTabsHook                  hooks=1      144 ms
OK       ProfileNoteBubbleHook            hooks=1       51 ms
OK       InterestPromptHook               hooks=5      124 ms
OK       NoteReshareHook                  hooks=2       86 ms
OK       ActiveTimeHook                   hooks=1      108 ms
OK       FullscreenBarsControl            hooks=2       51 ms
OK       RecentSearchesHook               hooks=2      227 ms
OK       SplitMediaByType                 hooks=0       51 ms
OK       GestureHooks.refresh             hooks=3       53 ms
OK       GestureHooks.confirmRefresh      hooks=3       65 ms
OK       GestureHooks.swipe               hooks=2       53 ms
OK       GestureHooks.home                hooks=2      904 ms
OK       GestureHooks.pinch               hooks=1       64 ms
OK       GestureHooks.peek                hooks=2      209 ms
OK       GestureHooks.storyReply          hooks=2       88 ms
OK       StoryTrayFilterHook              hooks=1      154 ms
OK       StoryRingSizeHook                hooks=2       74 ms
OK       ResumeReelsHook                  hooks=2      148 ms
OK       MarkReadAfterReplyHook           hooks=1      252 ms
PARTIAL  VoiceMessageDownloadHook         hooks=6      566 ms
OK       EditHistoryHook                  hooks=2      219 ms
NO-HOOK  JumpToFirstMessageHook           hooks=0       51 ms
NO-HOOK  ReadReceiptChatHook              hooks=0       51 ms
OK       StoryViewerSearchHook            hooks=1      246 ms
OK       CommentSearchHook                hooks=2      412 ms
OK       ChatExportHook                   hooks=1      317 ms
OK       FollowListExportHook             hooks=1      286 ms
OK       LikeUndoHook                     hooks=1      262 ms
OK       BatchHooks                       hooks=36    1501 ms
OK       ShareSheetCleanupHook            hooks=2       55 ms
NO-HOOK  ExternalBrowserHook              hooks=0       51 ms
OK       DisableStoryFlippingHook         hooks=1       75 ms
OK       StoryMentionHook                 hooks=9      478 ms
OK       StoryLinksHook                   hooks=9      296 ms
OK       StoryInfoHook                    hooks=9     1366 ms
OK       CommentCopyHook                  hooks=4      226 ms
OK       CaptionCopyContextMenuHook       hooks=11     971 ms
OK       DisableDoubleTapLikeHook         hooks=3      634 ms
OK       DoubleTapExtrasHook              hooks=6      258 ms
OK       FeedPhotoZoomHook                hooks=1       53 ms
FAIL     LocationSpoofHook                hooks=0       52 ms  (harness)
OK       IgThemeHook                      hooks=21      60 ms
OK       ForceReelQualityHook             hooks=1       94 ms
OK       MaxUploadQualityHook             hooks=1      360 ms
OK       DisableVideoAutoPlayHook         hooks=9      143 ms
OK       BuildExpiredPopupHook            hooks=2      234 ms
OK       InstantSaveHook                  hooks=2       53 ms
OK       InstantUploadHook                hooks=10      54 ms
OK       GhostEphemeralKeepHook           hooks=6      358 ms
OK       GhostPermanentViewHook           hooks=1      146 ms
OK       ViewOnceBadgeHook                hooks=1       79 ms
OK       LockedCollectionsHook            hooks=1       52 ms
OK       SavedOnProfileHook               hooks=1       57 ms
OK       HideHeaderButtonsHook            hooks=1       51 ms
OK       ShareLinkDownloadHook            hooks=3       52 ms
OK       ProfilePicDownloadHook           hooks=2       78 ms
OK       interceptor                      hooks=2       74 ms
OK       TerminatedExecutorGuard          hooks=1       51 ms
TOTAL: 114 steps  OK=107 PARTIAL=1 FAIL=1 NO-HOOK=5 ERROR=0
```

## Notes on the non-OK steps

- `VoiceMessageDownloadHook` (PARTIAL): the compose-row lookup invokes Instagram code that the host JVM stubs (`hook-verify stub: Instagram code does not run on the host JVM`); 6 hooks installed, `lookups=1 factories=1 dispatchers=4 mapper=true`. The translate row is unavailable offline (`labelField=false`). Confirm on a device.
- `LocationSpoofHook` (FAIL, harness): `android.location.Location.CREATOR` is null in the mockable android.jar. Not a lookup failure; confirm on a device.
- NO-HOOK steps (`FeedVideoDownloadHook`, `NotificationRegistrationHook`, `JumpToFirstMessageHook`, `ReadReceiptChatHook`, `ExternalBrowserHook`): lazy or framework-only installs that need a real Activity or inbox.

## Feature status (FeatureStatusTracker)

Every feature registered by `FeatureManager.refreshFeatureStatus()` with all flags on, after all steps. **HOOKED** = the feature reported its hook; **BROKEN** = it reported a failed lookup (shown red in the load toast); **SILENT** = it reported neither, so on a device the load toast cannot say whether it works. SILENT is not proof of a failure: runtime-only hooks report later.

HOOKED=95 BROKEN=1 SILENT=9

| Feature key | State |
|---|---|
| `AdBlocker` | HOOKED |
| `AllowScreenshots` | HOOKED |
| `BulkUnsend` | HOOKED |
| `CacheStories` | HOOKED |
| `CaptionCopy` | HOOKED |
| `ChatExport` | HOOKED |
| `ChatTranslate` | BROKEN |
| `CommentSearch` | HOOKED |
| `ConfirmFollow` | HOOKED |
| `CopyComment` | HOOKED |
| `CopyMediaLink` | HOOKED |
| `CopyProfileUsername` | HOOKED |
| `CustomEmoji` | HOOKED |
| `CustomFont` | HOOKED |
| `CustomLikeAnimation` | HOOKED |
| `CustomStoryRingSize` | HOOKED |
| `CustomTheme` | HOOKED |
| `DevOptions` | HOOKED |
| `DisableDisappearingSwipe` | HOOKED |
| `DisableDiscoverPeople` | SILENT |
| `DisableDoubleTapLike` | HOOKED |
| `DisableHighlights` | HOOKED |
| `DisableRepost` | HOOKED |
| `DisableStoryFlipping` | HOOKED |
| `DisableTrackingLinks` | HOOKED |
| `DisableVideoAutoPlay` | HOOKED |
| `DmMediaDownload` | HOOKED |
| `EditHistory` | HOOKED |
| `ExactTimestamps` | HOOKED |
| `ExpandCaptions` | HOOKED |
| `ExternalDownloader` | HOOKED |
| `FancyBioFont` | SILENT |
| `FilterStoryTray` | HOOKED |
| `FollowListExport` | HOOKED |
| `FollowerToast` | SILENT |
| `FollowersHistory` | HOOKED |
| `FollowingOnlyFeed` | HOOKED |
| `GhostLive` | SILENT |
| `GhostScreenshot` | HOOKED |
| `GhostSeen` | HOOKED |
| `GhostStories` | HOOKED |
| `GhostTyping` | HOOKED |
| `GhostViewOnce` | HOOKED |
| `HideChatCallButtons` | HOOKED |
| `HideCommunityNotes` | HOOKED |
| `HideDmBlend` | HOOKED |
| `HideFeedLikeCount` | HOOKED |
| `HideFeedRepostButton` | HOOKED |
| `HideFeedSaveButton` | HOOKED |
| `HideFeedShareButton` | HOOKED |
| `HideHiddenRequests` | HOOKED |
| `HideLikedPosts` | HOOKED |
| `HideNotesTray` | HOOKED |
| `HideReelsFollowButton` | HOOKED |
| `HideShareCreateGroup` | HOOKED |
| `HideSpecificChats` | HOOKED |
| `HideStoryFollowButton` | HOOKED |
| `HideSuggestionsInFeed` | HOOKED |
| `HideThreadsButton` | HOOKED |
| `HideThreadsSuggestions` | HOOKED |
| `HoldSlowMotion` | HOOKED |
| `JumpToFirstMessage` | HOOKED |
| `KeepEphemeralMessages` | HOOKED |
| `KeepUnsentMessages` | HOOKED |
| `LikeUndo` | HOOKED |
| `LockDirectMessages` | HOOKED |
| `LockSavedCollections` | HOOKED |
| `LockWholeApp` | SILENT |
| `LoopStories` | HOOKED |
| `MarkReadAfterReply` | HOOKED |
| `MaxUploadQuality` | HOOKED |
| `OpenLinksExternally` | HOOKED |
| `PermanentViewMode` | HOOKED |
| `PhotoZoom` | HOOKED |
| `PlaybackSpeed` | HOOKED |
| `PostDownload` | HOOKED |
| `ProfileDownload` | HOOKED |
| `ProfileFollowsYou` | HOOKED |
| `ReadReceiptChats` | HOOKED |
| `ReelDownload` | HOOKED |
| `RemoveBuildExpiredPopup` | HOOKED |
| `RemoveEmptyBottomSpace` | HOOKED |
| `RemoveMetaAI` | HOOKED |
| `ResumePrompt` | HOOKED |
| `ResumeReels` | HOOKED |
| `SaveInstants` | HOOKED |
| `SavedOnProfile` | HOOKED |
| `SpoofLastSeen` | SILENT |
| `SpoofLocation` | SILENT |
| `StoryDownload` | HOOKED |
| `StoryInfo` | HOOKED |
| `StoryLinks` | HOOKED |
| `StoryMentions` | HOOKED |
| `StoryViewerSearch` | HOOKED |
| `UploadInstants` | HOOKED |
| `VoiceDownload` | HOOKED |
| `airplaneMode` | HOOKED |
| `disableSwipeToCamera` | HOOKED |
| `fixNotificationRegistration` | SILENT |
| `hideOnboardingPrompts` | HOOKED |
| `hideStoriesTray` | SILENT |
| `highResolutionImages` | HOOKED |
| `reelsAutoScroll` | HOOKED |
| `reelsLockScroll` | HOOKED |
| `unlimitedAccounts` | HOOKED |
