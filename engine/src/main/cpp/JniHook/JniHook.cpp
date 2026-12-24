#include <jni.h>
#include <string>
#include "JniHook.h"
#include "Log.h"
#include "ArtMethod.h"

static struct {
    int api_level = 0;
    size_t art_field_size = 0;
    int art_field_flags_offset = -1;

    size_t art_method_size = 0;
    int art_method_flags_offset = -1;
    int art_method_native_offset = -1;

    jclass method_utils_class = nullptr;
    jmethodID get_method_desc_id = nullptr;
    jmethodID get_method_declaring_class_id = nullptr;
    jmethodID get_method_name_id = nullptr;

    jclass executable_class = nullptr;
    jfieldID art_method_field_id = nullptr;

    jclass field_class = nullptr;
    jmethodID get_art_field_id = nullptr;
} HookEnv;

static std::string CallMethodUtilsString(JNIEnv *env, jmethodID methodId, jobject javaMethod) {
    if (HookEnv.method_utils_class == nullptr || methodId == nullptr || javaMethod == nullptr) {
        return {};
    }
    auto desc = reinterpret_cast<jstring>(env->CallStaticObjectMethod(
            HookEnv.method_utils_class, methodId, javaMethod));
    if (env->ExceptionCheck()) {
        env->ExceptionClear();
        return {};
    }
    if (desc == nullptr) {
        return {};
    }
    const char *chars = env->GetStringUTFChars(desc, nullptr);
    std::string out = chars != nullptr ? std::string(chars) : std::string();
    if (chars != nullptr) {
        env->ReleaseStringUTFChars(desc, chars);
    }
    env->DeleteLocalRef(desc);
    return out;
}

inline static uint32_t GetAccessFlags(const char *art_method) {
    if (art_method == nullptr || HookEnv.art_method_flags_offset < 0) {
        return 0;
    }
    return *reinterpret_cast<const uint32_t *>(art_method + HookEnv.art_method_flags_offset);
}

inline static bool SetAccessFlags(char *art_method, uint32_t flags) {
    if (art_method == nullptr || HookEnv.art_method_flags_offset < 0) {
        return false;
    }
    *reinterpret_cast<uint32_t *>(art_method + HookEnv.art_method_flags_offset) = flags;
    return true;
}

inline static bool AddAccessFlag(char *art_method, uint32_t flag) {
    uint32_t old_flag = GetAccessFlags(art_method);
    uint32_t new_flag = old_flag | flag;
    return new_flag != old_flag && SetAccessFlags(art_method, new_flag);
}

inline static bool ClearAccessFlag(char *art_method, uint32_t flag) {
    uint32_t old_flag = GetAccessFlags(art_method);
    uint32_t new_flag = old_flag & ~flag;
    return new_flag != old_flag && SetAccessFlags(art_method, new_flag);
}

inline static bool HasAccessFlag(char *art_method, uint32_t flag) {
    uint32_t flags = GetAccessFlags(art_method);
    return (flags & flag) == flag;
}

inline static bool ClearFastNativeFlag(char *art_method) {
    return HookEnv.api_level < __ANDROID_API_P__ && ClearAccessFlag(art_method, kAccFastNative);
}

static void *GetArtMethod(JNIEnv *env, jclass clazz, jmethodID methodId, bool isStatic = true) {
    if (methodId == nullptr) {
        return nullptr;
    }
    if (HookEnv.api_level >= __ANDROID_API_Q__) {
        if (HookEnv.executable_class == nullptr || HookEnv.art_method_field_id == nullptr) {
            jclass localExec = env->FindClass("java/lang/reflect/Executable");
            if (localExec != nullptr) {
                HookEnv.executable_class = reinterpret_cast<jclass>(env->NewGlobalRef(localExec));
                env->DeleteLocalRef(localExec);
                HookEnv.art_method_field_id = env->GetFieldID(HookEnv.executable_class, "artMethod", "J");
            }
        }
        if (HookEnv.executable_class == nullptr || HookEnv.art_method_field_id == nullptr) {
            env->ExceptionClear();
            return methodId;
        }
        jobject method = env->ToReflectedMethod(clazz, methodId, isStatic ? JNI_TRUE : JNI_FALSE);
        if (env->ExceptionCheck() || method == nullptr) {
            env->ExceptionClear();
            return nullptr;
        }
        jlong ptr = env->GetLongField(method, HookEnv.art_method_field_id);
        env->DeleteLocalRef(method);
        return reinterpret_cast<void *>(ptr);
    }
    return methodId;
}

