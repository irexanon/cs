package com.aiyakuaile.clonespace.engine.fake.service.context.providers;

import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.IInterface;

import java.lang.reflect.Method;

import black.android.content.BRAttributionSource;
import com.aiyakuaile.clonespace.engine.CloneSpaceCore;
import com.aiyakuaile.clonespace.engine.core.device.DeviceProfileManager;
import com.aiyakuaile.clonespace.engine.fake.hook.ClassInvocationStub;
import com.aiyakuaile.clonespace.engine.utils.compat.ContextCompat;


public class SystemProviderStub extends ClassInvocationStub implements BContentProvider {
    private IInterface mBase;

    @Override
    public IInterface wrapper(IInterface contentProviderProxy, String appPkg) {
        mBase = contentProviderProxy;
        injectHook();
        return (IInterface) getProxyInvocation();
    }

    @Override
    protected Object getWho() {
        return mBase;
    }

    @Override
    protected void inject(Object baseInvocation, Object proxyInvocation) {

    }

    @Override
    protected void onBindMethod() {

    }

    @Override
    public boolean isBadEnv() {
        return false;
    }

    @Override
    public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
        if ("asBinder".equals(method.getName())) {
            return guardReturn(method, method.invoke(mBase, args), "SystemProviderStub.invoke");
        }
        
        String methodName = method.getName();
        
        
        
        if ("call".equals(methodName)) {
            // Settings.Secure.ANDROID_ID: provider call "GET_secure" with
            // arg "android_id" (argument positions vary by Android version).
            if (isAndroidIdCall(args)) {
                Bundle bundle = new Bundle();
                bundle.putString("value", DeviceProfileManager.current().androidId);
                return guardReturn(method, bundle, "SystemProviderStub.invoke");
            }
            
            if (args != null) {
                Class<?> attributionSourceClass = BRAttributionSource.getRealClass();
                for (int i = 0; i < args.length; i++) {
                    Object arg = args[i];
                    
                    if (arg != null && attributionSourceClass != null && 
                            arg.getClass().getName().equals(attributionSourceClass.getName())) {
                        ContextCompat.fixAttributionSourceState(arg, CloneSpaceCore.getHostUid());
                    }
                }
            }
            return guardReturn(method, method.invoke(mBase, args), "SystemProviderStub.invoke");
        }
        
        
        if ("query".equals(methodName) && isAndroidIdQuery(args)) {
            MatrixCursor cursor = new MatrixCursor(new String[]{"name", "value"});
            cursor.addRow(new Object[]{"android_id", DeviceProfileManager.current().androidId});
            return guardReturn(method, cursor, "SystemProviderStub.invoke");
        }

        if (args != null && args.length > 0) {
            Object arg = args[0];
            if (arg instanceof String) {
                // args[0] as a String is the calling package (pre-
                // AttributionSource IContentProvider signatures).
                // Rewrite only the guest package to the host; any
                // other string is payload and must pass through
                // unchanged (see ContentProviderStub).
                String guestPkg = null;
                try {
                    guestPkg = CloneSpaceCore.getAppPackageName();
                } catch (Throwable ignored) {
                }
                if (guestPkg != null && guestPkg.equals(arg)) {
                    args[0] = CloneSpaceCore.getHostPkg();
                }
            } else if (arg != null) {
                Class<?> attrSourceClass = BRAttributionSource.getRealClass();
                
                if (attrSourceClass != null && arg.getClass().getName().equals(attrSourceClass.getName())) {
                    ContextCompat.fixAttributionSourceState(arg, CloneSpaceCore.getHostUid());
                }
            }
        }
        return guardReturn(method, method.invoke(mBase, args), "SystemProviderStub.invoke");
    }

    private boolean isAndroidIdCall(Object[] args) {
        if (args == null) return false;
        boolean secureGet = false;
        boolean androidId = false;
        for (Object arg : args) {
            if (arg instanceof String) {
                String value = (String) arg;
                if ("android_id".equals(value)) {
                    androidId = true;
                } else if (value.startsWith("GET_secure") || value.startsWith("GET_ssaid")) {
                    secureGet = true;
                }
            }
        }
        return secureGet && androidId;
    }

    private boolean isAndroidIdQuery(Object[] args) {
        if (args == null) return false;
        for (Object arg : args) {
            if (arg instanceof Uri) {
                String path = ((Uri) arg).getPath();
                if (path != null && path.endsWith("/secure/android_id")) {
                    return true;
                }
            }
        }
        return false;
    }
}
