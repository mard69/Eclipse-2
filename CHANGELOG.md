# Changelog

## 0.11.0 - 2026-12-09

- **Insta Eclipse v12 (0.11.0): Apple Settings UI, dark theme, renamed.** UI-only release — no hook, flag, registry entry or switch behaviour changed (functionality is identical to v11). The companion app is renamed from "Eclipse 2" to "Insta Eclipse" (launcher label, app title, in-app strings; the package/applicationId `io.github.somilkhan.instaeclipse2` is unchanged so LSPatch still recognises the module). The UI is rebuilt in the Apple Settings style: grouped list sections with rounded cards, one row per switch with the name on the left and the toggle on the right, a short grey description under each kept switch, chevrons only where a row opens a sub-page, one accent colour (iOS blue #0A84FF dark / #007AFF light) and iOS green toggles (#30D158 dark / #34C759 light), 17sp body text, no emojis, no loud colours. Dark theme by default, following the system night mode (dark tokens: background #000000, cards #2C2C2E, primary text #FFFFFF, secondary #AEAEB2, separators #38383A; light tokens if the system switches: background #F2F2F7, white cards, secondary #8E8E93, separators #E5E5EA). No large app-name title at the top — a small gap where it was, then straight to the status card; the app name stays only in the small version line at the bottom and in the launcher name. Home is one clean screen: status card, features count, How to Use, and the version footer — the Quick Shortcuts row and the Contributors / Special Thanks carousels are removed. Features is a single list (the List/Grid toggle is gone) with the same 8 switches and their exact names and flags. The two long downloader hint paragraphs are removed. Tests updated for the new palette and list-only Features screen; the custom theme feature is unchanged and still works. Still needs the user's on-device test — re-patch, force-stop Instagram manually, turn ON both switches, open a view-once, long-press → tap IG's native Save.

## Unreleased

- **Eclipse 2 Minimal v11 (0.10.9): do it EXACTLY like InstaEclipse — the whole view-once thing copied, our technique removed.** The user asked (2026-12-08 13:55–13:56 IST) to copy the whole InstaEclipse 0.8.2 view-once system, not a selective port. Removed: the dedicated long-press "Download view once" row, the auto-save-on-open screenshot/frame capture (`ViewOnceAutoSaveHook` deleted), the `ViewOnceMediaResolver` whole-graph resolver, and the two view-once switches (`enableViewOnceDownload`, `enableViewOnceAutoSave`) — their flags, registry entries, switches, Home shortcuts and menu-index rows are all gone. Ported whole from the decompiled InstaEclipse 0.8.2 (verified byte-identical APK), adapting only package names / Eclipse 2's registry and switch names: `GhostPermanentViewHook` rewrites `view_mode` "once"/"replayable" to the literal string "permanent" at JSON-parse time, recording (id → original mode) in `ORIGINAL_BY_KEY`, only for unconsumed media (Eclipse already did this — verified, kept); `GhostEphemeralKeepHook` (new) blocks the local vanish-delete, blocks the "mark_ephemeral_item_ranges_viewed" server ping, and zeroes future `message_expiration_timestamp_ms` via the expiry-parser hook — the part Eclipse was missing; `ViewOnceBadgeHook` (new) swaps "permanent" back to the recorded original mode in the UI props constructor so the badge still says view-once; `GhostViewOnceHook` now only suppresses the seen report (its afterHook no longer runs auto-save); `VoiceMessageDownloadHook` intercepts the SAVE_MEDIA tap in the action dispatcher, takes the message from the dispatch args, `mediaOf()` BFS-finds Media (depth ≤3, ≤300 nodes), `downloadDmMedia()` extracts CDN URLs and picks the largest image, downloads to `<sender>_dm_<mediaId>.jpg` in the Eclipse 2 folder, toasts, and consumes the tap. The save now needs BOTH switches ON (both OFF by default): "Unlock View-Once/Twice" (`permanentViewMode`) AND "Download DM Photos & Videos" (`enableDmMediaDownload`, new switch, same as InstaEclipse's "DM media download"); the ghost side is completed by "Hide View Once Opened" (`isGhostViewOnce`) and "Keep Disappearing Messages" (`keepEphemeralMessages`), now loaded and switched in both settings UIs. Deliberately NOT ported: InstaEclipse's `actionName()` declaring-class comparison (v7 fixed it correctly), its voice/sticker-only `downloadUrl()`, and its Compose proxy tap path. Tests: new `EphemeralKeepBadgeTest` (expiry zeroing incl. past/sentinel, badge swap-back incl. recorded-original via an X.-class holder), `hasAction` SAVE_MEDIA gate test; `PermanentSaveTest` still covers the rewrite (unconsumed once/replayable only). `applicationId` and launcher name unchanged. Still needs the user's on-device test — re-patch, force-stop Instagram manually, turn ON both switches, open a view-once, long-press → tap IG's native Save (no special "Download view once" row anymore — that is expected).

