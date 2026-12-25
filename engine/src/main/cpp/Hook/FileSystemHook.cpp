#include "FileSystemHook.h"
#include "IO.h"
#include "Log.h"
#include "Utils/AntiDetection.h"
#include "xdl.h"
#include "Dobby/dobby.h"

#include <climits>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <dlfcn.h>
#include <errno.h>
#include <fcntl.h>
#include <link.h>
#include <mutex>
#include <string>
#include <sys/stat.h>
#include <sys/syscall.h>
#include <sys/vfs.h>
#include <unistd.h>
#include <unordered_map>

#ifndef MFD_CLOEXEC
#define MFD_CLOEXEC 0x0001U
#endif
#ifndef SYS_memfd_create
#if defined(__aarch64__)
#define SYS_memfd_create 279
#elif defined(__arm__)
#define SYS_memfd_create 385
#elif defined(__x86_64__)
#define SYS_memfd_create 319
#elif defined(__i386__)
#define SYS_memfd_create 356
#endif
#endif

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
static int (*orig_statx)(int dirfd, const char *pathname, int flags, unsigned int mask, void *statxbuf) = nullptr;
static ssize_t (*orig_readlinkat)(int dirfd, const char *pathname, char *buf, size_t bufsiz) = nullptr;
static int (*orig_statfs)(const char *path, struct statfs *buf) = nullptr;
static int (*orig_mkdirat)(int dirfd, const char *pathname, mode_t mode) = nullptr;
static int (*orig_unlinkat)(int dirfd, const char *pathname, int flags) = nullptr;
static int (*orig_renameat)(int olddirfd, const char *oldpath, int newdirfd, const char *newpath) = nullptr;
static int (*orig_renameat2)(int olddirfd, const char *oldpath, int newdirfd, const char *newpath, unsigned int flags) = nullptr;
static int (*orig_linkat)(int olddirfd, const char *oldpath, int newdirfd, const char *newpath, int flags) = nullptr;
static int (*orig_fchmodat)(int dirfd, const char *pathname, mode_t mode, int flags) = nullptr;
static int (*orig_fchownat)(int dirfd, const char *pathname, uid_t owner, gid_t group, int flags) = nullptr;
static int (*orig_symlinkat)(const char *target, int newdirfd, const char *linkpath) = nullptr;
static int (*orig_utimensat)(int dirfd, const char *pathname, const struct timespec times[2], int flags) = nullptr;
static int (*orig_statfs64)(const char *path, struct statfs64 *buf) = nullptr;
static int (*orig_truncate64)(const char *path, off64_t length) = nullptr;
static int (*orig_chdir)(const char *path) = nullptr;
static char *(*orig_getcwd)(char *buf, size_t size) = nullptr;
static FILE *(*orig_fopen)(const char *pathname, const char *mode) = nullptr;

static int (*orig_execve)(const char *pathname, char *const argv[], char *const envp[]) = nullptr;
static void *(*orig___loader_dlopen)(const char *filename, int flags, const void *caller_addr) = nullptr;
static void *(*orig___loader_android_dlopen_ext)(const char *filename, int flags, const void *extinfo, const void *caller_addr) = nullptr;
static int (*orig_dl_iterate_phdr)(int (*callback)(struct dl_phdr_info *, size_t, void *), void *data) = nullptr;
static int (*orig_dladdr)(const void *addr, Dl_info *info) = nullptr;

std::mutex g_dladdr_cache_mutex;
std::unordered_map<std::string, std::string> g_dladdr_interned;

const char *internCleanPath(const char *cleanPath) {
    std::lock_guard<std::mutex> lock(g_dladdr_cache_mutex);
    auto it = g_dladdr_interned.find(cleanPath);
    if (it != g_dladdr_interned.end()) {
        return it->second.c_str();
    }
    auto res = g_dladdr_interned.emplace(cleanPath, cleanPath);
    return res.first->second.c_str();
}

enum class ProcFilterKind {
    None,
    Maps,
    Mounts,
    Status,
    Comm,
    Cmdline
};

