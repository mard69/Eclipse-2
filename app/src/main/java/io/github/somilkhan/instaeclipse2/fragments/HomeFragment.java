package io.github.somilkhan.instaeclipse2.fragments;

import android.annotation.SuppressLint;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import io.github.somilkhan.instaeclipse2.R;
import io.github.somilkhan.instaeclipse2.utils.core.CommonUtils;

public class HomeFragment extends Fragment {

    private static final String PREFS_NAME = "instaeclipse_cache";
    /**
     * Boolean pref keys that represent user-facing features (mirrors the switches in
     * FeaturesFragment). Quick-toggle menu config (quickToggle*), Extreme Mode and derived flags
     * are deliberately excluded so the hero count reflects actual enabled features.
     */
    // Eclipse 2 Minimal (v7): only the kept feature switches count here.
    private static final String[] FEATURE_KEYS = {
            "hideNotesTray", "customThemeEnabled",
            "enableDmMediaDownload", "permanentViewMode"
    };

    private SharedPreferences localCache;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private MaterialButton launchInstagramButton;
    private MaterialButton restartInstagramButton;
    private MaterialCardView instagramStatusCard;
    private TextView instagramStatusText;
    private TextView versionText;
    private TextView instagramVariantText;
    private MaterialButton instagramMultiButton;
    private ImageView instagramLogo;
    private ImageButton instagramInfoIcon;
    private View logoContainer;
    private View statusPill;
    private ImageView statusDot;
    private TextView statusPillText;
    private TextView featuresCountText;

    private String activePackage;
    private List<String> installedPackages;
    private boolean moduleConfirmed;
    private boolean pingReceiverRegistered;

    private View compatRow, compatDivider;
    private ImageView compatDot;
    private TextView compatText, compatValue;

    /**
     * Liveness ping: the module answers ACTION_REQUEST_PREFS with ACTION_SEND_PREFS from inside a
     * running Instagram process. A reply proves the module is loaded; no reply just means
     * Instagram isn't running, so we fall back to the plain install state. We only use the reply
     * as a signal — FeaturesFragment remains the one that syncs its contents into the cache.
     */
    private String pingNonce;
    private io.github.somilkhan.instaeclipse2.utils.ipc.ModuleReplies.Pending pingReply;

