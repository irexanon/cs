package com.aiyakuaile.clonespace.engine.core.system.am;

import android.app.ActivityManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.ResolveInfo;
import android.content.res.Resources;
import android.content.res.TypedArray;
import android.os.Binder;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.IInterface;
import android.os.Looper;
import android.os.Message;
import android.os.RemoteException;
import android.util.Log;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import black.android.app.BRActivityManagerNative;
import black.android.app.BRIActivityManager;
import black.com.android.internal.BRRstyleable;
import com.aiyakuaile.clonespace.engine.CloneSpaceCore;
import com.aiyakuaile.clonespace.engine.core.policy.AppPolicyManager;
import com.aiyakuaile.clonespace.engine.core.system.BProcessManagerService;
import com.aiyakuaile.clonespace.engine.core.system.ProcessRecord;
import com.aiyakuaile.clonespace.engine.core.system.pm.BPackageManagerService;
import com.aiyakuaile.clonespace.engine.core.system.pm.PackageManagerCompat;
import com.aiyakuaile.clonespace.engine.proxy.ProxyActivity;
import com.aiyakuaile.clonespace.engine.proxy.ProxyManifest;
import com.aiyakuaile.clonespace.engine.proxy.record.ProxyActivityRecord;
import com.aiyakuaile.clonespace.engine.utils.ComponentUtils;
import com.aiyakuaile.clonespace.engine.utils.Slog;
import com.aiyakuaile.clonespace.engine.utils.compat.ActivityManagerCompat;

import static android.content.pm.PackageManager.GET_ACTIVITIES;


@SuppressWarnings({"deprecation", "unchecked"})
public class ActivityStack {
    public static final String TAG = "ActivityStack";

    private final ActivityManager mAms;
    private final Map<Integer, TaskRecord> mTasks = new LinkedHashMap<>();
    private final Set<ActivityRecord> mLaunchingActivities = new HashSet<>();

    public static final int LAUNCH_TIME_OUT = 0;
    private final Handler mHandler = new Handler(Looper.getMainLooper()) {
        @Override
        public void handleMessage(Message msg) {
            switch (msg.what) {
                case LAUNCH_TIME_OUT:
                    ActivityRecord record = (ActivityRecord) msg.obj;
                    if (record != null) {
                        mLaunchingActivities.remove(record);
                    }
                    break;
                default:
                    break;
            }
        }
    };

    /** Task id of the most recently resumed clone activity, -1 if none. */
    private int mLastResumedTaskId = -1;

    public ActivityStack() {
        mAms = (ActivityManager) CloneSpaceCore.getContext().getSystemService(Context.ACTIVITY_SERVICE);
    }

