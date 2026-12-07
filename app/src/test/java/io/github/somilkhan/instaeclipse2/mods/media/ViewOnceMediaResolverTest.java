package io.github.somilkhan.instaeclipse2.mods.media;

import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import com.instagram.feed.media.Media;

import org.junit.Test;

import java.util.HashMap;
import java.util.Map;

public class ViewOnceMediaResolverTest {

    @SuppressWarnings("unused")
    static class RavenMessage {
        Media media = new Media();
        String view_mode;

        RavenMessage(String mode) {
            view_mode = mode;
        }
    }

    @SuppressWarnings("unused")
    static class NestedRaven {
        RavenMessage raven;
        String item_id;

        NestedRaven(RavenMessage raven, String itemId) {
            this.raven = raven;
            item_id = itemId;
        }
    }

    @SuppressWarnings("unused")
    static class NoMedia {
        String view_mode = "once";
    }

    @Test
    public void viewOnceReturnsItsMedia() {
        RavenMessage m = new RavenMessage("once");
        assertSame(m.media, ViewOnceMediaResolver.findViewOnceMedia(m, Map.of()));
    }

    @Test
    public void viewTwiceReturnsItsMedia() {
        RavenMessage replayable = new RavenMessage("replayable");
        assertSame(replayable.media,
                ViewOnceMediaResolver.findViewOnceMedia(replayable, Map.of()));
        RavenMessage allowReplay = new RavenMessage("allow_replay");
        assertSame(allowReplay.media,
                ViewOnceMediaResolver.findViewOnceMedia(allowReplay, Map.of()));
    }

    @Test
    public void normalPhotoReturnsNull() {
        assertNull(ViewOnceMediaResolver.findViewOnceMedia(new RavenMessage("permanent"), Map.of()));
        assertNull(ViewOnceMediaResolver.findViewOnceMedia(new RavenMessage(null), Map.of()));
    }

    @Test
    public void noMediaReturnsNull() {
        assertNull(ViewOnceMediaResolver.findViewOnceMedia(new NoMedia(), Map.of()));
        assertNull(ViewOnceMediaResolver.findViewOnceMedia(null, Map.of()));
    }

    @Test
    public void nestedMediaIsFound() {
        RavenMessage inner = new RavenMessage("once");
        NestedRaven outer = new NestedRaven(inner, null);
        assertSame(inner.media, ViewOnceMediaResolver.findViewOnceMedia(outer, Map.of()));
    }

    @Test
    public void rewrittenToPermanentStillMatchesViaOriginalByKey() {
        // permanentViewMode rewrote view_mode to "permanent" at parse time; the id recorded
        // in ORIGINAL_BY_KEY is the only remaining signal that it was view-once.
        Map<Long, String> originalByKey = new HashMap<>();
        originalByKey.put(12345678901234567L, "once");
        RavenMessage rewritten = new RavenMessage("permanent");
        NestedRaven outer = new NestedRaven(rewritten, "12345678901234567");
        assertSame(rewritten.media, ViewOnceMediaResolver.findViewOnceMedia(outer, originalByKey));
    }

    @Test
    public void rewrittenButUnknownIdReturnsNull() {
        Map<Long, String> originalByKey = new HashMap<>();
        originalByKey.put(999L, "once");
        RavenMessage rewritten = new RavenMessage("permanent");
        NestedRaven outer = new NestedRaven(rewritten, "12345678901234567");
        assertNull(ViewOnceMediaResolver.findViewOnceMedia(outer, originalByKey));
    }

    @Test
    public void ephemeralModesRecognised() {
        assertTrue(ViewOnceMediaResolver.isEphemeralMode("once"));
        assertTrue(ViewOnceMediaResolver.isEphemeralMode("replayable"));
        assertTrue(ViewOnceMediaResolver.isEphemeralMode("allow_replay"));
    }
}
