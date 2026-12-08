package com.okx.ver27dashboard;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        MonitorForegroundService.start(context);
        HealthCheckJobService.schedule(context);
        HealthCheckJobService.scheduleAlarm(context);
    }
}
