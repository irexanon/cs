package com.silospace.engine.core.system.pm;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.ConfigurationInfo;
import android.content.pm.FeatureInfo;
import android.content.pm.InstrumentationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.PackageParser;
import android.content.pm.PermissionInfo;
import android.content.pm.ProviderInfo;
import android.content.pm.ServiceInfo;
import android.content.res.AssetManager;
import android.content.res.Resources;
import android.os.Build;

import java.util.HashSet;
import java.util.Set;

import black.android.content.pm.BRApplicationInfoL;
import black.android.content.pm.BRApplicationInfoN;
import black.android.content.pm.BRPackageParserSigningDetails;
import black.android.content.pm.BRSigningInfo;
import black.android.content.res.BRAssetManager;
import com.silospace.engine.CloneSpaceCore;
import com.silospace.engine.core.env.AppSystemEnv;
import com.silospace.engine.core.env.BEnvironment;
import com.silospace.engine.entity.pm.InstallOption;
import com.silospace.engine.utils.ArrayUtils;
import com.silospace.engine.utils.FileUtils;
import com.silospace.engine.utils.compat.BuildCompat;


@SuppressLint({"SdCardPath", "NewApi"})
public class PackageManagerCompat {

    // PackageInfo.longVersionCode is a hidden field (not in the SDK stub),
    // so direct access does not compile; go through reflection, fail-soft.
    private static final java.lang.reflect.Field LONG_VERSION_CODE_FIELD = lookupLongVersionCodeField();

