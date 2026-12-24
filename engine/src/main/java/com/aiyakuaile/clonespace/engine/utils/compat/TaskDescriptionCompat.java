package com.aiyakuaile.clonespace.engine.utils.compat;

import android.app.ActivityManager;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.graphics.Bitmap;
import android.graphics.drawable.Drawable;

import com.aiyakuaile.clonespace.engine.CloneSpaceCore;
import com.aiyakuaile.clonespace.engine.utils.CloneIconBadge;
import com.aiyakuaile.clonespace.engine.utils.DrawableUtils;
import com.aiyakuaile.clonespace.engine.utils.Slog;

/**
 * Recents/task description for clone tasks: clone desktop display name
 * (shortcut label) first, original guest app name only as fallback, plus
 * guest icon. No "[B<userId>]" upstream prefix, never the host label.
 */
public class TaskDescriptionCompat {
    private static final String TAG = "TaskDescriptionCompat";

    public static ActivityManager.TaskDescription fix(ActivityManager.TaskDescription td) {
        try {
            String label = td.getLabel();
            Bitmap icon = td.getIcon();
            // Desktop name wins even over a label the guest set itself,
            // so the recents card matches the desktop shortcut.
            String desktopName = CloneDisplayName.getCurrent();
            if (desktopName != null && !desktopName.isEmpty()) {
                label = desktopName;
            } else if (label == null || label.isEmpty() || isLegacyPrefixed(label)) {
                String guestLabel = getGuestLabel();
                if (guestLabel != null && !guestLabel.isEmpty()) {
                    label = guestLabel;
                } else if (isLegacyPrefixed(label)) {
                    label = stripLegacyPrefix(label);
                }
            }
            if (icon == null) {
                icon = getGuestIconBitmap();
            }
            // Guest icon + CloneSpace badge bottom-right, matching the
            // home card / shortcut / shell icon. Idempotent: an icon we
            // already badged comes back unchanged.
            icon = CloneIconBadge.withBadge(CloneSpaceCore.getContext(), icon);
            if (label != null && label.equals(td.getLabel()) && icon == td.getIcon()) {
                return td;
            }
            return new ActivityManager.TaskDescription(label, icon, td.getPrimaryColor());
        } catch (Throwable t) {
            Slog.w(TAG, "fix task description failed", t);
            return td;
        }
    }

    /**
     * Clone label for recents: desktop display name first, then the given
     * label, then the original guest app label.
     */
    public static String getTaskDescriptionLabel(int userId, CharSequence label) {
        String desktopName = CloneDisplayName.getCurrent();
        if (desktopName != null && !desktopName.isEmpty()) {
            return desktopName;
        }
        if (label == null || label.length() == 0) {
            String guestLabel = getGuestLabel();
            return guestLabel != null ? guestLabel : "";
        }
        return stripLegacyPrefix(label.toString());
    }

    private static boolean isLegacyPrefixed(String label) {
        return label != null && label.matches("^\\[B\\d+\\].*");
    }

    private static String stripLegacyPrefix(String label) {
        return label == null ? null : label.replaceFirst("^\\[B\\d+\\]", "");
    }

    private static ApplicationInfo getGuestApplicationInfo() {
        try {
            String pkg = CloneSpaceCore.getAppPackageName();
            if (pkg == null || pkg.equals(CloneSpaceCore.getHostPkg())) {
                return null;
            }
            return CloneSpaceCore.getBPackageManager()
                    .getApplicationInfo(pkg, 0, CloneSpaceCore.getUserId());
        } catch (Throwable t) {
            Slog.w(TAG, "guest application info unavailable", t);
            return null;
        }
    }

    private static String getGuestLabel() {
        ApplicationInfo info = getGuestApplicationInfo();
        if (info == null) {
            return null;
        }
        try {
            CharSequence label = info.loadLabel(CloneSpaceCore.getPackageManager());
            if (label != null && !label.toString().isEmpty()
                    && !label.toString().equals(info.packageName)) {
                return label.toString();
            }
        } catch (Throwable ignored) {
        }
        return info.nonLocalizedLabel != null ? info.nonLocalizedLabel.toString() : null;
    }

    private static Bitmap getGuestIconBitmap() {
        ApplicationInfo info = getGuestApplicationInfo();
        if (info == null) {
            return null;
        }
        try {
            Drawable drawable = info.loadIcon(CloneSpaceCore.getPackageManager());
            if (drawable == null) {
                return null;
            }
            ActivityManager am = (ActivityManager) CloneSpaceCore.getContext()
                    .getSystemService(Context.ACTIVITY_SERVICE);
            int size = am != null ? am.getLauncherLargeIconSize() : 144;
            if (size <= 0) {
                size = 144;
            }
            return DrawableUtils.drawableToBitmap(drawable, size, size);
        } catch (Throwable t) {
            Slog.w(TAG, "guest icon unavailable", t);
            return null;
        }
    }
}
