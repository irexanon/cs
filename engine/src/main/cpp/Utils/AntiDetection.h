#pragma once

namespace AntiDetection {

void setHideRoot(bool enabled);
void setHideXposed(bool enabled);

bool isHideRootEnabled();
bool isHideXposedEnabled();

bool shouldBlockPath(const char *path);
bool shouldFilterMapsLine(const char *line);

} // namespace AntiDetection
