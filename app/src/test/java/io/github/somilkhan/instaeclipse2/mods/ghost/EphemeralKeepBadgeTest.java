package io.github.somilkhan.instaeclipse2.mods.ghost;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.HashMap;
import java.util.Map;

import X.FakeMediaHolder;

/**
 * {@link GhostEphemeralKeepHook#clearExpiryTimestamp} (whole port of
 * InstaEclipse 0.8.2) and {@link ViewOnceBadgeHook#resolveBadgeMode}
 * (whole port of InstaEclipse 0.8.2's badge swap-back). Plain JUnit with
 * fake model classes (no Instagram classes needed).
 */
public class EphemeralKeepBadgeTest {

    /** Stand-in for a parsed message model with an expiry timestamp. */
    @SuppressWarnings("unused")
    static class FakeExpiring {
        long message_expiration_timestamp_ms;
        long id = 123456789L;
        String view_mode = "once";

        FakeExpiring(long expiry) {
            this.message_expiration_timestamp_ms = expiry;
        }
    }

    @Test
    public void clearExpiryZeroesFutureTimestamp() {
        FakeExpiring m = new FakeExpiring(System.currentTimeMillis() + 60_000);
        GhostEphemeralKeepHook.clearExpiryTimestamp(m);
        assertEquals(0L, m.message_expiration_timestamp_ms);
    }

    @Test
    public void clearExpiryKeepsPastTimestamp() {
        long past = System.currentTimeMillis() - 60_000;
        FakeExpiring m = new FakeExpiring(past);
        GhostEphemeralKeepHook.clearExpiryTimestamp(m);
        assertEquals(past, m.message_expiration_timestamp_ms);
    }

    @Test
    public void clearExpiryKeepsFarFutureSentinel() {
        // 4102444800000 = 2100-01-01; at/above it is a sentinel, not an expiry.
        FakeExpiring m = new FakeExpiring(4102444800000L);
        GhostEphemeralKeepHook.clearExpiryTimestamp(m);
        assertEquals(4102444800000L, m.message_expiration_timestamp_ms);
    }

    @Test
    public void clearExpiryIgnoresNull() {
        GhostEphemeralKeepHook.clearExpiryTimestamp(null); // must not throw
    }

    @Test
    public void resolveBadgeModeNoPermanentArg() {
        assertNull(ViewOnceBadgeHook.resolveBadgeMode(Map.of(), new Object[]{"once", "x"}));
        assertNull(ViewOnceBadgeHook.resolveBadgeMode(Map.of(), null));
        assertNull(ViewOnceBadgeHook.resolveBadgeMode(Map.of(), new Object[]{}));
    }

    @Test
    public void resolveBadgeModeFallsBackToOnceWithoutMatch() {
        // "permanent" with no recorded original: InstaEclipse writes "once".
        assertEquals("once", ViewOnceBadgeHook.resolveBadgeMode(Map.of(), new Object[]{"permanent"}));
    }

    @Test
    public void resolveBadgeModeReturnsRecordedOriginal() {
        // The id long is reachable through an X.-class holder, exactly like
        // the real props-constructor args carry the model object.
        Map<Long, String> byKey = new HashMap<>();
        byKey.put(987654321L, "replayable");
        assertEquals("replayable", ViewOnceBadgeHook.resolveBadgeMode(byKey,
                new Object[]{"permanent", new FakeMediaHolder(987654321L)}));
    }

    @Test
    public void resolveBadgeModeReturnsOnceForUnrecordedId() {
        Map<Long, String> byKey = new HashMap<>();
        byKey.put(111L, "replayable");
        assertEquals("once", ViewOnceBadgeHook.resolveBadgeMode(byKey,
                new Object[]{"permanent", new FakeMediaHolder(987654321L)}));
    }

    @Test
    public void collectLongsIgnoresOtherPackages() {
        java.util.List<Long> out = new java.util.ArrayList<>();
        ViewOnceBadgeHook.collectLongs(new Object(), out, 0,
                java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>()));
        assertTrue(out.isEmpty());
    }
}
