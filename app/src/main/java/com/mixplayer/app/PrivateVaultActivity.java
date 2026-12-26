package com.mixplayer.app;

import android.content.Intent;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.text.InputType;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class PrivateVaultActivity extends AppCompatActivity {
    private File[] files;
    private final Set<Integer> selected = new HashSet<>();
    private Button btnAction;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        String savedPin = getSharedPreferences("mix_prefs", MODE_PRIVATE).getString("vault_pin", null);
        showPinDialog(savedPin == null, savedPin, this::showVaultFiles);
    }

    private void showPinDialog(boolean isSetup, String expectedPin, Runnable onSuccess) {
        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        input.setHint(isSetup ? "Set 4-digit PIN" : "Enter PIN");

        new AlertDialog.Builder(this)
                .setTitle(isSetup ? "Create Private Vault PIN" : "Enter Private PIN")
                .setView(input)
                .setCancelable(false)
                .setPositiveButton("OK", (d, w) -> {
                    String entered = input.getText().toString().trim();
                    if (isSetup) {
                        if (entered.length() < 4) {
                            Toast.makeText(this, "PIN kam se kam 4 digits ka rakhein", Toast.LENGTH_SHORT).show();
                            finish();
                            return;
                        }
                        getSharedPreferences("mix_prefs", MODE_PRIVATE).edit().putString("vault_pin", entered).apply();
                        onSuccess.run();
                    } else if (entered.equals(expectedPin)) {
                        onSuccess.run();
                    } else {
                        Toast.makeText(this, "Wrong PIN", Toast.LENGTH_SHORT).show();
                        finish();
                    }
                })
                .setNegativeButton("Cancel", (d, w) -> finish())
                .show();
    }

    private void showVaultFiles() {
        selected.clear();
        File vaultDir = new File(getFilesDir(), "vault");
        if (!vaultDir.exists()) vaultDir.mkdirs();
        files = vaultDir.listFiles();

        if (files == null || files.length == 0) {
            TextView tv = new TextView(this);
            tv.setBackgroundColor(0xFF000000);
            tv.setTextColor(0xFFFFFFFF);
            tv.setTextSize(15f);
            tv.setPadding(48, 80, 48, 48);
            tv.setText("Private Vault khali hai.\n\nVideos ya Music list me long-press → ⋮ → Move to Private.");
            setContentView(tv);
            return;
        }

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF000000);

        btnAction = new Button(this);
        btnAction.setVisibility(View.GONE);
        btnAction.setText("Actions");
        btnAction.setOnClickListener(v -> showVaultActionMenu());
        root.addView(btnAction);

        List<String> names = new ArrayList<>();
        for (File f : files) names.add(f.getName());

        ListView lv = new ListView(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, names);
        lv.setAdapter(adapter);

        lv.setOnItemClickListener((parent, view, pos, id) -> {
            if (!selected.isEmpty()) {
                toggleSelect(pos, names, adapter);
                return;
            }
            File f = files[pos];
            boolean isAudio = f.getName().startsWith("A_");
            Intent i = new Intent(this, isAudio ? MusicPlayerActivity.class : PlayerActivity.class);
            i.putExtra("uri", Uri.fromFile(f).toString());
            i.putExtra("title", f.getName());
            startActivity(i);
        });

        lv.setOnItemLongClickListener((parent, view, pos, id) -> {
            toggleSelect(pos, names, adapter);
            return true;
        });

        root.addView(lv);
        setContentView(root);
    }

    private void toggleSelect(int pos, List<String> names, ArrayAdapter<String> adapter) {
        if (selected.contains(pos)) selected.remove(pos);
        else selected.add(pos);
        for (int i = 0; i < files.length; i++) {
            names.set(i, (selected.contains(i) ? "✓  " : "") + files[i].getName());
        }
        adapter.notifyDataSetChanged();
        if (selected.isEmpty()) {
            btnAction.setVisibility(View.GONE);
        } else {
            btnAction.setVisibility(View.VISIBLE);
            btnAction.setText(selected.size() + " selected  •  Unhide / Delete");
        }
    }

    private void showVaultActionMenu() {
        String[] opts = {"Unhide (Restore to Download)", "Delete Permanently"};
        new AlertDialog.Builder(this)
                .setTitle("Private Vault Actions")
                .setItems(opts, (d, which) -> {
                    String savedPin = getSharedPreferences("mix_prefs", MODE_PRIVATE).getString("vault_pin", "");
                    showPinDialog(false, savedPin, () -> {
                        if (which == 0) unhideSelected();
                        else deleteSelected();
                    });
                }).show();
    }

    private void unhideSelected() {
        android.content.SharedPreferences prefs = getSharedPreferences("mix_prefs", MODE_PRIVATE);
        int ok = 0;
        for (int idx : selected) {
            File src = files[idx];
            String vName = src.getName();
            String origPath = prefs.getString("vault_orig_path_" + vName, null);
            String origName = prefs.getString("vault_orig_name_" + vName, null);

            if (origName == null) {
                origName = vName.replaceFirst("^[VA]_\\d+_", "");
            }

            File dst;
            if (origPath != null) {
                File origFile = new File(origPath);
                File parent = origFile.getParentFile();
                if (parent != null && !parent.exists()) parent.mkdirs();
                dst = (parent != null && parent.exists() && parent.canWrite())
                        ? new File(parent, origName)
                        : new File(new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "MIXPlayer_Restored"), origName);
            } else {
                File fallback = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "MIXPlayer_Restored");
                if (!fallback.exists()) fallback.mkdirs();
                dst = new File(fallback, origName);
            }

            File dstParent = dst.getParentFile();
            if (dstParent != null && !dstParent.exists()) dstParent.mkdirs();

            try (FileInputStream in = new FileInputStream(src);
                 FileOutputStream out = new FileOutputStream(dst)) {
                byte[] buf = new byte[8192];
                int len;
                while ((len = in.read(buf)) > 0) out.write(buf, 0, len);
                src.delete();
                prefs.edit()
                    .remove("vault_orig_path_" + vName)
                    .remove("vault_orig_name_" + vName)
                    .apply();
                MediaScannerConnection.scanFile(this, new String[]{dst.getAbsolutePath()}, null, null);
                ok++;
            } catch (Exception ignored) {}
        }
        Toast.makeText(this, ok + " file(s) restored to original folder", Toast.LENGTH_LONG).show();
        showVaultFiles();
    }

    private void deleteSelected() {
        int ok = 0;
        for (int idx : selected) {
            if (files[idx].delete()) ok++;
        }
        Toast.makeText(this, ok + " file(s) deleted", Toast.LENGTH_SHORT).show();
        showVaultFiles();
    }
}
