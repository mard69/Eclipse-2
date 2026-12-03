package io.github.somilkhan.instaeclipse2.utils.core;

import static org.junit.Assert.*;

import android.content.Context;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.lang.reflect.Method;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * The cached-lookup helpers exist so a launch whose lookups are cached never calls DexKit (and so
 * never opens the bridge, see {@link Dex}). What matters here is exactly that: on a hit the lookup
 * body must not run.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class DexKitCacheLookupTest {

    /** Stand-in for an Instagram method: any method this test's class loader can resolve. */
    public static String target(int i) { return String.valueOf(i); }
    public static void other() { }

    private static Method target() throws Exception {
        return DexKitCacheLookupTest.class.getDeclaredMethod("target", int.class);
    }

    private ClassLoader cl;

    @Before public void init() {
        Context c = RuntimeEnvironment.getApplication();
        cl = DexKitCacheLookupTest.class.getClassLoader();
        DexKitCache.init(c, "first-version");   // invalid: nothing stored yet
        DexKitCache.init(c, "first-version");   // same version: valid cache
        assertTrue(DexKitCache.isCacheValid());
    }

    @Test public void methodRunsTheLookupOnceAndThenReadsTheCache() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        Method first = DexKitCache.method("k_one", cl, () -> { calls.incrementAndGet(); return target(); });
        assertEquals(target(), first);
        assertEquals(1, calls.get());

        Method second = DexKitCache.method("k_one", cl, () -> { calls.incrementAndGet(); return target(); });
        assertEquals(target(), second);
        assertEquals("cached hit must not call DexKit", 1, calls.get());
    }

    @Test public void methodsCachesEveryHitAndKeepsOrder() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        DexKitCache.Lookup<List<Method>> find = () -> {
            calls.incrementAndGet();
            return List.of(target(), DexKitCacheLookupTest.class.getDeclaredMethod("other"));
        };
        assertEquals(2, DexKitCache.methods("k_many", cl, find).size());
        List<Method> cached = DexKitCache.methods("k_many", cl, find);
        assertEquals(1, calls.get());
        assertEquals("target", cached.get(0).getName());
        assertEquals("other", cached.get(1).getName());
    }

    @Test public void typeCachesByNameAndFallsBackWhenTheNameIsStale() {
        AtomicInteger calls = new AtomicInteger();
        DexKitCache.Lookup<Class<?>> find = () -> { calls.incrementAndGet(); return String.class; };
        assertEquals(String.class, DexKitCache.type("k_type", cl, find));
        assertEquals(String.class, DexKitCache.type("k_type", cl, find));
        assertEquals(1, calls.get());

        // A name Instagram no longer has: the stale entry must not win over a fresh lookup.
        DexKitCache.saveString("k_stale", "com.instagram.gone.Class");
        assertEquals(String.class, DexKitCache.type("k_stale", cl, find));
        assertEquals(2, calls.get());
    }

    @Test public void nothingFoundIsRememberedSoAMissingFeatureCostsOneScan() {
        AtomicInteger calls = new AtomicInteger();
        DexKitCache.Lookup<Method> find = () -> { calls.incrementAndGet(); return null; };
        assertNull(DexKitCache.method("k_missing", cl, find));
        assertNull(DexKitCache.method("k_missing", cl, find));
        assertEquals("a feature this build does not have must not rescan every launch", 1, calls.get());
    }

    @Test public void aRememberedMissDoesNotHideALaterHitUnderAnotherKey() {
        DexKitCache.Lookup<Method> nothing = () -> null;
        assertNull(DexKitCache.method("k_a", cl, nothing));
        assertNotNull(DexKitCache.method("k_b", cl, DexKitCacheLookupTest::targetMethod));
    }

    @Test public void missesAreRememberedForListsAndTypesToo() {
        AtomicInteger lists = new AtomicInteger(), types = new AtomicInteger();
        for (int i = 0; i < 2; i++) {
            assertTrue(DexKitCache.methods("k_ml", cl, () -> { lists.incrementAndGet(); return List.of(); }).isEmpty());
            assertNull(DexKitCache.type("k_mt", cl, () -> { types.incrementAndGet(); return null; }));
        }
        assertEquals(1, lists.get());
        assertEquals(1, types.get());
    }

    private static Method targetMethod() throws Exception { return target(); }

    @Test public void oneUndecodableEntryVoidsThatKeyAndNotTheOthers() throws Exception {
        DexKitCache.saveMethods("k_good", List.of(target()));
        DexKitCache.saveMethods("k_bad", List.of(target()));
        // Simulate a binding Instagram no longer has: the stored class is gone.
        DexKitCache.saveString("poison", "x");
        android.content.SharedPreferences prefs = RuntimeEnvironment.getApplication()
                .getSharedPreferences("eclipse2_dexkit_cache", android.content.Context.MODE_PRIVATE);
        prefs.edit().putString("m_k_bad_0", "com.instagram.gone.Class\u0000target\u0000(I)Ljava/lang/String;").commit();

        assertNull("a stale entry must not decode to something wrong", DexKitCache.loadMethods("k_bad", cl));
        assertNotNull("other keys stay usable", DexKitCache.loadMethods("k_good", cl));
    }

    @Test public void aThrowingLookupReachesTheCaller() {
        try {
            DexKitCache.method("k_throws", cl, () -> {
                throw new NoSuchMethodException("boom");
            });
            fail("expected the lookup's own exception");
        } catch (Throwable t) {
            assertTrue(t.toString(), t instanceof NoSuchMethodException);
        }
    }
}
