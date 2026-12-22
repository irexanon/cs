package com.aiyakuaile.clonespace.engine.fake.hook;

import android.util.Log;

import java.util.HashMap;
import java.util.Map;

import com.aiyakuaile.clonespace.engine.CloneSpaceCore;
import com.aiyakuaile.clonespace.engine.fake.delegate.AppInstrumentation;

import com.aiyakuaile.clonespace.engine.fake.service.HCallbackProxy;
import com.aiyakuaile.clonespace.engine.fake.service.IAccessibilityManagerProxy;
import com.aiyakuaile.clonespace.engine.fake.service.IAccountManagerProxy;
import com.aiyakuaile.clonespace.engine.fake.service.IActivityClientProxy;
import com.aiyakuaile.clonespace.engine.fake.service.IActivityManagerProxy;
import com.aiyakuaile.clonespace.engine.fake.service.IActivityTaskManagerProxy;
import com.aiyakuaile.clonespace.engine.fake.service.IAlarmManagerProxy;
import com.aiyakuaile.clonespace.engine.fake.service.IAppOpsManagerProxy;
import com.aiyakuaile.clonespace.engine.fake.service.IAppWidgetManagerProxy;
import com.aiyakuaile.clonespace.engine.fake.service.IAttributionSourceProxy;
import com.aiyakuaile.clonespace.engine.fake.service.IAutofillManagerProxy;
import com.aiyakuaile.clonespace.engine.fake.service.IBluetoothManagerProxy;
import com.aiyakuaile.clonespace.engine.fake.service.ICameraServiceProxy;
import com.aiyakuaile.clonespace.engine.fake.service.ISensitiveContentProtectionManagerProxy;
import com.aiyakuaile.clonespace.engine.fake.service.ISettingsSystemProxy;
import com.aiyakuaile.clonespace.engine.fake.service.ITelecomServiceProxy;
import com.aiyakuaile.clonespace.engine.fake.service.IConnectivityManagerProxy;
import com.aiyakuaile.clonespace.engine.fake.service.ISystemSensorManagerProxy;
import com.aiyakuaile.clonespace.engine.fake.service.IContentProviderProxy;
import com.aiyakuaile.clonespace.engine.fake.service.IXiaomiAttributionSourceProxy;
import com.aiyakuaile.clonespace.engine.fake.service.IXiaomiSettingsProxy;
import com.aiyakuaile.clonespace.engine.fake.service.IXiaomiMiuiServicesProxy;
import com.aiyakuaile.clonespace.engine.fake.service.IDnsResolverProxy;
import com.aiyakuaile.clonespace.engine.fake.service.IContextHubServiceProxy;
import com.aiyakuaile.clonespace.engine.fake.service.IDeviceIdentifiersPolicyProxy;
import com.aiyakuaile.clonespace.engine.fake.service.IDevicePolicyManagerProxy;
import com.aiyakuaile.clonespace.engine.fake.service.IDisplayManagerProxy;
import com.aiyakuaile.clonespace.engine.fake.service.IFingerprintManagerProxy;
import com.aiyakuaile.clonespace.engine.fake.service.IGraphicsStatsProxy;
import com.aiyakuaile.clonespace.engine.fake.service.IJobServiceProxy;
import com.aiyakuaile.clonespace.engine.fake.service.ILauncherAppsProxy;
import com.aiyakuaile.clonespace.engine.fake.service.ILocationManagerProxy;
import com.aiyakuaile.clonespace.engine.fake.service.ILocaleManagerProxy;
import com.aiyakuaile.clonespace.engine.fake.service.ISafetyCenterManagerProxy;
import com.aiyakuaile.clonespace.engine.fake.service.IMediaRouterServiceProxy;
import com.aiyakuaile.clonespace.engine.fake.service.IMediaSessionManagerProxy;
import com.aiyakuaile.clonespace.engine.fake.service.IAudioServiceProxy;
import com.aiyakuaile.clonespace.engine.fake.service.ISensorPrivacyManagerProxy;
import com.aiyakuaile.clonespace.engine.fake.service.ContentResolverProxy;
import com.aiyakuaile.clonespace.engine.fake.service.IMiuiSecurityManagerProxy;
import com.aiyakuaile.clonespace.engine.fake.service.SystemLibraryProxy;
import com.aiyakuaile.clonespace.engine.fake.service.ReLinkerProxy;
import com.aiyakuaile.clonespace.engine.fake.service.MediaRecorderProxy;
import com.aiyakuaile.clonespace.engine.fake.service.NetworkPermissionCompat;
import com.aiyakuaile.clonespace.engine.fake.service.AudioRecordProxy;
import com.aiyakuaile.clonespace.engine.fake.service.MediaRecorderClassProxy;
import com.aiyakuaile.clonespace.engine.fake.service.SQLiteDatabaseProxy;
import com.aiyakuaile.clonespace.engine.fake.service.ClassLoaderProxy;
import com.aiyakuaile.clonespace.engine.fake.service.FileSystemProxy;
import com.aiyakuaile.clonespace.engine.fake.service.LevelDbProxy;
import com.aiyakuaile.clonespace.engine.fake.service.DeviceIdProxy;
import com.aiyakuaile.clonespace.engine.fake.service.GoogleAccountManagerProxy;
import com.aiyakuaile.clonespace.engine.fake.service.AuthenticationProxy;
import com.aiyakuaile.clonespace.engine.fake.service.AndroidIdProxy;
import com.aiyakuaile.clonespace.engine.fake.service.AudioPermissionProxy;
import com.aiyakuaile.clonespace.engine.fake.service.NetworkPermissionCompat;

