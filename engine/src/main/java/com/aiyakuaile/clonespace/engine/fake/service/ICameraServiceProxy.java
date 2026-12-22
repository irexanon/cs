package com.aiyakuaile.clonespace.engine.fake.service;

import android.os.IBinder;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

import black.android.os.BRServiceManager;
import com.aiyakuaile.clonespace.engine.fake.hook.BinderInvocationStub;
import com.aiyakuaile.clonespace.engine.utils.MethodParameterUtils;
import com.aiyakuaile.clonespace.engine.utils.Slog;

/**
 * Proxies android.hardware.ICameraService ("media.camera") so camera connection
 * calls from cloned apps carry the host package name and a UID-consistent
 * AttributionSource, preventing Android 13-15 package/UID mismatch SecurityExceptions.
 */
public class ICameraServiceProxy extends BinderInvocationStub {
    private static final String TAG = "ICameraServiceProxy";
    private static final String SERVICE_NAME = "media.camera";

    public ICameraServiceProxy() {
        super(safeGetService());
    }

    private static IBinder safeGetService() {
        try {
            return BRServiceManager.get().getService(SERVICE_NAME);
        } catch (Throwable t) {
            Slog.w(TAG, "media.camera lookup failed, proxy disabled", t);
            return null;
        }
    }

    @Override
    protected Object getWho() {
        try {
            IBinder binder = BRServiceManager.get().getService(SERVICE_NAME);
            if (binder == null) {
                return null;
            }
            Class<?> stub = Class.forName("android.hardware.ICameraService$Stub");
            Method asInterface = stub.getMethod("asInterface", IBinder.class);
            return asInterface.invoke(null, binder);
        } catch (Throwable t) {
            Slog.w(TAG, "ICameraService unavailable, proxy disabled", t);
            return null;
        }
    }

    @Override
    protected void inject(Object baseInvocation, Object proxyInvocation) {
        replaceSystemService(SERVICE_NAME);
    }

    @Override
    public boolean isBadEnv() {
        return false;
    }

    @Override
    public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
        MethodParameterUtils.replaceGuestPkg(args);
        MethodParameterUtils.fixAttributionSources(args);
        try {
            return super.invoke(proxy, method, args);
        } catch (InvocationTargetException e) {
            throw e.getTargetException() != null ? e.getTargetException() : e;
        }
    }
}
