package io.github.somilkhan.instaeclipse2.mods.ghost;

import org.luckypray.dexkit.DexKitBridge;
import org.luckypray.dexkit.query.FindMethod;
import org.luckypray.dexkit.query.matchers.MethodMatcher;
import org.luckypray.dexkit.result.MethodData;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

import io.github.somilkhan.instaeclipse2.Xposed.Module;
import io.github.somilkhan.instaeclipse2.compat.XC_MethodHook;
import io.github.somilkhan.instaeclipse2.compat.XposedBridge;
import io.github.somilkhan.instaeclipse2.utils.core.DexKitCache;
import io.github.somilkhan.instaeclipse2.utils.core.JitGuard;
import io.github.somilkhan.instaeclipse2.utils.feature.FeatureFlags;
import io.github.somilkhan.instaeclipse2.utils.feature.FeatureStatusTracker;
import io.github.somilkhan.instaeclipse2.utils.log.ModuleLog;

/**
 * Keeps disappearing (ephemeral) messages from vanishing — whole port of
 * InstaEclipse 0.8.2's {@code GhostEphemeralKeepHook} (v11: copy the whole
 * InstaEclipse view-once system, don't re-invent it). Eclipse 2 had only the
 * {@code keepEphemeralMessages} flag and no hook at all, so "Keep Disappearing
 * Messages" did nothing.
 *
 * <p>Three sub-hooks, all gated by {@code keepEphemeralMessages} ("Keep
 * Disappearing Messages"):
 * <ol>
 *   <li>{@code hookVanishLocalDelete} — blocks the local vanish-delete (the
 *       {@code igThreadIgid} + boolean purge method, and the "Unexpected null
 *       timestamp for disappearing message" purge check).</li>
 *   <li>{@code hookServerPing} — blocks the
 *       {@code "mark_ephemeral_item_ranges_viewed"} server ping.</li>
 *   <li>{@code hookExpiryParser} — afterHook on the parser using
 *       {@code "message_expiration_timestamp_ms"} zeroes any future expiry
 *       timestamp, so the expiry timer never fires. This was the part
 *       Eclipse 2 was missing entirely.</li>
 * </ol>
 *
 * <p>Adaptations from the InstaEclipse source (package names only, plus
 * Eclipse's DexKit idioms): {@code DexKitQueryCache.findMethod} →
 * {@code bridge.findMethod}, {@code SafeReflect.fields/methods} →
 * {@code getDeclaredFields}/{@code getDeclaredMethods} walked up the
 * hierarchy, {@code TypedValues.Custom.S_BOOLEAN} → the literal
 * {@code "boolean"} param type, {@code Module.hostClassLoader} →
 * Eclipse's {@code Module.hostClassLoader}. Logic, DexKit strings, cache
 * keys and the {@code clearExpiryTimestamp} rule are verbatim.
 */
public class GhostEphemeralKeepHook {

    public void install(DexKitBridge bridge, ClassLoader classLoader) {
        hookVanishLocalDelete(bridge, classLoader);
        hookServerPing(bridge);
        hookExpiryParser(bridge, classLoader);
    }

