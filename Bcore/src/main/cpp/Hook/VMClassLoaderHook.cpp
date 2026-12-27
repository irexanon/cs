#include <cstring>
#include "VMClassLoaderHook.h"
#include "JniHook/JniHook.h"

static bool hideXposedClass = false;

HOOK_JNI(jobject, findLoadedClass, JNIEnv *env, jobject obj, jobject class_loader, jstring name) {
    if (hideXposedClass && name != nullptr) {
        const char *nameC = env->GetStringUTFChars(name, nullptr);
        if (nameC != nullptr) {
            bool blocked =
                    strstr(nameC, "de/robv/android/xposed/") != nullptr ||
                    strstr(nameC, "me/weishu/epic") != nullptr ||
                    strstr(nameC, "me/weishu/exposed") != nullptr ||
                    strstr(nameC, "de.robv.android") != nullptr ||
                    strstr(nameC, "me.weishu.epic") != nullptr ||
                    strstr(nameC, "me.weishu.exposed") != nullptr;
            env->ReleaseStringUTFChars(name, nameC);
            if (blocked) {
                return nullptr;
            }
        }
    }
    return orig_findLoadedClass(env, obj, class_loader, name);
}

void VMClassLoaderHook::init(JNIEnv *env) {
    const char *className = "java/lang/VMClassLoader";
    JniHook::HookJniFun(
            env, className, "findLoadedClass",
            "(Ljava/lang/ClassLoader;Ljava/lang/String;)Ljava/lang/Class;",
            (void *) new_findLoadedClass,
            (void **) (&orig_findLoadedClass),
            true);
}

void VMClassLoaderHook::hideXposed() {
    hideXposedClass = true;
}
