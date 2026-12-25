package com.silospace.engine.fake.service.libcore;

import android.os.Process;

import java.lang.reflect.Method;

import black.libcore.io.BRLibcore;
import com.silospace.engine.CloneSpaceCore;
import com.silospace.engine.app.BActivityThread;
import com.silospace.engine.core.IOCore;
import com.silospace.engine.fake.hook.ClassInvocationStub;
import com.silospace.engine.fake.hook.MethodHook;
import com.silospace.engine.fake.hook.ProxyMethod;
import com.silospace.engine.fake.hook.ProxyMethods;
import com.silospace.engine.utils.Reflector;


public class OsStub extends ClassInvocationStub {
    public static final String TAG = "OsStub";
    private Object mBase;

    public OsStub() {
        mBase = BRLibcore.get().os();
    }

    @Override
    protected Object getWho() {
        return mBase;
    }

    @Override
    protected void inject(Object baseInvocation, Object proxyInvocation) {
        BRLibcore.get()._set_os(proxyInvocation);
    }

    @Override
    protected void onBindMethod() {
    }

    @Override
    public boolean isBadEnv() {
        return BRLibcore.get().os() != getProxyInvocation();
    }

    @Override
    public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
        if (args != null) {
            for (int i = 0; i < args.length; i++) {
                if (args[i] == null)
                    continue;
                if (args[i] instanceof String && ((String) args[i]).startsWith("/")) {
                    String orig = (String) args[i];
                    args[i] = IOCore.get().redirectPath(orig);
                }
            }
        }
        return guardReturn(method, super.invoke(proxy, method, args), "OsStub.invoke");
    }

    @ProxyMethods({"getuid", "geteuid"})
    public static class getuid extends MethodHook {

        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            int callUid = (int) method.invoke(who, args);
            return getFakeUid(callUid);
        }
    }

    @ProxyMethods({"stat", "lstat", "fstat"})
    public static class stat extends MethodHook {

        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            Object invoke;
            try {
                invoke = method.invoke(who, args);
            } catch (Throwable e) {
                Throwable cause = e.getCause();
                throw cause != null ? cause : e;
            }
            if (invoke != null) {
                try {
                    Object rawUid = Reflector.with(invoke).field("st_uid").get();
                    if (rawUid instanceof Integer) {
                        int origUid = (Integer) rawUid;
                        if (origUid == CloneSpaceCore.getHostUid()) {
                            Reflector.with(invoke).field("st_uid").set(getFakeUid(origUid));
                        }
                    }
                } catch (Throwable ignored) {
                }
            }
            return invoke;
        }
    }

    @ProxyMethod("readlink")
    public static class readlink extends MethodHook {

        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            Object result;
            try {
                result = method.invoke(who, args);
            } catch (Throwable e) {
                Throwable cause = e.getCause();
                throw cause != null ? cause : e;
            }
            if (result instanceof String) {
                return IOCore.get().reverseRedirectPath((String) result);
            }
            return result;
        }
    }

    private static int getFakeUid(int callUid) {
        if (callUid >= 0 && callUid < Process.FIRST_APPLICATION_UID)
            return callUid;

        if (BActivityThread.isThreadInit() && BActivityThread.currentActivityThread().isInit()) {
            return BActivityThread.getBAppId();
        } else {
            return CloneSpaceCore.getHostUid();
        }
    }
}
