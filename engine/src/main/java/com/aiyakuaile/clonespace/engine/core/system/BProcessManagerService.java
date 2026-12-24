package com.aiyakuaile.clonespace.engine.core.system;

import android.app.ActivityManager;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.os.Binder;
import android.os.Bundle;
import android.os.IBinder;
import android.os.Process;
import android.os.RemoteException;
import android.util.Log;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.aiyakuaile.clonespace.engine.CloneSpaceCore;
import com.aiyakuaile.clonespace.engine.core.log.CloneLog;
import com.aiyakuaile.clonespace.engine.core.IBActivityThread;
import com.aiyakuaile.clonespace.engine.core.env.BEnvironment;
import com.aiyakuaile.clonespace.engine.core.system.notification.BNotificationManagerService;
import com.aiyakuaile.clonespace.engine.core.system.pm.BPackageManagerService;
import com.aiyakuaile.clonespace.engine.core.system.user.BUserHandle;
import com.aiyakuaile.clonespace.engine.entity.AppConfig;
import com.aiyakuaile.clonespace.engine.proxy.ProxyManifest;
import com.aiyakuaile.clonespace.engine.utils.FileUtils;
import com.aiyakuaile.clonespace.engine.utils.Slog;
import com.aiyakuaile.clonespace.engine.utils.compat.ApplicationThreadCompat;
import com.aiyakuaile.clonespace.engine.utils.compat.BundleCompat;
import com.aiyakuaile.clonespace.engine.utils.provider.ProviderCall;


public class BProcessManagerService implements ISystemService {
    public static final String TAG = "BProcessManager";

    public static BProcessManagerService sBProcessManagerService = new BProcessManagerService();
    private final Map<Integer, Map<String, ProcessRecord>> mProcessMap = new HashMap<>();
    private final List<ProcessRecord> mPidsSelfLocked = new ArrayList<>();
    private final Object mProcessLock = new Object();
    private final Map<String, Integer> mLastReuseLoggedPid = new java.util.concurrent.ConcurrentHashMap<>();

    public static BProcessManagerService get() {
        return sBProcessManagerService;
    }

    public ProcessRecord startProcessLocked(String packageName, String processName, int userId, int bpid, int callingPid) {
        ApplicationInfo info = BPackageManagerService.get().getApplicationInfo(packageName, 0, userId);
        if (info == null)
            return null;
        ProcessRecord app;
        int buid = BUserHandle.getUid(userId, BPackageManagerService.get().getAppId(packageName));
        synchronized (mProcessLock) {
            Map<String, ProcessRecord> bProcess = mProcessMap.get(buid);

            if (bProcess == null) {
                bProcess = new HashMap<>();
            }
            if (bpid == -1) {
                app = bProcess.get(processName);
                if (app != null) {
                    if (app.initLock != null) {
                        app.initLock.block();
                    }
                    if (app.bActivityThread != null
                            && app.bActivityThread.asBinder().isBinderAlive()) {
                        app.touch();
                        String reuseKey = userId + "/" + processName;
                        if (!Integer.valueOf(app.pid).equals(mLastReuseLoggedPid.get(reuseKey))) {
                            mLastReuseLoggedPid.put(reuseKey, app.pid);
                            CloneLog.serverBreadcrumb(userId, packageName,
                                    "reuse live guest process " + processName + " pid=" + app.pid);
                        }
                        return app;
                    }
                    // Stale record: guest died but death recipient has not
                    // cleaned up yet. Reusing it sent the launch into a
                    // dead process and the clone silently never appeared.
                    CloneLog.serverBreadcrumb(userId, packageName,
                            "stale guest process record " + processName
                                    + " pid=" + app.pid + ", respawning");
                    bProcess.remove(processName);
                    mPidsSelfLocked.remove(app);
                    app = null;
                }
                bpid = getUsingBPidL();
                if (bpid == -1) {
                    bpid = reclaimLeastRecentlyUsedSlotL();
                }
                Slog.d(TAG, "init bUid = " + buid + ", bPid = " + bpid);
            }
            if (bpid == -1) {
                throw new RuntimeException("No processes available");
            }
            app = new ProcessRecord(info, processName);
            app.uid = Process.myUid();
            app.bpid = bpid;
            app.buid = buid; // full uid key; appId-only broke onProcessDie map cleanup for userId>0
            app.callingBUid = getBUidByPidOrPackageName(callingPid, packageName);
            app.userId = userId;
            app.touch();

            bProcess.put(processName, app);
            mPidsSelfLocked.add(app);

            synchronized (mProcessMap) {
                mProcessMap.put(buid, bProcess);
            }
            CloneLog.serverBreadcrumb(userId, packageName,
                    "spawn guest process " + processName + " bpid=" + bpid);
            if (!initAppProcessL(app)) {
                CloneLog.serverBreadcrumb(userId, packageName,
                        "guest process init FAILED " + processName);
                
                bProcess.remove(processName);
                mPidsSelfLocked.remove(app);
                app = null;
            } else {
                app.pid = getPid(CloneSpaceCore.getContext(), ProxyManifest.getProcessName(app.bpid));
            }
        }
        return app;
    }

