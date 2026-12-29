package com.mixplayer.app;

import android.app.Activity;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.media.MediaScannerConnection;
import android.os.Bundle;
import android.os.Environment;
import android.view.Gravity;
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
import com.yausername.youtubedl_android.YoutubeDLResponse;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class DownloaderActivity extends Activity {

    private LinearLayout cardEngineInit, cardInput, cardProgress, qualityContainer;
    private TextView txtEngineBadge, txtInitTitle, txtVideoTitle, txtStatusMsg, txtPercent, txtSpeed, txtEta;
    private EditText edtUrl;
    private Button btnPaste, btnCheck, btnDownload;
    private ImageView btnDlBack;
    private ProgressBar progDownload;

    private String selectedQuality = "720p";
    private final List<TextView> chipViews = new ArrayList<>();
    private final Pattern speedPattern = Pattern.compile("at\\s+([0-9.]+[A-Za-z/]+)");

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_downloader);

        btnDlBack = findViewById(R.id.btnDlBack);
        cardEngineInit = findViewById(R.id.cardEngineInit);
        cardInput = findViewById(R.id.cardInput);
        cardProgress = findViewById(R.id.cardProgress);
        qualityContainer = findViewById(R.id.qualityContainer);
        txtEngineBadge = findViewById(R.id.txtEngineBadge);
        txtInitTitle = findViewById(R.id.txtInitTitle);
        txtVideoTitle = findViewById(R.id.txtVideoTitle);
        txtStatusMsg = findViewById(R.id.txtStatusMsg);
        txtPercent = findViewById(R.id.txtPercent);
        txtSpeed = findViewById(R.id.txtSpeed);
        txtEta = findViewById(R.id.txtEta);
        edtUrl = findViewById(R.id.edtUrl);
        btnPaste = findViewById(R.id.btnPaste);
        btnCheck = findViewById(R.id.btnCheck);
        btnDownload = findViewById(R.id.btnDownload);
        progDownload = findViewById(R.id.progDownload);

        btnDlBack.setOnClickListener(v -> finish());
        btnPaste.setOnClickListener(v -> pasteFromClipboard());
        btnCheck.setOnClickListener(v -> fetchAvailableQualities());
        btnDownload.setOnClickListener(v -> startDownload());

        renderQualityChips(new String[]{"720p", "480p", "360p", "MP3"});
        initBundledEngine();
    }

    private void initBundledEngine() {
        new Thread(() -> {
            try {
                YoutubeDL.getInstance().init(getApplicationContext());
                FFmpeg.getInstance().init(getApplicationContext());

                runOnUiThread(() -> txtInitTitle.setText("Updating yt-dlp for YouTube..."));
                try {
                    YoutubeDL.getInstance().updateYoutubeDL(getApplicationContext(), YoutubeDL.UpdateChannel._NIGHTLY);
                } catch (Exception ignored) {
                }

                runOnUiThread(() -> {
                    cardEngineInit.setVisibility(View.GONE);
                    cardInput.setAlpha(1.0f);
                    edtUrl.setEnabled(true);
                    btnPaste.setEnabled(true);
                    btnCheck.setEnabled(true);
                    btnDownload.setEnabled(true);
                    txtEngineBadge.setText("Engine: Ready & Updated");
                    txtEngineBadge.setTextColor(Color.parseColor("#A78BFA"));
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

    private void fetchAvailableQualities() {
        String url = edtUrl.getText().toString().trim();
        if (url.isEmpty()) {
            Toast.makeText(this, "Paste a link first", Toast.LENGTH_SHORT).show();
            return;
        }

        btnCheck.setEnabled(false);
        btnCheck.setText("CHECKING...");
        txtVideoTitle.setVisibility(View.VISIBLE);
        txtVideoTitle.setText("Fetching available qualities...");

        new Thread(() -> {
            try {
                YoutubeDLRequest req = new YoutubeDLRequest(url);
                req.addOption("--dump-single-json");
                req.addOption("--no-playlist");
                req.addOption("--no-check-certificates");
                req.addOption("--extractor-args", "youtube:player_client=android_vr,web");

                YoutubeDLResponse res = YoutubeDL.getInstance().execute(req, null, null);
                JSONObject info = new JSONObject(res.getOut());
                String title = info.optString("title", "Video");
                JSONArray formats = info.optJSONArray("formats");

                Set<Integer> heights = new LinkedHashSet<>();
                if (formats != null) {
                    for (int i = 0; i < formats.length(); i++) {
                        JSONObject f = formats.optJSONObject(i);
                        if (f != null) {
                            String vcodec = f.optString("vcodec", "none");
                            int h = f.optInt("height", 0);
                            if (!"none".equals(vcodec) && h >= 144 && h <= 2160) {
                                heights.add(h);
                            }
                        }
                    }
                }

                List<Integer> sorted = new ArrayList<>(heights);
                Collections.sort(sorted, Collections.reverseOrder());

                List<String> labels = new ArrayList<>();
                for (int h : sorted) {
                    String q = h + "p";
                    if (!labels.contains(q) && (h == 2160 || h == 1440 || h == 1080 || h == 720 || h == 480 || h == 360 || h == 240 || h == 144)) {
                        labels.add(q);
                    }
                }
                if (labels.isEmpty()) {
                    labels.add("720p");
                    labels.add("480p");
                    labels.add("360p");
                }
                labels.add("MP3");

                String[] arr = labels.toArray(new String[0]);
                runOnUiThread(() -> {
                    txtVideoTitle.setText(title);
                    renderQualityChips(arr);
                    btnCheck.setEnabled(true);
                    btnCheck.setText("CHECK AVAILABLE QUALITIES");
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    txtVideoTitle.setText("Could not fetch list, you can still download.");
                    btnCheck.setEnabled(true);
                    btnCheck.setText("CHECK AVAILABLE QUALITIES");
                });
            }
        }).start();
    }

    private void renderQualityChips(String[] qualities) {
        qualityContainer.removeAllViews();
        chipViews.clear();
        if (qualities.length == 0) return;

        selectedQuality = qualities[0];
        float density = getResources().getDisplayMetrics().density;
        int padH = (int) (18 * density);
        int heightPx = (int) (36 * density);
        int marginEnd = (int) (8 * density);

        for (int i = 0; i < qualities.length; i++) {
            final String q = qualities[i];
            TextView chip = new TextView(this);
            chip.setText(q);
            chip.setTextSize(12);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(padH, 0, padH, 0);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, heightPx);
            lp.setMargins(0, 0, marginEnd, 0);
            chip.setLayoutParams(lp);

            if (i == 0) {
                chip.setBackgroundResource(R.drawable.bg_dl_chip_active);
                chip.setTextColor(Color.WHITE);
            } else {
                chip.setBackgroundResource(R.drawable.bg_dl_chip);
                chip.setTextColor(Color.parseColor("#A79CC2"));
            }

            chip.setOnClickListener(v -> {
                selectedQuality = q;
                for (TextView c : chipViews) {
                    c.setBackgroundResource(R.drawable.bg_dl_chip);
                    c.setTextColor(Color.parseColor("#A79CC2"));
                }
                chip.setBackgroundResource(R.drawable.bg_dl_chip_active);
                chip.setTextColor(Color.WHITE);
            });

            chipViews.add(chip);
            qualityContainer.addView(chip);
        }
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
                request.addOption("--no-check-certificates");
                request.addOption("--extractor-args", "youtube:player_client=android_vr,web");

                if ("MP3".equals(selectedQuality)) {
                    request.addOption("-f", "bestaudio/best");
                    request.addOption("-x");
                    request.addOption("--audio-format", "mp3");
                } else {
                    String h = selectedQuality.replace("p", "");
                    request.addOption("-f", "bestvideo[height<=" + h + "]+bestaudio/best[height<=" + h + "]/best");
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
                        txtStatusMsg.setText(line != null && line.contains("Merger") ? "Merging video & audio..." : "Downloading (" + selectedQuality + ")...");
                    });
                    return null;
                });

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
