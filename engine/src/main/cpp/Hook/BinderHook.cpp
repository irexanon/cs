



#include "BinderHook.h"
#include <IO.h>
#include <EngineCore.h>
#include <Log.h>
#include "Utils/AntiDetection.h"
#include "UnixFileSystemHook.h"
#include "xdl.h"
#include "Dobby/dobby.h"
#import "JniHook/JniHook.h"

namespace {
static int (*orig_IPCThreadState_getCallingUid)(void *thiz) = nullptr;
bool g_native_binder_hooked = false;
thread_local bool g_in_jni_getCallingUid = false;

struct ScopedJniCallingUidGuard {
    bool prev;
    ScopedJniCallingUidGuard() : prev(g_in_jni_getCallingUid) {
        g_in_jni_getCallingUid = true;
    }
    ~ScopedJniCallingUidGuard() {
        g_in_jni_getCallingUid = prev;
    }
};

int new_IPCThreadState_getCallingUid(void *thiz) {
    int orig = orig_IPCThreadState_getCallingUid(thiz);
    if (g_in_jni_getCallingUid) {
        return orig;
    }
    int hostUid = AntiDetection::getHostUid();
    int guestUid = AntiDetection::getGuestUid();
    if (hostUid > 0 && guestUid > 0 && orig == hostUid) {
        return guestUid;
    }
    return orig;
}
} // namespace

HOOK_JNI(jint, getCallingUid, JNIEnv *env, jobject obj) {
    int orig;
    {
        ScopedJniCallingUidGuard guard;
        orig = orig_getCallingUid(env, obj);
    }
    return EngineCore::getCallingUid(env, orig);
}


void BinderHook::init(JNIEnv *env) {
    const char *clazz = "android/os/Binder";
    JniHook::HookJniFun(env, clazz, "getCallingUid", "()I", (void *) new_getCallingUid,
                        (void **) (&orig_getCallingUid), true);

    if (!g_native_binder_hooked) {
        g_native_binder_hooked = true;
        void *handle = xdl_open("libbinder.so", XDL_DEFAULT);
        if (handle != nullptr) {
            const char *symName = "_ZNK7android14IPCThreadState13getCallingUidEv";
            void *sym = xdl_dsym(handle, symName, nullptr);
            if (sym == nullptr) {
                sym = xdl_sym(handle, symName, nullptr);
            }
            if (sym != nullptr) {
                if (DobbyHook(sym, reinterpret_cast<void *>(new_IPCThreadState_getCallingUid),
                              reinterpret_cast<void **>(&orig_IPCThreadState_getCallingUid)) == 0) {
                    ALOGD("BinderHook: hooked native IPCThreadState::getCallingUid");
                }
            }
            xdl_close(handle);
        }
    }
}