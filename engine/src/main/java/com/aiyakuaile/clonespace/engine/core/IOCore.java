package com.aiyakuaile.clonespace.engine.core;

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

import com.aiyakuaile.clonespace.engine.CloneSpaceCore;

import com.aiyakuaile.clonespace.engine.core.env.BEnvironment;
import com.aiyakuaile.clonespace.engine.core.policy.AppPolicyManager;
import com.aiyakuaile.clonespace.engine.utils.FileUtils;
import com.aiyakuaile.clonespace.engine.utils.TrieTree;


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
        if (path.contains("/clonespace/")) {
            return path;
        }
        String search = sBlackTree.search(path);
        if (!TextUtils.isEmpty(search))
            return search;

        
        String key = mTrieTree.search(path);
        if (!TextUtils.isEmpty(key))
            path = path.replace(key, Objects.requireNonNull(mRedirectMap.get(key)));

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
        if (!TextUtils.isEmpty(key))
            path = path.replace(key, Objects.requireNonNull(rule.get(key)));

        return path;
    }

    public File redirectPath(File path, Map<String, String> rule) {
        if (path == null)
            return null;
        String pathStr = path.getAbsolutePath();
        return new File(redirectPath(pathStr, rule));
    }

    

    public void enableRedirect(Context context) {
        Map<String, String> rule = new LinkedHashMap<>();
        Set<String> blackRule = new HashSet<>();
        String packageName = context.getPackageName();

        try {
            ApplicationInfo packageInfo = CloneSpaceCore.getBPackageManager().getApplicationInfo(packageName, PackageManager.GET_META_DATA, CloneSpaceCore.getUserId());
            if (packageInfo == null) {
                com.aiyakuaile.clonespace.engine.core.log.CloneLog.breadcrumb(
                        "enableRedirect: no applicationInfo for " + packageName);
                return;
            }
            int systemUserId = CloneSpaceCore.getHostUserId();
            rule.put(String.format("/data/data/%s/lib", packageName), packageInfo.nativeLibraryDir);
            rule.put(String.format("/data/user/%d/%s/lib", systemUserId, packageName), packageInfo.nativeLibraryDir);

            rule.put(String.format("/data/data/%s", packageName), packageInfo.dataDir);
            rule.put(String.format("/data/user/%d/%s", systemUserId, packageName), packageInfo.dataDir);
            rule.put(String.format("/data/user/%d/%s", CloneSpaceCore.getUserId(), packageName), packageInfo.dataDir);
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
                File external = BEnvironment.getExternalUserDir(CloneSpaceCore.getUserId());

                // Pre-create per-app external data and OBB directories inside the space
                FileUtils.mkdirs(new File(external, "Android/data/" + packageName + "/files").getAbsolutePath());
                FileUtils.mkdirs(new File(external, "Android/data/" + packageName + "/cache").getAbsolutePath());
                FileUtils.mkdirs(new File(external, "Android/obb/" + packageName).getAbsolutePath());

                rule.put("/sdcard", external.getAbsolutePath());
                rule.put(String.format("/storage/emulated/%d", systemUserId), external.getAbsolutePath());

                blackRule.add("/sdcard/Pictures");
                blackRule.add(String.format("/storage/emulated/%d/Pictures", systemUserId));

                // OBB pass-through: if the host already holds game OBB expansion files,
                // let the clone read them directly so large games don't fail with OBB missing.
                File hostObbDir = new File(String.format("/storage/emulated/%d/Android/obb/%s", systemUserId, packageName));
                File[] obbFiles = hostObbDir.isDirectory() ? hostObbDir.listFiles() : null;
                if (obbFiles != null && obbFiles.length > 0) {
                    blackRule.add("/sdcard/Android/obb/" + packageName);
                    blackRule.add(hostObbDir.getAbsolutePath());
                }
            }
            if (CloneSpaceCore.get().isHideRoot()) {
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
        rule.put("/sbin/su", "/sbin/su-fake");
        rule.put("/system/bin/su", "/system/bin/su-fake");
        rule.put("/system/xbin/su", "/system/xbin/su-fake");
        rule.put("/data/local/xbin/su", "/data/local/xbin/su-fake");
        rule.put("/data/local/bin/su", "/data/local/bin/su-fake");
        rule.put("/system/sd/xbin/su", "/system/sd/xbin/su-fake");
        rule.put("/system/bin/failsafe/su", "/system/bin/failsafe/su-fake");
        rule.put("/data/local/su", "/data/local/su-fake");
        rule.put("/su/bin/su", "/su/bin/su-fake");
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
}
