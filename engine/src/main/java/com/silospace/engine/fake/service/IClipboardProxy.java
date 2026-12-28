package com.silospace.engine.fake.service;

import android.content.Context;
import android.os.Build;
import android.os.IBinder;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

import black.android.content.BRClipboardManager;
import black.android.content.BRClipboardManagerOreo;
import black.android.os.BRServiceManager;
import com.silospace.engine.CloneSpaceCore;
import com.silospace.engine.fake.hook.BinderInvocationStub;
import com.silospace.engine.utils.MethodParameterUtils;
import com.silospace.engine.utils.Slog;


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
        replaceSystemService(Context.CLIPBOARD_SERVICE);
        // Also update a ClipboardManager created before the service-cache hook.
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Context ctx = CloneSpaceCore.getContext();
                Object manager = ctx != null ? ctx.getSystemService(Context.CLIPBOARD_SERVICE) : null;
                if (manager != null) {
                    BRClipboardManagerOreo.get(manager)._set_mService((android.os.IInterface) proxyInvocation);
                }
            } else if (BRClipboardManager.get()._check_sService() != null) {
                BRClipboardManager.get()._set_sService((android.os.IInterface) proxyInvocation);
            }
        } catch (Throwable ignored) {
        }
    }

    @Override
    public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
        Object[] actual = args;
        if (args != null) {
            actual = args.clone();
            Class<?>[] types = method.getParameterTypes();
            String hostPkg = CloneSpaceCore.getHostPkg();
            int hostUserId = CloneSpaceCore.getHostUserId();
            for (int i = 0; i < types.length && i < actual.length; i++) {
                if (types[i] != String.class) continue;
                // System clipboard methods pass callingPackage before attributionTag/userId.
                actual[i] = hostPkg;
                int next = i + 1;
                if (next < types.length && next < actual.length && types[next] == String.class) {
                    actual[next++] = null; // A guest attribution tag is not declared by the host.
                }
                if (next < types.length && next < actual.length && types[next] == int.class) {
                    actual[next] = hostUserId;
                }
                break;
            }
            MethodParameterUtils.replaceAllAppPkg(actual);
        }
        try {
            return guardReturn(method, super.invoke(proxy, method, actual), "IClipboardProxy.invoke");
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
        return BRServiceManager.get().getService(Context.CLIPBOARD_SERVICE) != this;
    }
}
