package io.github.somilkhan.instaeclipse2.mods.media;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import com.instagram.feed.media.Media;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

/**
 * v5 helpers in {@link ViewOnceAutoSaveHook}: the once-per-media guard, the
 * capture decision (media download vs in-app frame vs nothing), the
 * capture decision, and the blank-frame check. Plain JUnit with
 * fake model classes (no Instagram classes needed).
 */
public class ViewOnceAutoSaveHookTest {

    /** Stand-in for com.instagram.feed.media.Media (getId is "<id>_<owner>"). */
    @SuppressWarnings("unused")
    static class FakeMedia {
        public String getId() { return "12345_678"; }
    }

    @Test
    public void decidePrefersMediaDownload() {
        assertEquals(ViewOnceAutoSaveHook.CaptureDecision.DOWNLOAD,
                ViewOnceAutoSaveHook.decide(false, true, true));
        assertEquals(ViewOnceAutoSaveHook.CaptureDecision.DOWNLOAD,
                ViewOnceAutoSaveHook.decide(true, true, false));
    }

    @Test
    public void decideFallsBackToFrameWithoutUrl() {
        // v10: a photo AND a video with no URL both get a still frame of
        // what is on screen — a video saves as one frame. (v9 returned
        // NONE for a video here, which left a view-once video with no URL
        // unsaved.)
        assertEquals(ViewOnceAutoSaveHook.CaptureDecision.FRAME,
                ViewOnceAutoSaveHook.decide(true, false, true));
        assertEquals(ViewOnceAutoSaveHook.CaptureDecision.FRAME,
                ViewOnceAutoSaveHook.decide(false, false, true));
    }

    @Test
    public void decideVideoWithNoUrlSavesOneFrame() {
        // v10 (user's ask): opening a view-once video screenshots it and
        // saves that one frame — no media URL and no resolved message needed.
        assertEquals(ViewOnceAutoSaveHook.CaptureDecision.FRAME,
                ViewOnceAutoSaveHook.decide(true, false, true));
        // With a URL the full video is downloaded instead of a frame.
        assertEquals(ViewOnceAutoSaveHook.CaptureDecision.DOWNLOAD,
                ViewOnceAutoSaveHook.decide(true, true, true));
    }

    @Test
    public void decideDoesNothingWithoutUrlOrFrame() {
        assertEquals(ViewOnceAutoSaveHook.CaptureDecision.NONE,
                ViewOnceAutoSaveHook.decide(false, false, false));
        // v10: no frame candidate (viewer closed / no large image on screen)
        // saves nothing, for a video too — the thread list is never saved.
        assertEquals(ViewOnceAutoSaveHook.CaptureDecision.NONE,
                ViewOnceAutoSaveHook.decide(true, false, false));
    }

    @Test
    public void dedupeKeyUsesMediaIdFirst() {
        assertEquals("media:12345", ViewOnceAutoSaveHook.dedupeKey(new FakeMedia(), null));
        assertEquals("media:12345",
                ViewOnceAutoSaveHook.dedupeKey(new FakeMedia(), Arrays.asList("https://cdn.example/x.jpg")));
    }

    @Test
    public void dedupeKeyFallsBackToUrl() {
        assertEquals("url:https://cdn.example/x.jpg",
                ViewOnceAutoSaveHook.dedupeKey(null, Arrays.asList("https://cdn.example/x.jpg")));
        assertNull(ViewOnceAutoSaveHook.dedupeKey(null, null));
        assertNull(ViewOnceAutoSaveHook.dedupeKey(null, Collections.emptyList()));
    }

    @Test
    public void savedGuardMarksAndReadsBack() {
        String key = "media:99999";
        assertFalse(ViewOnceAutoSaveHook.isSaved(key));
        ViewOnceAutoSaveHook.markSaved(key);
        assertTrue(ViewOnceAutoSaveHook.isSaved(key));
        ViewOnceAutoSaveHook.markSaved(null); // must not throw
    }

    @Test
    public void isAlreadySavedUsesMediaId() {
        // A fresh media id is not saved; after marking its key it is.
        FakeMedia media = new FakeMedia();
        assertFalse(ViewOnceAutoSaveHook.isAlreadySaved(media));
        ViewOnceAutoSaveHook.markSaved("media:12345");
        assertTrue(ViewOnceAutoSaveHook.isAlreadySaved(media));
    }

    @Test
    public void blankPixelsDetected() {
        assertTrue(ViewOnceAutoSaveHook.isBlankPixels(new int[]{0xFF000000, 0xFF000000, 0xFF000000}));
        assertFalse(ViewOnceAutoSaveHook.isBlankPixels(new int[]{0xFF000000, 0xFF000000, 0xFFFFFFFF}));
        assertTrue(ViewOnceAutoSaveHook.isBlankPixels(null));
        assertTrue(ViewOnceAutoSaveHook.isBlankPixels(new int[0]));
    }

