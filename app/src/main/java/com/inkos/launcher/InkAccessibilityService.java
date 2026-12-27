package com.inkos.launcher;

import android.accessibilityservice.AccessibilityService;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.provider.Settings;
import android.view.accessibility.AccessibilityEvent;
import android.widget.Toast;

public class InkAccessibilityService extends AccessibilityService {

    private static volatile InkAccessibilityService instance;

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
    }

    @Override
    public void onInterrupt() {
    }

    @Override
    public boolean onUnbind(Intent intent) {
        instance = null;
        return super.onUnbind(intent);
    }

    public static boolean isEnabled(Context ctx) {
        if (instance != null) return true;
        try {
            String flat = Settings.Secure.getString(
                    ctx.getContentResolver(),
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            if (flat == null) return false;
            ComponentName cn = new ComponentName(ctx, InkAccessibilityService.class);
            return flat.contains(cn.flattenToString()) || flat.contains(ctx.getPackageName());
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static void openSettings(Context ctx) {
        try {
            Intent i = new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
            Toast.makeText(ctx, "Enable InkOS in Installed apps", Toast.LENGTH_LONG).show();
        } catch (Throwable ignored) {
        }
    }

    public static boolean lockScreen(Context ctx) {
        InkAccessibilityService svc = instance;
        if (svc != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            return svc.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN);
        }
        openSettings(ctx);
        return false;
    }
}
