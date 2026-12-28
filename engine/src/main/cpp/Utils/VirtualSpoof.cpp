#include <sys/system_properties.h>
#include <cinttypes>
#include <cstdio>
#include <cstring>
#include <map>
#include <memory>
#include <mutex>
#include <string>
#include <unordered_map>
#include "./xdl.h"
#include <android/log.h>
#include <dlfcn.h>
#include <unwind.h>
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

// Load base of this library, so its own frames are skipped when looking for the caller. Found on
// first use: a constructor could run before this file's C++ globals are initialized.
static const void *g_self_base = nullptr;

static bool is_self(const Dl_info &info) {
    if (g_self_base == nullptr) {
        Dl_info self{};
        if (dladdr(reinterpret_cast<const void *>(is_self), &self) != 0) {
            g_self_base = self.dli_fbase;
        }
    }
    return info.dli_fbase == g_self_base;
}

static bool starts_with(const char *s, const char *prefix) {
    return strncmp(s, prefix, strlen(prefix)) == 0;
}

static bool ends_with(const char *s, const char *suffix) {
    size_t n = strlen(s), m = strlen(suffix);
    return n >= m && strcmp(s + n - m, suffix) == 0;
}

// Properties the platform's own native code uses to pick drivers and HAL libraries: the Vulkan
// and EGL loaders, gralloc and codec clients look for files named after them. A chip that differs
// from the real one sends them to libraries the phone does not have, or down another vendor's code
// path, and the guest dies with no Java trace (e.g. MediaTek presets on a Snapdragon phone).
static bool is_chip_prop(const char *name) {
    if (name == nullptr) return false;
    if (strcmp(name, "ro.hardware") == 0 || strcmp(name, "ro.hardware.chipname") == 0
            || strcmp(name, "ro.board.platform") == 0 || strcmp(name, "ro.soc.manufacturer") == 0
            || strcmp(name, "ro.soc.model") == 0) {
        return true;
    }
    return starts_with(name, "ro.product.") && ends_with(name, "board");
}

struct Frames {
    uintptr_t pc[24];
    int count;
};

static _Unwind_Reason_Code collect_frame(struct _Unwind_Context *context, void *arg) {
    auto *frames = static_cast<Frames *>(arg);
    uintptr_t pc = _Unwind_GetIP(context);
    if (pc != 0) {
        frames->pc[frames->count++] = pc;
    }
    return frames->count < 24 ? _URC_NO_REASON : _URC_END_OF_STACK;
}

// Libraries that only pass a property read along. The caller is the first frame past them.
static bool is_property_plumbing(const Dl_info &info) {
    const char *path = info.dli_fname;
    return ends_with(path, "/libc.so") || ends_with(path, "/libbase.so")
           || ends_with(path, "/libcutils.so") || is_self(info);
}

// Whether the code reading a chip property should see the spoofed value. Java reads arrive through
// libandroid_runtime (SystemProperties) and the guest's own libraries live under /data; both see the
// clone's chip. Native code of the platform and the vendor sees the real one.
static bool caller_sees_spoof() {
    Frames frames{};
    _Unwind_Backtrace(collect_frame, &frames);
    for (int i = 0; i < frames.count; i++) {
        Dl_info info{};
        if (dladdr(reinterpret_cast<void *>(frames.pc[i]), &info) == 0 || info.dli_fname == nullptr) {
            continue;
        }
        const char *path = info.dli_fname;
        if (is_property_plumbing(info)) {
            continue;
        }
        if (ends_with(path, "/libandroid_runtime.so")) {
            return true;
        }
        return !(starts_with(path, "/system/") || starts_with(path, "/vendor/")
                 || starts_with(path, "/apex/") || starts_with(path, "/odm/")
                 || starts_with(path, "/system_ext/") || starts_with(path, "/product/"));
    }
    return true;
}

