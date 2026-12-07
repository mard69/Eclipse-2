# Integrated non-root Instagram patcher

Eclipse 2 can use the pinned JingMatrix LSPatch v1.2 (build 487) engine to create an Integrated Mode Instagram APK with Eclipse 2 embedded. Root and the LSPatch Manager are not required. The engine artifact is fetched at build time and SHA-256 checked; attribution and license details are in [`THIRD_PARTY_NOTICES.md`](../THIRD_PARTY_NOTICES.md).

## Sources and outputs

Choose the installed Instagram app or a complete `.apk`, `.apkm`, `.apks`, or `.xapk` source. Installed-app mode stages the base APK and all split APKs reported by Android's PackageManager. Archive mode extracts APK entries to a private, bounded cache workspace and requires exactly one base candidate. Android's public archive parser may return null or omit signer metadata for an individual split; an unparseable split from a user-supplied archive is rejected, while installed-app mode can use PackageManager's installed source set. The app checks package, version, and signer fields that Android does return, but cannot prove every split's identity from the standalone archive API.

A single patched APK exports as `.apk`. A multi-APK output exports as a ZIP containing the complete set and needs a compatible split-APK installer. Eclipse 2's Install action submits the complete output set through Android PackageInstaller and Android may ask for confirmation. PackageInstaller is the final authority on package/version/signing consistency; a successful patch or export alone does not prove the set is installable. Eclipse 2 does not silently uninstall Instagram or overwrite user files.

## Signing and compatibility

LSPatch signs the patched package with its own signing key; signature bypass remains disabled. Eclipse 2 selects the bundled signing keystore format to match Android's default keystore type. The result is not signed like the official Meta Instagram app and generally cannot update over that installation. Installing may require the user to uninstall the official app manually first. That can remove local app data; back up anything important and do not proceed unless you accept that risk. Android's unknown-app installation permission may also need to be granted to Eclipse 2.

The patcher requires Android 9/API 28 or newer. Archive parser and installer behavior can vary by Android release and device vendor. No compatibility guarantee is made for every Instagram release or split-bundle vendor format. A successful build or unit test is not proof that the LSPatch engine loaded, generated a usable APK, or installed successfully on a device.

## Common recovery

- **Archive rejected or no base APK:** use the complete bundle, not an individual configuration split. If a valid split still cannot be inspected, use the installed-app source.
- **Different version or signer:** obtain all APKs from the same Instagram release/source; do not combine splits from separate downloads.
- **Insufficient cache space or damaged archive:** free app-storage space, reselect the original source, and retry. Temporary patch files are stored in Eclipse 2's private cache.
- **`Failed to register signer` / `Wrong version of key store`:** install a build containing the format-aware keystore fix, then retry. If the nested error still appears, capture the full technical log and report the Eclipse 2 version, Android/HyperOS build, and device model; do not enable signature bypass as a workaround.
- **Install blocked:** grant Eclipse 2 permission to install unknown apps in Android settings, then retry. Read Android's installer message; do not accept any prompt whose package identity is unexpected.
- **Update/signature conflict:** the patched package is re-signed. Do not remove the official app unless you have independently backed up data and intentionally accept possible local-data loss.

## POCO device checklist

Use a secondary/test device or proceed only after backing up important data. Do not uninstall the official Instagram as part of the first test.

1. Record the POCO model, Android/HyperOS version and build, Eclipse 2 version/commit, and Instagram version. Confirm Instagram opens normally before testing.
2. Open Eclipse 2 → **Help** → **Non-root patcher**. Choose **Use installed Instagram**. Expected: the installed base and splits are staged, Instagram package metadata is verified, and the screen says it is ready to patch.
3. Tap **Patch with Eclipse 2** once and keep Eclipse 2 open. Expected: progress/log text appears; the action is disabled while work runs; success appears only after output validation completes.
4. On success, export the output first. For a single APK, confirm the saved document ends in `.apk`; for split output, confirm it is a ZIP containing the complete APK set. Do not install the exported copy yet.
5. If you choose **Install patched Instagram**, review any unknown-app permission request and Android's installer confirmation. Stop at any unexpected package, version, or signature warning. The patched APK may not update over official Instagram; do not uninstall without an independent backup and explicit acceptance of possible data loss.
6. If installation is intentionally attempted on a test device, record the full installer result. Launch Instagram only if Android reports installation success. Then check sign-in, basic launch, and Eclipse 2 module behavior. Roll back using your planned backup/reinstall procedure if any check fails.
7. Repeat on the file-picker path only with a trusted, complete same-version Instagram bundle. If a split cannot be verified, record the exact filename and error; use installed-app mode rather than bypassing validation.
8. Share the device/build details, source mode, Instagram version, exact failure text, and relevant `Eclipse2Patcher` log lines with the maintainer. Redact account identifiers and tokens.

**Not device-verified by this checklist:** successful engine loading, patch generation, PackageInstaller acceptance, Instagram launch, and module behavior must be reported only after the corresponding step actually succeeds on the device.
