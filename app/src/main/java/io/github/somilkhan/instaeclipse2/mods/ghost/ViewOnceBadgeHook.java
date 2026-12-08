package io.github.somilkhan.instaeclipse2.mods.ghost;

import org.luckypray.dexkit.DexKitBridge;
import org.luckypray.dexkit.query.FindMethod;
import org.luckypray.dexkit.query.matchers.MethodMatcher;
import org.luckypray.dexkit.result.MethodData;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Member;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.github.somilkhan.instaeclipse2.compat.XC_MethodHook;
import io.github.somilkhan.instaeclipse2.compat.XposedBridge;
import io.github.somilkhan.instaeclipse2.utils.core.DexKitCache;
import io.github.somilkhan.instaeclipse2.utils.core.JitGuard;
import io.github.somilkhan.instaeclipse2.utils.feature.FeatureFlags;
import io.github.somilkhan.instaeclipse2.utils.feature.FeatureStatusTracker;
import io.github.somilkhan.instaeclipse2.utils.log.ModuleLog;

/**
 * Keeps the chat UI honest after the permanent-view rewrite — whole port of
 * InstaEclipse 0.8.2's {@code ViewOnceBadgeHook} (v11: copy the whole
 * InstaEclipse view-once system). Eclipse 2 did not have this hook at all:
 * once {@link GhostPermanentViewHook} rewrote {@code view_mode} to
 * {@code "permanent"}, the DM render props could draw the wrong (permanent)
 * badge for a message that is really view-once / view-twice.
 *
 * <p>Hooks the view-once props constructor (DexKit: {@code <init>} using
 * strings {@code "once"} and {@code "replayable"}). In the beforeHook, when
 * an argument is the literal {@code "permanent"} and one of the id longs in
 * the arguments is in {@link GhostPermanentViewHook#ORIGINAL_BY_KEY}, the
 * argument is swapped back to the original {@code "once"} /
 * {@code "replayable"} — UI only, the model underneath stays permanent so
 * Instagram still shows its native Save row. Gated by
 * {@code permanentViewMode}.
 *
 * <p>Adaptations from the InstaEclipse source are package names and Eclipse's
 * DexKit idioms only ({@code bridge.findMethod} instead of
 * {@code DexKitQueryCache.findMethod}; the constructor/member handling follows
 * Eclipse's {@code HideNotesTrayHook}). The swap decision itself is the pure
 * static {@link #resolveBadgeMode(Map, Object[])}, unit-tested.
 */
public class ViewOnceBadgeHook {

    public void install(DexKitBridge bridge, ClassLoader classLoader) {
        XC_MethodHook hook = buildHook();
        if (DexKitCache.isCacheValid()) {
            Method cached = DexKitCache.loadMethod("ViewOnceBadge", classLoader);
            if (cached != null) {
                XposedBridge.hookMethod(cached, hook);
                ModuleLog.line("(IE|VOBadge) ✅ hooked (cached): " + cached.getDeclaringClass().getName());
                FeatureStatusTracker.setHooked("PermanentViewMode");
                return;
            }
        }
        try {
            int hooked = 0;
            for (MethodData md : bridge.findMethod(FindMethod.create().matcher(MethodMatcher.create()
                    .name("<init>").usingStrings("once", "replayable")))) {
                try {
                    Member member;
                    if (md.isConstructor()) {
                        member = md.getConstructorInstance(classLoader);
                    } else {
                        member = md.getMethodInstance(classLoader);
                    }
                    XposedBridge.hookMethod(member, hook);
                    ModuleLog.line("(IE|VOBadge) ✅ hooked " + md.getClassName()
                            + (md.isConstructor() ? ".<init>" : "." + md.getName()));
                    hooked++;
                } catch (Throwable t) {
                    ModuleLog.line("(IE|VOBadge) ⚠️ skip " + md.getClassName() + ": " + t);
                }
            }
            if (hooked == 0) {
                ModuleLog.line("(IE|VOBadge) ❌ props ctor found but none reflectable");
            } else {
                FeatureStatusTracker.setHooked("PermanentViewMode");
            }
        } catch (Throwable t) {
            ModuleLog.line("(IE|VOBadge) ❌ " + t);
        }
    }

    private XC_MethodHook buildHook() {
        return new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                JitGuard.tick(param.method);
                if (!FeatureFlags.permanentViewMode || param.args == null) return;
                try {
                    String resolved = resolveBadgeMode(GhostPermanentViewHook.ORIGINAL_BY_KEY, param.args);
                    if (resolved == null) return;
                    for (int i = 0; i < param.args.length; i++) {
                        if (GhostPermanentViewHook.PERMANENT.equals(param.args[i])) {
                            param.args[i] = resolved;
                            break;
                        }
                    }
                    ModuleLog.line("(IE|VOBadge|PROBE) resolved=" + resolved);
                } catch (Throwable t) {
                    ModuleLog.line("(IE|VOBadge) ❌ hook body: " + t);
                }
            }
        };
    }

    /**
     * The badge mode the props constructor should receive for these arguments.
     * Returns the original {@code "once"} / {@code "replayable"} when an
     * argument is the literal {@code "permanent"} and an id long in the
     * arguments is recorded in {@code originalByKey}; returns {@code "once"}
     * when the argument is {@code "permanent"} but no id matches (InstaEclipse
     * behaviour); returns null when no argument is {@code "permanent"}.
     * Pure logic, unit-tested.
     */
    static String resolveBadgeMode(Map<Long, String> originalByKey, Object[] args) {
        if (args == null) return null;
        int permanentIndex = -1;
        for (int i = 0; i < args.length; i++) {
            if (GhostPermanentViewHook.PERMANENT.equals(args[i])) {
                permanentIndex = i;
                break;
            }
        }
        if (permanentIndex < 0) return null;
        List<Long> longs = new ArrayList<>();
        collectLongs(args, longs, 0, Collections.newSetFromMap(new IdentityHashMap<>()));
        for (Long k : longs) {
            String original = originalByKey != null ? originalByKey.get(k) : null;
            if (original != null) return original;
        }
        return "once";
    }

    /** Id longs / numeric-string ids reachable from {@code obj} (depth ≤ 4, ≤ 60 keys). */
    static void collectLongs(Object obj, List<Long> out, int depth, Set<Object> seen) {
        if (obj == null || depth > 4 || out.size() > 60 || !seen.add(obj)) return;
        if (obj instanceof Object[]) {
            for (Object e : (Object[]) obj) collectLongs(e, out, depth + 1, seen);
            return;
        }
        String name = obj.getClass().getName();
        if (!name.startsWith("X.") && !name.startsWith("com.instagram.")) return;
        for (Class<?> c = obj.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers())) continue;
                f.setAccessible(true);
                Class<?> type = f.getType();
                try {
                    if (type == long.class) {
                        long v = f.getLong(obj);
                        if (v != 0 && v != Long.MAX_VALUE && !out.contains(v)) out.add(v);
                    } else if (type == String.class) {
                        String s = (String) f.get(obj);
                        if (s != null && s.length() >= 8 && s.length() <= 22
                                && s.chars().allMatch(Character::isDigit)) {
                            long v = Long.parseLong(s);
                            if (!out.contains(v)) out.add(v);
                        }
                    } else if (!type.isPrimitive()) {
                        collectLongs(f.get(obj), out, depth + 1, seen);
                    }
                } catch (Throwable ignored) {}
            }
        }
    }
}
