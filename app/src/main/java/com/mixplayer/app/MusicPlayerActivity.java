package com.mixplayer.app;

import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.ImageButton;
import android.widget.SeekBar;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import androidx.media3.common.MediaItem;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;
import java.util.Locale;

public class MusicPlayerActivity extends AppCompatActivity {
    private ExoPlayer player;
    private SeekBar seekBar;
    private TextView tvCur, tvTot;
    private ImageButton btnPlayPause;
    private boolean repeatOne = false;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable updater = new Runnable() {
        @Override
        public void run() {
            if (player != null) {
                long cur = player.getCurrentPosition();
                long tot = Math.max(1, player.getDuration());
                seekBar.setMax((int) tot);
                seekBar.setProgress((int) cur);
                tvCur.setText(fmt(cur));
                tvTot.setText(fmt(tot));
            }
            handler.postDelayed(this, 500);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_music_player);

        TextView tvTitle = findViewById(R.id.tvMusicTitle);
        seekBar = findViewById(R.id.seekMusic);
        tvCur = findViewById(R.id.tvCurTime);
        tvTot = findViewById(R.id.tvTotTime);
        btnPlayPause = findViewById(R.id.btnMusicPlayPause);

        String uriStr = getIntent().getStringExtra("uri");
        String title = getIntent().getStringExtra("title");
        if (title != null) tvTitle.setText(title);

        player = new ExoPlayer.Builder(this).build();
        if (uriStr != null) {
            player.setMediaItem(MediaItem.fromUri(Uri.parse(uriStr)));
            player.prepare();
            player.play();
        }

        findViewById(R.id.btnMusicBack).setOnClickListener(v -> finish());
        findViewById(R.id.btnMusicPrev).setOnClickListener(v -> player.seekTo(Math.max(0, player.getCurrentPosition() - 10000)));
        findViewById(R.id.btnMusicNext).setOnClickListener(v -> player.seekTo(Math.min(player.getDuration(), player.getCurrentPosition() + 10000)));
        findViewById(R.id.btnRepeat).setOnClickListener(v -> {
            repeatOne = !repeatOne;
            player.setRepeatMode(repeatOne ? Player.REPEAT_MODE_ONE : Player.REPEAT_MODE_OFF);
        });

        btnPlayPause.setOnClickListener(v -> {
            if (player.isPlaying()) {
                player.pause();
                btnPlayPause.setImageResource(R.drawable.ic_play);
            } else {
                player.play();
                btnPlayPause.setImageResource(R.drawable.ic_pause);
            }
        });

        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int p, boolean fromUser) {
                if (fromUser && player != null) player.seekTo(p);
            }
            @Override public void onStartTrackingTouch(SeekBar sb) {}
            @Override public void onStopTrackingTouch(SeekBar sb) {}
        });

        handler.post(updater);
    }

    private String fmt(long ms) {
        long s = ms / 1000;
        return String.format(Locale.getDefault(), "%02d:%02d", s / 60, s % 60);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        handler.removeCallbacks(updater);
        if (player != null) { player.release(); player = null; }
    }
}
