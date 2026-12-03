package io.github.somilkhan.instaeclipse2.mods.ui;

import android.content.Context;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.view.View;
import android.widget.TextView;

import org.luckypray.dexkit.DexKitBridge;
import org.luckypray.dexkit.query.FindMethod;
import org.luckypray.dexkit.query.matchers.MethodMatcher;
import org.luckypray.dexkit.result.MethodData;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;

import io.github.somilkhan.instaeclipse2.compat.XC_MethodHook;
import io.github.somilkhan.instaeclipse2.compat.XposedBridge;
import io.github.somilkhan.instaeclipse2.R;
import io.github.somilkhan.instaeclipse2.utils.core.DexKitCache;
import io.github.somilkhan.instaeclipse2.utils.core.IgModels;
import io.github.somilkhan.instaeclipse2.utils.feature.FeatureFlags;
import io.github.somilkhan.instaeclipse2.utils.feature.FeatureStatusTracker;
import io.github.somilkhan.instaeclipse2.utils.i18n.I18n;
import io.github.somilkhan.instaeclipse2.utils.log.ModuleLog;
import io.github.somilkhan.instaeclipse2.utils.core.Dex;

/**
 * "Follows you" label on profiles (#239), instead of only the follower toast.
 *
 * After UserDetailFragment's onUserUpdated (static method using "UserDetailFragment.onUserUpdated":
 * A0d on 452, A0h on 451) the viewed User is read from the fragment's UserDetailViewModel and its
 * followed_by getter (User ()Boolean using "followed_by"; null = unknown/own profile → no label).
 * A small coloured inline tag with one of four states (Relationship: mutual / follows you /
 * doesn't follow back / doesn't follow you; "following" comes from friendship_status) is appended
 * to the profile name (profile_header_full_name_above_vanity / profile_header_full_name). The
 * view tag stores the current state, so IG rebinding the text, a recycled header or a
 * follow/unfollow replaces the label instead of keeping a stale one.
 */
public class ProfileFollowsYouHook {

    private static final String TAG = "(InstaEclipse | FollowsYou): ";
    private static final String FRAGMENT = "com.instagram.profile.fragment.UserDetailFragment";
    private static final String VIEW_MODEL = "com.instagram.profile.fragment.UserDetailViewModel";
    private static Method followedByGetter;
    private static volatile java.lang.ref.WeakReference<Object> lastFragment;

