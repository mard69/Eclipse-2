package io.github.somilkhan.instaeclipse2.utils.core;

import android.content.Context;
import android.content.SharedPreferences;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import io.github.somilkhan.instaeclipse2.compat.XposedBridge;
import io.github.somilkhan.instaeclipse2.utils.log.ModuleLog;

/**
 * Caches DexKit-resolved method signatures in SharedPreferences, keyed by
 * Instagram's version code plus the module build (see Module#moduleBuildId). On the first run (or after an IG update), DexKit
 * runs as normal and saves each resolved {@link Method} descriptor. On every
 * subsequent launch of the same IG version, the saved descriptor is used to
 * look up the {@link Method} via reflection — skipping DexKit entirely.
 *
 * <h3>Usage pattern (single method)</h3>
 * <pre>
 *   if (DexKitCache.isCacheValid()) {
 *       Method m = DexKitCache.loadMethod("MyHook", classLoader);
 *       if (m != null) { hookIt(m); return; }
 *   }
 *   // DexKit path
 *   Method m = findViaDexKit(bridge);
 *   if (m != null) {
 *       DexKitCache.saveMethod("MyHook", m);
 *       hookIt(m);
 *   }
 * </pre>
 *
 * <h3>Separator</h3>
 * Method descriptors are encoded as {@code className + NUL + methodName + NUL + descriptor}.
 * The NUL character ({@code \u0000}) never appears in class/method names or JVM descriptors.
 */
public class DexKitCache {

    private static final String PREF_NAME  = "eclipse2_dexkit_cache";
    private static final String KEY_VER    = "_v";
    private static final char   SEP        = '\u0000';

    private static SharedPreferences prefs;
    private static boolean cacheValid = false;

    // ── Lifecycle ────────────────────────────────────────────────────────────

    /**
     * Must be called once per app-attach, before any hooks run.
     * Compares {@code igVersion} (e.g. the IG long version code as a string)
     * with the stored version; clears the cache when they differ.
     */
    public static void init(Context context, String igVersion) {
        prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        // Older builds shared "instaeclipse_dexkit_cache" with the original module; stop reading it.
        // It is left in place because the original module may still be installed and using it.
        String stored = prefs.getString(KEY_VER, "");
        if (stored.equals(igVersion)) {
            cacheValid = true;
            ModuleLog.line("(DexKitCache) Cache valid for IG " + igVersion);
        } else {
            cacheValid = false;
            prefs.edit().clear().putString(KEY_VER, igVersion).apply();
            ModuleLog.line("(DexKitCache) Version " + stored + " → " + igVersion + ", cache cleared");
        }
    }

    /** Returns {@code true} when the stored cache was built for the currently-running IG version. */
    public static boolean isCacheValid() {
        return cacheValid;
    }

    /**
     * Wipes all cached descriptors and marks the cache invalid for this session.
     * DexKit will re-run its full search on the next Instagram restart.
     */
    public static void clearCache() {
        if (prefs == null) return;
        prefs.edit().clear().apply();
        cacheValid = false;
        ModuleLog.line("(DexKitCache) Cache manually cleared — DexKit will re-run on next launch");
    }

    // ── Single method ────────────────────────────────────────────────────────

    public static void saveMethod(String key, Method m) {
        if (prefs == null || m == null) return;
        prefs.edit().putString("m_" + key, encode(m)).apply();
    }

    /** Returns {@code null} on any decode failure (treat as a cache miss). */
    public static Method loadMethod(String key, ClassLoader loader) {
        if (prefs == null) return null;
        String val = prefs.getString("m_" + key, null);
        return val != null ? decode(val, loader) : null;
    }

    // ── Multiple methods ─────────────────────────────────────────────────────

    public static void saveMethods(String key, List<Method> methods) {
        if (prefs == null || methods == null) return;
        SharedPreferences.Editor ed = prefs.edit();
        ed.putInt("mc_" + key, methods.size());
        for (int i = 0; i < methods.size(); i++) {
            ed.putString("m_" + key + "_" + i, encode(methods.get(i)));
        }
        ed.apply();
    }

