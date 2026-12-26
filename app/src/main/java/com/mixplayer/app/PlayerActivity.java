package com.mixplayer.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;

public class PlayerActivity extends Activity implements SurfaceHolder.Callback {

    private static final int REQ_SUBTITLE = 201;

    private SurfaceView surfaceView;
    private MediaPlayer mediaPlayer;
    private FrameLayout rootLayout;
    private LinearLayout topBar, bottomBar;
    private TextView tvTitle, tvCenterHud, tvSubtitle, tvCurrentTime, tvTotalTime;
    private Button btnPlayPause, btnAspect, btnAudio, btnSub, btnDelay;
    private SeekBar seekBar;

    private AudioManager audioManager;
    private Handler handler = new Handler();
    private boolean controlsVisible = true;
    private String videoPath;
    private int aspectMode = 0; // 0 = FIT, 1 = FILL, 2 = ZOOM
    private int audioDelayMs = 0;

    static class SubCue {
        long startMs, endMs;
        String text;
        SubCue(long s, long e, String t) { startMs = s; endMs = e; text = t; }
    }
    private ArrayList<SubCue> subtitles = new ArrayList<>();

    private float startY, startX;
    private float startBrightness;
    private int startVolume;
    private boolean isDragging = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        audioManager = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        videoPath = getIntent().getStringExtra("VIDEO_PATH");
        String title = getIntent().getStringExtra("VIDEO_TITLE");

        rootLayout = new FrameLayout(this);
        rootLayout.setBackgroundColor(Color.BLACK);

