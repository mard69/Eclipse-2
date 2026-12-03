#!/usr/bin/env python3
"""Render docs/parity/MYINSTA_PARITY.md from the inventory + reviewed mapping.

--check fails (exit 1) when any MyInsta id is unaccounted, a row lacks a decision/status, a
defer/reject row has no blocker, or the rendered file is stale. Run in CI.
"""
import json, os, sys

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import mapping  # noqa: E402

INV = os.path.join(ROOT, "docs/parity/myinsta-27.1.1-inventory.tsv")
OUT = os.path.join(ROOT, "docs/parity/MYINSTA_PARITY.md")
SNAP = os.path.join(os.path.dirname(os.path.abspath(__file__)), "registry-457-snapshot.json")
STATUSES = {"existing", "partial", "missing", "duplicate", "incompatible", "container", "branding"}
DECISIONS = {"keep", "improve", "replace", "port", "defer", "reject", "n/a"}
EXTRA_TESTS = {
    "add_follows_indicator": "RelationshipTest (4 states, 16 transitions, recycled view, WCAG), FollowsLabelMigrationTest, UserRelationshipTest (3 model shapes), RelationshipLabelTest (recycled rows), ProfileUserFinderTest (nested/flow/loop/depth)",
    "confirm_follow": "FollowConfirmTest",
    "confirm_unfollow": "FollowConfirmTest",
    "ota_update": "ReleaseParserTest, UpdateHttpMockServerTest",
    "auto_ota_update": "UpdatePolicyTest (ReminderPolicy), UpdateHttpMockServerTest (ETag)",
    "ota_auto_install": "UpdatePolicyTest (ApkCheck every path), ReleaseParserTest (sha256)",
    "ota_include_beta": "ReleaseParserTest (channel selection)",
    "project_telegram": "UpdatePolicyTest (isSafeExternalLink)",
    "project_releases": "UpdatePolicyTest (isRepoLink)",
    "ota_official_source": "UpdatePolicyTest (urlPolicy), UpdateHttpMockServerTest (redirect refused)",
    "ota_release_notes": "UpdatePolicyTest (markdownSubsetIsSafe)",
    "ota_status": "UpdatePolicyTest (ApkCheck results)",
    "ota_checked": "UpdateHttpMockServerTest (ETag)",
}
LOOKUP_NOTE = {  # evidence: dexlib2 dump of IG 457.0.0.55.73 classes4.dex / classes3.dex
    "confirm_follow": "457 LOOKUP-RESOLVED: FollowButtonBase.getCurrentTextType(), click via X/04Oh setOnClickListener",
    "confirm_unfollow": "457 LOOKUP-RESOLVED: FollowButtonBase.getCurrentTextType(), click via X/04Oh setOnClickListener",
    "project_telegram": "companion app, no Instagram hook",
    "project_releases": "companion app, no Instagram hook",
    "project_source": "companion app, no Instagram hook",
    "ota_update": "companion app, no Instagram hook",
    "auto_ota_update": "companion app, no Instagram hook",
    "ota_auto_install": "companion app, no Instagram hook",
    "ota_include_beta": "companion app, no Instagram hook",
    "ota_official_source": "companion app, no Instagram hook",
    "ota_release_notes": "companion app, no Instagram hook",
    "ota_status": "companion app, no Instagram hook",
    "ota_checked": "companion app, no Instagram hook",
}
DONE_THIS_PHASE = {"add_follows_indicator", "confirm_follow", "confirm_unfollow",
                   "project_telegram", "project_releases", "project_source", "ota_update", "auto_ota_update", "ota_auto_install", "ota_include_beta",
                   "ota_official_source", "ota_release_notes", "ota_status", "ota_checked"}


def inventory():
    rows = []
    for line in open(INV, encoding="utf-8"):
        if line.startswith("#") or line.startswith("id\t") or not line.strip():
            continue
        i, name = line.rstrip("\n").split("\t", 1)
        rows.append((i, name))
    return rows


def registry_id(impl, reg):
    for tok in impl.replace("(", " ").replace(")", " ").replace(",", " ").replace("+", " ").replace("/", " ").split():
        if tok in reg:
            return tok
        for fid, f in reg.items():
            if tok in f["prefs"]:
                return fid
    return None


def final_status(i, st, dec, why, state):
    if st in ("container", "branding"):
        return "ACCOUNTED (not a feature)"
    if dec == "reject":
        return "REJECTED: " + why
    if dec == "defer":
        return "DEFERRED, blocker: " + why
    if dec in ("port", "replace") and "Phase 5" in why:
        return "PLANNED Phase 5"
    if i in DONE_THIS_PHASE:
        return "BEHAVIOR-VERIFIED (unit tests); " + LOOKUP_NOTE.get(i, "457 lookup unchanged") + "; DEVICE: NOT RUN (no device)"
    lvl = {"HOOKED": "LOOKUP-RESOLVED (457 offline: HOOKED)",
           "SILENT": "SOURCE (457 offline: SILENT, no hook fired)",
           "BROKEN": "SOURCE (457 offline: BROKEN)",
           "NOT IN REPORT": "SOURCE (not in 457 offline report)"}.get(state, "SOURCE")
    return lvl + "; DEVICE: NOT RUN (no device)"


