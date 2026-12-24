package com.aiyakuaile.clonespace.engine.fake.service;

import android.content.Context;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

import black.android.app.BRIAlarmManagerStub;
import black.android.os.BRServiceManager;
import com.aiyakuaile.clonespace.engine.CloneSpaceCore;
import com.aiyakuaile.clonespace.engine.fake.hook.BinderInvocationStub;
import com.aiyakuaile.clonespace.engine.fake.hook.MethodHook;
import com.aiyakuaile.clonespace.engine.fake.hook.ProxyMethod;
import com.aiyakuaile.clonespace.engine.fake.hook.ProxyMethods;
import com.aiyakuaile.clonespace.engine.utils.MethodParameterUtils;
import com.aiyakuaile.clonespace.engine.utils.Slog;


public class IAlarmManagerProxy extends BinderInvocationStub {
    public static final String TAG = "IAlarmManagerProxy";

    public IAlarmManagerProxy() {
        super(BRServiceManager.get().getService(Context.ALARM_SERVICE));
    }

    @Override
    protected Object getWho() {
        return BRIAlarmManagerStub.get().asInterface(BRServiceManager.get().getService(Context.ALARM_SERVICE));
    }

    @Override
    protected void inject(Object baseInvocation, Object proxyInvocation) {
        replaceSystemService(Context.ALARM_SERVICE);
    }

    @Override
    public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
        MethodParameterUtils.replaceAllAppPkg(args);
        try {
            return guardReturn(method, super.invoke(proxy, method, args), "IAlarmManagerProxy.invoke");
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause();
            if (cause instanceof SecurityException || cause instanceof IllegalArgumentException) {
                Slog.w(TAG, "Alarm call denied for " + method.getName() + ": " + cause.getMessage());
                return guardReturn(method, null, "IAlarmManagerProxy.denied");
            }
            throw e;
        }
    }

    @ProxyMethods({"set", "setImpl", "setWindow", "setRepeating", "setInexactRepeating", "setExact", "setExactAndAllowWhileIdle", "setAlarmClock"})
    public static class SetAlarm extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            MethodParameterUtils.replaceAllAppPkg(args);
            try {
                return method.invoke(who, args);
            } catch (InvocationTargetException e) {
                Throwable cause = e.getCause();
                if (cause instanceof SecurityException) {
                    // Android 12+ throws SecurityException when exact alarms aren't permitted.
                    // Downgrade windowLengthMillis to inexact (>= 0) when available, else fail soft.
                    if (args != null && args.length >= 4 && args[2] instanceof Long && ((Long) args[2]) == 0L) {
                        Object[] inexactArgs = args.clone();
                        inexactArgs[2] = -1L; // AlarmManager.WINDOW_HEURISTIC
                        try {
                            return method.invoke(who, inexactArgs);
                        } catch (Throwable ignored) {
                        }
                    }
                    Slog.w(TAG, "Exact alarm denied (" + method.getName() + "), skipping safely");
                    return 0;
                }
                if (cause instanceof IllegalArgumentException || cause instanceof NullPointerException) {
                    Slog.w(TAG, "Alarm rejected (" + method.getName() + "): " + cause.getMessage());
                    return 0;
                }
                throw cause != null ? cause : e;
            }
        }
    }

    @ProxyMethod("canScheduleExactAlarms")
    public static class CanScheduleExactAlarms extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            if (args != null) {
                String hostPkg = CloneSpaceCore.getHostPkg();
                for (int i = 0; i < args.length; i++) {
                    if (args[i] instanceof String) {
                        args[i] = hostPkg;
                    }
                }
            }
            try {
                return method.invoke(who, args);
            } catch (Throwable t) {
                return false;
            }
        }
    }

    @Override
    public boolean isBadEnv() {
        return false;
    }
}