    private int getUsingBPidL() {
        ActivityManager manager = (ActivityManager) CloneSpaceCore.getContext().getSystemService(Context.ACTIVITY_SERVICE);
        List<ActivityManager.RunningAppProcessInfo> runningAppProcesses =
                manager != null ? manager.getRunningAppProcesses() : null;
        Set<Integer> usingPs = new HashSet<>();
        if (runningAppProcesses != null) {
            for (ActivityManager.RunningAppProcessInfo runningAppProcess : runningAppProcesses) {
                int i = parseBPid(runningAppProcess.processName);
                if (i >= 0) {
                    usingPs.add(i);
                }
            }
        }
        for (int i = 0; i < ProxyManifest.FREE_COUNT; i++) {
            if (usingPs.contains(i)) {
                continue;
            }
            return i;
        }
        return -1;
    }

    /**
     * Reclaims a stub slot when all FREE_COUNT slots are busy:
     * 1. Prunes any dead ProcessRecord whose binder is no longer alive.
     * 2. Otherwise evicts the least-recently-used ProcessRecord slot.
     */
    private int reclaimLeastRecentlyUsedSlotL() {
        List<ProcessRecord> dead = new ArrayList<>();
        ProcessRecord lru = null;
        synchronized (mPidsSelfLocked) {
            for (ProcessRecord record : mPidsSelfLocked) {
                if (record.bActivityThread == null || !record.bActivityThread.asBinder().isBinderAlive()) {
                    dead.add(record);
                } else if (lru == null || record.lastUsedTime < lru.lastUsedTime) {
                    lru = record;
                }
            }
        }
        if (!dead.isEmpty()) {
            int reclaimedSlot = dead.get(0).bpid;
            for (ProcessRecord d : dead) {
                onProcessDie(d);
            }
            Slog.w(TAG, "Pruned " + dead.size() + " dead process records, reusing slot " + reclaimedSlot);
            return reclaimedSlot;
        }
        if (lru != null) {
            int reclaimedSlot = lru.bpid;
            Slog.w(TAG, "All process slots busy; evicting LRU process " + lru.processName + " (slot " + reclaimedSlot + ")");
            onProcessDie(lru);
            return reclaimedSlot;
        }
        return -1;
    }

    public void restartAppProcess(String packageName, String processName, int userId) {
        synchronized (mProcessLock) {
            int callingUid = Binder.getCallingUid();
            int callingPid = Binder.getCallingPid();
            ProcessRecord app = findProcessByPid(callingPid);;
            if (app == null) {
                String stubProcessName = getProcessName(CloneSpaceCore.getContext(), callingPid);
                int bpid = parseBPid(stubProcessName);
                startProcessLocked(packageName, processName, userId, bpid, callingPid);
            }
        }
    }

