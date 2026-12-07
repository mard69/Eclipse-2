package io.github.somilkhan.instaeclipse2.patcher;

import android.content.Intent;
import android.app.PendingIntent;
import android.content.pm.PackageInstaller;
import android.content.pm.ApplicationInfo;
import android.os.Build;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;

import java.io.File;
import java.io.FileOutputStream;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.List;
import java.util.ArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import io.github.somilkhan.instaeclipse2.R;
import io.github.somilkhan.instaeclipse2.ui.glass.GlassCardView;

public final class PatcherActivity extends AppCompatActivity {
    private static final int REQUEST_INPUT = 4101;
    private static final int REQUEST_OUTPUT = 4102;
    private static final String ACTION_INSTALL_STATUS = "io.github.somilkhan.instaeclipse2.PATCH_INSTALL_STATUS";
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final String workspaceId = java.util.UUID.randomUUID().toString();
    private TextView status;
    private TextView details;
    private TextView logToggle;
    private TextView technicalLog;
    private final java.util.ArrayDeque<String> recentLogs = new java.util.ArrayDeque<>();
    private ProgressBar progressIndicator;
    private MaterialButton chooseButton;
    private MaterialButton installedButton;
    private MaterialButton patchButton;
    private MaterialButton exportButton;
    private MaterialButton installButton;
    private PatchInputBundle.PatchInputSet inputSet;
    private List<File> outputs;

    @Override protected void onCreate(@Nullable Bundle state) {
        super.onCreate(state);
        buildScreen();
        handleInstallResult(getIntent());
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleInstallResult(intent);
    }

