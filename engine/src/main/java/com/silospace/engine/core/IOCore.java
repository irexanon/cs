package com.silospace.engine.core;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.Environment;
import android.os.Process;
import android.text.TextUtils;

import java.io.File;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import com.silospace.engine.CloneSpaceCore;

import com.silospace.engine.core.env.BEnvironment;
import com.silospace.engine.core.policy.AppPolicyManager;
import com.silospace.engine.utils.FileUtils;
import com.silospace.engine.utils.TrieTree;


@SuppressLint("SdCardPath")
public class IOCore {
    public static final String TAG = "IOCore";

    private static final IOCore sIOCore = new IOCore();
    private static final TrieTree mTrieTree = new TrieTree();
    private static final TrieTree sBlackTree = new TrieTree();
    private final Map<String, String> mRedirectMap = new LinkedHashMap<>();

    private static final Map<String, Map<String, String>> sCachePackageRedirect = new HashMap<>();

    public static IOCore get() {
        return sIOCore;
    }

    
    public void addRedirect(String origPath, String redirectPath) {
        if (TextUtils.isEmpty(origPath) || TextUtils.isEmpty(redirectPath) || mRedirectMap.get(origPath) != null)
            return;

        mTrieTree.add(origPath);
        mRedirectMap.put(origPath, redirectPath);
        if (redirectPath.endsWith("-fake")) {
            return;
        }
        File redirectFile = new File(redirectPath);
        if (!redirectFile.exists()) {
            FileUtils.mkdirs(redirectPath);
        }
        NativeCore.addIORule(origPath, redirectPath);
    }

    public void addBlackRedirect(String path) {
        if (TextUtils.isEmpty(path))
            return;
        sBlackTree.add(path);
        NativeCore.addIOBlackRule(path);
    }

    public String redirectPath(String path) {
        if (TextUtils.isEmpty(path))
            return path;
        if (path.contains("/silospace/")) {
            return path;
        }
        String search = sBlackTree.search(path);
        if (!TextUtils.isEmpty(search))
            return path;

        String key = mTrieTree.search(path);
        if (!TextUtils.isEmpty(key) && path.startsWith(key)) {
            path = Objects.requireNonNull(mRedirectMap.get(key)) + path.substring(key.length());
        }

        return path;
    }

    public File redirectPath(File path) {
        if (path == null)
            return null;
        String pathStr = path.getAbsolutePath();
        return new File(redirectPath(pathStr));
    }

    public String redirectPath(String path, Map<String, String> rule) {
        if (TextUtils.isEmpty(path))
            return path;

        String key = mTrieTree.search(path);
        if (!TextUtils.isEmpty(key) && path.startsWith(key)) {
            path = Objects.requireNonNull(rule.get(key)) + path.substring(key.length());
        }

        return path;
    }

    public File redirectPath(File path, Map<String, String> rule) {
        if (path == null)
            return null;
        String pathStr = path.getAbsolutePath();
        return new File(redirectPath(pathStr, rule));
    }

    public String reverseRedirectPath(String realPath) {
        if (TextUtils.isEmpty(realPath) || !realPath.contains("/silospace/")) {
            return realPath;
        }
        String bestVirtual = null;
        String bestReal = null;
        for (Map.Entry<String, String> entry : mRedirectMap.entrySet()) {
            String virt = entry.getKey();
            String real = entry.getValue();
            if (virt == null || real == null || virt.startsWith("/proc/") || real.endsWith("-fake")) {
                continue;
            }
            if (realPath.equals(real) || (realPath.startsWith(real) && realPath.charAt(real.length()) == '/')) {
                if (bestReal == null || real.length() > bestReal.length()) {
                    bestReal = real;
                    bestVirtual = virt;
                }
            }
        }
        if (bestReal != null) {
            return bestVirtual + realPath.substring(bestReal.length());
        }
        return realPath;
    }

