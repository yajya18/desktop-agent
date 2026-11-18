package com.agent.config;

import java.io.File;

/**
 * Central place for the app's data folders, so logs, debug frames and settings
 * end up in %APPDATA%\DesktopAgent no matter which folder the app was started from.
 */
public final class AppPaths {
    private AppPaths() {
    }

    /** %APPDATA%\DesktopAgent, or ~/.desktop-agent when APPDATA is not set (non-Windows / tests). */
    public static File baseDir() {
        String appData = System.getenv("APPDATA");
        if (appData != null && !appData.isBlank()) {
            return new File(appData, "DesktopAgent");
        }
        return new File(System.getProperty("user.home"), ".desktop-agent");
    }

    public static File logsDir() {
        return new File(baseDir(), "logs");
    }

    /** Raw Gemini request/response dumps (pruned to a fixed number of files). */
    public static File apiLogsDir() {
        return new File(logsDir(), "api");
    }

    /** Debug frames and snapshots. */
    public static File runsDir() {
        return new File(baseDir(), "runs");
    }

    public static File tmpDir() {
        return new File(baseDir(), "tmp");
    }

    public static File file(String name) {
        return new File(baseDir(), name);
    }
}
