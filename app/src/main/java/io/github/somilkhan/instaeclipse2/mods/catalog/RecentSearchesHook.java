package io.github.somilkhan.instaeclipse2.mods.catalog;

import org.luckypray.dexkit.DexKitBridge;
import org.luckypray.dexkit.query.FindClass;
import org.luckypray.dexkit.query.FindMethod;
import org.luckypray.dexkit.query.matchers.ClassMatcher;
import org.luckypray.dexkit.query.matchers.MethodMatcher;
import org.luckypray.dexkit.result.ClassData;
import org.luckypray.dexkit.result.MethodData;

import io.github.somilkhan.instaeclipse2.Xposed.Module;
import io.github.somilkhan.instaeclipse2.compat.XC_MethodHook;
import io.github.somilkhan.instaeclipse2.compat.XposedBridge;
import io.github.somilkhan.instaeclipse2.utils.core.JitGuard;
import io.github.somilkhan.instaeclipse2.utils.feature.FeatureCatalog;
import io.github.somilkhan.instaeclipse2.utils.feature.FeatureStatusTracker;
import io.github.somilkhan.instaeclipse2.utils.log.ModuleLog;
import io.github.somilkhan.instaeclipse2.utils.core.Dex;
import io.github.somilkhan.instaeclipse2.utils.core.DexKitCache;

/**
 * "Don't save recent searches": opening an account, tag, place or keyword from search neither
 * tells the server ({@code fbsearch/register_recent_search_click/}) nor adds it to the local
 * recent list ({@code RecentSearchCache}). Entries already in Recent stay until cleared.
 *
 * <p>457.0.0.55.73: {@code X.0GVW.A00(UserSession, String, String, int)} posts the click;
 * {@code X.0C1a.A04(Object)} moves or inserts the item at the top of the cache (the only
 * {@code (Object)V} there that stamps {@code System.currentTimeMillis()}).
 */
public class RecentSearchesHook {

    static final String KEY = "privacy_recent_searches";
    private static final String TAG = "(InstaEclipse | RecentSearches): ";

    public void install(DexKitBridge bridge) {
        ClassLoader cl = Module.hostClassLoader;
        XC_MethodHook skip = new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) { JitGuard.tick(param.method);
                if (FeatureCatalog.on(KEY)) param.setResult(null);
            }
        };
        int hooks = 0;
        // The click reporter and the local-cache writer, resolved once and cached together.
        for (java.lang.reflect.Method target : DexKitCache.methods("RecentSearches_Targets", cl, () -> {
            java.util.List<java.lang.reflect.Method> out = new java.util.ArrayList<>();
            try {
                for (MethodData md : Dex.kit().findMethod(FindMethod.create().matcher(MethodMatcher.create()
                        .returnType("void").paramCount(4)
                        .usingStrings("fbsearch/register_recent_search_click/")))) {
                    if (!md.isMethod()) continue;
                    out.add(md.getMethodInstance(cl));
                }
            } catch (Throwable t) {
                ModuleLog.line(TAG + "❌ register click: " + t);
            }
            try {
                for (ClassData cache : Dex.kit().findClass(FindClass.create().matcher(ClassMatcher.create()
                        .usingStrings("Error saving recent searches. Clearing results.")))) {
                    for (MethodData md : Dex.kit().findMethod(FindMethod.create().matcher(MethodMatcher.create()
                            .declaredClass(cache.getName()).returnType("void").paramTypes("java.lang.Object")
                            .addInvoke(MethodMatcher.create().declaredClass("java.lang.System").name("currentTimeMillis"))))) {
                        out.add(md.getMethodInstance(cl));
                    }
                }
            } catch (Throwable t) {
                ModuleLog.line(TAG + "❌ local cache: " + t);
            }
            return out;
        })) {
            try {
                XposedBridge.hookMethod(target, skip);
                hooks++;
            } catch (Throwable t) {
                ModuleLog.line(TAG + "⚠️ hook " + target.getName() + ": " + t);
            }
        }
        ModuleLog.line(TAG + (hooks > 0 ? "✅ " : "❌ ") + hooks + " hook(s)");
        if (hooks > 0) FeatureStatusTracker.setHooked("SkipRecentSearches");
    }
}
