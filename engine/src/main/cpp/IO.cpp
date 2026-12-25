#include "IO.h"
#include "Log.h"
#include "Utils/AntiDetection.h"
#include <algorithm>
#include <climits>
#include <cstring>
#include <mutex>
#include <vector>

jmethodID getAbsolutePathMethodId = nullptr;

namespace {
std::mutex g_rules_mutex;
std::vector<IO::RelocateInfo> g_relocate_rules;
std::vector<IO::RelocateInfo> g_reverse_rules;
std::vector<std::string> g_black_rules;

bool matchesPrefix(const char *path, size_t pathLen, const std::string &prefix) {
    size_t pLen = prefix.size();
    if (pLen == 0 || pathLen < pLen) {
        return false;
    }
    if (memcmp(path, prefix.data(), pLen) != 0) {
        return false;
    }
    // Match exact path or directory boundary (avoid /sdcard matching /sdcard2).
    if (pathLen == pLen) {
        return true;
    }
    if (prefix.back() == '/') {
        return true;
    }
    return path[pLen] == '/';
}

std::string stripTrailingSlash(const char *s) {
    if (s == nullptr) return {};
    std::string out(s);
    while (out.size() > 1 && out.back() == '/') {
        out.pop_back();
    }
    return out;
}

bool isCanonicalReverseTarget(const std::string &target) {
    // Prefer /data/user/0/... and /data/app/... and /storage/emulated/... over aliases.
    return target.rfind("/data/user/", 0) == 0 ||
           target.rfind("/data/user_de/", 0) == 0 ||
           target.rfind("/data/app/", 0) == 0 ||
           target.rfind("/storage/emulated/", 0) == 0;
}

void upsertReverseRuleLocked(const std::string &virtualPath, const std::string &realPath) {
    if (virtualPath.empty() || realPath.empty()) {
        return;
    }
    // Never reverse-map /proc redirects or -fake root-hiding sentinels.
    if (virtualPath.rfind("/proc/", 0) == 0) {
        return;
    }
    if (realPath.size() >= 5 && realPath.compare(realPath.size() - 5, 5, "-fake") == 0) {
        return;
    }
    if (realPath.find("/silospace/") == std::string::npos) {
        return;
    }
    for (auto &existing : g_reverse_rules) {
        if (existing.relocatePath == realPath) {
            if (isCanonicalReverseTarget(virtualPath) && !isCanonicalReverseTarget(existing.targetPath)) {
                existing.targetPath = virtualPath;
            }
            return;
        }
    }
    g_reverse_rules.push_back(IO::RelocateInfo{virtualPath, realPath});
    std::sort(g_reverse_rules.begin(), g_reverse_rules.end(),
              [](const IO::RelocateInfo &a, const IO::RelocateInfo &b) {
                  return a.relocatePath.size() > b.relocatePath.size();
              });
}
} // namespace

bool IO::isBlockedSystemPath(const char *path) {
    if (path == nullptr) {
        return false;
    }
    if (strstr(path, "resource-cache") != nullptr ||
        strstr(path, "@idmap") != nullptr ||
        strstr(path, ".frro") != nullptr ||
        strstr(path, "data@resource-cache@") != nullptr ||
        strstr(path, "systemui") != nullptr) {
        return true;
    }
    return false;
}

bool IO::redirectPath(const char *origPath, char *outBuf, size_t bufSize, bool *outBlocked) {
    if (outBlocked != nullptr) {
        *outBlocked = false;
    }
    if (origPath == nullptr || origPath[0] != '/' || outBuf == nullptr || bufSize < 16) {
        return false;
    }

    if (isBlockedSystemPath(origPath) || AntiDetection::shouldBlockPath(origPath)) {
        if (outBlocked != nullptr) {
            *outBlocked = true;
        }
        strncpy(outBuf, "/dev/null", bufSize - 1);
        outBuf[bufSize - 1] = '\0';
        return true;
    }

    // Never double-redirect paths already inside CloneSpace's virtual directory.
    if (strstr(origPath, "/silospace/") != nullptr) {
        return false;
    }

    size_t origLen = strlen(origPath);
    std::lock_guard<std::mutex> lock(g_rules_mutex);

    for (const auto &black : g_black_rules) {
        if (matchesPrefix(origPath, origLen, black)) {
            return false;
        }
    }

    // Rules are kept sorted longest-prefix-first so specific rules win over broad ones.
    for (const auto &rule : g_relocate_rules) {
        if (matchesPrefix(origPath, origLen, rule.targetPath)) {
            size_t suffixLen = origLen - rule.targetPath.size();
            size_t needed = rule.relocatePath.size() + suffixLen + 1;
            if (needed > bufSize) {
                return false;
            }
            memcpy(outBuf, rule.relocatePath.data(), rule.relocatePath.size());
            if (suffixLen > 0) {
                memcpy(outBuf + rule.relocatePath.size(),
                       origPath + rule.targetPath.size(),
                       suffixLen);
            }
            outBuf[rule.relocatePath.size() + suffixLen] = '\0';
            return true;
        }
    }
    return false;
}

