package com.aiyakuaile.clonespace.engine.fake.service;


import android.os.IBinder;

import java.lang.reflect.Method;

import black.android.os.BRServiceManager;
import com.aiyakuaile.clonespace.engine.fake.hook.BinderInvocationStub;
import com.aiyakuaile.clonespace.engine.utils.Slog;


public class ISystemUpdateProxy extends BinderInvocationStub {
    public static final String TAG = "ISystemUpdateProxy";

    public ISystemUpdateProxy() {
        super(BRServiceManager.get().getService("system_update"));
    }

    @Override
    protected Object getWho() {
        try {
            IBinder binder = BRServiceManager.get().getService("system_update");
            if (binder == null) {
                return null;
            }
            Class<?> stub = Class.forName("android.os.ISystemUpdateManager$Stub");
            Method asInterface = stub.getMethod("asInterface", IBinder.class);
            return asInterface.invoke(null, binder);
        } catch (Throwable t) {
            Slog.e(TAG, "system_update service unavailable, proxy disabled", t);
            return null;
        }
    }

    @Override
    protected void inject(Object baseInvocation, Object proxyInvocation) {
        replaceSystemService("system_update");
    }

    @Override
    public boolean isBadEnv() {
        return false;
    }
}
