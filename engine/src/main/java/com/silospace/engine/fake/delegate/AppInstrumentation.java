package com.silospace.engine.fake.delegate;

import android.app.Activity;
import android.app.Application;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.os.Bundle;
import android.os.PersistableBundle;
import android.util.Log;

import java.lang.reflect.Field;

import black.android.app.BRActivity;
import black.android.app.BRActivityThread;
import com.silospace.engine.CloneSpaceCore;
import com.silospace.engine.app.BActivityThread;
import com.silospace.engine.fake.hook.HookManager;
import com.silospace.engine.fake.hook.IInjectHook;
import com.silospace.engine.fake.service.HCallbackProxy;
import com.silospace.engine.fake.service.IActivityClientProxy;
import com.silospace.engine.utils.HackAppUtils;
import com.silospace.engine.utils.compat.ActivityCompat;
import com.silospace.engine.utils.compat.ActivityManagerCompat;
import com.silospace.engine.utils.compat.ContextCompat;

public final class AppInstrumentation extends BaseInstrumentationDelegate implements IInjectHook {

    private static final String TAG = AppInstrumentation.class.getSimpleName();

    private static AppInstrumentation sAppInstrumentation;

    public static AppInstrumentation get() {
        if (sAppInstrumentation == null) {
            synchronized (AppInstrumentation.class) {
                if (sAppInstrumentation == null) {
                    sAppInstrumentation = new AppInstrumentation();
                }
            }
        }
        return sAppInstrumentation;
    }

    public AppInstrumentation() {
    }