static void *GetFieldMethod(JNIEnv *env, jobject field) {
    if (field == nullptr) {
        return nullptr;
    }
    if (HookEnv.api_level >= __ANDROID_API_Q__) {
        if (HookEnv.field_class == nullptr || HookEnv.get_art_field_id == nullptr) {
            jclass localField = env->FindClass("java/lang/reflect/Field");
            if (localField != nullptr) {
                HookEnv.field_class = reinterpret_cast<jclass>(env->NewGlobalRef(localField));
                env->DeleteLocalRef(localField);
                HookEnv.get_art_field_id = env->GetMethodID(HookEnv.field_class, "getArtField", "()J");
            }
        }
        if (HookEnv.field_class == nullptr || HookEnv.get_art_field_id == nullptr) {
            env->ExceptionClear();
            return env->FromReflectedField(field);
        }
        jlong ptr = env->CallLongMethod(field, HookEnv.get_art_field_id);
        if (env->ExceptionCheck()) {
            env->ExceptionClear();
            return nullptr;
        }
        return reinterpret_cast<void *>(ptr);
    }
    return env->FromReflectedField(field);
}

static bool CheckFlags(void *artMethod) {
    if (artMethod == nullptr || HookEnv.art_method_flags_offset < 0) {
        return false;
    }
    char *method = static_cast<char *>(artMethod);
    if (!HasAccessFlag(method, kAccNative)) {
        ALOGD("Method is not native, skipping hook");
        return false;
    }
    ClearFastNativeFlag(method);
    return true;
}

void JniHook::HookJniFun(JNIEnv *env, jobject java_method, void *new_fun,
                         void **orig_fun, bool is_static) {
    std::string class_name = CallMethodUtilsString(env, HookEnv.get_method_declaring_class_id, java_method);
    std::string method_name = CallMethodUtilsString(env, HookEnv.get_method_name_id, java_method);
    std::string sign = CallMethodUtilsString(env, HookEnv.get_method_desc_id, java_method);
    if (class_name.empty() || method_name.empty() || sign.empty()) {
        ALOGE("HookJniFun: failed to resolve method metadata");
        return;
    }
    HookJniFun(env, class_name.c_str(), method_name.c_str(), sign.c_str(), new_fun, orig_fun, is_static);
}

void JniHook::HookJniFun(JNIEnv *env, const char *class_name, const char *method_name,
                         const char *sign, void *new_fun, void **orig_fun, bool is_static) {
    if (HookEnv.art_method_native_offset < 0 || HookEnv.art_method_flags_offset < 0) {
        ALOGE("HookJniFun: JniHook not initialized");
        return;
    }
    jclass clazz = env->FindClass(class_name);
    if (clazz == nullptr) {
        ALOGD("findClass fail: %s %s", class_name, method_name);
        env->ExceptionClear();
        return;
    }
    jmethodID method = is_static
            ? env->GetStaticMethodID(clazz, method_name, sign)
            : env->GetMethodID(clazz, method_name, sign);
    if (method == nullptr) {
        env->ExceptionClear();
        ALOGD("get method id fail: %s %s", class_name, method_name);
        env->DeleteLocalRef(clazz);
        return;
    }
    JNINativeMethod gMethods[] = {
            {method_name, sign, new_fun},
    };

    auto artMethod = reinterpret_cast<uintptr_t *>(GetArtMethod(env, clazz, method, is_static));
    if (artMethod == nullptr || !CheckFlags(artMethod)) {
        ALOGD("Skipping hook for non-native method: %s.%s", class_name, method_name);
        env->DeleteLocalRef(clazz);
        return;
    }
    *orig_fun = reinterpret_cast<void *>(artMethod[HookEnv.art_method_native_offset]);
    if (env->RegisterNatives(clazz, gMethods, 1) < 0) {
        ALOGE("jni hook error. class: %s, method: %s", class_name, method_name);
        env->ExceptionClear();
        env->DeleteLocalRef(clazz);
        return;
    }
    if (HookEnv.api_level == __ANDROID_API_O__ || HookEnv.api_level == __ANDROID_API_O_MR1__) {
        AddAccessFlag(reinterpret_cast<char *>(artMethod), kAccFastNative);
    }
    env->DeleteLocalRef(clazz);
    ALOGD("register class: %s, method: %s success!", class_name, method_name);
}

