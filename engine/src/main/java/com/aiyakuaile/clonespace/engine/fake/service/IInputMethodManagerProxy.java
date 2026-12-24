package com.aiyakuaile.clonespace.engine.fake.service;

import android.content.Context;
import android.os.IBinder;

import java.lang.reflect.Method;

import black.android.os.BRServiceManager;
import com.aiyakuaile.clonespace.engine.fake.hook.BinderInvocationStub;
import com.aiyakuaile.clonespace.engine.fake.hook.MethodHook;
import com.aiyakuaile.clonespace.engine.fake.hook.ProxyMethod;
import com.aiyakuaile.clonespace.engine.fake.hook.ScanClass;
import com.aiyakuaile.clonespace.engine.utils.Slog;


@ScanClass(IInputMethodManagerProxy.class)
public class IInputMethodManagerProxy extends BinderInvocationStub {
    public static final String TAG = "IInputMethodManagerProxy";

    public IInputMethodManagerProxy() {
        super(BRServiceManager.get().getService(Context.INPUT_METHOD_SERVICE));
    }

    @Override
    protected Object getWho() {
        try {
            IBinder binder = BRServiceManager.get().getService(Context.INPUT_METHOD_SERVICE);
            if (binder == null) {
                return null;
            }
            Class<?> stub;
            try {
                stub = Class.forName("com.android.internal.inputmethod.IInputMethodManager$Stub");
            } catch (ClassNotFoundException e) {
                stub = Class.forName("com.android.internal.view.IInputMethodManager$Stub");
            }
            Method asInterface = stub.getMethod("asInterface", IBinder.class);
            return asInterface.invoke(null, binder);
        } catch (Throwable t) {
            Slog.e(TAG, "input method service unavailable, proxy disabled", t);
            return null;
        }
    }

    @Override
    protected void inject(Object baseInvocation, Object proxyInvocation) {
        replaceSystemService(Context.INPUT_METHOD_SERVICE);
    }

    @Override
    public boolean isBadEnv() {
        return false;
    }

    @ProxyMethod("startInputOrWindowGainedFocus")
    public static class StartInputOrWindowGainedFocus extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return method.invoke(who, args);
        }
    }
}
