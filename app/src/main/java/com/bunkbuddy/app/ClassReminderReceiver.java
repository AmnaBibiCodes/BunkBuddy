package com.bunkbuddy.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

public class ClassReminderReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        if (Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) {
            SmartNotificationAssistant.scheduleNext(context);
            return;
        }
        SharedPreferences prefs = context.getSharedPreferences("bunkbuddy_data", Context.MODE_PRIVATE);
        long classStart = intent.getLongExtra("class_start", 0L);
        if (prefs.getBoolean("class_reminders_enabled", false)
            && classStart > System.currentTimeMillis()
            && SmartNotificationAssistant.canNotify(context)) {
            SmartNotificationAssistant.showClassReminder(context,
                intent.getStringExtra("subject"), intent.getStringExtra("class_time"));
        }
        SmartNotificationAssistant.scheduleNext(context);
    }
}
