package com.aiyakuaile.clonespace.engine.core.policy;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

import com.aiyakuaile.clonespace.engine.core.env.BEnvironment;
import com.aiyakuaile.clonespace.engine.utils.Slog;

/**
 * Cross-process persistent store for per-(userId, packageName) policies:
 * notification mute, virtual SD card redirection, background run allowance,
 * and fake-GPS radius jitter / movement mode.
 *
 * Uses an atomic Properties file under {@link BEnvironment#getSystemDir()} with
 * lastModified() cache invalidation so :app, :black, and :pN processes always
 * observe fresh changes without requiring IPC schema changes.
 */
public final class AppPolicyManager {
    private static final String TAG = "AppPolicyManager";

    public static final int MOVE_STATIC = 0;
    public static final int MOVE_WALK = 1;
    public static final int MOVE_DRIVE = 2;

    private static final String KEY_NOTIF_MUTED = "notif_muted";
    private static final String KEY_VIRTUAL_SDCARD = "virtual_sdcard";
    private static final String KEY_ALLOW_BG_RUN = "allow_bg_run";
    private static final String KEY_LOC_RADIUS = "loc_radius_m";
    private static final String KEY_LOC_MOVE_MODE = "loc_move_mode";
    private static final String KEY_HIDE_VPN = "hide_vpn";

    private static final Object LOCK = new Object();
    private static Properties sCache = new Properties();
    private static long sLastModified = -1L;
    private static long sLastLength = -1L;
    private static long sLastCrc32 = -1L;

    private AppPolicyManager() {
    }

    private static String prefix(int userId, String packageName) {
        return userId + "." + (packageName == null ? "" : packageName) + ".";
    }

    private static long computeCrc32(File file) {
        java.util.zip.CRC32 crc = new java.util.zip.CRC32();
        byte[] buf = new byte[1024];
        try (FileInputStream in = new FileInputStream(file)) {
            int n;
            while ((n = in.read(buf)) != -1) {
                crc.update(buf, 0, n);
            }
            return crc.getValue();
        } catch (IOException e) {
            return -1L;
        }
    }

    private static Properties readLocked() {
        File file = BEnvironment.getAppPolicyConf();
        if (!file.exists()) {
            if (sLastModified != 0L) {
                sCache = new Properties();
                sLastModified = 0L;
                sLastLength = 0L;
                sLastCrc32 = -1L;
            }
            return sCache;
        }
        long modified = file.lastModified();
        long length = file.length();
        boolean maybeStale = (modified != sLastModified)
                || (length != sLastLength)
                || (Math.abs(System.currentTimeMillis() - modified) < 2000L);
        if (maybeStale) {
            long crc = computeCrc32(file);
            if (modified != sLastModified || length != sLastLength || crc != sLastCrc32) {
                Properties fresh = new Properties();
                try (FileInputStream in = new FileInputStream(file)) {
                    fresh.load(in);
                    sCache = fresh;
                    sLastModified = modified;
                    sLastLength = length;
                    sLastCrc32 = crc;
                } catch (IOException e) {
                    Slog.w(TAG, "Failed to read app policies", e);
                }
            }
        }
        return sCache;
    }

    private static void writeLocked(Properties props) {
        File file = BEnvironment.getAppPolicyConf();
        File dir = file.getParentFile();
        if (dir != null && !dir.exists()) {
            dir.mkdirs();
        }
        File tmp = new File(dir, file.getName() + ".tmp");
        try (FileOutputStream out = new FileOutputStream(tmp)) {
            props.store(out, "CloneSpace per-app policies");
        } catch (IOException e) {
            Slog.w(TAG, "Failed to write temp app policies", e);
            return;
        }
        if (!tmp.renameTo(file)) {
            try (FileOutputStream out = new FileOutputStream(file)) {
                props.store(out, "CloneSpace per-app policies");
            } catch (IOException e) {
                Slog.w(TAG, "Failed to write app policies", e);
            }
            tmp.delete();
        }
        sCache = props;
        sLastModified = file.lastModified();
        sLastLength = file.length();
        sLastCrc32 = computeCrc32(file);
    }

    private static boolean getBoolean(int userId, String pkg, String key, boolean def) {
        if (pkg == null || pkg.isEmpty()) return def;
        synchronized (LOCK) {
            String val = readLocked().getProperty(prefix(userId, pkg) + key);
            return val == null ? def : Boolean.parseBoolean(val);
        }
    }

