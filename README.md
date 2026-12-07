<div align="center">
  <img src="docs/images/hero.png" alt="Eclipse 2 on a phone, showing the Home and Features screens in light and dark themes" width="100%" />

  <p>
    <a href="https://github.com/somilkhan/Eclipse-2/releases/latest"><img alt="GitHub Release" src="https://img.shields.io/github/v/release/somilkhan/Eclipse-2?style=for-the-badge&logo=github&color=1a1a2e&labelColor=0d0d0d"/></a>
    <a href="https://github.com/somilkhan/Eclipse-2/stargazers"><img alt="Stars" src="https://img.shields.io/github/stars/somilkhan/Eclipse-2?style=for-the-badge&logo=github&color=1a1a2e&labelColor=0d0d0d"/></a>
    <a href="https://github.com/somilkhan/Eclipse-2/releases/latest"><img alt="Downloads" src="https://img.shields.io/github/downloads/somilkhan/Eclipse-2/total?style=for-the-badge&logo=github&color=1a1a2e&labelColor=0d0d0d"/></a>
    <a href="LICENSE"><img alt="License: GPL-3.0" src="https://img.shields.io/badge/License-GPL--3.0-5856D6?style=for-the-badge&labelColor=0d0d0d"/></a>
    <a href="https://t.me/Eclipse2discussion"><img alt="Telegram" src="https://img.shields.io/badge/Telegram-Community-26A5E4?style=for-the-badge&logo=telegram&labelColor=0d0d0d"/></a>
  </p>

  <p>
    <a href="#screenshots">Screenshots</a> •
    <a href="#features">Features</a> •
    <a href="#compatibility">Compatibility</a> •
    <a href="#installation">Installation</a> •
    <a href="#using-it">Using it</a> •
    <a href="#faq">FAQ</a> •
    <a href="#license">License</a>
  </p>
</div>

---

Eclipse 2 is an Xposed module for Instagram on Android 9 and newer, built on the modern libxposed API 102. It adds privacy switches, media downloads, feed cleanup and theming, all controlled from a menu inside Instagram, and it comes with a companion app for status, logs and settings backup. It runs on rooted phones through Vector or LSPosed, and on unrooted phones through LSPatch.

