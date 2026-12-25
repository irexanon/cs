package com.silospace.engine.fake.service.base;

import android.os.IBinder;

import java.lang.reflect.Method;

import black.android.os.BRServiceManager;
import com.silospace.engine.fake.hook.BinderInvocationStub;
import com.silospace.engine.utils.Slog;

/**
 * Generic safe Binder service proxy for system services whose primary failure mode
 * in virtualized guest processes is guest-package / AttributionSource UID validation
 * or missing service / permission checks across Android 10-16 ROMs.
 */
public class SafeBinderServiceProxy extends BinderInvocationStub {
    private static final String TAG = "SafeBinderServiceProxy";

    private final String mServiceName;
    private final String mStubClassName;

    public SafeBinderServiceProxy(String serviceName, String stubClassName) {
        super(safeGetService(serviceName));
        mServiceName = serviceName;
        mStubClassName = stubClassName;
    }

    private static IBinder safeGetService(String serviceName) {
        try {
            return BRServiceManager.get().getService(serviceName);
        } catch (Throwable t) {
            Slog.w(TAG, "Lookup failed for service " + serviceName, t);
            return null;
        }
    }

    @Override
    protected Object getWho() {
        try {
            IBinder binder = BRServiceManager.get().getService(mServiceName);
            if (binder == null) {
                return null;
            }
            Class<?> stub = Class.forName(mStubClassName);
            Method asInterface = stub.getMethod("asInterface", IBinder.class);
            return asInterface.invoke(null, binder);
        } catch (Throwable t) {
            Slog.d(TAG, "Skipping unavailable service proxy: " + mServiceName + " (" + mStubClassName + ")");
            return null;
        }
    }

    public String getServiceName() {
        return mServiceName;
    }

    @Override
    protected void inject(Object baseInvocation, Object proxyInvocation) {
        if (safeGetService(mServiceName) != null) {
            replaceSystemService(mServiceName);
        }
    }

    @Override
    public boolean isBadEnv() {
        IBinder binder = safeGetService(mServiceName);
        return binder != null && binder != this;
    }
}
