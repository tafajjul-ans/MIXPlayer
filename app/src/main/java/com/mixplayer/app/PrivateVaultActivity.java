package com.mixplayer.app;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

public class PrivateVaultActivity extends AppCompatActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        String savedPin = getSharedPreferences("mix_prefs", MODE_PRIVATE).getString("vault_pin", null);
        showPinDialog(savedPin == null, savedPin);
    }

    private void showPinDialog(boolean isSetup, String expectedPin) {
        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        input.setHint(isSetup ? "Set 4-digit PIN" : "Enter PIN");

        new AlertDialog.Builder(this)
                .setTitle(isSetup ? "Create Private Vault PIN" : "Unlock Private Vault")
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
                        showVaultFiles();
                    } else if (entered.equals(expectedPin)) {
                        showVaultFiles();
                    } else {
                        Toast.makeText(this, "Wrong PIN", Toast.LENGTH_SHORT).show();
                        finish();
                    }
                })
                .setNegativeButton("Cancel", (d, w) -> finish())
                .show();
    }

    private void showVaultFiles() {
        File vaultDir = new File(getFilesDir(), "vault");
        if (!vaultDir.exists()) vaultDir.mkdirs();
        File[] files = vaultDir.listFiles();

        if (files == null || files.length == 0) {
            TextView tv = new TextView(this);
            tv.setBackgroundColor(0xFF000000);
            tv.setTextColor(0xFFFFFFFF);
            tv.setTextSize(15f);
            tv.setPadding(48, 80, 48, 48);
            tv.setText("Private Vault khali hai.\n\nVideos ya Music list me kisi file par long-press karein → upar 3-dot (⋮) → Move to Private.");
            setContentView(tv);
            return;
        }

        List<String> names = new ArrayList<>();
        for (File f : files) names.add(f.getName());

        ListView lv = new ListView(this);
        lv.setBackgroundColor(0xFF000000);
        lv.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, names));
        lv.setOnItemClickListener((parent, view, pos, id) -> {
            File f = files[pos];
            boolean isAudio = f.getName().startsWith("A_");
            Intent i = new Intent(this, isAudio ? MusicPlayerActivity.class : PlayerActivity.class);
            i.putExtra("uri", Uri.fromFile(f).toString());
            i.putExtra("title", f.getName());
            startActivity(i);
        });
        setContentView(lv);
    }
}
