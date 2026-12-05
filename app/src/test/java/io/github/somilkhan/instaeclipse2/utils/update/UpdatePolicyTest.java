package io.github.somilkhan.instaeclipse2.utils.update;

import static org.junit.Assert.*;

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.Test;

import io.github.somilkhan.instaeclipse2.utils.log.LogRedact;

/** UrlPolicy, ApkCheck, ReminderPolicy, SafeMarkdown and log redaction of new update log lines. */
public class UpdatePolicyTest {
    @Test public void urlPolicy() {
        assertTrue(UrlPolicy.isAllowed("https://api.github.com/repos/somilkhan/Eclipse-2/releases"));
        assertTrue(UrlPolicy.isAllowed("https://objects.githubusercontent.com/x"));
        assertTrue(UrlPolicy.isAllowed("https://release-assets.githubusercontent.com/x"));
        assertFalse(UrlPolicy.isAllowed("http://github.com/x"));
        assertFalse(UrlPolicy.isAllowed("https://github.com.evil.example/x"));
        assertFalse(UrlPolicy.isAllowed("https://user@github.com/x"));
        assertFalse(UrlPolicy.isAllowed("https://github.com:8443/x"));
        assertFalse(UrlPolicy.isAllowed("javascript:alert(1)"));
        assertFalse(UrlPolicy.isAllowed(null));
        assertTrue(UrlPolicy.isRepoLink("https://github.com/somilkhan/Eclipse-2/releases/latest"));
        assertFalse(UrlPolicy.isRepoLink("https://github.com/someone-else/Eclipse-2/releases"));
        assertTrue(UrlPolicy.isSafeExternalLink("https://t.me/Eclipse2discussion"));
        assertFalse(UrlPolicy.isSafeExternalLink("intent://x#Intent;end"));
        assertFalse(UrlPolicy.isSafeExternalLink("file:///sdcard/x"));
    }

    static final Set<String> OWN = Collections.singleton("aa");
    static ApkCheck.Result chk(String exp, String act, String pkg, long vc, Set<String> sig) {
        return ApkCheck.check(exp, act, pkg, vc, sig, "io.github.somilkhan.instaeclipse2", 24, OWN, Collections.emptySet());
    }

    @Test public void apkCheckEveryPath() {
        String p = "io.github.somilkhan.instaeclipse2";
        assertEquals(ApkCheck.Result.OK, chk("ABC", "abc", p, 25, OWN));
        assertEquals(ApkCheck.Result.CHECKSUM_MISSING, chk(null, "abc", p, 25, OWN));
        assertEquals(ApkCheck.Result.CHECKSUM_MISMATCH, chk("abd", "abc", p, 25, OWN));
        assertEquals(ApkCheck.Result.INVALID_APK, chk("abc", "abc", null, 0, null));
        assertEquals(ApkCheck.Result.WRONG_PACKAGE, chk("abc", "abc", "com.evil", 25, OWN));
        assertEquals(ApkCheck.Result.DOWNGRADE, chk("abc", "abc", p, 24, OWN));
        assertEquals(ApkCheck.Result.DOWNGRADE, chk("abc", "abc", p, 3, OWN));
        assertEquals(ApkCheck.Result.SIGNATURE_MISMATCH, chk("abc", "abc", p, 25, Collections.singleton("bb")));
        Set<String> two = new HashSet<>(); two.add("aa"); two.add("bb");
        assertEquals(ApkCheck.Result.SIGNATURE_MISMATCH, chk("abc", "abc", p, 25, two));
        assertEquals(ApkCheck.Result.OK, ApkCheck.check("a", "a", p, 25, Collections.singleton("pp"), p, 24, OWN, Collections.singleton("pp")));
    }


    @Test public void releaseSelectionRespectsStableAndPrereleaseChannels() {
        String releases = "["
                + "{\"tag_name\":\"v0.10.0-beta.1\",\"prerelease\":true},"
                + "{\"tag_name\":\"v0.10.0\",\"prerelease\":false}"
                + "]";
        List<ReleaseInfo> parsed = ReleaseParser.parse(releases);
        assertEquals("0.10.0", ReleaseParser.latest(parsed, false).version);
        assertEquals("0.10.0", ReleaseParser.latest(parsed, true).version);

        String betaOnly = "[{\"tag_name\":\"v0.10.1-rc.2\",\"prerelease\":true}]";
        List<ReleaseInfo> prereleases = ReleaseParser.parse(betaOnly);
        assertNull(ReleaseParser.latest(prereleases, false));
        assertEquals("0.10.1-rc.2", ReleaseParser.latest(prereleases, true).version);
    }

    @Test public void reminderPolicy() {
        long d = 24L * 3600 * 1000, t0 = 1_000_000_000_000L;
        assertTrue(ReminderPolicy.shouldPrompt(t0, 0, null, "1.0"));
        assertFalse(ReminderPolicy.shouldPrompt(t0 + d, t0, "1.0", "1.0"));
        assertFalse(ReminderPolicy.shouldPrompt(t0 + 3 * d - 1, t0, "1.0", "1.0"));
        assertTrue(ReminderPolicy.shouldPrompt(t0 + 3 * d, t0, "1.0", "1.0"));
        assertTrue("newer release re-prompts", ReminderPolicy.shouldPrompt(t0 + d, t0, "1.0", "1.1"));
        assertTrue("clock went back", ReminderPolicy.shouldPrompt(t0 - d, t0, "1.0", "1.0"));
    }

    @Test public void markdownSubsetIsSafe() {
        List<SafeMarkdown.Run> r = SafeMarkdown.inline("Fix **crash** in `Foo` see [notes](https://github.com/x) and [bad](javascript:alert(1)) ![img](https://x/y.png)");
        StringBuilder kinds = new StringBuilder();
        for (SafeMarkdown.Run x : r) kinds.append(x.kind).append(' ');
        assertEquals("TEXT BOLD TEXT CODE TEXT LINK TEXT TEXT TEXT TEXT ", kinds.toString());
        for (SafeMarkdown.Run x : r) if (x.kind == SafeMarkdown.Kind.LINK) assertTrue(x.url.startsWith("https://"));
        assertEquals("img", r.get(r.size() - 1).text);
        assertEquals("<script>alert(1)</script>", SafeMarkdown.inline("<script>alert(1)</script>").get(0).text); // not interpreted
        assertTrue(SafeMarkdown.inline(null).isEmpty());
    }

    @Test public void newUpdateLogLinesAreRedacted() {
        String e = "Unable to resolve host \"objects.githubusercontent.com\": https://objects.githubusercontent.com/github-production-release-asset/1?X-Amz-Signature=abc123&token=zzz";
        String line = LogRedact.text("(Eclipse2 | Update) releases check failed: " + e);
        assertFalse(line, line.contains("X-Amz-Signature=abc123"));
        assertFalse(line, line.contains("token=zzz"));
        assertEquals("(Eclipse2 | Update) releases API returned 403 (rate limited)",
                LogRedact.text("(Eclipse2 | Update) releases API returned 403 (rate limited)"));
        assertEquals("(Eclipse2 | Update) downloaded APK rejected: SIGNATURE_MISMATCH",
                LogRedact.text("(Eclipse2 | Update) downloaded APK rejected: SIGNATURE_MISMATCH"));
    }
}
