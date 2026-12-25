package com.silospace.engine.fake.service;

import android.content.Context;
import android.os.IBinder;
import android.telephony.TelephonyManager;
import android.util.Log;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.List;

import black.android.os.BRServiceManager;
import black.com.android.internal.telephony.BRITelephonyStub;
import com.silospace.engine.app.BActivityThread;
import com.silospace.engine.entity.location.BCell;
import com.silospace.engine.fake.frameworks.BLocationManager;
import com.silospace.engine.fake.hook.BinderInvocationStub;
import com.silospace.engine.fake.hook.MethodHook;
import com.silospace.engine.fake.hook.ProxyMethod;
import com.silospace.engine.core.device.DeviceProfile;
import com.silospace.engine.core.device.DeviceProfileManager;
import com.silospace.engine.utils.MethodParameterUtils;
import com.silospace.engine.utils.Slog;


public class ITelephonyManagerProxy extends BinderInvocationStub {
    public static final String TAG = "ITelephonyManagerProxy";

    public ITelephonyManagerProxy() {
        super(BRServiceManager.get().getService(Context.TELEPHONY_SERVICE));
    }

    @Override
    protected Object getWho() {
        IBinder telephony = BRServiceManager.get().getService(Context.TELEPHONY_SERVICE);
        return BRITelephonyStub.get().asInterface(telephony);
    }

    @Override
    protected void inject(Object baseInvocation, Object proxyInvocation) {
        replaceSystemService(Context.TELEPHONY_SERVICE);
    }

    @Override
    public boolean isBadEnv() {
        return false;
    }

