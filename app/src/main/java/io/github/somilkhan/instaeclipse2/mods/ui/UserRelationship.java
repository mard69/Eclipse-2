package io.github.somilkhan.instaeclipse2.mods.ui;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;

import io.github.somilkhan.instaeclipse2.utils.core.IgModels;

/**
 * Reads the four-state relationship off an Instagram User model. Reflection only, no Android
 * types, so {@link UserRelationshipTest} can exercise it against model shapes.
 *
 * <p>Two shapes are in use on 457: a Pando model with one hashed accessor
 * ({@code A0A("friendship_status".hashCode())}), and older models with a {@code friendship_status}
 * field or {@code following} / {@code followed_by} directly on the user. Profiles read the same
 * fact through {@link ProfileFollowsYouHook}; this is the per-row path used by follow lists, where
 * there is no fragment view model to read.
 */
public final class UserRelationship {

    private UserRelationship() {}

    /** Relationship for one user model, or null when {@code followed_by} is not in the model. */
    public static Relationship.State of(Object user) {
        if (user == null) return null;
        Object friendship = IgModels.read(user, "friendship_status");
        if (friendship == null) friendship = field(user, "friendship_status");
        Boolean followedBy = bool(friendship, "followed_by");
        if (followedBy == null) followedBy = bool(user, "followed_by");
        if (followedBy == null) return null;
        Boolean following = bool(friendship, "following");
        if (following == null) following = bool(user, "following");
        return Relationship.of(following, followedBy);
    }

    private static Boolean bool(Object model, String name) {
        if (model == null) return null;
        Object v = IgModels.read(model, name);
        if (!(v instanceof Boolean)) v = field(model, name);
        return v instanceof Boolean b ? b : null;
    }

    /** A declared field by exact name, for models that are not accessor-based. */
    private static Object field(Object model, String name) {
        for (Class<?> c = model.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers()) || !f.getName().equals(name)) continue;
                try {
                    f.setAccessible(true);
                    return f.get(model);
                } catch (Throwable ignored) {
                    return null;
                }
            }
        }
        return null;
    }
}
