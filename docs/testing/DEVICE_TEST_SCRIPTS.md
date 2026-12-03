# Device test scripts (final device pass)

Everything in phases 0–5 was verified offline (unit tests, Robolectric, offline
hook checks against the exact Instagram APK). No device was available, so every
row below is `NOT RUN (no device)` and `HANDED OFF` to the owner. Run these on
the build from the top of the PR stack, then record the result in the last
column (PASS / FAIL + screenshot, log or screen recording).

## Setup

| Item | Value |
|---|---|
| Instagram | `457.0.0.55.73` (the release gate; sha256 in `docs/agent/APK_EVIDENCE.md`) |
| Framework | An LSPosed build that supports libxposed API 102 |
| Eclipse 2 | `0.10.0` (versionCode 25) debug APK from the CI run of the release-candidate PR (`agent/phase6-rc`, artifact `debug-apk`) |
| Logs | Companion app → Logs tab; `adb logcat -s LSPosed-Bridge Eclipse2` |
| Accounts | Account A (yours) and test account B; B should be private for the "Requested" cases |

Report each failure with: step number, expected, actual, and the log lines around it (the logs are already redacted).

## 1. Module loading and API 102 (Requirement #2)

| # | Steps | Expected | Result |
|---|---|---|---|
| 1.1 | Install Eclipse 2, open LSPosed → Modules | Eclipse 2 listed once, API 102, scope = Instagram | |
| 1.2 | Enable, force-stop Instagram, open it | No crash; Logs show the hooks installed with no failure | |
| 1.3 | Cold start, warm start, background 5 min + resume, kill from recents + reopen | Features still active each time | |
| 1.4 | Change a toggle in the companion while Instagram is open, then while it is in the background | Applied after the documented refresh (restart prompt if required); no crash | |
| 1.5 | Framework without remote-preference support (if available) | Module loads with safe defaults; nothing crashes | |
| 1.6 | Export a backup, change settings, restore the backup | Settings return to the exported state | |

## 2. Instagram 457 runtime-only hooks (Requirement #3)

Priority: features the offline check reported as SILENT (the hook installed but did not fire offline):
Hide active status, Hide suggestions (follower lists, Home, profiles), Anonymous Live viewing, Hide Stories tray.

| # | Journey | Expected | Result |
|---|---|---|---|
| 2.1 | Each SILENT feature above: enable, restart Instagram, open the screen | The effect is visible (e.g. no suggestion carousel) | |
| 2.2 | Feed, reels, stories, profile, DMs (open/send/read/typing/disappearing media) | No crash; enabled features behave as described | |
| 2.3 | Download: post, carousel, reel, story, highlight, profile picture, voice message | File saved to the chosen folder, correct media | |
| 2.4 | Ghost features (seen, typing, story view) | The other account does not see the read/seen state | |

## 3. In-Instagram UI and MyInsta parity (Requirement #1)

