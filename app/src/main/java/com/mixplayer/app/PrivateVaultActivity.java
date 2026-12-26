package com.mixplayer.app;

import android.os.Bundle;
import android.text.InputType;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import java.io.File;

public class PrivateVaultActivity extends AppCompatActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        String savedPin = getSharedPreferences("mix_prefs", MODE_PRIVATE).getString("vault_pin", null);
        if (savedPin == null) {
            showPinDialog(true, null);
        } else {
            showPinDialog(false, savedPin);
        }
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
                        showVaultScreen();
                    } else if (entered.equals(expectedPin)) {
                        showVaultScreen();
                    } else {
                        Toast.makeText(this, "Wrong PIN", Toast.LENGTH_SHORT).show();
                        finish();
                    }
                })
                .setNegativeButton("Cancel", (d, w) -> finish())
                .show();
    }

    private void showVaultScreen() {
        File vaultDir = new File(getFilesDir(), "vault");
        if (!vaultDir.exists()) vaultDir.mkdirs();
        File[] files = vaultDir.listFiles();
        int count = files == null ? 0 : files.length;

        TextView tv = new TextView(this);
        tv.setBackgroundColor(0xFF000000);
        tv.setTextColor(0xFFFFFFFF);
        tv.setTextSize(16f);
        tv.setPadding(48, 80, 48, 48);
        tv.setText("Private Vault (Hidden)\n\nFiles inside: " + count +
                "\n\nFiles stored here are inside app private storage and hidden from Gallery & File Manager.");
        setContentView(tv);
    }
}
