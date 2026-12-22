package com.aiyakuaile.clonespace.engine.fake.service;

import android.content.Context;
import android.os.Bundle;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import black.android.content.pm.BRUserInfo;
import black.android.os.BRIUserManagerStub;
import black.android.os.BRServiceManager;
import com.aiyakuaile.clonespace.engine.CloneSpaceCore;
import com.aiyakuaile.clonespace.engine.app.BActivityThread;
import com.aiyakuaile.clonespace.engine.fake.hook.BinderInvocationStub;
import com.aiyakuaile.clonespace.engine.fake.hook.MethodHook;
import com.aiyakuaile.clonespace.engine.fake.hook.ProxyMethod;
import com.aiyakuaile.clonespace.engine.fake.hook.ProxyMethods;


public class IUserManagerProxy extends BinderInvocationStub {
    public IUserManagerProxy() {
        super(BRServiceManager.get().getService(Context.USER_SERVICE));
    }

    @Override
    protected Object getWho() {
        return BRIUserManagerStub.get().asInterface(BRServiceManager.get().getService(Context.USER_SERVICE));
    }

    @Override
    protected void inject(Object baseInvocation, Object proxyInvocation) {
        replaceSystemService(Context.USER_SERVICE);
    }

    @Override
    public boolean isBadEnv() {
        return false;
    }

    // The real IUserManager AIDL method is getApplicationRestrictionsForUser
    // (String packageName, int userId); the old hook name never matched, so
    // GMS calling UserManager.getApplicationRestrictions() hit the real
    // service, which throws "Only system may: get application restrictions
    // for other user/app" because the guest package is not the calling uid's
    // package, FATAL-killing the GMS process. Answer locally with an empty
    // Bundle (no restrictions), same as an unrestricted app on a real device.
    @ProxyMethod("getApplicationRestrictionsForUser")
    public static class GetApplicationRestrictionsForUser extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return new Bundle();
        }
    }

    @ProxyMethod("getApplicationRestrictions")
    public static class GetApplicationRestrictions extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return new Bundle();
        }
    }

    // Same family: setters for another app/user are system-only too; swallow
    // them locally instead of letting SecurityException reach the guest.
    @ProxyMethod("setApplicationRestrictions")
    public static class SetApplicationRestrictions extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return null;
        }
    }

    @ProxyMethod("setApplicationRestrictionsForUser")
    public static class SetApplicationRestrictionsForUser extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return null;
        }
    }

    // User restrictions: try the real service first (host user state is the
    // closest truth), fail soft to unrestricted defaults on any rejection so
    // a proxy hook never crashes the guest.
    @ProxyMethod("getUserRestrictions")
    public static class GetUserRestrictions extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            try {
                Object result = method.invoke(who, args);
                return result != null ? result : new Bundle();
            } catch (Throwable e) {
                return new Bundle();
            }
        }
    }

    @ProxyMethod("hasUserRestriction")
    public static class HasUserRestriction extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            try {
                Object result = method.invoke(who, args);
                return result != null ? result : false;
            } catch (Throwable e) {
                return false;
            }
        }
    }

    @ProxyMethod("hasUserRestrictionOnAnyUser")
    public static class HasUserRestrictionOnAnyUser extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            try {
                Object result = method.invoke(who, args);
                return result != null ? result : false;
            } catch (Throwable e) {
                return false;
            }
        }
    }

    @ProxyMethod("getUserRestrictionSource")
    public static class GetUserRestrictionSource extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            try {
                Object result = method.invoke(who, args);
                return result != null ? result : 0;
            } catch (Throwable e) {
                return 0;
            }
        }
    }

    @ProxyMethod("getProfileParent")
    public static class GetProfileParent extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            Object cloneSpace = BRUserInfo.get()._new(BActivityThread.getUserId(), "CloneSpace", BRUserInfo.get().FLAG_PRIMARY());
            return cloneSpace;
        }
    }

    @ProxyMethod("getUsers")
    public static class getUsers extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return new ArrayList<>();
        }
    }

    // QUERY_USERS family: getUserInfo/getProfiles/getUserIds enforce
    // MANAGE_USERS/CREATE_USERS/QUERY_USERS on the real service; the host
    // holds none, so GMS/vending calling them FATAL-crashed (self-check
    // 2026-12-22). Answer locally with the single virtual user, same
    // shape as getUsers/getProfileParent above.
    private static Object primaryUserInfo() {
        return BRUserInfo.get()._new(BActivityThread.getUserId(), "CloneSpace",
                BRUserInfo.get().FLAG_PRIMARY());
    }

    @ProxyMethod("getUserInfo")
    public static class GetUserInfo extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return primaryUserInfo();
        }
    }

    @ProxyMethod("getProfiles")
    public static class GetProfiles extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            List<Object> profiles = new ArrayList<>();
            profiles.add(primaryUserInfo());
            return profiles;
        }
    }

    @ProxyMethod("getUserIds")
    public static class GetUserIds extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return new int[]{BActivityThread.getUserId()};
        }
    }

    @ProxyMethod("getProfileIdsWithDisabled")
    public static class GetProfileIdsWithDisabled extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return new int[]{BActivityThread.getUserId()};
        }
    }

    @ProxyMethods({"isUserRunning", "isUserUnlocked", "isUserUnlockingOrUnlocked",
            "isUserForeground", "isUserVisible"})
    public static class IsUserRunning extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return true;
        }
    }

    @ProxyMethod("getSerialNumberForUser")
    public static class GetSerialNumberForUser extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return (long) BActivityThread.getUserId();
        }
    }
}
