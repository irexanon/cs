



#include "EngineCore.h"
#include "Log.h"
#include "IO.h"
#include <jni.h>
#include <JniHook/JniHook.h>
#include <Hook/VMClassLoaderHook.h>
#include <Hook/UnixFileSystemHook.h>
#include <Hook/FileSystemHook.h>
#include <Hook/BinderHook.h>
#include <Hook/DexFileHook.h>
#include "Utils/HexDump.h"
#include "Utils/VirtualSpoof.h"
#include "Utils/AntiDetection.h"
#include "hidden_api.h"

struct {
    JavaVM *vm;
    jclass NativeCoreClass;
    jmethodID getCallingUidId;
    jmethodID redirectPathString;
    jmethodID redirectPathFile;
    jmethodID loadEmptyDex;
    jmethodID loadEmptyDexL;
    int api_level;
} VMEnv;


class ScopedJniEnv {
public:
    ScopedJniEnv() {
        if (VMEnv.vm == nullptr) {
            return;
        }
        jint res = VMEnv.vm->GetEnv(reinterpret_cast<void **>(&env_), JNI_VERSION_1_6);
        if (res == JNI_EDETACHED) {
            if (VMEnv.vm->AttachCurrentThread(&env_, nullptr) == JNI_OK) {
                attached_ = true;
            } else {
                env_ = nullptr;
            }
        } else if (res != JNI_OK) {
            env_ = nullptr;
        }
    }

    ~ScopedJniEnv() {
        if (attached_ && VMEnv.vm != nullptr) {
            VMEnv.vm->DetachCurrentThread();
        }
    }

    JNIEnv *get() const { return env_; }

private:
    JNIEnv *env_ = nullptr;
    bool attached_ = false;
};

int EngineCore::getCallingUid(JNIEnv *env, int orig) {
    ScopedJniEnv scoped;
    JNIEnv *jenv = (env != nullptr) ? env : scoped.get();
    if (jenv == nullptr || VMEnv.NativeCoreClass == nullptr || VMEnv.getCallingUidId == nullptr) {
        return orig;
    }
    return jenv->CallStaticIntMethod(VMEnv.NativeCoreClass, VMEnv.getCallingUidId, orig);
}

jstring EngineCore::redirectPathString(JNIEnv *env, jstring path) {
    ScopedJniEnv scoped;
    JNIEnv *jenv = (env != nullptr) ? env : scoped.get();
    if (jenv == nullptr || VMEnv.NativeCoreClass == nullptr || VMEnv.redirectPathString == nullptr) {
        return path;
    }
    return (jstring) jenv->CallStaticObjectMethod(VMEnv.NativeCoreClass, VMEnv.redirectPathString, path);
}

jobject EngineCore::redirectPathFile(JNIEnv *env, jobject path) {
    ScopedJniEnv scoped;
    JNIEnv *jenv = (env != nullptr) ? env : scoped.get();
    if (jenv == nullptr || VMEnv.NativeCoreClass == nullptr || VMEnv.redirectPathFile == nullptr) {
        return path;
    }
    return jenv->CallStaticObjectMethod(VMEnv.NativeCoreClass, VMEnv.redirectPathFile, path);
}

jlongArray EngineCore::loadEmptyDex(JNIEnv *env) {
    ScopedJniEnv scoped;
    JNIEnv *jenv = (env != nullptr) ? env : scoped.get();
    if (jenv == nullptr || VMEnv.NativeCoreClass == nullptr || VMEnv.loadEmptyDex == nullptr) {
        return nullptr;
    }
    return (jlongArray) jenv->CallStaticObjectMethod(VMEnv.NativeCoreClass, VMEnv.loadEmptyDex);
}

int EngineCore::getApiLevel() {
    return VMEnv.api_level;
}

JavaVM *EngineCore::getJavaVM() {
    return VMEnv.vm;
}

