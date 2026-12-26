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
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class MainActivity extends AppCompatActivity {
    private static final int REQ_PERM = 101;
    private RecyclerView recyclerView;
    private TextView tvHeader;
    private boolean showingVideos = true;
    private final List<MediaItemModel> list = new ArrayList<>();
    private MediaAdapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        tvHeader = findViewById(R.id.tvHeader);
        recyclerView = findViewById(R.id.recyclerView);
        BottomNavigationView bottomNav = findViewById(R.id.bottomNav);

        recyclerView.setLayoutManager(new LinearLayoutManager(this));
        adapter = new MediaAdapter(list, item -> {
            Intent intent = new Intent(this, PlayerActivity.class);
            intent.putExtra("uri", item.uri);
            intent.putExtra("title", item.title);
            intent.putExtra("isVideo", item.isVideo);
            startActivity(intent);
        });
        recyclerView.setAdapter(adapter);

        bottomNav.setOnItemSelectedListener(item -> {
            if (item.getItemId() == R.id.nav_videos) {
                showingVideos = true;
                tvHeader.setText("MIX Player · Videos");
                loadMedia();
                return true;
            } else if (item.getItemId() == R.id.nav_music) {
                showingVideos = false;
                tvHeader.setText("MIX Player · Music");
                loadMedia();
                return true;
            }
            return false;
        });

        checkPermissionsAndLoad();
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
            loadMedia();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_PERM) loadMedia();
    }

    private void loadMedia() {
        list.clear();
        Uri collection = showingVideos
                ? MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                : MediaStore.Audio.Media.EXTERNAL_CONTENT_URI;

        String[] proj = {
                MediaStore.MediaColumns._ID,
                MediaStore.MediaColumns.DISPLAY_NAME,
                MediaStore.MediaColumns.DURATION,
                MediaStore.MediaColumns.SIZE
        };

        try (Cursor c = getContentResolver().query(collection, proj, null, null,
                MediaStore.MediaColumns.DATE_ADDED + " DESC")) {
            if (c != null) {
                int idCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns._ID);
                int nameCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME);
                int durCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns.DURATION);
                int sizeCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE);
                while (c.moveToNext()) {
                    long id = c.getLong(idCol);
                    String name = c.getString(nameCol);
                    long durMs = c.getLong(durCol);
                    long sizeB = c.getLong(sizeCol);
                    Uri uri = ContentUris.withAppendedId(collection, id);
                    String meta = formatDuration(durMs) + "  •  " + formatSize(sizeB);
                    list.add(new MediaItemModel(name, uri.toString(), meta, showingVideos));
                }
            }
        } catch (Exception e) {
            Toast.makeText(this, "Error loading media: " + e.getMessage(), Toast.LENGTH_SHORT).show();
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
