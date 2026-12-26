package com.mixplayer.app;

import android.content.Context;
import android.content.pm.ActivityInfo;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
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
    private LinearLayout topBar, sideControls;
    private ImageButton btnUnlock;
    private TextView tvHint;
    private AudioManager audioManager;
    private GestureDetector gestureDetector;

    private boolean isLocked = false;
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

        playerView = findViewById(R.id.playerView);
        topBar = findViewById(R.id.topBar);
        sideControls = findViewById(R.id.sideControls);
        btnUnlock = findViewById(R.id.btnUnlock);
        tvHint = findViewById(R.id.tvGestureHint);
        TextView tvTitle = findViewById(R.id.tvPlayerTitle);

        audioManager = (AudioManager) getSystemService(Context.AUDIO_SERVICE);

        String uriStr = getIntent().getStringExtra("uri");
        String title = getIntent().getStringExtra("title");
        if (title != null) tvTitle.setText(title);

        player = new ExoPlayer.Builder(this).build();
        playerView.setPlayer(player);

        if (uriStr != null) {
            player.setMediaItem(MediaItem.fromUri(Uri.parse(uriStr)));
            player.prepare();
            player.play();
        }

        findViewById(R.id.btnPlayerBack).setOnClickListener(v -> finish());
        findViewById(R.id.btnAudioTrack).setOnClickListener(v -> showTrackDialog(C.TRACK_TYPE_AUDIO, "Audio Track"));
        findViewById(R.id.btnSubtitle).setOnClickListener(v -> showTrackDialog(C.TRACK_TYPE_TEXT, "Subtitles"));
        findViewById(R.id.btnAudioDelay).setOnClickListener(v -> showAudioDelayDialog());
        findViewById(R.id.btnSpeed).setOnClickListener(v -> showSpeedDialog());

        findViewById(R.id.btnLock).setOnClickListener(v -> setLocked(true));
        btnUnlock.setOnClickListener(v -> setLocked(false));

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
            public boolean onDoubleTap(MotionEvent e) {
                if (isLocked) return true;
                long pos = player.getCurrentPosition();
                if (e.getX() < playerView.getWidth() / 2f) {
                    player.seekTo(Math.max(0, pos - 10000));
                    showHint("<< -10s");
                } else {
                    player.seekTo(Math.min(player.getDuration(), pos + 10000));
                    showHint("+10s >>");
                }
                return true;
            }
        });

        playerView.setOnTouchListener((v, event) -> {
            if (isLocked) return true;
            gestureDetector.onTouchEvent(event);
            switch (event.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    startY = event.getY();
                    return false;
                case MotionEvent.ACTION_MOVE:
                    float dy = startY - event.getY();
                    if (Math.abs(dy) > 35) {
                        startY = event.getY();
                        if (event.getX() < v.getWidth() / 2f) {
                            adjustBrightness(dy > 0 ? 0.05f : -0.05f);
                        } else {
                            adjustVolume(dy > 0);
                        }
                        return true;
                    }
                    break;
            }
            return false;
        });

        playerView.setControllerVisibilityListener((PlayerView.ControllerVisibilityListener) visibility -> {
            if (!isLocked) {
                topBar.setVisibility(visibility);
                sideControls.setVisibility(visibility);
            }
        });
    }

    private void setLocked(boolean lock) {
        isLocked = lock;
        playerView.setUseController(!lock);
        topBar.setVisibility(lock ? View.GONE : View.VISIBLE);
        sideControls.setVisibility(lock ? View.GONE : View.VISIBLE);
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
                        player.setTrackSelectionParameters(
                                player.getTrackSelectionParameters()
                                        .buildUpon()
                                        .setTrackTypeDisabled(trackType, true)
                                        .build());
                        showHint(title + ": OFF");
                    } else {
                        Tracks.Group g = groups.get(which);
                        int idx = indices.get(which);
                        player.setTrackSelectionParameters(
                                player.getTrackSelectionParameters()
                                        .buildUpon()
                                        .setTrackTypeDisabled(trackType, false)
                                        .setOverrideForType(new TrackSelectionOverride(g.getMediaTrackGroup(), idx))
                                        .build());
                        showHint(title + ": " + labels.get(which));
                    }
                })
                .show();
    }

    private void showAudioDelayDialog() {
        String[] opts = {"-500 ms", "-100 ms", "Reset (0 ms)", "+100 ms", "+500 ms"};
        long[] vals = {-500, -100, 0, 100, 500};
        new AlertDialog.Builder(this)
                .setTitle("Audio Delay (Current: " + audioDelayMs + " ms)")
                .setItems(opts, (d, which) -> {
                    audioDelayMs = (which == 2) ? 0 : audioDelayMs + vals[which];
                    showHint("Audio Delay: " + audioDelayMs + " ms");
                })
                .show();
    }

    private void showSpeedDialog() {
        String[] labels = {"0.5x", "0.75x", "1.0x (Normal)", "1.25x", "1.5x", "2.0x"};
        float[] speeds = {0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f};
        new AlertDialog.Builder(this)
                .setTitle("Playback Speed")
                .setItems(labels, (d, which) -> {
                    player.setPlaybackSpeed(speeds[which]);
                    showHint("Speed: " + labels[which]);
                })
                .show();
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
        int dir = up ? AudioManager.ADJUST_RAISE : AudioManager.ADJUST_LOWER;
        audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, dir, 0);
        int cur = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC);
        int max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        showHint("Volume: " + (int) ((cur * 100f) / max) + "%");
    }

    private void showHint(String text) {
        tvHint.setText(text);
        tvHint.setVisibility(View.VISIBLE);
        handler.removeCallbacks(hideHint);
        handler.postDelayed(hideHint, 1000);
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (player != null) player.pause();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (player != null) {
            player.release();
            player = null;
        }
    }
}