    public void enableRedirect(Context context) {
        Map<String, String> rule = new LinkedHashMap<>();
        Set<String> blackRule = new HashSet<>();
        String packageName = context.getPackageName();

        try {
            ApplicationInfo packageInfo = CloneSpaceCore.getBPackageManager().getApplicationInfo(packageName, PackageManager.GET_META_DATA, CloneSpaceCore.getUserId());
            if (packageInfo == null) {
                com.silospace.engine.core.log.CloneLog.breadcrumb(
                        "enableRedirect: no applicationInfo for " + packageName);
                return;
            }
            int systemUserId = CloneSpaceCore.getHostUserId();
            rule.put(String.format("/data/data/%s/lib", packageName), packageInfo.nativeLibraryDir);
            rule.put(String.format("/data/user/%d/%s/lib", systemUserId, packageName), packageInfo.nativeLibraryDir);

            rule.put(String.format("/data/data/%s", packageName), packageInfo.dataDir);
            rule.put(String.format("/data/user/%d/%s", systemUserId, packageName), packageInfo.dataDir);
            rule.put(String.format("/data/user/%d/%s", CloneSpaceCore.getUserId(), packageName), packageInfo.dataDir);
            // Reverse-map virtual app install directory so /proc/self/maps, readlinkat,
            // dl_iterate_phdr, and dladdr expose clean /data/app/<pkg>/... paths.
            String appDir = BEnvironment.getAppDir(packageName).getAbsolutePath();
            String virtualAppPrefix = "/data/app/" + packageName;
            NativeCore.addIOReverseRule(virtualAppPrefix, appDir);
            if (packageInfo.nativeLibraryDir != null && packageInfo.nativeLibraryDir.contains("/silospace/")) {
                NativeCore.addIOReverseRule(virtualAppPrefix + "/lib", packageInfo.nativeLibraryDir);
            }
            // Device-protected storage: GMS chimera stages modules under
            // /data/user_de/<user>/<pkg>/files; without this redirect those
            // paths hit the real (inaccessible) location and module loading
            // fails ("Service without Chimera impl").
            String deDir = BEnvironment.getDeDataDir(packageName, CloneSpaceCore.getUserId()).getAbsolutePath();
            BEnvironment.ensureDataDirs(packageName, CloneSpaceCore.getUserId());
            rule.put(String.format("/data/user_de/%d/%s", systemUserId, packageName), deDir);
            rule.put(String.format("/data/user_de/%d/%s", CloneSpaceCore.getUserId(), packageName), deDir);
            // Cross-package CE+DE access (YouTube/GMS touching each other's phenotype/chimera dirs).
            for (String googlePkg : GmsCore.allGooglePackages()) {
                if (!googlePkg.equals(packageName)) {
                    String gDe = BEnvironment.getDeDataDir(googlePkg, CloneSpaceCore.getUserId()).getAbsolutePath();
                    String gCe = BEnvironment.getDataDir(googlePkg, CloneSpaceCore.getUserId()).getAbsolutePath();
                    rule.put(String.format("/data/user_de/%d/%s", systemUserId, googlePkg), gDe);
                    rule.put(String.format("/data/user_de/%d/%s", CloneSpaceCore.getUserId(), googlePkg), gDe);
                    rule.put(String.format("/data/user/%d/%s", systemUserId, googlePkg), gCe);
                    rule.put(String.format("/data/user/%d/%s", CloneSpaceCore.getUserId(), googlePkg), gCe);
                    rule.put(String.format("/data/data/%s", googlePkg), gCe);
                    NativeCore.addIOReverseRule("/data/app/" + googlePkg,
                            BEnvironment.getAppDir(googlePkg).getAbsolutePath());
                }
            }

            
            File profilesRoot = new File(BEnvironment.getVirtualRoot(), "profiles");
            FileUtils.mkdirs(profilesRoot.getAbsolutePath());
            
            rule.put("/data/misc/profiles", profilesRoot.getAbsolutePath());

            File profilesCurDir = new File(profilesRoot, String.format("cur/%d/%s", CloneSpaceCore.getUserId(), packageName));
            File profilesRefDir = new File(profilesRoot, String.format("ref/%d/%s", CloneSpaceCore.getUserId(), packageName));
            FileUtils.mkdirs(profilesCurDir.getAbsolutePath());
            FileUtils.mkdirs(profilesRefDir.getAbsolutePath());
            rule.put(String.format("/data/misc/profiles/cur/%d/%s", CloneSpaceCore.getUserId(), packageName), profilesCurDir.getAbsolutePath());
            rule.put(String.format("/data/misc/profiles/ref/%d/%s", CloneSpaceCore.getUserId(), packageName), profilesRefDir.getAbsolutePath());

            boolean virtualSdcardEnabled = AppPolicyManager.isVirtualSdcardEnabled(CloneSpaceCore.getUserId(), packageName);
            if (virtualSdcardEnabled && CloneSpaceCore.getContext().getExternalCacheDir() != null && context.getExternalCacheDir() != null) {
                int virtualUserId = CloneSpaceCore.getUserId();
                File external = BEnvironment.getExternalUserDir(virtualUserId);

                // Pre-create per-app external data, downloads, and OBB directories inside the space
                FileUtils.mkdirs(new File(external, "Android/data/" + packageName + "/files").getAbsolutePath());
                FileUtils.mkdirs(new File(external, "Android/data/" + packageName + "/cache").getAbsolutePath());
                FileUtils.mkdirs(new File(external, "Android/obb/" + packageName).getAbsolutePath());
                FileUtils.mkdirs(new File(external, "Download").getAbsolutePath());

                rule.put("/sdcard", external.getAbsolutePath());
                rule.put("/mnt/sdcard", external.getAbsolutePath());
                rule.put("/storage/sdcard0", external.getAbsolutePath());
                rule.put(String.format("/storage/emulated/%d", systemUserId), external.getAbsolutePath());
                if (virtualUserId != systemUserId) {
                    rule.put(String.format("/storage/emulated/%d", virtualUserId), external.getAbsolutePath());
                }

                blackRule.add("/sdcard/Pictures");
                blackRule.add("/mnt/sdcard/Pictures");
                blackRule.add("/storage/sdcard0/Pictures");
                blackRule.add(String.format("/storage/emulated/%d/Pictures", systemUserId));

                // OBB pass-through: if the host already holds readable game OBB expansion files,
                // let the clone read them across standard external aliases so large games don't fail.
                File hostObbDir = new File(String.format("/storage/emulated/%d/Android/obb/%s", systemUserId, packageName));
                if (hasReadableObbFiles(hostObbDir)) {
                    blackRule.add("/sdcard/Android/obb/" + packageName);
                    blackRule.add("/mnt/sdcard/Android/obb/" + packageName);
                    blackRule.add("/storage/sdcard0/Android/obb/" + packageName);
                    blackRule.add(hostObbDir.getAbsolutePath());
                    if (virtualUserId != systemUserId) {
                        blackRule.add(String.format("/storage/emulated/%d/Android/obb/%s", virtualUserId, packageName));
                    }
                }
            }
            boolean hideRoot = CloneSpaceCore.get().isHideRoot();
            NativeCore.setHideRoot(hideRoot);
            NativeCore.hideXposed();
            if (hideRoot) {
                hideRoot(rule);
            }
            proc(rule);
        } catch (Exception e) {
            e.printStackTrace();
        }
        for (String key : rule.keySet()) {
            get().addRedirect(key, rule.get(key));
        }
        for (String s : blackRule) {
            get().addBlackRedirect(s);
        }
        NativeCore.enableIO();
    }

