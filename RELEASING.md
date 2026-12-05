# Releasing Eclipse 2

Releases are built and published by GitHub Actions
([`.github/workflows/release.yml`](.github/workflows/release.yml)) when a version tag is pushed.
Nobody builds or uploads a release APK by hand.

| Tag | Result |
|---|---|
| `v0.10.0-beta.1` | Signed APK + SHA-256 asset; published as a normal GitHub release to make the upgrade visible to existing stable-channel users |
| `v0.8.4` | Signed APK, GitHub Release marked **Latest** |
| `v0.8.5-beta.1`, `v0.8.5-rc.1`, `v0.9.0-alpha.2` | Signed APK, GitHub Release marked **Pre-release** |

The debug workflow ([`main.yml`](.github/workflows/main.yml)) keeps running unit tests and building
a debug APK on pushes to `main` and `maintainer/**`, and on every pull request.
Debug APKs are signed with the same release key (from the secrets below), so a debug build installs
over a release build and back without uninstalling. Pull requests from forks get no secrets and
fall back to Gradle's debug key; those APKs need an uninstall before installing.

## One-time setup: signing key and secrets

The release workflow signs with a keystore stored in 4 repository secrets. If any secret is
missing, the workflow stops at its first step with an error listing the missing ones and publishes
nothing.

### 1. Create the keystore (once, on your own machine)

```sh
keytool -genkeypair -v \
  -keystore instaeclipse-release.jks \
  -storetype PKCS12 \
  -alias instaeclipse \
  -keyalg RSA -keysize 4096 \
  -validity 10000 \
  -dname "CN=Eclipse 2, O=somilkhan"
```

`keytool` ships with any JDK. It asks for a keystore password; with PKCS12 the key password is the
same as the keystore password.

**Back up `instaeclipse-release.jks` and its password somewhere safe and offline** (password
manager + encrypted backup). If the key is lost, future updates cannot be installed over existing
ones and every user has to uninstall and reinstall again. Never commit the keystore; `*.jks` /
`*.keystore` must stay out of git.

### 2. Add the 4 secrets

GitHub -> repository **Settings -> Secrets and variables -> Actions -> New repository secret**:

| Secret | Value |
|---|---|
| `RELEASE_KEYSTORE_BASE64` | The keystore file, base64-encoded on one line (see below) |
| `RELEASE_KEYSTORE_PASSWORD` | Keystore password |
| `RELEASE_KEY_ALIAS` | `instaeclipse` (the `-alias` used above) |
| `RELEASE_KEY_PASSWORD` | Key password (same as the keystore password for PKCS12) |

Encode the keystore:

```sh
# Linux
base64 -w0 instaeclipse-release.jks > keystore.b64
# macOS
base64 -i instaeclipse-release.jks -o keystore.b64
# Windows PowerShell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("instaeclipse-release.jks")) | Out-File -NoNewline keystore.b64
```

Paste the contents of `keystore.b64` as `RELEASE_KEYSTORE_BASE64`, then delete `keystore.b64`.

Or with the GitHub CLI:

```sh
gh secret set RELEASE_KEYSTORE_BASE64 --repo somilkhan/Eclipse-2 < keystore.b64
gh secret set RELEASE_KEYSTORE_PASSWORD --repo somilkhan/Eclipse-2
gh secret set RELEASE_KEY_ALIAS --repo somilkhan/Eclipse-2 --body instaeclipse
gh secret set RELEASE_KEY_PASSWORD --repo somilkhan/Eclipse-2
```

Also make sure **Settings -> Actions -> General -> Workflow permissions** allows the workflow token
to create releases (the workflow requests `contents: write`).

### 3. Enable automatic LSPosed repository publishing

After the normal GitHub Release is created, the same workflow mirrors the exact signed APK to
the LSPosed module repository
([`Xposed-Modules-Repo/io.github.somilkhan.instaeclipse2`]) using the tag
`versionCode-versionName` (for example, `24-0.9.1`). Stable and pre-release tags retain
their release type. The source release remains the canonical release.

Create a fine-grained personal access token with access only to
`Xposed-Modules-Repo/io.github.somilkhan.instaeclipse2`, granting **Contents: Read and write**
(and the default Metadata: Read). Add it to
**somilkhan/Eclipse-2 -> Settings -> Secrets and variables -> Actions** as:

| Secret | Value |
|---|---|
| `XPOSED_REPO_TOKEN` | The fine-grained token described above |

Do not paste the token into chat, source code, or a committed file. If the secret is absent, the
main GitHub release still publishes, but the workflow emits a warning and skips LSPosed sync.
If the LSPosed sync fails, fix the token/permissions and re-run the failed workflow job; the step
updates an existing same-version LSPosed release and replaces its APK asset safely.

## Signing key change: existing users must reinstall once

