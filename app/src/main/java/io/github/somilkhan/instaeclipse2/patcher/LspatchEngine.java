package io.github.somilkhan.instaeclipse2.patcher;

import android.content.Context;
import android.content.res.AssetManager;
import android.util.Log;

import dalvik.system.DexClassLoader;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PrintStream;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Runs the pinned LSPatch Integrated Mode engine inside the companion process.
 *
 * The engine is kept in an isolated DEX classloader so its repackaging dependencies never become
 * part of Eclipse 2's normal application classpath. The module APK is embedded into Instagram;
 * the patched app does not depend on root or an installed LSPatch manager.
 */
public final class LspatchEngine {
    private static final String TAG = "Eclipse2Patcher";
    private static final Object PATCH_LOCK = new Object();

    private LspatchEngine() {}

    public interface ProgressListener {
        void onLog(String line);
    }

    public static List<File> patch(Context context, PatchInputBundle.PatchInputSet input,
                                   File outputDirectory, ProgressListener listener) throws Exception {
        if (context == null || input == null || outputDirectory == null) {
            throw new IOException("The patch request is incomplete.");
        }
        synchronized (PATCH_LOCK) {
            PatchApkInspector.Inspection inputInspection = PatchApkInspector.inspect(context, input);
            if (!outputDirectory.exists() && !outputDirectory.mkdirs()) {
                throw new IOException("Could not create the patched APK output folder.");
            }
            if (!outputDirectory.isDirectory()) {
                throw new IOException("The patched APK output path is not a folder.");
            }

            File moduleApk = new File(context.getApplicationInfo().sourceDir);
            if (!moduleApk.isFile()) throw new IOException("Could not locate the installed Eclipse 2 APK.");

            ClassLoader engineLoader = createEngineClassLoader(context);
            PrintStream originalOut = System.out;
            PrintStream originalErr = System.err;
            LineForwardingStream bridge = new LineForwardingStream(listener);
            PrintStream capture = new PrintStream(bridge, true);
            try {
                // LSPatch's JavaLogger reports structured progress through stdout/stderr. Capture
                // only for this serialized patch job, and always restore process streams in finally.
                System.setOut(capture);
                System.setErr(capture);

                Class<?> specClass = engineLoader.loadClass("org.lsposed.patch.PatchSpec");
                Object builder = specClass.getMethod("builder").invoke(null);
                Class<?> builderClass = builder.getClass();
                invoke(builderClass, builder, "apks", new Class<?>[]{List.class},
                        input.getApkFiles());
                invoke(builderClass, builder, "module", new Class<?>[]{File.class}, moduleApk);
                invoke(builderClass, builder, "outputDir", new Class<?>[]{File.class}, outputDirectory);
                invoke(builderClass, builder, "useManager", new Class<?>[]{boolean.class}, false);
                // Signature bypass is intentionally disabled. It is opt-in and not needed for
                // normal API-102 module loading; users should not be exposed to a silent bypass.
                invoke(builderClass, builder, "sigBypassLevel", new Class<?>[]{int.class}, 0);
                invoke(builderClass, builder, "forceOverwrite", new Class<?>[]{boolean.class}, false);
                Object spec = builderClass.getMethod("build").invoke(builder);

                Class<?> loggerClass = engineLoader.loadClass("org.lsposed.patch.util.Logger");
                Class<?> javaLoggerClass = engineLoader.loadClass("org.lsposed.patch.util.JavaLogger");
                Object logger = javaLoggerClass.getConstructor().newInstance();
                Class<?> patcherClass = engineLoader.loadClass("org.lsposed.patch.ApkPatcher");
                Object patcher = patcherClass.getConstructor(loggerClass, specClass)
                        .newInstance(logger, spec);
                Object result = patcherClass.getMethod("patch").invoke(patcher);
                if (!(result instanceof List)) throw new IOException("LSPatch returned an invalid output list.");

                List<File> outputs = new ArrayList<>();
                for (Object item : (List<?>) result) {
                    if (!(item instanceof File) || !((File) item).isFile() || ((File) item).length() == 0L) {
                        throw new IOException("LSPatch did not produce a complete APK.");
                    }
                    outputs.add((File) item);
                }
                if (outputs.size() != input.getApkCount()) {
                    throw new IOException("LSPatch produced an incomplete split APK set.");
                }
                PatchApkInspector.validatePatchedOutputs(context, outputs, inputInspection.getVersionCode());
                return Collections.unmodifiableList(outputs);
            } catch (InvocationTargetException e) {
                Throwable cause = e.getCause() != null ? e.getCause() : e;
                Log.e(TAG, "LSPatch invocation failed", cause);
                if (listener != null) {
                    listener.onLog("Failure details: " + PatchFailureDetails.summarize(cause));
                }
                if (cause instanceof Exception) throw (Exception) cause;
                throw new IOException("LSPatch failed unexpectedly.", cause);
            } catch (ReflectiveOperationException e) {
                Log.e(TAG, "The bundled LSPatch API could not be loaded.", e);
                throw new IOException("The bundled patch engine is incompatible with this build.", e);
            } finally {
                capture.flush();
                System.setOut(originalOut);
                System.setErr(originalErr);
                capture.close();
            }
        }
    }

    private static void invoke(Class<?> owner, Object target, String name,
                               Class<?>[] parameterTypes, Object argument) throws Exception {
        Method method = owner.getMethod(name, parameterTypes);
        method.invoke(target, argument);
    }

