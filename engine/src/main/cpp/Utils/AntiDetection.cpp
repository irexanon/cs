#include "AntiDetection.h"
#include "IO.h"

#include <atomic>
#include <climits>
#include <cstdio>
#include <cstring>
#include <mutex>
#include <string>

namespace {

std::atomic<bool> g_hide_root{false};
std::atomic<bool> g_hide_xposed{false};
std::atomic<int> g_host_uid{-1};
std::atomic<int> g_guest_uid{-1};
std::mutex g_identity_mutex;
std::string g_host_package;
std::string g_guest_process;

const char *const kRootPaths[] = {
    "/system/xbin/su",
    "/system/bin/su",
    "/sbin/su",
    "/su/bin/su",
    "/system/sd/xbin/su",
    "/system/bin/failsafe/su",
    "/system/bin/.ext/.su",
    "/system/usr/we-need-root",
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
    "/dev/magisk",
    "/cache/magisk.log",
    "/data/adb/magisk",
    "/data/adb/modules",
    "/data/adb/modules_update",
    "/data/adb/tricky_store",
    "/data/adb/ksu",
    "/data/adb/ap",
    "/data/adb/zygisk",
    "/system/bin/ksud",
    "/system/bin/apd",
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
    "/data/local/tmp/frida-server",
    "/data/local/tmp/re.frida.server",
    nullptr
};

// Always drop lines belonging exclusively to our engine or instrumentation tools.
const char *const kMapsDropTokens[] = {
    "libsilospace.so",
    "libdobby",
    "XposedBridge",
    "lspd",
    "magisk",
    "libriru",
    "libzygisk",
    "frida",
    "edxposed",
    "libwhale",
    "libsandhook",
    "libpine",
    nullptr
};

const char *const kMountHiddenTokens[] = {
    "/silospace/",
    "/virtual/",
    "com.silospace.app",
    "com.silospace.app",
    "/data/adb/",
    "magisk",
    "kernelsu",
    "apatch",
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

void AntiDetection::setVirtualIdentity(int hostUid, int guestUid) {
    g_host_uid.store(hostUid, std::memory_order_release);
    g_guest_uid.store(guestUid, std::memory_order_release);
}

void AntiDetection::setHostPackage(const char *hostPackage) {
    std::lock_guard<std::mutex> lock(g_identity_mutex);
    if (hostPackage != nullptr && hostPackage[0] != '\0') {
        g_host_package = hostPackage;
    } else {
        g_host_package.clear();
    }
}

void AntiDetection::setGuestProcessName(const char *processName) {
    std::lock_guard<std::mutex> lock(g_identity_mutex);
    if (processName != nullptr && processName[0] != '\0') {
        g_guest_process = processName;
    } else {
        g_guest_process.clear();
    }
}

bool AntiDetection::isHideRootEnabled() {
    return g_hide_root.load(std::memory_order_acquire);
}

bool AntiDetection::isHideXposedEnabled() {
    return g_hide_xposed.load(std::memory_order_acquire);
}

int AntiDetection::getHostUid() {
    return g_host_uid.load(std::memory_order_acquire);
}

int AntiDetection::getGuestUid() {
    return g_guest_uid.load(std::memory_order_acquire);
}

bool AntiDetection::getGuestProcessName(std::string &out) {
    std::lock_guard<std::mutex> lock(g_identity_mutex);
    if (g_guest_process.empty()) {
        return false;
    }
    out = g_guest_process;
    return true;
}

bool AntiDetection::getGuestCommName(std::string &out) {
    std::lock_guard<std::mutex> lock(g_identity_mutex);
    if (g_guest_process.empty()) {
        return false;
    }
    // Linux kernel comm is the last 15 chars of process name (like Android's Process.setArgV0).
    if (g_guest_process.size() > 15) {
        out = g_guest_process.substr(g_guest_process.size() - 15);
    } else {
        out = g_guest_process;
    }
    return true;
}

bool AntiDetection::shouldBlockPath(const char *path) {
    if (path == nullptr || path[0] == '\0') {
        return false;
    }
    // Never block internal virtualized paths or socket/net files.
    if (strstr(path, "/proc/net/") != nullptr ||
        strstr(path, "/dev/socket/") != nullptr ||
        strstr(path, "/silospace/") != nullptr) {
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
    for (int i = 0; kMapsDropTokens[i] != nullptr; ++i) {
        if (strstr(line, kMapsDropTokens[i]) != nullptr) {
            return true;
        }
    }
    // Only drop host package lines if they are NOT inside /silospace/ (guest's own
    // APK/DEX/SO mappings live under /silospace/ and are rewritten cleanly instead).
    if (strstr(line, "/silospace/") == nullptr) {
        if (strstr(line, "com.silospace.app") != nullptr
                || strstr(line, "com.silospace.app") != nullptr) {
            return true;
        }
        std::lock_guard<std::mutex> lock(g_identity_mutex);
        if (!g_host_package.empty() && strstr(line, g_host_package.c_str()) != nullptr) {
            return true;
        }
    }
    return false;
}

bool AntiDetection::rewriteMapsLine(const std::string &line, std::string &out) {
    if (shouldFilterMapsLine(line.c_str())) {
        return false;
    }
    // Fast path: no /silospace/ token means nothing to reverse-map.
    size_t csPos = line.find("/silospace/");
    if (csPos == std::string::npos) {
        out = line;
        return true;
    }
    // Locate the start of the path token on this maps/smaps line (first '/' before /silospace/).
    size_t pathStart = line.rfind(' ', csPos);
    if (pathStart == std::string::npos) {
        pathStart = line.rfind('\t', csPos);
    }
    if (pathStart == std::string::npos) {
        pathStart = 0;
    } else {
        pathStart++;
    }
    size_t pathEnd = line.size();
    while (pathEnd > pathStart && (line[pathEnd - 1] == '\n' || line[pathEnd - 1] == '\r')) {
        pathEnd--;
    }
    // Handle trailing " (deleted)" suffix on mapped files.
    std::string suffix;
    const std::string deletedTag = " (deleted)";
    if (pathEnd >= pathStart + deletedTag.size() &&
        line.compare(pathEnd - deletedTag.size(), deletedTag.size(), deletedTag) == 0) {
        suffix = deletedTag;
        pathEnd -= deletedTag.size();
    }
    std::string rawPath = line.substr(pathStart, pathEnd - pathStart);
    char cleanPath[PATH_MAX];
    if (IO::reverseRedirectPath(rawPath.c_str(), cleanPath, sizeof(cleanPath))) {
        out.assign(line, 0, pathStart);
        out.append(cleanPath);
        out.append(suffix);
        if (!line.empty() && line.back() == '\n') {
            out.push_back('\n');
        }
        return true;
    }
    // Unmapped internal /silospace/ artifact (e.g., empty.jar, system conf): hide it so
    // host package never leaks.
    return false;
}

void AntiDetection::rewriteStatusLine(const std::string &line, std::string &out) {
    if (line.rfind("Name:\t", 0) == 0) {
        std::string comm;
        if (getGuestCommName(comm)) {
            out = "Name:\t" + comm + "\n";
            return;
        }
    } else if (line.rfind("TracerPid:\t", 0) == 0) {
        if (g_hide_root.load(std::memory_order_acquire) || g_hide_xposed.load(std::memory_order_acquire)) {
            out = "TracerPid:\t0\n";
            return;
        }
    } else if (line.rfind("Uid:\t", 0) == 0) {
        int hostUid = g_host_uid.load(std::memory_order_acquire);
        int guestUid = g_guest_uid.load(std::memory_order_acquire);
        if (hostUid > 0 && guestUid > 0) {
            char uidBuf[96];
            snprintf(uidBuf, sizeof(uidBuf), "Uid:\t%d\t%d\t%d\t%d\n",
                     guestUid, guestUid, guestUid, guestUid);
            out = uidBuf;
            return;
        }
    }
    out = line;
}

bool AntiDetection::shouldFilterMountLine(const char *line) {
    if (line == nullptr) {
        return false;
    }
    for (int i = 0; kMountHiddenTokens[i] != nullptr; ++i) {
        if (strstr(line, kMountHiddenTokens[i]) != nullptr) {
            return true;
        }
    }
    std::lock_guard<std::mutex> lock(g_identity_mutex);
    if (!g_host_package.empty() && strstr(line, g_host_package.c_str()) != nullptr) {
        return true;
    }
    return false;
}
