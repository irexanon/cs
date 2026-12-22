#include "IO.h"
#include "Log.h"
#include <algorithm>
#include <climits>
#include <cstring>
#include <mutex>
#include <vector>

jmethodID getAbsolutePathMethodId = nullptr;

namespace {
std::mutex g_rules_mutex;
std::vector<IO::RelocateInfo> g_relocate_rules;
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

    if (isBlockedSystemPath(origPath)) {
        if (outBlocked != nullptr) {
            *outBlocked = true;
        }
        strncpy(outBuf, "/dev/null", bufSize - 1);
        outBuf[bufSize - 1] = '\0';
        return true;
    }

    // Never double-redirect paths already inside CloneSpace's virtual directory.
    if (strstr(origPath, "/clonespace/") != nullptr || strstr(origPath, "/virtual/") != nullptr) {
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
