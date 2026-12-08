package io.github.somilkhan.instaeclipse2.mods.ghost;

import org.luckypray.dexkit.DexKitBridge;
import org.luckypray.dexkit.query.FindMethod;
import org.luckypray.dexkit.query.matchers.MethodMatcher;
import org.luckypray.dexkit.result.ClassDataList;
import org.luckypray.dexkit.result.MethodData;

import java.lang.reflect.Method;
import java.util.List;

import io.github.somilkhan.instaeclipse2.compat.XC_MethodHook;
import io.github.somilkhan.instaeclipse2.compat.XposedBridge;
import io.github.somilkhan.instaeclipse2.Xposed.Module;
import io.github.somilkhan.instaeclipse2.utils.core.DexKitCache;
import io.github.somilkhan.instaeclipse2.utils.feature.FeatureFlags;
import io.github.somilkhan.instaeclipse2.utils.feature.FeatureStatusTracker;
import io.github.somilkhan.instaeclipse2.utils.log.ModuleLog;

public class GhostViewOnceHook {

    public void handleViewOnceBlock(DexKitBridge bridge) {
        if (DexKitCache.isCacheValid()) {
            Method cached = DexKitCache.loadMethod("GhostViewOnce", Module.hostClassLoader);
            if (cached != null) {
                XposedBridge.hookMethod(cached, buildViewOnceHook());
                ModuleLog.line("(InstaEclipse | ViewOnce): ✅ Hooked (cached): "
                        + cached.getDeclaringClass().getName() + "." + cached.getName());
                FeatureStatusTracker.setHooked("GhostViewOnce");
                return;
            }
        }

        // Primary anchor (IG 447+): the visual view-once "item seen" reporter was inlined
        // into the handler. It contains BOTH the stable REST path and the visual media type
        // "raven_media". The voice sibling uses the SAME path but "voice_media", so ANDing
        // "raven_media" selects only the view-once (visual) reporter — never voice.
        if (tryHookViewOnce(bridge,
                FindMethod.create().matcher(MethodMatcher.create()
                        .usingStrings("direct_v2/visual_threads/%s/item_seen/", "raven_media")),
                "endpoint+raven_media")) {
            return;
        }

        // Legacy fallback (IG 436 and older): the reporter inlined the marker name
        // "visual_item_seen" rather than the REST path. Same (3-param, void) shape.
        if (tryHookViewOnce(bridge,
                FindMethod.create().matcher(MethodMatcher.create()
                        .usingStrings("visual_item_seen")),
                "visual_item_seen")) {
            return;
        }

        ModuleLog.line("(InstaEclipse | ViewOnce): ❌ No view-once seen-reporter method found");
    }

    /**
     * Finds a (3-param, void) method matching the query and hooks it. Both anchors resolve
     * to a visual-only "report seen" handler, so unconditional setResult(null) is safe.
     */
    private boolean tryHookViewOnce(DexKitBridge bridge, FindMethod query, String tag) {
        try {
            List<MethodData> methods = bridge.findMethod(query);
            for (MethodData method : methods) {
                if (method.getParamTypes().size() != 3) continue;
                if (!String.valueOf(method.getReturnType()).contains("void")) continue;

                Method reflectMethod;
                try {
                    reflectMethod = method.getMethodInstance(Module.hostClassLoader);
                } catch (Throwable e) {
                    continue;
                }

                DexKitCache.saveMethod("GhostViewOnce", reflectMethod);
                XposedBridge.hookMethod(reflectMethod, buildViewOnceHook());
                ModuleLog.line("(InstaEclipse | ViewOnce): ✅ Hooked (" + tag + "): "
                        + method.getClassName() + "." + method.getName());
                FeatureStatusTracker.setHooked("GhostViewOnce");
                return true;
            }
        } catch (Throwable e) {
            ModuleLog.line("(InstaEclipse | ViewOnce): ❌ Exception (" + tag + "): " + e.getMessage());
        }
        return false;
    }

    private static XC_MethodHook buildViewOnceHook() {
        return new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) { io.github.somilkhan.instaeclipse2.utils.core.JitGuard.tick(param.method);
                // The hooked method is the visual/view-once seen-reporter only (selected via
                // "raven_media" on 447 / hardcoded "visual_item_seen" on 436). Skipping it
                // suppresses just the view-once "seen/opened" report; voice/other sends are
                // different methods and are untouched.
                if (FeatureFlags.isGhostViewOnce) param.setResult(null);
            }

            @Override
            protected void afterHookedMethod(MethodHookParam param) { io.github.somilkhan.instaeclipse2.utils.core.JitGuard.tick(param.method);
                // v7 (ChatGPT fix #5): logcat line for adb debugging — the log mirror
                // is empty on LSPatch-signed Instagram, so this goes to android.util.Log
                // directly. Flags + arg class names only: no message contents, URLs,
                // tokens or account ids.
                try {
                    StringBuilder sb = new StringBuilder();
                    if (param.args != null) for (Object a : param.args) sb.append(a == null ? "null" : a.getClass().getSimpleName()).append(',');
                    android.util.Log.i("Eclipse2", "Ghost afterHook reached ghost=" + FeatureFlags.isGhostViewOnce
                            + " autoSave=" + FeatureFlags.enableViewOnceAutoSave
                            + " permanent=" + FeatureFlags.permanentViewMode + " args=[" + sb + "]");
                } catch (Throwable ignored) {}
                // v6: auto-save on open is triggered HERE, in this same callback — not
                // from a second hook on the same method. A single callback's afterHook
                // always runs in XposedBridge.invoke() even when its own beforeHook
                // called setResult(null); a separate hook registered after this one
                // never runs at all in that case, because this intercept never calls
                // chain.proceed() — which is exactly why v5's auto-save did nothing
                // on-device when "Hide View Once Opened" was on, while the
                // screenshot bypass (a different method) kept working.
                io.github.somilkhan.instaeclipse2.mods.media.ViewOnceAutoSaveHook.onSeenReporter(param.args);
            }
        };
    }
}
