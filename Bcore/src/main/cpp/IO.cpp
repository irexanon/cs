#include "IO.h"
#include "Log.h"
#include <cstring>
#include <mutex>
#include <string>
#include <vector>

jmethodID getAbsolutePathMethodId;
static std::mutex g_rule_mutex;
static std::vector<IO::RelocateInfo> relocate_rule;

namespace {
std::string replaceAll(const std::string &input, const std::string &src, const std::string &dst) {
    if (src.empty()) return input;
    std::string out;
    out.reserve(input.size() + 32);
    size_t pos = 0;
    size_t found;
    while ((found = input.find(src, pos)) != std::string::npos) {
        out.append(input, pos, found - pos);
        out.append(dst);
        pos = found + src.size();
    }
    out.append(input, pos, std::string::npos);
    return out;
}
}

const char *IO::redirectPath(const char *__path) {
    if (__path == nullptr) return nullptr;

    if (strstr(__path, "resource-cache") != nullptr ||
        strstr(__path, "@idmap") != nullptr ||
        strstr(__path, "data@resource-cache@") != nullptr ||
        strstr(__path, ".frro") != nullptr ||
        strstr(__path, "systemui") != nullptr) {
        return "/dev/null";
    }

    if (strstr(__path, "/blackbox/") != nullptr) {
        return __path;
    }

    std::lock_guard<std::mutex> guard(g_rule_mutex);
    for (const auto &info : relocate_rule) {
        if (!info.targetPath.empty() && strstr(__path, info.targetPath.c_str()) != nullptr) {
            // Thread-local buffer avoids both uninitialized-malloc UB and per-call heap leaks.
            thread_local std::string t_redirected;
            t_redirected = replaceAll(__path, info.targetPath, info.relocatePath);
            return t_redirected.c_str();
        }
    }
    return __path;
}

jstring IO::redirectPath(JNIEnv *env, jstring path) {
    return BoxCore::redirectPathString(env, path);
}

jobject IO::redirectPath(JNIEnv *env, jobject path) {
    return BoxCore::redirectPathFile(env, path);
}

void IO::addRule(const char *targetPath, const char *relocatePath) {
    if (targetPath == nullptr || relocatePath == nullptr || targetPath[0] == '\0') {
        return;
    }
    std::lock_guard<std::mutex> guard(g_rule_mutex);
    IO::RelocateInfo info{targetPath, relocatePath};
    relocate_rule.push_back(std::move(info));
}

void IO::init(JNIEnv *env) {
    if (env == nullptr) return;
    jclass tmpFile = env->FindClass("java/io/File");
    if (tmpFile != nullptr) {
        getAbsolutePathMethodId = env->GetMethodID(tmpFile, "getAbsolutePath", "()Ljava/lang/String;");
        env->DeleteLocalRef(tmpFile);
    }
}
