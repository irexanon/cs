#include "FileSystemHook.h"
#include "IO.h"
#include "Log.h"
#include "xdl.h"
#include "Dobby/dobby.h"

#include <climits>
#include <cstring>
#include <errno.h>
#include <fcntl.h>
#include <sys/stat.h>
#include <sys/vfs.h>
#include <unistd.h>

namespace {

thread_local bool g_in_fs_hook = false;

struct ScopedFsHookGuard {
    bool active;
    ScopedFsHookGuard() : active(!g_in_fs_hook) {
        if (active) {
            g_in_fs_hook = true;
        }
    }
    ~ScopedFsHookGuard() {
        if (active) {
            g_in_fs_hook = false;
        }
    }
};

static int (*orig___openat)(int dirfd, const char *pathname, int flags, int mode) = nullptr;
static int (*orig_faccessat)(int dirfd, const char *pathname, int mode, int flags) = nullptr;
static int (*orig_fstatat)(int dirfd, const char *pathname, struct stat *buf, int flags) = nullptr;
static ssize_t (*orig_readlinkat)(int dirfd, const char *pathname, char *buf, size_t bufsiz) = nullptr;
static int (*orig_statfs)(const char *path, struct statfs *buf) = nullptr;
static int (*orig_mkdirat)(int dirfd, const char *pathname, mode_t mode) = nullptr;
static int (*orig_unlinkat)(int dirfd, const char *pathname, int flags) = nullptr;

int new___openat(int dirfd, const char *pathname, int flags, int mode) {
    ScopedFsHookGuard guard;
    if (guard.active && pathname != nullptr && pathname[0] == '/') {
        char redirected[PATH_MAX];
        bool blocked = false;
        if (IO::redirectPath(pathname, redirected, sizeof(redirected), &blocked)) {
            if (blocked) {
                errno = ENOENT;
                return -1;
            }
            return orig___openat(dirfd, redirected, flags, mode);
        }
    }
    return orig___openat(dirfd, pathname, flags, mode);
}

int new_faccessat(int dirfd, const char *pathname, int mode, int flags) {
    ScopedFsHookGuard guard;
    if (guard.active && pathname != nullptr && pathname[0] == '/') {
        char redirected[PATH_MAX];
        bool blocked = false;
        if (IO::redirectPath(pathname, redirected, sizeof(redirected), &blocked)) {
            if (blocked) {
                errno = ENOENT;
                return -1;
            }
            return orig_faccessat(dirfd, redirected, mode, flags);
        }
    }
    return orig_faccessat(dirfd, pathname, mode, flags);
}

int new_fstatat(int dirfd, const char *pathname, struct stat *buf, int flags) {
    ScopedFsHookGuard guard;
    if (guard.active && pathname != nullptr && pathname[0] == '/') {
        char redirected[PATH_MAX];
        bool blocked = false;
        if (IO::redirectPath(pathname, redirected, sizeof(redirected), &blocked)) {
            if (blocked) {
                errno = ENOENT;
                return -1;
            }
            return orig_fstatat(dirfd, redirected, buf, flags);
        }
    }
    return orig_fstatat(dirfd, pathname, buf, flags);
}

ssize_t new_readlinkat(int dirfd, const char *pathname, char *buf, size_t bufsiz) {
    ScopedFsHookGuard guard;
    if (guard.active && pathname != nullptr && pathname[0] == '/') {
        char redirected[PATH_MAX];
        bool blocked = false;
        if (IO::redirectPath(pathname, redirected, sizeof(redirected), &blocked)) {
            if (blocked) {
                errno = ENOENT;
                return -1;
            }
            return orig_readlinkat(dirfd, redirected, buf, bufsiz);
        }
    }
    return orig_readlinkat(dirfd, pathname, buf, bufsiz);
}

int new_statfs(const char *path, struct statfs *buf) {
    ScopedFsHookGuard guard;
    if (guard.active && path != nullptr && path[0] == '/') {
        char redirected[PATH_MAX];
        bool blocked = false;
        if (IO::redirectPath(path, redirected, sizeof(redirected), &blocked)) {
            if (blocked) {
                errno = ENOENT;
                return -1;
            }
            return orig_statfs(redirected, buf);
        }
    }
    return orig_statfs(path, buf);
}

int new_mkdirat(int dirfd, const char *pathname, mode_t mode) {
    ScopedFsHookGuard guard;
    if (guard.active && pathname != nullptr && pathname[0] == '/') {
        char redirected[PATH_MAX];
        bool blocked = false;
        if (IO::redirectPath(pathname, redirected, sizeof(redirected), &blocked)) {
            if (blocked) {
                errno = EACCES;
                return -1;
            }
            return orig_mkdirat(dirfd, redirected, mode);
        }
    }
    return orig_mkdirat(dirfd, pathname, mode);
}

int new_unlinkat(int dirfd, const char *pathname, int flags) {
    ScopedFsHookGuard guard;
    if (guard.active && pathname != nullptr && pathname[0] == '/') {
        char redirected[PATH_MAX];
        bool blocked = false;
        if (IO::redirectPath(pathname, redirected, sizeof(redirected), &blocked)) {
            if (blocked) {
                errno = ENOENT;
                return -1;
            }
            return orig_unlinkat(dirfd, redirected, flags);
        }
    }
    return orig_unlinkat(dirfd, pathname, flags);
}

template <typename Fn>
void hookLibcSymbol(void *handle, const char *symbol, Fn replacement, Fn *original) {
    void *target = xdl_dsym(handle, symbol, nullptr);
    if (target == nullptr) {
        target = xdl_sym(handle, symbol, nullptr);
    }
    if (target == nullptr) {
        ALOGD("FileSystemHook: symbol %s not found, skipping", symbol);
        return;
    }
    if (DobbyHook(target, reinterpret_cast<void *>(replacement), reinterpret_cast<void **>(original)) == 0) {
        ALOGD("FileSystemHook: hooked %s", symbol);
    } else {
        ALOGE("FileSystemHook: failed to hook %s", symbol);
    }
}

bool g_fs_hooks_installed = false;

} // namespace

void FileSystemHook::init() {
    if (g_fs_hooks_installed) {
        return;
    }
    g_fs_hooks_installed = true;
    ALOGD("FileSystemHook: Installing native libc path-redirection hooks");

    void *handle = xdl_open("libc.so", XDL_DEFAULT);
    if (handle == nullptr) {
        ALOGE("FileSystemHook: Failed to open libc.so");
        return;
    }

    hookLibcSymbol(handle, "__openat", new___openat, &orig___openat);
    hookLibcSymbol(handle, "faccessat", new_faccessat, &orig_faccessat);
    hookLibcSymbol(handle, "fstatat", new_fstatat, &orig_fstatat);
    hookLibcSymbol(handle, "readlinkat", new_readlinkat, &orig_readlinkat);
    hookLibcSymbol(handle, "statfs", new_statfs, &orig_statfs);
    hookLibcSymbol(handle, "mkdirat", new_mkdirat, &orig_mkdirat);
    hookLibcSymbol(handle, "unlinkat", new_unlinkat, &orig_unlinkat);

    xdl_close(handle);
}
