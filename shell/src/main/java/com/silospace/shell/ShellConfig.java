package com.silospace.shell;

import android.content.Context;
import android.util.Log;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;

/**
 * Per-clone configuration baked into the generated shell APK as
 * {@code assets/shell_config.json} by the host at generation time.
 * The template ships an empty config; a shell without a target package
 * only shows an explanatory message.
 */
final class ShellConfig {

    private static final String TAG = "ShellConfig";
    static final String ASSET_NAME = "shell_config.json";

    final String origPackage;
    final int spaceUserId;
    final String label;
    final boolean hideRoot;
    final boolean disableFlagSecure;
    final boolean daemonEnable;

    private ShellConfig(
            String origPackage,
            int spaceUserId,
            String label,
            boolean hideRoot,
            boolean disableFlagSecure,
            boolean daemonEnable) {
        this.origPackage = origPackage;
        this.spaceUserId = spaceUserId;
        this.label = label;
        this.hideRoot = hideRoot;
        this.disableFlagSecure = disableFlagSecure;
        this.daemonEnable = daemonEnable;
    }

    boolean hasTarget() {
        return origPackage != null && !origPackage.isEmpty();
    }

    static ShellConfig load(Context context) {
        try (InputStream in = context.getAssets().open(ASSET_NAME)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
            }
            JSONObject json = new JSONObject(out.toString("UTF-8"));
            return new ShellConfig(
                    json.optString("origPackage", ""),
                    json.optInt("spaceUserId", 0),
                    json.optString("label", ""),
                    json.optBoolean("hideRoot", false),
                    json.optBoolean("disableFlagSecure", false),
                    json.optBoolean("daemonEnable", false));
        } catch (Exception e) {
            Log.e(TAG, "load shell config failed", e);
            return new ShellConfig("", 0, "", false, false, false);
        }
    }
}
