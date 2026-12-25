package com.silospace.engine.fake.service;

import android.content.pm.PackageManager;

import java.lang.reflect.Method;

import black.android.app.BRActivityThread;
import black.android.os.BRServiceManager;
import black.android.permission.BRIPermissionManagerStub;
import com.silospace.engine.CloneSpaceCore;
import com.silospace.engine.app.BActivityThread;
import com.silospace.engine.core.policy.VirtualPermissionManager;
import com.silospace.engine.fake.hook.BinderInvocationStub;
import com.silospace.engine.fake.hook.MethodHook;
import com.silospace.engine.fake.hook.ProxyMethod;
import com.silospace.engine.fake.service.base.ValueMethodProxy;
import com.silospace.engine.utils.MethodParameterUtils;
import com.silospace.engine.utils.compat.BuildCompat;


public class IPermissionManagerProxy extends BinderInvocationStub {
    public static final String TAG = "IPermissionManagerProxy";

    private static final String P = "permissionmgr";

    public IPermissionManagerProxy() {
        super(BRServiceManager.get().getService(P));
    }

    @Override
    protected Object getWho() {
        return BRIPermissionManagerStub.get().asInterface(BRServiceManager.get().getService(P));
    }

    @Override
    protected void inject(Object baseInvocation, Object proxyInvocation) {
        replaceSystemService("permissionmgr");
        BRActivityThread.getWithException()._set_sPermissionManager(proxyInvocation);
    }

    @Override
    protected void onBindMethod() {
        super.onBindMethod();
        addMethodHook(new ValueMethodProxy("addPermissionAsync", true));
        addMethodHook(new ValueMethodProxy("addPermission", true));
        addMethodHook(new ValueMethodProxy("performDexOpt", true));
        addMethodHook(new ValueMethodProxy("performDexOptIfNeeded", false));
        addMethodHook(new ValueMethodProxy("performDexOptSecondary", true));
        addMethodHook(new ValueMethodProxy("addOnPermissionsChangeListener", 0));
        addMethodHook(new ValueMethodProxy("removeOnPermissionsChangeListener", 0));
        addMethodHook(new ValueMethodProxy("checkDeviceIdentifierAccess", false));
        if (BuildCompat.isOreo()) {
            addMethodHook(new ValueMethodProxy("notifyDexLoad", 0));
            addMethodHook(new ValueMethodProxy("notifyPackageUse", 0));
            addMethodHook(new ValueMethodProxy("setInstantAppCookie", false));
            addMethodHook(new ValueMethodProxy("isInstantApp", false));
        }
    }

    @ProxyMethod("checkPermission")
    public static class CheckPermission extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            String permission = args != null && args.length > 0 && args[0] instanceof String
                    ? (String) args[0] : null;
            String packageName = args != null && args.length > 1 && args[1] instanceof String
                    ? (String) args[1] : null;
            String resolved = VirtualPermissionCheck.resolveVirtualPackage(packageName);
            if (VirtualPermissionCheck.isExplicitlyDenied(permission, resolved)) {
                return PackageManager.PERMISSION_DENIED;
            }
            Integer virtual = VirtualPermissionCheck.checkByPackage(permission, resolved);
            if (virtual != null) {
                if (virtual == PackageManager.PERMISSION_GRANTED
                        || VirtualPermissionManager.isRuntimeDangerousPermission(permission)) {
                    return virtual;
                }
            }
            return method.invoke(who, args);
        }
    }

    @ProxyMethod("checkUidPermission")
    public static class CheckUidPermission extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            String permission = args != null && args.length > 0 && args[0] instanceof String
                    ? (String) args[0] : null;
            int uid = args != null && args.length > 1 ? MethodParameterUtils.toInt(args[1]) : -1;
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
            return method.invoke(who, args);
        }
    }

    @ProxyMethod("shouldShowRequestPermissionRationale")
    public static class ShouldShowRequestPermissionRationale extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            String packageName = args != null && args.length > 0 && args[0] instanceof String
                    ? (String) args[0] : null;
            String permission = args != null && args.length > 1 && args[1] instanceof String
                    ? (String) args[1] : null;
            String resolved = VirtualPermissionCheck.resolveVirtualPackage(packageName);
            if (resolved != null && CloneSpaceCore.getBPackageManager()
                    .isInstalled(resolved, BActivityThread.getUserId())) {
                if (VirtualPermissionCheck.isExplicitlyDenied(permission, resolved)) {
                    return false;
                }
                Integer virtual = VirtualPermissionCheck.checkByPackage(permission, resolved);
                if (virtual != null) {
                    return false;
                }
            }
            MethodParameterUtils.replaceFirstAppPkg(args);
            return method.invoke(who, args);
        }
    }

    @ProxyMethod("getPermissionFlags")
    public static class GetPermissionFlags extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            String packageName = args != null && args.length > 0 && args[0] instanceof String
                    ? (String) args[0] : null;
            String resolved = VirtualPermissionCheck.resolveVirtualPackage(packageName);
            if (resolved != null && CloneSpaceCore.getBPackageManager()
                    .isInstalled(resolved, BActivityThread.getUserId())) {
                return 0;
            }
            MethodParameterUtils.replaceFirstAppPkg(args);
            return method.invoke(who, args);
        }
    }

    @ProxyMethod("grantRuntimePermission")
    public static class GrantRuntimePermission extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            String packageName = args != null && args.length > 0 && args[0] instanceof String
                    ? (String) args[0] : null;
            String permission = args != null && args.length > 1 && args[1] instanceof String
                    ? (String) args[1] : null;
            String resolved = VirtualPermissionCheck.resolveVirtualPackage(packageName);
            int userId = BActivityThread.getUserId();
            if (resolved != null && permission != null
                    && CloneSpaceCore.getBPackageManager().isInstalled(resolved, userId)) {
                VirtualPermissionManager.setPermissionGranted(userId, resolved, permission, true);
                return null;
            }
            MethodParameterUtils.replaceFirstAppPkg(args);
            return method.invoke(who, args);
        }
    }

    @ProxyMethod("revokeRuntimePermission")
    public static class RevokeRuntimePermission extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            String packageName = args != null && args.length > 0 && args[0] instanceof String
                    ? (String) args[0] : null;
            String permission = args != null && args.length > 1 && args[1] instanceof String
                    ? (String) args[1] : null;
            String resolved = VirtualPermissionCheck.resolveVirtualPackage(packageName);
            int userId = BActivityThread.getUserId();
            if (resolved != null && permission != null
                    && CloneSpaceCore.getBPackageManager().isInstalled(resolved, userId)) {
                VirtualPermissionManager.setPermissionGranted(userId, resolved, permission, false);
                return null;
            }
            MethodParameterUtils.replaceFirstAppPkg(args);
            return method.invoke(who, args);
        }
    }

    @Override
    public boolean isBadEnv() {
        try {
            Object current = BRActivityThread.get().sPermissionManager();
            return current != null && current != getProxyInvocation();
        } catch (Throwable ignored) {
            return false;
        }
    }
}