    private static ClassLoader createEngineClassLoader(Context context) throws IOException {
        String[] dexAssets = context.getAssets().list("lspatch-engine");
        if (dexAssets == null || dexAssets.length == 0) {
            throw new IOException("The bundled LSPatch DEX is missing.");
        }
        File dexDirectory = new File(context.getCodeCacheDir(), "lspatch-engine-v1.2");
        if (!dexDirectory.exists() && !dexDirectory.mkdirs()) {
            throw new IOException("Could not create the patch engine cache.");
        }
        List<String> dexPaths = new ArrayList<>();
        for (String assetName : dexAssets) {
            if (!assetName.matches("classes\\d*\\.dex")) continue;
            File dex = new File(dexDirectory, assetName);
            File temporary = new File(dexDirectory, assetName + ".tmp");
            byte[] packagedDigest;
            try (InputStream input = context.getAssets().open("lspatch-engine/" + assetName);
                 FileOutputStream output = new FileOutputStream(temporary)) {
                java.security.MessageDigest digest = sha256();
                byte[] buffer = new byte[64 * 1024];
                int read;
                while ((read = input.read(buffer)) != -1) {
                    digest.update(buffer, 0, read);
                    output.write(buffer, 0, read);
                }
                output.getFD().sync();
                packagedDigest = digest.digest();
            }
            if (!isSameDigest(dex, packagedDigest)) {
                // Never trust an old cache solely because its filename exists. This also
                // repairs truncated writes and assets changed by an app update.
                if (dex.exists() && !dex.delete()) {
                    temporary.delete();
                    throw new IOException("Could not replace a stale patch engine DEX cache.");
                }
                if (!temporary.renameTo(dex)) {
                    temporary.delete();
                    throw new IOException("Could not install a verified patch engine DEX cache.");
                }
            } else {
                temporary.delete();
            }
            if (dex.length() < 8L) throw new IOException("A bundled patch engine DEX is incomplete.");
            // Android 14+ rejects dynamically loaded DEX files while their source file
            // is writable. This also covers files left writable by an earlier app build.
            if (!dex.setReadable(true, false) || !dex.setWritable(false, false) || dex.canWrite()) {
                throw new IOException("Could not make the bundled patch engine DEX read-only.");
            }
            dexPaths.add(dex.getAbsolutePath());
        }
        if (dexPaths.isEmpty()) throw new IOException("The bundled LSPatch DEX is missing.");
        // AssetManager ordering is not a DEX classpath contract. Sort numerically so
        // classes10.dex can never be loaded before classes2.dex.
        Collections.sort(dexPaths, (left, right) ->
                Integer.compare(dexIndex(left), dexIndex(right)));
        File optimized = new File(context.getCodeCacheDir(), "lspatch-optimized");
        if (!optimized.exists() && !optimized.mkdirs()) {
            throw new IOException("Could not create the patch engine cache.");
        }
        return new AssetResourceDexClassLoader(
                android.text.TextUtils.join(File.pathSeparator, dexPaths),
                optimized.getAbsolutePath(), context.getAssets(), context.getClassLoader());
    }

    private static java.security.MessageDigest sha256() throws IOException {
        try {
            return java.security.MessageDigest.getInstance("SHA-256");
        } catch (java.security.NoSuchAlgorithmException impossible) {
            throw new IOException("SHA-256 is not available on this device.", impossible);
        }
    }

    private static boolean isSameDigest(File file, byte[] expected) throws IOException {
        if (!file.isFile() || file.length() == 0L) return false;
        java.security.MessageDigest digest = sha256();
        try (InputStream input = new FileInputStream(file)) {
            byte[] buffer = new byte[64 * 1024];
            int read;
            while ((read = input.read(buffer)) != -1) digest.update(buffer, 0, read);
        }
        return java.security.MessageDigest.isEqual(expected, digest.digest());
    }

    private static int dexIndex(String path) {
        String name = new File(path).getName();
        if ("classes.dex".equals(name)) return 1;
        String number = name.substring("classes".length(), name.length() - ".dex".length());
        try {
            return Integer.parseInt(number);
        } catch (NumberFormatException e) {
            return Integer.MAX_VALUE;
        }
    }

    private static final class AssetResourceDexClassLoader extends DexClassLoader {
        private final AssetManager assets;

        AssetResourceDexClassLoader(String dexPath, String optimizedDirectory,
                                    AssetManager assets, ClassLoader parent) {
            super(dexPath, optimizedDirectory, null, parent);
            this.assets = assets;
        }

        @Override
        public InputStream getResourceAsStream(String name) {
            String assetName = name;
            if (PatchKeystoreResources.DEFAULT_KEYSTORE_RESOURCE.equals(name)) {
                assetName = PatchKeystoreResources.forDefaultType(
                        java.security.KeyStore.getDefaultType());
            }
            try {
                return assets.open(assetName);
            } catch (IOException ignored) {
                if (!assetName.equals(name)) {
                    throw new IllegalStateException("The matching bundled signing keystore is missing.", ignored);
                }
                return super.getResourceAsStream(name);
            }
        }
    }

    private static final class LineForwardingStream extends OutputStream {
        private final ProgressListener listener;
        private final ByteArrayOutputStream line = new ByteArrayOutputStream();

        LineForwardingStream(ProgressListener listener) {
            this.listener = listener;
        }

        @Override
        public synchronized void write(int value) {
            if (value == '\n') {
                flushLine();
            } else if (value != '\r') {
                line.write(value);
            }
        }

        @Override
        public synchronized void flush() {
            flushLine();
        }

        private void flushLine() {
            if (line.size() == 0) return;
            String message = new String(line.toByteArray(), java.nio.charset.StandardCharsets.UTF_8);
            line.reset();
            Log.i(TAG, message);
            if (listener != null) listener.onLog(message);
        }
    }
}
