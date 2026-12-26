package com.mixplayer.app;

import android.Manifest;
import android.content.ContentUris;
import android.content.Intent;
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
    private RecyclerView recyclerView;
    private TextView tvHeader;
    private ImageButton btnBackFolder;
    private EditText etSearch;
    private boolean showingVideos = true;
    private String currentFolder = null;

    private final List<MediaItemModel> allFiles = new ArrayList<>();
    private final List<MediaItemModel> displayList = new ArrayList<>();
    private MediaAdapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        tvHeader = findViewById(R.id.tvHeader);
        btnBackFolder = findViewById(R.id.btnBackFolder);
        etSearch = findViewById(R.id.etSearch);
        recyclerView = findViewById(R.id.recyclerView);
        BottomNavigationView bottomNav = findViewById(R.id.bottomNav);

        recyclerView.setLayoutManager(new LinearLayoutManager(this));
        adapter = new MediaAdapter(displayList, item -> {
            if (item.isFolder) {
                currentFolder = item.folder;
                etSearch.setText("");
                renderList();
            } else {
                Intent intent = new Intent(this, PlayerActivity.class);
                intent.putExtra("uri", item.uri);
                intent.putExtra("title", item.title);
                intent.putExtra("isVideo", item.isVideo);
                startActivity(intent);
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
                MediaStore.MediaColumns.DATA
        };

        try (Cursor c = getContentResolver().query(collection, proj, null, null,
                MediaStore.MediaColumns.DATE_ADDED + " DESC")) {
            if (c != null) {
                int idCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns._ID);
                int nameCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME);
                int durCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns.DURATION);
                int sizeCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE);
                int dataCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns.DATA);

                while (c.moveToNext()) {
                    long id = c.getLong(idCol);
                    String name = c.getString(nameCol);
                    long durMs = c.getLong(durCol);
                    long sizeB = c.getLong(sizeCol);
                    String path = c.getString(dataCol);
                    String folderName = "Internal";
                    if (path != null) {
                        File parent = new File(path).getParentFile();
                        if (parent != null) folderName = parent.getName();
                    }
                    Uri uri = ContentUris.withAppendedId(collection, id);
                    String meta = formatDuration(durMs) + "  •  " + formatSize(sizeB);
                    allFiles.add(new MediaItemModel(name, uri.toString(), meta, folderName, showingVideos, false));
                }
            }
        } catch (Exception e) {
            Toast.makeText(this, "Error: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
        renderList();
    }

    private void renderList() {
        displayList.clear();
        String query = etSearch.getText().toString().trim().toLowerCase(Locale.getDefault());

        if (currentFolder == null) {
            btnBackFolder.setVisibility(View.GONE);
            tvHeader.setText(showingVideos ? "MIX Player · Videos" : "MIX Player · Music");

            Map<String, Integer> counts = new LinkedHashMap<>();
            for (MediaItemModel m : allFiles) {
                counts.put(m.folder, counts.getOrDefault(m.folder, 0) + 1);
            }
            for (Map.Entry<String, Integer> e : counts.entrySet()) {
                if (query.isEmpty() || e.getKey().toLowerCase(Locale.getDefault()).contains(query)) {
                    String label = e.getValue() + (showingVideos ? " videos" : " tracks");
                    displayList.add(new MediaItemModel(e.getKey(), "", label, e.getKey(), showingVideos, true));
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
