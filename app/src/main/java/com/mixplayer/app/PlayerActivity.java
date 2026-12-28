package com.mixplayer.app;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowCompat;
import androidx.media3.ui.SubtitleView;
import androidx.media3.ui.CaptionStyleCompat;
import android.view.ScaleGestureDetector;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.media3.common.C;
import androidx.media3.common.Format;
import androidx.media3.common.MediaItem;
import androidx.media3.common.TrackSelectionOverride;
import androidx.media3.common.Tracks;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.AspectRatioFrameLayout;
import androidx.media3.ui.PlayerView;
import java.util.ArrayList;
import java.util.List;

public class PlayerActivity extends AppCompatActivity {
    private ExoPlayer player;
    private PlayerView playerView;
    private ScaleGestureDetector scaleGestureDetector;
    private float videoScale = 1.0f;
    private int currentResizeIdx = 0;
    private LinearLayout topBar, sideControls;
    private ImageButton btnUnlock;
    private TextView tvHint;
    private AudioManager audioManager;
    private GestureDetector gestureDetector;
    private SharedPreferences prefs;

    private String uriStr;
    private String videoTitle = "";
    private boolean isLocked = false;
    private boolean controlsVisible = false;
    private boolean handedToBg = false;
    private boolean isSpeedHolding = false;
    private float baseSpeed = 1.0f;

    private int resizeIndex = 0;
    private final int[] resizeModes = {
            AspectRatioFrameLayout.RESIZE_MODE_FIT,
            AspectRatioFrameLayout.RESIZE_MODE_FILL,
            AspectRatioFrameLayout.RESIZE_MODE_ZOOM,
            AspectRatioFrameLayout.RESIZE_MODE_FIXED_WIDTH
    };
    private final String[] resizeNames = {"FIT", "FILL", "ZOOM", "16:9 / WIDTH"};
    private long audioDelayMs = 0;
    private float startY;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable hideHint = () -> tvHint.setVisibility(View.GONE);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setContentView(R.layout.activity_player);

        // FIX: Stop any background audio so it never clashes with video audio
        if (BgPlayerService.sharedPlayer != null && BgPlayerService.sharedPlayer.isPlaying()) {
            BgPlayerService.sharedPlayer.pause();
        }

        prefs = getSharedPreferences("mix_prefs", MODE_PRIVATE);
        playerView = findViewById(R.id.playerView);
        topBar = findViewById(R.id.topBar);
        sideControls = findViewById(R.id.sideControls);
        btnUnlock = findViewById(R.id.btnUnlock);
        tvHint = findViewById(R.id.tvGestureHint);
        TextView tvTitle = findViewById(R.id.tvPlayerTitle);

        audioManager = (AudioManager) getSystemService(Context.AUDIO_SERVICE);

        uriStr = getIntent().getStringExtra("uri");
        videoTitle = getIntent().getStringExtra("title");
        if (videoTitle == null) videoTitle = "Video";
        tvTitle.setText(videoTitle);

        if (uriStr != null) {
            prefs.edit()
                    .putString("last_video_uri", uriStr)
                    .putString("last_video_title", videoTitle)
                    .apply();
        }

        player = new ExoPlayer.Builder(this).build();
                playerView.setPlayer(player);
        // Ensure Next button is enabled & highlighted when more videos exist
        try {
            android.view.View nextBtn = playerView.findViewById(androidx.media3.ui.R.id.exo_next);
            if (nextBtn != null) {
                nextBtn.setEnabled(true);
                nextBtn.setAlpha(1.0f);
                nextBtn.setClickable(true);
                nextBtn.setOnClickListener(v -> {
                    if (player != null && player.hasNextMediaItem()) {
                        player.seekToNextMediaItem();
                    }
                });
            }
        } catch (Exception ignored) {}