    private void hookVanishLocalDelete(DexKitBridge bridge, ClassLoader classLoader) {
        XC_MethodHook blockVoid = new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                JitGuard.tick(param.method);
                if (FeatureFlags.keepEphemeralMessages) {
                    param.setResult(null);
                }
            }
        };
        XC_MethodHook blockBool = new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                JitGuard.tick(param.method);
                if (FeatureFlags.keepEphemeralMessages) {
                    param.setResult(false);
                }
            }
        };
        List<Method> cached = DexKitCache.isCacheValid()
                ? DexKitCache.loadMethods("Ephemeral_vanish_v2", classLoader) : null;
        if (cached != null && !cached.isEmpty()) {
            for (Method m : cached) XposedBridge.hookMethod(m, blockBool);
            FeatureStatusTracker.setHooked("KeepEphemeralMessages");
            return;
        }
        int purgeCandidates = 0;
        try {
            List<Method> toHook = new ArrayList<>();
            for (MethodData md : bridge.findMethod(FindMethod.create().matcher(MethodMatcher.create()
                    .usingStrings("Unexpected null timestamp for disappearing message, removed message")
                    .paramTypes("boolean").returnType("boolean")))) {
                Method purgeCheck = md.getMethodInstance(classLoader);
                toHook.add(purgeCheck);
                Method[] declared = purgeCheck.getDeclaringClass().getDeclaredMethods();
                Method noArgBool = null;
                for (Method m : declared) {
                    if (m.getParameterCount() == 0 && m.getReturnType() == boolean.class
                            && !Modifier.isStatic(m.getModifiers())) {
                        purgeCandidates++;
                        noArgBool = m;
                    }
                }
                if (purgeCandidates == 1) {
                    toHook.add(noArgBool);
                } else {
                    ModuleLog.line("(IE|Ephemeral) ⚠️ vanish-mode purge ambiguous (" + purgeCandidates + " ()Z methods)");
                }
            }
            if (!toHook.isEmpty()) {
                for (Method m : toHook) {
                    XposedBridge.hookMethod(m, blockBool);
                    ModuleLog.line("(IE|Ephemeral) ✅ local purge hook → "
                            + m.getDeclaringClass().getName() + "." + m.getName());
                }
                DexKitCache.saveMethods("Ephemeral_vanish_v2", toHook);
                FeatureStatusTracker.setHooked("KeepEphemeralMessages");
                return;
            }
        } catch (Throwable t) {
            ModuleLog.line("(IE|Ephemeral) ⚠️ local purge lookup: " + t.getMessage());
        }
        if (DexKitCache.isCacheValid()) {
            Method cachedVoid = DexKitCache.loadMethod("Ephemeral_vanish", classLoader);
            if (cachedVoid != null) {
                XposedBridge.hookMethod(cachedVoid, blockVoid);
                FeatureStatusTracker.setHooked("KeepEphemeralMessages");
                return;
            }
        }
        try {
            for (MethodData md : bridge.findMethod(FindMethod.create().matcher(MethodMatcher.create()
                    .usingStrings("igThreadIgid")
                    .paramTypes("com.instagram.model.direct.DirectThreadKey", "boolean")
                    .returnType("void")))) {
                try {
                    Method m = md.getMethodInstance(classLoader);
                    DexKitCache.saveMethod("Ephemeral_vanish", m);
                    XposedBridge.hookMethod(m, blockVoid);
                    ModuleLog.line("(IE|Ephemeral) ✅ vanish-local-delete hook → "
                            + md.getClassName() + "." + md.getName());
                    FeatureStatusTracker.setHooked("KeepEphemeralMessages");
                    return;
                } catch (Throwable ignored) {}
            }
            ModuleLog.line("(IE|Ephemeral) ❌ vanish-local-delete method not found");
        } catch (Throwable t) {
            ModuleLog.line("(IE|Ephemeral) ❌ hookVanishLocalDelete: " + t.getMessage());
        }
    }

    private void hookServerPing(DexKitBridge bridge) {
        XC_MethodHook block = new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                JitGuard.tick(param.method);
                if (FeatureFlags.keepEphemeralMessages) {
                    param.setResult(null);
                }
            }
        };
        if (DexKitCache.isCacheValid()) {
            Method cached = DexKitCache.loadMethod("Ephemeral_ping", Module.hostClassLoader);
            if (cached != null) {
                XposedBridge.hookMethod(cached, block);
                return;
            }
        }
        try {
            for (MethodData md : bridge.findMethod(FindMethod.create().matcher(MethodMatcher.create()
                    .usingStrings("mark_ephemeral_item_ranges_viewed")))) {
                Method m;
                try {
                    m = md.getMethodInstance(Module.hostClassLoader);
                } catch (Throwable ignored) {
                    continue;
                }
                if (m.getReturnType() == void.class) {
                    DexKitCache.saveMethod("Ephemeral_ping", m);
                    XposedBridge.hookMethod(m, block);
                    ModuleLog.line("(IE|Ephemeral) ✅ server-ping hook → "
                            + md.getClassName() + "." + md.getName());
                    return;
                }
            }
            ModuleLog.line("(IE|Ephemeral) ❌ server-ping method not found");
        } catch (Throwable t) {
            ModuleLog.line("(IE|Ephemeral) ❌ hookServerPing: " + t.getMessage());
        }
    }

    private void hookExpiryParser(DexKitBridge bridge, ClassLoader classLoader) {
        XC_MethodHook clear = new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                JitGuard.tick(param.method);
                Object result = param.getResult();
                if (FeatureFlags.keepEphemeralMessages && result != null) {
                    clearExpiryTimestamp(result);
                }
            }
        };
        List<Method> cached = DexKitCache.isCacheValid()
                ? DexKitCache.loadMethods("Ephemeral_expiry_v2", classLoader) : null;
        if (cached != null && !cached.isEmpty()) {
            for (Method m : cached) XposedBridge.hookMethod(m, clear);
            return;
        }
        try {
            LinkedHashSet<Method> toHook = new LinkedHashSet<>();
            LinkedHashSet<Class<?>> owners = new LinkedHashSet<>();
            for (MethodData md : bridge.findMethod(FindMethod.create().matcher(MethodMatcher.create()
                    .usingStrings("message_expiration_timestamp_ms")))) {
                try {
                    Method m = md.getMethodInstance(classLoader);
                    owners.add(m.getDeclaringClass());
                    if (m.getReturnType() != void.class && !m.getReturnType().isPrimitive()) {
                        toHook.add(m);
                    }
                } catch (Throwable ignored) {}
            }
            for (Class<?> owner : owners) {
                for (Method m : owner.getDeclaredMethods()) {
                    String name = m.getName();
                    if ((name.equals("parseFromJsonParser") || name.equals("unsafeParseFromJson"))
                            && m.getReturnType() != void.class) {
                        toHook.add(m);
                    }
                }
            }
            List<Method> hooked = new ArrayList<>();
            for (Method m : toHook) {
                try {
                    XposedBridge.hookMethod(m, clear);
                    hooked.add(m);
                    ModuleLog.line("(IE|Ephemeral) ✅ expiry-parser hook → "
                            + m.getDeclaringClass().getName() + "." + m.getName());
                } catch (Throwable ignored) {}
            }
            if (hooked.isEmpty()) {
                ModuleLog.line("(IE|Ephemeral) ❌ no expiry-parser methods hooked");
            } else {
                DexKitCache.saveMethods("Ephemeral_expiry_v2", hooked);
            }
        } catch (Throwable t) {
            ModuleLog.line("(IE|Ephemeral) ❌ hookExpiryParser: " + t.getMessage());
        }
    }

    /**
     * Zeroes any future expiry timestamp on {@code obj} (long fields only).
     * Pure logic, unit-tested. Verbatim InstaEclipse rule: a timestamp after
     * now and before 2100-01-01 (4102444800000) is an expiry to clear; past
     * timestamps and far-future sentinels are left alone.
     */
    static void clearExpiryTimestamp(Object obj) {
        if (obj == null) return;
        long now = System.currentTimeMillis();
        try {
            for (Field f : obj.getClass().getDeclaredFields()) {
                if (f.getType() == long.class) {
                    f.setAccessible(true);
                    long v = f.getLong(obj);
                    if (v > now && v < 4102444800000L) {
                        f.setLong(obj, 0L);
                    }
                }
            }
        } catch (Throwable ignored) {}
    }
}
