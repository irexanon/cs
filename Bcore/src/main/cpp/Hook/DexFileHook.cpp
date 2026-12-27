#include "DexFileHook.h"
#include "Log.h"
#include <IO.h>
#include <BoxCore.h>
#include "UnixFileSystemHook.h"
#include "JniHook/JniHook.h"
#include <cstring>
#include <sys/stat.h>

HOOK_JNI(jobject, openDexFileNative, JNIEnv *env, jobject obj,
         jstring sourceName, jstring outputName, jint flags,
         jobject loader, jobject elements) {
    if (sourceName != nullptr) {
        const char *sourceNameC = env->GetStringUTFChars(sourceName, nullptr);
        if (sourceNameC != nullptr) {
            if (strstr(sourceNameC, "/blackbox/") != nullptr) {
                DexFileHook::setFileReadonly(sourceNameC);
            }
            env->ReleaseStringUTFChars(sourceName, sourceNameC);
        }
    }
    return orig_openDexFileNative(env, obj, sourceName, outputName, flags, loader, elements);
}

void DexFileHook::init(JNIEnv *env) {
    if (BoxCore::getApiLevel() >= __ANDROID_API_U__) {
        const char *clazz = "dalvik/system/DexFile";
        JniHook::HookJniFun(
                env, clazz, "openDexFileNative",
                "(Ljava/lang/String;Ljava/lang/String;ILjava/lang/ClassLoader;[Ldalvik/system/DexPathList$Element;)Ljava/lang/Object;",
                (void *) new_openDexFileNative,
                (void **) (&orig_openDexFileNative),
                true);
    }
}

void DexFileHook::setFileReadonly(const char *filePath) {
    if (filePath == nullptr) return;
    struct stat fileStat{};
    if (stat(filePath, &fileStat) != 0) {
        return;
    }
    // Only chmod when a writable bit is still set to avoid redundant syscalls on every load.
    if ((fileStat.st_mode & (S_IWUSR | S_IWGRP | S_IWOTH)) != 0) {
        if (chmod(filePath, S_IRUSR | S_IRGRP) != 0) {
            ALOGE("DexFileHook::setFileReadonly failed for %s", filePath);
        }
    }
}
