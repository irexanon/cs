package com.aiyakuaile.clonespace.engine.core.system.am;

import android.annotation.SuppressLint;
import android.app.ActivityManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.content.pm.ServiceInfo;
import android.os.Binder;
import android.os.IBinder;
import android.os.RemoteException;
import android.util.Log;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import com.aiyakuaile.clonespace.engine.CloneSpaceCore;
import com.aiyakuaile.clonespace.engine.core.IEmpty;
import com.aiyakuaile.clonespace.engine.core.system.BProcessManagerService;
import com.aiyakuaile.clonespace.engine.core.system.ProcessRecord;
import com.aiyakuaile.clonespace.engine.core.system.pm.BPackageManagerService;
import com.aiyakuaile.clonespace.engine.entity.UnbindRecord;
import com.aiyakuaile.clonespace.engine.entity.am.RunningServiceInfo;
import com.aiyakuaile.clonespace.engine.proxy.ProxyManifest;
import com.aiyakuaile.clonespace.engine.proxy.record.ProxyServiceRecord;


@SuppressLint("NewApi")
public class ActiveServices {
    public static final String TAG = "ActiveServices";

    private final Map<Intent.FilterComparison, RunningServiceRecord> mRunningServiceRecords = new HashMap<>();
    private final Map<IBinder, RunningServiceRecord> mRunningTokens = new HashMap<>();
    private final Map<IBinder, ConnectedServiceRecord> mConnectedServices = new HashMap<>();