Releases from this repository are signed with the maintainer's new key, not the key used for the
original ReSo7200 builds. Android refuses to update an app signed with a different key, so anyone
coming from an original build (0.8.3 and earlier from ReSo7200/InstaEclipse) has to:

1. Back up settings: companion app -> Tools -> Backup settings (or in Instagram: Eclipse 2 menu ->
   Backup & restore).
2. Uninstall the old InstaEclipse (the original app).
3. Install the new APK, enable it again in LSPosed for Instagram (or re-patch with LSPatch), then
   force-stop and reopen Instagram.
4. Restore the backup.

This is needed only once. Put this note in the release notes of the first release signed with the
new key (0.8.4). Later releases update in place.

## Cutting a release

1. Make sure `main` is green in CI.
2. Bump the version in [`app/build.gradle`](app/build.gradle):
   - `versionName` = the tag without `v` (for a pre-release, either `0.8.5-beta.1` or the base
     `0.8.5` is accepted; the workflow fails if neither matches).
   - `versionCode` = previous + 1 (must always increase, including for betas).
3. If the tested Instagram build changed, update `TESTED_INSTAGRAM` in
   [`ExportBrand.java`](app/src/main/java/io/github/somilkhan/instaeclipse2/utils/core/ExportBrand.java) and the
   README Compatibility section.
4. Add a section to [`CHANGELOG.md`](CHANGELOG.md). The heading must be one of `## 0.8.4`,
   `## v0.8.4` or `## [0.8.4]` (text after the version, like ` - 2026-11-27`, is fine). For
   `v0.8.5-beta.1` the workflow uses `## 0.8.5-beta.1` if present, otherwise `## 0.8.5`. The section
   body becomes the release notes; the workflow fails if it is missing or empty. Check locally:

   ```sh
   .github/scripts/changelog-section.sh 0.8.4
   ```

5. Commit, then tag that commit and push the tag:

   ```sh
   git commit -am "Release 0.8.4"
   git push origin main
   git tag -a v0.8.4 -m "Eclipse 2 0.8.4"
   git push origin v0.8.4
   ```

6. Watch **Actions -> Release**. It checks the secrets, the tag/versionName match and the
   changelog, runs unit tests, builds `assembleRelease` signed with the secrets, verifies the
   signature with `apksigner`, and publishes `Eclipse2-v0.8.4.apk` (+ `.sha256`) as a GitHub
   Release.
7. For a stable release the workflow then sets `latest_version` in [`version.json`](version.json)
   on `main`, so legacy clients can discover it. Pre-releases leave it alone. The current updater
   reads GitHub Releases metadata; the `prerelease` flag—not the tag spelling—controls the channel
   filter. If a beta must be offered to stable-channel users as an upgrade bridge, deliberately
   publish it as a normal release and state its beta status prominently in the title and notes.
   If the version.json step fails (for example branch protection on `main`), update it by hand.

### If something fails

- Missing secrets / bad tag / version mismatch / no changelog section: nothing was published. Fix
  it, delete and re-push the tag:

  ```sh
  git tag -d v0.8.4 && git push origin :refs/tags/v0.8.4
  git tag -a v0.8.4 -m "Eclipse 2 0.8.4" && git push origin v0.8.4
  ```

- The release exists but is wrong: delete it on GitHub (Releases -> Delete) and re-push the tag as
  above. Never reuse a `versionCode` that users may already have installed.

## Building a signed APK locally (optional)

```sh
export IE_KEYSTORE_PATH=/path/to/instaeclipse-release.jks
export IE_KEYSTORE_PASSWORD=... IE_KEY_ALIAS=instaeclipse IE_KEY_PASSWORD=...
./gradlew assembleRelease
```

Without these variables `assembleRelease` produces an unsigned APK. Set `IE_REQUIRE_SIGNING=true`
to make Gradle fail instead.


### Update-channel contract (do not override manually)

- Stable tags (vX.Y.Z) are published with GitHub prerelease=false and marked latest. This is the normal path for the next public update; existing stable-channel installs discover it automatically through the in-app Releases API check.
- Test tags (vX.Y.Z-beta.N, -rc.N, -alpha.N) are published with prerelease=true. They appear only when the user enables Include pre-releases.
- Never change a beta release to prerelease=false just to force update discovery. That flag is the channel contract. If a beta must be delivered as a migration bridge, make that an explicit one-off release decision and verify version ordering and user-facing notes first.
- The companion checks when foregrounded, uses a six-hour ETag cache, and shows one prompt per version within the three-day reminder window. A newer version bypasses the reminder. Users can always run Help → About → Check for updates manually.
- The release workflow derives the channel from the tag suffix. Do not manually edit GitHub's pre-release flag after publishing; publish a correctly tagged follow-up instead.
