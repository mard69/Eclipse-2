package io.github.somilkhan.instaeclipse2.mods.media;

import static org.junit.Assert.assertFalse;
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

    @SuppressWarnings("unused")
    static class Wrap {
        Object inner;

        Wrap(Object inner) {
            this.inner = inner;
        }
    }

    @SuppressWarnings("unused")
    static class DirectVisualMessage {
        Media media = new Media();
        String view_mode = "permanent";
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

    @Test
    public void deeplyNestedMediaIsFound() {
        // Real raven models nest the Media 5 levels deep; the scan reaches depth 8.
        RavenMessage inner = new RavenMessage("once");
        Object wrapped = new Wrap(new Wrap(new Wrap(new Wrap(inner))));
        assertSame(inner.media, ViewOnceMediaResolver.findViewOnceMedia(wrapped, Map.of()));
    }

    @Test
    public void veryDeeplyNestedMediaIsFound() {
        // A visual message wrapped 6 levels deep (Media at depth 7) still resolves.
        RavenMessage inner = new RavenMessage("once");
        Object wrapped = new Wrap(new Wrap(new Wrap(new Wrap(new Wrap(new Wrap(inner))))));
        assertSame(inner.media, ViewOnceMediaResolver.findViewOnceMedia(wrapped, Map.of()));
    }

    @Test
    public void viewTwiceWithoutMediaIsVisual() {
        // Unopened view-twice video: no Media built yet, replayable marker is enough.
        assertTrue(ViewOnceMediaResolver.isVisualMessage(new NoMediaReplayable(), Map.of()));
        assertNull(ViewOnceMediaResolver.findViewOnceMedia(new NoMediaReplayable(), Map.of()));
    }

    @SuppressWarnings("unused")
    static class NoMediaReplayable {
        String view_mode = "replayable";
    }

    @Test
    public void deeplyNestedVisualWithoutMediaIsVisual() {
        // Unopened photo wrapped 6 levels deep: still recognised as a visual message
        // (the row must appear even though no Media — and no URL — exists yet).
        Object wrapped = new Wrap(new Wrap(new Wrap(new Wrap(new Wrap(new Wrap(new NoMedia()))))));
        assertTrue(ViewOnceMediaResolver.isVisualMessage(wrapped, Map.of()));
    }

    @Test
    public void isVisualMessageWithoutMedia() {
        // Unopened photo: no Media built yet, but the ephemeral marker is there.
        assertTrue(ViewOnceMediaResolver.isVisualMessage(new NoMedia(), Map.of()));
        assertTrue(ViewOnceMediaResolver.isVisualMessage(new RavenMessage("once"), Map.of()));
    }

    @Test
    public void visualMessageClassNameAloneIsNotViewOnce() {
        // v9: the old scan counted any class named *VisualMessage* as a view-once,
        // even with view_mode "permanent" — every normal DM photo/video is a
        // VisualMessage model, so normal videos verified as view-once and were
        // saved. Class name alone now proves nothing.
        assertFalse(ViewOnceMediaResolver.isVisualMessage(new DirectVisualMessage(), Map.of()));
        assertNull(ViewOnceMediaResolver.findViewOnceMedia(new DirectVisualMessage(), Map.of()));
    }

    /** Stand-in for a feed reel video: a Media with no ephemeral view_mode. */
    @SuppressWarnings("unused")
    static class FeedReelVideo {
        Media media = new Media();
        String view_mode = "permanent";
    }

    /** Stand-in for a normal DM video (not a raven). */
    @SuppressWarnings("unused")
    static class NormalDmVideo {
        Media media = new Media();
        String view_mode = "permanent";
    }

    @Test
    public void feedReelVideoIsNotViewOnce() {
        // v9 (user-confirmed): feed reels were downloaded into the Eclipse 2
        // folder. A reel carries no ephemeral view_mode and no recorded-original
        // key, so it must never verify — even though it has a Media with URLs.
        assertNull(ViewOnceMediaResolver.findViewOnceMedia(new FeedReelVideo(), Map.of()));
        assertFalse(ViewOnceMediaResolver.isVisualMessage(new FeedReelVideo(), Map.of()));
    }

    @Test
    public void normalDmVideoIsNotViewOnce() {
        assertNull(ViewOnceMediaResolver.findViewOnceMedia(new NormalDmVideo(), Map.of()));
        assertFalse(ViewOnceMediaResolver.isVisualMessage(new NormalDmVideo(), Map.of()));
    }

    /** Thread object holding a raven photo AND a reel video. */
    @SuppressWarnings("unused")
    static class ThreadWithRavenAndReel {
        RavenMessage raven;
        FeedReelVideo reel;

        ThreadWithRavenAndReel(RavenMessage raven, FeedReelVideo reel) {
            this.raven = raven;
            this.reel = reel;
        }
    }

    /** Same thread, reel declared (and scanned) first. */
    @SuppressWarnings("unused")
    static class ReelFirstThread {
        FeedReelVideo reel;
        RavenMessage raven;

        ReelFirstThread(FeedReelVideo reel, RavenMessage raven) {
            this.reel = reel;
            this.raven = raven;
        }
    }

    @Test
    public void threadWithRavenAndReelReturnsRavenMediaOnly() {
        // The old scan returned the FIRST Media in the graph plus a graph-wide
        // "ephemeral anywhere" flag, so whichever video was met first was saved.
        // The strict scan only returns Media tied to the ephemeral marker.
        RavenMessage raven = new RavenMessage("once");
        FeedReelVideo reel = new FeedReelVideo();
        assertSame(raven.media, ViewOnceMediaResolver.findViewOnceMedia(
                new ThreadWithRavenAndReel(raven, reel), Map.of()));
    }

    @Test
    public void reelFirstInThreadStillReturnsRavenMediaOnly() {
        // Even when the reel is scanned first, its Media must be skipped (not
        // verified) and the scan must continue to the raven's Media.
        RavenMessage raven = new RavenMessage("once");
        FeedReelVideo reel = new FeedReelVideo();
        assertSame(raven.media, ViewOnceMediaResolver.findViewOnceMedia(
                new ReelFirstThread(reel, raven), Map.of()));
    }

    @Test
    public void threadWithOnlyAReelReturnsNull() {
        // A thread whose only media is a reel: nothing to save.
        FeedReelVideo reel = new FeedReelVideo();
        assertNull(ViewOnceMediaResolver.findViewOnceMedia(
                new ThreadWithRavenAndReel(new RavenMessage("permanent"), reel), Map.of()));
    }

    @Test
    public void normalPhotoIsNotVisualMessage() {
        assertFalse(ViewOnceMediaResolver.isVisualMessage(new RavenMessage("permanent"), Map.of()));
        assertFalse(ViewOnceMediaResolver.isVisualMessage(new RavenMessage(null), Map.of()));
        assertFalse(ViewOnceMediaResolver.isVisualMessage(null, Map.of()));
    }
}
