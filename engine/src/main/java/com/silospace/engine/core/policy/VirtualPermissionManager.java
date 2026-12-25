package com.silospace.engine.core.policy;

import android.Manifest;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.zip.CRC32;

import com.silospace.engine.CloneSpaceCore;
import com.silospace.engine.core.env.BEnvironment;
import com.silospace.engine.utils.Slog;

/**
 * Cross-process persistent store for per-(userId, packageName) virtual runtime
 * permission decisions.
 *
 * Uses an atomic {@link Properties} file under {@link BEnvironment#getSystemDir()}
 * with mtime + length + CRC32 invalidation so host UI (:app), engine (:engine),
 * and cloned app processes (:pN) observe permission toggles immediately without
 * AIDL schema changes.
 *
 * Semantics:
 * - {@link #STATE_UNSET}: No explicit override recorded; declared permissions
 *   default to granted so existing clones keep functioning seamlessly.
 * - {@link #STATE_GRANTED}: Explicitly allowed for this clone.
 * - {@link #STATE_DENIED}: Explicitly blocked for this clone; enforced
 *   authoritatively across IPermissionManagerProxy, IPackageManagerProxy,
 *   IActivityManagerProxy, and IAppOpsManagerProxy.
 */
public final class VirtualPermissionManager {
    private static final String TAG = "VirtualPermMgr";

    public static final int STATE_DENIED = -1;
    public static final int STATE_UNSET = 0;
    public static final int STATE_GRANTED = 1;

    public static final String GROUP_CAMERA = "camera";
    public static final String GROUP_MICROPHONE = "microphone";
    public static final String GROUP_LOCATION = "location";
    public static final String GROUP_STORAGE = "storage";
    public static final String GROUP_CONTACTS = "contacts";
    public static final String GROUP_PHONE = "phone";
    public static final String GROUP_SMS = "sms";
    public static final String GROUP_NOTIFICATIONS = "notifications";
    public static final String GROUP_NEARBY = "nearby";
    public static final String GROUP_SENSORS = "sensors";
    public static final String GROUP_CALENDAR = "calendar";

    public static final class PermissionEntry {
        public final String permission;
        public final String group;
        public final boolean granted;

        public PermissionEntry(String permission, String group, boolean granted) {
            this.permission = permission;
            this.group = group;
            this.granted = granted;
        }
    }

    private static final Map<String, String> DANGEROUS_PERMISSIONS = new LinkedHashMap<>();
    private static final Map<String, String> APP_OP_TO_PERMISSION = new LinkedHashMap<>();