    private static void putValue(int userId, String pkg, String key, String value) {
        if (pkg == null || pkg.isEmpty()) return;
        synchronized (LOCK) {
            Properties props = (Properties) readLocked().clone();
            props.setProperty(prefix(userId, pkg) + key, value);
            writeLocked(props);
        }
    }

    public static boolean isNotificationMuted(int userId, String packageName) {
        return getBoolean(userId, packageName, KEY_NOTIF_MUTED, false);
    }

    public static void setNotificationMuted(int userId, String packageName, boolean muted) {
        putValue(userId, packageName, KEY_NOTIF_MUTED, String.valueOf(muted));
    }

    public static boolean isVirtualSdcardEnabled(int userId, String packageName) {
        return getBoolean(userId, packageName, KEY_VIRTUAL_SDCARD, true);
    }

    public static void setVirtualSdcardEnabled(int userId, String packageName, boolean enabled) {
        putValue(userId, packageName, KEY_VIRTUAL_SDCARD, String.valueOf(enabled));
    }

    public static boolean isBackgroundRunAllowed(int userId, String packageName) {
        return getBoolean(userId, packageName, KEY_ALLOW_BG_RUN, true);
    }

    public static void setBackgroundRunAllowed(int userId, String packageName, boolean allowed) {
        putValue(userId, packageName, KEY_ALLOW_BG_RUN, String.valueOf(allowed));
    }

    public static boolean isHideVpnEnabled(int userId, String packageName) {
        return getBoolean(userId, packageName, KEY_HIDE_VPN, false);
    }

    public static void setHideVpnEnabled(int userId, String packageName, boolean enabled) {
        putValue(userId, packageName, KEY_HIDE_VPN, String.valueOf(enabled));
    }

    public static float getLocationRadiusMeters(int userId, String packageName) {
        if (packageName == null || packageName.isEmpty()) return 0f;
        synchronized (LOCK) {
            String val = readLocked().getProperty(prefix(userId, packageName) + KEY_LOC_RADIUS);
            if (val == null) return 0f;
            try {
                return Math.max(0f, Float.parseFloat(val));
            } catch (NumberFormatException e) {
                return 0f;
            }
        }
    }

    public static void setLocationRadiusMeters(int userId, String packageName, float radiusMeters) {
        putValue(userId, packageName, KEY_LOC_RADIUS, String.valueOf(Math.max(0f, radiusMeters)));
    }

    public static int getLocationMoveMode(int userId, String packageName) {
        if (packageName == null || packageName.isEmpty()) return MOVE_STATIC;
        synchronized (LOCK) {
            String val = readLocked().getProperty(prefix(userId, packageName) + KEY_LOC_MOVE_MODE);
            if (val == null) return MOVE_STATIC;
            try {
                int mode = Integer.parseInt(val);
                return (mode >= MOVE_STATIC && mode <= MOVE_DRIVE) ? mode : MOVE_STATIC;
            } catch (NumberFormatException e) {
                return MOVE_STATIC;
            }
        }
    }

    public static void setLocationMoveMode(int userId, String packageName, int mode) {
        int clamped = (mode >= MOVE_STATIC && mode <= MOVE_DRIVE) ? mode : MOVE_STATIC;
        putValue(userId, packageName, KEY_LOC_MOVE_MODE, String.valueOf(clamped));
    }

    public static void clearApp(int userId, String packageName) {
        if (packageName == null || packageName.isEmpty()) return;
        String p = prefix(userId, packageName);
        synchronized (LOCK) {
            Properties props = (Properties) readLocked().clone();
            List<String> toRemove = new ArrayList<>();
            for (String key : props.stringPropertyNames()) {
                if (key.startsWith(p)) {
                    toRemove.add(key);
                }
            }
            if (!toRemove.isEmpty()) {
                for (String k : toRemove) {
                    props.remove(k);
                }
                writeLocked(props);
            }
        }
    }

    public static void clearUser(int userId) {
        String p = userId + ".";
        synchronized (LOCK) {
            Properties props = (Properties) readLocked().clone();
            List<String> toRemove = new ArrayList<>();
            for (String key : props.stringPropertyNames()) {
                if (key.startsWith(p)) {
                    toRemove.add(key);
                }
            }
            if (!toRemove.isEmpty()) {
                for (String k : toRemove) {
                    props.remove(k);
                }
                writeLocked(props);
            }
        }
    }
}
