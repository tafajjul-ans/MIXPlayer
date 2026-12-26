package com.mixplayer.app;

import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.ImageButton;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.media3.common.MediaItem;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;

public class MusicPlayerActivity extends AppCompatActivity {
    private static final int MODE_LOOP_ALL = 0;
    private static final int MODE_LOOP_ONE = 1;
    private static final int MODE_SHUFFLE = 2;

    private ExoPlayer player;
    private SeekBar seekBar;
    private TextView tvTitle, tvCur, tvTot, tvPlayMode;
    private ImageButton btnPlayPause;

    private ArrayList<String> uris = new ArrayList<>();
    private ArrayList<String> titles = new ArrayList<>();
    private int currentIndex = 0;
    private int playMode = MODE_LOOP_ALL;
    private final Set<Integer> playedInShuffle = new HashSet<>();
    private final Random random = new Random();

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

        tvTitle = findViewById(R.id.tvMusicTitle);
        tvPlayMode = findViewById(R.id.tvPlayMode);
        seekBar = findViewById(R.id.seekMusic);
        tvCur = findViewById(R.id.tvCurTime);
        tvTot = findViewById(R.id.tvTotTime);
        btnPlayPause = findViewById(R.id.btnMusicPlayPause);

        ArrayList<String> inUris = getIntent().getStringArrayListExtra("uris");
        ArrayList<String> inTitles = getIntent().getStringArrayListExtra("titles");
        if (inUris != null && !inUris.isEmpty()) {
            uris = inUris;
            titles = (inTitles != null && inTitles.size() == inUris.size()) ? inTitles : inUris;
            currentIndex = getIntent().getIntExtra("index", 0);
        } else {
            String singleUri = getIntent().getStringExtra("uri");
            String singleTitle = getIntent().getStringExtra("title");
            if (singleUri != null) {
                uris.add(singleUri);
                titles.add(singleTitle != null ? singleTitle : "Track");
            }
        }

        player = new ExoPlayer.Builder(this).build();
        player.addListener(new Player.Listener() {
            @Override
            public void onPlaybackStateChanged(int state) {
                if (state == Player.STATE_ENDED) playNextAuto();
            }
        });

        findViewById(R.id.btnMusicBack).setOnClickListener(v -> finish());
        findViewById(R.id.btnMusicPrev).setOnClickListener(v -> playPrev());
        findViewById(R.id.btnMusicNext).setOnClickListener(v -> playNextAuto());
        findViewById(R.id.btnRepeat).setOnClickListener(v -> cyclePlayMode());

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

        playAtIndex(currentIndex);
        handler.post(updater);
    }

    private void cyclePlayMode() {
        playMode = (playMode + 1) % 3;
        if (playMode == MODE_LOOP_ALL) {
            tvPlayMode.setText("LOOP ALL");
            Toast.makeText(this, "Mode: Loop All (Folder)", Toast.LENGTH_SHORT).show();
        } else if (playMode == MODE_LOOP_ONE) {
            tvPlayMode.setText("LOOP ONE");
            Toast.makeText(this, "Mode: Loop One Song", Toast.LENGTH_SHORT).show();
        } else {
            playedInShuffle.clear();
            playedInShuffle.add(currentIndex);
            tvPlayMode.setText("SHUFFLE");
            Toast.makeText(this, "Mode: Random (Unplayed)", Toast.LENGTH_SHORT).show();
        }
    }

    private void playAtIndex(int idx) {
        if (uris.isEmpty()) return;
        currentIndex = ((idx % uris.size()) + uris.size()) % uris.size();
        playedInShuffle.add(currentIndex);
        tvTitle.setText(titles.get(currentIndex));
        player.setMediaItem(MediaItem.fromUri(Uri.parse(uris.get(currentIndex))));
        player.prepare();
        player.play();
        btnPlayPause.setImageResource(R.drawable.ic_pause);
    }

    private void playNextAuto() {
        if (uris.isEmpty()) return;
        if (playMode == MODE_LOOP_ONE) {
            playAtIndex(currentIndex);
        } else if (playMode == MODE_SHUFFLE) {
            if (playedInShuffle.size() >= uris.size()) playedInShuffle.clear();
            List<Integer> unplayed = new ArrayList<>();
            for (int i = 0; i < uris.size(); i++) {
                if (!playedInShuffle.contains(i)) unplayed.add(i);
            }
            int nextIdx = unplayed.isEmpty() ? 0 : unplayed.get(random.nextInt(unplayed.size()));
            playAtIndex(nextIdx);
        } else {
            playAtIndex(currentIndex + 1);
        }
    }

    private void playPrev() {
        if (player.getCurrentPosition() > 3000) {
            player.seekTo(0);
        } else {
            playAtIndex(currentIndex - 1);
        }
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
