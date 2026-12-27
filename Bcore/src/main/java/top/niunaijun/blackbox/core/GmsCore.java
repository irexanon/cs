package top.niunaijun.blackbox.core;

import android.content.pm.PackageManager;

import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import top.niunaijun.blackbox.BlackBoxCore;
import top.niunaijun.blackbox.entity.pm.InstallResult;
import top.niunaijun.blackbox.utils.Slog;


public class GmsCore {
    private static final String TAG = "GmsCore";

    private static final HashSet<String> GOOGLE_APP = new HashSet<>();
    private static final HashSet<String> GOOGLE_SERVICE = new HashSet<>();
    public static final String GMS_PKG = "com.google.android.gms";
    public static final String GSF_PKG = "com.google.android.gsf";
    public static final String VENDING_PKG = "com.android.vending";

    private static final List<String> CORE_PACKAGES = Arrays.asList(
            GMS_PKG,
            GSF_PKG,
            VENDING_PKG
    );

    static {
        GOOGLE_APP.add(VENDING_PKG);
        GOOGLE_APP.add("com.google.android.play.games");
        GOOGLE_APP.add("com.google.android.wearable.app");
        GOOGLE_APP.add("com.google.android.wearable.app.cn");

        GOOGLE_SERVICE.add(GMS_PKG);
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
    }

    public static boolean isGoogleService(String packageName) {
        return GOOGLE_SERVICE.contains(packageName);
    }

    public static boolean isGoogleAppOrService(String str) {
        return GOOGLE_APP.contains(str) || GOOGLE_SERVICE.contains(str);
    }

    private static boolean isHostPackagePresent(String packageName) {
        try {
            BlackBoxCore.getContext().getPackageManager().getApplicationInfo(packageName, 0);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void uninstallPackages(Set<String> list, int userId) {
        BlackBoxCore blackBoxCore = BlackBoxCore.get();
        for (String packageName : list) {
            try {
                if (blackBoxCore.isInstalled(packageName, userId)) {
                    blackBoxCore.uninstallPackageAsUser(packageName, userId);
                }
            } catch (Throwable t) {
                Slog.w(TAG, "uninstallPackages failed for " + packageName + " userId=" + userId + ": " + t.getMessage());
            }
        }
    }

    public static InstallResult installGApps(int userId) {
        BlackBoxCore blackBoxCore = BlackBoxCore.get();
        Set<String> added = new LinkedHashSet<>();

        // 1) Core GMS package is strictly required.
        if (!blackBoxCore.isInstalled(GMS_PKG, userId)) {
            if (!isHostPackagePresent(GMS_PKG)) {
                return new InstallResult().installError("Google Play services is not installed on this device.");
            }
            InstallResult gmsResult = blackBoxCore.installPackageAsUser(GMS_PKG, userId);
            if (gmsResult == null || !gmsResult.success) {
                String msg = (gmsResult != null && gmsResult.msg != null && !gmsResult.msg.isEmpty())
                        ? gmsResult.msg
                        : "Failed to install " + GMS_PKG;
                Slog.e(TAG, "installGApps: core GMS failed for userId=" + userId + ": " + msg);
                return new InstallResult().installError(GMS_PKG, msg);
            }
            added.add(GMS_PKG);
        }

        // 2) Install remaining core companions (GSF + Play Store) and optional helpers as best-effort.
        // Never abort or roll back working GMS if an optional OEM/legacy helper package cannot be parsed.
        Set<String> remaining = new LinkedHashSet<>();
        for (String corePkg : CORE_PACKAGES) {
            if (!GMS_PKG.equals(corePkg)) {
                remaining.add(corePkg);
            }
        }
        remaining.addAll(GOOGLE_SERVICE);
        remaining.addAll(GOOGLE_APP);
        remaining.remove(GMS_PKG);

        for (String packageName : remaining) {
            if (blackBoxCore.isInstalled(packageName, userId)) {
                continue;
            }
            if (!isHostPackagePresent(packageName)) {
                continue;
            }
            try {
                InstallResult res = blackBoxCore.installPackageAsUser(packageName, userId);
                if (res != null && res.success) {
                    added.add(packageName);
                } else {
                    String err = res != null ? res.msg : "null result";
                    Slog.w(TAG, "installGApps: skipping companion " + packageName
                            + " for userId=" + userId + ": " + err);
                }
            } catch (Throwable t) {
                Slog.w(TAG, "installGApps: exception installing companion " + packageName
                        + " for userId=" + userId + ": " + t.getMessage());
            }
        }

        if (!blackBoxCore.isInstalled(GMS_PKG, userId)) {
            uninstallPackages(added, userId);
            return new InstallResult().installError(GMS_PKG, "GMS not registered after install");
        }
        InstallResult ok = new InstallResult();
        ok.packageName = GMS_PKG;
        return ok;
    }

    public static void uninstallGApps(int userId) {
        uninstallPackages(GOOGLE_SERVICE, userId);
        uninstallPackages(GOOGLE_APP, userId);
    }

    public static boolean hasGmsTraces(int userId) {
        BlackBoxCore blackBoxCore = BlackBoxCore.get();

        Set<String> known = new HashSet<>();
        known.addAll(GOOGLE_SERVICE);
        known.addAll(GOOGLE_APP);

        for (String pkg : known) {
            try {
                if (blackBoxCore.isInstalled(pkg, userId)) {
                    return true;
                }
            } catch (Throwable ignored) {
            }
        }

        return false;
    }

    /**
     * Best-effort cleanup: clears package data and uninstalls known Google packages
     * for the given virtual user. Intended for "wipe" UX.
     */
    public static void wipeGApps(int userId) {
        BlackBoxCore blackBoxCore = BlackBoxCore.get();

        Set<String> toRemove = new HashSet<>();
        toRemove.addAll(GOOGLE_SERVICE);
        toRemove.addAll(GOOGLE_APP);

        for (String pkg : toRemove) {
            try {
                if (blackBoxCore.isInstalled(pkg, userId)) blackBoxCore.clearPackage(pkg, userId);
            } catch (Throwable ignored) {
            }
        }

        for (String pkg : toRemove) {
            try {
                if (blackBoxCore.isInstalled(pkg, userId)) blackBoxCore.uninstallPackageAsUser(pkg, userId);
            } catch (Throwable ignored) {
            }
        }
    }

    public static void remove(String packageName) {
        GOOGLE_SERVICE.remove(packageName);
        GOOGLE_APP.remove(packageName);
    }


    public static boolean isSupportGms() {
        try {
            BlackBoxCore.getPackageManager().getPackageInfo(GMS_PKG, 0);
            return true;
        } catch (PackageManager.NameNotFoundException ignored) {
        }
        return false;
    }

    public static boolean isInstalledGoogleService(int userId) {
        return BlackBoxCore.get().isInstalled(GMS_PKG, userId);
    }
}
