# PowerShell execution script for Instagram Extractor & Telegram Automation
param(
    [string]$Username = "",
    [int]$Count = 0
)

# 1. Dynamically discover Java
$javaCmd = $null
if ($env:JAVA_HOME -and (Test-Path "$env:JAVA_HOME\bin\java.exe")) {
    $javaCmd = "$env:JAVA_HOME\bin\java.exe"
} else {
    $cmd = Get-Command java -ErrorAction SilentlyContinue
    if ($cmd) {
        $javaCmd = "java"
    } else {
        $candidates = Get-ChildItem -Path "C:\Program Files\Microsoft\", "C:\Program Files\Java\", "C:\Program Files\Eclipse Adoptium\" -Filter "jdk-*" -ErrorAction SilentlyContinue
        foreach ($c in $candidates) {
            $candidateExe = Join-Path $c.FullName "bin\java.exe"
            if (Test-Path $candidateExe) {
                $env:JAVA_HOME = $c.FullName
                $javaCmd = $candidateExe
                break
            }
        }
    }
}

if (-not $javaCmd) {
    Write-Error "[ERROR] Java runtime not found. Please install Java 17+ or set JAVA_HOME."
    exit 1
}

# 2. Check for runnable standalone JAR
$jarPath = $null
if (Test-Path "target\instagram-profile-links-1.0-SNAPSHOT-standalone.jar") {
    $jarPath = "target\instagram-profile-links-1.0-SNAPSHOT-standalone.jar"
} elseif (Test-Path "instagram-profile-links-1.0-SNAPSHOT-standalone.jar") {
    $jarPath = "instagram-profile-links-1.0-SNAPSHOT-standalone.jar"
}

$appArgs = @()
if ($Username) {
    $appArgs += $Username
    if ($Count -gt 0) {
        $appArgs += $Count.ToString()
    }
}

if ($jarPath) {
    & $javaCmd -jar $jarPath @appArgs
} else {
    Write-Host "[INFO] Standalone JAR not found. Running with Maven..."
    if ($appArgs.Count -gt 0) {
        $joinedArgs = $appArgs -join " "
        mvn exec:java "-Dexec.mainClass=com.antigravity.instagram.Main" "-Dexec.args=$joinedArgs"
    } else {
        mvn exec:java "-Dexec.mainClass=com.antigravity.instagram.Main"
    }
}
