package com.antigravity.instagram;

import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * Central path manager for dynamic runtime directory resolution.
 * Automatically resolves all data, database, browser session, and TDLib paths
 * relative to the runtime execution environment or the running JAR location,
 * eliminating hardcoded drive letters (e.g., C:\, D:\) for full cross-platform compatibility.
 */
public class AppPathConfig {

    private static final Path BASE_DIR;
    private static final Path OUTPUT_DIR;
    private static final Path SESSION_DIR;
    private static final Path TDLIB_DIR;
    private static final Path DOWNLOAD_DIR;
    private static final Path DATABASE_PATH;

    static {
        Path resolvedBase;
        try {
            var codeSource = AppPathConfig.class.getProtectionDomain().getCodeSource();
            if (codeSource != null && codeSource.getLocation() != null) {
                URI locationUri = codeSource.getLocation().toURI();
                File locationFile = new File(locationUri);
                if (locationFile.isFile()) {
                    // Running from packaged JAR: base dir is the directory containing the JAR
                    resolvedBase = locationFile.getParentFile().toPath().toAbsolutePath().normalize();
                } else {
                    // Running in IDE / unpacked classes: base dir is current working directory
                    resolvedBase = Paths.get("").toAbsolutePath().normalize();
                }
            } else {
                resolvedBase = Paths.get("").toAbsolutePath().normalize();
            }
        } catch (Exception e) {
            resolvedBase = Paths.get("").toAbsolutePath().normalize();
        }

        BASE_DIR = resolvedBase;
        OUTPUT_DIR = BASE_DIR.resolve("output");
        SESSION_DIR = BASE_DIR.resolve("browser_session");
        TDLIB_DIR = BASE_DIR.resolve(".tdlib");
        DOWNLOAD_DIR = BASE_DIR.resolve(".download");
        DATABASE_PATH = OUTPUT_DIR.resolve("instagram_automation.db");

        ensureDirectoryExists(OUTPUT_DIR);
        ensureDirectoryExists(SESSION_DIR);
        ensureDirectoryExists(TDLIB_DIR);
        ensureDirectoryExists(DOWNLOAD_DIR);
    }

    public static Path getBaseDir() {
        return BASE_DIR;
    }

    public static Path getOutputDir() {
        ensureDirectoryExists(OUTPUT_DIR);
        return OUTPUT_DIR;
    }

    public static String getOutputDirString() {
        return getOutputDir().toString();
    }

    public static Path getSessionDir() {
        ensureDirectoryExists(SESSION_DIR);
        return SESSION_DIR;
    }

    public static String getSessionDirString() {
        return getSessionDir().toString();
    }

    public static Path getTdlibDir() {
        ensureDirectoryExists(TDLIB_DIR);
        return TDLIB_DIR;
    }

    public static Path getDownloadDir() {
        ensureDirectoryExists(DOWNLOAD_DIR);
        return DOWNLOAD_DIR;
    }

    public static Path getDatabasePath() {
        ensureDirectoryExists(OUTPUT_DIR);
        return DATABASE_PATH;
    }

    public static String getDatabasePathString() {
        return getDatabasePath().toString();
    }

    public static Path resolveInOutput(String fileName) {
        ensureDirectoryExists(OUTPUT_DIR);
        return OUTPUT_DIR.resolve(fileName);
    }

    public static File resolveInOutputFile(String fileName) {
        return resolveInOutput(fileName).toFile();
    }

    private static void ensureDirectoryExists(Path dir) {
        try {
            if (!Files.exists(dir)) {
                Files.createDirectories(dir);
            }
        } catch (IOException e) {
            AppLogger.error(AppLogger.MAIN, "Failed to create runtime directory: " + dir + " (" + e.getMessage() + ")");
        }
    }
}