bool IO::reverseRedirectPath(const char *realPath, char *outBuf, size_t bufSize) {
    if (realPath == nullptr || realPath[0] != '/' || outBuf == nullptr || bufSize < 16) {
        return false;
    }
    if (strstr(realPath, "/silospace/") == nullptr) {
        return false;
    }
    size_t realLen = strlen(realPath);
    std::lock_guard<std::mutex> lock(g_rules_mutex);
    for (const auto &rule : g_reverse_rules) {
        if (matchesPrefix(realPath, realLen, rule.relocatePath)) {
            size_t suffixLen = realLen - rule.relocatePath.size();
            size_t needed = rule.targetPath.size() + suffixLen + 1;
            if (needed > bufSize) {
                return false;
            }
            memcpy(outBuf, rule.targetPath.data(), rule.targetPath.size());
            if (suffixLen > 0) {
                memcpy(outBuf + rule.targetPath.size(),
                       realPath + rule.relocatePath.size(),
                       suffixLen);
            }
            outBuf[rule.targetPath.size() + suffixLen] = '\0';
            return true;
        }
    }
    return false;
}

const char *IO::redirectPath(const char *origPath) {
    if (origPath == nullptr) {
        return nullptr;
    }
    thread_local char tls_buf[PATH_MAX];
    if (redirectPath(origPath, tls_buf, sizeof(tls_buf), nullptr)) {
        return tls_buf;
    }
    return origPath;
}

jstring IO::redirectPath(JNIEnv *env, jstring path) {
    return EngineCore::redirectPathString(env, path);
}

jobject IO::redirectPath(JNIEnv *env, jobject path) {
    return EngineCore::redirectPathFile(env, path);
}

void IO::addRule(const char *targetPath, const char *relocatePath) {
    if (targetPath == nullptr || relocatePath == nullptr) {
        return;
    }
    std::string target = stripTrailingSlash(targetPath);
    std::string relocate = stripTrailingSlash(relocatePath);
    if (target.empty() || relocate.empty()) {
        return;
    }
    std::lock_guard<std::mutex> lock(g_rules_mutex);
    upsertReverseRuleLocked(target, relocate);
    for (auto &existing : g_relocate_rules) {
        if (existing.targetPath == target) {
            existing.relocatePath = std::move(relocate);
            return;
        }
    }
    g_relocate_rules.push_back(RelocateInfo{std::move(target), std::move(relocate)});
    std::sort(g_relocate_rules.begin(), g_relocate_rules.end(),
              [](const RelocateInfo &a, const RelocateInfo &b) {
                  return a.targetPath.size() > b.targetPath.size();
              });
}

void IO::addReverseRule(const char *virtualPath, const char *realPath) {
    if (virtualPath == nullptr || realPath == nullptr) {
        return;
    }
    std::string virt = stripTrailingSlash(virtualPath);
    std::string real = stripTrailingSlash(realPath);
    if (virt.empty() || real.empty()) {
        return;
    }
    std::lock_guard<std::mutex> lock(g_rules_mutex);
    // Explicit reverse rule overrides any heuristic match for this realPath.
    for (auto &existing : g_reverse_rules) {
        if (existing.relocatePath == real) {
            existing.targetPath = std::move(virt);
            return;
        }
    }
    g_reverse_rules.push_back(RelocateInfo{std::move(virt), std::move(real)});
    std::sort(g_reverse_rules.begin(), g_reverse_rules.end(),
              [](const RelocateInfo &a, const RelocateInfo &b) {
                  return a.relocatePath.size() > b.relocatePath.size();
              });
}

void IO::addBlackRule(const char *path) {
    if (path == nullptr) {
        return;
    }
    std::string cleaned = stripTrailingSlash(path);
    if (cleaned.empty()) {
        return;
    }
    std::lock_guard<std::mutex> lock(g_rules_mutex);
    for (const auto &existing : g_black_rules) {
        if (existing == cleaned) {
            return;
        }
    }
    g_black_rules.push_back(std::move(cleaned));
}

void IO::init(JNIEnv *env) {
    jclass tmpFile = env->FindClass("java/io/File");
    if (tmpFile != nullptr) {
        getAbsolutePathMethodId = env->GetMethodID(tmpFile, "getAbsolutePath", "()Ljava/lang/String;");
        env->DeleteLocalRef(tmpFile);
    }
}
