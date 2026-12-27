package top.niunaijun.blackbox.utils;

import java.io.File;

/**
 * Remote third-party log upload endpoint was removed for user privacy and supply-chain safety.
 * Users should export diagnostics locally via the built-in Log Viewer / Self-Check sheet.
 */
public class LogSender {
    private static final String TAG = "LogSender";
    public static final String DISABLED_MESSAGE =
            "Remote log upload is disabled for privacy; use local log export.";

    public static String send(String chatId, File logFile, String caption) {
        Slog.w(TAG, DISABLED_MESSAGE);
        return DISABLED_MESSAGE;
    }
}