        // True Immersive Fullscreen & Display Cutout support (MX Player style)
        try {
            WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                WindowManager.LayoutParams lp = getWindow().getAttributes();
                lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
                getWindow().setAttributes(lp);
            }
            WindowInsetsControllerCompat controller = WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
            if (controller != null) {
                controller.hide(WindowInsetsCompat.Type.systemBars());
                controller.setSystemBarsBehavior(WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        } catch (Exception ignored) {}

        // Subtitle styling: remove black background box, add clean edge outline
        try {
            SubtitleView sv = playerView.getSubtitleView();
            if (sv != null) {
                CaptionStyleCompat style = new CaptionStyleCompat(
                        Color.WHITE,
                        Color.TRANSPARENT,
                        Color.TRANSPARENT,
                        CaptionStyleCompat.EDGE_TYPE_OUTLINE,
                        Color.BLACK,
                        null
                );
                sv.setStyle(style);
                sv.setApplyEmbeddedStyles(false);
                sv.setApplyEmbeddedFontSizes(false);
            }
        } catch (Exception ignored) {}

        // 2-Finger Pinch-to-Zoom on video surface
        scaleGestureDetector = new ScaleGestureDetector(this, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScale(ScaleGestureDetector detector) {
                videoScale *= detector.getScaleFactor();
                videoScale = Math.max(0.8f, Math.min(videoScale, 2.5f));
                android.view.View surface = playerView.getVideoSurfaceView();
                if (surface == null) surface = playerView;
                if (surface != null) {
                    surface.setScaleX(videoScale);
                    surface.setScaleY(videoScale);
                }
                int pct = Math.round(videoScale * 100);
                android.widget.Toast.makeText(PlayerActivity.this, "Zoom: " + pct + "%", android.widget.Toast.LENGTH_SHORT).show();
                return true;
            }
        });
        playerView.setOnTouchListener((v, event) -> {
            if (scaleGestureDetector != null) {
                scaleGestureDetector.onTouchEvent(event);
            }
            return false;
        });
        // Theme timeline / progress bar to match MIX Player purple OLED theme
        try {
            androidx.media3.ui.DefaultTimeBar tb = playerView.findViewById(androidx.media3.ui.R.id.exo_progress);
            if (tb != null) {
                tb.setPlayedColor(0xFF7C4DFF);
                tb.setScrubberColor(0xFFB388FF);
                tb.setBufferedColor(0x66B388FF);
                tb.setUnplayedColor(0x44FFFFFF);
            }
        } catch (Exception ignored) {}
        playerView.setUseController(false);
        topBar.setVisibility(View.GONE);
        sideControls.setVisibility(View.GONE);

        if (uriStr != null) {
            player.setMediaItem(MediaItem.fromUri(Uri.parse(uriStr)));
            long resumePos = prefs.getLong("pos_" + uriStr, 0);
            player.prepare();
            if (resumePos > 3000) player.seekTo(resumePos);
            player.play();
        }

        findViewById(R.id.btnPlayerBack).setOnClickListener(v -> finish());
        findViewById(R.id.btnAudioTrack).setOnClickListener(v -> showTrackDialog(C.TRACK_TYPE_AUDIO, "Audio Track"));
        findViewById(R.id.btnSubtitle).setOnClickListener(v -> showTrackDialog(C.TRACK_TYPE_TEXT, "Subtitles"));
        findViewById(R.id.btnAudioDelay).setOnClickListener(v -> showAudioDelayDialog());
        findViewById(R.id.btnSpeed).setOnClickListener(v -> showSpeedDialog());
        findViewById(R.id.btnLock).setOnClickListener(v -> setLocked(true));
        btnUnlock.setOnClickListener(v -> setLocked(false));
        findViewById(R.id.btnBgPlay).setOnClickListener(v -> switchToBackgroundAudio());

        findViewById(R.id.btnAspect).setOnClickListener(v -> {
            resizeIndex = (resizeIndex + 1) % resizeModes.length;
            playerView.setResizeMode(resizeModes[resizeIndex]);
            showHint("Screen: " + resizeNames[resizeIndex]);
        });

