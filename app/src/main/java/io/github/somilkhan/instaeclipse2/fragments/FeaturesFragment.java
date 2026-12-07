package io.github.somilkhan.instaeclipse2.fragments;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.transition.AutoTransition;
import android.transition.TransitionManager;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.shape.ShapeAppearanceModel;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Scanner;
import java.util.Set;

import io.github.somilkhan.instaeclipse2.R;
import io.github.somilkhan.instaeclipse2.utils.core.ExportBrand;
import io.github.somilkhan.instaeclipse2.mods.location.LocationPickerActivity;
import io.github.somilkhan.instaeclipse2.ui.theme.ThemeCustomizerActivity;

public class FeaturesFragment extends Fragment {

    private SharedPreferences localCache;
    private View fragmentView;
    private RecyclerView recyclerFeatures;
    private FeatureAdapter adapter;
    private TextView tvHeaderTitle;
    private ImageButton btnBack;
    private ExtendedFloatingActionButton fabSave;
    private TextInputLayout tilSearch;
    /** Main menu as two-per-row tiles (UI-only pref shared in name with the in-Instagram menu). */
    private boolean gridView;
    private ImageButton btnViewList, btnViewGrid;
    private TextInputEditText etSearch;
    /** True while the search text is being changed programmatically (skip re-filtering). */
    private boolean suppressSearchWatcher = false;
    private ActivityResultLauncher<Uri> dirPickerLauncher;
    private ActivityResultLauncher<Uri> crashDirPickerLauncher;
    private ActivityResultLauncher<String[]> restoreFileLauncher;
    private ActivityResultLauncher<String> notifPermLauncher;
    private String pendingNotificationFeatureKey;
    private ActivityResultLauncher<Intent> locationPickerLauncher;
    private ActivityResultLauncher<Intent> themeCustomizerLauncher;

    private String currentMenu = "main";
    /** Adapter view type of a Grid-view tile (main menu, grid on). */
    private static final int VIEW_TILE = 4;

    // STAGING SYSTEM: Holds changes before applying
    private final Map<String, Boolean> stagedChanges = new HashMap<>();

    /** Nonce of the last ACTION_REQUEST_PREFS; replies without it are ignored (IpcSecurity). */
    private String prefsNonce;
    private io.github.somilkhan.instaeclipse2.utils.ipc.ModuleReplies.Pending prefsReply, configReply;
    private io.github.somilkhan.instaeclipse2.utils.ipc.ModuleReplies.Pending diagnosticReply;
    private String diagnosticNonce;