    // Cellular5gDetector (GMS) probes telephony methods we do not hook
    // individually; those fell through invokeBaseRaw with the guest
    // package name and real telephony rejected them (package/uid
    // mismatch), spamming E/Cellular5gDetector. Rewrite guest-package
    // args to host for every method, and fail soft on denial with a
    // type-appropriate default instead of throwing into the guest.
    @Override
    public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
        MethodParameterUtils.replaceGuestPkg(args);
        try {
            return guardReturn(method, super.invoke(proxy, method, args), "ITelephonyManagerProxy.invoke");
        } catch (Throwable t) {
            Throwable cause = t;
            while (cause instanceof InvocationTargetException && cause.getCause() != null) {
                cause = cause.getCause();
            }
            if (cause instanceof SecurityException
                    || cause instanceof IllegalArgumentException) {
                Slog.w(TAG, method.getName() + " denied by system, returning default");
                return guardReturn(method, defaultValue(method), "ITelephonyManagerProxy.catchDefault");
            }
            throw cause;
        }
    }



    @ProxyMethod("getDeviceId")
    public static class GetDeviceId extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return DeviceProfileManager.current().imei;
        }
    }

    @ProxyMethod("getImeiForSlot")
    public static class getImeiForSlot extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            DeviceProfile profile = DeviceProfileManager.current();
            if (args != null) {
                for (Object arg : args) {
                    if (arg instanceof Integer && (Integer) arg == 1) {
                        return profile.imei2;
                    }
                }
            }
            return profile.imei;
        }
    }

    @ProxyMethod("getImei")
    public static class GetImei extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return DeviceProfileManager.current().imei;
        }
    }

    @ProxyMethod("getMeidForSlot")
    public static class GetMeidForSlot extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {


            return DeviceProfileManager.current().imei;
        }
    }

    @ProxyMethod("isUserDataEnabled")
    public static class IsUserDataEnabled extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return true;
        }
    }


    @ProxyMethod("getLine1NumberForDisplay")
    public static class getLine1NumberForDisplay extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            String num = DeviceProfileManager.current().phoneNumber;
            return (num != null && !num.isEmpty()) ? num : null;
        }
    }

    @ProxyMethod("getSimCountryIso")
    public static class GetSimCountryIso extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            String iso = DeviceProfileManager.current().simCountryIso;
            return (iso != null && !iso.isEmpty()) ? iso : "cn";
        }
    }

    @ProxyMethod("getSimCountryIsoForPhone")
    public static class GetSimCountryIsoForPhone extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            String iso = DeviceProfileManager.current().simCountryIso;
            return (iso != null && !iso.isEmpty()) ? iso : "cn";
        }
    }

    @ProxyMethod("getNetworkCountryIso")
    public static class GetNetworkCountryIso extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            String iso = DeviceProfileManager.current().simCountryIso;
            return (iso != null && !iso.isEmpty()) ? iso : "cn";
        }
    }

    @ProxyMethod("getNetworkCountryIsoForPhone")
    public static class GetNetworkCountryIsoForPhone extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            String iso = DeviceProfileManager.current().simCountryIso;
            return (iso != null && !iso.isEmpty()) ? iso : "cn";
        }
    }

    @ProxyMethod("getSubscriberId")
    public static class GetSubscriberId extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return DeviceProfileManager.current().imsi;
        }
    }

    @ProxyMethod("getSimSerialNumber")
    public static class GetSimSerialNumber extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return DeviceProfileManager.current().simSerial;
        }
    }

    @ProxyMethod("getNetworkOperatorName")
    public static class GetNetworkOperatorName extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return DeviceProfileManager.current().operatorName;
        }
    }

    @ProxyMethod("getSimOperator")
    public static class GetSimOperator extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return DeviceProfileManager.current().operatorNumeric;
        }
    }

    @ProxyMethod("getSimOperatorName")
    public static class GetSimOperatorName extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return DeviceProfileManager.current().operatorName;
        }
    }

    @ProxyMethod("getDeviceIdWithFeature")
    public static class GetDeviceIdWithFeature extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return DeviceProfileManager.current().imei;
        }
    }

    @ProxyMethod("getCellLocation")
    public static class GetCellLocation extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            if (BLocationManager.isFakeLocationEnable()) {
                return null;
            }
            return method.invoke(who, args);
        }
    }

    @ProxyMethod("getAllCellInfo")
    public static class GetAllCellInfo extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            if (BLocationManager.isFakeLocationEnable()) {
                return new java.util.ArrayList<>();
            }
            try {
                return method.invoke(who, args);
            } catch (Throwable e) {
                return null;
            }
        }
    }

    @ProxyMethod("getNetworkOperator")
    public static class GetNetworkOperator extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return DeviceProfileManager.current().operatorNumeric;
        }
    }

    @ProxyMethod("getNetworkTypeForSubscriber")
    public static class GetNetworkTypeForSubscriber extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            try {
                return method.invoke(who, args);
            } catch (Throwable e) {
                return 0;
            }
        }
    }

    // GMS Cellular5gDetector probes these with the guest package name;
    // real telephony rejects it (package/uid mismatch) and the exception
    // spams GMS logs. Fail soft with unknown/empty state.
    @ProxyMethod("getDataNetworkTypeForSubscriber")
    public static class GetDataNetworkTypeForSubscriber extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            try {
                return method.invoke(who, args);
            } catch (Throwable e) {
                return 0; // TelephonyManager.NETWORK_TYPE_UNKNOWN
            }
        }
    }

    @ProxyMethod("getServiceStateForSubscriber")
    public static class GetServiceStateForSubscriber extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            try {
                return method.invoke(who, args);
            } catch (Throwable e) {
                return new android.telephony.ServiceState();
            }
        }
    }

    @ProxyMethod("getNeighboringCellInfo")
    public static class GetNeighboringCellInfo extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            if (BLocationManager.isFakeLocationEnable()) {
                return new java.util.ArrayList<>();
            }
            return method.invoke(who, args);
        }
    }

    private static Object defaultValue(Method method) {
        Class<?> type = method.getReturnType();
        if (type == void.class || type == Void.class) {
            return null;
        }
        if (type == boolean.class) {
            return false;
        }
        if (type == int.class) {
            return 0;
        }
        if (type == long.class) {
            return 0L;
        }
        if (List.class.isAssignableFrom(type)) {
            return new java.util.ArrayList<>();
        }
        if (type == android.telephony.ServiceState.class) {
            return new android.telephony.ServiceState();
        }
        return null;
    }
}
