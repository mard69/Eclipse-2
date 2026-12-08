package io.github.somilkhan.instaeclipse2.mods.media;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.Toast;


import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import io.github.somilkhan.instaeclipse2.R;
import io.github.somilkhan.instaeclipse2.mods.ghost.GhostPermanentViewHook;
import io.github.somilkhan.instaeclipse2.mods.ui.UIHookManager;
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
 * {@code "raven_media"}; on IG 457 it resolves to {@code X.05tf.HCv}). The trigger
 * lives in {@code GhostViewOnceHook}'s own callback (see {@link #onSeenReporter}):
 * a single callback's afterHook always runs even when its beforeHook blocked the
 * report, while a second, separate hook on the same method never runs at all in
 * that case under this module's libxposed bridge — which is why v5 did nothing
 * on-device when "Hide View Once Opened" was on, even though the screenshot
 * bypass (a different method) kept working.
 *
 * What happens on open, in order:
 * <ol>
 *   <li>The opened message is resolved from the reporter arguments ONLY when an
 *       argument itself verifies as a view-once message (v9 strict gate). The
 *       reporter carries no message object, so the old lookup-cache fallback
 *       could hand back a reel or a normal DM video seen nearby — that is the
 *       random-video bug, and the cache is no longer consulted at all.</li>
 *   <li>The full-quality media is downloaded (Media URLs first — from the
 *       verified Media object only), through {@link FeedVideoDownloadHook#downloadAndSave}.</li>
 *   <li>Only if no media URL can be found after retries does the hook fall back
 *       to an in-app capture — and only for a verified view-once PHOTO, only
 *       when a large image is actually on screen. Never for a video, never
 *       for an unverified message, never a picture of the feed/thread list.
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
 * photo. The new switch {@code enableViewOnceAutoSave} is off by default and
 * never turns itself on — the user enables it in settings. Notifications are
 * deliberately quiet: the only feedback is a single short "saved" toast on
 * success; nothing is shown while downloading or when a save fails (failures
 * go to the module log only). No permanent conversion is done here — the
 * "convert to a permanent photo" idea was dropped by the user; the existing
 * "Unlock View-Once/Twice" (permanentViewMode) switch still offers that
 * separately, untouched by this hook.
 */
public class ViewOnceAutoSaveHook {

    private static final String TAG = "(IE|ViewOnceAuto) ";
    /** Delays (ms) after the seen report at which a capture is attempted. */
    private static final int[] ATTEMPT_DELAYS = {600, 1800, 4000};
    /** A media id / URL is not saved twice within this window. */
    private static final long DEDUPE_MS = 10 * 60 * 1000L;

    /** Saved keys (media id or CDN URL) → save time, for the once-per-media guard. */
    private static final Map<String, Long> SAVED_KEYS = new ConcurrentHashMap<>();

    /**
     * v8: auto-save is on when the user turned on the auto-save switch OR the
     * permanent-save switch ("Unlock View-Once/Twice"). One switch is the
     * permanent save: turning it on keeps the photo in the chat AND saves
     * the full media file, so it must also drive this trigger. Neither
     * switch ever turns itself on — both are OFF by default.
     */
    static boolean autoSaveEnabled() {
        return FeatureFlags.enableViewOnceAutoSave || FeatureFlags.permanentViewMode;
    }

    /**
     * Entry point called from {@link io.github.somilkhan.instaeclipse2.mods.ghost.GhostViewOnceHook}'s
     * callback on the same seen-reporter method (v6).
     *
     * <p>Why the trigger lives there and NOT in this class's own hook: v5 hooked the same
     * method ({@code X.05tf.HCv} on IG 457) with a second, separate callback, assuming its
     * afterHook would run "whether or not the ghost hook blocks the report". That is legacy
     * Xposed semantics and it is FALSE under this module's libxposed compat bridge
     * ({@code XposedBridge.invoke}): each callback is its own chain intercept, and when
     * {@code GhostViewOnceHook}'s beforeHook calls {@code setResult(null)} (isGhostViewOnce
     * on — the user runs ghost mode), its intercept never calls {@code chain.proceed()}, so
     * every hook registered after it on the same method — including v5's auto-save
     * afterHook — never executes at all. The screenshot bypass kept working because it
     * hooks a different method ({@code X.07WF.GKZ}); the menu row is a different hook
     * again. A single callback's afterHook, by contrast, is always executed by
     * {@code invoke()} even when its own beforeHook returned early — so the auto-save
     * trigger must share GhostViewOnceHook's callback. This class therefore installs
     * no hook of its own; {@code GhostViewOnceHook} calls this method from its afterHook.
     */
    public static void onSeenReporter(Object[] args) {
        // v6 diagnostics: log every fire, with the reporter argument types — the
        // seen reporter carries no message object (its params are not the message
        // class X.02wO), so knowing what the args actually are is what lets a
        // later fix resolve the message. A silent return here (switch off) used
        // to be indistinguishable from "reporter never fired".
        StringBuilder argTypes = new StringBuilder();
        if (args != null) for (Object a : args)
            argTypes.append(a == null ? "null" : a.getClass().getName()).append(',');
        ModuleLog.line(TAG + "seen reporter fired (autoSave=" + FeatureFlags.enableViewOnceAutoSave
                + " permanent=" + FeatureFlags.permanentViewMode
                + " args=[" + argTypes + "])");
        FeatureStatusTracker.setHooked("ViewOnceAutoSave");
        if (!autoSaveEnabled()) return;
        // The reporter fires when a view-once is opened/seen. Capture the
        // arguments now (they are the only handle on the opened item) and
        // attempt the save on a delay: the media is still being fetched at
        // the exact moment the report fires.
        Object[] captured = args != null ? args.clone() : new Object[0];
        ModuleLog.line(TAG + "opened a view-once (seen reporter fired)");
        for (int i = 0; i < ATTEMPT_DELAYS.length; i++) {
            final int attempt = i;
            FeedVideoDownloadHook.mainHandler.postDelayed(
                    () -> attemptCapture(captured, attempt), ATTEMPT_DELAYS[i]);
        }
    }

    /** One capture attempt: media download first, in-app frame capture second.
     *  v9 STRICT gate: nothing is saved unless the resolved message is PROVEN to be a
     *  view-once DM message (see {@link #downloadableViewOnceMedia}). A message that
     *  cannot be tied to the current reporter invocation is skipped on EVERY attempt —
     *  never a cached message, never a frame of whatever is on screen. That is the
     *  feed-reel bug: the old code fell back to a 15-second lookup cache and, on the
     *  last attempt, to a frame capture, so a reel / normal DM video seen around the
     *  same time was downloaded into the Eclipse 2 folder as if it were a view-once. */
    private static void attemptCapture(Object[] seenArgs, int attempt) {
        try {
            Object msg = resolveMessage(seenArgs);
            if (msg == null) {
                // v9: no verified view-once message for THIS reporter invocation.
                // Do not guess from a cache and do not photograph the screen — a
                // reel or feed post open at the same time is not a view-once.
                logSkipped("no verified view-once message");
                return;
            }
            Object media = downloadableViewOnceMedia(msg);
            if (media == null) {
                // v9: the resolved message is NOT a verified view-once message
                // (normal DM photo/video, feed post, reel, story). Skip — and
                // never frame-capture it: the frame would be that other content.
                logSkipped("resolved message is not a verified view-once");
                return;
            }
            logDiag("attempt " + attempt + ": message verified, media verified");
            String user = media != null ? FeedVideoDownloadHook.extractUsernameFromMediaObject(media) : null;
            if (user == null || user.isEmpty()) user = "viewonce";
            String key = media != null ? dedupeKey(media, null) : null;
            if (key != null && isSaved(key)) {
                ModuleLog.line(TAG + "already auto-saved, skipping");
                logDiag("attempt " + attempt + ": already saved, skipping");
                return;
            }
            // 1) Full-quality media download (photo or video) — URLs from the
            // verified media object ONLY. v9: no collectCdnUrls(msg) fallback —
            // that scans the whole message graph, and for a thread-level message
            // it can hand back a reel's video URL instead of this photo's.
            List<String> urls = media != null
                    ? FeedVideoDownloadHook.extractAllUrlsFromMedia(
                            io.github.somilkhan.instaeclipse2.compat.AndroidAppHelper.currentApplication(), media)
                    : new ArrayList<>();
            if (urls != null && !urls.isEmpty()) {
                logDiag("attempt " + attempt + ": verified media urls=" + urls.size());
                boolean started = downloadBestUrl(urls, user, media, key);
                if (started) {
                    logDiag("attempt " + attempt + ": download started");
                    return; // outcome is logged async; key is marked in-flight at start
                }
                ModuleLog.line(TAG + "media download failed to start, falling back to frame capture");
                logDiag("attempt " + attempt + ": download failed to start");
            } else {
                ModuleLog.line(TAG + "attempt " + attempt + ": no media URL yet");
                logDiag("attempt " + attempt + ": verified media, no URLs yet");
            }
            if (attempt < ATTEMPT_DELAYS.length - 1) return; // media may still arrive; retry later
            // 2) Last resort: in-app frame capture — verified view-once PHOTO only.
            // v9: never frame-capture a video (decide() returns NONE for video),
            // and require a large image on screen so a closed viewer can never
            // save a picture of the thread/feed list as if it were the photo.
            boolean isVideo = media != null && isVideoMedia(urls);
            CaptureDecision decision = decide(isVideo, false, true);
            if (decision != CaptureDecision.FRAME) {
                ModuleLog.line(TAG + "no view-once media found at open time");
                logDiag("attempt " + attempt + ": no frame capture (video=" + isVideo + ")");
                return;
            }
            boolean frameSaved = captureFrame(user, media, isVideo, true);
            logDiag("attempt " + attempt + ": frame capture saved=" + frameSaved);
            if (frameSaved && key != null) markSaved(key);
        } catch (Throwable t) {
            ModuleLog.line(TAG + "attempt " + attempt + " failed: " + t);
        }
    }

    /**
     * The opened message: ONLY an argument of the seen reporter that itself
     * verifies as a view-once message (its media is tied to an ephemeral
     * view_mode, or to an id the permanent-view hook recorded as originally
     * ephemeral). v9: the reporter carries no message object, so the old code
     * accepted ANY argument with a Media in its graph and then fell back to a
     * 15-second lookup cache — both hand back whatever media was seen most
     * recently (a reel, a normal DM video), which is exactly the random-video
     * bug. No cache, no "any Media" fallback: unverifiable means skip.
     */
    private static Object resolveMessage(Object[] seenArgs) {
        if (seenArgs != null) {
            for (Object a : seenArgs) {
                if (a == null) continue;
                boolean verified = false;
                try {
                    verified = ViewOnceMediaResolver.findViewOnceMedia(a, GhostPermanentViewHook.ORIGINAL_BY_KEY) != null;
                } catch (Throwable ignored) {}
                // v9 item-2 diagnostic: proves on-device whether the reporter
                // args carry the raven at all. Class simple names only.
                logDiag("resolve arg=" + a.getClass().getSimpleName() + " verified=" + verified);
                if (verified) return a;
            }
        }
        logDiag("resolve: no reporter arg verified as a view-once");
        return null;
    }

    /** The message's Media when it is a raven message, else null. */
    private static Object findViewOnceMedia(Object msg) {
        try {
            return ViewOnceMediaResolver.findViewOnceMedia(msg, GhostPermanentViewHook.ORIGINAL_BY_KEY);
        } catch (Throwable ignored) {
            return null;
        }
    }

    /**
     * v9 STRICT gate: the media of a resolved message ONLY when the message
     * is PROVEN to be a view-once message — its Media is tied to an ephemeral
     * view_mode on the same raven wrapper, or to an id the permanent-view hook
     * recorded as originally ephemeral. No fallback to "any Media in the graph":
     * the old isVisualMessage → findMedia() path accepted any VisualMessage
     * model (every normal DM photo/video is one) and any feed reel, and saved
     * it as if it were a view-once. A feed reel, story, normal DM photo/video
     * or stale cached message returns null here, always.
     * Package-private for tests.
     */
    static Object downloadableViewOnceMedia(Object msg) {
        if (msg == null) return null;
        return findViewOnceMedia(msg);
    }

    /** Skip log, visible both in the module log and in adb logcat (the log
     *  mirror is empty on LSPatch-signed Instagram). No contents/URLs/ids. */
    private static void logSkipped(String reason) {
        ModuleLog.line(TAG + "skipped: " + reason);
        logDiag("skipped: " + reason);
    }

    /** v9 item-2 diagnostic: every step of a capture attempt is mirrored to
     *  adb logcat as android.util.Log.i, because the in-app Logs tab is empty
     *  on LSPatch-signed Instagram. The log lines below are the whole proof
     *  chain on-device: reporter fired -> message verified? -> media verified?
     *  -> URLs found? -> download started / saved? Arg class names and counts
     *  only — never contents, URLs, tokens or ids. */
    private static void logDiag(String msg) {
        try {
            android.util.Log.i("Eclipse2", "ViewOnceAuto " + msg);
        } catch (Throwable ignored) {}
    }

    /** True when the media looks like a video — judged ONLY from the verified
     *  media's own URLs. v9: never from a whole-graph CDN scan, which could
     *  pick up a reel's video URL next to this photo. */
    private static boolean isVideoMedia(List<String> urls) {
        if (urls != null) for (String u : urls) if (FeedVideoDownloadHook.isVideoUrl(u)) return true;
        return false;
    }

    /** Downloads the best URL (video preferred, else first) via the module downloader.
     *  Returns true when the download was started; the dedupe key is marked in-flight
     *  at start (v9: the three attempts are scheduled up front, so without this the
     *  same file could be downloaded three times) and cleared again on failure, so a
     *  failed download can be retried by the next attempt instead of being deduped away. */
    private static boolean downloadBestUrl(List<String> urls, String user, Object media, String key) {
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
        // Quiet by design (v5): no "Downloading..." toast — the only feedback
        // is the single short "saved" toast on success, nothing on failure.
        // v9: mark the key in-flight NOW. The three capture attempts are all
        // scheduled up front, and the key used to be marked only on async
        // success — so attempts 2 and 3 could each start a second download of
        // the same file. The failure path below clears the key again, so a
        // failed download can still be retried.
        if (fKey != null) markSaved(fKey);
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
                logDiag("download saved (" + (isVideo ? "video" : "photo") + ")");
            } catch (Throwable t) {
                if (fKey != null) SAVED_KEYS.remove(fKey);
                ModuleLog.line(TAG + "media download failed: " + t);
                logDiag("download failed");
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
    private static boolean captureFrame(String user, Object media, boolean isVideo, boolean requireImageView) {
        Activity act = UIHookManager.getCurrentActivity();
        // v7 (ChatGPT fix #4): a missing foreground activity used to fail silently.
        if (act == null) {
            ModuleLog.line(TAG + "frame capture: no foreground activity, skipping");
            return false;
        }
        final boolean[] result = {false};
        final Bitmap[] holder = {null};
        // View.draw must run on the main thread.
        try {
            if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
                holder[0] = captureFrameBitmap(act, requireImageView);
            } else {
                final Object lock = new Object();
                FeedVideoDownloadHook.mainHandler.post(() -> {
                    synchronized (lock) {
                        holder[0] = captureFrameBitmap(act, requireImageView);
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
            // One quiet confirmation on success (the only toast this hook shows).
            FeedVideoDownloadHook.mainHandler.post(() -> io.github.somilkhan.instaeclipse2.utils.toast.IeToast.makeText(act,
                    I18n.t(act, isVideo ? R.string.ig_view_once_auto_saved_frame_video : R.string.ig_toast_photo_saved),
                    Toast.LENGTH_SHORT).show());
        } catch (Throwable t) {
            ModuleLog.line(TAG + "frame save failed: " + t);
        }
        return result[0];
    }

    /** Largest drawable ImageView on screen, else the decor view itself.
     *  When {@code requireImageView} is true (v6: frame capture without a resolved
     *  message), the decor fallback is refused and the image must cover at least
     *  a quarter of the screen — otherwise the viewer has already closed and the
     *  capture would save a picture of the DM thread list as if it were the photo. */
    private static Bitmap captureFrameBitmap(Activity act, boolean requireImageView) {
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
            if (requireImageView) {
                long screenArea = (long) Math.max(1, decor.getWidth()) * Math.max(1, decor.getHeight());
                if (best == null || !isLargeEnough(bestArea, screenArea)) {
                    ModuleLog.line(TAG + "frame capture: no large image on screen (viewer may already be closed) — not saving the thread list");
                    return null;
                }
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

    /** True when an image covers at least a quarter of the screen (v6 guard: a
     *  small image is an avatar/thumbnail, not the opened view-once photo). Pure logic, tested. */
    static boolean isLargeEnough(long area, long screenArea) {
        return screenArea > 0 && area * 4 >= screenArea;
    }

    /** What a capture attempt should do. Pure logic, tested.
     *  v9: a video with no URL gets NONE — never frame-capture a video. A
     *  still frame is not the video, and capturing one is how unrelated
     *  on-screen content used to get saved as if it were the view-once. */
    enum CaptureDecision { DOWNLOAD, FRAME, NONE }

    static CaptureDecision decide(boolean isVideo, boolean hasUrl, boolean hasBitmapCandidate) {
        if (hasUrl) return CaptureDecision.DOWNLOAD;
        if (isVideo) return CaptureDecision.NONE; // never frame-capture a video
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


}
