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
 * Download voice messages from the DM long-press menu (#223).
 *
 * Also carries the view-once download row: long-pressing a view-once / view-twice DM bubble
 * adds a "Download view once" row that saves its photo or video through the DM-media
 * downloader (see {@link ViewOnceMediaResolver} for how a raven message is recognised).
 *
 * How it differs from InstaEclipse 0.8.2 (verified by decompiling that APK): InstaEclipse
 * has NO dedicated view-once row at all — its view-once download works through the
 * permanent-view rewrite ("Unlock View-Once/Twice" turns the raven message into a normal
 * DM photo/video) plus the normal SAVE_MEDIA download path. Eclipse 2 keeps that path
 * working AND adds an explicit row, so the download also works with permanent view off.
 * Two rules are borrowed from InstaEclipse and are what make the row reliable:
 * (1) a menu row is never gated on a media URL at menu-build time — InstaEclipse's menu
 * hook only looks at the message type and the menu's own rows, and resolves every URL at
 * tap time; (2) the long-pressed message is taken from the menu factory's own arguments
 * when the ": null_direct_message" lookup did not capture it (visual messages can reach
 * the menu without that lookup firing). v2 broke rule (1): it only showed the row when
 * the message graph already held a CDN URL, but an unopened raven message carries no full
 * media URL yet — its media is fetched on demand — so the row never appeared.
 * v3 removed the URL gate, but still showed no row on-device (switch on, v3 loaded,
 * 2026-12-07): on IG 457/458 the factory (MessageActionsViewModel#A00) carries no
 * message object at all, so rule (2) was a no-op there and the row still depended on
 * the lookup cache. v4 therefore (a) shows the row on the visual-row signal alone,
 * with no captured message, resolving the message at tap time from the ViewModel, the
 * pending capture or the lookup cache; (b) appends the row in the factory afterHook
 * straight to the returned ViewModel's own action list, in case the factory does not
 * render the input list it was given; and (c) logs every decision point so one log
 * screenshot says which half failed.
 *
 * - The menu is built by the static factory of the named class MessageActionsViewModel; its
 *   main action list is a List<LongPressActionData> argument. We append a row built like IG's own
 *   helper (new LongPressActionData(null, style, action, null, null, icon, null, label, ...)),
 *   carried by the action enum value named SAVE_MEDIA (not used in the DM long-press list).
 * - The long-pressed message comes from the message lookup in the class using
 *   ": null_direct_message" (X.0BVY on 452); we keep the last one returned.
 * - Taps of every DM menu renderer end in the dispatcher using
 *   "DirectReportDailyPromptInteractor.reportDailyPrompt" (X.0RAg.A06), which receives the
 *   action and the message; SAVE_MEDIA on a voice message is consumed and downloaded.
 * - Audio URL: the message's AudioInfoIntf (found through its fields / Media) mapped by IG's
 *   serializer (static AudioInfoIntf -> Map using "audio_src_expiration_timestamp_us" +
 *   "waveform_sampling_frequency_hz") → "audio_src".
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
    // Bulk unsend row carrier: another staff-only action (never shown to normal users).
    private static final String BULK_CARRIER = "REPORT_BUG_FOR_VISUAL_MEDIA";

    private static volatile Object lastMessage;
    private static volatile long lastMessageAt;
    // v4: decision carried from the factory beforeHook to its afterHook on the same
    // call, so the row can also be appended straight to the ViewModel's own action
    // list when the arg-list replacement did not take (see afterHook below).
    private static volatile long lastVisualMenuAt;
    private static volatile boolean lastMenuShowViewOnce;
    private static volatile Object pendingViewOnceMessage;
    private static volatile long pendingViewOnceMessageAt;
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
                                if (param.args.length > 0 && !(param.args[0] instanceof String))
                                    io.github.somilkhan.instaeclipse2.mods.ghost.BulkUnsend.onLookup(param.args[0]);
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
                        // v5 fix (full-review §7): reset the decision carried to the
                        // afterHook FIRST, before any early return below. The two
                        // early returns (no target list / no candidate) used to leave
                        // the previous menu's visual flag behind, so the afterHook
                        // could append a "Download view once" row to a different,
                        // non-visual menu opened within 5 s.
                        lastVisualMenuAt = 0;
                        lastMenuShowViewOnce = false;
                        if ((!FeatureFlags.enableVoiceDownload && !FeatureFlags.translateMessages && !FeatureFlags.bulkUnsend && !FeatureFlags.enableViewOnceDownload) || ctor == null) {
                            // v4 diagnostic: this used to return silently, so a switched-off
                            // feature or a missing 11-param LongPressActionData constructor
                            // looked identical to "the hook never fired". Log the reason.
                            ModuleLog.line(TAG + "menu hook: skipped (voice=" + FeatureFlags.enableVoiceDownload + " translate=" + FeatureFlags.translateMessages + " bulk=" + FeatureFlags.bulkUnsend + " viewOnce=" + FeatureFlags.enableViewOnceDownload + " ctor=" + (ctor != null) + ")");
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
                        // IG's own "Report a Visual Message bug" row only exists on visual
                        // messages, so it is a version-proof signal for a raven message even
                        // when the model scan found no ephemeral marker. Scan ALL List args:
                        // A00 takes three Lists on 457/458, and stopping at the first one
                        // could miss the actions list. The inventory is logged so a future
                        // "row missing" report shows exactly which lists the factory got.
                        boolean visualRow = false;
                        int listArgs = 0;
                        StringBuilder listInfo = new StringBuilder();
                        for (Object a : param.args) {
                            if (a instanceof List<?> l) {
                                listArgs++;
                                listInfo.append("[").append(l.size()).append(":");
                                if (!l.isEmpty()) {
                                    listInfo.append(l.get(0).getClass().getSimpleName());
                                    if (listHasData(l, data) && hasRow(l, "REPORT_BUG_FOR_VISUAL_MEDIA")) visualRow = true;
                                }
                                listInfo.append("]");
                            }
                        }
                        String url = FeatureFlags.enableVoiceDownload && msg != null ? audioUrl(msg) : null;
                        // Translate (like comments): hand a text message to the user's translator app.
                        String text = FeatureFlags.translateMessages && url == null && msg != null ? messageText(msg) : null;
                        // View-once: the long-pressed message's Media, only when it is a raven
                        // (view once / view twice) message — normal DM photos stay on the
                        // enableDmMediaDownload path and never get this row.
                        Object viewOnceMedia = FeatureFlags.enableViewOnceDownload && msg != null
                                ? ViewOnceMediaResolver.findViewOnceMedia(msg,
                                        io.github.somilkhan.instaeclipse2.mods.ghost.GhostPermanentViewHook.ORIGINAL_BY_KEY)
                                : null;
                        boolean viewOnceCandidate = viewOnceMedia != null || (FeatureFlags.enableViewOnceDownload && msg != null
                                && ViewOnceMediaResolver.isVisualMessage(msg,
                                        io.github.somilkhan.instaeclipse2.mods.ghost.GhostPermanentViewHook.ORIGINAL_BY_KEY));
                        ModuleLog.line(TAG + "menu: message=" + (msg != null) + " msgSrc=" + msgSrc + " voice=" + (url != null) + " text=" + (text != null) + " viewOnce=" + (viewOnceMedia != null) + " viewOnceCandidate=" + viewOnceCandidate + " visualRow=" + visualRow + " lists=" + listArgs + listInfo);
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
                            // Bulk unsend: only on messages IG itself lets you unsend (your own).
                            boolean bulk = FeatureFlags.bulkUnsend && io.github.somilkhan.instaeclipse2.mods.ghost.BulkUnsend.ready()
                                    && hasRow(list, "UNSEND");
                            if (url == null && text == null && !viewOnceCandidate && !bulk && !visualRow) {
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
                            if (bulk) {
                                // styled from IG's own Unsend row, so it keeps the same icon
                                Object unsendRow = template;
                                for (Object r : list) if ("UNSEND".equals(actionName(r))) unsendRow = r;
                                Object row = buildRow(ctor, unsendRow, c, bulkLabel(), "", BULK_CARRIER);
                                if (row != null) {
                                    copy.add(row);
                                    pendingBulk = msg;
                                    wireRowWhenShown(bulkLabel(), act -> bulkUnsend(act));
                                }
                            }
                            // Show the row whenever this menu is for a visual message — IG's
                            // own visual row says so, or the message itself scans as one. The
                            // URL is resolved at TAP time (downloadViewOnce), never here: v2
                            // required a CDN URL already in the message graph before showing
                            // the row, but an unopened raven message carries no full media URL
                            // yet, so the row never appeared. v4: the row no longer requires
                            // a captured message either — on IG 457/458 the factory carries
                            // no message object and the lookup cache may be empty for visual
                            // messages, which is exactly why v3 (switch on, v3 loaded) still
                            // showed no row. A visual menu with no message yet shows the row
                            // anyway; the tap resolves the message from the ViewModel (see
                            // afterHook), the pending capture, or the lookup cache, and toasts
                            // "nothing found" only if all three are empty.
                            boolean showViewOnce = FeatureFlags.enableViewOnceDownload
                                    && (viewOnceCandidate || visualRow);
                            lastVisualMenuAt = System.currentTimeMillis();
                            lastMenuShowViewOnce = showViewOnce;
                            if (FeatureFlags.enableViewOnceDownload && visualRow && msg == null) {
                                ModuleLog.line(TAG + "view-once: visual menu but no message captured (lookup + args) — showing row anyway");
                            }
                            if (showViewOnce) {
                                // Carried by SAVE_MEDIA (IG's own DM-media save action) so that,
                                // if our wired tap ever misses, IG's dispatcher still routes the
                                // tap to the DM-media download instead of doing nothing. The wired
                                // tap below is the real path: it replaces the row's click listener
                                // (same as the voice row) and saves via downloadDmMedia.
                                Object row = buildRow(ctor, template, c, viewOnceLabel(), "instagram_download_outline_24", "SAVE_MEDIA");
                                if (row != null) {
                                    copy.add(row);
                                    final Object fMsg = msg;
                                    wireRowWhenShown(viewOnceLabel(), act -> downloadViewOnce(act, resolveViewOnceMessage(fMsg)));
                                } else {
                                    ModuleLog.line(TAG + "view-once: buildRow returned null (no row added to arg list)");
                                }
                            }
                            if (copy.size() > list.size()) param.args[i] = copy;
                            return;
                        }
                    }

                    @Override
                    protected void afterHookedMethod(MethodHookParam param) { io.github.somilkhan.instaeclipse2.utils.core.JitGuard.tick(param.method);
                        // v4 second path: the beforeHook replaces the factory's input list,
                        // but nothing proves the factory renders that list on IG 457/458 —
                        // A00 takes the message id and session and may build/filter the
                        // displayed actions itself. So when the beforeHook decided this menu
                        // was visual, append the row straight to the returned ViewModel's
                        // own action list as well. Also capture the message from the
                        // ViewModel itself: its fields may hold the message object that
                        // neither the factory arguments nor the lookup cache carried.
                        if (!FeatureFlags.enableViewOnceDownload) return;
                        if (!lastMenuShowViewOnce) return;
                        if (System.currentTimeMillis() - lastVisualMenuAt > 5000) return;
                        Object vmObj = param.getResult();
                        if (vmObj == null) return;
                        if (messageClass != null) {
                            Object vmMsg = findMessageField(vmObj, messageClass);
                            if (vmMsg != null) {
                                pendingViewOnceMessage = vmMsg;
                                pendingViewOnceMessageAt = System.currentTimeMillis();
                            }
                        }
                        List<ActionList> lists = findActionLists(vmObj, data);
                        boolean present = false;
                        ActionList target = null;
                        for (ActionList al : lists) {
                            if (target == null) target = al;
                            for (Object r : al.list) if (rowHasLabel(r, viewOnceLabel())) { present = true; break; }
                            if (hasRow(al.list, "REPORT_BUG_FOR_VISUAL_MEDIA")) target = al;
                        }
                        ModuleLog.line(TAG + "afterMenu: lists=" + lists.size() + " rowPresent=" + present + " vmMessage=" + (pendingViewOnceMessage != null && System.currentTimeMillis() - pendingViewOnceMessageAt < 15000));
                        if (present || target == null) return;
                        Object template = target.list.get(0);
                        for (Object r : target.list) {
                            String an = actionName(r);
                            if ("FORWARD".equals(an) || "REPLY".equals(an) || "PIN".equals(an) || "UNPIN".equals(an)) { template = r; break; }
                        }
                        Context c = param.args[0] instanceof Context cc ? cc : null;
                        Object row = buildRow(ctor, template, c, viewOnceLabel(), "instagram_download_outline_24", "SAVE_MEDIA");
                        if (row == null) {
                            ModuleLog.line(TAG + "afterMenu: buildRow returned null (no row appended to ViewModel)");
                            return;
                        }
                        boolean added = false;
                        try {
                            added = target.list.add(row);
                        } catch (Throwable t) {
                            // The ViewModel's list may be immutable: swap in a mutable copy.
                            try {
                                List<Object> copy = new ArrayList<>(target.list);
                                copy.add(row);
                                target.field.set(vmObj, copy);
                                added = true;
                            } catch (Throwable t2) {
                                ModuleLog.line(TAG + "afterMenu: could not append row: " + t2);
                            }
                        }
                        if (added) {
                            wireRowWhenShown(viewOnceLabel(), act -> downloadViewOnce(act, resolveViewOnceMessage(null)));
                            ModuleLog.line(TAG + "afterMenu: row appended to ViewModel list");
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
                        if (FeatureFlags.bulkUnsend && hasAction(param.args, BULK_CARRIER)) {
                            Activity bctx = null;
                            for (Object a : param.args) if (a instanceof Activity act) bctx = act;
                            param.setResult(null);
                            bulkUnsend(bctx);
                            return;
                        }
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
                                param.setResult(null);
                                downloadDmMedia(sctx, media);
                                return;
                            }
                        }
                        // View-once fallback: if our wired row tap missed (row never found on
                        // screen), IG's SAVE_MEDIA dispatch still reaches here. Only for raven
                        // messages, so normal photos keep needing enableDmMediaDownload. The
                        // timestamp guard stops a double save when both tap paths fire.
                        if (FeatureFlags.enableViewOnceDownload && hasAction(param.args, "SAVE_MEDIA")
                                && System.currentTimeMillis() - lastViewOnceDownloadAt > 1500) {
                            Object msgObj = null;
                            Context sctx = null;
                            for (Object a : param.args) {
                                if (a != null && messageClass != null && messageClass.isInstance(a)) msgObj = a;
                                else if (a instanceof Activity act) sctx = act;
                            }
                            if (msgObj != null && sctx != null
                                    && ViewOnceMediaResolver.isVisualMessage(msgObj,
                                            io.github.somilkhan.instaeclipse2.mods.ghost.GhostPermanentViewHook.ORIGINAL_BY_KEY)
                                    && downloadViewOnce(sctx, msgObj)) {
                                param.setResult(null);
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
            // Row taps of the long-press menu go through the static method of the menu controller
            // that takes a LongPressActionData (MessageActionsController.A02 on 452).
            for (MethodData md : bridge.findMethod(FindMethod.create().matcher(MethodMatcher.create()
                    .paramTypes(ACTION_DATA, null, "java.lang.String")))) {
                Method m = md.getMethodInstance(cl);
                if (!Modifier.isStatic(m.getModifiers())) continue;
                XposedBridge.hookMethod(m, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) { io.github.somilkhan.instaeclipse2.utils.core.JitGuard.tick(param.method);
                        if (!FeatureFlags.enableVoiceDownload && !FeatureFlags.translateMessages && !FeatureFlags.bulkUnsend) return;
                        Object row = null;
                        for (Object a : param.args) if (data.isInstance(a)) row = a;
                        if (row == null) return;
                        if (isOurRow(row, bulkLabel(), BULK_CARRIER)) {
                            param.setResult(null);
                            bulkUnsend(null);
                            return;
                        }
                        if (isOurRow(row, translateLabel(), TRANSLATE_CARRIER)) {
                            ModuleLog.line(TAG + "row tap: translate");
                            param.setResult(null);
                            translate(null);
                            return;
                        }
                        if (!FeatureFlags.enableVoiceDownload || !isSaveMedia(row)) return;
                        Object msg = recentMessage();
                        String url = msg != null ? audioUrl(msg) : null;
                        ModuleLog.line(TAG + "row tap: voice=" + (url != null));
                        if (url == null) return;
                        startDownload(null, url);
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
                            if (FeatureFlags.bulkUnsend && param.args[0] instanceof Enum<?> be && BULK_CARRIER.equals(be.name())) {
                                param.setResult(null);
                                bulkUnsend(null);
                                return;
                            }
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
            // Compose menu rows: every method that reads the row label field and takes a Kotlin
            // Function1 click callback (X.0Ssj.A00 on 452). Wrap the callback so a tap on our row
            // downloads; other rows are passed through untouched.
            int composeRows = 0;
            try {
                java.lang.reflect.Field labelField = null;
                for (Field f : data.getDeclaredFields()) {
                    if (f.getType() == String.class && !Modifier.isStatic(f.getModifiers())) {
                        // label = constructor param 8 (index 7); pick the field set from it
                        Class<?>[] cp = ctor.getParameterTypes();
                        Object style = cp[1].isEnum() ? cp[1].getEnumConstants()[0] : null;
                        Object act = cp[2].getEnumConstants()[0];
                        ctor.setAccessible(true);
                        Object probe = ctor.newInstance(null, style, act, null, null, null, null, "ie", null, null, null);
                        f.setAccessible(true);
                        if ("ie".equals(f.get(probe))) { labelField = f; break; }
                    }
                }
                if (labelField != null) {
                    labelFieldRef = labelField;
                    final Field lf = labelField;
                    String desc = "L" + ACTION_DATA.replace('.', '/') + ";->" + lf.getName() + ":Ljava/lang/String;";
                    Class<?> fn1 = cl.loadClass("kotlin.jvm.functions.Function1");
                    for (MethodData md : bridge.findMethod(FindMethod.create().matcher(MethodMatcher.create()
                            .addUsingField(desc)))) {
                        if (!md.isMethod()) continue;
                        Method m;
                        try { m = md.getMethodInstance(cl); } catch (Throwable t) { continue; }
                        boolean takesFn = false;
                        for (Class<?> pt : m.getParameterTypes()) if (pt == fn1) takesFn = true;
                        if (!takesFn) continue;
                        XposedBridge.hookMethod(m, new XC_MethodHook() {
                            @Override
                            protected void beforeHookedMethod(MethodHookParam param) { io.github.somilkhan.instaeclipse2.utils.core.JitGuard.tick(param.method);
                                if (!FeatureFlags.enableVoiceDownload && !FeatureFlags.translateMessages && !FeatureFlags.bulkUnsend) return;
                                for (int i = 0; i < param.args.length; i++) {
                                    Object orig = param.args[i];
                                    if (!fn1.isInstance(orig) || java.lang.reflect.Proxy.isProxyClass(orig.getClass())) continue;
                                    param.args[i] = java.lang.reflect.Proxy.newProxyInstance(cl, new Class<?>[]{fn1}, (proxy, method, margs) -> {
                                        if (method.getName().equals("invoke") && margs != null && margs.length == 1
                                                && data.isInstance(margs[0]) && isOurRow(margs[0], bulkLabel(), BULK_CARRIER)) {
                                            dismissMenu();
                                            bulkUnsend(null);
                                            return null;
                                        }
                                        if (method.getName().equals("invoke") && margs != null && margs.length == 1
                                                && data.isInstance(margs[0]) && isOurRow(margs[0], translateLabel(), TRANSLATE_CARRIER)) {
                                            ModuleLog.line(TAG + "compose row tap: translate");
                                            dismissMenu();
                                            translate(null);
                                            return null;
                                        }
                                        if (method.getName().equals("invoke") && margs != null && margs.length == 1
                                                && data.isInstance(margs[0]) && isOurRow(margs[0], downloadLabel(), CARRIER)) {
                                            Object msg = recentMessage();
                                            String url = msg != null ? audioUrl(msg) : null;
                                            ModuleLog.line(TAG + "compose row tap: voice=" + (url != null));
                                            if (url != null) {
                                                startDownload(null, url);
                                                dismissMenu();
                                                return null;
                                            }
                                        }
                                        if (method.getDeclaringClass() == Object.class) {
                                            if (method.getName().equals("equals")) return proxy == margs[0];
                                            if (method.getName().equals("hashCode")) return System.identityHashCode(proxy);
                                            if (method.getName().equals("toString")) return "IEWrappedClick";
                                        }
                                        return method.invoke(orig, margs);
                                    });
                                }
                            }
                        });
                        composeRows++;
                    }
                }
            } catch (Throwable t) {
                ModuleLog.line(TAG + "⚠️ compose rows: " + t + " / " + t.getCause());
            }
            ModuleLog.line(TAG + "compose row hooks=" + composeRows + " (label field "
                    + (labelFieldRef != null ? labelFieldRef.getName() : "not found") + ")");
            ModuleLog.line(TAG + "✅ lookups=" + lookups + " factories=" + factories + " dispatchers=" + dispatchers
                    + " mapper=" + (audioMapper != null) + " message=" + (messageClass != null ? messageClass.getName() : "?"));
            if (factories > 0 && dispatchers > 0) {
                FeatureStatusTracker.setHooked("VoiceDownload");
                FeatureStatusTracker.setHooked("DmMediaDownload");
                FeatureStatusTracker.setHooked("ViewOnceDownload");
            }
            if (factories > 0 && labelFieldRef != null) {
                FeatureStatusTracker.setHooked("ChatTranslate");
            } else if (FeatureFlags.translateMessages) {
                // Translate needs the row label field; without it the row never shows.
                ModuleLog.line(TAG + "⚠️ translate row unavailable: factories=" + factories + " labelField=" + (labelFieldRef != null));
                FeatureStatusTracker.setBroken("ChatTranslate");
            }
            io.github.somilkhan.instaeclipse2.mods.ghost.BulkUnsend.install(bridge, cl, messageClass);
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
        if (act == null) return;
        android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());
        final int[] tries = {0};
        h.post(new Runnable() {
            @Override
            public void run() {
                android.view.View row = findRow(act.getWindow().getDecorView(), label);
                if (row == null) {
                    if (++tries[0] < 25) h.postDelayed(this, 80);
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

    /** Our injected row with this label (carried by the CARRIER action, so IG's own rows with the
     *  same text, e.g. its native "Translate", never match). */
    private static boolean isOurRow(Object row, String label, String carrier) {
        try {
            Field lf = labelFieldRef;
            return lf != null && label.equals(lf.get(row)) && carrier.equals(actionName(row));
        } catch (Throwable t) {
            return false;
        }
    }

    private static volatile Field labelFieldRef;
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
    private static volatile long lastBulkAt;
    private static volatile Object pendingBulk;

    private static String bulkLabel() {
        Context c = io.github.somilkhan.instaeclipse2.compat.AndroidAppHelper.currentApplication();
        return c != null ? I18n.t(c, R.string.ig_bulk_unsend_row) : "Unsend multiple";
    }

    /** Opens the bulk-unsend picker for the long-pressed message (several tap paths fire). */
    private static void bulkUnsend(Activity act) {
        if (System.currentTimeMillis() - lastBulkAt < 1500) return;
        lastBulkAt = System.currentTimeMillis();
        Object msg = pendingBulk != null ? pendingBulk : recentMessage();
        Activity a = act != null ? act : io.github.somilkhan.instaeclipse2.mods.ui.UIHookManager.getCurrentActivity();
        if (a == null) return;
        // after the menu has closed
        new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(
                () -> io.github.somilkhan.instaeclipse2.mods.ghost.BulkUnsend.show(a, msg), 250);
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

    private static void dismissMenu() {
        android.app.Activity act = io.github.somilkhan.instaeclipse2.mods.ui.UIHookManager.getCurrentActivity();
        if (act == null) return;
        act.runOnUiThread(() -> {
            act.dispatchKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_BACK));
            act.dispatchKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, android.view.KeyEvent.KEYCODE_BACK));
        });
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

    private static String viewOnceLabel() {
        Context c = io.github.somilkhan.instaeclipse2.compat.AndroidAppHelper.currentApplication();
        return c != null ? I18n.t(c, R.string.ig_view_once_download_row) : "Download view once";
    }

    private static volatile long lastViewOnceDownloadAt;

    /**
     * Saves a view-once / view-twice DM photo or video. Returns true when a download was
     * started. The URL is resolved here, at tap time — never at menu time. Order:
     * (a) the Media the resolver recognises as ephemeral; (b) any Media in the message
     * graph — this is the InstaEclipse path: with "Unlock View-Once/Twice" on, view_mode
     * was already rewritten to "permanent", so the resolver no longer sees an ephemeral
     * message, yet the Media (with its URLs) is still there and the normal DM-media
     * downloader can save it. Callers only reach here for a visual menu (the row is only
     * added on one) or after the dispatcher's own isVisualMessage check, so a normal DM
     * photo never takes this path; (c) the CDN URLs carried raw in the message graph
     * (unopened photo with no Media built yet).
     */
    private static boolean downloadViewOnce(Context ctx, Object msg) {
        if (System.currentTimeMillis() - lastViewOnceDownloadAt < 1500) return false; // both tap paths fired
        lastViewOnceDownloadAt = System.currentTimeMillis();
        // v4: the row is shown even when no message was captured at menu time, so
        // resolve it here from the ViewModel capture or the lookup cache.
        msg = resolveViewOnceMessage(msg);
        if (msg == null) ModuleLog.line(TAG + "view-once: tap with no message (ViewModel + lookup empty)");
        Object media = msg != null ? ViewOnceMediaResolver.findViewOnceMedia(msg,
                io.github.somilkhan.instaeclipse2.mods.ghost.GhostPermanentViewHook.ORIGINAL_BY_KEY) : null;
        if (media == null && msg != null) media = mediaOf(msg);
        // v5: auto-save-on-open may already have saved this exact media — do not
        // download it a second time when the user later taps the long-press row.
        if (media != null && ViewOnceAutoSaveHook.isAlreadySaved(media)) {
            ModuleLog.line(TAG + "view-once: already auto-saved on open, skipping re-download");
            Context c = ctx != null ? ctx : io.github.somilkhan.instaeclipse2.mods.ui.UIHookManager.getCurrentActivity();
            if (c != null) {
                final Context host = c;
                FeedVideoDownloadHook.mainHandler.post(() -> io.github.somilkhan.instaeclipse2.utils.toast.IeToast.makeText(host,
                        I18n.t(host, R.string.ig_toast_photo_saved), android.widget.Toast.LENGTH_SHORT).show());
            }
            return true;
        }
        if (media != null) {
            List<String> urls = FeedVideoDownloadHook.extractAllUrlsFromMedia(ctx, media);
            if (!urls.isEmpty()) {
                ModuleLog.line(TAG + "view-once: saving " + media.getClass().getName());
                if (ctx == null) ctx = io.github.somilkhan.instaeclipse2.mods.ui.UIHookManager.getCurrentActivity();
                if (ctx == null) return false;
                downloadDmMedia(ctx, media);
                return true;
            }
            ModuleLog.line(TAG + "view-once: media has no URLs, falling back to raw message scan");
        }
        List<String> raw = msg != null ? FeedVideoDownloadHook.collectCdnUrls(msg) : java.util.Collections.emptyList();
        if (raw.isEmpty()) {
            Context c = ctx != null ? ctx : io.github.somilkhan.instaeclipse2.mods.ui.UIHookManager.getCurrentActivity();
            if (c != null) {
                final Context host = c;
                FeedVideoDownloadHook.mainHandler.post(() -> io.github.somilkhan.instaeclipse2.utils.toast.IeToast.makeText(host,
                        I18n.t(host, R.string.ig_view_once_save_none), android.widget.Toast.LENGTH_SHORT).show());
            }
            ModuleLog.line(TAG + "view-once: no media found at tap time");
            return false;
        }
        if (ctx == null) ctx = io.github.somilkhan.instaeclipse2.mods.ui.UIHookManager.getCurrentActivity();
        if (ctx == null) return false;
        downloadRawViewOnce(ctx, msg, raw);
        return true;
    }

    /** Saves the best CDN URL from a raw message-graph scan (video preferred, else largest image). */
    private static void downloadRawViewOnce(Context ctx, Object msg, List<String> raw) {
        String video = null, bestImage = null;
        long bestArea = -1;
        for (String u : raw) {
            if (FeedVideoDownloadHook.isVideoUrl(u)) { video = u; break; }
            long a = urlArea(u);
            if (a > bestArea) { bestArea = a; bestImage = u; }
        }
        String url = video != null ? video : bestImage;
        boolean isVideo = video != null;
        String user = voiceUsername(msg);
        if (user == null || user.isEmpty()) user = voiceUsername(null);
        String id = String.valueOf(System.currentTimeMillis());
        ModuleLog.line(TAG + "view-once: saving raw URL (" + (isVideo ? "video" : "photo") + ")");
        final Context fCtx = ctx;
        final String fUrl = url, fUser = user, fId = id;
        final boolean fVideo = isVideo;
        io.github.somilkhan.instaeclipse2.utils.toast.IeToast.makeText(ctx, I18n.t(ctx, R.string.ig_toast_downloading), android.widget.Toast.LENGTH_SHORT).show();
        FeedVideoDownloadHook.executor.submit(() -> {
            try {
                boolean delegated = FeedVideoDownloadHook.downloadAndSave(fCtx, fUrl,
                        FeedVideoDownloadHook.buildFilename(fUser, "dm", fId, fVideo), fVideo, fUser);
                int saved = fVideo ? R.string.ig_toast_video_saved : R.string.ig_toast_photo_saved;
                if (!delegated) FeedVideoDownloadHook.mainHandler.post(() -> io.github.somilkhan.instaeclipse2.utils.toast.IeToast.makeText(fCtx,
                        I18n.t(fCtx, saved), android.widget.Toast.LENGTH_SHORT).show());
            } catch (Throwable t) {
                ModuleLog.line(TAG + "view-once raw download failed: " + t);
                FeedVideoDownloadHook.mainHandler.post(() -> io.github.somilkhan.instaeclipse2.utils.toast.IeToast.makeText(fCtx,
                        I18n.t(fCtx, R.string.ig_toast_download_failed, String.valueOf(t.getMessage())), android.widget.Toast.LENGTH_SHORT).show());
            }
        });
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
                    Object[] big = StoryDownloadHook.largestImage(media);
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
                if (v instanceof Enum<?> e && e.getDeclaringClass() == (saveMediaAction != null ? saveMediaAction.getClass() : e.getDeclaringClass())) {
                    String n = e.name();
                    if (n.equals(n.toUpperCase(java.util.Locale.ROOT)) && n.length() > 2) return n;
                }
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private static boolean isSaveMedia(Object row) {
        for (Field f : row.getClass().getDeclaredFields()) {
            if (Modifier.isStatic(f.getModifiers()) || !f.getType().isEnum()) continue;
            try {
                f.setAccessible(true);
                Object v = f.get(row);
                if (v instanceof Enum<?> e && CARRIER.equals(e.name())) return true;
            } catch (Throwable ignored) {}
        }
        return false;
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

    /** The last message the ": null_direct_message" lookup returned (v5 auto-save). */
    static Object lastLookedUpMessage() {
        return recentMessage();
    }

    /** The long-pressed message at tap time: the row's captured message first, then the
     * message the ViewModel itself carried (afterHook), then the lookup cache. */
    static Object resolveViewOnceMessage(Object preferred) {
        if (preferred != null) return preferred;
        if (pendingViewOnceMessage != null && System.currentTimeMillis() - pendingViewOnceMessageAt < 15000) return pendingViewOnceMessage;
        return recentMessage();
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
     * one. The ": null_direct_message" lookup hook is not the only way IG reaches this menu:
     * a visual message can be long-pressed without that lookup firing, in which case
     * {@link #recentMessage()} is null/stale and the view-once row never appears. Prefer an
     * argument whose class is the looked-up message class; when the lookup never resolved
     * (messageClass null) accept any argument that scans as a visual message instead.
     */
    private static Object messageFromArgs(Object[] args) {
        if (args == null) return null;
        for (Object a : args) {
            if (a != null && messageClass != null && messageClass.isInstance(a)) return a;
        }
        if (messageClass != null) return null;
        for (Object a : args) {
            if (a == null || a instanceof Context || a instanceof String || a instanceof List<?>
                    || a instanceof Number || a instanceof Boolean || a.getClass().isEnum()) continue;
            try {
                if (ViewOnceMediaResolver.isVisualMessage(a,
                        io.github.somilkhan.instaeclipse2.mods.ghost.GhostPermanentViewHook.ORIGINAL_BY_KEY)) return a;
            } catch (Throwable ignored) {}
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
