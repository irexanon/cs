package com.aiyakuaile.clonespace.engine.fake.service;

import android.app.ActivityManager;

import java.lang.reflect.Method;

import black.android.app.BRActivityTaskManager;
import black.android.app.BRIActivityTaskManagerStub;
import black.android.os.BRServiceManager;
import black.android.util.BRSingleton;
import com.aiyakuaile.clonespace.engine.fake.hook.BinderInvocationStub;
import com.aiyakuaile.clonespace.engine.fake.hook.MethodHook;
import com.aiyakuaile.clonespace.engine.fake.hook.ProxyMethod;
import com.aiyakuaile.clonespace.engine.fake.hook.ProxyMethods;
import com.aiyakuaile.clonespace.engine.fake.hook.ScanClass;
import com.aiyakuaile.clonespace.engine.utils.compat.TaskDescriptionCompat;


@ScanClass(ActivityManagerCommonProxy.class)
public class IActivityTaskManagerProxy extends BinderInvocationStub {
    public static final String TAG = "ActivityTaskManager";

    public IActivityTaskManagerProxy() {
        super(BRServiceManager.get().getService("activity_task"));
    }

    @Override
    protected Object getWho() {
        return BRIActivityTaskManagerStub.get().asInterface(BRServiceManager.get().getService("activity_task"));
    }

    @Override
    protected void inject(Object baseInvocation, Object proxyInvocation) {
        replaceSystemService("activity_task");
        BRActivityTaskManager.get().getService();
        Object o = BRActivityTaskManager.get().IActivityTaskManagerSingleton();
        if (o != null) {
            BRSingleton.get(o)._set_mInstance(BRIActivityTaskManagerStub.get().asInterface(this));
        }
    }

    @Override
    public boolean isBadEnv() {
        return false;
    }

    
    @ProxyMethod("setTaskDescription")
    public static class SetTaskDescription extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            if (args != null && args.length > 1 && args[1] instanceof ActivityManager.TaskDescription) {
                args[1] = TaskDescriptionCompat.fix((ActivityManager.TaskDescription) args[1]);
            }
            return method.invoke(who, args);
        }
    }

    // Screen-capture detection (API 34+): gracefully handle SecurityException
    // on older shells built before DETECT_SCREEN_CAPTURE was added to the manifest.
    @ProxyMethods({"registerScreenCaptureObserver", "unregisterScreenCaptureObserver"})
    public static class ScreenCaptureObserver extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            try {
                return method.invoke(who, args);
            } catch (Throwable t) {
                Throwable cause = t;
                while (cause instanceof java.lang.reflect.InvocationTargetException
                        && cause.getCause() != null) {
                    cause = cause.getCause();
                }
                if (cause instanceof SecurityException) {
                    try {
                        com.aiyakuaile.clonespace.engine.core.log.CloneLog.breadcrumb(
                                method.getName() + " denied (old shell manifest), local no-op");
                    } catch (Throwable ignored) {
                    }
                    return null;
                }
                throw cause;
            }
        }
    }
}
