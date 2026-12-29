package com.mixplayer.app;

import android.Manifest;
import android.content.ContentUris;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.app.PendingIntent;
import android.content.IntentSender;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class MainActivity extends AppCompatActivity {
    private static final int REQ_PERM = 101;
    private static final int REQ_DELETE = 202;
    private static final String PREFS = "mix_prefs";

    private RecyclerView recyclerView;
    private TextView tvHeader, tvRecentTitle;
    private LinearLayout cardRecent, miniPlayer;
    private TextView tvMiniTitle, tvMiniTime;
    private final android.os.Handler miniHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable miniUpdater = new Runnable() {
        @Override public void run() { updateMiniPlayer(); miniHandler.postDelayed(this, 800); }
    };
    private ImageButton btnMiniPlayPause;
    private ImageButton btnBackFolder, btnMoreMenu;
    private Button btnPrivacy;
    private EditText etSearch;
    private boolean showingVideos = true;
    private String currentFolder = null;
    private boolean selectionMode = false;

    private final List<MediaItemModel> allFiles = new ArrayList<>();
    private final List<MediaItemModel> displayList = new ArrayList<>();
    private MediaAdapter adapter;
    private SharedPreferences prefs;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);

        tvHeader = findViewById(R.id.tvHeader);
        tvRecentTitle = findViewById(R.id.tvRecentTitle);
        cardRecent = findViewById(R.id.cardRecent);
        miniPlayer = findViewById(R.id.miniPlayer);
        tvMiniTitle = findViewById(R.id.tvMiniTitle);
        tvMiniTime = findViewById(R.id.tvMiniTime);
        findViewById(R.id.miniInfoArea).setOnClickListener(v -> startActivity(new Intent(this, MusicPlayerActivity.class)));
        miniHandler.post(miniUpdater);
        btnMiniPlayPause = findViewById(R.id.btnMiniPlayPause);
        findViewById(R.id.btnMiniClose).setOnClickListener(v -> {
            if (BgPlayerService.sharedPlayer != null) {
                BgPlayerService.sharedPlayer.pause();
                BgPlayerService.currentTitle = "";
            }
            miniPlayer.setVisibility(View.GONE);
        });
        btnMiniPlayPause.setOnClickListener(v -> {
            if (BgPlayerService.sharedPlayer != null) {
                if (BgPlayerService.sharedPlayer.isPlaying()) BgPlayerService.sharedPlayer.pause();
                else BgPlayerService.sharedPlayer.play();
                updateMiniPlayer();
            }
        });
        findViewById(R.id.btnMiniQueue).setOnClickListener(v ->
            MusicPlayerActivity.showQueueDialogFrom(this));
        miniPlayer.setOnClickListener(v ->
            startActivity(new Intent(this, MusicPlayerActivity.class)));
        btnBackFolder = findViewById(R.id.btnBackFolder);
        btnMoreMenu = findViewById(R.id.btnMoreMenu);
        btnPrivacy = findViewById(R.id.btnPrivacy);
        etSearch = findViewById(R.id.etSearch);
        recyclerView = findViewById(R.id.recyclerView);
        BottomNavigationView bottomNav = findViewById(R.id.bottomNav);

        btnPrivacy.setOnClickListener(v ->
                startActivity(new Intent(this, PrivateVaultActivity.class)));

        btnMoreMenu.setOnClickListener(this::showSelectionMenu);

        cardRecent.setOnClickListener(v -> {
            String uri = prefs.getString("last_video_uri", null);
            String title = prefs.getString("last_video_title", "");
            if (uri != null) {
                Intent i = new Intent(this, PlayerActivity.class);
                i.putExtra("uri", uri);
                i.putExtra("title", title);
                startActivity(i);
            }
        });

        recyclerView.setLayoutManager(new LinearLayoutManager(this));
        adapter = new MediaAdapter(displayList,
                (item, pos) -> {
                    if (selectionMode && !item.isFolder) {
                        toggleSelection(item.uri);
                        return;
                    }
                    if (item.isFolder) {
                        currentFolder = item.folder;
                        etSearch.setText("");
                        renderList();
                    } else {
                        prefs.edit().putBoolean("played_" + item.uri, true).apply();
                        if (item.isVideo) {
                            Intent intent = new Intent(this, PlayerActivity.class);
                            intent.putExtra("uri", item.uri);
                            intent.putExtra("title", item.title);
                            startActivity(intent);
                        } else {
                            ArrayList<String> uris = new ArrayList<>();
                            ArrayList<String> titles = new ArrayList<>();
                            int startIndex = 0;
                            for (MediaItemModel m : displayList) {
                                if (!m.isFolder) {
                                    if (m.uri.equals(item.uri)) startIndex = uris.size();
                                    uris.add(m.uri);
                                    titles.add(m.title);
                                }
                            }
                            Intent intent = new Intent(this, MusicPlayerActivity.class);
                            intent.putStringArrayListExtra("uris", uris);
                            intent.putStringArrayListExtra("titles", titles);
                            intent.putExtra("index", startIndex);
                            startActivity(intent);
                        }
                    }
                },
                (item, pos) -> {
                    selectionMode = true;
                    toggleSelection(item.uri);
                });
        recyclerView.setAdapter(adapter);

        btnBackFolder.setOnClickListener(v -> {
            if (selectionMode) {
                exitSelectionMode();
            } else {
                currentFolder = null;
                etSearch.setText("");
                renderList();
            }
        });

        etSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { renderList(); }
            @Override public void afterTextChanged(Editable s) {}
        });

        bottomNav.setOnItemSelectedListener(item -> {
            exitSelectionMode();
            if (item.getItemId() == R.id.nav_videos) {
                showingVideos = true;
                currentFolder = null;
                etSearch.setText("");
                loadAllMedia();
                return true;
            } else if (item.getItemId() == R.id.nav_music) {
                showingVideos = false;
                currentFolder = null;
                etSearch.setText("");
                loadAllMedia();
                return true;
            } else if (item.getItemId() == R.id.nav_download) {
                startActivity(new Intent(MainActivity.this, DownloaderActivity.class));
                return false;
            }
            return false;
        });

        checkPermissionsAndLoad();
    }

    private void toggleSelection(String uri) {
        if (adapter.selectedUris.contains(uri)) adapter.selectedUris.remove(uri);
        else adapter.selectedUris.add(uri);

        if (adapter.selectedUris.isEmpty()) {
            exitSelectionMode();
        } else {
            btnPrivacy.setVisibility(View.GONE);
            btnMoreMenu.setVisibility(View.VISIBLE);
            btnBackFolder.setVisibility(View.VISIBLE);
            tvHeader.setText(adapter.selectedUris.size() + " selected");
            adapter.notifyDataSetChanged();
        }
    }

    private void exitSelectionMode() {
        selectionMode = false;
        adapter.selectedUris.clear();
        btnMoreMenu.setVisibility(View.GONE);
        btnPrivacy.setVisibility(View.VISIBLE);
        renderList();
    }

    private void showSelectionMenu(View anchor) {
        PopupMenu popup = new PopupMenu(this, anchor);
        popup.getMenu().add(0, 1, 0, "Move to Private");
        popup.getMenu().add(0, 2, 1, "Delete");
        popup.setOnMenuItemClickListener(m -> {
            if (m.getItemId() == 1) {
                askPinAndMoveToPrivate();
            } else if (m.getItemId() == 2) {
                confirmDeleteSelected();
            }
            return true;
        });
        popup.show();
    }

    private void askPinAndMoveToPrivate() {
        String savedPin = prefs.getString("vault_pin", null);
        boolean isSetup = (savedPin == null);
        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        input.setHint(isSetup ? "Create 4-digit PIN" : "Enter Private PIN to confirm");

        new AlertDialog.Builder(this)
                .setTitle(isSetup ? "Set Private Vault PIN" : "Confirm PIN to Hide")
                .setView(input)
                .setPositiveButton("Hide", (d, w) -> {
                    String entered = input.getText().toString().trim();
                    if (isSetup) {
                        if (entered.length() < 4) {
                            Toast.makeText(this, "PIN kam se kam 4 digits ka rakhein", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        prefs.edit().putString("vault_pin", entered).apply();
                        moveSelectedToVault();
                    } else if (entered.equals(savedPin)) {
                        moveSelectedToVault();
                    } else {
                        Toast.makeText(this, "Wrong PIN!", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void moveSelectedToVault() {
        File vaultDir = new File(getFilesDir(), "vault");
        if (!vaultDir.exists()) vaultDir.mkdirs();
        int moved = 0;

        for (String uriStr : new ArrayList<>(adapter.selectedUris)) {
            try {
                Uri uri = Uri.parse(uriStr);
                String name = "hidden_" + System.currentTimeMillis();
                for (MediaItemModel m : allFiles) {
                    if (m.uri.equals(uriStr)) { name = m.title; break; }
                }
                String vaultName = (showingVideos ? "V_" : "A_") + System.currentTimeMillis() + "_" + name;
                File outFile = new File(vaultDir, vaultName);
                String origPath = getRealPathFromUri(uri);
                if (origPath != null) {
                    prefs.edit()
                        .putString("vault_orig_path_" + vaultName, origPath)
                        .putString("vault_orig_name_" + vaultName, name)
                        .apply();
                }
                try (InputStream in = getContentResolver().openInputStream(uri);
                     FileOutputStream out = new FileOutputStream(outFile)) {
                    if (in == null) continue;
                    byte[] buf = new byte[8192];
                    int len;
                    while ((len = in.read(buf)) > 0) out.write(buf, 0, len);
                }
                moved++;
            } catch (Exception ignored) {}
        }
        List<Uri> toDelete = new ArrayList<>();
        for (String s : adapter.selectedUris) toDelete.add(Uri.parse(s));
        requestSystemDelete(toDelete, moved + " file(s) copied to Private. Allow delete to hide from Gallery.");
    }

    private void confirmDeleteSelected() {
        int count = adapter.selectedUris.size();
        new AlertDialog.Builder(this)
                .setTitle("Delete " + count + " file(s)?")
                .setMessage("Ye files permanently delete ho jayengi.")
                .setPositiveButton("Delete", (d, w) -> {
                    List<Uri> toDelete = new ArrayList<>();
                    for (String s : adapter.selectedUris) toDelete.add(Uri.parse(s));
                    requestSystemDelete(toDelete, "Deleting selected files...");
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateRecentCard();
        updateMiniPlayer();
        if (!allFiles.isEmpty() && !selectionMode) loadAllMedia();
    }

    private void updateRecentCard() {
        String lastUri = prefs.getString("last_video_uri", null);
        String lastTitle = prefs.getString("last_video_title", "");
        if (showingVideos && currentFolder == null && !selectionMode && lastUri != null) {
            long pos = prefs.getLong("pos_" + lastUri, 0);
            cardRecent.setVisibility(View.VISIBLE);
            tvRecentTitle.setText(lastTitle + (pos > 0 ? "  (" + formatDuration(pos) + ")" : ""));
        } else {
            cardRecent.setVisibility(View.GONE);
        }
    }

    @Override
    public void onBackPressed() {
        if (selectionMode) {
            exitSelectionMode();
        } else if (currentFolder != null) {
            currentFolder = null;
            etSearch.setText("");
            renderList();
        } else {
            super.onBackPressed();
        }
    }

    private void checkPermissionsAndLoad() {
        List<String> needed = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_VIDEO) != PackageManager.PERMISSION_GRANTED)
                needed.add(Manifest.permission.READ_MEDIA_VIDEO);
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_AUDIO) != PackageManager.PERMISSION_GRANTED)
                needed.add(Manifest.permission.READ_MEDIA_AUDIO);
        } else {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED)
                needed.add(Manifest.permission.READ_EXTERNAL_STORAGE);
        }
        if (!needed.isEmpty()) ActivityCompat.requestPermissions(this, needed.toArray(new String[0]), REQ_PERM);
        else loadAllMedia();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_PERM) loadAllMedia();
    }

    private void loadAllMedia() {
        allFiles.clear();
        Uri collection = showingVideos
                ? MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                : MediaStore.Audio.Media.EXTERNAL_CONTENT_URI;

        String[] proj = {
                MediaStore.MediaColumns._ID,
                MediaStore.MediaColumns.DISPLAY_NAME,
                MediaStore.MediaColumns.DURATION,
                MediaStore.MediaColumns.SIZE,
                MediaStore.MediaColumns.DATA,
                MediaStore.MediaColumns.DATE_ADDED
        };

        long nowSec = System.currentTimeMillis() / 1000L;
        long sevenDaysSec = 7L * 24L * 3600L;

        try (Cursor c = getContentResolver().query(collection, proj, null, null,
                MediaStore.MediaColumns.DATE_ADDED + " DESC")) {
            if (c != null) {
                int idCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns._ID);
                int nameCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME);
                int durCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns.DURATION);
                int sizeCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE);
                int dataCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns.DATA);
                int dateCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_ADDED);

                while (c.moveToNext()) {
                    long id = c.getLong(idCol);
                    String name = c.getString(nameCol);
                    long durMs = c.getLong(durCol);
                    long sizeB = c.getLong(sizeCol);
                    String path = c.getString(dataCol);
                    long addedSec = c.getLong(dateCol);
                    String folderName = "Internal";
                    if (path != null) {
                        File parent = new File(path).getParentFile();
                        if (parent != null) folderName = parent.getName();
                    }
                    String uriStr = ContentUris.withAppendedId(collection, id).toString();
                    boolean played = prefs.getBoolean("played_" + uriStr, false);
                    boolean isNew = !played && (nowSec - addedSec) < sevenDaysSec;

                    String meta = formatDuration(durMs) + "  •  " + formatSize(sizeB);
                    if (showingVideos) {
                        long resumePos = prefs.getLong("pos_" + uriStr, 0);
                        if (resumePos > 3000 && resumePos < durMs - 3000) {
                            meta += "  •  RESUME " + formatDuration(resumePos);
                        }
                    }
                    int pct = 0;
                    if (showingVideos && durMs > 0) {
                        long rp = prefs.getLong("pos_" + uriStr, 0);
                        if (rp > 2000 && rp < durMs - 2000) {
                            pct = (int) ((rp * 100L) / durMs);
                        }
                    }
                    allFiles.add(new MediaItemModel(name, uriStr, meta, folderName, showingVideos, false, isNew, pct, formatDuration(durMs)));
                }
            }
        } catch (Exception e) {
            Toast.makeText(this, "Error: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
        renderList();
    }

    private void renderList() {
        displayList.clear();
        updateRecentCard();
        updateMiniPlayer();
        String query = etSearch.getText().toString().trim().toLowerCase(Locale.getDefault());

        if (currentFolder == null) {
            btnBackFolder.setVisibility(View.GONE);
            tvHeader.setText(showingVideos ? "MIX Player · Videos" : "MIX Player · Music");

            Map<String, Integer> counts = new LinkedHashMap<>();
            Map<String, Boolean> folderHasNew = new LinkedHashMap<>();
            for (MediaItemModel m : allFiles) {
                counts.put(m.folder, counts.getOrDefault(m.folder, 0) + 1);
                if (m.isNew) folderHasNew.put(m.folder, true);
            }
            for (Map.Entry<String, Integer> e : counts.entrySet()) {
                if (query.isEmpty() || e.getKey().toLowerCase(Locale.getDefault()).contains(query)) {
                    String label = e.getValue() + (showingVideos ? " videos" : " tracks");
                    boolean hasNew = Boolean.TRUE.equals(folderHasNew.get(e.getKey()));
                    displayList.add(new MediaItemModel(e.getKey(), "", label, e.getKey(), showingVideos, true, hasNew));
                }
            }
        } else {
            btnBackFolder.setVisibility(View.VISIBLE);
            tvHeader.setText(currentFolder);
            for (MediaItemModel m : allFiles) {
                if (currentFolder.equals(m.folder) &&
                        (query.isEmpty() || m.title.toLowerCase(Locale.getDefault()).contains(query))) {
                    displayList.add(m);
                }
            }
        }
        adapter.notifyDataSetChanged();
    }

    private String formatDuration(long ms) {
        long sec = ms / 1000;
        return String.format(Locale.getDefault(), "%02d:%02d", sec / 60, sec % 60);
    }

    private String formatSize(long bytes) {
        return String.format(Locale.getDefault(), "%.1f MB", bytes / (1024.0 * 1024.0));
    }

    private void requestSystemDelete(List<Uri> uris, String msg) {
        if (uris.isEmpty()) return;
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                PendingIntent pi = MediaStore.createDeleteRequest(getContentResolver(), uris);
                startIntentSenderForResult(pi.getIntentSender(), REQ_DELETE, null, 0, 0, 0);
                return;
            } catch (IntentSender.SendIntentException e) {
                Toast.makeText(this, "Delete popup error: " + e.getMessage(), Toast.LENGTH_SHORT).show();
            }
        } else {
            for (Uri u : uris) {
                try { getContentResolver().delete(u, null, null); } catch (Exception ignored) {}
            }
        }
        exitSelectionMode();
        loadAllMedia();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_DELETE) {
            if (resultCode == RESULT_OK) {
                Toast.makeText(this, "Done! Original file(s) removed from Gallery.", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, "Delete cancelled — original file Gallery me hai.", Toast.LENGTH_SHORT).show();
            }
            exitSelectionMode();
            loadAllMedia();
        }
    }


    private void updateMiniPlayer() {
        if (BgPlayerService.sharedPlayer != null && !BgPlayerService.currentTitle.isEmpty()) {
            miniPlayer.setVisibility(View.VISIBLE);
            tvMiniTitle.setText(BgPlayerService.currentTitle);
            btnMiniPlayPause.setImageResource(BgPlayerService.sharedPlayer.isPlaying() ? R.drawable.ic_pause : R.drawable.ic_play);
            long c = BgPlayerService.sharedPlayer.getCurrentPosition();
            long d = Math.max(0, BgPlayerService.sharedPlayer.getDuration());
            tvMiniTime.setText(formatDuration(c) + " / " + formatDuration(d));
        } else {
            miniPlayer.setVisibility(View.GONE);
        }
    }


    private String getRealPathFromUri(Uri uri) {
        String[] proj = { MediaStore.MediaColumns.DATA };
        try (Cursor c = getContentResolver().query(uri, proj, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                int idx = c.getColumnIndex(MediaStore.MediaColumns.DATA);
                if (idx >= 0) return c.getString(idx);
            }
        } catch (Exception ignored) {}
        return null;
    }

}
