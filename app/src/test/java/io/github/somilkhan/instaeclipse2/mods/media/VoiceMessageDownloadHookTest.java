package io.github.somilkhan.instaeclipse2.mods.media;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * v4 helpers in {@link VoiceMessageDownloadHook}: finding the action lists and the
 * message on a built MessageActionsViewModel, and recognising our own row by label.
 * Plain JUnit with fake model classes (no Instagram classes needed).
 */
public class VoiceMessageDownloadHookTest {

    /** Stand-in for LongPressActionData: a row with a String label field. */
    @SuppressWarnings("unused")
    static class FakeRow {
        String label;
        String action;

        FakeRow(String label, String action) {
            this.label = label;
            this.action = action;
        }
    }

    /** Stand-in for the built ViewModel: action lists plus a carried message. */
    @SuppressWarnings("unused")
    static class FakeViewModel {
        List<FakeRow> actions = new ArrayList<>(Arrays.asList(
                new FakeRow("11:44 PM", "HEADER"),
                new FakeRow("Reply", "REPLY"),
                new FakeRow("Report a Visual Message bug [FB Only]", "REPORT_BUG_FOR_VISUAL_MEDIA")));
        List<String> reactions = new ArrayList<>(Arrays.asList("❤️", "😂"));
        FakeMessage message = new FakeMessage();
        String title = "menu";
    }

    /** Stand-in for the long-pressed message object. */
    static class FakeMessage {
        String id = "mid.123";
    }

    /** A ViewModel whose action list is immutable (Kotlin listOf). */
    @SuppressWarnings("unused")
    static class FrozenViewModel {
        List<FakeRow> actions = List.of(new FakeRow("Reply", "REPLY"));
    }

    @Test
    public void findActionListsFindsOnlyDataLists() {
        List<VoiceMessageDownloadHook.ActionList> lists =
                VoiceMessageDownloadHook.findActionLists(new FakeViewModel(), FakeRow.class);
        assertEquals(1, lists.size());
        assertEquals(3, lists.get(0).list.size());
        assertEquals("Reply", ((FakeRow) lists.get(0).list.get(1)).label);
    }

    @Test
    public void findActionListsFindsImmutableListToo() {
        List<VoiceMessageDownloadHook.ActionList> lists =
                VoiceMessageDownloadHook.findActionLists(new FrozenViewModel(), FakeRow.class);
        assertEquals(1, lists.size());
        assertEquals("Reply", ((FakeRow) lists.get(0).list.get(0)).label);
    }

    @Test
    public void findActionListsIgnoresEmptyAndWrongTypes() {
        assertTrue(VoiceMessageDownloadHook.findActionLists(new Object(), FakeRow.class).isEmpty());
        assertTrue(VoiceMessageDownloadHook.findActionLists(null, FakeRow.class).isEmpty());
    }

    @Test
    public void findMessageFieldFindsDirectMessage() {
        FakeViewModel vm = new FakeViewModel();
        Object found = VoiceMessageDownloadHook.findMessageField(vm, FakeMessage.class);
        assertSame(vm.message, found);
    }

    @Test
    public void findMessageFieldReturnsNullWhenAbsent() {
        assertNull(VoiceMessageDownloadHook.findMessageField(new FrozenViewModel(), FakeMessage.class));
        assertNull(VoiceMessageDownloadHook.findMessageField(null, FakeMessage.class));
    }

    @Test
    public void rowHasLabelMatchesAnyStringField() {
        assertTrue(VoiceMessageDownloadHook.rowHasLabel(new FakeRow("Download view once", "SAVE_MEDIA"), "Download view once"));
        assertFalse(VoiceMessageDownloadHook.rowHasLabel(new FakeRow("Reply", "REPLY"), "Download view once"));
        assertFalse(VoiceMessageDownloadHook.rowHasLabel(null, "Download view once"));
    }

    @Test
    public void resolvePrefersGivenMessage() {
        FakeMessage m = new FakeMessage();
        assertSame(m, VoiceMessageDownloadHook.resolveViewOnceMessage(m));
    }

    @Test
    public void listHasDataFindsDataAfterAHeader() {
        // v6: a list whose first element is a timestamp header (not a data row)
        // must still count as an actions list when a data row follows it.
        List<Object> headerFirst = new ArrayList<>(Arrays.asList(
                "11:44 PM", new FakeRow("Reply", "REPLY")));
        assertTrue(VoiceMessageDownloadHook.listHasData(headerFirst, FakeRow.class));
        assertFalse(VoiceMessageDownloadHook.listHasData(
                new ArrayList<>(Arrays.asList("11:44 PM", "❤️")), FakeRow.class));
        assertFalse(VoiceMessageDownloadHook.listHasData(new ArrayList<>(), FakeRow.class));
        assertFalse(VoiceMessageDownloadHook.listHasData(null, FakeRow.class));
    }
}
