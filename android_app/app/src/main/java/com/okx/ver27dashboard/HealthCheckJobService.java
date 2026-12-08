package com.okx.ver27dashboard;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.SystemClock;
import android.os.VibrationEffect;
import android.os.Vibrator;
import org.json.JSONObject;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

public class HealthCheckJobService extends JobService {
    public static final int JOB_ID = 2701;
    public static final int ALARM_REQ_CODE = 2709;
    public static final String CHANNEL_ID = "okx_health_alert_v2";
    private static final String PREFS_NAME = "okx_health_prefs";
    private static final long STALE_THRESHOLD_SEC = 420L;       // 11분 이상 미갱신 시 이상 알림
    private static final long REMIND_INTERVAL_MS = 30L * 60L * 1000L; // 지속 장애 시 30분마다 재알림
    private static final long ALARM_INTERVAL_MS = 5L * 60L * 1000L;   // 5분마다 백그라운드 점검

    private static final String API_DATA_URL = "https://api.github.com/repos/kooja222-debug/ver28-dashboard/contents/data.enc.json?ref=main";
    private static final String RAW_DATA_URL = "https://raw.githubusercontent.com/kooja222-debug/ver28-dashboard/main/data.enc.json";
    private static final String PAGES_DATA_URL = "https://kooja222-debug.github.io/ver28-dashboard/data.enc.json";

