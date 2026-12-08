package io.github.somilkhan.instaeclipse2.utils.feature;

import static org.junit.Assert.*;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.test.core.app.ApplicationProvider;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.HashSet;
import java.util.Set;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = android.app.Application.class)
public class FeatureCatalogTest {

    @After public void reset() {
        for (FeatureCatalog.Entry e : FeatureCatalog.ALL) {
            FeatureCatalog.set(e.key, e.type == FeatureCatalog.Type.BOOL ? (Object) (e.def == 1)
                    : e.type == FeatureCatalog.Type.TEXT ? "" : (Object) e.def);
        }
    }

    @Test public void entriesAreWellFormed() {
        // Eclipse 2 Minimal (v7): the catalog is empty — every catalog feature
        // was removed. Only the view-once save, custom theme and Hide Notes remain,
        // and none of them is a catalog feature.
        assertEquals(0, FeatureCatalog.ALL.length);
        assertEquals(0, FeatureCatalog.LEGACY.length);
        Context ctx = ApplicationProvider.getApplicationContext();
        Set<String> keys = new HashSet<>();
        for (FeatureCatalog.Entry e : FeatureCatalog.ALL) {
            assertTrue("duplicate " + e.key, keys.add(e.key));
            assertTrue("pref key style " + e.key, e.key.matches("[a-z][a-z0-9_]+"));
            assertNotEquals(e.key, 0, FeatureCatalog.sectionTitle(e.section));
            assertFalse("label " + e.key, ctx.getString(e.label).trim().isEmpty());
            if (e.summary != 0) assertFalse(ctx.getString(e.summary).trim().isEmpty());
            assertNotEquals("icon " + e.key, 0, e.icon);
            if (e.type == FeatureCatalog.Type.BOOL && e.parent == null) assertNotNull("status id " + e.key, e.status);
            if (e.parent != null) {
                FeatureCatalog.Entry p = FeatureCatalog.entry(e.parent);
                assertNotNull("parent of " + e.key, p);
                assertEquals(FeatureCatalog.Type.BOOL, p.type);
            }
            if (e.type == FeatureCatalog.Type.CHOICE) assertTrue(e.choices.length >= 2 && e.def >= 0 && e.def < e.choices.length);
            if (e.type == FeatureCatalog.Type.NUMBER) assertTrue(e.range[0] <= e.def && e.def <= e.range[1]);
        }
        for (String[] pair : FeatureCatalog.LEGACY) assertNotNull(FeatureCatalog.entry(pair[1]));
    }

    @Test public void everyEntryAddedThisReleaseIsMarkedNew() {
        for (FeatureCatalog.Entry e : FeatureCatalog.ALL) assertTrue(e.key, e.isNew());
    }

    @Test public void prefsRoundTrip() {
        // Eclipse 2 Minimal (v7): with an empty catalog, save/load round-trips
        // nothing — a stale pref for a removed key is never loaded, and save
        // never writes one back. (Note: FeatureCatalog.set() is a raw map put,
        // so this test writes the stale value straight into prefs instead.)
        SharedPreferences prefs = ApplicationProvider.getApplicationContext().getSharedPreferences("cat_test", Context.MODE_PRIVATE);
        prefs.edit().putBoolean("hide_composer_voice", true).commit();
        CatalogPrefs.load(prefs);
        assertFalse(FeatureCatalog.on("hide_composer_voice"));
        SharedPreferences.Editor ed = prefs.edit();
        ed.remove("hide_composer_voice");
        CatalogPrefs.save(ed);
        ed.commit();
        assertFalse(prefs.contains("hide_composer_voice"));
    }

    @Test public void wrongTypeInPrefsKeepsDefault() {
        SharedPreferences prefs = ApplicationProvider.getApplicationContext().getSharedPreferences("cat_test2", Context.MODE_PRIVATE);
        prefs.edit().putString("hide_composer_voice", "yes").commit();
        CatalogPrefs.load(prefs);
        // Unknown (removed) keys are off regardless of what a stale pref holds.
        assertFalse(FeatureCatalog.on("hide_composer_voice"));
    }

    @Test public void unknownKeysAreOff() {
        assertFalse(FeatureCatalog.on("no_such_key"));
        assertNull(FeatureCatalog.entry(null));
        assertEquals("", FeatureCatalog.text("no_such_key"));
    }
}
