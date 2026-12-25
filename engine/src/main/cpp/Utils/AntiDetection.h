#pragma once

#include <string>

namespace AntiDetection {

void setHideRoot(bool enabled);
void setHideXposed(bool enabled);
void setVirtualIdentity(int hostUid, int guestUid);
void setHostPackage(const char *hostPackage);
void setGuestProcessName(const char *processName);

bool isHideRootEnabled();
bool isHideXposedEnabled();
int getHostUid();
int getGuestUid();
bool getGuestProcessName(std::string &out);
bool getGuestCommName(std::string &out);

bool shouldBlockPath(const char *path);
bool shouldFilterMapsLine(const char *line);
bool shouldFilterMountLine(const char *line);

/**
 * Rewrites a /proc/self/maps or /proc/self/smaps line.
 * Returns false if the line belongs exclusively to the host/hook engine and
 * should be hidden; returns true and writes the (possibly reverse-mapped)
 * line to `out` when the line should be kept (including the guest's own APK/.so).
 */
bool rewriteMapsLine(const std::string &line, std::string &out);

/**
 * Rewrites a /proc/self/status line to virtualize Name:, Uid:, and TracerPid:.
 */
void rewriteStatusLine(const std::string &line, std::string &out);

} // namespace AntiDetection
