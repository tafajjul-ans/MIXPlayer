package com.mixplayer.app;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;

public class MainActivity extends Activity {

    private static final int REQ_PERM = 101;
    private ArrayList<VideoItem> videoList = new ArrayList<>();
    private VideoAdapter adapter;

    static class VideoItem {
        String title;
        String path;
        long duration;

        VideoItem(String title, String path, long duration) {
            this.title = title;
            this.path = path;
            this.duration = duration;
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#0D0A14"));

        // Top App Bar
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(20), dp(18), dp(20), dp(18));
        header.setBackgroundColor(Color.parseColor("#161022"));

        TextView logo = new TextView(this);
        logo.setText("MIX Player");
        logo.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        logo.setTypeface(Typeface.DEFAULT_BOLD);
        logo.setTextColor(Color.parseColor("#C77DFF"));
        header.addView(logo);

        TextView badge = new TextView(this);
        badge.setText("  PRO");
        badge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        badge.setTypeface(Typeface.DEFAULT_BOLD);
        badge.setTextColor(Color.parseColor("#9D4EDD"));
        header.addView(badge);

        root.addView(header);

        // Video List
        ListView listView = new ListView(this);
        listView.setDivider(null);
        listView.setDividerHeight(dp(10));
        listView.setPadding(dp(14), dp(14), dp(14), dp(14));
        listView.setClipToPadding(false);

        adapter = new VideoAdapter();
        listView.setAdapter(adapter);

        listView.setOnItemClickListener((parent, view, position, id) -> {
            VideoItem item = videoList.get(position);
            Intent intent = new Intent(MainActivity.this, PlayerActivity.class);
            intent.putExtra("VIDEO_PATH", item.path);
            intent.putExtra("VIDEO_TITLE", item.title);
            startActivity(intent);
        });

        root.addView(listView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        setContentView(root);
        checkPermissionAndLoad();
    }

    private void checkPermissionAndLoad() {
        String perm = (Build.VERSION.SDK_INT >= 33)
                ? Manifest.permission.READ_MEDIA_VIDEO
                : Manifest.permission.READ_EXTERNAL_STORAGE;

        if (checkSelfPermission(perm) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{perm}, REQ_PERM);
        } else {
            loadVideos();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        if (requestCode == REQ_PERM && grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            loadVideos();
        } else {
            Toast.makeText(this, "Storage permission needed to load videos", Toast.LENGTH_LONG).show();
        }
    }

    private void loadVideos() {
        videoList.clear();
        Uri uri = MediaStore.Video.Media.EXTERNAL_CONTENT_URI;
        String[] proj = {
                MediaStore.Video.Media.TITLE,
                MediaStore.Video.Media.DATA,
                MediaStore.Video.Media.DURATION
        };

        Cursor cursor = getContentResolver().query(uri, proj, null, null,
                MediaStore.Video.Media.DATE_MODIFIED + " DESC");

        if (cursor != null) {
            while (cursor.moveToNext()) {
                String title = cursor.getString(0);
                String path = cursor.getString(1);
                long dur = cursor.getLong(2);
                videoList.add(new VideoItem(title, path, dur));
            }
            cursor.close();
        }
        adapter.notifyDataSetChanged();
    }

    private String formatTime(long ms) {
        long totalSec = ms / 1000;
        long h = totalSec / 3600;
        long m = (totalSec % 3600) / 60;
        long s = totalSec % 60;
        if (h > 0) return String.format("%d:%02d:%02d", h, m, s);
        return String.format("%02d:%02d", m, s);
    }

    private int dp(int val) {
        return (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, val, getResources().getDisplayMetrics());
    }

    class VideoAdapter extends BaseAdapter {
        @Override public int getCount() { return videoList.size(); }
        @Override public Object getItem(int position) { return videoList.get(position); }
        @Override public long getItemId(int position) { return position; }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            LinearLayout card = new LinearLayout(MainActivity.this);
            card.setOrientation(LinearLayout.HORIZONTAL);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setPadding(dp(16), dp(14), dp(16), dp(14));

            GradientDrawable bg = new GradientDrawable();
            bg.setColor(Color.parseColor("#1A1426"));
            bg.setCornerRadius(dp(14));
            bg.setStroke(dp(1), Color.parseColor("#2E2147"));
            card.setBackground(bg);

            // Play Icon Circle
            TextView icon = new TextView(MainActivity.this);
            icon.setText("▶");
            icon.setTextColor(Color.WHITE);
            icon.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
            icon.setGravity(Gravity.CENTER);
            GradientDrawable circle = new GradientDrawable();
            circle.setShape(GradientDrawable.OVAL);
            circle.setColor(Color.parseColor("#9D4EDD"));
            icon.setBackground(circle);
            card.addView(icon, new LinearLayout.LayoutParams(dp(44), dp(44)));

            LinearLayout info = new LinearLayout(MainActivity.this);
            info.setOrientation(LinearLayout.VERTICAL);
            info.setPadding(dp(14), 0, 0, 0);

            VideoItem item = videoList.get(position);

            TextView tvTitle = new TextView(MainActivity.this);
            tvTitle.setText(item.title);
            tvTitle.setTextColor(Color.parseColor("#F5F0FF"));
            tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            tvTitle.setTypeface(Typeface.DEFAULT_BOLD);
            tvTitle.setMaxLines(1);
            info.addView(tvTitle);

            TextView tvDur = new TextView(MainActivity.this);
            tvDur.setText("Duration: " + formatTime(item.duration));
            tvDur.setTextColor(Color.parseColor("#A69BB8"));
            tvDur.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            tvDur.setPadding(0, dp(4), 0, 0);
            info.addView(tvDur);

            card.addView(info, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            return card;
        }
    }
}
