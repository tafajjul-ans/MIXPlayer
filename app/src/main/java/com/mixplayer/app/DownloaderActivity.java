package com.mixplayer.app;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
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

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class DownloaderActivity extends Activity {

    private static final String TERMUX_SERVER_URL = "http://127.0.0.1:5000";

    private LinearLayout cardEngineInit, cardTermuxHelper, cardInput, cardProgress, qualityContainer;
    private TextView txtEngineBadge, txtTermuxStatus, txtInitTitle, txtVideoTitle, txtStatusMsg, txtPercent, txtSpeed, txtEta, btnToggleTermux;
    private EditText edtUrl;
    private Button btnTermuxAction, btnCopySetup, btnPaste, btnCheck, btnDownload;
    private ImageView btnDlBack;
    private ProgressBar progDownload;

    private boolean useTermuxMode = false;
    private boolean builtInReady = false;
    private String selectedQuality = "720p";
    private final List<TextView> chipViews = new ArrayList<>();
    private final Pattern speedPattern = Pattern.compile("at\\s+([0-9.]+[A-Za-z/]+)");
    private final Pattern sizePattern = Pattern.compile("of\\s+~?([0-9.]+)([A-Za-z]+)");

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_downloader);

        btnDlBack = findViewById(R.id.btnDlBack);
        btnToggleTermux = findViewById(R.id.btnToggleTermux);
        cardEngineInit = findViewById(R.id.cardEngineInit);
        cardTermuxHelper = findViewById(R.id.cardTermuxHelper);
        txtTermuxStatus = findViewById(R.id.txtTermuxStatus);
        btnTermuxAction = findViewById(R.id.btnTermuxAction);
        btnCopySetup = findViewById(R.id.btnCopySetup);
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
        btnToggleTermux.setOnClickListener(v -> toggleMode());
        btnTermuxAction.setOnClickListener(v -> handleTermuxAction());
        btnCopySetup.setOnClickListener(v -> copyText("termux-setup-storage && pkg update -y && pkg install python ffmpeg -y && pip install flask yt-dlp", "Full setup command copied!"));
        btnPaste.setOnClickListener(v -> pasteFromClipboard());
        btnCheck.setOnClickListener(v -> fetchAvailableQualities());
        btnDownload.setOnClickListener(v -> startDownload());

        renderQualityChips(new String[]{"1080p", "720p", "480p", "360p", "MP3"});
        initBundledEngine();
    }

    private void toggleMode() {
        useTermuxMode = !useTermuxMode;
        if (useTermuxMode) {
            btnToggleTermux.setText("TERMUX: ON");
            btnToggleTermux.setBackgroundResource(R.drawable.bg_dl_chip_active);
            btnToggleTermux.setTextColor(Color.WHITE);
            cardEngineInit.setVisibility(View.GONE);
            enableInputs(true);
            txtEngineBadge.setText("Mode: Local Termux (127.0.0.1:5000)");
            txtEngineBadge.setTextColor(Color.parseColor("#4ADE80"));
            updateTermuxHelperUI();
            Toast.makeText(this, "Local Termux mode ON", Toast.LENGTH_SHORT).show();
        } else {
            cardTermuxHelper.setVisibility(View.GONE);
            btnToggleTermux.setText("TERMUX: OFF");
            btnToggleTermux.setBackgroundResource(R.drawable.bg_dl_chip);
            btnToggleTermux.setTextColor(Color.parseColor("#A79CC2"));
            if (builtInReady) {
                txtEngineBadge.setText("Engine: Ready & Updated");
                txtEngineBadge.setTextColor(Color.parseColor("#A78BFA"));
                enableInputs(true);
            } else {
                cardEngineInit.setVisibility(View.VISIBLE);
                txtEngineBadge.setText("Engine: Preparing...");
                txtEngineBadge.setTextColor(Color.parseColor("#FBBF24"));
                enableInputs(false);
            }
        }
    }

    private void enableInputs(boolean enable) {
        cardInput.setAlpha(enable ? 1.0f : 0.45f);
        edtUrl.setEnabled(enable);
        btnPaste.setEnabled(enable);
        btnCheck.setEnabled(enable);
        btnDownload.setEnabled(enable);
    }

    private void initBundledEngine() {
        new Thread(() -> {
            try {
                YoutubeDL.getInstance().init(getApplicationContext());
                FFmpeg.getInstance().init(getApplicationContext());

                runOnUiThread(() -> {
                    if (!useTermuxMode) txtInitTitle.setText("Updating yt-dlp for YouTube...");
                });
                try {
                    YoutubeDL.getInstance().updateYoutubeDL(getApplicationContext(), YoutubeDL.UpdateChannel._NIGHTLY);
                } catch (Exception ignored) {
                }

                builtInReady = true;
                runOnUiThread(() -> {
                    if (!useTermuxMode) {
                        cardEngineInit.setVisibility(View.GONE);
                        enableInputs(true);
                        txtEngineBadge.setText("Engine: Ready & Updated");
                        txtEngineBadge.setTextColor(Color.parseColor("#A78BFA"));
                    }
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    if (!useTermuxMode) {
                        txtInitTitle.setText("Engine failed: " + e.getMessage());
                        txtEngineBadge.setText("Engine: Error (Switch to TERMUX ON)");
                        txtEngineBadge.setTextColor(Color.parseColor("#FF5C5C"));
                    }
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

        if (useTermuxMode) {
            fetchViaTermux(url);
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
                req.addOption("--extractor-args", "youtube:player_client=tv");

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
                    txtVideoTitle.setText("Could not fetch list. Try TERMUX: ON.");
                    btnCheck.setEnabled(true);
                    btnCheck.setText("CHECK AVAILABLE QUALITIES");
                });
            }
        }).start();
    }

    private void fetchViaTermux(String videoUrl) {
        btnCheck.setEnabled(false);
        btnCheck.setText("CHECKING TERMUX...");
        txtVideoTitle.setVisibility(View.VISIBLE);
        txtVideoTitle.setText("Querying local Termux server...");

        new Thread(() -> {
            try {
                JSONObject body = new JSONObject();
                body.put("url", videoUrl);
                String resp = postJson(TERMUX_SERVER_URL + "/info", body.toString());
                JSONObject json = new JSONObject(resp);
                String title = json.optString("title", "Video ready (Termux)");
                runOnUiThread(() -> {
                    txtVideoTitle.setText(title);
                    btnCheck.setEnabled(true);
                    btnCheck.setText("CHECK AVAILABLE QUALITIES");
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    txtVideoTitle.setText("Termux server response not found on :5000 (you can still press START DOWNLOAD).");
                    btnCheck.setEnabled(true);
                    btnCheck.setText("CHECK AVAILABLE QUALITIES");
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

        if (useTermuxMode) {
            downloadViaTermux(url);
            return;
        }

        File outDir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "MIXPlayer");
        if (!outDir.exists()) outDir.mkdirs();

        btnDownload.setEnabled(false);
        cardProgress.setVisibility(View.VISIBLE);
        progDownload.setProgress(0);
        txtStatusMsg.setText("Connecting...");
        txtPercent.setText("0 MB / --");
        txtSpeed.setText("-- MB/s");
        txtEta.setText("-- left");

        new Thread(() -> {
            try {
                YoutubeDLRequest request = new YoutubeDLRequest(url);
                request.addOption("-o", outDir.getAbsolutePath() + "/%(title).80s.%(ext)s");
                request.addOption("--no-playlist");
                request.addOption("--no-check-certificates");
                request.addOption("--extractor-args", "youtube:player_client=tv");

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
                    String sizeInfo = parseDownloadedSize(line, pct);
                    String timeLeft = formatTimeLeft(etaInSeconds);

                    runOnUiThread(() -> {
                        progDownload.setProgress(pct);
                        if (sizeInfo != null) {
                            txtPercent.setText(sizeInfo + "  (" + pct + "%)");
                        } else {
                            txtPercent.setText(pct + "%");
                        }
                        if (speed != null) txtSpeed.setText(speed.replace("KiB/s", "KB/s").replace("MiB/s", "MB/s"));
                        txtEta.setText(timeLeft);
                        txtStatusMsg.setText(line != null && line.contains("Merger") ? "Merging video & audio..." : "Downloading (" + selectedQuality + ")...");
                    });
                    return null;
                });

                scanDownloads(outDir);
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

    private void downloadViaTermux(String videoUrl) {
        btnDownload.setEnabled(false);
        cardProgress.setVisibility(View.VISIBLE);
        progDownload.setIndeterminate(true);
        txtStatusMsg.setText("Sending to Local Termux (127.0.0.1:5000)...");
        txtPercent.setText("...");
        txtSpeed.setText("Termux");
        txtEta.setText(selectedQuality);

        new Thread(() -> {
            try {
                JSONObject body = new JSONObject();
                body.put("url", videoUrl);
                body.put("quality", selectedQuality);
                body.put("format", "MP3".equals(selectedQuality) ? "mp3" : "mp4");

                String resp = postJson(TERMUX_SERVER_URL + "/download", body.toString());
                File outDir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "MIXPlayer");
                scanDownloads(outDir);

                runOnUiThread(() -> {
                    progDownload.setIndeterminate(false);
                    progDownload.setProgress(100);
                    txtPercent.setText("100%");
                    txtStatusMsg.setText("Sent/Done via Termux: " + resp);
                    txtEta.setText("Done");
                    btnDownload.setEnabled(true);
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    progDownload.setIndeterminate(false);
                    progDownload.setProgress(0);
                    txtPercent.setText("0 MB / --");
                    txtStatusMsg.setText("Termux Error: " + e.getMessage() + " (Make sure Termux server is running on port 5000)");
                    btnDownload.setEnabled(true);
                });
            }
        }).start();
    }

    private String postJson(String endpoint, String jsonBody) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(endpoint).openConnection();
        conn.setRequestMethod("POST");
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(300000);
        conn.setRequestProperty("Content-Type", "application/json");
        conn.setDoOutput(true);
        try (OutputStream os = conn.getOutputStream()) {
            os.write(jsonBody.getBytes(StandardCharsets.UTF_8));
        }
        int code = conn.getResponseCode();
        BufferedReader br = new BufferedReader(new InputStreamReader(
                code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream()));
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = br.readLine()) != null) sb.append(line);
        br.close();
        if (code < 200 || code >= 300) throw new Exception("HTTP " + code + ": " + sb.toString());
        return sb.toString();
    }

    private void scanDownloads(File outDir) {
        if (outDir == null || !outDir.exists()) return;
        File[] files = outDir.listFiles();
        if (files != null && files.length > 0) {
            String[] paths = new String[files.length];
            for (int i = 0; i < files.length; i++) paths[i] = files[i].getAbsolutePath();
            MediaScannerConnection.scanFile(getApplicationContext(), paths, null, null);
        }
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

    private boolean isTermuxInstalled() {
        try {
            getPackageManager().getPackageInfo("com.termux", 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    private void updateTermuxHelperUI() {
        cardTermuxHelper.setVisibility(View.VISIBLE);
        if (isTermuxInstalled()) {
            txtTermuxStatus.setText("Termux installed! Tap below to copy command & launch.");
            txtTermuxStatus.setTextColor(Color.parseColor("#4ADE80"));
            btnTermuxAction.setText("COPY & OPEN TERMUX");
        } else {
            txtTermuxStatus.setText("Termux not found. Install it from Play Store.");
            txtTermuxStatus.setTextColor(Color.parseColor("#FBBF24"));
            btnTermuxAction.setText("INSTALL TERMUX");
        }
    }

    private void handleTermuxAction() {
        if (isTermuxInstalled()) {
            copyText("python ~/mix_server.py", "Start command copied! Paste & press Enter in Termux.");
            Intent launch = getPackageManager().getLaunchIntentForPackage("com.termux");
            if (launch != null) {
                startActivity(launch);
            } else {
                Toast.makeText(this, "Could not launch Termux", Toast.LENGTH_SHORT).show();
            }
        } else {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=com.termux")));
            } catch (Exception e) {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=com.termux")));
            }
        }
    }

    private void copyText(String text, String toastMsg) {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("MIXPlayer Termux", text));
            Toast.makeText(this, toastMsg, Toast.LENGTH_LONG).show();
        }
    }

    private String parseDownloadedSize(String line, int pct) {
        if (line == null) return null;
        Matcher m = sizePattern.matcher(line);
        if (m.find()) {
            try {
                double totalVal = Double.parseDouble(m.group(1));
                String unit = m.group(2).replace("KiB", "KB").replace("MiB", "MB").replace("GiB", "GB");
                double doneVal = (totalVal * pct) / 100.0;
                if (unit.equals("MB") && doneVal < 1.0 && totalVal < 10.0) {
                    return String.format("%.0f KB / %.2f MB", doneVal * 1024, totalVal);
                }
                return String.format("%.2f %s / %.2f %s", doneVal, unit, totalVal, unit);
            } catch (Exception ignored) {}
        }
        return null;
    }

    private String formatTimeLeft(long sec) {
        if (sec <= 0) return "Calculating...";
        if (sec < 60) return sec + "s left";
        long m = sec / 60;
        long s = sec % 60;
        if (m < 60) return String.format("%dm %02ds left", m, s);
        long h = m / 60;
        m = m % 60;
        return String.format("%dh %02dm left", h, m);
    }
}