void nativeHook(JNIEnv *env) {
    BaseHook::init(env);
    UnixFileSystemHook::init(env);
    FileSystemHook::init();
    VMClassLoaderHook::init(env);

    BinderHook::init(env);
    DexFileHook::init(env);
}

void hideXposed(JNIEnv *env, jclass clazz) {
    ALOGD("set hideXposed");
    VMClassLoaderHook::hideXposed();
    AntiDetection::setHideXposed(true);
}

void setHideRoot(JNIEnv *env, jclass clazz, jboolean enabled) {
    ALOGD("set hideRoot=%d", enabled == JNI_TRUE ? 1 : 0);
    AntiDetection::setHideRoot(enabled == JNI_TRUE);
}

void setVirtualIdentity(JNIEnv *env, jclass clazz, jint hostUid, jint guestUid) {
    AntiDetection::setVirtualIdentity(hostUid, guestUid);
}

void setHostPackage(JNIEnv *env, jclass clazz, jstring hostPackage) {
    if (hostPackage == nullptr) {
        AntiDetection::setHostPackage(nullptr);
        return;
    }
    const char *pkg = env->GetStringUTFChars(hostPackage, nullptr);
    if (pkg != nullptr) {
        AntiDetection::setHostPackage(pkg);
        env->ReleaseStringUTFChars(hostPackage, pkg);
    }
}

void setGuestProcessName(JNIEnv *env, jclass clazz, jstring processName) {
    if (processName == nullptr) {
        AntiDetection::setGuestProcessName(nullptr);
        return;
    }
    const char *proc = env->GetStringUTFChars(processName, nullptr);
    if (proc != nullptr) {
        AntiDetection::setGuestProcessName(proc);
        env->ReleaseStringUTFChars(processName, proc);
    }
}

void init(JNIEnv *env, jobject clazz, jint api_level) {
    ALOGD("NativeCore init.");
    VMEnv.api_level = api_level;
    jclass localClass = env->FindClass(VMCORE_CLASS);
    if (localClass == nullptr) {
        ALOGE("NativeCore: Failed to find class %s", VMCORE_CLASS);
        return;
    }
    VMEnv.NativeCoreClass = (jclass) env->NewGlobalRef(localClass);
    env->DeleteLocalRef(localClass);
    VMEnv.getCallingUidId = env->GetStaticMethodID(VMEnv.NativeCoreClass, "getCallingUid", "(I)I");
    VMEnv.redirectPathString = env->GetStaticMethodID(VMEnv.NativeCoreClass, "redirectPath",
                                                      "(Ljava/lang/String;)Ljava/lang/String;");
    VMEnv.redirectPathFile = env->GetStaticMethodID(VMEnv.NativeCoreClass, "redirectPath",
                                                    "(Ljava/io/File;)Ljava/io/File;");
    VMEnv.loadEmptyDex = env->GetStaticMethodID(VMEnv.NativeCoreClass, "loadEmptyDex",
                                                "()[J");

    JniHook::InitJniHook(env, api_level);
}

void addIORule(JNIEnv *env, jclass clazz, jstring target_path,
               jstring relocate_path) {
    if (target_path == nullptr || relocate_path == nullptr) {
        return;
    }
    const char *target = env->GetStringUTFChars(target_path, nullptr);
    const char *relocate = env->GetStringUTFChars(relocate_path, nullptr);
    if (target != nullptr && relocate != nullptr) {
        IO::addRule(target, relocate);
    }
    if (target != nullptr) {
        env->ReleaseStringUTFChars(target_path, target);
    }
    if (relocate != nullptr) {
        env->ReleaseStringUTFChars(relocate_path, relocate);
    }
}

