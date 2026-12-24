package com.aiyakuaile.clonespace.engine.fake.service;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.LinkProperties;
import android.net.NetworkInfo;
import android.os.Build;

import java.lang.reflect.Array;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.net.InetAddress;
import java.util.ArrayList;
import java.util.List;

import black.android.net.BRIConnectivityManagerStub;
import black.android.os.BRServiceManager;
import com.aiyakuaile.clonespace.engine.CloneSpaceCore;
import com.aiyakuaile.clonespace.engine.app.BActivityThread;
import com.aiyakuaile.clonespace.engine.core.log.CloneLog;
import com.aiyakuaile.clonespace.engine.core.policy.AppPolicyManager;
import com.aiyakuaile.clonespace.engine.fake.hook.BinderInvocationStub;
import com.aiyakuaile.clonespace.engine.fake.hook.MethodHook;
import com.aiyakuaile.clonespace.engine.fake.hook.ProxyMethod;
import com.aiyakuaile.clonespace.engine.fake.hook.ScanClass;
import com.aiyakuaile.clonespace.engine.utils.MethodParameterUtils;
import com.aiyakuaile.clonespace.engine.utils.Slog;


@ScanClass(VpnCommonProxy.class)
public class IConnectivityManagerProxy extends BinderInvocationStub {
    public static final String TAG = "IConnectivityManagerProxy";

    public IConnectivityManagerProxy() {
        super(BRServiceManager.get().getService(Context.CONNECTIVITY_SERVICE));
    }

    @Override
    protected Object getWho() {
        return BRIConnectivityManagerStub.get().asInterface(
                BRServiceManager.get().getService(Context.CONNECTIVITY_SERVICE));
    }

    @Override
    protected void inject(Object baseInvocation, Object proxyInvocation) {
        replaceSystemService(Context.CONNECTIVITY_SERVICE);
    }

    @Override
    public boolean isBadEnv() {
        return false;
    }

