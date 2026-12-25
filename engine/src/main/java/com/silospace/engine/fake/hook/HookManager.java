package com.silospace.engine.fake.hook;

import android.util.Log;

import java.util.HashMap;
import java.util.Map;

import com.silospace.engine.CloneSpaceCore;
import com.silospace.engine.fake.delegate.AppInstrumentation;

import com.silospace.engine.fake.service.HCallbackProxy;
import com.silospace.engine.fake.service.IAccessibilityManagerProxy;
import com.silospace.engine.fake.service.IAccountManagerProxy;
import com.silospace.engine.fake.service.IActivityClientProxy;
import com.silospace.engine.fake.service.IActivityManagerProxy;
import com.silospace.engine.fake.service.IActivityTaskManagerProxy;
import com.silospace.engine.fake.service.IAlarmManagerProxy;
import com.silospace.engine.fake.service.IAppOpsManagerProxy;
import com.silospace.engine.fake.service.IAppWidgetManagerProxy;
import com.silospace.engine.fake.service.IAutofillManagerProxy;
import com.silospace.engine.fake.service.IBluetoothManagerProxy;
import com.silospace.engine.fake.service.ICameraServiceProxy;
import com.silospace.engine.fake.service.ISensitiveContentProtectionManagerProxy;
import com.silospace.engine.fake.service.ITelecomServiceProxy;
import com.silospace.engine.fake.service.IConnectivityManagerProxy;
import com.silospace.engine.fake.service.IContextHubServiceProxy;
import com.silospace.engine.fake.service.IDeviceIdentifiersPolicyProxy;
import com.silospace.engine.fake.service.IDevicePolicyManagerProxy;
import com.silospace.engine.fake.service.IDisplayManagerProxy;
import com.silospace.engine.fake.service.IFingerprintManagerProxy;
import com.silospace.engine.fake.service.IGraphicsStatsProxy;
import com.silospace.engine.fake.service.IJobServiceProxy;
import com.silospace.engine.fake.service.ILauncherAppsProxy;
import com.silospace.engine.fake.service.ILocationManagerProxy;
import com.silospace.engine.fake.service.ILocaleManagerProxy;
import com.silospace.engine.fake.service.ISafetyCenterManagerProxy;
import com.silospace.engine.fake.service.IMediaRouterServiceProxy;
import com.silospace.engine.fake.service.IMediaSessionManagerProxy;
import com.silospace.engine.fake.service.IAudioServiceProxy;
import com.silospace.engine.fake.service.ISensorPrivacyManagerProxy;
import com.silospace.engine.fake.service.IMiuiSecurityManagerProxy;
import com.silospace.engine.fake.service.NetworkPermissionCompat;
import com.silospace.engine.fake.service.IClipboardProxy;

import com.silospace.engine.fake.service.INetworkManagementServiceProxy;
import com.silospace.engine.fake.service.INotificationManagerProxy;
import com.silospace.engine.fake.service.IPackageManagerProxy;
import com.silospace.engine.fake.service.IPermissionManagerProxy;
import com.silospace.engine.fake.service.IPersistentDataBlockServiceProxy;
import com.silospace.engine.fake.service.IPhoneSubInfoProxy;
import com.silospace.engine.fake.service.IPowerManagerProxy;
import com.silospace.engine.fake.service.IShortcutManagerProxy;
import com.silospace.engine.fake.service.IStorageManagerProxy;
import com.silospace.engine.fake.service.IStorageStatsManagerProxy;
import com.silospace.engine.fake.service.ISystemUpdateProxy;
import com.silospace.engine.fake.service.ITelephonyManagerProxy;
import com.silospace.engine.fake.service.ITelephonyRegistryProxy;
import com.silospace.engine.fake.service.IUserManagerProxy;
import com.silospace.engine.fake.service.IVibratorServiceProxy;
import com.silospace.engine.fake.service.IVpnManagerProxy;
import com.silospace.engine.fake.service.IWifiManagerProxy;
import com.silospace.engine.fake.service.IWifiScannerProxy;
import com.silospace.engine.fake.service.IWindowManagerProxy;
import com.silospace.engine.fake.service.base.SafeBinderServiceProxy;
import com.silospace.engine.fake.service.context.ContentServiceStub;
import com.silospace.engine.fake.service.context.RestrictionsManagerStub;
import com.silospace.engine.fake.service.libcore.OsStub;
import com.silospace.engine.utils.Slog;
import com.silospace.engine.utils.compat.BuildCompat;

