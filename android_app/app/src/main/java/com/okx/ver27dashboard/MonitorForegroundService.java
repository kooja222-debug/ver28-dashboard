package com.okx.ver27dashboard;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

public class MonitorForegroundService extends Service {
    private static final String BG_CHANNEL_ID = "okx_monitor_bg";
    private static final int BG_NOTIF_ID = 2700;
    private volatile boolean running = false;
    private Thread worker;

    public static void start(Context ctx) {
        try {
            Intent i = new Intent(ctx, MonitorForegroundService.class);
            if (Build.VERSION.SDK_INT >= 26) {
                ctx.startForegroundService(i);
            } else {
                ctx.startService(i);
            }
        } catch (Exception ignored) {}
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        startAsForeground();
        if (!running) {
            running = true;
            worker = new Thread(new Runnable() {
                @Override
                public void run() {
                    try { Thread.sleep(10000); } catch (InterruptedException ignored) {}
                    while (running) {
                        try {
                            HealthCheckJobService.checkHealth(getApplicationContext());
                        } catch (Exception ignored) {}
                        try {
                            Thread.sleep(240000); // 4분마다 PC·봇 상태 백그라운드 체크
                        } catch (InterruptedException e) {
                            break;
                        }
                    }
                }
            });
            worker.setDaemon(true);
            worker.start();
        }
        return START_STICKY;
    }

    @SuppressWarnings("deprecation")
    private void startAsForeground() {
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26 && nm != null && nm.getNotificationChannel(BG_CHANNEL_ID) == null) {
            NotificationChannel ch = new NotificationChannel(
                BG_CHANNEL_ID,
                "OKX 실시간 감시 (상주)",
                NotificationManager.IMPORTANCE_LOW
            );
            ch.setDescription("앱이 닫혀 있어도 PC 전원·인터넷·봇 상태를 2분마다 감시합니다.");
            ch.setShowBadge(false);
            nm.createNotificationChannel(ch);
        }

        Intent intent = new Intent(this, MainActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        int pFlags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) pFlags |= PendingIntent.FLAG_IMMUTABLE;
        PendingIntent pi = PendingIntent.getActivity(this, BG_NOTIF_ID, intent, pFlags);

        Notification.Builder nb = (Build.VERSION.SDK_INT >= 26)
            ? new Notification.Builder(this, BG_CHANNEL_ID)
            : new Notification.Builder(this);

        Notification notif = nb
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setContentTitle("OKX 봇 실시간 감시 중")
            .setContentText("4분마다 PC·인터넷·매매 봇 상태를 확인하고 있습니다.")
            .setOngoing(true)
            .setContentIntent(pi)
            .build();

        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(BG_NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
        } else {
            startForeground(BG_NOTIF_ID, notif);
        }
    }

    @Override
    public void onDestroy() {
        running = false;
        if (worker != null) worker.interrupt();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