import com.aiyakuaile.clonespace.engine.fake.service.INetworkManagementServiceProxy;
import com.aiyakuaile.clonespace.engine.fake.service.INotificationManagerProxy;
import com.aiyakuaile.clonespace.engine.fake.service.IPackageManagerProxy;
import com.aiyakuaile.clonespace.engine.fake.service.IPermissionManagerProxy;
import com.aiyakuaile.clonespace.engine.fake.service.IPersistentDataBlockServiceProxy;
import com.aiyakuaile.clonespace.engine.fake.service.IPhoneSubInfoProxy;
import com.aiyakuaile.clonespace.engine.fake.service.IPowerManagerProxy;
import com.aiyakuaile.clonespace.engine.fake.service.ApkAssetsProxy;
import com.aiyakuaile.clonespace.engine.fake.service.ResourcesManagerProxy;
import com.aiyakuaile.clonespace.engine.fake.service.IShortcutManagerProxy;
import com.aiyakuaile.clonespace.engine.fake.service.IStorageManagerProxy;
import com.aiyakuaile.clonespace.engine.fake.service.IStorageStatsManagerProxy;
import com.aiyakuaile.clonespace.engine.fake.service.ISystemUpdateProxy;
import com.aiyakuaile.clonespace.engine.fake.service.ITelephonyManagerProxy;
import com.aiyakuaile.clonespace.engine.fake.service.ITelephonyRegistryProxy;
import com.aiyakuaile.clonespace.engine.fake.service.IUserManagerProxy;
import com.aiyakuaile.clonespace.engine.fake.service.IVibratorServiceProxy;
import com.aiyakuaile.clonespace.engine.fake.service.IVpnManagerProxy;
import com.aiyakuaile.clonespace.engine.fake.service.IWifiManagerProxy;
import com.aiyakuaile.clonespace.engine.fake.service.IWifiScannerProxy;
import com.aiyakuaile.clonespace.engine.fake.service.IWindowManagerProxy;
import com.aiyakuaile.clonespace.engine.fake.service.context.ContentServiceStub;
import com.aiyakuaile.clonespace.engine.fake.service.context.RestrictionsManagerStub;
import com.aiyakuaile.clonespace.engine.fake.service.libcore.OsStub;
import com.aiyakuaile.clonespace.engine.utils.Slog;
import com.aiyakuaile.clonespace.engine.utils.compat.BuildCompat;
import com.aiyakuaile.clonespace.engine.fake.service.ISettingsProviderProxy;
import com.aiyakuaile.clonespace.engine.fake.service.FeatureFlagUtilsProxy;
import com.aiyakuaile.clonespace.engine.fake.service.WorkManagerProxy;



public class HookManager {
    public static final String TAG = "HookManager";

    private static final HookManager sHookManager = new HookManager();

    private final Map<Class<?>, IInjectHook> mInjectors = new HashMap<>();

    public static HookManager get() {
        return sHookManager;
    }