public class HookManager {
    public static final String TAG = "HookManager";

    private static final HookManager sHookManager = new HookManager();

    private final Map<Object, IInjectHook> mInjectors = new HashMap<>();

    public static HookManager get() {
        return sHookManager;
    }

    public void init() {
        // Earliest guest-process point: capture crashes from hook setup on.
        try {
            com.silospace.engine.core.CrashHandler.create();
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
            try {
                addInjector(new IClipboardProxy());
            } catch (Throwable t) {
                Slog.e(TAG, "IClipboardProxy unavailable, skipping", t);
            }
            addInjector(new IAppWidgetManagerProxy());
            addInjector(new ContentServiceStub());
            addInjector(new IWindowManagerProxy());
            addInjector(new IUserManagerProxy());
            addInjector(new RestrictionsManagerStub());
            addInjector(new IMediaSessionManagerProxy());
            addInjector(new IAudioServiceProxy());
            addInjector(new ISensorPrivacyManagerProxy());
            // WorkManagerProxy and legacy getWho() == null placeholder proxies
            // removed: they injected nothing and added reflection churn per launch.
            addInjector(new IMiuiSecurityManagerProxy());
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

            // Android 10-16 & OEM compatibility binder proxies: align guest
            // package / AttributionSource args with the host UID and fail soft
            // when restricted by SELinux or permission checks.
            addSafeService("usagestats", "android.app.usage.IUsageStatsManager$Stub");
            addSafeService("crossprofileapps", "android.content.pm.ICrossProfileApps$Stub");
            addSafeService("isub", "com.android.internal.telephony.ISub$Stub");
            addSafeService("isms", "com.android.internal.telephony.ISms$Stub");
            addSafeService("input_method", "com.android.internal.view.IInputMethodManager$Stub");
            addSafeService("usb", "android.hardware.usb.IUsbManager$Stub");
            addSafeService("backup", "android.app.backup.IBackupManager$Stub");
            addSafeService("webviewupdate", "android.webkit.IWebViewUpdateService$Stub");
            addSafeService("nfc", "android.nfc.INfcAdapter$Stub");
            addSafeService("netstats", "android.net.INetworkStatsService$Stub");
            addSafeService("media_projection", "android.media.projection.IMediaProjectionManager$Stub");
            addSafeService("trust", "android.app.trust.ITrustManager$Stub");
            addSafeService("search", "android.app.ISearchManager$Stub");
            addSafeService("wallpaper", "android.app.IWallpaperManager$Stub");
            addSafeService("batterystats", "com.android.internal.app.IBatteryStats$Stub");
            addSafeService("dropbox", "com.android.internal.os.IDropBoxManagerService$Stub");
            addSafeService("lock_settings", "com.android.internal.widget.ILockSettings$Stub");
            addSafeService("sec_clipboard", "android.sec.clipboard.IClipboardService$Stub");
            if (BuildCompat.isOreo()) {
                addSafeService("companiondevice", "android.companion.ICompanionDeviceManager$Stub");
            }
            if (BuildCompat.isPie()) {
                addSafeService("slice", "android.app.slice.ISliceManager$Stub");
            }

            if (BuildCompat.isQ()) {
                addSafeService("role", "android.app.role.IRoleManager$Stub");
                addSafeService("uri_grants", "android.app.IUriGrantsManager$Stub");
                addSafeService("time_detector", "android.app.timedetector.ITimeDetectorService$Stub");
                addSafeService("time_zone_detector", "android.app.timezonedetector.ITimeZoneDetectorService$Stub");
                addSafeService("biometric", "android.hardware.biometrics.IBiometricService$Stub");
                addSafeService("content_capture", "android.view.contentcapture.IContentCaptureManager$Stub");
                addSafeService("rollback", "android.content.rollback.IRollbackManager$Stub");
            }
            if (BuildCompat.isR()) {
                addSafeService("auth", "android.hardware.biometrics.IAuthService$Stub");
                addSafeService("app_integrity", "android.content.integrity.IAppIntegrityManager$Stub");
                addSafeService("tethering", "android.net.ITetheringConnector$Stub");
                addSafeService("stats", "android.os.IStatsManagerService$Stub");
            }
            if (BuildCompat.isS()) {
                addSafeService("game", "android.app.IGameManagerService$Stub");
                addSafeService("media_metrics", "android.media.metrics.IMediaMetricsManager$Stub");
                addSafeService("translation", "android.view.translation.ITranslationManager$Stub");
                addSafeService("speech_recognition", "android.speech.IRecognitionServiceManager$Stub");
                addSafeService("domain_verification", "android.content.pm.verify.domain.IDomainVerificationManager$Stub");
                addSafeService("vcn_management", "android.net.vcn.IVcnManagementService$Stub");
                addSafeService("app_hibernation", "android.apphibernation.IAppHibernationService$Stub");
                addSafeService("uwb", "android.uwb.IUwbAdapter$Stub");
                addSafeService("font", "com.android.internal.graphics.fonts.IFontManager$Stub");
            }
            if (android.os.Build.VERSION.SDK_INT >= 33) {
                addSafeService("adservices", "android.app.adservices.IAdServicesManager$Stub");
            }
            if (android.os.Build.VERSION.SDK_INT >= 34) {
                addSafeService("credential", "android.credentials.ICredentialManager$Stub");
                addSafeService("grammatical_inflection", "android.app.IGrammaticalInflectionManager$Stub");
                addSafeService("virtualdevice", "android.companion.virtual.IVirtualDeviceManager$Stub");
                addSafeService("healthconnect", "android.health.connect.aidl.IHealthConnectService$Stub");
            }
            if (android.os.Build.VERSION.SDK_INT >= 36) {
                addSafeService("supervision", "android.app.supervision.ISupervisionManager$Stub");
            }
        }
        injectAll();
    }