### 3.1 Relationship label ("Follows you")
| # | Steps | Expected | Result |
|---|---|---|---|
| a | Enable it; open the profile of B, who follows A and whom A follows | "Follows you" or "Mutual" state shown under the header | |
| b | All 4 states: mutual, follows you, you follow, none | Correct label for each; nothing shown for "none" | |
| c | Scroll a long profile up and down, open 5 profiles quickly, go back | The label never shows on the wrong profile (recycled header) | |
| d | Follow / unfollow B from their profile | The label updates without reopening the profile | |
| e | Upgrade from 0.9.1 with the old toast option enabled | The setting is migrated; no duplicate toast + label | |
| f | Open your own **Following** list | Only the accounts that don't follow you back are marked ("Doesn't follow back"), in the same colour as the profile header; mutuals are not marked | |
| g | Scroll fast through 100+ rows of that list | Labels follow the right row (no label left on a recycled row), no stacked labels like "· Doesn't follow back · Doesn't follow back" | |
| h | Open your own **Followers** list | No rows are marked (everyone there follows you) | |
| i | Unfollow a marked account from inside the list, scroll away and back | The label goes away with the row's state | |
| j | Switch the setting off while a list is open | The labels disappear from the rows (Instagram's own names stay intact) | |
| k | Watch the Logs tab while opening a list | One `(IE|FollowsList) ✅ Hooked …onViewCreated` line; no per-scroll warnings | |

### 3.2 Confirm follow / unfollow / cancel request
| # | Steps | Expected | Result |
|---|---|---|---|
| a | Enable both options (Profiles menu) | | |
| b | Tap Follow on a public profile | Confirmation dialog; Cancel does nothing; Confirm follows | |
| c | Tap Following → Unfollow | Confirmation; confirm unfollows | |
| d | Tap Requested on a private profile | "Cancel request" confirmation | |
| e | Follow buttons in lists (followers, suggestions, search) | Same behavior | |
| f | Disable both options | No dialog; normal one-tap behavior | |

### 3.3 Eclipse menu inside Instagram
| # | Steps | Expected | Result |
|---|---|---|---|
| a | Open the Eclipse menu | Compact redesigned sections in the documented order (`tools/menu`, MenuSearchIndex) | |
| b | Search "ghost", "download", a nonsense string | Matching rows / empty state; clearing restores all | |
| c | System dark mode, light mode, font size 200% | Readable, no clipped text, contrast OK | |
| d | Every button and switch | Touch target at least 48dp (use Accessibility Scanner) | |
| e | Toggle a setting from the menu, restart Instagram | Kept | |

### 3.4 New in 0.10.0: catalog switches (all marked "New")
Turn each switch on, restart Instagram if asked, check it, then turn it off and check that normal behavior comes back.

| # | Switch (menu) | Expected when on | Result |
|---|---|---|---|
| a | Messages → Hide camera / gallery / voice / sticker button | That button is gone from the DM composer; typing and sending still work | |
| b | Profiles → Hide Reels / Reposts / Tagged tab | The tab is gone on your profile and others'; the posts grid stays; if every other tab is hidden, the profile still shows one tab | |
| c | Gestures → Turn off pull to refresh | Pulling down on Home, Explore and Reels does not reload; DMs and profiles still refresh | |
| d | Gestures → Disable swipe between tabs | Swiping sideways on the main screen does not switch to DMs or camera | |
| e | Gestures → Home re-tap keeps your place | Tapping Home while on Home does not jump to the top or reload | |
| f | Gestures → Back on Home leaves Instagram | Back at the top of Home closes Instagram (it does not scroll up or reload first) | |
| g | Gestures → Disable pinch zoom | Pinching a feed photo or video does nothing; zooming the story sticker editor still works | |
| h | Gestures → Disable long-press preview | Long-pressing a grid thumbnail no longer opens the peek preview; tapping still opens the post | |
| i | "New" badges | Every switch above shows a yellow "New" pill, and so does each menu section holding one; TalkBack reads "new feature" | |
| j | Companion app → Messages / Profiles / Gestures | The same switches with "New" pills; changes reach Instagram after a restart | |
| k | Backup → export, change switches, import | Switches come back as exported | |

### 3.5 Hook loader and Hook health
| # | Steps | Expected | Result |
|---|---|---|---|
| a | Eclipse → Hook health on a normal start | "All features loading normally"; slowest list shows times; total under ~1.5 s on a mid-range phone | |
| b | Developer test only: build with a hook that throws in its install | That feature is listed as failed in Run patch diagnostics; every other feature works | |
| c | Developer test only: a hook that crashes Instagram while installing, start Instagram twice | After the 2nd crash the feature shows under "Paused features"; Instagram starts normally the 3rd time | |
| d | "Try paused features again" | List cleared; Instagram restarts and installs the feature again | |
| e | Force 3 crashes within a minute of start (test build) | Safe mode: only the Eclipse menu loads; "Leave safe mode" restores everything | |
| f | Update Instagram or Eclipse with something paused | Pause list cleared automatically | |

### 3.6 Fixes from owner testing (Developer options, menu icons)
| # | Steps | Expected | Result |
|---|---|---|---|
| a | Eclipse → Dev options → turn on Developer mode, restart Instagram, wait ~10 s on the feed | Log shows "learned employee config id …" once (later starts read it from the cache) | |
| b | Eclipse → Dev options → "Open Instagram developer options" (New) | Instagram's developer settings open (the first time Instagram may download the screen) | |
| c | Same as b with Developer mode off | Dialog explains to turn it on and restart; nothing opens | |
| d | Long-press the Instagram home tab (if your build shows the dev shortcut) | Developer settings open | |
| e | Feed post "..." with Download, Copy link, Copy caption, Media info, Playback speed, External downloader on | Each row shows its own icon (download, link, copy, info, play, external); no Meta logo | |
| f | Reel "..." and comment long-press menus with Copy caption / Download / Copy link | Same: correct icons, no Meta logo; Instagram's own rows unchanged | |
| g | Eclipse menu and companion app: Dev options, Distraction-free, Profiles, Post menu | Terminal, moon, @ and list icons; no duplicates with Navigation/Ghost/Backup | |

### 3.7 New in 0.10.0 batch 2 (marked "New")
| # | Steps | Expected | Result |
|---|---|---|---|
| a | Gestures → "Turn off swipe up to reply on stories" on; open a friend's story, swipe up | Reply box does not open; tapping the reply field still opens it; swipe down still closes the story | |
| b | Same switch off | Swipe up opens the reply box as before | |
| c | Reels → "Turn off HDR brightness boost" on (Android 15+, HDR screen); play an HDR reel | Screen stays at normal brightness; no flash when the HDR reel starts | |
| d | Same switch off, play the HDR reel again | Instagram's normal HDR brightness boost | |
| e | Android 14 or older | Switch has no effect; log shows "skipped: needs Android 15" | |
| f | Profiles → "Hide note bubble on profiles" on; open a profile that has a note (and your own) | No note bubble above the picture; turning it off brings it back on the next layout | |
| g | Likes & comments → "Open comments without the keyboard" on; tap the comment icon on a post and on a reel | Comments open, keyboard stays down; tapping the comment field opens the keyboard | |
| h | Same switch on; Reply on a comment | Keyboard behavior when tapping the field is unchanged; DMs, search and captions are not affected | |
| i | Feed → "Hide interest prompts" on; scroll Home until a suggested post with an "Interested?" card | No card under the post; the post itself and its buttons are unchanged | |
| j | Messages → "Hide sharing posts to Notes" on; restart Instagram; Share a post and a reel | No "Add to note" / note option in the share sheet; DMs, story share and copy link still there | |
| k | Gestures → "Confirm before pull to refresh" on; pull down on Feed, Explore and Reels | A dialog asks first; Cancel springs back and keeps your place; Refresh reloads; a short pull that would not refresh shows no dialog | |
| l | Downloads → "Sort downloads by type" on; download a photo, a video and a voice/audio item (default folder, then a custom SAF folder) | Files land in Photos/, Videos/ and Audio/ under the download folder (after the username folder if that is on); off = unchanged | |
| m | Ads & tracking → "Don't save recent searches" on; restart; search and open an account, a tag and a place | None of them appears in Recent (also after restart); earlier Recent items stay; off = new opens are added again | |
| n | Feed → "Full screen Home" on, then Reels → "Full screen Reels" on; open Home, Reels, a profile, DMs; leave and return to Instagram | Bars hidden only on Home / Reels; edge swipe shows them briefly; other screens and the launcher show bars; check nothing important sits under the camera cutout | |
| o | Messages → "Exact active time" on, then also "Accurate active status"; check the inbox and a chat header for someone active earlier today, yesterday, and someone who just left | Today: "Active at HH:mm"; yesterday: "Active yesterday at HH:mm"; older: Instagram text; with Accurate on, a person who left 2 min ago no longer shows "Active now" | |
| p | Eclipse menu → App → "Open Instagram links here" (Android 12+ and, if available, Android 11 or lower) | Android 12+: the Open by default page for Instagram; older: Instagram's App info page | |

### 3.8 MyInsta parity completion
One table per batch; source notes in `docs/agent/batches/`.

<!-- batch:security -->
#### Security
| # | Steps and expected | Result |
|---|---|---|
| a | Security > enable "Protect the whole app" with a passcode. Enable "Ask again only after a while", 30 s. Leave Instagram for 10 s and return: no prompt. Leave for 45 s: prompt. Hook health shows LockGrace hooked. | |
| b | Rotate the device while unlocked: no prompt (configuration change is not a background). | |
| c | Enable "Allow device screen lock" (Android 10+). Trigger a lock with biometric enabled: the system prompt offers PIN/pattern; unlock with the PIN. LockDeviceCredential stays hooked. | |
| d | Enable "Protect Eclipse settings". Open the Eclipse menu (search-bar long press): passcode dialog first; wrong code shows the failure text; correct code opens the menu. Re-open within the session: no prompt. Background past the grace: prompt again. SettingsLock shows hooked. | |
| e | Open the companion app (after Instagram synced prefs): black lock overlay + system prompt; cancel, then tap Unlock; unlock. Device without biometrics uses the screen lock. | |
| f | App > enable "Glass dialogs". Open any Eclipse sheet: translucent with the Instagram screen blurred (Android 12+); change opacity to 40 and blur to 40 and reopen. On Android 11 the sheet is a dark, nearly opaque tint. Close all sheets: blur removed from the Instagram window. | |
| g | Developer options > export the current config, edit one value and add one key. Security > "Import experiments: merge without overwrite" and pick it: existing value kept, new key added (log shows counts). Repeat with "merge with overwrite": value replaced. Set "Experiment import mode" to Full restore and import from the dev menu: file replaced. | |
| h | Security > "Extract all resolved names": companion save dialog with eclipse2-resolved-names JSON (count, resolving, lookups). "Extract name list": eclipse2-name-list JSON. | |
| i | Force a crash loop (e.g. kill Instagram 3x within seconds after start) until safe mode: on the next start the "Resume Eclipse 2" dialog appears; "Keep paused" stays quiet until the state changes; "Resume and restart" exits safe mode and restarts with all features. Quarantined hooks: dialog lists them and resets the quarantine. | |
<!-- /batch:security -->

<!-- batch:history -->
#### History
| # | Steps and expected | Result |
|---|---|---|
| a | Eclipse menu → History. The hint "Recording is off" shows. Turn on "Record history"; leave all types on, Time on screen 0. | |
| b | Scroll the home feed slowly past 3 posts (hold each ~3 s). Open History → Posts: the 3 posts appear under "Today" with `@owner`, caption, "3s on screen". Tap one: Instagram opens that post. | |
| c | Open Reels, watch 2 reels and swipe. History → Reels shows both with their watch time (the preloaded next reel is not counted until it is shown). | |
| d | Open someone's story, tap through 3 pages, close. History → Stories shows 3 entries; tap one → the story opens (while it is live). | |
| e | Open a highlight on a profile, view 2 pages. History → Highlights shows the highlight; tap opens it. | |
| f | Open 2 other profiles and your own. History → Profiles shows the 2 others, not yours. Tap → profile opens. | |
| g | Scroll back to a post viewed in step 2 after 1+ min: its row shows "2 views" and the summed time. | |
| h | Search "owner name" in the viewer: only matching entries remain. Long-press → Copy link (paste shows instagram.com link) → Delete removes the row. | |
| i | Turn on Previews: newly recorded rows get thumbnails. Menu "Space used" shows size, entries and previews. "Clear previews" removes thumbnails only. | |
| j | Set Time on screen = 5 s; flick past a post in 1 s: it is not recorded. | |
| k | Set Keep at most = 500 / Delete after = 1 day / Expire stories: restart Instagram; logcat `(InstaEclipse \| History): pruned …` when something was over the limits. | |
| l | "Delete older than… → 1 day", "Clear one type… → Reels", "Delete everything" (confirm shows the count): the viewer updates accordingly. | |
| m | Turn on History shortcut, open your own profile: a clock button is next to Threads/Options; tap opens History. | |
| n | Turn on Protect History (and Fingerprint): opening History asks for the passcode / fingerprint; after unlocking it opens without asking again until Instagram goes to the background. With no passcode set, a toast explains and History opens. | |
| o | Hook health (Eclipse → Diagnostics) lists HistoryRecorder, HistoryProfileShortcut, HistoryLock as hooked. Log lines: `✅ feed: X.02rm.A01`, `✅ reels: X.08v5.Gs4 / …`, `✅ stories: 1 bind method(s)`. | |
<!-- /batch:history -->

<!-- batch:alerts -->
#### Alerts and DMs
Instagram 457.0.0.55.73 arm64, LSPosed with Eclipse enabled. Open Eclipse menu > search each setting.

| # | Steps and expected | Result |
|---|---|---|
| a | Pinned chats: turn on "Pin any number of chats". Open chat A, tap the pin button in the header, choose "Pin to top of inbox". Go back: A is first. Pin B and C as well (more than Instagram's own limit): C, B, A are at the top in that order, others keep Instagram's order. Unpin B: it drops back to its normal place. Turn the setting off: native order returns. Log: "(IE\|Pins) pinned chats sorted to top"; Hook health "PinnedChats" observed. | |
| b | Sound per chat: turn on "Sound per chat". In chat A tap the header button > "Notification sound" > pick a ringtone (a 2 s preview plays). From another account send A a message with Instagram in the background: the picked sound plays. Android Settings > Apps > Instagram > Notifications shows group "Eclipse chat sounds" with A. Pick "Silent": next message is silent. Pick "Instagram default": channel removed, normal sound. Log: "(IE\|ChatSounds) DM notification moved to its chat channel". If the sound does not change, send the ModuleLog to the team (matching by id/title needs confirmation on device). | |
| c | Confirm calls: turn on. In a chat tap the audio and then the video call button: "Start a call?" appears; Cancel = nothing happens; Call = the call starts. Log: "(IE\|Calls) call starter hooked: ...". | |
| d | Silence calls: turn on. Call this account from another device, with Instagram in the background and with the screen locked: no ringing, no full-screen screen; a quiet "Incoming call ... Silenced by Eclipse" notification with Decline/Answer appears. Tap Answer: the call connects. Repeat with Instagram open: the incoming call screen closes right away (the quiet notification remains). Log: "(IE\|Calls) incoming call notification silenced" / "incoming call screen closed". | |
| e | Ghost status icon: turn on. Home tab: a small ghost icon sits left of the inbox (messenger) button, faded while ghost mode is off. Tap it: quick toggle runs (toast) and the icon brightens. Turn on "Quick-toggle options only" and enable a ghost option that is not in the quick toggle: icon stays faded. | |
| f | Unsent lock: turn on "Lock the unsent log". Open the unsent log (Eclipse menu or the bin button in a chat): the Eclipse lock (LockGate: passcode / fingerprint / device lock) appears; the log opens after success and stays unlocked for the foreground session. Background Instagram past the grace period and reopen: asked again. | |
| g | Unsent own: turn on Keep unsent messages and "Log messages you unsend". Send and unsend a message: it appears in the unsent log as "You". Bulk unsend from Eclipse is still not logged. | |
| h | Unsent notifications: turn on. From another account send then unsend a message: notification "<name> unsent a message" with "Saved to your Eclipse unsent log." Turn on "Show the message text": the next one shows the text. Your own unsends never notify. | |
<!-- /batch:alerts -->

<!-- batch:foldable -->
#### Foldable and flip phones
Emulator setup (Android Studio, Device Manager > Create device):

| # | Steps and expected | Result |
|---|---|---|
| a | Inner screen: Phone > "7.6" Fold-in with outer display" (or "Pixel Fold"), API 34 Google APIs image. Use the extended controls (... > Virtual sensors > Device posture / the fold toolbar buttons) to switch Closed / Half-open / Open. | |
| b | Generic large screen: Phone > "Resizable (Experimental)", switch Phone / Foldable / Tablet from the toolbar. | |
| c | Flip cover screen: create a custom hardware profile 1.0" x 1.0" area around 720x748 px, 320 dpi (about 360x374dp) or use the Resizable emulator with `adb shell wm size 720x748; adb shell wm density 320`. To fake cover cameras: Developer options > Display cutout > "Punch hole"/"Corner cutout" (then `adb shell wm size reset` afterwards). | |
| d | Install LSPosed + Eclipse 2 debug build, Instagram 457.0.0.55.73, enable all Foldable toggles in Personal > Foldable, restart Instagram. Check Eclipse > Hook health: FoldableLayout, FoldablePosture, FoldableCover, FoldableKeepPlace, FoldableRotation are green. `adb logcat \| grep "Foldable"` shows `FoldState{...}` lines on each change. | |

Checks (inner screen open, unless noted):

| # | Steps and expected | Result |
|---|---|---|
| a | Normal phone baseline: on a regular Pixel emulator (and the fold closed), nothing changes in feed, Reels, stories, Messages; rotating the phone to landscape in a video does not turn on any layout. | |
| b | Navigation: the tab bar is a vertical rail at the left; tapping each icon switches tabs; content starts right of the rail. Fold: bottom bar returns at normal height. | |
| c | Glass: bar / rail is translucent (dark in dark mode, light in light mode). | |
| d | Feed width: feed is a centred column (default 600dp); change the width slider (360-1200) and reopen the feed; Fit tall posts makes 4:5 posts fully visible without scrolling. | |
| e | Inner layout: Left / Right moves the feed and inbox columns to the start / end. | |
| f | Messages list width: inbox list is capped at the chosen width. | |
| g | Messages split: open a chat from the inbox; the inbox stays on the left (tappable to open another chat), chat on the right; back returns to the full inbox. Fold: chat is full screen again. | |
| h | Side comments: open comments on a feed post and on a Reel; the comment sheet occupies the right ~40% and the post stays visible on the left. (Where Instagram shows its own two-pane comments, that is left alone.) | |
| i | Media backdrop: open Reels and a story; the 9:16 video is centred and the side bars show a blurred, dimmed copy that updates about once a second. | |
| j | Story neighbours: in stories, the previous / next user's story peeks at the sides, smaller and dimmed; swiping still animates normally. | |
| k | Gestures: tap right margin of the feed -> scrolls down a page, left -> up; in stories right / left margin -> next / previous; in Reels -> next / previous reel. Swipes in the margins still scroll. | |
| l | Inner rotation: with auto-rotate on, rotate the emulator on the inner screen; Instagram rotates to landscape. Fold: Instagram is portrait-locked again. | |
| m | Keep place: scroll the feed far down, fold, unfold; the same post is on screen. Same in the Messages inbox and on a Reel (same reel index). | |
| n | Flex avoid fold: posture Half-open (tabletop, landscape): content ends above the fold. Book posture with the fold vertical: content stays on one side. | |
| o | Flex video: in tabletop posture open Reels: video sits in the top half, bottom half below the fold is empty (backdrop if enabled). | |
| p | Cover compact bar (cover-size emulator): bottom bar is ~75% high with no tab labels. | |
| q | Cover Reels fit: Reels video is fully visible in a 9:16 column. | |
| r | Avoid cameras: with a cutout simulated on a side or bottom edge, content is padded clear of it. | |
| s | Flip start tab: set to Messages; close the fold (switch to the cover display) while on the feed: Instagram jumps to Messages. Opening on the inner screen does not switch. | |
| t | Switch every toggle off: all layouts return to Instagram's own immediately (next layout pass). | |
<!-- /batch:foldable -->

<!-- batch:mediacenter -->
#### Media Center
| # | Steps and expected | Result |
|---|---|---|
| a | Eclipse menu > Media Center: enable "Media Center". Tap "Open Media Center": the grid lists earlier Eclipse downloads (backfill), newest first. Hook health shows MediaCenter hooked. | |
| b | Download a feed photo, a carousel (2 slides), a Reel and a story with the existing download sheet. Reopen Media Center: all items appear with thumbnails; type chips Photos/Videos filter; search "<username>" filters. | |
| c | Tap an item: Open (system viewer), Share (share sheet), Open original (Instagram opens the post/reel/story), Details (owner, type, date, size), Delete (file removed from the gallery and the list). | |
| d | Long-press two items: selection bar; Share sends both; Delete removes both after confirm. | |
| e | Enable "Group by account": Accounts tab shows one folder per owner with counts; unknown-owner files last; tap a folder to drill in, back returns. | |
| f | Enable "Download to collection" with mode "Ask every time". Download a post: a picker appears (New collection... / existing / Skip); create "Trips". Download a carousel: one prompt for the whole burst. Collections tab shows Trips with the right count. | |
| g | Mode "Default collection": Manage collections > Trips > Set as default; next download goes straight to Trips without a prompt. Mode "Last used": goes to the last picked collection. | |
| h | Manage collections: rename Trips to "Food" (renaming to an existing name is refused), move an item from Food to another collection from the item menu, remove it, delete the collection: files stay in All. | |
| i | Enable "Download button on posts": a download glyph appears left of the save (bookmark) icon on feed posts; tap it: the Eclipse download sheet for that post. FeedDownloadButton hooked. | |
| j | Enable "Download button on Reels": glyph above the like/comment column on Reels; tap: sheet for the current reel; swipe to the next reel and tap again: the new reel. ReelsDownloadButton hooked. | |
| k | Enable "Download button on Stories": glyph under the story header; tap: sheet for the visible story item. StoryDownloadButton hooked. | |
| l | Enable "Keep original post date". Download an old post (photo) and an old reel (video). In Google Photos / Files the items sort at the post date; `exiftool` shows DateTimeOriginal = post time; `ffprobe` shows creation_time = post time. KeepPostDate hooked. | |
| m | Companion process: save from the companion share flow (custom folder / SAF): the item appears in the Instagram Media Center (via the companion provider) and can be opened/shared/deleted. | |
<!-- /batch:mediacenter -->

<!-- batch:analyzer -->
#### Analyzer
| # | Steps and expected | Result |
|---|---|---|
| a | Settings > Analyzer: all switches off; Full update, its notice and both Safety limits show the Risk badge. Turn on Quick check. Hook health shows AnalyzerSnapshot hooked after opening a list. | |
| b | Open your own profile > Followers, scroll a little, go back. Analyzer > Open Analyzer: one account, Followers "N seen so far, partial list", change log empty (first snapshot). | |
| c | Open Followers again and scroll to the end, go back. Update log shows a second quick-check run marked complete. | |
| d | With a second account, follow your main account; on the main account open Followers, scroll to the end, go back: change log shows "@x followed you". Unfollow with the second account, repeat: "@x unfollowed you". | |
| e | Open someone else's Followers list and go back: nothing new in the Update log (only your own lists). | |
| f | Tap an entry in the change log > Add to keep list. Repeat step 4: no entry for that account. Keep list tab shows it; tap it to remove. | |
| g | Change the second account's username, refresh the list completely: Profile changes shows "@new is now ... (old)". Turn off "Notice profile changes": no such entry next time. | |
| h | From your Following list unfollow someone with Instagram's button, then refresh Following completely: Your own actions shows "You unfollowed @x" and no "You no longer follow" entry. AnalyzerOwnActions shows hooked. | |
| i | Turn on "Analyzer on your profile": icon in your own profile's top bar opens the Analyzer; not shown on other profiles. AnalyzerProfileButton hooked. | |
| j | Turn on "Protect Analyzer" (with a passcode/biometric set up in Security): opening from the menu, the profile icon and "Clear this account's data" ask to unlock once per foreground session. AnalyzerLock hooked. | |
| k | Set Update reminder to Every day; set the device clock 2 days forward and reopen Instagram: reminder toast once; not again within a day. | |
| l | Turn on Full update. Open your own Followers: red "Full update · Risk" pill bottom-left. Tap: confirm dialog with the risk warning and the page cap. Start: progress with Stop; pages load slowly. Result dialog shows counts; Update log shows a "full update" run. | |
| m | Tap the pill again at once: toast "Safety limit: the next Full update is possible in ~24 h". Set Safety limits hours to 6 and pages to 5: next run stops after 5 pages and is saved as partial. | |
| n | Turn on "Notify when Full update is available", wait out the interval (or move the clock): one notice; no repeat until another Full update runs. | |
| o | Analyzer > Clear this account's data > Delete: toast with the row count, Open Analyzer shows the empty text; the Full update wait is still active. | |
| p | Check no new network request appears in a proxy for steps 2–11 (only Instagram's own list pages and your own follow actions). | |
<!-- /batch:analyzer -->

## 4. Companion app (Requirement #4)

| # | Steps | Expected | Result |
|---|---|---|---|
| 4.1 | Visit Home, Features, Logs, Help in light, dark and 200% font | Nothing clipped or overlapping; Accessibility Scanner: no target/contrast issues | |
| 4.2 | TalkBack across all four tabs | Every control has a label; quick-shortcut rows read as one switch with state | |
| 4.3 | Rotate and use "Don't keep activities" on each tab | State kept, no crash | |
| 4.4 | Logs: filter, copy, share, clear | Works; shared text has no URLs or user ids in clear | |
| 4.5 | Choose a download folder, download something | Saved there | |

## 5. Community (Requirement #5)

| # | Steps | Expected | Result |
|---|---|---|---|
| 5.1 | Help → Community → Star on GitHub | Opens https://github.com/somilkhan/Eclipse-2 in the browser/GitHub app | |
| 5.2 | Join Telegram | Opens https://t.me/Eclipse2discussion (Telegram app or browser) | |
| 5.3 | Disable all browsers (work profile / `pm disable-user`), tap both | Toast "copied to the clipboard"; the link is on the clipboard | |
| 5.4 | Use the app for a while | No popups asking to star/join | |
| 5.5 | GitHub Issues and Source code buttons | Still present and working | |

## 6. Update manager (Requirement #6, A11)

Already observed without a device (temporary local test against the live API, not committed):
`GET /releases` → 200 with ETag, revalidation → 304; stable `0.9.1` parsed; the
`.sha256` asset parsed; the real APK download redirected to
`release-assets.githubusercontent.com` (allowed host), 17,306,500 bytes,
SHA-256 `89647c4c…14d5f8` = published checksum. Level: RUNTIME-OBSERVED (JVM, real GitHub).
Not possible without a release: a real prerelease (none is published), so prerelease rows are HANDED OFF.

To test "update available" without publishing anything, use the local 0.9.0 / versionCode 23
build from 6.2. Rows 6.3–6.9 and 6.14–6.17 run on that build; 6.4 then installs the real 0.9.1.
Sign that build with the release key (as CI does) so 6.4 can install 0.9.1 over it. If it is
signed with the local Gradle debug key, 6.4 must instead end in "not signed by the Eclipse 2
developer", which is a valid run of 6.11.

| # | Steps | Expected | Result |
|---|---|---|---|
| 6.1 | Help → About → Check for updates (on 0.10.0 before it is published) | Installed 0.10.0, Latest 0.9.1, "You have the latest version" (older releases are never offered), release notes shown, "Last checked" time | |
| 6.2 | Uninstall, then install a local build of this branch with `versionName '0.9.0'` and `versionCode 23` in `app/build.gradle`; open the manager | "A new version is available: 0.9.1", notes visible before Download | |
| 6.3 | Download, watch progress, Cancel half-way, Retry | Progress in MB; cancel stops and deletes the partial file; retry restarts | |
| 6.4 | Download to the end | "Downloaded and verified"; Install opens the Android installer; nothing installs without confirmation | |
| 6.5 | First install with "Install unknown apps" off | Explanation dialog → Open settings → enable → back → Install works | |
| 6.6 | Airplane mode during download | Clear network error; Retry works after reconnecting; installed app untouched | |
| 6.7 | Airplane mode, open the update manager | Cached data with "Offline: showing data from …" | |
| 6.8 | Exceed the GitHub limit (≈60 checks/hour from one IP, e.g. a loop of `curl https://api.github.com/repos/somilkhan/Eclipse-2/releases`) then Check | Saved data + "GitHub limit reached … try again after …" | |
| 6.9 | Fill storage until < APK size + margin | "Not enough free storage"; nothing written | |
| 6.10 | Checksum mismatch: on a fork, publish a test prerelease whose `.sha256` is wrong (owner only) | "Checksum mismatch … deleted" | |
| 6.11 | Signature mismatch: test prerelease APK signed with another key | "Not signed by the Eclipse 2 developer … deleted" | |
| 6.12 | Downgrade: test release with a lower versionCode | "Not newer than the installed version … deleted" | |
| 6.13 | Prerelease: owner publishes a prerelease; toggle "Include pre-releases" off/on | Off: stable only; on: the prerelease is offered, marked pre-release | |
| 6.14 | Start-up prompt: lower version, open the app, tap Later, reopen | Prompt once; no prompt again for 3 days unless a newer release appears | |
| 6.15 | No installer (rare; e.g. a restricted profile) | "No app on this device can install APKs" + Releases page | |
| 6.16 | Releases page button | Opens https://github.com/somilkhan/Eclipse-2/releases | |
| 6.17 | Release notes with links and images | Only https links open; images aren't loaded; no HTML runs | |

## 7. Release checks (Phase 6, owner)

| # | Check | Result |
|---|---|---|
| 7.1 | Fresh install of the release APK | |
| 7.2 | Upgrade over 0.9.1 keeps all settings (incl. migrated keys) | |
| 7.3 | `apksigner verify --print-certs` matches the 0.9.1 signer | |
| 7.4 | Published `.sha256` matches the APK | |
| 7.5 | The update manager on 0.9.1 sees the new release and its changelog | |