    private void hideRoot(Map<String, String> rule) {
        rule.put("/system/app/Superuser.apk", "/system/app/Superuser.apk-fake");
        rule.put("/system/app/SuperSU.apk", "/system/app/SuperSU.apk-fake");
        rule.put("/sbin/su", "/sbin/su-fake");
        rule.put("/system/bin/su", "/system/bin/su-fake");
        rule.put("/system/xbin/su", "/system/xbin/su-fake");
        rule.put("/data/local/xbin/su", "/data/local/xbin/su-fake");
        rule.put("/data/local/bin/su", "/data/local/bin/su-fake");
        rule.put("/system/sd/xbin/su", "/system/sd/xbin/su-fake");
        rule.put("/system/bin/failsafe/su", "/system/bin/failsafe/su-fake");
        rule.put("/system/bin/.ext/.su", "/system/bin/.ext/.su-fake");
        rule.put("/system/usr/we-need-root", "/system/usr/we-need-root-fake");
        rule.put("/data/local/su", "/data/local/su-fake");
        rule.put("/su/bin/su", "/su/bin/su-fake");
        rule.put("/system/bin/magisk", "/system/bin/magisk-fake");
        rule.put("/system/xbin/magisk", "/system/xbin/magisk-fake");
        rule.put("/sbin/magisk", "/sbin/magisk-fake");
        rule.put("/data/adb/magisk", "/data/adb/magisk-fake");
        rule.put("/data/adb/modules", "/data/adb/modules-fake");
        rule.put("/data/adb/ksu", "/data/adb/ksu-fake");
        rule.put("/data/adb/ap", "/data/adb/ap-fake");
        rule.put("/data/adb/tricky_store", "/data/adb/tricky_store-fake");
    }

    private void proc(Map<String, String> rule) {
        int appPid = CloneSpaceCore.getAppPid();
        int pid = Process.myPid();
        String selfProc = "/proc/self/";
        String proc = "/proc/" + pid + "/";

        String cmdline = new File(BEnvironment.getProcDir(appPid), "cmdline").getAbsolutePath();
        rule.put(proc + "cmdline", cmdline);
        rule.put(selfProc + "cmdline", cmdline);
    }

    private static boolean hasReadableObbFiles(File dir) {
        if (dir == null || !dir.isDirectory()) {
            return false;
        }
        File[] files = dir.listFiles();
        if (files == null || files.length == 0) {
            return false;
        }
        for (File file : files) {
            if (file != null && file.isFile() && file.canRead() && file.length() > 0) {
                return true;
            }
        }
        return false;
    }
}
