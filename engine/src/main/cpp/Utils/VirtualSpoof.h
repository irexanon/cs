#pragma once

#include <jni.h>

// Replace the system-property spoof table. Called from Java
// (NativeCore.setSpoofedProperties) in guest processes once the space's
// device profile is known. Until then the table is empty and real
// properties pass through, so the host app is never spoofed.
void virtual_spoof_set_properties(JNIEnv *env, jobjectArray keys, jobjectArray values);
