# Unified Instagram Media Extractor & Telegram Automation Service

A high-performance, platform-independent Java application that sequentially scrapes Instagram profile and reel media links using Microsoft Playwright, persists them in real-time to a thread-safe SQLite database, and automatically dispatches them to a target Telegram chat via TDLight.

---

## 🌟 Key Features

- **Sequential Scraper**: Automatically scrapes the profile grid and reels feed with humanized scrolling and dynamic wait intervals.
- **Dynamic Path Resolution**: No hardcoded drive letters (`C:\`, `D:\`). All runtime directories (`output/`, `browser_session/`, `.tdlib/`, `.download/`) are resolved relative to the JAR location and automatically created.
- **Cross-Platform & Multi-Architecture**: Packaged standalone fat JAR bundles native binaries for **Windows x64**, **Linux x64**, **Linux ARM64** (Raspberry Pi, AWS Graviton), and **macOS ARM64** (Apple Silicon M1/M2/M3/M4).
- **SQLite WAL Persistence**: Thread-safe database logging link status (`PENDING`, `COMPLETED`, `FAILED`) with SQLite WAL journal mode.
- **Telegram Automation Worker**: Background worker thread that reads pending links from the database and forwards them to the configured Telegram bot.

---

## 📋 Prerequisites

- **Java Development Kit (JDK)**: Java 17 or higher (Java 17, 21, or 25).
- **Apache Maven**: Version 3.8+ (for building from source).
- *(Windows only)*: [Microsoft Visual C++ Redistributable](https://learn.microsoft.com/en-us/cpp/windows/latest-supported-vc-redist) (required by TDLib native binaries).

---

## 🛠️ Build & Package Commands

To compile source code and package into a standalone runnable JAR:

```bash
mvn clean package
```

The compiled standalone JAR will be created at:
```
target/instagram-profile-links-1.0-SNAPSHOT-standalone.jar
```

---

## 🚀 Running the Application

### 1. Using the Standalone JAR (Universal / Any OS & Architecture)

You can copy `instagram-profile-links-1.0-SNAPSHOT-standalone.jar` to any folder or machine and run it directly.

#### Interactive Mode (prompts in console):
```bash
java -jar target/instagram-profile-links-1.0-SNAPSHOT-standalone.jar
```

#### Direct Mode (pass Username and target count N):
```bash
# Syntax: java -jar <jar-file> <username> [count]
java -jar target/instagram-profile-links-1.0-SNAPSHOT-standalone.jar natgeo 25
```

#### Optimized Execution (suppress module warnings & allocate memory):
```bash
java --enable-native-access=ALL-UNNAMED -Xmx2g -jar target/instagram-profile-links-1.0-SNAPSHOT-standalone.jar natgeo 50
```

#### Background Execution (Linux / macOS / VPS / Server):
```bash
nohup java -jar instagram-profile-links-1.0-SNAPSHOT-standalone.jar natgeo 100 > app.log 2>&1 &
```

---

### 2. Using Platform Helper Scripts

#### Windows (PowerShell):
```powershell
# Interactive mode
.\run.ps1

# With parameters
.\run.ps1 -Username natgeo -Count 25
```

#### Windows (Command Prompt):
```cmd
REM Interactive mode
run.bat

REM With arguments
run.bat natgeo 25
```

#### Linux / macOS / ARM (Bash):
```bash
# Make script executable (first time only)
chmod +x run.sh

# Interactive mode
./run.sh

# With arguments
./run.sh natgeo 25
```

---

### 3. Running Directly via Maven (Development Mode)

```bash
# Interactive mode
mvn exec:java -Dexec.mainClass="com.antigravity.instagram.Main"

# With arguments
mvn exec:java -Dexec.mainClass="com.antigravity.instagram.Main" -Dexec.args="natgeo 25"
```

---

## 📁 Runtime Output Structure

When the application runs, it automatically creates and maintains the following directory structure next to the JAR file:

```
├── instagram-profile-links-1.0-SNAPSHOT-standalone.jar
├── output/
│   ├── <username>_links.txt          # Plaintext list of extracted Instagram URLs
│   └── instagram_automation.db       # SQLite database storing URLs, status, and timestamps
├── browser_session/                  # Chromium session cookies for Instagram authentication
├── .tdlib/                           # Telegram TDLib local database and authentication state
└── .download/                        # Temporary file download directory for Telegram
```

---

## 🔑 First-Time Setup & Authentication

1. **Instagram Authentication**:
   - If no valid session cookie is found, a browser window will automatically open prompting you to log into Instagram.
   - After logging in and seeing your feed, return to the terminal and press `[ENTER]` to save the session locally into `browser_session/`.

2. **Telegram Authentication**:
   - On the first run, the TDLight client will prompt in the terminal for your Telegram phone number, login code, and 2FA password (if enabled).
   - Once authenticated, your session is securely persisted in `.tdlib/`.

---

## 📄 License
This project is for educational and personal automation purposes.
