# Third-party notices

## JingMatrix LSPatch

Eclipse 2's optional non-root Instagram patcher integrates the LSPatch engine from
[JingMatrix/LSPatch](https://github.com/JingMatrix/LSPatch).

- Upstream project: https://github.com/JingMatrix/LSPatch
- Pinned engine: v1.2, build 487
- Artifact: `lspatch-v1.2-487-release.jar`
- SHA-256: `d238fdc414d121b7fa454d8b4ccf420df3a8c97d563761861ff92bd9c5da2165`
- License: GNU General Public License v3.0 (GPL-3.0)

The build downloads this exact upstream artifact and verifies its SHA-256 before
converting its Java bytecode to DEX for the app's isolated patcher classloader.
The app also includes the Android-manager BKS signing keystore from the same v1.2
upstream tag at `manager/src/main/assets/keystore` (SHA-256:
`f40eb0b737328bc0cd279095c3b2fe7f934f19f665af51a6e167738bed3a0c78`). It is
selected only when Android reports `BKS` as its default keystore type; the JKS
resource from the pinned CLI artifact is used when Android reports `JKS`. These
two upstream files contain the same signing certificate.
The LSPatch engine is not vendored as source in this repository. Refer to the
upstream repository for its source code, full license text, and notices.

LSPatch is a third-party project and is not affiliated with or endorsed by
Instagram or Meta.