__attribute__((section (".mytext"))) JNICALL void native_offset(JNIEnv *env, jclass obj) {
}

__attribute__((section (".mytext"))) JNICALL void native_offset2(JNIEnv *env, jclass obj) {
}

__attribute__((section (".mytext"))) JNICALL void set_method_accessible(
        JNIEnv *env, jclass obj, jclass clazz, jobject method) {
    if (method == nullptr || clazz == nullptr || HookEnv.art_method_flags_offset < 0) {
        return;
    }
    jmethodID methodId = env->FromReflectedMethod(method);
    char *art_method = static_cast<char *>(GetArtMethod(env, clazz, methodId, true));
    if (art_method == nullptr) {
        return;
    }
    AddAccessFlag(art_method, kAccPublic);
    if (HookEnv.api_level >= __ANDROID_API_Q__) {
        AddAccessFlag(art_method, kAccPublicApi);
    }
}

__attribute__((section (".mytext"))) JNICALL void set_field_accessible(
        JNIEnv *env, jclass obj, jclass clazz, jobject field) {
    if (field == nullptr || HookEnv.art_field_flags_offset < 0) {
        return;
    }
    char *artField = static_cast<char *>(GetFieldMethod(env, field));
    if (artField == nullptr) {
        return;
    }
    uint32_t oldFlag = *reinterpret_cast<uint32_t *>(artField + HookEnv.art_field_flags_offset);
    uint32_t newFlag = (oldFlag | kAccPublic) & ~kAccFinal;
    if (HookEnv.api_level >= __ANDROID_API_Q__) {
        newFlag |= kAccPublicApi;
    }
    *reinterpret_cast<uint32_t *>(artField + HookEnv.art_field_flags_offset) = newFlag;
}

static void registerNative(JNIEnv *env) {
    jclass clazz = env->FindClass("com/aiyakuaile/clonespace/engine/jnihook/jni/JniHook");
    if (clazz == nullptr) {
        env->ExceptionClear();
        ALOGE("JniHook class not found");
        return;
    }
    JNINativeMethod gMethods[] = {
            {"nativeOffset",  "()V",                                            (void *) native_offset},
            {"nativeOffset2", "()V",                                            (void *) native_offset2},
            {"setAccessible", "(Ljava/lang/Class;Ljava/lang/reflect/Method;)V", (void *) set_method_accessible},
            {"setAccessible", "(Ljava/lang/Class;Ljava/lang/reflect/Field;)V",  (void *) set_field_accessible},
    };
    if (env->RegisterNatives(clazz, gMethods, sizeof(gMethods) / sizeof(gMethods[0])) < 0) {
        env->ExceptionClear();
        ALOGE("jni register error.");
    }
    env->DeleteLocalRef(clazz);
}

static size_t absDiffPtr(const void *a, const void *b) {
    auto pa = reinterpret_cast<uintptr_t>(a);
    auto pb = reinterpret_cast<uintptr_t>(b);
    return pa > pb ? (pa - pb) : (pb - pa);
}

