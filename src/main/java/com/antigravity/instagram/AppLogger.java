package com.antigravity.instagram;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Unified thread-safe logger for Instagram Scraper, Telegram Automation,
 * SQLite Database, and System events.
 */
public class AppLogger {

    public static final String MAIN = "MAIN";
    public static final String SCRAPER = "SCRAPER";
    public static final String TELEGRAM = "TELEGRAM";
    public static final String DATABASE = "DATABASE";

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private static String getTimestamp() {
        return LocalDateTime.now().format(DATE_FORMATTER);
    }

    public static synchronized void info(String tag, String message) {
        System.out.printf("[%s] [%-8s] %s\n", getTimestamp(), tag, message);
    }

    public static synchronized void warn(String tag, String message) {
        System.out.printf("[%s] [%-8s] [WARN] %s\n", getTimestamp(), tag, message);
    }

    public static synchronized void error(String tag, String message) {
        System.err.printf("[%s] [%-8s] [ERROR] %s\n", getTimestamp(), tag, message);
    }

    public static synchronized void error(String tag, String message, Throwable t) {
        System.err.printf("[%s] [%-8s] [ERROR] %s - %s\n", getTimestamp(), tag, message, t.getMessage());
        if (t != null) {
            t.printStackTrace(System.err);
        }
    }
}