    private static java.lang.reflect.Field lookupLongVersionCodeField() {
        try {
            java.lang.reflect.Field f = PackageInfo.class.getField("longVersionCode");
            f.setAccessible(true);
            return f;
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static void setLongVersionCode(PackageInfo pi, long value) {
        if (pi == null || LONG_VERSION_CODE_FIELD == null) return;
        try {
            LONG_VERSION_CODE_FIELD.setLong(pi, value);
        } catch (Throwable ignored) {
        }
    }

    public static long getLongVersionCode(PackageInfo pi) {
        if (pi == null) return 0;
        if (LONG_VERSION_CODE_FIELD != null) {
            try {
                return LONG_VERSION_CODE_FIELD.getLong(pi);
            } catch (Throwable ignored) {
            }
        }
        // Public API since Android P; reads the same hidden field.
        try {
            return pi.getLongVersionCode();
        } catch (Throwable ignored) {
            return pi.versionCode & 0xffffffffL;
        }
    }

    public static PackageInfo generatePackageInfo(BPackageSettings ps, int flags, BPackageUserState state, int userId) {
        if (ps == null) {
            return null;
        }
        BPackage p = ps.pkg;
        if (p != null) {
            PackageInfo packageInfo = null;
            try {
                packageInfo = generatePackageInfo(p, flags, 0, 0, state, userId);
            } catch (Throwable ignored) {
            }
            return packageInfo;
        }
        return null;
    }

    public static PackageInfo generatePackageInfo(BPackage p, int flags, long firstInstallTime, long lastUpdateTime, BPackageUserState state, int userId) {
        if (!checkUseInstalledOrHidden(flags, state, p.applicationInfo)) {
            return null;
        }

        PackageInfo pi = new PackageInfo();
        pi.packageName = p.packageName;
        pi.versionCode = p.mVersionCode;
        // getLongVersionCode() reads this field; leaving it 0 makes
        // GoogleApiAvailability see GMS version 0 and report
        // SERVICE_VERSION_UPDATE_REQUIRED.
        setLongVersionCode(pi, p.mVersionCode & 0xffffffffL);
        pi.versionName = p.mVersionName;
        pi.sharedUserId = p.mSharedUserId;
        pi.sharedUserLabel = p.mSharedUserLabel;
        pi.splitNames = p.splitNames;
        pi.applicationInfo = generateApplicationInfo(p, flags, state, userId);

        pi.firstInstallTime = firstInstallTime;
        pi.lastUpdateTime = lastUpdateTime;
        if (!p.requestedPermissions.isEmpty()) {
            String[] requestedPermissions = new String[p.requestedPermissions.size()];
            p.requestedPermissions.toArray(requestedPermissions);
            pi.requestedPermissions = requestedPermissions;
        }

        if ((flags & PackageManager.GET_GIDS) != 0) {
            pi.gids = new int[]{};
        }
        if ((flags & PackageManager.GET_CONFIGURATIONS) != 0) {
            int N = p.configPreferences != null ? p.configPreferences.size() : 0;
            if (N > 0) {
                pi.configPreferences = new ConfigurationInfo[N];
                p.configPreferences.toArray(pi.configPreferences);
            }
            N = p.reqFeatures != null ? p.reqFeatures.size() : 0;
            if (N > 0) {
                pi.reqFeatures = new FeatureInfo[N];
                p.reqFeatures.toArray(pi.reqFeatures);
            }
        }
        if ((flags & PackageManager.GET_ACTIVITIES) != 0) {
            pi.activities = null;
            final int N = p.activities.size();
            if (N > 0) {
                int num = 0;
                final ActivityInfo[] res = new ActivityInfo[N];
                for (int i = 0; i < N; i++) {
                    final BPackage.Activity a = p.activities.get(i);
                    res[num++] = generateActivityInfo(a, flags, state, userId);
                }
                pi.activities = ArrayUtils.trimToSize(res, num);
            }
        }
        if ((flags & PackageManager.GET_RECEIVERS) != 0) {
            pi.receivers = null;
            final int N = p.receivers.size();
            if (N > 0) {
                int num = 0;
                final ActivityInfo[] res = new ActivityInfo[N];
                for (int i = 0; i < N; i++) {
                    final BPackage.Activity a = p.receivers.get(i);
                    res[num++] = generateActivityInfo(a, flags, state, userId);
                }
                pi.receivers = ArrayUtils.trimToSize(res, num);
            }
        }
        if ((flags & PackageManager.GET_SERVICES) != 0) {
            pi.services = null;
            final int N = p.services.size();
            if (N > 0) {
                int num = 0;
                final ServiceInfo[] res = new ServiceInfo[N];
                for (int i = 0; i < N; i++) {
                    final BPackage.Service s = p.services.get(i);
                    
                    ServiceInfo serviceInfo = generateServiceInfo(s, flags, state, userId);
                    if(serviceInfo == null) continue;
                    if ((flags & PackageManager.GET_META_DATA) != 0) {
                        if(serviceInfo.metaData != null){
                            res[num++] = serviceInfo;
                        }
                    }else{
                        res[num++] = serviceInfo;
                    }
                }
                pi.services = ArrayUtils.trimToSize(res, num);
            }
        }
        if ((flags & PackageManager.GET_PROVIDERS) != 0) {
            pi.providers = null;
            final int N = p.providers.size();
            if (N > 0) {
                int num = 0;
                final ProviderInfo[] res = new ProviderInfo[N];
                for (int i = 0; i < N; i++) {
                    final BPackage.Provider pr = p.providers.get(i);
                    ProviderInfo providerInfo = generateProviderInfo(pr, flags, state, userId);
                    if (providerInfo != null) {
                        res[num++] = providerInfo;
                    }
                }
                pi.providers = ArrayUtils.trimToSize(res, num);
            }
        }
        if ((flags & PackageManager.GET_INSTRUMENTATION) != 0) {
            pi.instrumentation = null;
            int N = p.instrumentation.size();
            if (N > 0) {
                pi.instrumentation = new InstrumentationInfo[N];
                for (int i = 0; i < N; i++) {
                    pi.instrumentation[i] = generateInstrumentationInfo(
                            p.instrumentation.get(i), flags);
                }
            }
        }
        if ((flags & PackageManager.GET_PERMISSIONS) != 0) {
            pi.permissions = null;
            int N = p.permissions.size();
            if (N > 0) {
                pi.permissions = new PermissionInfo[N];
                for (int i = 0; i < N; i++) {
                    pi.permissions[i] = generatePermissionInfo(p.permissions.get(i), flags);
                }
            }
            pi.requestedPermissions = null;
            N = p.requestedPermissions.size();
            if (N > 0) {
                pi.requestedPermissions = new String[N];
                pi.requestedPermissionsFlags = new int[N];
                for (int i = 0; i < N; i++) {
                    final String perm = p.requestedPermissions.get(i);
                    pi.requestedPermissions[i] = perm;
                    




                }
            }
        }
        PackageInfo base = null;
        try {
            base = CloneSpaceCore.getContext().getPackageManager().getPackageInfo(p.packageName, flags);
        } catch (PackageManager.NameNotFoundException ignored) {
        }
        if (base != null) {
            // Virtual install times were passed as 0; zero timestamps
            // look like a broken/sideloaded install to integrity checks.
            if (pi.firstInstallTime == 0) pi.firstInstallTime = base.firstInstallTime;
            if (pi.lastUpdateTime == 0) pi.lastUpdateTime = base.lastUpdateTime;
            long baseLongVersionCode = getLongVersionCode(base);
            if (baseLongVersionCode != 0) setLongVersionCode(pi, baseLongVersionCode);
        }
        if ((flags & PackageManager.GET_SIGNATURES) != 0) {
            if (base == null) {
                pi.signatures = p.mSignatures;
            } else {
                pi.signatures = base.signatures;
            }
        }
        if (BuildCompat.isPie()) {
            if ((flags & PackageManager.GET_SIGNING_CERTIFICATES) != 0) {
                if (base == null) {
                    android.content.pm.Signature[] sigs = (p.mSigningDetails != null && p.mSigningDetails.signatures != null)
                            ? p.mSigningDetails.signatures : p.mSignatures;
                    pi.signingInfo = buildVirtualSigningInfo(sigs);
                } else {
                    pi.signingInfo = base.signingInfo;
                }
            }
        }
        return pi;
    }

    private static android.content.pm.SigningInfo buildVirtualSigningInfo(android.content.pm.Signature[] sigs) {
        if (sigs == null || sigs.length == 0) {
            return null;
        }
        // Build a fresh SigningDetails instance instead of mutating static SigningDetails.UNKNOWN.
        String[] candidateClasses = {
                "android.content.pm.SigningDetails",
                "android.content.pm.PackageParser$SigningDetails"
        };
        for (String className : candidateClasses) {
            try {
                Class<?> detailsClass = Class.forName(className);
                Object details = null;
                for (java.lang.reflect.Constructor<?> c : detailsClass.getDeclaredConstructors()) {
                    Class<?>[] params = c.getParameterTypes();
                    if (params.length == 2
                            && params[0] == android.content.pm.Signature[].class
                            && params[1] == int.class) {
                        c.setAccessible(true);
                        details = c.newInstance(sigs, 2);
                        break;
                    }
                }
                if (details == null) {
                    for (java.lang.reflect.Constructor<?> c : detailsClass.getDeclaredConstructors()) {
                        Class<?>[] params = c.getParameterTypes();
                        if (params.length == 4
                                && params[0] == android.content.pm.Signature[].class
                                && params[1] == int.class
                                && params[3] == android.content.pm.Signature[].class) {
                            c.setAccessible(true);
                            details = c.newInstance(sigs, 2, null, null);
                            break;
                        }
                    }
                }
                if (details != null) {
                    try {
                        java.lang.reflect.Constructor<android.content.pm.SigningInfo> siCtor =
                                android.content.pm.SigningInfo.class.getDeclaredConstructor(detailsClass);
                        siCtor.setAccessible(true);
                        return siCtor.newInstance(details);
                    } catch (Throwable ignored) {
                    }
                    if (details instanceof PackageParser.SigningDetails) {
                        return BRSigningInfo.get()._new((PackageParser.SigningDetails) details);
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    public static ActivityInfo generateActivityInfo(BPackage.Activity a, int flags, BPackageUserState state, int userId) {
        if (!checkUseInstalledOrHidden(flags, state, a.info.applicationInfo)) {
            return null;
        }
        
        ActivityInfo ai = new ActivityInfo(a.info);
        ai.metaData = a.metaData;
        ai.processName = BPackageManagerService.fixProcessName(ai.packageName, ai.processName);
        ai.applicationInfo = generateApplicationInfo(a.owner, flags, state, userId);
        return ai;
    }

    public static ServiceInfo generateServiceInfo(BPackage.Service s, int flags, BPackageUserState state, int userId) {
        if (!checkUseInstalledOrHidden(flags, state, s.info.applicationInfo)) {
            return null;
        }
        
        ServiceInfo si = new ServiceInfo(s.info);
        si.metaData = s.metaData;
        si.processName = BPackageManagerService.fixProcessName(si.packageName, si.processName);
        si.applicationInfo = generateApplicationInfo(s.owner, flags, state, userId);
        return si;
    }

    public static ProviderInfo generateProviderInfo(BPackage.Provider p, int flags, BPackageUserState state, int userId) {
        if (!checkUseInstalledOrHidden(flags, state, p.info.applicationInfo)) {
            return null;
        }
        
        ProviderInfo pi = new ProviderInfo(p.info);
        if (pi.authority == null)
            return null;
        pi.metaData = p.metaData;
        pi.processName = BPackageManagerService.fixProcessName(pi.packageName, pi.processName);
        if ((flags & PackageManager.GET_URI_PERMISSION_PATTERNS) == 0) {
            pi.uriPermissionPatterns = null;
        }
        pi.applicationInfo = generateApplicationInfo(p.owner, flags, state, userId);
        return pi;
    }

    public static PermissionInfo generatePermissionInfo(
            BPackage.Permission p, int flags) {
        if (p == null) return null;
        if ((flags & PackageManager.GET_META_DATA) == 0) {
            return p.info;
        }
        PermissionInfo pi = new PermissionInfo(p.info);
        pi.metaData = p.metaData;
        return pi;
    }

    public static InstrumentationInfo generateInstrumentationInfo(
            BPackage.Instrumentation i, int flags) {
        if (i == null) return null;
        if ((flags & PackageManager.GET_META_DATA) == 0) {
            return i.info;
        }
        InstrumentationInfo ii = new InstrumentationInfo(i.info);
        ii.metaData = i.metaData;
        return ii;
    }

    public static ApplicationInfo generateApplicationInfo(BPackage p, int flags, BPackageUserState state, int userId) {
        if (!checkUseInstalledOrHidden(flags, state, p.applicationInfo)) {
            return null;
        }
        ApplicationInfo baseApplication;
        try {
            baseApplication = CloneSpaceCore.getPackageManager().getApplicationInfo(CloneSpaceCore.getHostPkg(), flags);
        } catch (Exception e) {
            return null;
        }
        String sourceDir = p.baseCodePath;
        if (p.applicationInfo == null) {
            p.applicationInfo = CloneSpaceCore.getPackageManager()
                    .getPackageArchiveInfo(sourceDir, 0).applicationInfo;
        }
        ApplicationInfo ai = new ApplicationInfo(p.applicationInfo);
        if ((flags & PackageManager.GET_META_DATA) != 0) {
            ai.metaData = p.mAppMetaData;
        }
        BEnvironment.ensureDataDirs(ai.packageName, userId);
        ai.dataDir = BEnvironment.getDataDir(ai.packageName, userId).getAbsolutePath();
        ai.nativeLibraryDir = BEnvironment.getAppLibDir(ai.packageName).getAbsolutePath();
        ai.processName = BPackageManagerService.fixProcessName(p.packageName, ai.packageName);
        ai.publicSourceDir = sourceDir;
        ai.sourceDir = sourceDir;
        ai.splitNames = p.splitNames;
        ai.splitSourceDirs = p.splitCodePaths;
        ai.splitPublicSourceDirs = p.splitCodePaths;
        ai.uid = p.mExtras.appId;
        // Archive-parsed ApplicationInfo never carries FLAG_SYSTEM /
        // FLAG_UPDATED_SYSTEM_APP (the real PM sets those for /system
        // apps). Virtual GMS/vending/gsf therefore did not look like
        // system apps to availability checks. Inherit those two bits
        // from the host's real package when present (cached).
        ai.flags |= hostSystemFlags(ai.packageName);
        // GoogleApiAvailability returns SERVICE_DISABLED when GMS looks disabled.
        if (com.silospace.engine.core.GmsCore.isGoogleAppOrService(p.packageName)) {
            ai.enabled = true;
        }


        if (BuildCompat.isL()) {
            BRApplicationInfoL.get(ai)._set_primaryCpuAbi(Build.CPU_ABI);
            BRApplicationInfoL.get(ai)._set_scanPublicSourceDir(sourceDir);
            BRApplicationInfoL.get(ai)._set_scanSourceDir(sourceDir);
        }
        if (BuildCompat.isN()) {
            ai.deviceProtectedDataDir = BEnvironment.getDeDataDir(p.packageName, userId).getAbsolutePath();

            if (BRApplicationInfoN.get(ai)._check_deviceEncryptedDataDir() != null) {
                BRApplicationInfoN.get(ai)._set_deviceEncryptedDataDir(ai.deviceProtectedDataDir);
            }
            if (BRApplicationInfoN.get(ai)._check_credentialEncryptedDataDir() != null) {
                BRApplicationInfoN.get(ai)._set_credentialEncryptedDataDir(ai.dataDir);
            }
            if (BRApplicationInfoN.get(ai)._check_deviceProtectedDataDir() != null) {
                BRApplicationInfoN.get(ai)._set_deviceProtectedDataDir(ai.deviceProtectedDataDir);
            }
            if (BRApplicationInfoN.get(ai)._check_credentialProtectedDataDir() != null) {
                BRApplicationInfoN.get(ai)._set_credentialProtectedDataDir(ai.dataDir);
            }
        }
        fixJar(ai);
        return ai;
    }

    private static final java.util.Map<String, Integer> HOST_SYSTEM_FLAGS =
            new java.util.concurrent.ConcurrentHashMap<>();

    private static int hostSystemFlags(String packageName) {
        if (packageName == null) return 0;
        Integer cached = HOST_SYSTEM_FLAGS.get(packageName);
        if (cached != null) return cached;
        int result = 0;
        try {
            ApplicationInfo host = CloneSpaceCore.getPackageManager()
                    .getApplicationInfo(packageName, 0);
            if (host != null) {
                result = host.flags & (ApplicationInfo.FLAG_SYSTEM
                        | ApplicationInfo.FLAG_UPDATED_SYSTEM_APP);
            }
        } catch (Throwable ignored) {
            // Not installed on host (APK-file clone): no system bits.
        }
        HOST_SYSTEM_FLAGS.put(packageName, result);
        return result;
    }

    private static boolean checkUseInstalledOrHidden(int flags, BPackageUserState state,
                                                     ApplicationInfo appInfo) {
        if (AppSystemEnv.isBlackPackage(appInfo.packageName))
            return false;
        
        if (!state.installed || state.hidden) {
            return false;
        }
        return true;
    }

    private static void fixJar(ApplicationInfo info) {
        String APACHE_LEGACY_JAR = "/system/framework/org.apache.http.legacy.boot.jar";
        String APACHE_LEGACY_JAR_Q = "/system/framework/org.apache.http.legacy.jar";
        Set<String> sharedLibraryFileList = new HashSet<>();
        if (BuildCompat.isQ()) {
            if (!FileUtils.isExist(APACHE_LEGACY_JAR_Q)) {
                sharedLibraryFileList.add(APACHE_LEGACY_JAR);
            } else {
                sharedLibraryFileList.add(APACHE_LEGACY_JAR_Q);
            }
        } else {
            sharedLibraryFileList.add(APACHE_LEGACY_JAR);
        }





        info.sharedLibraryFiles = sharedLibraryFileList.toArray(new String[]{});
    }

    public static Resources getResources(Context context, ApplicationInfo appInfo) {
        BPackageSettings ps = BPackageManagerService.get().getBPackageSetting(appInfo.packageName);
        if (ps != null) {
            AssetManager assets = BRAssetManager.get()._new();
            BRAssetManager.get(assets).addAssetPath(ps.pkg.baseCodePath);
            if (ps.pkg.splitCodePaths != null) {
                for (String splitPath : ps.pkg.splitCodePaths) {
                    BRAssetManager.get(assets).addAssetPath(splitPath);
                }
            }
            Resources hostRes = context.getResources();
            return new Resources(assets, hostRes.getDisplayMetrics(), hostRes.getConfiguration());
        }
        return null;
    }
}