    private int parseBPid(String stubProcessName) {
        String prefix;
        if (stubProcessName == null) {
            return -1;
        } else {
            prefix = CloneSpaceCore.getHostPkg() + ":p";
        }
        if (stubProcessName.startsWith(prefix)) {
            try {
                return Integer.parseInt(stubProcessName.substring(prefix.length()));
            } catch (NumberFormatException e) {
                
            }
        }
        return -1;
    }

    private boolean initAppProcessL(ProcessRecord record) {
        Log.d(TAG, "initProcess: " + record.processName);
        AppConfig appConfig = record.getClientConfig();
        Bundle bundle = new Bundle();
        bundle.putParcelable(AppConfig.KEY, appConfig);
        Bundle init = ProviderCall.callSafely(record.getProviderAuthority(), "_Black_|_init_process_", null, bundle);
        IBinder appThread = BundleCompat.getBinder(init, "_Black_|_client_");
        if (appThread == null || !appThread.isBinderAlive()) {
            return false;
        }
        attachClientL(record, appThread);

        createProc(record);
        return true;
    }

    private void attachClientL(final ProcessRecord app, final IBinder appThread) {
        IBActivityThread activityThread = IBActivityThread.Stub.asInterface(appThread);
        if (activityThread == null) {
            app.kill();
            return;
        }
        try {
            appThread.linkToDeath(new IBinder.DeathRecipient() {
                @Override
                public void binderDied() {
                    Log.d(TAG, "App Died: " + app.processName);
                    CloneLog.serverBreadcrumb(app.userId, app.getPackageName(),
                            "guest process died " + app.processName + " pid=" + app.pid
                                    + " exitReason=" + queryExitReason(app.pid));
                    // The exit record is often not written yet at binderDied
                    // time (iQIYI self-kill showed none-recorded every round).
                    // Re-query shortly after so the log distinguishes
                    // self-kill / signal / crash.
                    final int deadPid = app.pid;
                    Thread exitProbe = new Thread(() -> {
                        try {
                            Thread.sleep(1500);
                            String reason = queryExitReason(deadPid);
                            if (!"none-recorded".equals(reason)) {
                                CloneLog.serverBreadcrumb(app.userId, app.getPackageName(),
                                        "guest exit reason (delayed) pid=" + deadPid + " " + reason);
                            }
                        } catch (Throwable ignored) {
                        }
                    }, "clonespace-exit-probe");
                    exitProbe.setDaemon(true);
                    exitProbe.start();
                    appThread.unlinkToDeath(this, 0);
                    onProcessDie(app);
                }
            }, 0);
        } catch (RemoteException e) {
            e.printStackTrace();
        }
        app.bActivityThread = activityThread;
        try {
            app.appThread = ApplicationThreadCompat.asInterface(activityThread.getActivityThread());
        } catch (RemoteException e) {
            e.printStackTrace();
        }
        app.initLock.open();
    }


    private String queryExitReason(int pid) {
        try {
            android.app.ActivityManager am = (android.app.ActivityManager)
                    CloneSpaceCore.getContext().getSystemService(android.content.Context.ACTIVITY_SERVICE);
            if (am == null) return "unknown";
            java.util.List<android.app.ApplicationExitInfo> reasons =
                    am.getHistoricalProcessExitReasons(CloneSpaceCore.getHostPkg(), pid, 1);
            if (reasons == null || reasons.isEmpty()) return "none-recorded";
            android.app.ApplicationExitInfo info = reasons.get(0);
            return "reason=" + info.getReason() + " status=" + info.getStatus()
                    + " desc=" + info.getDescription();
        } catch (Throwable e) {
            return "query-failed:" + e.getClass().getSimpleName();
        }
    }