    /**
     * Bring the host's own task to front, or start the host if its
     * task is gone. Exiting a virtual clone must land back in
     * CloneSpace, not on the system launcher. No-op inside an
     * independent shell.
     */
    public static void bringHostTaskToFront() {
        try {
            String hostPkg = CloneSpaceCore.getHostPkg();
            if (!"com.aiyakuaile.clonespace".equals(hostPkg)) {
                return;
            }
            Context context = CloneSpaceCore.getContext();
            ActivityManager ams = (ActivityManager) context
                    .getSystemService(Context.ACTIVITY_SERVICE);
            if (ams != null) {
                for (ActivityManager.AppTask task : ams.getAppTasks()) {
                    ActivityManager.RecentTaskInfo info = task.getTaskInfo();
                    if (info == null || info.baseIntent == null
                            || info.baseIntent.getComponent() == null) {
                        continue;
                    }
                    String cls = info.baseIntent.getComponent().getClassName();
                    if (cls != null && cls.startsWith(hostPkg + ".view.")
                            && info.topActivity != null && info.numActivities > 0) {
                        task.moveToFront();
                        return;
                    }
                }
            }
            Intent launch = context.getPackageManager()
                    .getLaunchIntentForPackage(hostPkg);
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                        | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                context.startActivity(launch);
            }
        } catch (Throwable e) {
            Log.w(TAG, "bringHostTaskToFront failed", e);
        }
    }

    public boolean containsFlag(Intent intent, int flag) {
        return (intent.getFlags() & flag) != 0;
    }

    public int startActivitiesLocked(int userId, Intent[] intents, String[] resolvedTypes, IBinder resultTo, Bundle options) {
        if (intents == null) {
            throw new NullPointerException("intents is null");
        }
        if (resolvedTypes == null) {
            throw new NullPointerException("resolvedTypes is null");
        }
        if (intents.length != resolvedTypes.length) {
            throw new IllegalArgumentException("intents are length different than resolvedTypes");
        }
        for (int i = 0; i < intents.length; i++) {
            startActivityLocked(userId, intents[i], resolvedTypes[i], resultTo, null, -1, 0, options);
        }
        return 0;
    }

    public int startActivityLocked(int userId, Intent intent, String resolvedType, IBinder resultTo, String resultWho, int requestCode, int flags, Bundle options) {
        synchronized (mTasks) {
            synchronizeTasks();
        }

        ResolveInfo resolveInfo = BPackageManagerService.get().resolveActivity(intent, GET_ACTIVITIES, resolvedType, userId);
        if (resolveInfo == null || resolveInfo.activityInfo == null) {
            // Not resolvable inside this space: hand share/link/external
            // intents to the host system instead of dropping them.
            ExternalIntentForwarder.tryForward(userId, intent, requestCode);
            return 0;
        }
        Log.d(TAG, "startActivityLocked : " + resolveInfo.activityInfo);
        ActivityInfo activityInfo = resolveInfo.activityInfo;

        ActivityRecord sourceRecord = findActivityRecordByToken(userId, resultTo);
        if (sourceRecord == null) {
            resultTo = null;
        }
        TaskRecord sourceTask = null;
        if (sourceRecord != null) {
            sourceTask = sourceRecord.task;
        }

        String taskAffinity = ComponentUtils.getTaskAffinity(activityInfo);

        int launchModeFlags = 0;
        boolean singleTop = containsFlag(intent, Intent.FLAG_ACTIVITY_SINGLE_TOP) || activityInfo.launchMode == ActivityInfo.LAUNCH_SINGLE_TOP;
        boolean newTask = containsFlag(intent, Intent.FLAG_ACTIVITY_NEW_TASK);
        boolean clearTop = containsFlag(intent, Intent.FLAG_ACTIVITY_CLEAR_TOP);
        boolean clearTask = containsFlag(intent, Intent.FLAG_ACTIVITY_CLEAR_TASK);

        TaskRecord taskRecord = null;
        switch (activityInfo.launchMode) {
            case ActivityInfo.LAUNCH_SINGLE_TOP:
            case ActivityInfo.LAUNCH_MULTIPLE:
            case ActivityInfo.LAUNCH_SINGLE_TASK:
                taskRecord = findTaskRecordByTaskAffinityLocked(userId, taskAffinity);
                if (taskRecord == null && !newTask) {
                    taskRecord = sourceTask;
                }
                break;
            case ActivityInfo.LAUNCH_SINGLE_INSTANCE:
                taskRecord = findTaskRecordByTaskAffinityLocked(userId, taskAffinity);
                break;
        }

        
        // Root launch (home tap / desktop shortcut / notification): the
        // found task must belong to THIS clone. Task lookup is by guest
        // taskAffinity only, and affinities collide across apps (empty or
        // shared strings), which used to drop clone B into clone A's task
        // so recents collapsed to a single card.
        // Root launch = no source activity and a launcher-style intent.
        // Must go through the recents dedupe or a relaunch would
        // stack a duplicate root page on the clone's task.
        boolean rootLaunch = resultTo == null && sourceRecord == null
                && (newTask || Intent.ACTION_MAIN.equals(intent.getAction()));
        if (rootLaunch && taskRecord != null && taskRecord.rootIntent != null
                && taskRecord.rootIntent.getComponent() != null
                && !activityInfo.packageName.equals(taskRecord.rootIntent.getComponent().getPackageName())) {
            taskRecord = null;
        }

        if (taskRecord == null || taskRecord.needNewTask()) {
            return startActivityInNewTaskLocked(userId, intent, activityInfo, resultTo, launchModeFlags, rootLaunch);
        }
        
        mAms.moveTaskToFront(taskRecord.id, 0);

        boolean notStartToFront = false;
        if (clearTop || singleTop || clearTask) {
            notStartToFront = true;
        }

        // Relaunching a clone (home tap / desktop shortcut) resumes its
        // existing task and page instead of restarting the root activity:
        // same root component + NEW_TASK and no explicit clear request.
        boolean resumeExistingTask = newTask && !clearTop && !clearTask
                && taskRecord.rootIntent != null
                && intent.getComponent() != null
                && intent.getComponent().equals(taskRecord.rootIntent.getComponent());
        boolean startTaskToFront = resumeExistingTask
                || (!notStartToFront
                && ComponentUtils.intentFilterEquals(taskRecord.rootIntent, intent)
                && taskRecord.rootIntent.getFlags() == intent.getFlags());

        if (startTaskToFront)
            return 0;

        ActivityRecord topActivityRecord = taskRecord.getTopActivityRecord();
        ActivityRecord targetActivityRecord = findActivityRecordByComponentName(userId, ComponentUtils.toComponentName(activityInfo));
        ActivityRecord newIntentRecord = null;
        boolean ignore = false;

        if (clearTop) {
            if (targetActivityRecord != null) {
                
                synchronized (targetActivityRecord.task.activities) {
                    for (int i = targetActivityRecord.task.activities.size() - 1; i >= 0; i--) {
                        ActivityRecord next = targetActivityRecord.task.activities.get(i);
                        if (next != targetActivityRecord) {
                            next.finished = true;
                            Log.d(TAG, "makerFinish: " + next.component.toString());
                        } else {
                            if (singleTop) {
                                newIntentRecord = targetActivityRecord;
                            } else {
                                
                                targetActivityRecord.finished = true;
                            }
                            break;
                        }
                    }
                }
            }
        }

        if (singleTop && !clearTop) {
            if (ComponentUtils.intentFilterEquals(topActivityRecord.intent, intent)) {
                newIntentRecord = topActivityRecord;
            } else {
                synchronized (mLaunchingActivities) {
                    for (ActivityRecord launchingActivity : mLaunchingActivities) {
                        if (!launchingActivity.finished && launchingActivity.component.equals(intent.getComponent())) {
                            
                            ignore = true;
                        }
                    }
                }
            }
        }

        if (activityInfo.launchMode == ActivityInfo.LAUNCH_SINGLE_TASK && !clearTop) {
            if (ComponentUtils.intentFilterEquals(topActivityRecord.intent, intent)) {
                newIntentRecord = topActivityRecord;
            } else {
                ActivityRecord record = findActivityRecordByComponentName(userId, ComponentUtils.toComponentName(activityInfo));
                if (record != null) {
                    
                    newIntentRecord = record;
                    
                    synchronized (taskRecord.activities) {
                        for (int i = taskRecord.activities.size() - 1; i >= 0; i--) {
                            ActivityRecord next = taskRecord.activities.get(i);
                            if (next != record) {
                                next.finished = true;
                            } else {
                                break;
                            }
                        }
                    }
                }
            }
        }

        if (activityInfo.launchMode == ActivityInfo.LAUNCH_SINGLE_INSTANCE) {
            newIntentRecord = topActivityRecord;
        }

        
        if (clearTask && newTask) {
            for (ActivityRecord activity : taskRecord.activities) {
                activity.finished = true;
            }
            finishAllActivity(userId);
        }
        

        if (newIntentRecord != null) {
            
            deliverNewIntentLocked(newIntentRecord, intent);
            return 0;
        } else if (ignore) {
            return 0;
        }

        if (resultTo == null) {
            ActivityRecord top = taskRecord.getTopActivityRecord();
            if (top != null) {
                resultTo = top.token;
            }
        } else if (sourceTask != null) {
            ActivityRecord top = sourceTask.getTopActivityRecord();
            if (top != null) {
                resultTo = top.token;
            }
        }
        return startActivityInSourceTask(intent,
                resolvedType, resultTo, resultWho, requestCode, flags, options, userId, topActivityRecord, activityInfo, launchModeFlags);
    }

    private void deliverNewIntentLocked(ActivityRecord activityRecord, Intent intent) {
        try {
            activityRecord.processRecord.bActivityThread.handleNewIntent(activityRecord.token, intent);
        } catch (RemoteException e) {
            e.printStackTrace();
        }
    }

    private Intent startActivityProcess(int userId, Intent intent, ActivityInfo
            info, ActivityRecord record) {
        ProxyActivityRecord stubRecord = new ProxyActivityRecord(userId, info, intent, record);
        ProcessRecord targetApp = BProcessManagerService.get().startProcessLocked(info.packageName, info.processName, userId, -1, Binder.getCallingPid());
        if (targetApp == null) {
            throw new RuntimeException("Unable to create process, name:" + info.name);
        }
        return getStartStubActivityIntentInner(intent, targetApp.bpid, userId, stubRecord, info);
    }

    /**
     * Task identity of one clone, carried in the shadow intent type
     * (no action/category/data), matching the shape shipping clone
     * engines use: "<guest component flatten>#<userId>@<process>".
     */
    static String cloneTaskType(int userId, ActivityInfo info) {
        String flatten = new ComponentName(info.packageName, info.name).flattenToString();
        return flatten + "#" + userId + "@" + info.processName;
    }

    /**
     * Bring this clone's existing recents task to front, if the system
     * still has it. Covers relaunch after our in-memory task bookkeeping
     * lost sync (server restart, synchronizeTasks pruning). A retained
     * but empty task (autoRemoveFromRecents=false keeps the card after
     * the clone fully exited) must NOT be resumed: moveToFront on it
     * would show a dead card and swallow this launch, so remove it and
     * let the caller create a fresh document.
     */
    private boolean moveExistingCloneTaskToFront(int userId, String packageName) {
        try {
            String typePrefix = packageName + "/";
            java.util.List<ActivityManager.AppTask> appTasks = mAms.getAppTasks();
            // Zombie sweep: retained empty clone tasks accumulate
            // (autoRemoveFromRecents was false + MULTIPLE_TASK forced a
            // new document per launch; device log showed 12 tasks, clone
            // tasks n=0). Remove every empty task that is ours (clone
            // document URI or stub base component), not just this
            // clone's, so recents shows live cards only.
            for (ActivityManager.AppTask task : appTasks) {
                ActivityManager.RecentTaskInfo info = task.getTaskInfo();
                if (info == null || info.baseIntent == null) {
                    continue;
                }
                boolean empty = info.topActivity == null || info.numActivities <= 0;
                String type = info.baseIntent.getType();
                boolean ours = type != null && type.contains("#") && type.contains("@");
                if (!ours && info.baseIntent.getComponent() != null) {
                    String cls = info.baseIntent.getComponent().getClassName();
                    // Shortcut/Launcher trampolines are excludeFromRecents
                    // yet retained as id=-1 empty tasks in getAppTasks;
                    // sweep them too so they never linger as a card.
                    ours = cls != null && (cls.contains("ProxyActivity")
                            || cls.contains("TransparentProxyActivity")
                            || cls.endsWith(".ShortcutActivity")
                            || cls.endsWith(".LauncherActivity"));
                }
                if (empty && ours) {
                    try {
                        task.finishAndRemoveTask();
                    } catch (Throwable ignored) {
                    }
                }
            }
            for (ActivityManager.AppTask task : appTasks) {
                ActivityManager.RecentTaskInfo info = task.getTaskInfo();
                String type = info != null && info.baseIntent != null ? info.baseIntent.getType() : null;
                if (type != null && type.startsWith(typePrefix)
                        && type.contains("#" + userId + "@")) {
                    if (info.topActivity == null || info.numActivities <= 0) {
                        task.finishAndRemoveTask();
                        continue;
                    }
                    // Any live guest process counts: the main process
                    // name is not always the package name, and the
                    // exact-name lookup used to declare a running
                    // clone dead, remove its live task and relaunch
                    // it from scratch.
                    boolean guestAlive = false;
                    for (ProcessRecord proc : BProcessManagerService.get()
                            .getPackageProcessAsUser(packageName, userId)) {
                        if (proc.bActivityThread != null
                                && proc.bActivityThread.asBinder().isBinderAlive()) {
                            guestAlive = true;
                            break;
                        }
                    }
                    if (!guestAlive) {
                        task.finishAndRemoveTask();
                        continue;
                    }
                    task.moveToFront();
                    return true;
                }
            }
        } catch (Throwable e) {
            Log.w(TAG, "moveExistingCloneTaskToFront failed", e);
        }
        return false;
    }

    private int startActivityInNewTaskLocked(int userId, Intent intent, ActivityInfo
            activityInfo, IBinder resultTo, int launchMode, boolean rootLaunch) {
        // Relaunch of an already-open clone resumes its card/page instead
        // of creating a second document for the same clone.
        if (rootLaunch && moveExistingCloneTaskToFront(userId, activityInfo.packageName)) {
            return 0;
        }
        ActivityRecord record = newActivityRecord(intent, activityInfo, resultTo, userId);
        Intent shadow = startActivityProcess(userId, intent, activityInfo, record);

        // Shadow intent carries no action/category/data; identity
        // lives in the type. Root launches go through the bridge
        // trampoline, which starts the shadow with
        // NEW_TASK|MULTIPLE_TASK so each clone gets its own task
        // despite the shared stub affinity.
        shadow.setAction(null);
        shadow.setData(null);
        shadow.setType(cloneTaskType(userId, activityInfo));
        shadow.addFlags(launchMode);

        if (rootLaunch) {
            // No window animation on either hop (host -> bridge ->
            // clone task): the trampoline must not read as a page
            // transition. Guest-internal navigation keeps its own
            // animations; only the clone entry switch is direct.
            shadow.addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION);
            Intent bridge = new Intent();
            bridge.setComponent(new ComponentName(CloneSpaceCore.getHostPkg(),
                    "com.aiyakuaile.clonespace.engine.proxy.ProxyBridgeActivity"));
            bridge.putExtra("clonespace.bridge.shadow", shadow);
            bridge.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_NO_ANIMATION);
            CloneSpaceCore.getContext().startActivity(bridge);
        } else {
            shadow.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_MULTIPLE_TASK);
            CloneSpaceCore.getContext().startActivity(shadow);
        }
        return 0;
    }

    private int startActivityInSourceTask(Intent intent, String resolvedType,
                                          IBinder resultTo, String resultWho, int requestCode, int flags,
                                          Bundle options,
                                          int userId, ActivityRecord sourceRecord, ActivityInfo activityInfo, int launchMode) {
        ActivityRecord selfRecord = newActivityRecord(intent, activityInfo, resultTo, userId);
        Intent shadow = startActivityProcess(userId, intent, activityInfo, selfRecord);
        shadow.setAction(UUID.randomUUID().toString());
        shadow.addFlags(launchMode);
        if (resultTo == null) {
            shadow.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        }
        return realStartActivityLocked(sourceRecord.processRecord.appThread, shadow, resolvedType, resultTo, resultWho, requestCode, flags, options);
    }

    private int realStartActivityLocked(IInterface appThread, Intent intent, String resolvedType,
                                        IBinder resultTo, String resultWho, int requestCode, int flags,
                                        Bundle options) {
        try {
            flags &= ~ActivityManagerCompat.START_FLAG_DEBUG;
            flags &= ~ActivityManagerCompat.START_FLAG_NATIVE_DEBUGGING;
            flags &= ~ActivityManagerCompat.START_FLAG_TRACK_ALLOCATION;

            BRIActivityManager.get(BRActivityManagerNative.get().getDefault()).startActivity(appThread, CloneSpaceCore.getHostPkg(), intent,
                    resolvedType, resultTo, resultWho, requestCode, flags, null, options);
        } catch (Throwable e) {
            e.printStackTrace();
        }
        return 0;
    }

    private ActivityRecord getTopActivityRecord() {
        synchronized (mTasks) {
            synchronizeTasks();
        }
        List<TaskRecord> tasks = new LinkedList<>(mTasks.values());
        if (tasks.isEmpty())
            return null;
        return tasks.get(tasks.size() - 1).getTopActivityRecord();
    }

    private Intent getStartStubActivityIntentInner(Intent intent, int vpid,
                                                   int userId, ProxyActivityRecord target,
                                                   ActivityInfo activityInfo) {
        Intent shadow = new Intent();
        TypedArray typedArray = null;
        try {
            Resources resources = PackageManagerCompat.getResources(CloneSpaceCore.getContext(), activityInfo.applicationInfo);
            int id;
            if (activityInfo.theme != 0) {
                id = activityInfo.theme;
            } else {
                id = activityInfo.applicationInfo.theme;
            }
            assert resources != null;
            typedArray = resources.newTheme().obtainStyledAttributes(id, BRRstyleable.get().Window());
            boolean windowIsTranslucent = typedArray.getBoolean(BRRstyleable.get().Window_windowIsTranslucent(), false);
            if (windowIsTranslucent) {
                shadow.setComponent(new ComponentName(CloneSpaceCore.getHostPkg(), ProxyManifest.TransparentProxyActivity(vpid)));
            } else {
                shadow.setComponent(new ComponentName(CloneSpaceCore.getHostPkg(), ProxyManifest.getProxyActivity(vpid)));
            }
            Slog.d(TAG, activityInfo + ", windowIsTranslucent: " + windowIsTranslucent);
        } catch (Throwable e) {
            e.printStackTrace();
            shadow.setComponent(new ComponentName(CloneSpaceCore.getHostPkg(), ProxyManifest.getProxyActivity(vpid)));
        } finally {
            if (typedArray != null) {
                typedArray.recycle();
            }
        }
        ProxyActivityRecord.saveStub(shadow, intent, target.mActivityInfo, target.mActivityRecord, target.mUserId);
        return shadow;
    }

    private void finishAllActivity(int userId) {
        for (TaskRecord task : mTasks.values()) {
            for (ActivityRecord activity : task.activities) {
                if (activity.userId == userId) {
                    if (activity.finished) {
                        try {
                            activity.processRecord.bActivityThread.finishActivity(activity.token);
                        } catch (RemoteException ignored) {
                        }
                    }
                }
            }
        }
    }

    ActivityRecord newActivityRecord(Intent intent, ActivityInfo info, IBinder resultTo,
                                     int userId) {
        ActivityRecord targetRecord = ActivityRecord.create(intent, info, resultTo, userId);
        synchronized (mLaunchingActivities) {
            mLaunchingActivities.add(targetRecord);
            Message obtain = Message.obtain(mHandler, LAUNCH_TIME_OUT, targetRecord);
            mHandler.sendMessageDelayed(obtain, 2000);
        }
        return targetRecord;
    }

    private ActivityRecord findActivityRecordByComponentName(int userId, ComponentName
            componentName) {
        ActivityRecord record = null;
        for (TaskRecord next : mTasks.values()) {
            if (userId == next.userId) {
                for (ActivityRecord activity : next.activities) {
                    if (activity.component.equals(componentName)) {
                        record = activity;
                        break;
                    }
                }
            }
        }
        return record;
    }

    private ActivityRecord findActivityRecordByToken(int userId, IBinder token) {
        ActivityRecord record = null;
        if (token != null) {
            for (TaskRecord next : mTasks.values()) {
                if (userId == next.userId) {
                    for (ActivityRecord activity : next.activities) {
                        if (activity.token == token) {
                            record = activity;
                            break;
                        }
                    }
                }
            }
        }
        return record;
    }

    private TaskRecord findTaskRecordByTaskAffinityLocked(int userId, String taskAffinity) {
        synchronized (mTasks) {
            for (TaskRecord next : mTasks.values()) {
                if (userId == next.userId && next.taskAffinity.equals(taskAffinity))
                    return next;
            }
            return null;
        }
    }

    private TaskRecord findTaskRecordByTokenLocked(int userId, IBinder token) {
        synchronized (mTasks) {
            for (TaskRecord next : mTasks.values()) {
                if (userId == next.userId) {
                    for (ActivityRecord activity : next.activities) {
                        if (activity.token == token) {
                            return next;
                        }
                    }
                }
            }
            return null;
        }
    }

    public void onActivityCreated(ProcessRecord processRecord, int taskId, IBinder
            token, ActivityRecord record) {
        synchronized (mLaunchingActivities) {
            mLaunchingActivities.remove(record);
            mHandler.removeMessages(LAUNCH_TIME_OUT, record);
        }
        synchronized (mTasks) {
            synchronizeTasks();
            TaskRecord taskRecord = mTasks.get(taskId);
            if (taskRecord == null) {
                taskRecord = new TaskRecord(taskId, record.userId, ComponentUtils.getTaskAffinity(record.info));
                taskRecord.rootIntent = record.intent;
                mTasks.put(taskId, taskRecord);
            }
            record.token = token;
            record.processRecord = processRecord;
            record.task = taskRecord;
            taskRecord.addTopActivity(record);
            Log.d(TAG, "onActivityCreated : " + record.component.toString());
        }
    }

    public void onActivityResumed(int userId, IBinder token) {
        synchronized (mTasks) {
            synchronizeTasks();
            ActivityRecord activityRecord = findActivityRecordByToken(userId, token);
            if (activityRecord == null) {
                return;
            }
            Log.d(TAG, "onActivityResumed : " + activityRecord.component.toString());
            mLastResumedTaskId = activityRecord.task.id;
            activityRecord.task.removeActivity(activityRecord);
            activityRecord.task.addTopActivity(activityRecord);
        }
    }

    public boolean hasActiveActivity(int userId, String packageName) {
        if (packageName == null || packageName.isEmpty()) {
            return false;
        }
        synchronized (mTasks) {
            for (TaskRecord task : mTasks.values()) {
                if (task.userId != userId) continue;
                synchronized (task.activities) {
                    for (ActivityRecord record : task.activities) {
                        if (!record.finished && record.info != null
                                && packageName.equals(record.info.packageName)) {
                            return true;
                        }
                    }
                }
            }
        }
        return false;
    }

    public void onActivityDestroyed(int userId, IBinder token) {
        String destroyedPkg = null;
        synchronized (mTasks) {
            synchronizeTasks();
            ActivityRecord activityRecord = findActivityRecordByToken(userId, token);
            if (activityRecord == null) {
                return;
            }
            boolean wasFinished = activityRecord.finished;
            activityRecord.finished = true;
            if (activityRecord.info != null) {
                destroyedPkg = activityRecord.info.packageName;
            }
            Log.d(TAG, "onActivityDestroyed : " + activityRecord.component.toString());
            TaskRecord task = activityRecord.task;
            task.removeActivity(activityRecord);
            // User backed out of the clone: its task is now empty and
            // it was the foreground clone. Return to the host instead
            // of letting the system drop to the launcher.
            if (wasFinished && task.needNewTask()
                    && task.id == mLastResumedTaskId) {
                mLastResumedTaskId = -1;
                mHandler.postDelayed(() -> {
                    synchronized (mTasks) {
                        if (mLastResumedTaskId == task.id
                                || !task.needNewTask()) {
                            return;
                        }
                    }
                    bringHostTaskToFront();
                }, 300);
            }
        }
        if (destroyedPkg != null && !AppPolicyManager.isBackgroundRunAllowed(userId, destroyedPkg)) {
            final String pkgToCheck = destroyedPkg;
            mHandler.postDelayed(() -> {
                if (!AppPolicyManager.isBackgroundRunAllowed(userId, pkgToCheck)
                        && !hasActiveActivity(userId, pkgToCheck)) {
                    Log.d(TAG, "Background run disabled; stopping " + pkgToCheck + " in space " + userId);
                    BProcessManagerService.get().killPackageAsUser(pkgToCheck, userId);
                }
            }, 1500L);
        }
    }

    public void onFinishActivity(int userId, IBinder token) {
        synchronized (mTasks) {
            synchronizeTasks();
            ActivityRecord activityRecord = findActivityRecordByToken(userId, token);
            if (activityRecord == null) {
                return;
            }
            activityRecord.finished = true;
            Log.d(TAG, "onFinishActivity : " + activityRecord.component.toString());
        }
    }

    public String getCallingPackage(IBinder token, int userId) {
        synchronized (mTasks) {
            synchronizeTasks();
            ActivityRecord activityRecordByToken = findActivityRecordByToken(userId, token);
            if (activityRecordByToken != null) {
                ActivityRecord resultTo = findActivityRecordByToken(userId, activityRecordByToken.resultTo);
                if (resultTo != null) {
                    return resultTo.info.packageName;
                }
            }
            return CloneSpaceCore.getHostPkg();
        }
    }

    public ComponentName getCallingActivity(IBinder token, int userId) {
        synchronized (mTasks) {
            synchronizeTasks();
            ActivityRecord activityRecordByToken = findActivityRecordByToken(userId, token);
            if (activityRecordByToken != null) {
                ActivityRecord resultTo = findActivityRecordByToken(userId, activityRecordByToken.resultTo);
                if (resultTo != null) {
                    return resultTo.component;
                }
            }
            return new ComponentName(CloneSpaceCore.getHostPkg(), ProxyActivity.P0.class.getName());
        }
    }

    @SuppressWarnings("deprecation")
    private void synchronizeTasks() {
        List<ActivityManager.RecentTaskInfo> recentTasks = mAms.getRecentTasks(100,
                ActivityManager.RECENT_WITH_EXCLUDED | ActivityManager.RECENT_IGNORE_UNAVAILABLE);
        Map<Integer, TaskRecord> newTacks = new LinkedHashMap<>();
        for (int i = recentTasks.size() - 1; i >= 0; i--) {
            ActivityManager.RecentTaskInfo next = recentTasks.get(i);
            TaskRecord taskRecord = mTasks.get(next.id);
            if (taskRecord == null)
                continue;
            newTacks.put(next.id, taskRecord);
        }
        mTasks.clear();
        mTasks.putAll(newTacks);
    }
}
