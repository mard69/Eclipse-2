package io.github.somilkhan.instaeclipse2.mods.ui;

import static org.junit.Assert.*;

import org.junit.Test;

/**
 * Both user-model shapes 457 uses, and the one case that must produce no label at all (no
 * {@code followed_by}: own profile, or a row whose friendship data has not loaded).
 */
public class UserRelationshipTest {

    /** Pando shape: one accessor keyed by the field name's hashCode. */
    public static class Pando {
        private final Boolean following, followedBy;
        Pando(Boolean following, Boolean followedBy) { this.following = following; this.followedBy = followedBy; }
        public final Object A0A(int key) {
            if (key == "friendship_status".hashCode()) return this;
            if (key == "following".hashCode()) return following;
            if (key == "followed_by".hashCode()) return followedBy;
            return null;
        }
    }

    /** Older shape: a friendship_status object held in a field. */
    public static class Friendship {
        public Boolean following, followed_by;
        Friendship(Boolean f, Boolean fb) { following = f; followed_by = fb; }
    }

    public static class WithField {
        public Friendship friendship_status;
        WithField(Friendship f) { friendship_status = f; }
    }

    /** Flattest shape: both flags straight on the user. */
    public static class Flat {
        public Boolean following, followed_by;
        Flat(Boolean f, Boolean fb) { following = f; followed_by = fb; }
    }

    @Test public void readsAllFourStatesFromAPandoModel() {
        assertEquals(Relationship.State.MUTUAL, UserRelationship.of(new Pando(true, true)));
        assertEquals(Relationship.State.FOLLOWS_YOU, UserRelationship.of(new Pando(false, true)));
        assertEquals(Relationship.State.YOU_FOLLOW, UserRelationship.of(new Pando(true, false)));
        assertEquals(Relationship.State.NONE, UserRelationship.of(new Pando(false, false)));
    }

    @Test public void readsAFriendshipStatusField() {
        assertEquals(Relationship.State.FOLLOWS_YOU, UserRelationship.of(new WithField(new Friendship(false, true))));
        assertEquals(Relationship.State.MUTUAL, UserRelationship.of(new WithField(new Friendship(true, true))));
    }

    @Test public void readsFlagsStraightOffTheUser() {
        assertEquals(Relationship.State.YOU_FOLLOW, UserRelationship.of(new Flat(true, false)));
    }

    @Test public void noFollowedByMeansNoLabel() {
        assertNull(UserRelationship.of(new Pando(true, null)));
        assertNull(UserRelationship.of(new WithField(new Friendship(true, null))));
        assertNull(UserRelationship.of(new Flat(null, null)));
        assertNull(UserRelationship.of(null));
        assertNull("a model with nothing to read must not guess", UserRelationship.of(new Object()));
    }

    @Test public void unknownFollowingDegradesToTwoStates() {
        // followed_by is what the label is mostly about; following unknown must not lose it.
        assertEquals(Relationship.State.FOLLOWS_YOU, UserRelationship.of(new Pando(null, true)));
        assertEquals(Relationship.State.NONE, UserRelationship.of(new Pando(null, false)));
    }
}