    public void install(DexKitBridge bridge, ClassLoader cl) {
        try {
            IgModels.ensure(bridge, cl);
            Method updated = DexKitCache.isCacheValid() ? DexKitCache.loadMethod("FollowsYou_onUserUpdated", cl) : null;
            followedByGetter = DexKitCache.isCacheValid() ? DexKitCache.loadMethod("FollowsYou_followedBy", cl) : null;
            if (updated == null || followedByGetter == null) {
                List<MethodData> u = Dex.kit().findMethod(FindMethod.create().matcher(MethodMatcher.create()
                        .declaredClass(FRAGMENT).usingStrings("UserDetailFragment.onUserUpdated")));
                List<MethodData> f = Dex.kit().findMethod(FindMethod.create().matcher(MethodMatcher.create()
                        .declaredClass(IgModels.userClassName()).paramCount(0).returnType("java.lang.Boolean")
                        .usingEqStrings(java.util.List.of("followed_by"))));
                // IG 458+: typed getter is gone; read "followed_by" through the User accessor.
                Class<?> userCls = IgModels.userClass(cl);
                boolean hashed = f.isEmpty() && userCls != null && IgModels.accessor(userCls) != null;
                if (u.isEmpty() || (f.size() != 1 && !hashed)) {
                    ModuleLog.line(TAG + "❌ onUserUpdated=" + u.size() + " followed_by=" + f.size());
                    return;
                }
                updated = u.get(0).getMethodInstance(cl);
                followedByGetter = hashed ? null : f.get(0).getMethodInstance(cl);
                DexKitCache.saveMethod("FollowsYou_onUserUpdated", updated);
                if (followedByGetter != null) DexKitCache.saveMethod("FollowsYou_followedBy", followedByGetter);
            }
            if (followedByGetter != null) followedByGetter.setAccessible(true);
            XposedBridge.hookMethod(updated, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) { io.github.somilkhan.instaeclipse2.utils.core.JitGuard.tick(param.method);
                    if (!FeatureFlags.profileFollowsYouLabel) return;
                    Object frag = param.thisObject;
                    if (frag == null) for (Object a : param.args) if (a != null && a.getClass().getName().equals(FRAGMENT)) frag = a;
                    if (frag == null) return;
                    lastFragment = new java.lang.ref.WeakReference<>(frag);
                    // The update callback usually carries the user it is updating: keep it, the
                    // field search below found nothing on the owner's 457 device log.
                    for (Object a : param.args) {
                        if (IgModels.isUser(a)) { lastUser = new java.lang.ref.WeakReference<>(a); break; }
                    }
                    apply(frag, null);
                }
            });
            // Also on every resume of a profile screen (onUserUpdated doesn't fire on all profiles).
            Class<?> base = cl.loadClass("androidx.fragment.app.Fragment");
            io.github.somilkhan.instaeclipse2.compat.XposedHelpers.findAndHookMethod(base, "onResume", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) { io.github.somilkhan.instaeclipse2.utils.core.JitGuard.tick(param.method);
                    if (!FeatureFlags.profileFollowsYouLabel) return;
                    Object frag = param.thisObject;
                    for (Class<?> c = frag.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
                        if (c.getName().equals(FRAGMENT)) {
                            lastFragment = new java.lang.ref.WeakReference<>(frag);
                            View root;
                            try { root = (View) frag.getClass().getMethod("getView").invoke(frag); } catch (Throwable t) { return; }
                            if (root != null) root.postDelayed(() -> apply(frag, null), 700);
                            return;
                        }
                    }
                }
            });
            ModuleLog.line(TAG + "✅ Hooked " + updated.getName() + " / followed_by "
                    + (followedByGetter != null ? followedByGetter.getName() : "via hashed accessor"));
            FeatureStatusTracker.setHooked("ProfileFollowsYou");
        } catch (Throwable t) {
            ModuleLog.line(TAG + "❌ " + t);
        }
    }

    /**
     * Result of IG's /friendships/show/ call (parsed by FollowStatusHook): used when the User
     * model doesn't carry followed_by yet (common for accounts you don't follow).
     */
    /** userId -> followed_by from /friendships/show/, kept so a result that arrives before the
     *  profile screen registers is still applied. */
    private static final java.util.Map<String, Relationship.State> RESULTS = new java.util.concurrent.ConcurrentHashMap<>();

    public static void onFollowResult(String userId, boolean followedBy) {
        onFollowResult(userId, null, followedBy);
    }

    /** {@code following} may be null when the response didn't carry it (degrades to 2 states). */
    public static void onFollowResult(String userId, Boolean following, boolean followedBy) {
        if (!FeatureFlags.profileFollowsYouLabel || userId == null) return;
        Relationship.State state = Relationship.of(following, followedBy);
        RESULTS.put(userId, state);
        java.lang.ref.WeakReference<Object> ref = lastFragment;
        Object frag = ref != null ? ref.get() : null;
        if (frag == null) return;
        new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> {
            try {
                Object user = viewedUser(frag);
                if (user != null && sameUser(user, userId)) apply(frag, state);
            } catch (Throwable t) {
                ModuleLog.line(TAG + "⚠️ follow result: " + t);
            }
        });
    }

    private static boolean loggedNoState, loggedNoName;
    private static volatile java.lang.ref.WeakReference<Object> lastUser;
    /** Re-tries after the first miss: the profile state often arrives after the screen opens. */
    private static final int MAX_ATTEMPTS = 4;

    private static void apply(Object frag, Relationship.State known) { apply(frag, known, 0); }

    private static void apply(Object frag, Relationship.State known, int attempt) {
        try {
            View root = (View) frag.getClass().getMethod("getView").invoke(frag);
            if (root == null) return;
            Relationship.State st = known != null ? known : modelState(frag);
            if (st == null) st = cachedResult(frag);
            if (st == null) {
                if (!loggedNoState) {
                    loggedNoState = true;
                    Object found = viewedUser(frag);
                    ModuleLog.line(TAG + "no relationship state yet: viewModel="
                            + (fieldOfType(frag, VIEW_MODEL) != null)
                            + " user=" + (found != null ? found.getClass().getName() : "none")
                            + " friendship=" + (found != null ? String.valueOf(UserRelationship.of(found)) : "-")
                            + " results=" + RESULTS.size()
                            + " search=" + ProfileUserFinder.lastVisits + (ProfileUserFinder.lastExhausted ? "(budget hit)" : "")
                            + " userClass=" + IgModels.userClassName());
                }
                // Neither the model nor the network result is there yet: look again, a few times.
                if (attempt < MAX_ATTEMPTS) {
                    final Object f = frag;
                    root.postDelayed(() -> apply(f, null, attempt + 1), 1500L * (attempt + 1));
                }
                return;
            }
            final Relationship.State fm = st;
            Context ctx = root.getContext();
            for (String idName : new String[]{"profile_header_full_name_above_vanity", "profile_header_full_name"}) {
                @SuppressWarnings("DiscouragedApi")
                int id = ctx.getResources().getIdentifier(idName, "id", ctx.getPackageName());
                View v = id != 0 ? root.findViewById(id) : null;
                if (v instanceof TextView tv && tv.getVisibility() == View.VISIBLE) {
                    if (tv.getText() == null || tv.getText().length() == 0) continue; // no display name
                    // The tag holds the *current* state: a recycled header or a follow/unfollow
                    // re-renders with the new state instead of the one captured first.
                    boolean firstTime = !(tv.getTag(R.id.ie_follows_you_tag) instanceof Relationship.State);
                    tv.setTag(R.id.ie_follows_you_tag, fm);
                    RelationshipLabel.apply(tv, fm);
                    if (firstTime) {
                        tv.addOnLayoutChangeListener((w, l, t, r, b, ol, ot, or, ob) -> w.post(() -> {
                            Object cur = w.getTag(R.id.ie_follows_you_tag);
                            if (FeatureFlags.profileFollowsYouLabel && cur instanceof Relationship.State cs)
                                RelationshipLabel.apply((TextView) w, cs);
                        }));
                    }
                    return;
                }
            }
            if (!loggedNoName) { loggedNoName = true; ModuleLog.line(TAG + "name view not visible; state=" + fm); }
            // No visible display name: show the label on its own in the (hidden/empty) name view.
            for (String idName : new String[]{"profile_header_full_name_above_vanity", "profile_header_full_name"}) {
                @SuppressWarnings("DiscouragedApi")
                int id = ctx.getResources().getIdentifier(idName, "id", ctx.getPackageName());
                View v = id != 0 ? root.findViewById(id) : null;
                if (v instanceof TextView tv) {
                    standalone(tv, fm);
                    return;
                }
            }
        } catch (Throwable t) {
            ModuleLog.line(TAG + "⚠️ apply: " + t);
        }
    }

    private static void standalone(TextView tv, Relationship.State st) {
        String text = RelationshipLabel.text(tv.getContext(), st);
        SpannableStringBuilder sb = new SpannableStringBuilder(text);
        boolean dark = Relationship.isLight(tv.getCurrentTextColor());
        sb.setSpan(new ForegroundColorSpan(Relationship.color(st, dark)), 0, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        sb.setSpan(new RelativeSizeSpan(0.8f), 0, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        tv.setText(sb);
        tv.setVisibility(View.VISIBLE);
    }

    private static Relationship.State cachedResult(Object frag) {
        try {
            Object user = viewedUser(frag);
            if (user == null) return null;
            for (java.util.Map.Entry<String, Relationship.State> e : RESULTS.entrySet())
                if (sameUserStrict(user, e.getKey())) return e.getValue();
        } catch (Throwable ignored) {}
        return null;
    }

    /** True only when one of the User's String fields equals userId. */
    private static boolean sameUserStrict(Object user, String userId) {
        for (Class<?> c = user.getClass(); c != null && c != Object.class; c = c.getSuperclass())
            for (Field f : c.getDeclaredFields()) {
                if (f.getType() != String.class || java.lang.reflect.Modifier.isStatic(f.getModifiers())) continue;
                try { f.setAccessible(true); if (userId.equals(f.get(user))) return true; } catch (Throwable ignored) {}
            }
        return false;
    }

    /**
     * True when the viewed User's id is userId. The pk is a String field on the model on most
     * builds; when it isn't readable (Pando-backed), accept: the friendship request was made
     * by the profile currently open.
     */
    private static boolean sameUser(Object user, String userId) {
        boolean sawString = false;
        for (Class<?> c = user.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) {
                if (f.getType() != String.class || java.lang.reflect.Modifier.isStatic(f.getModifiers())) continue;
                try {
                    f.setAccessible(true);
                    Object v = f.get(user);
                    if (v == null) continue;
                    sawString = true;
                    if (userId.equals(v)) return true;
                } catch (Throwable ignored) {}
            }
        }
        return !sawString;
    }

    /** Relationship from the viewed User model, or null when followed_by is unknown. */
    private static Relationship.State modelState(Object frag) throws Exception {
        Object user = viewedUser(frag);
        if (user == null) return null;
        // Same reader the follow-list rows use: handles the three model shapes on 457.
        Relationship.State st = UserRelationship.of(user);
        if (st != null) return st;
        // followed_by only reachable through the getter this hook resolved with DexKit.
        Boolean followedBy = followedBy(frag);
        if (followedBy == null) return null;
        Object following = null;
        try { following = IgModels.read(IgModels.read(user, "friendship_status"), "following"); } catch (Throwable ignored) { }
        if (!(following instanceof Boolean)) {
            try { following = IgModels.read(user, "following"); } catch (Throwable ignored) { }
        }
        return Relationship.of(following instanceof Boolean b ? b : null, followedBy);
    }

    private static Boolean followedBy(Object frag) throws Exception {
        Object user = viewedUser(frag);
        if (user == null) return null;
        Method getter = followedByGetter;
        Object r = getter != null ? getter.invoke(user) : IgModels.read(user, "followed_by");
        if (r == null && getter == null) {
            // Some builds keep it inside friendship_status.
            r = IgModels.read(IgModels.read(user, "friendship_status"), "followed_by");
        }
        return r instanceof Boolean b ? b : null;
    }

    /**
     * The viewed User model. Was "a field of the view model whose type is User", which 457 does not
     * have (device log: {@code viewModel=true user=false}); now a bounded search from the fragment.
     */
    private static Object viewedUser(Object frag) {
        if (frag == null) return null;
        Class<?> userClass = null;
        try {
            String name = IgModels.userClassName();
            if (name != null) userClass = Class.forName(name, false, io.github.somilkhan.instaeclipse2.Xposed.Module.hostClassLoader);
        } catch (Throwable ignored) {
            return null;
        }
        Object found = ProfileUserFinder.find(frag, userClass);
        if (found != null) return found;
        // Fall back to the user the update callback handed us, for this same fragment only.
        java.lang.ref.WeakReference<Object> lf = lastFragment;
        java.lang.ref.WeakReference<Object> lu = lastUser;
        return (lf != null && lf.get() == frag && lu != null) ? lu.get() : null;
    }

    private static Object fieldOfType(Object o, String type) throws IllegalAccessException {
        for (Class<?> c = o.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) {
                if (!f.getType().getName().equals(type)) continue;
                f.setAccessible(true);
                Object v = f.get(o);
                if (v != null) return v;
            }
        }
        return null;
    }
}
