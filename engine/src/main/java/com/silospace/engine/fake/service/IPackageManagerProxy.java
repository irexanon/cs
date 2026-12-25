package com.silospace.engine.fake.service;

import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.FeatureInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ProviderInfo;
import android.content.pm.ResolveInfo;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.util.Log;

import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import black.android.app.BRActivityThread;
import black.android.app.BRContextImpl;
import black.android.app.ContextImpl;
import black.android.content.pm.BRPackageManager;
import com.silospace.engine.CloneSpaceCore;
import com.silospace.engine.app.BActivityThread;
import com.silospace.engine.core.env.AppSystemEnv;
import com.silospace.engine.core.log.CloneLog;
import com.silospace.engine.core.policy.VirtualPermissionManager;
import com.silospace.engine.fake.FakeCore;
import com.silospace.engine.fake.hook.BinderInvocationStub;
import com.silospace.engine.fake.hook.MethodHook;
import com.silospace.engine.fake.hook.ProxyMethod;
import com.silospace.engine.fake.hook.ProxyMethods;
import com.silospace.engine.fake.service.base.PkgMethodProxy;
import com.silospace.engine.fake.service.base.ValueMethodProxy;
import com.silospace.engine.utils.MethodParameterUtils;
import com.silospace.engine.utils.Reflector;
import com.silospace.engine.utils.Slog;
import com.silospace.engine.utils.compat.BuildCompat;
import com.silospace.engine.utils.compat.ParceledListSliceCompat;


public class IPackageManagerProxy extends BinderInvocationStub {
    public static final String TAG = "PackageManagerStub";

    public IPackageManagerProxy() {
        super(BRActivityThread.get().sPackageManager().asBinder());
    }

    @Override
    protected Object getWho() {
        return BRActivityThread.get().sPackageManager();
    }

    @Override
    protected void inject(Object baseInvocation, Object proxyInvocation) {
        BRActivityThread.get()._set_sPackageManager(proxyInvocation);
        replaceSystemService("package");
        Object systemContext = BRActivityThread.get(CloneSpaceCore.mainThread()).getSystemContext();
        BRContextImpl.get(systemContext).getPackageManager();
        PackageManager packageManager = BRContextImpl.get(systemContext).mPackageManager();
        if (packageManager != null) {
            BRPackageManager.get().disableApplicationInfoCache();
            try {
                Reflector.on("android.app.ApplicationPackageManager")
                        .field("mPM")
                        .set(packageManager, proxyInvocation);
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }

    @Override
    public boolean isBadEnv() {
        return BRActivityThread.get().sPackageManager() != getProxyInvocation();
    }

    // Package arguments here name the package being queried/mutated in
    // the virtual space (getPackageInfo, checkSignatures, ...), not a
    // caller package for the real service; rewriting the guest package
    // to the host would make every self-query answer for CloneSpace
    // itself. Hooks that delegate to the real service rewrite
    // explicitly where needed.
    @Override
    protected boolean rewriteGuestPackageArgs() {
        return false;
    }

    @Override
    protected void onBindMethod() {
        super.onBindMethod();
        addMethodHook(new ValueMethodProxy("addOnPermissionsChangeListener", 0));
        addMethodHook(new ValueMethodProxy("removeOnPermissionsChangeListener", 0));
        addMethodHook(new SimpleAudioPermissionHook());
        addMethodHook(new CheckSelfPermission());
        addMethodHook(new ShouldShowRequestPermissionRationale());
        addMethodHook(new RequestPermissions());
        addMethodHook(new DisableIconLoading());
        addMethodHook(new SetSplashScreenTheme());
        addMethodHook(new XiaomiSecurityBypass());
    }

    private static boolean isInSpaceOrGoogle(Intent intent) {
        String pkg = intent == null ? null : (intent.getComponent() != null
                ? intent.getComponent().getPackageName() : intent.getPackage());
        if (pkg == null) return false;
        if (pkg.startsWith("com.google.") || pkg.equals("com.android.vending")) return true;
        try {
            return CloneSpaceCore.getBPackageManager().getPackageInfo(pkg, 0, CloneSpaceCore.getUserId()) != null;
        } catch (Throwable ignored) { return false; }
    }
    private static void crumb(String s) { try { CloneLog.breadcrumb(s); } catch (Throwable ignored) {} }

    private static final java.util.Set<String> CRUMB_ONCE =
            java.util.Collections.synchronizedSet(new java.util.HashSet<String>());

    private static void crumbOnce(String key, String s) {
        if (CRUMB_ONCE.add(key)) crumb(s);
    }

    private static volatile List<String> inSpacePackagesCache;
    private static volatile long inSpacePackagesCacheAt;

    private static List<String> inSpacePackages() {
        List<String> cached = inSpacePackagesCache;
        if (cached != null && System.currentTimeMillis() - inSpacePackagesCacheAt < 30000) {
            return cached;
        }
        List<String> out = new ArrayList<>();
        try {
            String self = CloneSpaceCore.getAppPackageName();
            if (self != null) out.add(self);
            List<ApplicationInfo> apps = CloneSpaceCore.getBPackageManager()
                    .getInstalledApplications(0, CloneSpaceCore.getUserId());
            if (apps != null) {
                for (ApplicationInfo ai : apps) {
                    if (ai != null && ai.packageName != null && !out.contains(ai.packageName)) {
                        out.add(ai.packageName);
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        if (out.size() > 1) {
            inSpacePackagesCache = out;
            inSpacePackagesCacheAt = System.currentTimeMillis();
        }
        return out;
    }

    // IPackageManager AIDL signatures (all Android versions incl. 16):
    // queryIntentServices(Intent, String resolvedType, int flags, int userId)
    // queryIntentActivities(Intent, String resolvedType, int flags, int userId)
    // resolveIntent(Intent, String resolvedType, int flags, int userId)
    // resolveService(Intent, String resolvedType, int flags, int userId)
    // resolvedType is usually null -- reading flags from args[1] NPE'd
    // in toInt and crash-looped Quark (HMS check on a background thread).
    // All four hooks fail soft: any exception returns empty/null,
    // never propagates into the guest.
    @ProxyMethod("queryIntentServices")
    public static class QueryIntentServices extends MethodHook {
        @Override protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            try {
                Intent intent = args != null && args.length > 0 ? (Intent) args[0] : null;
                int flags = args != null && args.length > 2
                        ? MethodParameterUtils.toInt(args[2]) : 0;
                if (OaidStubService.isOaidOrGaidIntent(intent)) {
                    ResolveInfo virtualOaid = buildOaidResolveInfo(intent);
                    if (virtualOaid != null) {
                        return ParceledListSliceCompat.create(java.util.Collections.singletonList(virtualOaid));
                    }
                }
                List<ResolveInfo> r = CloneSpaceCore.getBPackageManager()
                        .queryIntentServices(intent, flags, CloneSpaceCore.getUserId());
                if (r == null) r = java.util.Collections.emptyList();
                if (isInSpaceOrGoogle(intent)) crumb("queryIntentServices " + intent + " -> " + r.size());
                if (!r.isEmpty() || isInSpaceOrGoogle(intent)) return ParceledListSliceCompat.create(r);
                return method.invoke(who, args);
            } catch (Throwable t) {
                crumb("queryIntentServices fail-soft empty: " + t);
                return ParceledListSliceCompat.create(java.util.Collections.emptyList());
            }
        }
    }

    @ProxyMethod("queryIntentActivities")
    public static class QueryIntentActivities extends MethodHook {
        @Override protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            try {
                Intent intent = args != null && args.length > 0 ? (Intent) args[0] : null;
                String type = args != null && args.length > 1 ? (String) args[1] : null;
                int flags = args != null && args.length > 2
                        ? MethodParameterUtils.toInt(args[2]) : 0;
                List<ResolveInfo> r = CloneSpaceCore.getBPackageManager()
                        .queryIntentActivities(intent, flags, type, CloneSpaceCore.getUserId());
                if (r == null) r = java.util.Collections.emptyList();
                if (!r.isEmpty() || isInSpaceOrGoogle(intent)) return ParceledListSliceCompat.create(r);
                return method.invoke(who, args);
            } catch (Throwable t) {
                crumb("queryIntentActivities fail-soft empty: " + t);
                return ParceledListSliceCompat.create(java.util.Collections.emptyList());
            }
        }
    }

    @ProxyMethod("resolveIntent")
    public static class ResolveIntent extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            try {
                Intent intent = args != null && args.length > 0 ? (Intent) args[0] : null;
                String resolvedType = args != null && args.length > 1 ? (String) args[1] : null;
                int flags = args != null && args.length > 2
                        ? MethodParameterUtils.toInt(args[2]) : 0;
                ResolveInfo resolveInfo = CloneSpaceCore.getBPackageManager().resolveIntent(intent, resolvedType, flags, CloneSpaceCore.getUserId());
                if (isInSpaceOrGoogle(intent)) crumb("resolveIntent " + intent + " -> " + resolveInfo);
                if (resolveInfo != null || isInSpaceOrGoogle(intent)) return resolveInfo;
                return method.invoke(who, args);
            } catch (Throwable t) {
                crumb("resolveIntent fail-soft null: " + t);
                return null;
            }
        }
    }

    @ProxyMethod("resolveService")
    public static class ResolveService extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            try {
                Intent intent = args != null && args.length > 0 ? (Intent) args[0] : null;
                String resolvedType = args != null && args.length > 1 ? (String) args[1] : null;
                int flags = args != null && args.length > 2
                        ? MethodParameterUtils.toInt(args[2]) : 0;
                if (OaidStubService.isOaidOrGaidIntent(intent)) {
                    ResolveInfo virtualOaid = buildOaidResolveInfo(intent);
                    if (virtualOaid != null) {
                        return virtualOaid;
                    }
                }
                ResolveInfo resolveInfo = CloneSpaceCore.getBPackageManager().resolveService(intent, flags, resolvedType, CloneSpaceCore.getUserId());
                // Never fall back to the real PM for in-space/Google services:
                // it returns the REAL GMS service, bind then hits real GMS with
                // a guest calling package and fails / leaks out of the space.
                if (isInSpaceOrGoogle(intent)) crumb("resolveService " + intent + " -> "
                        + (resolveInfo == null ? "null" : resolveInfo.serviceInfo.packageName + "/" + resolveInfo.serviceInfo.name));
                if (resolveInfo != null || isInSpaceOrGoogle(intent)) return resolveInfo;
                return method.invoke(who, args);
            } catch (Throwable t) {
                crumb("resolveService fail-soft null: " + t);
                return null;
            }
        }
    }