        findViewById(R.id.btnRotate).setOnClickListener(v -> {
            int ori = getRequestedOrientation();
            if (ori == ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE) {
                setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
                showHint("Portrait");
            } else {
                setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
                showHint("Landscape");
            }
        });

        gestureDetector = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onSingleTapConfirmed(MotionEvent e) {
                if (isLocked) return true;
                controlsVisible = !controlsVisible;
                playerView.setUseController(controlsVisible);
                if (controlsVisible) playerView.showController();
                else playerView.hideController();
                topBar.setVisibility(controlsVisible ? View.VISIBLE : View.GONE);
                sideControls.setVisibility(controlsVisible ? View.VISIBLE : View.GONE);
                return true;
            }

            @Override
            public boolean onDoubleTap(MotionEvent e) {
                if (isLocked) return true;
                float x = e.getX();
                float w = playerView.getWidth();
                if (x < w * 0.33f) {
                    player.seekTo(Math.max(0, player.getCurrentPosition() - 10000));
                    showHint("<< -10s");
                } else if (x > w * 0.66f) {
                    player.seekTo(Math.min(player.getDuration(), player.getCurrentPosition() + 10000));
                    showHint("+10s >>");
                } else {
                    if (player.isPlaying()) {
                        player.pause();
                        showHint("Paused");
                    } else {
                        player.play();
                        showHint("Playing");
                    }
                }
                return true;
            }

