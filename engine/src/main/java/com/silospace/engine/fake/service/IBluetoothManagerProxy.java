package com.silospace.engine.fake.service;

import android.os.IBinder;
import android.os.IInterface;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

import black.android.os.BRServiceManager;
import com.silospace.engine.core.device.DeviceProfileManager;
import com.silospace.engine.fake.hook.BinderInvocationStub;
import com.silospace.engine.fake.hook.ClassInvocationStub;
import com.silospace.engine.utils.MethodParameterUtils;
import com.silospace.engine.utils.Slog;

/**
 * Proxies android.bluetooth.IBluetoothManager ("bluetooth_manager") to align
 * package/AttributionSource parameters with the host UID, provide a consistent
 * per-profile Bluetooth MAC for getAddress, wrap returned IBluetooth interfaces,
 * and guard against uncaught SecurityExceptions when clones probe Bluetooth state.
 */
public class IBluetoothManagerProxy extends BinderInvocationStub {
    private static final String TAG = "IBluetoothManagerProxy";
    private static final String SERVICE_NAME = "bluetooth_manager";

    public IBluetoothManagerProxy() {
        super(safeGetService());
    }

    private static IBinder safeGetService() {
        try {
            return BRServiceManager.get().getService(SERVICE_NAME);
        } catch (Throwable t) {
            Slog.w(TAG, "bluetooth_manager lookup failed, proxy disabled", t);
            return null;
        }
    }

    @Override
    protected Object getWho() {
        try {
            IBinder binder = BRServiceManager.get().getService(SERVICE_NAME);
            if (binder == null) {
                return null;
            }
            Class<?> stub = Class.forName("android.bluetooth.IBluetoothManager$Stub");
            Method asInterface = stub.getMethod("asInterface", IBinder.class);
            return asInterface.invoke(null, binder);
        } catch (Throwable t) {
            Slog.w(TAG, "IBluetoothManager unavailable, proxy disabled", t);
            return null;
        }
    }

    @Override
    protected void inject(Object baseInvocation, Object proxyInvocation) {
        replaceSystemService(SERVICE_NAME);
    }

    @Override
    public boolean isBadEnv() {
        return false;
    }

    private static String spoofedBluetoothAddress() {
        try {
            String btMac = DeviceProfileManager.current().bluetoothMac;
            if (btMac != null && !btMac.isEmpty()) {
                return btMac;
            }
            String wifiMac = DeviceProfileManager.current().macAddress;
            return (wifiMac != null && !wifiMac.isEmpty()) ? wifiMac : "02:00:00:00:00:00";
        } catch (Throwable ignored) {
            return "02:00:00:00:00:00";
        }
    }

    @Override
    public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
        String name = method.getName();
        if ("getAddress".equals(name)) {
            return spoofedBluetoothAddress();
        }
        MethodParameterUtils.replaceGuestPkg(args);
        MethodParameterUtils.fixAttributionSources(args);
        try {
            Object result = super.invoke(proxy, method, args);
            if (result instanceof IInterface && !(result instanceof Proxy)
                    && ("registerAdapter".equals(name) || "getBluetoothGatt".equals(name) || "getAdapter".equals(name))) {
                return wrapBluetoothSubInterface((IInterface) result);
            }
            return result;
        } catch (InvocationTargetException e) {
            Throwable cause = e.getTargetException();
            if (cause instanceof SecurityException) {
                Slog.w(TAG, "Suppressed SecurityException on bluetooth_manager." + name);
                return defaultValue(method.getReturnType());
            }
            throw cause != null ? cause : e;
        } catch (SecurityException e) {
            Slog.w(TAG, "Suppressed SecurityException on bluetooth_manager." + name);
            return defaultValue(method.getReturnType());
        }
    }

    private static IInterface wrapBluetoothSubInterface(final IInterface base) {
        try {
            Class<?>[] interfaces = MethodParameterUtils.getAllInterface(base.getClass());
            if (interfaces == null || interfaces.length == 0) {
                return base;
            }
            return (IInterface) Proxy.newProxyInstance(
                    base.getClass().getClassLoader(),
                    interfaces,
                    (proxy, method, args) -> {
                        String mName = method.getName();
                        if ("asBinder".equals(mName) && (args == null || args.length == 0)) {
                            return base.asBinder();
                        }
                        if ("getAddress".equals(mName)) {
                            return spoofedBluetoothAddress();
                        }
                        MethodParameterUtils.replaceGuestPkg(args);
                        MethodParameterUtils.fixAttributionSources(args);
                        try {
                            Object res = method.invoke(base, args);
                            return ClassInvocationStub.guardReturn(method, res, "IBluetoothSubProxy." + mName);
                        } catch (InvocationTargetException e) {
                            Throwable cause = e.getTargetException();
                            if (cause instanceof SecurityException) {
                                Slog.w(TAG, "Suppressed SecurityException on IBluetooth." + mName);
                                return ClassInvocationStub.guardReturn(
                                        method, defaultValue(method.getReturnType()), "IBluetoothSubProxy.sec");
                            }
                            throw cause != null ? cause : e;
                        } catch (SecurityException e) {
                            Slog.w(TAG, "Suppressed SecurityException on IBluetooth." + mName);
                            return ClassInvocationStub.guardReturn(
                                    method, defaultValue(method.getReturnType()), "IBluetoothSubProxy.sec");
                        }
                    });
        } catch (Throwable ignored) {
            return base;
        }
    }

    private static Object defaultValue(Class<?> type) {
        if (type == boolean.class) return false;
        if (type == int.class || type == short.class || type == byte.class) return 0;
        if (type == long.class) return 0L;
        if (type == float.class) return 0f;
        if (type == double.class) return 0d;
        if (type == char.class) return (char) 0;
        return null;
    }
}
