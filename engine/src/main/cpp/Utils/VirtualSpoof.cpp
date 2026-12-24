#include <sys/system_properties.h>
#include <cstring>
#include <map>
#include <memory>
#include <mutex>
#include <string>
#include <unordered_map>
#include "./xdl.h"
#include <android/log.h>
#include <dlfcn.h>
#include "Dobby/dobby.h"
#include "VirtualSpoof.h"

#define LOG_TAG "VirtualSpoof"
#define LOGD(...) __android_log_print(ANDROID_LOG_DEBUG, LOG_TAG, __VA_ARGS__)

namespace {

struct FakePropStorage {
    alignas(16) char raw[256] = {};
};

static std::map<std::string, std::string> g_spoofed_props;
// Maps prop_info* (real kernel pointer OR aligned FakePropStorage) -> property key.
static std::unordered_map<const prop_info *, std::string> g_prop_info_keys;
static std::unordered_map<std::string, std::unique_ptr<FakePropStorage>> g_fake_prop_infos;
static std::mutex g_spoof_mutex;

static int (*orig_system_property_get)(const char *name, char *value) = nullptr;
static const prop_info *(*orig_system_property_find)(const char *name) = nullptr;
static int (*orig_system_property_read)(const prop_info *pi, char *name, char *value) = nullptr;
static void (*orig_system_property_read_callback)(
        const prop_info *pi,
        void (*callback)(void *cookie, const char *name, const char *value, uint32_t serial),
        void *cookie) = nullptr;

static bool lookupSpoofedLocked(const char *name, std::string &out) {
    if (name == nullptr) {
        return false;
    }
    auto it = g_spoofed_props.find(name);
    if (it != g_spoofed_props.end()) {
        out = it->second;
        return true;
    }
    return false;
}

static int my_system_property_get(const char *name, char *value) {
    if (value == nullptr) {
        return 0;
    }
    if (name != nullptr) {
        std::lock_guard<std::mutex> lock(g_spoof_mutex);
        auto it = g_spoofed_props.find(name);
        if (it != g_spoofed_props.end()) {
            strncpy(value, it->second.c_str(), PROP_VALUE_MAX - 1);
            value[PROP_VALUE_MAX - 1] = '\0';
            return static_cast<int>(strlen(value));
        }
    }
    if (orig_system_property_get != nullptr) {
        return orig_system_property_get(name, value);
    }
    value[0] = '\0';
    return 0;
}

static const prop_info *my_system_property_find(const char *name) {
    const prop_info *real_pi = orig_system_property_find != nullptr
            ? orig_system_property_find(name)
            : nullptr;
    if (name == nullptr) {
        return real_pi;
    }
    std::lock_guard<std::mutex> lock(g_spoof_mutex);
    if (g_spoofed_props.find(name) == g_spoofed_props.end()) {
        return real_pi;
    }
    if (real_pi != nullptr) {
        // Reuse the genuine kernel prop_info* so __system_property_serial() stays valid.
        g_prop_info_keys[real_pi] = name;
        return real_pi;
    }
    auto it = g_fake_prop_infos.find(name);
    if (it == g_fake_prop_infos.end()) {
        auto storage = std::make_unique<FakePropStorage>();
        const prop_info *fake_pi = reinterpret_cast<const prop_info *>(storage->raw);
        g_prop_info_keys[fake_pi] = name;
        g_fake_prop_infos.emplace(name, std::move(storage));
        return fake_pi;
    }
    return reinterpret_cast<const prop_info *>(it->second->raw);
}

static int my_system_property_read(const prop_info *pi, char *name, char *value) {
    if (pi != nullptr) {
        std::string key;
        std::string spoofed;
        bool matched = false;
        {
            std::lock_guard<std::mutex> lock(g_spoof_mutex);
            auto kit = g_prop_info_keys.find(pi);
            if (kit != g_prop_info_keys.end()) {
                key = kit->second;
                matched = lookupSpoofedLocked(key.c_str(), spoofed);
            }
        }
        if (matched) {
            if (name != nullptr) {
                strncpy(name, key.c_str(), PROP_NAME_MAX - 1);
                name[PROP_NAME_MAX - 1] = '\0';
            }
            if (value != nullptr) {
                strncpy(value, spoofed.c_str(), PROP_VALUE_MAX - 1);
                value[PROP_VALUE_MAX - 1] = '\0';
                return static_cast<int>(strlen(value));
            }
            return static_cast<int>(spoofed.size());
        }
    }
    if (orig_system_property_read != nullptr) {
        return orig_system_property_read(pi, name, value);
    }
    if (value != nullptr) {
        value[0] = '\0';
    }
    return 0;
}

static void my_system_property_read_callback(
        const prop_info *pi,
        void (*callback)(void *cookie, const char *name, const char *value, uint32_t serial),
        void *cookie) {
    if (pi != nullptr && callback != nullptr) {
        std::string key;
        std::string spoofed;
        bool matched = false;
        {
            std::lock_guard<std::mutex> lock(g_spoof_mutex);
            auto kit = g_prop_info_keys.find(pi);
            if (kit != g_prop_info_keys.end()) {
                key = kit->second;
                matched = lookupSpoofedLocked(key.c_str(), spoofed);
            }
        }
        if (matched) {
            callback(cookie, key.c_str(), spoofed.c_str(), 1u);
            return;
        }
    }
    if (orig_system_property_read_callback != nullptr) {
        orig_system_property_read_callback(pi, callback, cookie);
    }
}

template <typename Fn>
static void hookPropSym(void *handle, const char *sym, Fn replacement, Fn *original) {
    void *target = xdl_dsym(handle, sym, nullptr);
    if (target == nullptr) {
        target = xdl_sym(handle, sym, nullptr);
    }
    if (target == nullptr) {
        LOGD("VirtualSpoof: symbol %s not found", sym);
        return;
    }
    if (DobbyHook(target, reinterpret_cast<void *>(replacement), reinterpret_cast<void **>(original)) == 0) {
        LOGD("VirtualSpoof: hooked %s", sym);
    } else {
        LOGD("VirtualSpoof: failed to hook %s", sym);
    }
}

static void install_property_hooks() {
    void *handle = xdl_open("libc.so", XDL_DEFAULT);
    if (handle == nullptr) {
        LOGD("VirtualSpoof: xdl_open libc.so failed");
        return;
    }
    hookPropSym(handle, "__system_property_get", my_system_property_get, &orig_system_property_get);
    hookPropSym(handle, "__system_property_find", my_system_property_find, &orig_system_property_find);
    hookPropSym(handle, "__system_property_read", my_system_property_read, &orig_system_property_read);
    hookPropSym(handle, "__system_property_read_callback", my_system_property_read_callback, &orig_system_property_read_callback);
    xdl_close(handle);
}

} // namespace

