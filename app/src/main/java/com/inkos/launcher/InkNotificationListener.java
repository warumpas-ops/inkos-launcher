package com.inkos.launcher;

import android.app.Notification;
import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

public class InkNotificationListener extends NotificationListenerService {

    public static final String ACTION_NOTIFS_UPDATED = "com.inkos.launcher.NOTIFS_UPDATED";

    public static class NotifItem {
        public final String key;
        public final String packageName;
        public final String appName;
        public final String title;
        public final String text;
        public final long postTime;
        public final boolean clearable;
        public final PendingIntent contentIntent;

        public NotifItem(String key, String packageName, String appName, String title, String text,
                         long postTime, boolean clearable, PendingIntent contentIntent) {
            this.key = key;
            this.packageName = packageName;
            this.appName = appName;
            this.title = title;
            this.text = text;
            this.postTime = postTime;
            this.clearable = clearable;
            this.contentIntent = contentIntent;
        }
    }

    private static volatile InkNotificationListener instance;
    private static final List<NotifItem> cached = new ArrayList<>();

    @Override
    public void onListenerConnected() {
        super.onListenerConnected();
        instance = this;
        refreshFromSystem();
    }

    @Override
    public void onListenerDisconnected() {
        super.onListenerDisconnected();
        instance = null;
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        refreshFromSystem();
    }

    @Override
    public void onNotificationRemoved(StatusBarNotification sbn) {
        refreshFromSystem();
    }

    public static boolean isConnected() {
        return instance != null;
    }

    public static boolean isPermissionGranted(Context ctx) {
        try {
            String flat = Settings.Secure.getString(ctx.getContentResolver(), "enabled_notification_listeners");
            if (flat == null) return false;
            ComponentName cn = new ComponentName(ctx, InkNotificationListener.class);
            return flat.contains(cn.flattenToString()) || flat.contains(ctx.getPackageName());
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static List<NotifItem> getActiveNotificationsList() {
        synchronized (cached) {
            return new ArrayList<>(cached);
        }
    }

    public static void dismiss(String key) {
        InkNotificationListener svc = instance;
        if (svc == null || key == null) return;
        try {
            svc.cancelNotification(key);
        } catch (Throwable ignored) {
        }
    }

    public static void dismissAllClearable() {
        InkNotificationListener svc = instance;
        if (svc == null) return;
        try {
            svc.cancelAllNotifications();
        } catch (Throwable ignored) {
        }
    }

    private void refreshFromSystem() {
        try {
            StatusBarNotification[] active = getActiveNotifications();
            List<NotifItem> next = new ArrayList<>();
            PackageManager pm = getPackageManager();
            if (active != null) {
                for (StatusBarNotification sbn : active) {
                    if (sbn == null || sbn.getNotification() == null) continue;
                    String pkg = sbn.getPackageName();
                    if (pkg != null && pkg.equals(getPackageName())) continue;
                    Notification n = sbn.getNotification();
                    if ((n.flags & Notification.FLAG_GROUP_SUMMARY) != 0) continue;

                    Bundle extras = n.extras;
                    String title = "";
                    String text = "";
                    if (extras != null) {
                        CharSequence t = extras.getCharSequence(Notification.EXTRA_TITLE);
                        CharSequence b = extras.getCharSequence(Notification.EXTRA_TEXT);
                        if (t != null) title = t.toString().trim();
                        if (b != null) text = b.toString().trim();
                    }
                    if (title.isEmpty() && text.isEmpty()) continue;

                    String appName = pkg;
                    try {
                        ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
                        CharSequence lbl = pm.getApplicationLabel(ai);
                        if (lbl != null) appName = lbl.toString();
                    } catch (Throwable ignored) {
                    }

                    next.add(new NotifItem(
                            sbn.getKey(),
                            pkg,
                            appName,
                            title,
                            text,
                            sbn.getPostTime(),
                            sbn.isClearable(),
                            n.contentIntent
                    ));
                }
            }
            Collections.sort(next, new Comparator<NotifItem>() {
                @Override
                public int compare(NotifItem a, NotifItem b) {
                    return Long.compare(b.postTime, a.postTime);
                }
            });
            synchronized (cached) {
                cached.clear();
                cached.addAll(next);
            }
            Intent broadcast = new Intent(ACTION_NOTIFS_UPDATED);
            broadcast.setPackage(getPackageName());
            sendBroadcast(broadcast);
        } catch (Throwable ignored) {
        }
    }
}
