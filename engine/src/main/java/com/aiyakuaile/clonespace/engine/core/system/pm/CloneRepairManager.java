package com.aiyakuaile.clonespace.engine.core.system.pm;

import android.content.pm.ApplicationInfo;

import java.io.File;
import java.util.List;

import com.aiyakuaile.clonespace.engine.CloneSpaceCore;
import com.aiyakuaile.clonespace.engine.core.env.BEnvironment;
import com.aiyakuaile.clonespace.engine.utils.NativeUtils;
import com.aiyakuaile.clonespace.engine.utils.Slog;

/**
 * One-Key Repair utility for cloned apps and spaces:
 *  1. Force-stops the clone process so files are not locked.
 *  2. Clears volatile caches (cache, code_cache, WebView cache, external cache, DE cache)
 *     while strictly preserving user databases, shared_prefs, and files.
 *  3. Ensures credential- and device-protected data directory trees exist.
 *  4. Re-applies setReadOnly() on base.apk and split_*.apk (fixing Android 14+ writable-DEX crashes).
 *  5. Re-extracts arm64 native .so libraries from base.apk and split APKs.
 */
public final class CloneRepairManager {
    private static final String TAG = "CloneRepairManager";

    public static final class RepairReport {
        public int appsRepaired;
        public long bytesCleared;
        public int apksFixed;
        public int libsExtracted;
    }

    private CloneRepairManager() {
    }

    public static RepairReport repairApp(String packageName, int userId) {
        RepairReport report = new RepairReport();
        if (packageName == null || packageName.isEmpty()) {
            return report;
        }
        try {
            CloneSpaceCore.get().stopPackage(packageName, userId);
        } catch (Throwable t) {
            Slog.w(TAG, "Failed to stop package before repair: " + packageName, t);
        }

        File dataDir = BEnvironment.getDataDir(packageName, userId);
        File deDir = BEnvironment.getDeDataDir(packageName, userId);
        File[] cacheDirs = new File[]{
                BEnvironment.getDataCacheDir(packageName, userId),
                new File(dataDir, "code_cache"),
                new File(dataDir, "app_webview/Cache"),
                new File(dataDir, "app_webview/Default/Cache"),
                new File(dataDir, "app_webview/Default/Code Cache"),
                BEnvironment.getExternalDataCacheDir(packageName, userId),
                new File(deDir, "cache"),
                new File(deDir, "code_cache")
        };
        for (File dir : cacheDirs) {
            report.bytesCleared += clearDirectoryContents(dir);
        }

        BEnvironment.ensureDataDirs(packageName, userId);

        File appDir = BEnvironment.getAppDir(packageName);
        File baseApk = BEnvironment.getBaseApkDir(packageName);
        if (baseApk.exists()) {
            if (baseApk.canWrite()) {
                baseApk.setReadOnly();
                report.apksFixed++;
            } else {
                baseApk.setReadOnly();
            }
            File libDir = BEnvironment.getAppLibDir(packageName);
            clearDirectoryContents(libDir);
            try {
                NativeUtils.copyNativeLib(baseApk, libDir);
            } catch (Throwable t) {
                Slog.w(TAG, "Failed to extract native libs from base.apk for " + packageName, t);
            }
            File[] children = appDir.listFiles();
            if (children != null) {
                for (File child : children) {
                    String name = child.getName();
                    if (name.startsWith("split_") && name.endsWith(".apk")) {
                        if (child.canWrite()) {
                            child.setReadOnly();
                            report.apksFixed++;
                        } else {
                            child.setReadOnly();
                        }
                        try {
                            NativeUtils.copyNativeLib(child, libDir);
                        } catch (Throwable t) {
                            Slog.w(TAG, "Failed to extract native libs from " + name + " for " + packageName, t);
                        }
                    }
                }
            }
            File[] extractedLibs = libDir.listFiles();
            if (extractedLibs != null) {
                for (File f : extractedLibs) {
                    if (f.isFile() && f.getName().endsWith(".so")) {
                        report.libsExtracted++;
                    }
                }
            }
        }
        report.appsRepaired = 1;
        return report;
    }

    public static RepairReport repairSpace(int userId) {
        RepairReport total = new RepairReport();
        List<ApplicationInfo> apps = CloneSpaceCore.get().getInstalledApplications(0, userId);
        if (apps == null || apps.isEmpty()) {
            return total;
        }
        for (ApplicationInfo app : apps) {
            if (app == null || app.packageName == null) continue;
            RepairReport single = repairApp(app.packageName, userId);
            total.appsRepaired += single.appsRepaired;
            total.bytesCleared += single.bytesCleared;
            total.apksFixed += single.apksFixed;
            total.libsExtracted += single.libsExtracted;
        }
        return total;
    }

    private static long clearDirectoryContents(File dir) {
        if (dir == null || !dir.exists() || !dir.isDirectory()) {
            return 0L;
        }
        long cleared = 0L;
        File[] children = dir.listFiles();
        if (children == null) {
            return 0L;
        }
        for (File child : children) {
            cleared += deleteRecursively(child);
        }
        return cleared;
    }

    private static long deleteRecursively(File file) {
        if (file == null || !file.exists()) {
            return 0L;
        }
        long size = 0L;
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) {
                    size += deleteRecursively(child);
                }
            }
            file.delete();
        } else {
            size = file.length();
            file.delete();
        }
        return size;
    }
}
