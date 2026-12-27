package com.inkos.launcher;

import android.app.AppOpsManager;
import android.app.usage.UsageStats;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.Build;
import android.os.Process;
import android.provider.Settings;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class AppRepository {

    public static class AppItem {
        public final String label;
        public final String packageName;

        public AppItem(String label, String packageName) {
            this.label = label;
            this.packageName = packageName;
        }
    }

    public static class RecentItem {
        public final AppItem app;
        public final long lastTimeUsed;

        public RecentItem(AppItem app, long lastTimeUsed) {
            this.app = app;
            this.lastTimeUsed = lastTimeUsed;
        }
    }

    public static boolean hasUsageStatsPermission(Context ctx) {
        try {
            AppOpsManager appOps = (AppOpsManager) ctx.getSystemService(Context.APP_OPS_SERVICE);
            if (appOps == null) return false;
            int mode = appOps.checkOpNoThrow(
                    AppOpsManager.OPSTR_GET_USAGE_STATS,
                    Process.myUid(),
                    ctx.getPackageName());
            return mode == AppOpsManager.MODE_ALLOWED;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static void openUsageAccessSettings(Context ctx) {
        try {
            Intent i = new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
        } catch (Throwable ignored) {
        }
    }

    public static List<RecentItem> loadRecentApps(Context ctx, Map<String, AppItem> appMap, int maxCount) {
        List<RecentItem> out = new ArrayList<>();
        if (!hasUsageStatsPermission(ctx)) return out;
        try {
            UsageStatsManager usm = (UsageStatsManager) ctx.getSystemService(Context.USAGE_STATS_SERVICE);
            if (usm == null) return out;
            long end = System.currentTimeMillis();
            long start = end - 24L * 60L * 60L * 1000L;
            List<UsageStats> stats = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, start, end);
            if (stats == null || stats.isEmpty()) return out;

            Map<String, Long> latest = new HashMap<>();
            for (UsageStats u : stats) {
                if (u == null || u.getPackageName() == null) continue;
                String pkg = u.getPackageName();
                if (!appMap.containsKey(pkg)) continue;
                long t = u.getLastTimeUsed();
                if (t <= 0) continue;
                Long prev = latest.get(pkg);
                if (prev == null || t > prev) {
                    latest.put(pkg, t);
                }
            }

            for (Map.Entry<String, Long> e : latest.entrySet()) {
                AppItem item = appMap.get(e.getKey());
                if (item != null) {
                    out.add(new RecentItem(item, e.getValue()));
                }
            }

            Collections.sort(out, new Comparator<RecentItem>() {
                @Override
                public int compare(RecentItem a, RecentItem b) {
                    return Long.compare(b.lastTimeUsed, a.lastTimeUsed);
                }
            });

            if (out.size() > maxCount) {
                return new ArrayList<>(out.subList(0, maxCount));
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    public static List<AppItem> loadInstalledApps(Context ctx) {
        PackageManager pm = ctx.getPackageManager();
        Intent intent = new Intent(Intent.ACTION_MAIN, null);
        intent.addCategory(Intent.CATEGORY_LAUNCHER);

        List<ResolveInfo> resolved = pm.queryIntentActivities(intent, 0);
        Map<String, AppItem> unique = new HashMap<>();
        String selfPkg = ctx.getPackageName();

        for (ResolveInfo ri : resolved) {
            if (ri.activityInfo == null) continue;
            String pkg = ri.activityInfo.packageName;
            if (pkg == null || pkg.equals(selfPkg)) continue;
            if (!unique.containsKey(pkg)) {
                CharSequence cs = ri.loadLabel(pm);
                String label = cs != null ? cs.toString().trim() : pkg;
                if (label.isEmpty()) label = pkg;
                unique.put(pkg, new AppItem(label, pkg));
            }
        }

        List<AppItem> list = new ArrayList<>(unique.values());
        Collections.sort(list, new Comparator<AppItem>() {
            @Override
            public int compare(AppItem a, AppItem b) {
                return a.label.toLowerCase(Locale.US).compareTo(b.label.toLowerCase(Locale.US));
            }
        });
        return list;
    }

    public static void seedPinnedIfNeeded(InkPrefs prefs, List<AppItem> apps) {
        if (prefs.isPinnedSeeded() || apps.isEmpty()) return;
        List<String> seeded = new ArrayList<>();
        List<String> targets = InkPrefs.getPreferredSeedNames();
        for (String target : targets) {
            for (AppItem item : apps) {
                String lbl = item.label.toLowerCase(Locale.US);
                String pkg = item.packageName.toLowerCase(Locale.US);
                if ((lbl.equals(target) || lbl.contains(target) || pkg.contains(target))
                        && !seeded.contains(item.packageName)) {
                    seeded.add(item.packageName);
                    break;
                }
            }
            if (seeded.size() >= 8) break;
        }
        // Fill remaining slots up to 6 if fewer than 6 matched
        for (AppItem item : apps) {
            if (seeded.size() >= 6) break;
            if (!seeded.contains(item.packageName)) {
                seeded.add(item.packageName);
            }
        }
        prefs.savePinnedPackages(seeded);
        prefs.markPinnedSeeded();
    }

    public static boolean launchApp(Context ctx, String packageName) {
        try {
            PackageManager pm = ctx.getPackageManager();
            Intent launch = pm.getLaunchIntentForPackage(packageName);
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION);
                ctx.startActivity(launch);
                return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    public static void openAppInfo(Context ctx, String packageName) {
        try {
            Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
            i.setData(Uri.parse("package:" + packageName));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
        } catch (Throwable ignored) {
        }
    }

    public static void openDefaultLauncherSettings(Context ctx) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                ctx.startActivity(new Intent(Settings.ACTION_HOME_SETTINGS));
                return;
            }
        } catch (Throwable ignored) {
        }
        try {
            ctx.startActivity(new Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS));
        } catch (Throwable ignored) {
        }
    }
}
