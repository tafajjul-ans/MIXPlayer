package com.mixplayer.app;

import android.content.Context;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import androidx.media3.common.MediaItem;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.PlayerView;

public class PlayerActivity extends AppCompatActivity {
    private ExoPlayer player;
    private TextView tvHint;
    private AudioManager audioManager;
    private float startY;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable hideHint = () -> tvHint.setVisibility(View.GONE);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setContentView(R.layout.activity_player);

        PlayerView playerView = findViewById(R.id.playerView);
        tvHint = findViewById(R.id.tvGestureHint);
        audioManager = (AudioManager) getSystemService(Context.AUDIO_SERVICE);

        String uriStr = getIntent().getStringExtra("uri");
        player = new ExoPlayer.Builder(this).build();
        playerView.setPlayer(player);

        if (uriStr != null) {
            MediaItem item = MediaItem.fromUri(Uri.parse(uriStr));
            player.setMediaItem(item);
            player.prepare();
            player.play();
        }

        playerView.setOnTouchListener((v, event) -> {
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
        handler.postDelayed(hideHint, 900);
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