    private final BroadcastReceiver prefsReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if ("io.github.somilkhan.instaeclipse2.ACTION_SEND_PREFS".equals(intent.getAction())
                    && io.github.somilkhan.instaeclipse2.utils.core.IpcSecurity.nonceMatches(prefsNonce, intent)) {
                Bundle bundle = intent.getExtras();
                if (bundle != null) {
                    // If we just set the path locally (via dirPickerLauncher), the incoming
                    // reply from Instagram may still carry the old value — skip overwriting.
                    boolean suppressPath = localCache.getBoolean("pathJustSetLocally", false);
                    SharedPreferences.Editor editor = localCache.edit();
                    if (suppressPath) editor.remove("pathJustSetLocally");
                    // Older builds stored the reply's nonce extra as if it were a setting.
                    editor.remove(io.github.somilkhan.instaeclipse2.utils.core.IpcSecurity.EXTRA_NONCE);
                    // Instagram's values, minus the ones this app changed more recently (pending
                    // in Instagram) — see PrefsMerge. Also drops the nonce and stamp extras.
                    Map<String, Object> incoming = new HashMap<>();
                    for (String key : bundle.keySet()) incoming.put(key, bundle.get(key));
                    Map<String, Object> changes =
                            io.github.somilkhan.instaeclipse2.utils.core.PrefsMerge.select(incoming, localCache.getAll());
                    for (Map.Entry<String, Object> change : changes.entrySet()) {
                        String key = change.getKey();
                        Object value = change.getValue();
                        if (value instanceof Boolean) {
                            editor.putBoolean(key, (Boolean) value);
                        } else if (value instanceof String) {
                            if (suppressPath && ("downloaderCustomPath".equals(key) || "downloaderCustomUri".equals(key))) {
                                continue;
                            }
                            editor.putString(key, (String) value);
                        } else if (value instanceof Integer) {
                            editor.putInt(key, (Integer) value);
                        }
                    }
                    editor.apply();
                    // Rebuild downloader/reels menus so the current value reflects immediately
                    if ("downloader".equals(currentMenu)) {
                        loadDownloaderMenu();
                    } else if ("reels".equals(currentMenu)) {
                        loadReelsMenu();
                    } else {
                        // Also recomputes the main-menu "N on" counts
                        refreshVisibleMenu();
                    }
                }
            }
        }
    };

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        restoreFileLauncher = registerForActivityResult(new ActivityResultContracts.OpenDocument(), uri -> {
            if (uri == null) return;
            // Bounded read (BrokerPayload.readConfig caps the size) instead of slurping an arbitrary
            // picked file into memory; only known, correctly typed settings are applied.
            try (InputStream is = requireContext().getContentResolver().openInputStream(uri)) {
                String json = io.github.somilkhan.instaeclipse2.utils.ipc.BrokerPayload.readConfig(is);
                Map<String, Object> parsed = io.github.somilkhan.instaeclipse2.utils.backup.SettingsRestore.parse(json);
                Map<String, Object> local = io.github.somilkhan.instaeclipse2.utils.backup.SettingsRestore.parseCompanionLocal(json);
                if (parsed.isEmpty() && local.isEmpty()) throw new IllegalArgumentException(getString(R.string.json_not_valid));
                // Extreme Mode locks the distraction switches until reinstall (or the Focus Lock
                // ends): an older backup must not switch them back on.
                boolean locked = io.github.somilkhan.instaeclipse2.utils.backup.SettingsRestore.isLocked(
                        localCache.getBoolean("isExtremeMode", false),
                        localCache.getString("focusLockUntil", ""), System.currentTimeMillis());
                Map<String, Object> restored = io.github.somilkhan.instaeclipse2.utils.backup.SettingsRestore.filterLocked(parsed, locked);
                SharedPreferences.Editor editor = localCache.edit();
                // Companion-only prefs (crash reports, pinned shortcuts): stored here, never broadcast.
                for (Map.Entry<String, Object> entry : local.entrySet()) {
                    if (entry.getValue() instanceof Boolean) editor.putBoolean(entry.getKey(), (Boolean) entry.getValue());
                    else editor.putString(entry.getKey(), (String) entry.getValue());
                }
                for (Map.Entry<String, Object> entry : restored.entrySet()) {
                    String key = entry.getKey();
                    Object val = entry.getValue();
                    Intent intent = new Intent(io.github.somilkhan.instaeclipse2.utils.backup.SettingsRestore.actionFor(val));
                    intent.putExtra("key", key);
                    if (val instanceof Boolean) {
                        editor.putBoolean(key, (Boolean) val);
                        intent.putExtra("value", (boolean) (Boolean) val);
                    } else if (val instanceof Integer) {
                        editor.putInt(key, (Integer) val);
                        intent.putExtra("value", (int) (Integer) val);
                    } else {
                        editor.putString(key, (String) val);
                        intent.putExtra("value", (String) val);
                    }
                    io.github.somilkhan.instaeclipse2.utils.core.CommonUtils.broadcastToInstagram(requireContext(), intent);
                }
                editor.apply();
                refreshVisibleMenu();
                io.github.somilkhan.instaeclipse2.utils.toast.IeToast.makeText(requireContext(), getString(R.string.ig_toast_settings_restored), Toast.LENGTH_SHORT).show();
            } catch (Exception e) {
                io.github.somilkhan.instaeclipse2.utils.toast.IeToast.makeText(requireContext(), e.getMessage(), Toast.LENGTH_SHORT).show();
            }
        });

        notifPermLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestPermission(), granted -> {
                    String key = pendingNotificationFeatureKey;
                    pendingNotificationFeatureKey = null;
                    if (key == null || !isAdded()) return;
                    if (granted) stageChange(key, true);
                    else io.github.somilkhan.instaeclipse2.utils.toast.IeToast.makeText(
                            requireContext(), R.string.feat_download_notifications_denied, Toast.LENGTH_SHORT).show();
                    refreshVisibleMenu();
                });

        locationPickerLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(), result -> {
                    if (result == null || result.getData() == null) return;
                    Intent data = result.getData();
                    double lat = data.getDoubleExtra(LocationPickerActivity.RESULT_LAT, 0.0);
                    double lng = data.getDoubleExtra(LocationPickerActivity.RESULT_LNG, 0.0);
                    SharedPreferences.Editor ed = localCache.edit();
                    ed.putString("spoofLat", String.valueOf(lat));
                    ed.putString("spoofLng", String.valueOf(lng));
                    ed.commit();
                    makeLocalCacheWorldReadable();

                    Intent b1 = new Intent("io.github.somilkhan.instaeclipse2.ACTION_UPDATE_PREF_STRING");
                    b1.putExtra("key", "spoofLat");
                    b1.putExtra("value", String.valueOf(lat));
                    io.github.somilkhan.instaeclipse2.utils.core.CommonUtils.broadcastToInstagram(requireContext(), b1);

                    Intent b2 = new Intent("io.github.somilkhan.instaeclipse2.ACTION_UPDATE_PREF_STRING");
                    b2.putExtra("key", "spoofLng");
                    b2.putExtra("value", String.valueOf(lng));
                    io.github.somilkhan.instaeclipse2.utils.core.CommonUtils.broadcastToInstagram(requireContext(), b2);

                    if ("location".equals(currentMenu)) loadLocationMenu();
                });

        themeCustomizerLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(), result -> {
                    if ("theme".equals(currentMenu)) loadThemeMenu();
                });

        // Crash-report folder: only the companion writes there (CrashReportProvider), so it is
        // not pushed to Instagram.
        crashDirPickerLauncher = registerForActivityResult(new ActivityResultContracts.OpenDocumentTree(), uri -> {
            if (uri == null) return;
            android.content.ContentResolver cr = requireContext().getContentResolver();
            if (!io.github.somilkhan.instaeclipse2.utils.download.SafGrants.take(cr, uri)) {
                io.github.somilkhan.instaeclipse2.utils.toast.IeToast.makeText(requireContext(), getString(R.string.ie_crash_folder_failed), Toast.LENGTH_SHORT).show();
                return;
            }
            io.github.somilkhan.instaeclipse2.utils.download.SafGrants.releaseReplaced(cr,
                    localCache.getString(io.github.somilkhan.instaeclipse2.utils.crash.CrashReportProvider.PREF_URI, ""),
                    uri.toString(), localCache.getString("downloaderCustomUri", ""));
            String path = uri.getPath();
            path = path != null
                    ? path.replace("/tree/primary:", "/storage/emulated/0/").replace("/document/primary:", "/storage/emulated/0/")
                    : uri.toString();
            localCache.edit()
                    .putString(io.github.somilkhan.instaeclipse2.utils.crash.CrashReportProvider.PREF_URI, uri.toString())
                    .putString(io.github.somilkhan.instaeclipse2.utils.crash.CrashReportProvider.PREF_PATH, path)
                    .commit();
            io.github.somilkhan.instaeclipse2.utils.toast.IeToast.makeText(requireContext(), getString(R.string.ie_crash_folder_updated), Toast.LENGTH_SHORT).show();
            if ("app".equals(currentMenu)) loadAppMenu();
        });

        dirPickerLauncher = registerForActivityResult(new ActivityResultContracts.OpenDocumentTree(), uri -> {
            if (uri != null) {
                android.content.ContentResolver cr = requireContext().getContentResolver();
                if (!io.github.somilkhan.instaeclipse2.utils.download.SafGrants.take(cr, uri)) {
                    // Some providers return a tree without a persistable grant; it would be lost
                    // on the next reboot, so don't save it (this used to crash the companion).
                    io.github.somilkhan.instaeclipse2.utils.toast.IeToast.makeText(requireContext(), getString(R.string.ie_crash_folder_failed), Toast.LENGTH_SHORT).show();
                    return;
                }
                io.github.somilkhan.instaeclipse2.utils.download.SafGrants.releaseReplaced(cr,
                        localCache.getString("downloaderCustomUri", ""), uri.toString(),
                        localCache.getString(io.github.somilkhan.instaeclipse2.utils.crash.CrashReportProvider.PREF_URI, ""));

                String uriString = uri.toString();
                String path = uri.getPath();

                if (path != null) {
                    path = path.replace("/tree/primary:", "/storage/emulated/0/");
                    path = path.replace("/document/primary:", "/storage/emulated/0/");
                } else {
                    path = uriString;
                }

                // Set flag + save new path atomically so the incoming ACTION_SEND_PREFS
                // reply (triggered by onResume's ACTION_REQUEST_PREFS) doesn't overwrite us.
                // commit() (not apply()) ensures the XML is flushed to disk before we make it
                // world-readable so the module's XSharedPreferences can pick it up on cold start.
                SharedPreferences.Editor editor = localCache.edit();
                editor.putBoolean("pathJustSetLocally", true);
                editor.putString("downloaderCustomUri", uriString);
                editor.putString("downloaderCustomPath", path);
                editor.commit();
                makeLocalCacheWorldReadable();

                Intent intentUri = new Intent("io.github.somilkhan.instaeclipse2.ACTION_UPDATE_PREF_STRING");
                intentUri.putExtra("key", "downloaderCustomUri");
                intentUri.putExtra("value", uriString);
                io.github.somilkhan.instaeclipse2.utils.core.CommonUtils.broadcastToInstagram(requireContext(), intentUri);

                Intent intentPath = new Intent("io.github.somilkhan.instaeclipse2.ACTION_UPDATE_PREF_STRING");
                intentPath.putExtra("key", "downloaderCustomPath");
                intentPath.putExtra("value", path);
                io.github.somilkhan.instaeclipse2.utils.core.CommonUtils.broadcastToInstagram(requireContext(), intentPath);

                io.github.somilkhan.instaeclipse2.utils.toast.IeToast.makeText(requireContext(), getString(R.string.ig_toast_download_folder_updated), Toast.LENGTH_SHORT).show();

                if ("downloader".equals(currentMenu)) {
                    loadDownloaderMenu();
                }
            }
        });
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        fragmentView = inflater.inflate(R.layout.fragment_features, container, false);
        localCache = io.github.somilkhan.instaeclipse2.utils.core.CommonUtils.companionCache(requireContext());

        recyclerFeatures = fragmentView.findViewById(R.id.recycler_features);
        gridView = requireContext().getSharedPreferences(
                io.github.somilkhan.instaeclipse2.utils.dialog.DialogUtils.MENU_UI_PREFS, Context.MODE_PRIVATE)
                .getBoolean(io.github.somilkhan.instaeclipse2.utils.dialog.DialogUtils.MENU_GRID, false);
        // Two columns; only Grid-view tiles take one, every other row spans both (same as a list).
        GridLayoutManager grid = new GridLayoutManager(requireContext(), 2);
        grid.setSpanSizeLookup(new GridLayoutManager.SpanSizeLookup() {
            @Override public int getSpanSize(int position) {
                return adapter.getItemViewType(position) == VIEW_TILE ? 1 : 2;
            }
        });
        recyclerFeatures.setLayoutManager(grid);
        // Disable change animations so conditional enabled/alpha updates are instant, not crossfaded
        recyclerFeatures.setItemAnimator(null);
        adapter = new FeatureAdapter();
        recyclerFeatures.setAdapter(adapter);
        installTopEdge();

        tvHeaderTitle = fragmentView.findViewById(R.id.tv_header_title);
        btnBack = fragmentView.findViewById(R.id.btn_back);
        fabSave = fragmentView.findViewById(R.id.fab_save);

        tilSearch = fragmentView.findViewById(R.id.til_search);
        btnViewList = fragmentView.findViewById(R.id.btn_view_list);
        btnViewGrid = fragmentView.findViewById(R.id.btn_view_grid);
        btnViewList.setOnClickListener(v -> setGridView(false));
        btnViewGrid.setOnClickListener(v -> setGridView(true));
        tintViewToggles();
        etSearch = fragmentView.findViewById(R.id.et_search);
        etSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override
            public void afterTextChanged(Editable s) {
                if (suppressSearchWatcher) return;
                runSearch(s.toString());
            }
        });
        etSearch.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                hideKeyboard();
                etSearch.clearFocus();
                return true;
            }
            return false;
        });
        // Dismiss the keyboard once the user starts scrolling through results
        recyclerFeatures.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrollStateChanged(@NonNull RecyclerView rv, int newState) {
                if (newState == RecyclerView.SCROLL_STATE_DRAGGING && etSearch.hasFocus()) {
                    hideKeyboard();
                    etSearch.clearFocus();
                }
            }
        });

        btnBack.setOnClickListener(v -> loadMainMenu());

        requireActivity().getOnBackPressedDispatcher().addCallback(getViewLifecycleOwner(), new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                // Tabs stay STARTED while hidden, so this callback also sees Back on other tabs.
                if (isHidden()) {
                    passThrough();
                } else if (!"main".equals(currentMenu)) {
                    loadMainMenu();
                } else if (isSearching()) {
                    // Back while searching clears the query (the watcher restores the main menu)
                    etSearch.setText("");
                    etSearch.clearFocus();
                    hideKeyboard();
                } else {
                    passThrough();
                }
            }

            /** Lets the activity handle Back, then re-arms: on API 31+ a root activity is only moved
             *  to the back, so leaving this disabled would break Back in sub-menus afterwards. */
            private void passThrough() {
                setEnabled(false);
                requireActivity().getOnBackPressedDispatcher().onBackPressed();
                setEnabled(true);
            }
        });

        fabSave.setOnClickListener(v -> showStagedChangesReview());
        updateStagedUi();

        loadMainMenu();

        return fragmentView;
    }

    // =========================================================
    // MENU DATA MODEL & ADAPTER
    // =========================================================

    public static class FeatureItem {
        public static final int TYPE_HEADER = 0;
        public static final int TYPE_SWITCH = 1;
        public static final int TYPE_CLICKABLE = 2;
        public static final int TYPE_MASTER_SWITCH = 3;
        public static final int TYPE_SPACER = 4;
        public static final int TYPE_EMPTY = 5;

        public int type;
        public String title;
        public String prefKey;
        public Runnable onClick;
        public int textColor;
        public int iconRes;
        public int accentColor;
        public boolean isExtreme;
        public List<String> childKeys;
        /** When this switch is turned ON, also stage this key as true (parent dependency). */
        public String dependsOn;
        /** When this switch is turned OFF, also stage this key as false (child cascade). */
        public String cascadeOffKey;
        /** Switch is only enabled when at least one key in this list is currently true. */
        public List<String> requiresAnyOf;
        /** Switch is locked (disabled) when this key is currently true. */
        public String disabledWhenTrue;

        public int segmentPosition;
        public int segmentSize;

        /** Secondary line under the title (e.g. "3 on" on main-menu category rows). */
        public String subtitle;
        /** Main-menu section description (MenuDescriptions); shown before the subtitle, or alone on a tile. */
        public String description;
        /** Added in this release: the title gets the "New" pill. */
        public boolean isNew;
        /** Subtitle drawn in the accent (primary) colour instead of the muted variant colour. */
        public boolean subtitleActive;
        /** Row navigates into a sub-menu: shows a trailing chevron. */
        public boolean isNav;
        /** Main-menu row: rendered as a standalone rounded card. */
        public boolean isCategory;
        /** Sub-menu this main-menu row opens (used to recompute its count). */
        Category category;
        /**
         * Companion-only switch outside the staged Save flow (e.g. "Use root"): its state comes
         * from {@link #localChecked} and a toggle calls {@link #onLocalToggle} right away.
         */
        java.util.function.BooleanSupplier localChecked;
        java.util.function.Consumer<Boolean> onLocalToggle;
    }

    static class HeaderViewHolder extends RecyclerView.ViewHolder {
        TextView tvHeader;
        HeaderViewHolder(View v) {
            super(v);
            tvHeader = v.findViewById(R.id.tv_header);
        }
    }

    static class ItemViewHolder extends RecyclerView.ViewHolder {
        TextView tvTitle;
        TextView tvSubtitle;
        /** Grid tile only: the count line (null on list rows). */
        TextView tvCount;
        ImageView ivIcon;
        ImageView ivChevron;
        MaterialSwitch swToggle;
        io.github.somilkhan.instaeclipse2.ui.glass.GlassCardView cardView;
        ItemViewHolder(View v) {
            super(v);
            tvTitle = v.findViewById(R.id.tv_title);
            tvSubtitle = v.findViewById(R.id.tv_subtitle);
            tvCount = v.findViewById(R.id.tv_count);
            ivChevron = v.findViewById(R.id.iv_chevron);
            ivIcon = v.findViewById(R.id.iv_icon);
            swToggle = v.findViewById(R.id.sw_toggle);
            cardView = (io.github.somilkhan.instaeclipse2.ui.glass.GlassCardView) v;
        }
    }

    static class EmptyViewHolder extends RecyclerView.ViewHolder {
        final TextView title;
        final TextView body;
        EmptyViewHolder(View view) {
            super(view);
            title = view.findViewById(R.id.empty_title);
            body = view.findViewById(R.id.empty_body);
        }
    }

    private class FeatureAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
        List<FeatureItem> items = new ArrayList<>();

        public void setItems(List<FeatureItem> items) {
            this.items = items;
            notifyDataSetChanged();
        }

        @Override
        public int getItemViewType(int position) {
            int type = items.get(position).type;
            if (type == FeatureItem.TYPE_HEADER) return 0;
            if (type == FeatureItem.TYPE_SPACER)  return 2;
            if (type == FeatureItem.TYPE_EMPTY) return 3;
            if (gridView && items.get(position).isCategory) return VIEW_TILE;
            return 1;
        }

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            if (viewType == 0) {
                View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_feature_header, parent, false);
                return new HeaderViewHolder(v);
            } else if (viewType == 2) {
                // Spacer: a plain transparent view with fixed height
                View v = new View(parent.getContext());
                v.setLayoutParams(new RecyclerView.LayoutParams(
                        RecyclerView.LayoutParams.MATCH_PARENT,
                        (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 12f, parent.getResources().getDisplayMetrics())
                ));
                return new RecyclerView.ViewHolder(v) {};
            } else if (viewType == 3) {
                View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_feature_empty, parent, false);
                return new EmptyViewHolder(v);
            } else {
                View v = LayoutInflater.from(parent.getContext()).inflate(
                        viewType == VIEW_TILE ? R.layout.item_feature_tile : R.layout.item_feature, parent, false);
                return new ItemViewHolder(v);
            }
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
            FeatureItem item = items.get(position);

            if (item.type == FeatureItem.TYPE_SPACER) return;
            if (holder instanceof EmptyViewHolder) {
                EmptyViewHolder empty = (EmptyViewHolder) holder;
                empty.title.setText(item.title);
                empty.body.setText(item.subtitle);
                return;
            }

            if (holder instanceof HeaderViewHolder) {
                ((HeaderViewHolder) holder).tvHeader.setText(item.title);
            } else if (holder instanceof ItemViewHolder) {
                ItemViewHolder itemHolder = (ItemViewHolder) holder;

                itemHolder.tvTitle.setText(item.isNew
                        ? io.github.somilkhan.instaeclipse2.utils.ui.NewBadge.append(item.title, getString(R.string.badge_new),
                                itemHolder.itemView.getResources().getDisplayMetrics().density)
                        : item.title);
                bindIcon(itemHolder.ivIcon, item.iconRes, item.accentColor);

                // Glass grouped rows: master switches stand out with accent bold text.
                boolean isMaster = item.type == FeatureItem.TYPE_MASTER_SWITCH;
                itemHolder.cardView.setCardBackgroundColor(ContextCompat.getColor(
                        itemHolder.itemView.getContext(), R.color.ie_glass_fill));
                if (isMaster) {
                    itemHolder.tvTitle.setTextColor(MaterialColors.getColor(itemHolder.itemView, com.google.android.material.R.attr.colorOnSurface));
                    itemHolder.tvTitle.setTypeface(io.github.somilkhan.instaeclipse2.ui.glass.Fonts.inter(itemHolder.itemView.getContext(), 600));
                } else {
                    int defaultTextColor = MaterialColors.getColor(itemHolder.itemView, com.google.android.material.R.attr.colorOnSurface);
                    itemHolder.tvTitle.setTextColor(item.textColor != 0 ? item.textColor : defaultTextColor);
                    itemHolder.tvTitle.setTypeface(io.github.somilkhan.instaeclipse2.ui.glass.Fonts.inter(itemHolder.itemView.getContext(),
                            itemHolder.tvCount != null ? 600 : 400)); // tile titles are bold, as in Instagram's Grid view
                }

                // Subtitle (category counts) + trailing chevron for rows that open a sub-menu
                String rowSubtitle = item.subtitle;
                if (itemHolder.tvCount != null) {
                    // Grid tile: description (or a tool row's own line) above, the count below.
                    String desc = item.description != null ? item.description : item.category == null ? item.subtitle : null;
                    String count = item.category != null ? item.subtitle : null;
                    itemHolder.tvCount.setVisibility(count != null ? View.VISIBLE : View.GONE);
                    itemHolder.tvCount.setText(count);
                    itemHolder.tvCount.setTextColor(MaterialColors.getColor(itemHolder.itemView, item.subtitleActive
                            ? androidx.appcompat.R.attr.colorPrimary
                            : com.google.android.material.R.attr.colorOnSurfaceVariant));
                    rowSubtitle = desc;
                } else if (item.description != null) {
                    rowSubtitle = rowSubtitle == null ? item.description : item.description + " · " + rowSubtitle;
                }
                if (item.prefKey != null && stagedChanges.containsKey(item.prefKey)) {
                    String pending = getString(R.string.feat_status_pending,
                            getString(stagedChanges.get(item.prefKey) ? R.string.feat_status_on : R.string.feat_status_off));
                    rowSubtitle = rowSubtitle == null ? pending : rowSubtitle + " · " + pending;
                }
                if (rowSubtitle != null) {
                    itemHolder.tvSubtitle.setVisibility(View.VISIBLE);
                    itemHolder.tvSubtitle.setText(rowSubtitle);
                    itemHolder.tvSubtitle.setTextColor(MaterialColors.getColor(itemHolder.itemView, item.subtitleActive && itemHolder.tvCount == null
                            ? androidx.appcompat.R.attr.colorPrimary
                            : com.google.android.material.R.attr.colorOnSurfaceVariant));
                } else {
                    itemHolder.tvSubtitle.setVisibility(View.GONE);
                }
                itemHolder.ivChevron.setVisibility(item.isNav ? View.VISIBLE : View.GONE);

                // Inset grouped list: rows of one group share a rounded container with inset
                // separators (aligned with the title when the row has an icon).
                float dp = getResources().getDisplayMetrics().density;
                itemHolder.cardView.setSeparatorInset((item.iconRes != 0 ? 60 : 16) * dp);
                if (itemHolder.tvCount != null) itemHolder.cardView.setSegment(0, 1); // tiles are standalone cards
                else itemHolder.cardView.setSegment(item.segmentPosition, Math.max(1, item.segmentSize));

                // Compute enabled state from conditions
                boolean switchEnabled = true;
                if (item.requiresAnyOf != null) {
                    switchEnabled = false;
                    for (String k : item.requiresAnyOf) {
                        if (getCurrentState(k)) { switchEnabled = true; break; }
                    }
                }
                if (item.disabledWhenTrue != null && getCurrentState(item.disabledWhenTrue)) {
                    switchEnabled = false;
                }
                itemHolder.itemView.setEnabled(switchEnabled);
                itemHolder.swToggle.setEnabled(switchEnabled);
                itemHolder.itemView.setAlpha(switchEnabled ? 1f : 0.4f);

                itemHolder.swToggle.setOnCheckedChangeListener(null);
                itemHolder.itemView.setOnClickListener(null);

                if (item.type == FeatureItem.TYPE_CLICKABLE) {
                    itemHolder.swToggle.setVisibility(View.GONE);
                    itemHolder.itemView.setOnClickListener(v -> {
                        if (item.onClick != null) item.onClick.run();
                    });
                } else {
                    itemHolder.swToggle.setVisibility(View.VISIBLE);
                    itemHolder.itemView.setOnClickListener(v -> itemHolder.swToggle.toggle());

                    if (item.onLocalToggle != null) {
                        itemHolder.swToggle.setChecked(item.localChecked != null && item.localChecked.getAsBoolean());
                        itemHolder.swToggle.setOnCheckedChangeListener((btn, checked) -> item.onLocalToggle.accept(checked));
                        return;
                    }

                    boolean isChecked = false;
                    if (item.type == FeatureItem.TYPE_MASTER_SWITCH) {
                        isChecked = true;
                        for (String key : item.childKeys) {
                            if (!getCurrentState(key)) {
                                isChecked = false;
                                break;
                            }
                        }
                    } else if (item.prefKey != null) {
                        isChecked = getCurrentState(item.prefKey);
                    }
                    itemHolder.swToggle.setChecked(isChecked);
                    String accessibility = getString(R.string.feat_switch_accessibility,
                            item.title, getString(isChecked ? R.string.feat_status_on : R.string.feat_status_off));
                    if (item.prefKey != null && stagedChanges.containsKey(item.prefKey)) {
                        accessibility += getString(R.string.feat_status_pending_short);
                    }
                    itemHolder.swToggle.setContentDescription(accessibility);

                    itemHolder.swToggle.setOnCheckedChangeListener((btn, checked) -> {
                        if (checked && isDownloadFeature(item.prefKey) && needsNotificationPermission()) {
                            requestNotificationPermission(item.prefKey);
                            btn.setChecked(false);
                            return;
                        }
                        if (item.isExtreme && checked) {
                            new MaterialAlertDialogBuilder(itemHolder.itemView.getContext())
                                    .setTitle(getString(R.string.ig_dialog_distraction_extreme_title))
                                    .setMessage(getString(R.string.ig_dialog_distraction_extreme_message))
                                    .setPositiveButton(getString(R.string.ig_dialog_yes), (dialog, which) -> {
                                        stageChange(item.prefKey, true);
                                        stageChange("isDistractionFree", true);
                                        putStringPref("focusLockUntil", ""); // permanent, no end time
                                        updateMasterSwitches();
                                        refreshConditionalItems();
                                    })
                                    .setNegativeButton(getString(R.string.ig_dialog_cancel), (dialog, which) -> {
                                        itemHolder.swToggle.setChecked(false);
                                    })
                                    // Back / tap outside = Cancel, so the switch never shows on while it isn't
                                    .setOnCancelListener(dialog -> itemHolder.swToggle.setChecked(false))
                                    .show();
                            return;
                        }

                        if (item.type == FeatureItem.TYPE_MASTER_SWITCH) {
                            for (String key : item.childKeys) {
                                stageChange(key, checked);
                            }
                            for (int i = 0; i < items.size(); i++) {
                                if (items.get(i).type == FeatureItem.TYPE_SWITCH) {
                                    notifyItemChanged(i);
                                }
                            }
                            refreshConditionalItems();
                        } else if (item.prefKey != null) {
                            stageChange(item.prefKey, checked);
                            // Auto-enable parent dependency (e.g. disableReels when disableReelsExceptDM is on)
                            if (checked && item.dependsOn != null) {
                                stageChange(item.dependsOn, true);
                                refreshRowByKey(item.dependsOn);
                            }
                            // Auto-disable child when parent is turned off (e.g. disableReelsExceptDM when disableReels is off)
                            if (!checked && item.cascadeOffKey != null) {
                                stageChange(item.cascadeOffKey, false);
                                refreshRowByKey(item.cascadeOffKey);
                            }
                            updateMasterSwitches();
                            refreshConditionalItems();
                        }
                    });
                }
            }
        }

        private void refreshRowByKey(String prefKey) {
            for (int i = 0; i < items.size(); i++) {
                if (prefKey.equals(items.get(i).prefKey)) {
                    notifyItemChanged(i);
                    break;
                }
            }
        }

        /** Refreshes any item whose enabled state depends on runtime conditions. */
        void refreshConditionalItems() {
            for (int i = 0; i < items.size(); i++) {
                FeatureItem fi = items.get(i);
                if (fi.requiresAnyOf != null || fi.disabledWhenTrue != null) {
                    notifyItemChanged(i);
                }
            }
        }

        private void updateMasterSwitches() {
            for (int i = 0; i < items.size(); i++) {
                if (items.get(i).type == FeatureItem.TYPE_MASTER_SWITCH) {
                    notifyItemChanged(i);
                }
            }
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        private void bindIcon(ImageView iconView, int iconRes, int accentColor) {
            if (iconRes == 0) {
                iconView.setVisibility(View.GONE);
                return;
            }
            iconView.setVisibility(View.VISIBLE);
            // Settings-style tinted squircle with an accent glyph.
            android.graphics.drawable.Drawable icon = ContextCompat.getDrawable(iconView.getContext(),
                    io.github.somilkhan.instaeclipse2.ui.glass.IconMap.ui(iconRes));
            if (icon != null) {
                icon = icon.mutate();
                icon.setColorFilter(new android.graphics.PorterDuffColorFilter(
                        ContextCompat.getColor(iconView.getContext(), R.color.ie_on_accent_tile),
                        android.graphics.PorterDuff.Mode.SRC_IN));
                iconView.setImageDrawable(icon);
            }
            // One-accent system: every row tile is the same soft accent tint (no per-category rainbow).
            android.graphics.drawable.GradientDrawable chipBg = new android.graphics.drawable.GradientDrawable();
            chipBg.setColor(ContextCompat.getColor(iconView.getContext(), R.color.ie_icon_tile));
            chipBg.setCornerRadius(iconView.getResources().getDisplayMetrics().density * 8);
            iconView.setBackground(chipBg);
        }
    }

    /**
     * iOS 26 scroll-edge: the list runs underneath the title + search bar, which sit on a soft
     * blur/fade that appears once content is scrolled beneath them (no hard cut, no hairline).
     */
    private void installTopEdge() {
        ViewGroup root = (ViewGroup) fragmentView;
        View topBar = fragmentView.findViewById(R.id.top_bar);
        View fab = fragmentView.findViewById(R.id.fab_save);
        final io.github.somilkhan.instaeclipse2.ui.glass.ScrollEdgeEffect edge =
                io.github.somilkhan.instaeclipse2.ui.glass.ScrollEdgeEffect.install(root, recyclerFeatures);
        edge.bindScroller(recyclerFeatures);
        edge.setProgress(0f);
        topBar.bringToFront();
        if (fab != null) fab.bringToFront();
        final int fade = Math.round(20 * getResources().getDisplayMetrics().density);
        final int gap = Math.round(4 * getResources().getDisplayMetrics().density);
        topBar.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            int h = b - t;
            if (h <= 0) return;
            edge.setHeight(h + fade);
            if (recyclerFeatures.getPaddingTop() != h + gap) {
                // Posted: a padding change requested mid-layout would be dropped until the next pass.
                recyclerFeatures.post(() -> {
                    boolean atTop = recyclerFeatures.computeVerticalScrollOffset() == 0;
                    recyclerFeatures.setPadding(recyclerFeatures.getPaddingLeft(), h + gap,
                            recyclerFeatures.getPaddingRight(), recyclerFeatures.getPaddingBottom());
                    if (atTop) recyclerFeatures.scrollToPosition(0);
                });
            }
        });
        recyclerFeatures.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView rv, int dx, int dy) {
                float y = rv.computeVerticalScrollOffset();
                edge.setProgress(Math.max(0f, Math.min(1f, y / (12 * getResources().getDisplayMetrics().density))));
            }
        });
    }

    // =========================================================
    // MENU BUILDING HELPERS
    // =========================================================

    private void showMenu(String title, List<Object> definitions) {
        showMenu(title, definitions, true);
    }

    /** @param animate false for live search updates (no header transition / list slide-in per keystroke). */
    private void showMenu(String title, List<Object> definitions, boolean animate) {
        boolean isMain = title.equals(getString(R.string.features));
        if (animate) {
            ViewGroup topBar = fragmentView.findViewById(R.id.top_bar);
            TransitionManager.beginDelayedTransition(topBar, new AutoTransition().setDuration(200));
        }

        // Remember where the main list was, so Back from a section returns to the same spot.
        if (!isMain && "main".equals(currentMenu) && !isSearching()
                && recyclerFeatures.getLayoutManager() instanceof androidx.recyclerview.widget.LinearLayoutManager lm) {
            int first = lm.findFirstVisibleItemPosition();
            View v = first >= 0 ? lm.findViewByPosition(first) : null;
            if (first >= 0) mainListState = new int[]{first, v == null ? 0 : v.getTop() - recyclerFeatures.getPaddingTop()};
        }

        tvHeaderTitle.setText(title);
        btnBack.setVisibility(isMain ? View.GONE : View.VISIBLE);
        // Search (and the List / Grid toggles) live on the main menu only; leaving it resets the search
        ((View) tilSearch.getParent()).setVisibility(isMain ? View.VISIBLE : View.GONE);
        if (!isMain) clearSearchSilently();

        List<FeatureItem> displayList = new ArrayList<>();
        for (int di = 0; di < definitions.size(); di++) {
            Object def = definitions.get(di);
            if (def instanceof String) {
                FeatureItem header = new FeatureItem();
                header.type = FeatureItem.TYPE_HEADER;
                header.title = (String) def;
                displayList.add(header);
            } else if (def instanceof FeatureItem) {
                displayList.add((FeatureItem) def);
            } else if (def instanceof List) {
                @SuppressWarnings("unchecked")
                List<FeatureItem> group = (List<FeatureItem>) def;
                for (int i = 0; i < group.size(); i++) {
                    FeatureItem item = group.get(i);
                    item.segmentPosition = i;
                    item.segmentSize = group.size();
                    displayList.add(item);
                }
                // Add a spacer after each group except the last definition
                if (di < definitions.size() - 1) {
                    FeatureItem spacer = new FeatureItem();
                    spacer.type = FeatureItem.TYPE_SPACER;
                    displayList.add(spacer);
                }
            }
        }

        if (!animate) {
            recyclerFeatures.animate().cancel();
            recyclerFeatures.setAlpha(1f);
            recyclerFeatures.setTranslationY(0f);
            adapter.setItems(displayList);
            recyclerFeatures.scrollToPosition(0);
            return;
        }

        recyclerFeatures.setAlpha(0f);
        recyclerFeatures.setTranslationY(60f);

        adapter.setItems(displayList);
        recyclerFeatures.scrollToPosition(0);

        recyclerFeatures.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(250)
                .setInterpolator(new DecelerateInterpolator())
                .start();
    }

    private FeatureItem createNav(String title, Runnable navAction) {
        FeatureItem item = new FeatureItem();
        item.type = FeatureItem.TYPE_CLICKABLE;
        item.title = title;
        item.onClick = navAction;
        item.isNav = true;
        return item;
    }

    private FeatureItem createNav(int iconRes, String accentHex, String title, Runnable navAction) {
        FeatureItem item = createNav(title, navAction);
        item.iconRes = iconRes;
        item.accentColor = Color.parseColor(accentHex);
        return item;
    }

    private FeatureItem createClickable(String title, int color, Runnable onClick) {
        FeatureItem item = new FeatureItem();
        item.type = FeatureItem.TYPE_CLICKABLE;
        item.title = title;
        item.textColor = color;
        item.onClick = onClick;
        return item;
    }

    private FeatureItem createClickable(int iconRes, String accentHex, String title, Runnable onClick) {
        FeatureItem item = createClickable(title, Color.parseColor(accentHex), onClick);
        item.iconRes = iconRes;
        item.accentColor = Color.parseColor(accentHex);
        return item;
    }

    /** Tools action row: own accent, normal title colour, a one-line description and an arrow. */
    private FeatureItem createTool(int iconRes, String accentHex, String title, String subtitle, Runnable onClick) {
        FeatureItem item = createNav(iconRes, accentHex, title, onClick);
        item.subtitle = subtitle;
        return item;
    }

    /** Safe pacing for bulk actions (default ON); synced to Instagram like every other switch. */
    private FeatureItem safePacingSwitch() {
        FeatureItem item = createSwitch(R.drawable.ic_ui_timer, "#0A84FF", getString(R.string.ie_safe_pacing), "safePacing");
        item.subtitle = getString(R.string.ie_safe_pacing_hint);
        return item;
    }

    private void runPatchDiagnostics() {
        if (!isAdded()) return;
        if (diagnosticReply != null) {
            Toast.makeText(requireContext(), R.string.patch_diagnostics_running, Toast.LENGTH_SHORT).show();
            return;
        }
        String target = null;
        for (String pkg : io.github.somilkhan.instaeclipse2.utils.core.CommonUtils.SUPPORTED_PACKAGES) {
            try {
                requireContext().getPackageManager().getPackageInfo(pkg, 0);
                target = pkg;
                break;
            } catch (android.content.pm.PackageManager.NameNotFoundException ignored) { }
        }
        if (target == null) {
            new MaterialAlertDialogBuilder(requireContext()).setTitle(R.string.patch_diagnostics_title)
                    .setMessage(R.string.patch_diagnostics_no_instagram)
                    .setPositiveButton(android.R.string.ok, null).show();
            return;
        }
        if (diagnosticReply != null) diagnosticReply.cancel();
        diagnosticNonce = io.github.somilkhan.instaeclipse2.utils.core.IpcSecurity.newNonce();
        Intent request = new Intent(io.github.somilkhan.instaeclipse2.utils.core.CommonUtils.ACTION_REQUEST_DIAGNOSTICS)
                .setPackage(target)
                .putExtra(io.github.somilkhan.instaeclipse2.utils.core.IpcSecurity.EXTRA_NONCE, diagnosticNonce);
        Toast.makeText(requireContext(), R.string.patch_diagnostics_running, Toast.LENGTH_SHORT).show();
        final io.github.somilkhan.instaeclipse2.utils.ipc.ModuleReplies.Pending[] pendingHolder =
                new io.github.somilkhan.instaeclipse2.utils.ipc.ModuleReplies.Pending[1];
        BroadcastReceiver diagnosticReceiver = new BroadcastReceiver() {
            @Override public void onReceive(Context context, Intent intent) {
                if (!io.github.somilkhan.instaeclipse2.utils.core.IpcSecurity.nonceMatches(diagnosticNonce, intent)) return;
                diagnosticReply = null;
                String report = intent.getStringExtra(io.github.somilkhan.instaeclipse2.utils.core.CommonUtils.EXTRA_DIAGNOSTICS_REPORT);
                showDiagnosticReport(report == null || report.trim().isEmpty() ? getString(R.string.patch_diagnostics_no_reply) : report);
            }
        };
        diagnosticReply = io.github.somilkhan.instaeclipse2.utils.core.IpcSecurity.requestReply(requireContext(), request,
                io.github.somilkhan.instaeclipse2.utils.core.CommonUtils.ACTION_DIAGNOSTICS_REPLY, diagnosticReceiver);
        pendingHolder[0] = diagnosticReply;
        if (diagnosticReply == null) {
            new MaterialAlertDialogBuilder(requireContext()).setTitle(R.string.patch_diagnostics_title)
                    .setMessage(R.string.patch_diagnostics_no_reply)
                    .setPositiveButton(android.R.string.ok, null).show();
        } else {
            new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> {
                if (diagnosticReply == pendingHolder[0]) {
                    diagnosticReply.cancel();
                    diagnosticReply = null;
                    if (isAdded()) {
                        new MaterialAlertDialogBuilder(requireContext()).setTitle(R.string.patch_diagnostics_title)
                                .setMessage(R.string.patch_diagnostics_no_reply)
                                .setPositiveButton(android.R.string.ok, null).show();
                    }
                }
            }, 10_000L);
        }
    }

    private void showDiagnosticReport(String report) {
        if (!isAdded()) return;
        TextView body = new TextView(requireContext());
        body.setText(report);
        body.setTextIsSelectable(true);
        body.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        body.setPadding(24, 8, 24, 8);
        ScrollView scroll = new ScrollView(requireContext());
        scroll.addView(body);
        final String finalReport = report;
        new MaterialAlertDialogBuilder(requireContext()).setTitle(R.string.patch_diagnostics_title).setView(scroll)
                .setNegativeButton(R.string.logging_copy, (dialog, which) -> {
                    android.content.ClipboardManager clipboard = (android.content.ClipboardManager)
                            requireContext().getSystemService(Context.CLIPBOARD_SERVICE);
                    if (clipboard != null) {
                        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Eclipse 2 diagnostics", finalReport));
                        Toast.makeText(requireContext(), R.string.patch_diagnostics_copied, Toast.LENGTH_SHORT).show();
                    }
                })
                .setNeutralButton("Share", (dialog, which) -> {
                    Intent share = new Intent(Intent.ACTION_SEND);
                    share.setType("text/plain");
                    share.putExtra(Intent.EXTRA_TEXT, finalReport);
                    startActivity(Intent.createChooser(share, getString(R.string.patch_diagnostics_title)));
                })
                .setPositiveButton(android.R.string.ok, null).show();
    }

    private FeatureItem createSwitch(String title, String prefKey) {
        FeatureItem item = new FeatureItem();
        item.type = FeatureItem.TYPE_SWITCH;
        item.title = io.github.somilkhan.instaeclipse2.utils.feature.RestartRequired.withNote(
                title, prefKey, getString(R.string.ig_feat_restart_needed));
        item.prefKey = prefKey;
        item.isNew = NEW_FLAGS.contains(prefKey);
        return item;
    }

    /** Switches added in this release (catalog entries carry their own "since"). */
    private static final java.util.Set<String> NEW_FLAGS = java.util.Collections.unmodifiableSet(new java.util.HashSet<>(
            java.util.Arrays.asList("profileFollowsYouLabel", "confirmFollow", "confirmUnfollow")));

    private FeatureItem createSwitch(int iconRes, String accentHex, String title, String prefKey) {
        FeatureItem item = createSwitch(title, prefKey);
        item.iconRes = iconRes;
        item.accentColor = Color.parseColor(accentHex);
        return item;
    }

    private FeatureItem createSwitchWithDependency(String title, String prefKey, String dependsOn) {
        FeatureItem item = createSwitch(title, prefKey);
        item.dependsOn = dependsOn;
        return item;
    }

    private FeatureItem createSwitchWithDependency(int iconRes, String accentHex, String title, String prefKey, String dependsOn) {
        FeatureItem item = createSwitchWithDependency(title, prefKey, dependsOn);
        item.iconRes = iconRes;
        item.accentColor = Color.parseColor(accentHex);
        return item;
    }

    private FeatureItem createSwitchWithCascadeOff(String title, String prefKey, String cascadeOffKey) {
        FeatureItem item = createSwitch(title, prefKey);
        item.cascadeOffKey = cascadeOffKey;
        return item;
    }

    private FeatureItem createSwitchWithCascadeOff(int iconRes, String accentHex, String title, String prefKey, String cascadeOffKey) {
        FeatureItem item = createSwitchWithCascadeOff(title, prefKey, cascadeOffKey);
        item.iconRes = iconRes;
        item.accentColor = Color.parseColor(accentHex);
        return item;
    }

    private FeatureItem createMasterSwitch(String title, List<String> childKeys) {
        FeatureItem item = new FeatureItem();
        item.type = FeatureItem.TYPE_MASTER_SWITCH;
        item.title = title;
        item.childKeys = childKeys;
        return item;
    }

    // =========================================================
    // MENUS
    // =========================================================

    private static final String A_APPEARANCE = "#FF375F", A_PRIVACY = "#5E5CE6", A_MEDIA = "#FF9F0A", A_SOCIAL = "#BF5AF2", A_TOOLS = "#8E8E93";
    private static final int GROUP_APPEARANCE = 0, GROUP_PRIVACY = 1, GROUP_MEDIA = 2, GROUP_SOCIAL = 3, GROUP_TOOLS = 4;
    /** Searchable category that is not listed on the main menu (reached from inside another sub-menu). */
    private static final int GROUP_HIDDEN = -1;

    /** Builds a sub-menu's definitions (section header Strings + List of FeatureItem) without showing it. */
    private interface DefsBuilder {
        List<Object> build();
    }

    /** One sub-menu: used for the main-menu nav row, its "N on" count, and global search. */
    static final class Category {
        final String key;
        final int group;
        final int iconRes;
        final String accentHex;
        final String title;
        final DefsBuilder builder;
        final Runnable loader;

        Category(String key, int group, int iconRes, String accentHex, String title, DefsBuilder builder, Runnable loader) {
            this.key = key;
            this.group = group;
            this.iconRes = iconRes;
            this.accentHex = accentHex;
            this.title = title;
            this.builder = builder;
            this.loader = loader;
        }
    }

    /** All sub-menus, in main-menu order. Grouped to match the in-IG dialog: Appearance / Privacy / Media / Social / Tools. */
    private List<Category> getCategories() {
        List<Category> c = new ArrayList<>();
        c.add(new Category("theme", GROUP_APPEARANCE, R.drawable.ic_ui_palette, A_APPEARANCE, getString(R.string.ig_dialog_menu_theme), this::buildThemeDefs, this::loadThemeMenu));
        c.add(new Category("feed", GROUP_APPEARANCE, R.drawable.ic_ui_sparkle, A_APPEARANCE, getString(R.string.menu_feed), this::buildFeedDefs, this::loadFeedMenu));
        c.add(new Category("navigation", GROUP_APPEARANCE, R.drawable.ic_ui_tune, A_APPEARANCE, getString(R.string.menu_navigation), this::buildNavigationDefs, this::loadNavigationMenu));
        c.add(new Category("reels", GROUP_APPEARANCE, R.drawable.ic_ui_movie, A_APPEARANCE, getString(R.string.menu_reels), this::buildReelsDefs, this::loadReelsMenu));
        c.add(new Category("stories", GROUP_APPEARANCE, R.drawable.ic_ui_story_ring, A_APPEARANCE, getString(R.string.menu_stories), this::buildStoriesDefs, this::loadStoriesMenu));

        c.add(new Category("ghost", GROUP_PRIVACY, R.drawable.ic_ui_eye, A_PRIVACY, getString(R.string.ig_dialog_menu_ghost_settings), this::buildGhostDefs, this::loadGhostMenu));
        c.add(new Category("messages", GROUP_PRIVACY, R.drawable.ic_ui_chat, A_PRIVACY, getString(R.string.menu_messages), this::buildMessagesDefs, this::loadMessagesMenu));
        c.add(new Category("hidechats", GROUP_PRIVACY, R.drawable.ic_ui_eye_off, A_PRIVACY, getString(R.string.ig_hide_chats_title), this::buildHideChatsDefs, this::loadHideChatsMenu));
        c.add(new Category("lock", GROUP_PRIVACY, R.drawable.ic_ui_shield, A_PRIVACY, getString(R.string.ig_dialog_misc_lock_section), this::buildLockDefs, this::loadLockMenu));
        c.add(new Category("ads", GROUP_PRIVACY, R.drawable.ic_ui_block, A_PRIVACY, getString(R.string.menu_ads_tracking), this::buildAdsDefs, this::loadAdsMenu));
        c.add(new Category("location", GROUP_PRIVACY, R.drawable.ic_ui_pin, A_PRIVACY, getString(R.string.ig_dialog_menu_location), this::buildLocationDefs, this::loadLocationMenu));
        c.add(new Category("distract", GROUP_PRIVACY, R.drawable.ic_ui_moon, A_PRIVACY, getString(R.string.ig_dialog_menu_distraction_free), this::buildDistractionDefs, this::loadDistractionMenu));

        c.add(new Category("downloader", GROUP_MEDIA, R.drawable.ic_ui_download, A_MEDIA, getString(R.string.ig_dialog_menu_downloader), this::buildDownloaderDefs, this::loadDownloaderMenu));
        c.add(new Category("postmenu", GROUP_MEDIA, R.drawable.ic_ui_features, A_MEDIA, getString(R.string.menu_post_menu), this::buildPostMenuDefs, this::loadPostMenuMenu));

        c.add(new Category("interactions", GROUP_SOCIAL, R.drawable.ic_ui_heart, A_SOCIAL, getString(R.string.menu_likes_comments), this::buildInteractionsDefs, this::loadInteractionsMenu));
        c.add(new Category("profiles", GROUP_SOCIAL, R.drawable.ic_ui_at, A_SOCIAL, getString(R.string.menu_profiles), this::buildProfilesDefs, this::loadProfilesMenu));
        c.add(new Category("gestures", GROUP_SOCIAL, R.drawable.ic_ui_tune, A_SOCIAL, getString(R.string.cat_section_gestures), this::buildGesturesDefs, this::loadGesturesMenu));

        c.add(new Category("app", GROUP_TOOLS, R.drawable.ic_ui_settings_gear, A_TOOLS, getString(R.string.menu_app), this::buildAppDefs, this::loadAppMenu));
        c.add(new Category("dev", GROUP_TOOLS, R.drawable.ic_ui_terminal, A_TOOLS, getString(R.string.ig_dialog_menu_dev_options), this::buildDevDefs, this::loadDevMenu));

        // Quick toggles live inside Ghost Mode; searchable, but not a main-menu row.
        c.add(new Category("qt", GROUP_HIDDEN, R.drawable.ic_ui_tune, A_PRIVACY, getString(R.string.ig_dialog_section_quick_toggle), this::buildQuickTogglesDefs, this::loadQuickTogglesMenu));
        return c;
    }

    /** Scroll state of the main list, saved when a section opens and restored on Back. */
    private int[] mainListState;

    private void loadMainMenu() {
        final boolean fromSection = !"main".equals(currentMenu);
        final int[] saved = mainListState;
        showMenu(getString(R.string.features), buildMainDefs());
        currentMenu = "main";
        if (fromSection && saved != null && recyclerFeatures.getLayoutManager() instanceof androidx.recyclerview.widget.LinearLayoutManager lm) {
            lm.scrollToPositionWithOffset(Math.min(saved[0], Math.max(0, adapter.getItemCount() - 1)), saved[1]);
        }
        if (!fromSection) mainListState = null;
    }

    private List<Object> buildMainDefs() {
        List<Object> defs = new ArrayList<>();
        int[] groupTitles = {
                R.string.feat_group_appearance, R.string.feat_group_privacy,
                R.string.feat_group_media, R.string.feat_group_social, R.string.feat_group_tools
        };
        // What people open most comes first: downloads, then privacy, social, looks, tools.
        final int[] groupOrder = {GROUP_MEDIA, GROUP_PRIVACY, GROUP_SOCIAL, GROUP_APPEARANCE, GROUP_TOOLS};
        List<Category> categories = new ArrayList<>(getCategories());
        java.util.Collections.sort(categories, (a, b) -> Integer.compare(rank(a.key), rank(b.key))); // stable

        for (int g : groupOrder) {
            List<FeatureItem> rows = new ArrayList<>();
            for (Category cat : categories) {
                if (cat.group != g) continue;
                FeatureItem nav = createNav(cat.iconRes, cat.accentHex, cat.title, cat.loader);
                nav.category = cat;
                applyCategorySubtitle(nav);
                rows.add(nav);
            }
            if (g == GROUP_TOOLS) {
                rows.add(createTool(R.drawable.ic_ui_save, "#30D158", getString(R.string.ig_dialog_backup_settings), getString(R.string.tool_backup_sub), this::backupSettings));
                rows.add(createTool(R.drawable.ic_ui_folder, "#0A84FF", getString(R.string.ig_dialog_restore_settings), getString(R.string.tool_restore_sub), this::restoreSettings));
                rows.add(createTool(R.drawable.ic_ui_info, "#64D2FF", getString(R.string.tool_patch_diagnostics), getString(R.string.tool_patch_diagnostics_sub), this::runPatchDiagnostics));
                rows.add(createTool(R.drawable.ic_ui_restart, "#FF9F0A", getString(R.string.ig_dialog_menu_restart), getString(R.string.tool_restart_sub), this::restartInstagram));
                rows.add(createTool(R.drawable.ic_ui_shield, "#FF453A", getString(R.string.root_menu_title), rootMenuSubtitle(), this::loadRootMenu));
                rows.add(createTool(R.drawable.ic_ui_info, "#BF5AF2", getString(R.string.ig_dialog_menu_about), getString(R.string.tool_about_sub), this::showAboutDialog));
            }
            for (FeatureItem row : rows) row.isCategory = true;
            defs.add(getString(groupTitles[g]));
            defs.add(rows);
        }
        return defs;
    }

    /** Main-menu order of the sub-menus (lower first); sections not listed keep their place after these. */
    private static final String[] MENU_ORDER = {
            "downloader", "cat_media_center", "postmenu", "cat_history",
            "ghost", "messages", "ads", "lock", "cat_unsent", "cat_like_protect", "cat_alerts", "hidechats", "location", "distract", "cat_security",
            "interactions", "profiles", "cat_analyzer", "gestures", "cat_foldable",
            "feed", "reels", "stories", "navigation", "theme", "cat_filter", "cat_discover", "cat_story_organizer", "cat_instants",
            "app", "dev"};

    private static int rank(String key) {
        for (int i = 0; i < MENU_ORDER.length; i++) if (MENU_ORDER[i].equals(key)) return i;
        return MENU_ORDER.length;
    }

    /** Flattens a builder's definitions into its FeatureItems (section headers dropped). */
    private static List<FeatureItem> flattenItems(List<Object> defs) {
        List<FeatureItem> out = new ArrayList<>();
        for (Object def : defs) {
            if (def instanceof List) {
                for (Object o : (List<?>) def) {
                    if (o instanceof FeatureItem) out.add((FeatureItem) o);
                }
            }
        }
        return out;
    }

    /**
     * Sets the "N on" / "Off" subtitle of a main-menu category row: the number of plain boolean
     * switches (master switches excluded, keys de-duplicated) in that sub-menu that are currently on,
     * including staged-but-unapplied changes. Sub-menus without switches get no subtitle.
     */
    private void applyCategorySubtitle(FeatureItem nav) {
        Category cat = nav.category;
        if (cat == null) return;
        Set<String> seen = new HashSet<>();
        int on = 0;
        for (FeatureItem fi : flattenItems(cat.builder.build())) {
            if (fi.isNew) nav.isNew = true;
            if (fi.type != FeatureItem.TYPE_SWITCH || fi.prefKey == null || !seen.add(fi.prefKey)) continue;
            if (getCurrentState(fi.prefKey)) on++;
        }
        if (seen.isEmpty()) {
            nav.subtitle = null;
            nav.subtitleActive = false;
        } else {
            nav.subtitle = on > 0 ? getString(R.string.feat_count_on, on) : getString(R.string.feat_count_off);
            nav.subtitleActive = on > 0;
        }
        // Navigation: a changed tab order is a choice, not a switch, so it is noted after the count.
        if ("navigation".equals(cat.key) && nav.subtitle != null
                && io.github.somilkhan.instaeclipse2.mods.ui.DistractionFreeUIHook.isCustomTabOrder(localCache.getString("navTabOrder", ""))) {
            nav.subtitle = nav.subtitle + " · " + getString(R.string.nav_tab_order_changed);
            nav.subtitleActive = true;
        }
        // Same one-line section description as the in-Instagram menu, shown ahead of the count.
        int desc = io.github.somilkhan.instaeclipse2.utils.dialog.MenuDescriptions.of(
                cat.key.startsWith("cat_") ? cat.key.substring(4) : cat.key);
        nav.description = desc != 0 ? getString(desc) : null;
    }

    /** List / Grid toggle: keeps the choice (UI only, never backed up or sent to Instagram) and redraws. */
    private void setGridView(boolean grid) {
        if (grid == gridView) return;
        gridView = grid;
        requireContext().getSharedPreferences(io.github.somilkhan.instaeclipse2.utils.dialog.DialogUtils.MENU_UI_PREFS,
                Context.MODE_PRIVATE).edit().putBoolean(io.github.somilkhan.instaeclipse2.utils.dialog.DialogUtils.MENU_GRID, grid).apply();
        tintViewToggles();
        adapter.notifyDataSetChanged();
    }

    private void tintViewToggles() {
        int on = MaterialColors.getColor(btnViewGrid, androidx.appcompat.R.attr.colorPrimary);
        int off = MaterialColors.getColor(btnViewGrid, com.google.android.material.R.attr.colorOnSurfaceVariant);
        btnViewList.setColorFilter(gridView ? off : on);
        btnViewGrid.setColorFilter(gridView ? on : off);
        btnViewList.setSelected(!gridView);
        btnViewGrid.setSelected(gridView);
    }

    /** Recomputes the category counts when the main menu is showing, then rebinds the visible rows. */
    private void refreshVisibleMenu() {
        if (adapter == null || localCache == null || !isAdded()) return;
        if ("main".equals(currentMenu)) {
            for (FeatureItem fi : adapter.items) {
                if (fi.category != null) applyCategorySubtitle(fi);
            }
        }
        adapter.notifyDataSetChanged();
    }

    // =========================================================
    // SEARCH
    // =========================================================

    private boolean isSearching() {
        return etSearch != null && etSearch.getText() != null && etSearch.getText().toString().trim().length() > 0;
    }

    /** Clears the search field without re-rendering (used when navigating away from the main menu). */
    private void clearSearchSilently() {
        if (etSearch == null) return;
        if (etSearch.getText() != null && etSearch.getText().length() > 0) {
            suppressSearchWatcher = true;
            etSearch.setText("");
            suppressSearchWatcher = false;
        }
        if (etSearch.hasFocus()) {
            etSearch.clearFocus();
            hideKeyboard();
        }
    }

    private void hideKeyboard() {
        if (etSearch == null) return;
        InputMethodManager imm = (InputMethodManager) requireContext().getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(etSearch.getWindowToken(), 0);
    }

    /**
     * Searches every switch / clickable row of every sub-menu. Rows come straight from the same
     * builders the sub-menus use, so toggling here goes through the exact same staging, dependsOn,
     * cascade-off and locked-by-extreme logic. A query matching a category name lists all its rows.
     */
    private void runSearch(String raw) {
        String q = raw == null ? "" : raw.trim();
        if (q.isEmpty()) {
            loadMainMenu();
            return;
        }
        List<Object> defs = new ArrayList<>();
        for (Category cat : getCategories()) {
            boolean categoryMatch = io.github.somilkhan.instaeclipse2.utils.dialog.MenuSearch.matches(q, cat.title, "");
            List<FeatureItem> hits = new ArrayList<>();
            List<FeatureItem> items;
            try { items = flattenItems(cat.builder.build()); } catch (Throwable t) { continue; } // one broken section must not kill the search
            for (FeatureItem fi : items) {
                if (fi.type != FeatureItem.TYPE_SWITCH && fi.type != FeatureItem.TYPE_CLICKABLE) continue;
                if (fi.title == null) continue;
                if (categoryMatch || io.github.somilkhan.instaeclipse2.utils.dialog.MenuSearch.matches(q, fi.title, cat.title)) hits.add(fi);
            }
            if (!hits.isEmpty()) {
                defs.add(cat.title);
                defs.add(hits);
            }
        }
        if (defs.isEmpty()) {
            FeatureItem empty = new FeatureItem();
            empty.type = FeatureItem.TYPE_EMPTY;
            empty.title = getString(R.string.feat_search_no_results);
            empty.subtitle = getString(R.string.feat_search_empty_body);
            defs.add(empty);
        }
        showMenu(getString(R.string.features), defs, false);
        currentMenu = "main";
    }

    private void loadDevMenu() {
        showMenu(getString(R.string.ig_dialog_section_dev_options), buildDevDefs());
        currentMenu = "dev";
    }

    private List<Object> buildDevDefs() {
        List<Object> defs = new ArrayList<>();

        defs.add(getString(R.string.feat_features));
        defs.add(Arrays.asList(createSwitch(R.drawable.ic_ui_terminal, "#0A84FF", getString(R.string.ig_dialog_dev_enable), "isDevEnabled")));

        defs.add(getString(R.string.feat_config));
        defs.add(Arrays.asList(
                createClickable(R.drawable.ic_ui_download, "#30D158", getString(R.string.ig_dialog_dev_import), this::importDevConfig),
                createClickable(R.drawable.ic_ui_upload, "#0A84FF", getString(R.string.ig_dialog_dev_export), this::exportDevConfig),
                createClickable(R.drawable.ic_ui_restart, "#FF9F0A", getString(R.string.ig_dialog_dev_restore_default_config), this::restoreDefaultConfig)
        ));

        defs.add(getString(R.string.feat_options));
        defs.add(Arrays.asList(createSwitch(R.drawable.ic_ui_block, "#FF453A", getString(R.string.ig_dialog_dev_remove_build_expired), "removeBuildExpiredPopup")));

        return defs;
    }

    private void loadGhostMenu() {
        showMenu(getString(R.string.ig_dialog_section_ghost_mode), buildGhostDefs());
        currentMenu = "ghost";
    }

    private List<Object> buildGhostDefs() {
        List<Object> defs = new ArrayList<>();

        defs.add(getString(R.string.feat_quick_toggle));
        defs.add(Arrays.asList(createNav(R.drawable.ic_ui_tune, "#5E5CE6", getString(R.string.ig_dialog_customize_quick_toggle), this::loadQuickTogglesMenu)));

        defs.add(getString(R.string.feat_features));
        defs.add(Arrays.asList(
                createMasterSwitch(getString(R.string.ig_dialog_enable_disable_all),
                        io.github.somilkhan.instaeclipse2.utils.feature.FeatureFlags.GHOST_MASTER_KEYS),
                createSwitch(R.drawable.ic_ui_eye_off, "#5E5CE6", getString(R.string.ig_dialog_ghost_hide_dm_seen), "isGhostSeen"),
                createSwitch(R.drawable.ic_ui_chat, "#5E5CE6", getString(R.string.ig_dialog_ghost_hide_typing), "isGhostTyping"),
                createSwitch(R.drawable.ic_ui_story_ring, "#5E5CE6", getString(R.string.ig_dialog_ghost_hide_story_views), "isGhostStory"),
                createSwitch(R.drawable.ic_ui_live, "#5E5CE6", getString(R.string.ig_dialog_ghost_hide_live_presence), "isGhostLive"),
                createSwitch(R.drawable.ic_ui_camera, "#5E5CE6", getString(R.string.ig_dialog_ghost_bypass_screenshot), "isGhostScreenshot"),
                createSwitch(R.drawable.ic_ui_camera, "#5E5CE6", getString(R.string.ig_dialog_ghost_allow_screenshots_dms), "allowScreenshots"),
                createSwitch(R.drawable.ic_ui_eye_off, "#5E5CE6", getString(R.string.ig_dialog_ghost_hide_view_once), "isGhostViewOnce"),
                createSwitch(R.drawable.ic_ui_eye, "#5E5CE6", getString(R.string.ig_dialog_ghost_permanent_view_once), "permanentViewMode")
        ));

        // Outside the master switch
        defs.add(getString(R.string.feat_options));
        defs.add(Arrays.asList(
                createSwitch(R.drawable.ic_ui_eye, "#5E5CE6", getString(R.string.ig_dialog_ghost_read_receipt_chats), "readReceiptChats"),
                createSwitch(R.drawable.ic_ui_timer, "#5E5CE6", getString(R.string.ig_dialog_misc_spoof_last_seen), "spoofLastSeen"),
                createExtrasSwitch("#5E5CE6", "airplaneMode")
        ));

        return defs;
    }

    /** A switch for an {@link io.github.somilkhan.instaeclipse2.utils.feature.ExtrasFeatures} flag, with its label and icon. */
    private FeatureItem createExtrasSwitch(String accentHex, String flag) {
        io.github.somilkhan.instaeclipse2.utils.feature.ExtrasFeatures.Entry e = io.github.somilkhan.instaeclipse2.utils.feature.ExtrasFeatures.entry(flag);
        if (e == null) throw new IllegalArgumentException("Not an Extras flag: " + flag);
        return createSwitch(e.icon, accentHex, getString(e.label), flag);
    }

    private void loadMessagesMenu() {
        showMenu(getString(R.string.menu_messages), buildMessagesDefs());
        currentMenu = "messages";
    }

    private List<Object> buildMessagesDefs() {
        List<Object> defs = new ArrayList<>();

        defs.add(getString(R.string.feat_features));
        defs.add(Arrays.asList(
                createSwitch(R.drawable.ic_ui_timer, "#5E5CE6", getString(R.string.ig_dialog_ghost_keep_disappearing), "keepEphemeralMessages"),
                createSwitch(R.drawable.ic_ui_chat, "#5E5CE6", getString(R.string.ig_dialog_ghost_keep_unsent), "keepUnsentMessages"),
                createSwitch(R.drawable.ic_ui_chat, "#5E5CE6", getString(R.string.ie_keep_unsent_in_chat), "keepUnsentInChat"),
                createSwitch(R.drawable.ic_ui_delete, "#5E5CE6", getString(R.string.ie_show_deleted_button), "showDeletedMessagesButton"),
                createSwitch(R.drawable.ic_ui_chat, "#5E5CE6", getString(R.string.ig_dialog_ghost_edit_history), "keepEditHistory"),
                createSwitch(R.drawable.ic_ui_jump_first, "#5E5CE6", getString(R.string.ig_dialog_ghost_jump_first), "jumpToFirstMessage"),
                createSwitch(R.drawable.ic_ui_chat, "#5E5CE6", getString(R.string.ig_dialog_translate_messages), "translateMessages"),
                createSwitch(R.drawable.ic_ui_chat, "#5E5CE6", getString(R.string.ig_dialog_bulk_unsend), "bulkUnsend"),
                createSwitch(R.drawable.ic_ui_download, "#5E5CE6", getString(R.string.ig_dialog_ghost_chat_export), "chatExport"),
                createSwitch(R.drawable.ic_ui_block, "#5E5CE6", getString(R.string.ig_dialog_distraction_hide_notes_tray), "hideNotesTray"),
                createSwitch(R.drawable.ic_ui_block, "#5E5CE6", getString(R.string.ig_dialog_hide_dm_blend), "hideDmBlend"),
                createSwitch(R.drawable.ic_ui_block, "#5E5CE6", getString(R.string.ig_dialog_misc_hide_share_create_group), "hideShareCreateGroup"),
                createSwitch(R.drawable.ic_ui_block, "#5E5CE6", getString(R.string.ig_feat_hide_hidden_requests), "hideHiddenRequests"),
                createSwitch(R.drawable.ic_ui_block, "#5E5CE6", getString(R.string.ig_feat_hide_chat_call_buttons), "hideChatCallButtons"),
                createSwitch(R.drawable.ic_ui_block, "#5E5CE6", getString(R.string.ig_feat_disable_disappearing_swipe), "disableDisappearingSwipe"),
                createSwitch(R.drawable.ic_ui_chat, "#5E5CE6", getString(R.string.ig_feat_mark_read_after_reply), "markReadAfterReply")
        ));

        addCatalog(defs, io.github.somilkhan.instaeclipse2.utils.feature.FeatureCatalog.S_MESSAGES, A_PRIVACY);
        return defs;
    }

    private void loadQuickTogglesMenu() {
        showMenu(getString(R.string.ig_dialog_section_quick_toggle), buildQuickTogglesDefs());
        currentMenu = "qt";
    }

    private List<Object> buildQuickTogglesDefs() {
        List<Object> defs = new ArrayList<>();

        defs.add(getString(R.string.feat_features));
        defs.add(Arrays.asList(
                createMasterSwitch(getString(R.string.ig_dialog_enable_disable_all), Arrays.asList(
                        "quickToggleSeen", "quickToggleTyping", "quickToggleScreenshot",
                        "quickToggleViewOnce", "quickToggleStory", "quickToggleLive",
                        "quickToggleEphemeral", "quickTogglePermanentView",
                        "quickToggleAllowScreenshots"
                )),
                createSwitch(R.drawable.ic_ui_eye_off, "#5E5CE6", getString(R.string.ig_dialog_quick_hide_seen), "quickToggleSeen"),
                createSwitch(R.drawable.ic_ui_chat, "#5E5CE6", getString(R.string.ig_dialog_quick_hide_typing), "quickToggleTyping"),
                createSwitch(R.drawable.ic_ui_camera, "#5E5CE6", getString(R.string.ig_dialog_quick_disable_screenshot), "quickToggleScreenshot"),
                createSwitch(R.drawable.ic_ui_eye_off, "#5E5CE6", getString(R.string.ig_dialog_quick_hide_view_once), "quickToggleViewOnce"),
                createSwitch(R.drawable.ic_ui_story_ring, "#5E5CE6", getString(R.string.ig_dialog_quick_hide_story_seen), "quickToggleStory"),
                createSwitch(R.drawable.ic_ui_live, "#5E5CE6", getString(R.string.ig_dialog_quick_hide_live_seen), "quickToggleLive"),
                createSwitch(R.drawable.ic_ui_timer, "#5E5CE6", getString(R.string.ig_dialog_quick_keep_ephemeral), "quickToggleEphemeral"),
                createSwitch(R.drawable.ic_ui_eye, "#5E5CE6", getString(R.string.ig_dialog_quick_permanent_view), "quickTogglePermanentView"),
                createSwitch(R.drawable.ic_ui_camera, "#5E5CE6", getString(R.string.ig_dialog_quick_allow_screenshots), "quickToggleAllowScreenshots")
        ));

        return defs;
    }

    private void loadAdsMenu() {
        showMenu(getString(R.string.menu_ads_tracking), buildAdsDefs());
        currentMenu = "ads";
    }

    private List<Object> buildAdsDefs() {
        List<Object> defs = new ArrayList<>();

        defs.add(getString(R.string.feat_features));
        defs.add(Arrays.asList(
                createMasterSwitch(getString(R.string.ig_dialog_enable_disable_all), Arrays.asList("isAdBlockEnabled", "isAnalyticsBlocked", "disableTrackingLinks", "openLinksExternally")),
                createSwitch(R.drawable.ic_ui_shield, "#FF453A", getString(R.string.ig_dialog_ad_block_ads), "isAdBlockEnabled"),
                createSwitch(R.drawable.ic_ui_shield, "#FF453A", getString(R.string.ig_dialog_ad_block_analytics), "isAnalyticsBlocked"),
                createSwitch(R.drawable.ic_ui_link, "#FF453A", getString(R.string.ig_dialog_ad_disable_tracking), "disableTrackingLinks"),
                createSwitch(R.drawable.ic_ui_link, "#FF453A", getString(R.string.ig_dialog_open_links_externally), "openLinksExternally"),
                createClickable(R.drawable.ic_ui_link, "#FF453A", shareDomainLabel(), this::showShareDomainDialog)
        ));

        // Outside the master switch
        defs.add(getString(R.string.feat_options));
        defs.add(Arrays.asList(
                createSwitch(R.drawable.ic_ui_sparkle, "#FF453A", getString(R.string.ig_dialog_misc_remove_meta_ai), "removeMetaAI"),
                createExtrasSwitch("#FF453A", "hideOnboardingPrompts")
        ));

        addCatalog(defs, io.github.somilkhan.instaeclipse2.utils.feature.FeatureCatalog.S_PRIVACY, A_PRIVACY);
        return defs;
    }

    private void loadFeedMenu() {
        showMenu(getString(R.string.menu_feed), buildFeedDefs());
        currentMenu = "feed";
    }

    private List<Object> buildFeedDefs() {
        List<Object> defs = new ArrayList<>();

        defs.add(getString(R.string.ig_dialog_menu_clean_feed));
        defs.add(Arrays.asList(
                createSwitch(R.drawable.ic_ui_sparkle, "#64D2FF", getString(R.string.ig_dialog_clean_feed_hide_suggested), "hideSuggestionsInFeed"),
                createSwitch(R.drawable.ic_ui_sparkle, "#64D2FF", getString(R.string.ig_dialog_clean_feed_hide_threads), "hideThreadsSuggestions"),
                createSwitch(R.drawable.ic_ui_sparkle, "#64D2FF", getString(R.string.ig_dialog_clean_feed_hide_liked), "hideLikedPosts"),
                createSwitch(R.drawable.ic_ui_sparkle, "#64D2FF", getString(R.string.ig_dialog_clean_feed_hide_community_notes), "hideCommunityNotes"),
                createSwitch(R.drawable.ic_ui_sparkle, "#64D2FF", getString(R.string.ig_dialog_clean_feed_hide_plus), "hidePlusUpsells"),
                createSwitch(R.drawable.ic_ui_sparkle, "#64D2FF", getString(R.string.ig_dialog_clean_feed_following_only), "followingOnlyFeed"),
                createExtrasSwitch("#64D2FF", "hideStoriesTray"),
                createSwitch(R.drawable.ic_ui_block, "#64D2FF", getString(R.string.ig_dialog_misc_disable_discover_people), "disableDiscoverPeople"),
                createSwitch(R.drawable.ic_ui_block, "#64D2FF", getString(R.string.ig_feat_hide_feed_share), "hideFeedShareButton"),
                createSwitch(R.drawable.ic_ui_block, "#64D2FF", getString(R.string.ig_feat_hide_feed_save), "hideFeedSaveButton"),
                createSwitch(R.drawable.ic_ui_block, "#64D2FF", getString(R.string.ig_feat_hide_feed_repost), "hideFeedRepostButton"),
                createSwitch(R.drawable.ic_ui_block, "#64D2FF", getString(R.string.ig_feat_hide_feed_like_count), "hideFeedLikeCount"),
                createSwitch(R.drawable.ic_ui_block, "#64D2FF", getString(R.string.ig_feat_disable_highlights), "disableHighlights"),
                createSwitch(R.drawable.ic_ui_sparkle, "#64D2FF", getString(R.string.ig_feat_custom_like_animation), "customLikeAnimation"),
                likeAnimationItem()
        ));

        defs.add(getString(R.string.feat_options));
        defs.add(Arrays.asList(
                createSwitch(R.drawable.ic_ui_sparkle, "#64D2FF", getString(R.string.ig_dialog_clean_feed_expand_captions), "expandCaptions"),
                createSwitch(R.drawable.ic_ui_timer, "#64D2FF", getString(R.string.ig_dialog_misc_exact_timestamps), "exactTimestamps"),
                timestampFormatItem(),
                createExtrasSwitch("#64D2FF", "highResolutionImages"),
                createSwitch(R.drawable.ic_ui_search, "#64D2FF", getString(R.string.ig_dialog_misc_photo_zoom), "enablePhotoZoom"),
                createSwitch(R.drawable.ic_ui_movie, "#64D2FF", getString(R.string.ig_dialog_misc_disable_video_autoplay), "disableVideoAutoPlay")
        ));

        addCatalog(defs, io.github.somilkhan.instaeclipse2.utils.feature.FeatureCatalog.S_FEED, A_APPEARANCE);
        return defs;
    }

    private void loadDistractionMenu() {
        showMenu(getString(R.string.ig_dialog_section_distraction_free), buildDistractionDefs());
        currentMenu = "distract";
    }

    private List<Object> buildDistractionDefs() {
        expireFocusLockLocal();
        List<Object> defs = new ArrayList<>();

        List<String> distractionKeys = Arrays.asList(
                "disableStories", "disableFeed", "disableReels",
                "disableReelsExceptDM", "disableExplore", "disableComments"
        );

        // Extreme Mode: only enabled once the user has selected at least one feature
        FeatureItem extreme = createSwitch(R.drawable.ic_ui_block, "#FF453A", getString(R.string.ig_dialog_distraction_extreme_mode), "isExtremeMode");
        extreme.textColor = ContextCompat.getColor(requireContext(), R.color.ie_error);
        extreme.isExtreme = true;
        extreme.requiresAnyOf = distractionKeys;

        defs.add(getString(R.string.feat_danger_zone));
        defs.add(Arrays.asList(extreme, focusLockItem()));

        // Master switch and all feature toggles: locked once extreme mode is active
        FeatureItem masterSwitch = createMasterSwitch(getString(R.string.ig_dialog_enable_disable_all), distractionKeys);
        masterSwitch.disabledWhenTrue = "isExtremeMode";

        FeatureItem disableReels = createSwitchWithCascadeOff(R.drawable.ic_ui_movie, "#30D158", getString(R.string.ig_dialog_distraction_disable_reels), "disableReels", "disableReelsExceptDM");
        disableReels.disabledWhenTrue = "isExtremeMode";

        FeatureItem disableReelsExceptDM = createSwitchWithDependency(R.drawable.ic_ui_movie, "#30D158", getString(R.string.ig_dialog_distraction_disable_reels_except_dm), "disableReelsExceptDM", "disableReels");
        disableReelsExceptDM.disabledWhenTrue = "isExtremeMode";

        defs.add(getString(R.string.feat_features));
        defs.add(Arrays.asList(
                masterSwitch,
                createSwitchLockedByExtreme(R.drawable.ic_ui_story_ring, "#30D158", getString(R.string.ig_dialog_distraction_disable_stories), "disableStories"),
                createSwitchLockedByExtreme(R.drawable.ic_ui_block, "#30D158", getString(R.string.ig_dialog_distraction_disable_feed), "disableFeed"),
                disableReels,
                disableReelsExceptDM,
                createSwitchLockedByExtreme(R.drawable.ic_ui_search, "#30D158", getString(R.string.ig_dialog_distraction_disable_explore), "disableExplore"),
                createSwitchLockedByExtreme(R.drawable.ic_ui_chat, "#30D158", getString(R.string.ig_dialog_distraction_disable_comments), "disableComments")
        ));

        return defs;
    }

    /** Navigation (#238): hide and reorder the bottom-nav tabs, startup tab and gestures. */
    private void loadNavigationMenu() {
        showMenu(getString(R.string.menu_navigation), buildNavigationDefs());
        currentMenu = "navigation";
    }

    private List<Object> buildNavigationDefs() {
        List<Object> defs = new ArrayList<>();

        defs.add(getString(R.string.menu_nav_tabs));
        defs.add(Arrays.asList(
                createSwitch(R.drawable.ic_ui_block, "#30D158", getString(R.string.ig_nav_tab_home), "hideTabHome"),
                createSwitch(R.drawable.ic_ui_block, "#30D158", getString(R.string.ig_nav_tab_reels), "hideTabReels"),
                createSwitch(R.drawable.ic_ui_block, "#30D158", getString(R.string.ig_nav_tab_create), "hideTabCreate"),
                createSwitch(R.drawable.ic_ui_block, "#30D158", getString(R.string.ig_nav_tab_messages), "hideTabMessages"),
                createSwitch(R.drawable.ic_ui_block, "#30D158", getString(R.string.ig_nav_tab_activity), "hideTabActivity"),
                createSwitch(R.drawable.ic_ui_block, "#30D158", getString(R.string.ig_nav_tab_profile), "hideTabProfile")
        ));

        defs.add(getString(R.string.menu_nav_order));
        defs.add(Arrays.asList(
                createClickable(R.drawable.ic_ui_tune, "#30D158", getString(R.string.ig_nav_tab_order), this::showTabOrderDialog),
                createClickable(R.drawable.ic_ui_tune, "#30D158", startupTabLabel(), this::showStartupTabDialog)
        ));

        defs.add(getString(R.string.menu_nav_gestures));
        defs.add(Arrays.asList(
                createExtrasSwitch("#30D158", "disableSwipeToCamera"),
                createSwitch(R.drawable.ic_ui_tune, "#30D158", getString(R.string.ig_feat_remove_bottom_space), "removeEmptyBottomSpace")
        ));

        return defs;
    }

    /** #238: reorder the bottom-nav tabs (saved as the "navTabOrder" string pref). */
    private void showTabOrderDialog() {
        final String[] ids = io.github.somilkhan.instaeclipse2.mods.ui.DistractionFreeUIHook.ORDERABLE_TABS;
        final java.util.Map<String, String> labels = new java.util.HashMap<>();
        labels.put("feed_tab", getString(R.string.ig_nav_name_home));
        labels.put("clips_tab", getString(R.string.ig_nav_name_reels));
        labels.put("search_tab", getString(R.string.ig_nav_name_search));
        labels.put("creation_tab", getString(R.string.ig_nav_name_create));
        labels.put("direct_tab", getString(R.string.ig_nav_name_messages));
        labels.put("news_tab", getString(R.string.ig_nav_name_activity));
        labels.put("profile_tab", getString(R.string.ig_nav_name_profile));
        final java.util.List<String> order = new java.util.ArrayList<>();
        for (String n : localCache.getString("navTabOrder", "").split(","))
            if (java.util.Arrays.asList(ids).contains(n.trim()) && !order.contains(n.trim())) order.add(n.trim());
        for (String n : ids) if (!order.contains(n)) order.add(n);

        final android.widget.LinearLayout list = new android.widget.LinearLayout(requireContext());
        list.setOrientation(android.widget.LinearLayout.VERTICAL);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        list.setPadding(pad, pad / 2, pad, 0);
        final Runnable[] render = new Runnable[1];
        render[0] = () -> {
            list.removeAllViews();
            for (int i = 0; i < order.size(); i++) {
                final int idx = i;
                android.widget.LinearLayout row = new android.widget.LinearLayout(requireContext());
                row.setGravity(android.view.Gravity.CENTER_VERTICAL);
                android.widget.TextView name = new android.widget.TextView(requireContext());
                name.setText((i + 1) + ".  " + labels.get(order.get(i)));
                name.setTextSize(16);
                row.addView(name, new android.widget.LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                for (final int dir : new int[]{-1, 1}) {
                    android.widget.Button b = new android.widget.Button(requireContext(), null, android.R.attr.borderlessButtonStyle);
                    b.setText(dir < 0 ? "↑" : "↓");
                    b.setEnabled(dir < 0 ? idx > 0 : idx < order.size() - 1);
                    b.setOnClickListener(v -> {
                        java.util.Collections.swap(order, idx, idx + dir);
                        render[0].run();
                    });
                    row.addView(b, new android.widget.LinearLayout.LayoutParams(
                            (int) (48 * getResources().getDisplayMetrics().density), ViewGroup.LayoutParams.WRAP_CONTENT));
                }
                list.addView(row);
            }
        };
        render[0].run();
        android.widget.TextView hint = new android.widget.TextView(requireContext());
        hint.setText(R.string.ig_nav_tab_order_hint);
        hint.setPadding(0, pad / 2, 0, 0);
        android.widget.LinearLayout box = new android.widget.LinearLayout(requireContext());
        box.setOrientation(android.widget.LinearLayout.VERTICAL);
        box.addView(list);
        box.addView(hint);
        box.setPadding(pad, 0, pad, 0);
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.ig_nav_tab_order)
                .setView(box)
                .setPositiveButton(android.R.string.ok, (d, w) -> saveTabOrder(String.join(",", order)))
                .setNeutralButton(R.string.ig_nav_tab_order_reset, (d, w) -> saveTabOrder(""))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private String shareDomainLabel() {
        String d = localCache.getString("customShareDomain", "");
        return getString(R.string.ig_dialog_extras_share_domain) + "  ·  "
                + (d.isEmpty() ? getString(R.string.ig_dialog_extras_share_domain_off) : d);
    }

    /** Custom share domain (saved as the "customShareDomain" string pref). */
    private void showShareDomainDialog() {
        final android.widget.EditText input = new android.widget.EditText(requireContext());
        input.setSingleLine(true);
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_URI);
        input.setHint("ddinstagram.com");
        input.setText(localCache.getString("customShareDomain", ""));
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        android.widget.FrameLayout box = new android.widget.FrameLayout(requireContext());
        box.setPadding(pad, pad / 2, pad, 0);
        box.addView(input);
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.ig_dialog_extras_share_domain)
                .setMessage(R.string.ig_dialog_extras_share_domain_hint)
                .setView(box)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    String domain = io.github.somilkhan.instaeclipse2.mods.ads.ShareDomain.normalize(input.getText().toString());
                    if (domain == null) {
                        io.github.somilkhan.instaeclipse2.utils.toast.IeToast.makeText(requireContext(), R.string.ig_dialog_extras_share_domain_invalid,
                                android.widget.Toast.LENGTH_SHORT).show();
                        return;
                    }
                    localCache.edit().putString("customShareDomain", domain).commit();
                    makeLocalCacheWorldReadable();
                    Intent b = new Intent("io.github.somilkhan.instaeclipse2.ACTION_UPDATE_PREF_STRING");
                    b.putExtra("key", "customShareDomain");
                    b.putExtra("value", domain);
                    io.github.somilkhan.instaeclipse2.utils.core.CommonUtils.broadcastToInstagram(requireContext(), b);
                    loadAdsMenu();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private String[] startupTabNames() {
        return new String[]{
                getString(R.string.ig_dialog_extras_share_domain_off),
                getString(R.string.ig_nav_name_home),
                getString(R.string.ig_nav_name_reels),
                getString(R.string.ig_nav_name_messages),
                getString(R.string.ig_nav_name_search),
                getString(R.string.ig_nav_name_profile),
                getString(R.string.ig_nav_name_activity)};
    }

    /** Date format row: greyed out until "Show exact dates" is on (#265). */
    private FeatureItem timestampFormatItem() {
        FeatureItem item = createClickable(R.drawable.ic_ui_timer, "#64D2FF",
                getString(R.string.ig_timestamp_format) + "  ·  " + timestampFormatName(localCache.getString("exactTimestampFormat", "")),
                this::showTimestampFormatDialog);
        item.requiresAnyOf = Arrays.asList("exactTimestamps");
        return item;
    }

    private String timestampFormatName(String pattern) {
        String sample = io.github.somilkhan.instaeclipse2.utils.text.TimestampFormat.format(pattern, new java.util.Date(), java.util.Locale.getDefault());
        return pattern.isEmpty() ? getString(R.string.ig_timestamp_format_default) + "  ·  " + sample : sample;
    }

    /** Presets shown as today's date in that format, plus a custom pattern with a live preview. */
    private void showTimestampFormatDialog() {
        String[] presets = io.github.somilkhan.instaeclipse2.utils.text.TimestampFormat.PRESETS;
        String current = localCache.getString("exactTimestampFormat", "");
        String[] rows = new String[presets.length + 1];
        int checked = presets.length;
        for (int i = 0; i < presets.length; i++) {
            rows[i] = timestampFormatName(presets[i]);
            if (presets[i].equals(current)) checked = i;
        }
        rows[presets.length] = checked == presets.length
                ? getString(R.string.ig_timestamp_format_custom) + "  ·  " + timestampFormatName(current)
                : getString(R.string.ig_timestamp_format_custom);
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.ig_timestamp_format)
                .setSingleChoiceItems(rows, checked, (d, which) -> {
                    d.dismiss();
                    if (which == presets.length) showCustomTimestampFormat();
                    else saveTimestampFormat(presets[which]);
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void showCustomTimestampFormat() {
        android.content.Context c = requireContext();
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        android.widget.LinearLayout box = new android.widget.LinearLayout(c);
        box.setOrientation(android.widget.LinearLayout.VERTICAL);
        box.setPadding(pad, pad / 2, pad, 0);
        final android.widget.EditText input = new android.widget.EditText(c);
        input.setSingleLine(true);
        String current = localCache.getString("exactTimestampFormat", "");
        input.setText(current.isEmpty() ? "yyyy-MM-dd HH:mm:ss" : current);
        final android.widget.TextView preview = new android.widget.TextView(c);
        preview.setPadding(0, pad / 2, 0, 0);
        preview.setTextSize(16);
        box.addView(input);
        box.addView(preview);
        Runnable update = () -> {
            String p = input.getText().toString();
            preview.setText(io.github.somilkhan.instaeclipse2.utils.text.TimestampFormat.isValid(p) && !p.isEmpty()
                    ? io.github.somilkhan.instaeclipse2.utils.text.TimestampFormat.format(p, new java.util.Date(), java.util.Locale.getDefault())
                    : getString(R.string.ig_timestamp_format_invalid));
        };
        input.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int n) {}
            public void onTextChanged(CharSequence s, int a, int b, int n) {}
            public void afterTextChanged(android.text.Editable s) { update.run(); }
        });
        update.run();
        new MaterialAlertDialogBuilder(c)
                .setTitle(R.string.ig_timestamp_format_custom)
                .setMessage(R.string.ig_timestamp_format_custom_hint)
                .setView(box)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    String p = input.getText().toString().trim();
                    if (!io.github.somilkhan.instaeclipse2.utils.text.TimestampFormat.isValid(p)) {
                        io.github.somilkhan.instaeclipse2.utils.toast.IeToast.makeText(c, R.string.ig_timestamp_format_invalid,
                                android.widget.Toast.LENGTH_SHORT).show();
                        return;
                    }
                    saveTimestampFormat(p);
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void saveTimestampFormat(String pattern) {
        localCache.edit().putString("exactTimestampFormat", pattern).commit();
        makeLocalCacheWorldReadable();
        Intent b = new Intent("io.github.somilkhan.instaeclipse2.ACTION_UPDATE_PREF_STRING");
        b.putExtra("key", "exactTimestampFormat");
        b.putExtra("value", pattern);
        io.github.somilkhan.instaeclipse2.utils.core.CommonUtils.broadcastToInstagram(requireContext(), b);
        loadFeedMenu();
    }

    private String startupTabLabel() {
        int i = Arrays.asList(io.github.somilkhan.instaeclipse2.mods.ui.StartupTabHook.TABS).indexOf(localCache.getString("startupTab", ""));
        return getString(R.string.ig_dialog_extras_startup_tab) + "  ·  " + startupTabNames()[Math.max(i, 0)];
    }

    /** Which tab Instagram opens on (saved as the "startupTab" string pref). */
    private void showStartupTabDialog() {
        String[] tabs = io.github.somilkhan.instaeclipse2.mods.ui.StartupTabHook.TABS;
        int current = Math.max(Arrays.asList(tabs).indexOf(localCache.getString("startupTab", "")), 0);
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.ig_dialog_extras_startup_tab)
                .setSingleChoiceItems(startupTabNames(), current, (d, which) -> {
                    localCache.edit().putString("startupTab", tabs[which]).commit();
                    makeLocalCacheWorldReadable();
                    Intent b = new Intent("io.github.somilkhan.instaeclipse2.ACTION_UPDATE_PREF_STRING");
                    b.putExtra("key", "startupTab");
                    b.putExtra("value", tabs[which]);
                    io.github.somilkhan.instaeclipse2.utils.core.CommonUtils.broadcastToInstagram(requireContext(), b);
                    d.dismiss();
                    loadNavigationMenu();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void saveTabOrder(String value) {
        localCache.edit().putString("navTabOrder", value).commit();
        makeLocalCacheWorldReadable();
        Intent b = new Intent("io.github.somilkhan.instaeclipse2.ACTION_UPDATE_PREF_STRING");
        b.putExtra("key", "navTabOrder");
        b.putExtra("value", value);
        io.github.somilkhan.instaeclipse2.utils.core.CommonUtils.broadcastToInstagram(requireContext(), b);
    }

    private FeatureItem createSwitchLockedByExtreme(String title, String prefKey) {
        FeatureItem item = createSwitch(title, prefKey);
        item.disabledWhenTrue = "isExtremeMode";
        return item;
    }

    private FeatureItem createSwitchLockedByExtreme(int iconRes, String accentHex, String title, String prefKey) {
        FeatureItem item = createSwitchLockedByExtreme(title, prefKey);
        item.iconRes = iconRes;
        item.accentColor = Color.parseColor(accentHex);
        return item;
    }

    private void loadInteractionsMenu() {
        showMenu(getString(R.string.menu_likes_comments), buildInteractionsDefs());
        currentMenu = "interactions";
    }

    private List<Object> buildInteractionsDefs() {
        List<Object> defs = new ArrayList<>();

        defs.add(getString(R.string.feat_features));
        defs.add(Arrays.asList(
                createSwitch(R.drawable.ic_ui_heart, A_SOCIAL, getString(R.string.ig_dialog_misc_disable_double_tap_like), "disableDoubleTapLike"),
                createSwitch(R.drawable.ic_ui_heart, A_SOCIAL, getString(R.string.ig_dialog_misc_like_undo), "likeUndo"),
                createSwitch(R.drawable.ic_ui_content_copy, A_SOCIAL, getString(R.string.ig_dialog_misc_copy_comment), "enableCopyComment"),
                createSwitch(R.drawable.ic_ui_search, A_SOCIAL, getString(R.string.ig_dialog_misc_comment_search), "commentSearch"),
                createSwitch(R.drawable.ic_ui_content_copy, A_SOCIAL, getString(R.string.ig_dialog_misc_copy_caption), "enableCaptionCopy")
        ));

        addCatalog(defs, io.github.somilkhan.instaeclipse2.utils.feature.FeatureCatalog.S_LIKES, A_SOCIAL);
        return defs;
    }

    /** Catalog switches of {@code section} under a "More" header; same entries as the in-Instagram menu. */
    private void addCatalog(List<Object> defs, String section, String accentHex) {
        List<FeatureItem> items = new ArrayList<>();
        for (io.github.somilkhan.instaeclipse2.utils.feature.FeatureCatalog.Entry e : io.github.somilkhan.instaeclipse2.utils.feature.FeatureCatalog.section(section)) {
            if (e.type != io.github.somilkhan.instaeclipse2.utils.feature.FeatureCatalog.Type.BOOL) continue; // value rows are edited in Instagram's menu
            FeatureItem item = e.parent == null
                    ? createSwitch(e.icon, accentHex, getString(e.label), e.key)
                    : createSwitchWithDependency(e.icon, accentHex, getString(e.label), e.key, e.parent);
            if (e.summary != 0) item.subtitle = getString(e.summary);
            item.isNew = e.isNew();
            items.add(item);
        }
        if (items.isEmpty()) return;
        defs.add(getString(R.string.cat_more_options));
        defs.add(items);
    }

    private List<Object> buildGesturesDefs() {
        List<Object> defs = new ArrayList<>();
        addCatalog(defs, io.github.somilkhan.instaeclipse2.utils.feature.FeatureCatalog.S_GESTURES, A_SOCIAL);
        return defs;
    }

    private void loadGesturesMenu() {
        showMenu(getString(R.string.cat_section_gestures), buildGesturesDefs());
        currentMenu = "gestures";
    }

    private void loadProfilesMenu() {
        showMenu(getString(R.string.menu_profiles), buildProfilesDefs());
        currentMenu = "profiles";
    }

    private List<Object> buildProfilesDefs() {
        List<Object> defs = new ArrayList<>();

        defs.add(getString(R.string.feat_features));
        defs.add(Arrays.asList(
                createSwitch(R.drawable.ic_ui_notification, A_SOCIAL, getString(R.string.ig_dialog_misc_profile_follows_label), "profileFollowsYouLabel"),
                createSwitch(R.drawable.ic_ui_notification, A_SOCIAL, getString(R.string.ig_dialog_fancy_bio_font), "fancyBioFont"),
                createSwitch(R.drawable.ic_ui_block, A_SOCIAL, getString(R.string.ig_dialog_hide_threads_button), "hideThreadsButton"),
                createSwitch(R.drawable.ic_ui_notification, A_SOCIAL, getString(R.string.ig_dialog_misc_show_follower_toast), "showFollowerToast"),
                createSwitch(R.drawable.ic_ui_download, A_SOCIAL, getString(R.string.ig_dialog_misc_follow_export), "followListExport"),
                createSwitch(R.drawable.ic_ui_eye, A_SOCIAL, getString(R.string.ig_feat_followers_history), "followersHistory"),
                createSwitch(R.drawable.ic_ui_save, A_SOCIAL, getString(R.string.ig_saved_on_profile), "savedOnProfile")
        ));

        addCatalog(defs, io.github.somilkhan.instaeclipse2.utils.feature.FeatureCatalog.S_PROFILES, A_SOCIAL);
        return defs;
    }

    private void loadAppMenu() {
        showMenu(getString(R.string.menu_app), buildAppDefs());
        currentMenu = "app";
    }

    private List<Object> buildAppDefs() {
        List<Object> defs = new ArrayList<>();

        defs.add(getString(R.string.feat_features));
        defs.add(Arrays.asList(
                createExtrasSwitch("#0A84FF", "unlimitedAccounts"),
                createExtrasSwitch("#0A84FF", "fixNotificationRegistration"),
                createSwitch(R.drawable.ic_ui_notification, "#0A84FF", getString(R.string.ig_dialog_misc_show_feature_toasts), "showFeatureToasts"),
                safePacingSwitch()
        ));

        // Auto-clear cache (mirrors the in-IG dialog's Tools section).
        defs.add(getString(R.string.ig_dialog_section_auto_clear_cache));
        defs.add(Arrays.asList(
                createSwitch(R.drawable.ic_ui_timer, "#FF9F0A", getString(R.string.ig_dialog_auto_clear_cache), "autoClearCache"),
                createClickable(R.drawable.ic_ui_folder, "#FF9F0A",
                        getString(R.string.ig_dialog_auto_clear_cache_size, localCache.getInt("autoClearCacheSizeMb", 100)),
                        this::pickAutoClearSize)
        ));

        // Crash reports: Instagram hands each crash to the companion, which saves it here.
        String crashPath = localCache.getString(io.github.somilkhan.instaeclipse2.utils.crash.CrashReportProvider.PREF_PATH, "");
        FeatureItem crashSwitch = createSwitch(R.drawable.ic_ui_shield, "#FF453A", getString(R.string.ie_crash_reports), "crashReports");
        crashSwitch.subtitle = getString(R.string.ie_crash_reports_hint);
        defs.add(getString(R.string.ie_crash_reports_section));
        defs.add(Arrays.asList(
                crashSwitch,
                createClickable(R.drawable.ic_ui_folder, "#FF453A",
                        crashPath.isEmpty() ? getString(R.string.ie_crash_folder_default)
                                : getString(R.string.feat_downloader_selected, crashPath),
                        () -> crashDirPickerLauncher.launch(null)),
                createClickable(R.drawable.ic_ui_delete, "#FF453A", getString(R.string.ie_crash_folder_reset), this::resetCrashFolder)
        ));

        // Clone apps: each one is trusted only after the user approves its signing key here.
        List<String> clones = io.github.somilkhan.instaeclipse2.utils.ipc.CloneTrust.installedClones(requireContext());
        if (!clones.isEmpty()) {
            List<FeatureItem> rows = new ArrayList<>();
            for (String pkg : clones) {
                boolean trusted = io.github.somilkhan.instaeclipse2.utils.ipc.CloneTrust.isTrusted(requireContext(), pkg);
                FeatureItem row = createClickable(R.drawable.ic_ui_shield, trusted ? "#30D158" : "#FF9F0A",
                        appLabel(pkg), () -> showCloneTrustDialog(pkg));
                row.subtitle = getString(trusted ? R.string.ie_clone_trusted : R.string.ie_clone_not_trusted, pkg);
                rows.add(row);
            }
            defs.add(getString(R.string.ie_clone_section));
            defs.add(rows);
            defs.add(getString(R.string.ie_clone_hint));
        }

        return defs;
    }

    private String appLabel(String pkg) {
        try {
            android.content.pm.PackageManager pm = requireContext().getPackageManager();
            return String.valueOf(pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)));
        } catch (Exception e) { return pkg; }
    }

    private void showCloneTrustDialog(String pkg) {
        Context ctx = requireContext();
        boolean trusted = io.github.somilkhan.instaeclipse2.utils.ipc.CloneTrust.isTrusted(ctx, pkg);
        String sha = io.github.somilkhan.instaeclipse2.utils.ipc.CloneTrust.signerSha256(ctx, pkg);
        MaterialAlertDialogBuilder b = new MaterialAlertDialogBuilder(ctx)
                .setTitle(appLabel(pkg))
                .setMessage(getString(R.string.ie_clone_dialog, pkg,
                        io.github.somilkhan.instaeclipse2.utils.ipc.CloneTrust.pretty(sha)))
                .setNegativeButton(android.R.string.cancel, null);
        if (trusted) {
            b.setPositiveButton(R.string.ie_clone_untrust, (d, w) -> {
                io.github.somilkhan.instaeclipse2.utils.ipc.CloneTrust.untrust(ctx, pkg);
                if ("app".equals(currentMenu)) loadAppMenu();
            });
        } else if (sha != null) {
            b.setPositiveButton(R.string.ie_clone_trust, (d, w) -> {
                boolean ok = io.github.somilkhan.instaeclipse2.utils.ipc.CloneTrust.trust(ctx, pkg);
                io.github.somilkhan.instaeclipse2.utils.toast.IeToast.makeText(ctx,
                        getString(ok ? R.string.ie_clone_trusted_toast : R.string.ie_clone_trust_failed), Toast.LENGTH_LONG).show();
                if ("app".equals(currentMenu)) loadAppMenu();
            });
        }
        b.show();
    }

    private void resetCrashFolder() {
        // Give the folder grant back (unless downloads still use it); it used to be kept forever
        // and count against the per-app limit of persisted grants.
        io.github.somilkhan.instaeclipse2.utils.download.SafGrants.releaseReplaced(requireContext().getContentResolver(),
                localCache.getString(io.github.somilkhan.instaeclipse2.utils.crash.CrashReportProvider.PREF_URI, ""),
                null, localCache.getString("downloaderCustomUri", ""));
        localCache.edit()
                .remove(io.github.somilkhan.instaeclipse2.utils.crash.CrashReportProvider.PREF_URI)
                .remove(io.github.somilkhan.instaeclipse2.utils.crash.CrashReportProvider.PREF_PATH)
                .commit();
        if ("app".equals(currentMenu)) loadAppMenu();
    }

    private void openInstagram() {
        Intent launch = requireContext().getPackageManager()
                .getLaunchIntentForPackage(io.github.somilkhan.instaeclipse2.utils.core.CommonUtils.IG_PACKAGE_NAME);
        if (launch != null) startActivity(launch);
        else io.github.somilkhan.instaeclipse2.utils.toast.IeToast.makeText(requireContext(),
                getString(R.string.not_installed_instagram), Toast.LENGTH_SHORT).show();
    }

    /** Saves a string setting locally and pushes it to Instagram. */
    private void putStringPref(String key, String value) {
        localCache.edit().putString(key, value).commit();
        makeLocalCacheWorldReadable();
        Intent b = new Intent("io.github.somilkhan.instaeclipse2.ACTION_UPDATE_PREF_STRING");
        b.putExtra("key", key);
        b.putExtra("value", value);
        io.github.somilkhan.instaeclipse2.utils.core.CommonUtils.broadcastToInstagram(requireContext(), b);
    }

    /** Saves a boolean setting locally (outside the staged Save flow) and pushes it to Instagram. */
    private void putBoolPref(String key, boolean value) {
        stagedChanges.remove(key);
        localCache.edit().putBoolean(key, value).commit();
        makeLocalCacheWorldReadable();
        Intent b = new Intent("io.github.somilkhan.instaeclipse2.ACTION_UPDATE_PREF");
        b.putExtra("key", key);
        b.putExtra("value", value);
        io.github.somilkhan.instaeclipse2.utils.core.CommonUtils.broadcastToInstagram(requireContext(), b);
    }

    // ── Piko ports (batch 2): pickers ──────────────────────────────────────────

    private String countOrNone(String csv) {
        int n = io.github.somilkhan.instaeclipse2.mods.piko.StoryTrayFilter.parseCsv(csv).size();
        return n == 0 ? getString(R.string.ig_feat_any) : String.valueOf(n);
    }

    private FeatureItem likeAnimationItem() {
        String v = localCache.getString("likeAnimation", io.github.somilkhan.instaeclipse2.mods.piko.LikeAnimations.RANDOM);
        String label = io.github.somilkhan.instaeclipse2.mods.piko.LikeAnimations.RANDOM.equals(v)
                ? getString(R.string.ig_feat_like_animation_random) : io.github.somilkhan.instaeclipse2.mods.piko.LikeAnimations.label(v);
        FeatureItem item = createClickable(R.drawable.ic_ui_sparkle, "#64D2FF", getString(R.string.ig_feat_like_animation_pick) + "  ·  " + label,
                this::pickLikeAnimation);
        item.requiresAnyOf = Arrays.asList("customLikeAnimation");
        return item;
    }

    private void pickLikeAnimation() {
        String[] known = io.github.somilkhan.instaeclipse2.mods.piko.LikeAnimations.KNOWN;
        String[] values = new String[known.length + 1];
        String[] labels = new String[known.length + 1];
        values[0] = io.github.somilkhan.instaeclipse2.mods.piko.LikeAnimations.RANDOM;
        labels[0] = getString(R.string.ig_feat_like_animation_random);
        for (int i = 0; i < known.length; i++) {
            values[i + 1] = known[i];
            labels[i + 1] = io.github.somilkhan.instaeclipse2.mods.piko.LikeAnimations.label(known[i]);
        }
        int sel = Math.max(0, Arrays.asList(values).indexOf(localCache.getString("likeAnimation", values[0])));
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.ig_feat_like_animation_pick)
                .setSingleChoiceItems(labels, sel, (d, which) -> {
                    putStringPref("likeAnimation", values[which]);
                    d.dismiss();
                    loadFeedMenu();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void pickStoryFilterTypes() {
        pickCsvSet(R.string.ig_feat_story_filter_types, io.github.somilkhan.instaeclipse2.mods.piko.StoryTrayFilter.REEL_TYPES, "storyFilterTypes");
    }

    private void pickCsvSet(int titleRes, String[] choices, String key) {
        java.util.Set<String> current = io.github.somilkhan.instaeclipse2.mods.piko.StoryTrayFilter.parseCsv(localCache.getString(key, ""));
        boolean[] checked = new boolean[choices.length];
        for (int i = 0; i < choices.length; i++) checked[i] = current.contains(choices[i]);
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(titleRes)
                .setMultiChoiceItems(choices, checked, (d, which, on) -> checked[which] = on)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    List<String> picked = new ArrayList<>();
                    for (int i = 0; i < choices.length; i++) if (checked[i]) picked.add(choices[i]);
                    putStringPref(key, io.github.somilkhan.instaeclipse2.mods.piko.StoryTrayFilter.toCsv(picked));
                    loadStoriesMenu();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void pickStoryRingSize() {
        final int[] values = {40, 60, 80, 100, 120, 140, 160};
        int current = io.github.somilkhan.instaeclipse2.mods.piko.StoryRingSize.clamp(localCache.getInt("storyRingSizeDp",
                io.github.somilkhan.instaeclipse2.mods.piko.StoryRingSize.DEFAULT_DP));
        String[] labels = new String[values.length];
        int sel = 3;
        for (int i = 0; i < values.length; i++) {
            labels[i] = values[i] + "%";
            if (values[i] == current) sel = i;
        }
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.ig_feat_story_ring_size_value)
                .setMessage(R.string.ig_feat_restart_needed)
                .setSingleChoiceItems(labels, sel, (d, which) -> {
                    putIntPref("storyRingSizeDp", values[which]);
                    d.dismiss();
                    loadStoriesMenu();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private FeatureItem externalPackageItem() {
        String pkg = localCache.getString("externalDownloaderPackage", "");
        FeatureItem item = createClickable(R.drawable.ic_ui_download, "#FF9F0A", getString(R.string.ig_feat_external_downloader_pkg) + "  ·  "
                + (pkg.isEmpty() ? getString(R.string.ig_feat_any) : pkg),
                () -> editStringPref(R.string.ig_feat_external_downloader_pkg, R.string.ig_feat_external_downloader_pkg_hint,
                        "externalDownloaderPackage", this::loadPostMenuMenu));
        item.requiresAnyOf = Arrays.asList("externalDownloader");
        return item;
    }

    /** One-line text setting (usernames list or package name). */
    private void editStringPref(int titleRes, int hintRes, String key, Runnable reload) {
        final android.widget.EditText input = new android.widget.EditText(requireContext());
        input.setSingleLine(true);
        input.setHint(hintRes);
        input.setText(localCache.getString(key, ""));
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        android.widget.FrameLayout box = new android.widget.FrameLayout(requireContext());
        box.setPadding(pad, pad / 2, pad, 0);
        box.addView(input);
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(titleRes)
                .setView(box)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    String v = input.getText().toString().trim();
                    putStringPref(key, v);
                    reload.run();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    // ── Focus Lock (Piko port): Extreme Mode with an end time ──────────────────

    private long focusLockLeft() {
        return io.github.somilkhan.instaeclipse2.utils.feature.FocusLock.until(localCache.getString("focusLockUntil", ""))
                - System.currentTimeMillis();
    }

    /** A finished lock releases Extreme Mode (the chosen switches stay as they are). */
    private void expireFocusLockLocal() {
        if (!io.github.somilkhan.instaeclipse2.utils.feature.FocusLock.isExpired(
                localCache.getString("focusLockUntil", ""), System.currentTimeMillis())) return;
        putStringPref("focusLockUntil", "");
        putBoolPref("isExtremeMode", false);
    }

    private FeatureItem focusLockItem() {
        long left = focusLockLeft();
        boolean locked = getCurrentState("isExtremeMode") && left > 0;
        String title = getString(R.string.ig_focus_lock) + (locked ? "  ·  " + getString(R.string.ig_focus_lock_active,
                io.github.somilkhan.instaeclipse2.utils.feature.FocusLock.format(left)) : "");
        return createClickable(R.drawable.ic_ui_timer, "#FF9F0A", title, this::showFocusLockDialog);
    }

    private void showFocusLockDialog() {
        expireFocusLockLocal();
        if (getCurrentState("isExtremeMode")) {
            long left = focusLockLeft();
            if (left > 0) io.github.somilkhan.instaeclipse2.utils.toast.IeToast.makeText(requireContext(), getString(R.string.ig_focus_lock_locked_toast,
                    io.github.somilkhan.instaeclipse2.utils.feature.FocusLock.format(left)), Toast.LENGTH_SHORT).show();
            return;
        }
        boolean any = false;
        for (String k : Arrays.asList("disableStories", "disableFeed", "disableReels", "disableReelsExceptDM", "disableExplore", "disableComments"))
            if (getCurrentState(k)) { any = true; break; }
        if (!any) {
            io.github.somilkhan.instaeclipse2.utils.toast.IeToast.makeText(requireContext(), getString(R.string.ig_focus_lock_none), Toast.LENGTH_SHORT).show();
            return;
        }
        long[] durations = io.github.somilkhan.instaeclipse2.utils.feature.FocusLock.DURATIONS_MS;
        String[] labels = new String[durations.length];
        for (int i = 0; i < durations.length; i++) labels[i] = io.github.somilkhan.instaeclipse2.utils.feature.FocusLock.format(durations[i]);
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.ig_focus_lock_pick)
                .setItems(labels, (d, which) -> new MaterialAlertDialogBuilder(requireContext())
                        .setTitle(R.string.ig_focus_lock)
                        .setMessage(getString(R.string.ig_focus_lock_confirm, labels[which]))
                        .setPositiveButton(R.string.ig_focus_lock_start, (d2, w2) -> {
                            commitStagedChanges(); // the switches the user picked, before they lock
                            putStringPref("focusLockUntil", io.github.somilkhan.instaeclipse2.utils.feature.FocusLock.endFor(
                                    System.currentTimeMillis(), durations[which]));
                            putBoolPref("isDistractionFree", true);
                            putBoolPref("isExtremeMode", true);
                            loadDistractionMenu();
                        })
                        .setNegativeButton(R.string.ig_dialog_cancel, null)
                        .show())
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    /** Saves an int setting locally and pushes it to Instagram. */
    private void putIntPref(String key, int value) {
        localCache.edit().putInt(key, value).commit();
        makeLocalCacheWorldReadable();
        Intent b = new Intent("io.github.somilkhan.instaeclipse2.ACTION_UPDATE_PREF_INT");
        b.putExtra("key", key);
        b.putExtra("value", value);
        io.github.somilkhan.instaeclipse2.utils.core.CommonUtils.broadcastToInstagram(requireContext(), b);
    }

    private void pickAutoClearSize() {
        // Same reachable presets as the in-IG dialog (IG's real cache is small).
        final int[] values = {50, 100, 200, 500};
        int current = localCache.getInt("autoClearCacheSizeMb", 100);
        String[] labels = new String[values.length];
        int sel = 0;
        for (int i = 0; i < values.length; i++) {
            labels[i] = values[i] + " MB";
            if (values[i] == current) sel = i;
        }
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(getString(R.string.ig_dialog_section_auto_clear_cache))
                .setSingleChoiceItems(labels, sel, (dialog, which) -> {
                    putIntPref("autoClearCacheSizeMb", values[which]);
                    dialog.dismiss();
                    loadAppMenu();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    /** Lock (Privacy). Companion app only toggles the persisted flags — the passcode itself is set
     *  from inside Instagram (the module has no passcode field here). */
    private void loadLockMenu() {
        showMenu(getString(R.string.ig_dialog_misc_lock_section), buildLockDefs());
        currentMenu = "lock";
    }

    private List<Object> buildLockDefs() {
        List<Object> defs = new ArrayList<>();

        defs.add(getString(R.string.feat_features));
        defs.add(Arrays.asList(
                createSwitch(R.drawable.ic_ui_shield, "#5E5CE6", getString(R.string.ig_dialog_misc_lock_dms), "lockDirectMessages"),
                createSwitch(R.drawable.ic_ui_shield, "#5E5CE6", getString(R.string.ig_dialog_misc_lock_dms_always), "lockDirectAlways"),
                createSwitch(R.drawable.ic_ui_shield, "#5E5CE6", getString(R.string.ig_dialog_misc_lock_whole_app), "lockWholeApp"),
                createSwitch(R.drawable.ic_ui_shield, "#5E5CE6", getString(R.string.ig_locked_coll_setting), "lockSavedCollections"),
                createSwitch(R.drawable.ic_ui_shield, "#5E5CE6", getString(R.string.ig_dialog_misc_lock_fingerprint), "lockUseFingerprint")
        ));

        // The passcode is set from inside Instagram (stored hashed in IG's own prefs), so the app
        // only points there; tapping opens Instagram.
        defs.add(Arrays.asList(
                createTool(R.drawable.ic_ui_shield, "#5E5CE6", getString(R.string.ig_dialog_misc_lock_dms_set),
                        getString(R.string.lock_code_set_in_ig), this::openInstagram)
        ));

        return defs;
    }

    /** Hide Specific Chats (Privacy). The companion app toggles the feature; hiding/unhiding a
     *  specific chat is done from inside Instagram. */
    private void loadHideChatsMenu() {
        showMenu(getString(R.string.ig_hide_chats_title), buildHideChatsDefs());
        currentMenu = "hidechats";
    }

    private List<Object> buildHideChatsDefs() {
        List<Object> defs = new ArrayList<>();

        defs.add(getString(R.string.feat_features));
        defs.add(Arrays.asList(
                createSwitch(R.drawable.ic_ui_eye_off, "#5E5CE6", getString(R.string.ig_dialog_misc_hide_chats), "hideSpecificChats"),
                createSwitch(R.drawable.ic_ui_eye_off, "#5E5CE6", getString(R.string.ie_show_hide_button), "showHideChatButton")
        ));

        // Note: hiding/unhiding a specific chat is done from inside Instagram.

        return defs;
    }

    private void loadLocationMenu() {
        showMenu(getString(R.string.ig_dialog_section_location), buildLocationDefs());
        currentMenu = "location";
    }

    private List<Object> buildLocationDefs() {
        List<Object> defs = new ArrayList<>();

        defs.add(getString(R.string.feat_features));
        defs.add(Arrays.asList(createSwitch(R.drawable.ic_ui_pin, "#FFD60A", getString(R.string.ig_dialog_location_spoof_enable), "spoofLocation")));

        double lat = 0.0, lng = 0.0;
        try { lat = Double.parseDouble(localCache.getString("spoofLat", "0")); } catch (Throwable ignored) {}
        try { lng = Double.parseDouble(localCache.getString("spoofLng", "0")); } catch (Throwable ignored) {}
        String label = localCache.getString("spoofLabel", "");
        String place = !io.github.somilkhan.instaeclipse2.mods.location.LocationPresets.valid(lat, lng)
                ? getString(R.string.ig_dialog_location_unset)
                : !label.isEmpty() ? label : io.github.somilkhan.instaeclipse2.mods.location.LocationPresets.coords(lat, lng);

        final double curLat = lat, curLng = lng;
        defs.add(getString(R.string.ig_dialog_location_current_title));
        defs.add(Arrays.asList(createNav(R.drawable.ic_ui_search, "#FFD60A", place, () -> {
            Intent i = new Intent(requireContext(), LocationPickerActivity.class);
            i.putExtra(LocationPickerActivity.EXTRA_LAT, curLat);
            i.putExtra(LocationPickerActivity.EXTRA_LNG, curLng);
            locationPickerLauncher.launch(i);
        })));

        List<io.github.somilkhan.instaeclipse2.mods.location.LocationPresets.Preset> recent =
                io.github.somilkhan.instaeclipse2.mods.location.LocationPresets.parse(localCache.getString("spoofRecent", ""));
        if (!recent.isEmpty()) {
            List<FeatureItem> rows = new ArrayList<>();
            for (io.github.somilkhan.instaeclipse2.mods.location.LocationPresets.Preset p : recent) {
                rows.add(createNav(R.drawable.ic_ui_timer, "#FFD60A", p.title(), () -> {
                    io.github.somilkhan.instaeclipse2.mods.location.LocationPresets.applyFromCompanion(requireContext(), p);
                    io.github.somilkhan.instaeclipse2.utils.toast.IeToast.makeText(requireContext(), R.string.ig_dialog_location_applied, Toast.LENGTH_SHORT).show();
                    loadLocationMenu();
                }));
            }
            defs.add(getString(R.string.ig_dialog_location_recent));
            defs.add(rows);
        }

        return defs;
    }

    private void loadThemeMenu() {
        showMenu(getString(R.string.theme_title), buildThemeDefs());
        currentMenu = "theme";
    }

    private List<Object> buildThemeDefs() {
        List<Object> defs = new ArrayList<>();

        defs.add(getString(R.string.theme_section_colors));
        defs.add(Arrays.asList(
                createSwitch(R.drawable.ic_ui_palette, "#FF375F", getString(R.string.theme_enable), "customThemeEnabled"),
                createClickable(R.drawable.ic_ui_palette, "#FF375F", getString(R.string.theme_customize), () ->
                        themeCustomizerLauncher.launch(new Intent(requireContext(), ThemeCustomizerActivity.class))),
                // Follows the phone's mode, like the customizer and the in-IG dialog.
                isNightMode()
                        ? createClickable(R.drawable.ic_ui_palette, "#FF375F",
                                getString(R.string.theme_dark_mode) + ": " + darkModeLabel(localCache.getInt("themePresetId", 1)),
                                this::pickDarkModeTheme)
                        : createClickable(R.drawable.ic_ui_palette, "#FF375F",
                                getString(R.string.theme_light_mode) + ": " + lightModeLabel(localCache.getInt("themeLightPresetId", -1)),
                                this::pickLightModeTheme)
        ));

        // Fonts & Emoji now live under Custom Theme (mirrors the in-IG dialog). File pickers run
        // inside Instagram; here the companion app only toggles the flags.
        defs.add(getString(R.string.theme_section_fonts));
        defs.add(Arrays.asList(
                createSwitch(R.drawable.ic_ui_palette, "#FF375F", getString(R.string.ig_dialog_misc_custom_font), "customFontEnabled"),
                createSwitch(R.drawable.ic_ui_palette, "#FF375F", getString(R.string.ig_dialog_misc_custom_emoji), "customEmojiEnabled")
        ));
        // Note: font & emoji files are picked from inside Instagram.

        return defs;
    }

    private String lightModeLabel(int value) {
        if (value == 0) return getString(R.string.theme_light_same);
        if (value == -1) return getString(R.string.theme_light_stock);
        return io.github.somilkhan.instaeclipse2.mods.ui.theme.ThemePresets.getDisplayName(requireContext(), value);
    }

    private boolean isNightMode() {
        return (getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                == android.content.res.Configuration.UI_MODE_NIGHT_YES;
    }

    private String darkModeLabel(int value) {
        if (value == 0) return getString(R.string.theme_section_custom);
        return io.github.somilkhan.instaeclipse2.mods.ui.theme.ThemePresets.getDisplayName(requireContext(), value);
    }

    /** Dark-mode theme: one of the dark presets, or the custom palette when that is in use. */
    private void pickDarkModeTheme() {
        int current = localCache.getInt("themePresetId", 1);
        int[] presets = io.github.somilkhan.instaeclipse2.ui.theme.CuratedPresets.filter(
                io.github.somilkhan.instaeclipse2.mods.ui.theme.ThemePresets.darkModeChoices(), current);
        final int[] values;
        if (current == 0) {
            values = new int[presets.length + 1];
            System.arraycopy(presets, 0, values, 1, presets.length);
        } else {
            values = presets;
        }
        String[] labels = new String[values.length];
        int sel = 0;
        for (int i = 0; i < values.length; i++) {
            labels[i] = darkModeLabel(values[i]);
            if (values[i] == current) sel = i;
        }
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(getString(R.string.theme_dark_mode))
                .setSingleChoiceItems(labels, sel, (dialog, which) -> {
                    putIntPref("themePresetId", values[which]);
                    dialog.dismiss();
                    loadThemeMenu();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    /** Light-mode behaviour of the custom theme (#251). */
    private void pickLightModeTheme() {
        int current = localCache.getInt("themeLightPresetId", -1);
        final int[] values = io.github.somilkhan.instaeclipse2.ui.theme.CuratedPresets.filter(
                io.github.somilkhan.instaeclipse2.mods.ui.theme.ThemePresets.lightModeChoices(), current);
        String[] labels = new String[values.length];
        int sel = 0;
        for (int i = 0; i < values.length; i++) {
            labels[i] = lightModeLabel(values[i]);
            if (values[i] == current) sel = i;
        }
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(getString(R.string.theme_light_mode))
                .setSingleChoiceItems(labels, sel, (dialog, which) -> {
                    int value = values[which];
                    SharedPreferences.Editor ed = localCache.edit();
                    ed.putInt("themeLightPresetId", value);
                    ed.commit();
                    makeLocalCacheWorldReadable();

                    Intent b = new Intent("io.github.somilkhan.instaeclipse2.ACTION_UPDATE_PREF_INT");
                    b.putExtra("key", "themeLightPresetId");
                    b.putExtra("value", value);
                    io.github.somilkhan.instaeclipse2.utils.core.CommonUtils.broadcastToInstagram(requireContext(), b);

                    dialog.dismiss();
                    loadThemeMenu();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private String qualityLabel(int h) {
        if (h == 360) return getString(R.string.ig_dialog_quality_360);
        if (h == 480) return getString(R.string.ig_dialog_quality_480);
        if (h == 720) return getString(R.string.ig_dialog_quality_720);
        if (h == 1080) return getString(R.string.ig_dialog_quality_1080);
        if (h == Integer.MAX_VALUE) return getString(R.string.ig_dialog_quality_max);
        return getString(R.string.ig_dialog_quality_auto);
    }

    private void loadReelsMenu() {
        showMenu(getString(R.string.menu_reels), buildReelsDefs());
        currentMenu = "reels";
    }

    private void loadStoriesMenu() {
        showMenu(getString(R.string.menu_stories), buildStoriesDefs());
        currentMenu = "stories";
    }

    private List<Object> buildReelsDefs() {
        List<Object> defs = new ArrayList<>();
        int current = localCache.getInt("forceReelQuality", 0);

        defs.add(getString(R.string.ig_dialog_section_quality));
        defs.add(Arrays.asList(createClickable(R.drawable.ic_ui_movie, "#32D74B",
                getString(R.string.ig_dialog_quality_force_reels) + ": " + qualityLabel(current), () -> pickQuality(current))));

        defs.add(getString(R.string.ig_nav_name_reels));
        defs.add(Arrays.asList(
                createExtrasSwitch("#32D74B", "reelsAutoScroll"),
                createExtrasSwitch("#32D74B", "reelsLockScroll"),
                createSwitch(R.drawable.ic_ui_movie, "#32D74B", getString(R.string.ig_dialog_downloader_reel_scrubber), "forceReelScrubber"),
                createSwitch(R.drawable.ic_ui_movie, "#32D74B", getString(R.string.ig_dialog_reels_hold_left_slow), "holdLeftSlowMotion"),
                createSwitch(R.drawable.ic_ui_block, "#32D74B", getString(R.string.ig_dialog_misc_disable_repost), "disableRepost"),
                createSwitch(R.drawable.ic_ui_block, "#32D74B", getString(R.string.ig_feat_hide_reels_follow), "hideReelsFollowButton"),
                createSwitch(R.drawable.ic_ui_movie, "#32D74B", getString(R.string.ig_feat_resume_reels), "resumeReels")
        ));

        addCatalog(defs, io.github.somilkhan.instaeclipse2.utils.feature.FeatureCatalog.S_REELS, A_APPEARANCE);
        return defs;
    }

    private List<Object> buildStoriesDefs() {
        List<Object> defs = new ArrayList<>();
        defs.add(Arrays.asList(
                createSwitch(R.drawable.ic_ui_story_ring, "#32D74B", getString(R.string.ig_dialog_misc_disable_story_autoswipe), "disableStoryFlipping"),
                createSwitch(R.drawable.ic_ui_at, "#32D74B", getString(R.string.ig_dialog_misc_view_story_mentions), "enableStoryMentions"),
                createSwitch(R.drawable.ic_ui_link, "#32D74B", getString(R.string.ig_dialog_misc_story_links), "storyLinks"),
                createSwitch(R.drawable.ic_ui_info, "#32D74B", getString(R.string.ig_dialog_misc_story_info), "storyInfo"),
                createSwitch(R.drawable.ic_ui_search, "#32D74B", getString(R.string.ig_dialog_misc_viewer_search), "storyViewerSearch"),
                createSwitch(R.drawable.ic_ui_block, "#32D74B", getString(R.string.ig_feat_hide_story_follow), "hideStoryFollowButton"),
                createSwitch(R.drawable.ic_ui_story_ring, "#32D74B", getString(R.string.ig_feat_loop_stories), "loopStories")
        ));

        FeatureItem types = createClickable(R.drawable.ic_ui_tune, "#32D74B", getString(R.string.ig_feat_story_filter_types) + "  ·  "
                + countOrNone(localCache.getString("storyFilterTypes", "")), this::pickStoryFilterTypes);
        types.requiresAnyOf = Arrays.asList("filterStoryTray");
        FeatureItem users = createClickable(R.drawable.ic_ui_tune, "#32D74B", getString(R.string.ig_feat_story_filter_users) + "  ·  "
                + countOrNone(localCache.getString("storyFilterUsers", "")), () -> pickCsvSet(R.string.ig_feat_story_filter_users,
                io.github.somilkhan.instaeclipse2.mods.piko.StoryTrayFilter.USER_CHOICES, "storyFilterUsers"));
        users.requiresAnyOf = Arrays.asList("filterStoryTray");
        FeatureItem ring = createClickable(R.drawable.ic_ui_story_ring, "#32D74B", getString(R.string.ig_feat_story_ring_size_value) + "  ·  "
                + io.github.somilkhan.instaeclipse2.mods.piko.StoryRingSize.clamp(localCache.getInt("storyRingSizeDp",
                        io.github.somilkhan.instaeclipse2.mods.piko.StoryRingSize.DEFAULT_DP)) + "%", this::pickStoryRingSize);
        ring.requiresAnyOf = Arrays.asList("customStoryRingSize");
        defs.add(getString(R.string.ig_feat_filter_story_tray));
        defs.add(Arrays.asList(
                createSwitch(R.drawable.ic_ui_block, "#32D74B", getString(R.string.ig_feat_filter_story_tray), "filterStoryTray"),
                types, users,
                createSwitch(R.drawable.ic_ui_story_ring, "#32D74B", getString(R.string.ig_feat_story_ring_size), "customStoryRingSize"),
                ring
        ));

        return defs;
    }

    private void pickQuality(int current) {
        String[] labels = {
                getString(R.string.ig_dialog_quality_auto), getString(R.string.ig_dialog_quality_360),
                getString(R.string.ig_dialog_quality_480), getString(R.string.ig_dialog_quality_720),
                getString(R.string.ig_dialog_quality_1080), getString(R.string.ig_dialog_quality_max)
        };
        int[] values = {0, 360, 480, 720, 1080, Integer.MAX_VALUE};

        int sel = 0;
        for (int i = 0; i < values.length; i++) {
            if (values[i] == current) { sel = i; break; }
        }

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(getString(R.string.ig_dialog_quality_force_reels))
                .setSingleChoiceItems(labels, sel, (dialog, which) -> {
                    int value = values[which];
                    SharedPreferences.Editor ed = localCache.edit();
                    ed.putInt("forceReelQuality", value);
                    ed.commit();
                    makeLocalCacheWorldReadable();

                    Intent b = new Intent("io.github.somilkhan.instaeclipse2.ACTION_UPDATE_PREF_INT");
                    b.putExtra("key", "forceReelQuality");
                    b.putExtra("value", value);
                    io.github.somilkhan.instaeclipse2.utils.core.CommonUtils.broadcastToInstagram(requireContext(), b);

                    dialog.dismiss();
                    loadReelsMenu();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void loadDownloaderMenu() {
        showMenu(getString(R.string.ig_dialog_section_downloader), buildDownloaderDefs());
        currentMenu = "downloader";
    }

    private List<Object> buildDownloaderDefs() {
        List<Object> defs = new ArrayList<>();

        defs.add(getString(R.string.feat_features));
        defs.add(Arrays.asList(
                createMasterSwitch(getString(R.string.ig_dialog_enable_disable_all), Arrays.asList(
                        "enablePostDownload", "enableStoryDownload", "enableReelDownload", "enableProfileDownload"
                )),
                createSwitch(R.drawable.ic_ui_download, "#FF9F0A", getString(R.string.ig_dialog_downloader_posts), "enablePostDownload"),
                createSwitch(R.drawable.ic_ui_download, "#FF9F0A", getString(R.string.ig_dialog_downloader_stories), "enableStoryDownload"),
                createSwitch(R.drawable.ic_ui_download, "#FF9F0A", getString(R.string.ig_dialog_downloader_reels), "enableReelDownload"),
                createSwitch(R.drawable.ic_ui_download, "#FF9F0A", getString(R.string.ig_dialog_downloader_profiles), "enableProfileDownload")
        ));

        defs.add(getString(R.string.feat_options));
        defs.add(Arrays.asList(
                createSwitch(R.drawable.ic_ui_folder, "#FF9F0A", getString(R.string.ig_dialog_downloader_username_subfolder), "downloaderUsernameFolder"),
                createSwitch(R.drawable.ic_ui_timer, "#FF9F0A", getString(R.string.ig_dialog_downloader_add_timestamp), "downloaderAddTimestamp"),
                createSwitch(R.drawable.ic_ui_download, "#FF9F0A", getString(R.string.ig_dialog_downloader_voice), "enableVoiceDownload"),
                createSwitch(R.drawable.ic_ui_download, "#FF9F0A", getString(R.string.ig_dialog_downloader_dm_media), "enableDmMediaDownload"),
                createSwitch(R.drawable.ic_ui_download, "#FF9F0A", getString(R.string.ig_dialog_downloader_view_once), "enableViewOnceDownload"),
                createSwitch(R.drawable.ic_ui_download, "#FF9F0A", getString(R.string.ig_dialog_downloader_view_once_auto), "enableViewOnceAutoSave"),
                createSwitch(R.drawable.ic_ui_download, "#FF9F0A", getString(R.string.ig_dialog_downloader_offer_audio), "offerAudioDownload"),
                createSwitch(R.drawable.ic_ui_download, "#FF9F0A", getString(R.string.ig_dialog_misc_save_instants), "saveInstants"),
                createSwitch(R.drawable.ic_ui_download, "#FF9F0A", getString(R.string.ig_dialog_misc_cache_stories), "cacheStories")
        ));

        defs.add(getString(R.string.ie_downloader_mode_hint));
        defs.add(Arrays.asList(
                createSwitch(R.drawable.ic_ui_download, "#FF9F0A", getString(R.string.ie_downloader_use_original), "downloaderUseOriginal"),
                createClickable(R.drawable.ic_ui_download, "#FF9F0A", getString(R.string.ie_download_quality), this::chooseDownloadQuality),
                createSwitch(R.drawable.ic_ui_tune, "#FF9F0A", getString(R.string.ie_download_compatibility), "downloaderCompatibility"),
                createSwitch(R.drawable.ic_ui_download, "#FF9F0A", getString(R.string.ie_download_fallback), "downloaderAllowFallback")
        ));
        defs.add(getString(R.string.ie_download_quality_hint));

        String customPath = localCache.getString("downloaderCustomPath", "");
        String folderTitle = customPath.isEmpty()
                ? getString(R.string.feat_downloader_set_folder)
                : getString(R.string.feat_downloader_selected, customPath);

        defs.add(getString(R.string.feat_download_folder));
        defs.add(Arrays.asList(
                createClickable(R.drawable.ic_ui_folder, "#FF9F0A", folderTitle, this::pickDownloadFolder),
                createClickable(R.drawable.ic_ui_delete, "#FF453A", getString(R.string.feat_downloader_reset_folder), this::resetDownloadFolder)
        ));
        addCatalog(defs, io.github.somilkhan.instaeclipse2.utils.feature.FeatureCatalog.S_DOWNLOADS, A_MEDIA);

        return defs;
    }

    private void chooseDownloadQuality() {
        int[] values = {0, 2160, 1440, 1080, 720, 480};
        String[] labels = new String[values.length];
        int current = localCache.getInt("downloaderQualityMaxShortSide", 0), selected = 0;
        for (int i=0; i<values.length; i++) {
            labels[i] = values[i] == 0 ? getString(R.string.ie_download_best) : getString(R.string.ie_download_ceiling, values[i]);
            if (values[i] == current) selected = i;
        }
        new MaterialAlertDialogBuilder(requireContext()).setTitle(R.string.ie_download_quality)
                .setSingleChoiceItems(labels, selected, (dialog, which) -> {
                    // Choosing an explicit quality opts into the custom downloader; the
                    // original mode has no quality ceiling to apply.
                    if (getCurrentState("downloaderUseOriginal")) {
                        putBoolPref("downloaderUseOriginal", false);
                    }
                    putIntPref("downloaderQualityMaxShortSide", values[which]);
                    dialog.dismiss(); loadDownloaderMenu();
                }).setNegativeButton(android.R.string.cancel, null).show();
    }

    private void loadPostMenuMenu() {
        showMenu(getString(R.string.menu_post_menu), buildPostMenuDefs());
        currentMenu = "postmenu";
    }

    private List<Object> buildPostMenuDefs() {
        List<Object> defs = new ArrayList<>();

        defs.add(getString(R.string.feat_features));
        defs.add(Arrays.asList(
                createSwitch(R.drawable.ic_ui_link, "#FF9F0A", getString(R.string.ig_dialog_downloader_copy_link), "copyMediaLink"),
                createSwitch(R.drawable.ic_ui_content_copy, "#FF9F0A", getString(R.string.ig_dialog_downloader_offer_copy_image), "offerCopyImage"),
                createSwitch(R.drawable.ic_ui_search, "#FF9F0A", getString(R.string.ig_dialog_downloader_offer_media_info), "offerMediaInfo"),
                createSwitch(R.drawable.ic_ui_movie, "#FF9F0A", getString(R.string.ig_dialog_downloader_offer_speed), "offerPlaybackSpeed"),
                createSwitch(R.drawable.ic_ui_download, "#FF9F0A", getString(R.string.ig_feat_external_downloader), "externalDownloader"),
                externalPackageItem()
        ));

        defs.add(getString(R.string.feat_options));
        defs.add(Arrays.asList(
                createSwitch(R.drawable.ic_ui_upload, "#FF9F0A", getString(R.string.ig_dialog_max_upload_quality), "maxUploadQuality"),
                createSwitch(R.drawable.ic_ui_upload, "#FF9F0A", getString(R.string.ig_dialog_misc_upload_instants), "uploadInstants")
        ));

        return defs;
    }

    // =========================================================
    // TOOLS ACTIONS & HANDLERS
    // =========================================================

    /**
     * Makes the localCache SharedPreferences file world-readable so the module can
     * access it via XSharedPreferences on a cold Instagram start (when the sync
     * broadcast was never delivered because Instagram wasn't running at the time).
     * Apps are allowed to change permissions on their own files.
     */
    private void makeLocalCacheWorldReadable() {
        try {
            java.io.File prefsFile = new java.io.File(
                    requireContext().getApplicationInfo().dataDir + "/shared_prefs/instaeclipse_cache.xml");
            prefsFile.setReadable(true, false);
        } catch (Throwable ignored) {}
    }

    private void pickDownloadFolder() {
        dirPickerLauncher.launch(null);
    }

    private void resetDownloadFolder() {
        // Release the folder grant unless crash reports still use it (it used to be kept forever).
        io.github.somilkhan.instaeclipse2.utils.download.SafGrants.releaseReplaced(requireContext().getContentResolver(),
                localCache.getString("downloaderCustomUri", ""), null,
                localCache.getString(io.github.somilkhan.instaeclipse2.utils.crash.CrashReportProvider.PREF_URI, ""));
        SharedPreferences.Editor editor = localCache.edit();
        editor.remove("pathJustSetLocally");
        editor.putString("downloaderCustomUri", "");
        editor.putString("downloaderCustomPath", "");
        editor.commit();
        makeLocalCacheWorldReadable();

        Intent intentUri = new Intent("io.github.somilkhan.instaeclipse2.ACTION_UPDATE_PREF_STRING");
        intentUri.putExtra("key", "downloaderCustomUri");
        intentUri.putExtra("value", "");
        io.github.somilkhan.instaeclipse2.utils.core.CommonUtils.broadcastToInstagram(requireContext(), intentUri);

        Intent intentPath = new Intent("io.github.somilkhan.instaeclipse2.ACTION_UPDATE_PREF_STRING");
        intentPath.putExtra("key", "downloaderCustomPath");
        intentPath.putExtra("value", "");
        io.github.somilkhan.instaeclipse2.utils.core.CommonUtils.broadcastToInstagram(requireContext(), intentPath);

        io.github.somilkhan.instaeclipse2.utils.toast.IeToast.makeText(requireContext(), getString(R.string.ig_toast_download_folder_reset), Toast.LENGTH_SHORT).show();

        if ("downloader".equals(currentMenu)) {
            loadDownloaderMenu();
        }
    }

    private void backupSettings() {
        try {
            JSONObject settings = new JSONObject();
            // Every known setting of any stored type (Boolean, Integer, String), not only switches;
            // sync stamps and device-specific / secret keys are left out (SettingsRestore).
            for (Map.Entry<String, Object> entry : io.github.somilkhan.instaeclipse2.utils.backup.SettingsRestore
                    .backupEntries(localCache.getAll()).entrySet()) {
                settings.put(entry.getKey(), entry.getValue());
            }
            JSONObject root = new JSONObject();
            root.put("version", 1);
            root.put("settings", settings);
            Intent exportIntent = new Intent();
            exportIntent.setComponent(new ComponentName(requireContext(), "io.github.somilkhan.instaeclipse2.mods.devops.config.JsonExportActivity"));
            exportIntent.putExtra("json_content", root.toString(2));
            exportIntent.putExtra("file_name", "instaeclipse_settings.json");
            startActivity(exportIntent);
        } catch (JSONException e) {
            io.github.somilkhan.instaeclipse2.utils.toast.IeToast.makeText(requireContext(), e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void restoreSettings() {
        restoreFileLauncher.launch(new String[]{"application/json"});
    }

    /**
     * Same as the Home tab: force stop + reopen with root, else Instagram's App info page (it used
     * to only show a "kill Instagram manually" toast). The official app is preferred.
     */
    private void restartInstagram() {
        java.util.List<String> targets = io.github.somilkhan.instaeclipse2.utils.root.RootUi.installedTargets(requireContext(), false);
        if (targets.isEmpty()) {
            io.github.somilkhan.instaeclipse2.utils.toast.IeToast.makeText(requireContext(), getString(R.string.not_installed_instagram), Toast.LENGTH_SHORT).show();
            return;
        }
        String pkg = targets.contains(io.github.somilkhan.instaeclipse2.utils.core.CommonUtils.IG_PACKAGE_NAME)
                ? io.github.somilkhan.instaeclipse2.utils.core.CommonUtils.IG_PACKAGE_NAME : targets.get(0);
        io.github.somilkhan.instaeclipse2.utils.root.RootUi.restartInstagram(this, pkg, null);
    }

    // =========================================================
    // ROOT ACCESS (optional, off by default)
    // =========================================================

    /** Status being checked right now (the root prompt may be showing). */
    private boolean rootChecking;

    private String rootMenuSubtitle() {
        return isAdded() && io.github.somilkhan.instaeclipse2.utils.root.RootAccess.isEnabled(requireContext())
                ? rootStatusText() : getString(R.string.root_menu_sub);
    }

    private String rootStatusText() {
        Context ctx = requireContext();
        if (!io.github.somilkhan.instaeclipse2.utils.root.RootAccess.isEnabled(ctx)) return getString(R.string.root_status_off);
        if (rootChecking) return getString(R.string.root_status_checking);
        switch (io.github.somilkhan.instaeclipse2.utils.root.RootAccess.session(ctx).status()) {
            case GRANTED: return getString(R.string.root_status_granted);
            case DENIED: return getString(R.string.root_status_denied);
            case NOT_ROOTED: return getString(R.string.root_status_not_rooted);
            default: return getString(R.string.root_status_unknown);
        }
    }

    private void loadRootMenu() {
        showMenu(getString(R.string.root_menu_title), buildRootDefs());
        currentMenu = "root";
    }

    private void reloadRootMenuIfShown() {
        if (isAdded() && "root".equals(currentMenu)) loadRootMenu();
    }

    private List<Object> buildRootDefs() {
        Context ctx = requireContext();
        boolean on = io.github.somilkhan.instaeclipse2.utils.root.RootAccess.isEnabled(ctx);
        List<Object> defs = new ArrayList<>();

        FeatureItem use = new FeatureItem();
        use.type = FeatureItem.TYPE_SWITCH;
        use.iconRes = R.drawable.ic_ui_shield;
        use.accentColor = Color.parseColor("#FF453A");
        use.title = getString(R.string.root_use);
        use.subtitle = getString(R.string.root_use_hint);
        use.localChecked = () -> io.github.somilkhan.instaeclipse2.utils.root.RootAccess.isEnabled(ctx);
        use.onLocalToggle = checked -> {
            io.github.somilkhan.instaeclipse2.utils.root.RootAccess.setEnabled(ctx, checked);
            if (checked) checkRoot(); else reloadRootMenuIfShown();
        };
        FeatureItem status = createClickable(R.drawable.ic_ui_info, "#8E8E93", rootStatusText(), this::checkRoot);
        status.textColor = 0;
        if (on && !rootChecking) status.subtitle = getString(R.string.root_check_again);
        defs.add(getString(R.string.root_section_access));
        defs.add(Arrays.asList(use, status));

        defs.add(getString(R.string.root_section_actions));
        defs.add(Arrays.asList(
                createTool(R.drawable.ic_ui_restart, "#FF9F0A", getString(R.string.root_action_restart),
                        getString(R.string.root_action_restart_sub), this::restartInstagram),
                createTool(R.drawable.ic_ui_delete, "#FF9F0A", getString(R.string.root_action_dexkit),
                        getString(R.string.root_action_dexkit_sub),
                        () -> io.github.somilkhan.instaeclipse2.utils.root.RootUi.clearDexKitCache(this, null)),
                createTool(R.drawable.ic_ui_shield, "#FF453A", getString(R.string.root_action_crashes),
                        getString(R.string.root_action_crashes_sub),
                        () -> io.github.somilkhan.instaeclipse2.utils.root.RootUi.collectCrashes(this, null))
        ));
        defs.add(getString(R.string.root_footer));
        return defs;
    }

    /** Off the main thread; the root manager may prompt. Status row updates when it returns. */
    private void checkRoot() {
        Context ctx = requireContext();
        if (!io.github.somilkhan.instaeclipse2.utils.root.RootAccess.isEnabled(ctx) || rootChecking) return;
        rootChecking = true;
        reloadRootMenuIfShown();
        io.github.somilkhan.instaeclipse2.utils.root.RootAccess.checkAsync(ctx, st -> {
            rootChecking = false;
            reloadRootMenuIfShown();
        });
    }

    private void importDevConfig() {
        Intent importIntent = new Intent();
        importIntent.setComponent(new ComponentName(requireContext(), "io.github.somilkhan.instaeclipse2.mods.devops.config.JsonImportActivity"));
        importIntent.putExtra("target_package", "com.instagram.android");
        startActivity(importIntent);
    }

    private void exportDevConfig() {
        final String nonce = io.github.somilkhan.instaeclipse2.utils.core.IpcSecurity.newNonce();
        BroadcastReceiver configReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                if (!io.github.somilkhan.instaeclipse2.utils.core.IpcSecurity.nonceMatches(nonce, intent)) return;
                if (configReply != null) { configReply.cancel(); configReply = null; }
                Activity activity = getActivity();
                if (activity == null || activity.isFinishing()) return;
                String error = intent.getStringExtra("error");
                if (error != null) {
                    io.github.somilkhan.instaeclipse2.utils.toast.IeToast.makeText(activity, error, Toast.LENGTH_SHORT).show();
                    return;
                }
                String json = intent.getStringExtra("json_content");
                if (json == null || json.isEmpty()) {
                    io.github.somilkhan.instaeclipse2.utils.toast.IeToast.makeText(activity, getString(R.string.export_no_config_data), Toast.LENGTH_SHORT).show();
                    return;
                }
                Intent exportIntent = new Intent();
                exportIntent.setComponent(new ComponentName(activity, "io.github.somilkhan.instaeclipse2.mods.devops.config.JsonExportActivity"));
                exportIntent.putExtra("json_content", json);
                startActivity(exportIntent);
            }
        };
        IntentFilter filter = new IntentFilter("io.github.somilkhan.instaeclipse2.ACTION_SEND_CONFIG");
        if (configReply != null) configReply.cancel();
        Intent request = new Intent("io.github.somilkhan.instaeclipse2.ACTION_EXPORT_CONFIG");
        request.putExtra(io.github.somilkhan.instaeclipse2.utils.core.IpcSecurity.EXTRA_NONCE, nonce);
        request.setPackage("com.instagram.android");
        configReply = io.github.somilkhan.instaeclipse2.utils.core.IpcSecurity.requestReply(requireContext(), request, "io.github.somilkhan.instaeclipse2.ACTION_SEND_CONFIG", configReceiver);
    }

    private void restoreDefaultConfig() {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(getString(R.string.ig_dialog_dev_restore_default_config))
                .setMessage(getString(R.string.ig_dialog_dev_restore_default_config_confirm))
                .setPositiveButton(getString(R.string.ig_dialog_yes), (dialog, which) -> {
                    try (InputStream is = requireContext().getAssets().open("default_mc_overrides.json");
                         Scanner scanner = new Scanner(is, "UTF-8").useDelimiter("\\A")) {
                        String json = scanner.hasNext() ? scanner.next() : "";
                        if (json.isEmpty()) {
                            io.github.somilkhan.instaeclipse2.utils.toast.IeToast.makeText(requireContext(), getString(R.string.ig_toast_config_import_failed), Toast.LENGTH_SHORT).show();
                            return;
                        }
                        Intent broadcast = new Intent("io.github.somilkhan.instaeclipse2.ACTION_IMPORT_CONFIG");
                        broadcast.setPackage("com.instagram.android");
                        broadcast.putExtra("json_content", json);
                        io.github.somilkhan.instaeclipse2.utils.core.CommonUtils.broadcastToInstagram(requireContext(), broadcast);
                        io.github.somilkhan.instaeclipse2.utils.toast.IeToast.makeText(requireContext(), getString(R.string.ig_toast_default_config_restored), Toast.LENGTH_SHORT).show();
                    } catch (Exception e) {
                        io.github.somilkhan.instaeclipse2.utils.toast.IeToast.makeText(requireContext(), e.getMessage(), Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton(getString(R.string.ig_dialog_cancel), null)
                .show();
    }

    private void showAboutDialog() {
        Context ctx = requireContext();
        float d = getResources().getDisplayMetrics().density;
        int onSurface = MaterialColors.getColor(ctx, com.google.android.material.R.attr.colorOnSurface, Color.WHITE);
        int onVariant = MaterialColors.getColor(ctx, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY);
        int chipBg = MaterialColors.getColor(ctx, com.google.android.material.R.attr.colorSecondaryContainer, Color.DKGRAY);
        int chipFg = MaterialColors.getColor(ctx, com.google.android.material.R.attr.colorOnSecondaryContainer, Color.WHITE);
        int primary = MaterialColors.getColor(ctx, androidx.appcompat.R.attr.colorPrimary, Color.BLUE);

        android.widget.LinearLayout root = new android.widget.LinearLayout(ctx);
        root.setOrientation(android.widget.LinearLayout.VERTICAL);
        root.setGravity(android.view.Gravity.CENTER_HORIZONTAL);
        root.setPadding((int) (24 * d), (int) (28 * d), (int) (24 * d), (int) (8 * d));

        // App icon on a soft accent halo; pops in when the dialog opens.
        android.widget.FrameLayout halo = new android.widget.FrameLayout(ctx);
        android.graphics.drawable.GradientDrawable glow = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                new int[]{(primary & 0x00FFFFFF) | 0x40000000, (primary & 0x00FFFFFF) | 0x14000000});
        glow.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        halo.setBackground(glow);
        int haloSize = (int) (108 * d);
        ImageView icon = new ImageView(ctx);
        icon.setImageResource(R.mipmap.ic_launcher_round);
        android.widget.FrameLayout.LayoutParams ilp = new android.widget.FrameLayout.LayoutParams((int) (80 * d), (int) (80 * d));
        ilp.gravity = android.view.Gravity.CENTER;
        halo.addView(icon, ilp);
        root.addView(halo, new android.widget.LinearLayout.LayoutParams(haloSize, haloSize));

        TextView name = new TextView(ctx);
        name.setText(R.string.app_name);
        name.setTextColor(onSurface);
        name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26);
        name.setTypeface(io.github.somilkhan.instaeclipse2.ui.glass.Fonts.inter(ctx, 600));
        android.widget.LinearLayout.LayoutParams nlp = new android.widget.LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nlp.topMargin = (int) (14 * d);
        root.addView(name, nlp);

        TextView tagline = new TextView(ctx);
        tagline.setText(R.string.about_tagline);
        tagline.setTextColor(onVariant);
        tagline.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        tagline.setGravity(android.view.Gravity.CENTER);
        android.widget.LinearLayout.LayoutParams tlp = new android.widget.LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = (int) (4 * d);
        root.addView(tagline, tlp);

        // Version chips: module + the Instagram build it is running against.
        android.widget.LinearLayout chips = new android.widget.LinearLayout(ctx);
        chips.setGravity(android.view.Gravity.CENTER);
        chips.addView(aboutChip(ctx, "v" + versionOf(ctx, ctx.getPackageName()), chipBg, chipFg, d));
        android.widget.LinearLayout.LayoutParams clp = new android.widget.LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.topMargin = (int) (16 * d);
        root.addView(chips, clp);

        // Link buttons.
        android.widget.LinearLayout links = new android.widget.LinearLayout(ctx);
        links.setOrientation(android.widget.LinearLayout.VERTICAL);
        links.addView(aboutButton(ctx, R.drawable.ic_github_logo, getString(R.string.about_source), ExportBrand.GITHUB, d));
        links.addView(aboutButton(ctx, R.drawable.ic_telegram_logo, getString(R.string.about_channel), ExportBrand.TELEGRAM, d));
        links.addView(aboutButton(ctx, R.drawable.ic_github_logo, getString(R.string.about_contributors),
                io.github.somilkhan.instaeclipse2.utils.core.RepoLinks.CONTRIBUTORS_URL, d));
        android.widget.LinearLayout.LayoutParams llp = new android.widget.LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        llp.topMargin = (int) (20 * d);
        root.addView(links, llp);

        TextView footer = new TextView(ctx);
        footer.setText(R.string.about_footer);
        footer.setTextColor(onVariant);
        footer.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        footer.setGravity(android.view.Gravity.CENTER);
        android.widget.LinearLayout.LayoutParams flp = new android.widget.LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        flp.topMargin = (int) (14 * d);
        root.addView(footer, flp);

        new MaterialAlertDialogBuilder(ctx)
                .setView(root)
                .setPositiveButton(R.string.ig_dialog_close, null)
                .show();

        // Entrance: icon pops in, the rest rises in just after it.
        halo.setScaleX(0.6f);
        halo.setScaleY(0.6f);
        halo.setAlpha(0f);
        halo.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(420)
                .setInterpolator(new android.view.animation.OvershootInterpolator(1.6f)).start();
        icon.setRotation(-25f);
        icon.animate().rotation(0f).setDuration(520).setInterpolator(new DecelerateInterpolator()).start();
        int i = 0;
        for (View v : new View[]{name, tagline, chips, links, footer}) {
            v.setAlpha(0f);
            v.setTranslationY(12 * d);
            v.animate().alpha(1f).translationY(0f).setStartDelay(120 + 60L * i++).setDuration(260)
                    .setInterpolator(new DecelerateInterpolator()).start();
        }
    }

    private static String versionOf(Context ctx, String pkg) {
        try {
            String v = ctx.getPackageManager().getPackageInfo(pkg, 0).versionName;
            return v == null ? "" : v;
        } catch (Exception e) {
            return "";
        }
    }

    private static TextView aboutChip(Context ctx, String text, int bg, int fg, float d) {
        TextView chip = new TextView(ctx);
        chip.setText(text);
        chip.setTextColor(fg);
        chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        chip.setSingleLine(true);
        chip.setPadding((int) (12 * d), (int) (6 * d), (int) (12 * d), (int) (6 * d));
        android.graphics.drawable.GradientDrawable shape = new android.graphics.drawable.GradientDrawable();
        shape.setColor(bg);
        shape.setCornerRadius(20 * d);
        chip.setBackground(shape);
        android.widget.LinearLayout.LayoutParams lp = new android.widget.LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMarginStart((int) (4 * d));
        lp.setMarginEnd((int) (4 * d));
        chip.setLayoutParams(lp);
        return chip;
    }

    private View aboutButton(Context ctx, int iconRes, String label, String url, float d) {
        com.google.android.material.button.MaterialButton b = new com.google.android.material.button.MaterialButton(ctx);
        // Tonal look (same as the Help tab's GitHub / Telegram buttons).
        int bg = MaterialColors.getColor(ctx, com.google.android.material.R.attr.colorSecondaryContainer, Color.DKGRAY);
        int fg = MaterialColors.getColor(ctx, com.google.android.material.R.attr.colorOnSecondaryContainer, Color.WHITE);
        b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(bg));
        b.setTextColor(fg);
        b.setIconTint(android.content.res.ColorStateList.valueOf(fg));
        b.setText(label);
        b.setIconResource(iconRes);
        b.setIconSize((int) (18 * d));
        b.setIconGravity(com.google.android.material.button.MaterialButton.ICON_GRAVITY_TEXT_START);
        b.setOnClickListener(v -> openUrl(url));
        android.widget.LinearLayout.LayoutParams lp = new android.widget.LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = (int) (4 * d);
        b.setLayoutParams(lp);
        return b;
    }

    private void openUrl(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Exception ignored) {
        }
    }

    // =========================================================
    // STAGING LOGIC
    // =========================================================

    private boolean isDownloadFeature(String key) {
        return "enablePostDownload".equals(key) || "enableStoryDownload".equals(key)
                || "enableReelDownload".equals(key) || "enableProfileDownload".equals(key);
    }

    private boolean needsNotificationPermission() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(requireContext(), android.Manifest.permission.POST_NOTIFICATIONS)
                != android.content.pm.PackageManager.PERMISSION_GRANTED;
    }

    private void requestNotificationPermission(String key) {
        pendingNotificationFeatureKey = key;
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.feat_download_notifications_title)
                .setMessage(R.string.feat_download_notifications_body)
                .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                    if (notifPermLauncher != null) notifPermLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS);
                })
                .setNegativeButton(R.string.ig_dialog_cancel, (dialog, which) -> pendingNotificationFeatureKey = null)
                .setOnCancelListener(dialog -> pendingNotificationFeatureKey = null)
                .show();
    }

    private void updateStagedUi() {
        if (fabSave == null) return;
        if (stagedChanges.isEmpty()) {
            fabSave.hide();
        } else {
            fabSave.setText(getString(R.string.feat_apply_count, stagedChanges.size()));
            fabSave.show();
        }
    }

    private String featureLabel(String key) {
        if (adapter != null) {
            for (FeatureItem item : adapter.items) if (key.equals(item.prefKey)) return item.title;
        }
        for (Category category : getCategories()) {
            for (FeatureItem item : flattenItems(category.builder.build())) {
                if (key.equals(item.prefKey)) return item.title;
            }
        }
        return key;
    }

    private void showStagedChangesReview() {
        if (stagedChanges.isEmpty()) return;
        StringBuilder message = new StringBuilder();
        for (Map.Entry<String, Boolean> entry : stagedChanges.entrySet()) {
            if (message.length() > 0) message.append("\n");
            message.append("• ").append(featureLabel(entry.getKey())).append(" → ")
                    .append(getString(entry.getValue() ? R.string.feat_status_on : R.string.feat_status_off));
        }
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(getString(R.string.feat_staged_review_title, stagedChanges.size()))
                .setMessage(message.toString())
                .setPositiveButton(R.string.feat_staged_review_apply, (dialog, which) -> commitStagedChanges())
                .setNegativeButton(R.string.feat_staged_review_keep, null)
                .setNeutralButton(R.string.feat_staged_review_discard, (dialog, which) ->
                        new MaterialAlertDialogBuilder(requireContext())
                                .setMessage(getString(R.string.feat_staged_review_discard_confirm, stagedChanges.size()))
                                .setPositiveButton(R.string.feat_staged_review_discard, (d, w) -> {
                                    stagedChanges.clear();
                                    updateStagedUi();
                                    refreshVisibleMenu();
                                })
                                .setNegativeButton(R.string.feat_staged_review_keep, null)
                                .show())
                .show();
    }

    private void stageChange(String prefKey, boolean isChecked) {
        if (localCache.getBoolean(prefKey, io.github.somilkhan.instaeclipse2.utils.feature.FeatureFlags.defaultOn(prefKey)) == isChecked) {
            stagedChanges.remove(prefKey);
        } else {
            stagedChanges.put(prefKey, isChecked);
        }
        updateStagedUi();
        refreshVisibleMenu();
    }

    private void commitStagedChanges() {
        if (stagedChanges.isEmpty()) return;

        // Keep the cached Ghost Mode master state in line with its child features. Instagram
        // derives it on its own, so it is only cached here, not broadcast.
        boolean ghostTouched = false;
        for (String key : io.github.somilkhan.instaeclipse2.utils.feature.FeatureFlags.GHOST_MASTER_KEYS) {
            if (stagedChanges.containsKey(key)) { ghostTouched = true; break; }
        }
        boolean ghostMaster = io.github.somilkhan.instaeclipse2.utils.feature.FeatureFlags.ghostMasterState(this::getCurrentState);

        SharedPreferences.Editor editor = localCache.edit();
        if (ghostTouched) editor.putBoolean("isGhostModeEnabled", ghostMaster);
        for (Map.Entry<String, Boolean> entry : stagedChanges.entrySet()) {
            String key = entry.getKey();
            boolean value = entry.getValue();

            editor.putBoolean(key, value);

            Intent intent = new Intent("io.github.somilkhan.instaeclipse2.ACTION_UPDATE_PREF");
            intent.putExtra("key", key);
            intent.putExtra("value", value);
            io.github.somilkhan.instaeclipse2.utils.core.CommonUtils.broadcastToInstagram(requireContext(), intent);
        }
        editor.apply();
        stagedChanges.clear();
        updateStagedUi();
        refreshVisibleMenu();
        io.github.somilkhan.instaeclipse2.utils.toast.IeToast.makeText(requireContext(), getString(R.string.ig_toast_settings_applied), Toast.LENGTH_SHORT).show();
    }

    private boolean getCurrentState(String prefKey) {
        if (prefKey == null) return false;
        if (stagedChanges.containsKey(prefKey)) return stagedChanges.get(prefKey);
        return localCache.getBoolean(prefKey, io.github.somilkhan.instaeclipse2.utils.feature.FeatureFlags.defaultOn(prefKey));
    }

    // =========================================================
    // LIFECYCLE BROADCAST REGISTRATION
    // =========================================================

    @Override
    public void onResume() {
        super.onResume();
        IntentFilter filter = new IntentFilter("io.github.somilkhan.instaeclipse2.ACTION_SEND_PREFS");
        if (prefsReply != null) prefsReply.cancel();
        prefsNonce = io.github.somilkhan.instaeclipse2.utils.core.IpcSecurity.newNonce();
        prefsReply = io.github.somilkhan.instaeclipse2.utils.core.IpcSecurity.requestReply(requireContext(),
                new Intent("io.github.somilkhan.instaeclipse2.ACTION_REQUEST_PREFS")
                        .putExtra(io.github.somilkhan.instaeclipse2.utils.core.IpcSecurity.EXTRA_NONCE, prefsNonce),
                "io.github.somilkhan.instaeclipse2.ACTION_SEND_PREFS", prefsReceiver);
        // Prefs may have changed while away (e.g. toggled from inside Instagram): refresh counts
        refreshVisibleMenu();
    }

    @Override
    public void onPause() {
        super.onPause();
        if (prefsReply != null) { prefsReply.cancel(); prefsReply = null; }
        if (configReply != null) { configReply.cancel(); configReply = null; }
        if (diagnosticReply != null) { diagnosticReply.cancel(); diagnosticReply = null; }
    }
}
