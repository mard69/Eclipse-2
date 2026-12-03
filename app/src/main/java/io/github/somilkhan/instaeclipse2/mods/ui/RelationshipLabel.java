package io.github.somilkhan.instaeclipse2.mods.ui;

import android.content.Context;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

import io.github.somilkhan.instaeclipse2.R;
import io.github.somilkhan.instaeclipse2.utils.i18n.I18n;

/**
 * The inline relationship label itself: its wording, and writing it onto a {@link TextView}.
 *
 * <p>One copy, used by the profile header ({@link ProfileFollowsYouHook}) and by follow-list rows
 * ({@link FollowListLabels}), so the two can never drift apart in wording or colour.
 */
public final class RelationshipLabel {

    private RelationshipLabel() {}

    public static String text(Context ctx, Relationship.State st) {
        switch (st) {
            case MUTUAL: return I18n.t(ctx, R.string.ig_profile_mutual);
            case FOLLOWS_YOU: return I18n.t(ctx, R.string.ig_profile_follows_you);
            case YOU_FOLLOW: return I18n.t(ctx, R.string.ig_profile_not_following_back);
            case NONE:
            default: return I18n.t(ctx, R.string.ig_profile_not_following_you);
        }
    }

    /** Every label we may have appended earlier, so a state change replaces rather than stacks. */
    public static List<String> all(Context ctx) {
        List<String> out = new ArrayList<>();
        for (Relationship.State st : Relationship.State.values()) out.add(text(ctx, st));
        return out;
    }

    /**
     * Append (or replace) the label on {@code tv}. Idempotent: a view that already carries the
     * right label is left alone, which matters for recycled list rows.
     */
    public static void apply(TextView tv, Relationship.State st) {
        CharSequence cur = tv.getText();
        if (cur == null || cur.length() == 0) return;
        Context ctx = tv.getContext();
        String want = text(ctx, st);
        String s = cur.toString();
        if (s.endsWith(Relationship.MARK + want)) return;
        String base = Relationship.strip(s, all(ctx));
        // Keep IG's own spans on the name when nothing of ours is there yet.
        SpannableStringBuilder sb = base.length() == s.length()
                ? new SpannableStringBuilder(cur) : new SpannableStringBuilder(cur.subSequence(0, base.length()));
        int start = sb.length();
        sb.append(Relationship.MARK).append(want);
        boolean dark = Relationship.isLight(tv.getCurrentTextColor());
        sb.setSpan(new ForegroundColorSpan(Relationship.color(st, dark)), start, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        sb.setSpan(new RelativeSizeSpan(0.8f), start, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        tv.setText(sb);
    }

    /** Remove a label we added, leaving Instagram's own text. */
    public static void clear(TextView tv) {
        CharSequence cur = tv.getText();
        if (cur == null || cur.length() == 0) return;
        String s = cur.toString();
        String base = Relationship.strip(s, all(tv.getContext()));
        if (base.length() != s.length()) tv.setText(cur.subSequence(0, base.length()));
    }
}
