#include "AntiDetection.h"

#include <atomic>
#include <cstring>

namespace {

std::atomic<bool> g_hide_root{false};
std::atomic<bool> g_hide_xposed{false};

const char *const kRootPaths[] = {
    "/system/xbin/su",
    "/system/bin/su",
    "/sbin/su",
    "/su/bin/su",
    "/system/sd/xbin/su",
    "/system/bin/failsafe/su",
    "/system/app/Superuser.apk",
    "/system/app/SuperSU.apk",
    "/system/etc/init.d/99SuperSUDaemon",
    "/system/xbin/daemonsu",
    "/system/xbin/sugote",
    "/system/bin/sugote-mksh",
    "/system/xbin/sugote-mksh",
    "/data/local/xbin/su",
    "/data/local/bin/su",
    "/data/local/tmp/su",
    "/data/local/su",
    "/system/bin/magisk",
    "/system/xbin/magisk",
    "/sbin/magisk",
    "/data/adb/magisk",
    "/data/adb/modules",
    "/data/adb/ksu",
    "/data/adb/ap",
    "/debug_ramdisk/.magisk",
    nullptr
};

const char *const kXposedAndVirtualPaths[] = {
    "/system/xposed.prop",
    "/system/framework/XposedBridge.jar",
    "/data/data/de.robv.android.xposed.installer",
    "/data/data/org.meowcat.edxposed.manager",
    "/data/data/top.canyie.dreamland.manager",
    "/data/adb/lspd",
    "/data/data/org.lsposed.manager",
    "/data/data/io.va.exposed",
    "/data/data/com.lody.virtual",
    "/data/data/com.excelliance.dualaid",
    "/data/data/com.lbe.parallel",
    "/data/data/com.dual.dualspace",
    "/data/data/com.topjohnwu.magisk",
    nullptr
};

const char *const kMapsHiddenTokens[] = {
    "libclonespace.so",
    "libdobby",
    "/clonespace/",
    "XposedBridge",
    "lspd",
    "magisk",
    nullptr
};

bool matchesAny(const char *path, const char *const *list) {
    for (int i = 0; list[i] != nullptr; ++i) {
        if (strstr(path, list[i]) != nullptr) {
            return true;
        }
    }
    return false;
}

} // namespace

void AntiDetection::setHideRoot(bool enabled) {
    g_hide_root.store(enabled, std::memory_order_release);
}

void AntiDetection::setHideXposed(bool enabled) {
    g_hide_xposed.store(enabled, std::memory_order_release);
}

bool AntiDetection::isHideRootEnabled() {
    return g_hide_root.load(std::memory_order_acquire);
}

bool AntiDetection::isHideXposedEnabled() {
    return g_hide_xposed.load(std::memory_order_acquire);
}

bool AntiDetection::shouldBlockPath(const char *path) {
    if (path == nullptr || path[0] == '\0') {
        return false;
    }
    // Never block internal virtualized paths or socket/net files.
    if (strstr(path, "/proc/net/") != nullptr ||
        strstr(path, "/dev/socket/") != nullptr ||
        strstr(path, "/clonespace/") != nullptr) {
        return false;
    }
    if (g_hide_root.load(std::memory_order_acquire) && matchesAny(path, kRootPaths)) {
        return true;
    }
    if (g_hide_xposed.load(std::memory_order_acquire) && matchesAny(path, kXposedAndVirtualPaths)) {
        return true;
    }
    return false;
}

bool AntiDetection::shouldFilterMapsLine(const char *line) {
    if (line == nullptr) {
        return false;
    }
    // Always scrub CloneSpace's own hook engine lines when /proc/self/maps is
    // opened inside a guest process.
    for (int i = 0; kMapsHiddenTokens[i] != nullptr; ++i) {
        if (strstr(line, kMapsHiddenTokens[i]) != nullptr) {
            return true;
        }
    }
    return false;
}
