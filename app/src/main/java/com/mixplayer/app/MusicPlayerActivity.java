package com.mixplayer.app;

import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.ImageButton;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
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
    private TextView tvTitle, tvCur, tvTot;
    private ImageButton btnPlayPause, btnRepeat;

    private static ArrayList<String> uris = new ArrayList<>();
    private static ArrayList<String> titles = new ArrayList<>();
    private static int currentIndex = 0;
    private static int playMode = MODE_LOOP_ALL;
    private static final Set<Integer> playedInShuffle = new HashSet<>();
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
                btnPlayPause.setImageResource(player.isPlaying() ? R.drawable.ic_pause : R.drawable.ic_play);
            }
            handler.postDelayed(this, 500);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_music_player);

        tvTitle = findViewById(R.id.tvMusicTitle);
        seekBar = findViewById(R.id.seekMusic);
        tvCur = findViewById(R.id.tvCurTime);
        tvTot = findViewById(R.id.tvTotTime);
        btnPlayPause = findViewById(R.id.btnMusicPlayPause);
        btnRepeat = findViewById(R.id.btnRepeat);

        player = BgPlayerService.getOrCreate(this);
        player.addListener(new Player.Listener() {
            @Override
            public void onPlaybackStateChanged(int state) {
                if (state == Player.STATE_ENDED) playNextAuto();
            }
        });

        ArrayList<String> inUris = getIntent().getStringArrayListExtra("uris");
        ArrayList<String> inTitles = getIntent().getStringArrayListExtra("titles");
        if (inUris != null && !inUris.isEmpty()) {
            uris = inUris;
            titles = (inTitles != null && inTitles.size() == inUris.size()) ? inTitles : inUris;
            currentIndex = getIntent().getIntExtra("index", 0);
            playAtIndex(currentIndex);
        } else {
            String singleUri = getIntent().getStringExtra("uri");
            String singleTitle = getIntent().getStringExtra("title");
            if (singleUri != null) {
                uris = new ArrayList<>();
                titles = new ArrayList<>();
                uris.add(singleUri);
                titles.add(singleTitle != null ? singleTitle : "Track");
                currentIndex = 0;
                playAtIndex(0);
            } else if (!titles.isEmpty()) {
                tvTitle.setText(titles.get(currentIndex));
            }
        }

        updateModeIcon();

        findViewById(R.id.btnMusicBack).setOnClickListener(v -> finish());
        findViewById(R.id.btnMusicPrev).setOnClickListener(v -> playPrev());
        findViewById(R.id.btnMusicNext).setOnClickListener(v -> playNextAuto());
        btnRepeat.setOnClickListener(v -> {
            playMode = (playMode + 1) % 3;
            if (playMode == MODE_SHUFFLE) {
                playedInShuffle.clear();
                playedInShuffle.add(currentIndex);
            }
            updateModeIcon();
        });

        findViewById(R.id.btnQueue).setOnClickListener(v -> showQueueDialog());

        btnPlayPause.setOnClickListener(v -> {
            if (player.isPlaying()) player.pause();
            else player.play();
            btnPlayPause.setImageResource(player.isPlaying() ? R.drawable.ic_pause : R.drawable.ic_play);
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

    private void updateModeIcon() {
        if (playMode == MODE_LOOP_ALL) {
            btnRepeat.setImageResource(R.drawable.ic_repeat);
            Toast.makeText(this, "Loop All (Folder)", Toast.LENGTH_SHORT).show();
        } else if (playMode == MODE_LOOP_ONE) {
            btnRepeat.setImageResource(R.drawable.ic_repeat_one);
            Toast.makeText(this, "Loop One Song", Toast.LENGTH_SHORT).show();
        } else {
            btnRepeat.setImageResource(R.drawable.ic_shuffle);
            Toast.makeText(this, "Shuffle (Unplayed Random)", Toast.LENGTH_SHORT).show();
        }
    }

    private void showQueueDialog() {
        if (titles.isEmpty()) return;
        android.widget.ListView lv = new android.widget.ListView(this);
        lv.setBackgroundColor(0xFF121216);
        lv.setDivider(new android.graphics.drawable.ColorDrawable(0xFF24242E));
        lv.setDividerHeight(1);

        android.widget.BaseAdapter qAdapter = new android.widget.BaseAdapter() {
            @Override public int getCount() { return titles.size(); }
            @Override public Object getItem(int i) { return titles.get(i); }
            @Override public long getItemId(int i) { return i; }
            @Override
            public android.view.View getView(int i, android.view.View v, android.view.ViewGroup parent) {
                if (v == null) v = getLayoutInflater().inflate(R.layout.item_queue, parent, false);
                TextView idx = v.findViewById(R.id.tvQueueIndex);
                TextView t = v.findViewById(R.id.tvQueueTitle);
                android.view.View playing = v.findViewById(R.id.ivQueuePlaying);
                boolean active = (i == currentIndex);
                idx.setText(String.valueOf(i + 1));
                idx.setTextColor(active ? 0xFFB388FF : 0xFF9E9EA7);
                t.setText(titles.get(i));
                t.setTextColor(active ? 0xFFB388FF : 0xFFFFFFFF);
                t.setTypeface(null, active ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
                playing.setVisibility(active ? android.view.View.VISIBLE : android.view.View.GONE);
                v.setBackgroundColor(active ? 0xFF1E1A2E : 0xFF121216);
                return v;
            }
        };
        lv.setAdapter(qAdapter);
        lv.setSelection(Math.max(0, currentIndex - 2));

        android.widget.LinearLayout container = new android.widget.LinearLayout(this);
        container.setOrientation(android.widget.LinearLayout.VERTICAL);
        container.setBackgroundColor(0xFF121216);

        android.widget.LinearLayout header = new android.widget.LinearLayout(this);
        header.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        header.setGravity(android.view.Gravity.CENTER_VERTICAL);
        header.setPadding(40, 28, 20, 24);

        TextView hTitle = new TextView(this);
        hTitle.setText("Up Next · " + titles.size() + " tracks");
        hTitle.setTextColor(0xFFFFFFFF);
        hTitle.setTextSize(16f);
        hTitle.setTypeface(null, android.graphics.Typeface.BOLD);
        header.addView(hTitle, new android.widget.LinearLayout.LayoutParams(0, android.view.ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        android.widget.ImageButton btnCloseQ = new android.widget.ImageButton(this);
        btnCloseQ.setImageResource(R.drawable.ic_close);
        btnCloseQ.setBackgroundColor(0x00000000);
        btnCloseQ.setPadding(16, 16, 16, 16);
        header.addView(btnCloseQ);

        container.addView(header);
        android.view.View div = new android.view.View(this);
        div.setBackgroundColor(0xFF24242E);
        container.addView(div, new android.widget.LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, 2));
        container.addView(lv);

        AlertDialog dlg = new AlertDialog.Builder(this).setView(container).create();
        btnCloseQ.setOnClickListener(x -> dlg.dismiss());
        lv.setOnItemClickListener((p, v, pos, id) -> {
            playAtIndex(pos);
            dlg.dismiss();
        });
        dlg.show();
    }

    private void playAtIndex(int idx) {
        if (uris.isEmpty()) return;
        currentIndex = ((idx % uris.size()) + uris.size()) % uris.size();
        playedInShuffle.add(currentIndex);
        String t = titles.get(currentIndex);
        tvTitle.setText(t);
        BgPlayerService.currentTitle = t;
        player.setMediaItem(MediaItem.fromUri(Uri.parse(uris.get(currentIndex))));
        player.prepare();
        player.play();

        Intent svc = new Intent(this, BgPlayerService.class);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(svc);
        else startService(svc);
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
            playAtIndex(unplayed.isEmpty() ? 0 : unplayed.get(random.nextInt(unplayed.size())));
        } else {
            playAtIndex(currentIndex + 1);
        }
    }

    private void playPrev() {
        if (player.getCurrentPosition() > 3000) player.seekTo(0);
        else playAtIndex(currentIndex - 1);
    }

    private String fmt(long ms) {
        long s = ms / 1000;
        return String.format(Locale.getDefault(), "%02d:%02d", s / 60, s % 60);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        // Do NOT release sharedPlayer here so music keeps playing in background!
        handler.removeCallbacks(updater);
    }

    public static void showQueueDialogFrom(android.app.Activity act) {
        if (titles.isEmpty()) {
            Toast.makeText(act, "Queue khali hai", Toast.LENGTH_SHORT).show();
            return;
        }
        android.widget.ListView lv = new android.widget.ListView(act);
        lv.setBackgroundColor(0xFF121216);
        lv.setDivider(new android.graphics.drawable.ColorDrawable(0xFF24242E));
        lv.setDividerHeight(1);

        android.widget.BaseAdapter qAdapter = new android.widget.BaseAdapter() {
            @Override public int getCount() { return titles.size(); }
            @Override public Object getItem(int i) { return titles.get(i); }
            @Override public long getItemId(int i) { return i; }
            @Override
            public android.view.View getView(int i, android.view.View v, android.view.ViewGroup parent) {
                if (v == null) v = act.getLayoutInflater().inflate(R.layout.item_queue, parent, false);
                TextView idx = v.findViewById(R.id.tvQueueIndex);
                TextView t = v.findViewById(R.id.tvQueueTitle);
                android.view.View playing = v.findViewById(R.id.ivQueuePlaying);
                boolean active = (i == currentIndex);
                idx.setText(String.valueOf(i + 1));
                idx.setTextColor(active ? 0xFFB388FF : 0xFF9E9EA7);
                t.setText(titles.get(i));
                t.setTextColor(active ? 0xFFB388FF : 0xFFFFFFFF);
                t.setTypeface(null, active ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
                playing.setVisibility(active ? android.view.View.VISIBLE : android.view.View.GONE);
                v.setBackgroundColor(active ? 0xFF1E1A2E : 0xFF121216);
                return v;
            }
        };
        lv.setAdapter(qAdapter);
        lv.setSelection(Math.max(0, currentIndex - 2));

        android.widget.LinearLayout container = new android.widget.LinearLayout(act);
        container.setOrientation(android.widget.LinearLayout.VERTICAL);
        container.setBackgroundColor(0xFF121216);

        android.widget.LinearLayout header = new android.widget.LinearLayout(act);
        header.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        header.setGravity(android.view.Gravity.CENTER_VERTICAL);
        header.setPadding(40, 28, 20, 24);

        TextView hTitle = new TextView(act);
        hTitle.setText("Up Next · " + titles.size() + " tracks");
        hTitle.setTextColor(0xFFFFFFFF);
        hTitle.setTextSize(16f);
        hTitle.setTypeface(null, android.graphics.Typeface.BOLD);
        header.addView(hTitle, new android.widget.LinearLayout.LayoutParams(0, android.view.ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        android.widget.ImageButton btnCloseQ = new android.widget.ImageButton(act);
        btnCloseQ.setImageResource(R.drawable.ic_close);
        btnCloseQ.setBackgroundColor(0x00000000);
        btnCloseQ.setPadding(16, 16, 16, 16);
        header.addView(btnCloseQ);

        container.addView(header);
        android.view.View div = new android.view.View(act);
        div.setBackgroundColor(0xFF24242E);
        container.addView(div, new android.widget.LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, 2));
        container.addView(lv);

        AlertDialog dlg = new AlertDialog.Builder(act).setView(container).create();
        btnCloseQ.setOnClickListener(x -> dlg.dismiss());
        lv.setOnItemClickListener((p, v, pos, id) -> {
            currentIndex = pos;
            playedInShuffle.add(currentIndex);
            String t = titles.get(currentIndex);
            BgPlayerService.currentTitle = t;
            ExoPlayer pl = BgPlayerService.getOrCreate(act);
            pl.setMediaItem(MediaItem.fromUri(Uri.parse(uris.get(currentIndex))));
            pl.prepare();
            pl.play();
            Intent svc = new Intent(act, BgPlayerService.class);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) act.startForegroundService(svc);
            else act.startService(svc);
            dlg.dismiss();
        });
        dlg.show();
    }

}
