package com.aiyakuaile.clonespace.engine.utils;

import android.os.Build;
import android.util.Log;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Enumeration;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;


public class NativeUtils {
    public static final String TAG = "VirtualM";

    public static void copyNativeLib(File apk, File nativeLibDir) throws Exception {
        long startTime = System.currentTimeMillis();
        if (!nativeLibDir.exists()) {
            nativeLibDir.mkdirs();
        }
        Set<String> candidateAbis = new LinkedHashSet<>();
        if (Build.SUPPORTED_ABIS != null) {
            for (String abi : Build.SUPPORTED_ABIS) {
                if (abi != null && !abi.isEmpty()) {
                    candidateAbis.add(abi);
                }
            }
        }
        if (candidateAbis.isEmpty() && Build.CPU_ABI != null && !Build.CPU_ABI.isEmpty()) {
            candidateAbis.add(Build.CPU_ABI);
        }
        candidateAbis.add("armeabi");

        try (ZipFile zipfile = new ZipFile(apk.getAbsolutePath())) {
            for (String abi : candidateAbis) {
                if (findAndCopyNativeLib(zipfile, abi, nativeLibDir)) {
                    return;
                }
            }
        } finally {
            Log.d(TAG, "Done! +" + (System.currentTimeMillis() - startTime) + "ms");
        }
    }

    private static boolean findAndCopyNativeLib(ZipFile zipfile, String cpuArch, File nativeLibDir) throws Exception {
        Log.d(TAG, "Try to copy plugin's cpu arch: " + cpuArch);
        boolean findLib = false;
        boolean findSo = false;
        byte[] buffer = null;
        String libPrefix = "lib/" + cpuArch + "/";
        Enumeration<? extends ZipEntry> e = zipfile.entries();

        while (e.hasMoreElements()) {
            ZipEntry entry = e.nextElement();
            String entryName = entry.getName();
            if (!findLib && !entryName.startsWith("lib/")) {
                continue;
            }
            findLib = true;
            if (!entryName.endsWith(".so") || !entryName.startsWith(libPrefix)) {
                continue;
            }

            if (buffer == null) {
                findSo = true;
                Log.d(TAG, "Found plugin's cpu arch dir: " + cpuArch);
                buffer = new byte[8192];
            }

            String libName = entryName.substring(entryName.lastIndexOf('/') + 1);
            Log.d(TAG, "verify so " + libName);

            File libFile = new File(nativeLibDir, libName);
            if (libFile.exists() && libFile.length() == entry.getSize()) {
                Log.d(TAG, libName + " skip copy");
                continue;
            }

            File tmpFile = new File(nativeLibDir, libName + ".tmp");
            Log.d(TAG, "copy so " + entry.getName() + " of " + cpuArch);
            try {
                copySo(buffer, zipfile.getInputStream(entry), tmpFile);
                if (!tmpFile.renameTo(libFile)) {
                    if (libFile.exists()) {
                        libFile.delete();
                    }
                    if (!tmpFile.renameTo(libFile)) {
                        throw new IOException("Failed to move extracted library to " + libFile.getAbsolutePath());
                    }
                }
            } catch (IOException ioe) {
                tmpFile.delete();
                throw ioe;
            }
        }

        if (!findLib) {
            Log.d(TAG, "Fast skip all!");
            return true;
        }

        return findSo;
    }

    private static void copySo(byte[] buffer, InputStream input, File dest) throws IOException {
        try (InputStream rawIn = input;
             BufferedInputStream bufferedInput = new BufferedInputStream(rawIn);
             FileOutputStream fos = new FileOutputStream(dest);
             BufferedOutputStream bufferedOutput = new BufferedOutputStream(fos)) {
            int count;
            while ((count = bufferedInput.read(buffer)) > 0) {
                bufferedOutput.write(buffer, 0, count);
            }
            bufferedOutput.flush();
        }
    }
}
