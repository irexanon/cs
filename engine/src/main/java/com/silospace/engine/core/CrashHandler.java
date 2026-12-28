package com.silospace.engine.core;

import com.silospace.engine.CloneSpaceCore;
import com.silospace.engine.app.BActivityThread;
import com.silospace.engine.core.log.CloneLog;
import com.silospace.engine.entity.AppConfig;

/**
 * Guest-process uncaught-exception handler: records the crash into the
 * clone's crash log (viewable from the clone's ··· menu), then chains to
 * the previous handler so crash behavior is unchanged.
 */
public class CrashHandler implements Thread.UncaughtExceptionHandler {
    private static volatile CrashHandler sInstance;

    private final Thread.UncaughtExceptionHandler mDefaultHandler;
    private volatile int mUserId;
    private volatile String mPackageName;
    private volatile String mProcessName;

    /**
     * Idempotent; call as early as possible in the guest process (hook
     * setup, stub activity) and again from initProcess/handleBindApplication
     * to refresh the clone identity once appConfig is known. An early
     * install with unknown identity must not block later identification,
     * otherwise early crashes would be silently unlogged.
     */
    public static void create() {
        CrashHandler instance = sInstance;
        if (instance == null) {
            synchronized (CrashHandler.class) {
                if (sInstance == null) {
                    sInstance = new CrashHandler();
                }
                instance = sInstance;
            }
        }
        instance.refreshIdentity();
    }

    private void refreshIdentity() {
        try {
            AppConfig config = BActivityThread.getAppConfig();
            if (config != null) {
                mUserId = config.userId;
                mPackageName = config.packageName;
                mProcessName = config.processName;
            } else if (mPackageName == null) {
                mUserId = BActivityThread.getUserId();
                mPackageName = BActivityThread.getAppPackageName();
                mProcessName = BActivityThread.getAppProcessName();
            }
        } catch (Throwable ignored) {
        }
    }

    public CrashHandler() {
        refreshIdentity();
        mDefaultHandler = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(this);
    }

    @Override
    public void uncaughtException(Thread t, Throwable e) {
        refreshIdentity();
        try {
            if (mPackageName != null) {
                String appVersion = null;
                try {
                    android.content.pm.PackageInfo info = CloneSpaceCore.getBPackageManager()
                            .getPackageInfo(mPackageName, 0, mUserId);
                    if (info != null) {
                        appVersion = info.versionName + " (" + info.versionCode + ")";
                    }
                } catch (Throwable ignored) {
                }
                CloneLog.appendCrash(mUserId, mPackageName, mProcessName, appVersion, t, e);
            }
        } catch (Throwable ignored) {
        }
        if (CloneSpaceCore.get().getExceptionHandler() != null) {
            CloneSpaceCore.get().getExceptionHandler().uncaughtException(t, e);
        }
        if (mDefaultHandler != null) {
            mDefaultHandler.uncaughtException(t, e);
        } else {
            try {
                com.silospace.engine.utils.CrashMonitor.reportCrashToSystem(e);
            } catch (Throwable ignored) {
            }
            android.os.Process.killProcess(android.os.Process.myPid());
            System.exit(10);
        }
    }
}
