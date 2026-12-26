package com.mixplayer.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;
import androidx.annotation.Nullable;
import androidx.media3.exoplayer.ExoPlayer;

public class BgPlayerService extends Service {
    public static ExoPlayer sharedPlayer;
    public static String currentTitle = "";
    private static final String CH_ID = "mix_bg_channel";

    public static ExoPlayer getOrCreate(Context ctx) {
        if (sharedPlayer == null) {
            sharedPlayer = new ExoPlayer.Builder(ctx.getApplicationContext()).build();
        }
        return sharedPlayer;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel ch = new NotificationChannel(CH_ID, "MIX Player Background", NotificationManager.IMPORTANCE_LOW);
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm != null) nm.createNotificationChannel(ch);
            Notification n = new Notification.Builder(this, CH_ID)
                    .setContentTitle("MIX Player")
                    .setContentText(currentTitle.isEmpty() ? "Playing in background" : currentTitle)
                    .setSmallIcon(R.drawable.ic_music)
                    .build();
            startForeground(1, n);
        }
        return START_STICKY;
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        if (sharedPlayer != null) {
            sharedPlayer.release();
            sharedPlayer = null;
        }
        stopSelf();
        super.onTaskRemoved(rootIntent);
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) { return null; }
}
