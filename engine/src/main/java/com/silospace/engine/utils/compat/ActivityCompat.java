package com.silospace.engine.utils.compat;


import android.app.Activity;
import android.app.ActivityManager;
import android.app.WallpaperManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.res.TypedArray;
import android.graphics.Bitmap;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.view.WindowManager;

import black.android.app.BRActivity;
import black.com.android.internal.BRRstyleable;
import com.silospace.engine.CloneSpaceCore;
import com.silospace.engine.app.BActivityThread;
import com.silospace.engine.utils.DrawableUtils;


public class ActivityCompat {

    public static void fix(Activity activity) {
        
        BRActivity.get(activity).mActivityInfo();

        Context baseContext = activity.getBaseContext();
        try {
            TypedArray typedArray = activity.obtainStyledAttributes((BRRstyleable.get().Window()));
            if (typedArray != null) {
                boolean showWallpaper = typedArray.getBoolean(BRRstyleable.get().Window_windowShowWallpaper(),
                        false);
                if (showWallpaper) {
                    activity.getWindow().setBackgroundDrawable(WallpaperManager.getInstance(activity).getDrawable());
                }
                boolean fullscreen = typedArray.getBoolean(BRRstyleable.get().Window_windowFullscreen(), false);
                if (fullscreen) {
                    activity.getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
                }
                typedArray.recycle();
            }
        } catch (Throwable e) {
            e.printStackTrace();
        }

        refreshTaskDescription(activity);
    }

    /**
     * Stamp the clone's recents card: desktop display name first, original
     * app label as fallback, guest icon. Called on activity create and on
     * resume, so renaming the desktop shortcut updates the card when the
     * user switches back to the clone. Icon is filled from guest
     * ApplicationInfo by TaskDescriptionCompat; resolving it here could
     * yield the host icon.
     */
    public static void refreshTaskDescription(Activity activity) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP
                || activity.getIntent() == null) {
            return;
        }
        try {
            String label = TaskDescriptionCompat.getTaskDescriptionLabel(
                    CloneSpaceCore.getUserId(), null);
            if (label == null || label.isEmpty()) {
                ApplicationInfo applicationInfo = activity.getBaseContext()
                        .getApplicationInfo();
                label = String.valueOf(applicationInfo.loadLabel(
                        activity.getPackageManager()));
            }
            if (label == null || label.isEmpty() || "null".equals(label)) {
                // Recents label must never be null/empty (log showed
                // label=null clone task): desktop name -> guest label
                // -> package name as last resort.
                label = CloneSpaceCore.getAppPackageName();
            }
            activity.setTaskDescription(TaskDescriptionCompat.fix(
                    new ActivityManager.TaskDescription(label, (Bitmap) null)));
        } catch (Throwable e) {
            e.printStackTrace();
        }
    }

    private static Drawable getActivityIcon(Activity activity) {
        PackageManager pm = activity.getPackageManager();
        try {
            Drawable icon = pm.getActivityIcon(activity.getComponentName());
            if (icon != null)
                return icon;
        } catch (PackageManager.NameNotFoundException ignore) {
        }

        ApplicationInfo applicationInfo = activity.getApplicationInfo();
        return applicationInfo.loadIcon(pm);
    }
}