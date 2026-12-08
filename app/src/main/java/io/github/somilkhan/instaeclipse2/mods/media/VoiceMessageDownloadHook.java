package io.github.somilkhan.instaeclipse2.mods.media;

import android.app.Activity;
import android.content.Context;

import org.luckypray.dexkit.DexKitBridge;
import org.luckypray.dexkit.query.FindMethod;
import org.luckypray.dexkit.query.matchers.MethodMatcher;
import org.luckypray.dexkit.result.MethodData;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import io.github.somilkhan.instaeclipse2.compat.XC_MethodHook;
import io.github.somilkhan.instaeclipse2.compat.XposedBridge;
import io.github.somilkhan.instaeclipse2.R;
import io.github.somilkhan.instaeclipse2.utils.feature.FeatureFlags;
import io.github.somilkhan.instaeclipse2.utils.feature.FeatureStatusTracker;
import io.github.somilkhan.instaeclipse2.utils.i18n.I18n;
import io.github.somilkhan.instaeclipse2.utils.log.ModuleLog;

/**
 * Download voice messages from the DM long-press menu (#223), and — since
 * v11 — the whole InstaEclipse 0.8.2 view-once save system, copied whole.
 *
 * <p>How a view-once photo saves in v11 (exactly like InstaEclipse 0.8.2,
 * verified by decompiling that APK): there is NO dedicated "Download view
 * once" row and NO view-once download switch. {@link
 * io.github.somilkhan.instaeclipse2.mods.ghost.GhostPermanentViewHook}
 * rewrites {@code view_mode} "once"/"replayable" to the literal string
 * "permanent" at JSON-parse time (only for unconsumed media), so Instagram
 * itself treats the message as a permanent DM photo and builds its NORMAL
 * long-press menu — including its native Save row ({@code SAVE_MEDIA}).
 * {@link io.github.somilkhan.instaeclipse2.mods.ghost.GhostEphemeralKeepHook}
 * blocks the vanish-delete, the "mark_ephemeral_item_ranges_viewed" server
 * ping and zeroes future expiry timestamps, and {@link
 * io.github.somilkhan.instaeclipse2.mods.ghost.ViewOnceBadgeHook} swaps
 * "permanent" back to the original mode in the UI props constructor so the
 * badge still says view-once. This class then intercepts the native
 * {@code SAVE_MEDIA} tap in the action dispatcher (below): it takes the
 * message object from the dispatch args, {@code mediaOf()} BFS-finds its
 * {@code com.instagram.feed.media.Media} (depth &le; 3, &le; 300 nodes) and
 * {@code downloadDmMedia()} downloads the largest image to
 * {@code <sender>_dm_<mediaId>.jpg} and consumes the tap, so IG's own Save
 * never runs. It needs BOTH "Unlock View-Once/Twice"
 * ({@code permanentViewMode}) AND "Download DM Photos &amp; Videos"
 * ({@code enableDmMediaDownload}) ON — the permanent rewrite alone only
 * makes the Save row appear; the interception is what writes the file.
 *
 * <p>Removed in v11 ("remove our technique"): the dedicated long-press
 * "Download view once" row (v1–v4 — the menu factory on IG 457/458 carries
 * no message object, so the row never appeared on-device), the auto-save on
 * open (v5–v10 — the seen reporter carries no message object and the lookup
 * cache handed back feed reels in v8), and the whole-graph
 * {@code ViewOnceMediaResolver} path (deleted with it). The URL is resolved
 * at TAP time from the dispatcher message object, after the photo has been
 * opened and its Media is fully loaded — never at menu time.
 *
 * <p>Not ported from InstaEclipse: its {@code actionName()} declaring-class
 * comparison (Eclipse v7 already fixed that correctly — keep the v7 fix);
 * its voice/sticker-only {@code downloadUrl()}; its Compose proxy tap path.
 *
 * - The menu is built by the static factory of the named class MessageActionsViewModel; its
 *   main action list is a List&lt;LongPressActionData&gt; argument. We append a row built like IG's own
 *   helper (new LongPressActionData(null, style, action, null, null, icon, null, label, ...)),
 *   carried by the action enum value named SAVE_MEDIA (not used in the DM long-press list).
 * - The long-pressed message comes from the message lookup in the class using
 *   ": null_direct_message" (X.0BVY on 452); we keep the last one returned.
 * - Taps of every DM menu renderer end in the dispatcher using
 *   "DirectReportDailyPromptInteractor.reportDailyPrompt" (X.0RAg.A06), which receives the
 *   action and the message; SAVE_MEDIA on a voice message is consumed and downloaded.
 * - Audio URL: the message's AudioInfoIntf (found through its fields / Media) mapped by IG's
 *   serializer (static AudioInfoIntf -> Map using "audio_src_expiration_timestamp_us" +
 *   "waveform_sampling_frequency_hz") &rarr; "audio_src".
 */
public class VoiceMessageDownloadHook {

    private static final String TAG = "(IE|VoiceDL) ";
    private static final String VIEW_MODEL = "com.instagram.direct.messagethread.messageactions.model.MessageActionsViewModel";
    private static final String ACTION_DATA = "com.instagram.direct.messagethread.interaction.longpressaction.LongPressActionData";
    private static final String AUDIO_INFO = "com.instagram.api.schemas.AudioInfoIntf";
    private static final String MEDIA = "com.instagram.feed.media.Media";
    // Row carrier: an action IG fully wires (click → dispatch) but never offers on voice messages.
    private static final String CARRIER = "COPY_TEXT";
    // Translate row carrier: a staff-only action every menu renderer dispatches but that never
    // appears for normal users, so the action alone identifies our tap (COPY_TEXT would be
    // indistinguishable from IG's own Copy row on text messages).
    private static final String TRANSLATE_CARRIER = "DEBUG";
    private static volatile Object lastMessage;
    private static volatile long lastMessageAt;
    private static Class<?> messageClass;
    private static Class<?> audioInfoClass;
    private static Method audioMapper;
    private static Object saveMediaAction;

