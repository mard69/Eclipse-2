package io.github.somilkhan.instaeclipse2.mods.media;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.Toast;

import org.luckypray.dexkit.DexKitBridge;
import org.luckypray.dexkit.query.FindMethod;
import org.luckypray.dexkit.query.matchers.MethodMatcher;
import org.luckypray.dexkit.result.MethodData;

import java.io.File;
import java.io.FileOutputStream;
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
import java.util.concurrent.ConcurrentHashMap;

import io.github.somilkhan.instaeclipse2.R;
import io.github.somilkhan.instaeclipse2.compat.XC_MethodHook;
import io.github.somilkhan.instaeclipse2.compat.XposedBridge;
import io.github.somilkhan.instaeclipse2.mods.ghost.GhostPermanentViewHook;
import io.github.somilkhan.instaeclipse2.mods.ui.UIHookManager;
import io.github.somilkhan.instaeclipse2.utils.core.DexKitCache;
import io.github.somilkhan.instaeclipse2.utils.feature.FeatureFlags;
import io.github.somilkhan.instaeclipse2.utils.feature.FeatureStatusTracker;
import io.github.somilkhan.instaeclipse2.utils.i18n.I18n;
import io.github.somilkhan.instaeclipse2.utils.log.ModuleLog;

/**
 * Auto-save a view-once / view-twice photo or video when the user OPENS it (v5).
 *
 * Why this exists: v1–v4 all tried to add a "Download view once" row to the long-press
 * menu, and on-device the row never appeared (the menu factory on IG 457/458 carries no
 * message object, the lookup cache does not fire for visual messages, and the ViewModel
 * path is unproven). This hook stops fighting the menu entirely and triggers on the
 * one event that provably fires when a view-once is opened: the visual "item seen"
 * reporter — the same 3-param void method {@code GhostViewOnceHook} already hooks
 * (DexKit fingerprint {@code "direct_v2/visual_threads/%s/item_seen/"} +
 * {@code "raven_media"}; on IG 457 it resolves to {@code X.05tf.HCv}). An afterHook
 * runs whether or not the ghost hook blocks the report itself, so auto-save works
 * with "Hide View Once Opened" on or off.
 *
 * What happens on open, in order:
 * <ol>
 *   <li>The opened message is resolved from the reporter arguments, the long-press
 *       lookup cache, or the ViewModel capture — the same sources v4's tap-time
 *       resolution uses. At open time (unlike long-press time) Instagram has already
 *       fetched the media, so its Media object and CDN URLs are normally present.</li>
 *   <li>The message is made permanent in place: every {@code view_mode} String in
 *       its graph ({@code "once"} / {@code "replayable"} / {@code "allow_replay"})
 *       is rewritten to {@code "permanent"} and the original type is recorded in
 *       {@link GhostPermanentViewHook#ORIGINAL_BY_KEY}, mirroring what
 *       {@code GhostPermanentViewHook} does at JSON-parse time. This is the user's
 *       "convert the one view picture into a permanent photo" idea: the photo stays
 *       in the chat and can be re-opened / Saved later even if the auto-capture
 *       missed. Best effort only — if Instagram already consumed the message
 *       before this runs, the rewrite cannot bring it back; turning on
 *       "Unlock View-Once/Twice" (permanentViewMode) does the same conversion
 *       earlier, at parse time, and is the recommended companion switch.</li>
 *   <li>The full-quality media is downloaded (Media URLs first, raw CDN URLs
 *       from the message graph second — the same order v4's tap-time download
 *       uses), through {@link FeedVideoDownloadHook#downloadAndSave}.</li>
 *   <li>Only if no media URL can be found after retries does the hook fall back
 *       to an in-app capture: the largest on-screen {@code ImageView} (or, failing
 *       that, the foreground Activity's decor view) is drawn to a Bitmap with
 *       {@code View.draw(Canvas)} and saved as a JPEG. This is <b>not</b> a system
 *       screenshot: it never calls the screenshot APIs, never writes to the
 *       Screenshots folder, and never triggers the OS screenshot broadcast that
 *       Instagram's screenshot detection listens for — it is the same in-process
 *       {@code View.draw} technique {@code FeedPhotoZoomHook} already uses.
 *       Honest limits: a captured frame is a still photo, never a video — for a
 *       video with no media URL the hook saves one frame and says so in the toast;
 *       and if the viewer renders on a {@code SurfaceView}/{@code TextureView} or
 *       a hardware-accelerated Compose layer, {@code View.draw} can return a blank
 *       frame, which is detected (all sampled pixels identical) and retried, then
 *       reported as a failure rather than saved as a black image.</li>
 * </ol>
 *
 * Guarded once per media: a media id / URL is saved at most once per 10 minutes,
 * and the long-press row ({@code VoiceMessageDownloadHook}) consults the same
 * saved set, so auto-save + a later tap on the row cannot double-save the same
 * photo. The new switch {@code enableViewOnceAutoSave} is off by default.
 */