    public void init() {
        // Earliest guest-process point: capture crashes from hook setup on.
        try {
            com.aiyakuaile.clonespace.engine.core.CrashHandler.create();
        } catch (Throwable ignored) {
        }
        if (CloneSpaceCore.get().isBlackProcess() || CloneSpaceCore.get().isServerProcess()) {
            addInjector(new IDisplayManagerProxy());
            addInjector(new OsStub());
            addInjector(new IActivityManagerProxy());
            addInjector(new IPackageManagerProxy());
            addInjector(new ITelephonyManagerProxy());
            addInjector(new HCallbackProxy());
            addInjector(new IAppOpsManagerProxy());
            addInjector(new INotificationManagerProxy());
            addInjector(new IAlarmManagerProxy());
            addInjector(new IAppWidgetManagerProxy());
            addInjector(new ContentServiceStub());
            addInjector(new IWindowManagerProxy());
            addInjector(new IUserManagerProxy());
            addInjector(new RestrictionsManagerStub());
            addInjector(new IMediaSessionManagerProxy());
            addInjector(new IAudioServiceProxy());
            addInjector(new ISensorPrivacyManagerProxy());
            addInjector(new ContentResolverProxy());
            addInjector(new SystemLibraryProxy());
            addInjector(new ReLinkerProxy());
            // WorkManagerProxy removed: inject() was empty and getWho() only
            // logged NoSuchMethodException in every guest process (obfuscated
            // WorkManager has no getInstance(Context)). It hooked nothing.
            addInjector(new MediaRecorderProxy());
            addInjector(new AudioRecordProxy());
            addInjector(new IMiuiSecurityManagerProxy());
            addInjector(new ISettingsProviderProxy());
            addInjector(new FeatureFlagUtilsProxy());
            addInjector(new MediaRecorderClassProxy());
            addInjector(new SQLiteDatabaseProxy());
            addInjector(new ClassLoaderProxy());
            addInjector(new FileSystemProxy());
            // GmsProxy removed: there is no "gms" system service; injecting a dead binder broke GMS lookups.
            addInjector(new LevelDbProxy());
            addInjector(new DeviceIdProxy());
            addInjector(new GoogleAccountManagerProxy());
            addInjector(new AuthenticationProxy());
            addInjector(new AndroidIdProxy());
            addInjector(new AudioPermissionProxy());
            addInjector(new ILocationManagerProxy());
            addInjector(new IStorageManagerProxy());
            addInjector(new ILauncherAppsProxy());
            addInjector(new IJobServiceProxy());
            addInjector(new IAccessibilityManagerProxy());
            addInjector(new ITelephonyRegistryProxy());
            addInjector(new IDevicePolicyManagerProxy());
            addInjector(new IAccountManagerProxy());
            addInjector(new NetworkPermissionCompat());
            addInjector(new IConnectivityManagerProxy());
            addInjector(new IDnsResolverProxy());
                    addInjector(new IAttributionSourceProxy());
        addInjector(new IContentProviderProxy());
        addInjector(new ISettingsSystemProxy());
        addInjector(new ISystemSensorManagerProxy());
        
        
        addInjector(new IXiaomiAttributionSourceProxy());
        addInjector(new IXiaomiSettingsProxy());
        addInjector(new IXiaomiMiuiServicesProxy());
            addInjector(new IPhoneSubInfoProxy());
            addInjector(new IMediaRouterServiceProxy());
            if (BuildCompat.isU()) {
                // ILocaleManager exists on API 33+ (isU() == SDK >= 33 here).
                try {
                    addInjector(new ILocaleManagerProxy());
                } catch (Throwable t) {
                    Slog.e(TAG, "ILocaleManagerProxy unavailable, skipping", t);
                }
            }
            try {
                addInjector(new ISafetyCenterManagerProxy());
            } catch (Throwable t) {
                Slog.e(TAG, "ISafetyCenterManagerProxy unavailable, skipping", t);
            }
            try {
                addInjector(new ICameraServiceProxy());
            } catch (Throwable t) {
                Slog.e(TAG, "ICameraServiceProxy unavailable, skipping", t);
            }
            try {
                addInjector(new IBluetoothManagerProxy());
            } catch (Throwable t) {
                Slog.e(TAG, "IBluetoothManagerProxy unavailable, skipping", t);
            }
            try {
                addInjector(new ITelecomServiceProxy());
            } catch (Throwable t) {
                Slog.e(TAG, "ITelecomServiceProxy unavailable, skipping", t);
            }
            addInjector(new IPowerManagerProxy());
            addInjector(new IContextHubServiceProxy());
            
            addInjector(new IVibratorServiceProxy());
            addInjector(new IPersistentDataBlockServiceProxy());
            addInjector(AppInstrumentation.get());
            
            addInjector(new IWifiManagerProxy());
            addInjector(new IWifiScannerProxy());
            addInjector(new ApkAssetsProxy());
            addInjector(new ResourcesManagerProxy());
            
            if (BuildCompat.isS()) {
                addInjector(new IActivityClientProxy(null));
                addInjector(new IVpnManagerProxy());
            }
            
            if (BuildCompat.isS()) {
                addInjector(new ISensitiveContentProtectionManagerProxy());
            }
            
            if (BuildCompat.isR()) {
                addInjector(new IPermissionManagerProxy());
            }
            
            if (BuildCompat.isQ()) {
                addInjector(new IActivityTaskManagerProxy());
            }
            
            if (BuildCompat.isPie()) {
                addInjector(new ISystemUpdateProxy());
            }
            
            if (BuildCompat.isOreo()) {
                addInjector(new IAutofillManagerProxy());
                addInjector(new IDeviceIdentifiersPolicyProxy());
                addInjector(new IStorageStatsManagerProxy());
            }
            
            if (BuildCompat.isN_MR1()) {
                addInjector(new IShortcutManagerProxy());
            }
            
            if (BuildCompat.isN()) {
                addInjector(new INetworkManagementServiceProxy());
            }
            
            if (BuildCompat.isM()) {
                addInjector(new IFingerprintManagerProxy());
                addInjector(new IGraphicsStatsProxy());
            }
            
            if (BuildCompat.isL()) {
                addInjector(new IJobServiceProxy());
            }
        }
        injectAll();
    }

