package io.github.somilkhan.instaeclipse2.utils.dialog;

import io.github.somilkhan.instaeclipse2.utils.feature.ExtrasFeatures;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.widget.ImageView;
import android.graphics.drawable.StateListDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;

import io.github.somilkhan.instaeclipse2.compat.XposedBridge;
import io.github.somilkhan.instaeclipse2.R;
import io.github.somilkhan.instaeclipse2.Xposed.Module;
import io.github.somilkhan.instaeclipse2.mods.ui.UIHookManager;
import io.github.somilkhan.instaeclipse2.utils.core.ModuleActivityLauncher;
import io.github.somilkhan.instaeclipse2.utils.core.SettingsManager;
import io.github.somilkhan.instaeclipse2.utils.feature.FeatureFlags;
import io.github.somilkhan.instaeclipse2.utils.feature.FeatureStatusTracker;
import io.github.somilkhan.instaeclipse2.utils.i18n.I18n;
import io.github.somilkhan.instaeclipse2.utils.log.ModuleLog;

public class DialogUtils {

    private static AlertDialog currentDialog;

    // ==== 0.7 DESIGN TOKENS ====
    // One palette drives every dialog surface so the in-IG UI reads as a single, coherent sheet.
    // Colors are ARGB ints (used directly with setColor/setTextColor — no parseColor round-trip).
    private static final int C_SHEET    = 0xFF17171B; // bottom-sheet background (deep near-black)
    private static final int C_CARD     = 0xFF202027; // grouped card fill (one step lighter)
    private static final int C_PRESSED  = 0xFF2E2E37; // row pressed / highlight
    private static final int C_HAIRLINE = 0xFF2C2C34; // dividers, borders
    private static final int C_TEXT     = 0xFFFFFFFF; // primary text
    private static final int C_TEXT2    = 0xFF9A9AA3; // secondary/muted text
    private static final int C_DANGER   = 0xFFFF453A; // destructive accent (close, delete)
    // Primary/interactive accent (back, links, toggles): the custom theme's accent when one is on.
    private static int accent() { return io.github.somilkhan.instaeclipse2.mods.ui.theme.IgThemeEngine.accentOr(0xFF0A84FF); }

    /** Section accent palette — assigned per thematic group so each menu section has its own hue. */
    private static final String A_APPEARANCE = "#FF375F"; // vivid pink/red
    private static final String A_PRIVACY    = "#5E5CE6"; // indigo
    private static final String A_MEDIA      = "#FF9F0A"; // amber
    private static final String A_SOCIAL     = "#BF5AF2"; // purple
    private static final String A_TOOLS      = "#8E8E93"; // neutral gray

    /** Card corner radius (px) — the rounded "grouped list" idiom. */
    private static final int R_CARD = 26;

    /** Remembers List vs Grid for the main menu (a UI choice only, not a feature flag). Also read by the companion's FeaturesFragment. */
    public static final String MENU_UI_PREFS = "eclipse2_menu_ui", MENU_GRID = "grid";

    private static boolean menuGrid(Context context) {
        try { return context.getSharedPreferences(MENU_UI_PREFS, Context.MODE_PRIVATE).getBoolean(MENU_GRID, false); }
        catch (Throwable t) { return false; }
    }