void addIOReverseRule(JNIEnv *env, jclass clazz, jstring virtual_path,
                      jstring real_path) {
    if (virtual_path == nullptr || real_path == nullptr) {
        return;
    }
    const char *virt = env->GetStringUTFChars(virtual_path, nullptr);
    const char *real = env->GetStringUTFChars(real_path, nullptr);
    if (virt != nullptr && real != nullptr) {
        IO::addReverseRule(virt, real);
    }
    if (virt != nullptr) {
        env->ReleaseStringUTFChars(virtual_path, virt);
    }
    if (real != nullptr) {
        env->ReleaseStringUTFChars(real_path, real);
    }
}

void addIOBlackRule(JNIEnv *env, jclass clazz, jstring path) {
    if (path == nullptr) {
        return;
    }
    const char *p = env->GetStringUTFChars(path, nullptr);
    if (p != nullptr) {
        IO::addBlackRule(p);
        env->ReleaseStringUTFChars(path, p);
    }
}

void enableIO(JNIEnv *env, jclass clazz) {
    ALOGD("set enableIO");
    IO::init(env);
    nativeHook(env);
}

bool disableHiddenApi(JNIEnv *env, jclass clazz) {
    ALOGD("set disableHiddenApi");
    if(!disable_hidden_api(env)){
        ALOGD("set disableHiddenApi Fail!!!");
        return false;
    }
    return true;
}

bool disableResourceLoading(JNIEnv *env, jclass clazz) {
    ALOGD("set disableResourceLoading");
    if(!disable_resource_loading()){
        ALOGD("set disableResourceLoading Fail!!!");
        return false;
    }
    return true;
}

void setSpoofedProperties(JNIEnv *env, jclass clazz, jobjectArray keys, jobjectArray values) {
    virtual_spoof_set_properties(env, keys, values);
}

static JNINativeMethod gMethods[] = {
        {"setSpoofedProperties", "([Ljava/lang/String;[Ljava/lang/String;)V", (void *) setSpoofedProperties},
        {"disableHiddenApi", "()Z",                               (void *) disableHiddenApi},
        {"disableResourceLoading", "()Z",                         (void *) disableResourceLoading},
        {"hideXposed", "()V",                                     (void *) hideXposed},
        {"setHideRoot", "(Z)V",                                   (void *) setHideRoot},
        {"setVirtualIdentity", "(II)V",                           (void *) setVirtualIdentity},
        {"setHostPackage", "(Ljava/lang/String;)V",               (void *) setHostPackage},
        {"setGuestProcessName", "(Ljava/lang/String;)V",          (void *) setGuestProcessName},
        {"addIORule",  "(Ljava/lang/String;Ljava/lang/String;)V", (void *) addIORule},
        {"addIOReverseRule", "(Ljava/lang/String;Ljava/lang/String;)V", (void *) addIOReverseRule},
        {"addIOBlackRule", "(Ljava/lang/String;)V",               (void *) addIOBlackRule},
        {"enableIO",   "()V",                                     (void *) enableIO},
        {"init",       "(I)V",                                    (void *) init},
};

int registerNativeMethods(JNIEnv *env, const char *className,
                          JNINativeMethod *gMethods, int numMethods) {
    jclass clazz;
    clazz = env->FindClass(className);
    if (clazz == nullptr) {
        return JNI_FALSE;
    }
    if (env->RegisterNatives(clazz, gMethods, numMethods) < 0) {
        return JNI_FALSE;
    }
    return JNI_TRUE;
}

int registerNatives(JNIEnv *env) {
    if (!registerNativeMethods(env, VMCORE_CLASS, gMethods,
                               sizeof(gMethods) / sizeof(gMethods[0])))
        return JNI_FALSE;
    return JNI_TRUE;
}

void registerMethod(JNIEnv *jenv) {
    registerNatives(jenv);
}

JNIEXPORT jint JNI_OnLoad(JavaVM *vm, void *reserved) {
    JNIEnv *env;
    VMEnv.vm = vm;
    if (vm->GetEnv(reinterpret_cast<void **>(&env), JNI_VERSION_1_6) != JNI_OK) {
        return JNI_EVERSION;
    }
    registerMethod(env);
    return JNI_VERSION_1_6;
}