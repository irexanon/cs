#include "FileSystemHook.h"
#include "IO.h"
#include "Log.h"
#include "xdl.h"
#include "Dobby/dobby.h"

#include <climits>
#include <cstdio>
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
static int (*orig_renameat)(int olddirfd, const char *oldpath, int newdirfd, const char *newpath) = nullptr;
static int (*orig_renameat2)(int olddirfd, const char *oldpath, int newdirfd, const char *newpath, unsigned int flags) = nullptr;
static int (*orig_fchmodat)(int dirfd, const char *pathname, mode_t mode, int flags) = nullptr;
static int (*orig_fchownat)(int dirfd, const char *pathname, uid_t owner, gid_t group, int flags) = nullptr;
static int (*orig_symlinkat)(const char *target, int newdirfd, const char *linkpath) = nullptr;
static int (*orig_utimensat)(int dirfd, const char *pathname, const struct timespec times[2], int flags) = nullptr;
static int (*orig_statfs64)(const char *path, struct statfs64 *buf) = nullptr;
static int (*orig_truncate64)(const char *path, off64_t length) = nullptr;
static FILE *(*orig_fopen)(const char *pathname, const char *mode) = nullptr;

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

int new_renameat(int olddirfd, const char *oldpath, int newdirfd, const char *newpath) {
    ScopedFsHookGuard guard;
    if (guard.active) {
        char oldBuf[PATH_MAX];
        char newBuf[PATH_MAX];
        const char *resolvedOld = oldpath;
        const char *resolvedNew = newpath;
        if (oldpath != nullptr && oldpath[0] == '/') {
            bool blocked = false;
            if (IO::redirectPath(oldpath, oldBuf, sizeof(oldBuf), &blocked)) {
                if (blocked) {
                    errno = ENOENT;
                    return -1;
                }
                resolvedOld = oldBuf;
            }
        }
        if (newpath != nullptr && newpath[0] == '/') {
            bool blocked = false;
            if (IO::redirectPath(newpath, newBuf, sizeof(newBuf), &blocked)) {
                if (blocked) {
                    errno = EACCES;
                    return -1;
                }
                resolvedNew = newBuf;
            }
        }
        return orig_renameat(olddirfd, resolvedOld, newdirfd, resolvedNew);
    }
    return orig_renameat(olddirfd, oldpath, newdirfd, newpath);
}

int new_renameat2(int olddirfd, const char *oldpath, int newdirfd, const char *newpath, unsigned int flags) {
    ScopedFsHookGuard guard;
    if (guard.active) {
        char oldBuf[PATH_MAX];
        char newBuf[PATH_MAX];
        const char *resolvedOld = oldpath;
        const char *resolvedNew = newpath;
        if (oldpath != nullptr && oldpath[0] == '/') {
            bool blocked = false;
            if (IO::redirectPath(oldpath, oldBuf, sizeof(oldBuf), &blocked)) {
                if (blocked) {
                    errno = ENOENT;
                    return -1;
                }
                resolvedOld = oldBuf;
            }
        }
        if (newpath != nullptr && newpath[0] == '/') {
            bool blocked = false;
            if (IO::redirectPath(newpath, newBuf, sizeof(newBuf), &blocked)) {
                if (blocked) {
                    errno = EACCES;
                    return -1;
                }
                resolvedNew = newBuf;
            }
        }
        return orig_renameat2(olddirfd, resolvedOld, newdirfd, resolvedNew, flags);
    }
    return orig_renameat2(olddirfd, oldpath, newdirfd, newpath, flags);
}

int new_fchmodat(int dirfd, const char *pathname, mode_t mode, int flags) {
    ScopedFsHookGuard guard;
    if (guard.active && pathname != nullptr && pathname[0] == '/') {
        char redirected[PATH_MAX];
        bool blocked = false;
        if (IO::redirectPath(pathname, redirected, sizeof(redirected), &blocked)) {
            if (blocked) {
                errno = ENOENT;
                return -1;
            }
            return orig_fchmodat(dirfd, redirected, mode, flags);
        }
    }
    return orig_fchmodat(dirfd, pathname, mode, flags);
}

int new_fchownat(int dirfd, const char *pathname, uid_t owner, gid_t group, int flags) {
    ScopedFsHookGuard guard;
    if (guard.active && pathname != nullptr && pathname[0] == '/') {
        char redirected[PATH_MAX];
        bool blocked = false;
        if (IO::redirectPath(pathname, redirected, sizeof(redirected), &blocked)) {
            if (blocked) {
                errno = ENOENT;
                return -1;
            }
            return orig_fchownat(dirfd, redirected, owner, group, flags);
        }
    }
    return orig_fchownat(dirfd, pathname, owner, group, flags);
}

