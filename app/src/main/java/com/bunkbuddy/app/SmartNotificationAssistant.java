package com.bunkbuddy.app;

import android.Manifest;
import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Calendar;
import java.util.Locale;

final class SmartNotificationAssistant {
    static final String ACTION_CLASS_REMINDER = "com.bunkbuddy.app.CLASS_REMINDER";
    private static final String CHANNEL_ID = "bunkbuddy_smart_reminders";
    private static final int CLASS_ALARM_ID = 501;

    private SmartNotificationAssistant() { }

    static boolean canNotify(Context context) {
        return Build.VERSION.SDK_INT < 33
            || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
    }

    static void scheduleNext(Context context) {
        SharedPreferences prefs = context.getSharedPreferences("bunkbuddy_data", Context.MODE_PRIVATE);
        AlarmManager alarms = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarms == null) return;
        Intent intent = new Intent(context, ClassReminderReceiver.class).setAction(ACTION_CLASS_REMINDER);
        PendingIntent pending = PendingIntent.getBroadcast(context, CLASS_ALARM_ID, intent,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        if (!prefs.getBoolean("class_reminders_enabled", false) || !canNotify(context)) {
            alarms.cancel(pending);
            return;
        }

        long now = System.currentTimeMillis();
        long bestReminder = Long.MAX_VALUE;
        long bestClassStart = 0L;
        String bestSubject = "";
        String bestTime = "";
        int lead = prefs.getInt("class_reminder_minutes", 10);
        try {
            JSONArray slots = new JSONArray(prefs.getString("timetable_slots", "[]"));
            Calendar current = Calendar.getInstance();
            for (int i = 0; i < slots.length(); i++) {
                JSONObject slot = slots.getJSONObject(i);
                int targetDay = dayOfWeek(slot.optString("day", ""));
                String time = slot.optString("time", "");
                String[] pieces = time.split("[–-]");
                if (targetDay < 0 || pieces.length == 0) continue;
                String[] hm = pieces[0].trim().split(":");
                if (hm.length != 2) continue;
                int hour, minute;
                try {
                    hour = Integer.parseInt(hm[0].trim());
                    minute = Integer.parseInt(hm[1].trim());
                } catch (NumberFormatException ex) { continue; }
                if (hour < 0 || hour > 23 || minute < 0 || minute > 59) continue;

                Calendar start = (Calendar) current.clone();
                int days = (targetDay - start.get(Calendar.DAY_OF_WEEK) + 7) % 7;
                start.add(Calendar.DAY_OF_YEAR, days);
                start.set(Calendar.HOUR_OF_DAY, hour);
                start.set(Calendar.MINUTE, minute);
                start.set(Calendar.SECOND, 0);
                start.set(Calendar.MILLISECOND, 0);
                if (start.getTimeInMillis() <= now) start.add(Calendar.DAY_OF_YEAR, 7);

                Calendar reminder = (Calendar) start.clone();
                reminder.add(Calendar.MINUTE, -lead);
                if (reminder.getTimeInMillis() <= now) {
                    start.add(Calendar.DAY_OF_YEAR, 7);
                    reminder = (Calendar) start.clone();
                    reminder.add(Calendar.MINUTE, -lead);
                }
                if (reminder.getTimeInMillis() < bestReminder) {
                    bestReminder = reminder.getTimeInMillis();
                    bestClassStart = start.getTimeInMillis();
                    bestSubject = slot.optString("subject", "Your class");
                    bestTime = time;
                }
            }
        } catch (Exception ignored) { }

        if (bestReminder == Long.MAX_VALUE) {
            alarms.cancel(pending);
            return;
        }
        intent.putExtra("subject", bestSubject);
        intent.putExtra("class_time", bestTime);
        intent.putExtra("class_start", bestClassStart);
        pending = PendingIntent.getBroadcast(context, CLASS_ALARM_ID, intent,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, bestReminder, pending);
    }

    static void notifyAttendanceRisk(Context context, SharedPreferences prefs, String subject,
                                     double percentage, double threshold, boolean wasAboveBuffer) {
        if (!prefs.getBoolean("attendance_alerts_enabled", false) || !canNotify(context)
            || !wasAboveBuffer || percentage > threshold + 3.0) return;
        showNotification(context, Math.abs(subject.hashCode()) + 900,
            "Attendance needs attention",
            subject + " is now at " + String.format(Locale.getDefault(), "%.1f%%", percentage)
                + ". Your required limit is " + String.format(Locale.getDefault(), "%.1f%%", threshold) + ".");
    }

    static void showClassReminder(Context context, String subject, String time) {
        showNotification(context, 701, "Class coming up",
            subject + " starts soon. Check your timetable for " + time + ".");
    }

    private static void showNotification(Context context, int id, String title, String message) {
        if (!canNotify(context)) return;
        NotificationManager manager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) return;
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(CHANNEL_ID, "Smart reminders", NotificationManager.IMPORTANCE_DEFAULT);
            channel.setDescription("Class reminders and attendance alerts from BunkBuddy.");
            manager.createNotificationChannel(channel);
        }
        Intent open = new Intent(context, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent content = PendingIntent.getActivity(context, 700, open,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder builder = Build.VERSION.SDK_INT >= 26
            ? new Notification.Builder(context, CHANNEL_ID) : new Notification.Builder(context);
        Notification notification = builder.setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title).setContentText(message).setStyle(new Notification.BigTextStyle().bigText(message))
            .setContentIntent(content).setAutoCancel(true).setPriority(Notification.PRIORITY_DEFAULT).build();
        manager.notify(id, notification);
    }

    private static int dayOfWeek(String value) {
        String day = value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
        if (day.startsWith("sun")) return Calendar.SUNDAY;
        if (day.startsWith("mon")) return Calendar.MONDAY;
        if (day.startsWith("tue")) return Calendar.TUESDAY;
        if (day.startsWith("wed")) return Calendar.WEDNESDAY;
        if (day.startsWith("thu")) return Calendar.THURSDAY;
        if (day.startsWith("fri")) return Calendar.FRIDAY;
        if (day.startsWith("sat")) return Calendar.SATURDAY;
        return -1;
    }
}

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