    public void onProcessDie(ProcessRecord record) {
        synchronized (mProcessLock) {
            record.kill();
            Map<String, ProcessRecord> process = mProcessMap.get(record.buid);
            if (process != null) {
                process.remove(record.processName);
                if (process.isEmpty()) {
                    mProcessMap.remove(record.buid);
                }
            }
            mPidsSelfLocked.remove(record);

            removeProc(record);
            BNotificationManagerService.get().deletePackageNotification(record.getPackageName(), record.userId);
        }
    }

    public ProcessRecord findProcessRecord(String packageName, String processName, int userId) {
        synchronized (mProcessMap) {
            int appId = BPackageManagerService.get().getAppId(packageName);
            int buid = BUserHandle.getUid(userId, appId);
            Map<String, ProcessRecord> processRecordMap = mProcessMap.get(buid);
            if (processRecordMap == null)
                return null;
            return processRecordMap.get(processName);
        }
    }

    public void killAllByPackageName(String packageName) {
        synchronized (mProcessLock) {
            List<ProcessRecord> toKill = new ArrayList<>();
            synchronized (mPidsSelfLocked) {
                int appId = BPackageManagerService.get().getAppId(packageName);
                for (ProcessRecord processRecord : mPidsSelfLocked) {
                    int appId1 = BUserHandle.getAppId(processRecord.buid);
                    if (appId == appId1) {
                        toKill.add(processRecord);
                    }
                }
                for (ProcessRecord processRecord : toKill) {
                    mProcessMap.remove(processRecord.buid);
                    mPidsSelfLocked.remove(processRecord);
                }
            }
            for (ProcessRecord processRecord : toKill) {
                processRecord.kill();
                removeProc(processRecord);
                BNotificationManagerService.get().deletePackageNotification(processRecord.getPackageName(), processRecord.userId);
            }
        }
    }

    public void killPackageAsUser(String packageName, int userId) {
        synchronized (mProcessLock) {
            int buid = BUserHandle.getUid(userId, BPackageManagerService.get().getAppId(packageName));
            Map<String, ProcessRecord> process = mProcessMap.remove(buid);
            if (process == null)
                return;
            List<ProcessRecord> toKill = new ArrayList<>(process.values());
            synchronized (mPidsSelfLocked) {
                for (ProcessRecord value : toKill) {
                    mPidsSelfLocked.remove(value);
                }
            }
            for (ProcessRecord value : toKill) {
                value.kill();
                removeProc(value);
                BNotificationManagerService.get().deletePackageNotification(value.getPackageName(), value.userId);
            }
        }
    }

    /** Kills all running clone processes belonging to a specific space and returns how many were stopped. */
    public int killAllByUserId(int userId) {
        int killed = 0;
        synchronized (mProcessLock) {
            List<ProcessRecord> toKill = new ArrayList<>();
            synchronized (mPidsSelfLocked) {
                for (ProcessRecord record : mPidsSelfLocked) {
                    if (record.userId == userId) {
                        toKill.add(record);
                    }
                }
            }
            for (ProcessRecord record : toKill) {
                record.kill();
                Map<String, ProcessRecord> map = mProcessMap.get(record.buid);
                if (map != null) {
                    map.remove(record.processName);
                    if (map.isEmpty()) {
                        mProcessMap.remove(record.buid);
                    }
                }
                synchronized (mPidsSelfLocked) {
                    mPidsSelfLocked.remove(record);
                }
                removeProc(record);
                BNotificationManagerService.get().deletePackageNotification(record.getPackageName(), record.userId);
                killed++;
            }
        }
        return killed;
    }

    /** Kills all running clone processes across all spaces and returns how many were stopped. */
    public int killAllRunning() {
        int killed = 0;
        synchronized (mProcessLock) {
            List<ProcessRecord> toKill;
            synchronized (mPidsSelfLocked) {
                toKill = new ArrayList<>(mPidsSelfLocked);
                mPidsSelfLocked.clear();
            }
            mProcessMap.clear();
            for (ProcessRecord record : toKill) {
                record.kill();
                removeProc(record);
                BNotificationManagerService.get().deletePackageNotification(record.getPackageName(), record.userId);
                killed++;
            }
        }
        return killed;
    }

