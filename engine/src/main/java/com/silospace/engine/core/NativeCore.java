package com.silospace.engine.core;


import android.os.Binder;
import android.os.Process;
import android.util.Log;

import androidx.annotation.Keep;

import java.io.File;
import java.util.List;

import dalvik.system.DexFile;
import com.silospace.engine.CloneSpaceCore;
import com.silospace.engine.app.BActivityThread;
import com.silospace.engine.utils.compat.DexFileCompat;

import com.silospace.engine.core.system.JarManager;
import com.silospace.engine.utils.Slog;


public class NativeCore {
    public static final String TAG = "NativeCore";

    static {

        System.loadLibrary("silospace");
    }

    public static native void init(int apiLevel);

    public static native void enableIO();

    public static native void addIORule(String targetPath, String relocatePath);

    public static native void addIOReverseRule(String virtualPath, String realPath);

    public static native void addIOBlackRule(String path);

    public static native void hideXposed();

    public static native void setHideRoot(boolean enabled);

    public static native void setVirtualIdentity(int hostUid, int guestUid);

    public static native void setHostPackage(String hostPackage);

    public static native void setGuestProcessName(String processName);

    /** Replace the native system-property spoof table (guest processes only). */
    public static native void setSpoofedProperties(String[] keys, String[] values);

    public static native boolean disableHiddenApi();
    
    public static native boolean disableResourceLoading();

    private static final java.util.concurrent.ConcurrentHashMap<Integer, long[]> CALLING_UID_CACHE =
            new java.util.concurrent.ConcurrentHashMap<>();
    private static final ThreadLocal<Boolean> RESOLVING_CALLING_UID = new ThreadLocal<>();
    private static final java.util.Set<Integer> CALLING_UID_CRUMBED =
            java.util.Collections.synchronizedSet(new java.util.HashSet<Integer>());

    private static int resolveCallingBUidByPid() {
        try {
            if (Boolean.TRUE.equals(RESOLVING_CALLING_UID.get())) return -1;
            int callingPid = Binder.getCallingPid();
            if (callingPid <= 0) return -1;
            if (callingPid == Process.myPid()) {
                int own = BActivityThread.getBAppId();
                return own > 0 ? own : -1;
            }
            long now = System.currentTimeMillis();
            long[] cached = CALLING_UID_CACHE.get(callingPid);
            if (cached != null && now - cached[1] < 2000L) {
                return (int) cached[0];
            }
            RESOLVING_CALLING_UID.set(Boolean.TRUE);
            int buid;
            try {
                buid = CloneSpaceCore.getBPackageManager().getBUidByPid(callingPid);
            } finally {
                RESOLVING_CALLING_UID.remove();
            }
            CALLING_UID_CACHE.put(callingPid, new long[]{buid, now});
            if (buid > 0) {
                if (CALLING_UID_CRUMBED.add(callingPid)) {
                    try {
                        com.silospace.engine.core.log.CloneLog.breadcrumb(
                                "avail getCallingUid pid=" + callingPid + " -> virtual uid " + buid);
                    } catch (Throwable ignored) {
                    }
                }
            }
            return buid;
        } catch (Throwable t) {
            return -1;
        }
    }

    @Keep
    public static int getCallingUid(int origCallingUid) {
        try {
            if (origCallingUid > 0 && origCallingUid < Process.FIRST_APPLICATION_UID)
                return origCallingUid;

            if (origCallingUid > Process.LAST_APPLICATION_UID)
                return origCallingUid;

            if (origCallingUid == CloneSpaceCore.getHostUid()) {
                String appPackageName = CloneSpaceCore.getAppPackageName();
                if (appPackageName != null && appPackageName.equals("com.google.android.webview")) {
                    return Process.myUid();
                }

                if (appPackageName != null) {
                    int dynamic = resolveCallingBUidByPid();
                    if (dynamic > 0 && dynamic < Process.LAST_APPLICATION_UID) {
                        return dynamic;
                    }
                }

                try {
                    int callingBUid = CloneSpaceCore.getCallingBUid();
                    if (callingBUid > 0 && callingBUid < Process.LAST_APPLICATION_UID) {
                        return callingBUid;
                    }
                } catch (Exception e) {
                    Log.w(TAG, "Error getting calling BUid: " + e.getMessage());
                }

                try {
                    StackTraceElement[] stackTrace = Thread.currentThread().getStackTrace();
                    for (StackTraceElement element : stackTrace) {
                        String className = element.getClassName();
                        String methodName = element.getMethodName();
                        if ((className.contains("Settings") || className.contains("FeatureFlag")) &&
                            (methodName.contains("getString") || methodName.contains("getInt") ||
                             methodName.contains("getLong") || methodName.contains("getFloat"))) {
                            Log.d(TAG, "System settings access detected, using system UID to prevent mismatch");
                            return Process.SYSTEM_UID;
                        }
                    }
                } catch (Exception e) {
                    Log.w(TAG, "Error analyzing stack trace for UID resolution: " + e.getMessage());
                }

                return CloneSpaceCore.getHostUid();
            }
            return origCallingUid;
        } catch (Exception e) {
            Log.e(TAG, "Error in getCallingUid: " + e.getMessage());
            
            return Process.myUid();
        }
    }