    static {
        // Camera
        reg(Manifest.permission.CAMERA, GROUP_CAMERA);

        // Microphone
        reg(Manifest.permission.RECORD_AUDIO, GROUP_MICROPHONE);

        // Location
        reg(Manifest.permission.ACCESS_FINE_LOCATION, GROUP_LOCATION);
        reg(Manifest.permission.ACCESS_COARSE_LOCATION, GROUP_LOCATION);
        reg("android.permission.ACCESS_BACKGROUND_LOCATION", GROUP_LOCATION);

        // Storage & Media
        reg("android.permission.READ_MEDIA_IMAGES", GROUP_STORAGE);
        reg("android.permission.READ_MEDIA_VIDEO", GROUP_STORAGE);
        reg("android.permission.READ_MEDIA_AUDIO", GROUP_STORAGE);
        reg("android.permission.READ_MEDIA_VISUAL_USER_SELECTED", GROUP_STORAGE);
        reg("android.permission.ACCESS_MEDIA_LOCATION", GROUP_STORAGE);
        reg(Manifest.permission.READ_EXTERNAL_STORAGE, GROUP_STORAGE);
        reg(Manifest.permission.WRITE_EXTERNAL_STORAGE, GROUP_STORAGE);

        // Notifications (Android 13+)
        reg("android.permission.POST_NOTIFICATIONS", GROUP_NOTIFICATIONS);

        // Contacts
        reg(Manifest.permission.READ_CONTACTS, GROUP_CONTACTS);
        reg(Manifest.permission.WRITE_CONTACTS, GROUP_CONTACTS);
        reg(Manifest.permission.GET_ACCOUNTS, GROUP_CONTACTS);

        // Phone & Call Log
        reg(Manifest.permission.READ_PHONE_STATE, GROUP_PHONE);
        reg(Manifest.permission.READ_PHONE_NUMBERS, GROUP_PHONE);
        reg(Manifest.permission.CALL_PHONE, GROUP_PHONE);
        reg(Manifest.permission.ANSWER_PHONE_CALLS, GROUP_PHONE);
        reg(Manifest.permission.READ_CALL_LOG, GROUP_PHONE);
        reg(Manifest.permission.WRITE_CALL_LOG, GROUP_PHONE);
        reg(Manifest.permission.ADD_VOICEMAIL, GROUP_PHONE);
        reg(Manifest.permission.USE_SIP, GROUP_PHONE);
        reg(Manifest.permission.PROCESS_OUTGOING_CALLS, GROUP_PHONE);

        // SMS
        reg(Manifest.permission.SEND_SMS, GROUP_SMS);
        reg(Manifest.permission.RECEIVE_SMS, GROUP_SMS);
        reg(Manifest.permission.READ_SMS, GROUP_SMS);
        reg(Manifest.permission.RECEIVE_WAP_PUSH, GROUP_SMS);
        reg(Manifest.permission.RECEIVE_MMS, GROUP_SMS);

        // Nearby & Bluetooth (Android 12/13+)
        reg("android.permission.BLUETOOTH_SCAN", GROUP_NEARBY);
        reg("android.permission.BLUETOOTH_CONNECT", GROUP_NEARBY);
        reg("android.permission.BLUETOOTH_ADVERTISE", GROUP_NEARBY);
        reg("android.permission.NEARBY_WIFI_DEVICES", GROUP_NEARBY);

        // Sensors & Activity
        reg(Manifest.permission.BODY_SENSORS, GROUP_SENSORS);
        reg("android.permission.BODY_SENSORS_BACKGROUND", GROUP_SENSORS);
        reg("android.permission.ACTIVITY_RECOGNITION", GROUP_SENSORS);

        // Calendar
        reg(Manifest.permission.READ_CALENDAR, GROUP_CALENDAR);
        reg(Manifest.permission.WRITE_CALENDAR, GROUP_CALENDAR);

        // AppOps public name -> runtime permission mapping
        APP_OP_TO_PERMISSION.put("CAMERA", Manifest.permission.CAMERA);
        APP_OP_TO_PERMISSION.put("RECORD_AUDIO", Manifest.permission.RECORD_AUDIO);
        APP_OP_TO_PERMISSION.put("PHONE_CALL_MICROPHONE", Manifest.permission.RECORD_AUDIO);
        APP_OP_TO_PERMISSION.put("FINE_LOCATION", Manifest.permission.ACCESS_FINE_LOCATION);
        APP_OP_TO_PERMISSION.put("COARSE_LOCATION", Manifest.permission.ACCESS_COARSE_LOCATION);
        APP_OP_TO_PERMISSION.put("GPS", Manifest.permission.ACCESS_FINE_LOCATION);
        APP_OP_TO_PERMISSION.put("MONITOR_LOCATION", Manifest.permission.ACCESS_FINE_LOCATION);
        APP_OP_TO_PERMISSION.put("MONITOR_HIGH_POWER_LOCATION", Manifest.permission.ACCESS_FINE_LOCATION);
        APP_OP_TO_PERMISSION.put("READ_CONTACTS", Manifest.permission.READ_CONTACTS);
        APP_OP_TO_PERMISSION.put("WRITE_CONTACTS", Manifest.permission.WRITE_CONTACTS);
        APP_OP_TO_PERMISSION.put("READ_CALENDAR", Manifest.permission.READ_CALENDAR);
        APP_OP_TO_PERMISSION.put("WRITE_CALENDAR", Manifest.permission.WRITE_CALENDAR);
        APP_OP_TO_PERMISSION.put("READ_CALL_LOG", Manifest.permission.READ_CALL_LOG);
        APP_OP_TO_PERMISSION.put("WRITE_CALL_LOG", Manifest.permission.WRITE_CALL_LOG);
        APP_OP_TO_PERMISSION.put("READ_PHONE_STATE", Manifest.permission.READ_PHONE_STATE);
        APP_OP_TO_PERMISSION.put("READ_PHONE_NUMBERS", Manifest.permission.READ_PHONE_NUMBERS);
        APP_OP_TO_PERMISSION.put("CALL_PHONE", Manifest.permission.CALL_PHONE);
        APP_OP_TO_PERMISSION.put("ANSWER_PHONE_CALLS", Manifest.permission.ANSWER_PHONE_CALLS);
        APP_OP_TO_PERMISSION.put("READ_SMS", Manifest.permission.READ_SMS);
        APP_OP_TO_PERMISSION.put("SEND_SMS", Manifest.permission.SEND_SMS);
        APP_OP_TO_PERMISSION.put("RECEIVE_SMS", Manifest.permission.RECEIVE_SMS);
        APP_OP_TO_PERMISSION.put("RECEIVE_MMS", Manifest.permission.RECEIVE_MMS);
        APP_OP_TO_PERMISSION.put("READ_EXTERNAL_STORAGE", Manifest.permission.READ_EXTERNAL_STORAGE);
        APP_OP_TO_PERMISSION.put("WRITE_EXTERNAL_STORAGE", Manifest.permission.WRITE_EXTERNAL_STORAGE);
        APP_OP_TO_PERMISSION.put("READ_MEDIA_IMAGES", "android.permission.READ_MEDIA_IMAGES");
        APP_OP_TO_PERMISSION.put("READ_MEDIA_VIDEO", "android.permission.READ_MEDIA_VIDEO");
        APP_OP_TO_PERMISSION.put("READ_MEDIA_AUDIO", "android.permission.READ_MEDIA_AUDIO");
        APP_OP_TO_PERMISSION.put("ACCESS_MEDIA_LOCATION", "android.permission.ACCESS_MEDIA_LOCATION");
        APP_OP_TO_PERMISSION.put("POST_NOTIFICATION", "android.permission.POST_NOTIFICATIONS");
        APP_OP_TO_PERMISSION.put("POST_NOTIFICATIONS", "android.permission.POST_NOTIFICATIONS");
        APP_OP_TO_PERMISSION.put("BODY_SENSORS", Manifest.permission.BODY_SENSORS);
        APP_OP_TO_PERMISSION.put("ACTIVITY_RECOGNITION", "android.permission.ACTIVITY_RECOGNITION");
        APP_OP_TO_PERMISSION.put("BLUETOOTH_SCAN", "android.permission.BLUETOOTH_SCAN");
        APP_OP_TO_PERMISSION.put("BLUETOOTH_CONNECT", "android.permission.BLUETOOTH_CONNECT");
        APP_OP_TO_PERMISSION.put("BLUETOOTH_ADVERTISE", "android.permission.BLUETOOTH_ADVERTISE");
        APP_OP_TO_PERMISSION.put("NEARBY_WIFI_DEVICES", "android.permission.NEARBY_WIFI_DEVICES");
    }

