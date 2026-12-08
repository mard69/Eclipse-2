package io.github.somilkhan.instaeclipse2.mods.media;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Finds the Media of a view-once / view-twice (raven) DM message.
 *
 * Instagram marks these messages with a {@code view_mode} of {@code "once"} (view once) or
 * {@code "replayable"} / {@code "allow_replay"} (view twice) on the parsed raven model, next to
 * the nested {@code com.instagram.feed.media.Media} that carries the photo/video CDN URLs.
 * When "Show View-Once/Twice as Normal Media" ({@code permanentViewMode}) is on, that field has
 * already been rewritten to {@code "permanent"} by the time the long-press menu is built, so a
 * second signal is accepted: a media id that
 * {@link io.github.somilkhan.instaeclipse2.mods.ghost.GhostPermanentViewHook#ORIGINAL_BY_KEY}
 * recorded as originally ephemeral.
 *
 * Pure reflection, no Android/Xposed dependency, so it can be unit-tested against fake models
 * (same pattern as {@code PermanentViewModel}).
 */
public final class ViewOnceMediaResolver {

    /** The Media class, by stable name — never an obfuscated field or class. */
    public static final String MEDIA_CLASS = "com.instagram.feed.media.Media";

    private static final int MAX_DEPTH = 8;
    private static final int MAX_NODES = 1200;

    private ViewOnceMediaResolver() {}

    /**
     * The message's Media when it is a view-once / view-twice message, else null. A normal DM
     * photo/video (view_mode {@code "permanent"} / absent, id not in {@code originalByKey})
     * returns null, so the regular DM-media download path keeps owning those.
     */
    public static Object findViewOnceMedia(Object message, Map<Long, String> originalByKey) {
        if (message == null) return null;
        Scan scan = scan(message);
        if (scan.media == null) return null;
        if (scan.ephemeral) return scan.media;
        if (originalByKey != null) {
            for (Long key : scan.keys) {
                if (originalByKey.containsKey(key)) return scan.media;
            }
            Long mediaId = mediaId(scan.media);
            if (mediaId != null && originalByKey.containsKey(mediaId)) return scan.media;
        }
        return null;
    }

    /**
     * True when the message looks like a view-once / view-twice (raven) message even when no
     * Media object could be reached — e.g. an unopened photo, where Instagram has not built
     * the Media yet. Signals: an ephemeral view_mode anywhere in the graph, a
     * visual-message model class, or an id the permanent-view hook recorded as originally
     * ephemeral. A normal DM photo/video (permanent, plain Media) returns false.
     */
    public static boolean isVisualMessage(Object message, Map<Long, String> originalByKey) {
        if (message == null) return false;
        Scan scan = scan(message);
        if (scan.ephemeral || scan.visual) return true;
        if (originalByKey != null) {
            for (Long key : scan.keys) {
                if (originalByKey.containsKey(key)) return true;
            }
            Long mediaId = scan.media != null ? mediaId(scan.media) : null;
            if (mediaId != null && originalByKey.containsKey(mediaId)) return true;
        }
        return false;
    }

    /** True for the ephemeral view_mode values Instagram uses. */
    static boolean isEphemeralMode(String value) {
        return "once".equals(value) || "replayable".equals(value) || "allow_replay".equals(value);
    }

    /** The Media's numeric id ({@code getId()} is {@code "<id>_<owner>"}), or null. */
    static Long mediaId(Object media) {
        try {
            Method getId = media.getClass().getMethod("getId");
            Object id = getId.invoke(media);
            if (id instanceof String s && !s.isEmpty()) {
                String head = s.split("_")[0];
                if (head.chars().allMatch(Character::isDigit)) return Long.parseLong(head);
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private static final class Scan {
        Object media;
        boolean ephemeral;
        boolean visual;
        final List<Long> keys = new ArrayList<>();
    }

    private static Scan scan(Object root) {
        Scan out = new Scan();
        Set<Object> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        ArrayDeque<Object[]> queue = new ArrayDeque<>();
        queue.add(new Object[]{root, 0});
        while (!queue.isEmpty() && seen.size() < MAX_NODES) {
            Object[] entry = queue.poll();
            Object obj = entry[0];
            int depth = (int) entry[1];
            if (obj == null || !seen.add(obj)) continue;
            if (obj instanceof java.util.Collection<?> coll) {
                if (depth < MAX_DEPTH) {
                    for (Object e : coll) {
                        if (seen.size() + queue.size() >= MAX_NODES) break;
                        queue.add(new Object[]{e, depth + 1});
                    }
                }
                continue;
            }
            if (obj instanceof Map<?, ?> map) {
                if (depth < MAX_DEPTH) {
                    for (Object v : map.values()) {
                        if (seen.size() + queue.size() >= MAX_NODES) break;
                        queue.add(new Object[]{v, depth + 1});
                    }
                }
                continue;
            }
            if (obj instanceof Object[] arr) {
                if (depth < MAX_DEPTH) {
                    for (Object e : arr) {
                        if (seen.size() + queue.size() >= MAX_NODES) break;
                        queue.add(new Object[]{e, depth + 1});
                    }
                }
                continue;
            }
            String className = obj.getClass().getName();
            if (className.equals(MEDIA_CLASS) && out.media == null) out.media = obj;
            if (className.contains("VisualMessage")) out.visual = true;
            if (depth >= MAX_DEPTH) continue;
            if (className.startsWith("java.") || className.startsWith("android.")
                    || className.startsWith("kotlin.") || className.startsWith("androidx.")
                    || className.startsWith("jdk.")) continue;
            for (Class<?> k = obj.getClass(); k != null && k != Object.class; k = k.getSuperclass()) {
                for (Field f : k.getDeclaredFields()) {
                    if (Modifier.isStatic(f.getModifiers())) continue;
                    try {
                        f.setAccessible(true);
                        Object v = f.get(obj);
                        if (v == null) continue;
                        if (v instanceof String s) {
                            if (isEphemeralMode(s)) out.ephemeral = true;
                            else if (s.length() >= 8 && s.length() <= 22 && s.chars().allMatch(Character::isDigit)) {
                                try {
                                    long parsed = Long.parseLong(s);
                                    if (!out.keys.contains(parsed)) out.keys.add(parsed);
                                } catch (NumberFormatException ignored) {}
                            }
                        } else if (v instanceof Enum<?> e) {
                            if (isEphemeralMode(e.name())) out.ephemeral = true;
                        } else if (f.getType() == long.class) {
                            long lv = (Long) v;
                            if (lv != 0 && lv != Long.MAX_VALUE && !out.keys.contains(lv)) out.keys.add(lv);
                        } else if (!f.getType().isPrimitive() && seen.size() + queue.size() < MAX_NODES) {
                            queue.add(new Object[]{v, depth + 1});
                        }
                    } catch (Throwable ignored) {}
                }
            }
        }
        return out;
    }
}