void virtual_spoof_set_properties(JNIEnv *env, jobjectArray keys, jobjectArray values) {
    if (keys == nullptr || values == nullptr) {
        return;
    }
    jsize count = env->GetArrayLength(keys);
    jsize valCount = env->GetArrayLength(values);
    if (valCount < count) {
        count = valCount;
    }
    std::map<std::string, std::string> next;
    for (jsize i = 0; i < count; i++) {
        auto key = reinterpret_cast<jstring>(env->GetObjectArrayElement(keys, i));
        auto value = reinterpret_cast<jstring>(env->GetObjectArrayElement(values, i));
        if (key != nullptr && value != nullptr) {
            const char *key_chars = env->GetStringUTFChars(key, nullptr);
            const char *value_chars = env->GetStringUTFChars(value, nullptr);
            if (key_chars != nullptr && value_chars != nullptr) {
                next[key_chars] = value_chars;
            }
            if (key_chars != nullptr) {
                env->ReleaseStringUTFChars(key, key_chars);
            }
            if (value_chars != nullptr) {
                env->ReleaseStringUTFChars(value, value_chars);
            }
        }
        if (key != nullptr) {
            env->DeleteLocalRef(key);
        }
        if (value != nullptr) {
            env->DeleteLocalRef(value);
        }
    }
    {
        std::lock_guard<std::mutex> lock(g_spoof_mutex);
        g_spoofed_props = std::move(next);
    }
    LOGD("VirtualSpoof: %d spoofed properties installed", static_cast<int>(count));
}

__attribute__((constructor)) void init_virtual_spoof() {
    install_property_hooks();
    LOGD("VirtualSpoof: property hooks loaded (get/find/read/read_callback)");
}