    public void install(DexKitBridge bridge, ClassLoader cl) {
        try {
            audioInfoClass = cl.loadClass(AUDIO_INFO);
            for (MethodData md : bridge.findMethod(FindMethod.create().matcher(MethodMatcher.create()
                    .usingStrings("audio_src_expiration_timestamp_us", "waveform_sampling_frequency_hz")
                    .returnType("java.util.Map")))) {
                Method m = md.getMethodInstance(cl);
                if (Modifier.isStatic(m.getModifiers()) && m.getParameterCount() == 1
                        && m.getParameterTypes()[0] == audioInfoClass) { audioMapper = m; break; }
            }

            // message lookup → remember the long-pressed message
            int lookups = 0;
            for (MethodData md : bridge.findMethod(FindMethod.create().matcher(MethodMatcher.create()
                    .usingStrings(": null_direct_message")))) {
                Class<?> owner = md.getMethodInstance(cl).getDeclaringClass();
                messageClass = md.getMethodInstance(cl).getReturnType();
                for (Method m : owner.getDeclaredMethods()) {
                    if (!Modifier.isStatic(m.getModifiers()) || m.getReturnType() != messageClass) continue;
                    XposedBridge.hookMethod(m, new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) { io.github.somilkhan.instaeclipse2.utils.core.JitGuard.tick(param.method);
                            if (param.getResult() != null) {
                                lastMessage = param.getResult();
                                lastMessageAt = System.currentTimeMillis();
                            }
                        }
                    });
                    lookups++;
                }
                break;
            }

