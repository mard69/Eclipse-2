package io.github.somilkhan.instaeclipse2.mods.ghost;

import android.view.Window;
import android.view.WindowManager;

import io.github.somilkhan.instaeclipse2.compat.XC_MethodHook;
import io.github.somilkhan.instaeclipse2.compat.XposedBridge;
import io.github.somilkhan.instaeclipse2.compat.XposedHelpers;
import io.github.somilkhan.instaeclipse2.utils.feature.FeatureFlags;
import io.github.somilkhan.instaeclipse2.utils.feature.FeatureStatusTracker;
import io.github.somilkhan.instaeclipse2.utils.log.ModuleLog;

/**
 * Strips FLAG_SECURE from every Window.setFlags / Window.addFlags call so the
 * user can take screenshots even when Instagram would normally block them.
 *
 * Instagram sets FLAG_SECURE on several windows (DM threads, stories, reels)
 * which causes the system to show "App doesn't allow screenshots". We intercept
 * both entry points before the flag reaches the WindowManager so no patching
 * of Instagram's internal classes is required.
 */
public class ScreenshotPermissionHook {

    public void install(ClassLoader classLoader) {
        try {
            // Hook Window.setFlags(int flags, int mask)
            XposedHelpers.findAndHookMethod(Window.class, "setFlags",
                    int.class, int.class, new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) { io.github.somilkhan.instaeclipse2.utils.core.JitGuard.tick(param.method);
                            if (!FeatureFlags.allowScreenshots) return;
                            param.args[0] = (int) param.args[0] & ~WindowManager.LayoutParams.FLAG_SECURE;
                            param.args[1] = (int) param.args[1] & ~WindowManager.LayoutParams.FLAG_SECURE;
                        }
                    });

            // Hook Window.addFlags(int flags)
            XposedHelpers.findAndHookMethod(Window.class, "addFlags",
                    int.class, new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) { io.github.somilkhan.instaeclipse2.utils.core.JitGuard.tick(param.method);
                            if (!FeatureFlags.allowScreenshots) return;
                            param.args[0] = (int) param.args[0] & ~WindowManager.LayoutParams.FLAG_SECURE;
                        }
                    });

            ModuleLog.line("(InstaEclipse | ScreenshotPermission): ✅ Hooked Window.setFlags + addFlags");
            // v8 logcat diagnostic (install-time only — the per-call hooks strip
            // FLAG_SECURE on every Window call, far too noisy to log each time).
            android.util.Log.i("Eclipse2", "ScreenshotPermission hooked Window.setFlags + addFlags");
            FeatureStatusTracker.setHooked("AllowScreenshots");

        } catch (Throwable e) {
            ModuleLog.line("(InstaEclipse | ScreenshotPermission): ❌ " + e.getMessage());
        }
    }
}
