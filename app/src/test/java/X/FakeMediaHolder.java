package X;

/**
 * Test-only stand-in for an Instagram model object (class names in the real
 * app start with {@code X.}): carries an id long that
 * {@code ViewOnceBadgeHook.collectLongs} can find. Used by
 * {@code EphemeralKeepBadgeTest}.
 */
public class FakeMediaHolder {
    @SuppressWarnings("unused")
    public long mediaId;

    public FakeMediaHolder(long mediaId) {
        this.mediaId = mediaId;
    }
}