    private static void reg(String permission, String group) {
        DANGEROUS_PERMISSIONS.put(permission, group);
    }

    private static final Object LOCK = new Object();
    private static Properties sCache = new Properties();
    private static long sLastModified = -1L;
    private static long sLastLength = -1L;
    private static long sLastCrc32 = -1L;

    private VirtualPermissionManager() {
    }

    public static boolean isRuntimeDangerousPermission(String permission) {
        return permission != null && DANGEROUS_PERMISSIONS.containsKey(permission);
    }

    public static String getPermissionGroup(String permission) {
        if (permission == null) return null;
        return DANGEROUS_PERMISSIONS.get(permission);
    }

    /**
     * Maps an AppOps op name (e.g. {@code android:camera}, {@code RECORD_AUDIO})
     * to its corresponding Android runtime permission, or {@code null}.
     */
    public static String mapAppOpToPermission(String opPublicName) {
        if (opPublicName == null || opPublicName.isEmpty()) return null;
        String normalized = opPublicName;
        int colon = normalized.lastIndexOf(':');
        if (colon >= 0 && colon + 1 < normalized.length()) {
            normalized = normalized.substring(colon + 1);
        }
        normalized = normalized.toUpperCase(Locale.ROOT);
        String direct = APP_OP_TO_PERMISSION.get(normalized);
        if (direct != null) return direct;
        for (Map.Entry<String, String> entry : APP_OP_TO_PERMISSION.entrySet()) {
            if (normalized.equals(entry.getKey())) {
                return entry.getValue();
            }
        }
        return null;
    }

