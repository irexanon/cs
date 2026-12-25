package com.silospace.engine.core.env;

import java.io.File;
import java.util.Locale;

import com.silospace.engine.CloneSpaceCore;
import com.silospace.engine.app.BActivityThread;
import com.silospace.engine.utils.FileUtils;


public class BEnvironment {
    private static final File sVirtualRoot = new File(
            new File(CloneSpaceCore.getContext().getCacheDir().getParent()), "silospace");
    private static final File sExternalVirtualRoot = new File(
            CloneSpaceCore.getContext().getExternalFilesDir(null), "silospace");

    public static File JUNIT_JAR = new File(getCacheDir(), "junit.apk");
    public static File EMPTY_JAR = new File(getCacheDir(), "empty.apk");

    public static void load() {
        FileUtils.mkdirs(sVirtualRoot);
        FileUtils.mkdirs(sExternalVirtualRoot);
        FileUtils.mkdirs(getSystemDir());
        FileUtils.mkdirs(getCacheDir());
        FileUtils.mkdirs(getProcDir());
        FileUtils.mkdirs(getLogsDir());
    }

    /** Per-clone runtime/crash logs (host-private, see CloneLog). */
    public static File getLogsDir() {
        return new File(sVirtualRoot, "logs");
    }

    public static File getVirtualRoot() {
        return sVirtualRoot;
    }

    public static File getExternalVirtualRoot() {
        return sExternalVirtualRoot;
    }

    public static File getSystemDir() {
        return new File(sVirtualRoot, "system");
    }

    public static File getProcDir() {
        return new File(sVirtualRoot, "proc");
    }

    public static File getCacheDir() {
        return new File(sVirtualRoot, "cache");
    }

    public static File getUserInfoConf() {
        return new File(getSystemDir(), "user.conf");
    }

    public static File getAccountsConf() {
        return new File(getSystemDir(), "accounts.conf");
    }

    public static File getUidConf() {
        return new File(getSystemDir(), "uid.conf");
    }

    public static File getSharedUserConf() {
        return new File(getSystemDir(), "shared-user.conf");
    }

    public static File getXPModuleConf() {
        return new File(getSystemDir(), "xposed-module.conf");
    }

    public static File getFakeLocationConf() {
        return new File(getSystemDir(), "fake-location.conf");
    }

    public static File getDeviceProfileConf(int userId) {
        return new File(getSystemDir(), "device-profile-" + userId + ".conf");
    }

    public static File getAppDeviceProfileConf(int userId, String packageName) {
        String safePkg = packageName == null ? "unknown" : packageName.replaceAll("[^A-Za-z0-9._-]", "_");
        return new File(getSystemDir(), "device-profile-" + userId + "-" + safePkg + ".conf");
    }

    public static File getAppPolicyConf() {
        return new File(getSystemDir(), "app-policies.conf");
    }

    public static File getAppPermissionsConf() {
        return new File(getSystemDir(), "app-permissions.conf");
    }

    public static File getPackageConf(String packageName) {
        return new File(getAppDir(packageName), "package.conf");
    }

    public static File getExternalUserDir(int userId) {
        return new File(sExternalVirtualRoot, String.format(Locale.CHINA, "storage/emulated/%d/", userId));
    }

    public static File getUserDir(int userId) {
        return new File(sVirtualRoot, String.format(Locale.CHINA, "data/user/%d", userId));
    }

    public static File getExternalObbDir(String packageName, int userId) {
        return new File(getExternalUserDir(userId), String.format(Locale.CHINA, "Android/obb/%s", packageName));
    }


    public static File getDeDataDir(String packageName, int userId) {
        return new File(sVirtualRoot, String.format(Locale.CHINA, "data/user_de/%d/%s", userId, packageName));
    }

    public static File getExternalDataDir(String packageName, int userId) {
        return new File(getExternalUserDir(userId), String.format(Locale.CHINA, "Android/data/%s", packageName));
    }


