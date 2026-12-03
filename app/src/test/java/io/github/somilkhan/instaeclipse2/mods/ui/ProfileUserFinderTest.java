package io.github.somilkhan.instaeclipse2.mods.ui;

import static org.junit.Assert.*;

import org.junit.Test;

/**
 * The shapes the viewed User is kept in. The case that matters is the one the owner's device hit:
 * the view model has no field of the User type, so the old "field whose declared type is User"
 * lookup found nothing and the label never appeared.
 */
public class ProfileUserFinderTest {

    /** Stand-in for the Instagram User model. */
    public static class User {
        final String name;
        User(String name) { this.name = name; }
    }

    public static class Unrelated { String label = "x"; }

    /** 457 shape: user is not on the view model, it is inside its state object. */
    public static class State { Unrelated noise = new Unrelated(); User user = new User("nested"); }
    public static class ViewModel { Unrelated a = new Unrelated(); State state = new State(); }
    public static class Fragment { ViewModel vm = new ViewModel(); }

    /** Kotlin state holder: the value is only reachable through getValue(). */
    public static class Flow {
        private final Object value;
        Flow(Object value) { this.value = value; }
        public Object getValue() { return value; }
    }

    public static class FlowFragment { Flow flow = new Flow(new State()); }

    @Test public void findsAUserNestedBelowTheViewModel() {
        Object found = ProfileUserFinder.find(new Fragment(), User.class);
        assertTrue(found instanceof User);
        assertEquals("nested", ((User) found).name);
    }

    @Test public void findsAUserBehindAStateHolder() {
        Object found = ProfileUserFinder.find(new FlowFragment(), User.class);
        assertTrue("getValue() must be unwrapped", found instanceof User);
    }

    @Test public void findsAUserHeldDirectly() {
        class Direct { User u = new User("direct"); }
        assertEquals("direct", ((User) ProfileUserFinder.find(new Direct(), User.class)).name);
    }

    @Test public void returnsNullWhenThereIsNoUser() {
        assertNull(ProfileUserFinder.find(new Unrelated(), User.class));
        assertNull(ProfileUserFinder.find(null, User.class));
        assertNull(ProfileUserFinder.find(new Fragment(), null));
    }

    @Test public void survivesASelfReferencingGraph() {
        class Loop {
            Object self;
            Object other;
        }
        Loop a = new Loop();
        Loop b = new Loop();
        a.self = a;
        a.other = b;
        b.self = a;
        b.other = new User("deep");
        // Terminates (no infinite walk) and still finds the user two hops away.
        assertNotNull(ProfileUserFinder.find(a, User.class));
    }

    @Test public void staysWithinItsDepthBudget() {
        class L5 { User u = new User("too deep"); }
        class L4 { L5 n = new L5(); }
        class L3 { L4 n = new L4(); }
        class L2 { L3 n = new L3(); }
        class L1 { L2 n = new L2(); }
        // 5 hops to the user: beyond the budget, so it gives up instead of walking the whole heap.
        assertNull(ProfileUserFinder.find(new L1(), User.class));
    }
}