        // Video Surface
        surfaceView = new SurfaceView(this);
        surfaceView.getHolder().addCallback(this);
        FrameLayout.LayoutParams surfParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER);
        rootLayout.addView(surfaceView, surfParams);

        // Subtitle Overlay
        tvSubtitle = new TextView(this);
        tvSubtitle.setTextColor(Color.WHITE);
        tvSubtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        tvSubtitle.setTypeface(Typeface.DEFAULT_BOLD);
        tvSubtitle.setGravity(Gravity.CENTER);
        tvSubtitle.setShadowLayer(6, 2, 2, Color.BLACK);
        FrameLayout.LayoutParams subParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        subParams.bottomMargin = dp(80);
        subParams.leftMargin = dp(24);
        subParams.rightMargin = dp(24);
        rootLayout.addView(tvSubtitle, subParams);

        // Center HUD (Brightness / Volume)
        tvCenterHud = new TextView(this);
        tvCenterHud.setTextColor(Color.parseColor("#E0AAFF"));
        tvCenterHud.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        tvCenterHud.setTypeface(Typeface.DEFAULT_BOLD);
        tvCenterHud.setPadding(dp(22), dp(12), dp(22), dp(12));
        GradientDrawable hudBg = new GradientDrawable();
        hudBg.setColor(Color.parseColor("#CC1A1426"));
        hudBg.setCornerRadius(dp(16));
        hudBg.setStroke(dp(1), Color.parseColor("#9D4EDD"));
        tvCenterHud.setBackground(hudBg);
        tvCenterHud.setVisibility(View.GONE);
        FrameLayout.LayoutParams hudParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        rootLayout.addView(tvCenterHud, hudParams);

        // Top Bar
        topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(dp(16), dp(12), dp(16), dp(12));
        topBar.setBackgroundColor(Color.parseColor("#AA0D0A14"));

        Button btnBack = makeChipButton("←");
        btnBack.setOnClickListener(v -> finish());
        topBar.addView(btnBack);

        tvTitle = new TextView(this);
        tvTitle.setText(title != null ? title : "MIX Player");
        tvTitle.setTextColor(Color.WHITE);
        tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        tvTitle.setTypeface(Typeface.DEFAULT_BOLD);
        tvTitle.setMaxLines(1);
        tvTitle.setPadding(dp(12), 0, dp(12), 0);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        topBar.addView(tvTitle, titleParams);

        btnAudio = makeChipButton("Audio");
        btnAudio.setOnClickListener(v -> showAudioTrackDialog());
        topBar.addView(btnAudio);

        btnSub = makeChipButton("Sub");
        btnSub.setOnClickListener(v -> pickSubtitleFile());
        topBar.addView(btnSub);

        btnDelay = makeChipButton("Sync");
        btnDelay.setOnClickListener(v -> showAudioDelayDialog());
        topBar.addView(btnDelay);

        FrameLayout.LayoutParams topParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP);
        rootLayout.addView(topBar, topParams);

        // Bottom Bar
        bottomBar = new LinearLayout(this);
        bottomBar.setOrientation(LinearLayout.VERTICAL);
        bottomBar.setPadding(dp(16), dp(10), dp(16), dp(14));
        bottomBar.setBackgroundColor(Color.parseColor("#AA0D0A14"));

        LinearLayout seekRow = new LinearLayout(this);
        seekRow.setOrientation(LinearLayout.HORIZONTAL);
        seekRow.setGravity(Gravity.CENTER_VERTICAL);

        tvCurrentTime = new TextView(this);
        tvCurrentTime.setText("00:00");
        tvCurrentTime.setTextColor(Color.parseColor("#E0AAFF"));
        tvCurrentTime.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        seekRow.addView(tvCurrentTime);

        seekBar = new SeekBar(this);
        LinearLayout.LayoutParams sbParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        seekRow.addView(seekBar, sbParams);

        tvTotalTime = new TextView(this);
        tvTotalTime.setText("00:00");
        tvTotalTime.setTextColor(Color.parseColor("#A69BB8"));
        tvTotalTime.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        seekRow.addView(tvTotalTime);

        bottomBar.addView(seekRow);

        LinearLayout ctrlRow = new LinearLayout(this);
        ctrlRow.setOrientation(LinearLayout.HORIZONTAL);
        ctrlRow.setGravity(Gravity.CENTER);
        ctrlRow.setPadding(0, dp(8), 0, 0);

        Button btnRew = makeChipButton("-10s");
        btnRew.setOnClickListener(v -> seekRelative(-10000));
        ctrlRow.addView(btnRew);

        btnPlayPause = makeChipButton("⏸ Pause");
        btnPlayPause.setOnClickListener(v -> togglePlayPause());
        ctrlRow.addView(btnPlayPause);

        Button btnFwd = makeChipButton("+10s");
        btnFwd.setOnClickListener(v -> seekRelative(10000));
        ctrlRow.addView(btnFwd);

        btnAspect = makeChipButton("FIT");
        btnAspect.setOnClickListener(v -> cycleAspectMode());
        ctrlRow.addView(btnAspect);

        bottomBar.addView(ctrlRow);

        FrameLayout.LayoutParams botParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        rootLayout.addView(bottomBar, botParams);

        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                if (fromUser && mediaPlayer != null) mediaPlayer.seekTo(progress);
            }
            @Override public void onStartTrackingTouch(SeekBar sb) {}
            @Override public void onStopTrackingTouch(SeekBar sb) {}
        });

        rootLayout.setOnTouchListener(this::handleTouch);
        setContentView(rootLayout);
    }

    private Button makeChipButton(String text) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextColor(Color.WHITE);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor("#3C265E"));
        bg.setCornerRadius(dp(10));
        bg.setStroke(dp(1), Color.parseColor("#9D4EDD"));
        b.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(36));
        lp.leftMargin = dp(6);
        lp.rightMargin = dp(6);
        b.setLayoutParams(lp);
        b.setPadding(dp(12), 0, dp(12), 0);
        return b;
    }

    @Override
    public void surfaceCreated(SurfaceHolder holder) {
        try {
            mediaPlayer = new MediaPlayer();
            mediaPlayer.setDataSource(videoPath);
            mediaPlayer.setDisplay(holder);
            mediaPlayer.prepareAsync();
            mediaPlayer.setOnPreparedListener(mp -> {
                seekBar.setMax(mp.getDuration());
                tvTotalTime.setText(formatTime(mp.getDuration()));
                applyAspectMode();
                mp.start();
                handler.post(updateRunnable);
            });
            mediaPlayer.setOnVideoSizeChangedListener((mp, w, h) -> applyAspectMode());
        } catch (Exception e) {
            Toast.makeText(this, "Error playing video: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    @Override public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {}
    @Override public void surfaceDestroyed(SurfaceHolder holder) {
        if (mediaPlayer != null) {
            mediaPlayer.release();
            mediaPlayer = null;
        }
    }

    private boolean handleTouch(View v, MotionEvent e) {
        int height = rootLayout.getHeight();
        int width = rootLayout.getWidth();

        switch (e.getAction()) {
            case MotionEvent.ACTION_DOWN:
                startY = e.getY();
                startX = e.getX();
                isDragging = false;
                WindowManager.LayoutParams lp = getWindow().getAttributes();
                startBrightness = (lp.screenBrightness < 0) ? 0.5f : lp.screenBrightness;
                startVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC);
                return true;

            case MotionEvent.ACTION_MOVE:
                float deltaY = startY - e.getY();
                if (Math.abs(deltaY) > 25) {
                    isDragging = true;
                    float percent = deltaY / (height * 0.7f);
                    if (startX < width / 2f) {
                        float newB = Math.max(0.02f, Math.min(1.0f, startBrightness + percent));
                        WindowManager.LayoutParams attrs = getWindow().getAttributes();
                        attrs.screenBrightness = newB;
                        getWindow().setAttributes(attrs);
                        showHud("☀ Brightness: " + (int)(newB * 100) + "%");
                    } else {
                        int maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
                        int newVol = Math.max(0, Math.min(maxVol, startVolume + (int)(percent * maxVol)));
                        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, newVol, 0);
                        showHud("🔊 Volume: " + (int)((newVol / (float)maxVol) * 100) + "%");
                    }
                }
                return true;

            case MotionEvent.ACTION_UP:
                if (!isDragging) {
                    toggleControls();
                } else {
                    handler.postDelayed(() -> tvCenterHud.setVisibility(View.GONE), 700);
                }
                return true;
        }
        return false;
    }

    private void showHud(String text) {
        tvCenterHud.setText(text);
        tvCenterHud.setVisibility(View.VISIBLE);
    }

    private void toggleControls() {
        controlsVisible = !controlsVisible;
        int vis = controlsVisible ? View.VISIBLE : View.GONE;
        topBar.setVisibility(vis);
        bottomBar.setVisibility(vis);
    }

    private void togglePlayPause() {
        if (mediaPlayer == null) return;
        if (mediaPlayer.isPlaying()) {
            mediaPlayer.pause();
            btnPlayPause.setText("▶ Play");
        } else {
            mediaPlayer.start();
            btnPlayPause.setText("⏸ Pause");
        }
    }

    private void seekRelative(int ms) {
        if (mediaPlayer == null) return;
        int pos = Math.max(0, Math.min(mediaPlayer.getDuration(), mediaPlayer.getCurrentPosition() + ms));
        mediaPlayer.seekTo(pos);
        showHud((ms > 0 ? "» +" : "« ") + (ms / 1000) + "s");
        handler.postDelayed(() -> tvCenterHud.setVisibility(View.GONE), 500);
    }

    private void cycleAspectMode() {
        aspectMode = (aspectMode + 1) % 3;
        applyAspectMode();
    }

    private void applyAspectMode() {
        if (mediaPlayer == null) return;
        int vw = mediaPlayer.getVideoWidth();
        int vh = mediaPlayer.getVideoHeight();
        if (vw == 0 || vh == 0) return;

        int sw = rootLayout.getWidth();
        int sh = rootLayout.getHeight();
        if (sw == 0 || sh == 0) return;

        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) surfaceView.getLayoutParams();
        if (aspectMode == 0) {
            float videoRatio = (float) vw / vh;
            float screenRatio = (float) sw / sh;
            if (videoRatio > screenRatio) {
                lp.width = sw;
                lp.height = (int) (sw / videoRatio);
            } else {
                lp.width = (int) (sh * videoRatio);
                lp.height = sh;
            }
            btnAspect.setText("FIT");
        } else if (aspectMode == 1) {
            lp.width = sw;
            lp.height = sh;
            btnAspect.setText("FILL");
        } else {
            float videoRatio = (float) vw / vh;
            float screenRatio = (float) sw / sh;
            if (videoRatio > screenRatio) {
                lp.width = (int) (sh * videoRatio);
                lp.height = sh;
            } else {
                lp.width = sw;
                lp.height = (int) (sw / videoRatio);
            }
            btnAspect.setText("ZOOM");
        }
        surfaceView.setLayoutParams(lp);
    }

    private void showAudioTrackDialog() {
        if (mediaPlayer == null) return;
        try {
            MediaPlayer.TrackInfo[] info = mediaPlayer.getTrackInfo();
            ArrayList<Integer> audioIndices = new ArrayList<>();
            ArrayList<String> names = new ArrayList<>();
            for (int i = 0; i < info.length; i++) {
                if (info[i].getTrackType() == MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_AUDIO) {
                    audioIndices.add(i);
                    names.add("Track " + audioIndices.size() + " (" + info[i].getLanguage() + ")");
                }
            }
            if (audioIndices.isEmpty()) {
                Toast.makeText(this, "No alternate audio tracks found", Toast.LENGTH_SHORT).show();
                return;
            }
            String[] items = names.toArray(new String[0]);
            new AlertDialog.Builder(this)
                    .setTitle("Select Audio Track")
                    .setItems(items, (d, which) -> {
                        mediaPlayer.selectTrack(audioIndices.get(which));
                        Toast.makeText(this, "Selected " + items[which], Toast.LENGTH_SHORT).show();
                    })
                    .show();
        } catch (Exception e) {
            Toast.makeText(this, "Audio tracks unavailable", Toast.LENGTH_SHORT).show();
        }
    }

    private void showAudioDelayDialog() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(dp(20), dp(16), dp(20), dp(8));

        TextView label = new TextView(this);
        label.setText("Audio / Subtitle Sync Delay: " + audioDelayMs + " ms");
        layout.addView(label);

        SeekBar sb = new SeekBar(this);
        sb.setMax(2000);
        sb.setProgress(audioDelayMs + 1000);
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean u) {
                audioDelayMs = p - 1000;
                label.setText("Audio / Subtitle Sync Delay: " + audioDelayMs + " ms");
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });
        layout.addView(sb);

        new AlertDialog.Builder(this)
                .setTitle("Audio Delay Sync")
                .setView(layout)
                .setPositiveButton("Done", null)
                .show();
    }

    private void pickSubtitleFile() {
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.setType("*/*");
        startActivityForResult(Intent.createChooser(intent, "Select .srt Subtitle"), REQ_SUBTITLE);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == REQ_SUBTITLE && resultCode == RESULT_OK && data != null) {
            parseSrt(data.getData());
        }
    }

    private void parseSrt(Uri uri) {
        subtitles.clear();
        try {
            InputStream is = getContentResolver().openInputStream(uri);
            BufferedReader br = new BufferedReader(new InputStreamReader(is));
            String line;
            while ((line = br.readLine()) != null) {
                if (line.contains("-->")) {
                    String[] parts = line.split("-->");
                    long start = parseSrtTime(parts[0].trim());
                    long end = parseSrtTime(parts[1].trim());
                    StringBuilder sb = new StringBuilder();
                    while ((line = br.readLine()) != null && !line.trim().isEmpty()) {
                        sb.append(line).append("\n");
                    }
                    subtitles.add(new SubCue(start, end, sb.toString().trim()));
                }
            }
            br.close();
            Toast.makeText(this, "Loaded " + subtitles.size() + " subtitle lines", Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            Toast.makeText(this, "Subtitle load error", Toast.LENGTH_SHORT).show();
        }
    }

    private long parseSrtTime(String t) {
        t = t.replace(",", ":");
        String[] p = t.split(":");
        return Long.parseLong(p[0]) * 3600000L +
               Long.parseLong(p[1]) * 60000L +
               Long.parseLong(p[2]) * 1000L +
               Long.parseLong(p[3]);
    }

    private Runnable updateRunnable = new Runnable() {
        @Override
        public void run() {
            if (mediaPlayer != null && mediaPlayer.isPlaying()) {
                int pos = mediaPlayer.getCurrentPosition();
                seekBar.setProgress(pos);
                tvCurrentTime.setText(formatTime(pos));

                long adjPos = pos - audioDelayMs;
                String currentSub = "";
                for (SubCue cue : subtitles) {
                    if (adjPos >= cue.startMs && adjPos <= cue.endMs) {
                        currentSub = cue.text;
                        break;
                    }
                }
                tvSubtitle.setText(currentSub);
            }
            handler.postDelayed(this, 250);
        }
    };

    private String formatTime(long ms) {
        long s = ms / 1000;
        long m = s / 60;
        s = s % 60;
        return String.format("%02d:%02d", m, s);
    }

    private int dp(int val) {
        return (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, val, getResources().getDisplayMetrics());
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        handler.removeCallbacks(updateRunnable);
        if (mediaPlayer != null) {
            mediaPlayer.release();
            mediaPlayer = null;
        }
    }
}
