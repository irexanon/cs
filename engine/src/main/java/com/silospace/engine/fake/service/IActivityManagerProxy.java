package com.silospace.engine.fake.service;

import android.Manifest;
import android.app.ActivityManager;
import android.app.IServiceConnection;
import android.content.ComponentName;
import android.content.Context;
import android.content.IIntentReceiver;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ProviderInfo;
import android.content.pm.ResolveInfo;
import android.os.IBinder;
import android.os.IInterface;
import android.util.Log;

import java.lang.ref.WeakReference;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Objects;
import java.util.UUID;

import black.android.app.BRActivityManagerNative;
import black.android.app.BRActivityManagerOreo;
import black.android.app.BRLoadedApkReceiverDispatcher;
import black.android.app.BRLoadedApkReceiverDispatcherInnerReceiver;
import black.android.app.BRLoadedApkServiceDispatcher;
import black.android.app.BRLoadedApkServiceDispatcherInnerConnection;
import black.android.content.BRContentProviderNative;
import black.android.content.pm.BRUserInfo;
import black.android.util.BRSingleton;
import com.silospace.engine.CloneSpaceCore;
import com.silospace.engine.app.BActivityThread;
import com.silospace.engine.core.env.AppSystemEnv;
import com.silospace.engine.core.log.CloneLog;
import com.silospace.engine.entity.AppConfig;
import com.silospace.engine.entity.am.RunningAppProcessInfo;
import com.silospace.engine.entity.am.RunningServiceInfo;
import com.silospace.engine.fake.delegate.ContentProviderDelegate;
import com.silospace.engine.fake.delegate.InnerReceiverDelegate;
import com.silospace.engine.fake.delegate.ServiceConnectionDelegate;
import com.silospace.engine.fake.frameworks.BActivityManager;
import com.silospace.engine.fake.frameworks.BPackageManager;
import com.silospace.engine.fake.hook.ClassInvocationStub;
import com.silospace.engine.fake.hook.MethodHook;
import com.silospace.engine.fake.hook.ProxyMethod;
import com.silospace.engine.fake.hook.ScanClass;
import com.silospace.engine.fake.service.base.PkgMethodProxy;
import com.silospace.engine.fake.service.context.providers.ContentProviderStub;
import com.silospace.engine.proxy.ProxyManifest;
import com.silospace.engine.proxy.record.ProxyBroadcastRecord;
import com.silospace.engine.proxy.record.ProxyPendingRecord;
import com.silospace.engine.utils.MethodParameterUtils;
import com.silospace.engine.utils.Reflector;
import com.silospace.engine.utils.compat.ActivityManagerCompat;
import com.silospace.engine.utils.compat.BuildCompat;
import com.silospace.engine.utils.compat.ParceledListSliceCompat;
import com.silospace.engine.utils.compat.TaskDescriptionCompat;
import com.silospace.engine.utils.Slog;

import static android.content.Context.RECEIVER_EXPORTED;
import static android.content.Context.RECEIVER_NOT_EXPORTED;
import static android.content.pm.PackageManager.GET_META_DATA;
import static android.content.pm.PackageManager.PERMISSION_GRANTED;


@ScanClass(ActivityManagerCommonProxy.class)
public class IActivityManagerProxy extends ClassInvocationStub {
    public static final String TAG = "ActivityManagerStub";

    // All guests bind under the host package. Keep isolated renderer instances distinct
    // across guest processes, including a restarted process that reuses a slot/PID.
    private static final String SERVICE_INSTANCE_PREFIX =
            "silospace_" + UUID.randomUUID().toString().replace("-", "") + "_";

    private static final java.util.Set<String> sDeniedMethods =
            java.util.concurrent.ConcurrentHashMap.newKeySet();

    @Override
    protected Object getWho() {
        Object iActivityManager = null;
        if (BuildCompat.isOreo()) {
            iActivityManager = BRActivityManagerOreo.get().IActivityManagerSingleton();
        } else if (BuildCompat.isL()) {
            iActivityManager = BRActivityManagerNative.get().gDefault();
        }
        return BRSingleton.get(iActivityManager).get();
    }

    @Override
    protected void inject(Object base, Object proxy) {
        Object iActivityManager = null;
        if (BuildCompat.isOreo()) {
            iActivityManager = BRActivityManagerOreo.get().IActivityManagerSingleton();
        } else if (BuildCompat.isL()) {
            iActivityManager = BRActivityManagerNative.get().gDefault();
        }
        BRSingleton.get(iActivityManager)._set_mInstance(proxy);
    }

    @Override
    public boolean isBadEnv() {
        return getProxyInvocation() != getWho();
    }

    @Override
    protected void onBindMethod() {
        super.onBindMethod();
        addMethodHook(new PkgMethodProxy("getAppStartMode"));
        addMethodHook(new PkgMethodProxy("setAppLockedVerifying"));
        addMethodHook(new PkgMethodProxy("reportJunkFromApp"));
    }

