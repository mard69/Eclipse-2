# Device test scripts (final device pass)

Phases 0–5 were verified offline (unit tests, Robolectric and hook checks against exact Instagram APKs). A limited owner device report was received on 2026-12-05: Help → About shows the updater button and opens Update Manager. This does not verify Instagram hooks or the download/install path. Record every remaining device result below with PASS / FAIL plus screenshot, log or screen recording.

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

### Existing device evidence (2026-12-05)

| Check | Result | Evidence / boundary |
|---|---|---|
| Help → About → Check for updates button visible in About card | PASS | Owner screenshot on POCO X8 Pro Max / Android 16 |
| Button opens Update Manager | PASS | Owner screenshot shows installed `0.10.0`, latest `0.10.0-beta.1`, status, channel toggle, Check now/Releases and changelog |
| Changelog renders in the screen | PASS | Visible in owner screenshot; this does not yet verify every Markdown construct or link behavior |
| Download progress, cancel/retry, checksum, package/version/signer verification | NOT RUN | No device evidence supplied |
| Android install permission and confirmation flow | NOT RUN | No device evidence supplied |
| Instagram API 102 hooks / in-Instagram menus | NOT RUN | Separate from companion updater UI test |


Already observed in an earlier JVM integration test against the live API (not a physical-device test):
`GET /releases` → 200 with ETag, revalidation → 304; stable `0.9.1` parsed; the
`.sha256` asset parsed; the real APK download redirected to
`release-assets.githubusercontent.com` (allowed host), 17,306,500 bytes,
SHA-256 `89647c4c…14d5f8` = published checksum. Level: RUNTIME-OBSERVED (JVM, real GitHub).
A beta-tagged release currently exists but is published with GitHub `prerelease=false` to make it visible to the stable channel. The Include pre-releases toggle follows that metadata flag, not the tag suffix. A true GitHub prerelease must still be tested separately.

To test "update available" without publishing anything, use the local 0.9.0 / versionCode 23
build from 6.2. Rows 6.3–6.9 and 6.14–6.17 run on that build; 6.4 then installs the real 0.9.1.
Sign that build with the release key (as CI does) so 6.4 can install 0.9.1 over it. If it is
signed with the local Gradle debug key, 6.4 must instead end in "not signed by the Eclipse 2
developer", which is a valid run of 6.11.

| # | Steps | Expected | Result |
|---|---|---|---|
| 6.1 | Help → About → Check for updates (on the published 0.10.0 build) | Installed 0.10.0, Latest 0.10.0-beta.1; because the beta tag is published with `prerelease=false`, the updater treats it as an ordinary release; status reflects version comparison | PASS — owner screenshot, 2026-12-05 |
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
