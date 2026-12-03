package io.github.somilkhan.instaeclipse2.mods.ui;

import static org.junit.Assert.*;

import android.widget.TextView;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/**
 * Follow-list rows are recycled, so the renderer has to be safe to call on the same view over and
 * over, and has to replace an old state's label rather than stack labels.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class RelationshipLabelTest {

    private TextView view(String text) {
        TextView tv = new TextView(RuntimeEnvironment.getApplication());
        tv.setText(text);
        return tv;
    }

    @Test public void appendsTheLabelAfterInstagramsOwnText() {
        TextView tv = view("Zen Khan");
        RelationshipLabel.apply(tv, Relationship.State.FOLLOWS_YOU);
        String want = RelationshipLabel.text(tv.getContext(), Relationship.State.FOLLOWS_YOU);
        assertEquals("Zen Khan" + Relationship.MARK + want, tv.getText().toString());
    }

    @Test public void applyingTwiceChangesNothing() {
        TextView tv = view("Zen Khan");
        RelationshipLabel.apply(tv, Relationship.State.MUTUAL);
        String once = tv.getText().toString();
        RelationshipLabel.apply(tv, Relationship.State.MUTUAL);
        assertEquals(once, tv.getText().toString());
    }

    @Test public void aNewStateReplacesTheOldLabel() {
        TextView tv = view("Zen Khan");
        RelationshipLabel.apply(tv, Relationship.State.FOLLOWS_YOU);
        RelationshipLabel.apply(tv, Relationship.State.MUTUAL);
        String want = RelationshipLabel.text(tv.getContext(), Relationship.State.MUTUAL);
        assertEquals("Zen Khan" + Relationship.MARK + want, tv.getText().toString());
    }

    @Test public void clearLeavesInstagramsTextAlone() {
        TextView tv = view("Zen Khan");
        RelationshipLabel.apply(tv, Relationship.State.YOU_FOLLOW);
        RelationshipLabel.clear(tv);
        assertEquals("Zen Khan", tv.getText().toString());
        RelationshipLabel.clear(tv);
        assertEquals("Zen Khan", tv.getText().toString());
    }

    @Test public void anEmptyViewIsLeftEmpty() {
        TextView tv = view("");
        RelationshipLabel.apply(tv, Relationship.State.MUTUAL);
        assertEquals("", tv.getText().toString());
    }

    @Test public void theNoneLabelSaysNeitherDirectionNotJustOne() {
        TextView tv = view("x");
        String none = RelationshipLabel.text(tv.getContext(), Relationship.State.NONE);
        assertFalse("NONE means neither of you follows the other: " + none,
                none.equals(RelationshipLabel.text(tv.getContext(), Relationship.State.FOLLOWS_YOU)));
        assertTrue(none, none.toLowerCase().contains("each other"));
    }

    @Test public void everyStateHasItsOwnWording() {
        TextView tv = view("x");
        java.util.Set<String> seen = new java.util.HashSet<>(RelationshipLabel.all(tv.getContext()));
        assertEquals(Relationship.State.values().length, seen.size());
    }
}