ProcFilterKind classifyProcPath(const char *path) {
    if (path == nullptr || strncmp(path, "/proc/", 6) != 0) {
        return ProcFilterKind::None;
    }
    const char *rest = path + 6;
    const char *slash = strchr(rest, '/');
    if (slash == nullptr || slash == rest) {
        return ProcFilterKind::None;
    }
    // Accept /proc/self/... or /proc/<own-pid>/...
    bool isSelf = (strncmp(rest, "self/", 5) == 0);
    bool isOwnPid = false;
    if (!isSelf) {
        for (const char *p = rest; p < slash; ++p) {
            if (*p < '0' || *p > '9') {
                return ProcFilterKind::None;
            }
        }
        pid_t reqPid = static_cast<pid_t>(atoi(rest));
        isOwnPid = (reqPid == getpid());
    }
    const char *leaf = slash + 1;
    if (strcmp(leaf, "maps") == 0 || strcmp(leaf, "smaps") == 0) {
        return ProcFilterKind::Maps;
    }
    if (strcmp(leaf, "mounts") == 0 || strcmp(leaf, "mountinfo") == 0) {
        return ProcFilterKind::Mounts;
    }
    if (isSelf || isOwnPid) {
        if (strcmp(leaf, "status") == 0) {
            return ProcFilterKind::Status;
        }
        if (strcmp(leaf, "comm") == 0) {
            return ProcFilterKind::Comm;
        }
        if (strcmp(leaf, "cmdline") == 0) {
            return ProcFilterKind::Cmdline;
        }
    }
    return ProcFilterKind::None;
}

bool writeAll(int fd, const char *data, size_t len) {
    size_t written = 0;
    while (written < len) {
        ssize_t n = write(fd, data + written, len - written);
        if (n <= 0) {
            if (n < 0 && errno == EINTR) continue;
            return false;
        }
        written += static_cast<size_t>(n);
    }
    return true;
}

int createMemFdWithContent(const char *data, size_t len) {
#ifdef SYS_memfd_create
    int memFd = static_cast<int>(syscall(SYS_memfd_create, "", MFD_CLOEXEC));
    if (memFd < 0) {
        return -1;
    }
    if (len > 0 && !writeAll(memFd, data, len)) {
        close(memFd);
        return -1;
    }
    lseek(memFd, 0, SEEK_SET);
    return memFd;
#else
    return -1;
#endif
}

int openFilteredProcFd(int dirfd, const char *pathname, int flags, int mode, ProcFilterKind kind) {
    if (kind == ProcFilterKind::Comm) {
        std::string comm;
        if (AntiDetection::getGuestCommName(comm)) {
            comm.push_back('\n');
            int memFd = createMemFdWithContent(comm.data(), comm.size());
            if (memFd >= 0) {
                return memFd;
            }
        }
        return orig___openat(dirfd, pathname, flags, mode);
    }
    if (kind == ProcFilterKind::Cmdline) {
        std::string procName;
        if (AntiDetection::getGuestProcessName(procName)) {
            procName.push_back('\0');
            int memFd = createMemFdWithContent(procName.data(), procName.size());
            if (memFd >= 0) {
                return memFd;
            }
        }
        return orig___openat(dirfd, pathname, flags, mode);
    }

    int rawFd = orig___openat(dirfd, pathname, flags, mode);
    if (rawFd < 0) {
        return rawFd;
    }
#ifdef SYS_memfd_create
    int memFd = static_cast<int>(syscall(SYS_memfd_create, "", MFD_CLOEXEC));
    if (memFd < 0) {
        return rawFd;
    }
    std::string pending;
    std::string filteredOut;
    std::string rewrittenLine;
    filteredOut.reserve(8192);
    char buf[4096];
    ssize_t n;
    bool readError = false;

    auto processLine = [&](const std::string &line) {
        if (kind == ProcFilterKind::Maps) {
            if (AntiDetection::rewriteMapsLine(line, rewrittenLine)) {
                filteredOut.append(rewrittenLine);
            }
        } else if (kind == ProcFilterKind::Status) {
            AntiDetection::rewriteStatusLine(line, rewrittenLine);
            filteredOut.append(rewrittenLine);
        } else {
            if (!AntiDetection::shouldFilterMountLine(line.c_str())) {
                filteredOut.append(line);
            }
        }
    };

    while (true) {
        n = read(rawFd, buf, sizeof(buf));
        if (n > 0) {
            pending.append(buf, static_cast<size_t>(n));
            size_t start = 0;
            size_t nl;
            while ((nl = pending.find('\n', start)) != std::string::npos) {
                std::string line = pending.substr(start, nl - start + 1);
                processLine(line);
                if (filteredOut.size() >= 16384) {
                    if (!writeAll(memFd, filteredOut.data(), filteredOut.size())) {
                        close(memFd);
                        lseek(rawFd, 0, SEEK_SET);
                        return rawFd;
                    }
                    filteredOut.clear();
                }
                start = nl + 1;
            }
            if (start > 0) {
                pending.erase(0, start);
            }
            if (pending.size() > 1024 * 1024) {
                filteredOut.append(pending);
                pending.clear();
            }
        } else if (n == 0) {
            break;
        } else {
            if (errno == EINTR) {
                continue;
            }
            readError = true;
            break;
        }
    }
    if (readError) {
        close(memFd);
        lseek(rawFd, 0, SEEK_SET);
        return rawFd;
    }
    if (!pending.empty()) {
        processLine(pending);
    }
    if (!filteredOut.empty() && !writeAll(memFd, filteredOut.data(), filteredOut.size())) {
        close(memFd);
        lseek(rawFd, 0, SEEK_SET);
        return rawFd;
    }
    close(rawFd);
    lseek(memFd, 0, SEEK_SET);
    return memFd;
#else
    return rawFd;
#endif
}