    private void handleInstallResult(Intent intent) {
        if (intent == null || !ACTION_INSTALL_STATUS.equals(intent.getAction())) return;
        int result = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, Integer.MIN_VALUE);
        if (result == PackageInstaller.STATUS_SUCCESS) {
            status.setText("Instagram patch installed successfully.");
        } else if (result == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Intent confirmation = intent.getParcelableExtra(Intent.EXTRA_INTENT);
            if (confirmation != null) startActivity(confirmation);
            status.setText("Complete the installation in Android’s installer.");
        } else if (result != Integer.MIN_VALUE) {
            String detail = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
            status.setText("Installation failed: " + safe(detail));
        }
    }

    private void buildScreen() {
        int pad = dp(20);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(20), dp(18), dp(20), dp(28));
        scroll.addView(page);
        setContentView(scroll);

        TextView back = text("‹   Eclipse 2", 15, R.color.ie_on_surface_variant);
        back.setPadding(0, 0, 0, dp(18));
        back.setOnClickListener(v -> finish());
        page.addView(back);

        TextView title = text("Non-root patcher", 30, R.color.ie_on_surface);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        page.addView(title);
        TextView intro = text("Build an Integrated Mode Instagram APK with Eclipse 2 embedded. No root or LSPatch Manager required.", 14, R.color.ie_on_surface_variant);
        intro.setPadding(0, dp(8), 0, dp(20));
        page.addView(intro);

        GlassCardView source = card();
        LinearLayout sourceBody = column(source, pad);
        sourceBody.addView(text("01  ·  INSTAGRAM SOURCE", 11, R.color.ie_on_surface_variant));
        chooseButton = button("Choose APK / APK bundle", false);
        chooseButton.setOnClickListener(v -> chooseInput());
        sourceBody.addView(chooseButton, matchWrap());
        installedButton = button("Use installed Instagram", false);
        installedButton.setOnClickListener(v -> stageInstalledInstagram());
        sourceBody.addView(installedButton, marginTop(8));
        details = text("Supports .apk, .apkm, .apks and .xapk", 13, R.color.ie_on_surface_variant);
        details.setPadding(0, dp(10), 0, 0);
        sourceBody.addView(details);
        page.addView(source, matchWrap());

        GlassCardView warning = card();
        LinearLayout warningBody = column(warning, pad);
        TextView warningTitle = text("Before you continue", 16, R.color.ie_warn);
        warningTitle.setTypeface(null, android.graphics.Typeface.BOLD);
        warningBody.addView(warningTitle);
        TextView warningCopy = text("LSPatch re-signs Instagram. The patched build cannot update over the official app signature. Installing it may require uninstalling the official Instagram first, which can remove local app data. Eclipse 2 will not uninstall anything for you.", 13, R.color.ie_on_surface_variant);
        warningCopy.setPadding(0, dp(6), 0, 0);
        warningBody.addView(warningCopy);
        page.addView(warning, marginTop(14));

        GlassCardView progress = card();
        LinearLayout progressBody = column(progress, pad);
        progressBody.addView(text("02  ·  PATCH", 11, R.color.ie_on_surface_variant));
        status = text("Choose a complete Instagram APK or split bundle to begin.", 14, R.color.ie_on_surface);
        status.setPadding(0, dp(8), 0, dp(12));
        progressBody.addView(status);
        progressIndicator = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progressIndicator.setIndeterminate(true);
        progressIndicator.setVisibility(View.GONE);
        progressBody.addView(progressIndicator, matchWrap());
        logToggle = text("Show technical log", 13, R.color.ie_on_surface_variant);
        logToggle.setPadding(0, dp(8), 0, dp(8));
        logToggle.setFocusable(true);
        logToggle.setClickable(true);
        logToggle.setContentDescription("Show or hide technical patch log");
        technicalLog = text("", 12, R.color.ie_on_surface_variant);
        technicalLog.setVisibility(View.GONE);
        technicalLog.setTextIsSelectable(true);
        logToggle.setOnClickListener(v -> {
            boolean show = technicalLog.getVisibility() != View.VISIBLE;
            technicalLog.setVisibility(show ? View.VISIBLE : View.GONE);
            logToggle.setText(show ? "Hide technical log" : "Show technical log");
        });
        progressBody.addView(logToggle);
        progressBody.addView(technicalLog);
        patchButton = button("Patch with Eclipse 2", true);
        patchButton.setEnabled(false);
        patchButton.setOnClickListener(v -> runPatch());
        progressBody.addView(patchButton, matchWrap());
        exportButton = button("Export patched bundle", false);
        exportButton.setEnabled(false);
        exportButton.setOnClickListener(v -> chooseOutput());
        progressBody.addView(exportButton, marginTop(10));
        installButton = button("Install patched Instagram", true);
        installButton.setEnabled(false);
        installButton.setOnClickListener(v -> installPatchedApps());
        progressBody.addView(installButton, marginTop(10));
        page.addView(progress, marginTop(14));
    }

    private void stageInstalledInstagram() {
        inputSet = null;
        outputs = null;
        setBusy(true);
        status.setText("Reading installed Instagram APKs…");
        executor.execute(() -> {
            try {
                ApplicationInfo app = getPackageManager().getApplicationInfo(
                        PatchInputBundle.TARGET_PACKAGE, 0);
                List<File> sources = new ArrayList<>();
                sources.add(new File(app.sourceDir));
                if (app.splitSourceDirs != null) {
                    for (String split : app.splitSourceDirs) sources.add(new File(split));
                }
                File workspace = workspace("input");
                PatchInputBundle.PatchInputSet staged = PatchInputBundle.stageInstalled(sources, workspace);
                PatchApkInspector.Inspection inspection = PatchApkInspector.inspect(this, staged);
                postUi(() -> {
                    inputSet = staged;
                    outputs = null;
                    details.setText("Installed Instagram  ·  " + inspection.getApkCount()
                            + " APK(s)  ·  version " + safe(inspection.getVersionName())
                            + splitValidationNote(inspection));
                    status.setText(inspection.getSplitsNeedingInstallValidation() == 0
                            ? "Installed Instagram checked. Ready to patch."
                            : "Ready to patch; Android must validate the complete split set during installation.");
                    patchButton.setEnabled(true);
                    exportButton.setEnabled(false);
                    installButton.setEnabled(false);
                    setBusy(false);
                });
            } catch (Exception e) {
                postUi(() -> {
                    status.setText("Could not read installed Instagram: " + safe(e.getMessage()));
                    setBusy(false);
                });
            }
        });
    }

    private void chooseInput() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"application/vnd.android.package-archive", "application/zip", "application/octet-stream"});
        startActivityForResult(intent, REQUEST_INPUT);
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (requestCode == REQUEST_INPUT) stageInput(uri);
        else if (requestCode == REQUEST_OUTPUT) exportBundle(uri);
    }

    private void stageInput(Uri uri) {
        inputSet = null;
        outputs = null;
        setBusy(true);
        status.setText("Copying and validating selected APKs…");
        executor.execute(() -> {
            String name = displayName(uri);
            File source = new File(getCacheDir(), "patch-source-" + System.nanoTime() + suffix(name));
            try {
                copyDocumentBounded(uri, source);
                File workspace = workspace("input");
                PatchInputBundle.PatchInputSet staged = PatchInputBundle.extract(source, name, workspace);
                PatchApkInspector.Inspection inspection = PatchApkInspector.inspect(this, staged);
                postUi(() -> {
                    inputSet = staged;
                    outputs = null;
                    details.setText(name + "  ·  " + inspection.getApkCount() + " APK(s)  ·  Instagram " + safe(inspection.getVersionName()));
                    if (inspection.getSplitsNeedingInstallValidation() > 0) {
                        details.append(splitValidationNote(inspection));
                        status.setText("Ready to patch; Android must validate the complete split set during installation.");
                    } else {
                        status.setText("Instagram package, version and available signer metadata checked. Ready to patch.");
                    }
                    patchButton.setEnabled(true);
                    exportButton.setEnabled(false);
                    installButton.setEnabled(false);
                    setBusy(false);
                });
            } catch (Exception e) {
                postUi(() -> {
                    status.setText("Could not use this file: " + safe(e.getMessage()));
                    setBusy(false);
                });
            } finally {
                // The source archive is temporary; extracted APKs live in patch-input.
                //noinspection ResultOfMethodCallIgnored
                source.delete();
            }
        });
    }

    private void runPatch() {
        if (inputSet == null) return;
        // The previous outputs are removed below. Drop their references before doing so, so a
        // failed retry can never leave stale export/install actions enabled.
        outputs = null;
        exportButton.setEnabled(false);
        installButton.setEnabled(false);
        setBusy(true);
        patchButton.setText("Patching…");
        status.setText("Patching Instagram… Expand the technical log for engine output.");
        recentLogs.clear();
        technicalLog.setText("");
        PatchInputBundle.PatchInputSet selectedInput = inputSet;
        executor.execute(() -> {
            try {
                File outputDir = workspace("output");
                clearDirectory(outputDir);
                List<File> patched = LspatchEngine.patch(this, selectedInput, outputDir,
                        line -> postUi(() -> appendEngineLog(line)));
                postUi(() -> {
                    outputs = patched;
                    status.setText("Patch complete. " + patched.size()
                            + " APK file(s) are ready to export; Android validates the complete set when installation is attempted.");
                    exportButton.setText(patched.size() == 1 ? "Export patched APK" : "Export patched bundle");
                    exportButton.setEnabled(true);
                    installButton.setEnabled(true);
                    patchButton.setText("Patch again");
                    setBusy(false);
                });
            } catch (Exception e) {
                // Cleanup partial artifacts too; a later UI refresh must not discover them as
                // a successful result. LSPatch's force-overwrite option remains disabled.
                try { clearDirectory(workspace("output")); }
                catch (Exception cleanupError) {
                    android.util.Log.w("Eclipse2Patcher", "Could not remove partial patch output", cleanupError);
                }
                postUi(() -> {
                    outputs = null;
                    exportButton.setEnabled(false);
                    installButton.setEnabled(false);
                    status.setText("Patching failed: " + PatchFailureDetails.summarize(e));
                    patchButton.setText("Retry patch");
                    setBusy(false);
                });
            }
        });
    }

    private void installPatchedApps() {
        if (outputs == null || outputs.isEmpty()) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                && !getPackageManager().canRequestPackageInstalls()) {
            status.setText("Allow Eclipse 2 to install unknown apps, then tap Install again.");
            Intent settings = new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + getPackageName()));
            startActivity(settings);
            return;
        }
        setBusy(true);
        status.setText("Preparing Android package installer…");
        List<File> filesToInstall = new ArrayList<>(outputs);
        List<File> stagedInputs = new ArrayList<>(inputSet.getApkFiles());
        executor.execute(() -> {
            PackageInstaller installer = getPackageManager().getPackageInstaller();
            int sessionId = -1;
            try {
                if (filesToInstall.size() != stagedInputs.size() || stagedInputs.isEmpty()) {
                    throw new java.io.IOException("The patched APK set no longer matches its staged inputs.");
                }
                PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(
                        PackageInstaller.SessionParams.MODE_FULL_INSTALL);
                params.setAppPackageName(PatchInputBundle.TARGET_PACKAGE);
                sessionId = installer.createSession(params);
                try (PackageInstaller.Session session = installer.openSession(sessionId)) {
                    byte[] buffer = new byte[64 * 1024];
                    for (int index = 0; index < filesToInstall.size(); index++) {
                        File apk = filesToInstall.get(index);
                        String installerName = stagedInputs.get(index).getName();
                        // Use the staged source name as a stable, unique session entry name.
                        // PackageInstaller reads split identity from each APK's manifest; the
                        // session entry name itself is not the source of split metadata.
                        if (index == 0 ? !"base.apk".equals(installerName)
                                : !installerName.startsWith("split_")) {
                            throw new java.io.IOException("The staged APK set has invalid base/split filenames.");
                        }
                        try (InputStream input = new FileInputStream(apk);
                             OutputStream output = session.openWrite(installerName, 0, apk.length())) {
                            int read;
                            while ((read = input.read(buffer)) != -1) output.write(buffer, 0, read);
                            session.fsync(output);
                        }
                    }
                    Intent callback = new Intent(this, PatcherActivity.class)
                            .setAction(ACTION_INSTALL_STATUS)
                            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                    int flags = PendingIntent.FLAG_UPDATE_CURRENT;
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) flags |= PendingIntent.FLAG_MUTABLE;
                    PendingIntent pending = PendingIntent.getActivity(this, sessionId, callback, flags);
                    session.commit(pending.getIntentSender());
                }
                postUi(() -> {
                    status.setText("Android installer started. Confirm the prompt to continue.");
                    setBusy(false);
                });
            } catch (Exception e) {
                if (sessionId >= 0) {
                    try { installer.abandonSession(sessionId); } catch (Exception ignored) {}
                }
                String message = safe(e.getMessage());
                postUi(() -> {
                    status.setText("Could not start installation: " + message);
                    setBusy(false);
                });
            }
        });
    }

    private void chooseOutput() {
        if (outputs == null || outputs.isEmpty()) return;
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        boolean singleApk = outputs.size() == 1;
        intent.setType(singleApk ? "application/vnd.android.package-archive" : "application/zip");
        intent.putExtra(Intent.EXTRA_TITLE, singleApk
                ? "Eclipse2-Instagram-patched.apk" : "Eclipse2-Instagram-patched.zip");
        startActivityForResult(intent, REQUEST_OUTPUT);
    }

    private void exportBundle(Uri uri) {
        List<File> result = outputs;
        if (result == null || result.isEmpty()) return;
        setBusy(true);
        status.setText("Exporting patched APK bundle…");
        executor.execute(() -> {
            try {
                OutputStream opened = getContentResolver().openOutputStream(uri);
                if (opened == null) throw new java.io.IOException("Could not create the export file.");
                try (OutputStream raw = opened) {
                    byte[] buffer = new byte[64 * 1024];
                    if (result.size() == 1) {
                        try (InputStream in = new FileInputStream(result.get(0))) {
                            int read;
                            while ((read = in.read(buffer)) != -1) raw.write(buffer, 0, read);
                        }
                    } else {
                        try (ZipOutputStream zip = new ZipOutputStream(raw)) {
                            for (File file : result) {
                                zip.putNextEntry(new ZipEntry(file.getName()));
                                try (InputStream in = new FileInputStream(file)) {
                                    int read;
                                    while ((read = in.read(buffer)) != -1) zip.write(buffer, 0, read);
                                }
                                zip.closeEntry();
                            }
                            zip.finish();
                        }
                    }
                }
                postUi(() -> {
                    status.setText(result.size() == 1
                            ? "APK export complete. Open it to install, subject to Android’s signature and installer checks."
                            : "Bundle export complete. Install the APK set with a compatible split-APK installer.");
                    setBusy(false);
                });
            } catch (Exception e) {
                boolean partialRemoved = deletePartialExport(uri);
                String partialNotice = partialRemoved
                        ? " The incomplete export was removed."
                        : " The incomplete file may remain; delete it before using it.";
                postUi(() -> {
                    status.setText("Export failed: " + safe(e.getMessage()) + partialNotice);
                    setBusy(false);
                });
            }
        });
    }

    private boolean deletePartialExport(Uri uri) {
        try {
            return android.provider.DocumentsContract.deleteDocument(getContentResolver(), uri);
        } catch (Exception e) {
            android.util.Log.w("Eclipse2Patcher", "Could not remove incomplete export", e);
            return false;
        }
    }

    private static final long MAX_SOURCE_BYTES = 1_600L * 1024L * 1024L;

    private void copyDocumentBounded(Uri uri, File destination) throws java.io.IOException {
        try (InputStream input = getContentResolver().openInputStream(uri);
             OutputStream output = new FileOutputStream(destination)) {
            if (input == null) throw new java.io.IOException("Could not open the selected file.");
            byte[] buffer = new byte[64 * 1024];
            long copied = 0L;
            int read;
            while ((read = input.read(buffer)) != -1) {
                copied += read;
                if (copied > MAX_SOURCE_BYTES) {
                    throw new java.io.IOException("The selected archive exceeds the 1.6 GB staging limit.");
                }
                output.write(buffer, 0, read);
            }
            if (copied == 0L) throw new java.io.IOException("The selected file is empty.");
        } catch (java.io.IOException e) {
            //noinspection ResultOfMethodCallIgnored
            destination.delete();
            throw e;
        }
    }

    private static void clearDirectory(File directory) throws java.io.IOException {
        if (!directory.exists() && !directory.mkdirs()) {
            throw new java.io.IOException("Could not prepare the patch output folder.");
        }
        File[] children = directory.listFiles();
        if (children == null) throw new java.io.IOException("Could not inspect the previous patch output.");
        for (File child : children) {
            if (child.isDirectory()) clearDirectory(child);
            if (!child.delete()) throw new java.io.IOException("Could not clear a previous patch output.");
        }
    }

    private File workspace(String name) {
        return new File(new File(new File(getCacheDir(), "patcher"), workspaceId), name);
    }

    private String displayName(Uri uri) {
        try (Cursor c = getContentResolver().query(uri, null, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                int index = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (index >= 0) return c.getString(index);
            }
        } catch (Exception ignored) {}
        String tail = uri.getLastPathSegment();
        return tail == null ? "instagram.apk" : tail;
    }

    private static String suffix(String name) {
        int dot = name.lastIndexOf('.');
        return dot < 0 ? ".bin" : name.substring(dot);
    }
    private static String safe(String value) { return value == null || value.trim().isEmpty() ? "Unknown error" : value; }

    private void setBusy(boolean busy) {
        progressIndicator.setVisibility(busy ? View.VISIBLE : View.GONE);
        chooseButton.setEnabled(!busy);
        installedButton.setEnabled(!busy);
        patchButton.setEnabled(!busy && inputSet != null);
        exportButton.setEnabled(!busy && outputs != null && !outputs.isEmpty());
        installButton.setEnabled(!busy && outputs != null && !outputs.isEmpty());
    }

    private void postUi(Runnable action) {
        if (isFinishing() || isDestroyed()) return;
        runOnUiThread(() -> {
            if (!isFinishing() && !isDestroyed()) action.run();
        });
    }

    private void appendEngineLog(String line) {
        recentLogs.addLast(line);
        while (recentLogs.size() > 100) recentLogs.removeFirst();
        StringBuilder text = new StringBuilder();
        for (String entry : recentLogs) text.append(entry).append('\n');
        technicalLog.setText(text.toString());
    }

    private static String splitValidationNote(PatchApkInspector.Inspection inspection) {
        int count = inspection.getSplitsNeedingInstallValidation();
        return count == 0 ? "" : "  ·  " + count + " split(s) need install-time validation";
    }

    private GlassCardView card() {
        GlassCardView card = new GlassCardView(this);
        card.setRadius(dp(18));
        card.setCardBackgroundColor(getColor(R.color.ie_glass_fill));
        card.setStrokeColor(getColor(R.color.ie_glass_outline));
        card.setStrokeWidth(dp(1));
        card.setCardElevation(0);
        return card;
    }
    private LinearLayout column(GlassCardView card, int padding) {
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(padding, padding, padding, padding);
        card.addView(body);
        return body;
    }
    private TextView text(String value, int size, int color) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(getColor(color));
        return view;
    }
    private MaterialButton button(String label, boolean primary) {
        MaterialButton button = new MaterialButton(this);
        button.setText(label);
        button.setTextSize(14);
        button.setCornerRadius(dp(14));
        button.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                getColor(primary ? R.color.ie_primary : R.color.ie_glass_fill_raised)));
        button.setTextColor(getColor(primary ? android.R.color.white : R.color.ie_on_surface));
        return button;
    }
    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(-1, -2);
    }
    private LinearLayout.LayoutParams marginTop(int top) {
        LinearLayout.LayoutParams lp = matchWrap();
        lp.topMargin = dp(top);
        return lp;
    }
    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }

    @Override protected void onDestroy() {
        super.onDestroy();
        executor.shutdownNow();
    }
}