- **Eclipse 2 Minimal v10 (0.10.8): screenshot-on-open is the primary save.** The user asked (2026-12-08 13:24 IST) for exactly his original idea: when he opens a view-once, take a screenshot of it and save it. The v6–v9 media-URL / resolver path keeps failing on-device (an unopened raven has no media URL yet, the seen reporter carries no message object, and the lookup cache handed back feed reels in v8), so the in-app `View.draw` frame capture — the v5 code, reused, never the system screenshot API or MediaProjection — now runs on EVERY attempt (600/1800/4000 ms, first good frame wins) and needs no resolved message and no media URL: the trigger is the raven-only seen reporter, and the only guards are a large image on screen (≥1/4, so the thread list / feed is never saved) and a non-blank frame (blank frames are retried, never saved). A video saves as one still frame (`decide()` now returns FRAME for a video with no URL; v9 returned NONE). One short "saved" toast on success, nothing on failure except a log line. A per-open flag stops later attempts saving the same photo twice (the frame path has no media id to dedupe on). The full-media download is kept as a secondary path — when a verified view-once message WITH a media URL is available, the full file is downloaded instead — and the v9 strict gate still applies to that download path only, so reels / normal DMs can never trigger a download. Long-press row, custom theme, Hide Notes, screenshot bypass and permanent save ("Unlock View-Once/Twice", OFF by default) are all unchanged. Tests: video with no URL now saves one frame, no frame candidate saves nothing (photo or video), blank and small frames are refused (existing tests). `applicationId` and launcher name unchanged.

- **Eclipse 2 Minimal v9 (0.10.7): full repair — random feed reels no longer download, view-once save diagnostics prove each step.** (1) Random reels: the user confirmed feed reels were landing in the Eclipse 2 folder. Culprits, all in the save paths: `ViewOnceMediaResolver.isVisualMessage` counted any class named *VisualMessage* as a view-once (every normal DM photo/video is one); `downloadableViewOnceMedia` then fell back to "any Media in the graph"; `resolveMessage` accepted any reporter arg with a Media and fell back to a 15-second lookup cache; the last-attempt frame fallback photographed whatever was on screen; and the long-press `downloadViewOnce` fell back to any Media plus raw CDN URLs (video preferred). Fix — strict gate: a Media only verifies when it sits under an object carrying the ephemeral view_mode (`once`/`replayable`/`allow_replay`) or an id the permanent-view hook recorded as originally ephemeral; the resolver now carries that scope down the graph and skips unverified Media instead of returning the first one met. Auto-save no longer consults the lookup cache at all, never frame-captures for an unverified message, never frame-captures a video, and only frame-captures a verified photo with a large image on screen. The long-press row now toasts "No view-once media found" and saves nothing when the message is not a verified view-once; the raw-URL fallback is deleted. Tests: feed reel video, normal DM video and a stale cached normal message all return null; a thread holding a raven AND a reel returns only the raven's Media, even when the reel is scanned first. (2) View-once itself not saving: no concrete break is provable from code alone — the reporter carries no message object, so whether its args contain the raven can only be proven on-device. Instead every step now logs to adb logcat via `android.util.Log.i` ("ViewOnceAuto resolve arg=… verified=…", "message verified, media verified", "verified media urls=…", "download started/saved/failed", "skipped: …", "VoiceDL tap: …"), so the next logcat shows exactly which step fails. Also fixed a provable duplicate-download flaw: the three capture attempts are scheduled up front and the dedupe key was only marked on async success, so the same file could be downloaded three times — the key is now marked in-flight at download start and cleared again on failure. (3) Screenshot bypass verified in v9 from code (no change needed): `GhostScreenshotDetectionHook` + `ScreenshotPermissionHook` are registered as early hooks in `Module.java`, their switches are back in both settings UIs, and their Log.i lines ("ScreenshotBlock suppressed/hooked", "ScreenshotPermission hooked") are present. (4) Permanent save: with the strict gate, "Unlock View-Once/Twice" can no longer trigger random saves — it only enables the trigger; the save still requires a verified raven. The permanent hook itself only converts media whose original mode was once/replayable (tested in `PermanentSaveTest`). (5) Logs: all diagnostics stay as `android.util.Log.i` for adb logcat; the in-app Logs tab stays empty on LSPatch-signed Instagram (known log-mirror/CloneTrust issue), and the phone steps now say to force-stop Instagram manually after re-patching instead of using the app's restart button (the app logged "restart com.instagram.android: fallback", so its restart may not reload the module fresh). `applicationId` and launcher name unchanged.

