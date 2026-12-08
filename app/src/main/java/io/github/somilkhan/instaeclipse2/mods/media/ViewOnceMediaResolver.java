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
 * v9 — STRICT gate (feed-reel bug): the ephemeral marker must be tied to the SAME media,
 * not merely present somewhere in the scanned graph. The old scan returned the first
 * Media it met plus a graph-wide "ephemeral anywhere" flag, so a thread/feed object
 * that contained one old raven (or any VisualMessage-class model) could make an
 * unrelated reel or normal DM video look like a view-once, and the auto-save then
 * downloaded that random video into the Eclipse 2 folder. Now the scan carries an
 * "ephemeral scope" down the object graph: a Media only counts when it sits under
 * an object that itself carries the ephemeral view_mode (or under an object whose
 * id the permanent-view hook recorded as originally ephemeral). A feed reel, a
 * story, a normal DM photo/video — none of those carries such a marker, so they
 * can never verify, no matter what other media shares their graph.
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
     * photo/video, a feed post, a reel or a story (view_mode {@code "permanent"} / absent, id
     * not in {@code originalByKey}) returns null, so the regular DM-media download path keeps
     * owning those — and the view-once save paths must never fall back to "any Media" when
     * this returns null.
     */
    public static Object findViewOnceMedia(Object message, Map<Long, String> originalByKey) {
        if (message == null) return null;
        Scan scan = scan(message, originalByKey);
        return scan.media;
    }

    /**
     * True when the message looks like a view-once / view-twice (raven) message even when no
     * Media object could be reached — e.g. an unopened photo, where Instagram has not built
     * the Media yet. Signals: an ephemeral view_mode anywhere in the graph, or an id the
     * permanent-view hook recorded as originally ephemeral. A normal DM photo/video, a feed
     * reel or a story returns false. NOTE: this is only a *candidate* signal (row display);
     * it never authorises a save on its own — only {@link #findViewOnceMedia} does that.
     * The old "class name contains VisualMessage" signal is gone: every normal visual DM
     * is a VisualMessage model, so it made normal videos count as view-once.
     */
    public static boolean isVisualMessage(Object message, Map<Long, String> originalByKey) {
        if (message == null) return false;
        Scan scan = scan(message, originalByKey);
        return scan.ephemeral || scan.keyMatched;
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
        /** First Media verified as view-once (ephemeral scope or recorded-original key). */
        Object media;
        /** Any ephemeral view_mode field found anywhere in the graph. */
        boolean ephemeral;
        /** Any id in the graph found in originalByKey. */
        boolean keyMatched;
        final List<Long> keys = new ArrayList<>();
    }

    /**
     * Breadth-first scan. Each queue entry carries the scopes inherited from its ancestors:
     * {@code ephemeralScope} is true once an ancestor (or the object itself) carried an
     * ephemeral view_mode; {@code keyScope} is true once an ancestor carried an id the
     * permanent-view hook recorded as originally ephemeral. A Media only verifies inside
     * one of those scopes — a Media met outside them is skipped and the scan continues,
     * so a reel listed before the raven in the same thread can never shadow it.
     */
    private static Scan scan(Object root, Map<Long, String> originalByKey) {
        Scan out = new Scan();
        Set<Object> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        ArrayDeque<Object[]> queue = new ArrayDeque<>();
        // entry: {object, depth, ephemeralScope, keyScope}
        queue.add(new Object[]{root, 0, false, false});
        while (!queue.isEmpty() && seen.size() < MAX_NODES) {
            Object[] entry = queue.poll();
            Object obj = entry[0];
            int depth = (int) entry[1];
            boolean ephemeralScope = (boolean) entry[2];
            boolean keyScope = (boolean) entry[3];
            if (obj == null || !seen.add(obj)) continue;
            if (obj instanceof java.util.Collection<?> coll) {
                if (depth < MAX_DEPTH) {
                    for (Object e : coll) {
                        if (seen.size() + queue.size() >= MAX_NODES) break;
                        queue.add(new Object[]{e, depth + 1, ephemeralScope, keyScope});
                    }
                }
                continue;
            }
            if (obj instanceof Map<?, ?> map) {
                if (depth < MAX_DEPTH) {
                    for (Object v : map.values()) {
                        if (seen.size() + queue.size() >= MAX_NODES) break;
                        queue.add(new Object[]{v, depth + 1, ephemeralScope, keyScope});
                    }
                }
                continue;
            }
            if (obj instanceof Object[] arr) {
                if (depth < MAX_DEPTH) {
                    for (Object e : arr) {
                        if (seen.size() + queue.size() >= MAX_NODES) break;
                        queue.add(new Object[]{e, depth + 1, ephemeralScope, keyScope});
                    }
                }
                continue;
            }
            String className = obj.getClass().getName();
            boolean isMedia = className.equals(MEDIA_CLASS);
            if (isMedia) {
                // The Media's own id may itself be the recorded-original key.
                Long ownId = mediaId(obj);
                boolean ownKey = ownId != null && originalByKey != null && originalByKey.containsKey(ownId);
                if (ephemeralScope || keyScope || ownKey) {
                    out.media = obj;
                    return out;
                }
                // Unverified Media: never return it, keep scanning for a verified one.
                if (depth >= MAX_DEPTH) continue;
            }
            if (depth >= MAX_DEPTH) continue;
            if (className.startsWith("java.") || className.startsWith("android.")
                    || className.startsWith("kotlin.") || className.startsWith("androidx.")
                    || className.startsWith("jdk.")) continue;
            // First pass over this object's fields: ephemeral marker? recorded key?
            // Second pass enqueues the child objects under the updated scopes.
            boolean hasEphemeral = false;
            boolean hasKey = false;
            List<Object> children = new ArrayList<>();
            for (Class<?> k = obj.getClass(); k != null && k != Object.class; k = k.getSuperclass()) {
                for (Field f : k.getDeclaredFields()) {
                    if (Modifier.isStatic(f.getModifiers())) continue;
                    try {
                        f.setAccessible(true);
                        Object v = f.get(obj);
                        if (v == null) continue;
                        if (v instanceof String s) {
                            if (isEphemeralMode(s)) {
                                hasEphemeral = true;
                                out.ephemeral = true;
                            } else if (s.length() >= 8 && s.length() <= 22 && s.chars().allMatch(Character::isDigit)) {
                                try {
                                    long parsed = Long.parseLong(s);
                                    if (!out.keys.contains(parsed)) out.keys.add(parsed);
                                    if (originalByKey != null && originalByKey.containsKey(parsed)) {
                                        hasKey = true;
                                        out.keyMatched = true;
                                    }
                                } catch (NumberFormatException ignored) {}
                            }
                        } else if (v instanceof Enum<?> e) {
                            if (isEphemeralMode(e.name())) {
                                hasEphemeral = true;
                                out.ephemeral = true;
                            }
                        } else if (f.getType() == long.class) {
                            long lv = (Long) v;
                            if (lv != 0 && lv != Long.MAX_VALUE) {
                                if (!out.keys.contains(lv)) out.keys.add(lv);
                                if (originalByKey != null && originalByKey.containsKey(lv)) {
                                    hasKey = true;
                                    out.keyMatched = true;
                                }
                            }
                        } else if (!f.getType().isPrimitive()) {
                            children.add(v);
                        }
                    } catch (Throwable ignored) {}
                }
            }
            if (isMedia) {
                // A Media object may itself carry the ephemeral marker (or a recorded
                // key) on its own fields — its own scope counts for itself.
                if (hasEphemeral || hasKey) {
                    out.media = obj;
                    return out;
                }
            }
            boolean childEphemeralScope = ephemeralScope || hasEphemeral;
            boolean childKeyScope = keyScope || hasKey;
            for (Object child : children) {
                if (seen.size() + queue.size() >= MAX_NODES) break;
                queue.add(new Object[]{child, depth + 1, childEphemeralScope, childKeyScope});
            }
        }
        return out;
    }
}