    public void checkEnv(Class<?> clazz) {
        IInjectHook iInjectHook = mInjectors.get(clazz);
        if (iInjectHook != null && iInjectHook.isBadEnv()) {
            Log.d(TAG, "checkEnv: " + clazz.getSimpleName() + " is bad env");
            iInjectHook.injectHook();
        }
    }

    public void checkAll() {
        for (Class<?> aClass : mInjectors.keySet()) {
            IInjectHook iInjectHook = mInjectors.get(aClass);
            if (iInjectHook != null && iInjectHook.isBadEnv()) {
                Log.d(TAG, "checkEnv: " + aClass.getSimpleName() + " is bad env");
                iInjectHook.injectHook();
            }
        }
    }

    void addInjector(IInjectHook injectHook) {
        if (injectHook == null) {
            return;
        }
        mInjectors.put(injectHook.getClass(), injectHook);
    }

    void injectAll() {
        boolean guest = CloneSpaceCore.get().isBlackProcess();
        if (guest) {
            com.aiyakuaile.clonespace.engine.core.log.CloneLog
                    .breadcrumb("hooks inject start count=" + mInjectors.size());
        }
        int ok = 0;
        int failed = 0;
        for (IInjectHook value : mInjectors.values()) {
            try {
                Slog.d(TAG, "hook: " + value);
                value.injectHook();
                ok++;
            } catch (Throwable e) {
                failed++;
                // Error (e.g. NoClassDefFoundError from a generated stub)
                // must not kill guest init; skip that hook only.
                Slog.e(TAG, "hook error: " + value, e);
                if (guest) {
                    com.aiyakuaile.clonespace.engine.core.log.CloneLog
                            .breadcrumb("hook FAILED "
                                    + (value == null ? "null" : value.getClass().getSimpleName()), e);
                }
                handleHookError(value, e);
            }
        }
        if (guest) {
            com.aiyakuaile.clonespace.engine.core.log.CloneLog
                    .breadcrumb("hooks inject done ok=" + ok + " failed=" + failed);
        }
    }

    
    private void handleHookError(IInjectHook hook, Throwable e) {
        if (hook == null) {
            Slog.e(TAG, "Hook failed: null hook - " + e.getMessage(), e);
            return;
        }
        String hookName = hook.getClass().getSimpleName();
        
        
        Slog.e(TAG, "Hook failed: " + hookName + " - " + e.getMessage(), e);
        
        
        if (hookName.contains("ActivityManager") || 
            hookName.contains("PackageManager") ||
            hookName.contains("WebView") ||
            hookName.contains("ContentProvider")) {
            
            Slog.w(TAG, "Critical hook failed: " + hookName + ", attempting recovery");
            
            try {
                
                if (hook.isBadEnv()) {
                    Slog.d(TAG, "Attempting to recover hook: " + hookName);
                    hook.injectHook();
                }
            } catch (Exception recoveryException) {
                Slog.e(TAG, "Hook recovery failed: " + hookName, recoveryException);
            }
        }
    }

    
    public boolean areCriticalHooksInstalled() {
        String[] criticalHooks = {
            "IActivityManagerProxy",
            "IPackageManagerProxy",
            "IContentProviderProxy"
        };
        
        for (String hookName : criticalHooks) {
            boolean found = false;
            for (Class<?> hookClass : mInjectors.keySet()) {
                if (hookClass.getSimpleName().equals(hookName)) {
                    found = true;
                    break;
                }
            }
            if (!found) {
                Slog.w(TAG, "Critical hook missing: " + hookName);
                return false;
            }
        }
        
        Slog.d(TAG, "All critical hooks are installed");
        return true;
    }

    
    public void reinitializeHooks() {
        Slog.d(TAG, "Reinitializing all hooks");
        
        
        mInjectors.clear();
        
        
        init();
        
        Slog.d(TAG, "Hook reinitialization completed");
    }
}
