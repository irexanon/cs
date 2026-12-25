package com.silospace.engine.fake.service;

import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.ServiceInfo;
import android.os.Handler;
import android.os.IBinder;
import android.os.Message;
import android.util.Log;

import androidx.annotation.NonNull;

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import black.android.app.ActivityThreadActivityClientRecordContext;
import black.android.app.BRActivityClient;
import black.android.app.BRActivityClientActivityClientControllerSingleton;
import black.android.app.BRActivityManagerNative;
import black.android.app.BRActivityThread;
import black.android.app.BRActivityThreadActivityClientRecord;
import black.android.app.BRActivityThreadCreateServiceData;
import black.android.app.BRActivityThreadH;
import black.android.app.BRIActivityManager;
import black.android.app.servertransaction.BRClientTransaction;
import black.android.app.servertransaction.BRLaunchActivityItem;
import black.android.app.servertransaction.LaunchActivityItemContext;
import black.android.os.BRHandler;
import com.silospace.engine.CloneSpaceCore;
import com.silospace.engine.app.BActivityThread;
import com.silospace.engine.fake.hook.IInjectHook;
import com.silospace.engine.proxy.ProxyManifest;
import com.silospace.engine.proxy.record.ProxyActivityRecord;
import com.silospace.engine.utils.Slog;
import com.silospace.engine.utils.compat.BuildCompat;



public class HCallbackProxy implements IInjectHook, Handler.Callback {
    public static final String TAG = "HCallbackStub";
    private Handler.Callback mOtherCallback;
    private AtomicBoolean mBeing = new AtomicBoolean(false);

    private Handler.Callback getHCallback() {
        return BRHandler.get(getH()).mCallback();
    }

    private Handler getH() {
        Object currentActivityThread = CloneSpaceCore.mainThread();
        return BRActivityThread.get(currentActivityThread).mH();
    }

    @Override
    public void injectHook() {
        mOtherCallback = getHCallback();
        if (mOtherCallback != null && (mOtherCallback == this || mOtherCallback.getClass().getName().equals(this.getClass().getName()))) {
            mOtherCallback = null;
        }
        BRHandler.get(getH())._set_mCallback(this);
    }

    @Override
    public boolean isBadEnv() {
        Handler.Callback hCallback = getHCallback();
        return hCallback != null && hCallback != this;
    }

    @Override
    public boolean handleMessage(@NonNull Message msg) {
        if (!mBeing.getAndSet(true)) {
            try {
                if (BuildCompat.isPie()) {
                    if (msg.what == BRActivityThreadH.get().EXECUTE_TRANSACTION()) {
                        if (handleLaunchActivity(msg.obj)) {
                            getH().sendMessageAtFrontOfQueue(Message.obtain(msg));
                            return true;
                        }
                    }
                } else {
                    if (msg.what == BRActivityThreadH.get().LAUNCH_ACTIVITY()) {
                        if (handleLaunchActivity(msg.obj)) {
                            getH().sendMessageAtFrontOfQueue(Message.obtain(msg));
                            return true;
                        }
                    }
                }
                if (msg.what == BRActivityThreadH.get().CREATE_SERVICE()) {
                    return handleCreateService(msg.obj);
                }
                if (mOtherCallback != null) {
                    return mOtherCallback.handleMessage(msg);
                }
                return false;
            } finally {
                mBeing.set(false);
            }
        }
        return false;
    }

    private Object getLaunchActivityItem(Object clientTransaction) {
        Class<?> launchActivityItemClass = BRLaunchActivityItem.getRealClass();
        if (launchActivityItemClass == null || clientTransaction == null) {
            return null;
        }
        String targetName = launchActivityItemClass.getName();

        List<Object> callbacks = null;
        try {
            callbacks = BRClientTransaction.get(clientTransaction).mActivityCallbacks();
        } catch (Throwable ignored) {
        }
        Object found = findLaunchActivityItem(callbacks, launchActivityItemClass, targetName);
        if (found != null) {
            return found;
        }

        // Android 15+ (API 35/36) consolidated mActivityCallbacks and mLifecycleStateRequest
        // into mTransactionItems (accessed via getTransactionItems()).
        List<?> transactionItems = extractTransactionItems(clientTransaction);
        found = findLaunchActivityItem(transactionItems, launchActivityItemClass, targetName);
        if (found != null) {
            return found;
        }

        if (callbacks == null && transactionItems == null) {
            Slog.e(TAG, "mActivityCallbacks/mTransactionItems both null for clientTransaction: " + clientTransaction);
        }
        return null;
    }

