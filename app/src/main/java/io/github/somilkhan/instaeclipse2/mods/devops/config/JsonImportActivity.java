package io.github.somilkhan.instaeclipse2.mods.devops.config;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import io.github.somilkhan.instaeclipse2.R;
import io.github.somilkhan.instaeclipse2.utils.ipc.BrokerPayload;
import io.github.somilkhan.instaeclipse2.utils.ipc.CompanionBridge;
import io.github.somilkhan.instaeclipse2.utils.toast.IeToast;

public class JsonImportActivity extends Activity {

    private boolean processing;
    private static final int PICK_JSON_FILE = 1234;
    static final String ACTION_IMPORT_CONFIG = "io.github.somilkhan.instaeclipse2.ACTION_IMPORT_CONFIG";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // Recreated while the picker is open: its result is delivered to this instance; a second
        // chooser on top would make the user pick twice.
        if (savedInstanceState != null) {
            // If the result was already delivered, the original worker owns the import.
            if (savedInstanceState.getBoolean("processing")) finish();
            return;
        }
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.setType("application/json");
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        startActivityForResult(Intent.createChooser(intent, getString(R.string.json_select_config)), PICK_JSON_FILE);
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        state.putBoolean("processing", processing);
        super.onSaveInstanceState(state);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode != PICK_JSON_FILE || resultCode != RESULT_OK || data == null || data.getData() == null) {
            showAndFinish(getString(R.string.json_cancelled));
            return;
        }
        String target = getIntent().getStringExtra("target_package");
        String requested = getIntent().getStringExtra("broadcast_action");
        String action = requested == null || requested.isEmpty() ? ACTION_IMPORT_CONFIG : requested;
        boolean overrides = ACTION_IMPORT_CONFIG.equals(action);
        if (target == null || target.isEmpty() || !CompanionBridge.isTrustedHost(this, target)
                || !(overrides || "io.github.somilkhan.instaeclipse2.ACTION_RESTORE_SETTINGS".equals(action))) {
            showAndFinish(getString(R.string.json_target_not_specified));
            return;
        }

        processing = true;
        Uri source = data.getData();
        new Thread(() -> {
            String json;
            try (InputStream input = getContentResolver().openInputStream(source)) {
                json = overrides ? BrokerPayload.readOverrides(input) : BrokerPayload.readConfig(input);
            } catch (BrokerPayload.ConfigTooLargeException e) {
                showAndFinish(getString(R.string.json_read_failed, e.getMessage()));
                return;
            } catch (IllegalArgumentException | java.nio.charset.CharacterCodingException e) {
                showAndFinish(getString(R.string.json_not_valid));
                return;
            } catch (Exception e) {
                showAndFinish(getString(R.string.json_read_failed, "Cannot open or read configuration"));
                return;
            }

            Intent broadcast = new Intent(action).setPackage(target);
            try {
                if (json.length() <= BrokerPayload.MAX_CONFIG_CHARS) {
                    sendBroadcast(broadcast.putExtra("json_content", json));
                } else {
                    sendFile(broadcast, json);
                }
                showAndFinish(getString(R.string.json_sent));
            } catch (Exception e) {
                showAndFinish(getString(R.string.json_read_failed, "Cannot transfer configuration"));
            }
        }, "EclipseConfigImport").start();
    }

    private void showAndFinish(String message) {
        runOnUiThread(() -> {
            IeToast.makeText(getApplicationContext(), message, Toast.LENGTH_LONG).show();
            finish();
        });
    }

    private void sendFile(Intent intent, String json) throws IOException {
        Context app = getApplicationContext();
        File dir = new File(app.getCacheDir(), "override-imports");
        if (!dir.mkdirs() && !dir.isDirectory()) throw new IOException("No import directory");
        // Recover temporary files left by a process death.
        File[] stale = dir.listFiles();
        if (stale != null) for (File old : stale) {
            if (old.lastModified() < System.currentTimeMillis() - 3_600_000L) old.delete();
        }
        File file = File.createTempFile("config-", ".json", dir);
        try {
            try (FileOutputStream out = new FileOutputStream(file)) {
                out.write(json.getBytes(StandardCharsets.UTF_8));
            }
            Uri uri = FileProvider.getUriForFile(app, app.getPackageName() + ".overrides", file);
            intent.putExtra("override_uri", uri.toString());
            app.grantUriPermission(intent.getPackage(), uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            // The ordered result runs after goAsync().finish(), even if no receiver is listening.
            BroadcastReceiver cleanup = new BroadcastReceiver() {
                @Override public void onReceive(Context context, Intent result) {
                    file.delete();
                    app.revokeUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                }
            };
            try {
                app.sendOrderedBroadcast(intent, null, cleanup, null, RESULT_OK, null, null);
            } catch (RuntimeException failed) {
                cleanup.onReceive(app, intent);
                throw failed;
            }
        } catch (IOException | RuntimeException failed) {
            file.delete();
            throw failed;
        }
    }
}