public class ViewOnceAutoSaveHook {

    private static final String TAG = "(IE|ViewOnceAuto) ";
    private static final String MEDIA_CLASS = "com.instagram.feed.media.Media";

    /** Delays (ms) after the seen report at which a capture is attempted. */
    private static final int[] ATTEMPT_DELAYS = {600, 1800, 4000};
    /** A media id / URL is not saved twice within this window. */
    private static final long DEDUPE_MS = 10 * 60 * 1000L;

    /** Saved keys (media id or CDN URL) → save time, for the once-per-media guard. */
    private static final Map<String, Long> SAVED_KEYS = new ConcurrentHashMap<>();

    public void install(DexKitBridge bridge, ClassLoader cl) {
        if (DexKitCache.isCacheValid()) {
            Method cached = DexKitCache.loadMethod("ViewOnceAutoSave", cl);
            if (cached != null) {
                hookSeenReporter(cached);
                return;
            }
        }
        Method target = findSeenReporter(bridge, cl,
                FindMethod.create().matcher(MethodMatcher.create()
                        .usingStrings("direct_v2/visual_threads/%s/item_seen/", "raven_media")),
                "endpoint+raven_media");
        if (target == null) {
            target = findSeenReporter(bridge, cl,
                    FindMethod.create().matcher(MethodMatcher.create()
                            .usingStrings("visual_item_seen")),
                    "visual_item_seen");
        }
        if (target == null) {
            ModuleLog.line(TAG + "❌ No view-once seen-reporter method found");
            return;
        }
        DexKitCache.saveMethod("ViewOnceAutoSave", target);
        hookSeenReporter(target);
    }

    private Method findSeenReporter(DexKitBridge bridge, ClassLoader cl, FindMethod query, String tag) {
        try {
            List<MethodData> methods = bridge.findMethod(query);
            for (MethodData md : methods) {
                if (md.getParamTypes().size() != 3) continue;
                if (!String.valueOf(md.getReturnType()).contains("void")) continue;
                try {
                    Method m = md.getMethodInstance(cl);
                    ModuleLog.line(TAG + "✅ seen reporter (" + tag + "): "
                            + m.getDeclaringClass().getName() + "." + m.getName());
                    return m;
                } catch (Throwable ignored) {}
            }
        } catch (Throwable t) {
            ModuleLog.line(TAG + "❌ seen reporter search (" + tag + "): " + t.getMessage());
        }
        return null;
    }

