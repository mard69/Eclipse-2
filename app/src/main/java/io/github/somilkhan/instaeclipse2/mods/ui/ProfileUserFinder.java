package io.github.somilkhan.instaeclipse2.mods.ui;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

/**
 * Finds the viewed User object inside a profile fragment.
 *
 * <p>Device evidence (IG 457.0.0.55.73, owner's log 2026-12-03): the profile relationship label
 * never appeared because the old lookup asked for a field whose <em>declared type</em> is the User
 * class, and on 457 {@code UserDetailViewModel} has none — the log line read
 * {@code viewModel=true user=false}. 457 keeps the user one or two objects deeper, and behind
 * Kotlin state holders whose value is reached through {@code getValue()}.
 *
 * <p>So this walks the fragment's own fields breadth-first, unwrapping any object that exposes a
 * no-argument {@code getValue()} (StateFlow, LiveData, Lazy, Optional-likes), and returns the first
 * object that <em>is an instance</em> of the user class. Bounded by depth and by how many objects
 * it will look at, because it runs on the main thread when a profile opens.
 *
 * <p>Reflection only, no Android types, so {@link ProfileUserFinderTest} covers the shapes.
 */
public final class ProfileUserFinder {

    /** Deep enough for viewModel -> state -> user on 457, shallow enough to stay cheap. */
    private static final int MAX_DEPTH = 4;
    private static final int MAX_VISITS = 1200;

    /** Objects looked at by the last {@link #find} call and whether it stopped on the budget (for the log). */
    public static volatile int lastVisits;
    public static volatile boolean lastExhausted;

    private ProfileUserFinder() {}

    /** The first object assignable to {@code userClass} reachable from {@code root}, or null. */
    public static Object find(Object root, Class<?> userClass) {
        if (root == null || userClass == null) return null;
        Set<Object> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        ArrayDeque<Object[]> queue = new ArrayDeque<>();
        queue.add(new Object[]{root, 0});
        int visits = 0;
        lastVisits = 0;
        lastExhausted = false;
        while (!queue.isEmpty()) {
            if (visits >= MAX_VISITS) { lastExhausted = true; break; }
            visits++;
            lastVisits = visits;
            Object[] entry = queue.poll();
            Object o = entry[0];
            int depth = (int) entry[1];
            if (o == null || !seen.add(o)) continue;
            if (userClass.isInstance(o)) return o;
            if (depth >= MAX_DEPTH) continue;
            Object unwrapped = value(o);
            if (unwrapped != null && unwrapped != o) queue.add(new Object[]{unwrapped, depth + 1});
            for (Class<?> c = o.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
                // A Fragment's own fields (host, FragmentManager, views, Activity) hold thousands of
                // objects and never the user: walking them used up the whole budget first.
                if (isFramework(c.getName())) continue;
                for (Field f : c.getDeclaredFields()) {
                    if (Modifier.isStatic(f.getModifiers()) || f.getType().isPrimitive()
                            || f.getType() == String.class || f.getType().isArray()) continue;
                    try {
                        f.setAccessible(true);
                        Object v = f.get(o);
                        if (v != null && !isFramework(v.getClass().getName()))
                            queue.add(new Object[]{v, depth + 1});
                    } catch (Throwable ignored) {
                        // inaccessible field: nothing to look at here
                    }
                }
            }
        }
        return null;
    }

    /**
     * Android/JDK plumbing that cannot contain the viewed user. {@code androidx.lifecycle} is kept:
     * LiveData and ViewModel holders are exactly where a state value lives.
     */
    static boolean isFramework(String n) {
        if (n.startsWith("androidx.lifecycle.")) return false;
        return n.startsWith("android.") || n.startsWith("androidx.") || n.startsWith("java.")
                || n.startsWith("javax.") || n.startsWith("dalvik.") || n.startsWith("com.android.");
    }

    /** {@code getValue()} of a state holder (StateFlow, LiveData, Lazy), else null. */
    private static Object value(Object o) {
        String n = o.getClass().getName();
        // Framework and JDK containers have no user inside them and some getValue() calls block.
        if (n.startsWith("java.") || n.startsWith("android.view.") || n.startsWith("androidx.recyclerview.")) return null;
        try {
            Method m = o.getClass().getMethod("getValue");
            if (m.getParameterCount() != 0 || m.getReturnType() == void.class) return null;
            m.setAccessible(true);
            return m.invoke(o);
        } catch (Throwable ignored) {
            return null;
        }
    }
}
