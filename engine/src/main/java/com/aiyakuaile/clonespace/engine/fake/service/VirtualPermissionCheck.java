package com.aiyakuaile.clonespace.engine.fake.service;

import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;

import com.aiyakuaile.clonespace.engine.CloneSpaceCore;
import com.aiyakuaile.clonespace.engine.app.BActivityThread;
import com.aiyakuaile.clonespace.engine.core.log.CloneLog;
import com.aiyakuaile.clonespace.engine.core.system.user.BUserHandle;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Permission checks for virtual guests.
 *
 * Every guest process shares the host/shell real uid, while the identity layer
 * answers virtual uids (10001, 10002, ...) from PackageInfo and Binder.getCallingUid.
 * Answering permission checks for in-space packages from their requested permission list
 * avoids forwarding nonexistent virtual UIDs or mismatched host/guest package names to
 * the real system service.
 */
final class VirtualPermissionCheck {
    private VirtualPermissionCheck() {
    }

    private static final long CACHE_MS = 30_000;
    private static volatile long sPackageCacheAt;
    private static volatile long sRequestedCacheAt;
    private static volatile Map<Integer, String> sPackageByAppId;
    private static volatile Map<String, Set<String>> sRequestedByPackage;
    private static final Set<String> sCrumbKeys = new HashSet<>();

    /** Granted/denied for an in-space package, null if not in space. */
    static Integer checkByPackage(String permission, String packageName) {
        if (permission == null || packageName == null) return null;
        try {
            if (!CloneSpaceCore.getBPackageManager()
                    .isInstalled(packageName, BActivityThread.getUserId())) {
                return null;
            }
            Set<String> requested = requestedPermissions(packageName);
            if (requested == null) return null;
            boolean granted = requested.contains(permission);
            crumbOnce(permission, packageName, granted);
            return granted
                    ? PackageManager.PERMISSION_GRANTED
                    : PackageManager.PERMISSION_DENIED;
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** Granted/denied for a virtual uid, null if not a guest uid. */
    static Integer checkByUid(String permission, int uid) {
        if (permission == null || uid < 0) return null;
        try {
            String packageName = packageByAppId().get(BUserHandle.getAppId(uid));
            if (packageName == null) return null;
            return checkByPackage(permission, packageName);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Set<String> requestedPermissions(String packageName) {
        long now = System.currentTimeMillis();
        Map<String, Set<String>> cached = sRequestedByPackage;
        if (cached != null && now - sRequestedCacheAt < CACHE_MS
                && cached.containsKey(packageName)) {
            return cached.get(packageName);
        }
        PackageInfo pi = CloneSpaceCore.getBPackageManager().getPackageInfo(
                packageName, PackageManager.GET_PERMISSIONS,
                BActivityThread.getUserId());
        if (pi == null) return null;
        Set<String> set = new HashSet<>();
        if (pi.requestedPermissions != null) {
            for (String requested : pi.requestedPermissions) {
                if (requested != null) set.add(requested);
            }
        }
        Map<String, Set<String>> map = cached != null && now - sRequestedCacheAt < CACHE_MS
                ? new HashMap<>(cached) : new HashMap<>();
        map.put(packageName, set);
        sRequestedByPackage = map;
        sRequestedCacheAt = now;
        return set;
    }

    private static Map<Integer, String> packageByAppId() {
        long now = System.currentTimeMillis();
        Map<Integer, String> cached = sPackageByAppId;
        if (cached != null && now - sPackageCacheAt < CACHE_MS) return cached;
        Map<Integer, String> map = new HashMap<>();
        try {
            List<ApplicationInfo> apps = CloneSpaceCore.getBPackageManager()
                    .getInstalledApplications(0, BActivityThread.getUserId());
            if (apps != null) {
                for (ApplicationInfo ai : apps) {
                    if (ai != null && ai.packageName != null) {
                        map.put(BUserHandle.getAppId(ai.uid), ai.packageName);
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        sPackageByAppId = map;
        sPackageCacheAt = now;
        return map;
    }

    private static void crumbOnce(String permission, String packageName, boolean granted) {
        if (!permission.startsWith("com.google.")
                && !permission.startsWith("com.android.vending.")) {
            return;
        }
        String key = permission + "@" + packageName + "=" + granted;
        synchronized (sCrumbKeys) {
            if (!sCrumbKeys.add(key)) return;
        }
        try {
            CloneLog.breadcrumb("avail checkPermission " + permission
                    + " pkg=" + packageName + " -> " + (granted ? "GRANTED" : "DENIED"));
        } catch (Throwable ignored) {
        }
    }
}