            // menu factory → add our row for voice messages
            Class<?> vm = cl.loadClass(VIEW_MODEL);
            Class<?> data = cl.loadClass(ACTION_DATA);
            Constructor<?> dataCtor = null;
            for (Constructor<?> c : data.getDeclaredConstructors()) if (c.getParameterCount() == 11) dataCtor = c;
            final Constructor<?> ctor = dataCtor;
            if (ctor != null) {
                for (Object v : ctor.getParameterTypes()[2].getEnumConstants())
                    if (CARRIER.equals(((Enum<?>) v).name())) saveMediaAction = v;
            }
            int factories = 0;
            for (Method m : vm.getDeclaredMethods()) {
                if (!Modifier.isStatic(m.getModifiers()) || m.getReturnType() != vm) continue;
                XposedBridge.hookMethod(m, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) { io.github.somilkhan.instaeclipse2.utils.core.JitGuard.tick(param.method);
                        // v7 (ChatGPT fix #5): logcat line for adb debugging — the log
                        // mirror is empty on LSPatch-signed Instagram, so this goes to
                        // android.util.Log directly. Arg types + list sizes only: no
                        // message contents, URLs, tokens or account ids.
                        try {
                            android.util.Log.i("Eclipse2", "Menu factory invoked args=" + describeFactoryArgs(param.args));
                        } catch (Throwable ignored) {}
                        if ((!FeatureFlags.enableVoiceDownload && !FeatureFlags.translateMessages && !FeatureFlags.bulkUnsend) || ctor == null) {
                            // v4 diagnostic: this used to return silently, so a switched-off
                            // feature or a missing 11-param LongPressActionData constructor
                            // looked identical to "the hook never fired". Log the reason.
                            ModuleLog.line(TAG + "menu hook: skipped (voice=" + FeatureFlags.enableVoiceDownload + " translate=" + FeatureFlags.translateMessages + " bulk=" + FeatureFlags.bulkUnsend + " ctor=" + (ctor != null) + ")");
                            return;
                        }
                        // The long-pressed message: prefer the factory's own arguments — the
                        // ": null_direct_message" lookup hook does not fire for every message
                        // kind, and a visual message can reach this menu with the 15 s cache
                        // empty/stale — falling back to the cached lookup.
                        // v4: on IG 457/458 the factory (MessageActionsViewModel#A00) carries
                        // NO message object at all — its parameters are Context, PointF, Rect,
                        // session, a MessageIdentifier and scalars plus three Lists — so
                        // messageFromArgs cannot succeed once messageClass is known, and the
                        // row depends entirely on the lookup cache. That is why v3 still
                        // showed no row: its "message from factory args" fix was a no-op on
                        // the target IG versions. The row below therefore no longer requires
                        // a captured message; the message is resolved at tap time instead.
                        Object msg = messageFromArgs(param.args);
                        String msgSrc = msg != null ? "args" : "none";
                        if (msg == null) { msg = recentMessage(); if (msg != null) msgSrc = "cache"; }
                        // List inventory (logged): A00 takes three Lists on 457/458, and
                        // stopping at the first one could miss the actions list.
                        int listArgs = 0;
                        StringBuilder listInfo = new StringBuilder();
                        for (Object a : param.args) {
                            if (a instanceof List<?> l) {
                                listArgs++;
                                listInfo.append("[").append(l.size()).append(":");
                                if (!l.isEmpty()) listInfo.append(l.get(0).getClass().getSimpleName());
                                listInfo.append("]");
                            }
                        }
                        String url = FeatureFlags.enableVoiceDownload && msg != null ? audioUrl(msg) : null;
                        // Translate (like comments): hand a text message to the user's translator app.
                        String text = FeatureFlags.translateMessages && url == null && msg != null ? messageText(msg) : null;
                        ModuleLog.line(TAG + "menu: message=" + (msg != null) + " msgSrc=" + msgSrc + " voice=" + (url != null) + " text=" + (text != null) + " lists=" + listArgs + listInfo);
                        // Target list: the one holding IG's visual row if there is one,
                        // else the first actions list. (v3 took the first matching list,
                        // which on 457/458 need not be the displayed actions list.)
                        int targetList = -1;
                        for (int i = 0; i < param.args.length; i++) {
                            if (!(param.args[i] instanceof List<?> list) || list.isEmpty() || !listHasData(list, data)) continue;
                            if (targetList < 0) targetList = i;
                            if (hasRow(list, "REPORT_BUG_FOR_VISUAL_MEDIA")) { targetList = i; break; }
                        }
                        if (targetList < 0) return;
                        for (int i = 0; i < param.args.length; i++) {
                            if (i != targetList) continue;
                            if (!(param.args[i] instanceof List<?> list) || list.isEmpty() || !listHasData(list, data)) continue;
                            if (url == null && text == null) {
                                if (msg != null && FeatureFlags.enableVoiceDownload) dumpTypes(msg);
                                return;
                            }
                            // style template: a regular action row (the first item is the
                            // non-clickable timestamp header)
                            Object template = list.get(0);
                            for (Object r : list) {
                                String an = actionName(r);
                                if ("FORWARD".equals(an) || "REPLY".equals(an) || "PIN".equals(an) || "UNPIN".equals(an)) { template = r; break; }
                            }
                            Context c = param.args[0] instanceof Context cc ? cc : null;
                            List<Object> copy = new ArrayList<>(list);
                            if (url != null || text != null) {
                                Object row = url != null
                                        ? buildRow(ctor, template, c, downloadLabel(), "instagram_download_outline_24", CARRIER)
                                        : buildRow(ctor, template, c, translateLabel(), "instagram_translate_pano_outline_24", TRANSLATE_CARRIER);
                                if (row != null) {
                                    copy.add(row);
                                    if (url != null) {
                                        wireRowWhenShown(downloadLabel(), act -> startDownload(act, url));
                                    } else {
                                        pendingText = text;
                                        wireRowWhenShown(translateLabel(), act -> translate(act));
                                    }
                                }
                            }
                            // v11 (InstaEclipse whole copy): NO dedicated "Download view
                            // once" row is added here any more. A permanent-converted
                            // view-once gets IG's own native Save row from the factory
                            // itself, and its tap is intercepted in the dispatcher
                            // below (enableDmMediaDownload + SAVE_MEDIA).
                            if (copy.size() > list.size()) param.args[i] = copy;
                            return;
                        }
                    }

                });
                factories++;
            }

            // tap dispatcher
            int dispatchers = 0;
            for (MethodData md : bridge.findMethod(FindMethod.create().matcher(MethodMatcher.create()
                    .usingStrings("DirectReportDailyPromptInteractor.reportDailyPrompt")))) {
                Method m = md.getMethodInstance(cl);
                XposedBridge.hookMethod(m, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) { io.github.somilkhan.instaeclipse2.utils.core.JitGuard.tick(param.method);
                        if (FeatureFlags.translateMessages && hasAction(param.args, TRANSLATE_CARRIER)) {
                            Context tctx = null;
                            for (Object a : param.args) if (a instanceof Activity act) tctx = act;
                            ModuleLog.line(TAG + "dispatch: translate");
                            param.setResult(null);
                            translate(tctx);
                            return;
                        }
                        // DM photos/videos: IG's own "Save" goes through our downloader instead (its
                        // save lands in Pictures/Instagram as IMG_<date>, no username or folder).
                        if (FeatureFlags.enableDmMediaDownload && hasAction(param.args, "SAVE_MEDIA")) {
                            Object media = null;
                            Context sctx = null;
                            for (Object a : param.args) {
                                if (a != null && messageClass != null && messageClass.isInstance(a)) media = mediaOf(a);
                                else if (a instanceof Activity act) sctx = act;
                            }
                            if (media != null && sctx != null) {
                                // v11 (InstaEclipse whole copy): this IS the view-once
                                // save. A permanent-converted raven reaches here as
                                // IG's native Save tap, with the message object in
                                // the dispatch args — no lookup cache, no resolver.
                                try { android.util.Log.i("Eclipse2", "VoiceDL dispatch: SAVE_MEDIA intercepted, downloading"); } catch (Throwable ignored) {}
                                param.setResult(null);
                                downloadDmMedia(sctx, media);
                                return;
                            }
                        }
                        if (!FeatureFlags.enableVoiceDownload) return;
                        Object action = null, msg = null;
                        Context ctx = null;
                        for (Object a : param.args) {
                            if (a instanceof Enum<?> e && CARRIER.equals(e.name())) action = a;
                            else if (a != null && messageClass != null && messageClass.isInstance(a)) msg = a;
                            else if (a instanceof Activity act) ctx = act;
                        }
                        if (action == null) return;
                        if (msg == null) msg = recentMessage();
                        String url = msg != null ? audioUrl(msg) : null;
                        if (url == null) return;
                        param.setResult(null);
                        startDownload(ctx, url);
                    }
                });
                dispatchers++;
            }
            // "Action selected" listeners: (ActionEnum, String) -> void, e.g. X.0lMj.E5t on 452.
            if (ctor != null) {
                String actionEnum = ctor.getParameterTypes()[2].getName();
                for (MethodData md : bridge.findMethod(FindMethod.create().matcher(MethodMatcher.create()
                        .paramTypes(actionEnum, "java.lang.String").returnType("void")))) {
                    Method m;
                    try { m = md.getMethodInstance(cl); } catch (Throwable t) { continue; }
                    if (Modifier.isStatic(m.getModifiers()) || Modifier.isAbstract(m.getModifiers())) continue;
                    XposedBridge.hookMethod(m, new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) { io.github.somilkhan.instaeclipse2.utils.core.JitGuard.tick(param.method);
                            if (FeatureFlags.translateMessages && param.args[0] instanceof Enum<?> te && TRANSLATE_CARRIER.equals(te.name())) {
                                ModuleLog.line(TAG + "action selected: translate");
                                param.setResult(null);
                                translate(null);
                                return;
                            }
                            if (!FeatureFlags.enableVoiceDownload) return;
                            if (!(param.args[0] instanceof Enum<?> e) || !CARRIER.equals(e.name())) return;
                            Object msg = recentMessage();
                            String url = msg != null ? audioUrl(msg) : null;
                            ModuleLog.line(TAG + "action selected via " + param.method.getDeclaringClass().getName() + ": voice=" + (url != null));
                            if (url == null) return;
                            param.setResult(null);
                            startDownload(null, url);
                        }
                    });
                    dispatchers++;
                }
            }
            ModuleLog.line(TAG + "registration counts: lookups=" + lookups + " factories=" + factories + " dispatchers=" + dispatchers
                    + " mapper=" + (audioMapper != null) + " message=" + (messageClass != null ? messageClass.getName() : "?"));
            if (factories > 0 && dispatchers > 0) {
                // Eclipse 2 Minimal (v11): the SAVE_MEDIA interception (the
                // InstaEclipse view-once save) is reported as DmMediaDownload.
                FeatureStatusTracker.setHooked("DmMediaDownload");
            }
        } catch (Throwable t) {
            ModuleLog.line(TAG + "❌ " + t);
        }
    }

    /**
     * The menu renders our row but routes unknown actions to a dismiss-only branch, so attach our
     * own click handler to the row once it is on screen (found by its label), then close the menu.
     */
    private static void wireRowWhenShown(String label, java.util.function.Consumer<Activity> onTap) {
        android.app.Activity act = io.github.somilkhan.instaeclipse2.mods.ui.UIHookManager.getCurrentActivity();
        // v7 (ChatGPT fix #3): the label-text poll is the only tap path the kept
        // view-once row has (the compose-label probe is gone with that feature),
        // so a missing activity or a row that never appears must be visible in
        // the log instead of failing silently.
        if (act == null) {
            ModuleLog.line(TAG + "wire row: no foreground activity for label '" + label + "'");
            return;
        }
        android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());
        final int[] tries = {0};
        h.post(new Runnable() {
            @Override
            public void run() {
                android.view.View row = findRow(act.getWindow().getDecorView(), label);
                if (row == null) {
                    if (++tries[0] < 25) h.postDelayed(this, 80);
                    else ModuleLog.line(TAG + "wire row: gave up after 2s, no row with label '" + label + "' on screen");
                    return;
                }
                row.setOnClickListener(v -> {
                    onTap.accept(act);
                    act.dispatchKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_BACK));
                    act.dispatchKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, android.view.KeyEvent.KEYCODE_BACK));
                });
                ModuleLog.line(TAG + "row wired (" + row.getClass().getSimpleName() + ")");
            }
        });
    }

    /** The clickable row containing a TextView whose text is exactly {@code label}. */
    private static android.view.View findRow(android.view.View root, String label) {
        java.util.ArrayDeque<android.view.View> st = new java.util.ArrayDeque<>();
        st.push(root);
        while (!st.isEmpty()) {
            android.view.View v = st.pop();
            if (v instanceof android.widget.TextView tv && tv.isShown() && label.contentEquals(tv.getText())) {
                android.view.View r = tv;
                for (int i = 0; i < 4 && r.getParent() instanceof android.view.View p; i++) {
                    r = p;
                    if (r.isClickable()) return r;
                }
                return tv.getParent() instanceof android.view.View p ? p : tv;
            }
            if (v instanceof android.view.ViewGroup g) for (int i = 0; i < g.getChildCount(); i++) st.push(g.getChildAt(i));
        }
        return null;
    }

    private static volatile String voiceMediaId;

    /** Sender of the voice clip (its Media's owner, like post downloads), else the chat name. */
    private static String voiceUsername(Object message) {
        try {
            if (message != null) {
                Set<Object> seen = Collections.newSetFromMap(new IdentityHashMap<>());
                ArrayDeque<Object[]> q = new ArrayDeque<>();
                q.add(new Object[]{message, 0});
                while (!q.isEmpty() && seen.size() < 200) {
                    Object[] e = q.poll();
                    Object o = e[0];
                    int d = (int) e[1];
                    if (o == null || !seen.add(o)) continue;
                    if (o.getClass().getName().equals(MEDIA)) {
                        try {
                            Object id = o.getClass().getMethod("getId").invoke(o);
                            if (id instanceof String sid && !sid.isEmpty()) voiceMediaId = sid.split("_")[0];
                        } catch (Throwable ignored) {}
                        String u = FeedVideoDownloadHook.extractUsernameFromMediaObject(o);
                        if (u != null && !u.isEmpty()) return u;
                        continue;
                    }
                    if (d >= 3) continue;
                    String n = o.getClass().getName();
                    if (!n.startsWith("X.") && !n.startsWith("com.instagram.")) continue;
                    for (Class<?> k = o.getClass(); k != null && k != Object.class; k = k.getSuperclass())
                        for (Field f : k.getDeclaredFields()) {
                            if (Modifier.isStatic(f.getModifiers()) || f.getType().isPrimitive() || f.getType() == String.class) continue;
                            try { f.setAccessible(true); q.add(new Object[]{f.get(o), d + 1}); } catch (Throwable ignored) {}
                        }
                }
            }
            String chat = io.github.somilkhan.instaeclipse2.utils.ghost.ThreadNames.resolve(
                    io.github.somilkhan.instaeclipse2.utils.ghost.CurrentThreadTracker.currentThreadId());
            if (chat != null && !chat.isEmpty()) return chat.replaceAll("[^A-Za-z0-9._-]", "_");
        } catch (Throwable t) {
            ModuleLog.line(TAG + "⚠️ username: " + t);
        }
        return "voice";
    }

    private static volatile String pendingText;

    private static String downloadLabel() {
        Context c = io.github.somilkhan.instaeclipse2.compat.AndroidAppHelper.currentApplication();
        return c != null ? I18n.t(c, R.string.ig_dl_title) : "Download";
    }

    private static String translateLabel() {
        Context c = io.github.somilkhan.instaeclipse2.compat.AndroidAppHelper.currentApplication();
        return c != null ? I18n.t(c, R.string.ig_chat_translate_row) : "Translate with app";
    }

    private static volatile long lastTranslateAt;

    /** Arg types (+ list sizes) for the logcat menu-factory line — never values. */
    private static String describeFactoryArgs(Object[] args) {
        if (args == null) return "null";
        StringBuilder sb = new StringBuilder();
        sb.append('[').append(args.length).append("] ");
        for (Object a : args) {
            if (a == null) sb.append("null,");
            else if (a instanceof List<?> l) sb.append("List(").append(l.size()).append("),");
            else sb.append(a.getClass().getSimpleName()).append(',');
        }
        return sb.toString();
    }

    /** True when the menu list has a row carrying IG's {@code action}. */
    private static boolean hasRow(List<?> list, String action) {
        for (Object r : list) if (action.equals(actionName(r))) return true;
        return false;
    }

    /** Hands the long-pressed message's text to the user's translator app (same as comments). */
    private static void translate(Context ctx) {
        if (System.currentTimeMillis() - lastTranslateAt < 1500) return; // several tap paths fire
        lastTranslateAt = System.currentTimeMillis();
        String text = pendingText;
        if (text == null) {
            Object msg = recentMessage();
            text = msg != null ? messageText(msg) : null;
        }
        if (text == null) return;
        Context c = ctx != null ? ctx : io.github.somilkhan.instaeclipse2.mods.ui.UIHookManager.getCurrentActivity();
        if (c == null) c = io.github.somilkhan.instaeclipse2.compat.AndroidAppHelper.currentApplication();
        final Context host = c;
        final String t = text;
        new android.os.Handler(android.os.Looper.getMainLooper()).post(
                () -> io.github.somilkhan.instaeclipse2.utils.core.TextTranslator.translate(host, t));
    }

    /**
     * The message's own text, found by shape rather than by (obfuscated) name: a String field
     * declared on the message object whose value is repeated inside its inner message model
     * (wrapper + model both carry the text). Ids ("mid.…", digits) are skipped. Falls back to the
     * single non-id String field when nothing repeats.
     */
    public static String messageText(Object msg) {
        try {
            List<String> own = new ArrayList<>();
            List<Object> children = new ArrayList<>();
            boolean textType = false; // the message type enum (TEXT on 451); skips media/stickers
            for (Class<?> k = msg.getClass(); k != null && k != Object.class; k = k.getSuperclass()) {
                for (Field f : k.getDeclaredFields()) {
                    if (Modifier.isStatic(f.getModifiers()) || f.getType().isPrimitive()) continue;
                    f.setAccessible(true);
                    Object v = f.get(msg);
                    if (v instanceof Enum<?> e && ("TEXT".equals(e.name()) || "LINK".equals(e.name()))) textType = true;
                    if (v instanceof String s) { if (isTextLike(s)) own.add(s); }
                    else if (v != null && (v.getClass().getName().startsWith("X.") || v.getClass().getName().startsWith("com.instagram."))) children.add(v);
                }
            }
            if (own.isEmpty() || !textType) return null;
            Set<String> nested = new java.util.HashSet<>();
            for (Object c : children)
                for (Class<?> k = c.getClass(); k != null && k != Object.class; k = k.getSuperclass())
                    for (Field f : k.getDeclaredFields()) {
                        if (Modifier.isStatic(f.getModifiers()) || f.getType() != String.class) continue;
                        try { f.setAccessible(true); Object v = f.get(c); if (v instanceof String s) nested.add(s); } catch (Throwable ignored) {}
                    }
            // The text is stored twice on 451 (a field of the message class and one of its base
            // class); count both that and copies in a nested model.
            java.util.Map<String, Integer> seenCount = new java.util.HashMap<>();
            for (String s : own) seenCount.merge(s, 1, Integer::sum);
            String best = null;
            for (String s : own) {
                boolean repeated = seenCount.get(s) > 1 || nested.contains(s);
                if (repeated && (best == null || s.length() > best.length())) best = s;
            }
            if (best == null && own.size() == 1) best = own.get(0);
            return best;
        } catch (Throwable t) {
            ModuleLog.line(TAG + "⚠️ text: " + t);
            return null;
        }
    }

    private static boolean isTextLike(String s) {
        if (s == null || s.trim().isEmpty()) return false;
        if (s.startsWith("mid.") || s.matches("[0-9]+")) return false;
        return true;
    }

    private static volatile long lastDownloadAt;

    private static void startDownload(Context ctx, String url) {
        if (System.currentTimeMillis() - lastDownloadAt < 1500) return; // both tap paths fired
        lastDownloadAt = System.currentTimeMillis();
        if (ctx == null) ctx = io.github.somilkhan.instaeclipse2.mods.ui.UIHookManager.getCurrentActivity();
        if (ctx == null) {
            return;
        }
        voiceMediaId = null;
        String user = voiceUsername(recentMessage());
        String id = voiceMediaId != null ? voiceMediaId : String.valueOf(System.currentTimeMillis());
        String name = FeedVideoDownloadHook.buildFilename(user, "voice", id, true).replace(".mp4", ".m4a");
        FeedVideoDownloadHook.downloadAudio(ctx, url, name, user);
    }

    private static final java.util.regex.Pattern URL_SIZE = java.util.regex.Pattern.compile("[-.]w(\\d{2,5})h(\\d{2,5})");

    /** Pixel area named in a CDN URL's cache key ("...-w1080h1920..."), or 0 when it has none. */
    private static long urlArea(String url) {
        java.util.regex.Matcher m = URL_SIZE.matcher(url);
        long best = 0;
        while (m.find()) best = Math.max(best, Long.parseLong(m.group(1)) * Long.parseLong(m.group(2)));
        return best;
    }

    /** The message's Media (its photo or video), found by its stable class name. */
    private static Object mediaOf(Object message) {
        Set<Object> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        ArrayDeque<Object[]> q = new ArrayDeque<>();
        q.add(new Object[]{message, 0});
        while (!q.isEmpty() && seen.size() < 300) {
            Object[] e = q.poll();
            Object o = e[0];
            int d = (int) e[1];
            if (o == null || !seen.add(o)) continue;
            if (o.getClass().getName().equals(MEDIA)) return o;
            if (d >= 3) continue;
            String n = o.getClass().getName();
            if (!n.startsWith("X.") && !n.startsWith("com.instagram.")) continue;
            for (Class<?> k = o.getClass(); k != null && k != Object.class; k = k.getSuperclass())
                for (Field f : k.getDeclaredFields()) {
                    if (Modifier.isStatic(f.getModifiers()) || f.getType().isPrimitive() || f.getType() == String.class) continue;
                    try { f.setAccessible(true); q.add(new Object[]{f.get(o), d + 1}); } catch (Throwable ignored) {}
                }
        }
        return null;
    }

    /** Saves a DM photo/video (every item of a carousel) like posts: username in the name and
     *  the username subfolder, at the best quality the downloader finds. */
    private static void downloadDmMedia(Context ctx, Object media) {
        String user = FeedVideoDownloadHook.extractUsernameFromMediaObject(media);
        if (user == null || user.isEmpty()) user = voiceUsername(null);
        String id = null;
        try {
            Object v = media.getClass().getMethod("getId").invoke(media);
            if (v instanceof String sid && !sid.isEmpty()) id = sid.split("_")[0];
        } catch (Throwable ignored) {}
        final String fUser = user, fId = id != null ? id : String.valueOf(System.currentTimeMillis());
        io.github.somilkhan.instaeclipse2.utils.toast.IeToast.makeText(ctx, I18n.t(ctx, R.string.ig_toast_downloading), android.widget.Toast.LENGTH_SHORT).show();
        FeedVideoDownloadHook.executor.submit(() -> {
            try {
                List<String> urls = FeedVideoDownloadHook.extractAllUrlsFromMedia(ctx, media);
                // a single photo: IG's own URL is sized for the screen; take the largest version
                if (urls.size() == 1 && !FeedVideoDownloadHook.isVideoUrl(urls.get(0))) {
                    Object[] big = FeedVideoDownloadHook.largestImage(media);
                    long igArea = urlArea(urls.get(0));
                    ModuleLog.line(TAG + "DM photo: largest=" + (big != null ? big[1] : null) + " ig=" + igArea);
                    if (big != null && igArea > 0 && (int) big[1] > igArea) urls.set(0, (String) big[0]);
                }
                ModuleLog.line(TAG + "DM media: " + urls.size() + " item(s), user=" + io.github.somilkhan.instaeclipse2.utils.log.LogRedact.id(fUser));
                if (urls.isEmpty()) throw new IllegalStateException("no media URL");
                boolean delegated = false, anyVideo = false;
                for (int i = 0; i < urls.size(); i++) {
                    String u = urls.get(i);
                    boolean video = FeedVideoDownloadHook.isVideoUrl(u);
                    anyVideo |= video;
                    String itemId = urls.size() > 1 ? fId + "_" + (i + 1) : fId;
                    delegated |= FeedVideoDownloadHook.downloadAndSave(ctx, u,
                            FeedVideoDownloadHook.buildFilename(fUser, "dm", itemId, video), video, fUser);
                }
                int saved = anyVideo ? R.string.ig_toast_video_saved : R.string.ig_toast_photo_saved;
                if (!delegated) FeedVideoDownloadHook.mainHandler.post(() -> io.github.somilkhan.instaeclipse2.utils.toast.IeToast.makeText(ctx,
                        I18n.t(ctx, saved), android.widget.Toast.LENGTH_SHORT).show());
            } catch (Throwable t) {
                ModuleLog.line(TAG + "DM media download failed: " + t);
                FeedVideoDownloadHook.mainHandler.post(() -> io.github.somilkhan.instaeclipse2.utils.toast.IeToast.makeText(ctx,
                        I18n.t(ctx, R.string.ig_toast_download_failed, String.valueOf(t.getMessage())), android.widget.Toast.LENGTH_SHORT).show());
            }
        });
    }

    private static String actionName(Object row) {
        try {
            Field f = row.getClass().getDeclaredFields()[0];
            for (Field g : row.getClass().getDeclaredFields()) {
                if (Modifier.isStatic(g.getModifiers()) || !g.getType().isEnum()) continue;
                g.setAccessible(true);
                Object v = g.get(row);
                // the action enum is the constructor's 3rd param type; its values have names like REPLY
                // v7 (ChatGPT fix #1): compare declaring classes on BOTH sides. getClass()
                // on an enum constant with a class body returns an anonymous subclass
                // (Action$1), never equal to getDeclaringClass() — the old comparison
                // made actionName() return null for EVERY row, so hasRow() never matched
                // the visual row and visualRow was always false.
                if (v instanceof Enum<?> e && e.getDeclaringClass() == (saveMediaAction != null ? ((Enum<?>) saveMediaAction).getDeclaringClass() : e.getDeclaringClass())) {
                    String n = e.name();
                    if (n.equals(n.toUpperCase(java.util.Locale.ROOT)) && n.length() > 2) return n;
                }
            }
        } catch (Throwable ignored) {}
        return null;
    }

    /** DEBUG: types reachable from a message, to find where the voice clip lives. */
    private static void dumpTypes(Object msg) {
        try {
            StringBuilder sb = new StringBuilder();
            for (Class<?> k = msg.getClass(); k != null && k != Object.class; k = k.getSuperclass()) {
                for (Field f : k.getDeclaredFields()) {
                    if (Modifier.isStatic(f.getModifiers()) || f.getType().isPrimitive()) continue;
                    f.setAccessible(true);
                    Object v = f.get(msg);
                    if (v == null || v instanceof String || v instanceof Number || v instanceof Boolean) continue;
                    sb.append(f.getName()).append('=').append(v.getClass().getName()).append(' ');
                }
            }
            ModuleLog.line(TAG + "message fields: " + sb);
        } catch (Throwable t) {
            ModuleLog.line(TAG + "dump: " + t);
        }
    }

    private static boolean hasAction(Object[] args, String name) {
        for (Object a : args) if (a instanceof Enum<?> e && name.equals(e.name())) return true;
        return false;
    }

    private static Object recentMessage() {
        return System.currentTimeMillis() - lastMessageAt < 15000 ? lastMessage : null;
    }

    /** A List field on an object, with the field that holds it (so an immutable list can
     * be swapped for a mutable copy carrying the new row). */
    static final class ActionList {
        final Field field;
        final List<Object> list;
        ActionList(Field f, List<Object> l) { field = f; list = l; }
    }

    /** True when any element of the list is an instance of {@code dataClass} (v6:
     * v4/v5 required the FIRST element to be one, but nothing proves the factory's
     * actions list starts with a data row — a leading timestamp header of another
     * class would make every list invisible to the row logic. Pure logic, tested. */
    static boolean listHasData(List<?> list, Class<?> dataClass) {
        if (list == null || list.isEmpty() || dataClass == null) return false;
        for (Object e : list) if (dataClass.isInstance(e)) return true;
        return false;
    }

    /** Every non-empty List field on {@code obj} holding {@code dataClass}
     * instances — i.e. the action lists a built ViewModel actually renders. */
    static List<ActionList> findActionLists(Object obj, Class<?> dataClass) {
        List<ActionList> out = new ArrayList<>();
        if (obj == null || dataClass == null) return out;
        for (Class<?> k = obj.getClass(); k != null && k != Object.class; k = k.getSuperclass()) {
            for (Field f : k.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers()) || !List.class.isAssignableFrom(f.getType())) continue;
                try {
                    f.setAccessible(true);
                    Object v = f.get(obj);
                    if (v instanceof List<?> l && listHasData(l, dataClass)) {
                        @SuppressWarnings("unchecked")
                        List<Object> lo = (List<Object>) l;
                        out.add(new ActionList(f, lo));
                    }
                } catch (Throwable ignored) {}
            }
        }
        return out;
    }

    /** A message object carried on {@code obj} itself: a direct field first, then one
     * level of nested Instagram objects. Null when the ViewModel holds no message. */
    static Object findMessageField(Object obj, Class<?> messageClass) {
        if (obj == null || messageClass == null) return null;
        try {
            for (Class<?> k = obj.getClass(); k != null && k != Object.class; k = k.getSuperclass()) {
                for (Field f : k.getDeclaredFields()) {
                    if (Modifier.isStatic(f.getModifiers()) || f.getType().isPrimitive()) continue;
                    f.setAccessible(true);
                    Object v = f.get(obj);
                    if (v != null && messageClass.isInstance(v)) return v;
                }
            }
            for (Class<?> k = obj.getClass(); k != null && k != Object.class; k = k.getSuperclass()) {
                for (Field f : k.getDeclaredFields()) {
                    if (Modifier.isStatic(f.getModifiers()) || f.getType().isPrimitive() || f.getType() == String.class) continue;
                    f.setAccessible(true);
                    Object v = f.get(obj);
                    if (v == null) continue;
                    String n = v.getClass().getName();
                    if (!n.startsWith("X.") && !n.startsWith("com.instagram.")) continue;
                    for (Class<?> k2 = v.getClass(); k2 != null && k2 != Object.class; k2 = k2.getSuperclass()) {
                        for (Field g : k2.getDeclaredFields()) {
                            if (Modifier.isStatic(g.getModifiers()) || g.getType().isPrimitive()) continue;
                            g.setAccessible(true);
                            Object w = g.get(v);
                            if (w != null && messageClass.isInstance(w)) return w;
                        }
                    }
                }
            }
        } catch (Throwable ignored) {}
        return null;
    }

    /** True when any String field of the row equals {@code label} (the row's label,
     * without relying on the label-field probe that failed on IG 457). */
    static boolean rowHasLabel(Object row, String label) {
        if (row == null || label == null) return false;
        try {
            for (Class<?> k = row.getClass(); k != null && k != Object.class; k = k.getSuperclass()) {
                for (Field f : k.getDeclaredFields()) {
                    if (Modifier.isStatic(f.getModifiers()) || f.getType() != String.class) continue;
                    f.setAccessible(true);
                    if (label.equals(f.get(row))) return true;
                }
            }
        } catch (Throwable ignored) {}
        return false;
    }

    /**
     * The long-pressed message straight from the menu factory's arguments, when it carries
     * one (an argument whose class is the looked-up message class). Used for the
     * voice / translate rows only — v11 has no view-once row any more.
     */
    private static Object messageFromArgs(Object[] args) {
        if (args == null) return null;
        for (Object a : args) {
            if (a != null && messageClass != null && messageClass.isInstance(a)) return a;
        }
        return null;
    }

    /** Our injected row ("Download" / "Translate with app"), styled like an existing row. */
    private static Object buildRow(Constructor<?> ctor, Object template, Context ctx, String label, String iconName, String carrier) {
        try {
            Class<?>[] p = ctor.getParameterTypes();
            if (saveMediaAction == null) {
                for (Object v : p[2].getEnumConstants()) if (CARRIER.equals(((Enum<?>) v).name())) saveMediaAction = v;
            }
            if (saveMediaAction == null) return null;
            Object style = null;
            Integer icon = null;
            for (Field f : template.getClass().getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers())) continue;
                f.setAccessible(true);
                if (f.getType() == p[1] && style == null) style = f.get(template);
                if (f.getType() == Integer.class && icon == null) icon = (Integer) f.get(template);
            }
            Context c = ctx != null ? ctx : io.github.somilkhan.instaeclipse2.mods.ui.UIHookManager.getCurrentActivity();
            if (c != null) {
                @SuppressWarnings("DiscouragedApi")
                int id = c.getResources().getIdentifier(iconName, "drawable", c.getPackageName());
                if (id != 0) icon = id;
            }
            ctor.setAccessible(true);
            Object action = saveMediaAction;
            for (Object v : p[2].getEnumConstants()) if (carrier.equals(((Enum<?>) v).name())) action = v;
            return ctor.newInstance(null, style, action, null, null, icon, null, label, null, null, null);
        } catch (Throwable t) {
            ModuleLog.line(TAG + "⚠️ row: " + t);
            return null;
        }
    }

    /** audio_src of the message's voice clip, or null when it isn't a voice message. */
    static String audioUrl(Object message) {
        if (audioMapper == null || audioInfoClass == null) return null;
        try {
            Set<Object> seen = Collections.newSetFromMap(new IdentityHashMap<>());
            ArrayDeque<Object[]> q = new ArrayDeque<>();
            q.add(new Object[]{message, 0});
            while (!q.isEmpty() && seen.size() < 300) {
                Object[] e = q.poll();
                Object o = e[0];
                int d = (int) e[1];
                if (o == null || !seen.add(o)) continue;
                if (audioInfoClass.isInstance(o)) {
                    Object map = audioMapper.invoke(null, o);
                    Object src = map instanceof Map<?, ?> m ? m.get("audio_src") : null;
                    if (src instanceof String s && s.startsWith("http")) return s;
                    continue;
                }
                if (o.getClass().getName().equals(MEDIA)) {
                    for (Method m : o.getClass().getMethods()) {
                        if (m.getParameterCount() == 0 && m.getReturnType() == audioInfoClass) {
                            try { q.add(new Object[]{m.invoke(o), d + 1}); } catch (Throwable ignored) {}
                        }
                    }
                    continue;
                }
                if (d >= 3) continue;
                String n = o.getClass().getName();
                if (!n.startsWith("X.") && !n.startsWith("com.instagram.")) continue;
                for (Class<?> k = o.getClass(); k != null && k != Object.class; k = k.getSuperclass()) {
                    for (Field f : k.getDeclaredFields()) {
                        if (Modifier.isStatic(f.getModifiers()) || f.getType().isPrimitive() || f.getType() == String.class) continue;
                        try { f.setAccessible(true); q.add(new Object[]{f.get(o), d + 1}); } catch (Throwable ignored) {}
                    }
                }
            }
        } catch (Throwable t) {
            ModuleLog.line(TAG + "⚠️ audio url: " + t);
        }
        return null;
    }
}