    @SuppressLint("UseCompatLoadingForDrawables")
    public static void showEclipseOptionsDialog(Context context) {
        SettingsManager.init(context);
        clearSectionStack();
        boolean grid = menuGrid(context);

        LinearLayout outer = new LinearLayout(context);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setBackgroundColor(C_SHEET);
        outer.setFitsSystemWindows(true);

        // Top bar: close arrow, title with version chip, Support (community) button.
        LinearLayout top = new LinearLayout(context);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(context, 8), dp(context, 10), dp(context, 16), 0);
        View close = glyph(context, R.drawable.ic_ui_arrow_back, "\u2190", C_TEXT, 24);
        close.setPadding(dp(context, 10), dp(context, 10), dp(context, 10), dp(context, 10));
        close.setLayoutParams(new LinearLayout.LayoutParams(dp(context, 48), dp(context, 48)));
        close.setBackground(rowRipple(context, dp(context, 24)));
        close.setContentDescription(I18n.t(context, R.string.menu_close));
        close.setOnClickListener(v -> {
            if (currentDialog != null) { try { currentDialog.dismiss(); } catch (Exception ignored) {} currentDialog = null; }
        });
        top.addView(close);
        TextView title = new TextView(context);
        title.setText(stripEdgeEmoji(I18n.t(context, R.string.ig_dialog_title)));
        title.setTextColor(C_TEXT);
        title.setTextSize(22);
        title.setTypeface(null, Typeface.BOLD);
        title.setSingleLine(true);
        title.setPadding(dp(context, 4), 0, dp(context, 6), 0);
        top.addView(title);
        top.addView(statusChip(context, moduleVersion(context), C_TEXT2, null));
        View spacer = new View(context);
        spacer.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));
        top.addView(spacer);
        LinearLayout support = new LinearLayout(context);
        support.setOrientation(LinearLayout.HORIZONTAL);
        support.setGravity(Gravity.CENTER_VERTICAL);
        support.setMinimumHeight(dp(context, 40));
        support.setMinimumWidth(dp(context, 40));
        support.setPadding(dp(context, 10), 0, dp(context, 10), 0);
        GradientDrawable supportBg = roundedColor(C_CARD, dp(context, 16));
        supportBg.setStroke(dp(context, 1), C_HAIRLINE);
        support.setBackground(supportBg);
        support.setForeground(rowRipple(context, dp(context, 16)));
        View supportIcon = glyph(context, R.drawable.ic_ui_telegram, "", accent(), 20);
        supportIcon.setLayoutParams(new LinearLayout.LayoutParams(dp(context, 20), dp(context, 20)));
        support.addView(supportIcon);
        TextView supportText = new TextView(context);
        supportText.setText(I18n.t(context, R.string.menu_support));
        supportText.setTextColor(accent());
        supportText.setTextSize(14);
        supportText.setPadding(dp(context, 8), 0, 0, 0);
        // Icon only: the label was clipped next to the title on narrow screens.
        support.setContentDescription(supportText.getText());
        support.setClickable(true);
        support.setOnClickListener(v -> openLink(context, io.github.somilkhan.instaeclipse2.utils.core.ExportBrand.TELEGRAM));
        top.addView(support);
        outer.addView(top);

        // Compact header: one row of chips (Instagram version, hook health) instead of tagline + two rows.
        outer.addView(buildStatusChips(context));

        // Scrollable middle: grouped sections as a list or as tiles.
        LinearLayout mainLayout = buildMainMenuLayout(context, grid);
        ScrollView scrollView = new ScrollView(context);
        scrollView.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        scrollView.setVerticalScrollBarEnabled(false);
        scrollView.addView(mainLayout);

        // Search across every switch in every section, with the List / Grid choice beside it.
        LinearLayout searchRow = new LinearLayout(context);
        searchRow.setOrientation(LinearLayout.HORIZONTAL);
        searchRow.setGravity(Gravity.CENTER_VERTICAL);
        searchRow.setPadding(0, 0, dp(context, 12), 0);
        final LinearLayout[] mainRef = {mainLayout};
        View search = buildSearchField(context, scrollView, () -> mainRef[0]);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        slp.setMargins(dp(context, 16), dp(context, 2), dp(context, 8), dp(context, 6));
        search.setLayoutParams(slp);
        searchRow.addView(search);
        // List / Grid redraw the list in place: reopening the whole dialog made the screen flash.
        final java.util.function.Consumer<Boolean>[] choose = new java.util.function.Consumer[1];
        final Runnable[] toggles = new Runnable[1];
        toggles[0] = () -> {
            boolean g = menuGrid(context);
            while (searchRow.getChildCount() > 1) searchRow.removeViewAt(1);
            searchRow.addView(viewToggle(context, R.drawable.ic_ui_view_list, R.string.menu_view_list, !g, false, choose[0]));
            searchRow.addView(viewToggle(context, R.drawable.ic_ui_view_grid, R.string.menu_view_grid, g, true, choose[0]));
        };
        choose[0] = g -> {
            try {
                context.getSharedPreferences(MENU_UI_PREFS, Context.MODE_PRIVATE).edit().putBoolean(MENU_GRID, g).apply();
            } catch (Throwable ignored) {}
            mainRef[0] = buildMainMenuLayout(context, g);
            if (search instanceof android.widget.EditText et && et.getText().length() > 0) et.setText("");
            scrollView.removeAllViews();
            scrollView.addView(mainRef[0]);
            scrollView.scrollTo(0, 0);
            toggles[0].run();
        };
        toggles[0].run();
        outer.addView(searchRow);
        outer.addView(scrollView);

        // Pinned bottom bar: Backup, About, Advanced options.
        LinearLayout bar = new LinearLayout(context);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        GradientDrawable barBg = roundedColor(C_CARD, dp(context, 22));
        barBg.setStroke(dp(context, 1), C_HAIRLINE);
        bar.setBackground(barBg);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        blp.setMargins(dp(context, 8), dp(context, 6), dp(context, 8), dp(context, 8));
        bar.setLayoutParams(blp);
        // Eclipse 2 Minimal (v7): only About remains in the bottom bar
        // (Backup/Restore and Dev Options were removed with their features).
        bar.addView(barButton(context, R.drawable.ic_info, I18n.t(context, R.string.ig_dialog_menu_about), A_TOOLS, () -> showAboutDialog(context)));
        outer.addView(bar);

        SettingsManager.saveAllFlags();

        // Show the new page first, then drop the old one: no blank frame between pages.
        AlertDialog previous = currentDialog;
        currentDialog = createFullScreenDialog(context, outer);
        currentDialog.show();
        if (previous != null) { try { previous.dismiss(); } catch (Exception ignored) {} }
        mainScroll = new java.lang.ref.WeakReference<>(scrollView);
        final int restore = mainScrollY;
        mainScrollY = 0;
        if (restore > 0) scrollView.post(() -> scrollView.scrollTo(0, restore));
    }

    /** Main menu scroll position, kept while a section is open so Back lands in the same place. */
    private static int mainScrollY;
    private static java.lang.ref.WeakReference<ScrollView> mainScroll = new java.lang.ref.WeakReference<>(null);

    /** List / Grid switch next to the search field; the choice is kept and the menu redrawn. */
    private static View viewToggle(Context context, int iconRes, int labelRes, boolean active, boolean grid,
                                   java.util.function.Consumer<Boolean> onChoose) {
        int color = active ? accent() : C_TEXT2;
        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setMinimumWidth(dp(context, 44));
        box.setMinimumHeight(dp(context, 44));
        box.setPadding(dp(context, 6), dp(context, 2), dp(context, 6), dp(context, 2));
        box.setBackground(rowRipple(context, dp(context, 12)));
        View icon = glyph(context, iconRes, "", color, 22);
        icon.setLayoutParams(new LinearLayout.LayoutParams(dp(context, 22), dp(context, 22)));
        box.addView(icon);
        TextView label = new TextView(context);
        label.setText(I18n.t(context, labelRes));
        label.setTextColor(color);
        label.setTextSize(11);
        label.setSingleLine(true); // label kept for accessibility only; the icon carries the meaning
        box.setContentDescription(I18n.t(context, labelRes));
        box.setSelected(active);
        box.setClickable(true);
        box.setOnClickListener(v -> { if (!active) onChoose.accept(grid); });
        return box;
    }

    /** One button of the pinned bottom bar: icon over a short label. */
    private static View barButton(Context context, int iconRes, String label, String accentHex, Runnable onClick) {
        LinearLayout b = new LinearLayout(context);
        b.setOrientation(LinearLayout.VERTICAL);
        b.setGravity(Gravity.CENTER);
        b.setMinimumHeight(dp(context, 56));
        b.setPadding(dp(context, 4), dp(context, 8), dp(context, 4), dp(context, 8));
        b.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        b.setBackground(rowRipple(context, dp(context, 18)));
        View icon = glyph(context, iconRes, "", C_TEXT, 22);
        icon.setLayoutParams(new LinearLayout.LayoutParams(dp(context, 22), dp(context, 22)));
        b.addView(icon);
        TextView t = new TextView(context);
        t.setText(stripEdgeEmoji(label));
        t.setTextColor(C_TEXT);
        t.setTextSize(12);
        t.setGravity(Gravity.CENTER);
        t.setMaxLines(2);
        t.setPadding(0, dp(context, 4), 0, 0);
        b.addView(t);
        b.setContentDescription(stripEdgeEmoji(label));
        b.setClickable(true);
        b.setOnClickListener(v -> onClick.run());
        return b;
    }

    /** A tinted module icon, or {@code fallback} text when module drawables cannot be loaded. */
    private static View glyph(Context context, int iconRes, String fallback, int color, int sizeDp) {
        Drawable d = loadModuleIcon(iconRes, color);
        if (d != null || fallback.isEmpty()) {
            ImageView iv = new ImageView(context);
            if (d != null) iv.setImageDrawable(d);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            return iv;
        }
        TextView tv = new TextView(context);
        tv.setText(fallback);
        tv.setTextColor(color);
        tv.setTextSize(sizeDp * 0.8f);
        tv.setGravity(Gravity.CENTER);
        tv.setIncludeFontPadding(false);
        return tv;
    }

    public static void showSimpleDialog(Context context, String title, String message) {
        try {
            IeDialog dlg = new IeDialog(context).title(title).message(message);
            dlg.primary(I18n.t(context, R.string.ig_dialog_ok), null);
            dlg.show();
        } catch (Exception e) {
            // handle UI crash fallback
        }
    }

    /** Search box above the category list; typing swaps the list for matching settings. */
    private static View buildSearchField(Context context, ScrollView scroll, java.util.function.Supplier<? extends View> mainList) {
        android.widget.EditText field = new android.widget.EditText(context);
        field.setSingleLine(true);
        field.setHint(I18n.t(context, R.string.ig_menu_search_hint));
        field.setHintTextColor(C_TEXT2);
        field.setTextColor(C_TEXT);
        field.setTextSize(15);
        field.setMinHeight(dp(context, 48));
        field.setPadding(dp(context, 16), dp(context, 10), dp(context, 16), dp(context, 10));
        field.setBackground(roundedColor(C_CARD, 14));
        field.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        field.setContentDescription(I18n.t(context, R.string.ig_menu_search_hint));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(dp(context, 16), dp(context, 4), dp(context, 16), dp(context, 10));
        field.setLayoutParams(lp);
        field.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence c, int a, int b, int d) {}
            @Override public void onTextChanged(CharSequence c, int a, int b, int d) {}
            @Override public void afterTextChanged(android.text.Editable e) {
                String q = e.toString();
                scroll.removeAllViews();
                scroll.addView(q.trim().isEmpty() ? mainList.get() : buildSearchResults(context, q));
                scroll.scrollTo(0, 0);
            }
        });
        return field;
    }

    private static LinearLayout buildSearchResults(Context context, String query) {
        java.util.Map<String, Object[]> sections = new java.util.HashMap<>();
        for (Object[] sec : MenuSearchIndex.SECTIONS) sections.put((String) sec[0], sec);
        java.util.List<String> labels = new java.util.ArrayList<>(), secTitles = new java.util.ArrayList<>();
        java.util.List<Object[]> rows = new java.util.ArrayList<>();
        for (Object[] r : MenuSearchIndex.ROWS) {
            Object[] sec = sections.get((String) r[2]);
            if (sec == null) continue;
            int labelRes = (Integer) r[0];
            String label;
            try {
                label = labelRes != 0 ? I18n.t(context, labelRes) : I18n.t(context, ExtrasFeatures.entry((String) r[1]).label);
            } catch (Throwable t) { continue; }
            labels.add(stripEdgeEmoji(label));
            secTitles.add(I18n.t(context, (Integer) sec[2]));
            rows.add(new Object[]{r[1], r[2], sec[1]});
        }
        // catalog features: same shape as index rows; the screen comes from the entry's section
        for (io.github.somilkhan.instaeclipse2.utils.feature.FeatureCatalog.Entry e
                : io.github.somilkhan.instaeclipse2.utils.feature.FeatureCatalog.ALL) {
            String screen = catalogScreen(e.section);
            Object[] sec = screen == null ? null : sections.get(screen);
            if (sec == null) continue;
            labels.add(I18n.t(context, e.label));
            secTitles.add(I18n.t(context, (Integer) sec[2]));
            rows.add(new Object[]{e.key, screen, sec[1]});
        }
        // sections themselves are searchable too
        for (Object[] sec : MenuSearchIndex.SECTIONS) {
            labels.add(I18n.t(context, (Integer) sec[2]));
            secTitles.add("");
            rows.add(new Object[]{null, sec[0], sec[1]});
        }
        LinearLayout list = new LinearLayout(context);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(24, 0, 24, 0);
        LinearLayout card = createGroupCard(context);
        java.util.List<Integer> hits = MenuSearch.search(query, labels, secTitles);
        for (int i : hits) {
            Object[] r = rows.get(i);
            String flag = (String) r[0];
            String section = (String) r[1];
            String sub = flag == null ? null : secTitles.get(i) + "  ·  "
                    + (searchValue(flag) ? I18n.t(context, R.string.feat_count_on, 1) : I18n.t(context, R.string.feat_count_off));
            card.addView(createMenuRow(context, (Integer) r[2], labels.get(i), A_PRIVACY, () -> openSection(context, section), sub));
        }
        if (hits.isEmpty()) {
            TextView none = new TextView(context);
            none.setText(I18n.t(context, R.string.ig_menu_search_empty));
            none.setTextColor(C_TEXT2);
            none.setTextSize(14);
            none.setGravity(Gravity.CENTER);
            none.setPadding(16, dp(context, 24), 16, dp(context, 24));
            list.addView(none);
        } else {
            list.addView(card);
        }
        return list;
    }

    /** The screen (show* method) that renders a catalog section; null for sections not yet in the menu. */
    static String catalogScreen(String section) {
        switch (section) {
            case io.github.somilkhan.instaeclipse2.utils.feature.FeatureCatalog.S_MESSAGES: return "showMessagesOptions";
            case io.github.somilkhan.instaeclipse2.utils.feature.FeatureCatalog.S_PROFILES: return "showProfilesOptions";
            case io.github.somilkhan.instaeclipse2.utils.feature.FeatureCatalog.S_GESTURES: return "showGesturesOptions";
            default: return null;
        }
    }

    private static boolean searchValue(String key) {
        return io.github.somilkhan.instaeclipse2.utils.feature.FeatureCatalog.entry(key) != null
                ? io.github.somilkhan.instaeclipse2.utils.feature.FeatureCatalog.raw(key) : flagValue(key);
    }

    /** Opens a main-menu section by its builder name (names come from MenuSearchIndex). */
    static void openSection(Context context, String name) {
        switch (name) {
            case "showAboutDialog": showAboutDialog(context); break;
            case "showClearCacheSection": showClearCacheSection(context); break;
            case "showDownloaderOptions": showDownloaderOptions(context); break;
            case "showHookHealth": showHookHealth(context); break;
            case "showMessagesOptions": showMessagesOptions(context); break;
            case "showRestartSection": showRestartSection(context); break;
            case "showThemeOptions": showThemeOptions(context); break;
            default: ModuleLog.line("(InstaEclipse | Menu): unknown section " + name);
        }
    }

    @SuppressLint("SetTextI18n")
    private static LinearLayout buildMainMenuLayout(Context context, boolean grid) {
        gridBuild = grid;
        try {
            return buildMainMenuRows(context);
        } finally {
            gridBuild = false;
        }
    }

    /** True only while the main menu is built in Grid view: rows become tiles, cards hold pairs. */
    private static boolean gridBuild;

    private static LinearLayout buildMainMenuRows(Context context) {
        LinearLayout mainLayout = new LinearLayout(context);
        mainLayout.setOrientation(LinearLayout.VERTICAL);
        mainLayout.setPadding(24, 0, 24, dp(context, 12));

        // Grouped like a phone's Settings app: Privacy, Messages, Browsing, Media, Personal, Eclipse.
        // Rows whose screen has a feature added in this release carry the "New" pill.
        mainLayout.addView(sectionHeader(context, I18n.t(context, R.string.cat_group_messages)));
        LinearLayout messages = createGroupCard(context);
        messages.addView(createMenuRow(context, R.drawable.ic_chat, I18n.t(context, R.string.menu_messages), A_PRIVACY, () -> showMessagesOptions(context), onCount(context, "hideNotesTray"), "messages"));
        mainLayout.addView(messages);


        mainLayout.addView(sectionHeader(context, I18n.t(context, R.string.feat_group_media)));
        LinearLayout media = createGroupCard(context);
        media.addView(createMenuRow(context, R.drawable.ic_download, I18n.t(context, R.string.ig_dialog_menu_downloader), A_MEDIA, () -> showDownloaderOptions(context), onCount(context, "enableViewOnceDownload", "enableViewOnceAutoSave", "offerAudioDownload", "downloaderUsernameFolder", "downloaderAddTimestamp"), "downloader"));
        mainLayout.addView(media);

        mainLayout.addView(sectionHeader(context, I18n.t(context, R.string.cat_group_personal)));
        LinearLayout personal = createGroupCard(context);
        personal.addView(createMenuRow(context, R.drawable.ic_palette, I18n.t(context, R.string.ig_dialog_menu_theme), A_SOCIAL, () -> showThemeOptions(context), onCount(context, "customThemeEnabled"), "theme"));
        mainLayout.addView(personal);

        mainLayout.addView(sectionHeader(context, I18n.t(context, R.string.cat_group_eclipse)));
        LinearLayout eclipse = createGroupCard(context);
        eclipse.addView(withNew(context, createMenuRow(context, R.drawable.ic_ui_shield, I18n.t(context, R.string.hook_health_title), A_TOOLS, () -> showHookHealth(context), hookHealthSummary(context), "hook_health"), true));
        eclipse.addView(createMenuRow(context, R.drawable.ic_restart, I18n.t(context, R.string.ig_dialog_menu_restart), A_TOOLS, () -> showRestartSection(context), null, "restart"));
        eclipse.addView(createMenuRow(context, R.drawable.ic_delete, I18n.t(context, R.string.ig_dialog_clear_cache), A_TOOLS, () -> showClearCacheSection(context), null, "clear_cache"));
        mainLayout.addView(eclipse);

        // Footer Credit
        TextView footer = new TextView(context);
        footer.setText("@somilkhan  ·  " + moduleVersion(context));
        footer.setTextColor(C_TEXT2);
        footer.setTextSize(13);
        footer.setPadding(16, 26, 16, 8);
        footer.setGravity(Gravity.CENTER_HORIZONTAL);
        mainLayout.addView(footer);

        return mainLayout;
    }

    /** Settings-app style group header: uppercase, letter-spaced, muted. */
    private static TextView sectionHeader(Context context, String text) {
        TextView header = new TextView(context);
        header.setText(text == null ? "" : text.toUpperCase(java.util.Locale.getDefault()));
        header.setTextColor(C_TEXT2);
        header.setTextSize(12);
        header.setTypeface(null, Typeface.BOLD);
        header.setLetterSpacing(0.08f);
        header.setPadding(20, 22, 16, 10);
        return header;
    }

    private static LinearLayout createGroupCard(Context context) {
        if (gridBuild) return new TileGroup(context);
        LinearLayout group = new LinearLayout(context);
        group.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable groupBg = new GradientDrawable();
        groupBg.setColor(C_CARD);
        groupBg.setCornerRadius(R_CARD);
        group.setBackground(groupBg);
        group.setPadding(6, 6, 6, 6);
        return group;
    }

    /** Grid view: adds tiles two per line; an odd last tile keeps half width. */
    private static final class TileGroup extends LinearLayout {
        private LinearLayout line;
        private View filler;

        TileGroup(Context context) {
            super(context);
            setOrientation(VERTICAL);
        }

        @Override
        public void addView(View tile) {
            int gap = dp(getContext(), 5);
            LayoutParams lp = new LayoutParams(0, LayoutParams.MATCH_PARENT, 1f);
            lp.setMargins(gap, gap, gap, gap);
            tile.setLayoutParams(lp);
            if (line == null || filler == null) {
                line = new LinearLayout(getContext());
                line.setOrientation(HORIZONTAL);
                super.addView(line);
                line.addView(tile);
                filler = new View(getContext());
                LayoutParams flp = new LayoutParams(0, 1, 1f);
                flp.setMargins(gap, gap, gap, gap);
                line.addView(filler, flp);
            } else {
                line.removeView(filler);
                filler = null;
                line.addView(tile);
            }
        }
    }

    /** labelWithEmoji carries an emoji since it's shared with the companion app's plain-text
     *  menu (which still wants it) — but here a real vector icon renders in the chip instead,
     *  so the emoji is stripped. Translators place it on either side of the text (leading in
     *  most locales, trailing in Arabic), so this strips from whichever end it's on rather than
     *  assuming a fixed position. */
    private static View createMenuRow(Context context, int iconRes, String labelWithEmoji, String accentHex, Runnable onClick) {
        return createMenuRow(context, iconRes, labelWithEmoji, accentHex, onClick, null);
    }

    /** "N on" / "Off" for a category, read live from FeatureFlags (counted every time the menu opens). */
    private static String onCount(Context context, String... flagNames) {
        return onCount(context, 0, flagNames);
    }

    /** Navigation: the switch count, plus "· Tab order changed" when the tab order isn't Instagram's. */
    private static String onCount(Context context, int extra, String... flagNames) {
        int on = extra;
        for (String name : flagNames) {
            try {
                java.lang.reflect.Field f = FeatureFlags.class.getField(name);
                if (f.getType() == boolean.class && f.getBoolean(null)) on++;
            } catch (Throwable ignored) {}
        }
        return on > 0 ? I18n.t(context, R.string.feat_count_on, on) : I18n.t(context, R.string.feat_count_off);
    }

    // ==== FLAG-BOUND ROWS ====
    // Rows bound to a FeatureFlags boolean by field name (read/written by reflection, like onCount),
    // so a menu is just a list of rows and no index→flag switch has to be kept in step with it.

    private static boolean flagValue(String flag) {
        try {
            return FeatureFlags.class.getField(flag).getBoolean(null);
        } catch (Throwable t) {
            return false;
        }
    }

    private static void setFlagValue(String flag, boolean value) {
        try {
            FeatureFlags.class.getField(flag).setBoolean(null, value);
        } catch (Throwable ignored) {}
    }

    /** Switch for FeatureFlags.{flag}: toggling sets the flag, saves, then runs {@code after} (may be null). */
    private static ToggleRow flagSwitch(Context context, int iconRes, String accentHex, int labelRes, String flag, Runnable after) {
        ToggleRow row = createSwitch(context, iconRes, accentHex, restartLabel(context, I18n.t(context, labelRes), flag), flagValue(flag));
        if (NEW_FLAGS.contains(flag)) row.markNew();
        row.setOnCheckedChangeListener((b, checked) -> {
            setFlagValue(flag, checked);
            SettingsManager.saveAllFlags();
            if (after != null) after.run();
        });
        return row;
    }

    /** FeatureFlags switches added in this release (catalog entries carry their own "since"). */
    static final java.util.Set<String> NEW_FLAGS = java.util.Collections.unmodifiableSet(new java.util.HashSet<>(
            java.util.Arrays.asList("profileFollowsYouLabel", "confirmFollow", "confirmUnfollow")));

    /** Appends "Restart Instagram to apply" for features that only install at startup. */
    private static String restartLabel(Context context, String label, String flag) {
        return io.github.somilkhan.instaeclipse2.utils.feature.RestartRequired.withNote(
                label, flag, I18n.t(context, R.string.ig_feat_restart_needed));
    }

    private static ToggleRow flagSwitch(Context context, int iconRes, String accentHex, int labelRes, String flag) {
        return flagSwitch(context, iconRes, accentHex, labelRes, flag, null);
    }

    /** Switch for an Extras feature, with the label and icon from its ExtrasFeatures entry. */
    private static ToggleRow extraSwitch(Context context, String accentHex, String flag, Runnable after) {
        ExtrasFeatures.Entry e = ExtrasFeatures.entry(flag);
        return flagSwitch(context, e.icon, accentHex, e.label, flag, after);
    }

    private static ToggleRow extraSwitch(Context context, String accentHex, String flag) {
        return extraSwitch(context, accentHex, flag, null);
    }

    /**
     * Adds the "Enable/Disable all" master switch plus a card holding {@code rows} to layout. The
     * master flips every row (each row's own listener sets its flag); any row change re-syncs it.
     * Returns the card so a menu can append extra rows to it.
     */
    private static LinearLayout addMasterGroup(Context context, LinearLayout layout, ToggleRow... rows) {
        ToggleRow master = createSwitch(context, I18n.t(context, R.string.ig_dialog_enable_disable_all), areAllEnabled(rows));
        CompoundButton.OnCheckedChangeListener flipAll = (b, checked) -> {
            for (ToggleRow r : rows) r.setChecked(checked);
        };
        master.setOnCheckedChangeListener(flipAll);
        for (ToggleRow r : rows) {
            r.addOnCheckedChangeListener((b, checked) -> {
                master.setOnCheckedChangeListener(null);
                master.setChecked(areAllEnabled(rows));
                master.setOnCheckedChangeListener(flipAll);
            });
        }

        layout.addView(createDivider(context));
        layout.addView(createEnableAllSwitch(context, master));
        layout.addView(createDivider(context));
        LinearLayout group = cardOf(context, rows);
        layout.addView(group);
        return group;
    }

    /** A grouped card holding the given rows. */
    private static LinearLayout cardOf(Context context, View... rows) {
        LinearLayout group = card(context);
        for (View r : rows) group.addView(r);
        return group;
    }

    /** InstaEclipse's own version, read from the module APK (works inside Instagram's process). */
    private static String moduleVersion(Context context) {
        try {
            String apk = io.github.somilkhan.instaeclipse2.Xposed.Module.moduleSourceDir;
            if (apk != null) {
                android.content.pm.PackageInfo pi = context.getPackageManager().getPackageArchiveInfo(apk, 0);
                if (pi != null && pi.versionName != null) return "v" + pi.versionName;
            }
        } catch (Throwable ignored) {}
        return I18n.t(context, R.string.version);
    }

    private static String hostVersion(Context context) {
        try {
            return context.getPackageManager().getPackageInfo(context.getPackageName(), 0).versionName;
        } catch (Throwable t) {
            return "?";
        }
    }

    /**
     * Version + health line under the menu title: InstaEclipse version, Instagram version, and how
     * many enabled features actually hooked on this Instagram build. Tapping the health chip lists
     * the ones that did not, which is what to check after Instagram updates itself.
     */
    private static View buildStatusChips(Context context) {
        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.HORIZONTAL);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setPadding(dp(context, 13), dp(context, 6), dp(context, 13), dp(context, 6));
        // The module version is already beside the title; only the Instagram version goes here.
        box.addView(statusChip(context, I18n.t(context, R.string.menu_chip_instagram, hostVersion(context)), C_TEXT2, null));

        java.util.Map<String, FeatureStatusTracker.HealthState> status = FeatureStatusTracker.getHealthStatus();
        java.util.List<String> runtime = new java.util.ArrayList<>();
        java.util.List<String> installed = new java.util.ArrayList<>();
        java.util.List<String> unverified = new java.util.ArrayList<>();
        java.util.List<String> failed = new java.util.ArrayList<>();
        for (java.util.Map.Entry<String, FeatureStatusTracker.HealthState> e : status.entrySet()) {
            String label = FeatureStatusTracker.getLabel(context, e.getKey());
            switch (e.getValue()) {
                case RUNTIME_OBSERVED: runtime.add(label); break;
                case INSTALLED: installed.add(label); break;
                case FAILED: failed.add(label + " — " + FeatureStatusTracker.getFailureReason(e.getKey())); break;
                case NOT_EXERCISED:
                default: unverified.add(label); break;
            }
        }
        java.util.Collections.sort(runtime);
        java.util.Collections.sort(installed);
        java.util.Collections.sort(unverified);
        java.util.Collections.sort(failed);
        int total = status.size();
        if (total > 0) {
            int color = !failed.isEmpty() ? C_DANGER
                    : (!installed.isEmpty() || !unverified.isEmpty()) ? 0xFFFF9F0A : 0xFF30D158;
            String summary = I18n.t(context, R.string.menu_health_summary,
                    runtime.size(), installed.size(), unverified.size(), failed.size());
            View health = statusChip(context, "●  " + summary, color, v -> {
                StringBuilder msg = new StringBuilder(I18n.t(context, R.string.menu_health_note));
                appendHealthGroup(msg, I18n.t(context, R.string.menu_health_runtime, runtime.size()), runtime);
                appendHealthGroup(msg, I18n.t(context, R.string.menu_health_installed, installed.size()), installed);
                appendHealthGroup(msg, I18n.t(context, R.string.menu_health_unverified, unverified.size()), unverified);
                appendHealthGroup(msg, I18n.t(context, R.string.menu_health_failed, failed.size()), failed);
                showSimpleDialog(context, I18n.t(context, R.string.menu_health_title), msg.toString());
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.leftMargin = dp(context, 3);
            health.setLayoutParams(lp);
            box.addView(health);
        }
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(context);
        hs.setHorizontalScrollBarEnabled(false);
        hs.addView(box);
        return hs;
    }

    private static void appendHealthGroup(StringBuilder out, String heading, java.util.List<String> rows) {
        if (rows.isEmpty()) return;
        out.append("\n\n").append(heading);
        for (String row : rows) out.append("\n•  ").append(row);
    }

    private static TextView statusChip(Context context, String text, int textColor, View.OnClickListener onClick) {
        TextView chip = new TextView(context);
        chip.setText(text);
        chip.setTextColor(textColor);
        chip.setTextSize(12);
        chip.setSingleLine(true);
        chip.setPadding(dp(context, 12), dp(context, 5), dp(context, 12), dp(context, 5));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(C_CARD);
        bg.setCornerRadius(dp(context, 14));
        bg.setStroke(1, C_HAIRLINE);
        chip.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = dp(context, 3);
        lp.rightMargin = dp(context, 3);
        chip.setLayoutParams(lp);
        if (onClick != null) {
            chip.setClickable(true);
            chip.setOnClickListener(onClick);
        }
        return chip;
    }

    private static View createMenuRow(Context context, int iconRes, String labelWithEmoji, String accentHex,
                                      Runnable onClick, String subtitleText) {
        return createMenuRow(context, iconRes, labelWithEmoji, accentHex, onClick, subtitleText, null);
    }

    /**
     * Main-menu entry: icon chip, title, one-line description (MenuDescriptions) and the live
     * "N on" count. In Grid view the same parts are stacked on a tile.
     */
    private static View createMenuRow(Context context, int iconRes, String labelWithEmoji, String accentHex,
                                      Runnable onClick, String subtitleText, String descKey) {
        int descRes = MenuDescriptions.of(descKey);
        if (descRes == 0 && !gridBuild) return createPlainMenuRow(context, iconRes, labelWithEmoji, accentHex, onClick, subtitleText);
        String desc = descRes == 0 ? null : I18n.t(context, descRes);
        boolean off = subtitleText == null || subtitleText.equals(I18n.t(context, R.string.feat_count_off));
        int countColor = off ? C_TEXT2 : io.github.somilkhan.instaeclipse2.utils.ui.Contrast.ensure(
                Color.parseColor(accentHex), C_CARD, 4.5);

        TextView title = new TextView(context);
        title.setText(stripEdgeEmoji(labelWithEmoji));
        title.setTextColor(C_TEXT);
        title.setTextSize(16);
        TextView descView = null;
        if (desc != null && !desc.isEmpty()) {
            descView = new TextView(context);
            descView.setText(desc);
            descView.setTextColor(C_TEXT2);
            descView.setTextSize(13);
        }
        TextView count = null;
        if (subtitleText != null) {
            count = new TextView(context);
            count.setText(subtitleText);
            count.setTextColor(countColor);
            count.setTextSize(12);
            count.setSingleLine(true);
        }

        if (gridBuild) {
            LinearLayout tile = new LinearLayout(context);
            tile.setOrientation(LinearLayout.VERTICAL);
            tile.setPadding(dp(context, 14), dp(context, 14), dp(context, 14), dp(context, 14));
            tile.setMinimumHeight(dp(context, 150));
            GradientDrawable bg = roundedColor(C_CARD, dp(context, 20));
            bg.setStroke(dp(context, 1), C_HAIRLINE);
            tile.setBackground(bg);
            tile.setForeground(rowRipple(context, dp(context, 20)));
            tile.setClickable(true);
            tile.setFocusable(true);
            View chip = buildIconChip(context, iconRes, accentHex);
            LinearLayout.LayoutParams clp = (LinearLayout.LayoutParams) chip.getLayoutParams();
            clp.width = clp.height = dp(context, 42);
            clp.rightMargin = 0;
            clp.bottomMargin = dp(context, 12);
            tile.addView(chip);
            title.setTypeface(null, Typeface.BOLD);
            tile.addView(title);
            if (descView != null) {
                descView.setMaxLines(3);
                descView.setEllipsize(android.text.TextUtils.TruncateAt.END);
                descView.setPadding(0, dp(context, 4), 0, 0);
                tile.addView(descView);
            }
            if (count != null) {
                count.setPadding(0, dp(context, 8), 0, 0);
                tile.addView(count);
            }
            tile.setOnClickListener(v -> onClick.run());
            return tile;
        }

        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(context, 8), dp(context, 10), dp(context, 8), dp(context, 10));
        row.setClickable(true);
        row.setFocusable(true);
        row.setMinimumHeight(dp(context, 56));
        row.setBackground(rowRipple(context, 16));
        LinearLayout texts = new LinearLayout(context);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        texts.addView(title);
        if (descView != null) {
            descView.setMaxLines(2);
            descView.setEllipsize(android.text.TextUtils.TruncateAt.END);
            descView.setPadding(0, dp(context, 2), 0, 0);
            texts.addView(descView);
        }
        row.addView(buildIconChip(context, iconRes, accentHex));
        row.addView(texts);
        if (count != null) {
            count.setPadding(dp(context, 8), 0, dp(context, 2), 0);
            row.addView(count);
        }
        View chevron = glyph(context, R.drawable.ic_chevron_right, "\u203A", C_TEXT2, 20);
        LinearLayout.LayoutParams chevLp = new LinearLayout.LayoutParams(dp(context, 20), dp(context, 20));
        chevLp.leftMargin = dp(context, 2);
        chevron.setLayoutParams(chevLp);
        row.addView(chevron);
        row.setOnClickListener(v -> onClick.run());
        return row;
    }

    /** Row without a description (search results). */
    private static View createPlainMenuRow(Context context, int iconRes, String labelWithEmoji, String accentHex,
                                           Runnable onClick, String subtitleText) {
        String label = stripEdgeEmoji(labelWithEmoji);

        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(context, 8), dp(context, 9), dp(context, 10), dp(context, 9));
        row.setClickable(true);
        row.setFocusable(true);
        row.setMinimumHeight(dp(context, 48)); // touch target (A10 / Phase 4)
        row.setBackground(rowRipple(context, 16));

        TextView labelView = new TextView(context);
        labelView.setText(label);
        labelView.setTextSize(16);
        labelView.setTextColor(C_TEXT);
        View labelBlock = labelView;
        if (subtitleText != null) {
            LinearLayout texts = new LinearLayout(context);
            texts.setOrientation(LinearLayout.VERTICAL);
            texts.addView(labelView);
            TextView sub = new TextView(context);
            sub.setText(subtitleText);
            sub.setTextSize(12);
            boolean off = subtitleText.equals(I18n.t(context, R.string.feat_count_off));
            // accent text kept readable on the card (WCAG AA 4.5:1)
            sub.setTextColor(off ? C_TEXT2 : io.github.somilkhan.instaeclipse2.utils.ui.Contrast.ensure(
                    Color.parseColor(accentHex), C_CARD, 4.5));
            texts.addView(sub);
            labelBlock = texts;
        }
        labelBlock.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        View chevron = glyph(context, R.drawable.ic_chevron_right, "\u203A", C_TEXT2, 20);
        LinearLayout.LayoutParams chevLp = new LinearLayout.LayoutParams(dp(context, 20), dp(context, 20));
        chevLp.rightMargin = dp(context, 4);
        chevron.setLayoutParams(chevLp);

        row.addView(buildIconChip(context, iconRes, accentHex));
        row.addView(labelBlock);
        row.addView(chevron);
        row.setOnClickListener(v -> onClick.run());
        return row;
    }

    private static GradientDrawable roundedColor(int color, int radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radiusDp);
        return d;
    }

    // Matches a run of emoji-ish codepoints (Unicode "Symbol, Other"/"Symbol, Modifier" plus
    // variation selectors and ZWJ) anchored to either end of the string, with any adjoining
    // whitespace. \p{So} covers the vast majority of emoji; the rest are combining marks used
    // alongside them (skin tone modifiers, VS16, ZWJ for multi-part emoji).
    private static final java.util.regex.Pattern LEADING_EMOJI =
            java.util.regex.Pattern.compile("^[\\p{So}\\p{Sk}\\u200D\\uFE0F]+\\s*");
    private static final java.util.regex.Pattern TRAILING_EMOJI =
            java.util.regex.Pattern.compile("\\s*[\\p{So}\\p{Sk}\\u200D\\uFE0F]+$");

    private static String stripEdgeEmoji(String text) {
        String stripped = LEADING_EMOJI.matcher(text).replaceFirst("");
        stripped = TRAILING_EMOJI.matcher(stripped).replaceFirst("");
        return stripped.trim();
    }



    private static View createDivider(Context context) {
        // Low-key spacer rather than a hard hairline — the grouped cards already delimit content,
        // so loose full-width rules between them looked dated. Kept as a small transparent gap.
        View divider = new View(context);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(context, 8));
        divider.setLayoutParams(params);
        divider.setBackgroundColor(Color.TRANSPARENT);
        return divider;
    }

    /** Thin inset hairline for separating rows *inside* a grouped card (e.g. radio lists). */
    private static View createHairline(Context context) {
        View line = new View(context);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1);
        params.setMargins(dp(context, 14), 0, dp(context, 14), 0);
        line.setLayoutParams(params);
        line.setBackgroundColor(C_HAIRLINE);
        return line;
    }

    /** Rounded ripple for any tappable row; falls back to a pressed-state drawable if unavailable. */
    private static Drawable rowRipple(Context ctx, int cornerPx) {
        try {
            GradientDrawable mask = new GradientDrawable();
            mask.setColor(Color.WHITE);
            mask.setCornerRadius(cornerPx);
            return new android.graphics.drawable.RippleDrawable(
                    android.content.res.ColorStateList.valueOf(C_PRESSED), null, mask);
        } catch (Throwable t) {
            StateListDrawable sld = new StateListDrawable();
            sld.addState(new int[]{android.R.attr.state_pressed}, roundedColor(C_PRESSED, cornerPx));
            sld.addState(new int[]{}, new ColorDrawable(Color.TRANSPARENT));
            return sld;
        }
    }

    /** One rounded "card" container idiom (matches the main menu) for grouping section rows. */
    private static LinearLayout card(Context ctx) {
        LinearLayout group = new LinearLayout(ctx);
        group.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(C_CARD);
        bg.setCornerRadius(R_CARD);
        group.setBackground(bg);
        group.setPadding(6, 6, 6, 6);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = 16;
        group.setLayoutParams(lp);
        return group;
    }

    /**
     * Clears the application's cache and restarts it.
     * Works for any package name this module is running in.
     *
     * @param context The application context.
     */
    private static void restartApp(Context context) {
        try {
            String packageName = context.getPackageName();
            Intent launchIntent = context.getPackageManager().getLaunchIntentForPackage(packageName);

            if (launchIntent != null) {
                clearAppCache(context);
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
                context.startActivity(launchIntent);
                Runtime.getRuntime().exit(0);
            } else {
                io.github.somilkhan.instaeclipse2.utils.toast.IeToast.makeText(context, I18n.t(context, R.string.ig_dialog_restart_not_found), Toast.LENGTH_SHORT).show();
            }
        } catch (Exception e) {
            String packageName = context.getPackageName();
            ModuleLog.line("InstaEclipse: Restart failed for " + packageName + " - " + e.getMessage());
            io.github.somilkhan.instaeclipse2.utils.toast.IeToast.makeText(context, I18n.t(context, R.string.ig_dialog_restart_failed, e.getMessage()), Toast.LENGTH_LONG).show();
        }
    }

    /**
     * Clears the cache directory for the current application.
     *
     * @param context The application context.
     */
    private static void clearAppCache(Context context) {
        try {
            File cacheDir = context.getCacheDir();
            if (cacheDir != null && cacheDir.isDirectory()) {
                deleteRecursive(cacheDir);
                ModuleLog.line("InstaEclipse: Cache cleared for " + context.getPackageName());
            } else {
                ModuleLog.line("InstaEclipse: Cache directory not found for " + context.getPackageName());
            }
        } catch (Exception e) {
            ModuleLog.line("InstaEclipse: Failed to clear cache for " + context.getPackageName() + " - " + e.getMessage());
        }
    }

    /**
     * Recursively deletes a file or directory.
     *
     * @param fileOrDirectory The file or directory to delete.
     */
    private static void deleteRecursive(File fileOrDirectory) {
        if (fileOrDirectory.isDirectory()) {
            File[] children = fileOrDirectory.listFiles();
            if (children != null) {
                for (File child : children) {
                    deleteRecursive(child);
                }
            }
        }
        // A direct result for a file or an empty directory
        fileOrDirectory.delete();
    }


    // ==== SECTIONS ====

    @SuppressLint("SetTextI18n")
    /** Launches Instagram's developer settings; needs Developer mode on and a restart to apply. */
    private static void openInstagramDevOptions(Context context) {
        if (!FeatureFlags.isDevEnabled) {
            showSimpleDialog(context, I18n.t(context, R.string.ig_dialog_dev_open_ig),
                    I18n.t(context, R.string.ig_dialog_dev_open_ig_needs_dev));
            return;
        }
        Activity activity = UIHookManager.getCurrentActivity();
        if (activity == null || activity.isFinishing()) {
            showSimpleDialog(context, I18n.t(context, R.string.ig_dialog_error), I18n.t(context, R.string.ig_dialog_instagram_not_ready));
            return;
        }
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("instagram://settings_devoptions"));
            i.setPackage(activity.getPackageName());
            activity.startActivity(i);
        } catch (Throwable t) {
            ModuleLog.line("InstaEclipse | ❌ Failed to open Instagram developer options: " + t);
            showSimpleDialog(context, I18n.t(context, R.string.ig_dialog_error), I18n.t(context, R.string.ig_dialog_unable_open_ui));
        }
    }

    /** Viewer for the persistent Unsent Messages log (captured by KeepUnsentMessagesHook). */
    public static void showThreadUnsent(Context context, String threadId) { showThreadUnsent(context, threadId, null); }

    /** Styled per-thread Unsent Messages viewer, opened from the in-thread bin button. */
    public static void showThreadUnsent(Context context, String threadId, String chatName) {
        LinearLayout layout = createSwitchLayout(context);

        // Never widen to every chat: an unknown thread (null) shows only the entries that were
        // logged without a chat, so one chat's unsent messages can't appear inside another.
        final java.util.List<io.github.somilkhan.instaeclipse2.utils.ghost.UnsentLog.Entry> entries =
                io.github.somilkhan.instaeclipse2.utils.ghost.UnsentLog.getForThread(threadId != null ? threadId : "");

        java.text.SimpleDateFormat fmt = new java.text.SimpleDateFormat("MMM d, HH:mm", java.util.Locale.getDefault());
        final String who = (chatName != null && !chatName.trim().isEmpty()) ? chatName.trim()
                : (threadId != null ? threadId : "unknown");

        if (!entries.isEmpty()) {
            layout.addView(createActionRow(context, R.drawable.ic_upload, I18n.t(context, R.string.ig_dialog_unsent_export), "#0A84FF", v -> {
                String path = exportUnsentJson(context, who, entries);
                io.github.somilkhan.instaeclipse2.utils.toast.IeToast.makeText(context, path != null
                        ? I18n.t(context, R.string.ig_dialog_unsent_exported, path)
                        : I18n.t(context, R.string.ig_toast_download_failed, "export"), Toast.LENGTH_LONG).show();
            }));
            layout.addView(createActionRow(context, R.drawable.ic_delete, I18n.t(context, R.string.ig_dialog_unsent_clear), "#FF453A", v -> {
                try {
                    IeDialog dlg = new IeDialog(context)
                            .title(I18n.t(context, R.string.ig_dialog_unsent_clear))
                            .message(I18n.t(context, R.string.ig_dialog_unsent_clear_confirm));
                    dlg.secondary(context.getString(android.R.string.cancel), null);
                    dlg.primary(I18n.t(context, R.string.ig_dialog_unsent_clear_yes), () -> {
                        io.github.somilkhan.instaeclipse2.utils.ghost.UnsentLog.clearThread(threadId != null ? threadId : "");
                        io.github.somilkhan.instaeclipse2.utils.toast.IeToast.makeText(context, I18n.t(context, R.string.ig_dialog_unsent_cleared), Toast.LENGTH_SHORT).show();
                        showThreadUnsent(context, threadId);
                    });
                    dlg.show();
                } catch (Throwable ignored) {}
            }));
            layout.addView(createDivider(context));
        }

        if (entries.isEmpty()) {
            layout.addView(createInfoSection(context, I18n.t(context, R.string.ig_dialog_unsent_title),
                    I18n.t(context, R.string.ig_dialog_unsent_empty)));
        } else {
            // One bordered card per deleted message: sender (accent) and time on top, text below.
            for (int i = 0; i < entries.size(); i++) {
                io.github.somilkhan.instaeclipse2.utils.ghost.UnsentLog.Entry e = entries.get(i);
                LinearLayout row = new LinearLayout(context);
                row.setOrientation(LinearLayout.VERTICAL);
                int pad = dp(context, 14);
                row.setPadding(pad, dp(context, 11), pad, dp(context, 12));
                android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
                bg.setColor(C_CARD);
                bg.setCornerRadius(R_CARD);
                bg.setStroke(Math.max(1, dp(context, 1)), 0x33FFFFFF);
                row.setBackground(bg);

                LinearLayout meta = new LinearLayout(context);
                meta.setGravity(Gravity.CENTER_VERTICAL);
                TextView sender = new TextView(context);
                sender.setText(e.sender);
                if (e.sender.isEmpty()) sender.setVisibility(View.GONE);
                sender.setTextColor(accent());
                sender.setTextSize(13);
                sender.setTypeface(Typeface.DEFAULT_BOLD);
                sender.setSingleLine(true);
                sender.setEllipsize(android.text.TextUtils.TruncateAt.END);
                meta.addView(sender, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
                TextView when = new TextView(context);
                when.setText(fmt.format(new java.util.Date(e.time)));
                when.setTextColor(C_TEXT2);
                when.setTextSize(12);
                when.setPadding(e.sender.isEmpty() ? 0 : dp(context, 8), 0, 0, 0);
                meta.addView(when);

                TextView body = new TextView(context);
                body.setText(e.text);
                body.setTextColor(C_TEXT);
                body.setTextSize(15);
                body.setPadding(0, dp(context, 5), 0, 0);
                body.setTextIsSelectable(true);
                row.addView(meta);
                row.addView(body);

                row.addView(createActionRow(context, R.drawable.ic_delete,
                        I18n.t(context, R.string.ie_unsent_remove_copy), "#FF453A", v -> {
                    IeDialog confirmation = new IeDialog(context)
                            .title(I18n.t(context, R.string.ie_unsent_remove_copy))
                            .message(I18n.t(context, R.string.ie_unsent_remove_copy_confirm));
                    confirmation.secondary(context.getString(android.R.string.cancel), null);
                    confirmation.primary(I18n.t(context, R.string.ie_unsent_remove_copy), () -> {
                                io.github.somilkhan.instaeclipse2.utils.ghost.UnsentLog.RemovalResult result =
                                        io.github.somilkhan.instaeclipse2.utils.ghost.UnsentLog.removeEntry(e);
                                int notice = result == io.github.somilkhan.instaeclipse2.utils.ghost.UnsentLog.RemovalResult.REMOVED
                                        ? R.string.ie_unsent_copy_removed
                                        : result == io.github.somilkhan.instaeclipse2.utils.ghost.UnsentLog.RemovalResult.STALE
                                        ? R.string.ie_unsent_copy_stale : R.string.ie_unsent_copy_remove_failed;
                                if (result != io.github.somilkhan.instaeclipse2.utils.ghost.UnsentLog.RemovalResult.FAILED)
                                    layout.removeView(row);
                                io.github.somilkhan.instaeclipse2.utils.toast.IeToast.makeText(context,
                                        I18n.t(context, notice), Toast.LENGTH_SHORT).show();
                            });
                    confirmation.show();
                }));

                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                lp.setMargins(0, i == 0 ? dp(context, 4) : dp(context, 8), 0, 0);
                layout.addView(row, lp);
            }
        }

        showSectionDialog(context, who != null && !who.isEmpty() ? who : I18n.t(context, R.string.ig_dialog_unsent_title), layout, () -> {});
    }

    /** Write the thread's unsent messages as JSON into Download/Eclipse2/<chat>/ ; returns a
     *  display path, or null on failure. Uses MediaStore on API 29+, direct file otherwise. */
    private static String exportUnsentJson(Context context, String chatName,
                                           java.util.List<io.github.somilkhan.instaeclipse2.utils.ghost.UnsentLog.Entry> entries) {
        try {
            String safe = chatName.replaceAll("[^A-Za-z0-9._-]", "_");
            if (safe.length() > 40) safe = safe.substring(0, 40);
            String fileName = "unsent_" + new java.text.SimpleDateFormat("yyyyMMdd_HHmmss",
                    java.util.Locale.US).format(new java.util.Date()) + ".json";

            org.json.JSONObject root = new org.json.JSONObject();
            root.put("chat", chatName);
            root.put("exported_at", System.currentTimeMillis());
            org.json.JSONArray arr = new org.json.JSONArray();
            java.text.SimpleDateFormat iso = new java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", java.util.Locale.US);
            for (io.github.somilkhan.instaeclipse2.utils.ghost.UnsentLog.Entry e : entries) {
                org.json.JSONObject o = new org.json.JSONObject();
                o.put("time", e.time);
                o.put("time_iso", iso.format(new java.util.Date(e.time)));
                if (e.sender != null && !e.sender.isEmpty()) o.put("sender", e.sender);
                o.put("text", e.text);
                arr.put(o);
            }
            root.put("messages", arr);
            byte[] data = root.toString(2).getBytes(java.nio.charset.StandardCharsets.UTF_8);
            String relDir = "Download/Eclipse2/" + safe;

            if (android.os.Build.VERSION.SDK_INT >= 29) {
                android.content.ContentValues cv = new android.content.ContentValues();
                cv.put(android.provider.MediaStore.Downloads.DISPLAY_NAME, fileName);
                cv.put(android.provider.MediaStore.Downloads.MIME_TYPE, "application/json");
                cv.put(android.provider.MediaStore.Downloads.RELATIVE_PATH, relDir);
                android.net.Uri uri = context.getContentResolver().insert(
                        android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
                if (uri != null) {
                    try (java.io.OutputStream os = context.getContentResolver().openOutputStream(uri)) {
                        if (os != null) { os.write(data); os.flush(); }
                    }
                    return relDir + "/" + fileName;
                }
            }
            // Fallback: direct file into public Downloads.
            java.io.File dir = new java.io.File(
                    android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS),
                    "Eclipse2/" + safe);
            if (dir.exists() || dir.mkdirs()) {
                java.io.File out = new java.io.File(dir, fileName);
                try (java.io.FileOutputStream fos = new java.io.FileOutputStream(out)) { fos.write(data); }
                return out.getAbsolutePath();
            }
            return null;
        } catch (Throwable t) {
            ModuleLog.line("(IE|UnsentExport) ❌ " + t.getMessage());
            return null;
        }
    }

    private static void showUnsentMessages(Context context) {
        LinearLayout layout = createSwitchLayout(context);

        java.util.List<io.github.somilkhan.instaeclipse2.utils.ghost.UnsentLog.Entry> entries =
                io.github.somilkhan.instaeclipse2.utils.ghost.UnsentLog.getAll();

        if (entries.isEmpty()) {
            layout.addView(createInfoSection(context, I18n.t(context, R.string.ig_dialog_ghost_keep_unsent),
                    I18n.t(context, R.string.ig_dialog_unsent_empty)));
            showSectionDialog(context, I18n.t(context, R.string.ig_dialog_unsent_title), layout, () -> {});
            return;
        }

        // Folder drill-down (like the story cache): one folder per chat/thread. Entries come
        // newest-first, so the first non-empty sender seen for a thread is its most recent label.
        java.util.LinkedHashMap<String, java.util.List<io.github.somilkhan.instaeclipse2.utils.ghost.UnsentLog.Entry>> byThread =
                new java.util.LinkedHashMap<>();
        java.util.HashMap<String, String> nameFor = new java.util.HashMap<>();
        for (io.github.somilkhan.instaeclipse2.utils.ghost.UnsentLog.Entry e : entries) {
            String key = (e.thread == null || e.thread.isEmpty()) ? "" : e.thread;
            byThread.computeIfAbsent(key, k -> new java.util.ArrayList<>()).add(e);
            if (!nameFor.containsKey(key) && e.sender != null && !e.sender.trim().isEmpty()) {
                nameFor.put(key, e.sender.trim());
            }
        }

        LinearLayout foldersCard = card(context);
        for (java.util.Map.Entry<String, java.util.List<io.github.somilkhan.instaeclipse2.utils.ghost.UnsentLog.Entry>> t : byThread.entrySet()) {
            final String threadId = t.getKey();
            final int count = t.getValue().size();
            // Prefer the live resolved thread name (updated from the header on every thread open) over
            // the per-entry sender captured at log time — the latter can be stale/wrong (e.g. a token
            // grabbed before the name resolved), and the live map is always the most current label.
            String name = io.github.somilkhan.instaeclipse2.utils.ghost.ThreadNames.resolve(threadId);
            if (name == null || name.isEmpty()) {
                name = nameFor.get(threadId); // stored per-entry sender fallback
            }
            if (name == null || name.isEmpty()) {
                name = threadId.isEmpty() ? I18n.t(context, R.string.ig_dialog_unsent_unknown_chat) : threadId;
            }
            final String display = name;
            foldersCard.addView(createActionRow(context, R.drawable.ic_folder,
                    display + "   (" + count + ")", "#5E5CE6",
                    v -> showThreadUnsent(context, threadId.isEmpty() ? null : threadId, display)));
        }
        layout.addView(foldersCard);

        layout.addView(createActionRow(context, R.drawable.ic_delete, I18n.t(context, R.string.ig_dialog_unsent_clear), "#FF453A", v -> {
            try {
                IeDialog dlg = new IeDialog(context)
                        .title(I18n.t(context, R.string.ig_dialog_unsent_clear))
                        .message(I18n.t(context, R.string.ig_dialog_unsent_clear_confirm));
                dlg.secondary(context.getString(android.R.string.cancel), null);
                dlg.primary(I18n.t(context, R.string.ig_dialog_unsent_clear_yes), () -> {
                    io.github.somilkhan.instaeclipse2.utils.ghost.UnsentLog.clear();
                    io.github.somilkhan.instaeclipse2.utils.toast.IeToast.makeText(context, I18n.t(context, R.string.ig_dialog_unsent_cleared), Toast.LENGTH_SHORT).show();
                    showUnsentMessages(context); // refresh
                });
                dlg.show();
            } catch (Throwable ignored) {}
        }));

        showSectionDialog(context, I18n.t(context, R.string.ig_dialog_unsent_title), layout, () -> {});
    }

    /** DM extras: keep disappearing/unsent messages, edit history, chat tools, inbox cleanup. */
    private static void showMessagesOptions(Context context) {
        // Eclipse 2 Minimal (v7): Messages holds only Hide Notes.
        LinearLayout layout = createSwitchLayout(context);
        layout.addView(cardOf(context,
                flagSwitch(context, R.drawable.ic_block, "#5E5CE6", R.string.ig_dialog_distraction_hide_notes_tray, "hideNotesTray")));
        showSectionDialog(context, I18n.t(context, R.string.menu_messages), layout, () -> {});
    }



    /** Bottom navigation bar (#238): hide tabs, reorder them, pick the startup tab, gestures. */
    /** Which tab Instagram opens on (FeatureFlags.startupTab). */
    /** #238: reorder the bottom-nav tabs (FeatureFlags.navTabOrder). */
    private static void disableAllSwitches(ToggleRow[] switches, ToggleRow master, ToggleRow onlyInDMSwitch) {
        for (ToggleRow s : switches) {
            if (s == onlyInDMSwitch) {
                s.setEnabled(s.isChecked());
            } else {
                s.setEnabled(!s.isChecked());
            }
        }
        master.setEnabled(false);
    }

    private static void updateMasterSwitch(ToggleRow enableAllRow, ToggleRow[] switches, ToggleRow disableReelsSwitch, ToggleRow onlyInDMSwitch) {
        enableAllRow.setOnCheckedChangeListener(null);
        enableAllRow.setChecked(areAllEnabled(switches));
        enableAllRow.setOnCheckedChangeListener((buttonView, isChecked) -> {
            for (ToggleRow s : switches) {
                s.setChecked(isChecked);
            }
            onlyInDMSwitch.setEnabled(disableReelsSwitch.isChecked());
        });
    }


    /** Feed: what shows up in it (clean-feed filters) and how posts render. */
    /** Reels & Stories: forced reel quality, reel scrolling/scrubber, story behaviour. */

    /**
     * Builds the grouped "Lock" card: the two independent lock toggles (Lock DMs / Lock whole app —
     * enable either, or both), the "always ask" option, and the set/change-passcode row. Disabling
     * either lock requires the current passcode.
     */
    private static LinearLayout buildLockCard(Context context) {
        LinearLayout cardView = card(context);

        // 1. Set / change the passcode (shared by both locks; stored as a salted SHA-256 hash).
        cardView.addView(createActionRow(context, R.drawable.ic_shield,
                I18n.t(context, R.string.ig_dialog_misc_lock_dms_set), "#BF5AF2",
                v -> promptChangeDmPasscode(context)));

        // 2. Lock whole app — gate the ENTIRE app (independent of Lock DMs).
        ToggleRow lockApp = createSwitch(context, R.drawable.ic_shield, "#BF5AF2",
                I18n.t(context, R.string.ig_dialog_misc_lock_whole_app), FeatureFlags.lockWholeApp);
        lockApp.setOnCheckedChangeListener((b, checked) -> {
            if (suppressLockToggle) return;
            if (!checked && FeatureFlags.lockDirectPasscode != null && !FeatureFlags.lockDirectPasscode.isEmpty()) {
                suppressLockToggle = true;
                lockApp.setChecked(true);
                suppressLockToggle = false;
                promptDisableLock(context, lockApp, true);
            } else {
                FeatureFlags.lockWholeApp = checked;
                SettingsManager.saveAllFlags();
            }
        });
        cardView.addView(lockApp);

        // 3. Lock DMs — gate just the DM inbox.
        ToggleRow lockDms = createSwitch(context, R.drawable.ic_shield, "#BF5AF2",
                I18n.t(context, R.string.ig_dialog_misc_lock_dms), FeatureFlags.lockDirectMessages);
        lockDms.setOnCheckedChangeListener((b, checked) -> {
            if (suppressLockToggle) return;
            if (!checked && FeatureFlags.lockDirectPasscode != null && !FeatureFlags.lockDirectPasscode.isEmpty()) {
                suppressLockToggle = true;
                lockDms.setChecked(true);
                suppressLockToggle = false;
                promptDisableLock(context, lockDms, false);
            } else {
                FeatureFlags.lockDirectMessages = checked;
                SettingsManager.saveAllFlags();
            }
        });
        cardView.addView(lockDms);

        // 4. Re-lock every time — re-prompt whenever you leave the locked surface (not just on close).
        ToggleRow alwaysAsk = createSwitch(context, R.drawable.ic_shield, "#BF5AF2",
                I18n.t(context, R.string.ig_dialog_misc_lock_dms_always), FeatureFlags.lockDirectAlways);
        alwaysAsk.setOnCheckedChangeListener((b, checked) -> {
            FeatureFlags.lockDirectAlways = checked;
            SettingsManager.saveAllFlags();
        });
        cardView.addView(alwaysAsk);

        // 5. Use fingerprint — prompt biometrics on unlock when the device has one enrolled.
        ToggleRow useFp = createSwitch(context, R.drawable.ic_shield, "#BF5AF2",
                I18n.t(context, R.string.ig_dialog_misc_lock_fingerprint), FeatureFlags.lockUseFingerprint);
        useFp.setOnCheckedChangeListener((b, checked) -> {
            FeatureFlags.lockUseFingerprint = checked;
            SettingsManager.saveAllFlags();
        });
        cardView.addView(useFp);

        // 6. Lockable Saved collections (#219) — 🔒 button in a collection; uses the code above.
        ToggleRow lockColl = createSwitch(context, R.drawable.ic_shield, "#BF5AF2",
                I18n.t(context, R.string.ig_locked_coll_setting_short), FeatureFlags.lockSavedCollections);
        lockColl.setOnCheckedChangeListener((b, checked) -> {
            FeatureFlags.lockSavedCollections = checked;
            SettingsManager.saveAllFlags();
        });
        cardView.addView(lockColl);

        return cardView;
    }

    /** Likes & Comments: like gestures, copy/search in comments and captions. */
    /** Profiles: follows-you label, follower toast, follow-list export, Saved on profile. */
    // ==== CATALOG ROWS ====
    // Rows for FeatureCatalog entries (declarative features added in 0.10.0): one renderer for every
    // type, so a feature only needs its catalog line, strings and hook.

    /** {@code label} followed by the yellow "New" pill. */
    private static CharSequence newLabel(Context context, CharSequence label) {
        return io.github.somilkhan.instaeclipse2.utils.ui.NewBadge.append(label, I18n.t(context, R.string.badge_new),
                context.getResources().getDisplayMetrics().density);
    }

    /** Adds a card with every catalog entry of {@code section}; nothing when the section has none. */
    private static void addCatalogCard(Context context, LinearLayout layout, String section, String accentHex) {
        java.util.List<io.github.somilkhan.instaeclipse2.utils.feature.FeatureCatalog.Entry> entries =
                io.github.somilkhan.instaeclipse2.utils.feature.FeatureCatalog.section(section);
        if (entries.isEmpty()) return;
        java.util.Map<String, View> rows = new java.util.LinkedHashMap<>();
        Runnable syncParents = () -> {
            for (io.github.somilkhan.instaeclipse2.utils.feature.FeatureCatalog.Entry e : entries) {
                if (e.parent != null && rows.get(e.key) != null) {
                    setRowEnabled(rows.get(e.key), io.github.somilkhan.instaeclipse2.utils.feature.FeatureCatalog.on(e.parent));
                }
            }
        };
        for (io.github.somilkhan.instaeclipse2.utils.feature.FeatureCatalog.Entry e : entries) {
            rows.put(e.key, catalogRow(context, e, accentHex, syncParents));
        }
        syncParents.run();
        layout.addView(cardOf(context, rows.values().toArray(new View[0])));
    }

    private static View catalogRow(Context context, io.github.somilkhan.instaeclipse2.utils.feature.FeatureCatalog.Entry e,
                                   String accentHex, Runnable afterChange) {
        String label = I18n.t(context, e.label);
        if (e.restart) label = label + " · " + I18n.t(context, R.string.ig_feat_restart_needed);
        String summary = e.summary == 0 ? null : I18n.t(context, e.summary);
        switch (e.type) {
            case BOOL: {
                ToggleRow row = createSwitch(context, e.icon, accentHex, label,
                        io.github.somilkhan.instaeclipse2.utils.feature.FeatureCatalog.raw(e.key));
                row.setSummary(summary);
                if (e.isNew()) row.markNew();
                row.setOnCheckedChangeListener((b, checked) -> {
                    io.github.somilkhan.instaeclipse2.utils.feature.FeatureCatalog.set(e.key, checked);
                    SettingsManager.saveAllFlags();
                    afterChange.run();
                });
                return row;
            }
            default: {
                CharSequence title = e.isNew() ? newLabel(context, label) : label;
                View row = createActionRow(context, e.icon, label, accentHex, v -> editCatalogValue(context, e, v, afterChange));
                TextView t = (TextView) findFirstText(row);
                if (t != null) t.setText(title);
                setCatalogSubtitle(context, row, e, summary);
                return row;
            }
        }
    }

    /** Summary line for value rows: the current value, then the description. */
    private static void setCatalogSubtitle(Context context, View row, io.github.somilkhan.instaeclipse2.utils.feature.FeatureCatalog.Entry e, String summary) {
        if (!(row instanceof LinearLayout)) return;
        String value = catalogValueText(context, e);
        String text = summary == null ? value : value + " · " + summary;
        Object tag = row.getTag(R.id.ie_catalog_subtitle);
        TextView sub;
        if (tag instanceof TextView) {
            sub = (TextView) tag;
        } else {
            TextView label = (TextView) findFirstText(row);
            if (label == null || !(label.getParent() instanceof LinearLayout)) return;
            LinearLayout parent = (LinearLayout) label.getParent();
            int i = parent.indexOfChild(label);
            LinearLayout texts = new LinearLayout(context);
            texts.setOrientation(LinearLayout.VERTICAL);
            texts.setLayoutParams(label.getLayoutParams());
            parent.removeViewAt(i);
            label.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
            texts.addView(label);
            sub = new TextView(context);
            sub.setTextSize(12);
            sub.setTextColor(C_TEXT2);
            texts.addView(sub);
            parent.addView(texts, i);
            row.setTag(R.id.ie_catalog_subtitle, sub);
        }
        sub.setText(text);
    }

    private static String catalogValueText(Context context, io.github.somilkhan.instaeclipse2.utils.feature.FeatureCatalog.Entry e) {
        Object v = io.github.somilkhan.instaeclipse2.utils.feature.FeatureCatalog.value(e);
        switch (e.type) {
            case CHOICE: {
                int i = v instanceof Integer ? (Integer) v : e.def;
                return e.choices != null && i >= 0 && i < e.choices.length ? I18n.t(context, e.choices[i]) : String.valueOf(i);
            }
            case NUMBER:
                return String.valueOf(v);
            case TEXT: {
                int n = io.github.somilkhan.instaeclipse2.utils.feature.FeatureCatalog.lines(e.key).size();
                return n == 0 ? I18n.t(context, R.string.feat_count_off) : I18n.t(context, R.string.cat_items_count, n);
            }
            default:
                return "";
        }
    }

    private static void editCatalogValue(Context context, io.github.somilkhan.instaeclipse2.utils.feature.FeatureCatalog.Entry e,
                                         View row, Runnable afterChange) {
        android.app.AlertDialog.Builder b = new android.app.AlertDialog.Builder(context);
        b.setTitle(I18n.t(context, e.label));
        Runnable done = () -> {
            SettingsManager.saveAllFlags();
            setCatalogSubtitle(context, row, e, e.summary == 0 ? null : I18n.t(context, e.summary));
            afterChange.run();
        };
        if (e.type == io.github.somilkhan.instaeclipse2.utils.feature.FeatureCatalog.Type.CHOICE) {
            String[] items = new String[e.choices.length];
            for (int i = 0; i < items.length; i++) items[i] = I18n.t(context, e.choices[i]);
            Object cur = io.github.somilkhan.instaeclipse2.utils.feature.FeatureCatalog.value(e);
            b.setSingleChoiceItems(items, cur instanceof Integer ? (Integer) cur : e.def, (d, which) -> {
                io.github.somilkhan.instaeclipse2.utils.feature.FeatureCatalog.set(e.key, which);
                done.run();
                d.dismiss();
            });
            b.setNegativeButton(android.R.string.cancel, null);
        } else {
            android.widget.EditText input = new android.widget.EditText(context);
            Object cur = io.github.somilkhan.instaeclipse2.utils.feature.FeatureCatalog.value(e);
            if (e.type == io.github.somilkhan.instaeclipse2.utils.feature.FeatureCatalog.Type.NUMBER) {
                input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_SIGNED);
                input.setHint(e.range[0] + " – " + e.range[1]);
            } else {
                input.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
                input.setMinLines(4);
                input.setHint(R.string.cat_text_hint);
            }
            input.setText(cur == null ? "" : String.valueOf(cur));
            int pad = dp(context, 20);
            android.widget.FrameLayout wrap = new android.widget.FrameLayout(context);
            wrap.setPadding(pad, dp(context, 8), pad, 0);
            wrap.addView(input);
            b.setView(wrap);
            b.setPositiveButton(android.R.string.ok, (d, w) -> {
                String t = input.getText().toString();
                if (e.type == io.github.somilkhan.instaeclipse2.utils.feature.FeatureCatalog.Type.NUMBER) {
                    int n;
                    try { n = Integer.parseInt(t.trim()); } catch (NumberFormatException ex) { n = e.def; }
                    io.github.somilkhan.instaeclipse2.utils.feature.FeatureCatalog.set(e.key,
                            io.github.somilkhan.instaeclipse2.utils.feature.FeatureCatalog.clamp(e, n));
                } else {
                    io.github.somilkhan.instaeclipse2.utils.feature.FeatureCatalog.set(e.key, t.length() > 20000 ? t.substring(0, 20000) : t);
                }
                done.run();
            });
            b.setNegativeButton(android.R.string.cancel, null);
        }
        b.show();
    }

    /** Appends the "New" pill to a menu row's label when {@code isNew}. */
    private static View withNew(Context context, View row, boolean isNew) {
        if (!isNew) return row;
        View t = findFirstText(row);
        if (t instanceof TextView) ((TextView) t).setText(newLabel(context, ((TextView) t).getText()));
        return row;
    }

    /** True when {@code section} has a feature added in this release (the menu row gets the pill). */
    private static boolean sectionHasNew(String... sections) {
        for (String sec : sections) {
            for (io.github.somilkhan.instaeclipse2.utils.feature.FeatureCatalog.Entry e
                    : io.github.somilkhan.instaeclipse2.utils.feature.FeatureCatalog.section(sec)) {
                if (e.isNew()) return true;
            }
        }
        return false;
    }

    /** Count of switched-on catalog features in the sections, for a menu row's subtitle. */
    private static int catalogOn(String... sections) {
        int n = 0;
        for (String sec : sections) {
            for (io.github.somilkhan.instaeclipse2.utils.feature.FeatureCatalog.Entry e
                    : io.github.somilkhan.instaeclipse2.utils.feature.FeatureCatalog.section(sec)) {
                if (e.type == io.github.somilkhan.instaeclipse2.utils.feature.FeatureCatalog.Type.BOOL
                        && io.github.somilkhan.instaeclipse2.utils.feature.FeatureCatalog.raw(e.key)) n++;
            }
        }
        return n;
    }

    /** Hook health: safe mode, quarantined hooks and the slowest installs of this start. */
    private static void showHookHealth(Context context) {
        LinearLayout layout = createSwitchLayout(context);
        boolean safe = io.github.somilkhan.instaeclipse2.utils.hooks.HookLoader.isSafeMode();
        java.util.Map<String, String> q = io.github.somilkhan.instaeclipse2.utils.hooks.HookLoader.quarantined();
        layout.addView(createInfoSection(context, I18n.t(context, R.string.hook_health_state),
                I18n.t(context, safe ? R.string.hook_health_safe_mode : q.isEmpty() ? R.string.hook_health_ok : R.string.hook_health_some_paused)));
        if (safe) {
            layout.addView(cardOf(context, createActionRow(context, R.drawable.ic_restart, I18n.t(context, R.string.hook_health_exit_safe_mode), A_TOOLS, v -> {
                io.github.somilkhan.instaeclipse2.utils.hooks.HookLoader.exitSafeMode();
                showRestartSection(context);
            })));
        }
        StringBuilder paused = new StringBuilder();
        for (java.util.Map.Entry<String, String> e : q.entrySet()) {
            if (paused.length() > 0) paused.append('\n');
            paused.append(e.getKey()).append(" — ").append(e.getValue());
        }
        layout.addView(createInfoSection(context, I18n.t(context, R.string.hook_health_paused),
                paused.length() == 0 ? I18n.t(context, R.string.hook_health_none) : paused.toString()));
        if (!q.isEmpty()) {
            layout.addView(cardOf(context, createActionRow(context, R.drawable.ic_restart, I18n.t(context, R.string.hook_health_retry), A_TOOLS, v -> {
                io.github.somilkhan.instaeclipse2.utils.hooks.HookLoader.resetQuarantine();
                showRestartSection(context);
            })));
        }
        java.util.List<String> slow = io.github.somilkhan.instaeclipse2.utils.hooks.HookLoader.slowest(8);
        layout.addView(createInfoSection(context, I18n.t(context, R.string.hook_health_slowest,
                        io.github.somilkhan.instaeclipse2.utils.hooks.HookLoader.totalInstallMs()),
                slow.isEmpty() ? I18n.t(context, R.string.hook_health_none) : android.text.TextUtils.join("\n", slow)));
        layout.addView(createInfoSection(context, "", I18n.t(context, R.string.hook_health_hint)));
        showSectionDialog(context, I18n.t(context, R.string.hook_health_title), layout, () -> {});
    }

    private static String hookHealthSummary(Context context) {
        if (io.github.somilkhan.instaeclipse2.utils.hooks.HookLoader.isSafeMode()) return I18n.t(context, R.string.hook_health_safe_mode);
        int n = io.github.somilkhan.instaeclipse2.utils.hooks.HookLoader.quarantined().size();
        return n == 0 ? I18n.t(context, R.string.hook_health_ok) : I18n.t(context, R.string.hook_health_n_paused, n);
    }

    /** Gestures: pull to refresh, tab swipes, Home re-tap and Back, zoom, previews. */
    /** One catalog section as its own screen, with optional action rows (open a viewer, ...) on top. */
    public static void showCatalogSection(Context context, String section, String accentHex, View... top) {
        LinearLayout layout = createSwitchLayout(context);
        if (top != null && top.length > 0) layout.addView(cardOf(context, top));
        addCatalogCard(context, layout, section, accentHex);
        showSectionDialog(context, I18n.t(context, io.github.somilkhan.instaeclipse2.utils.feature.FeatureCatalog.sectionTitle(section)), layout, () -> {});
    }

    /** Main-menu row for a catalog section: "N on" count and the "New" pill. */
    private static View catalogMenuRow(Context context, int iconRes, String section, String accentHex, Runnable open) {
        return withNew(context, createMenuRow(context, iconRes,
                I18n.t(context, io.github.somilkhan.instaeclipse2.utils.feature.FeatureCatalog.sectionTitle(section)), accentHex, open,
                onCount(context, catalogOn(section)), section), sectionHasNew(section));
    }

    /** Action row (icon, label, tap) for use on top of {@link #showCatalogSection}. */
    public static View actionRow(Context context, int iconRes, String label, String accentHex, Runnable onTap) {
        return createActionRow(context, iconRes, label, accentHex, v -> onTap.run());
    }

    /** App & Account: account limit, notification fix, InstaEclipse's own toasts. */
    /** Android's "Open by default" page for Instagram (API 31+), else its app info page. */
    private static void openLinkHandlingSettings(Context context) {
        String pkg = context.getPackageName();
        android.net.Uri data = android.net.Uri.parse("package:" + pkg);
        for (String action : linkSettingsActions(android.os.Build.VERSION.SDK_INT)) {
            try {
                context.startActivity(new android.content.Intent(action, data)
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
                return;
            } catch (Throwable ignored) { /* try the next page */ }
        }
        android.widget.Toast.makeText(context, I18n.t(context, R.string.ig_open_links_here_failed), android.widget.Toast.LENGTH_SHORT).show();
    }

    /** Pure, unit-tested: settings pages to try, best first. */
    static String[] linkSettingsActions(int sdk) {
        String details = "android.settings.APPLICATION_DETAILS_SETTINGS";
        return sdk >= 31 ? new String[]{"android.settings.APP_OPEN_BY_DEFAULT_SETTINGS", details} : new String[]{details};
    }

    /** Top-level "Lock" section (Privacy group) — the grouped passcode-lock card. */
    /** Hide Specific Chats: account-scoped manager and an independent optional header shortcut. */
    /** Unwraps an Activity from a Context (dialogs run inside IG's activity, possibly wrapped). */
    private static Activity activityOf(Context c) {
        while (c instanceof android.content.ContextWrapper) {
            if (c instanceof Activity) return (Activity) c;
            c = ((android.content.ContextWrapper) c).getBaseContext();
        }
        return null;
    }

    /** Manager listing hidden chats with per-row unhide buttons. */
    private static boolean suppressLockToggle = false;

    /** A numeric passcode field for the lock dialogs: the dialog's rounded input, centered and large. */
    /** Turning the Lock-DMs toggle OFF requires the current passcode. */
    /** Turning a lock toggle OFF requires the current passcode; on success disable + save, otherwise
     *  the toggle stays on. wholeApp=true disables the whole-app lock, else the DM lock.
     *  Cancel / ✕ leave the toggle on. */
    /** If a DM passcode already exists, require the current one before changing it. */
    private static void setRowEnabled(View row, boolean on) {
        row.setEnabled(on);
        row.setAlpha(on ? 1f : 0.4f);
    }

    /** The format, or "Device default", with a sample of the current time. */
    /** Date format chooser: presets shown as today's date in that format, plus a custom pattern. */
    private static View findFirstText(View v) {
        if (v instanceof TextView) return v;
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                View c = g.getChildAt(i);
                if (c instanceof TextView && ((TextView) c).getText().length() > 2) return c;
                View inner = findFirstText(c);
                if (inner != null && ((TextView) inner).getText().length() > 2) return inner;
            }
        }
        return null;
    }

    // ── Piko ports (batch 2): pickers ──────────────────────────────────────────

    /** Multi-select over {@code choices}, saved as CSV in storyFilterTypes or storyFilterUsers. */
    /** Custom share domain: replaces instagram.com in links Instagram copies or shares. */
    /** Prompt for a new passcode (empty clears it). */
    private static void showThemeOptions(Context context) {
        LinearLayout layout = createSwitchLayout(context);

        // ---- Colors ----
        // Enable-custom-theme + open the full color customizer.
        ToggleRow themeSwitch = createSwitch(context, R.drawable.ic_palette, "#FF2D55",
                restartLabel(context, I18n.t(context, R.string.theme_enable), "customThemeEnabled"), FeatureFlags.customThemeEnabled);
        themeSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            FeatureFlags.customThemeEnabled = isChecked;
            SettingsManager.saveAllFlags();
            io.github.somilkhan.instaeclipse2.mods.ui.theme.IgThemeEngine.invalidate();
            io.github.somilkhan.instaeclipse2.mods.ui.theme.IgThemeHook.refreshCurrentActivity();
        });

        LinearLayout colorsCard = card(context);
        colorsCard.addView(themeSwitch);
        colorsCard.addView(createActionRow(context, R.drawable.ic_palette,
                I18n.t(context, R.string.theme_customize), "#FF2D55", v -> {
                    if (ModuleActivityLauncher.launch(context,
                            "io.github.somilkhan.instaeclipse2.ui.theme.ThemeCustomizerActivity", null)) {
                        if (currentDialog != null) {
                            try { currentDialog.dismiss(); } catch (Exception ignored) {}
                            currentDialog = null;
                        }
                    }
                }));
        // Follow the phone's mode, like the customizer: in dark mode pick the dark theme, in light
        // mode the light-mode behaviour.
        if (io.github.somilkhan.instaeclipse2.mods.ui.theme.IgThemeEngine.isNightNow()) {
            colorsCard.addView(createActionRow(context, R.drawable.ic_palette,
                    I18n.t(context, R.string.theme_dark_mode) + ": " + darkModeLabel(context, FeatureFlags.themePresetId),
                    "#FF2D55", v -> pickDarkModeTheme(context)));
        } else {
            colorsCard.addView(createActionRow(context, R.drawable.ic_palette,
                    I18n.t(context, R.string.theme_light_mode) + ": " + lightModeLabel(context, FeatureFlags.themeLightPresetId),
                    "#FF2D55", v -> pickLightModeTheme(context)));
        }
        layout.addView(sectionHeader(context, I18n.t(context, R.string.theme_section_colors)));
        layout.addView(colorsCard);

        addCatalogCard(context, layout, io.github.somilkhan.instaeclipse2.utils.feature.FeatureCatalog.S_PERSONAL, A_SOCIAL);
        showSectionDialog(context, I18n.t(context, R.string.theme_title), layout, () -> {
        });
    }

    private static String lightModeLabel(Context context, int value) {
        if (value == 0) return I18n.t(context, R.string.theme_light_same);
        if (value == -1) return I18n.t(context, R.string.theme_light_stock);
        return io.github.somilkhan.instaeclipse2.mods.ui.theme.ThemePresets.getDisplayName(context, value);
    }

    private static String darkModeLabel(Context context, int value) {
        if (value == 0) return I18n.t(context, R.string.theme_section_custom);
        return io.github.somilkhan.instaeclipse2.mods.ui.theme.ThemePresets.getDisplayName(context, value);
    }

    /** Dark-mode theme: one of the dark presets, or the custom palette when that is in use. */
    private static void pickDarkModeTheme(Context context) {
        int[] presets = io.github.somilkhan.instaeclipse2.mods.ui.theme.ThemePresets.darkModeChoices();
        final int[] values;
        if (FeatureFlags.themePresetId == 0) {
            values = new int[presets.length + 1];
            System.arraycopy(presets, 0, values, 1, presets.length);
        } else {
            values = presets;
        }
        String[] labels = new String[values.length];
        int sel = 0;
        for (int i = 0; i < values.length; i++) {
            labels[i] = darkModeLabel(context, values[i]);
            if (values[i] == FeatureFlags.themePresetId) sel = i;
        }
        new IeDialog(context)
                .title(I18n.t(context, R.string.theme_dark_mode))
                .choices(labels, sel, which -> {
                    FeatureFlags.themePresetId = values[which];
                    SettingsManager.saveAllFlags();
                    if (currentDialog != null) {
                        try { currentDialog.dismiss(); } catch (Exception ignored) {}
                        currentDialog = null;
                    }
                    io.github.somilkhan.instaeclipse2.mods.ui.theme.IgThemeEngine.invalidate();
                    io.github.somilkhan.instaeclipse2.mods.ui.theme.IgThemeHook.refreshCurrentActivity();
                })
                .show();
    }

    /** Light-mode behaviour of the custom theme (#251): same theme, stock Instagram, or a preset. */
    private static void pickLightModeTheme(Context context) {
        final int[] values = io.github.somilkhan.instaeclipse2.mods.ui.theme.ThemePresets.lightModeChoices();
        String[] labels = new String[values.length];
        int sel = 0;
        for (int i = 0; i < values.length; i++) {
            labels[i] = lightModeLabel(context, values[i]);
            if (values[i] == FeatureFlags.themeLightPresetId) sel = i;
        }
        new IeDialog(context)
                .title(I18n.t(context, R.string.theme_light_mode))
                .choices(labels, sel, which -> {
                    FeatureFlags.themeLightPresetId = values[which];
                    SettingsManager.saveAllFlags();
                    if (currentDialog != null) {
                        try { currentDialog.dismiss(); } catch (Exception ignored) {}
                        currentDialog = null;
                    }
                    io.github.somilkhan.instaeclipse2.mods.ui.theme.IgThemeEngine.invalidate();
                    io.github.somilkhan.instaeclipse2.mods.ui.theme.IgThemeHook.refreshCurrentActivity();
                })
                .show();
    }

    /** Grouped card: Custom Font (toggle + picker) and Custom Emoji (toggle + picker). Shared by the
     *  Custom Theme section. Applies on next Instagram start. */
    private static class RadioRow extends LinearLayout {
        private final TextView checkmark;

        RadioRow(Context context, String label, boolean checked) {
            super(context);
            setOrientation(HORIZONTAL);
            setPadding(8, 4, 8, 4);
            setGravity(Gravity.CENTER_VERTICAL);
            setClickable(true);
            setFocusable(true);

            StateListDrawable bg = new StateListDrawable();
            bg.addState(new int[]{android.R.attr.state_pressed}, new ColorDrawable(C_PRESSED));
            bg.addState(new int[]{}, new ColorDrawable(Color.TRANSPARENT));
            setBackground(bg);

            TextView labelView = new TextView(context);
            labelView.setText(label);
            labelView.setTextColor(Color.WHITE);
            labelView.setTextSize(16);
            labelView.setPadding(0, 20, 16, 20);
            LayoutParams lp = new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f);
            labelView.setLayoutParams(lp);

            checkmark = new TextView(context);
            checkmark.setText("✓");
            checkmark.setTextColor(accent());
            checkmark.setTextSize(18);
            checkmark.setTypeface(null, Typeface.BOLD);
            checkmark.setVisibility(checked ? VISIBLE : INVISIBLE);

            addView(labelView);
            addView(checkmark);
        }

        void setChecked(boolean checked) {
            checkmark.setVisibility(checked ? VISIBLE : INVISIBLE);
        }
    }

    private static String downloadQualityLabel(Context context, int ceiling) {
        return ceiling <= 0 ? I18n.t(context, R.string.ie_download_best)
                : I18n.t(context, R.string.ie_download_ceiling, ceiling);
    }

    private static void showDownloadQuality(Context context) {
        int[] ceilings = {0, 2160, 1440, 1080, 720, 480};
        String[] labels = new String[ceilings.length];
        int selected = 0;
        for (int i = 0; i < ceilings.length; i++) {
            labels[i] = downloadQualityLabel(context, ceilings[i]);
            if (ceilings[i] == FeatureFlags.downloaderQualityMaxShortSide) selected = i;
        }
        new android.app.AlertDialog.Builder(context)
                .setTitle(I18n.t(context, R.string.ie_download_quality))
                .setSingleChoiceItems(labels, selected, (dialog, which) -> {
                    // An explicit ceiling only has meaning in custom mode.
                    FeatureFlags.downloaderUseOriginal = false;
                    FeatureFlags.downloaderQualityMaxShortSide = ceilings[which];
                    SettingsManager.saveAllFlags();
                    dialog.dismiss();
                }).setNegativeButton(android.R.string.cancel, null).show();
    }

    private static void showDownloaderOptions(Context context) {
        LinearLayout layout = createSwitchLayout(context);

        ToggleRow original = createSwitch(context, R.drawable.ic_download, "#FF9F0A",
                I18n.t(context, R.string.ie_downloader_use_original), FeatureFlags.downloaderUseOriginal);
        layout.addView(original);
        layout.addView(createInfoSection(context, "", I18n.t(context, R.string.ie_downloader_mode_hint)));
        View quality = createActionRow(context, R.drawable.ic_download,
                I18n.t(context, R.string.ie_download_quality) + " · "
                        + downloadQualityLabel(context, FeatureFlags.downloaderQualityMaxShortSide),
                "#FF9F0A", v -> showDownloadQuality(context));
        layout.addView(quality);
        ToggleRow compatibility = createSwitch(context, R.drawable.ic_tune, "#FF9F0A",
                I18n.t(context, R.string.ie_download_compatibility), FeatureFlags.downloaderCompatibility);
        compatibility.setOnCheckedChangeListener((b, checked) -> {
            FeatureFlags.downloaderCompatibility = checked;
            SettingsManager.saveAllFlags();
        });
        ToggleRow lowerFallback = createSwitch(context, R.drawable.ic_download, "#FF9F0A",
                I18n.t(context, R.string.ie_download_fallback), FeatureFlags.downloaderAllowFallback);
        lowerFallback.setOnCheckedChangeListener((b, checked) -> {
            FeatureFlags.downloaderAllowFallback = checked;
            SettingsManager.saveAllFlags();
        });
        layout.addView(compatibility);
        layout.addView(lowerFallback);
        Runnable updateCustomControls = () -> {
            boolean custom = !FeatureFlags.downloaderUseOriginal;
            quality.setEnabled(custom);
            quality.setAlpha(custom ? 1f : 0.38f);
            compatibility.setEnabled(custom);
            lowerFallback.setEnabled(custom);
        };
        original.setOnCheckedChangeListener((b, checked) -> {
            FeatureFlags.downloaderUseOriginal = checked;
            updateCustomControls.run();
            SettingsManager.saveAllFlags();
        });
        updateCustomControls.run();
        layout.addView(createInfoSection(context, "", I18n.t(context, R.string.ie_download_quality_hint)));


        // Eclipse 2 Minimal (v7): only the view-once save switches remain.
        layout.addView(createDivider(context));
        layout.addView(cardOf(context,
                // View-once (#266) — long-press a view-once DM bubble to save its photo/video.
                flagSwitch(context, R.drawable.ic_download, "#FF9F0A", R.string.ig_dialog_downloader_view_once, "enableViewOnceDownload"),
                flagSwitch(context, R.drawable.ic_download, "#FF9F0A", R.string.ig_dialog_downloader_view_once_auto, "enableViewOnceAutoSave"),
                flagSwitch(context, R.drawable.ic_download, "#FF9F0A", R.string.ig_dialog_downloader_offer_audio, "offerAudioDownload")));

        // Where and how files are saved.
        String folderRaw = FeatureFlags.downloaderCustomPath.isEmpty()
                ? android.os.Environment.getExternalStorageDirectory().getAbsolutePath()
                        + "/Download/Eclipse2"
                : FeatureFlags.downloaderCustomPath;
        // Strip everything up to and including the primary storage root ("…/0/")
        // so "/storage/emulated/0/Download/Eclipse2" → "Download/Eclipse2"
        String folderDisplay = folderRaw.replaceFirst("^.*/0/", "");
        layout.addView(sectionHeader(context, I18n.t(context, R.string.ig_dialog_section_downloader_settings)));
        // The folder is picked with the system folder picker, which only the companion app can run.
        TextView folderHint = new TextView(context);
        folderHint.setText(I18n.t(context, R.string.ig_downloader_folder_hint));
        folderHint.setTextSize(13);
        folderHint.setTextColor(C_TEXT2);
        folderHint.setPadding(40, 0, 32, 20);
        LinearLayout folderBlock = new LinearLayout(context);
        folderBlock.setOrientation(LinearLayout.VERTICAL);
        folderBlock.addView(createInfoSection(context, I18n.t(context, R.string.ig_dialog_downloader_folder), folderDisplay));
        folderBlock.addView(folderHint);
        layout.addView(cardOf(context,
                folderBlock,
                flagSwitch(context, R.drawable.ic_folder, "#FF9F0A", R.string.ig_dialog_downloader_username_subfolder, "downloaderUsernameFolder"),
                flagSwitch(context, R.drawable.ic_timer, "#FF9F0A", R.string.ig_dialog_downloader_add_timestamp, "downloaderAddTimestamp")));
        addCatalogCard(context, layout, io.github.somilkhan.instaeclipse2.utils.feature.FeatureCatalog.S_DOWNLOADS, A_MEDIA);

        showSectionDialog(context, I18n.t(context, R.string.ig_dialog_section_downloader), layout, () -> {});
    }

    /** Post ⋮ menu extras (copy link/image, media info, playback speed) and upload/Instants tweaks. */
    /** Viewer for the 24h story cache — a list per author; tap to view; plus a clear action. */
    /** Level 2: the cached stories for one username. */
    private static void showUserStories(Context context, String author,
                                        java.util.List<io.github.somilkhan.instaeclipse2.utils.media.StoryCache.Entry> list) {
        LinearLayout layout = createSwitchLayout(context);
        LinearLayout cardView = card(context);
        java.text.SimpleDateFormat fmt = new java.text.SimpleDateFormat("MMM d, HH:mm", java.util.Locale.getDefault());
        for (io.github.somilkhan.instaeclipse2.utils.media.StoryCache.Entry e : list) {
            String label = (e.video ? "🎬  " : "🖼  ") + fmt.format(new java.util.Date(e.at))
                    + (e.isExpired() ? "   ·  Expired" : "");
            cardView.addView(createActionRow(context, e.video ? R.drawable.ic_movie : R.drawable.ic_eye,
                    label, "#FF9F0A", v -> openCachedStory(context, e)));
        }
        layout.addView(cardView);
        showSectionDialog(context, author, layout, () -> {});
    }

    /** Opens one cached story full-screen: ImageView for photos, VideoView for videos. */
    private static void openCachedStory(Context context, io.github.somilkhan.instaeclipse2.utils.media.StoryCache.Entry e) {
        try {
            android.app.Dialog dialog = new android.app.Dialog(context, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
            android.widget.FrameLayout root = new android.widget.FrameLayout(context);
            root.setBackgroundColor(Color.BLACK);
            root.setOnClickListener(v -> dialog.dismiss());
            if (e.video) {
                android.widget.VideoView vv = new android.widget.VideoView(context);
                android.widget.FrameLayout.LayoutParams lp = new android.widget.FrameLayout.LayoutParams(-1, -1);
                lp.gravity = Gravity.CENTER;
                vv.setLayoutParams(lp);
                vv.setVideoPath(e.path);
                vv.setOnPreparedListener(mp -> { mp.setLooping(true); vv.start(); });
                root.addView(vv);
            } else {
                android.widget.ImageView iv = new android.widget.ImageView(context);
                iv.setLayoutParams(new android.widget.FrameLayout.LayoutParams(-1, -1));
                iv.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
                iv.setImageBitmap(android.graphics.BitmapFactory.decodeFile(e.path));
                root.addView(iv);
            }
            // Native-ish story chrome: a full progress segment at the very top, then a header row
            // (author + time) with a Saved/Expired badge — so it reads like IG's own story viewer.
            float d = context.getResources().getDisplayMetrics().density;
            int pad = Math.round(12 * d);

            View bar = new View(context);
            bar.setBackgroundColor(Color.WHITE);
            android.widget.FrameLayout.LayoutParams barLp = new android.widget.FrameLayout.LayoutParams(-1, Math.round(3 * d));
            barLp.leftMargin = pad; barLp.rightMargin = pad; barLp.topMargin = Math.round(8 * d);
            bar.setLayoutParams(barLp);
            root.addView(bar);

            LinearLayout header = new LinearLayout(context);
            header.setOrientation(LinearLayout.HORIZONTAL);
            header.setGravity(Gravity.CENTER_VERTICAL);
            android.widget.FrameLayout.LayoutParams hLp = new android.widget.FrameLayout.LayoutParams(-1, -2);
            hLp.topMargin = Math.round(16 * d); hLp.leftMargin = pad; hLp.rightMargin = pad;
            header.setLayoutParams(hLp);

            TextView name = new TextView(context);
            String who = (e.author == null || e.author.isEmpty()) ? "story" : e.author;
            java.text.SimpleDateFormat f2 = new java.text.SimpleDateFormat("MMM d, HH:mm", java.util.Locale.getDefault());
            name.setText(who + "   " + f2.format(new java.util.Date(e.at)));
            name.setTextColor(Color.WHITE);
            name.setTextSize(14);
            name.setTypeface(null, android.graphics.Typeface.BOLD);
            LinearLayout.LayoutParams nLp = new LinearLayout.LayoutParams(0, -2, 1f);
            name.setLayoutParams(nLp);
            header.addView(name);

            TextView badge = new TextView(context);
            boolean expired = e.isExpired();
            badge.setText(expired ? "Expired" : "Saved");
            badge.setTextColor(Color.WHITE);
            badge.setTextSize(11);
            badge.setTypeface(null, android.graphics.Typeface.BOLD);
            badge.setPadding(Math.round(10 * d), Math.round(4 * d), Math.round(10 * d), Math.round(4 * d));
            android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
            bg.setColor(expired ? Color.parseColor("#FF453A") : accent());
            bg.setCornerRadius(Math.round(10 * d));
            badge.setBackground(bg);
            header.addView(badge);
            root.addView(header);

            // Save-to-gallery button (bottom-right): copies the cached file to the gallery.
            TextView save = new TextView(context);
            save.setText("⤓ Save");
            save.setTextColor(Color.WHITE);
            save.setTextSize(14);
            save.setTypeface(null, android.graphics.Typeface.BOLD);
            save.setPadding(Math.round(18 * d), Math.round(10 * d), Math.round(18 * d), Math.round(10 * d));
            android.graphics.drawable.GradientDrawable sbg = new android.graphics.drawable.GradientDrawable();
            sbg.setColor(Color.parseColor("#CC0A84FF"));
            sbg.setCornerRadius(Math.round(22 * d));
            save.setBackground(sbg);
            android.widget.FrameLayout.LayoutParams sLp = new android.widget.FrameLayout.LayoutParams(-2, -2);
            sLp.gravity = Gravity.BOTTOM | Gravity.END;
            sLp.rightMargin = pad; sLp.bottomMargin = Math.round(28 * d);
            save.setLayoutParams(sLp);
            save.setOnClickListener(v -> saveCachedStoryToGallery(context, e));
            root.addView(save);

            dialog.setContentView(root);
            dialog.show();
        } catch (Throwable t) {
            io.github.somilkhan.instaeclipse2.utils.toast.IeToast.makeText(context, "Couldn't open story", Toast.LENGTH_SHORT).show();
        }
    }

    /** Copies a cached story's local file into the gallery/download folder (off the UI thread). */
    private static void saveCachedStoryToGallery(Context context, io.github.somilkhan.instaeclipse2.utils.media.StoryCache.Entry e) {
        io.github.somilkhan.instaeclipse2.utils.toast.IeToast.makeText(context, I18n.t(context, R.string.ig_story_cache_saving), Toast.LENGTH_SHORT).show();
        io.github.somilkhan.instaeclipse2.mods.media.FeedVideoDownloadHook.saveLocalFileToGallery(
                context, e.path,
                (e.author == null || e.author.isEmpty()) ? "story" : e.author, e.id, e.video,
                I18n.t(context, R.string.ig_story_cache_saved), I18n.t(context, R.string.ig_story_cache_save_fail));
    }

    private static Activity unwrapActivity(Context context) {
        while (context instanceof android.content.ContextWrapper wrapper) {
            if (context instanceof Activity a) return a;
            context = wrapper.getBaseContext();
        }
        return null;
    }

    @SuppressLint("SetTextI18n")
    private static void showAboutDialog(Context context) {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setGravity(Gravity.CENTER_HORIZONTAL);
        layout.setPadding(dp(context, 8), dp(context, 12), dp(context, 8), dp(context, 8));

        // App icon on a soft accent halo (pops in when the page opens).
        android.widget.FrameLayout halo = new android.widget.FrameLayout(context);
        GradientDrawable glow = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{(accent() & 0x00FFFFFF) | 0x55000000, 0x33BF5AF2});
        glow.setShape(GradientDrawable.OVAL);
        halo.setBackground(glow);
        ImageView icon = new ImageView(context);
        Drawable launcher = loadModuleDrawable(R.mipmap.ic_launcher_round);
        if (launcher != null) icon.setImageDrawable(launcher);
        android.widget.FrameLayout.LayoutParams ilp = new android.widget.FrameLayout.LayoutParams(dp(context, 76), dp(context, 76));
        ilp.gravity = Gravity.CENTER;
        halo.addView(icon, ilp);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(dp(context, 104), dp(context, 104));
        hlp.gravity = Gravity.CENTER_HORIZONTAL;
        layout.addView(halo, hlp);

        TextView title = new TextView(context);
        title.setText(I18n.t(context, R.string.ig_dialog_title));
        title.setTextColor(C_TEXT);
        title.setTextSize(24f);
        title.setTypeface(null, Typeface.BOLD);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, dp(context, 12), 0, 0);
        layout.addView(title);

        TextView tagline = new TextView(context);
        tagline.setText(I18n.t(context, R.string.about_tagline));
        tagline.setTextColor(C_TEXT2);
        tagline.setTextSize(14f);
        tagline.setGravity(Gravity.CENTER);
        tagline.setPadding(0, dp(context, 2), 0, dp(context, 10));
        layout.addView(tagline);

        // Version chips + feature health (same chips as the menu header).
        View chips = buildStatusChips(context);
        layout.addView(chips);

        LinearLayout links = card(context);
        links.addView(createActionRow(context, R.drawable.ic_github_logo, I18n.t(context, R.string.about_source), "#8E8E93",
                v -> openLink(context, io.github.somilkhan.instaeclipse2.utils.core.ExportBrand.GITHUB)));
        links.addView(createActionRow(context, R.drawable.ic_telegram_logo, I18n.t(context, R.string.about_channel), "#29B6F6",
                v -> openLink(context, io.github.somilkhan.instaeclipse2.utils.core.ExportBrand.TELEGRAM)));
        links.addView(createActionRow(context, R.drawable.ic_github_logo, I18n.t(context, R.string.about_contributors), "#BF5AF2",
                v -> openLink(context, io.github.somilkhan.instaeclipse2.utils.core.RepoLinks.CONTRIBUTORS_URL)));
        layout.addView(links);

        TextView footer = new TextView(context);
        footer.setText(I18n.t(context, R.string.about_footer));
        footer.setTextColor(C_TEXT2);
        footer.setTextSize(12f);
        footer.setGravity(Gravity.CENTER);
        footer.setPadding(0, dp(context, 14), 0, 0);
        layout.addView(footer);

        showSectionDialog(context, I18n.t(context, R.string.ig_dialog_section_about), layout, () -> {
        });

        // Entrance: icon pops in, the rest rises in just after it.
        halo.setScaleX(0.6f);
        halo.setScaleY(0.6f);
        halo.setAlpha(0f);
        halo.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(420)
                .setInterpolator(new android.view.animation.OvershootInterpolator(1.6f)).start();
        icon.setRotation(-25f);
        icon.animate().rotation(0f).setDuration(520)
                .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
        int i = 0;
        float d = context.getResources().getDisplayMetrics().density;
        for (View v : new View[]{title, tagline, chips, links, footer}) {
            v.setAlpha(0f);
            v.setTranslationY(12 * d);
            v.animate().alpha(1f).translationY(0f).setStartDelay(120 + 60L * i++).setDuration(260)
                    .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
        }
    }

    private static void openLink(Context context, String url) {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(i);
        } catch (Throwable ignored) {
        }
    }

    /** A drawable from the module's own APK, in its own colours. */
    private static Drawable loadModuleDrawable(int res) {
        try {
            return io.github.somilkhan.instaeclipse2.compat.XModuleResources.createInstance(io.github.somilkhan.instaeclipse2.Xposed.Module.moduleSourceDir, null)
                    .getDrawable(res, null);
        } catch (Throwable t) {
            return null;
        }
    }

    @SuppressLint("SetTextI18n")
    private static void showRestartSection(Context context) {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(60, 40, 60, 40);
        layout.setGravity(Gravity.CENTER_HORIZONTAL);

        TextView message = new TextView(context);
        message.setText(I18n.t(context, R.string.ig_dialog_restart_message));
        message.setTextColor(Color.WHITE);
        message.setTextSize(18f);
        message.setGravity(Gravity.CENTER);
        message.setPadding(0, 0, 0, 30);

        layout.addView(message);
        layout.addView(createActionRow(context, R.drawable.ic_restart, I18n.t(context, R.string.ig_dialog_restart_now), "#FF453A", v -> restartApp(context)));

        showSectionDialog(context, I18n.t(context, R.string.ig_dialog_section_restart), layout, () -> {
        });
    }


    private static void showClearCacheSection(Context context) {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(60, 40, 60, 40);
        layout.setGravity(Gravity.CENTER_HORIZONTAL);

        TextView message = new TextView(context);
        message.setText(I18n.t(context, R.string.ig_dialog_clear_cache_message));
        message.setTextColor(Color.WHITE);
        message.setTextSize(16f);
        message.setGravity(Gravity.CENTER);
        message.setPadding(0, 0, 0, 30);

        layout.addView(message);
        layout.addView(createActionRow(context, R.drawable.ic_delete, I18n.t(context, R.string.ig_dialog_clear_cache_now), "#FF9F0A", v -> {
            io.github.somilkhan.instaeclipse2.utils.core.DexKitCache.clearCache();
            restartApp(context);
        }));

        showSectionDialog(context, I18n.t(context, R.string.ig_dialog_section_clear_cache), layout, () -> {});
    }

    /**
     * Auto-Clear Cache — its own Tools section, separate from the hooks-cache clear above.
     * Clears Instagram's media cache automatically when the app is closed/backgrounded, if the
     * cache is over the chosen size. Cache only (IG regenerates it); never touches app data.
     */
    // ==== HELPERS ====

    @SuppressLint("SetTextI18n")
    /** Section pages opened from another section (e.g. Ghost Mode -> Send read receipts to): the
     *  parent is hidden, not dismissed, so Back can bring it back as it was. {dialog, title} */
    private static final java.util.ArrayDeque<Object[]> sectionStack = new java.util.ArrayDeque<>();
    private static String currentSectionTitle; // null while the main menu (or nothing) is showing

    private static void clearSectionStack() {
        for (Object[] e : sectionStack) {
            try { ((AlertDialog) e[0]).dismiss(); } catch (Exception ignored) {}
        }
        sectionStack.clear();
        currentSectionTitle = null;
    }

    private static void showSectionDialog(Context context, String title, LinearLayout contentLayout, Runnable onSave) {
        AlertDialog toDismiss = null, toHide = null;
        if (currentDialog != null) {
            if (currentSectionTitle != null && !currentSectionTitle.equals(title) && currentDialog.isShowing()) {
                toHide = currentDialog; // opened from another section: keep it to come back to
                sectionStack.push(new Object[]{currentDialog, currentSectionTitle});
            } else {
                if (currentSectionTitle == null) {
                    ScrollView sv = mainScroll.get();
                    if (sv != null) mainScrollY = sv.getScrollY();
                }
                toDismiss = currentDialog;
            }
            currentDialog = null;
        }

        LinearLayout container = new LinearLayout(context);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(0, 0, 0, 0);
        container.setBackgroundColor(C_SHEET);
        container.setFitsSystemWindows(true);

        // Pinned header row: back arrow + title (full page, like the main menu)
        LinearLayout header = new LinearLayout(context);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setPadding(20, dp(context, 10), 24, 14);
        header.setGravity(Gravity.CENTER_VERTICAL);

        TextView backBtn = new TextView(context);
        backBtn.setText("‹");
        backBtn.setTextColor(accent());
        backBtn.setTextSize(34);
        backBtn.setIncludeFontPadding(false);
        backBtn.setGravity(Gravity.CENTER);
        backBtn.setMinWidth(0);
        backBtn.setMinimumWidth(0);
        int bp = dp(context, 6);
        backBtn.setPadding(bp, bp, dp(context, 16), bp);
        StateListDrawable backBtnBg = new StateListDrawable();
        backBtnBg.addState(new int[]{android.R.attr.state_pressed}, roundedColor(C_PRESSED, dp(context, 10)));
        backBtnBg.addState(new int[]{}, new ColorDrawable(Color.TRANSPARENT));
        backBtn.setBackground(backBtnBg);
        backBtn.setClickable(true);
        backBtn.setFocusable(true);
        backBtn.setOnClickListener(v -> {
            onSave.run();
            SettingsManager.saveAllFlags();
            Object[] parent = sectionStack.poll();
            if (parent != null) {
                AlertDialog leaving = currentDialog;
                currentDialog = (AlertDialog) parent[0];
                currentSectionTitle = (String) parent[1];
                currentDialog.show();
                if (leaving != null) { try { leaving.dismiss(); } catch (Exception ignored) {} }
            } else {
                currentSectionTitle = null;
                showEclipseOptionsDialog(context);
            }
        });

        TextView titleView = new TextView(context);
        titleView.setText(title);
        titleView.setTextColor(C_TEXT);
        titleView.setTextSize(21);
        titleView.setTypeface(null, Typeface.BOLD);
        titleView.setLetterSpacing(0.01f);

        header.addView(backBtn);
        header.addView(titleView);
        container.addView(header);
        container.addView(createDivider(context));

        // Content with horizontal padding
        LinearLayout contentWrapper = new LinearLayout(context);
        contentWrapper.setOrientation(LinearLayout.VERTICAL);
        contentWrapper.setPadding(24, 0, 24, 0);
        contentWrapper.addView(contentLayout);
        // Bottom padding for nav bar
        View bottomPad = new View(context);
        bottomPad.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 48));
        contentWrapper.addView(bottomPad);

        ScrollView scrollView = new ScrollView(context);
        scrollView.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        scrollView.addView(contentWrapper);
        container.addView(scrollView);

        currentDialog = createFullScreenDialog(context, container);
        currentSectionTitle = title;
        // Tapping outside closes the whole chain, including hidden parents.
        currentDialog.setOnCancelListener(d -> { clearSectionStack(); mainScrollY = 0; });
        // System Back on a section goes back to the main menu (same as the ‹ arrow); only the
        // main menu closes on Back.
        currentDialog.setOnKeyListener((d, keyCode, event) -> {
            if (keyCode != android.view.KeyEvent.KEYCODE_BACK) return false;
            if (event.getAction() == android.view.KeyEvent.ACTION_UP && !event.isCanceled()) backBtn.performClick();
            return true;
        });
        currentDialog.show();
        // Swap after the new page is up, so opening a section never flashes the app behind it.
        if (toHide != null) toHide.hide();
        if (toDismiss != null) { try { toDismiss.dismiss(); } catch (Exception ignored) {} }
    }


    @SuppressLint("UseSwitchCompatOrMaterialCode")
    private static class ToggleRow extends LinearLayout {
        private final Switch toggle;
        private final TextView labelView;
        // The row's own listener (replaceable / clearable) plus extra observers that always run
        // after it, e.g. a master switch keeping itself in sync (see addMasterGroup).
        private CompoundButton.OnCheckedChangeListener primary;
        private final java.util.List<CompoundButton.OnCheckedChangeListener> observers = new java.util.ArrayList<>();

        ToggleRow(Context context, String label, boolean checked) {
            this(context, 0, null, label, checked);
        }

        ToggleRow(Context context, int iconRes, String accentHex, String label, boolean checked) {
            super(context);
            setOrientation(HORIZONTAL);
            setPadding(8, 4, 8, 4);
            setMinimumHeight((int) (48 * context.getResources().getDisplayMetrics().density)); // touch target
            setGravity(Gravity.CENTER_VERTICAL);
            setClickable(true);
            setFocusable(true);

            StateListDrawable bg = new StateListDrawable();
            bg.addState(new int[]{android.R.attr.state_pressed}, new ColorDrawable(C_PRESSED));
            bg.addState(new int[]{}, new ColorDrawable(Color.TRANSPARENT));
            setBackground(bg);

            if (iconRes != 0) {
                addView(buildIconChip(context, iconRes, accentHex));
            }

            labelView = new TextView(context);
            labelView.setText(label);
            labelView.setTextColor(Color.WHITE);
            labelView.setTextSize(16);
            labelView.setPadding(0, 20, 16, 20);
            LayoutParams lp = new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f);
            labelView.setLayoutParams(lp);

            toggle = new Switch(context);
            toggle.setChecked(checked);
            toggle.setThumbTintList(new ColorStateList(
                    new int[][]{new int[]{-android.R.attr.state_enabled}, new int[]{android.R.attr.state_checked}, new int[]{}},
                    new int[]{Color.parseColor("#555555"), accent(), Color.parseColor("#FFFFFF")}));
            toggle.setTrackTintList(new ColorStateList(
                    new int[][]{new int[]{-android.R.attr.state_enabled}, new int[]{android.R.attr.state_checked}, new int[]{}},
                    new int[]{Color.parseColor("#777777"), (accent() & 0x00FFFFFF) | 0x66000000, Color.parseColor("#CFD8DC")}));
            toggle.setClickable(false);
            toggle.setFocusable(false);
            toggle.setOnCheckedChangeListener((b, c) -> {
                if (primary != null) primary.onCheckedChanged(b, c);
                for (CompoundButton.OnCheckedChangeListener o : observers) o.onCheckedChanged(b, c);
            });

            texts = new LinearLayout(context);
            texts.setOrientation(VERTICAL);
            texts.setLayoutParams(lp);
            labelView.setLayoutParams(new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
            texts.addView(labelView);
            addView(texts);
            addView(toggle);
            setOnClickListener(v -> { if (isEnabled()) toggle.setChecked(!toggle.isChecked()); });
        }

        private final LinearLayout texts;

        /** A muted second line under the label (catalog rows). */
        void setSummary(CharSequence summary) {
            if (summary == null || summary.length() == 0) return;
            labelView.setPadding(0, 16, 16, 2);
            TextView sub = new TextView(getContext());
            sub.setText(summary);
            sub.setTextSize(12);
            sub.setTextColor(C_TEXT2);
            sub.setPadding(0, 0, 16, 16);
            texts.addView(sub);
        }

        /** Shows the "New" pill after the label. */
        void markNew() {
            labelView.setText(newLabel(getContext(), labelView.getText()));
        }

        boolean isChecked() { return toggle.isChecked(); }
        void setChecked(boolean checked) { toggle.setChecked(checked); }

        @Override
        public void setEnabled(boolean enabled) {
            super.setEnabled(enabled);
            toggle.setEnabled(enabled);
            setAlpha(enabled ? 1f : 0.38f);
        }

        void setOnCheckedChangeListener(CompoundButton.OnCheckedChangeListener l) {
            primary = l;
        }

        void addOnCheckedChangeListener(CompoundButton.OnCheckedChangeListener l) {
            observers.add(l);
        }

        void makeBold() {
            labelView.setTypeface(null, Typeface.BOLD);
            labelView.setTextSize(17);
        }
    }

    private static ToggleRow createSwitch(Context context, String label, boolean defaultState) {
        return new ToggleRow(context, label, defaultState);
    }

    private static ToggleRow createSwitch(Context context, int iconRes, String accentHex, String label, boolean defaultState) {
        return new ToggleRow(context, iconRes, accentHex, label, defaultState);
    }

    /** The same 36dp rounded, tinted icon chip used by the main menu's nav rows. */
    private static View buildIconChip(Context context, int iconRes, String accentHex) {
        android.widget.ImageView iconView = new android.widget.ImageView(context);
        int accent = Color.parseColor(accentHex);
        Drawable icon = loadModuleIcon(iconRes, accent);
        if (icon == null) {
            GradientDrawable dot = new GradientDrawable();
            dot.setShape(GradientDrawable.OVAL);
            dot.setColor(accent);
            dot.setSize(dp(context, 10), dp(context, 10));
            icon = dot;
        }
        iconView.setImageDrawable(icon);
        iconView.setScaleType(android.widget.ImageView.ScaleType.CENTER_INSIDE);
        int iconPad = dp(context, 8);
        iconView.setPadding(iconPad, iconPad, iconPad, iconPad);
        GradientDrawable chipBg = new GradientDrawable();
        chipBg.setColor((accent & 0x00FFFFFF) | 0x33000000);
        chipBg.setCornerRadius(12);
        iconView.setBackground(chipBg);
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(dp(context, 36), dp(context, 36));
        iconLp.rightMargin = dp(context, 14);
        iconView.setLayoutParams(iconLp);
        return iconView;
    }

    private static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    private static LinearLayout createSwitchLayout(Context context) {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(16, 8, 16, 8);
        return layout;
    }

    private static View createInfoSection(Context context, String label, String value) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(40, 24, 32, 24);
        row.setGravity(Gravity.CENTER_VERTICAL);

        TextView labelView = new TextView(context);
        labelView.setText(label);
        labelView.setTextSize(17);
        labelView.setTextColor(Color.WHITE);
        labelView.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        TextView valueView = new TextView(context);
        valueView.setText(value);
        valueView.setTextSize(13);
        valueView.setTextColor(C_TEXT2);
        valueView.setMaxLines(1);
        valueView.setEllipsize(android.text.TextUtils.TruncateAt.START);
        valueView.setPadding(16, 0, 0, 0);
        // weight=1 / width=0: value fills remaining space and truncates at start if too long
        valueView.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        row.addView(labelView);
        row.addView(valueView);
        return row;
    }

    private static View createActionRow(Context context, String emoji, String label, String accentHex, View.OnClickListener onClick) {
        TextView iconView = new TextView(context);
        iconView.setText(emoji);
        iconView.setTextSize(18);
        return createActionRow(context, iconView, label, accentHex, onClick);
    }

    /** Same visual chip as the emoji variant, but with a real vector logo (tinted to match). */
    private static View createActionRow(Context context, int iconRes, String label, String accentHex, View.OnClickListener onClick) {
        android.widget.ImageView iconView = new android.widget.ImageView(context);
        Drawable icon = loadModuleIcon(iconRes, Color.parseColor(accentHex));
        if (icon != null) iconView.setImageDrawable(icon);
        return createActionRow(context, iconView, label, accentHex, onClick);
    }

    /** This dialog runs inside Instagram's own process, so a drawable resource ID must be
     *  resolved against our OWN module's resource table (via XModuleResources), not Instagram's
     *  — ContextCompat.getDrawable(context, iconRes) would resolve against whatever Instagram's
     *  own resource table happens to have at that numeric ID, since IDs aren't portable across
     *  APKs. Same pattern already used by GhostDMMarkAsReadHook for its icon. */
    @SuppressLint("UseCompatLoadingForDrawables")
    /** Public wrapper so hooks (e.g. the DM thread button) can load a tinted module vector. */
    public static Drawable moduleIcon(int iconRes, int tintColor) {
        return loadModuleIcon(iconRes, tintColor);
    }

    private static boolean iconFailureLogged;

    /**
     * Root cause of the blank icon chips: XModuleResources needs the host Application, which
     * Module never captured (its Application.attach hook reads the base context, whose
     * getApplicationContext() is still null there), so every icon load threw and was swallowed.
     * AndroidAppHelper now falls back to ActivityThread.currentApplication(); as a second route
     * icons use the same resource path as the menu's strings (I18n.moduleResources with a live
     * host context), which is known to work because the labels render.
     */
    private static Drawable loadModuleIcon(int iconRes, int tintColor) {
        Drawable icon = null;
        try {
            icon = io.github.somilkhan.instaeclipse2.compat.XModuleResources.createInstance(Module.moduleSourceDir, null)
                    .getDrawable(iconRes, null);
        } catch (Throwable first) {
            try {
                Context host = io.github.somilkhan.instaeclipse2.compat.AndroidAppHelper.currentApplication();
                if (host == null) host = UIHookManager.getCurrentActivity();
                if (host == null) throw new IllegalStateException("no host context");
                icon = I18n.moduleResources(host).getDrawable(iconRes, null);
            } catch (Throwable second) {
                if (!iconFailureLogged) {
                    iconFailureLogged = true;
                    ModuleLog.line("(InstaEclipse | Menu): module icons unavailable: " + first
                            + " / " + second);
                }
            }
        }
        if (icon == null) return null;
        try {
            icon = icon.mutate();
            icon.setColorFilter(new android.graphics.PorterDuffColorFilter(tintColor, android.graphics.PorterDuff.Mode.SRC_IN));
            return icon;
        } catch (Throwable t) {
            return null;
        }
    }

    private static View createActionRow(Context context, View iconView, String label, String accentHex, View.OnClickListener onClick) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        // Aligned with the menu-row metrics so action rows sit flush inside the same grouped cards.
        row.setPadding(dp(context, 8), dp(context, 11), dp(context, 10), dp(context, 11));
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setClickable(true);
        row.setFocusable(true);
        row.setBackground(rowRipple(context, 16));

        GradientDrawable iconBg = new GradientDrawable();
        // Color.parseColor's 8-digit form is #AARRGGBB (alpha FIRST) — appending alpha as a
        // suffix would misparse it as an opaque color instead of a translucent tint.
        int accentColor = Color.parseColor(accentHex);
        iconBg.setColor((accentColor & 0x00FFFFFF) | 0x33000000); // 20% opacity tint
        iconBg.setCornerRadius(12);
        iconView.setBackground(iconBg);
        int ip = dp(context, 8);
        iconView.setPadding(ip, ip, ip, ip);
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(dp(context, 36), dp(context, 36));
        iconLp.rightMargin = dp(context, 14);
        iconView.setLayoutParams(iconLp);
        if (iconView instanceof android.widget.ImageView) {
            ((android.widget.ImageView) iconView).setScaleType(android.widget.ImageView.ScaleType.CENTER_INSIDE);
        }

        TextView labelView = new TextView(context);
        labelView.setText(label);
        labelView.setTextSize(16);
        labelView.setTextColor(Color.parseColor(accentHex));
        labelView.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        row.addView(iconView);
        row.addView(labelView);
        row.setOnClickListener(onClick);
        return row;
    }

    /** Full-page window (main menu and section pages): fills the screen, content below the status bar. */
    private static AlertDialog createFullScreenDialog(Context context, View contentView) {
        AlertDialog dialog = new AlertDialog(context, android.R.style.Theme_DeviceDefault_NoActionBar) {
            @Override
            protected void onCreate(Bundle savedInstanceState) {
                super.onCreate(savedInstanceState);
                setContentView(contentView); // replaces the alert frame with our page
                // AlertDialog marks its window "alt focusable IM", which keeps the keyboard from ever
                // opening for the search field in our page. Clear it so typing works.
                Window w = getWindow();
                if (w != null) {
                    w.clearFlags(android.view.WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM
                            | android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
                    w.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
                }
            }
        };
        dialog.setCancelable(true);
        io.github.somilkhan.instaeclipse2.mods.security.GlassStyle.attach(context, dialog, contentView);
        // The page draws its own C_SHEET background, so the Glass style can still make it translucent.
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            window.getAttributes().windowAnimations = 0; // pages swap in place; see showSectionDialog
        }
        return dialog;
    }

    private static LinearLayout createEnableAllSwitch(Context context, ToggleRow enableAllRow) {
        enableAllRow.makeBold();

        LinearLayout container = new LinearLayout(context);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(6, 2, 6, 2);

        // Faint accent tint so the master control reads as distinct from the toggle card below it.
        GradientDrawable background = new GradientDrawable();
        background.setColor((accent() & 0x00FFFFFF) | 0x24000000);
        background.setCornerRadius(R_CARD);
        background.setStroke(1, (accent() & 0x00FFFFFF) | 0x40000000);
        container.setBackground(background);

        container.addView(enableAllRow);
        return container;
    }

    private static boolean areAllEnabled(ToggleRow[] rows) {
        for (ToggleRow r : rows) {
            if (!r.isChecked()) return false;
        }
        return true;
    }

}
