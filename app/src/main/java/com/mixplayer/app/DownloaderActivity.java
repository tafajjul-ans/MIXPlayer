package com.mixplayer.app;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.media.MediaScannerConnection;
import android.os.Bundle;
import android.os.Environment;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import com.yausername.ffmpeg.FFmpeg;
import com.yausername.youtubedl_android.YoutubeDL;
import com.yausername.youtubedl_android.YoutubeDLRequest;

import java.io.File;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class DownloaderActivity extends Activity {

    private LinearLayout cardEngineInit, cardInput, cardProgress;
    private TextView txtEngineBadge, txtInitTitle, txtStatusMsg, txtPercent, txtSpeed, txtEta;
    private TextView chip1080, chip720, chipAudio;
    private EditText edtUrl;
    private Button btnPaste, btnDownload;
    private ImageView btnDlBack;
    private ProgressBar progDownload;

    private String selectedQuality = "1080p";
    private final Pattern speedPattern = Pattern.compile("at\\s+([0-9.]+[A-Za-z/]+)");

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_downloader);

        btnDlBack = findViewById(R.id.btnDlBack);
        cardEngineInit = findViewById(R.id.cardEngineInit);
        cardInput = findViewById(R.id.cardInput);
        cardProgress = findViewById(R.id.cardProgress);
        txtEngineBadge = findViewById(R.id.txtEngineBadge);
        txtInitTitle = findViewById(R.id.txtInitTitle);
        txtStatusMsg = findViewById(R.id.txtStatusMsg);
        txtPercent = findViewById(R.id.txtPercent);
        txtSpeed = findViewById(R.id.txtSpeed);
        txtEta = findViewById(R.id.txtEta);
        edtUrl = findViewById(R.id.edtUrl);
        btnPaste = findViewById(R.id.btnPaste);
        btnDownload = findViewById(R.id.btnDownload);
        progDownload = findViewById(R.id.progDownload);

        chip1080 = findViewById(R.id.chip1080);
        chip720 = findViewById(R.id.chip720);
        chipAudio = findViewById(R.id.chipAudio);

        btnDlBack.setOnClickListener(v -> finish());
        setupChips();
        btnPaste.setOnClickListener(v -> pasteFromClipboard());
        btnDownload.setOnClickListener(v -> startDownload());

        initBundledEngine();
    }

    private void initBundledEngine() {
        new Thread(() -> {
            try {
                YoutubeDL.getInstance().init(getApplicationContext());
                FFmpeg.getInstance().init(getApplicationContext());
                runOnUiThread(() -> {
                    cardEngineInit.setVisibility(View.GONE);
                    cardInput.setAlpha(1.0f);
                    edtUrl.setEnabled(true);
                    btnPaste.setEnabled(true);
                    btnDownload.setEnabled(true);
                    txtEngineBadge.setText("Engine: Ready (Built-in)");
                    txtEngineBadge.setTextColor(Color.parseColor("#4ADE80"));
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    txtInitTitle.setText("Engine failed: " + e.getMessage());
                    txtEngineBadge.setText("Engine: Error");
                    txtEngineBadge.setTextColor(Color.parseColor("#FF5C5C"));
                });
            }
        }).start();
    }

    private void startDownload() {
        String url = edtUrl.getText().toString().trim();
        if (url.isEmpty()) {
            Toast.makeText(this, "Paste a link first", Toast.LENGTH_SHORT).show();
            return;
        }

        File outDir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "MIXPlayer");
        if (!outDir.exists()) outDir.mkdirs();

        btnDownload.setEnabled(false);
        cardProgress.setVisibility(View.VISIBLE);
        progDownload.setProgress(0);
        txtStatusMsg.setText("Connecting...");
        txtPercent.setText("0%");
        txtSpeed.setText("-- MB/s");
        txtEta.setText("ETA --");

        new Thread(() -> {
            try {
                YoutubeDLRequest request = new YoutubeDLRequest(url);
                request.addOption("-o", outDir.getAbsolutePath() + "/%(title).80s.%(ext)s");
                request.addOption("--no-playlist");

                if ("audio".equals(selectedQuality)) {
                    request.addOption("-f", "bestaudio/best");
                    request.addOption("-x");
                    request.addOption("--audio-format", "mp3");
                } else if ("720p".equals(selectedQuality)) {
                    request.addOption("-f", "bestvideo[height<=720][ext=mp4]+bestaudio[ext=m4a]/best[height<=720]/best");
                    request.addOption("--merge-output-format", "mp4");
                } else {
                    request.addOption("-f", "bestvideo[height<=1080][ext=mp4]+bestaudio[ext=m4a]/best[height<=1080]/best");
                    request.addOption("--merge-output-format", "mp4");
                }

                YoutubeDL.getInstance().execute(request, null, (progress, etaInSeconds, line) -> {
                    int pct = progress != null ? Math.max(0, Math.min(100, progress.intValue())) : 0;
                    String speed = parseSpeed(line);
                    String eta = formatEta(etaInSeconds);

                    runOnUiThread(() -> {
                        progDownload.setProgress(pct);
                        txtPercent.setText(pct + "%");
                        if (speed != null) txtSpeed.setText(speed);
                        txtEta.setText("ETA " + eta);
                        txtStatusMsg.setText(line != null && line.contains("Merger") ? "Merging video & audio..." : "Downloading...");
                    });
                    return null;
                });

                // Gallery aur MIXPlayer mein turant dikhane ke liye MediaStore scan
                File[] files = outDir.listFiles();
                if (files != null && files.length > 0) {
                    String[] paths = new String[files.length];
                    for (int i = 0; i < files.length; i++) paths[i] = files[i].getAbsolutePath();
                    MediaScannerConnection.scanFile(getApplicationContext(), paths, null, null);
                }

                runOnUiThread(() -> {
                    progDownload.setProgress(100);
                    txtPercent.setText("100%");
                    txtStatusMsg.setText("Saved! Visible in Gallery & MIXPlayer");
                    txtEta.setText("Done");
                    btnDownload.setEnabled(true);
                });

            } catch (Exception e) {
                runOnUiThread(() -> {
                    txtStatusMsg.setText("Error: " + e.getMessage());
                    btnDownload.setEnabled(true);
                });
            }
        }).start();
    }

    private void setupChips() {
        View.OnClickListener l = v -> {
            chip1080.setBackgroundResource(R.drawable.bg_dl_chip);
            chip720.setBackgroundResource(R.drawable.bg_dl_chip);
            chipAudio.setBackgroundResource(R.drawable.bg_dl_chip);
            chip1080.setTextColor(Color.parseColor("#A0A0B8"));
            chip720.setTextColor(Color.parseColor("#A0A0B8"));
            chipAudio.setTextColor(Color.parseColor("#A0A0B8"));

            TextView active = (TextView) v;
            active.setBackgroundResource(R.drawable.bg_dl_chip_active);
            active.setTextColor(Color.WHITE);

            if (v.getId() == R.id.chip1080) selectedQuality = "1080p";
            else if (v.getId() == R.id.chip720) selectedQuality = "720p";
            else selectedQuality = "audio";
        };
        chip1080.setOnClickListener(l);
        chip720.setOnClickListener(l);
        chipAudio.setOnClickListener(l);
    }

    private void pasteFromClipboard() {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null && cm.hasPrimaryClip() && cm.getPrimaryClip().getItemCount() > 0) {
            CharSequence txt = cm.getPrimaryClip().getItemAt(0).getText();
            if (txt != null) edtUrl.setText(txt.toString().trim());
        }
    }

    private String parseSpeed(String line) {
        if (line == null) return null;
        Matcher m = speedPattern.matcher(line);
        return m.find() ? m.group(1) : null;
    }

    private String formatEta(long sec) {
        if (sec <= 0) return "--";
        long m = sec / 60;
        long s = sec % 60;
        return m > 0 ? String.format("%dm %02ds", m, s) : s + "s";
    }
}
