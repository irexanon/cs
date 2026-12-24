package com.aiyakuaile.clonespace.engine.core.device;

import android.os.Build;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.ConcurrentHashMap;

import com.aiyakuaile.clonespace.engine.CloneSpaceCore;
import com.aiyakuaile.clonespace.engine.app.BActivityThread;
import com.aiyakuaile.clonespace.engine.core.NativeCore;
import com.aiyakuaile.clonespace.engine.core.env.BEnvironment;
import com.aiyakuaile.clonespace.engine.utils.Slog;

/**
 * Owns the per-space {@link DeviceProfile}: one profile file per space in
 * the engine system directory, generated on first use (space creation or
 * first guest launch after upgrade), stable across launches, deleted with
 * the space, and applied to guest processes only.
 */
public class DeviceProfileManager {
    private static final String TAG = "DeviceProfileManager";

    private static final class FileStamp {
        final long mtime;
        final long length;
        final long crc32;

        FileStamp(long mtime, long length, long crc32) {
            this.mtime = mtime;
            this.length = length;
            this.crc32 = crc32;
        }

        boolean matches(long mtime, long length, long crc32) {
            return this.mtime == mtime && this.length == length && this.crc32 == crc32;
        }
    }

    private static final Map<Integer, DeviceProfile> CACHE = new ConcurrentHashMap<>();
    private static final Map<Integer, FileStamp> CACHE_STAMP = new ConcurrentHashMap<>();
    private static final Map<String, DeviceProfile> APP_CACHE = new ConcurrentHashMap<>();
    private static final Map<String, FileStamp> APP_CACHE_STAMP = new ConcurrentHashMap<>();
    private static volatile boolean sAppliedToProcess;

    private static String appKey(int userId, String packageName) {
        return userId + ":" + packageName;
    }