    @Keep
    public static String redirectPath(String path) {
        return IOCore.get().redirectPath(path);
    }

    @Keep
    public static File redirectPath(File path) {
        return IOCore.get().redirectPath(path);
    }

    @Keep
    public static long[] loadEmptyDex() {
        try {
            File emptyJar = JarManager.getInstance().getEmptyJar();
            if (emptyJar == null) {
                Log.w(TAG, "Empty JAR not available, attempting sync initialization");
                JarManager.getInstance().initializeSync();
                emptyJar = JarManager.getInstance().getEmptyJar();
            }
            
            if (emptyJar == null || !emptyJar.exists()) {
                Log.e(TAG, "Empty JAR file not found or invalid");
                return new long[]{};
            }
            
            emptyJar.setReadOnly();
            DexFile dexFile = new DexFile(emptyJar);
            List<Long> cookies = DexFileCompat.getCookies(dexFile);
            long[] longs = new long[cookies.size()];
            for (int i = 0; i < cookies.size(); i++) {
                longs[i] = cookies.get(i);
            }
            Log.d(TAG, "Successfully loaded empty DEX with " + cookies.size() + " cookies");
            return longs;
        } catch (Exception e) {
            Log.e(TAG, "Failed to load empty DEX", e);
        }
        return new long[]{};
    }
    
    
    private static long[] createFallbackEmptyDex() {
        try {
            Slog.d(TAG, "Creating fallback empty DEX");
            
            
            
            byte[] emptyDexBytes = createMinimalDexBytes();
            
            
            File tempDexFile = File.createTempFile("fallback_empty", ".dex");
            tempDexFile.deleteOnExit();
            
            java.io.FileOutputStream fos = new java.io.FileOutputStream(tempDexFile);
            fos.write(emptyDexBytes);
            fos.close();
            tempDexFile.setReadOnly();
            
            DexFile dexFile = new DexFile(tempDexFile);
            List<Long> cookies = DexFileCompat.getCookies(dexFile);
            
            if (cookies != null && !cookies.isEmpty()) {
                long[] longs = new long[cookies.size()];
                for (int i = 0; i < cookies.size(); i++) {
                    longs[i] = cookies.get(i);
                }
                
                Slog.d(TAG, "Successfully created fallback empty DEX with " + cookies.size() + " cookies");
                return longs;
            }
            
        } catch (Exception e) {
            Slog.e(TAG, "Error creating fallback empty DEX: " + e.getMessage());
        }
        
        
        Slog.w(TAG, "Returning empty DEX array as last resort");
        return new long[]{};
    }
    
    
    private static byte[] createMinimalDexBytes() {
        
        
        
        
        
        byte[] dexHeader = {
            'd', 'e', 'x', '\n',  
            0x30, 0x33, 0x35, 0x00,  
            0x00, 0x00, 0x00, 0x00,  
            0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00,  
            0x00, 0x00, 0x00, 0x00,  
            0x70, 0x00, 0x00, 0x00,  
            0x00, 0x00, 0x00, 0x00,  
            0x00, 0x00, 0x00, 0x00,  
            0x00, 0x00, 0x00, 0x00,  
            0x00, 0x00, 0x00, 0x00,  
            0x00, 0x00, 0x00, 0x00,  
            0x00, 0x00, 0x00, 0x00,  
            0x00, 0x00, 0x00, 0x00,  
            0x00, 0x00, 0x00, 0x00,  
            0x00, 0x00, 0x00, 0x00,  
            0x00, 0x00, 0x00, 0x00,  
            0x00, 0x00, 0x00, 0x00,  
            0x00, 0x00, 0x00, 0x00,  
            0x00, 0x00, 0x00, 0x00,  
            0x00, 0x00, 0x00, 0x00,  
            0x00, 0x00, 0x00, 0x00,  
            0x00, 0x00, 0x00, 0x00,  
            0x00, 0x00, 0x00, 0x00,  
            0x00, 0x00, 0x00, 0x00   
        };
        
        return dexHeader;
    }
}