    @Override
    public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
        try {
            return guardReturn(method, super.invoke(proxy, method, args),
                    "IActivityManagerProxy.invoke");
        } catch (SecurityException e) {
            // Real AMS denied the call (guest package vs host uid).
            // Answer a type-correct failure value: the old prefix table
            // returned null for get*/query* and Boolean for start*/bind*,
            // which unboxes to an NPE/ClassCastException in the guest
            // for int-returning methods (GMS FATAL x12, v0.8.24).
            String methodName = method.getName();
            Slog.w(TAG, "ActivityManager invoke: SecurityException in " + methodName + ", returning safe default", e);
            if (sDeniedMethods.size() < 64 && sDeniedMethods.add(methodName)) {
                try {
                    CloneLog.breadcrumb("ActivityManager SecurityException denied "
                            + methodName + "->" + method.getReturnType().getSimpleName()
                            + ", answered safe default");
                } catch (Throwable ignored) {
                }
            }
            Class<?> type = method.getReturnType();
            boolean startOrBind = methodName.startsWith("start")
                    || methodName.startsWith("bind");
            boolean stopOrUnbind = methodName.startsWith("stop")
                    || methodName.startsWith("unbind");
            if (type == boolean.class) {
                return stopOrUnbind;
            }
            if (type.isPrimitive() && type != void.class) {
                // int startActivity/bindService: 0 means success, so a
                // denied start/bind must not answer 0 or the guest
                // waits forever for a connection that never arrives.
                Object failure = startOrBind ? -1 : 0;
                return guardReturn(method, failure,
                        "IActivityManagerProxy.catchSecurity");
            }
            return guardReturn(method, null,
                    "IActivityManagerProxy.catchSecurity");
        } catch (Exception e) {
            Slog.e(TAG, "ActivityManager invoke: Unexpected error in " + method.getName(), e);
            return guardReturn(method, super.invoke(proxy, method, args),
                    "IActivityManagerProxy.invokeRetry");
        }
    }

    @ProxyMethod("getContentProvider")
    public static class GetContentProvider extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            int authIndex = getAuthIndex();
            Object auth = args[authIndex];
            Object content = null;

            if (auth instanceof String) {
                if (ProxyManifest.isProxy((String) auth)) {
                    return method.invoke(who, args);
                }

                if (BuildCompat.isQ()) {
                    args[1] = CloneSpaceCore.getHostPkg();
                }

                // The GMS fonts provider must come from the in-space
                // (virtual) GMS, not the host's: guests resolve it
                // against the space's GMS (FontsContract queries and
                // openTypedAssetFile go through this provider), and
                // the real-first path wrapped the host provider in
                // ContentProviderStub, which rewrote the mimeType
                // argument to the host package and produced
                // FileNotFoundException "... as type
                // com.silospace.app". Only fall back to the
                // real provider when the space has no fonts provider
                // (GMS not installed in the space).
                boolean isFontsProvider =
                        ((String) auth).startsWith("com.google.android.gms.fonts");
                ProviderInfo virtualProviderInfo = null;
                boolean tryRealFirst = auth.equals("settings")
                        || auth.equals("media")
                        || auth.equals("telephony")
                        || ((String) auth).contains("com.google.android.gms")
                        || ((String) auth).contains("com.android.vending")
                        || ((String) auth).contains("com.google.android.gsf")
                        || auth.equals("com.google.android.gms.chimera")
                        || auth.equals("com.huawei.android.launcher.settings")
                        || auth.equals("com.hihonor.android.launcher.settings");
                if (isFontsProvider) {
                    virtualProviderInfo = CloneSpaceCore.getBPackageManager()
                            .resolveContentProvider(
                                    (String) auth, GET_META_DATA, BActivityThread.getUserId());
                    if (virtualProviderInfo != null) {
                        tryRealFirst = false;
                    }
                }
                if (tryRealFirst) {
                    try {
                        content = method.invoke(who, args);
                    } catch (Throwable t) {
                        // Real Google providers can reject the host uid
                        // (e.g. AppDoctorProvider requires INTERNAL_BROADCAST).
                        // Fall through to the virtual provider below instead
                        // of throwing SecurityException into the guest.
                        Throwable cause = t instanceof java.lang.reflect.InvocationTargetException
                                ? ((java.lang.reflect.InvocationTargetException) t).getCause() : t;
                        if (!(cause instanceof SecurityException)) {
                            throw t;
                        }
                        com.silospace.engine.core.log.CloneLog.breadcrumb(
                                "getContentProvider real denied, virtual fallback auth=" + auth);
                        content = null;
                    }
                    if (content != null) {
                        ContentProviderDelegate.update(content, (String) auth);
                        return content;
                    }
                }
                {
                    

                    ProviderInfo providerInfo = virtualProviderInfo != null
                            ? virtualProviderInfo
                            : CloneSpaceCore.getBPackageManager()
                                    .resolveContentProvider(
                                            (String) auth, GET_META_DATA, BActivityThread.getUserId());
                    if (providerInfo == null) {

                        return null;
                    }

                    
                    IBinder providerBinder = null;
                    if (BActivityThread.getAppPid() != -1) {
                        AppConfig appConfig = CloneSpaceCore.getBActivityManager()
                                .initProcess(
                                        providerInfo.packageName,
                                        providerInfo.processName,
                                        BActivityThread.getUserId());
                        if (appConfig == null) {
                            return null;
                        }
                        if (appConfig.bpid != BActivityThread.getAppPid()) {
                            providerBinder = CloneSpaceCore.getBActivityManager()
                                    .acquireContentProviderClient(providerInfo);
                        }
                        args[authIndex] = ProxyManifest.getProxyAuthorities(appConfig.bpid);
                        args[getUserIndex()] = CloneSpaceCore.getHostUserId();
                    }
                    if (providerBinder == null)
                        return null;

                    content = method.invoke(who, args);
                    if (content == null) {
                        // Real AMS returned no holder for the proxy
                        // authority; Reflector.with(null) would NPE on
                        // getClass(). No provider is the honest answer.
                        return null;
                    }
                    Reflector.with(content).field("info").set(providerInfo);
                    Reflector.with(content)
                            .field("provider")
                            .set(
                                    new ContentProviderStub()
                                            .wrapper(
                                                    BRContentProviderNative.get().asInterface(providerBinder),
                                                    providerInfo.packageName));
                }

                return content;
            }
            return method.invoke(who, args);
        }

        protected int getAuthIndex() {
            
            if (BuildCompat.isQ()) {
                return 2;
            } else {
                return 1;
            }
        }

        protected int getUserIndex() {
            return getAuthIndex() + 1;
        }
    }

    @ProxyMethod("startService")
    public static class StartService extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            Intent intent = (Intent) args[1];
            String resolvedType = (String) args[2];
            ResolveInfo resolveInfo = CloneSpaceCore.getBPackageManager().resolveService(intent, 0, resolvedType, BActivityThread.getUserId());
            if (resolveInfo == null) {
                return method.invoke(who, args);
            }

            int requireForegroundIndex = getRequireForeground();
            boolean requireForeground = false;
            if (requireForegroundIndex != -1) {
                requireForeground = (boolean) args[requireForegroundIndex];
            }
            return CloneSpaceCore.getBActivityManager().startService(intent, resolvedType, requireForeground, BActivityThread.getUserId());
        }

        public int getRequireForeground() {
            if (BuildCompat.isOreo()) {
                return 3;
            }
            return -1;
        }
    }

    @ProxyMethod("stopService")
    public static class StopService extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            try {
                Intent intent = (Intent) args[1];
                String resolvedType = (String) args[2];
                
                                        
                        if (intent != null && intent.getComponent() != null) {
                            String servicePackage = intent.getComponent().getPackageName();
                            String currentPackage = BActivityThread.getAppPackageName();

                            
                            if (!servicePackage.equals(currentPackage)) {
                                Slog.w(TAG, "StopService: Attempting to stop service from different package: " +
                                        servicePackage + " (current: " + currentPackage + "), returning false");
                                return false;
                            }
                        }
                
                return CloneSpaceCore.getBActivityManager().stopService(intent, resolvedType, BActivityThread.getUserId());
            } catch (SecurityException e) {
                Slog.w(TAG, "StopService: SecurityException caught, returning false", e);
                return false;
            } catch (Exception e) {
                Slog.e(TAG, "StopService: Error stopping service", e);
                return false;
            }
        }
    }

    @ProxyMethod("stopServiceToken")
    public static class StopServiceToken extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            try {
                ComponentName componentName = (ComponentName) args[0];
                IBinder token = (IBinder) args[1];
                
                                        
                        if (componentName != null) {
                            String servicePackage = componentName.getPackageName();
                            String currentPackage = BActivityThread.getAppPackageName();

                            
                            if (!servicePackage.equals(currentPackage)) {
                                Slog.w(TAG, "StopServiceToken: Attempting to stop service from different package: " +
                                        servicePackage + " (current: " + currentPackage + "), returning true");
                                return true;
                            }
                        }
                
                CloneSpaceCore.getBActivityManager().stopServiceToken(componentName, token, BActivityThread.getUserId());
                return true;
            } catch (SecurityException e) {
                Slog.w(TAG, "StopServiceToken: SecurityException caught, returning true", e);
                return true;
            } catch (Exception e) {
                Slog.e(TAG, "StopServiceToken: Error stopping service token", e);
                return true;
            }
        }
    }

    @ProxyMethod("setActivityLocusContext")
    public static class SetActivityLocusContext extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            try {
                                        
                        if (args != null && args.length >= 2) {
                            String targetPackage = (String) args[1];
                            String currentPackage = BActivityThread.getAppPackageName();

                            
                            if (targetPackage != null && !targetPackage.equals(currentPackage)) {
                                Slog.w(TAG, "SetActivityLocusContext: Attempting to set locus context for different package: " +
                                        targetPackage + " (current: " + currentPackage + "), returning success");
                                return null; 
                            }
                        }
                
                
                return method.invoke(who, args);
            } catch (SecurityException e) {
                Slog.w(TAG, "SetActivityLocusContext: SecurityException caught, returning success", e);
                return null; 
            } catch (Exception e) {
                Slog.e(TAG, "SetActivityLocusContext: Error setting locus context", e);
                return null; 
            }
        }
    }

    public static Object BindServiceCommon(Object who, Method method, Object[] args,int callingPackageIndex) throws Throwable {
        if (args == null || args.length < 5) {
            return method.invoke(who, args);
        }
        args = args.clone();
        if (callingPackageIndex == 7 && args.length > 6 && args[6] instanceof String) {
            args[6] = SERVICE_INSTANCE_PREFIX + args[6];
        }
        try {
            Intent intent = (Intent) args[2];
            String resolvedType = (String) args[3];
            IServiceConnection connection = (IServiceConnection) args[4];

            if (intent == null) {
                Slog.w(TAG, "BindServiceCommon: Intent is null, proceeding with original call");
                return method.invoke(who, args);
            }

            int userId = intent.getIntExtra("_B_|_UserId", -1);
            userId = userId == -1 ? BActivityThread.getUserId() : userId;

            // Intercept the 7 OEM OAID / GMS AdvertisingId services and route
            // them to our local OaidStubService returning this clone's DeviceProfile IDs.
            if (CloneSpaceCore.get().isBlackProcess()) {
                try {
                    Intent oaidStubIntent = com.silospace.engine.proxy.OaidStubService
                            .createOaidServiceStubIntent(intent, userId, BActivityThread.getAppPackageName());
                    if (oaidStubIntent != null) {
                        int flagsIndex = getFlagsIndex(args);
                        if (flagsIndex >= 0) {
                            if (args[flagsIndex] instanceof Long) {
                                args[flagsIndex] = (Long) args[flagsIndex] & ~(Context.BIND_EXTERNAL_SERVICE & 0xffffffffL);
                            } else {
                                args[flagsIndex] = MethodParameterUtils.toInt(args[flagsIndex]) & ~Context.BIND_EXTERNAL_SERVICE;
                            }
                        }
                        if (callingPackageIndex >= 0 && callingPackageIndex < args.length
                                && args[callingPackageIndex] instanceof String) {
                            args[callingPackageIndex] = CloneSpaceCore.getHostPkg();
                        }
                        args[2] = oaidStubIntent;
                        return method.invoke(who, args);
                    }
                } catch (Throwable t) {
                    Slog.w(TAG, "OaidStubService redirect failed, falling back", t);
                }
            }

            ResolveInfo resolveInfo = CloneSpaceCore.getBPackageManager().resolveService(intent, 0, resolvedType, userId);
            if (resolveInfo != null || AppSystemEnv.isOpenPackage(intent.getComponent())) {
                Intent proxyIntent = CloneSpaceCore.getBActivityManager().bindService(intent,
                        connection == null ? null : connection.asBinder(),
                        resolvedType,
                        userId);
                if (connection != null) {
                    if (intent.getComponent() == null && resolveInfo != null) {
                        intent.setComponent(new ComponentName(resolveInfo.serviceInfo.packageName, resolveInfo.serviceInfo.name));
                    }
                    IServiceConnection proxy = ServiceConnectionDelegate.createProxy(connection, intent);
                    args[4] = proxy;

                    WeakReference<?> weakReference = BRLoadedApkServiceDispatcherInnerConnection.get(connection).mDispatcher();
                    if (weakReference != null) {
                        BRLoadedApkServiceDispatcher.get(weakReference.get())._set_mConnection(proxy);
                    }
                }

                if (proxyIntent != null && proxyIntent.getComponent() != null &&
                    proxyIntent.getComponent().getPackageName().equals(CloneSpaceCore.getHostPkg()) &&
                    proxyIntent.getComponent().getClassName().startsWith(
                            "com.silospace.engine.proxy.ProxyService$P")) {
                    // Only non-isolated proxy services must lose instanceName;
                    // real WebView isolated services keep their per-process identity.
                    if (callingPackageIndex == 7 && args.length > 6) {
                        args[6] = null;
                    }
                    int flagsIndex = getFlagsIndex(args);
                    if (flagsIndex >= 0) {
                        if (args[flagsIndex] instanceof Long) {
                            args[flagsIndex] = (Long) args[flagsIndex] & ~(Context.BIND_EXTERNAL_SERVICE & 0xffffffffL);
                        } else {
                            args[flagsIndex] = MethodParameterUtils.toInt(args[flagsIndex]) & ~Context.BIND_EXTERNAL_SERVICE;
                        }
                    }
                }
                if (callingPackageIndex >= 0 && callingPackageIndex < args.length
                        && args[callingPackageIndex] instanceof String) {
                    args[callingPackageIndex] = CloneSpaceCore.getHostPkg();
                }

                if (proxyIntent != null) {
                    args[2] = proxyIntent;
                    Object r = method.invoke(who, args);
                    try { CloneLog.breadcrumb("bindService virtual " + intent.getComponent()
                            + " action=" + intent.getAction() + " -> " + r
                            + integrityTag(intent)); } catch (Throwable ignored) {}
                    return r;
                }
            }
            // Fallthrough to real AMS: calling package must be the host,
            // a guest package name is rejected (uid mismatch).
            if (callingPackageIndex >= 0 && callingPackageIndex < args.length
                    && args[callingPackageIndex] instanceof String) {
                args[callingPackageIndex] = CloneSpaceCore.getHostPkg();
            }
            Object r = method.invoke(who, args);
            try { CloneLog.breadcrumb("bindService REAL " + intent.getComponent()
                    + " pkg=" + intent.getPackage() + " action=" + intent.getAction() + " -> " + r
                    + integrityTag(intent)); } catch (Throwable ignored) {}
            return r;
        } catch (Throwable e) {
            // Fail soft: re-invoking with possibly-mutated args can throw
            // straight into the guest. 0 = bind failed, guest handles it.
            Slog.e(TAG, "BindServiceCommon: Unexpected error", e);
            return 0;
        }
    }

    private static int getFlagsIndex(Object[] args) {
        
        for (int i = 5; i < args.length; i++) {
            Object arg = args[i];
            if (arg instanceof Integer || arg instanceof Long) {
                return i;
            }
        }
        return -1;
    }

    // Play Integrity / attestation binds get an explicit tag so the
    // next log shows whether YouTube even attempted integrity before
    // finishAffinity (none seen in the 2026-12-22 logs).
    private static String integrityTag(Intent intent) {
            try {
                String text = String.valueOf(intent.getComponent()) + " " + intent.getAction();
                String lower = text.toLowerCase(java.util.Locale.ROOT);
                if (lower.contains("integrity") || lower.contains("attest")
                        || lower.contains("safetynet") || lower.contains("droidguard")) {
                    return " [INTEGRITY]";
                }
            } catch (Throwable ignored) {
            }
            return "";
        }

    @ProxyMethod("bindService")
    public static class BindService extends MethodHook {

        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return BindServiceCommon(who,method,args,6);
        }

        @Override
        protected boolean isEnable() {
            return CloneSpaceCore.get().isBlackProcess() || CloneSpaceCore.get().isServerProcess();
        }
    }

    
    @ProxyMethod("bindServiceInstance")
    public static class bindServiceInstance extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return BindServiceCommon(who,method,args,7);
        }

        @Override
        protected boolean isEnable() {
            return CloneSpaceCore.get().isBlackProcess() || CloneSpaceCore.get().isServerProcess();
        }
    }

    
    @ProxyMethod("bindIsolatedService")
    public static class BindIsolatedService extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return BindServiceCommon(who, method, args, 7);
        }

        @Override
        protected boolean isEnable() {
            return CloneSpaceCore.get().isBlackProcess() || CloneSpaceCore.get().isServerProcess();
        }
    }

    @ProxyMethod("unbindService")
    public static class UnbindService extends MethodHook {

        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            IServiceConnection iServiceConnection = (IServiceConnection) args[0];
            if (iServiceConnection == null) {
                return method.invoke(who, args);
            }
            try { CloneLog.breadcrumb("unbindService"); } catch (Throwable ignored) {}
            CloneSpaceCore.getBActivityManager().unbindService(iServiceConnection.asBinder(), BActivityThread.getUserId());
            ServiceConnectionDelegate delegate = ServiceConnectionDelegate.getDelegate(iServiceConnection.asBinder());
            if (delegate != null) {
                args[0] = delegate;
            }
            return method.invoke(who, args);
        }
    }

    @ProxyMethod("getRunningAppProcesses")
    public static class GetRunningAppProcesses extends MethodHook {

        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            RunningAppProcessInfo runningAppProcesses = BActivityManager.get().getRunningAppProcesses(BActivityThread.getAppPackageName(), BActivityThread.getUserId());
            if (runningAppProcesses == null) {
                return new ArrayList<>();
            }
            return runningAppProcesses.mAppProcessInfoList;
        }
    }

    @ProxyMethod("getServices")
    public static class GetServices extends MethodHook {

        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            RunningServiceInfo runningServices = BActivityManager.get().getRunningServices(BActivityThread.getAppPackageName(), BActivityThread.getUserId());
            if (runningServices == null) {
                return new ArrayList<>();
            }
            return runningServices.mRunningServiceInfoList;
        }
    }

    @ProxyMethod("getIntentSender")
    public static class GetIntentSender extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            int type = (int) args[0];
            Intent[] intents = (Intent[]) args[getIntentsIndex(args)];
            MethodParameterUtils.replaceFirstAppPkg(args);

            for (int i = 0; i < intents.length; i++) {
                Intent intent = intents[i];
                switch (type) {
                    case ActivityManagerCompat.INTENT_SENDER_ACTIVITY:
                        Intent shadow = new Intent();
                        shadow.setComponent(new ComponentName(CloneSpaceCore.getHostPkg(), ProxyManifest.getProxyPendingActivity(BActivityThread.getAppPid())));
                        ProxyPendingRecord.saveStub(shadow, intent, BActivityThread.getUserId());
                        intents[i] = shadow;
                        break;
                }
            }
            IInterface invoke = (IInterface) method.invoke(who, args);
            if (invoke != null) {
                String[] packagesForUid = BPackageManager.get().getPackagesForUid(BActivityThread.getCallingBUid());
                if (packagesForUid.length < 1) {
                    packagesForUid = new String[]{CloneSpaceCore.getHostPkg()};
                }
                CloneSpaceCore.getBActivityManager().getIntentSender(invoke.asBinder(), packagesForUid[0], BActivityThread.getCallingBUid());
            }
            return invoke;
        }

        private int getIntentsIndex(Object[] args) {
            for (int i = 0; i < args.length; i++) {
                if (args[i] instanceof Intent[]) {
                    return i;
                }
            }
            if (BuildCompat.isR()) {
                return 6;
            } else {
                return 5;
            }
        }
    }

    @ProxyMethod("getPackageForIntentSender")
    public static class getPackageForIntentSender extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            IInterface invoke = (IInterface) args[0];
            return CloneSpaceCore.getBActivityManager().getPackageForIntentSender(invoke.asBinder());
        }
    }

    @ProxyMethod("getUidForIntentSender")
    public static class getUidForIntentSender extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            IInterface invoke = (IInterface) args[0];
            return CloneSpaceCore.getBActivityManager().getUidForIntentSender(invoke.asBinder());
        }
    }

    @ProxyMethod("getIntentSenderWithSourceToken")
    public static class GetIntentSenderWithSourceToken extends GetIntentSender {
    }

    @ProxyMethod("getIntentSenderWithFeature")
    public static class GetIntentSenderWithFeature extends GetIntentSender {
    }

    @ProxyMethod("broadcastIntentWithFeature")
    public static class BroadcastIntentWithFeature extends BroadcastIntent {
    }

    @ProxyMethod("broadcastIntent")
    public static class BroadcastIntent extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            int intentIndex = getIntentIndex(args);
            Intent intent = (Intent) args[intentIndex];
            String resolvedType = (String) args[intentIndex + 1];
            Intent proxyIntent = CloneSpaceCore.getBActivityManager().sendBroadcast(intent, resolvedType, BActivityThread.getUserId());
            if (proxyIntent != null) {
                // During Application.attachBaseContext (GMS chimera module
                // scan) getApplication() is still null; NPE here aborted
                // GMS module config computation. Fall back to intent loader.
                android.app.Application app = BActivityThread.getApplication();
                if (app != null) {
                    proxyIntent.setExtrasClassLoader(app.getClassLoader());
                }
                ProxyBroadcastRecord.saveStub(proxyIntent, intent, BActivityThread.getUserId());
                args[intentIndex] = proxyIntent;
            }
            
            for (int i = 0; i < args.length; i++) {
                Object o = args[i];
                if (o instanceof String[]) {
                    args[i] = null;
                }
            }
            // Last arg is userId in every broadcastIntent variant. Guests
            // (GMS sendBroadcastAsUser USER_ALL=-1, virtual userId>0) must
            // never reach real AMS as cross-user: host has no
            // INTERACT_ACROSS_USERS_FULL and AMS throws SecurityException
            // back into the guest, killing it in a restart loop. All guest
            // receivers live in the current real user behind the shadow
            // intent, so rewriting to 0 still delivers within the space.
            int last = args.length - 1;
            if (args[last] instanceof Integer && (Integer) args[last] != 0) {
                args[last] = 0;
            }
            try {
                return method.invoke(who, args);
            } catch (java.lang.reflect.InvocationTargetException e) {
                if (e.getCause() instanceof SecurityException) {
                    Slog.w(TAG, "broadcastIntent denied by AMS, dropped: "
                            + intent.getAction(), e.getCause());
                    com.silospace.engine.core.log.CloneLog.breadcrumb(
                            "broadcast dropped (AMS SecurityException): " + intent.getAction());
                    return 0;
                }
                throw e;
            }
        }

        int getIntentIndex(Object[] args) {
            for (int i = 0; i < args.length; i++) {
                Object arg = args[i];
                if (arg instanceof Intent) {
                    return i;
                }
            }
            return 1;
        }
    }

    @ProxyMethod("unregisterReceiver")
    public static class unregisterReceiver extends MethodHook {

        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return method.invoke(who, args);
        }
    }

    @ProxyMethod("finishReceiver")
    public static class finishReceiver extends MethodHook {

        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return method.invoke(who, args);
        }
    }

    @ProxyMethod("publishService")
    public static class PublishService extends MethodHook {

        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return method.invoke(who, args);
        }
    }

    @ProxyMethod("peekService")
    public static class PeekService extends MethodHook {

        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            MethodParameterUtils.replaceLastAppPkg(args);
            Intent intent = (Intent) args[0];
            String resolvedType = (String) args[1];
            IBinder peek = CloneSpaceCore.getBActivityManager().peekService(intent, resolvedType, BActivityThread.getUserId());
            return peek;
        }
    }

    
    @ProxyMethod("sendIntentSender")
    public static class SendIntentSender extends MethodHook {

        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return 0;
        }
    }

    
    @ProxyMethod("registerReceiverWithFeature")
    public static class RegisterReceiverWithFeature extends MethodHook{
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            MethodParameterUtils.replaceFirstAppPkg(args);
            int receiverIndex = getReceiverIndex();
            if (args[receiverIndex] != null) {
                IIntentReceiver intentReceiver = (IIntentReceiver) args[receiverIndex];
                IIntentReceiver proxy = InnerReceiverDelegate.createProxy(intentReceiver);

                WeakReference<?> weakReference = BRLoadedApkReceiverDispatcherInnerReceiver.get(intentReceiver).mDispatcher();
                if (weakReference != null) {
                    BRLoadedApkReceiverDispatcher.get(weakReference.get())._set_mIIntentReceiver(proxy);
                }

                args[receiverIndex] = proxy;
            }
            
            if (args[getPermissionIndex()] != null) {
                args[getPermissionIndex()] = null;
            }

            if (BuildCompat.isU()) {
                int flagsIndex = args.length - 1;
                int flags = (int)args[flagsIndex];
                if((flags & RECEIVER_NOT_EXPORTED) == 0 && (flags & RECEIVER_EXPORTED) == 0){
                    flags |= RECEIVER_NOT_EXPORTED;
                }
                args[flagsIndex] = flags;
            }

            return method.invoke(who, args);
        }

        public int getReceiverIndex() {
            if (BuildCompat.isS()) {
                return 4;
            }
            return 3;
        }

        public int getPermissionIndex() {
            if (BuildCompat.isS()) {
                return 6;
            }
            return 5;
        }
    }

    
    @ProxyMethod("registerReceiver")
    public static class RegisterReceiver extends MethodHook {

        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            MethodParameterUtils.replaceFirstAppPkg(args);
            int receiverIndex = 2;
            if (args[receiverIndex] != null) {
                IIntentReceiver intentReceiver = (IIntentReceiver) args[receiverIndex];
                IIntentReceiver proxy = InnerReceiverDelegate.createProxy(intentReceiver);

                WeakReference<?> weakReference = BRLoadedApkReceiverDispatcherInnerReceiver.get(intentReceiver).mDispatcher();
                if (weakReference != null) {
                    BRLoadedApkReceiverDispatcher.get(weakReference.get())._set_mIIntentReceiver(proxy);
                }

                args[receiverIndex] = proxy;
            }
            int permissionIndex = 4;
            
            if (args[permissionIndex] != null) {
                args[permissionIndex] = null;
            }
            return method.invoke(who, args);
        }
    }

    @ProxyMethod("grantUriPermission")
    public static class GrantUriPermission extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            MethodParameterUtils.replaceLastUid(args);
            return method.invoke(who, args);
        }
    }

    @ProxyMethod("setServiceForeground")
    public static class setServiceForeground extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            
            
            for (int i = args.length - 1; i >= 0; i--) {
                if (args[i] instanceof Integer) {
                    args[i] = 0; 
                    break;
                }
            }
            return method.invoke(who, args);
        }
    }

    @ProxyMethod("getHistoricalProcessExitReasons")
    public static class getHistoricalProcessExitReasons extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return ParceledListSliceCompat.create(new ArrayList<>());
        }
    }

    @ProxyMethod("getCurrentUserId")
    public static class getCurrentUserId extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return BActivityThread.getUserId();
        }
    }

    @ProxyMethod("getUidProcessState")
    public static class getUidProcessState extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return 2;
        }
    }

    @ProxyMethod("getCurrentUser")
    public static class getCurrentUser extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            Object cloneSpace = BRUserInfo.get()._new(BActivityThread.getUserId(), "CloneSpace", BRUserInfo.get().FLAG_PRIMARY());
            return cloneSpace;
        }
    }

    @ProxyMethod("checkPermission")
    public static class checkPermission extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            String permission = (String) args[0];
            if (permission == null) {
                return PackageManager.PERMISSION_DENIED;
            }
            int pid = MethodParameterUtils.toInt(args[1]);
            int uid = MethodParameterUtils.toInt(args[2]);
            Integer virtual = VirtualPermissionCheck.checkByUid(permission, uid);
            if (virtual == null && pid > 0) {
                int buid = CloneSpaceCore.getBPackageManager().getBUidByPid(pid);
                if (buid > 0) {
                    virtual = VirtualPermissionCheck.checkByUid(permission, buid);
                }
            }
            if (virtual != null && virtual == PackageManager.PERMISSION_GRANTED) {
                return virtual;
            }
            MethodParameterUtils.replaceLastUid(args);
            if (permission.equals(Manifest.permission.ACCOUNT_MANAGER)
                    || permission.equals(Manifest.permission.SEND_SMS)) {
                return PackageManager.PERMISSION_GRANTED;
            }

            if (isAudioPermission(permission)) {
                Slog.d(TAG, "ActivityManager checkPermission: Granting audio permission: " + permission);
                return PackageManager.PERMISSION_GRANTED;
            }

            if (isStorageOrMediaPermission(permission)) {
                Slog.d(TAG, "ActivityManager checkPermission: Granting storage/media permission: " + permission);
                return PackageManager.PERMISSION_GRANTED;
            }

            return method.invoke(who, args);
        }
    }

    // Android 15+ Context.checkPermission goes through checkPermissionForDevice(perm, pid, uid, deviceId).
    // Fix the uid argument by position (args[2]), not via replaceLastUid (last int is deviceId).
    @ProxyMethod("checkPermissionForDevice")
    public static class CheckPermissionForDevice extends checkPermission {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            if (args != null && args.length >= 3 && args[2] instanceof Integer
                    && (int) args[2] == CloneSpaceCore.getBUid()) {
                args[2] = CloneSpaceCore.getHostUid();
            }
            return super.hook(who, method, args);
        }
    }

    
    private static boolean isAudioPermission(String permission) {
        if (permission == null) return false;
        return permission.equals(Manifest.permission.RECORD_AUDIO)
                || permission.equals(Manifest.permission.CAPTURE_AUDIO_OUTPUT)
                || permission.equals(Manifest.permission.MODIFY_AUDIO_SETTINGS)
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

    @ProxyMethod("checkUriPermission")
    public static class checkUriPermission extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return PERMISSION_GRANTED;
        }
    }

    
    private static boolean isStorageOrMediaPermission(String permission) {
        if (permission == null) return false;
        if (permission.equals(Manifest.permission.READ_EXTERNAL_STORAGE)
                || permission.equals(Manifest.permission.WRITE_EXTERNAL_STORAGE)) {
            return true;
        }
        if (permission.equals(Manifest.permission.READ_MEDIA_AUDIO)
                || permission.equals(Manifest.permission.READ_MEDIA_VIDEO)
                || permission.equals(Manifest.permission.READ_MEDIA_IMAGES)
                || permission.equals("android.permission.READ_MEDIA_VISUAL")
                || permission.equals("android.permission.READ_MEDIA_AURAL")
                || permission.equals(Manifest.permission.ACCESS_MEDIA_LOCATION)) {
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

    
    @ProxyMethod("setTaskDescription")
    public static class SetTaskDescription extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            ActivityManager.TaskDescription td = (ActivityManager.TaskDescription) args[1];
            args[1] = TaskDescriptionCompat.fix(td);
            return method.invoke(who, args);
        }
    }

    @ProxyMethod("setRequestedOrientation")
    public static class setRequestedOrientation extends MethodHook {

        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            try {
                return method.invoke(who, args);
            } catch (Throwable e) {
                e.printStackTrace();
            }
            return 0;
        }
    }

    @ProxyMethod("registerUidObserver")
    public static class registerUidObserver extends MethodHook {

        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return 0;
        }
    }

    @ProxyMethod("unregisterUidObserver")
    public static class unregisterUidObserver extends MethodHook {

        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return 0;
        }
    }

    @ProxyMethod("updateConfiguration")
    public static class updateConfiguration extends MethodHook {

        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return 0;
        }
    }
}
