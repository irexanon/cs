package com.silospace.engine.proxy;

import java.util.Locale;

import com.silospace.engine.CloneSpaceCore;


public class ProxyManifest {
    public static final int FREE_COUNT = 50;

    public static boolean isProxy(String msg) {
        return getBindProvider().equals(msg) || msg.contains("proxy_content_provider_");
    }

    public static String getBindProvider() {
        return CloneSpaceCore.getHostPkg() + ".silospace.SystemCallProvider";
    }

    public static String getProxyAuthorities(int index) {
        return String.format(Locale.CHINA, "%s.proxy_content_provider_%d", CloneSpaceCore.getHostPkg(), index);
    }

    public static String getProxyPendingActivity(int index) {
        return String.format(Locale.CHINA, "com.silospace.engine.proxy.ProxyPendingActivity$P%d", index);
    }

    public static String getProxyActivity(int index) {
        return String.format(Locale.CHINA, "com.silospace.engine.proxy.ProxyActivity$P%d", index);
    }

    public static String TransparentProxyActivity(int index) {
        return String.format(Locale.CHINA, "com.silospace.engine.proxy.TransparentProxyActivity$P%d", index);
    }

    public static String getProxyService(int index) {
        return String.format(Locale.CHINA, "com.silospace.engine.proxy.ProxyService$P%d", index);
    }

    public static String getProxyJobService(int index) {
        return String.format(Locale.CHINA, "com.silospace.engine.proxy.ProxyJobService$P%d", index);
    }

    public static String getProxyFileProvider() {
        return CloneSpaceCore.getHostPkg() + ".silospace.FileProvider";
    }

    public static String getProxyReceiver() {
        return CloneSpaceCore.getHostPkg() + ".stub_receiver";
    }

    public static String getProcessName(int bPid) {
        return CloneSpaceCore.getHostPkg() + ":p" + bPid;
    }
}
