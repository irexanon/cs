package com.silospace.engine.fake.service;

import android.content.Context;
import android.os.IBinder;

import java.lang.reflect.Method;

import black.android.os.BRServiceManager;
import com.silospace.engine.CloneSpaceCore;
import com.silospace.engine.fake.hook.BinderInvocationStub;
import com.silospace.engine.fake.hook.MethodHook;
import com.silospace.engine.fake.hook.ProxyMethod;
import com.silospace.engine.utils.MethodParameterUtils;
import com.silospace.engine.utils.Slog;

public class IUiModeManagerProxy extends BinderInvocationStub {
    public static final String TAG = "IUiModeMgrProxy";
    private static final String SERVICE_NAME = Context.UI_MODE_SERVICE;

    public IUiModeManagerProxy() {
        super(BRServiceManager.get().getService(SERVICE_NAME));
    }

    @Override
    protected Object getWho() {
        IBinder binder = BRServiceManager.get().getService(SERVICE_NAME);
        if (binder == null) {
            return null;
        }
        try {
            Class<?> stubClass = Class.forName("android.app.IUiModeManager$Stub");
            return stubClass.getMethod("asInterface", IBinder.class).invoke(null, binder);
        } catch (Throwable t) {
            Slog.w(TAG, "Failed to resolve IUiModeManager$Stub.asInterface", t);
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
        rewriteArgs(method, args);
        try {
            return super.invoke(proxy, method, args);
        } catch (Throwable t) {
            Throwable cause = t.getCause() != null ? t.getCause() : t;
            if (cause instanceof SecurityException || cause instanceof IllegalArgumentException) {
                String msg = cause.getMessage();
                if (msg != null && (msg.contains("run as user 0")
                        || msg.contains("INTERACT_ACROSS_USERS")
                        || msg.contains("getForceInvertState")
                        || msg.contains("cannot query")
                        || msg.contains("callingPackage")
                        || msg.contains("does not belong to"))) {
                    Slog.w(TAG, "Bypassing UiMode enforcement for " + method.getName() + ": " + msg);
                    return safeReturnValue(method);
                }
            }
            throw cause;
        }
    }

    private static void rewriteArgs(Method method, Object[] args) {
        MethodParameterUtils.replaceAllAppPkg(args);
        if (args == null || args.length == 0) {
            return;
        }
        String name = method != null ? method.getName() : "";
        if ("getForceInvertState".equals(name)
                || name.contains("ForUser")
                || name.contains("AsUser")
                || name.contains("NightMode")) {
            int hostUserId = CloneSpaceCore.getHostUserId();
            int virtualUserId = CloneSpaceCore.getUserId();
            for (int i = 0; i < args.length; i++) {
                if (args[i] instanceof Integer) {
                    int val = (Integer) args[i];
                    if (val == virtualUserId || (val == 0 && hostUserId > 0)) {
                        args[i] = hostUserId;
                    }
                }
            }
        }
    }

    private static Object safeReturnValue(Method method) {
        Class<?> rt = method.getReturnType();
        if (rt == null || rt == Void.TYPE) {
            return null;
        }
        if (rt == Boolean.TYPE) {
            return false;
        }
        if (rt == Integer.TYPE) {
            return 0;
        }
        if (rt == Long.TYPE) {
            return 0L;
        }
        if (rt == Float.TYPE) {
            return 0f;
        }
        if (rt == Double.TYPE) {
            return 0d;
        }
        return null;
    }

    @ProxyMethod("getForceInvertState")
    public static class getForceInvertState extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) {
            rewriteArgs(method, args);
            // Returning disabled avoids cross-user enforcement crash on Android 16 work profile.
            return 0;
        }
    }
}