    private static ResolveInfo buildOaidResolveInfo(Intent intent) {
        try {
            ComponentName comp = OaidStubService.virtualComponentForIntent(intent);
            ResolveInfo info = new ResolveInfo();
            android.content.pm.ServiceInfo si = new android.content.pm.ServiceInfo();
            si.packageName = comp.getPackageName();
            si.name = comp.getClassName();
            si.enabled = true;
            si.exported = true;
            ApplicationInfo ai = CloneSpaceCore.getBPackageManager()
                    .getApplicationInfo(si.packageName, 0, CloneSpaceCore.getUserId());
            if (ai == null) {
                ai = new ApplicationInfo();
                ai.packageName = si.packageName;
                ai.processName = si.packageName;
                ai.enabled = true;
                ai.flags = ApplicationInfo.FLAG_SYSTEM | ApplicationInfo.FLAG_INSTALLED;
                ai.uid = CloneSpaceCore.getBUid();
            }
            si.applicationInfo = ai;
            info.serviceInfo = si;
            info.match = android.content.IntentFilter.MATCH_CATEGORY_EMPTY;
            return info;
        } catch (Throwable ignored) {
            return null;
        }
    }

    @ProxyMethod("setComponentEnabledSetting")
    public static class SetComponentEnabledSetting extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return 0;
        }
    }

    private static void applyVirtualPermissionFlags(PackageInfo packageInfo, String packageName) {
        if (packageInfo != null && packageInfo.requestedPermissions != null && packageInfo.requestedPermissionsFlags != null) {
            int userId = CloneSpaceCore.getUserId();
            int len = Math.min(packageInfo.requestedPermissions.length,
                    packageInfo.requestedPermissionsFlags.length);
            for (int i = 0; i < len; i++) {
                String perm = packageInfo.requestedPermissions[i];
                if (perm == null) continue;
                if (VirtualPermissionManager.isExplicitlyDenied(userId, packageName, perm)) {
                    packageInfo.requestedPermissionsFlags[i] &= ~PackageInfo.REQUESTED_PERMISSION_GRANTED;
                } else {
                    packageInfo.requestedPermissionsFlags[i] |= PackageInfo.REQUESTED_PERMISSION_GRANTED;
                }
            }
        }
    }

    private static String extractVersionedPackageName(Object arg) {
        if (arg == null) return null;
        if (arg instanceof String) return (String) arg;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                    && arg instanceof android.content.pm.VersionedPackage) {
                return ((android.content.pm.VersionedPackage) arg).getPackageName();
            }
            java.lang.reflect.Method m = arg.getClass().getMethod("getPackageName");
            Object res = m.invoke(arg);
            return res instanceof String ? (String) res : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    @ProxyMethod("getPackageInfo")
    public static class GetPackageInfo extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            String packageName = (String) args[0];
            int flags = MethodParameterUtils.toInt(args[1]);
            
            
            PackageInfo packageInfo = CloneSpaceCore.getBPackageManager().getPackageInfo(packageName, flags, CloneSpaceCore.getUserId());
            if (packageName != null && (packageName.startsWith("com.google.") || packageName.equals("com.android.vending"))) {
                crumb("avail getPackageInfo " + packageName + " flags=0x" + Integer.toHexString(flags)
                        + " -> " + (packageInfo == null ? "null" : "code=" + packageInfo.versionCode
                        + " sigs=" + (packageInfo.signatures == null ? "null" : packageInfo.signatures.length)
                        + " signingInfo=" + (packageInfo.signingInfo != null)
                        + " enabled=" + (packageInfo.applicationInfo != null && packageInfo.applicationInfo.enabled)
                        + " uid=" + (packageInfo.applicationInfo == null ? -1 : packageInfo.applicationInfo.uid)
                        + " sourceDir=" + (packageInfo.applicationInfo == null ? null : packageInfo.applicationInfo.sourceDir)));
            }
            if (packageInfo != null) {
                applyVirtualPermissionFlags(packageInfo, packageName);
                return packageInfo;
            }
            if (AppSystemEnv.isOpenPackage(packageName)) {
                return method.invoke(who, args);
            }
            return null;
        }
        
    }

    @ProxyMethod("getPackageInfoVersioned")
    public static class GetPackageInfoVersioned extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            String packageName = args != null && args.length > 0 ? extractVersionedPackageName(args[0]) : null;
            int flags = args != null && args.length > 1 ? MethodParameterUtils.toInt(args[1]) : 0;
            if (packageName != null) {
                PackageInfo packageInfo = CloneSpaceCore.getBPackageManager()
                        .getPackageInfo(packageName, flags, CloneSpaceCore.getUserId());
                if (packageInfo != null) {
                    applyVirtualPermissionFlags(packageInfo, packageName);
                    return packageInfo;
                }
                if (AppSystemEnv.isOpenPackage(packageName)) {
                    return method.invoke(who, args);
                }
                return null;
            }
            return method.invoke(who, args);
        }
    }

    @ProxyMethod("isPackageAvailable")
    public static class IsPackageAvailable extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            try {
                String pkg = args != null && args.length > 0 && args[0] instanceof String ? (String) args[0] : null;
                if (pkg != null && CloneSpaceCore.getBPackageManager()
                        .getPackageInfo(pkg, 0, CloneSpaceCore.getUserId()) != null) {
                    return true;
                }
            } catch (Throwable ignored) {
            }
            return method.invoke(who, args);
        }
    }

    @ProxyMethod("getApplicationHiddenSettingAsUser")
    public static class GetApplicationHiddenSettingAsUser extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            try {
                String pkg = args != null && args.length > 0 && args[0] instanceof String ? (String) args[0] : null;
                if (pkg != null && CloneSpaceCore.getBPackageManager()
                        .getPackageInfo(pkg, 0, CloneSpaceCore.getUserId()) != null) {
                    return false;
                }
            } catch (Throwable ignored) {
            }
            return method.invoke(who, args);
        }
    }

    @ProxyMethods({"getPackageGids", "getPackageGidsVersioned"})
    public static class GetPackageGids extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            try {
                String pkg = args != null && args.length > 0 ? extractVersionedPackageName(args[0]) : null;
                if (pkg != null && CloneSpaceCore.getBPackageManager()
                        .getPackageInfo(pkg, 0, CloneSpaceCore.getUserId()) != null) {
                    return new int[0];
                }
            } catch (Throwable ignored) {
            }
            return method.invoke(who, args);
        }
    }

    @ProxyMethod("getPackageUid")
    public static class GetPackageUid extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            try {
                String packageName = args != null && args.length > 0 ? (String) args[0] : null;
                if (packageName != null) {
                    ApplicationInfo ai = CloneSpaceCore.getBPackageManager()
                            .getApplicationInfo(packageName, 0, CloneSpaceCore.getUserId());
                    if (ai != null && ai.uid > 0) {
                        if (packageName.startsWith("com.google.")
                                || packageName.equals("com.android.vending")) {
                            crumbOnce("getPackageUid:" + packageName,
                                    "avail getPackageUid " + packageName + " -> " + ai.uid);
                        }
                        return ai.uid;
                    }
                }
            } catch (Throwable ignored) {
            }
            MethodParameterUtils.replaceFirstAppPkg(args);
            return method.invoke(who, args);
        }
    }

    @ProxyMethod("getNameForUid")
    public static class GetNameForUid extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            try {
                int uid = MethodParameterUtils.toInt(args[0]);
                if (uid == CloneSpaceCore.getHostUid() || uid == BActivityThread.getBUid()) {
                    String self = CloneSpaceCore.getAppPackageName();
                    if (self != null) {
                        crumbOnce("getNameForUid:shared",
                                "avail getNameForUid " + uid + " -> " + self + " (shared guest uid)");
                        return self;
                    }
                }
                List<ApplicationInfo> apps = CloneSpaceCore.getBPackageManager()
                        .getInstalledApplications(0, CloneSpaceCore.getUserId());
                if (apps != null) {
                    for (ApplicationInfo ai : apps) {
                        if (ai != null && ai.uid == uid) return ai.packageName;
                    }
                }
            } catch (Throwable ignored) {
            }
            return method.invoke(who, args);
        }
    }

    @ProxyMethod("getProviderInfo")
    public static class GetProviderInfo extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            ComponentName componentName = (ComponentName) args[0];
            int flags = MethodParameterUtils.toInt(args[1]);
            ProviderInfo providerInfo = CloneSpaceCore.getBPackageManager().getProviderInfo(componentName, flags, CloneSpaceCore.getUserId());
            if (providerInfo != null)
                return providerInfo;
            if (AppSystemEnv.isOpenPackage(componentName)) {
                return method.invoke(who, args);
            }
            return null;
        }
    }

    @ProxyMethod("getReceiverInfo")
    public static class GetReceiverInfo extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            ComponentName componentName = (ComponentName) args[0];
            int flags = MethodParameterUtils.toInt(args[1]);
            ActivityInfo receiverInfo = CloneSpaceCore.getBPackageManager().getReceiverInfo(componentName, flags, CloneSpaceCore.getUserId());
            if (receiverInfo != null)
                return receiverInfo;
            if (AppSystemEnv.isOpenPackage(componentName)) {
                return method.invoke(who, args);
            }
            return null;
        }
    }

    @ProxyMethod("getActivityInfo")
    public static class GetActivityInfo extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            ComponentName componentName = (ComponentName) args[0];
            int flags = MethodParameterUtils.toInt(args[1]);
            ActivityInfo activityInfo = CloneSpaceCore.getBPackageManager().getActivityInfo(componentName, flags, CloneSpaceCore.getUserId());
            if (activityInfo != null)
                return activityInfo;
            if (AppSystemEnv.isOpenPackage(componentName)) {
                return method.invoke(who, args);
            }
            return null;
        }
    }

    @ProxyMethod("getServiceInfo")
    public static class GetServiceInfo extends MethodHook {

        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            ComponentName componentName = (ComponentName) args[0];
            int flags = MethodParameterUtils.toInt(args[1]);
            ServiceInfo serviceInfo = CloneSpaceCore.getBPackageManager().getServiceInfo(componentName, flags, CloneSpaceCore.getUserId());
            if (serviceInfo != null)
                return serviceInfo;
            if (AppSystemEnv.isOpenPackage(componentName)) {
                return method.invoke(who, args);
            }
            return null;
        }
    }

    @ProxyMethod("getInstalledApplications")
    public static class GetInstalledApplications extends MethodHook {

        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            int flags = MethodParameterUtils.toInt(args[0]);
            List<ApplicationInfo> installedApplications = CloneSpaceCore.getBPackageManager().getInstalledApplications(flags, CloneSpaceCore.getUserId());
            return ParceledListSliceCompat.create(installedApplications);
        }
    }

    @ProxyMethod("getInstalledPackages")
    public static class GetInstalledPackages extends MethodHook {

        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            int flags = MethodParameterUtils.toInt(args[0]);
            List<PackageInfo> installedPackages = CloneSpaceCore.getBPackageManager().getInstalledPackages(flags, CloneSpaceCore.getUserId());
            return ParceledListSliceCompat.create(installedPackages);
        }
    }

    @ProxyMethod("getApplicationInfo")
    public static class GetApplicationInfo extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            String packageName = (String) args[0];

            int flags = MethodParameterUtils.toInt(args[1]);



            ApplicationInfo applicationInfo = CloneSpaceCore.getBPackageManager().getApplicationInfo(packageName, flags, CloneSpaceCore.getUserId());
            if (packageName != null && (packageName.startsWith("com.google.") || packageName.equals("com.android.vending"))) {
                crumb("avail getApplicationInfo " + packageName + " flags=0x" + Integer.toHexString(flags)
                        + " -> " + (applicationInfo == null ? "null" : "enabled=" + applicationInfo.enabled
                        + " uid=" + applicationInfo.uid + " sourceDir=" + applicationInfo.sourceDir));
            }
            if (applicationInfo != null) {
                return applicationInfo;
            }
            if (AppSystemEnv.isOpenPackage(packageName)) {
                return method.invoke(who, args);
            }
            return null;
        }
    }

    @ProxyMethod("queryContentProviders")
    public static class QueryContentProviders extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            int flags = MethodParameterUtils.toInt(args[2]);
            List<ProviderInfo> providers = CloneSpaceCore.getBPackageManager().
                    queryContentProviders(CloneSpaceCore.getAppProcessName(), CloneSpaceCore.getBUid(), flags, CloneSpaceCore.getUserId());
            return ParceledListSliceCompat.create(providers);
        }
    }

    @ProxyMethod("queryIntentReceivers")
    public static class QueryBroadcastReceivers extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            Intent intent = MethodParameterUtils.getFirstParam(args, Intent.class);
            String type = MethodParameterUtils.getFirstParam(args, String.class);
            Integer flags = MethodParameterUtils.getFirstParam(args, Integer.class);
            List<ResolveInfo> resolves = CloneSpaceCore.getBPackageManager().queryBroadcastReceivers(intent, flags, type, BActivityThread.getUserId());
            Slog.d(TAG, "queryIntentReceivers: " + resolves);

            
            if (BuildCompat.isN()) {
                return ParceledListSliceCompat.create(resolves);
            }

            
            return resolves;
        }
    }

    @ProxyMethod("resolveContentProvider")
    public static class ResolveContentProvider extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            String authority = (String) args[0];
            int flags = MethodParameterUtils.toInt(args[1]);
            ProviderInfo providerInfo = CloneSpaceCore.getBPackageManager().resolveContentProvider(authority, flags, BActivityThread.getUserId());
            if (providerInfo == null) {
                return method.invoke(who, args);
            }
            return providerInfo;
        }
    }

    @ProxyMethod("canRequestPackageInstalls")
    public static class CanRequestPackageInstalls extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            MethodParameterUtils.replaceFirstAppPkg(args);
            return method.invoke(who, args);
        }
    }

    @ProxyMethod("getPackagesForUid")
    public static class GetPackagesForUid extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            int uid = MethodParameterUtils.toInt(args[0]);
            if (uid == CloneSpaceCore.getHostUid() || uid == BActivityThread.getBUid()) {
                List<String> packages = inSpacePackages();
                if (!packages.isEmpty()) {
                    crumbOnce("getPackagesForUid:shared",
                            "avail getPackagesForUid " + uid + " -> " + packages);
                    return packages.toArray(new String[0]);
                }
            }
            String[] packagesForUid = CloneSpaceCore.getBPackageManager().getPackagesForUid(uid);
            Slog.d(TAG, args[0] + " , " + BActivityThread.getAppProcessName() + " GetPackagesForUid: " + Arrays.toString(packagesForUid));
            return packagesForUid;
        }
    }

    @ProxyMethod("getInstallerPackageName")
    public static class GetInstallerPackageName extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {

            return "com.android.vending";
        }
    }

    @ProxyMethod("getInstallSourceInfo")
    public static class GetInstallSourceInfo extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            // Unhooked, this hit the real PM with the guest package and
            // reported the host-side installer (OEM store / null), which
            // Google apps treat as not Play-installed. Report Play Store
            // consistently with getInstallerPackageName across API 30-36+.
            try {
                Class<?> clazz = Class.forName("android.content.pm.InstallSourceInfo");
                java.lang.reflect.Constructor<?>[] ctors = clazz.getDeclaredConstructors();
                java.lang.reflect.Constructor<?> best = null;
                for (java.lang.reflect.Constructor<?> c : ctors) {
                    Class<?>[] params = c.getParameterTypes();
                    if (params.length < 3) continue;
                    boolean supported = true;
                    for (Class<?> p : params) {
                        if (p != String.class
                                && p != android.content.pm.SigningInfo.class
                                && p != int.class
                                && p != boolean.class) {
                            supported = false;
                            break;
                        }
                    }
                    if (supported && (best == null || params.length > best.getParameterTypes().length)) {
                        best = c;
                    }
                }
                if (best != null) {
                    best.setAccessible(true);
                    Class<?>[] params = best.getParameterTypes();
                    Object[] initArgs = new Object[params.length];
                    for (int i = 0; i < params.length; i++) {
                        if (params[i] == String.class) {
                            initArgs[i] = "com.android.vending";
                        } else if (params[i] == int.class) {
                            initArgs[i] = 2; // PackageInstaller.PACKAGE_SOURCE_STORE
                        } else if (params[i] == boolean.class) {
                            initArgs[i] = false;
                        } else {
                            initArgs[i] = null; // SigningInfo
                        }
                    }
                    return best.newInstance(initArgs);
                }
            } catch (Throwable ignored) {
            }
            return method.invoke(who, args);
        }
    }

    @ProxyMethod("getSharedLibraries")
    public static class GetSharedLibraries extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            
            return ParceledListSliceCompat.create(new ArrayList<>());
        }
    }


    // Unhooked, these hit the REAL PM: on China ROMs real GMS is often
    // disabled, so getApplicationEnabledSetting reported DISABLED and
    // GoogleApiAvailability-style checks judged in-space GMS unusable
    // even though the clone GMS is installed and enabled.
    @ProxyMethod("getApplicationEnabledSetting")
    public static class GetApplicationEnabledSetting extends MethodHook {
        @Override protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            try {
                String pkg = args != null && args.length > 0 ? (String) args[0] : null;
                if (pkg != null && CloneSpaceCore.getBPackageManager()
                        .getPackageInfo(pkg, 0, CloneSpaceCore.getUserId()) != null) {
                    if (pkg.startsWith("com.google.") || pkg.equals("com.android.vending"))
                        crumb("avail getApplicationEnabledSetting " + pkg + " -> ENABLED(virtual)");
                    return PackageManager.COMPONENT_ENABLED_STATE_ENABLED;
                }
            } catch (Throwable t) { crumb("getApplicationEnabledSetting fail-soft: " + t); }
            return method.invoke(who, args);
        }
    }

    // Unhooked, checkSignatures compared the REAL host installs; for
    // in-space packages compare virtual signatures instead.
    @ProxyMethod("checkSignatures")
    public static class CheckSignatures extends MethodHook {
        @Override protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            try {
                String a = args != null && args.length > 0 ? (String) args[0] : null;
                String b = args != null && args.length > 1 ? (String) args[1] : null;
                PackageInfo pa = a == null ? null : CloneSpaceCore.getBPackageManager()
                        .getPackageInfo(a, PackageManager.GET_SIGNATURES, CloneSpaceCore.getUserId());
                PackageInfo pb = b == null ? null : CloneSpaceCore.getBPackageManager()
                        .getPackageInfo(b, PackageManager.GET_SIGNATURES, CloneSpaceCore.getUserId());
                if (pa != null && pb != null) {
                    int r = (pa.signatures != null && pb.signatures != null
                            && pa.signatures.length > 0 && pb.signatures.length > 0
                            && pa.signatures[0].equals(pb.signatures[0]))
                            ? PackageManager.SIGNATURE_MATCH : PackageManager.SIGNATURE_NO_MATCH;
                    crumb("avail checkSignatures " + a + " vs " + b + " -> " + r);
                    return r;
                }
                crumb("avail checkSignatures " + a + " vs " + b + " -> real PM (not both in space)");
            } catch (Throwable t) { crumb("checkSignatures fail-soft: " + t); }
            return method.invoke(who, args);
        }
    }

    @ProxyMethod("checkUidSignatures")
    public static class CheckUidSignatures extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            try {
                int uid1 = MethodParameterUtils.toInt(args[0]);
                int uid2 = MethodParameterUtils.toInt(args[1]);
                String[] p1 = CloneSpaceCore.getBPackageManager().getPackagesForUid(uid1);
                String[] p2 = CloneSpaceCore.getBPackageManager().getPackagesForUid(uid2);
                if (p1 != null && p1.length > 0 && p2 != null && p2.length > 0) {
                    PackageInfo pa = CloneSpaceCore.getBPackageManager()
                            .getPackageInfo(p1[0], PackageManager.GET_SIGNATURES, CloneSpaceCore.getUserId());
                    PackageInfo pb = CloneSpaceCore.getBPackageManager()
                            .getPackageInfo(p2[0], PackageManager.GET_SIGNATURES, CloneSpaceCore.getUserId());
                    if (pa != null && pb != null && pa.signatures != null && pb.signatures != null
                            && pa.signatures.length > 0 && pb.signatures.length > 0) {
                        return pa.signatures[0].equals(pb.signatures[0])
                                ? PackageManager.SIGNATURE_MATCH
                                : PackageManager.SIGNATURE_NO_MATCH;
                    }
                }
            } catch (Throwable t) {
                crumb("checkUidSignatures fail-soft: " + t);
            }
            return method.invoke(who, args);
        }
    }

    private static boolean packageMatchesCert(String pkg, byte[] cert, int type) throws Exception {
        PackageInfo pi = CloneSpaceCore.getBPackageManager()
                .getPackageInfo(pkg, PackageManager.GET_SIGNATURES, CloneSpaceCore.getUserId());
        if (pi == null || pi.signatures == null || pi.signatures.length == 0) {
            return false;
        }
        for (android.content.pm.Signature sig : pi.signatures) {
            if (sig == null) continue;
            if (type == PackageManager.CERT_INPUT_RAW_X509 && java.util.Arrays.equals(sig.toByteArray(), cert)) {
                return true;
            }
            if (type == PackageManager.CERT_INPUT_SHA256) {
                byte[] digest = java.security.MessageDigest.getInstance("SHA-256").digest(sig.toByteArray());
                if (java.util.Arrays.equals(digest, cert)) {
                    return true;
                }
            }
        }
        return false;
    }

    @ProxyMethods({"hasSigningCertificate", "hasUidSigningCertificate"})
    public static class HasSigningCertificate extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            try {
                if (args != null && args.length >= 3 && args[1] instanceof byte[]) {
                    byte[] cert = (byte[]) args[1];
                    int type = MethodParameterUtils.toInt(args[2]);
                    if (args[0] instanceof String) {
                        String pkg = (String) args[0];
                        PackageInfo pi = CloneSpaceCore.getBPackageManager()
                                .getPackageInfo(pkg, PackageManager.GET_SIGNATURES, CloneSpaceCore.getUserId());
                        if (pi != null) {
                            return packageMatchesCert(pkg, cert, type);
                        }
                    } else if (args[0] instanceof Integer) {
                        int uid = (Integer) args[0];
                        List<String> candidates = new ArrayList<>();
                        if (uid == CloneSpaceCore.getHostUid() || uid == BActivityThread.getBUid()) {
                            candidates.addAll(inSpacePackages());
                        }
                        String[] byUid = CloneSpaceCore.getBPackageManager().getPackagesForUid(uid);
                        if (byUid != null) {
                            for (String p : byUid) {
                                if (p != null && !candidates.contains(p)) {
                                    candidates.add(p);
                                }
                            }
                        }
                        if (!candidates.isEmpty()) {
                            for (String pkg : candidates) {
                                if (packageMatchesCert(pkg, cert, type)) {
                                    return true;
                                }
                            }
                            return false;
                        }
                    }
                }
            } catch (Throwable t) {
                crumb("hasSigningCertificate fail-soft: " + t);
            }
            return method.invoke(who, args);
        }
    }

    // China-ROM GMS restriction features. cn.google marks a CN SKU and
    // cn.google.services marks restricted China GMS (declared via
    // /system/etc/permissions/services.cn.google.xml on vivo/Xiaomi/OPPO
    // China firmware); Google code treats either as "China device, limit
    // Google services" (e.g. GMS TapAndPay CN-SKU check, CTS isNoGooglePlayStore).
    // A space with GMS installed simulates a global GMS device, so these
    // must consistently read absent. cn.google already read false on the
    // test vivo (it only declares cn.google.services), but
    // getSystemAvailableFeatures was unhooked and leaked the real list,
    // contradicting hasSystemFeature. Keep both APIs consistent.
    private static boolean isCnGoogleFeature(String f) {
        return "cn.google".equals(f) || "cn.google.services".equals(f);
    }

    private static boolean gmsInSpace() {
        try {
            return CloneSpaceCore.getBPackageManager().getPackageInfo(
                    "com.google.android.gms", 0, CloneSpaceCore.getUserId()) != null;
        } catch (Throwable t) { return false; }
    }

    @ProxyMethod("hasSystemFeature")
    public static class HasSystemFeature extends MethodHook {
        @Override protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            String f = null;
            try {
                f = args != null && args.length > 0 ? String.valueOf(args[0]) : null;
                if (isCnGoogleFeature(f) && gmsInSpace()) {
                    crumb("avail hasSystemFeature " + f + " -> false (global GMS space)");
                    return false;
                }
                // Global GMS devices declare the services updater feature;
                // China ROMs may omit it. Present it when GMS is in space.
                if ("com.google.android.feature.services_updater".equals(f) && gmsInSpace()) {
                    crumb("avail hasSystemFeature " + f + " -> true (global GMS space)");
                    return true;
                }
            } catch (Throwable t) { crumb("hasSystemFeature fail-soft: " + t); }
            Object r = method.invoke(who, args);
            try {
                if (f != null && (f.contains("google") || f.startsWith("cn.")))
                    crumb("avail hasSystemFeature " + f + " -> " + r);
            } catch (Throwable ignored) {}
            return r;
        }
    }

    @ProxyMethod("getSystemAvailableFeatures")
    public static class GetSystemAvailableFeatures extends MethodHook {
        @Override protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            Object r = method.invoke(who, args);
            try {
                if (!gmsInSpace() || !(r instanceof FeatureInfo[])) return r;
                List<FeatureInfo> out = new ArrayList<>();
                boolean hasUpdater = false;
                int stripped = 0;
                for (FeatureInfo fi : (FeatureInfo[]) r) {
                    if (fi == null) continue;
                    if (isCnGoogleFeature(fi.name)) { stripped++; continue; }
                    if ("com.google.android.feature.services_updater".equals(fi.name)) hasUpdater = true;
                    out.add(fi);
                }
                if (!hasUpdater) {
                    FeatureInfo fi = new FeatureInfo();
                    fi.name = "com.google.android.feature.services_updater";
                    out.add(fi);
                }
                crumb("avail getSystemAvailableFeatures -> " + out.size()
                        + " (stripped cn-google=" + stripped + ", updater=" + (!hasUpdater ? "added" : "present") + ")");
                return out.toArray(new FeatureInfo[0]);
            } catch (Throwable t) {
                crumb("getSystemAvailableFeatures fail-soft: " + t);
                return r;
            }
        }
    }

    @ProxyMethod("getComponentEnabledSetting")
    public static class getComponentEnabledSetting extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            ComponentName componentName = (ComponentName) args[0];
            String packageName = componentName.getPackageName();
            ApplicationInfo applicationInfo = CloneSpaceCore.getBPackageManager().getApplicationInfo(packageName,0, BActivityThread.getUserId());





            if(applicationInfo != null){
                return PackageManager.COMPONENT_ENABLED_STATE_DEFAULT;
            }
            if (AppSystemEnv.isOpenPackage(componentName)) {
                return method.invoke(who, args);
            }
            throw new IllegalArgumentException();
        }
    }





    @ProxyMethod("checkPermission")
    public static class SimpleAudioPermissionHook extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            String permission = (String) args[0];
            String packageName = (String) args[1];

            if (VirtualPermissionCheck.isExplicitlyDenied(permission, packageName)) {
                return PackageManager.PERMISSION_DENIED;
            }

            Integer virtual = VirtualPermissionCheck.checkByPackage(permission, packageName);
            if (virtual != null) {
                if (virtual == PackageManager.PERMISSION_GRANTED
                        || VirtualPermissionManager.isRuntimeDangerousPermission(permission)) {
                    return virtual;
                }
            }

            if (isAudioPermission(permission)) {
                Slog.d(TAG, "SimpleAudioPermissionHook: Granting audio permission: " + permission + " to " + packageName);
                return PackageManager.PERMISSION_GRANTED;
            }

            if (isStorageOrMediaPermission(permission)) {
                Slog.d(TAG, "SimpleAudioPermissionHook: Granting storage/media permission: " + permission + " to " + packageName);
                return PackageManager.PERMISSION_GRANTED;
            }

            if (isNotificationOrXiaomiPermission(permission)) {
                Slog.d(TAG, "SimpleAudioPermissionHook: Granting notification/Xiaomi permission: " + permission + " to " + packageName);
                return PackageManager.PERMISSION_GRANTED;
            }

            return method.invoke(who, args);
        }
    }

    @ProxyMethod("checkSelfPermission")
    public static class CheckSelfPermission extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            String permission = (String) args[0];
            String packageName = (String) args[1];

            if (VirtualPermissionCheck.isExplicitlyDenied(permission, packageName)) {
                return PackageManager.PERMISSION_DENIED;
            }

            Integer virtual = VirtualPermissionCheck.checkByPackage(permission, packageName);
            if (virtual != null) {
                if (virtual == PackageManager.PERMISSION_GRANTED
                        || VirtualPermissionManager.isRuntimeDangerousPermission(permission)) {
                    return virtual;
                }
            }

            if (isAudioPermission(permission)) {
                Slog.d(TAG, "CheckSelfPermission: Granting audio permission: " + permission + " to " + packageName);
                return PackageManager.PERMISSION_GRANTED;
            }

            if (isStorageOrMediaPermission(permission)) {
                Slog.d(TAG, "CheckSelfPermission: Granting storage/media permission: " + permission + " to " + packageName);
                return PackageManager.PERMISSION_GRANTED;
            }

            if (isNotificationOrXiaomiPermission(permission)) {
                Slog.d(TAG, "CheckSelfPermission: Granting notification/Xiaomi permission: " + permission + " to " + packageName);
                return PackageManager.PERMISSION_GRANTED;
            }

            return method.invoke(who, args);
        }
    }

    @ProxyMethod("checkUidPermission")
    public static class CheckUidPermission extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            String permission = (String) args[0];
            int uid = MethodParameterUtils.toInt(args[1]);
            if (VirtualPermissionCheck.isExplicitlyDeniedByUid(permission, uid)) {
                return PackageManager.PERMISSION_DENIED;
            }
            Integer virtual = VirtualPermissionCheck.checkByUid(permission, uid);
            if (virtual != null) {
                if (virtual == PackageManager.PERMISSION_GRANTED
                        || VirtualPermissionManager.isRuntimeDangerousPermission(permission)) {
                    return virtual;
                }
            }
            if (isAudioPermission(permission)
                    || isStorageOrMediaPermission(permission)
                    || isNotificationOrXiaomiPermission(permission)) {
                return PackageManager.PERMISSION_GRANTED;
            }
            return method.invoke(who, args);
        }
    }

    @ProxyMethod("shouldShowRequestPermissionRationale")
    public static class ShouldShowRequestPermissionRationale extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            String permission = (String) args[0];
            String packageName = (String) args[1];

            if (VirtualPermissionCheck.isExplicitlyDenied(permission, packageName)) {
                return false;
            }

            if (isAudioPermission(permission)) {
                Slog.d(TAG, "ShouldShowRequestPermissionRationale: Not showing rationale for audio permission: " + permission);
                return false;
            }

            if (isStorageOrMediaPermission(permission)) {
                Slog.d(TAG, "ShouldShowRequestPermissionRationale: Not showing rationale for storage/media permission: " + permission);
                return false;
            }

            if (isNotificationOrXiaomiPermission(permission)) {
                Slog.d(TAG, "ShouldShowRequestPermissionRationale: Not showing rationale for notification/Xiaomi permission: " + permission);
                return false;
            }

            return method.invoke(who, args);
        }
    }

    @ProxyMethod("requestPermissions")
    public static class RequestPermissions extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            String[] permissions = (String[]) args[0];
            String packageName = (String) args[1];
            
            
            
            if (permissions != null) {
                Slog.d(TAG, "RequestPermissions: Allowing permission request flow for: " + java.util.Arrays.toString(permissions));
            }
            
            return method.invoke(who, args);
        }
    }

    @ProxyMethod("getDrawable")
    public static class DisableIconLoading extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            try {
                return method.invoke(who, args);
            } catch (Throwable t) {
                Slog.d(TAG, "getDrawable fallback null after error: " + t.getMessage());
                return null;
            }
        }
    }

    
    private static boolean isStorageOrMediaPermission(String permission) {
        if (permission == null) return false;
        
        if (permission.equals(android.Manifest.permission.READ_EXTERNAL_STORAGE)
                || permission.equals(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)) {
            return true;
        }
        
        if (permission.equals(android.Manifest.permission.READ_MEDIA_AUDIO)
                || permission.equals(android.Manifest.permission.READ_MEDIA_VIDEO)
                || permission.equals(android.Manifest.permission.READ_MEDIA_IMAGES)
                || permission.equals("android.permission.READ_MEDIA_VISUAL")
                || permission.equals("android.permission.READ_MEDIA_AURAL")
                || permission.equals(android.Manifest.permission.ACCESS_MEDIA_LOCATION)) {
            return true;
        }
        
        if (permission.equals("android.permission.READ_MEDIA_AUDIO_USER_SELECTED")
                || permission.equals("android.permission.READ_MEDIA_VIDEO_USER_SELECTED")
                || permission.equals("android.permission.READ_MEDIA_IMAGES_USER_SELECTED")
                || permission.equals("android.permission.READ_MEDIA_VISUAL_USER_SELECTED")
                || permission.equals("android.permission.READ_MEDIA_AURAL_USER_SELECTED")) {
            return true;
        }
        return false;
    }

    
    private static boolean isAudioPermission(String permission) {
        if (permission == null) return false;
        return permission.equals(android.Manifest.permission.RECORD_AUDIO)
                || permission.equals(android.Manifest.permission.CAPTURE_AUDIO_OUTPUT)
                || permission.equals(android.Manifest.permission.MODIFY_AUDIO_SETTINGS)
                || permission.equals("android.permission.FOREGROUND_SERVICE_MICROPHONE")
                || permission.equals("android.permission.FOREGROUND_SERVICE_MEDIA_PROJECTION")
                || permission.equals("android.permission.FOREGROUND_SERVICE_CAMERA")
                || permission.equals("android.permission.FOREGROUND_SERVICE_LOCATION")
                || permission.equals("android.permission.FOREGROUND_SERVICE_HEALTH")
                || permission.equals("android.permission.FOREGROUND_SERVICE_DATA_SYNC")
                || permission.equals("android.permission.FOREGROUND_SERVICE_SPECIAL_USE")
                || permission.equals("android.permission.FOREGROUND_SERVICE_SYSTEM_EXEMPTED")
                || permission.equals("android.permission.FOREGROUND_SERVICE_PHONE_CALL")
                || permission.equals("android.permission.FOREGROUND_SERVICE_CONNECTED_DEVICE");
    }
    
    
    private static boolean isNotificationOrXiaomiPermission(String permission) {
        if (permission == null) return false;
        
        
        if (permission.equals("android.permission.POST_NOTIFICATIONS")) {
            return true;
        }
        
        
        if (permission.equals("miui.permission.USE_INTERNAL_GENERAL_API") ||
            permission.equals("miui.permission.OPTIMIZE_POWER") ||
            permission.equals("miui.permission.RUN_IN_BACKGROUND") ||
            permission.equals("miui.permission.POST_NOTIFICATIONS") ||
            permission.equals("miui.permission.AUTO_START") ||
            permission.equals("miui.permission.BACKGROUND_POPUP_WINDOW") ||
            permission.equals("miui.permission.SHOW_WHEN_LOCKED") ||
            permission.equals("miui.permission.TURN_SCREEN_ON")) {
            return true;
        }
        
        return false;
    }

    @ProxyMethod("setSplashScreenTheme")
    public static class SetSplashScreenTheme extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            
            
            
            String packageName = args.length > 0 ? (String) args[0] : "unknown";
            Slog.d(TAG, "SetSplashScreenTheme: Bypassing UID check for package: " + packageName);
            
            
            boolean isXiaomi = BuildCompat.isMIUI() || 
                              Build.MANUFACTURER.toLowerCase().contains("xiaomi") ||
                              Build.BRAND.toLowerCase().contains("xiaomi") ||
                              Build.DISPLAY.toLowerCase().contains("hyperos");
                              
            if (isXiaomi) {
                Slog.d(TAG, "SetSplashScreenTheme: Detected Xiaomi/HyperOS, using enhanced bypass");
                
                return null;
            }
            
            
            try {
                return method.invoke(who, args);
            } catch (SecurityException e) {
                Slog.w(TAG, "SetSplashScreenTheme: SecurityException caught, bypassing: " + e.getMessage());
                return null;
            } catch (Exception e) {
                
                if (e.getCause() instanceof SecurityException) {
                    Slog.w(TAG, "SetSplashScreenTheme: SecurityException (wrapped) caught, bypassing: " + e.getCause().getMessage());
                    return null;
                }
                throw e; 
            }
        }
    }

    
    public static class XiaomiSecurityBypass extends MethodHook {
        private static final String[] XIAOMI_SECURITY_METHODS = {
            "setApplicationEnabledSetting",
            "setComponentEnabledSetting", 
            "setInstallLocation",
            "setInstallerPackageName",
            "setPackageStoppedState",
            "setSystemAppState",
            "setApplicationCategoryHint",
            "setApplicationHiddenSettingAsUser",
            "setBlockUninstallForUser",
            "setDefaultBrowserPackageNameAsUser",
            "setDistractingPackageRestrictionsAsUser",
            "setPackagesSuspendedAsUser",
            "setUpdateAvailable",
            "setRequiredForSystemUser",
            "setSystemAppHiddenUntilInstalled",
            "setHarmfulAppWarningEnabled",
            "setKeepUninstalledPackages",
            "verifyIntentFilter",
            "verifyPendingInstall",
            "extendVerificationTimeout",
            "setDefaultHomeActivity",
            "resetApplicationPreferences",
            "clearApplicationProfileData",
            "clearApplicationUserData",
            "deleteApplicationCacheFiles",
            "deleteApplicationCacheFilesAsUser",
            "freeStorageAndNotify",
            "freeStorage",
            "movePackage",
            "movePackageToSd",
            "movePrimaryStorage"
        };

        @Override
        public boolean isEnable() {
            
            return BuildCompat.isMIUI() || 
                   Build.MANUFACTURER.toLowerCase().contains("xiaomi") ||
                   Build.BRAND.toLowerCase().contains("xiaomi") ||
                   Build.DISPLAY.toLowerCase().contains("hyperos");
        }

        @Override
        public String getMethodName() {
            return null; 
        }

        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            String methodName = method.getName();
            
            
            for (String securityMethod : XIAOMI_SECURITY_METHODS) {
                if (securityMethod.equals(methodName)) {
                    Slog.d(TAG, "XiaomiSecurityBypass: Intercepting " + methodName + " on Xiaomi/HyperOS");
                    
                    
                    if (method.getReturnType() == void.class) {
                        return null;
                    }
                    
                    else if (method.getReturnType() == boolean.class) {
                        return true;
                    }
                    
                    else if (method.getReturnType() == int.class) {
                        return 0;
                    }
                    
                    else {
                        return null;
                    }
                }
            }
            
            
            try {
                return method.invoke(who, args);
            } catch (SecurityException e) {
                Slog.w(TAG, "XiaomiSecurityBypass: SecurityException in " + methodName + ", bypassing: " + e.getMessage());
                
                if (method.getReturnType() == boolean.class) {
                    return false;
                } else if (method.getReturnType() == int.class) {
                    return -1;
                } else {
                    return null;
                }
            } catch (Exception e) {
                if (e.getCause() instanceof SecurityException) {
                    Slog.w(TAG, "XiaomiSecurityBypass: SecurityException (wrapped) in " + methodName + ", bypassing: " + e.getCause().getMessage());
                    if (method.getReturnType() == boolean.class) {
                        return false;
                    } else if (method.getReturnType() == int.class) {
                        return -1;
                    } else {
                        return null;
                    }
                }
                throw e;
            }
        }
    }

    @ProxyMethod("getPackageInstaller")
    public static class GetPackageInstaller extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            Object raw = method.invoke(who, args);
            if (!(raw instanceof android.os.IInterface) || raw instanceof java.lang.reflect.Proxy) {
                return raw;
            }
            final android.os.IInterface base = (android.os.IInterface) raw;
            Class<?>[] interfaces = MethodParameterUtils.getAllInterface(base.getClass());
            if (interfaces == null || interfaces.length == 0) {
                return raw;
            }
            return java.lang.reflect.Proxy.newProxyInstance(
                    base.getClass().getClassLoader(),
                    interfaces,
                    (proxy, m, mArgs) -> {
                        String mName = m.getName();
                        if ("asBinder".equals(mName) && (mArgs == null || mArgs.length == 0)) {
                            return base.asBinder();
                        }
                        MethodParameterUtils.replaceGuestPkg(mArgs);
                        MethodParameterUtils.fixAttributionSources(mArgs);
                        try {
                            Object res = m.invoke(base, mArgs);
                            return com.silospace.engine.fake.hook.ClassInvocationStub.guardReturn(
                                    m, res, "IPackageInstallerProxy." + mName);
                        } catch (Throwable t) {
                            Throwable cause = t;
                            while (cause instanceof java.lang.reflect.InvocationTargetException
                                    && cause.getCause() != null) {
                                cause = cause.getCause();
                            }
                            if (cause instanceof SecurityException || cause instanceof IllegalArgumentException) {
                                Slog.w(TAG, "IPackageInstaller failSoft " + mName + ": " + cause.getMessage());
                                Class<?> rt = m.getReturnType();
                                if (rt.getName().endsWith("ParceledListSlice")) {
                                    return ParceledListSliceCompat.create(java.util.Collections.emptyList());
                                }
                                Object fallback = (rt == int.class || rt == long.class) ? -1 : null;
                                return com.silospace.engine.fake.hook.ClassInvocationStub.guardReturn(
                                        m, fallback, "IPackageInstallerProxy.failSoft");
                            }
                            throw cause;
                        }
                    });
        }
    }
}
