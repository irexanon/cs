package com.silospace.engine.fake.service;


import java.lang.reflect.Method;

import black.android.os.BRIDeviceIdentifiersPolicyServiceStub;
import black.android.os.BRServiceManager;
import com.silospace.engine.CloneSpaceCore;
import com.silospace.engine.fake.hook.BinderInvocationStub;
import com.silospace.engine.fake.hook.MethodHook;
import com.silospace.engine.fake.hook.ProxyMethod;
import com.silospace.engine.utils.Md5Utils;


public class IDeviceIdentifiersPolicyProxy extends BinderInvocationStub {

    public IDeviceIdentifiersPolicyProxy() {
        super(BRServiceManager.get().getService("device_identifiers"));
    }

    @Override
    protected Object getWho() {
        return BRIDeviceIdentifiersPolicyServiceStub.get().asInterface(BRServiceManager.get().getService("device_identifiers"));
    }

    @Override
    protected void inject(Object baseInvocation, Object proxyInvocation) {
        replaceSystemService("device_identifiers");
    }

    @Override
    public boolean isBadEnv() {
        return false;
    }

    @ProxyMethod("getSerialForPackage")
    public static class GetSerialForPackage extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            try {
                String serial = com.silospace.engine.core.device.DeviceProfileManager.current().serial;
                if (serial != null && !serial.isEmpty()) {
                    return serial;
                }
            } catch (Throwable ignored) {
            }
            return Md5Utils.md5(CloneSpaceCore.getHostPkg());
        }
    }

    @ProxyMethod("getSerial")
    public static class GetSerial extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            try {
                String serial = com.silospace.engine.core.device.DeviceProfileManager.current().serial;
                if (serial != null && !serial.isEmpty()) {
                    return serial;
                }
            } catch (Throwable ignored) {
            }
            return Md5Utils.md5(CloneSpaceCore.getHostPkg());
        }
    }
}
