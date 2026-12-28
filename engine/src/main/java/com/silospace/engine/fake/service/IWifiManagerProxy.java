package com.silospace.engine.fake.service;

import android.content.Context;
import android.net.wifi.WifiInfo;
import android.util.Log;

import java.lang.reflect.Method;

import black.android.net.wifi.BRIWifiManagerStub;
import black.android.net.wifi.BRWifiInfo;
import black.android.net.wifi.BRWifiSsid;
import black.android.os.BRServiceManager;
import com.silospace.engine.core.device.DeviceProfile;
import com.silospace.engine.core.device.DeviceProfileManager;
import com.silospace.engine.fake.hook.BinderInvocationStub;
import com.silospace.engine.fake.hook.MethodHook;
import com.silospace.engine.fake.hook.ProxyMethod;
import com.silospace.engine.fake.frameworks.BLocationManager;


public class IWifiManagerProxy extends BinderInvocationStub {
    public static final String TAG = "IWifiManagerProxy";

    public IWifiManagerProxy() {
        super(BRServiceManager.get().getService(Context.WIFI_SERVICE));
    }

    @Override
    protected Object getWho() {
        return BRIWifiManagerStub.get().asInterface(BRServiceManager.get().getService(Context.WIFI_SERVICE));
    }

    @Override
    protected void inject(Object baseInvocation, Object proxyInvocation) {
        replaceSystemService(Context.WIFI_SERVICE);
    }

    @Override
    public boolean isBadEnv() {
        return false;
    }

    @Override
    public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
        com.silospace.engine.utils.MethodParameterUtils.replaceGuestPkg(args);
        com.silospace.engine.utils.MethodParameterUtils.fixAttributionSources(args);
        try {
            return super.invoke(proxy, method, args);
        } catch (java.lang.reflect.InvocationTargetException e) {
            Throwable cause = e.getTargetException();
            if (cause instanceof SecurityException) {
                return defaultWifiValue(method.getReturnType());
            }
            throw cause != null ? cause : e;
        } catch (SecurityException e) {
            return defaultWifiValue(method.getReturnType());
        }
    }

    private static Object defaultWifiValue(Class<?> type) {
        if (type == boolean.class) return false;
        if (type == int.class) return 0;
        if (type == long.class) return 0L;
        if (java.util.List.class.isAssignableFrom(type)) return new java.util.ArrayList<>();
        return null;
    }

    @ProxyMethod("getScanResults")
    public static class GetScanResults extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            if (BLocationManager.isFakeLocationEnable()) {
                // Nearby APs would reveal the real location.
                return new java.util.ArrayList<>();
            }
            return method.invoke(who, args);
        }
    }

    @ProxyMethod("getConnectionInfo")
    public static class GetConnectionInfo extends MethodHook {
        
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            WifiInfo wifiInfo = (WifiInfo) method.invoke(who, args);
            if (wifiInfo != null) {
                DeviceProfile profile = DeviceProfileManager.current();
                try {
                    BRWifiInfo.get(wifiInfo)._set_mBSSID(profile.bssid());
                    BRWifiInfo.get(wifiInfo)._set_mMacAddress(profile.macAddress);
                    String ssid = profile.effectiveWifiSsid();
                    Object wifiSsid;
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                        wifiSsid = android.net.wifi.WifiSsid.fromBytes(
                                ssid.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                    } else {
                        wifiSsid = BRWifiSsid.get().createFromAsciiEncoded(ssid);
                    }
                    BRWifiInfo.get(wifiInfo)._set_mWifiSsid(wifiSsid);
                } catch (Throwable ignored) {
                }
            }
            return wifiInfo;
        }

        public static String intIP2StringIP(int ip) {
            return (ip & 0xFF) + "." +
                    ((ip >> 8) & 0xFF) + "." +
                    ((ip >> 16) & 0xFF) + "." +
                    (ip >> 24 & 0xFF);
        }

        public static int ip2Int(String ipString) {
            
            String[] ipSlices = ipString.split("\\.");
            int rs = 0;
            for (int i = 0; i < ipSlices.length; i++) {
                
                int intSlice = Integer.parseInt(ipSlices[i]) << 8 * i;
                
                rs = rs | intSlice;
            }
            return rs;
        }
    }
}