    /** Counts live guest processes for a specific userId, or all spaces if userId < 0. */
    public int getRunningProcessCount(int userId) {
        int count = 0;
        synchronized (mPidsSelfLocked) {
            for (ProcessRecord record : mPidsSelfLocked) {
                if (userId >= 0 && record.userId != userId) {
                    continue;
                }
                if (record.bActivityThread != null && record.bActivityThread.asBinder().isBinderAlive()) {
                    count++;
                }
            }
        }
        return count;
    }

    public List<ProcessRecord> getPackageProcessAsUser(String packageName, int userId) {
        synchronized (mProcessMap) {
            int buid = BUserHandle.getUid(userId, BPackageManagerService.get().getAppId(packageName));
            Map<String, ProcessRecord> process = mProcessMap.get(buid);
            if (process == null)
                return new ArrayList<>();
            return new ArrayList<>(process.values());
        }
    }

    public int getBUidByPidOrPackageName(int pid, String packageName) {
        ProcessRecord callingProcess = findProcessByPid(pid);
        if (callingProcess == null) {
            return BPackageManagerService.get().getAppId(packageName);
        }
        return BUserHandle.getAppId(callingProcess.buid);
    }

    public int getUserIdByCallingPid(int callingPid) {
        ProcessRecord callingProcess = findProcessByPid(callingPid);
        if (callingProcess == null) {
            return 0;
        }
        return callingProcess.userId;
    }

    public ProcessRecord findProcessByPid(int pid) {
        synchronized (mPidsSelfLocked) {
            for (ProcessRecord processRecord : mPidsSelfLocked) {
                if (processRecord.pid == pid)
                    return processRecord;
            }
            return null;
        }
    }

    public void refreshProcessPids() {
        try {
            ActivityManager manager = (ActivityManager) CloneSpaceCore.getContext()
                    .getSystemService(Context.ACTIVITY_SERVICE);
            if (manager == null) return;
            List<ActivityManager.RunningAppProcessInfo> running = manager.getRunningAppProcesses();
            if (running == null) return;
            synchronized (mPidsSelfLocked) {
                for (ProcessRecord record : mPidsSelfLocked) {
                    String stubName = ProxyManifest.getProcessName(record.bpid);
                    for (ActivityManager.RunningAppProcessInfo info : running) {
                        if (stubName.equals(info.processName)) {
                            record.pid = info.pid;
                            break;
                        }
                    }
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static String getProcessName(Context context, int pid) {
        String processName = null;
        ActivityManager am = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
        for (ActivityManager.RunningAppProcessInfo info : am.getRunningAppProcesses()) {
            if (info.pid == pid) {
                processName = info.processName;
                break;
            }
        }
        if (processName == null) {
            throw new RuntimeException("processName = null");
        }
        return processName;
    }

    public static int getPid(Context context, String processName) {
        try {
            ActivityManager manager = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
            List<ActivityManager.RunningAppProcessInfo> runningAppProcesses = manager.getRunningAppProcesses();
            for (ActivityManager.RunningAppProcessInfo runningAppProcess : runningAppProcesses) {
                if (runningAppProcess.processName.equals(processName)) {
                    return runningAppProcess.pid;
                }
            }
        } catch (Throwable e) {
            e.printStackTrace();
        }
        return -1;
    }

    private static void createProc(ProcessRecord record) {
        File cmdline = new File(BEnvironment.getProcDir(record.bpid), "cmdline");
        try {
            FileUtils.writeToFile(record.processName.getBytes(), cmdline);
        } catch (IOException ignored) {
        }
    }

    private static void removeProc(ProcessRecord record) {
        FileUtils.deleteDir(BEnvironment.getProcDir(record.bpid));
    }

    @Override
    public void systemReady() {
        FileUtils.deleteDir(BEnvironment.getProcDir());
    }
}