    @Test
    public void isLargeEnoughNeedsQuarterOfScreen() {
        assertTrue(ViewOnceAutoSaveHook.isLargeEnough(250000, 1000000)); // exactly a quarter
        assertTrue(ViewOnceAutoSaveHook.isLargeEnough(900000, 1000000)); // full-screen photo
        assertFalse(ViewOnceAutoSaveHook.isLargeEnough(10000, 1000000)); // avatar / thumbnail
        assertFalse(ViewOnceAutoSaveHook.isLargeEnough(0, 1000000));
        assertFalse(ViewOnceAutoSaveHook.isLargeEnough(250000, 0));
    }

    /** Stand-in for a DM message carrying a Media and an ephemeral view_mode. */
    @SuppressWarnings("unused")
    static class FakeRavenMessage {
        Media media = new Media();
        String view_mode;

        FakeRavenMessage(String mode) {
            view_mode = mode;
        }
    }

    @Test
    public void downloadableViewOnceMediaReturnsRavenMedia() {
        FakeRavenMessage raven = new FakeRavenMessage("once");
        assertSame(raven.media, ViewOnceAutoSaveHook.downloadableViewOnceMedia(raven));
        FakeRavenMessage replayable = new FakeRavenMessage("replayable");
        assertSame(replayable.media, ViewOnceAutoSaveHook.downloadableViewOnceMedia(replayable));
    }

    /** Stand-in for a feed reel video event: Media, no ephemeral view_mode. */
    @SuppressWarnings("unused")
    static class FakeFeedReel {
        Media media = new Media();
        String view_mode = "permanent";
    }

    /** Stand-in for a normal DM video (not a raven). */
    @SuppressWarnings("unused")
    static class FakeNormalDmVideo {
        Media media = new Media();
        String view_mode = "permanent";
    }

    @Test
    public void downloadableViewOnceMediaRejectsFeedReel() {
        // v9 (user-confirmed): the seen reporter fires on feed/reel seen events
        // too, and the old gate saved the reel video. A reel must save nothing.
        assertNull(ViewOnceAutoSaveHook.downloadableViewOnceMedia(new FakeFeedReel()));
    }

    @Test
    public void downloadableViewOnceMediaRejectsNormalDmVideo() {
        assertNull(ViewOnceAutoSaveHook.downloadableViewOnceMedia(new FakeNormalDmVideo()));
    }

    @Test
    public void downloadableViewOnceMediaRejectsStaleCachedMessage() {
        // v9: the old auto-save fell back to a 15-second lookup cache, so a
        // normal DM video looked up moments earlier could be saved as the
        // "view-once". The cache is no longer consulted: a stale normal message
        // passed in as the resolved message still returns null here.
        assertNull(ViewOnceAutoSaveHook.downloadableViewOnceMedia(new FakeNormalDmVideo()));
        assertNull(ViewOnceAutoSaveHook.downloadableViewOnceMedia(new FakeRavenMessage("permanent")));
    }

    @Test
    public void downloadableViewOnceMediaRejectsNormalPhoto() {
        // v7 (ChatGPT fix #4): the seen reporter carries no message object, so the
        // cached message may be an unrelated normal DM photo. The old code fell
        // through to findMedia() and would have saved THAT photo instead.
        FakeRavenMessage normal = new FakeRavenMessage("permanent");
        assertNull(ViewOnceAutoSaveHook.downloadableViewOnceMedia(normal));
        assertNull(ViewOnceAutoSaveHook.downloadableViewOnceMedia(null));
    }

    @Test
    public void autoSaveEnabledByEitherSwitch() {
        // v8: "Unlock View-Once/Twice" is the permanent save — one switch that
        // keeps the photo in the chat AND saves the file — so it must also
        // drive the auto-save trigger. Both switches are OFF by default.
        io.github.somilkhan.instaeclipse2.utils.feature.FeatureFlags.enableViewOnceAutoSave = false;
        io.github.somilkhan.instaeclipse2.utils.feature.FeatureFlags.permanentViewMode = false;
        assertFalse(ViewOnceAutoSaveHook.autoSaveEnabled());
        io.github.somilkhan.instaeclipse2.utils.feature.FeatureFlags.enableViewOnceAutoSave = true;
        assertTrue(ViewOnceAutoSaveHook.autoSaveEnabled());
        io.github.somilkhan.instaeclipse2.utils.feature.FeatureFlags.enableViewOnceAutoSave = false;
        io.github.somilkhan.instaeclipse2.utils.feature.FeatureFlags.permanentViewMode = true;
        assertTrue(ViewOnceAutoSaveHook.autoSaveEnabled());
        io.github.somilkhan.instaeclipse2.utils.feature.FeatureFlags.permanentViewMode = false;
        assertFalse(ViewOnceAutoSaveHook.autoSaveEnabled());
    }
}
