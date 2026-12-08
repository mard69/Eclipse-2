package io.github.somilkhan.instaeclipse2.mods.ghost;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * v8 permanent save: the "Unlock View-Once/Twice" switch (permanentViewMode)
 * is one switch for both halves of the permanent save — the view_mode rewrite
 * that keeps the photo in the chat, and the auto-save that writes the full
 * media file to storage. OFF must leave a view-once untouched; ON must
 * convert an unconsumed once/twice media to permanent.
 */
public class PermanentSaveTest {

    @SuppressWarnings("unused")
    static class FakeViewOnceModel {
        public String view_mode = "once";
        public int seen_count = 0;
    }

    @Test
    public void switchOffLeavesViewOnceUnchanged() {
        // OFF: no conversion for any original type or seen count.
        assertFalse(GhostPermanentViewHook.shouldConvertPermanent(false, "once", 0));
        assertFalse(GhostPermanentViewHook.shouldConvertPermanent(false, "replayable", 0));
        assertFalse(GhostPermanentViewHook.shouldConvertPermanent(false, "replayable", 1));
        assertFalse(GhostPermanentViewHook.shouldConvertPermanent(false, null, 0));
    }

    @Test
    public void switchOnEnablesPermanentRewrite() {
        assertTrue(GhostPermanentViewHook.shouldConvertPermanent(true, "once", 0));
        assertTrue(GhostPermanentViewHook.shouldConvertPermanent(true, "replayable", 0));
        assertTrue(GhostPermanentViewHook.shouldConvertPermanent(true, "replayable", 1));
    }

    @Test
    public void switchOnStillRefusesConsumedMedia() {
        // Views already used up: the CDN URL is gone, converting would show a dead photo.
        assertFalse(GhostPermanentViewHook.shouldConvertPermanent(true, "once", 1));
        assertFalse(GhostPermanentViewHook.shouldConvertPermanent(true, "replayable", 2));
        assertFalse(GhostPermanentViewHook.shouldConvertPermanent(true, null, 0));
    }

    @Test
    public void rewriteTurnsOnceIntoPermanent() {
        FakeViewOnceModel model = new FakeViewOnceModel();
        assertEquals("once", PermanentViewModel.originalMode(model));
        assertEquals(1, PermanentViewModel.rewriteViewModes(model, GhostPermanentViewHook.PERMANENT));
        assertEquals("permanent", model.view_mode);
    }

    @Test
    public void seenCountGateUsesNamedField() {
        FakeViewOnceModel model = new FakeViewOnceModel();
        model.seen_count = 1;
        assertEquals(1, PermanentViewModel.readSeenCount(model,
                PermanentViewModel.resolveSeenCount(FakeViewOnceModel.class)));
        assertTrue(PermanentViewModel.consumed("once", 1));
        assertFalse(PermanentViewModel.consumed("replayable", 1));
    }
}
