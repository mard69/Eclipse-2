package io.github.somilkhan.instaeclipse2.mods.media;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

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
        // A video with no URL still only gets a still frame — never pretend it is a video.
        assertEquals(ViewOnceAutoSaveHook.CaptureDecision.FRAME,
                ViewOnceAutoSaveHook.decide(true, false, true));
        assertEquals(ViewOnceAutoSaveHook.CaptureDecision.FRAME,
                ViewOnceAutoSaveHook.decide(false, false, true));
    }

    @Test
    public void decideDoesNothingWithoutUrlOrFrame() {
        assertEquals(ViewOnceAutoSaveHook.CaptureDecision.NONE,
                ViewOnceAutoSaveHook.decide(false, false, false));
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
}