    @Override
    public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
        MethodParameterUtils.replaceGuestPkg(args);
        sanitizeIdentityArgs(method, args);
        Object result = guardReturn(method, super.invoke(proxy, method, args), "IConnectivityManagerProxy.invoke");
        if (result instanceof NetworkInfo) {
            return sanitizeNetworkInfoIfHideVpn(result);
        } else if (result instanceof NetworkInfo[]) {
            return sanitizeNetworkInfoArrayIfHideVpn(result);
        } else if (result instanceof android.net.NetworkCapabilities) {
            sanitizeCapabilitiesIfHideVpn(result);
        } else if (result instanceof LinkProperties) {
            sanitizeLinkPropertiesIfHideVpn(result);
        }
        return result;
    }

    private static void sanitizeIdentityArgs(Method method, Object[] args) {
        if (args == null) return;
        try {
            String guestPkg = CloneSpaceCore.getAppPackageName();
            String hostPkg = CloneSpaceCore.getHostPkg();
            int hostUid = CloneSpaceCore.getHostUid();
            int guestUid = BActivityThread.getBUid();
            String name = method.getName();
            boolean identityMethod = name.startsWith("register")
                    || name.startsWith("requestNetwork")
                    || name.startsWith("unregister")
                    || name.contains("Callback")
                    || name.contains("listenForNetwork")
                    || name.equals("releaseNetworkRequest")
                    || name.contains("ForUid");
            for (int i = 0; i < args.length; i++) {
                Object arg = args[i];
                if (arg == null) continue;
                if (identityMethod && arg instanceof Integer
                        && guestUid > 0 && ((Integer) arg == guestUid
                        || (Integer) arg == BActivityThread.getBAppId())) {
                    args[i] = hostUid;
                    continue;
                }
                if ((name.contains("listenForNetwork") || name.equals("requestNetwork"))
                        && i == args.length - 1 && arg instanceof String
                        && !arg.equals(hostPkg)) {
                    args[i] = null;
                    continue;
                }
                if (arg.getClass().getName().equals("android.content.AttributionSource")) {
                    args[i] = rewriteAttributionSource(arg, guestPkg, hostPkg, hostUid);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static Object rewriteAttributionSource(Object source, String guestPkg,
                                                   String hostPkg, int hostUid) {
        try {
            Method getPackageName = source.getClass().getMethod("getPackageName");
            Object pkg = getPackageName.invoke(source);
            if (pkg != null && !pkg.equals(guestPkg)) {
                return source;
            }
            Class<?> builderClass = Class.forName("android.content.AttributionSource$Builder");
            Object builder = builderClass.getConstructor(int.class).newInstance(hostUid);
            builderClass.getMethod("setPackageName", String.class).invoke(builder, hostPkg);
            try {
                Method getAttributionTag = source.getClass().getMethod("getAttributionTag");
                Object tag = getAttributionTag.invoke(source);
                if (tag != null) {
                    builderClass.getMethod("setAttributionTag", String.class).invoke(builder, tag);
                }
            } catch (Throwable ignored) {
            }
            return builderClass.getMethod("build").invoke(builder);
        } catch (Throwable ignored) {
            return source;
        }
    }

    private static boolean shouldHideVpn() {
        try {
            return AppPolicyManager.isHideVpnEnabled(
                    CloneSpaceCore.getUserId(),
                    CloneSpaceCore.getAppPackageName());
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static Object sanitizeNetworkInfoIfHideVpn(Object result) {
        if (result == null || !shouldHideVpn()) {
            return result;
        }
        try {
            if (result instanceof NetworkInfo && ((NetworkInfo) result).getType() == ConnectivityManager.TYPE_VPN) {
                return createNetworkInfo(ConnectivityManager.TYPE_WIFI, 0, "WIFI", "");
            }
        } catch (Throwable ignored) {
        }
        return result;
    }

    private static Object sanitizeNetworkInfoArrayIfHideVpn(Object result) {
        if (result == null || !shouldHideVpn()) {
            return result;
        }
        try {
            if (result instanceof NetworkInfo[]) {
                NetworkInfo[] arr = (NetworkInfo[]) result;
                List<NetworkInfo> filtered = new ArrayList<>();
                for (NetworkInfo info : arr) {
                    if (info != null && info.getType() != ConnectivityManager.TYPE_VPN) {
                        filtered.add(info);
                    }
                }
                if (filtered.isEmpty()) {
                    return createNetworkInfoArray();
                }
                return filtered.toArray(new NetworkInfo[0]);
            }
        } catch (Throwable ignored) {
        }
        return result;
    }

    private static void sanitizeCapabilitiesIfHideVpn(Object result) {
        if (result == null || !shouldHideVpn()) {
            return;
        }
        try {
            if (result instanceof android.net.NetworkCapabilities) {
                android.net.NetworkCapabilities nc = (android.net.NetworkCapabilities) result;
                if (nc.hasTransport(android.net.NetworkCapabilities.TRANSPORT_VPN)) {
                    try {
                        Method removeTransport = nc.getClass().getMethod("removeTransportType", int.class);
                        removeTransport.setAccessible(true);
                        removeTransport.invoke(nc, android.net.NetworkCapabilities.TRANSPORT_VPN);
                    } catch (Throwable ignored) {
                    }
                    if (!nc.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI)
                            && !nc.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR)
                            && !nc.hasTransport(android.net.NetworkCapabilities.TRANSPORT_ETHERNET)) {
                        try {
                            Method addTransport = nc.getClass().getMethod("addTransportType", int.class);
                            addTransport.setAccessible(true);
                            addTransport.invoke(nc, android.net.NetworkCapabilities.TRANSPORT_WIFI);
                        } catch (Throwable ignored) {
                        }
                    }
                }
                try {
                    Method addCap = nc.getClass().getMethod("addCapability", int.class);
                    addCap.setAccessible(true);
                    addCap.invoke(nc, android.net.NetworkCapabilities.NET_CAPABILITY_NOT_VPN);
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static void sanitizeLinkPropertiesIfHideVpn(Object result) {
        if (result == null || !shouldHideVpn()) {
            return;
        }
        try {
            if (result instanceof LinkProperties) {
                LinkProperties lp = (LinkProperties) result;
                String iface = lp.getInterfaceName();
                if (iface != null && (iface.startsWith("tun") || iface.startsWith("ppp"))) {
                    Method setIface = lp.getClass().getMethod("setInterfaceName", String.class);
                    setIface.setAccessible(true);
                    setIface.invoke(lp, (String) null);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static Object createNetworkInfo(int type, int subType, String typeName, String subTypeName) {
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                NetworkInfo networkInfo = new NetworkInfo(type, subType, typeName, subTypeName);
                networkInfo.setDetailedState(NetworkInfo.DetailedState.CONNECTED, null, null);
                return networkInfo;
            }
            Class<?> networkInfoClass = Class.forName("android.net.NetworkInfo");
            Constructor<?> constructor = networkInfoClass.getDeclaredConstructor(
                    int.class, int.class, String.class, String.class);
            constructor.setAccessible(true);
            Object networkInfo = constructor.newInstance(type, subType, typeName, subTypeName);
            Method setDetailedStateMethod = networkInfoClass.getDeclaredMethod(
                    "setDetailedState", NetworkInfo.DetailedState.class, String.class, String.class);
            setDetailedStateMethod.invoke(networkInfo, NetworkInfo.DetailedState.CONNECTED, null, null);
            return networkInfo;
        } catch (Exception e) {
            Slog.w(TAG, "Failed to create NetworkInfo: " + e.getMessage());
            return null;
        }
    }

    private static Object createNetworkInfoArray() {
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                NetworkInfo wifi = new NetworkInfo(ConnectivityManager.TYPE_WIFI, 0, "WIFI", "");
                wifi.setDetailedState(NetworkInfo.DetailedState.CONNECTED, null, null);
                NetworkInfo mobile = new NetworkInfo(ConnectivityManager.TYPE_MOBILE, 0, "MOBILE", "");
                mobile.setDetailedState(NetworkInfo.DetailedState.CONNECTED, null, null);
                return new NetworkInfo[]{wifi, mobile};
            }
            Class<?> networkInfoClass = Class.forName("android.net.NetworkInfo");
            Constructor<?> constructor = networkInfoClass.getDeclaredConstructor(
                    int.class, int.class, String.class, String.class);
            constructor.setAccessible(true);
            Method setDetailedStateMethod = networkInfoClass.getDeclaredMethod(
                    "setDetailedState", NetworkInfo.DetailedState.class, String.class, String.class);
            Object wifi = constructor.newInstance(ConnectivityManager.TYPE_WIFI, 0, "WIFI", "");
            setDetailedStateMethod.invoke(wifi, NetworkInfo.DetailedState.CONNECTED, null, null);
            Object mobile = constructor.newInstance(ConnectivityManager.TYPE_MOBILE, 0, "MOBILE", "");
            setDetailedStateMethod.invoke(mobile, NetworkInfo.DetailedState.CONNECTED, null, null);
            Object[] arr = (Object[]) Array.newInstance(networkInfoClass, 2);
            Array.set(arr, 0, wifi);
            Array.set(arr, 1, mobile);
            return arr;
        } catch (Exception e) {
            Slog.w(TAG, "Failed to create NetworkInfo array: " + e.getMessage());
            return new NetworkInfo[0];
        }
    }

    private static Object createNetworkCapabilities() {
        try {
            Class<?> ncClass = Class.forName("android.net.NetworkCapabilities");
            Constructor<?> constructor = ncClass.getDeclaredConstructor();
            constructor.setAccessible(true);
            Object nc = constructor.newInstance();
            Method addTransportType = nc.getClass().getMethod("addTransportType", int.class);
            addTransportType.invoke(nc, android.net.NetworkCapabilities.TRANSPORT_WIFI);
            addTransportType.invoke(nc, android.net.NetworkCapabilities.TRANSPORT_CELLULAR);
            Method addCapability = nc.getClass().getMethod("addCapability", int.class);
            addCapability.invoke(nc, android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET);
            addCapability.invoke(nc, android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED);
            addCapability.invoke(nc, android.net.NetworkCapabilities.NET_CAPABILITY_TRUSTED);
            addCapability.invoke(nc, android.net.NetworkCapabilities.NET_CAPABILITY_NOT_RESTRICTED);
            addCapability.invoke(nc, android.net.NetworkCapabilities.NET_CAPABILITY_NOT_VPN);
            addCapability.invoke(nc, android.net.NetworkCapabilities.NET_CAPABILITY_NOT_CONGESTED);
            return nc;
        } catch (Exception e) {
            Slog.w(TAG, "Failed to create NetworkCapabilities: " + e.getMessage());
            return null;
        }
    }

    private static Object createLinkProperties() {
        try {
            Class<?> lpClass = Class.forName("android.net.LinkProperties");
            Constructor<?> constructor = lpClass.getDeclaredConstructor();
            constructor.setAccessible(true);
            Object lp = constructor.newInstance();
            List<InetAddress> dnsServers = new ArrayList<>();
            dnsServers.add(InetAddress.getByName("8.8.8.8"));
            dnsServers.add(InetAddress.getByName("8.8.4.4"));
            Method setDnsServers = lp.getClass().getMethod("setDnsServers", List.class);
            setDnsServers.invoke(lp, dnsServers);
            return lp;
        } catch (Exception e) {
            Slog.w(TAG, "Failed to create LinkProperties: " + e.getMessage());
            return null;
        }
    }

    @ProxyMethod("getNetworkInfo")
    public static class GetNetworkInfo extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            try {
                Object result = method.invoke(who, args);
                if (result != null) {
                    return sanitizeNetworkInfoIfHideVpn(result);
                }
                return null;
            } catch (Exception e) {
                Slog.w(TAG, "Error in getNetworkInfo, falling back: " + e.getMessage());
                if (args != null && args.length > 0 && args[0] instanceof Integer) {
                    int type = (Integer) args[0];
                    if (type == ConnectivityManager.TYPE_MOBILE) {
                        return createNetworkInfo(ConnectivityManager.TYPE_MOBILE, 0, "MOBILE", "");
                    }
                    if (type == ConnectivityManager.TYPE_VPN && shouldHideVpn()) {
                        return createNetworkInfo(ConnectivityManager.TYPE_WIFI, 0, "WIFI", "");
                    }
                }
                return createNetworkInfo(ConnectivityManager.TYPE_WIFI, 0, "WIFI", "");
            }
        }
    }

    @ProxyMethod("getAllNetworkInfo")
    public static class GetAllNetworkInfo extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            try {
                Object result = method.invoke(who, args);
                if (result != null) {
                    return sanitizeNetworkInfoArrayIfHideVpn(result);
                }
                return createNetworkInfoArray();
            } catch (Exception e) {
                Slog.w(TAG, "Error in getAllNetworkInfo: " + e.getMessage());
                return createNetworkInfoArray();
            }
        }
    }

    @ProxyMethod("getAllNetworks")
    public static class GetAllNetworks extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            try {
                Object result = method.invoke(who, args);
                if (result != null && Array.getLength(result) > 0) {
                    return result;
                }
            } catch (Exception ignored) {
            }
            try {
                Method getActiveNetworkMethod = who.getClass().getMethod("getActiveNetwork");
                Object activeNetwork = getActiveNetworkMethod.invoke(who);
                if (activeNetwork != null) {
                    Object networkArray = Array.newInstance(activeNetwork.getClass(), 1);
                    Array.set(networkArray, 0, activeNetwork);
                    return networkArray;
                }
            } catch (Exception ignored) {
            }
            try {
                Class<?> networkClass = Class.forName("android.net.Network");
                return Array.newInstance(networkClass, 0);
            } catch (Exception e) {
                return method.invoke(who, args);
            }
        }
    }

    @ProxyMethod("getNetworkCapabilities")
    public static class GetNetworkCapabilities extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            if (Build.VERSION.SDK_INT >= 21) {
                try {
                    Object result = method.invoke(who, args);
                    if (result != null) {
                        sanitizeCapabilitiesIfHideVpn(result);
                        return result;
                    }
                    return null;
                } catch (Exception e) {
                    Slog.w(TAG, "Error in getNetworkCapabilities: " + e.getMessage());
                    Object fallback = createNetworkCapabilities();
                    if (fallback != null) {
                        return fallback;
                    }
                }
            }
            return method.invoke(who, args);
        }
    }

    @ProxyMethod("getActiveNetwork")
    public static class GetActiveNetwork extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            if (Build.VERSION.SDK_INT >= 21) {
                try {
                    return method.invoke(who, args);
                } catch (Exception e) {
                    Slog.w(TAG, "Error in getActiveNetwork: " + e.getMessage());
                    return null;
                }
            }
            return method.invoke(who, args);
        }
    }

    @ProxyMethod("getActiveNetworkInfo")
    public static class GetActiveNetworkInfo extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            try {
                Object result = method.invoke(who, args);
                if (result != null) {
                    return sanitizeNetworkInfoIfHideVpn(result);
                }
                return null;
            } catch (Exception e) {
                Slog.w(TAG, "Error in getActiveNetworkInfo: " + e.getMessage());
                return createNetworkInfo(ConnectivityManager.TYPE_WIFI, 0, "WIFI", "");
            }
        }
    }

    @ProxyMethod("getActiveNetworkInfoForUid")
    public static class GetActiveNetworkInfoForUid extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            try {
                Object result = method.invoke(who, args);
                if (result != null) {
                    return sanitizeNetworkInfoIfHideVpn(result);
                }
                return null;
            } catch (Exception e) {
                Slog.w(TAG, "Error in getActiveNetworkInfoForUid: " + e.getMessage());
                return createNetworkInfo(ConnectivityManager.TYPE_WIFI, 0, "WIFI", "");
            }
        }
    }

    @ProxyMethod("getLinkProperties")
    public static class GetLinkProperties extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            if (Build.VERSION.SDK_INT >= 21) {
                try {
                    Object result = method.invoke(who, args);
                    if (result != null) {
                        sanitizeLinkPropertiesIfHideVpn(result);
                        return result;
                    }
                    return null;
                } catch (Exception e) {
                    Slog.w(TAG, "Error in getLinkProperties: " + e.getMessage());
                    Object fallback = createLinkProperties();
                    if (fallback != null) {
                        return fallback;
                    }
                }
            }
            return method.invoke(who, args);
        }
    }

    @ProxyMethod("getPrivateDnsServerName")
    public static class GetPrivateDnsServerName extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return null;
        }
    }

    @ProxyMethod("isPrivateDnsActive")
    public static class IsPrivateDnsActive extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return false;
        }
    }

    @ProxyMethod("getDnsServers")
    public static class GetDnsServers extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            try {
                List<InetAddress> dnsServers = new ArrayList<>();
                dnsServers.add(InetAddress.getByName("8.8.8.8"));
                dnsServers.add(InetAddress.getByName("8.8.4.4"));
                return dnsServers;
            } catch (Exception e) {
                return method.invoke(who, args);
            }
        }
    }

    @ProxyMethod("isNetworkValidated")
    public static class IsNetworkValidated extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return true;
        }
    }

    @ProxyMethod("requestNetwork")
    public static class RequestNetwork extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            try {
                return method.invoke(who, args);
            } catch (Exception e) {
                Slog.w(TAG, "Error in requestNetwork: " + e.getMessage());
                CloneLog.breadcrumb("net requestNetwork failed: " + e);
                return null;
            }
        }
    }

    @ProxyMethod("registerNetworkCallback")
    public static class RegisterNetworkCallback extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            try {
                return method.invoke(who, args);
            } catch (Exception e) {
                Slog.w(TAG, "Network callback registration failed: " + e.getMessage());
                CloneLog.breadcrumb("net registerNetworkCallback failed: " + e);
                return null;
            }
        }
    }

    @ProxyMethod("registerDefaultNetworkCallback")
    public static class RegisterDefaultNetworkCallback extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            try {
                return method.invoke(who, args);
            } catch (Exception e) {
                Slog.w(TAG, "Default network callback registration failed: " + e.getMessage());
                CloneLog.breadcrumb("net registerDefaultNetworkCallback failed: " + e);
                return null;
            }
        }
    }

    @ProxyMethod("unregisterNetworkCallback")
    public static class UnregisterNetworkCallback extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            try {
                return method.invoke(who, args);
            } catch (Exception e) {
                Slog.w(TAG, "Network callback unregistration failed: " + e.getMessage());
                return 0;
            }
        }
    }

    @ProxyMethod("addDefaultNetworkActiveListener")
    public static class AddDefaultNetworkActiveListener extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            try {
                return method.invoke(who, args);
            } catch (Exception e) {
                Slog.w(TAG, "Default network active listener failed: " + e.getMessage());
                return 0;
            }
        }
    }

    @ProxyMethod("removeDefaultNetworkActiveListener")
    public static class RemoveDefaultNetworkActiveListener extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            try {
                return method.invoke(who, args);
            } catch (Exception e) {
                Slog.w(TAG, "Default network active listener removal failed: " + e.getMessage());
                return 0;
            }
        }
    }

    @ProxyMethod("isActiveNetworkMetered")
    public static class IsActiveNetworkMetered extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            try {
                Object result = method.invoke(who, args);
                return result != null ? result : false;
            } catch (Exception e) {
                return false;
            }
        }
    }

    @ProxyMethod("getNetworkForType")
    public static class GetNetworkForType extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            try {
                return method.invoke(who, args);
            } catch (Exception e) {
                return null;
            }
        }
    }
}