- **Eclipse 2 Minimal v8 (0.10.6): screenshot bypass restored + permanent save.** v7 stripped the screenshot bypass by accident (the user tested v7: save still not working, and screenshots in a view-once stopped working too). Restored from v6, verbatim except logcat diagnostics: `GhostScreenshotDetectionHook` (suppresses Instagram's screenshot-detection report, `X.07WF.GKZ` on IG 457, hook-verify OK) and `ScreenshotPermissionHook` (strips `FLAG_SECURE` from `Window.setFlags`/`addFlags` so the system lets the screenshot happen) — both re-registered in `Module.java` (early hooks), their flags (`isGhostScreenshot`, `allowScreenshots`) loaded again in `SettingsManager`, registered in `FeatureManager`, and their switches back in both settings UIs (Messages section: "Bypass Screenshot Detection", "Allow Screenshots in DMs"). Registry now lists 7 features. **Permanent save:** the existing `GhostPermanentViewHook` / `permanentViewMode` ("Unlock View-Once/Twice") file was kept in v7 but never installed — it is now installed again, its flag loaded, and its switch back in the Downloader section. One switch does both halves: when ON it rewrites `view_mode` to `permanent` (photo stays in the chat) AND drives the auto-save trigger (`ViewOnceAutoSaveHook.autoSaveEnabled()` = auto-save switch OR permanent switch), so the full media file is saved to storage too. OFF by default, never auto-enables; OFF leaves view-once behaviour unchanged (tested: `PermanentSaveTest` — switch OFF converts nothing, ON converts unconsumed once/twice, still refuses consumed media). No system screenshot / MediaProjection used anywhere. Safe parts only of ChatGPT's `instagram457-guardrails.patch` were taken: the `MAX_NODES` cap on `ViewOnceMediaResolver` queue growth and the honest "registration counts:" log line (the patch's main hunk DISABLES auto-save, so it was not applied). Diagnostics: `Log.i` lines added for the screenshot hooks ("ScreenshotBlock suppressed", "ScreenshotBlock hooked …", "ScreenshotPermission hooked …") and the permanent rewrite ("PermanentView rewrite mode=… seen=…"), alongside the v7 "Menu factory invoked" / "Ghost afterHook reached" lines (the Ghost line now also logs `permanent=`). No speculative rewrite of the save path — save still needs the user's on-device test with `adb logcat`. `applicationId` and launcher name unchanged.

- **Eclipse 2 Minimal (v7, 0.10.5):** stripped down to only the three features the user asked to keep — one-view picture/video save (long-press "Download view once" row + auto-save on open), custom theme, and Hide Notes. Everything else is removed, not hidden: 139 Java files deleted (all other hooks, including story/post/reel downloaders, voice download, translate, bulk unsend, ghost seen/screenshot, DM seen hiding, ads, declutter, gestures, location, dev options), their FeatureManager/registry entries, switches, settings pages, shortcuts and menu rows. The registry now lists 4 features (ViewOnceDownload, ViewOnceAutoSave, CustomTheme, HideNotesTray). Kept dependencies are named, not hidden: the GhostViewOnceHook seen-reporter hook (the auto-save trigger), the DM-media downloader shared code, and the downloader options for the two save switches (auto-save stays off by default). `applicationId` and launcher name unchanged.
- **View-once repair fixes, from ChatGPT's analysis (v7):** (1) `actionName()` compared an enum constant's declaring class against `getClass()` — on a constant with a class body `getClass()` returns an anonymous subclass, so it returned null for EVERY row and the visual-row signal never matched; it now compares declaring classes on both sides, with a test using a class-body enum constant. (2) The factory afterHook gave up whenever the beforeHook flag was false, so the second row path was never an independent fallback; it now re-evaluates the visual signal from the returned ViewModel's own lists (extracted as `shouldAppendViewOnceRow`, tested). (3) The compose-row label-field probe and the A02 row-tap dispatcher served only removed features (voice/translate/bulk), so they are deleted rather than "fixed" — the offline "label field not found" was a hook-verify harness artifact (the stub JVM cannot run Instagram's constructor), not a proven on-device failure; the kept row's only tap path, `wireRowWhenShown` (label-text polling), now logs clearly when there is no foreground activity or when the row never appears after 2 s. (4) Auto-save now only downloads media when the resolved message is actually a view-once message (`downloadableViewOnceMedia`, tested: a normal DM photo returns null instead of being saved by mistake); on the last attempt the frame fallback still runs, since it photographs what's on screen. A missing foreground activity in frame capture is logged instead of failing silently. (5) Logcat diagnostics via `android.util.Log.i` (not the log mirror, which is empty on LSPatch-signed Instagram): "Ghost afterHook reached ghost=… autoSave=… args=…" and "Menu factory invoked args=…" (arg types/sizes only — no message contents, URLs, tokens or account ids), so `adb logcat` shows whether the hooks fire at all. Still needs an on-device test after re-patching with this build.

- **View-once auto-save still did nothing on-device (v6):** after re-patching with v5 (IG 457.0.0.55.73 confirmed on-device, the exact version the hook-verify reports cover), the user reports "nothing got saved and no save in row". Diagnosis from the code: (1) v5's frame-capture fallback — the user's actual idea — was unreachable on the failing path: `attemptCapture` returned early whenever no message could be resolved, and message resolution reuses the same lookup cache v1–v4 proved does not fire for visual messages, while the seen reporter (`X.05tf.HCv` on IG 457) carries no message object (its params are not the message class `X.02wO`), so on a clean open the message is usually unresolvable and v5 silently did nothing. v6 tries the in-app frame capture on the last attempt even with no resolved message, guarded so it only saves when a large image is actually on screen (at least a quarter of it — otherwise the viewer has already closed and it would save a picture of the DM thread list). (2) v5's afterHook returned silently when the switch was off, so "switch off" and "reporter never fired" looked identical; v6 logs every reporter fire with the switch state and the reporter argument types, so one log screenshot now distinguishes switch-off / reporter-never-fired / no-message / no-URL / blank-frame. (3) The long-press row's list detection required the FIRST element of a menu list to be an action-data row; v6 accepts a list when ANY element is one, in case a leading timestamp header hides the list. (4) Headline fix, found while investigating why the screenshot bypass works in the viewer but auto-save does nothing: v5 hooked the seen reporter with a *second, separate* callback, assuming its afterHook would run "whether or not the ghost hook blocks the report" — that is legacy Xposed semantics and is false under this module's libxposed compat bridge (`XposedBridge.invoke`): each callback is its own chain intercept, and when `GhostViewOnceHook`'s beforeHook calls `setResult(null)` ("Hide View Once Opened" on), its intercept never calls `chain.proceed()`, so every hook registered after it on the same method never executes. v6 moves the auto-save trigger into `GhostViewOnceHook`'s own callback, whose afterHook always runs even when its beforeHook returned early. Still needs an on-device test after re-patching with this build; if nothing is saved, send the Eclipse 2 Logs lines starting `(IE|ViewOnceAuto)` (and `(IE|VoiceDL) menu:` for the row). Note on the empty log: the Logs tab reads the mirror file that the patched (LSPatch re-signed) Instagram can only open if its signer is pinned via CloneTrust, plus a live reply that only arrives while Instagram is running — an empty tab does not by itself prove the hooks did not run; open Instagram, open a view-once, then open the Logs tab without force-stopping Instagram first.

- **View-once auto-save on open (v5):** v1–v4 all tried to add a "Download view once" row to the long-press menu, and on-device (2026-12-07/08) the row never appeared even after re-patching — the user reports "No save option in the row". v5 stops fighting the menu: a new "Auto-save View-Once Photos &amp; Videos on open" switch (Downloader, off by default — it never turns itself on; the user enables it) saves the photo/video automatically when it is opened, triggered by the visual "item seen" reporter (the same method GhostViewOnceHook already hooks). At open time Instagram has already fetched the media, so the full-quality file is downloaded first (Media URLs, then raw CDN URLs); only if no URL is found does it fall back to an in-app capture of the displayed view (View.draw — never the system screenshot API, so it cannot trigger Instagram's screenshot detection). A captured frame is a still photo only: a video with no media URL saves as one frame and says so. Notifications are deliberately quiet: a single short "saved" toast on success, nothing while downloading and nothing on failure (failures go to the module log only). Guarded once per media (10-minute dedupe shared with the long-press row, so auto-save + a later tap cannot double-save). The long-press v4 row is kept, and the existing "Unlock View-Once/Twice" switch is untouched. Also fixed the full-review's minor v4 bug: the menu hook's early returns used to leave a stale visual flag that could put the row on the wrong menu. Still needs an on-device test after re-patching with this build; if nothing is saved, send the Eclipse 2 Logs lines starting `(IE|ViewOnceAuto)`.

- **View-once downloads fixed (v4):** v3 still showed no row on-device (2026-12-07, switch on, v3 0.10.1 confirmed loaded in LSPatch, normal DM photos show IG's native Save row). Root cause, proven from IG 457/458's own factory signature in the repo's hook-verify reports: `MessageActionsViewModel#A00` carries no message object at all — its parameters are Context, PointF, Rect, session, a MessageIdentifier and scalars plus three Lists — so v3's "take the message from the factory's own arguments" fix was a no-op on the target IG versions and the row still depended entirely on the `: null_direct_message` lookup cache, which does not fire for visual messages. v4 shows the row on the visual-row signal alone (IG's own "Report a Visual Message bug" row, scanned across all three List arguments, preferring the list that holds it), with no captured message required; the message is resolved at tap time from the ViewModel itself, the pending capture, or the lookup cache. The row is now also appended in the factory's afterHook straight to the returned ViewModel's own action list (swapping in a mutable copy if the list is immutable), in case the factory does not render the input list it was given. Diagnostics first: the hook now logs when it is skipped (all switches off / no 11-param constructor), the factory's list inventory, the message source (args/cache/none), and the afterHook outcome — one log screenshot now says which half failed. InstaEclipse 0.8.2 was briefly suspected as a dual-module conflict (it is listed in LSPatch alongside Eclipse 2) but the user confirmed it is installed, not enabled, so that theory is ruled out. Still needs an on-device test after re-patching Instagram with this build — and this time, if the row still does not appear, send the Eclipse 2 Logs lines starting `(IE|VoiceDL) menu:`.

- **View-once downloads fixed (v3):** the "Download view once" row never appeared on unopened photos. Compared against InstaEclipse 0.8.2 (decompiled): it has no dedicated view-once row — its download works through the permanent-view rewrite plus the normal SAVE_MEDIA path — and it never gates a menu row on a media URL at menu time. Eclipse 2 v2 did exactly that (row only shown when the message graph already held a CDN URL), but an unopened raven message carries no full media URL yet, so the row never appeared. The row is now shown whenever the long-press menu is for a visual message (IG's own "Report a Visual Message bug" row, or the message scanning as visual), the long-pressed message is also taken from the menu factory's own arguments (the message lookup does not fire for every visual message), and the URL is resolved at tap time — ephemeral Media first, then any Media in the graph (the InstaEclipse permanent-view path), then raw CDN URLs. The resolver scan was also widened (depth 8). On-device test 2026-12-07: row still did not appear (see v4 above for why).

## 0.10.0 (versionCode 25) — for Instagram 457.0.0.55.73

> **Beta release.** CI build and offline compatibility checks passed (776 unit tests). On-device validation is still in progress: the Help → About updater entry and Update Manager screen have been verified on a POCO device; Instagram-side hooks and the updater's download/install flow still need testing.

### Highlights

- **Modern Xposed framework:** migrated to libxposed API 102. Requires an LSPosed build with API 102 support.
- **Redesigned Eclipse menu:** full-page layout, search, List/Grid view, section descriptions and counts, plus pinned Backup, About and Advanced actions.
- **More control over Instagram:** new privacy, feed, profile, messaging and gesture options. All new switches are off by default.
- **Companion app updater:** check releases from Help → About, read release notes before downloading, choose stable or pre-release updates, and track or cancel downloads. Downloads are checked for integrity, package, version and signing certificate before Android's install confirmation.
- **Community links:** quick access to the GitHub repository and Telegram group from Help.

### New features

- **Themes:** Porcelain, Ocean, Midnight, Pastel, Forest, Earth, Amber and Slate, each with light and dark palettes.
- **Feed and profile decluttering:** hide selected Follow/Like controls, activity bubbles, audio and “Made with Edits” labels, captions, profile song, bio links, interests/category and banners.
- **Privacy and messaging:** confirm follow, unfollow and request cancellation; hide selected DM composer controls; show more precise active-time information; avoid saving new recent searches.
- **Navigation and gestures:** optional full-screen Home/Reels, disable selected swipes, pull-to-refresh, pinch zoom and long-press previews; keep Home's scroll position on re-tap; optionally confirm before refreshing.
- **Profile and content controls:** hide selected profile tabs and note bubbles, hide interest prompts, and open comments without automatically showing the keyboard.
- **Downloads:** sort saved media by type and add the missing Download action to the Instagram 457 reel menu.

### Improvements and fixes

- Fixed missing Eclipse icons in module and Instagram media-menu rows.
- Improved menu navigation, search, section expansion and scroll-position restoration.
- Improved startup hook installation and caching to avoid repeating lookups for unavailable Instagram properties.
- Prevented app restarts or memory kills from being treated as hook crashes during installation.
- Improved hook isolation, diagnostics and feature-state reporting so one failing hook is less likely to affect other features.
- Added Instagram developer-options access and clearer downloader quality handling under API 102.
- Improved accessibility: larger touch targets, stronger text contrast and TalkBack support for shortcut rows.

### Compatibility

- Instagram **457.0.0.55.73**
- Requires an LSPosed build that supports **libxposed API 102**.
- This release does not claim full MyInsta feature parity. See the parity document for scope and remaining work.

### Testing status

- **CI:** 776 unit tests passed in the release build.
- **Offline checks:** compatibility and hook-point checks were performed against the target Instagram build.
- **Device checked:** Help → About updater entry and Update Manager screen.
- **Still to verify on device:** Instagram hook behavior, injected menu actions, diagnostics and the updater's download, verification and installation flow.

### Not included

Relationship labels (“Follows you”), Media Center, Analyzer 2, Like Protection, History, Security locks, Alerts, Foldable, Browse, in-Instagram download buttons and the remaining MyInsta-only items are not part of this beta.
 
## 0.9.1 - 2026-11-28

### Features
- Root access (opt-in): Features → Tools → Root access. "Use root (if available)" is off by
  default and is not included in backups. The status shows not rooted / denied / granted, and the
  check runs off the main thread with a 30 s timeout. When root is on and granted, three actions use
  it: restart Instagram (`am force-stop`), clear the DexKit hooks cache in every installed supported
  Instagram, and collect crash reports Instagram could not deliver. The Logs tab can also read the
  module log straight from Instagram's data folder when its own copy is missing. Every action keeps
  the old non-root path as a fallback, and the result message says which path was used and whether
  root was tried and failed. Package names come from a fixed whitelist and are quoted, file names
  are checked against a strict pattern, and there is no root IPC for other apps. Not tested on a
  device yet.

### App fixes
- Home → Restart Instagram ran `su` on every device, even unrooted ones without asking, ignored its
  result and waited a fixed 400 ms. It now uses root only when opted in, and otherwise opens App info.
- Features → Tools → Restart App only showed a toast. It now restarts Instagram with root, or opens
  App info so you can force stop it.
- Resetting the download or crash report folder kept the old folder's permission forever. It is now
  released unless the other setting still uses the same folder.
- Crash reports: a failed write left an empty report file in the folder and failures were not logged.
  The empty file is removed and every failure is logged. Very long reports are no longer cut in the
  middle of an emoji.
- Logs → Clear logs was sent to any app with an Instagram package name, also untrusted ones. It now
  only goes to trusted Instagram builds, like every other command.
- Logs showed a 3 second spinner even when no Instagram was asked for logs.
- Home: the enabled features count missed features that are on by default (e.g. fingerprint
  unlock), and pinned distraction shortcuts stayed locked after a Focus Lock had run out.

### Fixes
- Stories → Loop story did nothing on Instagram 458.0.0.0.67 ("expected 1 story completion
  method, found 0"). Disable swipe for disappearing messages gets a fallback lookup for the
  458.0.0.0.67 build seen on a device. Both now show as failed in the load toast when they miss.
- Features that failed to find their Instagram code without saying so now show as failed in the load
  toast: whole-app lock (it could open unlocked), chat Translate, Hide stories tray and Fancy bio font.
  Developer options now shows as hooked. Caption copy and custom font log when their setup fails.
- Ghost mode: the DM and channel Mark as read buttons switched Ghost seen back on if it had been
  turned off with the quick toggle while the chat was open, and could overwrite a toggle made in
  the same moment. They now open a short "let seen through" window without touching the setting,
  and the window closes by itself after 2 seconds if anything goes wrong.
- Reels → Force reel seek bar did nothing on Instagram 458 ("reel scrubber gate not found").
  On 458 the `(config, duration, isLong)` wrapper that picked the "show scrubber" flag was inlined
  into its callers, so there was nothing left to hook. The module now finds the config's
  show-flags (the booleans every inlined caller reads beyond the shared duration check) and sets
  them on every config Instagram builds. 457 keeps the old gate hook. Checked offline on
  458.0.0.0.57; device-tested by maintainer. Reels opened before the switch is turned on keep the
  old config.
- Download log on 458 reported `isVideo=not found` although video detection works there through
  the hashed `video_versions` accessor. The log now names the path that is used.
- Story follow button (FollowButtons) and the story tray filter failed to install on 457.0.0.55.73
  (one component's name lookup, one enum `toString()` that throws). Both now resolve offline.
- Feed → Custom like animation did nothing. Only `LikeActionView` was hooked, but Instagram picks
  the like animation from `XDTUserActivationMetadataImpl(animation, Boolean enabled, ...)` and
  plays the plain heart when it is missing or disabled. Its constructor now gets the picked
  animation and `enabled = TRUE`, as in Piko, and the view uses Instagram's own metadata → render
  mapping so both agree. Random picks one animation per app start for both. The plain heart
  (`ARES_LIKE_ACTIVATION`) is no longer offered as a "custom" pick, and names spelled differently
  in the two enums (AKI_KOICHI / AKI_KOCHI) are matched. The log now shows which layers hooked and
  the first animation applied.

## 0.9.0 (versionCode 23), for Instagram 458.0.0.0.67

Clone app support, automatic crash reports, the story download fix for Instagram 458 and 19
new switches ported from Piko. Every new Piko switch is off by default.

> Not yet tested on a device. All of this passed CI (unit tests and build) and the hook points were
> checked against Instagram 458.0.0.0.57 bytecode. If something breaks, attach the report from the
> `Crash reports` folder (on by default) to an issue.

### Fixes
- Story download crash on 458: the Story photo lookup walked up to 7 levels of the selected
  Media's object graph on the main thread and called every no-arg String/int/long method it met.
  On 458 those are JNI-backed Pando getters, and Instagram crashed at the Download tap (posts and
  reels never used this walk). Story and highlight lookups now read fields only; the method probe
  stays for voice-message thumbnails, where it is still needed.

### Supported apps
- Added InstaAlpha (`com.instaalpha.android`) next to Instafel (`com.instafel.android`). The
  unclone builds of both use `com.instagram.android` and were already covered.
- LSPosed scope (`xposedscope`) now lists every supported package instead of only
  `com.instagram.android`, so clones are pre-selected when the module is enabled.
- DM conversation menu hook no longer checks for `com.instagram.android` only.
- Trusted clones: App settings → "Clone apps" lists installed clones. Trusting one pins its
  current signing key (SHA-256) in the companion's private prefs (not synced, not backed up).
  A trusted clone gets live settings sync both ways, downloads into the companion folder and
  config import; before, all of these were official-Instagram-only ("Companion request denied").
  A different signer under the same package name is denied until trusted again.

### Crash reports
- New "Crash reports" section (App settings, default on). When a hooked Instagram crashes, the
  module writes a report (type, time, app/module/device/Android versions, stack trace, last 400
  Eclipse 2 log lines) and the companion saves it as `Crash reports/crash_<pkg>_<time>_<kind>.txt`
  in the chosen folder, else the download folder, else `Download/Eclipse 2/Crash reports`.
- Java crashes are caught live (`Thread.dispatchUncaughtException`). Native crashes and ANRs are
  read on the next start from `ApplicationExitInfo` (Android 11+); on Android 12+ the native
  tombstone is decoded (signal, abort message, crashing-thread backtrace) and the raw
  `.tombstone.pb` is saved next to it. Undelivered reports stay pending and are retried.

### Settings
- Ghost Mode master switch: `isGhostModeEnabled` was never tied to the "Enable/disable all"
  switch, so it was always saved and synced as `false`, even with every Ghost Mode feature on. It
  now mirrors that switch (on only while all eight Ghost Mode features are on), is recomputed on
  every settings load and save, and a stale stored value from older builds is corrected.

### Ported from Piko
Features from [Piko](https://github.com/crimera/piko) (GPL-3.0) that Eclipse 2 did not already
have, rewritten as Xposed hooks. The hook points were checked against the bytecode of
Instagram 458.0.0.0.57 (arm64). They have not been tested on a device yet. All switches are off
by default, and each hook installs nothing and logs a reason when its target is missing.
- Feed → Hide share button / save button / repost button / like count on posts. These clear the
  matching flags in the feed post state (`MediaUfiUiState`, X.04d9 on 458) after its constructor
  runs. The obfuscated fields are matched to their `toString` labels on the first post by
  flipping each boolean once and restoring it. A label that does not map to exactly one field is
  left alone. Feed only: on 458 the reels checks are inlined into larger methods. "Hide repost
  button" only hides the button; "Disable repost" still blocks the repost action.
- Feed → Hide highlights on profiles: hides `highlights_tray` after
  `ProfileHeaderBinderGroup.bindView`, and gives back Instagram's own visibility before the next
  bind.
- Messages → Hide "Hidden requests": collapses the `pending_threads_spam_folder_row` row when it
  is inflated.
- Navigation → Remove empty space under the tab bar: the nav bar size method (strings
  `config_showNavigationBar` + `_hasNavigationBar_notFound`, one caller, the insets listener)
  returns 0, Instagram's own "no nav bar" value. Takes effect after Instagram restarts.
- Not ported, already in Eclipse 2: copy comment, custom font, share domain, nav bar
  customisation, reels scroll lock, ads, comments, discover people, double-tap like, explore,
  screenshot detection, stories, story flipping, swipe to camera, typing, autoplay, downloads,
  follows-you label, hidden chats, feed, create group on share sheet, notes tray, stories tray,
  suggested content, high-res images, inbox lock, following-only feed, permanent view-once,
  mark as read, links externally, tracking links, Instants, unsent messages, comment media,
  theme, dev options, ghost mode, story mentions, build-expired popup, notification fix,
  exact timestamps.
- Not ported: reels share/save/like. On 458 those checks are inlined into larger methods.

### Ported from Piko (batch 2)
The features the first batch skipped, done with method hooks instead of bytecode edits. Hook
points come from Instagram 458.0.0.0.57 (arm64). They are not device-tested yet, are off by
default, and each one logs and skips when its target is missing.
- Stories → Hide Follow button: hides the follow holders in the story header binder and the
  `StoryFollowButtonViewComponent` views.
- Reels → Hide Follow button: `FollowButtonBase` views inside a `clips_*` container stay hidden.
- Stories → Loop stories: the "end of scene" path replays the current item, and the video player
  seeks to 0 and resumes, instead of moving on.
- Messages → Disable swipe up for disappearing messages: the swipe gate returns false unless
  vanish mode is already on, so you can still swipe out of it.
- Messages → Hide audio and video call buttons: removes the call kinds (`*_CALL`,
  `COMBINED_CALL_*`, `COLLAPSED_CALL`) from the thread header button list.
- Stories → Filter stories tray: drops tray items by reel type and by verified or unverified
  account. Piko's min/max media count filter is not ported.
- Feed → Custom like animation: `LikeActionView.setUpCustomLikesAnimation` with a picked style or
  a random one each time. `UNRECOGNIZED` is never used.
- Stories → Custom story ring size (40–160%): replaces the 66/100 dp sizes in the tray item
  constructor. Needs an Instagram restart.
- Reels → Resume where you left off: saves the position when a reel goes out of view and seeks
  there on the next prepare. Positions under 1 s are not saved.
- Post menu → Open in external downloader: a post/reel menu row (`SHOP_LANE_DEBUG` carrier,
  `DEBUG_AD` fallback) that sends the `instagram.com/p/` or `/reel/` link to the set app, or to
  the share chooser when none is set or that app is missing.
- Messages → Mark chat as read when you reply: with Ghost seen on, the newest blocked read
  receipt per chat is held and sent with Instagram's own sender once a message you sent in that
  chat is confirmed. It does nothing with Ghost seen off.
- Distraction-free → Focus Lock: Extreme Mode with an end time (1 minute to 3 months), in the
  in-app dialog and the companion app. When the time is up, the switches unlock and keep their
  state. Moving the device clock forward ends the lock early.

### Known limits
- Reels share/save/like hiding and Piko's story-count tray filter are not ported (see #8).
- Native crash and ANR reports need Android 11+ and are saved on the next Instagram start.
- New settings text is English only for now.

## 0.8.4 (versionCode 22), for Instagram 457.0.0.55.73

First release of Eclipse 2, the maintained continuation at `somilkhan/Eclipse-2` (original author: ReSo7200).
Built on 0.8.1 (`contribute/remaining-fork-improvements`).

### Instagram 458 (458.0.0.0.67) hook fixes
- Instagram 458 deleted the typed per-field getters on its models (Media went from 1368 to 502
  methods) and renamed `com.instagram.user.model.User` to an obfuscated class. Each model still has
  one generic `Object x(int)` accessor keyed by the JSON field name's `String.hashCode()`. New
  `IgModels` helper finds the User class by its `XDTUserDict` type name and reads fields by hash.
- Fallbacks on top of the old lookups for: hide liked posts, "Follows you" badge, story mentions,
  story links, story info, caption copy, feed/reel download (carousel, audio, DASH, username,
  video_versions), HD profile picture, force reel quality, following-only feed, story auto-advance,
  hero playback speed. All User checks now go through `IgModels`.
- Post/reel menu download, copy link and media info: on 458 the menu creator no longer holds a
  Media field, so taps showed "Media not found". The click handler is now read the way Instagram
  reads it: its own `static Media x(Handler)` accessor (the reel handler's "clipsItem" path), a
  direct Media field, or an already-initialized `Lazy<Media>`. A Lazy is never forced, and two
  different Media values still fail closed.
- Download capture on 458: Media has no `getId()` and no typed field getters any more, so the
  snapshot stopped at "Media identity unavailable". Fields the adapter cannot bind now fall back to
  the model's own hashed accessor (id, user, video_versions, image_versions2, candidates, ...).
  `IgModels` also accepts the synthetic `x(int)` accessor that Pando models (image info, video
  versions) declare, but never on a List or Map. The capture error log now includes its reason.
- First launch after an install or update: the background DexKit pass used every core while
  Instagram was still starting, and Android killed it with "failed to complete startup" (ANR). It
  now starts after Instagram's startup has finished, 1.5 s later, at minimum priority, using half
  the cores.
- Cached launches: hook installation ran inside `Application.attach` on the main thread and took
  about 22 s on 458, because some lookups cannot be cached (media adapter, lookups with no result).
  It now runs on a background thread. Instagram waits at most 1.5 s for it, so the main-activity
  and startup-tab hooks still go in first, and the rest finish while the feed loads.
- Hide suggested posts: the FeedItem parser lookup matched Instagram's shared string table
  (`X.0000`) on 458 and hooked nothing. It now goes through `StringTables` and only accepts a class
  that has the parser bridge.
- Offline checker on 458 build 386405730: OK=71 / PARTIAL=2 / FAIL=1 / NO-HOOK=5 (baseline was
  OK=60 / PARTIAL=6 / FAIL=8). Remaining: reel scrubber gate (PlaybackSpeed, optional) and two
  harness-only stubs. 457 is unchanged at OK=72 / PARTIAL=1 / FAIL=1.
- The "first launch for this Instagram version" log line now says why (cache reset vs. previous run
  unfinished), and a hook that throws out of the background pass no longer keeps the cache from
  being marked complete.

### Home screen
- Instagram compatibility row: shows whether the installed Instagram is the tested build, another
  build of the same version, newer, an alpha/beta, or older, with a link to the tested APK.
- Credits: maintained by @somilkhan, original by @reso7200 (About dialog, footer, in-app menu,
  contributors list).

### Instagram 457 hook fixes
- New offline hook checker (`tools/hook-verify/`) that runs every hook lookup against an IG APK with DexKit.
  On 457: baseline OK=53 / PARTIAL=10 / FAIL=11, and after these fixes OK=57 / PARTIAL=8 / FAIL=9
  (`docs/hook-verify/`). Re-run on build 386314291 after Hooks B: OK=72 / PARTIAL=1 / FAIL=1 / NO-HOOK=5,
  both remaining failures are harness stubs (`docs/hook-verify/report-457.0.0.55.73-386314291.md`).
- Shared `StringTables` / `DexSwitchTable` helpers for 457's shared string tables.
- Undo like, Reels auto-scroll / scroll lock, playback speed and reel scrubber, reel download menu row,
  Meta AI rows in the reel ⋮ sheet.
- Video-version model classes that moved to `api.schemas`, Saved button on profile, Save Instants
  (one save per long press), follow-list export, hide notes tray, high-res images.
- All fixes are fallbacks after the old lookups, so older Instagram versions keep working.

### Features
- Logs: "Save to storage" (full log with a diagnostic header), live incremental view, no cut-off.
- Safe pacing for bulk actions (random delays, on by default).
- Repo links point at `somilkhan/Eclipse-2` through one `BuildConfig.GITHUB_REPO` constant.
- Maintainer docs: README credit, NOTICE, MAINTAINERS.md, CONTRIBUTING.md, RELEASING.md.
- Release automation: signed APK + GitHub Release on `vX.Y.Z` tags.

### Bug fixes
- 15+ fixes across downloads, backup/restore, lifecycle, location picker, root restart and i18n,
  with new unit tests. Full list: `docs/BUGFIXES-0.8.4.md`.

### UI
- New companion app look: glass tab bar and top bar, solid grouped cards, iOS-style switches, Inter font, thin line icons, eight theme presets and a rebuilt Home screen.

### Performance (companion app)
- Tabs are created once and then shown or hidden instead of being rebuilt on every tap. The other
  tabs are built in the background after the first frame, so the first switch doesn't stutter.
- Tab switch uses a short 180 ms fade on a hardware layer (skipped when animations are reduced).
- Glass tab bar: the glass library redrew the whole screen behind the pill on every frame, even at
  rest. The backdrop is now refreshed only when the content behind it actually changes, and the
  sliding droplet no longer triggers a window layout on every spring frame.
- Home auto-scroll runs on `Choreographer` frames with sub-pixel steps, so it's smooth at 90/120 Hz.

### Old module conflict
- The log now uses its own file (`eclipse2_module.log`). Before, it read `instaeclipse_module.log`,
  which the original InstaEclipse also writes inside Instagram, so old failures showed up in our log.
- Each Instagram start writes a session line with the module and Instagram version.
- If the old module is still active in the same Instagram process, the log says so. The companion
  app shows a dialog when `ps.reso.instaeclipse` is installed.
- Post menu Download: when the strict media lookup misses, it falls back to the tapped menu's own
  Media, and the log line says why the lookup missed.

### Rename and branding
- The project is now Eclipse 2. The package name changed from `ps.reso.instaeclipse` to `io.github.somilkhan.instaeclipse2`, so it installs beside the original and settings do not migrate.
- New app icon and logo. The old ones copied Instagram's look and were removed, along with the Instagram glyph inside the app.
- Disclaimer now states that no Instagram code or files are included.

### Known limits
- See "Things that cannot be fixed client-side on 457" in `docs/HANDOFF.md`.
- Not yet tested on a real device.