            @Override
            public void onLongPress(MotionEvent e) {
                if (isLocked || player == null) return;
                isSpeedHolding = true;
                player.setPlaybackSpeed(2.0f);
                tvHint.setText(">> 2x Speed");
                tvHint.setVisibility(View.VISIBLE);
                handler.removeCallbacks(hideHint);
            }
        });

        playerView.setOnTouchListener((v, event) -> {
            if (isLocked) return true;
            gestureDetector.onTouchEvent(event);
            switch (event.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    startY = event.getY();
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (!isSpeedHolding) {
                        float dy = startY - event.getY();
                        if (Math.abs(dy) > 35) {
                            startY = event.getY();
                            if (event.getX() < v.getWidth() / 2f) adjustBrightness(dy > 0 ? 0.05f : -0.05f);
                            else adjustVolume(dy > 0);
                            return true;
                        }
                    }
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    if (isSpeedHolding) {
                        isSpeedHolding = false;
                        if (player != null) player.setPlaybackSpeed(baseSpeed);
                        tvHint.setVisibility(View.GONE);
                    }
                    break;
            }
            return true;
        });
    }

    private void switchToBackgroundAudio() {
        if (uriStr == null || player == null) return;
        long pos = player.getCurrentPosition();
        handedToBg = true;
        saveProgress();

        ExoPlayer bg = BgPlayerService.getOrCreate(this);
        BgPlayerService.currentTitle = videoTitle + " (BG)";
        bg.setMediaItem(MediaItem.fromUri(Uri.parse(uriStr)));
        bg.prepare();
        bg.seekTo(pos);
        bg.play();

        Intent svc = new Intent(this, BgPlayerService.class);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(svc);
        else startService(svc);

        Toast.makeText(this, "Playing in background audio", Toast.LENGTH_SHORT).show();
        finish();
    }

    private void setLocked(boolean lock) {
        isLocked = lock;
        controlsVisible = false;
        playerView.setUseController(false);
        playerView.hideController();
        topBar.setVisibility(View.GONE);
        sideControls.setVisibility(View.GONE);
        btnUnlock.setVisibility(lock ? View.VISIBLE : View.GONE);
        showHint(lock ? "Screen Locked" : "Unlocked");
    }

    private void showTrackDialog(int trackType, String title) {
        Tracks tracks = player.getCurrentTracks();
        List<String> labels = new ArrayList<>();
        List<Tracks.Group> groups = new ArrayList<>();
        List<Integer> indices = new ArrayList<>();
        labels.add("Disable / Off");
        groups.add(null);
        indices.add(-1);

        for (Tracks.Group g : tracks.getGroups()) {
            if (g.getType() == trackType) {
                for (int i = 0; i < g.length; i++) {
                    Format f = g.getTrackFormat(i);
                    String lang = f.language != null ? f.language.toUpperCase() : "Track " + (i + 1);
                    String label = f.label != null ? f.label + " (" + lang + ")" : lang;
                    labels.add(label);
                    groups.add(g);
                    indices.add(i);
                }
            }
        }

        new AlertDialog.Builder(this)
                .setTitle(title)
                .setItems(labels.toArray(new String[0]), (d, which) -> {
                    if (which == 0) {
                        player.setTrackSelectionParameters(player.getTrackSelectionParameters().buildUpon()
                                .setTrackTypeDisabled(trackType, true).build());
                        showHint(title + ": OFF");
                    } else {
                        player.setTrackSelectionParameters(player.getTrackSelectionParameters().buildUpon()
                                .setTrackTypeDisabled(trackType, false)
                                .setOverrideForType(new TrackSelectionOverride(groups.get(which).getMediaTrackGroup(), indices.get(which)))
                                .build());
                        showHint(title + ": " + labels.get(which));
                    }
                }).show();
    }

    private void showAudioDelayDialog() {
        String[] opts = {"-500 ms", "-100 ms", "Reset (0 ms)", "+100 ms", "+500 ms"};
        long[] vals = {-500, -100, 0, 100, 500};
        new AlertDialog.Builder(this)
                .setTitle("Audio Delay (" + audioDelayMs + " ms)")
                .setItems(opts, (d, which) -> {
                    audioDelayMs = (which == 2) ? 0 : audioDelayMs + vals[which];
                    showHint("Audio Delay: " + audioDelayMs + " ms");
                }).show();
    }

    private void showSpeedDialog() {
        String[] labels = {"0.5x", "0.75x", "1.0x (Normal)", "1.25x", "1.5x", "2.0x"};
        float[] speeds = {0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f};
        new AlertDialog.Builder(this)
                .setTitle("Playback Speed")
                .setItems(labels, (d, which) -> {
                    baseSpeed = speeds[which];
                    player.setPlaybackSpeed(baseSpeed);
                    showHint("Speed: " + labels[which]);
                }).show();
    }

    private void adjustBrightness(float delta) {
        WindowManager.LayoutParams lp = getWindow().getAttributes();
        float b = lp.screenBrightness < 0 ? 0.5f : lp.screenBrightness;
        b = Math.max(0.05f, Math.min(1.0f, b + delta));
        lp.screenBrightness = b;
        getWindow().setAttributes(lp);
        showHint("Brightness: " + (int) (b * 100) + "%");
    }

    private void adjustVolume(boolean up) {
        audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC,
                up ? AudioManager.ADJUST_RAISE : AudioManager.ADJUST_LOWER, 0);
        int cur = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC);
        int max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        showHint("Volume: " + (int) ((cur * 100f) / max) + "%");
    }

    private void showHint(String text) {
        tvHint.setText(text);
        tvHint.setVisibility(View.VISIBLE);
        handler.removeCallbacks(hideHint);
        handler.postDelayed(hideHint, 900);
    }

    private void saveProgress() {
        if (player != null && uriStr != null) {
            long pos = player.getCurrentPosition();
            long dur = player.getDuration();
            if (dur > 0 && pos >= dur - 3000) prefs.edit().remove("pos_" + uriStr).apply();
            else prefs.edit().putLong("pos_" + uriStr, pos).apply();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (!handedToBg) {
            saveProgress();
            if (player != null) player.pause();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (!handedToBg) saveProgress();
        if (player != null) { player.release(); player = null; }
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        if (ev.getPointerCount() >= 2 && scaleGestureDetector != null) {
            scaleGestureDetector.onTouchEvent(ev);
        }
        return super.dispatchTouchEvent(ev);
    }

}