    public static void ensureChannel(Context ctx) {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null && nm.getNotificationChannel(CHANNEL_ID) == null) {
                NotificationChannel ch = new NotificationChannel(
                    CHANNEL_ID,
                    "OKX 봇 상태 알림",
                    NotificationManager.IMPORTANCE_HIGH
                );
                ch.setDescription("PC 정전, 인터넷 단절, 봇 종료 또는 데이터 수신 실패 시 푸시 및 진동 알림");
                ch.enableVibration(true);
                ch.setVibrationPattern(new long[]{0, 350, 150, 350});
                nm.createNotificationChannel(ch);
            }
        }
    }

    public static void schedule(Context ctx) {
        JobScheduler js = (JobScheduler) ctx.getSystemService(Context.JOB_SCHEDULER_SERVICE);
        if (js == null) return;
        if (js.getPendingJob(JOB_ID) != null) return;
        ComponentName cn = new ComponentName(ctx, HealthCheckJobService.class);
        JobInfo info = new JobInfo.Builder(JOB_ID, cn)
            .setPeriodic(15L * 60L * 1000L)
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setPersisted(true)
            .build();
        js.schedule(info);
    }

    public static void scheduleAlarm(Context ctx) {
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        Intent intent = new Intent(ctx, HealthCheckReceiver.class);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
        PendingIntent pi = PendingIntent.getBroadcast(ctx, ALARM_REQ_CODE, intent, flags);
        long triggerAt = SystemClock.elapsedRealtime() + ALARM_INTERVAL_MS;
        if (Build.VERSION.SDK_INT >= 23) {
            am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pi);
        } else {
            am.set(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pi);
        }
    }

    @Override
    public boolean onStartJob(final JobParameters params) {
        runHealthCheckAsync(getApplicationContext(), new Runnable() {
            @Override
            public void run() {
                jobFinished(params, false);
            }
        });
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        return true;
    }

    public static void runHealthCheckAsync(final Context ctx, final Runnable onDone) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    checkHealth(ctx);
                } catch (Exception ignored) {
                } finally {
                    if (onDone != null) onDone.run();
                }
            }
        }).start();
    }

    private static String httpGet(String urlStr, boolean isGitHubApi) {
        if (urlStr == null || !urlStr.startsWith("https://")) return null;
        HttpURLConnection conn = null;
        try {
            String sep = urlStr.contains("?") ? "&t=" : "?t=";
            URL url = new URL(urlStr + sep + System.currentTimeMillis());
            conn = (HttpURLConnection) url.openConnection();
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(10000);
            conn.setUseCaches(false);
            conn.setRequestProperty("Cache-Control", "no-cache");
            if (isGitHubApi) {
                conn.setRequestProperty("Accept", "application/vnd.github.raw+json");
            }
            if (conn.getResponseCode() != 200) return null;
            BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line);
            }
            br.close();
            return sb.toString();
        } catch (Exception e) {
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    public static void checkHealth(Context ctx) {
        String body = httpGet(API_DATA_URL, true);
        if (body == null) body = httpGet(RAW_DATA_URL, false);
        if (body == null) body = httpGet(PAGES_DATA_URL, false);

        SharedPreferences prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        long nowMs = System.currentTimeMillis();
        long nowSec = nowMs / 1000L;

        if (body == null) {
            maybeNotify(
                ctx, prefs, nowMs,
                "🚨 OKX 데이터 수신 실패",
                "백그라운드에서 최신 대시보드 데이터를 받아오지 못했습니다. 네트워크 상태를 확인해 주세요."
            );
            return;
        }

        try {
            JSONObject obj = new JSONObject(body);
            long updatedTs = obj.optLong("updated_ts", 0L);
            String updatedAt = obj.optString("updated_at", "-");
            if (updatedTs <= 0L && updatedAt != null && !updatedAt.equals("-")) {
                String cleaned = updatedAt.replace(" KST", "").trim();
                SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);
                sdf.setTimeZone(TimeZone.getTimeZone("GMT+09:00"));
                Date d = sdf.parse(cleaned);
                if (d != null) updatedTs = d.getTime() / 1000L;
            }

            long ageSec = (updatedTs > 0L) ? (nowSec - updatedTs) : 0L;
            boolean botMonitored = obj.optBoolean("bot_monitored", false);
            boolean botAlive = obj.optBoolean("bot_alive", true);
            long botLastTs = obj.optLong("bot_last_ts", 0L);
            String botLastKst = obj.optString("bot_last_kst", "-");

            if (ageSec >= STALE_THRESHOLD_SEC) {
                long mins = ageSec / 60L;
                maybeNotify(
                    ctx, prefs, nowMs,
                    "🚨 OKX PC 데이터 미갱신 (" + mins + "분째)",
                    "PC 정전·인터넷 단절 또는 퍼블리셔 중단을 확인해 주세요. (마지막 업로드: " + updatedAt + ")"
                );
            } else if (botMonitored && !botAlive) {
                long bMins = (botLastTs > 0L) ? Math.max(1L, (nowSec - botLastTs) / 60L) : 0L;
                String dur = (bMins > 0L) ? (" (" + bMins + "분째)") : "";
                maybeNotify(
                    ctx, prefs, nowMs,
                    "🚨 OKX 메인 봇 중단 감지" + dur,
                    "PC는 켜져 있으나 Ver.31 매매 봇 응답이 멈췄습니다. (마지막 신호: " + botLastKst + ")"
                );
            } else {
                if (prefs.getBoolean("was_alerted", false)) {
                    prefs.edit().putBoolean("was_alerted", false).putLong("last_alert_ms", 0L).apply();
                    pushNotification(ctx, "✅ OKX 봇 정상 가동 복구", "PC와 매매 봇이 다시 정상 동작 중입니다. (" + updatedAt + ")", 2702);
                }
            }
        } catch (Exception e) {
            maybeNotify(
                ctx, prefs, nowMs,
                "🚨 OKX 데이터 형식 오류",
                "수신된 대시보드 데이터를 해석할 수 없습니다. PC 퍼블리셔 상태를 확인해 주세요."
            );
        }
    }

    private static void maybeNotify(Context ctx, SharedPreferences prefs, long nowMs, String title, String msg) {
        boolean wasAlerted = prefs.getBoolean("was_alerted", false);
        long lastMs = prefs.getLong("last_alert_ms", 0L);
        if (!wasAlerted || (nowMs - lastMs >= REMIND_INTERVAL_MS)) {
            prefs.edit().putBoolean("was_alerted", true).putLong("last_alert_ms", nowMs).apply();
            pushNotification(ctx, title, msg, 2701);
        }
    }

    @SuppressWarnings("deprecation")
    public static void vibrateAlert(Context ctx) {
        try {
            Vibrator v = (Vibrator) ctx.getSystemService(Context.VIBRATOR_SERVICE);
            if (v == null || !v.hasVibrator()) return;
            long[] pattern = new long[]{0, 350, 150, 350};
            if (Build.VERSION.SDK_INT >= 26) {
                v.vibrate(VibrationEffect.createWaveform(pattern, -1));
            } else {
                v.vibrate(pattern, -1);
            }
        } catch (Exception ignored) {}
    }

    @SuppressWarnings("deprecation")
    public static void pushNotification(Context ctx, String title, String msg, int notifId) {
        ensureChannel(ctx);
        vibrateAlert(ctx);
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        Intent intent = new Intent(ctx, MainActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        PendingIntent pi = PendingIntent.getActivity(ctx, notifId, intent, flags);

        Notification.Builder nb = (Build.VERSION.SDK_INT >= 26)
            ? new Notification.Builder(ctx, CHANNEL_ID)
            : new Notification.Builder(ctx);

        nb.setSmallIcon(android.R.drawable.ic_dialog_alert)
          .setContentTitle(title)
          .setContentText(msg)
          .setStyle(new Notification.BigTextStyle().bigText(msg))
          .setAutoCancel(true)
          .setDefaults(Notification.DEFAULT_ALL)
          .setContentIntent(pi);

        nm.notify(notifId, nb.build());
    }
}