**[Download the latest APK](https://github.com/somilkhan/Eclipse-2/releases/latest)**. If Eclipse 2 is useful to you, a star on this repo helps other people find it.

> **Eclipse 2 was called InstaEclipse 2 until version 0.8.4.** It continues [InstaEclipse](https://github.com/Xposed-Modules-Repo/ps.reso.instaeclipse) by [ReSo7200](https://github.com/ReSo7200) and keeps its full history. See [MAINTAINERS.md](MAINTAINERS.md) and [NOTICE](NOTICE).
>
> **Coming from the original InstaEclipse?** Eclipse 2 has its own package name (`io.github.somilkhan.instaeclipse2`), so it installs next to the original. Settings do not carry over: back them up in the old app, restore them here, enable the new module in LSPosed, and re-patch Instagram if you use LSPatch.

## What's new in 0.10.0

- **libxposed API 102.** The module has moved off the legacy Xposed API. Use a compatible Vector, LSPosed or LSPatch build (see [Installation](#installation)).
- **Redesigned Eclipse menu.** Full-page layout, search, List/Grid views, section descriptions and counts, and pinned Backup, About and Advanced actions.
- **More Instagram controls.** New privacy, messaging, feed, profile and gesture options; new switches are off by default.
- **Theme library.** Eight named themes—Porcelain, Ocean, Midnight, Pastel, Forest, Earth, Amber and Slate—with light and dark palettes.
- **Safer hook handling.** Per-feature isolation, diagnostics, startup lookup caching and crash-aware pause/safe-mode behavior.
- **Built-in update manager.** Open Help → About → Check for updates to review release notes, choose the release channel, download with progress/cancel, and verify the APK before Android's confirmation screen.
- **Community and accessibility.** GitHub and Telegram links in Help, plus larger touch targets and improved TalkBack support.

**Validation status:** the companion app's Help → About updater entry and Update Manager screen have been confirmed on a POCO device. Instagram-side hooks and the updater's complete download/install path are not yet marked device-tested. See [Compatibility](#compatibility) and the [device test checklist](docs/testing/DEVICE_TEST_SCRIPTS.md).

Full details are in the [changelog](CHANGELOG.md).

## Screenshots

<table>
  <tr>
    <td align="center"><img src="docs/images/home-light.png" width="230" alt="Home screen, light theme"/><br/><sub><b>Home</b></sub></td>
    <td align="center"><img src="docs/images/home-dark.png" width="230" alt="Home screen, dark theme"/><br/><sub><b>Home, dark</b></sub></td>
    <td align="center"><img src="docs/images/features-light.png" width="230" alt="Features screen, light theme"/><br/><sub><b>Features</b></sub></td>
    <td align="center"><img src="docs/images/features-dark.png" width="230" alt="Features screen, dark theme"/><br/><sub><b>Features, dark</b></sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/images/theme-light.png" width="230" alt="Theme customizer, light theme"/><br/><sub><b>Themes</b></sub></td>
    <td align="center"><img src="docs/images/theme-dark.png" width="230" alt="Theme customizer, dark theme"/><br/><sub><b>Themes, dark</b></sub></td>
    <td align="center"><img src="docs/images/logs-dark.png" width="230" alt="Logs screen, dark theme"/><br/><sub><b>Logs</b></sub></td>
    <td align="center"><img src="docs/images/help-light.png" width="230" alt="Help screen, light theme"/><br/><sub><b>Help</b></sub></td>
  </tr>
</table>

<sub>These images come from the app's own screenshot tests, not from a phone. They use sample data, and the glass blur on a real device is stronger than what the test renderer draws.</sub>

> Eclipse 2 is an independent, educational project. Meta and Instagram have nothing to do with it, and it contains no Instagram code or artwork. See the [Disclaimer](DISCLAIMER.md).

---

## How it works

Long press the Explore (search) tab inside Instagram and the Eclipse 2 menu slides up. Flip the switches you want, and most apply right away. The companion app shows whether the module is running, shows its logs, backs up your settings, edits themes and answers common questions.

Eclipse 2 uses [DexKit](https://github.com/LuckyPray/DexKit) to find what it needs inside Instagram each time Instagram updates, instead of relying on class names that change with every build. Most features keep working after an Instagram update without a new module release.

---

## Features

Everything here is a switch in the menu. Tap a section to open it.

<details>
<summary><b>👻 Ghost Mode</b>: browse without leaving footprints</summary>

<br/>

| Feature | What it does |
|---|---|
| Hide DM seen | Read messages without sending a read receipt |
| Read receipts for specific chats | Keep Hide DM seen on for everyone, but still send "Seen" in the chats you pick (set it from the chat's Eclipse 2 menu) |
| Hide typing indicator | Type without the other person seeing the dots |
| Hide story views | Watch stories without appearing in the viewer list |
| Mark a story as seen | Send the view for one story on purpose, from the story menu |
| Hide live presence | Join lives without being counted |
| Bypass screenshot detection | Screenshot disappearing media without the other person being told |
| Allow screenshots in DMs | Take screenshots where Instagram blocks them |
| Hide view once opened | Open view once media without marking it as opened |
| Unlock view once and view twice | Replay view once media instead of it disappearing |
| Spoof last seen | Freeze your "active" status |
| Airplane mode | Appear offline: Instagram stops its live connection while you browse |
| Ghost icon | Turn Ghost Mode on and off from an icon next to your inbox |

</details>

<details>
<summary><b>💬 Messages</b>: keep what matters in your chats</summary>

<br/>

| Feature | What it does |
|---|---|
| Keep disappearing messages | Stop ephemeral messages from deleting themselves |
| Log unsent messages | When someone unsends a message, keep a private copy, grouped per chat and named after it |
| Edit history | See every earlier version of a message that was edited |
| Chat export | Export a chat to a readable HTML page with replies, reactions, edit history and optional media |
| Jump to first message | Scroll a chat all the way back to its first message |
| Voice message downloads | Save voice messages, named by sender |
| Download view-once photos &amp; videos | Long-press a view-once message in a DM to save its photo or video |
| Auto-save view-once on open | Opening a view-once photo/video saves it automatically (full media first, in-app frame capture as a fallback) and converts it into a permanent photo in the chat |
| Translate messages | Send a message to your translator app from its long press menu (under More) |
| Unsend multiple messages | Long press one of your messages, then More, Unsend multiple: check your messages right in the chat and unsend them all at once |
| Hide specific chats | Hide chats from your inbox and manage them later |
| Hide the Notes tray | Remove Notes from the top of your inbox |
| Hide Blend in chats | Remove the Blend button from the chat header |
| Hide "Create group" | Remove it from the share sheet |
| Hide "Hidden requests" | Remove the hidden requests row from message requests |
| Hide call buttons | Remove the audio and video call buttons from the chat header |
| No swipe to disappearing messages | Stop a swipe up from turning on vanish mode |
| Mark as read when you reply | With Ghost seen on, a chat is marked read only once you reply |

All chat tools live in one Eclipse 2 button in the chat header, next to the back arrow.

</details>

<details>
<summary><b>📖 Stories</b>: see everything a story holds</summary>

<br/>

| Feature | What it does |
|---|---|
| Story Info | Exact posted, expiry and edit times, music, location, hashtags, reshared from, original post or reel, posting app, alt text, size, countdowns, questions, Add Yours (exact joined count and top people), paid partnership and collaborators. Tap any line to copy it |
| Music links | Open the song in Spotify, YouTube Music or Apple Music, from Story Info, or from Media info on posts and reels |
| Poll, slider and quiz results | Results drawn as bars, your own answer marked, and the correct quiz answer in green |
| Copy story links | Copy the links from link stickers, or pick from a list when there are several |
| View story mentions | See every @mention at once. Tap to copy, hold to open the profile |
| Search your story viewers | A search box over your viewer list |
| Disable story auto swipe | Stories stop advancing on their own |
| Download a whole highlight | From the highlight's long press menu |
| Hide the Follow button | Remove Follow from story headers |
| Loop stories | Replay the current story instead of moving on |
| Filter the story tray | Hide tray items by story type, or by verified or unverified accounts |
| Story ring size | Make the story tray rings 40% to 160% of normal |

</details>

<details>
<summary><b>🎬 Reels</b>: watch on your terms</summary>

<br/>

| Feature | What it does |
|---|---|
| Force Reels quality | Pick a fixed quality (Auto, 360p to 1080p, or Max) |
| Playback speed | 0.5x to 3x for reels, stories and feed videos |
| Hold for slow motion | Hold the left side of a reel for 0.5x, the right side for 2x |
| Always show the seek bar | Scrub through any reel |
| Reels auto scroll | Move to the next reel when one ends |
| Lock Reels scrolling | Stop accidental swipes |
| Disable repost | Keep the repost button from reposting |
| Hide the Follow button | Remove Follow from reels |
| Resume reels | Pick up a reel where you left it |

</details>

<details>
<summary><b>📥 Downloads and media</b>: save and share anything</summary>

<br/>

| Feature | What it does |
|---|---|
| Download posts, reels and stories | Single photos, full carousels, reels, and stories (your own included, with music) |
| Download profile pictures | Long press a profile picture to see the full-size original, square, and save it |
| Audio only | Save only the audio of a video or reel as .m4a, including a post's music |
| Copy media link | Copy the direct link for a post, reel or a single carousel slide |
| Copy image | Copy a photo straight to the clipboard |
| Media info | Resolution, file size, the song with streaming links, and an option to open the file in another app |
| Download with Eclipse 2 | Share a post or reel link from any app to download it |
| Story cache | Keep stories you watched for 24 hours, so you can save ones that expired |
| Save Instants | Long press an Instant to save it |
| Upload Instant from gallery | Send a picture from your gallery as an Instant |
| Max upload quality | Always upload at the highest quality |
| Download folder | Choose the folder, sort into a folder per account, and add the date to file names |

</details>

<details>
<summary><b>✨ Feed</b>: see the people you actually follow</summary>

<br/>

| Feature | What it does |
|---|---|
| Following only feed | Show only posts from accounts you follow |
| Hide suggestions | Remove suggested posts, reels and accounts |
| Hide Threads suggestions | Drop the Threads promos |
| Hide posts you already liked | Skip what you have seen |
| Hide community notes | Remove notes added under posts and reels |
| Hide Instagram Plus upsells | No more Plus prompts |
| Hide the story tray | Keep the feed, lose the story row |
| Disable Discover People | Remove the "people you may know" row |
| Always show full captions | No more "... more" |
| Exact dates | "17 Oct 2026 07:36" instead of "2h ago", in the date format you pick (presets or your own pattern) |
| High resolution images | Load the sharpest version of every photo |
| Photo zoom | Long press a photo to zoom in |
| Disable video autoplay | Videos wait for a tap |
| Hide post buttons | Hide share, save or repost, and the like count, on feed posts |
| Custom like animation | Pick the double tap like animation, or a random one |

</details>

<details>
<summary><b>❤️ Likes, comments and profiles</b></summary>

<br/>

| Feature | What it does |
|---|---|
| Disable double tap to like | No accidental likes, in posts, comments and DMs |
| Undo a like | A few seconds to take a like back |
| Comment search | Search a post's comments, load them all, and export them |
| Copy comments and captions | Copy any comment, or a caption with or without hashtags |
| Translate | Translate captions, comments and chat messages with your own translator app |
| Save comment GIFs and images | Download the media in comments |
| Confirm follow and unfollow | Ask before following, unfollowing or cancelling a follow request, so a stray tap does nothing |
| Export followers and following | Save the whole list as CSV |
| Followers history | See who unfollowed you and who followed you since your last check |
| Saved on your profile | A Saved button right on your profile |
| Lock Saved collections | Put a passcode on a collection |
| Hide the Threads button | Remove it from profiles |
| Hide highlights | Remove the highlights row from profiles |

</details>

<details>
<summary><b>🧭 Navigation</b>: arrange Instagram's tabs</summary>

<br/>

| Feature | What it does |
|---|---|
| Hide tabs | Hide Home, Reels, Create, Messages, Activity or Profile |
| Tab order | Put the bottom tabs in any order |
| Startup tab | Choose which tab Instagram opens on |
| Disable swipe to camera | Stop the camera from opening on a swipe |
| Remove space under the tab bar | Drop the empty gap below the bottom tabs |

</details>

<details>
<summary><b>🔒 Privacy and security</b></summary>

<br/>

| Feature | What it does |
|---|---|
| Lock the whole app | Passcode or fingerprint to open Instagram |
| Lock DMs | Lock only the inbox, and optionally lock it again every time you leave |
| Block ads and analytics | Drop sponsored posts and tracking calls |
| Disable tracking links | Strip only the tracking parts from links you share |
| Open links externally | Use your own browser instead of Instagram's |
| Custom share domain | Share links with a different domain |
| Remove Meta AI | Take Meta AI out of search, chats and reels |
| Hide onboarding prompts | Skip the nag screens |
| Location spoofing | Pick any place on a map; Instagram sees that location everywhere |

</details>

<details>
<summary><b>🎨 Appearance</b>: make it yours</summary>

<br/>

| Feature | What it does |
|---|---|
| Custom theme | Presets or your own colors for every part of the app, applied live |
| Light and dark themes | Every theme has both versions and follows your phone |
| Themed menus | Eclipse 2's own menus, toggles and dialogs use your theme's accent color |
| Custom font | Use any .ttf or .otf across the app |
| Custom emoji | Swap in another emoji font |

</details>

<details>
<summary><b>🧘 Distraction Free</b>: quiet the parts that pull you in</summary>

<br/>

| Feature | What it does |
|---|---|
| Turn off sections | Stories, Feed, Reels (or all Reels except in DMs), Explore and Comments, one by one |
| Extreme mode | Lock those choices in until you reinstall |
| Focus Lock | Extreme mode with an end time, from 1 minute to 3 months |

</details>

<details>
<summary><b>🛠️ Tools and developer options</b></summary>

<br/>

| Feature | What it does |
|---|---|
| Developer Options | Instagram's hidden internal panel, with config import, export and a known good default |
| Unlimited accounts | Add more accounts than Instagram allows |
| Notification fix | Repair notifications that stopped arriving |
| Auto clear cache | Clear Instagram's media cache once it gets too big |
| Backup and restore | All settings to a file and back |
| Feature toasts | See which features loaded when Instagram starts |
| Crash reports | When Instagram crashes, save a report with the error and recent logs to a folder you pick |
| External downloader | Send a post or reel link to your downloader app from the post menu |

</details>

<details>
<summary><b>📱 Companion app</b></summary>

<br/>

| Feature | What it does |
|---|---|
| Home dashboard | Module status, Instagram version, launch and restart buttons, and your pinned shortcuts |
| Feature search | Find any switch by name, in the app and in the menu inside Instagram |
| Update manager | Release notes, download progress, and checksum and signature checks before Android's own install prompt |
| Community | Star the project on GitHub or join the Telegram group from the Help screen |
| Live logs | Hook status from Instagram and the app, no adb needed |
| Clone apps | Trust clones such as Instafel or InstaAlpha so they get settings sync and downloads |
| Help | Frequently asked questions, setup links for LSPosed and LSPatch, and the community |
| 18 languages | English, Arabic, Azerbaijani, Chinese (Simplified and Traditional), French, German, Greek, Hebrew, Indonesian, Italian, Polish, Portuguese, Russian, Spanish, Swedish, Turkish and Vietnamese |

</details>

---

## Compatibility

| | |
|---|---|
| **Release target** | Instagram `457.0.0.55.73` (stable), hooks checked offline, not device-tested yet |
| **Also checked offline** | Instagram `458.0.0.0.67` (alpha), not device-tested yet |
| **Device-tested** | Companion app only: Help → About updater entry and Update Manager screen. Instagram hooks are not device-tested yet. |
| **Also works in** | Instafel and InstaAlpha, including their clone apps |
| **Get a checked version** | [457.0.0.55.73 (stable)](https://www.apkmirror.com/apk/instagram/instagram-instagram/instagram-457-0-0-55-73-release/) or [458.0.0.0.67 (alpha)](https://www.apkmirror.com/apk/instagram/instagram-instagram/instagram-458-0-0-0-67-release/) on APKMirror |
| **Survives updates** | Yes, DexKit finds what it needs at runtime |
| **Android** | 9 and newer |
| **Framework** | libxposed API 102: [Vector](https://github.com/JingMatrix/Vector/releases/latest) 2.2 or newer, official LSPosed 2.1 or newer, or [LSPatch](https://github.com/JingMatrix/LSPatch/releases/latest) 1.0 or newer. Old LSPosed 1.x builds can't load it |

"Checked offline" means every hook lookup was run against that exact APK with the [hook checker](tools/hook-verify/README.md); it does not mean someone used the feature on a phone. The full list of builds, results and known failures is in [docs/COMPATIBILITY_MATRIX.md](docs/COMPATIBILITY_MATRIX.md). The Home screen shows where your installed Instagram stands.

A big Instagram update can still knock a feature out until it is patched. The menu inside Instagram shows how many features are active (for example "62/62 active"); tap it to see which ones could not attach. If something breaks right after an update, check the [Telegram group](https://t.me/Eclipse2discussion) first.

---

## Installation

> Get a checked Instagram build from APKMirror rather than the Play Store: [457.0.0.55.73 (stable)](https://www.apkmirror.com/apk/instagram/instagram-instagram/instagram-457-0-0-55-73-release/) or, if you are on the alpha channel, [458.0.0.0.67](https://www.apkmirror.com/apk/instagram/instagram-instagram/instagram-458-0-0-0-67-release/). The Play build is not always fully supported.

Download the latest Eclipse 2 APK from [**Releases**](https://github.com/somilkhan/Eclipse-2/releases/latest), then follow the path for your phone.

### Rooted, with LSPosed

> Needs a framework with libxposed API 102: [Vector](https://github.com/JingMatrix/Vector/releases/latest) 2.2 or newer (JingMatrix's LSPosed, renamed), or official LSPosed 2.1 or newer.

1. **Install Eclipse 2** from the APK you downloaded.
2. **Enable the module.** In the Vector or LSPosed manager, open Modules, enable Eclipse 2 and tick Instagram.
3. **Restart Instagram.** Force stop it and open it again.
4. **Open the menu.** Long press the Explore (search) tab.

> [!CAUTION]
> Using Hide My Applist? Do not hide Eclipse 2 from Instagram. Instagram needs to see it, or the menu text goes missing and features stop working.

### No root, with LSPatch

> Needs [JingMatrix's LSPatch](https://github.com/JingMatrix/LSPatch/releases/latest) 1.0 or newer, which loads API 102 modules. Instagram patched with an older LSPatch has to be patched again.

1. **Install Eclipse 2** from the APK.
2. **Install LSPatch** (the JingMatrix fork).
3. **Patch Instagram.** In LSPatch, start a new patch, pick the Instagram APK or the installed app, and choose **Manager** mode so you can turn modules on and off without patching again (Embedded mode works too, but you re-patch to change modules).
4. **Install the patched APK** and log in.
5. **Enable the module.** In LSPatch, open Manage, pick Instagram, open Modules and enable Eclipse 2.
6. **Open the menu.** Long press the Explore (search) tab.

There is also a [step by step guide](https://t.me/Eclipse2discussion) in the community.

---

## Updates

Open the companion app and go to **Help → About → Check for updates**. The app checks automatically whenever you open it or return to it. It refreshes release metadata at most once every 6 hours (using GitHub's ETag cache), and prompts when a newer release is found.

- You see your version, the latest version and the full release notes before you download anything.
- The channel switch follows the GitHub release's pre-release flag. The `v0.10.0-beta.1` build is intentionally published as a normal release so existing stable-channel users can discover the upgrade; its beta tag still identifies its testing status.
- The download comes only from this repository's GitHub Releases. Before you can install it, the app checks its SHA-256 against the published checksum, then checks that it is Eclipse 2, newer than what you have, and signed with the same key. If any check fails, the file is deleted.
- Android shows its own install screen, and nothing installs without your tap. The first time, Android asks you to allow "install unknown apps" for Eclipse 2, and the app explains why.
- Tap **Later** and the prompt stays away for 3 days, unless a newer release comes out.
- The **Releases page** button is always there as a manual fallback.

## Using it

- **Open the menu:** long press the Explore (search) tab inside Instagram.
- **Search the menu:** type in the search box at the top to jump straight to a setting.
- **Find things:** sections are grouped into Appearance, Privacy, Media, Social and Tools. Each shows how many of its switches are on.
- **Chat tools:** open any chat and tap the Eclipse 2 button next to the back arrow.
- **Story tools:** open a story and tap its ⋯ menu for Story Info, links, mentions and results.
- **Back:** the phone's back button steps back one page at a time.

Updates and tips:

- 📢 Announcements: [Telegram group](https://t.me/Eclipse2discussion)
- 💬 Questions and help: [Telegram group](https://t.me/Eclipse2discussion)

---

## FAQ

**A feature is not doing anything.**
Disable and enable the module again in Vector, LSPosed or LSPatch, then force stop and reopen Instagram. Features → Run patch diagnostics shows which features attached inside Instagram.

**The module does not show up, or shows as unsupported.**
Eclipse 2 0.10.0 needs libxposed API 102. Update to Vector 2.2+, LSPosed 2.1+ or LSPatch 1.0+, and re-patch Instagram if you use LSPatch.

**The text in the Eclipse 2 menus is missing.**
Turn off Hide My Applist (HMA) for Instagram. Eclipse 2 reads its text from its own app, and HMA hides it.

**Some features will not work even when they are on.**
Instagram's own config can block them. Open Developer Options and choose Restore Default Config. The same config is also on [Telegram](https://t.me/Eclipse2discussion).

**Developer Options labels show up as numbers.**
That happens on Instagram's Stable build. A Beta or Alpha build from APKMirror shows the names; [458.0.0.0.67](https://www.apkmirror.com/apk/instagram/instagram-instagram/instagram-458-0-0-0-67-release/) is the alpha this release was checked on.

**I turned on Distraction Free but the content is still there.**
Force stop Instagram and clear its cache, then open it again.

**It does not work on the Play Store version.**
Install a checked build from APKMirror instead: [457.0.0.55.73](https://www.apkmirror.com/apk/instagram/instagram-instagram/instagram-457-0-0-55-73-release/) (stable) or [458.0.0.0.67](https://www.apkmirror.com/apk/instagram/instagram-instagram/instagram-458-0-0-0-67-release/) (alpha).

**Still stuck?**
Ask in the [Telegram group](https://t.me/Eclipse2discussion). Someone will help.

---

## Contributors

<div align="center">

### Original author

<a href="https://github.com/ReSo7200">
  <img src="https://github.com/ReSo7200.png" width="80" alt="ReSo7200" style="border-radius:50%"/><br/>
  <b>ReSo7200</b>
</a>

<sub>Created InstaEclipse and led it through 0.8.x.</sub>

<br/><br/>

### Maintainer

<a href="https://github.com/somilkhan">
  <img src="https://github.com/somilkhan.png" width="80" alt="somilkhan" style="border-radius:50%"/><br/>
  <b>somilkhan</b>
</a>

<sub>Maintains this continuation.</sub>

<br/><br/>

### Everyone who has pitched in

<a href="https://github.com/somilkhan/Eclipse-2/graphs/contributors">
  <img src="https://contrib.rocks/image?repo=somilkhan/Eclipse-2" alt="Contributors"/>
</a>

<sub>Made with <a href="https://contrib.rocks">contrib.rocks</a></sub>

<br/>

**Thank you** to [b4lol](https://github.com/b4lol) for the extras, security and performance work in this release, to [izadiegizabal](https://github.com/izadiegizabal) for own story downloads, and to everyone who translated the app into their language.

</div>

---

## Built with

- [libxposed API](https://github.com/libxposed/api), the modern module API (102)
- [JingMatrix/Vector](https://github.com/JingMatrix/Vector), formerly JingMatrix's LSPosed, the framework it runs on
- [JingMatrix/LSPatch](https://github.com/JingMatrix/LSPatch), for phones without root
- [LuckyPray/DexKit](https://github.com/LuckyPray/DexKit), which finds Instagram's code at runtime

---

## Contributing

Pull requests, bug reports, ideas and translations are all welcome.

- Found a bug? [Open a bug report](https://github.com/somilkhan/Eclipse-2/issues/new/choose)
- Have an idea? [Request a feature](https://github.com/somilkhan/Eclipse-2/issues/new/choose)
- Want to build something? Fork the repo and open a pull request. Start with [CONTRIBUTING.md](CONTRIBUTING.md).
- Maintainers: see [MAINTAINERS.md](MAINTAINERS.md) and [RELEASING.md](RELEASING.md).

### Building and checks

```sh
./gradlew :app:testDebugUnitTest :app:assembleDebug   # unit tests + debug APK (JDK 17, Android SDK)
python3 tools/registry/generate.py --check --strict    # feature registry (docs/features)
python3 tools/parity/build_matrix.py --check           # feature parity matrix (docs/parity)
python3 tools/menu/gen_menu_index.py --check           # in-Instagram menu search index
```

CI runs all of these on every pull request, then scans the APK for legacy Xposed references and checks 16 KB native-library alignment.

| Document | What it covers |
|---|---|
| [docs/COMPATIBILITY_MATRIX.md](docs/COMPATIBILITY_MATRIX.md) | Instagram builds and hook-check results |
| [docs/LIBXPOSED_API_102_MIGRATION.md](docs/LIBXPOSED_API_102_MIGRATION.md) | The API 102 migration and its gates |
| [docs/features/REGISTRY_REPORT.md](docs/features/REGISTRY_REPORT.md) | Every feature, its preference keys, hooks and tests |
| [docs/parity/MYINSTA_PARITY.md](docs/parity/MYINSTA_PARITY.md) | Feature parity decisions |
| [docs/qa/COMPANION_QA.md](docs/qa/COMPANION_QA.md) | Companion app QA and accessibility |
| [docs/testing/DEVICE_TEST_SCRIPTS.md](docs/testing/DEVICE_TEST_SCRIPTS.md) | Step-by-step device tests |

---

## License

Eclipse 2 is free software under the [GNU General Public License v3.0](LICENSE). You can use, study, change and share it, and anyone you share it with gets the same rights. If you distribute a modified build, you must publish its source under the GPL as well.

The project reuses GPL-3.0 code from HushGram, so the whole work, APK included, has to be GPL-3.0. The original InstaEclipse code by ReSo7200 was Apache-2.0, which the GPL allows. Its notices and license text are kept in [LICENSES/Apache-2.0.txt](LICENSES/Apache-2.0.txt), and [NOTICE](NOTICE) lists every third-party component and its license.

---

<div align="center">
  <sub>Made by the Eclipse 2 community.</sub><br/>
  <sub>Not affiliated with Meta or Instagram. Released under <a href="LICENSE">GPL-3.0</a>. See the <a href="DISCLAIMER.md">Disclaimer</a>.</sub>
</div>