    public ComponentName startService(Intent intent, String resolvedType, boolean requireForeground, int userId) {
        ResolveInfo resolveInfo = resolveService(intent, resolvedType, userId);
        if (resolveInfo == null || resolveInfo.serviceInfo == null)
            return null;

        ServiceInfo serviceInfo = resolveInfo.serviceInfo;
        ProcessRecord processRecord = BProcessManagerService.get().startProcessLocked(serviceInfo.packageName, serviceInfo.processName, userId, -1, Binder.getCallingPid());
        if (processRecord == null) {
            throw new RuntimeException("Unable to create " + serviceInfo.name);
        }
        final Intent stubServiceIntent;
        synchronized (mRunningServiceRecords) {
            RunningServiceRecord runningServiceRecord = getOrCreateRunningServiceRecord(intent);
            runningServiceRecord.mServiceInfo = serviceInfo;
            runningServiceRecord.getAndIncrementStartId();
            stubServiceIntent = createStubServiceIntent(intent, serviceInfo, processRecord, runningServiceRecord);
        }
        final boolean useForeground = requireForeground && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O;
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    if (useForeground) {
                        CloneSpaceCore.getContext().startForegroundService(stubServiceIntent);
                    } else {
                        CloneSpaceCore.getContext().startService(stubServiceIntent);
                    }
                } catch (Throwable e) {
                    Log.w(TAG, "Failed to start stub service (foreground=" + useForeground + ")", e);
                }
            }
        }).start();
        return new ComponentName(serviceInfo.packageName, serviceInfo.name);
    }

    public int stopService(Intent intent, String resolvedType, int userId) {
        if (intent == null) {
            return 0;
        }
        synchronized (mRunningServiceRecords) {
            RunningServiceRecord runningServiceRecord = findRunningServiceRecord(intent);
            if (runningServiceRecord == null) {
                return 0;
            }
            if (runningServiceRecord.mBindCount.get() > 0) {
                Log.d(TAG, "There are also connections");
                return 0;
            }
            runningServiceRecord.mStartId.set(0);
            ResolveInfo resolveInfo = resolveService(intent, resolvedType, userId);
            if (resolveInfo == null || resolveInfo.serviceInfo == null)
                return 0;
            ServiceInfo serviceInfo = resolveInfo.serviceInfo;
            ProcessRecord processRecord = BProcessManagerService.get().startProcessLocked(serviceInfo.packageName, serviceInfo.processName, userId, -1, Binder.getCallingPid());
            if (processRecord == null) {
                return 0;
            }
            try {
                processRecord.bActivityThread.stopService(intent);
            } catch (RemoteException ignored) {
            }
        }
        return 0;
    }

    public Intent bindService(Intent intent, final IBinder binder, String resolvedType, int userId) {
        ResolveInfo resolveInfo = resolveService(intent, resolvedType, userId);
        if (resolveInfo == null || resolveInfo.serviceInfo == null)
            return intent;
        ServiceInfo serviceInfo = resolveInfo.serviceInfo;
        ProcessRecord processRecord = BProcessManagerService.get().startProcessLocked(
                serviceInfo.packageName,
                serviceInfo.processName,
                userId,
                -1, Binder.getCallingPid());

        if (processRecord == null) {
            throw new RuntimeException("Unable to create " + serviceInfo.name);
        }

        RunningServiceRecord runningServiceRecord;
        synchronized (mRunningServiceRecords) {
            runningServiceRecord = getOrCreateRunningServiceRecord(intent);
            runningServiceRecord.mServiceInfo = serviceInfo;

            if (binder != null) {
                ConnectedServiceRecord connectedService = mConnectedServices.get(binder);
                boolean isBound = false;
                if (connectedService != null) {
                    isBound = true;
                } else {
                    connectedService = new ConnectedServiceRecord();
                    try {
                        binder.linkToDeath(new IBinder.DeathRecipient() {
                            @Override
                            public void binderDied() {
                                try {
                                    binder.unlinkToDeath(this, 0);
                                } catch (Throwable ignored) {
                                }
                                synchronized (mRunningServiceRecords) {
                                    ConnectedServiceRecord removed = mConnectedServices.remove(binder);
                                    if (removed != null && removed.mIntent != null) {
                                        RunningServiceRecord rec = findRunningServiceRecord(removed.mIntent);
                                        if (rec != null) {
                                            rec.mConnectedServiceRecord = null;
                                            if (rec.mBindCount.get() > 0) {
                                                rec.mBindCount.decrementAndGet();
                                            }
                                        }
                                    }
                                }
                            }
                        }, 0);
                    } catch (RemoteException e) {
                        e.printStackTrace();
                    }
                    connectedService.mIBinder = binder;
                    connectedService.mIntent = intent;
                    mConnectedServices.put(binder, connectedService);
                }

                if (!isBound) {
                    runningServiceRecord.incrementBindCountAndGet();
                }
                runningServiceRecord.mConnectedServiceRecord = connectedService;
            }
            return createStubServiceIntent(intent, serviceInfo, processRecord, runningServiceRecord);
        }
    }

    public void unbindService(IBinder binder, int userId) {
        if (binder == null) {
            return;
        }
        synchronized (mRunningServiceRecords) {
            ConnectedServiceRecord connectedService = mConnectedServices.remove(binder);
            if (connectedService == null || connectedService.mIntent == null) {
                return;
            }
            RunningServiceRecord runningServiceRecord = findRunningServiceRecord(connectedService.mIntent);
            if (runningServiceRecord != null) {
                runningServiceRecord.mConnectedServiceRecord = null;
                if (runningServiceRecord.mBindCount.get() > 0) {
                    runningServiceRecord.mBindCount.decrementAndGet();
                }
            }
        }
    }

    public void stopServiceToken(ComponentName className, IBinder token, int userId) {
        RunningServiceRecord runningServiceByToken;
        synchronized (mRunningServiceRecords) {
            runningServiceByToken = findRunningServiceByToken(token);
        }
        if (runningServiceByToken != null && runningServiceByToken.mIntent != null) {
            stopService(runningServiceByToken.mIntent, null, userId);
        }
    }

    public void onStartCommand(Intent proxyIntent, int userId) {
    }

    public void onServiceDestroy(Intent proxyIntent, int userId) {
        if (proxyIntent == null)
            return;
        ProxyServiceRecord proxyServiceRecord = ProxyServiceRecord.create(proxyIntent);
        Intent targetIntent = (proxyServiceRecord != null && proxyServiceRecord.mServiceIntent != null)
                ? proxyServiceRecord.mServiceIntent
                : proxyIntent;
        synchronized (mRunningServiceRecords) {
            RunningServiceRecord remove = mRunningServiceRecords.remove(new Intent.FilterComparison(targetIntent));
            if (remove != null) {
                mRunningTokens.remove(remove);
            }
        }
    }

    public UnbindRecord onServiceUnbind(Intent proxyIntent, int userId) throws RemoteException {
        if (proxyIntent == null)
            return null;
        ProxyServiceRecord proxyServiceRecord = ProxyServiceRecord.create(proxyIntent);
        if (proxyServiceRecord == null || proxyServiceRecord.mServiceIntent == null) {
            return null;
        }
        ComponentName component = proxyServiceRecord.mServiceIntent.getComponent();

        RunningServiceRecord runningServiceRecord;
        synchronized (mRunningServiceRecords) {
            runningServiceRecord = findRunningServiceRecord(proxyServiceRecord.mServiceIntent);
            if (runningServiceRecord == null)
                return null;
            UnbindRecord record = new UnbindRecord();
            record.setComponentName(component);
            record.setBindCount(runningServiceRecord.mBindCount.get());
            record.setStartId(runningServiceRecord.mStartId.get());
            return record;
        }
    }

    private Intent createStubServiceIntent(Intent targetIntent, ServiceInfo serviceInfo, ProcessRecord processRecord, RunningServiceRecord runningServiceRecord) {
        Intent stub = new Intent();
        ComponentName stubComp = new ComponentName(CloneSpaceCore.getHostPkg(), ProxyManifest.getProxyService(processRecord.bpid));
        stub.setComponent(stubComp);
        stub.setAction(UUID.randomUUID().toString());
        ProxyServiceRecord.saveStub(stub, targetIntent, serviceInfo, runningServiceRecord, processRecord.userId, runningServiceRecord.mStartId.get());
        return stub;
    }

    private RunningServiceRecord getOrCreateRunningServiceRecord(Intent intent) {
        RunningServiceRecord runningServiceRecord = findRunningServiceRecord(intent);
        if (runningServiceRecord == null) {
            runningServiceRecord = new RunningServiceRecord();
            runningServiceRecord.mIntent = intent;
            mRunningServiceRecords.put(new Intent.FilterComparison(intent), runningServiceRecord);
            mRunningTokens.put(runningServiceRecord, runningServiceRecord);
        }
        return runningServiceRecord;
    }

    private RunningServiceRecord findRunningServiceRecord(Intent intent) {
        return mRunningServiceRecords.get(new Intent.FilterComparison(intent));
    }

    private RunningServiceRecord findRunningServiceByToken(IBinder token) {
        return mRunningTokens.get(token);
    }

    public RunningServiceInfo getRunningServiceInfo(String callerPackage, int userId) {
        ActivityManager manager = (ActivityManager)
                CloneSpaceCore.getContext().getSystemService(Context.ACTIVITY_SERVICE);
        List<ActivityManager.RunningServiceInfo> runningServices = manager.getRunningServices(Integer.MAX_VALUE);
        Map<Integer, ActivityManager.RunningServiceInfo> serviceInfoMap = new HashMap<>();
        if (runningServices != null) {
            for (ActivityManager.RunningServiceInfo runningService : runningServices) {
                serviceInfoMap.put(runningService.pid, runningService);
            }
        }

        RunningServiceInfo info = new RunningServiceInfo();
        synchronized (mRunningServiceRecords) {
            for (RunningServiceRecord value : mRunningServiceRecords.values()) {
                ServiceInfo serviceInfo = value.mServiceInfo;
                if (serviceInfo == null)
                    continue;
                ProcessRecord processRecord = BProcessManagerService.get().findProcessRecord(callerPackage, serviceInfo.processName, userId);
                if (processRecord == null)
                    continue;
                ActivityManager.RunningServiceInfo runningServiceInfo = serviceInfoMap.get(processRecord.pid);
                if (runningServiceInfo != null) {
                    runningServiceInfo.process = processRecord.processName;
                    runningServiceInfo.service = new ComponentName(serviceInfo.packageName, serviceInfo.name);
                    info.mRunningServiceInfoList.add(runningServiceInfo);
                }
            }
        }
        return info;
    }

    public IBinder peekService(Intent intent, String resolvedType, int userId) {
        ResolveInfo resolveInfo = resolveService(intent, resolvedType, userId);
        if (resolveInfo == null)
            return null;
        ProcessRecord processRecord =
                BProcessManagerService.get().findProcessRecord(resolveInfo.serviceInfo.packageName, resolveInfo.serviceInfo.processName, userId);
        if (processRecord == null)
            return null;
        try {
            return processRecord.bActivityThread.peekService(intent);
        } catch (RemoteException e) {
            e.printStackTrace();
        }
        return null;
    }

    private ResolveInfo resolveService(Intent intent, String resolvedType, int userId) {
        return BPackageManagerService.get().resolveService(intent, 0, resolvedType, userId);
    }

    public static class RunningServiceRecord extends IEmpty.Stub {
        
        private final AtomicInteger mStartId = new AtomicInteger(1);
        private final AtomicInteger mBindCount = new AtomicInteger(0);
        
        private ConnectedServiceRecord mConnectedServiceRecord;

        private ServiceInfo mServiceInfo;
        private Intent mIntent;

        public int getAndIncrementStartId() {
            return mStartId.getAndIncrement();
        }

        public int decrementBindCountAndGet() {
            return mBindCount.decrementAndGet();
        }

        public int incrementBindCountAndGet() {
            return mBindCount.incrementAndGet();
        }
    }

    public static class ConnectedServiceRecord {
        private IBinder mIBinder;
        private Intent mIntent;
    }
}