    private void addSafeService(String serviceName, String stubClassName) {
        try {
            addInjector(new SafeBinderServiceProxy(serviceName, stubClassName));
        } catch (Throwable t) {
            Slog.d(TAG, "SafeBinderServiceProxy init skipped for " + serviceName);
        }
    }

    public void checkEnv(Class<?> clazz) {
        IInjectHook iInjectHook = mInjectors.get(clazz);
        if (iInjectHook != null && iInjectHook.isBadEnv()) {
            Log.d(TAG, "checkEnv: " + clazz.getSimpleName() + " is bad env");
            iInjectHook.injectHook();
        }
    }

    public void checkAll() {
        for (Map.Entry<Object, IInjectHook> entry : mInjectors.entrySet()) {
            IInjectHook iInjectHook = entry.getValue();
            if (iInjectHook != null && iInjectHook.isBadEnv()) {
                Log.d(TAG, "checkEnv: " + entry.getKey() + " is bad env");
                iInjectHook.injectHook();
            }
        }
    }

    void addInjector(IInjectHook injectHook) {
        if (injectHook == null) {
            return;
        }
        Object key = injectHook instanceof SafeBinderServiceProxy
                ? "safe:" + ((SafeBinderServiceProxy) injectHook).getServiceName()
                : injectHook.getClass();
        mInjectors.put(key, injectHook);
    }

    void injectAll() {
        boolean guest = CloneSpaceCore.get().isBlackProcess();
        if (guest) {
            com.silospace.engine.core.log.CloneLog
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
                    com.silospace.engine.core.log.CloneLog
                            .breadcrumb("hook FAILED "
                                    + (value == null ? "null" : value.getClass().getSimpleName()), e);
                }
                handleHookError(value, e);
            }
        }
        if (guest) {
            com.silospace.engine.core.log.CloneLog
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
            "HCallbackProxy"
        };
        
        for (String hookName : criticalHooks) {
            boolean found = false;
            for (IInjectHook hook : mInjectors.values()) {
                if (hook != null && hook.getClass().getSimpleName().equals(hookName)) {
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
