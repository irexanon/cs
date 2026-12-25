#ifndef VIRTUALM_IO_H
#define VIRTUALM_IO_H

#include <jni.h>
#include <cstddef>
#include <string>
#include "EngineCore.h"

class IO {
public:
    static void init(JNIEnv *env);

    struct RelocateInfo {
        std::string targetPath;
        std::string relocatePath;
    };

    static void addRule(const char *targetPath, const char *relocatePath);

    static void addReverseRule(const char *virtualPath, const char *realPath);

    static void addBlackRule(const char *path);

    static jstring redirectPath(JNIEnv *env, jstring path);

    static jobject redirectPath(JNIEnv *env, jobject path);

    /**
     * Thread-safe, zero-allocation path redirection into caller's stack buffer.
     * Returns true if path was redirected or blocked (outBuf populated);
     * returns false if path should be used unchanged.
     */
    static bool redirectPath(const char *origPath, char *outBuf, size_t bufSize, bool *outBlocked = nullptr);

    /**
     * Thread-safe reverse path translation: maps a virtualized real host path
     * (e.g. /data/user/0/<host>/files/silospace/data/app/<pkg>/...) back to
     * the clean guest path (/data/app/<pkg>/...) for /proc/self/maps,
     * readlinkat(/proc/self/fd/N), getcwd, and dl_iterate_phdr.
     */
    static bool reverseRedirectPath(const char *realPath, char *outBuf, size_t bufSize);

    /** Convenience wrapper backed by a thread-local buffer (no heap leak). */
    static const char *redirectPath(const char *origPath);

    static bool isBlockedSystemPath(const char *path);
};

#endif
