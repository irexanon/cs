package com.aiyakuaile.clonespace.engine.utils.compat;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;

import com.aiyakuaile.clonespace.engine.CloneSpaceCore;
import com.aiyakuaile.clonespace.engine.utils.Slog;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Desktop display name of a clone: the label the user chose when creating
 * the desktop shortcut (e.g. "微信小号"). This is the name shown on the
 * desktop, so home grid and recents task card use it too; the original
 * app label is only the fallback when no desktop name was ever set.
 *
 * Stored in host SharedPreferences (guest processes share the host uid and
 * data dir, so both sides read the same file), keyed by space+package so
 * the same app in two spaces can carry different names.
 */
public final class CloneDisplayName {
    private static final String TAG = "CloneDisplayName";
    private static final String PREFS_NAME = "clone_display_names";

    private CloneDisplayName() {
    }

    private static String key(int userId, String packageName) {
        return key(userId, packageName, 0);
    }

    /**
     * Instance 0 is the virtual clone (legacy key, unchanged); instance
     * >= 1 is an independent shell copy, so several copies of one app in
     * one space each keep their own name.
     */
    private static String key(int userId, String packageName, int instance) {
        return instance >= 1
                ? userId + ":" + packageName + "#i" + instance
                : userId + ":" + packageName;
    }

    private static SharedPreferences prefs(Context context) {
        try {
            Context ctx = context != null ? context : CloneSpaceCore.getContext();
            if (ctx != null) {
                return ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            }
        } catch (Throwable t) {
            Slog.w(TAG, "display name prefs unavailable", t);
        }
        return null;
    }

    /** Persist the clone name chosen at creation (or shortcut rename). */
    public static void set(Context context, int userId, String packageName, String name) {
        set(context, userId, packageName, 0, name);
    }

    public static void set(Context context, int userId, String packageName,
                           int instance, String name) {
        if (packageName == null || name == null || name.trim().isEmpty()) {
            return;
        }
        SharedPreferences prefs = prefs(context);
        if (prefs != null) {
            // commit: the name must survive an immediate process kill.
            prefs.edit().putString(key(userId, packageName, instance), name.trim()).commit();
        }
    }

    public static void clear(Context context, int userId, String packageName) {
        clear(context, userId, packageName, 0);
    }

    public static void clear(Context context, int userId, String packageName, int instance) {
        if (packageName == null) {
            return;
        }
        SharedPreferences prefs = prefs(context);
        if (prefs != null) {
            prefs.edit().remove(key(userId, packageName, instance)).commit();
        }
    }

    /** Every stored clone name in a space (uniqueness checks). */
    public static Set<String> namesInSpace(Context context, int userId) {
        Set<String> names = new HashSet<>();
        SharedPreferences prefs = prefs(context);
        if (prefs == null) {
            return names;
        }
        String prefix = userId + ":";
        for (java.util.Map.Entry<String, ?> entry : prefs.getAll().entrySet()) {
            if (entry.getKey().startsWith(prefix)
                    && entry.getValue() instanceof String) {
                String name = ((String) entry.getValue()).trim();
                if (!name.isEmpty()) {
                    names.add(name);
                }
            }
        }
        return names;
    }

    /** Drop every desktop name of a space (space deleted). */
    public static void clearSpace(Context context, int userId) {
        SharedPreferences prefs = prefs(context);
        if (prefs == null) {
            return;
        }
        SharedPreferences.Editor editor = prefs.edit();
        String prefix = userId + ":";
        for (String k : prefs.getAll().keySet()) {
            if (k.startsWith(prefix)) {
                editor.remove(k);
            }
        }
        editor.commit();
    }

    /**
     * Desktop name for a clone, or null if none was set. Falls back to the
     * pinned shortcut's label (shortcuts created before this store existed)
     * and backfills the store when found.
     */
    public static String get(Context context, int userId, String packageName) {
        return get(context, userId, packageName, 0);
    }

    public static String get(Context context, int userId, String packageName, int instance) {
        if (packageName == null) {
            return null;
        }
        SharedPreferences prefs = prefs(context);
        if (prefs != null) {
            String name = prefs.getString(key(userId, packageName, instance), null);
            if (name != null && !name.trim().isEmpty()) {
                return name;
            }
        }
        if (instance >= 1) {
            // Independent copies have no pinned-shortcut backfill.
            return null;
        }
        // Pinned-shortcut backfill only from the host side (context given):
        // guest processes call this on every activity create/resume and
        // must stay a plain prefs read. The home grid scan backfills
        // pre-existing shortcuts into the store before clones launch.
        if (context == null) {
            return null;
        }
        String shortcutLabel = pinnedShortcutLabel(context, userId, packageName);
        if (shortcutLabel != null && !shortcutLabel.trim().isEmpty()) {
            set(context, userId, packageName, shortcutLabel);
            return shortcutLabel.trim();
        }
        return null;
    }

    /** Desktop name of the clone running in this (guest) process, or null. */
    public static String getCurrent() {
        try {
            String pkg = CloneSpaceCore.getAppPackageName();
            if (pkg == null || pkg.equals(CloneSpaceCore.getHostPkg())) {
                return null;
            }
            return get(null, CloneSpaceCore.getUserId(), pkg);
        } catch (Throwable t) {
            Slog.w(TAG, "current display name unavailable", t);
            return null;
        }
    }

    private static String pinnedShortcutLabel(Context context, int userId, String packageName) {
        try {
            Context ctx = context != null ? context : CloneSpaceCore.getContext();
            if (ctx == null) {
                return null;
            }
            ShortcutManager manager = ctx.getSystemService(ShortcutManager.class);
            if (manager == null) {
                return null;
            }
            // Shortcut id format is set in ShortcutUtil.requestPin.
            String shortcutId = packageName + "_" + userId;
            List<ShortcutInfo> pinned = manager.getPinnedShortcuts();
            if (pinned != null) {
                for (ShortcutInfo info : pinned) {
                    if (shortcutId.equals(info.getId())) {
                        CharSequence label = info.getShortLabel();
                        return label != null ? label.toString() : null;
                    }
                }
            }
        } catch (Throwable t) {
            // Guest-process query may be rejected; prefs remain authoritative.
            Slog.w(TAG, "pinned shortcut lookup failed", t);
        }
        return null;
    }
}