    private static Object findLaunchActivityItem(List<?> items, Class<?> targetClass, String targetName) {
        if (items == null) {
            return null;
        }
        for (Object obj : items) {
            if (obj != null && (targetClass.isInstance(obj) || targetName.equals(obj.getClass().getName()))) {
                return obj;
            }
        }
        return null;
    }

    private static List<?> extractTransactionItems(Object clientTransaction) {
        try {
            java.lang.reflect.Method m = clientTransaction.getClass().getMethod("getTransactionItems");
            Object res = m.invoke(clientTransaction);
            if (res instanceof List<?>) {
                return (List<?>) res;
            }
        } catch (Throwable ignored) {
        }
        try {
            java.lang.reflect.Field f = clientTransaction.getClass().getDeclaredField("mTransactionItems");
            f.setAccessible(true);
            Object res = f.get(clientTransaction);
            if (res instanceof List<?>) {
                return (List<?>) res;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static IBinder extractActivityToken(Object clientTransaction, Object launchActivityItem) {
        try {
            IBinder token = BRClientTransaction.get(clientTransaction).mActivityToken();
            if (token != null) {
                return token;
            }
        } catch (Throwable ignored) {
        }
        // Android 15+ moved mActivityToken onto ClientTransactionItem / LaunchActivityItem.
        if (launchActivityItem != null) {
            try {
                java.lang.reflect.Method m = launchActivityItem.getClass().getMethod("getActivityToken");
                Object res = m.invoke(launchActivityItem);
                if (res instanceof IBinder) {
                    return (IBinder) res;
                }
            } catch (Throwable ignored) {
            }
            Class<?> c = launchActivityItem.getClass();
            while (c != null && c != Object.class) {
                try {
                    java.lang.reflect.Field f = c.getDeclaredField("mActivityToken");
                    f.setAccessible(true);
                    Object res = f.get(launchActivityItem);
                    if (res instanceof IBinder) {
                        return (IBinder) res;
                    }
                    break;
                } catch (NoSuchFieldException e) {
                    c = c.getSuperclass();
                } catch (Throwable ignored) {
                    break;
                }
            }
        }
        return null;
    }

    private boolean handleLaunchActivity(Object client) {
        Object r;
        if (BuildCompat.isPie()) {
            
            r = getLaunchActivityItem(client);
        } else {
            
            r = client;
        }
        if (r == null)
            return false;

        Intent intent;
        IBinder token;
        if (BuildCompat.isPie()) {
            intent = BRLaunchActivityItem.get(r).mIntent();
            token = extractActivityToken(client, r);
        } else {
            ActivityThreadActivityClientRecordContext clientRecordContext = BRActivityThreadActivityClientRecord.get(r);
            intent = clientRecordContext.intent();
            token = clientRecordContext.token();
        }

        if (intent == null)
            return false;

        ProxyActivityRecord stubRecord = ProxyActivityRecord.create(intent);
        ActivityInfo activityInfo = stubRecord.mActivityInfo;
        if (activityInfo != null) {
            if (BActivityThread.getAppConfig() == null) {
                CloneSpaceCore.getBActivityManager().restartProcess(activityInfo.packageName, activityInfo.processName, stubRecord.mUserId);

                Intent launchIntentForPackage = CloneSpaceCore.getBPackageManager().getLaunchIntentForPackage(activityInfo.packageName, stubRecord.mUserId);
                intent.setExtrasClassLoader(this.getClass().getClassLoader());
                ProxyActivityRecord.saveStub(intent, launchIntentForPackage, stubRecord.mActivityInfo, stubRecord.mActivityRecord, stubRecord.mUserId);
                if (BuildCompat.isPie()) {
                    LaunchActivityItemContext launchActivityItemContext = BRLaunchActivityItem.get(r);
                    launchActivityItemContext._set_mIntent(intent);
                    launchActivityItemContext._set_mInfo(activityInfo);
                } else {
                    ActivityThreadActivityClientRecordContext clientRecordContext = BRActivityThreadActivityClientRecord.get(r);
                    clientRecordContext._set_intent(intent);
                    clientRecordContext._set_activityInfo(activityInfo);
                }
                return true;
            }
            
            if (!BActivityThread.currentActivityThread().isInit()) {
                com.silospace.engine.core.log.CloneLog.breadcrumb(
                        "launch activity received, binding application first: " + activityInfo.name);
                BActivityThread.currentActivityThread().bindApplication(activityInfo.packageName,
                        activityInfo.processName);
                com.silospace.engine.core.log.CloneLog.breadcrumb(
                        "bind done, launch swallowed for relaunch");
                return true;
            }
            // Activity-alias: system resolves alias -> targetActivity
            // before instantiation; we must do the same or
            // performLaunchActivity tries to load the alias class name
            // (e.g. YouTube Shell$Icon1Activity) which may not exist.
            if (activityInfo.targetActivity != null
                    && stubRecord.mTarget != null
                    && stubRecord.mTarget.getComponent() != null
                    && activityInfo.name.equals(
                            stubRecord.mTarget.getComponent().getClassName())) {
                com.silospace.engine.core.log.CloneLog.breadcrumb(
                        "resolve activity alias " + activityInfo.name
                                + " -> " + activityInfo.targetActivity);
                stubRecord.mTarget.setClassName(activityInfo.packageName,
                        activityInfo.targetActivity);
                activityInfo.name = activityInfo.targetActivity;
            }
            com.silospace.engine.core.log.CloneLog.breadcrumb(
                    "launch activity: " + activityInfo.name);

            int taskId = token != null
                    ? BRIActivityManager.get(BRActivityManagerNative.get().getDefault()).getTaskForActivity(token, false)
                    : -1;
            com.silospace.engine.core.log.CloneLog.breadcrumb(
                    "swap stub->guest " + activityInfo.name + " taskId=" + taskId);
            if (token != null) {
                CloneSpaceCore.getBActivityManager().onActivityCreated(taskId, token, stubRecord.mActivityRecord);
            }

            if(BuildCompat.isTiramisu()){
                LaunchActivityItemContext launchActivityItemContext = BRLaunchActivityItem.get(r);
                launchActivityItemContext._set_mIntent(stubRecord.mTarget);
                launchActivityItemContext._set_mInfo(activityInfo);
            } else if (BuildCompat.isS()) {
                Object record = BRActivityThread.get(CloneSpaceCore.mainThread()).getLaunchingActivity(token);
                if (record != null) {
                    ActivityThreadActivityClientRecordContext clientRecordContext = BRActivityThreadActivityClientRecord.get(record);
                    clientRecordContext._set_intent(stubRecord.mTarget);
                    clientRecordContext._set_activityInfo(activityInfo);
                    clientRecordContext._set_packageInfo(BActivityThread.currentActivityThread().getPackageInfo());
                } else {
                    LaunchActivityItemContext launchActivityItemContext = BRLaunchActivityItem.get(r);
                    launchActivityItemContext._set_mIntent(stubRecord.mTarget);
                    launchActivityItemContext._set_mInfo(activityInfo);
                }

                checkActivityClient();
            } else if (BuildCompat.isPie()) {
                LaunchActivityItemContext launchActivityItemContext = BRLaunchActivityItem.get(r);
                launchActivityItemContext._set_mIntent(stubRecord.mTarget);
                launchActivityItemContext._set_mInfo(activityInfo);
            } else {
                ActivityThreadActivityClientRecordContext clientRecordContext = BRActivityThreadActivityClientRecord.get(r);
                clientRecordContext._set_intent(stubRecord.mTarget);
                clientRecordContext._set_activityInfo(activityInfo);
            }
        }
        return false;
    }

    private boolean handleCreateService(Object data) {
        if (BActivityThread.getAppConfig() != null) {
            String appPackageName = BActivityThread.getAppPackageName();
            assert appPackageName != null;

            ServiceInfo serviceInfo = BRActivityThreadCreateServiceData.get(data).info();
            if (serviceInfo != null && serviceInfo.name != null
                    && !serviceInfo.name.equals(ProxyManifest.getProxyService(BActivityThread.getAppPid()))
                    && !serviceInfo.name.equals(ProxyManifest.getProxyJobService(BActivityThread.getAppPid()))) {
                Slog.d(TAG, "handleCreateService: " + data);
                Intent intent = new Intent();
                intent.setComponent(new ComponentName(appPackageName, serviceInfo.name));
                CloneSpaceCore.getBActivityManager().startService(intent, null, false, BActivityThread.getUserId());
                return true;
            }
        }
        return false;
    }

    private void checkActivityClient() {
        try {
            Object activityClientController = BRActivityClient.get().getActivityClientController();
            if (!(activityClientController instanceof Proxy)) {
                IActivityClientProxy iActivityClientProxy = new IActivityClientProxy(activityClientController);
                iActivityClientProxy.onlyProxy(true);
                iActivityClientProxy.injectHook();
                Object instance = BRActivityClient.get().getInstance();
                Object o = BRActivityClient.get(instance).INTERFACE_SINGLETON();
                BRActivityClientActivityClientControllerSingleton.get(o)._set_mKnownInstance(iActivityClientProxy.getProxyInvocation());
            }
        } catch (Throwable t) {
            t.printStackTrace();
        }
    }
}
