package com.aiyakuaile.clonespace.engine.fake.service;

import android.content.Context;
import android.os.IBinder;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

import black.android.content.BRClipboardManager;
import black.android.os.BRServiceManager;
import com.aiyakuaile.clonespace.engine.CloneSpaceCore;
import com.aiyakuaile.clonespace.engine.fake.hook.BinderInvocationStub;
import com.aiyakuaile.clonespace.engine.utils.MethodParameterUtils;
import com.aiyakuaile.clonespace.engine.utils.Slog;


public class IClipboardProxy extends BinderInvocationStub {
    public static final String TAG = "IClipboardProxy";

    public IClipboardProxy() {
        super(BRServiceManager.get().getService(Context.CLIPBOARD_SERVICE));
    }

    @Override
    protected Object getWho() {
        IBinder binder = BRServiceManager.get().getService(Context.CLIPBOARD_SERVICE);
        if (binder == null) {
            return null;
        }
        try {
            Class<?> stubClass = Class.forName("android.content.IClipboard$Stub");
            Method asInterface = stubClass.getMethod("asInterface", IBinder.class);
            return asInterface.invoke(null, binder);
        } catch (Throwable t) {
            Slog.w(TAG, "Failed to resolve IClipboard$Stub.asInterface", t);
            return null;
        }
    }

    @Override
    protected void inject(Object baseInvocation, Object proxyInvocation) {
        try {
            if (BRClipboardManager.get()._check_sService() != null) {
                BRClipboardManager.get()._set_sService(getProxyInvocation());
            }
        } catch (Throwable ignored) {
        }
        replaceSystemService(Context.CLIPBOARD_SERVICE);
    }

    @Override
    public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
        if (args != null) {
            MethodParameterUtils.replaceAllAppPkg(args);
            // Also normalize guest userId args if passed right after package name
            String hostPkg = CloneSpaceCore.getHostPkg();
            int hostUserId = CloneSpaceCore.getHostUserId();
            for (int i = 0; i < args.length; i++) {
                if (hostPkg != null && hostPkg.equals(args[i]) && i + 1 < args.length && args[i + 1] instanceof Integer) {
                    int val = (Integer) args[i + 1];
                    if (val == CloneSpaceCore.getUserId() && val != hostUserId) {
                        args[i + 1] = hostUserId;
                    }
                }
            }
        }
        try {
            return guardReturn(method, super.invoke(proxy, method, args), "IClipboardProxy.invoke");
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause();
            if (cause instanceof SecurityException || cause instanceof IllegalArgumentException) {
                Slog.w(TAG, "Clipboard call denied (" + method.getName() + "): " + cause.getMessage());
                return guardReturn(method, null, "IClipboardProxy.denied");
            }
            throw e;
        }
    }

    @Override
    public boolean isBadEnv() {
        return false;
    }
}