int new_symlinkat(const char *target, int newdirfd, const char *linkpath) {
    ScopedFsHookGuard guard;
    if (guard.active) {
        char targetBuf[PATH_MAX];
        char linkBuf[PATH_MAX];
        const char *resolvedTarget = target;
        const char *resolvedLink = linkpath;
        if (target != nullptr && target[0] == '/') {
            bool blocked = false;
            if (IO::redirectPath(target, targetBuf, sizeof(targetBuf), &blocked) && !blocked) {
                resolvedTarget = targetBuf;
            }
        }
        if (linkpath != nullptr && linkpath[0] == '/') {
            bool blocked = false;
            if (IO::redirectPath(linkpath, linkBuf, sizeof(linkBuf), &blocked)) {
                if (blocked) {
                    errno = EACCES;
                    return -1;
                }
                resolvedLink = linkBuf;
            }
        }
        return orig_symlinkat(resolvedTarget, newdirfd, resolvedLink);
    }
    return orig_symlinkat(target, newdirfd, linkpath);
}

int new_utimensat(int dirfd, const char *pathname, const struct timespec times[2], int flags) {
    ScopedFsHookGuard guard;
    if (guard.active && pathname != nullptr && pathname[0] == '/') {
        char redirected[PATH_MAX];
        bool blocked = false;
        if (IO::redirectPath(pathname, redirected, sizeof(redirected), &blocked)) {
            if (blocked) {
                errno = ENOENT;
                return -1;
            }
            return orig_utimensat(dirfd, redirected, times, flags);
        }
    }
    return orig_utimensat(dirfd, pathname, times, flags);
}

int new_statfs64(const char *path, struct statfs64 *buf) {
    ScopedFsHookGuard guard;
    if (guard.active && path != nullptr && path[0] == '/') {
        char redirected[PATH_MAX];
        bool blocked = false;
        if (IO::redirectPath(path, redirected, sizeof(redirected), &blocked)) {
            if (blocked) {
                errno = ENOENT;
                return -1;
            }
            return orig_statfs64(redirected, buf);
        }
    }
    return orig_statfs64(path, buf);
}

int new_truncate64(const char *path, off64_t length) {
    ScopedFsHookGuard guard;
    if (guard.active && path != nullptr && path[0] == '/') {
        char redirected[PATH_MAX];
        bool blocked = false;
        if (IO::redirectPath(path, redirected, sizeof(redirected), &blocked)) {
            if (blocked) {
                errno = ENOENT;
                return -1;
            }
            return orig_truncate64(redirected, length);
        }
    }
    return orig_truncate64(path, length);
}

FILE *new_fopen(const char *pathname, const char *mode) {
    ScopedFsHookGuard guard;
    if (guard.active && pathname != nullptr && pathname[0] == '/') {
        char redirected[PATH_MAX];
        bool blocked = false;
        if (IO::redirectPath(pathname, redirected, sizeof(redirected), &blocked)) {
            if (blocked) {
                errno = ENOENT;
                return nullptr;
            }
            return orig_fopen(redirected, mode);
        }
    }
    return orig_fopen(pathname, mode);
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
    hookLibcSymbol(handle, "statfs64", new_statfs64, &orig_statfs64);
    hookLibcSymbol(handle, "mkdirat", new_mkdirat, &orig_mkdirat);
    hookLibcSymbol(handle, "unlinkat", new_unlinkat, &orig_unlinkat);
    hookLibcSymbol(handle, "renameat", new_renameat, &orig_renameat);
    hookLibcSymbol(handle, "renameat2", new_renameat2, &orig_renameat2);
    hookLibcSymbol(handle, "fchmodat", new_fchmodat, &orig_fchmodat);
    hookLibcSymbol(handle, "fchownat", new_fchownat, &orig_fchownat);
    hookLibcSymbol(handle, "symlinkat", new_symlinkat, &orig_symlinkat);
    hookLibcSymbol(handle, "utimensat", new_utimensat, &orig_utimensat);
    hookLibcSymbol(handle, "truncate64", new_truncate64, &orig_truncate64);
    hookLibcSymbol(handle, "fopen", new_fopen, &orig_fopen);

    xdl_close(handle);
}
