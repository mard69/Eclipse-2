package io.github.somilkhan.instaeclipse2.mods.ghost;

import org.luckypray.dexkit.DexKitBridge;
import org.luckypray.dexkit.query.FindClass;
import org.luckypray.dexkit.query.FindMethod;
import org.luckypray.dexkit.query.matchers.ClassMatcher;
import org.luckypray.dexkit.query.matchers.MethodMatcher;
import org.luckypray.dexkit.result.ClassData;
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

public class GhostScreenshotDetectionHook {

    public void handleScreenshotBlock(DexKitBridge bridge) {
        XC_MethodHook hook = new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) throws Throwable { io.github.somilkhan.instaeclipse2.utils.core.JitGuard.tick(param.method);
                if (FeatureFlags.isGhostScreenshot) {
                    // v8 logcat diagnostic (arg types only — the single arg is a
                    // timestamp/id, never logged): proves the detection hook fires.
                    android.util.Log.i("Eclipse2", "ScreenshotBlock suppressed");
                    param.setResult(null);
                }
            }
        };

        if (DexKitCache.isCacheValid()) {
            Method cached = DexKitCache.loadMethod("GhostScreenshot", Module.hostClassLoader);
            if (cached != null) {
                XposedBridge.hookMethod(cached, hook);
                ModuleLog.line("(InstaEclipse | ScreenshotBlock): ✅ Hooked (dynamic check): " + cached.getDeclaringClass().getName() + "." + cached.getName());
                android.util.Log.i("Eclipse2", "ScreenshotBlock hooked " + cached.getDeclaringClass().getName() + "." + cached.getName());
                FeatureStatusTracker.setHooked("GhostScreenshot");
                return;
            }
        }

        try {
            // Step 1: Find class referencing "ScreenshotNotificationManager"
            List<ClassData> classes = bridge.findClass(FindClass.create()
                    .matcher(ClassMatcher.create().usingStrings("ScreenshotNotificationManager")));

            if (classes.isEmpty()) {
                ModuleLog.line("(InstaEclipse | ScreenshotBlock): ❌ No class found containing 'ScreenshotNotificationManager'");
                return;
            }

            for (ClassData classData : classes) {
                String className = classData.getName();

                // Step 2: Find all methods in that class
                List<MethodData> methods = bridge.findMethod(FindMethod.create()
                        .matcher(MethodMatcher.create().declaredClass(className)));

                for (MethodData method : methods) {
                    ClassDataList paramTypes = method.getParamTypes();
                    String returnType = String.valueOf(method.getReturnType());

                    // Match: void method(long)
                    if (returnType.contains("void") &&
                            paramTypes.size() == 1 &&
                            String.valueOf(paramTypes.get(0)).contains("long")) {

                        try {
                            Method targetMethod = method.getMethodInstance(Module.hostClassLoader);
                            DexKitCache.saveMethod("GhostScreenshot", targetMethod);
                            XposedBridge.hookMethod(targetMethod, hook);

                            ModuleLog.line("(InstaEclipse | ScreenshotBlock): ✅ Hooked (dynamic check): " +
                                    method.getClassName() + "." + method.getName());
                            android.util.Log.i("Eclipse2", "ScreenshotBlock hooked " + method.getClassName() + "." + method.getName());
                            FeatureStatusTracker.setHooked("GhostScreenshot");
                            return;

                        } catch (Throwable e) {
                            ModuleLog.line("(InstaEclipse | ScreenshotBlock): ❌ Hook error: " + e.getMessage());
                        }
                    }
                }
            }

        } catch (Throwable e) {
            ModuleLog.line("(InstaEclipse | ScreenshotBlock): ❌ Exception: " + e.getMessage());
        }
    }
}