def render():
    reg = json.load(open(SNAP))["features"]
    rows, problems = [], []
    inv = inventory()
    ids = {i for i, _ in inv}
    for k in mapping.MAP:
        if k not in ids:
            problems.append(f"mapping has unknown id {k}")
    counts = {}
    for i, name in inv:
        v = mapping.MAP.get(i)
        if v is None:
            problems.append(f"UNACCOUNTED MyInsta feature: {i}")
            continue
        st, impl, dec, why = v
        if st not in STATUSES:
            problems.append(f"{i}: bad status {st}")
        if dec not in DECISIONS:
            problems.append(f"{i}: bad decision {dec}")
        if dec in ("defer", "reject") and not why:
            problems.append(f"{i}: {dec} without blocker")
        rid = registry_id(impl, reg) if impl != "-" else None
        state = reg[rid]["state"] if rid else None
        if rid:
            m457 = f"{rid}: {state}"
        elif st in ("container", "branding"):
            m457 = "n/a"
        elif st in ("existing", "partial") and impl != "-":
            m457 = "sub-option, no registry entry (verify on device)"
        else:
            m457 = "not resolved"
        tests = EXTRA_TESTS.get(i) or (reg[rid]["tests"] if rid else "NONE")
        counts[(st, dec)] = counts.get((st, dec), 0) + 1
        rows.append((name or i, f"`settings.{i}`", st, impl, m457, dec + (f": {why}" if why else ""), tests,
                     final_status(i, st, dec, why, state)))
    return rows, problems, counts


def md(rows, counts):
    esc = lambda s: str(s).replace("|", "\\|").replace("\n", " ")
    by_status, by_dec = {}, {}
    for (st, dec), n in counts.items():
        by_status[st] = by_status.get(st, 0) + n
        by_dec[dec] = by_dec.get(dec, 0) + n
    out = [
        "# MyInsta 27.1.1 parity matrix (Phase 3)",
        "",
        "Generated by `tools/parity/build_matrix.py` from `docs/parity/myinsta-27.1.1-inventory.tsv` and the",
        "reviewed mapping in `tools/parity/mapping.py`. Do not edit by hand; CI runs `--check`.",
        "",
        "## Provenance",
        "",
        "- MyInsta: `myinsta-27.1.1-UC-arm64.apk`, SHA-256 `44341d8603cf4df745aa3d05d5b36e7719b4fecd07b9e291f82698e05781cf99`,",
        "  from https://myinsta.dev/releases/myinsta-v27-1-1 (base Instagram 454.0.0.54.77). Not committed.",
        "- Inventory: every `settings.<id>.title` key in the APK's `assets/myinsta/i18n/en.json` (358 items). Only ids and",
        "  on-screen names are recorded, as behaviour evidence. No MyInsta code, assets or descriptions are copied.",
        "- Release notes cross-checked: https://myinsta.dev/releases, https://myinsta.dev/releases/myinsta-v27-1.",
        "- Eclipse 2 side: registry snapshot `tools/parity/registry-457-snapshot.json` (from `docs/features/registry.yaml`, PR #26)",
        "  and Instagram 457.0.0.55.73 offline hook-verify (`docs/hook-verify/`). Evidence ladder: SOURCE, LOOKUP-RESOLVED,",
        "  INSTALLED, RUNTIME-OBSERVED, BEHAVIOR-VERIFIED, DEVICE-TESTED. No device was available: every device item is",
        "  `NOT RUN (no device)` and handed off to `docs/testing/DEVICE_TEST_SCRIPTS.md`.",
        "",
        "## Summary",
        "",
        "| Eclipse 2 status | Rows |", "|---|---|",
    ] + [f"| {k} | {by_status[k]} |" for k in sorted(by_status)] + [
        "", "| Decision | Rows |", "|---|---|",
    ] + [f"| {k} | {by_dec[k]} |" for k in sorted(by_dec)] + [
        "",
        "Gate: every MyInsta item has a Decision and a Status; every deferred or rejected row names its blocker.",
        "",
        "## Duplicates resolved",
        "",
        "- Follower toast (`showFollowerToast`) vs. profile label (`profileFollowsYouLabel`): same fact, two toggles. Replaced",
        "  by the inline four-state label; one-time migration `followsLabelMigratedV1` (old key still read and saved).",
        "- Checked and kept (different behaviour, not duplicates): `hideStoriesTray` (tray only) vs `disableStories` (blocks",
        "  stories); `HideFeedRepostButton` (hides the button) vs `DisableRepost` (stops the action everywhere).",
        "",
        "## Matrix",
        "",
        "| MyInsta feature | MyInsta evidence | Eclipse 2 status | Current Eclipse implementation | 457 mapping | Decision | Tests | Final status |",
        "|---|---|---|---|---|---|---|---|",
    ]
    out += ["| " + " | ".join(esc(c) for c in r) + " |" for r in rows]
    return "\n".join(out) + "\n"


def main():
    rows, problems, counts = render()
    text = md(rows, counts)
    if "--check" in sys.argv:
        if os.path.exists(OUT) and open(OUT, encoding="utf-8").read() != text:
            problems.append("docs/parity/MYINSTA_PARITY.md is stale: run tools/parity/build_matrix.py")
        for p in problems:
            print("PARITY:", p)
        print(f"PARITY: {len(rows)} rows, {len(problems)} problems")
        sys.exit(1 if problems else 0)
    with open(OUT, "w", encoding="utf-8") as f:
        f.write(text)
    for p in problems:
        print("PARITY:", p)
    print(f"wrote {OUT}: {len(rows)} rows, {len(problems)} problems")


if __name__ == "__main__":
    main()