    private final BroadcastReceiver pingReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if ("io.github.somilkhan.instaeclipse2.ACTION_SEND_PREFS".equals(intent.getAction())
                    && io.github.somilkhan.instaeclipse2.utils.core.IpcSecurity.nonceMatches(pingNonce, intent)) {
                moduleConfirmed = true;
                if (isAdded() && getView() != null) updateStatusPill();
            }
        }
    };

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_home, container, false);
        localCache = io.github.somilkhan.instaeclipse2.utils.core.CommonUtils.companionCache(requireContext());

        launchInstagramButton = view.findViewById(R.id.launch_instagram_button);
        restartInstagramButton = view.findViewById(R.id.restart_instagram_button);
        MaterialButton downloadButton = view.findViewById(R.id.download_instagram_button);

        instagramStatusCard = view.findViewById(R.id.instagram_status_card);
        instagramStatusText = view.findViewById(R.id.instagram_status_text);
        versionText = view.findViewById(R.id.home_version_text);
        instagramVariantText = view.findViewById(R.id.instagram_variant_text);
        instagramMultiButton = view.findViewById(R.id.instagram_multi_button);
        instagramLogo = view.findViewById(R.id.instagram_logo);
        instagramInfoIcon = view.findViewById(R.id.instagram_info_icon);
        logoContainer = view.findViewById(R.id.home_logo_container);
        statusPill = view.findViewById(R.id.home_status_pill);
        statusDot = view.findViewById(R.id.home_status_dot);
        statusPillText = view.findViewById(R.id.home_status_pill_text);
        compatRow = view.findViewById(R.id.home_compat_row);
        compatDivider = view.findViewById(R.id.home_compat_divider);
        compatDot = view.findViewById(R.id.home_compat_dot);
        compatText = view.findViewById(R.id.home_compat_text);
        compatValue = view.findViewById(R.id.home_compat_value);
        featuresCountText = view.findViewById(R.id.home_features_count);
        ((TextView) view.findViewById(R.id.home_app_version)).setText(getString(R.string.home_status_version, io.github.somilkhan.instaeclipse2.BuildConfig.VERSION_NAME));

        int primary = primary();
        applyTonalSquare(view.findViewById(R.id.home_features_icon_container),
                view.findViewById(R.id.home_features_icon), primary);
        applyTonalSquare(view.findViewById(R.id.home_howto_icon_container),
                view.findViewById(R.id.search_icon), primary);

        View featuresRow = view.findViewById(R.id.home_features_row);
        if (featuresRow != null) featuresRow.setOnClickListener(v -> {
            if (getActivity() instanceof io.github.somilkhan.instaeclipse2.MainActivity) {
                ((io.github.somilkhan.instaeclipse2.MainActivity) getActivity()).selectTab(R.id.nav_features);
            }
        });

        checkInstagramStatus();

        restartInstagramButton.setOnClickListener(v -> restartInstagram());
        downloadButton.setOnClickListener(v -> {
            String url = io.github.somilkhan.instaeclipse2.utils.core.ExportBrand.apkMirrorUrl(
                    io.github.somilkhan.instaeclipse2.utils.core.ExportBrand.STABLE_INSTAGRAM);
            safeStart(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        });

        return view;
    }

    @Override
    public void onResume() {
        super.onResume();
        // Prefs may have changed in the Features tab or from inside Instagram.
        updateFeatureCount();
        pingModule();
    }

    @Override
    public void onPause() {
        super.onPause();
        if (pingReceiverRegistered) {
            if (pingReply != null) { pingReply.cancel(); pingReply = null; }
            pingReceiverRegistered = false;
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        mainHandler.removeCallbacksAndMessages(null);
    }

    // =========================================================
    // STATUS HERO
    // =========================================================

    private void checkInstagramStatus() {
        PackageManager pm = requireContext().getPackageManager();

        installedPackages = new ArrayList<>();
        for (String pkg : CommonUtils.SUPPORTED_PACKAGES) {
            try {
                pm.getPackageInfo(pkg, 0);
                installedPackages.add(pkg);
            } catch (PackageManager.NameNotFoundException ignored) {
            }
        }

        if (installedPackages.isEmpty()) {
            activePackage = null;
            instagramStatusText.setText(getString(R.string.not_installed_instagram));
            versionText.setText(getString(R.string.home_status_no_version));
            instagramLogo.setImageResource(R.drawable.ic_ui_cancel);
            applyTonalSquare(logoContainer, instagramLogo, colorRes(R.color.ie_error));
            instagramVariantText.setVisibility(View.GONE);
            instagramMultiButton.setVisibility(View.GONE);
            instagramInfoIcon.setVisibility(View.GONE);
            launchInstagramButton.setEnabled(false);
            restartInstagramButton.setEnabled(false);
            bindCompat(null, false);
            updateStatusPill();
            return;
        }

        // Prefer the official package; fall back to first found mod
        activePackage = installedPackages.contains(CommonUtils.IG_PACKAGE_NAME)
                ? CommonUtils.IG_PACKAGE_NAME
                : installedPackages.get(0);

        // Hero identity is just the app name; the install/module state lives in the status row below.
        instagramStatusText.setText(getString(R.string.logging_instagram));
        instagramStatusText.setContentDescription(getString(R.string.installed_instagram_version));
        instagramLogo.setImageResource(R.drawable.ic_app_mark);
        applyTonalSquare(logoContainer, instagramLogo, primary());
        instagramVariantText.setVisibility(View.VISIBLE);
        instagramInfoIcon.setVisibility(View.VISIBLE);

        if (installedPackages.size() > 1) {
            instagramMultiButton.setVisibility(View.VISIBLE);
            instagramMultiButton.setOnClickListener(v -> showDetectedVersionsDialog(pm));
        } else {
            instagramMultiButton.setVisibility(View.GONE);
        }

        bindPackageActions(pm, activePackage);
        updateStatusPill();
    }

    private void bindPackageActions(PackageManager pm, String pkg) {
        activePackage = pkg;

        try {
            String versionName = pm.getPackageInfo(pkg, 0).versionName;
            versionText.setText(getString(R.string.home_status_version, versionName));
            bindCompat(versionName, true);
        } catch (PackageManager.NameNotFoundException e) {
            versionText.setText("");
            bindCompat(null, false);
        }

        instagramVariantText.setText(CommonUtils.getVariantLabel(pkg));

        instagramInfoIcon.setOnClickListener(v -> {
            Intent intent = new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
            intent.setData(Uri.parse("package:" + pkg));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            safeStart(intent);
        });

        launchInstagramButton.setOnClickListener(v -> launchPackage(pkg));
    }

    /** No browser / restricted Settings (work profile, kiosk ROMs) must not crash the app. */
    private void safeStart(Intent intent) {
        if (!isAdded()) return;
        try {
            startActivity(intent);
        } catch (android.content.ActivityNotFoundException | SecurityException e) {
            io.github.somilkhan.instaeclipse2.utils.toast.IeToast.makeText(requireContext(),
                    getString(R.string.ig_toast_no_app_to_open), Toast.LENGTH_SHORT).show();
        }
    }

    private void launchPackage(String pkg) {
        if (!isAdded()) return;
        Intent launchIntent = requireContext().getPackageManager().getLaunchIntentForPackage(pkg);
        if (launchIntent != null) {
            safeStart(launchIntent);
        } else {
            io.github.somilkhan.instaeclipse2.utils.toast.IeToast.makeText(requireContext(), getString(R.string.not_installed_instagram), Toast.LENGTH_SHORT).show();
        }
    }

    /** Compatibility row: tested / untested / alpha / older, with a dialog that explains it. */
    private void bindCompat(@Nullable String versionName, boolean installed) {
        if (compatRow == null) return;
        compatRow.setVisibility(installed ? View.VISIBLE : View.GONE);
        compatDivider.setVisibility(installed ? View.VISIBLE : View.GONE);
        if (!installed) return;

        io.github.somilkhan.instaeclipse2.utils.core.IgCompat.Status st =
                io.github.somilkhan.instaeclipse2.utils.core.IgCompat.classify(versionName);
        // The checked build to offer: alpha users get the checked alpha, others the checked stable build.
        String tested = io.github.somilkhan.instaeclipse2.utils.core.IgCompat.recommendedFor(versionName);
        int label, msg, color;
        switch (st) {
            case TESTED:         label = R.string.home_compat_tested;         msg = R.string.home_compat_msg_tested;         color = colorRes(R.color.ie_ok); break;
            case CHECKED_OFFLINE: label = R.string.home_compat_checked_offline; msg = R.string.home_compat_msg_checked_offline; color = colorRes(R.color.ie_ok); break;
            case UNTESTED_BUILD: label = R.string.home_compat_untested_build; msg = R.string.home_compat_msg_untested_build; color = colorRes(R.color.ie_warn); break;
            case NEWER:          label = R.string.home_compat_newer;          msg = R.string.home_compat_msg_newer;          color = colorRes(R.color.ie_warn); break;
            case NEWER_ALPHA:    label = R.string.home_compat_newer_alpha;    msg = R.string.home_compat_msg_newer_alpha;    color = colorRes(R.color.ie_warn); break;
            case OLDER:          label = R.string.home_compat_older;          msg = R.string.home_compat_msg_older;          color = colorRes(R.color.ie_warn); break;
            default:             label = R.string.home_compat_unknown;        msg = R.string.home_compat_msg_unknown;        color = colorRes(R.color.ie_warn); break;
        }
        compatDot.setImageTintList(ColorStateList.valueOf(color));
        compatText.setText(label);
        boolean ok = io.github.somilkhan.instaeclipse2.utils.core.IgCompat.isVerified(st);
        // Tested: the version is already in the hero, so no trailing value. Otherwise show the target.
        compatValue.setText(ok ? "" : getString(R.string.home_compat_value, tested));
        compatValue.setVisibility(ok ? View.GONE : View.VISIBLE);
        String shown = versionName == null ? "?" : versionName;
        compatRow.setContentDescription(getString(label) + ". " + (ok ? "" : getString(R.string.home_compat_value, tested)));
        compatRow.setOnClickListener(v -> {
            if (!isAdded()) return;
            com.google.android.material.dialog.MaterialAlertDialogBuilder b =
                    new com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext())
                            .setTitle(getString(R.string.home_compat_dialog_title, shown))
                            .setMessage(getString(msg, shown, tested, io.github.somilkhan.instaeclipse2.BuildConfig.VERSION_NAME))
                            .setPositiveButton(android.R.string.ok, null);
            if (!ok) b.setNeutralButton(getString(R.string.home_compat_get_tested, tested), (d, w) ->
                    safeStart(new Intent(Intent.ACTION_VIEW,
                            Uri.parse(io.github.somilkhan.instaeclipse2.utils.core.ExportBrand.apkMirrorUrl(tested)))));
            b.show();
        });
    }

    private void updateStatusPill() {
        int color;
        String label;
        if (installedPackages == null || installedPackages.isEmpty()) {
            color = colorRes(R.color.ie_error);
            label = getString(R.string.home_status_not_installed);
        } else if (moduleConfirmed) {
            color = colorRes(R.color.ie_ok);
            label = getString(R.string.home_status_module_active);
        } else {
            color = colorRes(R.color.ie_warn);
            label = getString(R.string.home_status_module_unconfirmed);
        }
        // Grouped-row style: semantic colour only on the status dot, label stays primary text.
        statusDot.setImageTintList(ColorStateList.valueOf(color));
        statusPillText.setTextColor(MaterialColors.getColor(statusPillText, com.google.android.material.R.attr.colorOnSurface));
        statusPillText.setText(label);
    }

    private void updateFeatureCount() {
        if (featuresCountText == null) return;
        int count = 0;
        for (String key : FEATURE_KEYS) {
            // Unset keys are at their default, and a few default to on (e.g. lockUseFingerprint).
            if (localCache.getBoolean(key, io.github.somilkhan.instaeclipse2.utils.feature.FeatureFlags.defaultOn(key))) count++;
        }
        for (String key : io.github.somilkhan.instaeclipse2.utils.feature.ExtrasFeatures.flags()) {
            if (localCache.getBoolean(key, false)) count++;
        }
        for (io.github.somilkhan.instaeclipse2.utils.feature.FeatureCatalog.Entry e
                : io.github.somilkhan.instaeclipse2.utils.feature.FeatureCatalog.ALL) {
            if (e.type == io.github.somilkhan.instaeclipse2.utils.feature.FeatureCatalog.Type.BOOL && e.parent == null
                    && localCache.getBoolean(e.key, e.def == 1)) count++;
        }
        featuresCountText.setText(getResources().getQuantityString(R.plurals.home_features_enabled, count, count));
    }

    private void pingModule() {
        if (installedPackages == null || installedPackages.isEmpty() || pingReceiverRegistered) return;
        IntentFilter filter = new IntentFilter("io.github.somilkhan.instaeclipse2.ACTION_SEND_PREFS");
        try {
            // Same registration as FeaturesFragment: the reply comes from the Instagram process.
            if (pingReply != null) pingReply.cancel();
            pingReceiverRegistered = true;
            pingNonce = io.github.somilkhan.instaeclipse2.utils.core.IpcSecurity.newNonce();
            pingReply = io.github.somilkhan.instaeclipse2.utils.core.IpcSecurity.requestReply(requireContext(),
                    new Intent("io.github.somilkhan.instaeclipse2.ACTION_REQUEST_PREFS").setPackage(activePackage)
                            .putExtra(io.github.somilkhan.instaeclipse2.utils.core.IpcSecurity.EXTRA_NONCE, pingNonce),
                    "io.github.somilkhan.instaeclipse2.ACTION_SEND_PREFS", pingReceiver);
        } catch (Throwable ignored) { }
    }

    // =========================================================
    // QUICK ACTIONS
    // =========================================================

    /**
     * Force stop + reopen with root when "Use root" is on and granted; otherwise Instagram's App
     * info page, where the Force stop button lives (RootUi). su is never started unless the user
     * opted in.
     */
    private void restartInstagram() {
        final String pkg = activePackage;
        if (pkg == null) {
            io.github.somilkhan.instaeclipse2.utils.toast.IeToast.makeText(requireContext(), getString(R.string.not_installed_instagram), Toast.LENGTH_SHORT).show();
            return;
        }
        restartInstagramButton.setEnabled(false);
        // The module is not confirmed in the new process until it answers the next ping.
        moduleConfirmed = false;
        updateStatusPill();
        io.github.somilkhan.instaeclipse2.utils.root.RootUi.restartInstagram(this, pkg, () -> {
            if (isAdded() && getView() != null) restartInstagramButton.setEnabled(true);
        });
    }

    // =========================================================
    // STYLE HELPERS
    // =========================================================

    /** Settings-style icon tile: soft tint of one accent (or a semantic colour) with a glyph in that colour. */
    private void applyTonalSquare(View container, ImageView icon, int accent) {
        if (container == null) return;
        GradientDrawable bg = new GradientDrawable();
        boolean night = (getResources().getConfiguration().uiMode
                & android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES;
        bg.setColor((accent & 0x00FFFFFF) | (night ? 0x29000000 : 0x1A000000));
        int w = container.getLayoutParams() != null ? container.getLayoutParams().width : dp(30);
        bg.setCornerRadius(w > 0 ? w * 0.27f : dp(10));
        container.setBackground(bg);
        if (icon != null) icon.setImageTintList(ColorStateList.valueOf(accent));
    }

    private int primary() {
        return MaterialColors.getColor(requireContext(), androidx.appcompat.R.attr.colorPrimary, 0xFF5856D6);
    }

    private int colorRes(int res) {
        return androidx.core.content.ContextCompat.getColor(requireContext(), res);
    }

    private int resolveStyle(int attr) {
        TypedValue tv = new TypedValue();
        requireContext().getTheme().resolveAttribute(attr, tv, true);
        return tv.resourceId;
    }

    private int dp(float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()));
    }

    private void showDetectedVersionsDialog(PackageManager pm) {
        String[] labels = new String[installedPackages.size()];
        for (int i = 0; i < installedPackages.size(); i++) {
            String pkg = installedPackages.get(i);
            String version = "?";
            try { version = pm.getPackageInfo(pkg, 0).versionName; }
            catch (PackageManager.NameNotFoundException ignored) { }
            labels[i] = CommonUtils.getVariantLabel(pkg) + "  —  v" + version;
        }

        int currentIndex = installedPackages.indexOf(activePackage);
        final int[] selectedIndex = {currentIndex};

        new com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext())
                .setTitle("Detected versions")
                .setSingleChoiceItems(labels, currentIndex, (dialog, which) -> selectedIndex[0] = which)
                .setPositiveButton("Use this", (dialog, which) -> {
                    String chosen = installedPackages.get(selectedIndex[0]);
                    if (!chosen.equals(activePackage)) {
                        bindPackageActions(pm, chosen);
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void openLink(String url) {
        startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
    }

}
