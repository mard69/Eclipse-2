package io.github.somilkhan.instaeclipse2.utils.update;

import android.app.Activity;
import android.content.Intent;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.lang.ref.WeakReference;

import io.github.somilkhan.instaeclipse2.R;

/**
 * Background check whenever the companion returns to the foreground. Uses the cache for 6 hours
 * to avoid excess GitHub traffic, never shows network errors to users, and respects the reminder policy.
 */
public final class UpdateChecker {
    static final long STARTUP_MAX_AGE_MS = 6L * 60 * 60 * 1000;

    private UpdateChecker() {}

    public static void onAppStart(Activity activity) {
        UpdateController c = UpdateController.get(activity);
        c.cleanIfIdle();
        WeakReference<Activity> ref = new WeakReference<>(activity);
        c.setListener(new UpdateController.Listener() {
            @Override public void onUpdateState(UpdateController ctl) {
                if (ctl.state == UpdateController.State.CHECKING || ctl.state == UpdateController.State.IDLE) return;
                ctl.setListener(null);
                Activity a = ref.get();
                if (a == null || a.isFinishing() || a.isDestroyed()
                        || !a.getLifecycle().getCurrentState().isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) return;
                if (ctl.state == UpdateController.State.AVAILABLE && ctl.shouldAutoPrompt(ctl.target)) prompt(a, ctl);
            }
        });
        c.check(STARTUP_MAX_AGE_MS);
    }

    private static void prompt(Activity a, UpdateController c) {
        ReleaseInfo r = c.target;
        // Count the prompt as shown before opening it. Returning from Update Manager must not
        // immediately stack the same dialog again; a newer release still bypasses this snooze.
        c.snooze(r.version);
        new MaterialAlertDialogBuilder(a)
                .setTitle(R.string.ig_update_title)
                .setMessage(a.getString(R.string.ig_update_message, r.version + (r.prerelease ? " (" + a.getString(R.string.update_prerelease_tag) + ")" : "")))
                .setPositiveButton(R.string.ig_update_button, (d, w) -> a.startActivity(new Intent(a, UpdateManagerActivity.class)))
                .setNegativeButton(R.string.ig_update_later, null)
                .show();
    }
}