bool isBlockedBinaryBasename(const char *pathname) {
    if (pathname == nullptr) return false;
    const char *slash = strrchr(pathname, '/');
    const char *base = (slash != nullptr) ? (slash + 1) : pathname;
    return strcmp(base, "su") == 0 ||
           strcmp(base, "magisk") == 0 ||
           strcmp(base, "daemonsu") == 0 ||
           strcmp(base, "sugote") == 0 ||
           strcmp(base, "ksud") == 0 ||
           strcmp(base, "apd") == 0;
}

int new___openat(int dirfd, const char *pathname, int flags, int mode) {
    ScopedFsHookGuard guard;
    if (guard.active && pathname != nullptr && pathname[0] == '/') {
        if ((flags & O_ACCMODE) == O_RDONLY) {
            ProcFilterKind procKind = classifyProcPath(pathname);
            if (procKind != ProcFilterKind::None) {
                return openFilteredProcFd(dirfd, pathname, flags, mode, procKind);
            }
        }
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

int new_statx(int dirfd, const char *pathname, int flags, unsigned int mask, void *statxbuf) {
    ScopedFsHookGuard guard;
    if (guard.active && pathname != nullptr && pathname[0] == '/') {
        char redirected[PATH_MAX];
        bool blocked = false;
        if (IO::redirectPath(pathname, redirected, sizeof(redirected), &blocked)) {
            if (blocked) {
                errno = ENOENT;
                return -1;
            }
            return orig_statx(dirfd, redirected, flags, mask, statxbuf);
        }
    }
    return orig_statx(dirfd, pathname, flags, mask, statxbuf);
}

ssize_t new_readlinkat(int dirfd, const char *pathname, char *buf, size_t bufsiz) {
    ScopedFsHookGuard guard;
    ssize_t res;
    if (guard.active && pathname != nullptr && pathname[0] == '/') {
        char redirected[PATH_MAX];
        bool blocked = false;
        if (IO::redirectPath(pathname, redirected, sizeof(redirected), &blocked)) {
            if (blocked) {
                errno = ENOENT;
                return -1;
            }
            res = orig_readlinkat(dirfd, redirected, buf, bufsiz);
        } else {
            res = orig_readlinkat(dirfd, pathname, buf, bufsiz);
        }
        // Reverse-translate returned target (critical for /proc/self/fd/N & symlinks).
        if (res > 0 && buf != nullptr && static_cast<size_t>(res) < PATH_MAX) {
            char rawTarget[PATH_MAX];
            memcpy(rawTarget, buf, static_cast<size_t>(res));
            rawTarget[res] = '\0';
            if (strstr(rawTarget, "/silospace/") != nullptr) {
                char cleanTarget[PATH_MAX];
                if (IO::reverseRedirectPath(rawTarget, cleanTarget, sizeof(cleanTarget))) {
                    size_t cleanLen = strlen(cleanTarget);
                    size_t copyLen = cleanLen < bufsiz ? cleanLen : bufsiz;
                    memcpy(buf, cleanTarget, copyLen);
                    return static_cast<ssize_t>(copyLen);
                }
            }
        }
        return res;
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

int new_linkat(int olddirfd, const char *oldpath, int newdirfd, const char *newpath, int flags) {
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
        return orig_linkat(olddirfd, resolvedOld, newdirfd, resolvedNew, flags);
    }
    return orig_linkat(olddirfd, oldpath, newdirfd, newpath, flags);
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

int new_chdir(const char *path) {
    ScopedFsHookGuard guard;
    if (guard.active && path != nullptr && path[0] == '/') {
        char redirected[PATH_MAX];
        bool blocked = false;
        if (IO::redirectPath(path, redirected, sizeof(redirected), &blocked)) {
            if (blocked) {
                errno = ENOENT;
                return -1;
            }
            return orig_chdir(redirected);
        }
    }
    return orig_chdir(path);
}

char *new_getcwd(char *buf, size_t size) {
    ScopedFsHookGuard guard;
    char *res = orig_getcwd(buf, size);
    if (guard.active && res != nullptr && strstr(res, "/silospace/") != nullptr) {
        char clean[PATH_MAX];
        if (IO::reverseRedirectPath(res, clean, sizeof(clean))) {
            if (buf == nullptr) {
                char *dup = strdup(clean);
                if (dup != nullptr) {
                    free(res);
                    return dup;
                }
            } else {
                size_t cleanLen = strlen(clean);
                if (cleanLen + 1 <= size) {
                    memcpy(buf, clean, cleanLen + 1);
                    return buf;
                }
            }
        }
    }
    return res;
}

FILE *new_fopen(const char *pathname, const char *mode) {
    ScopedFsHookGuard guard;
    if (guard.active && pathname != nullptr && pathname[0] == '/') {
        if (mode != nullptr && mode[0] == 'r' && strchr(mode, '+') == nullptr && orig___openat != nullptr) {
            ProcFilterKind procKind = classifyProcPath(pathname);
            if (procKind != ProcFilterKind::None) {
                int fd = openFilteredProcFd(AT_FDCWD, pathname, O_RDONLY | O_CLOEXEC, 0, procKind);
                if (fd >= 0) {
                    FILE *fp = fdopen(fd, "r");
                    if (fp != nullptr) {
                        return fp;
                    }
                    close(fd);
                }
            }
        }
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

int new_execve(const char *pathname, char *const argv[], char *const envp[]) {
    ScopedFsHookGuard guard;
    if (guard.active && pathname != nullptr) {
        if (AntiDetection::isHideRootEnabled() &&
            (AntiDetection::shouldBlockPath(pathname) || isBlockedBinaryBasename(pathname))) {
            errno = ENOENT;
            return -1;
        }
        if (pathname[0] == '/') {
            char redirected[PATH_MAX];
            bool blocked = false;
            if (IO::redirectPath(pathname, redirected, sizeof(redirected), &blocked)) {
                if (blocked) {
                    errno = ENOENT;
                    return -1;
                }
                return orig_execve(redirected, argv, envp);
            }
        }
    }
    return orig_execve(pathname, argv, envp);
}

void *new___loader_dlopen(const char *filename, int flags, const void *caller_addr) {
    ScopedFsHookGuard guard;
    if (guard.active && filename != nullptr && filename[0] == '/') {
        char redirected[PATH_MAX];
        bool blocked = false;
        if (IO::redirectPath(filename, redirected, sizeof(redirected), &blocked)) {
            if (blocked) {
                return nullptr;
            }
            return orig___loader_dlopen(redirected, flags, caller_addr);
        }
    }
    return orig___loader_dlopen(filename, flags, caller_addr);
}

void *new___loader_android_dlopen_ext(const char *filename, int flags, const void *extinfo, const void *caller_addr) {
    ScopedFsHookGuard guard;
    if (guard.active && filename != nullptr && filename[0] == '/') {
        char redirected[PATH_MAX];
        bool blocked = false;
        if (IO::redirectPath(filename, redirected, sizeof(redirected), &blocked)) {
            if (blocked) {
                return nullptr;
            }
            return orig___loader_android_dlopen_ext(redirected, flags, extinfo, caller_addr);
        }
    }
    return orig___loader_android_dlopen_ext(filename, flags, extinfo, caller_addr);
}

struct PhdrCallbackCtx {
    int (*userCb)(struct dl_phdr_info *, size_t, void *);
    void *userData;
};

int filteredPhdrCallback(struct dl_phdr_info *info, size_t size, void *data) {
    auto *ctx = reinterpret_cast<PhdrCallbackCtx *>(data);
    if (info != nullptr && info->dlpi_name != nullptr && info->dlpi_name[0] != '\0') {
        if (AntiDetection::shouldFilterMapsLine(info->dlpi_name)) {
            return 0;
        }
        if (strstr(info->dlpi_name, "/silospace/") != nullptr) {
            char cleanName[PATH_MAX];
            if (IO::reverseRedirectPath(info->dlpi_name, cleanName, sizeof(cleanName))) {
                struct dl_phdr_info copy = *info;
                copy.dlpi_name = cleanName;
                return ctx->userCb(&copy, size, ctx->userData);
            }
            return 0;
        }
    }
    return ctx->userCb(info, size, ctx->userData);
}

int new_dl_iterate_phdr(int (*callback)(struct dl_phdr_info *, size_t, void *), void *data) {
    ScopedFsHookGuard guard;
    if (guard.active && callback != nullptr) {
        PhdrCallbackCtx ctx{callback, data};
        return orig_dl_iterate_phdr(filteredPhdrCallback, &ctx);
    }
    return orig_dl_iterate_phdr(callback, data);
}

int new_dladdr(const void *addr, Dl_info *info) {
    ScopedFsHookGuard guard;
    int res = orig_dladdr(addr, info);
    if (guard.active && res != 0 && info != nullptr && info->dli_fname != nullptr) {
        if (strstr(info->dli_fname, "/silospace/") != nullptr) {
            char clean[PATH_MAX];
            if (IO::reverseRedirectPath(info->dli_fname, clean, sizeof(clean))) {
                info->dli_fname = internCleanPath(clean);
            }
        }
    }
    return res;
}

template <typename Fn>
bool hookLibcSymbol(void *handle, const char *symbol, Fn replacement, Fn *original) {
    void *target = xdl_dsym(handle, symbol, nullptr);
    if (target == nullptr) {
        target = xdl_sym(handle, symbol, nullptr);
    }
    if (target == nullptr) {
        ALOGD("FileSystemHook: symbol %s not found, skipping", symbol);
        return false;
    }
    if (DobbyHook(target, reinterpret_cast<void *>(replacement), reinterpret_cast<void **>(original)) == 0) {
        ALOGD("FileSystemHook: hooked %s", symbol);
        return true;
    } else {
        ALOGE("FileSystemHook: failed to hook %s", symbol);
        return false;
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
    hookLibcSymbol(handle, "statx", new_statx, &orig_statx);
    hookLibcSymbol(handle, "readlinkat", new_readlinkat, &orig_readlinkat);
    hookLibcSymbol(handle, "statfs", new_statfs, &orig_statfs);
    hookLibcSymbol(handle, "statfs64", new_statfs64, &orig_statfs64);
    hookLibcSymbol(handle, "mkdirat", new_mkdirat, &orig_mkdirat);
    hookLibcSymbol(handle, "unlinkat", new_unlinkat, &orig_unlinkat);
    hookLibcSymbol(handle, "renameat", new_renameat, &orig_renameat);
    hookLibcSymbol(handle, "renameat2", new_renameat2, &orig_renameat2);
    hookLibcSymbol(handle, "linkat", new_linkat, &orig_linkat);
    hookLibcSymbol(handle, "fchmodat", new_fchmodat, &orig_fchmodat);
    hookLibcSymbol(handle, "fchownat", new_fchownat, &orig_fchownat);
    hookLibcSymbol(handle, "symlinkat", new_symlinkat, &orig_symlinkat);
    hookLibcSymbol(handle, "utimensat", new_utimensat, &orig_utimensat);
    hookLibcSymbol(handle, "truncate64", new_truncate64, &orig_truncate64);
    hookLibcSymbol(handle, "chdir", new_chdir, &orig_chdir);
    hookLibcSymbol(handle, "getcwd", new_getcwd, &orig_getcwd);
    hookLibcSymbol(handle, "fopen", new_fopen, &orig_fopen);
    hookLibcSymbol(handle, "execve", new_execve, &orig_execve);

    xdl_close(handle);

    const char *linkerName = (sizeof(void *) == 8) ? "linker64" : "linker";
    bool hookedLoaderDlopen = false;
    bool hookedLoaderDlopenExt = false;
    void *linkerHandle = xdl_open(linkerName, XDL_DEFAULT);
    if (linkerHandle != nullptr) {
        hookedLoaderDlopen = hookLibcSymbol(linkerHandle, "__loader_dlopen", new___loader_dlopen, &orig___loader_dlopen);
        hookedLoaderDlopenExt = hookLibcSymbol(linkerHandle, "__loader_android_dlopen_ext", new___loader_android_dlopen_ext, &orig___loader_android_dlopen_ext);
        xdl_close(linkerHandle);
    }
    void *dlHandle = xdl_open("libdl.so", XDL_DEFAULT);
    if (dlHandle != nullptr) {
        if (!hookedLoaderDlopen) {
            hookLibcSymbol(dlHandle, "__loader_dlopen", new___loader_dlopen, &orig___loader_dlopen);
        }
        if (!hookedLoaderDlopenExt) {
            hookLibcSymbol(dlHandle, "__loader_android_dlopen_ext", new___loader_android_dlopen_ext, &orig___loader_android_dlopen_ext);
        }
        hookLibcSymbol(dlHandle, "dl_iterate_phdr", new_dl_iterate_phdr, &orig_dl_iterate_phdr);
        hookLibcSymbol(dlHandle, "dladdr", new_dladdr, &orig_dladdr);
        xdl_close(dlHandle);
    }
}
