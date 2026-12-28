package com.silospace.engine.fake.service;

import java.lang.reflect.Method;

import black.android.telephony.BRTelephonyManager;
import com.silospace.engine.core.device.DeviceProfileManager;
import com.silospace.engine.fake.hook.ClassInvocationStub;
import com.silospace.engine.fake.hook.MethodHook;
import com.silospace.engine.fake.hook.ProxyMethod;
import com.silospace.engine.utils.MethodParameterUtils;


public class IPhoneSubInfoProxy extends ClassInvocationStub {
    public static final String TAG = "IPhoneSubInfoProxy";

    public IPhoneSubInfoProxy() {
        if (BRTelephonyManager.get()._check_sServiceHandleCacheEnabled() != null) {
            BRTelephonyManager.get()._set_sServiceHandleCacheEnabled(true);
        }
        if (BRTelephonyManager.get()._check_getSubscriberInfoService() != null) {
            BRTelephonyManager.get().getSubscriberInfoService();
        }
    }

    @Override
    protected Object getWho() {
        return BRTelephonyManager.get().sIPhoneSubInfo();
    }

    @Override
    protected void inject(Object baseInvocation, Object proxyInvocation) {
        BRTelephonyManager.get()._set_sIPhoneSubInfo(proxyInvocation);
    }

    @Override
    public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
        MethodParameterUtils.replaceFirstAppPkg(args);
        return guardReturn(method, super.invoke(proxy, method, args), "IPhoneSubInfoProxy.invoke");
    }

    @Override
    public boolean isBadEnv() {
        return false;
    }


    @ProxyMethod("getLine1NumberForSubscriber")
    public static class getLine1NumberForSubscriber extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            String phone = DeviceProfileManager.current().phoneNumber;
            return (phone != null && !phone.isEmpty()) ? phone : null;
        }
    }

    @ProxyMethod("getIccIdForSubscriber")
    public static class GetIccIdForSubscriber extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return DeviceProfileManager.current().iccid;
        }
    }

    @ProxyMethod("getDeviceIdForSubscriber")
    public static class GetDeviceIdForSubscriber extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return DeviceProfileManager.current().imei;
        }
    }

    @ProxyMethod("getSubscriberIdForSubscriber")
    public static class GetSubscriberIdForSubscriber extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return DeviceProfileManager.current().imsi;
        }
    }

    @ProxyMethod("getImeiForSubscriber")
    public static class GetImeiForSubscriber extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return DeviceProfileManager.current().imei;
        }
    }
}
