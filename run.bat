@echo off
setlocal enabledelayedexpansion

REM Detect Java executable
if defined JAVA_HOME (
    if exist "%JAVA_HOME%\bin\java.exe" (
        set "JAVA_CMD=%JAVA_HOME%\bin\java.exe"
    )
)

if not defined JAVA_CMD (
    where java >nul 2>&1
    if !errorlevel! equ 0 (
        set "JAVA_CMD=java"
    )
)

if not defined JAVA_CMD (
    for /d %%D in ("C:\Program Files\Microsoft\jdk-25*" "C:\Program Files\Java\jdk-*" "C:\Program Files\Eclipse Adoptium\jdk-*") do (
        if exist "%%D\bin\java.exe" (
            set "JAVA_HOME=%%D"
            set "JAVA_CMD=%%D\bin\java.exe"
            goto :FoundJava
        )
    )
)

:FoundJava
if not defined JAVA_CMD (
    echo [ERROR] Java runtime not found. Please install Java 17+ and ensure 'java' is in PATH or set JAVA_HOME.
    exit /b 1
)

REM Locate standalone runnable JAR
set "JAR_PATH="
if exist "target\instagram-profile-links-1.0-SNAPSHOT-standalone.jar" (
    set "JAR_PATH=target\instagram-profile-links-1.0-SNAPSHOT-standalone.jar"
) else if exist "instagram-profile-links-1.0-SNAPSHOT-standalone.jar" (
    set "JAR_PATH=instagram-profile-links-1.0-SNAPSHOT-standalone.jar"
)

if defined JAR_PATH (
    "%JAVA_CMD%" -jar "%JAR_PATH%" %*
) else (
    echo [INFO] Standalone JAR not found. Building and running with Maven...
    mvn exec:java "-Dexec.mainClass=com.antigravity.instagram.Main" "-Dexec.args=%*"
)
