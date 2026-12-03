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

    /** Non-framework noise with fan-out 8: tree(2) is 73 objects, tree(3) is 585. */
    public static class N {
        N a, b, c, d, e, f, g, h;
        static N tree(int depth) {
            N n = new N();
            if (depth > 0) { n.a = tree(depth - 1); n.b = tree(depth - 1); n.c = tree(depth - 1); n.d = tree(depth - 1);
                n.e = tree(depth - 1); n.f = tree(depth - 1); n.g = tree(depth - 1); n.h = tree(depth - 1); }
            return n;
        }
    }

    /** ~580 noise objects are queued ahead of the user (vm is declared last): the old 400 budget gave up. */
    public static class WideRoot {
        N a = N.tree(2), b = N.tree(2), c = N.tree(2), d = N.tree(2), e = N.tree(2), f = N.tree(2), g = N.tree(2), h = N.tree(2);
        ViewModel vm = new ViewModel();
    }

    public static class Hold { User u = new User("deep"); }
    public static class DeepState { Hold h = new Hold(); }
    public static class DeepVm { DeepState s = new DeepState(); }
    /** User at depth 4 behind ~4700 noise objects: more than the whole budget. */
    public static class DeepWide {
        N a = N.tree(3), b = N.tree(3), c = N.tree(3), d = N.tree(3), e = N.tree(3), f = N.tree(3), g = N.tree(3), h = N.tree(3);
        DeepVm vm = new DeepVm();
    }

    @Test public void findsTheUserBehindSeveralHundredNoiseObjects() {
        Object found = ProfileUserFinder.find(new WideRoot(), User.class);
        assertNotNull("user must be found within the visit budget", found);
        assertTrue("it really had to look past the old 400 budget", ProfileUserFinder.lastVisits > 400);
        assertFalse(ProfileUserFinder.lastExhausted);
    }

    @Test public void reportsWhenTheBudgetRanOutInsteadOfSilentlyReturningNull() {
        assertNull(ProfileUserFinder.find(new DeepWide(), User.class));
        assertTrue("diagnostics must say the search was cut short", ProfileUserFinder.lastExhausted);
        assertTrue(ProfileUserFinder.lastVisits > 0);
    }

    @Test public void frameworkPackagesAreNotWalkedButLifecycleHoldersAre() {
        assertTrue(ProfileUserFinder.isFramework("androidx.fragment.app.Fragment"));
        assertTrue(ProfileUserFinder.isFramework("android.app.Activity"));
        assertTrue(ProfileUserFinder.isFramework("java.util.HashMap"));
        assertFalse(ProfileUserFinder.isFramework("androidx.lifecycle.MutableLiveData"));
        assertFalse(ProfileUserFinder.isFramework("com.instagram.profile.fragment.UserDetailViewModel"));
        assertFalse(ProfileUserFinder.isFramework("kotlinx.coroutines.flow.StateFlowImpl"));
    }
}
