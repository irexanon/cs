package com.aiyakuaile.clonespace.engine.core;

import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;

import java.util.HashSet;
import java.util.Set;

import com.aiyakuaile.clonespace.engine.CloneSpaceCore;
import com.aiyakuaile.clonespace.engine.entity.pm.InstallResult;


public class GmsCore {
    private static final String TAG = "GmsCore";

    private static final HashSet<String> GOOGLE_APP = new HashSet<>();
    private static final HashSet<String> GOOGLE_SERVICE = new HashSet<>();
    public static final String GMS_PKG = "com.google.android.gms";
    public static final String GSF_PKG = "com.google.android.gsf";
    public static final String VENDING_PKG = "com.android.vending";

    static {
        GOOGLE_APP.add(VENDING_PKG);
        GOOGLE_APP.add("com.google.android.play.games");
        GOOGLE_APP.add("com.google.android.wearable.app");
        GOOGLE_APP.add("com.google.android.wearable.app.cn");

        
        GOOGLE_SERVICE.add(GMS_PKG);
        // GMS probes this during init for optional chimera modules; if the
        // host has it, the space must too (was returning null in-space).
        GOOGLE_SERVICE.add("com.google.android.gms.all_optional_modules");
        GOOGLE_SERVICE.add(GSF_PKG);
        GOOGLE_SERVICE.add("com.google.android.gsf.login");
        GOOGLE_SERVICE.add("com.google.android.backuptransport");
        GOOGLE_SERVICE.add("com.google.android.backup");
        GOOGLE_SERVICE.add("com.google.android.configupdater");
        GOOGLE_SERVICE.add("com.google.android.syncadapters.contacts");
        GOOGLE_SERVICE.add("com.google.android.feedback");
        GOOGLE_SERVICE.add("com.google.android.onetimeinitializer");
        GOOGLE_SERVICE.add("com.google.android.partnersetup");
        GOOGLE_SERVICE.add("com.google.android.setupwizard");
        GOOGLE_SERVICE.add("com.google.android.syncadapters.calendar");
        GOOGLE_SERVICE.add("com.google.android.gms.policy_sidecar_o");
        GOOGLE_SERVICE.add("com.google.android.instantapps.supervisor");
    }

    public static java.util.List<String> allGooglePackages() {
        java.util.LinkedHashSet<String> all = new java.util.LinkedHashSet<>();
        all.addAll(GOOGLE_SERVICE);
        all.addAll(GOOGLE_APP);
        return new java.util.ArrayList<>(all);
    }

    public static boolean isGoogleService(String packageName) {
        return GOOGLE_SERVICE.contains(packageName);
    }

    public static boolean isGoogleAppOrService(String str) {
        return GOOGLE_APP.contains(str) || GOOGLE_SERVICE.contains(str);
    }

    public static boolean targetNeedsGms(String packageName) {
        if (packageName == null || packageName.isEmpty()) {
            return false;
        }
        if (isGoogleAppOrService(packageName) || packageName.startsWith("com.google.")) {
            return true;
        }
        try {
            ApplicationInfo ai = CloneSpaceCore.getPackageManager()
                    .getApplicationInfo(packageName, PackageManager.GET_META_DATA);
            return ai.metaData != null && ai.metaData.containsKey("com.google.android.gms.version");
        } catch (Throwable ignored) {
            return false;
        }
    }

    // Core packages YouTube/GoogleApiAvailability actually checks. Optional
    // packages failing must not roll back the whole GMS environment.
    private static final String[] CORE_PACKAGES = {GMS_PKG, GSF_PKG, VENDING_PKG};

    private static boolean hostHas(String packageName) {
        try {
            CloneSpaceCore.getContext().getPackageManager().getApplicationInfo(packageName, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    private static InstallResult installPackages(java.util.Collection<String> list, int userId, boolean failFast) {
        CloneSpaceCore cloneSpaceCore = CloneSpaceCore.get();
        InstallResult firstFailure = null;
        for (String packageName : list) {
            if (cloneSpaceCore.isInstalled(packageName, userId)) {
                continue;
            }
            if (!hostHas(packageName)) {
                continue;
            }
            InstallResult installResult = cloneSpaceCore.installPackageAsUser(packageName, userId);
            if (!installResult.success) {
                if (failFast) {
                    return installResult;
                }
                if (firstFailure == null) {
                    firstFailure = installResult;
                }
                android.util.Log.w(TAG, "optional GMS package failed: " + packageName + " " + installResult.msg);
            }
        }
        return firstFailure != null && failFast ? firstFailure : new InstallResult();
    }

    private static void uninstallPackages(Set<String> list, int userId) {
        CloneSpaceCore cloneSpaceCore = CloneSpaceCore.get();
        for (String packageName : list) {
            cloneSpaceCore.uninstallPackageAsUser(packageName, userId);
        }
    }

    public static InstallResult installGApps(int userId) {
        // 1) Core first: gms + gsf + vending. Missing on host = cannot enable.
        for (String core : CORE_PACKAGES) {
            if (!hostHas(core)) {
                InstallResult r = new InstallResult();
                return r.installError(core, "Host device has no " + core);
            }
        }
        java.util.List<String> coreList = java.util.Arrays.asList(GSF_PKG, GMS_PKG, VENDING_PKG);
        InstallResult coreResult = installPackages(coreList, userId, true);
        if (!coreResult.success) {
            return coreResult;
        }
        // 2) Optional Google packages: best effort, failures are tolerated
        //    (previously one optional failure uninstalled everything).
        Set<String> optional = new HashSet<>();
        optional.addAll(GOOGLE_SERVICE);
        optional.addAll(GOOGLE_APP);
        optional.removeAll(coreList);
        installPackages(optional, userId, false);
        // 3) Verify the guest-visible result: installed in this space and
        //    resolvable through the virtual package manager.
        if (!isInstalledGoogleService(userId)
                || CloneSpaceCore.getBPackageManager().getPackageInfo(GMS_PKG, 0, userId) == null) {
            InstallResult r = new InstallResult();
            return r.installError(GMS_PKG, "GMS installed but not visible in space " + (userId + 1));
        }
        return new InstallResult();
    }

    /** Installed GMS versionName in a space, or null if not installed. */
    public static String getGmsVersion(int userId) {
        try {
            PackageInfo pi = CloneSpaceCore.getBPackageManager()
                    .getPackageInfo(GMS_PKG, 0, userId);
            return pi == null ? null : pi.versionName;
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static void uninstallGApps(int userId) {
        uninstallPackages(GOOGLE_SERVICE, userId);
        uninstallPackages(GOOGLE_APP, userId);
    }

    public static void remove(String packageName) {
        GOOGLE_SERVICE.remove(packageName);
        GOOGLE_APP.remove(packageName);
    }


    public static boolean isSupportGms() {
        try {
            ApplicationInfo ai = CloneSpaceCore.getPackageManager()
                    .getApplicationInfo(GMS_PKG, 0);
            // Present but disabled on host (common on CN ROMs) cannot be cloned usefully.
            return ai.enabled;
        } catch (PackageManager.NameNotFoundException ignored) {
        }
        return false;
    }

    public static boolean isInstalledGoogleService(int userId) {
        return CloneSpaceCore.get().isInstalled(GMS_PKG, userId);
    }
}