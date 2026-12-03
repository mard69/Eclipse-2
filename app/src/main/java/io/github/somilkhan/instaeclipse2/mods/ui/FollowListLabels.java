package io.github.somilkhan.instaeclipse2.mods.ui;

import android.content.Context;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AbsListView;
import android.widget.TextView;

import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

import io.github.somilkhan.instaeclipse2.compat.XC_MethodHook;
import io.github.somilkhan.instaeclipse2.compat.XposedBridge;
import io.github.somilkhan.instaeclipse2.mods.misc.FollowListExportHook;
import io.github.somilkhan.instaeclipse2.utils.feature.FeatureFlags;
import io.github.somilkhan.instaeclipse2.utils.feature.FeatureStatusTracker;
import io.github.somilkhan.instaeclipse2.utils.log.ModuleLog;

/**
 * Marks the accounts in a Following list that do not follow you back — the half of MyInsta's
 * {@code add_follows_indicator} that the profile header does not cover.
 *
 * <p>Scope is MyInsta's, not "every row": its own description of the setting is "Four states ...
 * Also marks accounts in your Following list that don't follow you back", so only the
 * {@link Relationship.State#YOU_FOLLOW} rows get a label. That keeps a Followers list clean (every
 * row there follows you, so a label on each would say nothing) and, because YOU_FOLLOW means "you
 * follow them, they don't follow back", it restricts itself to Following lists on its own.
 *
 * <p>No DexKit: the list fragment is the one {@link FollowListExportHook} already resolves, the row
 * views are found by Instagram's own resource ids, and each row's relationship is read off the user
 * model in the list's adapter ({@link UserRelationship}). Rows are marked on layout and on scroll,
 * which is also what re-marks a recycled row; {@link RelationshipLabel#apply} is idempotent, so a
 * row that is already right is untouched.
 */
public final class FollowListLabels {

    private static final String TAG = "(IE|FollowsList) ";

    /** Username view first, then the view the label goes on, in the order we try them. */
    static final String[] NAME_IDS = {"row_user_username", "row_user_primary_name"};
    static final String[] TARGET_IDS = {"row_user_secondary_name", "row_user_fullname", "row_user_subtitle"};

    private static final Map<View, Boolean> MARKING = Collections.synchronizedMap(new WeakHashMap<>());

    private FollowListLabels() {}

    public static boolean install(org.luckypray.dexkit.DexKitBridge bridge, ClassLoader cl) {
        Class<?> frag = FollowListExportHook.fragmentClass(bridge, cl);
        if (frag == null) {
            ModuleLog.line(TAG + "❌ FollowListFragment not resolved");
            return false;
        }
        Method ovc = null;
        for (Class<?> c = frag; c != null && ovc == null; c = c.getSuperclass()) {
            try { ovc = c.getDeclaredMethod("onViewCreated", View.class, Bundle.class); } catch (NoSuchMethodException ignored) { }
        }
        if (ovc == null) {
            ModuleLog.line(TAG + "❌ onViewCreated not found on " + frag.getName());
            return false;
        }
        XposedBridge.hookMethod(ovc, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                try {
                    watch((View) param.args[0]);
                } catch (Throwable t) {
                    ModuleLog.line(TAG + "⚠️ attach: " + t);
                }
            }
        });
        ModuleLog.line(TAG + "✅ Hooked " + frag.getName() + ".onViewCreated");
        FeatureStatusTracker.setHooked("FollowListLabels");
        return true;
    }

    /** Mark the rows now and again whenever the list lays out or scrolls. */
    private static void watch(View root) {
        if (root == null || Boolean.TRUE.equals(MARKING.put(root, Boolean.TRUE))) return;
        root.post(() -> {
            AbsListView list = findList(root);
            if (list == null) {
                ModuleLog.line(TAG + "⚠️ no list view in " + root.getClass().getName());
                return;
            }
            list.getViewTreeObserver().addOnGlobalLayoutListener(() -> mark(list));
            list.setOnScrollListener(new AbsListView.OnScrollListener() {
                @Override public void onScrollStateChanged(AbsListView v, int s) { mark(v); }
                @Override public void onScroll(AbsListView v, int first, int visible, int total) { mark(v); }
            });
            mark(list);
        });
    }

    /** Label every visible row. Cheap enough per frame: a dozen rows, no lookups. */
    static void mark(AbsListView list) {
        if (!FeatureFlags.profileFollowsYouLabel) {
            for (int i = 0; i < list.getChildCount(); i++) clear(list.getChildAt(i));
            return;
        }
        Map<String, Object> users;
        try {
            users = FollowListExportHook.loadedUserObjects(list.getRootView());
        } catch (Throwable t) {
            return;
        }
        if (users.isEmpty()) return;
        Context ctx = list.getContext();
        for (int i = 0; i < list.getChildCount(); i++) {
            View row = list.getChildAt(i);
            TextView nameView = firstText(ctx, row, NAME_IDS);
            if (nameView == null || nameView.getText() == null) continue;
            Object user = users.get(nameView.getText().toString().trim());
            if (user == null) continue;
            Relationship.State st = UserRelationship.of(user);
            TextView target = firstTextWithContent(ctx, row, TARGET_IDS);
            TextView on = target != null ? target : nameView;
            // Only "you follow them, they don't follow back" is worth a row label; anything else
            // (including a row whose state changed since it was marked) loses the label.
            if (st == Relationship.State.YOU_FOLLOW) RelationshipLabel.apply(on, st);
            else RelationshipLabel.clear(on);
        }
    }

    private static void clear(View row) {
        if (!(row instanceof ViewGroup g)) return;
        ArrayDeque<View> st = new ArrayDeque<>();
        st.push(g);
        while (!st.isEmpty()) {
            View v = st.pop();
            if (v instanceof TextView tv) RelationshipLabel.clear(tv);
            if (v instanceof ViewGroup vg) for (int i = 0; i < vg.getChildCount(); i++) st.push(vg.getChildAt(i));
        }
    }

    private static TextView firstText(Context ctx, View row, String[] ids) {
        for (String name : ids) {
            TextView tv = byId(ctx, row, name);
            if (tv != null) return tv;
        }
        return null;
    }

    /** The first of {@code ids} that exists, is visible and has text of Instagram's own. */
    private static TextView firstTextWithContent(Context ctx, View row, String[] ids) {
        for (String name : ids) {
            TextView tv = byId(ctx, row, name);
            if (tv == null || tv.getVisibility() != View.VISIBLE) continue;
            CharSequence s = tv.getText();
            if (s != null && s.length() > 0) return tv;
        }
        return null;
    }

    private static TextView byId(Context ctx, View row, String name) {
        @SuppressWarnings("DiscouragedApi")
        int id = ctx.getResources().getIdentifier(name, "id", ctx.getPackageName());
        View v = id != 0 ? row.findViewById(id) : null;
        return v instanceof TextView tv ? tv : null;
    }

    private static AbsListView findList(View root) {
        ArrayDeque<View> st = new ArrayDeque<>();
        st.push(root);
        while (!st.isEmpty()) {
            View v = st.pop();
            if (v instanceof AbsListView l) return l;
            if (v instanceof ViewGroup g) for (int i = 0; i < g.getChildCount(); i++) st.push(g.getChildAt(i));
        }
        return null;
    }
}
