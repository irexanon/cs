package com.aiyakuaile.clonespace.engine.fake.service;

import android.content.Context;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import black.android.media.BRIMediaRouterServiceStub;
import black.android.os.BRServiceManager;
import com.aiyakuaile.clonespace.engine.fake.hook.BinderInvocationStub;
import com.aiyakuaile.clonespace.engine.fake.hook.MethodHook;
import com.aiyakuaile.clonespace.engine.fake.hook.ProxyMethod;
import com.aiyakuaile.clonespace.engine.utils.MethodParameterUtils;
import com.aiyakuaile.clonespace.engine.utils.Slog;
import com.aiyakuaile.clonespace.engine.utils.compat.ParceledListSliceCompat;


/**
 * IMediaRouterService ("media_router") proxy.
 *
 * Many methods take a callerPackageName that the service validates against
 * the calling uid ("callerPackageName does not match calling uid"). A guest
 * passes its own package but runs under the host uid, so every such call
 * must be rewritten to the host package. This is done for all methods in
 * invoke() instead of per-method hooks, because the set of methods carrying
 * a package argument grows across API levels (getSystemRoutes,
 * registerRouter2, registerManager, requestCreateSession*, ...); missing
 * one crashes the guest (YouTube dies in MediaRouter2.<init> via
 * getSystemRoutes during Activity start).
 *
 * If the service still denies a call, return a safe empty/default value
 * instead of letting SecurityException kill the guest; cast routes are then
 * simply unavailable for that call.
 */
public class IMediaRouterServiceProxy extends BinderInvocationStub {

    private static final String TAG = "IMediaRouterServiceProxy";

    public IMediaRouterServiceProxy() {
        super(BRServiceManager.get().getService(Context.MEDIA_ROUTER_SERVICE));
    }

    @Override
    protected Object getWho() {
        return BRIMediaRouterServiceStub.get().asInterface(BRServiceManager.get().getService(Context.MEDIA_ROUTER_SERVICE));
    }

    @Override
    protected void inject(Object baseInvocation, Object proxyInvocation) {
        replaceSystemService(Context.MEDIA_ROUTER_SERVICE);
    }

    @Override
    public boolean isBadEnv() {
        return false;
    }

    @Override
    public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
        replaceGuestPackageArgs(args);
        try {
            return guardReturn(method, super.invoke(proxy, method, args), "IMediaRouterServiceProxy.invoke");
        } catch (Throwable t) {
            Throwable cause = unwrap(t);
            if (cause instanceof SecurityException) {
                Slog.w(TAG, method.getName() + " denied by system, returning default", cause);
                return guardReturn(method, defaultValue(method), "IMediaRouterServiceProxy.catchDefault");
            }
            if (cause instanceof Error) {
                Slog.e(TAG, method.getName() + " proxy error, delegating raw", cause);
                return guardReturn(method, invokeBaseRaw(method, args), "IMediaRouterServiceProxy.invoke");
            }
            throw cause;
        }
    }

    private static void replaceGuestPackageArgs(Object[] args) {
        if (args == null) {
            return;
        }
        // Caller package args name the current guest; rewrite to host.
        // Guest-equality only: no cross-process isInstalled check per call.
        MethodParameterUtils.replaceGuestPkg(args);
    }

    private static Throwable unwrap(Throwable t) {
        while (t instanceof InvocationTargetException && t.getCause() != null) {
            t = t.getCause();
        }
        return t;
    }



    @ProxyMethod("registerClientAsUser")
    public static class registerClientAsUser extends MethodHook {

        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            MethodParameterUtils.replaceFirstAppPkg(args);
            return method.invoke(who, args);
        }
    }

    @ProxyMethod("registerRouter2")
    public static class registerRouter2 extends MethodHook {

        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            MethodParameterUtils.replaceFirstAppPkg(args);
            return method.invoke(who, args);
        }
    }

    private static Object defaultValue(Method method) {
        Class<?> type = method.getReturnType();
        if (type == void.class || type == Void.class) {
            return null;
        }
        if (type == boolean.class) {
            return false;
        }
        if (type == int.class) {
            return 0;
        }
        if (type == long.class) {
            return 0L;
        }
        if (ParceledListSliceCompat.isReturnParceledListSlice(method)) {
            return ParceledListSliceCompat.create(new ArrayList<>());
        }
        if (List.class.isAssignableFrom(type)) {
            return new ArrayList<>();
        }
        return null;
    }
}