    public static File getDataDir(String packageName, int userId) {
        return new File(sVirtualRoot, String.format(Locale.CHINA, "data/user/%d/%s", userId, packageName));
    }

    /**
     * Create the full credential- and device-protected data trees. GMS chimera
     * stages modules under device-protected files/; a bare user_de root made
     * module loading fail with FileNotFoundException ("Service without
     * Chimera impl"). Safe to call repeatedly.
     */
    public static void ensureDataDirs(String packageName, int userId) {
        File data = getDataDir(packageName, userId);
        File de = getDeDataDir(packageName, userId);
        String[] subs = {"files", "cache", "databases", "shared_prefs", "no_backup", "code_cache"};
        // Check every subdir, not just files/: the old fast path keyed
        // on files/ existing, so a tree created before a subdir was
        // added (or partially deleted by the guest) never healed.
        boolean complete = true;
        for (String sub : subs) {
            if (!new File(data, sub).isDirectory()
                    || !new File(de, sub).isDirectory()) {
                complete = false;
                break;
            }
        }
        // GMS chimera stages downloaded/extracted module APKs under
        // device-protected app_chimera/m/<id>/*.apk (Context.getDir
        // equivalent). Pre-create it for Google packages so staging
        // never depends on the guest creating the parent chain, and
        // so the self-check can report an empty-but-present staging
        // dir vs a missing one.
        boolean googlePkg = packageName != null
                && (packageName.startsWith("com.google.android.")
                || packageName.equals("com.android.vending"));
        File chimeraModules = new File(de, "app_chimera/m");
        if (complete && (!googlePkg || chimeraModules.isDirectory())) {
            return;
        }
        FileUtils.mkdirs(data);
        FileUtils.mkdirs(de);
        for (String sub : subs) {
            FileUtils.mkdirs(new File(data, sub));
            FileUtils.mkdirs(new File(de, sub));
        }
        if (googlePkg) {
            FileUtils.mkdirs(chimeraModules);
        }
    }

    public static File getProcDir(int pid) {
        File file = new File(getProcDir(), String.format(Locale.CHINA, "%d", pid));
        FileUtils.mkdirs(file);
        return file;
    }

    public static File getExternalDataFilesDir(String packageName, int userId) {
        return new File(getExternalDataDir(packageName, userId), "files");
    }

    public static File getDataFilesDir(String packageName, int userId) {
        return new File(getDataDir(packageName, userId), "files");
    }

    public static File getExternalDataCacheDir(String packageName, int userId) {
        return new File(getExternalDataDir(packageName, userId), "cache");
    }

    public static File getDataCacheDir(String packageName, int userId) {
        return new File(getDataDir(packageName, userId), "cache");
    }

    public static File getDataLibDir(String packageName, int userId) {
        return new File(getDataDir(packageName, userId), "lib");
    }

    public static File getDataDatabasesDir(String packageName, int userId) {
        return new File(getDataDir(packageName, userId), "databases");
    }

    public static File getAppRootDir() {
        return getAppDir("");
    }

    public static File getAppDir(String packageName) {
        return new File(sVirtualRoot, "data/app/" + packageName);
    }

    public static File getBaseApkDir(String packageName) {
        return new File(sVirtualRoot, "data/app/" + packageName + "/base.apk");
    }

    public static File getSplitApkDir(String packageName, String splitName) {
        String safeName = splitName == null ? "split" : splitName.replaceAll("[^A-Za-z0-9._-]", "_");
        return new File(getAppDir(packageName), "split_" + safeName + ".apk");
    }

    public static File getAppLibDir(String packageName) {
        return new File(getAppDir(packageName), "lib");
    }

    public static File getXSharedPreferences(String packageName, String prefFileName) {
       return new File(BEnvironment.getDataDir(packageName, CloneSpaceCore.getUserId()), "shared_prefs/" + prefFileName + ".xml");
    }
}