    private static String key(int userId, String packageName, String permission) {
        return userId + "|" + (packageName == null ? "" : packageName) + "|" + permission;
    }

    private static String appPrefix(int userId, String packageName) {
        return userId + "|" + (packageName == null ? "" : packageName) + "|";
    }

    private static long computeCrc32(File file) {
        CRC32 crc = new CRC32();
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
        File file = BEnvironment.getAppPermissionsConf();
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
                    Slog.w(TAG, "Failed to read virtual permissions", e);
                }
            }
        }
        return sCache;
    }

    private static void writeLocked(Properties props) {
        File file = BEnvironment.getAppPermissionsConf();
        File dir = file.getParentFile();
        if (dir != null && !dir.exists()) {
            dir.mkdirs();
        }
        File tmp = new File(dir, file.getName() + ".tmp");
        try (FileOutputStream out = new FileOutputStream(tmp)) {
            props.store(out, "SiloSpace per-app virtual runtime permissions");
        } catch (IOException e) {
            Slog.w(TAG, "Failed to write temp virtual permissions", e);
            return;
        }
        if (!tmp.renameTo(file)) {
            try (FileOutputStream out = new FileOutputStream(file)) {
                props.store(out, "SiloSpace per-app virtual runtime permissions");
            } catch (IOException e) {
                Slog.w(TAG, "Failed to write virtual permissions", e);
            }
            tmp.delete();
        }
        sCache = props;
        sLastModified = file.lastModified();
        sLastLength = file.length();
        sLastCrc32 = computeCrc32(file);
    }

    public static int getPermissionState(int userId, String packageName, String permission) {
        if (packageName == null || packageName.isEmpty() || permission == null || permission.isEmpty()) {
            return STATE_UNSET;
        }
        synchronized (LOCK) {
            String val = readLocked().getProperty(key(userId, packageName, permission));
            if (val == null) return STATE_UNSET;
            if ("0".equals(val) || "false".equalsIgnoreCase(val) || "denied".equalsIgnoreCase(val)) {
                return STATE_DENIED;
            }
            if ("1".equals(val) || "true".equalsIgnoreCase(val) || "granted".equalsIgnoreCase(val)) {
                return STATE_GRANTED;
            }
            return STATE_UNSET;
        }
    }

    public static boolean isExplicitlyDenied(int userId, String packageName, String permission) {
        return getPermissionState(userId, packageName, permission) == STATE_DENIED;
    }

    public static boolean isPermissionGranted(int userId, String packageName, String permission) {
        return getPermissionState(userId, packageName, permission) != STATE_DENIED;
    }

    public static void setPermissionGranted(int userId, String packageName, String permission, boolean granted) {
        if (packageName == null || packageName.isEmpty() || permission == null || permission.isEmpty()) {
            return;
        }
        synchronized (LOCK) {
            Properties props = (Properties) readLocked().clone();
            props.setProperty(key(userId, packageName, permission), granted ? "1" : "0");
            writeLocked(props);
        }
    }

    public static void setPermissionsGranted(int userId, String packageName, List<String> permissions, boolean granted) {
        if (packageName == null || packageName.isEmpty() || permissions == null || permissions.isEmpty()) {
            return;
        }
        synchronized (LOCK) {
            Properties props = (Properties) readLocked().clone();
            String val = granted ? "1" : "0";
            for (String perm : permissions) {
                if (perm != null && !perm.isEmpty()) {
                    props.setProperty(key(userId, packageName, perm), val);
                }
            }
            writeLocked(props);
        }
    }

    public static void resetApp(int userId, String packageName) {
        if (packageName == null || packageName.isEmpty()) return;
        String prefix = appPrefix(userId, packageName);
        synchronized (LOCK) {
            Properties props = (Properties) readLocked().clone();
            List<String> toRemove = new ArrayList<>();
            for (String k : props.stringPropertyNames()) {
                if (k.startsWith(prefix)) {
                    toRemove.add(k);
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
        String prefix = userId + "|";
        synchronized (LOCK) {
            Properties props = (Properties) readLocked().clone();
            List<String> toRemove = new ArrayList<>();
            for (String k : props.stringPropertyNames()) {
                if (k.startsWith(prefix)) {
                    toRemove.add(k);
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

    /**
     * Returns all dangerous runtime permissions declared by the cloned package,
     * paired with their current virtual granted state.
     */
    public static List<PermissionEntry> getAppDangerousPermissions(int userId, String packageName) {
        if (packageName == null || packageName.isEmpty()) {
            return Collections.emptyList();
        }
        String[] requested = null;
        try {
            PackageInfo pi = CloneSpaceCore.getBPackageManager()
                    .getPackageInfo(packageName, PackageManager.GET_PERMISSIONS, userId);
            if (pi != null) {
                requested = pi.requestedPermissions;
            }
        } catch (Throwable t) {
            Slog.w(TAG, "Failed to query requestedPermissions for " + packageName, t);
        }
        if (requested == null || requested.length == 0) {
            return Collections.emptyList();
        }

        Set<String> declaredSet = new LinkedHashSet<>();
        for (String perm : requested) {
            if (perm != null && DANGEROUS_PERMISSIONS.containsKey(perm)) {
                declaredSet.add(perm);
            }
        }
        if (declaredSet.isEmpty()) {
            return Collections.emptyList();
        }

        // Preserve canonical group order from DANGEROUS_PERMISSIONS
        List<PermissionEntry> result = new ArrayList<>(declaredSet.size());
        for (Map.Entry<String, String> def : DANGEROUS_PERMISSIONS.entrySet()) {
            String perm = def.getKey();
            if (declaredSet.contains(perm)) {
                boolean granted = isPermissionGranted(userId, packageName, perm);
                result.add(new PermissionEntry(perm, def.getValue(), granted));
            }
        }
        return result;
    }

    /**
     * Returns a compact summary [grantedCount, totalCount] for the clone's
     * declared dangerous runtime permissions.
     */
    public static int[] getPermissionSummary(int userId, String packageName) {
        List<PermissionEntry> entries = getAppDangerousPermissions(userId, packageName);
        int granted = 0;
        for (PermissionEntry e : entries) {
            if (e.granted) granted++;
        }
        return new int[]{granted, entries.size()};
    }

    /**
     * Converts a permission constant like {@code android.permission.READ_MEDIA_IMAGES}
     * into a readable fallback label like {@code Read Media Images}.
     */
    public static String formatPermissionShortName(String permission) {
        if (permission == null) return "";
        int dot = permission.lastIndexOf('.');
        String raw = (dot >= 0 && dot + 1 < permission.length())
                ? permission.substring(dot + 1) : permission;
        String[] parts = raw.toLowerCase(Locale.ROOT).split("_");
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(Character.toUpperCase(p.charAt(0)));
            if (p.length() > 1) sb.append(p.substring(1));
        }
        return sb.toString();
    }
}