    @Override
    public void injectHook() {
        try {
            Instrumentation mInstrumentation = getCurrInstrumentation();
            if (mInstrumentation == this || checkInstrumentation(mInstrumentation))
                return;
            mBaseInstrumentation = (Instrumentation) mInstrumentation;
            BRActivityThread.get(CloneSpaceCore.mainThread())._set_mInstrumentation(this);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private Instrumentation getCurrInstrumentation() {
        Object currentActivityThread = CloneSpaceCore.mainThread();
        return BRActivityThread.get(currentActivityThread).mInstrumentation();
    }

    @Override
    public boolean isBadEnv() {
        return !checkInstrumentation(getCurrInstrumentation());
    }

    private boolean checkInstrumentation(Instrumentation instrumentation) {
        if (instrumentation == null) {
            // mInstrumentation not set yet; getClass() would NPE.
            return false;
        }
        if (instrumentation instanceof AppInstrumentation) {
            return true;
        }
        Class<?> clazz = instrumentation.getClass();
        if (Instrumentation.class.equals(clazz)) {
            return false;
        }
        do {
            assert clazz != null;
            Field[] fields = clazz.getDeclaredFields();
            for (Field field : fields) {
                if (Instrumentation.class.isAssignableFrom(field.getType())) {
                    field.setAccessible(true);
                    try {
                        Object obj = field.get(instrumentation);
                        if ((obj instanceof AppInstrumentation)) {
                            return true;
                        }
                    } catch (Exception e) {
                        return false;
                    }
                }
            }
            clazz = clazz.getSuperclass();
        } while (!Instrumentation.class.equals(clazz));
        return false;
    }

    private void checkHCallback() {
        HookManager.get().checkEnv(HCallbackProxy.class);
    }

    private void checkActivity(Activity activity) {
        Log.d(TAG, "callActivityOnCreate: " + activity.getClass().getName());
        HackAppUtils.enableQQLogOutput(activity.getPackageName(), activity.getClassLoader());
        checkHCallback();
        HookManager.get().checkEnv(IActivityClientProxy.class);
        ActivityInfo info = BRActivity.get(activity).mActivityInfo();
        ContextCompat.fix(activity);
        ActivityCompat.fix(activity);
        if (info.theme != 0) {
            activity.getTheme().applyStyle(info.theme, true);
        }
        ActivityManagerCompat.setActivityOrientation(activity, info.screenOrientation);
    }

    @Override
    public Application newApplication(ClassLoader cl, String className, Context context) throws InstantiationException, IllegalAccessException, ClassNotFoundException {
        ContextCompat.fix(context);

        return super.newApplication(cl, className, context);
    }

    @Override
    public void callActivityOnCreate(Activity activity, Bundle icicle, PersistableBundle persistentState) {
        com.silospace.engine.core.log.CloneLog.breadcrumb(
                "activity onCreate start: " + activity.getClass().getName());
        checkActivity(activity);
        super.callActivityOnCreate(activity, icicle, persistentState);
        com.silospace.engine.core.log.CloneLog.breadcrumb(
                "activity onCreate done: " + activity.getClass().getName());
    }

    private static volatile boolean sFirstActivityCreated;

    @Override
    public void callActivityOnCreate(Activity activity, Bundle icicle) {
        // Every activity, not just the first in the process: a reused
        // guest process previously produced no onCreate marker at all,
        // making a silent exit after launch indistinguishable.
        com.silospace.engine.core.log.CloneLog.breadcrumb(
                "activity onCreate start: " + activity.getClass().getName());
        checkActivity(activity);
        super.callActivityOnCreate(activity, icicle);
        sFirstActivityCreated = true;
        com.silospace.engine.core.log.CloneLog.breadcrumb(
                "activity onCreate done: " + activity.getClass().getName());
    }

    private static volatile boolean sGmsStateLogged;

    private static void logGmsStateOnce() {
        if (sGmsStateLogged) return;
        sGmsStateLogged = true;
        try {
            for (String pkg : new String[]{"com.google.android.gms", "com.android.vending",
                    "com.google.android.gsf"}) {
                android.content.pm.PackageInfo pi = CloneSpaceCore.getBPackageManager()
                        .getPackageInfo(pkg,
                                android.content.pm.PackageManager.GET_SIGNATURES
                                        | android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES,
                                CloneSpaceCore.getUserId());
                if (pi == null) {
                    com.silospace.engine.core.log.CloneLog.breadcrumb(
                            "gms-state " + pkg + " NOT INSTALLED in space");
                } else {
                    com.silospace.engine.core.log.CloneLog.breadcrumb(
                            "gms-state " + pkg + " version=" + pi.versionName
                                    + " code=" + pi.versionCode
                                    + " longCode=" + pi.getLongVersionCode()
                                    + " enabled=" + (pi.applicationInfo != null && pi.applicationInfo.enabled)
                                    + " sigs=" + (pi.signatures == null ? 0 : pi.signatures.length)
                                    + " signingInfo=" + (pi.signingInfo != null));
                }
            }
        } catch (Throwable t) {
            com.silospace.engine.core.log.CloneLog.breadcrumb("gms-state failed", t);
        }
    }

    @Override
    public void callActivityOnResume(Activity activity) {
        logGmsStateOnce();
        com.silospace.engine.core.log.CloneLog.breadcrumb(
                "activity onResume: " + activity.getClass().getName()
                        + " taskId=" + activity.getTaskId());
        super.callActivityOnResume(activity);
        // Desktop-name rename while the clone was backgrounded: refresh
        // the recents card label when switching back to it.
        ActivityCompat.refreshTaskDescription(activity);
    }

    @Override
    public void callActivityOnPause(Activity activity) {
        com.silospace.engine.core.log.CloneLog.breadcrumb(
                "activity onPause: " + activity.getClass().getName()
                        + " finishing=" + activity.isFinishing());
        super.callActivityOnPause(activity);
    }

    @Override
    public void callActivityOnStop(Activity activity) {
        com.silospace.engine.core.log.CloneLog.breadcrumb(
                "activity onStop: " + activity.getClass().getName()
                        + " finishing=" + activity.isFinishing());
        super.callActivityOnStop(activity);
    }

    @Override
    public void callActivityOnDestroy(Activity activity) {
        com.silospace.engine.core.log.CloneLog.breadcrumb(
                "activity onDestroy: " + activity.getClass().getName());
        super.callActivityOnDestroy(activity);
    }

    @Override
    public void callApplicationOnCreate(Application app) {
        checkHCallback();
        super.callApplicationOnCreate(app);
    }

    public Activity newActivity(ClassLoader cl, String className, Intent intent) throws InstantiationException, IllegalAccessException, ClassNotFoundException {
        try {
            return super.newActivity(cl, className, intent);
        } catch (ClassNotFoundException e) {
            com.silospace.engine.core.log.CloneLog.breadcrumb(
                    "newActivity ClassNotFound: " + className, e);
            return mBaseInstrumentation.newActivity(cl, className, intent);
        } catch (Throwable e) {
            com.silospace.engine.core.log.CloneLog.breadcrumb(
                    "newActivity FAILED: " + className, e);
            throw e;
        }
    }
}
