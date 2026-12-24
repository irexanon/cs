package com.aiyakuaile.clonespace.engine.fake.service;

import android.app.job.JobInfo;
import android.content.ComponentName;
import android.content.Context;
import android.os.IBinder;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

import black.android.app.job.BRIJobSchedulerStub;
import black.android.app.job.BRJobInfo;
import black.android.os.BRServiceManager;
import com.aiyakuaile.clonespace.engine.CloneSpaceCore;
import com.aiyakuaile.clonespace.engine.app.BActivityThread;
import com.aiyakuaile.clonespace.engine.entity.AppConfig;
import com.aiyakuaile.clonespace.engine.fake.hook.BinderInvocationStub;
import com.aiyakuaile.clonespace.engine.fake.hook.MethodHook;
import com.aiyakuaile.clonespace.engine.fake.hook.ProxyMethod;
import com.aiyakuaile.clonespace.engine.fake.hook.ProxyMethods;
import com.aiyakuaile.clonespace.engine.proxy.ProxyManifest;
import com.aiyakuaile.clonespace.engine.utils.Slog;


public class IJobServiceProxy extends BinderInvocationStub {
    public static final String TAG = "JobServiceStub";

    public IJobServiceProxy() {
        super(BRServiceManager.get().getService(Context.JOB_SCHEDULER_SERVICE));
    }

    @Override
    protected Object getWho() {
        IBinder jobScheduler = BRServiceManager.get().getService(Context.JOB_SCHEDULER_SERVICE);
        return BRIJobSchedulerStub.get().asInterface(jobScheduler);
    }

    @Override
    protected void inject(Object baseInvocation, Object proxyInvocation) {
        replaceSystemService(Context.JOB_SCHEDULER_SERVICE);
    }

    private static Object handleScheduleOrEnqueue(Object who, Method method, Object[] args) {
        if (args == null || args.length == 0) {
            return 0;
        }
        try {
            if (args[0] instanceof JobInfo) {
                JobInfo jobInfo = (JobInfo) args[0];
                try {
                    JobInfo proxyJobInfo = CloneSpaceCore.getBJobManager().schedule(jobInfo);
                    if (proxyJobInfo != null) {
                        ensureHostService(proxyJobInfo);
                        args[0] = proxyJobInfo;
                    }
                } catch (Throwable e) {
                    Slog.w(TAG, method.getName() + ": BJobManager failed, falling back to host rewrite", e);
                }
            }
            if (!rewriteJobArgs(args)) {
                Slog.w(TAG, method.getName() + ": no JobInfo in args, returning RESULT_FAILURE");
                return 0;
            }
            return method.invoke(who, args);
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause();
            Slog.w(TAG, method.getName() + " failed: " + (cause != null ? cause.getMessage() : e.getMessage()));
            return 0;
        } catch (Throwable e) {
            Slog.w(TAG, method.getName() + " error: " + e.getMessage());
            return 0;
        }
    }

    @ProxyMethods({"schedule", "scheduleAsPackage", "enqueue", "enqueueAsPackage"})
    public static class ScheduleOrEnqueue extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return handleScheduleOrEnqueue(who, method, args);
        }
    }

    @ProxyMethod("cancel")
    public static class Cancel extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            if (args == null) {
                return null;
            }
            AppConfig config = BActivityThread.getAppConfig();
            String processName = config != null ? config.processName : null;
            try {
                for (int i = 0; i < args.length; i++) {
                    if (args[i] instanceof String) {
                        args[i] = CloneSpaceCore.getHostPkg();
                    } else if (args[i] instanceof Integer && processName != null) {
                        args[i] = CloneSpaceCore.getBJobManager().cancel(processName, (Integer) args[i]);
                    }
                }
                return method.invoke(who, args);
            } catch (Throwable e) {
                Slog.w(TAG, "cancel error: " + e.getMessage());
                return null;
            }
        }
    }

    @ProxyMethod("cancelAll")
    public static class CancelAll extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            try {
                AppConfig config = BActivityThread.getAppConfig();
                if (config != null && config.processName != null) {
                    CloneSpaceCore.getBJobManager().cancelAll(config.processName);
                }
                if (args != null) {
                    for (int i = 0; i < args.length; i++) {
                        if (args[i] instanceof String) {
                            args[i] = CloneSpaceCore.getHostPkg();
                        }
                    }
                }
                return method.invoke(who, args);
            } catch (Throwable e) {
                Slog.w(TAG, "cancelAll error: " + e.getMessage());
                return null;
            }
        }
    }

    @ProxyMethods({"getPendingJob", "getAllPendingJobs"})
    public static class GetPendingJobs extends MethodHook {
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
            } catch (InvocationTargetException e) {
                Throwable cause = e.getCause();
                if (cause instanceof SecurityException || cause instanceof IllegalArgumentException) {
                    return null;
                }
                throw e;
            }
        }
    }

    static boolean rewriteJobArgs(Object[] args) {
        boolean found = false;
        if (args == null) {
            return false;
        }
        String guestPkg = null;
        try {
            guestPkg = CloneSpaceCore.getAppPackageName();
        } catch (Throwable ignored) {
        }
        String hostPkg = CloneSpaceCore.getHostPkg();
        for (int i = 0; i < args.length; i++) {
            if (args[i] instanceof JobInfo) {
                ensureHostService((JobInfo) args[i]);
                found = true;
            } else if (guestPkg != null && guestPkg.equals(args[i])) {
                args[i] = hostPkg;
            }
        }
        return found;
    }

    static void ensureHostService(JobInfo jobInfo) {
        if (jobInfo == null) {
            return;
        }
        try {
            ComponentName service = jobInfo.getService();
            String hostPkg = CloneSpaceCore.getHostPkg();
            if (service != null && !hostPkg.equals(service.getPackageName())) {
                int appPid = BActivityThread.getAppPid();
                if (appPid < 0) {
                    appPid = 0;
                }
                BRJobInfo.get(jobInfo)._set_service(new ComponentName(
                        hostPkg,
                        ProxyManifest.getProxyJobService(appPid)));
            }
        } catch (Throwable t) {
            Slog.w(TAG, "ensureHostService failed", t);
        }
    }

    @Override
    public boolean isBadEnv() {
        return false;
    }
}
