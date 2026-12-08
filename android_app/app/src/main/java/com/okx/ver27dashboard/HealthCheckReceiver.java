package com.okx.ver27dashboard;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class HealthCheckReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(final Context context, Intent intent) {
        HealthCheckJobService.scheduleAlarm(context);
        final PendingResult pr = goAsync();
        HealthCheckJobService.runHealthCheckAsync(context.getApplicationContext(), new Runnable() {
            @Override
            public void run() {
                pr.finish();
            }
        });
    }
}
