package com.aiyakuaile.clonespace.engine.fake.service;

import android.content.Context;
import android.os.IBinder;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

import black.android.os.BRServiceManager;
import com.aiyakuaile.clonespace.engine.fake.hook.BinderInvocationStub;
import com.aiyakuaile.clonespace.engine.utils.MethodParameterUtils;
import com.aiyakuaile.clonespace.engine.utils.Slog;

/**
 * Proxies com.android.internal.telecom.ITelecomService ("telecom") so VoIP and
 * messaging apps checking call state or registering phone accounts pass host
 * package attribution and don't crash on SecurityException.
 */
public class ITelecomServiceProxy extends BinderInvocationStub {
    private static final String TAG = "ITelecomServiceProxy";
    private static final String SERVICE_NAME = Context.TELECOM_SERVICE;

    public ITelecomServiceProxy() {
        super(safeGetService());
    }

    private static IBinder safeGetService() {
        try {
            return BRServiceManager.get().getService(SERVICE_NAME);
        } catch (Throwable t) {
            Slog.w(TAG, "telecom lookup failed, proxy disabled", t);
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
            Class<?> stub = Class.forName("com.android.internal.telecom.ITelecomService$Stub");
            Method asInterface = stub.getMethod("asInterface", IBinder.class);
            return asInterface.invoke(null, binder);
        } catch (Throwable t) {
            Slog.w(TAG, "ITelecomService unavailable, proxy disabled", t);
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
            Throwable cause = e.getTargetException();
            if (cause instanceof SecurityException) {
                Slog.w(TAG, "Suppressed SecurityException on telecom." + method.getName());
                return defaultValue(method.getReturnType());
            }
            throw cause != null ? cause : e;
        } catch (SecurityException e) {
            Slog.w(TAG, "Suppressed SecurityException on telecom." + method.getName());
            return defaultValue(method.getReturnType());
        }
    }

    private static Object defaultValue(Class<?> type) {
        if (type == boolean.class) return false;
        if (type == int.class || type == short.class || type == byte.class) return 0;
        if (type == long.class) return 0L;
        if (type == float.class) return 0f;
        if (type == double.class) return 0d;
        if (type == char.class) return (char) 0;
        return null;
    }
}