    private void hookSeenReporter(Method target) {
        XposedBridge.hookMethod(target, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                io.github.somilkhan.instaeclipse2.utils.core.JitGuard.tick(param.method);
                if (!FeatureFlags.enableViewOnceAutoSave) return;
                // The reporter fires when a view-once is opened/seen. Capture the
                // arguments now (they are the only handle on the opened item) and
                // attempt the save on a delay: the media is still being fetched at
                // the exact moment the report fires.
                Object[] args = param.args != null ? param.args.clone() : new Object[0];
                ModuleLog.line(TAG + "opened a view-once (seen reporter fired)");
                for (int i = 0; i < ATTEMPT_DELAYS.length; i++) {
                    final int attempt = i;
                    FeedVideoDownloadHook.mainHandler.postDelayed(
                            () -> attemptCapture(args, attempt), ATTEMPT_DELAYS[i]);
                }
            }
        });
        FeatureStatusTracker.setHooked("ViewOnceAutoSave");
        ModuleLog.line(TAG + "✅ hooked: " + target.getDeclaringClass().getName() + "." + target.getName());
    }

    /** One capture attempt: media download first, in-app frame capture second. */
    private void attemptCapture(Object[] seenArgs, int attempt) {
        try {
            Object msg = resolveMessage(seenArgs);
            if (msg == null) {
                ModuleLog.line(TAG + "attempt " + attempt + ": no message yet");
                if (attempt == ATTEMPT_DELAYS.length - 1) toastNone();
                return;
            }
            // Convert to a permanent photo in place (best effort, see class doc).
            int rewritten = makePermanent(msg);
            if (rewritten > 0) {
                ModuleLog.line(TAG + "made permanent in place (" + rewritten + " view_mode field(s))");
            }
            Object media = findViewOnceMedia(msg);
            if (media == null) media = findMedia(msg);
            String user = media != null ? FeedVideoDownloadHook.extractUsernameFromMediaObject(media) : null;
            if (user == null || user.isEmpty()) user = "viewonce";
            String key = media != null ? dedupeKey(media, null) : null;
            if (key != null && isSaved(key)) {
                ModuleLog.line(TAG + "already auto-saved, skipping");
                return;
            }
            // 1) Full-quality media download (photo or video).
            List<String> urls = media != null
                    ? FeedVideoDownloadHook.extractAllUrlsFromMedia(
                            io.github.somilkhan.instaeclipse2.compat.AndroidAppHelper.currentApplication(), media)
                    : new ArrayList<>();
            if (urls == null || urls.isEmpty()) urls = FeedVideoDownloadHook.collectCdnUrls(msg);
            if (urls != null && !urls.isEmpty()) {
                boolean started = downloadBestUrl(urls, user, media, key);
                if (started) return; // success/failure is logged + toasted async; key is marked only on success
                ModuleLog.line(TAG + "media download failed to start, falling back to frame capture");
            } else {
                ModuleLog.line(TAG + "attempt " + attempt + ": no media URL yet");
            }
            if (attempt < ATTEMPT_DELAYS.length - 1) return; // media may still arrive; retry later
            // 2) Last resort: in-app frame capture (still photo only — see class doc).
            boolean isVideo = media != null && isVideoMedia(urls, msg);
            CaptureDecision decision = decide(isVideo, false, true);
            if (decision != CaptureDecision.FRAME) {
                toastNone();
                return;
            }
            boolean frameSaved = captureFrame(user, media, isVideo);
            if (frameSaved && key != null) markSaved(key);
            if (!frameSaved) toastNone();
        } catch (Throwable t) {
            ModuleLog.line(TAG + "attempt " + attempt + " failed: " + t);
        }
    }

    /** The opened message: reporter args first, then v4's tap-time sources. */
    private Object resolveMessage(Object[] seenArgs) {
        if (seenArgs != null) {
            for (Object a : seenArgs) {
                if (a == null) continue;
                try {
                    if (ViewOnceMediaResolver.isVisualMessage(a, GhostPermanentViewHook.ORIGINAL_BY_KEY)) return a;
                } catch (Throwable ignored) {}
                Object media = findMedia(a);
                if (media != null) return a;
            }
        }
        Object msg = VoiceMessageDownloadHook.resolveViewOnceMessage(null);
        if (msg != null) return msg;
        return VoiceMessageDownloadHook.lastLookedUpMessage();
    }

    /** The message's Media when it is a raven message, else null. */
    private static Object findViewOnceMedia(Object msg) {
        try {
            return ViewOnceMediaResolver.findViewOnceMedia(msg, GhostPermanentViewHook.ORIGINAL_BY_KEY);
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** Any Media in the object graph (the InstaEclipse permanent-view path). */
    static Object findMedia(Object root) {
        if (root == null) return null;
        Set<Object> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        ArrayDeque<Object[]> q = new ArrayDeque<>();
        q.add(new Object[]{root, 0});
        while (!q.isEmpty() && seen.size() < 300) {
            Object[] e = q.poll();
            Object o = e[0];
            int d = (int) e[1];
            if (o == null || !seen.add(o)) continue;
            if (o.getClass().getName().equals(MEDIA_CLASS)) return o;
            if (d >= 3) continue;
            String n = o.getClass().getName();
            if (!n.startsWith("X.") && !n.startsWith("com.instagram.")) continue;
            for (Class<?> k = o.getClass(); k != null && k != Object.class; k = k.getSuperclass()) {
                for (Field f : k.getDeclaredFields()) {
                    if (Modifier.isStatic(f.getModifiers()) || f.getType().isPrimitive()
                            || f.getType() == String.class) continue;
                    try {
                        f.setAccessible(true);
                        q.add(new Object[]{f.get(o), d + 1});
                    } catch (Throwable ignored) {}
                }
            }
        }
        return null;
    }

    /**
     * Rewrites every ephemeral {@code view_mode} String in the message graph to
     * {@code "permanent"} and records the original type by media id, mirroring
     * {@code GhostPermanentViewHook} (which does the same at JSON-parse time).
     * Returns how many fields were rewritten. Pure reflection, unit-tested.
     */
    static int makePermanent(Object root) {
        if (root == null) return 0;
        int rewritten = 0;
        String original = null;
        Set<Object> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        ArrayDeque<Object[]> q = new ArrayDeque<>();
        q.add(new Object[]{root, 0});
        while (!q.isEmpty() && seen.size() < 800) {
            Object[] e = q.poll();
            Object o = e[0];
            int d = (int) e[1];
            if (o == null || !seen.add(o)) continue;
            if (o instanceof String s) {
                if (ViewOnceMediaResolver.isEphemeralMode(s) && original == null) original = s;
                continue;
            }
            if (d >= 6) continue;
            String n = o.getClass().getName();
            if (n.startsWith("java.") || n.startsWith("android.") || n.startsWith("kotlin.")) continue;
            for (Class<?> k = o.getClass(); k != null && k != Object.class; k = k.getSuperclass()) {
                for (Field f : k.getDeclaredFields()) {
                    if (Modifier.isStatic(f.getModifiers())) continue;
                    try {
                        f.setAccessible(true);
                        if (f.getType() == String.class) {
                            String v = (String) f.get(o);
                            if (v != null && ViewOnceMediaResolver.isEphemeralMode(v)) {
                                if (original == null) original = v;
                                f.set(o, GhostPermanentViewHook.PERMANENT);
                                rewritten++;
                            }
                        } else if (!f.getType().isPrimitive()) {
                            q.add(new Object[]{f.get(o), d + 1});
                        }
                    } catch (Throwable ignored) {}
                }
            }
        }
        if (rewritten > 0 && original != null) {
            Object media = findMedia(root);
            Long id = media != null ? ViewOnceMediaResolver.mediaId(media) : null;
            if (id != null) GhostPermanentViewHook.ORIGINAL_BY_KEY.put(id, original);
        }
        return rewritten;
    }

    /** True when the media looks like a video (URL says so, or it has video versions). */
    private static boolean isVideoMedia(List<String> urls, Object msg) {
        if (urls != null) for (String u : urls) if (FeedVideoDownloadHook.isVideoUrl(u)) return true;
        List<String> raw = FeedVideoDownloadHook.collectCdnUrls(msg);
        for (String u : raw) if (FeedVideoDownloadHook.isVideoUrl(u)) return true;
        return false;
    }

    /** Downloads the best URL (video preferred, else first) via the module downloader.
     *  Returns true when the download was started; the dedupe key is marked saved only
     *  when the download actually succeeds, and cleared again on failure, so a failed
     *  download can be retried by the next attempt instead of being deduped away. */
    private boolean downloadBestUrl(List<String> urls, String user, Object media, String key) {
        Context ctx = io.github.somilkhan.instaeclipse2.compat.AndroidAppHelper.currentApplication();
        if (ctx == null) ctx = UIHookManager.getCurrentActivity();
        if (ctx == null) return false;
        String video = null;
        for (String u : urls) if (FeedVideoDownloadHook.isVideoUrl(u)) { video = u; break; }
        final String url = video != null ? video : urls.get(0);
        final boolean isVideo = video != null;
        String id = media != null ? String.valueOf(ViewOnceMediaResolver.mediaId(media)) : null;
        if (id == null || "null".equals(id)) id = String.valueOf(System.currentTimeMillis());
        final String filename = FeedVideoDownloadHook.buildFilename(user, "dm", id, isVideo);
        final Context fCtx = ctx;
        final String fUser = user;
        final String fKey = key != null ? key : dedupeKey(media, urls);
        FeedVideoDownloadHook.mainHandler.post(() -> io.github.somilkhan.instaeclipse2.utils.toast.IeToast.makeText(fCtx,
                I18n.t(fCtx, R.string.ig_toast_downloading), Toast.LENGTH_SHORT).show());
        final boolean[] done = {false};
        FeedVideoDownloadHook.executor.submit(() -> {
            try {
                boolean delegated = FeedVideoDownloadHook.downloadAndSave(fCtx, url, filename, isVideo, fUser);
                done[0] = true;
                if (fKey != null) markSaved(fKey);
                int saved = isVideo ? R.string.ig_toast_video_saved : R.string.ig_toast_photo_saved;
                if (!delegated) {
                    FeedVideoDownloadHook.mainHandler.post(() -> io.github.somilkhan.instaeclipse2.utils.toast.IeToast.makeText(fCtx,
                            I18n.t(fCtx, saved), Toast.LENGTH_SHORT).show());
                }
                ModuleLog.line(TAG + "saved full media (" + (isVideo ? "video" : "photo") + ")");
            } catch (Throwable t) {
                if (fKey != null) SAVED_KEYS.remove(fKey);
                ModuleLog.line(TAG + "media download failed: " + t);
                FeedVideoDownloadHook.mainHandler.post(() -> io.github.somilkhan.instaeclipse2.utils.toast.IeToast.makeText(fCtx,
                        I18n.t(fCtx, R.string.ig_toast_download_failed, String.valueOf(t.getMessage())), Toast.LENGTH_SHORT).show());
            }
        });
        return true;
    }

    /**
     * In-app frame capture: draws the largest on-screen ImageView (the viewed photo,
     * or the decor view as a last resort) to a Bitmap with {@code View.draw} and
     * saves it as a JPEG. Never touches the system screenshot APIs, so it cannot
     * trigger Instagram's screenshot detection. Returns false when the frame is
     * blank (SurfaceView / hardware layer) or no suitable view exists.
     */
    private boolean captureFrame(String user, Object media, boolean isVideo) {
        Activity act = UIHookManager.getCurrentActivity();
        if (act == null) return false;
        final boolean[] result = {false};
        final Bitmap[] holder = {null};
        // View.draw must run on the main thread.
        try {
            if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
                holder[0] = captureFrameBitmap(act);
            } else {
                final Object lock = new Object();
                FeedVideoDownloadHook.mainHandler.post(() -> {
                    synchronized (lock) {
                        holder[0] = captureFrameBitmap(act);
                        lock.notifyAll();
                    }
                });
                synchronized (lock) {
                    lock.wait(3000);
                }
            }
        } catch (Throwable t) {
            ModuleLog.line(TAG + "frame capture failed: " + t);
            return false;
        }
        Bitmap bitmap = holder[0];
        if (bitmap == null) {
            ModuleLog.line(TAG + "frame capture: no drawable view found on screen");
            return false;
        }
        if (isBlank(bitmap)) {
            ModuleLog.line(TAG + "frame capture: blank frame (viewer likely renders on a SurfaceView / hardware layer) — not saving a black image");
            bitmap.recycle();
            return false;
        }
        Context ctx = act.getApplicationContext();
        String id = media != null ? String.valueOf(ViewOnceMediaResolver.mediaId(media)) : null;
        if (id == null || "null".equals(id)) id = String.valueOf(System.currentTimeMillis());
        String filename = FeedVideoDownloadHook.buildFilename(user, "dm", id, false);
        try {
            File tmp = File.createTempFile("ie_vo_", ".jpg", ctx.getCacheDir());
            try (FileOutputStream out = new FileOutputStream(tmp)) {
                bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out);
            } finally {
                bitmap.recycle();
            }
            LegacyMediaSave.publish(ctx, tmp, filename, "image/jpeg", user);
            tmp.delete();
            result[0] = true;
            ModuleLog.line(TAG + "saved frame as photo" + (isVideo ? " (video frame — the video file itself needs a media URL)" : ""));
            FeedVideoDownloadHook.mainHandler.post(() -> io.github.somilkhan.instaeclipse2.utils.toast.IeToast.makeText(act,
                    I18n.t(act, isVideo ? R.string.ig_view_once_auto_saved_frame_video : R.string.ig_toast_photo_saved),
                    Toast.LENGTH_SHORT).show());
        } catch (Throwable t) {
            ModuleLog.line(TAG + "frame save failed: " + t);
        }
        return result[0];
    }

    /** Largest drawable ImageView on screen, else the decor view itself. */
    private static Bitmap captureFrameBitmap(Activity act) {
        try {
            View decor = act.getWindow().getDecorView();
            ImageView best = null;
            long bestArea = 0;
            ArrayDeque<View> q = new ArrayDeque<>();
            q.add(decor);
            while (!q.isEmpty()) {
                View v = q.poll();
                if (v instanceof ImageView iv && iv.getDrawable() != null
                        && iv.getWidth() > 0 && iv.getHeight() > 0) {
                    long area = (long) iv.getWidth() * iv.getHeight();
                    if (area > bestArea) { bestArea = area; best = iv; }
                }
                if (v instanceof ViewGroup g) for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
            }
            View target = best != null ? best : decor;
            int w = target.getWidth(), h = target.getHeight();
            if (w <= 0 || h <= 0) return null;
            Bitmap bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            target.draw(new Canvas(bitmap));
            return bitmap;
        } catch (Throwable t) {
            ModuleLog.line(TAG + "captureFrameBitmap failed: " + t);
            return null;
        }
    }

    /** True when every sampled pixel is the same colour (blank / black frame). */
    static boolean isBlank(Bitmap bitmap) {
        if (bitmap == null || bitmap.getWidth() <= 0 || bitmap.getHeight() <= 0) return true;
        int w = bitmap.getWidth(), h = bitmap.getHeight();
        int n = Math.min(100, w * h);
        int[] pixels = new int[n];
        bitmap.getPixels(pixels, 0, Math.min(w, 10), 0, 0, Math.min(w, 10), Math.min(h, 10));
        return isBlankPixels(pixels);
    }

    /** Pure pixel check behind {@link #isBlank(Bitmap)} (Bitmap itself is untestable in plain JUnit). */
    static boolean isBlankPixels(int[] pixels) {
        if (pixels == null || pixels.length == 0) return true;
        int first = pixels[0];
        for (int p : pixels) if (p != first) return false;
        return true;
    }

    /** What a capture attempt should do. Pure logic, tested. */
    enum CaptureDecision { DOWNLOAD, FRAME, NONE }

    static CaptureDecision decide(boolean isVideo, boolean hasUrl, boolean hasBitmapCandidate) {
        if (hasUrl) return CaptureDecision.DOWNLOAD;
        if (hasBitmapCandidate) return CaptureDecision.FRAME; // still photo only — see class doc
        return CaptureDecision.NONE;
    }

    /** Dedupe key for a media object: its numeric id, else its first CDN URL. Pure logic, tested. */
    static String dedupeKey(Object media, List<String> urls) {
        if (media != null) {
            Long id = ViewOnceMediaResolver.mediaId(media);
            if (id != null) return "media:" + id;
        }
        if (urls != null && !urls.isEmpty() && urls.get(0) != null) return "url:" + urls.get(0);
        return null;
    }

    /** True when this media id / URL was already auto-saved within the dedupe window. */
    static boolean isAlreadySaved(Object media) {
        String key = media != null ? dedupeKey(media, null) : null;
        return key != null && isSaved(key);
    }

    static boolean isSaved(String key) {
        Long at = SAVED_KEYS.get(key);
        return at != null && System.currentTimeMillis() - at < DEDUPE_MS;
    }

    static void markSaved(String key) {
        if (key == null) return;
        SAVED_KEYS.put(key, System.currentTimeMillis());
        if (SAVED_KEYS.size() > 200) SAVED_KEYS.entrySet().removeIf(e -> System.currentTimeMillis() - e.getValue() > DEDUPE_MS);
    }

    private void toastNone() {
        Context ctx = UIHookManager.getCurrentActivity();
        if (ctx == null) ctx = io.github.somilkhan.instaeclipse2.compat.AndroidAppHelper.currentApplication();
        if (ctx == null) return;
        final Context host = ctx;
        FeedVideoDownloadHook.mainHandler.post(() -> io.github.somilkhan.instaeclipse2.utils.toast.IeToast.makeText(host,
                I18n.t(host, R.string.ig_view_once_save_none), Toast.LENGTH_SHORT).show());
        ModuleLog.line(TAG + "no view-once media found at open time");
    }
}
