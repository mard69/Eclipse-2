package io.github.somilkhan.instaeclipse2.screenshots;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Looper;
import android.view.View;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ApplicationProvider;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.util.ReflectionHelpers;

import java.time.Duration;
import java.util.List;

import io.github.somilkhan.instaeclipse2.MainActivity;
import io.github.somilkhan.instaeclipse2.R;
import io.github.somilkhan.instaeclipse2.fragments.FeaturesFragment;
import io.github.somilkhan.instaeclipse2.fragments.HomeFragment;
import io.github.somilkhan.instaeclipse2.utils.core.CommonUtils;
import io.github.somilkhan.instaeclipse2.utils.dialog.DialogUtils;

/** Companion Features tab: staged switches, section navigation and Back, List / Grid view. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34, qualifiers = "w393dp-h852dp-xxhdpi")
public class CompanionFeaturesTest {
    private ActivityController<MainActivity> controller;

    @Before public void setup() {
        MainActivity.prewarmTabs = false;
        MainActivity.startupEntranceEnabled = false;
        HomeFragment.autoScrollEnabled = false;
        org.robolectric.shadows.ShadowChoreographer.setPaused(true);
        org.robolectric.shadows.ShadowChoreographer.setFrameDelay(Duration.ofMillis(16));
        ScreenshotSupport.installFakeInstagram();
    }

    @After public void teardown() {
        if (controller != null) controller.pause().stop().destroy();
        MainActivity.prewarmTabs = true;
        MainActivity.startupEntranceEnabled = true;
        HomeFragment.autoScrollEnabled = true;
    }

    @Test public void switchIsStagedThenApplyPersistsAndSendsTheUpdate() {
        FeaturesFragment f = features();
        openSection(f, R.string.ig_dialog_menu_downloader);
        RecyclerView list = list(f);
        int pos = firstPlainSwitch(f);
        String key = items(f).get(pos).prefKey;
        SharedPreferences cache = CommonUtils.companionCache(f.requireContext());
        boolean before = cache.getBoolean(key, io.github.somilkhan.instaeclipse2.utils.feature.FeatureFlags.defaultOn(key));

        View row = holderAt(list, pos).itemView;
        row.findViewById(R.id.sw_toggle).performClick();
        idle();
        assertEquals("staged only, not written yet", before,
                cache.getBoolean(key, io.github.somilkhan.instaeclipse2.utils.feature.FeatureFlags.defaultOn(key)));
        View fab = f.requireView().findViewById(R.id.fab_save);
        assertEquals(View.VISIBLE, fab.getVisibility());

        fab.performClick();
        idle();
        AlertDialog review = (AlertDialog) ShadowDialog.getLatestDialog();
        assertTrue(review.isShowing());
        review.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        idle();

        assertEquals(!before, cache.getBoolean(key, before));
        // CommonUtils.broadcastToInstagram stamps every ACTION_UPDATE_PREF it sends (PrefsMerge).
        assertTrue("apply must go through the IPC update path", cache.contains("__ts_" + key));
        // The fake Instagram is not Meta-signed or pinned, so nothing may leave the app.
        for (android.content.Intent sent : shadowOf((android.app.Application) ApplicationProvider.getApplicationContext()).getBroadcastIntents())
            assertNotEquals("io.github.somilkhan.instaeclipse2.ACTION_UPDATE_PREF", sent.getAction());
        assertNotEquals("nothing left to apply", View.VISIBLE, fab.getVisibility());
    }

    @Test public void sectionNavigationAndBack() {
        FeaturesFragment f = features();
        MainActivity a = controller.get();
        TextView title = f.requireView().findViewById(R.id.tv_header_title);
        View search = f.requireView().findViewById(R.id.search_row);
        View back = f.requireView().findViewById(R.id.btn_back);
        String main = a.getString(R.string.features);
        assertEquals(main, title.getText().toString());
        assertEquals(View.VISIBLE, search.getVisibility());
        assertEquals(View.GONE, back.getVisibility());

        openSection(f, R.string.ig_dialog_menu_downloader);
        assertEquals(a.getString(R.string.ig_dialog_menu_downloader), title.getText().toString());
        assertEquals(View.GONE, search.getVisibility());
        assertEquals(View.VISIBLE, back.getVisibility());
        back.performClick();
        idle();
        assertEquals(main, title.getText().toString());

        openSection(f, R.string.ig_dialog_menu_downloader);
        a.getOnBackPressedDispatcher().onBackPressed();
        idle();
        assertEquals("system Back leaves the section", main, title.getText().toString());
        assertEquals(View.VISIBLE, search.getVisibility());

        TextView query = f.requireView().findViewById(R.id.et_search);
        query.setText("zzzz-no-such-feature");
        idle();
        a.getOnBackPressedDispatcher().onBackPressed();
        idle();
        assertEquals("Back clears the search first", "", query.getText().toString());

        // Back on the plain main menu goes to the activity; afterwards Back must still work in sections.
        a.getOnBackPressedDispatcher().onBackPressed();
        idle();
        openSection(f, R.string.ig_dialog_menu_downloader);
        a.getOnBackPressedDispatcher().onBackPressed();
        idle();
        assertEquals("callback re-armed after passing Back through", main, title.getText().toString());
    }

    @Test public void backOnAnotherTabDoesNotMoveTheHiddenFeatureList() {
        FeaturesFragment f = features();
        MainActivity a = controller.get();
        openSection(f, R.string.ig_dialog_menu_downloader);
        a.selectTab(R.id.nav_home);
        idle();
        assertTrue(f.isHidden());
        a.getOnBackPressedDispatcher().onBackPressed();
        idle();
        TextView title = f.requireView().findViewById(R.id.tv_header_title);
        assertEquals(a.getString(R.string.ig_dialog_menu_downloader), title.getText().toString());
    }

    @Test public void gridChoiceIsPersistedAndSurvivesRecreation() {
        FeaturesFragment f = features();
        assertFalse(hasTile(list(f)));
        f.requireView().findViewById(R.id.btn_view_grid).performClick();
        idle();
        assertTrue(uiPrefs().getBoolean(DialogUtils.MENU_GRID, false));
        assertTrue(f.requireView().findViewById(R.id.btn_view_grid).isSelected());
        RecyclerView list = list(f);
        assertTrue(hasTile(list));
        assertTwoTilesShareARow(list);

        recreate();
        idle();
        f = currentFeatures();
        assertTrue("Grid survives recreation", hasTile(list(f)));
        assertTrue(f.requireView().findViewById(R.id.btn_view_grid).isSelected());

        // A tile still opens its section; sections themselves stay a list.
        openSection(f, R.string.ig_dialog_menu_downloader);
        assertFalse(hasTile(list(f)));
        f.requireView().findViewById(R.id.btn_back).performClick();
        idle();

        f.requireView().findViewById(R.id.btn_view_list).performClick();
        idle();
        assertFalse(uiPrefs().getBoolean(DialogUtils.MENU_GRID, true));
        recreate();
        idle();
        assertFalse("List survives recreation", hasTile(list(currentFeatures())));
    }

    // ---- helpers ----

    private FeaturesFragment features() {
        controller = Robolectric.buildActivity(MainActivity.class).setup();
        idle();
        ScreenshotSupport.applyPhoneInsets(controller.get());
        ScreenshotSupport.selectTab(controller.get(), R.id.nav_features, null);
        idle();
        return currentFeatures();
    }

    /** Config change / process-kept recreation: saved state in, new activity and fragments out. */
    private void recreate() {
        android.os.Bundle saved = new android.os.Bundle();
        controller.saveInstanceState(saved).pause().stop().destroy();
        controller = Robolectric.buildActivity(MainActivity.class)
                .create(saved).start().restoreInstanceState(saved).resume().visible();
        ScreenshotSupport.applyPhoneInsets(controller.get());
    }

    private FeaturesFragment currentFeatures() {
        controller.get().selectTab(R.id.nav_features);
        controller.get().getSupportFragmentManager().executePendingTransactions();
        idle();
        Fragment f = controller.get().getSupportFragmentManager().findFragmentByTag("ie_tab_" + R.id.nav_features);
        assertNotNull(f);
        return (FeaturesFragment) f;
    }

    private static SharedPreferences uiPrefs() {
        return ApplicationProvider.<Context>getApplicationContext()
                .getSharedPreferences(DialogUtils.MENU_UI_PREFS, Context.MODE_PRIVATE);
    }

    private static RecyclerView list(FeaturesFragment f) {
        return f.requireView().findViewById(R.id.recycler_features);
    }

    @SuppressWarnings("unchecked")
    private static List<FeaturesFragment.FeatureItem> items(FeaturesFragment f) {
        Object adapter = ReflectionHelpers.getField(f, "adapter");
        return (List<FeaturesFragment.FeatureItem>) ReflectionHelpers.getField(adapter, "items");
    }

    private void openSection(FeaturesFragment f, int titleRes) {
        String wanted = f.getString(titleRes);
        List<FeaturesFragment.FeatureItem> items = items(f);
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i).isNav && wanted.equals(items.get(i).title)) {
                holderAt(list(f), i).itemView.performClick();
                idle();
                return;
            }
        }
        fail("no main-menu row " + wanted);
    }

    /** A switch with no side effects (dependency, cascade, Extreme dialog or permission prompt). */
    private static int firstPlainSwitch(FeaturesFragment f) {
        List<FeaturesFragment.FeatureItem> items = items(f);
        for (int i = 0; i < items.size(); i++) {
            FeaturesFragment.FeatureItem it = items.get(i);
            if (it.type == FeaturesFragment.FeatureItem.TYPE_SWITCH && it.prefKey != null && it.dependsOn == null
                    && it.cascadeOffKey == null && !it.isExtreme && it.requiresAnyOf == null && it.disabledWhenTrue == null)
                return i;
        }
        throw new AssertionError("no plain switch");
    }

    private RecyclerView.ViewHolder holderAt(RecyclerView list, int pos) {
        list.scrollToPosition(pos);
        idle();
        RecyclerView.ViewHolder h = list.findViewHolderForAdapterPosition(pos);
        assertNotNull("row " + pos + " not laid out", h);
        return h;
    }

    private static boolean hasTile(RecyclerView list) {
        for (int i = 0; i < list.getChildCount(); i++)
            if (list.getChildAt(i).findViewById(R.id.tv_count) != null) return true;
        return false;
    }

    private static void assertTwoTilesShareARow(RecyclerView list) {
        for (int i = 0; i + 1 < list.getChildCount(); i++) {
            View a = list.getChildAt(i), b = list.getChildAt(i + 1);
            if (a.findViewById(R.id.tv_count) != null && b.findViewById(R.id.tv_count) != null && a.getTop() == b.getTop()) {
                assertTrue(b.getLeft() >= a.getRight());
                assertEquals("tiles of one row are the same height", a.getHeight(), b.getHeight());
                assertTrue(a.getHeight() >= Math.round(48 * list.getResources().getDisplayMetrics().density));
                return;
            }
        }
        fail("no row with two tiles");
    }

    private static void idle() {
        for (int i = 0; i < 6; i++) shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(400));
    }

    @Test public void backFromASectionKeepsTheMainListPosition() {
        // Eclipse 2 Minimal (v7): the main menu has only 3 rows, so it never
        // scrolls — the old scroll-position premise is gone. What still matters
        // is that Back from a section returns to the main menu, twice in a row.
        FeaturesFragment f = features();
        MainActivity a = controller.get();
        TextView title = f.requireView().findViewById(R.id.tv_header_title);
        String main = a.getString(R.string.features);
        openSection(f, R.string.ig_dialog_menu_theme);
        f.requireView().findViewById(R.id.btn_back).performClick();
        idle();
        assertEquals(main, title.getText().toString());
        openSection(f, R.string.ig_dialog_menu_theme);
        f.requireView().findViewById(R.id.btn_back).performClick();
        idle();
        assertEquals(main, title.getText().toString());
    }

    @Test public void featuresSearchFindsRowsByWordsInAnyOrder() {
        FeaturesFragment f = features();
        TextView query = f.requireView().findViewById(R.id.et_search);
        for (String q : new String[]{"download", "seen", "ghost seen", "ads", "story"}) {
            query.setText(q);
            idle();
            int shown = 0;
            for (int i = 0; i < items(f).size(); i++) {
                String title = items(f).get(i).title;
                if (title != null && items(f).get(i).type != FeaturesFragment.FeatureItem.TYPE_HEADER) shown++;
            }
            assertTrue("search \"" + q + "\" found nothing", shown > 0);
        }
    }

    @Test public void mainMenuListsDownloadsBeforeAppearance() {
        FeaturesFragment f = features();
        String media = controller.get().getString(R.string.feat_group_media);
        String looks = controller.get().getString(R.string.feat_group_appearance);
        int m = -1, a = -1;
        for (int i = 0; i < items(f).size(); i++) {
            String t = items(f).get(i).title;
            if (media.equals(t)) m = i;
            if (looks.equals(t)) a = i;
        }
        assertTrue("both group headers exist", m >= 0 && a >= 0);
        assertTrue("downloads group comes first", m < a);
    }
}
