package io.github.somilkhan.instaeclipse2.mods.media;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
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

    /** Stand-in for IG's long-press action enum — SAVE_MEDIA carries a class body,
     *  exactly like the real enum constants do, so getClass() returns an anonymous
     *  subclass while getDeclaringClass() returns this enum class. */
    enum FakeAction {
        REPLY,
        SAVE_MEDIA {
            @Override
            String describe() { return "save"; }
        },
        REPORT_BUG_FOR_VISUAL_MEDIA;

        String describe() { return name(); }
    }

    /** Stand-in for a LongPressActionData row whose action is an enum field. */
    @SuppressWarnings("unused")
    static class FakeEnumRow {
        FakeAction action;
        String label;

        FakeEnumRow(FakeAction action, String label) {
            this.action = action;
            this.label = label;
        }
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

    @Test
    public void actionNameFindsClassBodyEnumConstant() throws Exception {
        // v7 (ChatGPT fix #1): SAVE_MEDIA has a class body, so getClass() is an
        // anonymous subclass — the old getClass() comparison made actionName()
        // return null for EVERY row. With saveMediaAction set to that constant,
        // the row's action must still resolve to its name.
        Field f = VoiceMessageDownloadHook.class.getDeclaredField("saveMediaAction");
        f.setAccessible(true);
        Object prev = f.get(null);
        Method actionName = VoiceMessageDownloadHook.class.getDeclaredMethod("actionName", Object.class);
        actionName.setAccessible(true);
        try {
            f.set(null, FakeAction.SAVE_MEDIA);
            assertEquals("SAVE_MEDIA", actionName.invoke(null, new FakeEnumRow(FakeAction.SAVE_MEDIA, "Save")));
            assertEquals("REPORT_BUG_FOR_VISUAL_MEDIA",
                    actionName.invoke(null, new FakeEnumRow(FakeAction.REPORT_BUG_FOR_VISUAL_MEDIA, "Report a Visual Message bug [FB Only]")));
            assertEquals("REPLY", actionName.invoke(null, new FakeEnumRow(FakeAction.REPLY, "Reply")));
            // The visual row is recognisable through hasRow() too — this is the
            // check the beforeHook uses to decide the menu is for a raven message.
            assertTrue(VoiceMessageDownloadHook.listHasData(
                    new ArrayList<>(List.of(new FakeEnumRow(FakeAction.REPORT_BUG_FOR_VISUAL_MEDIA, "Report"))),
                    FakeEnumRow.class));
        } finally {
            f.set(null, prev);
        }
    }

    @Test
    public void shouldAppendViewOnceRowFreshFlag() {
        assertTrue(VoiceMessageDownloadHook.shouldAppendViewOnceRow(true, 1000, 2000, false, false, true));
        assertTrue(VoiceMessageDownloadHook.shouldAppendViewOnceRow(true, 1000, 6000, false, false, true)); // exactly 5 s
    }

    @Test
    public void shouldAppendViewOnceRowStaleFlagWithoutVisual() {
        assertFalse(VoiceMessageDownloadHook.shouldAppendViewOnceRow(true, 1000, 7000, false, false, true));
    }

    @Test
    public void shouldAppendViewOnceRowVisualRowIsIndependentFallback() {
        // v7 (ChatGPT fix #2): the beforeHook flag is false (it returned early),
        // but THIS ViewModel's own lists contain IG's visual row — append anyway.
        assertTrue(VoiceMessageDownloadHook.shouldAppendViewOnceRow(false, 0, 2000, true, false, true));
    }

    @Test
    public void shouldAppendViewOnceRowNoVisualNoFlag() {
        assertFalse(VoiceMessageDownloadHook.shouldAppendViewOnceRow(false, 0, 2000, false, false, true));
    }

    @Test
    public void shouldAppendViewOnceRowNeverDuplicatesOrWithoutTarget() {
        assertFalse(VoiceMessageDownloadHook.shouldAppendViewOnceRow(true, 1000, 2000, true, true, true));
        assertFalse(VoiceMessageDownloadHook.shouldAppendViewOnceRow(true, 1000, 2000, true, false, false));
        assertFalse(VoiceMessageDownloadHook.shouldAppendViewOnceRow(false, 0, 2000, true, true, true));
    }
}
