package com.mixplayer.app;

import android.Manifest;
import android.content.ContentUris;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class MainActivity extends AppCompatActivity {
    private static final int REQ_PERM = 101;
    private static final String PREFS = "mix_prefs";

    private RecyclerView recyclerView;
    private TextView tvHeader, tvRecentTitle;
    private LinearLayout cardRecent;
    private ImageButton btnBackFolder;
    private EditText etSearch;
    private boolean showingVideos = true;
    private String currentFolder = null;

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
        btnBackFolder = findViewById(R.id.btnBackFolder);
        etSearch = findViewById(R.id.etSearch);
        recyclerView = findViewById(R.id.recyclerView);
        BottomNavigationView bottomNav = findViewById(R.id.bottomNav);

        findViewById(R.id.btnPrivacy).setOnClickListener(v ->
                startActivity(new Intent(this, PrivateVaultActivity.class)));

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
        adapter = new MediaAdapter(displayList, item -> {
            if (item.isFolder) {
                currentFolder = item.folder;
                etSearch.setText("");
                renderList();
            } else {
                // Mark as played so NEW badge disappears
                prefs.edit().putBoolean("played_" + item.uri, true).apply();
                if (item.isVideo) {
                    Intent intent = new Intent(this, PlayerActivity.class);
                    intent.putExtra("uri", item.uri);
                    intent.putExtra("title", item.title);
                    startActivity(intent);
                } else {
                    Intent intent = new Intent(this, MusicPlayerActivity.class);
                    intent.putExtra("uri", item.uri);
                    intent.putExtra("title", item.title);
                    startActivity(intent);
                }
            }
        });
        recyclerView.setAdapter(adapter);

        btnBackFolder.setOnClickListener(v -> {
            currentFolder = null;
            etSearch.setText("");
            renderList();
        });

        etSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { renderList(); }
            @Override public void afterTextChanged(Editable s) {}
        });

        bottomNav.setOnItemSelectedListener(item -> {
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
            }
            return false;
        });

        checkPermissionsAndLoad();
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateRecentCard();
        if (!allFiles.isEmpty()) loadAllMedia();
    }

    private void updateRecentCard() {
        String lastUri = prefs.getString("last_video_uri", null);
        String lastTitle = prefs.getString("last_video_title", "");
        if (showingVideos && currentFolder == null && lastUri != null) {
            long pos = prefs.getLong("pos_" + lastUri, 0);
            cardRecent.setVisibility(View.VISIBLE);
            tvRecentTitle.setText(lastTitle + (pos > 0 ? "  (" + formatDuration(pos) + ")" : ""));
        } else {
            cardRecent.setVisibility(View.GONE);
        }
    }

    @Override
    public void onBackPressed() {
        if (currentFolder != null) {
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
        if (!needed.isEmpty()) {
            ActivityCompat.requestPermissions(this, needed.toArray(new String[0]), REQ_PERM);
        } else {
            loadAllMedia();
        }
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
                    Uri uri = ContentUris.withAppendedId(collection, id);
                    String uriStr = uri.toString();
                    boolean played = prefs.getBoolean("played_" + uriStr, false);
                    boolean isNew = !played && (nowSec - addedSec) < sevenDaysSec;

                    String meta = formatDuration(durMs) + "  •  " + formatSize(sizeB);
                    if (showingVideos) {
                        long resumePos = prefs.getLong("pos_" + uriStr, 0);
                        if (resumePos > 3000 && resumePos < durMs - 3000) {
                            meta += "  •  RESUME " + formatDuration(resumePos);
                        }
                    }
                    allFiles.add(new MediaItemModel(name, uriStr, meta, folderName, showingVideos, false, isNew));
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
        long m = sec / 60;
        long s = sec % 60;
        return String.format(Locale.getDefault(), "%02d:%02d", m, s);
    }

    private String formatSize(long bytes) {
        double mb = bytes / (1024.0 * 1024.0);
        return String.format(Locale.getDefault(), "%.1f MB", mb);
    }
}
