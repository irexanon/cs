#include "DexFileHook.h"
#include <IO.h>
#include <EngineCore.h>
#include "UnixFileSystemHook.h"
#import "JniHook/JniHook.h"
#include <sys/stat.h>

HOOK_JNI(jobject, openDexFileNative, JNIEnv *env, jobject obj, jstring sourceName, jstring outputName, jint flags, jobject loader, jobject elements) {
    const char *sourceNameC = sourceName ? env->GetStringUTFChars(sourceName, JNI_FALSE) : nullptr;
    if (sourceNameC != nullptr) {
        if (strstr(sourceNameC, "/silospace/") != nullptr
                || strstr(sourceNameC, "/cache/") != nullptr
                || strstr(sourceNameC, "fallback_empty") != nullptr) {
            DexFileHook::setFileReadonly(sourceNameC);
        }
    }
    jobject orig = orig_openDexFileNative(env, obj, sourceName, outputName, flags, loader, elements);
    if (sourceNameC != nullptr) {
        env->ReleaseStringUTFChars(sourceName, sourceNameC);
    }
    return orig;
}


void DexFileHook::init(JNIEnv *env) {
    if (EngineCore::getApiLevel() >= __ANDROID_API_U__) {
        const char *clazz = "dalvik/system/DexFile";
        JniHook::HookJniFun(env, clazz, "openDexFileNative", "(Ljava/lang/String;Ljava/lang/String;ILjava/lang/ClassLoader;[Ldalvik/system/DexPathList$Element;)Ljava/lang/Object;", (void *) new_openDexFileNative,
                            (void **) (&orig_openDexFileNative), true);
    }
}

void DexFileHook::setFileReadonly(const char* filePath) {
    if (filePath == nullptr || filePath[0] == '\0') {
        return;
    }
    struct stat fileStat;
    if (stat(filePath, &fileStat) != 0) {
        return;
    }
    if ((fileStat.st_mode & (S_IWUSR | S_IWGRP | S_IWOTH)) == 0) {
        return;
    }
    if (chmod(filePath, S_IRUSR | S_IRGRP | S_IROTH) != 0) {
        ALOGD("DexFileHook::setFileReadonly: chmod 0444 failed for %s", filePath);
    } else {
        ALOGD("DexFileHook::setFileReadonly: marked read-only %s", filePath);
    }
}