    /**
     * Returns the cached list, or {@code null} if any entry is missing / cannot
     * be decoded (so the whole DexKit search is re-run in that case).
     */
    public static List<Method> loadMethods(String key, ClassLoader loader) {
        if (prefs == null) return null;
        int count = prefs.getInt("mc_" + key, -1);
        if (count < 0) return null;
        List<Method> result = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            String val = prefs.getString("m_" + key + "_" + i, null);
            if (val == null) return null;
            Method m = decode(val, loader);
            if (m == null) return null;
            result.add(m);
        }
        return result;
    }

    // ── Arbitrary strings (class names, etc.) ────────────────────────────────

    public static void saveString(String key, String value) {
        if (prefs == null) return;
        prefs.edit().putString("s_" + key, value).apply();
    }

    public static String loadString(String key) {
        if (prefs == null) return null;
        return prefs.getString("s_" + key, null);
    }

    // ── Cached lookups ───────────────────────────────────────────────────────
    // A hook that wraps its DexKit lookup in one of these does no DexKit work on a launch where
    // the lookup is already cached, which is what keeps utils/core/Dex from opening the bridge
    // (and parsing every dex file of the Instagram APK) at all. {@code find} runs only on a miss.

    /**
     * A DexKit lookup. Separate from {@link java.util.function.Supplier} so a lookup body can keep
     * throwing {@code NoSuchMethodException} / {@code ClassNotFoundException} as it did before it
     * moved into a lambda: the throw reaches the hook's own try/catch unchanged.
     */
    public interface Lookup<T> {
        T get() throws Throwable;
    }

    private static <T> T resolve(Lookup<T> find) {
        try {
            return find.get();
        } catch (Throwable t) {
            return sneakyThrow(t);
        }
    }

    @SuppressWarnings("unchecked")
    private static <T, E extends Throwable> T sneakyThrow(Throwable t) throws E {
        throw (E) t;
    }

    /** A lookup that found nothing is remembered under this suffix, not re-run every launch. */
    private static final String MISS = "#miss";

    private static boolean missed(String key) {
        return isCacheValid() && "1".equals(loadString(key + MISS));
    }

    /**
     * A miss is deterministic for a given APK (DexKit reads the APK, not loaded classes), so a
     * feature this Instagram build does not have must not cost a dex scan on every launch.
     */
    private static void rememberMiss(String key) {
        saveString(key + MISS, "1");
        ModuleLog.line("(DexKitCache) " + key + " not found in this Instagram version");
    }

    /** Cached single-method lookup. Returns null when the lookup finds nothing. */
    public static Method method(String key, ClassLoader loader, Lookup<Method> find) {
        if (isCacheValid()) {
            Method cached = loadMethod(key, loader);
            if (cached != null) return cached;
            if (missed(key)) return null;
        }
        Method found = resolve(find);
        if (found != null) saveMethod(key, found); else rememberMiss(key);
        return found;
    }

    /** Cached multi-method lookup. Returns an empty list when the lookup finds nothing. */
    public static List<Method> methods(String key, ClassLoader loader, Lookup<List<Method>> find) {
        if (isCacheValid()) {
            List<Method> cached = loadMethods(key, loader);
            if (cached != null && !cached.isEmpty()) return cached;
            if (missed(key)) return new ArrayList<>();
        }
        List<Method> found = resolve(find);
        if (found == null) found = new ArrayList<>();
        if (!found.isEmpty()) saveMethods(key, found); else rememberMiss(key);
        return found;
    }

    /** Cached class lookup, stored by name. Returns null when the lookup finds nothing. */
    public static Class<?> type(String key, ClassLoader loader, Lookup<Class<?>> find) {
        if (isCacheValid()) {
            String name = loadString(key);
            if (name != null) {
                try {
                    return Class.forName(name, false, loader);
                } catch (Throwable ignored) {
                    // stale name (Instagram changed): fall through to the lookup
                }
            } else if (missed(key)) {
                return null;
            }
        }
        Class<?> found = resolve(find);
        if (found != null) saveString(key, found.getName()); else rememberMiss(key);
        return found;
    }

    // ── Encoding / Decoding ──────────────────────────────────────────────────

    private static String encode(Method m) {
        return m.getDeclaringClass().getName() + SEP + m.getName() + SEP + descriptor(m);
    }

    private static Method decode(String encoded, ClassLoader loader) {
        try {
            int i1 = encoded.indexOf(SEP);
            int i2 = encoded.indexOf(SEP, i1 + 1);
            if (i1 < 0 || i2 < 0) return null;
            String className  = encoded.substring(0, i1);
            String methodName = encoded.substring(i1 + 1, i2);
            String desc       = encoded.substring(i2 + 1);
            Class<?> clazz = Class.forName(className, false, loader);
            for (Method m : clazz.getDeclaredMethods()) {
                if (m.getName().equals(methodName) && descriptor(m).equals(desc)) {
                    m.setAccessible(true);
                    return m;
                }
            }
        } catch (Throwable ignored) {}
        return null;
    }

    /** Builds a JVM method descriptor string, e.g. {@code (Ljava/lang/String;I)V}. */
    private static String descriptor(Method m) {
        StringBuilder sb = new StringBuilder("(");
        for (Class<?> p : m.getParameterTypes()) typeDesc(sb, p);
        sb.append(")");
        typeDesc(sb, m.getReturnType());
        return sb.toString();
    }

    private static void typeDesc(StringBuilder sb, Class<?> t) {
        while (t.isArray()) { sb.append('['); t = t.getComponentType(); }
        if (t.isPrimitive()) {
            if      (t == void.class)    sb.append('V');
            else if (t == boolean.class) sb.append('Z');
            else if (t == byte.class)    sb.append('B');
            else if (t == char.class)    sb.append('C');
            else if (t == short.class)   sb.append('S');
            else if (t == int.class)     sb.append('I');
            else if (t == long.class)    sb.append('J');
            else if (t == float.class)   sb.append('F');
            else if (t == double.class)  sb.append('D');
        } else {
            sb.append('L').append(t.getName().replace('.', '/')).append(';');
        }
    }
}