static bool lookupSpoofedLocked(const char *name, std::string &out) {
    if (name == nullptr) {
        return false;
    }
    if (g_spoofed_props.empty()) {
        return false;
    }
    auto it = g_spoofed_props.find(name);
    if (it != g_spoofed_props.end()) {
        out = it->second;
        return true;
    }
    return false;
}

static bool lookupSpoofedForCaller(const char *name, std::string &out) {
    bool found = false;
    {
        std::lock_guard<std::mutex> lock(g_spoof_mutex);
        found = lookupSpoofedLocked(name, out);
    }
    if (!found) {
        return false;
    }
    return !is_chip_prop(name) || caller_sees_spoof();
}

static bool is_fake_prop_ptr_locked(const prop_info *pi, const std::string &key) {
    auto it = g_fake_prop_infos.find(key);
    return it != g_fake_prop_infos.end()
            && reinterpret_cast<const prop_info *>(it->second->raw) == pi;
}

static int my_system_property_get(const char *name, char *value) {
    if (value == nullptr) {
        return 0;
    }
    std::string spoofed;
    if (lookupSpoofedForCaller(name, spoofed)) {
        strncpy(value, spoofed.c_str(), PROP_VALUE_MAX - 1);
        value[PROP_VALUE_MAX - 1] = '\0';
        return static_cast<int>(strlen(value));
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
        // Reuse the genuine kernel prop_info* so __system_property_serial() stays valid
        // and platform callers filtered out by caller_sees_spoof() can fall back cleanly.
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
        bool has_key = false;
        bool is_fake = false;
        bool found_override = false;
        {
            std::lock_guard<std::mutex> lock(g_spoof_mutex);
            auto kit = g_prop_info_keys.find(pi);
            if (kit != g_prop_info_keys.end()) {
                key = kit->second;
                has_key = true;
                is_fake = is_fake_prop_ptr_locked(pi, key);
                found_override = lookupSpoofedLocked(key.c_str(), spoofed);
            }
        }
        if (has_key && found_override && (!is_chip_prop(key.c_str()) || caller_sees_spoof())) {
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
        if (is_fake) {
            if (name != nullptr) {
                strncpy(name, key.c_str(), PROP_NAME_MAX - 1);
                name[PROP_NAME_MAX - 1] = '\0';
            }
            if (value != nullptr) {
                value[0] = '\0';
            }
            return 0;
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
        bool has_key = false;
        bool is_fake = false;
        bool found_override = false;
        {
            std::lock_guard<std::mutex> lock(g_spoof_mutex);
            auto kit = g_prop_info_keys.find(pi);
            if (kit != g_prop_info_keys.end()) {
                key = kit->second;
                has_key = true;
                is_fake = is_fake_prop_ptr_locked(pi, key);
                found_override = lookupSpoofedLocked(key.c_str(), spoofed);
            }
        }
        if (has_key && found_override && (!is_chip_prop(key.c_str()) || caller_sees_spoof())) {
            callback(cookie, key.c_str(), spoofed.c_str(), 1u);
            return;
        }
        if (is_fake) {
            callback(cookie, key.c_str(), "", 1u);
            return;
        }
    }
    if (orig_system_property_read_callback != nullptr) {
        orig_system_property_read_callback(pi, callback, cookie);
    }
}

// A native bridge can map guest libc code as read-only data and execute translated copies.
static bool is_executable_address(void *address) {
    FILE *maps = fopen("/proc/self/maps", "r");
    if (maps == nullptr) return false;
    bool executable = false;
    char line[512], perm[5];
    uintptr_t start, end, target = reinterpret_cast<uintptr_t>(address);
    while (fgets(line, sizeof(line), maps)) {
        if (sscanf(line, "%" SCNxPTR "-%" SCNxPTR " %4s", &start, &end, perm) == 3
                && start <= target && target < end) {
            executable = perm[2] == 'x';
            break;
        }
    }
    fclose(maps);
    return executable;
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
    if (!is_executable_address(target)) {
        LOGD("VirtualSpoof: symbol %s has no executable mapping", sym);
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