void JniHook::InitJniHook(JNIEnv *env, int api_level) {
    registerNative(env);
    HookEnv.api_level = api_level;

    jclass clazz = env->FindClass("com/aiyakuaile/clonespace/engine/jnihook/jni/JniHook");
    if (clazz == nullptr) {
        env->ExceptionClear();
        ALOGE("InitJniHook: JniHook class missing");
        return;
    }
    jmethodID nativeOffsetId = env->GetStaticMethodID(clazz, "nativeOffset", "()V");
    jmethodID nativeOffset2Id = env->GetStaticMethodID(clazz, "nativeOffset2", "()V");

    jfieldID nativeOffsetFieldId = env->GetStaticFieldID(clazz, "NATIVE_OFFSET", "I");
    jfieldID nativeOffsetField2Id = env->GetStaticFieldID(clazz, "NATIVE_OFFSET_2", "I");

    jobject reflectedField1 = env->ToReflectedField(clazz, nativeOffsetFieldId, JNI_TRUE);
    jobject reflectedField2 = env->ToReflectedField(clazz, nativeOffsetField2Id, JNI_TRUE);
    void *nativeOffsetField = GetFieldMethod(env, reflectedField1);
    void *nativeOffsetField2 = GetFieldMethod(env, reflectedField2);
    if (reflectedField1 != nullptr) env->DeleteLocalRef(reflectedField1);
    if (reflectedField2 != nullptr) env->DeleteLocalRef(reflectedField2);

    void *nativeOffset = GetArtMethod(env, clazz, nativeOffsetId, true);
    void *nativeOffset2 = GetArtMethod(env, clazz, nativeOffset2Id, true);
    env->DeleteLocalRef(clazz);

    if (nativeOffset == nullptr || nativeOffset2 == nullptr ||
        nativeOffsetField == nullptr || nativeOffsetField2 == nullptr) {
        ALOGE("InitJniHook: failed to resolve ArtMethod/ArtField pointers");
        return;
    }

    HookEnv.art_field_size = absDiffPtr(nativeOffsetField2, nativeOffsetField);
    HookEnv.art_method_size = absDiffPtr(nativeOffset2, nativeOffset);
    // Sanity caps prevent out-of-bounds walks if ART lays out methods/fields non-adjacently.
    if (HookEnv.art_method_size == 0 || HookEnv.art_method_size > 128) {
        HookEnv.art_method_size = 64;
    }
    if (HookEnv.art_field_size == 0 || HookEnv.art_field_size > 64) {
        HookEnv.art_field_size = 32;
    }

    // 1. Locate JNI entry-point pointer offset within ArtMethod (bounded by word count, NOT bytes!).
    size_t maxMethodWords = HookEnv.art_method_size / sizeof(uintptr_t);
    auto artMethod = reinterpret_cast<uintptr_t *>(nativeOffset);
    HookEnv.art_method_native_offset = -1;
    for (size_t i = 0; i < maxMethodWords; ++i) {
        if (reinterpret_cast<void *>(artMethod[i]) == native_offset) {
            HookEnv.art_method_native_offset = static_cast<int>(i);
            break;
        }
    }
    if (HookEnv.art_method_native_offset < 0) {
        ALOGE("init jni hook error. art_method_native_offset not found! size=%zu", HookEnv.art_method_size);
        return;
    }

    // 2. Locate access_flags_ uint32_t offset within ArtMethod.
    // Match the guaranteed DEX Java flags (low 16 bits) + optional kAccPublicApi so
    // extra ART 14/15/16 runtime bits never break discovery.
    const uint32_t methodReqJavaFlags = kAccPublic | kAccStatic | kAccNative | kAccFinal;
    const uint32_t methodExactWithApi = methodReqJavaFlags |
            (api_level >= __ANDROID_API_Q__ ? kAccPublicApi : 0) |
            (api_level >= __ANDROID_API_S__ ? kAccNterpInvokeFastPathFlag : 0);

    size_t maxMethodU32 = HookEnv.art_method_size / sizeof(uint32_t);
    char *start = reinterpret_cast<char *>(artMethod);
    HookEnv.art_method_flags_offset = -1;

    // Pass 1: exact match for traditional ART layouts.
    for (size_t i = 1; i < maxMethodU32; ++i) {
        uint32_t value = *reinterpret_cast<uint32_t *>(start + i * sizeof(uint32_t));
        if (value == methodExactWithApi) {
            HookEnv.art_method_flags_offset = static_cast<int>(i * sizeof(uint32_t));
            break;
        }
    }
    // Pass 2: tolerant mask match for Android 14/15/16+ ART layouts with extra runtime bits.
    if (HookEnv.art_method_flags_offset < 0) {
        for (size_t i = 1; i < maxMethodU32; ++i) {
            uint32_t value = *reinterpret_cast<uint32_t *>(start + i * sizeof(uint32_t));
            if ((value & kAccJavaFlagsMask) == methodReqJavaFlags) {
                HookEnv.art_method_flags_offset = static_cast<int>(i * sizeof(uint32_t));
                break;
            }
        }
    }
    if (HookEnv.art_method_flags_offset < 0) {
        ALOGE("init jni hook error. art_method_flags_offset not found! size=%zu", HookEnv.art_method_size);
        return;
    }

    // 3. Locate access_flags_ uint32_t offset within ArtField.
    const uint32_t fieldReqJavaFlags = kAccPublic | kAccStatic | kAccFinal;
    const uint32_t fieldExactWithApi = fieldReqJavaFlags |
            (api_level >= __ANDROID_API_Q__ ? kAccPublicApi : 0);

    size_t maxFieldU32 = HookEnv.art_field_size / sizeof(uint32_t);
    char *fieldStart = reinterpret_cast<char *>(nativeOffsetField);
    HookEnv.art_field_flags_offset = -1;

    for (size_t i = 1; i < maxFieldU32; ++i) {
        uint32_t value = *reinterpret_cast<uint32_t *>(fieldStart + i * sizeof(uint32_t));
        if (value == fieldExactWithApi) {
            HookEnv.art_field_flags_offset = static_cast<int>(i * sizeof(uint32_t));
            break;
        }
    }
    if (HookEnv.art_field_flags_offset < 0) {
        for (size_t i = 1; i < maxFieldU32; ++i) {
            uint32_t value = *reinterpret_cast<uint32_t *>(fieldStart + i * sizeof(uint32_t));
            if ((value & kAccJavaFlagsMask) == fieldReqJavaFlags) {
                HookEnv.art_field_flags_offset = static_cast<int>(i * sizeof(uint32_t));
                break;
            }
        }
    }
    if (HookEnv.art_field_flags_offset < 0) {
        ALOGE("init jni hook error. art_field_flags_offset not found! size=%zu", HookEnv.art_field_size);
        return;
    }

    // 4. Store MethodUtils as a GlobalRef (previous code stored a dangling LocalRef!).
    jclass localMethodUtils = env->FindClass("com/aiyakuaile/clonespace/engine/jnihook/MethodUtils");
    if (localMethodUtils == nullptr) {
        env->ExceptionClear();
        ALOGE("InitJniHook: MethodUtils class missing");
        return;
    }
    if (HookEnv.method_utils_class != nullptr) {
        env->DeleteGlobalRef(HookEnv.method_utils_class);
    }
    HookEnv.method_utils_class = reinterpret_cast<jclass>(env->NewGlobalRef(localMethodUtils));
    env->DeleteLocalRef(localMethodUtils);

    HookEnv.get_method_desc_id = env->GetStaticMethodID(
            HookEnv.method_utils_class, "getDesc", "(Ljava/lang/reflect/Method;)Ljava/lang/String;");
    HookEnv.get_method_declaring_class_id = env->GetStaticMethodID(
            HookEnv.method_utils_class, "getDeclaringClass", "(Ljava/lang/reflect/Method;)Ljava/lang/String;");
    HookEnv.get_method_name_id = env->GetStaticMethodID(
            HookEnv.method_utils_class, "getMethodName", "(Ljava/lang/reflect/Method;)Ljava/lang/String;");

    ALOGD("JniHook initialized: methodSize=%zu nativeOff=%d flagsOff=%d fieldFlagsOff=%d",
          HookEnv.art_method_size, HookEnv.art_method_native_offset,
          HookEnv.art_method_flags_offset, HookEnv.art_field_flags_offset);
}
