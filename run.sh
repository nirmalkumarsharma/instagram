#!/usr/bin/env bash
# Shell execution script for Linux / macOS / ARM architectures

set -e

# Detect java
if [ -n "$JAVA_HOME" ] && [ -x "$JAVA_HOME/bin/java" ]; then
    JAVA_CMD="$JAVA_HOME/bin/java"
elif command -v java >/dev/null 2>&1; then
    JAVA_CMD="java"
else
    echo "[ERROR] Java runtime not found. Please install Java 17+ and add it to PATH." >&2
    exit 1
fi

# Locate standalone runnable JAR
JAR_PATH=""
if [ -f "target/instagram-profile-links-1.0-SNAPSHOT-standalone.jar" ]; then
    JAR_PATH="target/instagram-profile-links-1.0-SNAPSHOT-standalone.jar"
elif [ -f "instagram-profile-links-1.0-SNAPSHOT-standalone.jar" ]; then
    JAR_PATH="instagram-profile-links-1.0-SNAPSHOT-standalone.jar"
fi

if [ -n "$JAR_PATH" ]; then
    exec "$JAVA_CMD" -jar "$JAR_PATH" "$@"
else
    echo "[INFO] Standalone JAR not found. Running with Maven..."
    if [ $# -gt 0 ]; then
        mvn exec:java -Dexec.mainClass="com.antigravity.instagram.Main" -Dexec.args="$*"
    else
        mvn exec:java -Dexec.mainClass="com.antigravity.instagram.Main"
    fi
fi
