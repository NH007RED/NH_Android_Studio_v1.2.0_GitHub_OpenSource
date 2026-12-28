<div align="center">

<img width="100%" src="https://capsule-render.vercel.app/api?type=waving&color=0:4F46E5,50:7C3AED,100:EC4899&height=200&section=header&text=NH%20Android%20Studio&fontSize=52&fontColor=ffffff&animation=fadeIn&fontAlignY=38&desc=100%25%20Offline%20Android%20IDE%20%26%20Gradle%20APK%20Builder%20on%20Mobile&descAlignY=62&descSize=18" alt="NH Android Studio Banner"/>

<p align="center">
  <img src="https://img.shields.io/badge/Version-v1.2.0-6366F1?style=for-the-badge&logo=android&logoColor=white" alt="Version"/>
  <img src="https://img.shields.io/badge/Kotlin-2.0.21-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white" alt="Kotlin"/>
  <img src="https://img.shields.io/badge/Jetpack_Compose-Material_3-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white" alt="Compose"/>
  <img src="https://img.shields.io/badge/Gradle-8.7-02303A?style=for-the-badge&logo=gradle&logoColor=white" alt="Gradle"/>
  <img src="https://img.shields.io/badge/ABI-arm64--v8a-10B981?style=for-the-badge&logo=arm&logoColor=white" alt="ARM64"/>
  <img src="https://img.shields.io/badge/Open_Source-GitHub-181717?style=for-the-badge&logo=github&logoColor=white" alt="Open Source"/>
</p>

<p align="center">
  <a href="https://t.me/htmlmovievg">
    <img src="https://img.shields.io/badge/Join_Official_Telegram-NH_Developer-26A5E4?style=for-the-badge&logo=telegram&logoColor=white" alt="Official Telegram"/>
  </a>
</p>

**Build real Android APKs directly on your phone — zero PC, zero cloud build queue, 100% offline Gradle + JDK 17 + AAPT2 + D8 + apksigner pipeline.**

</div>

---

## ✨ Key Highlights

<table>
  <tr>
    <td width="50%">
      <h3>⚡ 100% Offline APK Compiler</h3>
      Runs a complete native Linux toolchain (<b>JDK 17 + Gradle 8.7 + Android SDK + AAPT2 + D8 + apksigner</b>) directly inside your Android device — build Debug &amp; Signed Release APKs without internet.
    </td>
    <td width="50%">
      <h3>🎨 Live Build Motion Visualizer</h3>
      Interactive full-screen animated build pipeline with real-time Gradle stage progress, live log streaming, and smart error diagnostics.
    </td>
  </tr>
  <tr>
    <td width="50%">
      <h3>🔔 Background Foreground Service</h3>
      Keep compiling even when your screen is locked with <code>PARTIAL_WAKE_LOCK</code> and a colourful live lock-screen build progress notification.
    </td>
    <td width="50%">
      <h3>📦 ZIP Import &amp; One-Tap Editor</h3>
      Import any Android Kotlin/Compose project ZIP, edit source files in the built-in code editor, manage custom Release Keystores, and export installable APKs.
    </td>
  </tr>
</table>

---

## 🛠️ Tech Stack

| Layer | Technology |
| :--- | :--- |
| **Language** | ![Kotlin](https://img.shields.io/badge/Kotlin_2.0.21-7F52FF?style=flat-square&logo=kotlin&logoColor=white) &nbsp; ![C++](https://img.shields.io/badge/Native_C%2FC%2B%2B-00599C?style=flat-square&logo=cplusplus&logoColor=white) |
| **UI Framework** | ![Jetpack Compose](https://img.shields.io/badge/Jetpack_Compose-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white) &nbsp; ![Material 3](https://img.shields.io/badge/Material_You_3-EC4899?style=flat-square&logo=materialdesign&logoColor=white) |
| **Build System** | ![Gradle](https://img.shields.io/badge/Gradle_8.7-02303A?style=flat-square&logo=gradle&logoColor=white) &nbsp; ![AGP](https://img.shields.io/badge/AGP_8.5.2-3DDC84?style=flat-square&logo=android&logoColor=black) &nbsp; ![JDK 17](https://img.shields.io/badge/JDK_17-ED8B00?style=flat-square&logo=openjdk&logoColor=white) |
| **Android Config** | `minSdk 26` • `targetSdk 28` (native binary exec) • `compileSdk 35` • `arm64-v8a` |

---

## 🚀 Quick Build with GitHub Actions

1. **Fork** or **Upload** this repository to your GitHub account.
2. Open the **Actions** tab → select **Build NH Android Studio APK**.
3. Click **Run workflow** (or push any commit to `main`).
4. Download your compiled **Debug APK** and **Release APK** directly from the workflow **Artifacts** section.

> **Custom Signing (Optional):** Add your own keystore via environment variables `NH_KS_PATH`, `NH_KS_PASS`, `NH_KEY_ALIAS`, `NH_KEY_PASS` or place `app/signing/release.jks` locally. Without a custom keystore, Release builds automatically fall back cleanly so open-source builds never fail.

---

## 📂 Project Structure

```text
NHOfflineStudio/
├── .github/workflows/
│   └── android-build.yml          # Ready-to-run GitHub Actions APK builder
├── app/
│   ├── libs/
│   │   └── nhstudio-core-release.aar  # Prebuilt native core integrity module
│   └── src/main/
│       ├── cpp/                   # libnh_notag.so native memory helper
│       ├── java/com/nh/offlinestudio/
│       │   ├── runtime/           # OfflineToolchainManager, BuildForegroundService, ProjectZipBuildEngine
│       │   ├── ui/                # Compose screens, StartupMotionScreen, FullScreenBuildVisualizer
│       │   └── viewmodel/         # StudioViewModel
│       └── res/                   # Themes, icons, strings, lock-screen notification layout
├── build.gradle.kts
├── settings.gradle.kts
└── gradle.properties
```

---

## 🛡️ Integrity & Attribution Notice

> This open-source release is **Powered by NH Developer**.  
> Please keep `app/libs/nhstudio-core-release.aar` and the official developer credit strings inside `app/src/main/res/values/strings.xml` intact — removing or tampering with them will trigger the built-in integrity guard.

---

<div align="center">

### 💬 Community & Official Releases

<a href="https://t.me/htmlmovievg">
  <img src="https://img.shields.io/badge/Telegram-@htmlmovievg-26A5E4?style=for-the-badge&logo=telegram&logoColor=white" alt="Telegram"/>
</a>

**Powered by NH Developer**

<img width="100%" src="https://capsule-render.vercel.app/api?type=waving&color=0:EC4899,50:7C3AED,100:4F46E5&height=95&section=footer" alt="Footer Wave"/>

</div>
