# SmartSnap – Phase 2 Environment & Build Inspection Report

**Inspection Date:** 2026-12-15  
**Host OS:** Windows  
**Target Workspace:** `C:\Users\megha\.gemini\antigravity\scratch\SmartSnap`

---

## 1. Local Tooling Inventory

| Tool / Variable | Status | Observed Details | Impact & Action Required |
| :--- | :--- | :--- | :--- |
| **Java (`java`, `javac`)** | Installed | `Java(TM) SE Runtime Environment (build 27+35-2325)` | JDK 27 is newer than AGP 8.x's supported build JVM (AGP 8.7–8.9 supports JDK 17–21). Cloud CI will pin **JDK 21** (`temurin`), and local builds should use JDK 17/21 if Android Studio is installed later. |
| **Git (`git`)** | Installed | `git version 2.56.0.windows.4` | Ready for local version control and GitHub push. |
| **Gradle (`gradle`)** | Not Found | No global Gradle or `~/.gradle` cache | Project must include Gradle Wrapper config (`gradle/wrapper/gradle-wrapper.properties`) and use `gradle/actions/setup-gradle` in CI. |
| **Android SDK (`adb`, `sdkmanager`, `ANDROID_HOME`)** | Not Found | `ANDROID_HOME` and `ANDROID_SDK_ROOT` unset; no SDK in `%LOCALAPPDATA%\Android\Sdk` or `C:\Android\Sdk` | **Local APK compilation/emulator runs are unavailable.** Cloud builds via **GitHub Actions** are required to compile, lint, unit-test, and produce debug APKs. |
| **Python (`python`)** | Not Found | Only Windows Store alias present | Any offline model conversion/verification scripts (e.g., PyTorch -> `.tflite`) should run in Google Colab / Linux CI / Python environment if needed. |
| **GitHub CLI (`gh`)** | Not Found | Not installed | Git remote operations use standard `git` + GitHub web/token setup. |

---

## 2. Cloud Build Strategy (Phase 2)

Because local Android SDK and Gradle tools are absent on this machine:
1. **GitHub Actions CI (`.github/workflows/android-ci.yml`):**
   - Runs on `ubuntu-latest`
   - Sets up **Java 21** (`actions/setup-java@v4`)
   - Sets up **Gradle 8.11.1** (`gradle/actions/setup-gradle@v4`)
   - Executes `./gradlew testDebugUnitTest lintDebug assembleDebug` (or `gradle ...` if wrapper jar isn't generated locally)
   - Uploads `app-debug.apk` as a build artifact for direct installation/testing on an Android phone!
2. **Compatibility Targets:**
   - `compileSdk = 35`, `targetSdk = 35`, `minSdk = 26`
   - AGP `8.9.x`, Gradle `8.11.1`, Kotlin `2.1.x`
