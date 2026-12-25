package com.silospace.engine.fake.service;

import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;

import com.silospace.engine.CloneSpaceCore;
import com.silospace.engine.app.BActivityThread;
import com.silospace.engine.core.log.CloneLog;
import com.silospace.engine.core.policy.VirtualPermissionManager;
import com.silospace.engine.core.system.user.BUserHandle;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Permission checks for virtual guests backed by {@link VirtualPermissionManager}.
 *
 * Every guest process shares the host/shell real uid, while the identity layer
 * answers virtual uids (10001, 10002, ...) from PackageInfo and Binder.getCallingUid.
 * Answering permission checks for in-space packages from their declared manifest
 * permissions plus persistent per-clone overrides in {@link VirtualPermissionManager}
 * avoids forwarding nonexistent virtual UIDs or mismatched host/guest package names to
 * the real system service, and enforces per-clone runtime permission revocations.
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

    /**
     * Resolves a package name for a virtual check: if the caller passed the host
     * package name from inside a guest process, maps it back to the active guest.
     */
    static String resolveVirtualPackage(String packageName) {
        if (packageName == null) return null;
        if (packageName.equals(CloneSpaceCore.getHostPkg())) {
            String guest = BActivityThread.getAppPackageName();
            if (guest != null && !guest.isEmpty()) {
                return guest;
            }
        }
        return packageName;
    }

    /** Returns true if the user explicitly revoked this permission for the virtual clone. */
    static boolean isExplicitlyDenied(String permission, String packageName) {
        if (permission == null || packageName == null) return false;
        String resolved = resolveVirtualPackage(packageName);
        if (resolved == null) return false;
        return VirtualPermissionManager.isExplicitlyDenied(
                BActivityThread.getUserId(), resolved, permission);
    }

    /** Returns true if the user explicitly revoked this permission for the virtual uid. */
    static boolean isExplicitlyDeniedByUid(String permission, int uid) {
        if (permission == null || uid < 0) return false;
        String packageName = resolvePackageByUid(uid);
        if (packageName == null) return false;
        return VirtualPermissionManager.isExplicitlyDenied(
                BActivityThread.getUserId(), packageName, permission);
    }

    /** Granted/denied for an in-space package, null if not in space. */
    static Integer checkByPackage(String permission, String packageName) {
        if (permission == null || packageName == null) return null;
        try {
            String resolved = resolveVirtualPackage(packageName);
            int userId = BActivityThread.getUserId();
            if (!CloneSpaceCore.getBPackageManager().isInstalled(resolved, userId)) {
                return null;
            }
            int override = VirtualPermissionManager.getPermissionState(userId, resolved, permission);
            if (override == VirtualPermissionManager.STATE_DENIED) {
                crumbOnce(permission, resolved, false);
                return PackageManager.PERMISSION_DENIED;
            }
            if (override == VirtualPermissionManager.STATE_GRANTED) {
                crumbOnce(permission, resolved, true);
                return PackageManager.PERMISSION_GRANTED;
            }
            Set<String> requested = requestedPermissions(resolved);
            if (requested == null) return null;
            boolean granted = requested.contains(permission);
            crumbOnce(permission, resolved, granted);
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
            String packageName = resolvePackageByUid(uid);
            if (packageName == null) return null;
            return checkByPackage(permission, packageName);
        } catch (Throwable ignored) {
            return null;
        }
    }

    static String resolvePackageByUid(int uid) {
        if (uid < 0) return null;
        try {
            String pkg = packageByAppId().get(BUserHandle.getAppId(uid));
            if (pkg != null) return pkg;
            if (uid == android.os.Process.myUid()) {
                return BActivityThread.getAppPackageName();
            }
        } catch (Throwable ignored) {
        }
        return null;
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
