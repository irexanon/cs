package com.silospace.engine.fake.service;

import android.content.pm.PackageManager;

import java.lang.reflect.Method;

import black.android.app.BRActivityThread;
import black.android.app.BRContextImpl;
import black.android.os.BRServiceManager;
import black.android.permission.BRIPermissionManagerStub;
import com.silospace.engine.CloneSpaceCore;
import com.silospace.engine.fake.hook.BinderInvocationStub;
import com.silospace.engine.fake.hook.MethodHook;
import com.silospace.engine.fake.hook.ProxyMethod;
import com.silospace.engine.fake.service.base.PkgMethodProxy;
import com.silospace.engine.fake.service.base.ValueMethodProxy;
import com.silospace.engine.utils.Reflector;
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
        addMethodHook(new ValueMethodProxy("isPermissionRevokedByPolicy", false));
        addMethodHook(new ValueMethodProxy("removePermission", null));
        addMethodHook(new ValueMethodProxy("updatePermissionFlags", null));
        addMethodHook(new ValueMethodProxy("updatePermissionFlagsForAllApps", null));
        addMethodHook(new PkgMethodProxy("shouldShowRequestPermissionRationale"));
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
            if (args != null && args.length >= 2 && args[0] instanceof String && args[1] instanceof String) {
                String permission = (String) args[0];
                String packageName = (String) args[1];
                String guest = CloneSpaceCore.getAppPackageName();
                String host = CloneSpaceCore.getHostPkg();
                String lookupPkg = packageName;
                if (host != null && host.equals(packageName) && guest != null) {
                    lookupPkg = guest;
                }
                Integer virtual = VirtualPermissionCheck.checkByPackage(permission, lookupPkg);
                if (virtual != null && virtual == PackageManager.PERMISSION_GRANTED) {
                    return virtual;
                }
                if (guest != null && host != null && guest.equals(packageName)) {
                    args[1] = host;
                }
            }
            return method.invoke(who, args);
        }
    }

    @Override
    public boolean isBadEnv() {
        return false;
    }

}