    private static long computeCrc32(File file) {
        if (!file.exists()) {
            return -1L;
        }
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

    private static boolean isStampFresh(File file, FileStamp stamp) {
        if (stamp == null || !file.exists()) {
            return false;
        }
        long mtime = file.lastModified();
        long len = file.length();
        if (mtime <= 0 || mtime != stamp.mtime || len != stamp.length) {
            return false;
        }
        if (Math.abs(System.currentTimeMillis() - mtime) < 2000L) {
            return computeCrc32(file) == stamp.crc32;
        }
        return true;
    }

    private static FileStamp currentStamp(File file) {
        if (!file.exists()) {
            return null;
        }
        return new FileStamp(file.lastModified(), file.length(), computeCrc32(file));
    }

    public static DeviceProfile getOrCreate(int userId) {
        File file = BEnvironment.getDeviceProfileConf(userId);
        DeviceProfile cached = CACHE.get(userId);
        FileStamp cachedStamp = CACHE_STAMP.get(userId);
        if (cached != null && isStampFresh(file, cachedStamp)) {
            return cached;
        }
        synchronized (DeviceProfileManager.class) {
            cached = CACHE.get(userId);
            cachedStamp = CACHE_STAMP.get(userId);
            if (cached != null && isStampFresh(file, cachedStamp)) {
                return cached;
            }
            DeviceProfile profile = loadFromFile(file, "space " + userId);
            if (profile != null) {
                DeviceProfile.applySystemVersion(profile);
            }
            if (profile == null) {
                profile = DeviceProfile.generate();
                saveToFile(file, profile, "CloneSpace device profile for space " + userId);
                Slog.d(TAG, "Generated device profile for space " + userId + ": " + profile.displayModel());
            }
            CACHE.put(userId, profile);
            FileStamp stamp = currentStamp(file);
            if (stamp != null) {
                CACHE_STAMP.put(userId, stamp);
            }
            return profile;
        }
    }

    /** Returns the per-app device profile if customized, otherwise falls back to the space profile. */
    public static DeviceProfile getOrCreate(int userId, String packageName) {
        if (packageName == null || packageName.isEmpty()) {
            return getOrCreate(userId);
        }
        File file = BEnvironment.getAppDeviceProfileConf(userId, packageName);
        String key = appKey(userId, packageName);
        if (!file.exists()) {
            APP_CACHE.remove(key);
            APP_CACHE_STAMP.remove(key);
            return getOrCreate(userId);
        }
        DeviceProfile cached = APP_CACHE.get(key);
        FileStamp cachedStamp = APP_CACHE_STAMP.get(key);
        if (cached != null && isStampFresh(file, cachedStamp)) {
            return cached;
        }
        synchronized (DeviceProfileManager.class) {
            if (!file.exists()) {
                APP_CACHE.remove(key);
                APP_CACHE_STAMP.remove(key);
                return getOrCreate(userId);
            }
            cached = APP_CACHE.get(key);
            cachedStamp = APP_CACHE_STAMP.get(key);
            if (cached != null && isStampFresh(file, cachedStamp)) {
                return cached;
            }
            DeviceProfile profile = loadFromFile(file, "app " + packageName + " user " + userId);
            if (profile != null) {
                DeviceProfile.applySystemVersion(profile);
                APP_CACHE.put(key, profile);
                FileStamp stamp = currentStamp(file);
                if (stamp != null) {
                    APP_CACHE_STAMP.put(key, stamp);
                }
                return profile;
            }
            return getOrCreate(userId);
        }
    }

    public static boolean hasAppOverride(int userId, String packageName) {
        if (packageName == null || packageName.isEmpty()) {
            return false;
        }
        return BEnvironment.getAppDeviceProfileConf(userId, packageName).exists();
    }

    /** Profile of the app (or space fallback) this guest process belongs to. */
    public static DeviceProfile current() {
        int userId = BActivityThread.getUserId();
        String pkg = BActivityThread.getAppPackageName();
        if (pkg != null && !pkg.isEmpty()) {
            return getOrCreate(userId, pkg);
        }
        return getOrCreate(userId);
    }

    public static DeviceProfile regenerate(int userId) {
        synchronized (DeviceProfileManager.class) {
            DeviceProfile profile = DeviceProfile.generate();
            saveSpaceProfile(userId, profile);
            Slog.d(TAG, "Regenerated device profile for space " + userId + ": " + profile.displayModel());
            return profile;
        }
    }

    public static DeviceProfile regenerate(int userId, String packageName) {
        if (packageName == null || packageName.isEmpty()) {
            return regenerate(userId);
        }
        synchronized (DeviceProfileManager.class) {
            DeviceProfile profile = DeviceProfile.generate();
            saveAppProfile(userId, packageName, profile);
            Slog.d(TAG, "Regenerated device profile for " + packageName + " in space " + userId + ": " + profile.displayModel());
            return profile;
        }
    }

    /** Regenerate with a user-chosen catalog model (new identifiers). */
    public static DeviceProfile setModel(int userId, int catalogIndex) {
        synchronized (DeviceProfileManager.class) {
            DeviceProfile profile = DeviceProfile.generate(catalogIndex);
            saveSpaceProfile(userId, profile);
            Slog.d(TAG, "Set device profile model for space " + userId + ": " + profile.displayModel());
            return profile;
        }
    }

    public static DeviceProfile setModel(int userId, String packageName, int catalogIndex) {
        if (packageName == null || packageName.isEmpty()) {
            return setModel(userId, catalogIndex);
        }
        synchronized (DeviceProfileManager.class) {
            DeviceProfile profile = DeviceProfile.generate(catalogIndex);
            saveAppProfile(userId, packageName, profile);
            return profile;
        }
    }

    public static void saveSpaceProfile(int userId, DeviceProfile profile) {
        synchronized (DeviceProfileManager.class) {
            DeviceProfile.applySystemVersion(profile);
            File file = BEnvironment.getDeviceProfileConf(userId);
            saveToFile(file, profile, "CloneSpace device profile for space " + userId);
            CACHE.put(userId, profile);
            FileStamp stamp = currentStamp(file);
            if (stamp != null) {
                CACHE_STAMP.put(userId, stamp);
            } else {
                CACHE_STAMP.remove(userId);
            }
        }
    }

    public static void saveAppProfile(int userId, String packageName, DeviceProfile profile) {
        if (packageName == null || packageName.isEmpty()) {
            saveSpaceProfile(userId, profile);
            return;
        }
        synchronized (DeviceProfileManager.class) {
            DeviceProfile.applySystemVersion(profile);
            File file = BEnvironment.getAppDeviceProfileConf(userId, packageName);
            saveToFile(file, profile, "CloneSpace device profile for " + packageName + " (space " + userId + ")");
            String key = appKey(userId, packageName);
            APP_CACHE.put(key, profile);
            FileStamp stamp = currentStamp(file);
            if (stamp != null) {
                APP_CACHE_STAMP.put(key, stamp);
            } else {
                APP_CACHE_STAMP.remove(key);
            }
        }
    }

    public static void deleteAppProfile(int userId, String packageName) {
        if (packageName == null || packageName.isEmpty()) {
            return;
        }
        synchronized (DeviceProfileManager.class) {
            String key = appKey(userId, packageName);
            APP_CACHE.remove(key);
            APP_CACHE_STAMP.remove(key);
            File file = BEnvironment.getAppDeviceProfileConf(userId, packageName);
            if (file.exists() && !file.delete()) {
                Slog.w(TAG, "Failed to delete device profile for " + packageName + " in space " + userId);
            }
        }
    }

    public static void delete(int userId) {
        synchronized (DeviceProfileManager.class) {
            CACHE.remove(userId);
            CACHE_STAMP.remove(userId);
            File file = BEnvironment.getDeviceProfileConf(userId);
            if (file.exists() && !file.delete()) {
                Slog.w(TAG, "Failed to delete device profile for space " + userId);
            }
            String appPrefix = "device-profile-" + userId + "-";
            File systemDir = BEnvironment.getSystemDir();
            File[] files = systemDir.listFiles();
            if (files != null) {
                for (File f : files) {
                    if (f.getName().startsWith(appPrefix) && f.getName().endsWith(".conf")) {
                        f.delete();
                    }
                }
            }
            String cachePrefix = userId + ":";
            APP_CACHE.keySet().removeIf(k -> k.startsWith(cachePrefix));
            APP_CACHE_STAMP.keySet().removeIf(k -> k.startsWith(cachePrefix));
        }
    }

    private static DeviceProfile loadFromFile(File file, String label) {
        if (!file.exists()) {
            return null;
        }
        Properties properties = new Properties();
        try (FileInputStream in = new FileInputStream(file)) {
            properties.load(in);
        } catch (IOException e) {
            Slog.w(TAG, "Failed to load device profile for " + label, e);
            return null;
        }
        return DeviceProfile.fromProperties(properties);
    }

    private static void saveToFile(File file, DeviceProfile profile, String comment) {
        File dir = file.getParentFile();
        if (dir != null && !dir.exists()) {
            dir.mkdirs();
        }
        File tmp = new File(dir, file.getName() + ".tmp");
        try (FileOutputStream out = new FileOutputStream(tmp)) {
            profile.toProperties().store(out, comment);
        } catch (IOException e) {
            Slog.w(TAG, "Failed to save device profile: " + file.getName(), e);
            return;
        }
        if (!tmp.renameTo(file)) {
            // rename can fail across filesystems; fall back to direct write
            try (FileOutputStream out = new FileOutputStream(file)) {
                profile.toProperties().store(out, comment);
            } catch (IOException e) {
                Slog.w(TAG, "Failed to save device profile: " + file.getName(), e);
            }
            tmp.delete();
        }
    }

    /**
     * Apply the current space's profile to this guest process: Build.*
     * static fields for Java readers and the native property hook for
     * SystemProperties / __system_property_get readers. Idempotent; must
     * only be called in guest (BAppClient) processes so the host app keeps
     * seeing the real device.
     */
    public static void applyToCurrentProcess() {
        if (sAppliedToProcess) {
            return;
        }
        if (!CloneSpaceCore.get().isBlackProcess()) {
            return;
        }
        synchronized (DeviceProfileManager.class) {
            if (sAppliedToProcess) {
                return;
            }
            DeviceProfile profile = current();
            applyBuildFields(profile);
            applyNativeProperties(profile);
            sAppliedToProcess = true;
            Slog.d(TAG, "Applied device profile " + profile.displayModel()
                    + " to space " + BActivityThread.getUserId());
        }
    }

    private static void applyBuildFields(DeviceProfile profile) {
        setBuildField("BRAND", profile.brand);
        setBuildField("MANUFACTURER", profile.manufacturer);
        setBuildField("MODEL", profile.model);
        setBuildField("DEVICE", profile.device);
        setBuildField("PRODUCT", profile.product);
        setBuildField("BOARD", profile.board);
        setBuildField("HARDWARE", profile.hardware);
        setBuildField("FINGERPRINT", profile.fingerprint);
        setBuildField("ID", profile.buildId);
        setBuildField("DISPLAY", profile.display);
        setBuildField("SERIAL", profile.serial);
        setBuildField("TYPE", "user");
        setBuildField("TAGS", "release-keys");
        try {
            Class<?> versionClass = Class.forName("android.os.Build$VERSION");
            setStaticField(versionClass, "RELEASE", profile.release);
            setStaticField(versionClass, "SDK_INT", profile.sdk);
            setStaticField(versionClass, "SECURITY_PATCH", profile.securityPatch);
        } catch (Throwable e) {
            Slog.w(TAG, "Failed to apply Build.VERSION fields", e);
        }
    }

    private static void setBuildField(String name, String value) {
        if (value == null || value.isEmpty()) {
            return;
        }
        try {
            setStaticField(Build.class, name, value);
        } catch (Throwable e) {
            Slog.w(TAG, "Failed to set Build." + name, e);
        }
    }

    private static void setStaticField(Class<?> clazz, String name, Object value) throws Exception {
        Field field = clazz.getDeclaredField(name);
        field.setAccessible(true);
        try {
            Field modifiers = Field.class.getDeclaredField("modifiers");
            modifiers.setAccessible(true);
            modifiers.setInt(field, field.getModifiers() & ~Modifier.FINAL);
        } catch (Throwable ignored) {
            // ART usually allows setAccessible + set on static finals anyway
        }
        field.set(null, value);
    }

    private static void applyNativeProperties(DeviceProfile profile) {
        try {
            Map<String, String> props = profile.systemProperties();
            String[] keys = props.keySet().toArray(new String[0]);
            String[] values = new String[keys.length];
            for (int i = 0; i < keys.length; i++) {
                values[i] = props.get(keys[i]);
            }
            NativeCore.setSpoofedProperties(keys, values);
        } catch (Throwable e) {
            Slog.w(TAG, "Failed to apply native spoofed properties", e);
        }
    }
}
