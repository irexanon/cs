#include <jni.h>
#include <cstdio>
#include "HexDump.h"
#include "Log.h"

void HexDump(char *buf, int len, int addr) {
    if (buf == nullptr || len <= 0) return;
    char binstr[128];

    for (int offset = 0; offset < len; offset += 16) {
        int pos = snprintf(binstr, sizeof(binstr), "%08x -", offset + addr);
        int lineLen = (len - offset) < 16 ? (len - offset) : 16;
        for (int j = 0; j < 16 && pos > 0 && pos < (int) sizeof(binstr) - 1; j++) {
            if (j < lineLen) {
                pos += snprintf(binstr + pos, sizeof(binstr) - pos, " %02x", (unsigned char) buf[offset + j]);
            } else {
                pos += snprintf(binstr + pos, sizeof(binstr) - pos, "   ");
            }
        }
        if (pos > 0 && pos < (int) sizeof(binstr) - 1) {
            pos += snprintf(binstr + pos, sizeof(binstr) - pos, "  ");
        }
        for (int j = 0; j < lineLen && pos > 0 && pos < (int) sizeof(binstr) - 1; j++) {
            unsigned char ch = (unsigned char) buf[offset + j];
            pos += snprintf(binstr + pos, sizeof(binstr) - pos, "%c", (ch > '!' && ch <= '~') ? (char) ch : '.');
        }
        ALOGE("%s\n", binstr);
    }
}
