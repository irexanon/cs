package com.silospace.engine.fake.service;

import android.os.IInterface;
import android.os.storage.StorageVolume;

import java.lang.reflect.Method;

import black.android.os.BRServiceManager;
import black.android.os.mount.BRIMountServiceStub;
import black.android.os.storage.BRIStorageManagerStub;
import com.silospace.engine.CloneSpaceCore;
import com.silospace.engine.app.BActivityThread;
import com.silospace.engine.core.IOCore;
import com.silospace.engine.fake.hook.BinderInvocationStub;
import com.silospace.engine.fake.hook.MethodHook;
import com.silospace.engine.fake.hook.ProxyMethod;
import com.silospace.engine.utils.MethodParameterUtils;
import com.silospace.engine.utils.compat.BuildCompat;


public class IStorageManagerProxy extends BinderInvocationStub {

    public IStorageManagerProxy() {
        super(BRServiceManager.get().getService("mount"));
    }

    @Override
    protected Object getWho() {
        IInterface mount;
        if (BuildCompat.isOreo()) {
            mount = BRIStorageManagerStub.get().asInterface(BRServiceManager.get().getService("mount"));
        } else {
            mount = BRIMountServiceStub.get().asInterface(BRServiceManager.get().getService("mount"));
        }
        return mount;
    }

    @Override
    protected void inject(Object baseInvocation, Object proxyInvocation) {
        replaceSystemService("mount");
    }

    @Override
    public boolean isBadEnv() {
        return false;
    }

    @Override
    public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
        String name = method.getName();
        if (args != null && ("mountObb".equals(name) || "unmountObb".equals(name)
                || "isObbMounted".equals(name) || "getMountedObbPath".equals(name))) {
            for (int i = 0; i < args.length; i++) {
                if (args[i] instanceof String) {
                    String s = (String) args[i];
                    if (s.startsWith("/sdcard") || s.startsWith("/storage/") || s.startsWith("/mnt/sdcard")) {
                        args[i] = IOCore.get().redirectPath(s);
                    }
                }
            }
        }
        Object result = super.invoke(proxy, method, args);
        if ("getMountedObbPath".equals(name) && result instanceof String) {
            return IOCore.get().reverseRedirectPath((String) result);
        }
        return result;
    }

    @ProxyMethod("getVolumeList")
    public static class GetVolumeList extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            if (args == null || args.length == 0) {
                StorageVolume[] volumeList = CloneSpaceCore.getBStorageManager().getVolumeList(
                        BActivityThread.getBUid(), null, 0, BActivityThread.getUserId());
                return volumeList != null ? volumeList : method.invoke(who, args);
            }
            try {
                int uid = MethodParameterUtils.toInt(args[0]);
                String packageName = (args.length > 1 && args[1] instanceof String) ? (String) args[1] : null;
                int flags = args.length > 2 ? MethodParameterUtils.toInt(args[2])
                        : (args.length == 2 ? MethodParameterUtils.toInt(args[1]) : 0);
                StorageVolume[] volumeList = CloneSpaceCore.getBStorageManager().getVolumeList(
                        uid, packageName, flags, BActivityThread.getUserId());
                if (volumeList == null) {
                    return method.invoke(who, args);
                }
                return volumeList;
            } catch (Throwable t) {
                return method.invoke(who, args);
            }
        }
    }

    @ProxyMethod("mkdirs")
    public static class mkdirs extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return 0;
        }
    }

    @ProxyMethod("fixupAppDir")
    public static class FixupAppDir extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return null;
        }
    }
}
