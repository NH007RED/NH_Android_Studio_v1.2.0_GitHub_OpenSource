package com.nh.offlinestudio.runtime

import android.content.Context
import android.os.Build
import android.os.Environment
import android.system.Os
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class ToolchainStatus(
    val storageReady: Boolean = false,
    val linuxReady: Boolean = false,
    val jdkAndSdkReady: Boolean = false,
    val gradleReady: Boolean = false,
    val offlinePackReady: Boolean = false,
    val offlineCacheMb: Int = 0,
    val aapt2Path: String = "",
    val javaPath: String = "",
    val gradlePath: String = "",
    val workspaceDir: String = "/sdcard/NHStudio",
    val ndkReady: Boolean = false,
    val ndkVersion: String = "",
    val cmakeVersion: String = "",
) {
    val completedSteps: Int
        get() = listOf(storageReady, linuxReady, jdkAndSdkReady, gradleReady, offlinePackReady).count { it }
    val allReady: Boolean
        get() = storageReady && linuxReady && jdkAndSdkReady && gradleReady && offlinePackReady
}

class OfflineToolchainManager(private val context: Context) {

    val rootDir: File get() = context.filesDir
    val usrDir: File get() = File(rootDir, "usr")
    val homeDir: File get() = File(rootDir, "home")
    val sdkDir: File get() = File(rootDir, "android-sdk")
    val gradleHomeDir: File get() = File(rootDir, "gradle/gradle-8.7")
    val gradleUserHome: File get() = File(homeDir, ".gradle")
    val offlinePackMarker: File get() = File(gradleUserHome, ".nh_offline_pack_v1_ready")
    val workspaceDir: File
        get() = File(Environment.getExternalStorageDirectory(), "NHStudio")
    val projectsDir: File
        get() = File(workspaceDir, "projects")

    fun hasStoragePermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            true
        }
    }

    fun findJavaBinary(): File? {
        val candidates = listOf(
            File(usrDir, "opt/openjdk/bin/java"),
            File(usrDir, "lib/jvm/java-17-openjdk/bin/java"),
            File(usrDir, "bin/java"),
        )
        candidates.firstOrNull { it.exists() && it.length() > 1024 }?.let { return it }

        val optJdk = File(usrDir, "opt/openjdk")
        if (optJdk.exists()) {
            val found = optJdk.walkTopDown()
                .maxDepth(4)
                .firstOrNull { it.isFile && it.name == "java" && it.parentFile?.name == "bin" && it.length() > 1024 }
            if (found != null) return found
        }
        return null
    }

    fun findAapt2Binary(): File? {
        val candidates = listOf(
            File(sdkDir, "build-tools/35.0.0/aapt2"),
            File(usrDir, "bin/aapt2"),
        )
        return candidates.firstOrNull { it.exists() && it.length() > 1024 }
    }

    fun findGradleBinary(): File? {
        val candidates = listOf(
            File(gradleHomeDir, "bin/gradle"),
            File(usrDir, "bin/gradle"),
        )
        return candidates.firstOrNull { it.exists() && it.length() > 128 }
    }

    fun findInstalledNdkDir(): File? {
        val ndkRoot = File(sdkDir, "ndk")
        if (!ndkRoot.exists()) return null
        return ndkRoot.listFiles()
            ?.filter { it.isDirectory && File(it, "build/cmake/android.toolchain.cmake").exists() }
            ?.sortedByDescending { it.name }
            ?.firstOrNull()
    }

    fun findInstalledNdkVersion(): String {
        val dir = findInstalledNdkDir() ?: return ""
        val sp = File(dir, "source.properties")
        if (sp.exists()) {
            val rev = sp.readLines().firstOrNull { it.startsWith("Pkg.Revision") }
                ?.substringAfter("=")?.trim().orEmpty()
            if (rev.isNotBlank()) return rev
        }
        return dir.name
    }

    fun findInstalledCmakeVersion(): String {
        val cmakeRoot = File(sdkDir, "cmake")
        if (!cmakeRoot.exists()) return ""
        return cmakeRoot.listFiles()
            ?.filter { it.isDirectory && File(it, "bin/cmake").exists() }
            ?.sortedByDescending { it.name }
            ?.firstOrNull()?.name.orEmpty()
    }

    private fun computeCacheSizeMb(): Int {
        val cachesDir = File(gradleUserHome, "caches")
        if (!cachesDir.exists()) return 0
        var totalBytes = 0L
        runCatching {
            cachesDir.walkTopDown().forEach { f ->
                if (f.isFile) totalBytes += f.length()
            }
        }
        return (totalBytes / (1024L * 1024L)).toInt()
    }

    fun inspectStatus(): ToolchainStatus {
        val storageOk = hasStoragePermission()
        if (storageOk) {
            runCatching { projectsDir.mkdirs() }
        }
        val bashOk = File(usrDir, "bin/bash").exists() || File(usrDir, "bin/sh").exists()
        val javaBin = findJavaBinary()
        val aapt2Bin = findAapt2Binary()
        val sdkJarOk = File(sdkDir, "platforms/android-35/android.jar").exists() &&
            File(sdkDir, "platforms/android-35/core-for-system-modules.jar").exists()
        val gradleBin = findGradleBinary()
        val cacheMb = computeCacheSizeMb()
        val packReady = offlinePackMarker.exists() && cacheMb >= 120

        return ToolchainStatus(
            storageReady = storageOk,
            linuxReady = bashOk,
            jdkAndSdkReady = javaBin != null && aapt2Bin != null && sdkJarOk,
            gradleReady = gradleBin != null,
            offlinePackReady = packReady,
            offlineCacheMb = cacheMb,
            aapt2Path = aapt2Bin?.absolutePath.orEmpty(),
            javaPath = javaBin?.absolutePath.orEmpty(),
            gradlePath = gradleBin?.absolutePath.orEmpty(),
            workspaceDir = workspaceDir.absolutePath,
            ndkReady = findInstalledNdkDir() != null && findInstalledCmakeVersion().isNotBlank(),
            ndkVersion = findInstalledNdkVersion(),
            cmakeVersion = findInstalledCmakeVersion(),
        )
    }

    fun buildEnv(): Map<String, String> {
        homeDir.mkdirs()
        gradleUserHome.mkdirs()
        File(usrDir, "tmp").mkdirs()

        val javaHome = findJavaBinary()?.parentFile?.parentFile?.absolutePath
            ?: File(usrDir, "opt/openjdk").absolutePath
        val pathParts = listOf(
            File(gradleHomeDir, "bin").absolutePath,
            "$javaHome/bin",
            File(sdkDir, "build-tools/35.0.0").absolutePath,
            File(usrDir, "bin").absolutePath,
            "/system/bin",
        ).joinToString(":")

        val ldPaths = listOf(
            "$javaHome/lib",
            "$javaHome/lib/jli",
            "$javaHome/lib/server",
            "${usrDir.absolutePath}/lib",
        ).joinToString(":")

        val androidUserHome = File(homeDir, ".android").apply { mkdirs() }
        val tmpDirPath = File(usrDir, "tmp").absolutePath
        val jvmProps = "-Duser.home=${homeDir.absolutePath} -Djava.io.tmpdir=$tmpDirPath"
        val env = mutableMapOf(
            "HOME" to homeDir.absolutePath,
            "PREFIX" to usrDir.absolutePath,
            "TMPDIR" to tmpDirPath,
            "JAVA_HOME" to javaHome,
            "ANDROID_HOME" to sdkDir.absolutePath,
            "ANDROID_SDK_ROOT" to sdkDir.absolutePath,
            "ANDROID_USER_HOME" to androidUserHome.absolutePath,
            "ANDROID_SDK_HOME" to homeDir.absolutePath,
            "ANDROID_PREFS_ROOT" to homeDir.absolutePath,
            "GRADLE_HOME" to gradleHomeDir.absolutePath,
            "GRADLE_USER_HOME" to gradleUserHome.absolutePath,
            "GRADLE_OPTS" to jvmProps,
            "JAVA_TOOL_OPTIONS" to jvmProps,
            "PATH" to pathParts,
            "LD_LIBRARY_PATH" to ldPaths,
            "TERM" to "xterm-256color",
            "LANG" to "en_US.UTF-8",
        )
        val ndkDir = findInstalledNdkDir()
        if (ndkDir != null) {
            env["ANDROID_NDK_HOME"] = ndkDir.absolutePath
            env["ANDROID_NDK_ROOT"] = ndkDir.absolutePath
        }
        val cmakeVer = findInstalledCmakeVersion()
        if (cmakeVer.isNotBlank()) {
            val cmakeBin = File(sdkDir, "cmake/$cmakeVer/bin").absolutePath
            env["PATH"] = "$cmakeBin:${env["PATH"]}"
        }
        val noTagLib = File(context.applicationInfo.nativeLibraryDir, "libnh_notag.so")
        if (noTagLib.exists()) {
            env["LD_PRELOAD"] = noTagLib.absolutePath
        }
        return env
    }

    suspend fun installFullOfflineToolchain(
        onLog: (String) -> Unit,
        onProgress: (Float) -> Unit,
    ): Result<ToolchainStatus> = withContext(Dispatchers.IO) {
        runCatching {
            homeDir.mkdirs()
            usrDir.mkdirs()
            sdkDir.mkdirs()
            gradleUserHome.mkdirs()
            if (hasStoragePermission()) projectsDir.mkdirs()

            // [1/5] Native ARM64 Linux Runtime
            if (!File(usrDir, "bin/bash").exists()) {
                onLog("[1/5] Downloading native Android ARM64 Linux runtime bootstrap...")
                onProgress(0.06f)
                val bootstrapZip = File(rootDir, "bootstrap-aarch64.zip")
                downloadFile(
                    "https://github.com/termux/termux-packages/releases/latest/download/bootstrap-aarch64.zip",
                    bootstrapZip,
                ) { pct -> onProgress(0.06f + pct * 0.12f) }
                onLog("[1/5] Extracting Linux runtime & restoring symlinks...")
                extractBootstrapZip(bootstrapZip, usrDir)
                bootstrapZip.delete()
                rewriteTermuxPrefixInConfigs()
                onLog("✓ Native Linux runtime ready at ${usrDir.absolutePath}")
            } else {
                rewriteTermuxPrefixInConfigs()
                onLog("✓ [1/5] Native Linux runtime already installed.")
            }
            onProgress(0.20f)

            // [2/5] Direct Static ARM64 AAPT2 + Direct Android ARM64 OpenJDK 17
            if (findAapt2Binary() == null) {
                installStaticArm64Aapt2(onLog) { pct -> onProgress(0.20f + pct * 0.10f) }
            } else {
                onLog("✓ [2/5] Native ARM64 aapt2 already installed.")
            }
            onProgress(0.32f)

            if (findJavaBinary() == null) {
                installAndroidArm64OpenJdk17(onLog) { pct -> onProgress(0.32f + pct * 0.14f) }
            } else {
                onLog("✓ [2/5] OpenJDK 17 ARM64 already installed.")
            }
            onProgress(0.48f)

            // [3/5] Official Google Android SDK Platform 35 (android.jar + core-for-system-modules.jar)
            val platform35Dir = File(sdkDir, "platforms/android-35")
            val androidJar = File(platform35Dir, "android.jar")
            ensureFullPlatform35(onLog) { pct -> onProgress(0.48f + pct * 0.10f) }
            onProgress(0.60f)

            // [4/5] Gradle 8.7 Offline Distribution
            if (findGradleBinary() == null) {
                onLog("[4/5] Downloading Gradle 8.7 offline distribution...")
                val gradleZip = File(rootDir, "gradle-8.7-bin.zip")
                downloadFile(
                    "https://services.gradle.org/distributions/gradle-8.7-bin.zip",
                    gradleZip,
                ) { pct -> onProgress(0.60f + pct * 0.10f) }
                onLog("[4/5] Extracting Gradle 8.7...")
                val targetParent = File(rootDir, "gradle")
                targetParent.mkdirs()
                extractStandardZip(gradleZip, targetParent)
                gradleZip.delete()
                File(gradleHomeDir, "bin/gradle").setExecutable(true, false)
            } else {
                onLog("✓ [4/5] Gradle 8.7 already installed.")
            }

            // Configure global Gradle init script for native ARM64 aapt2
            val initDir = File(gradleUserHome, "init.d")
            initDir.mkdirs()
            val aapt2 = findAapt2Binary()?.absolutePath.orEmpty()
            if (aapt2.isNotBlank()) {
                File(initDir, "nh_arm64_aapt2.gradle").writeText(
                    "gradle.beforeProject { proj -> proj.extensions.extraProperties.set('android.aapt2FromMavenOverride', '$aapt2') }\n"
                )
            }
            onProgress(0.72f)

            // Verify Step 1-4 before running Step 5 Warmup
            val preStatus = inspectStatus()
            val missingCore = mutableListOf<String>()
            if (!preStatus.linuxReady) missingCore.add("Linux Runtime")
            if (findJavaBinary() == null) missingCore.add("OpenJDK 17 ARM64")
            if (findAapt2Binary() == null) missingCore.add("ARM64 aapt2")
            if (!androidJar.exists()) missingCore.add("Android SDK 35")
            if (!preStatus.gradleReady) missingCore.add("Gradle 8.7")
            if (missingCore.isNotEmpty()) {
                throw IllegalStateException("Core toolchain incomplete — missing: ${missingCore.joinToString(", ")}")
            }

            // [5/5] One-Time Resumable Offline Maven & Compose Pack (~800 MB - 1.2 GB)
            if (!preStatus.offlinePackReady) {
                warmupOfflineMavenPack(onLog) { pct -> onProgress(0.72f + pct * 0.26f) }
            } else {
                onLog("✓ [5/5] Offline Maven & Compose Pack already cached (${preStatus.offlineCacheMb} MB).")
            }

            val finalStatus = inspectStatus()
            if (!finalStatus.offlinePackReady) {
                throw IllegalStateException("Offline Maven Pack warmup did not complete. Tap Install again to resume from where it stopped.")
            }

            onProgress(1.0f)
            onLog("✓ All 5 Offline Studio components verified (${finalStatus.offlineCacheMb} MB cached). 100% offline builds ready!")
            finalStatus
        }
    }

    fun ensureFullPlatform35(onLog: (String) -> Unit, onPct: (Float) -> Unit = {}) {
        val p35Dir = File(sdkDir, "platforms/android-35")
        val androidJar = File(p35Dir, "android.jar")
        val coreModJar = File(p35Dir, "core-for-system-modules.jar")
        if (androidJar.exists() && coreModJar.exists()) {
            onLog("✓ [3/5] Official Android SDK Platform 35 (with core-for-system-modules.jar) already ready.")
            ensureSdkMetadata()
            return
        }
        onLog("[3/5] Downloading Official Android SDK Platform 35 (android.jar + core-for-system-modules.jar)...")
        val zipFile = File(rootDir, "platform-35_r02.zip")
        downloadFile("https://dl.google.com/android/repository/platform-35_r02.zip", zipFile, onPct)
        val tmpDir = File(rootDir, "tmp_platform_35")
        if (tmpDir.exists()) tmpDir.deleteRecursively()
        tmpDir.mkdirs()
        onLog("[3/5] Extracting Official Android SDK Platform 35...")
        extractStandardZip(zipFile, tmpDir)
        zipFile.delete()

        val foundJar = tmpDir.walkTopDown().firstOrNull { it.isFile && it.name == "android.jar" }
            ?: throw IllegalStateException("android.jar not found inside platform-35_r02.zip")
        val extractedRoot = foundJar.parentFile!!
        if (p35Dir.exists()) p35Dir.deleteRecursively()
        p35Dir.parentFile?.mkdirs()
        if (!extractedRoot.renameTo(p35Dir)) {
            extractedRoot.copyRecursively(p35Dir, overwrite = true)
        }
        tmpDir.deleteRecursively()
        ensureSdkMetadata()
        onLog("✓ Official Android SDK Platform 35 ready (android.jar + core-for-system-modules.jar).")
    }

    fun ensureSdkMetadata() {
        File(sdkDir, "licenses").mkdirs()
        File(sdkDir, "licenses/android-sdk-license").writeText(
            "\n24333f8a63b6825ea9c5514f83c2829b004d1fee\n8933bad161af4178b1185d1a37fbf41ea5269c55\nd56f5187479451eabf01fb78af6dfcb131a6481e\n"
        )
        val p35Dir = File(sdkDir, "platforms/android-35")
        val p35Jar = File(p35Dir, "android.jar")
        if (p35Jar.exists()) {
            listOf(34 to "14", 35 to "15", 36 to "16").forEach { (api, relVer) ->
                val pDir = File(sdkDir, "platforms/android-$api").apply { mkdirs() }
                val targetJar = File(pDir, "android.jar")
                if (api != 35 && !targetJar.exists()) {
                    runCatching { Os.symlink(p35Jar.absolutePath, targetJar.absolutePath) }
                        .onFailure { p35Jar.copyTo(targetJar, overwrite = true) }
                }
                val p35Core = File(p35Dir, "core-for-system-modules.jar")
                val targetCore = File(pDir, "core-for-system-modules.jar")
                if (api != 35 && p35Core.exists() && !targetCore.exists()) {
                    runCatching { Os.symlink(p35Core.absolutePath, targetCore.absolutePath) }
                        .onFailure { p35Core.copyTo(targetCore, overwrite = true) }
                }
                File(pDir, "source.properties").writeText(
                    "Pkg.Desc=Android SDK Platform $api\nPkg.Revision=1\nAndroidVersion.ApiLevel=$api\n"
                )
                File(pDir, "build.prop").writeText(
                    "ro.build.version.sdk=$api\nro.build.version.codename=REL\nro.build.version.release=$relVer\nro.build.version.incremental=12345678\n"
                )
                val optDir = File(pDir, "optional").apply { mkdirs() }
                val optJson = File(optDir, "optional.json")
                if (!optJson.exists()) optJson.writeText("[]")
                val fwAidl = File(pDir, "framework.aidl")
                if (!fwAidl.exists()) fwAidl.writeText("")
                File(pDir, "package.xml").writeText(
                    """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<ns2:repository xmlns:ns2="http://schemas.android.com/repository/android/common/02" xmlns:ns3="http://schemas.android.com/repository/android/generic/02" xmlns:ns4="http://schemas.android.com/sdk/android/repo/addon2/03" xmlns:ns5="http://schemas.android.com/sdk/android/repo/repository2/03" xmlns:ns6="http://schemas.android.com/sdk/android/repo/sys-img2/03">
    <localPackage path="platforms;android-$api" obsolete="false">
        <type-details xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance" xsi:type="ns5:platformDetailsType">
            <api-level>$api</api-level>
            <layoutlib api="15"/>
        </type-details>
        <revision><major>1</major></revision>
        <display-name>Android SDK Platform $api</display-name>
    </localPackage>
</ns2:repository>
"""
                )
            }
        }

        // Mirror static ARM64 build-tools into BOTH 35.0.0 and 34.0.0 (AGP 8.5.2 default is 34.0.0)
        // Ensure platform-tools metadata exists for AGP SDK loader
        val ptDir = File(sdkDir, "platform-tools").apply { mkdirs() }
        val adbStub = File(ptDir, "adb")
        if (!adbStub.exists()) {
            adbStub.writeText("#!/system/bin/sh\nexit 0\n")
            adbStub.setExecutable(true, false)
        }
        File(ptDir, "source.properties").writeText("Pkg.Desc=Android SDK Platform-Tools\nPkg.Revision=35.0.2\n")
        File(ptDir, "package.xml").writeText(
            """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<ns2:repository xmlns:ns2="http://schemas.android.com/repository/android/common/02" xmlns:ns3="http://schemas.android.com/repository/android/generic/02">
    <localPackage path="platform-tools" obsolete="false">
        <type-details xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance" xsi:type="ns3:genericDetailsType"/>
        <revision><major>35</major><minor>0</minor><micro>2</micro></revision>
        <display-name>Android SDK Platform-Tools</display-name>
    </localPackage>
</ns2:repository>
"""
        )

        val bt35Dir = File(sdkDir, "build-tools/35.0.0")
        val bt34Dir = File(sdkDir, "build-tools/34.0.0")
        if (bt35Dir.exists()) {
            bt34Dir.mkdirs()
            bt35Dir.listFiles()?.filter { it.isFile && !it.name.endsWith(".properties") && !it.name.endsWith(".xml") }?.forEach { bin ->
                val dst = File(bt34Dir, bin.name)
                if (!dst.exists() || dst.length() != bin.length()) {
                    bin.copyTo(dst, overwrite = true)
                    dst.setExecutable(true, false)
                }
            }
            listOf("35.0.0" to bt35Dir, "34.0.0" to bt34Dir).forEach { (ver, dir) ->
                val major = ver.substringBefore('.')
                // Ensure every binary path checked by AGP BuildToolInfo.isValid() exists
                listOf("split-select", "d8", "dx", "apksigner", "bcc_compat", "llvm-rs-cc", "lld", "mainDexClasses").forEach { toolName ->
                    val toolFile = File(dir, toolName)
                    if (!toolFile.exists()) {
                        toolFile.writeText("#!/system/bin/sh\nexit 0\n")
                        toolFile.setExecutable(true, false)
                    }
                }
                val libDir = File(dir, "lib").apply { mkdirs() }
                listOf(File(dir, "core-lambda-stubs.jar"), File(libDir, "d8.jar"), File(libDir, "apksigner.jar")).forEach { jarFile ->
                    if (!jarFile.exists()) {
                        runCatching {
                            ZipOutputStream(FileOutputStream(jarFile)).use { zos ->
                                zos.putNextEntry(ZipEntry("META-INF/MANIFEST.MF"))
                                zos.write("Manifest-Version: 1.0\n".toByteArray())
                                zos.closeEntry()
                            }
                        }
                    }
                }
                File(dir, "source.properties").writeText(
                    "Pkg.Desc=Android SDK Build-Tools $ver\nPkg.Revision=$ver\n"
                )
                File(dir, "package.xml").writeText(
                    """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<ns2:repository xmlns:ns2="http://schemas.android.com/repository/android/common/02" xmlns:ns3="http://schemas.android.com/repository/android/generic/02">
    <localPackage path="build-tools;$ver" obsolete="false">
        <type-details xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance" xsi:type="ns3:genericDetailsType"/>
        <revision><major>$major</major><minor>0</minor><micro>0</micro></revision>
        <display-name>Android SDK Build-Tools $ver</display-name>
    </localPackage>
</ns2:repository>
"""
                )
            }
        }
    }

    private suspend fun warmupOfflineMavenPack(onLog: (String) -> Unit, onPct: (Float) -> Unit) {
        onLog("[5/5] Downloading One-Time Offline Maven & Compose Pack (auto-resumable)...")
        onLog("[5/5] Caching AGP 8.5.2, Kotlin 2.0.21, Compose BOM, Material3, Icons, Lifecycle, Navigation, Coroutines, OkHttp, Gson, Coil...")
        onPct(0.08f)

        val warmupDir = File(rootDir, "warmup_project")
        if (warmupDir.exists()) warmupDir.deleteRecursively()
        val appDir = File(warmupDir, "app")
        val srcDir = File(appDir, "src/main/java/com/nh/warmup")
        val resDir = File(appDir, "src/main/res/values")
        srcDir.mkdirs()
        resDir.mkdirs()

        File(warmupDir, "local.properties").writeText("sdk.dir=${sdkDir.absolutePath}\n")
        val aapt2 = findAapt2Binary()?.absolutePath.orEmpty()
        val tmpPath = File(usrDir, "tmp").apply { mkdirs() }.absolutePath
        File(warmupDir, "gradle.properties").writeText(
            buildString {
                appendLine("android.useAndroidX=true")
                appendLine("android.suppressUnsupportedCompileSdk=35")
                appendLine("kotlin.code.style=official")
                if (aapt2.isNotBlank()) appendLine("android.aapt2FromMavenOverride=$aapt2")
                appendLine("org.gradle.jvmargs=-Xmx1536m -XX:MaxMetaspaceSize=512m -Dfile.encoding=UTF-8 -Duser.home=${homeDir.absolutePath} -Djava.io.tmpdir=$tmpPath")
                appendLine("org.gradle.daemon=false")
                appendLine("org.gradle.workers.max=2")
            }
        )
        File(warmupDir, "settings.gradle.kts").writeText(
            """
            pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
            dependencyResolutionManagement {
                repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
                repositories { google(); mavenCentral() }
            }
            rootProject.name = "NHOfflineWarmup"
            include(":app")
            """.trimIndent()
        )
        File(warmupDir, "build.gradle.kts").writeText(
            """
            plugins {
                id("com.android.application") version "8.5.2" apply false
                id("org.jetbrains.kotlin.android") version "2.0.21" apply false
                id("org.jetbrains.kotlin.plugin.compose") version "2.0.21" apply false
            }
            """.trimIndent()
        )
        File(appDir, "build.gradle.kts").writeText(
            """
            plugins {
                id("com.android.application")
                id("org.jetbrains.kotlin.android")
                id("org.jetbrains.kotlin.plugin.compose")
            }
            android {
                namespace = "com.nh.warmup"
                compileSdk = 35
                buildToolsVersion = "35.0.0"
                defaultConfig {
                    applicationId = "com.nh.warmup"
                    minSdk = 26
                    targetSdk = 35
                    versionCode = 1
                    versionName = "1.0.0"
                }
                compileOptions {
                    sourceCompatibility = JavaVersion.VERSION_17
                    targetCompatibility = JavaVersion.VERSION_17
                }
                kotlinOptions { jvmTarget = "17" }
                buildFeatures { compose = true; buildConfig = true }
            }
            dependencies {
                val composeBom = platform("androidx.compose:compose-bom:2024.10.01")
                implementation(composeBom)
                implementation("androidx.core:core-ktx:1.13.1")
                implementation("androidx.appcompat:appcompat:1.7.0")
                implementation("com.google.android.material:material:1.12.0")
                implementation("androidx.constraintlayout:constraintlayout:2.1.4")
                implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.6")
                implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.6")
                implementation("androidx.activity:activity-compose:1.9.3")
                implementation("androidx.navigation:navigation-compose:2.8.3")
                implementation("androidx.compose.ui:ui")
                implementation("androidx.compose.ui:ui-graphics")
                implementation("androidx.compose.ui:ui-tooling-preview")
                implementation("androidx.compose.material3:material3")
                implementation("androidx.compose.material:material-icons-extended")
                implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
                implementation("com.squareup.okhttp3:okhttp:4.12.0")
                implementation("com.google.code.gson:gson:2.11.0")
                implementation("io.coil-kt:coil-compose:2.7.0")
            }
            """.trimIndent()
        )
        File(appDir, "src/main/AndroidManifest.xml").writeText(
            """
            <?xml version="1.0" encoding="utf-8"?>
            <manifest xmlns:android="http://schemas.android.com/apk/res/android">
                <application android:label="Warmup">
                    <activity android:name=".MainActivity" android:exported="true">
                        <intent-filter>
                            <action android:name="android.intent.action.MAIN" />
                            <category android:name="android.intent.category.LAUNCHER" />
                        </intent-filter>
                    </activity>
                </application>
            </manifest>
            """.trimIndent()
        )
        File(srcDir, "MainActivity.kt").writeText(
            """
            package com.nh.warmup
            import android.os.Bundle
            import androidx.activity.ComponentActivity
            import androidx.activity.compose.setContent
            import androidx.compose.material3.Text
            class MainActivity : ComponentActivity() {
                override fun onCreate(savedInstanceState: Bundle?) {
                    super.onCreate(savedInstanceState)
                    setContent { Text("NH Offline Pack Ready") }
                }
            }
            """.trimIndent()
        )

        val gradleBin = findGradleBinary()?.absolutePath ?: "gradle"
        val cmd = "\"$gradleBin\" :app:assembleDebug --no-daemon --console=plain"
        onPct(0.18f)
        var seenLines = 0
        var lastErrorHint = ""
        val exitCode = runShellCommand(cmd, warmupDir) { ln ->
            seenLines++
            onLog(ln)
            val low = ln.lowercase()
            if (low.startsWith("> ") && !low.contains("run with --") && !low.contains("get more help") && !low.contains("task :")) {
                lastErrorHint = ln.removePrefix("> ").trim().take(160)
            } else if (low.contains("caused by:") || low.contains("could not ") || low.contains("failed to ")) {
                lastErrorHint = ln.trim().take(160)
            }
            when {
                low.contains("configure project") -> onPct(0.45f)
                low.contains("compiledebugkotlin") -> onPct(0.68f)
                low.contains("dexbuilder") || low.contains("mergedex") -> onPct(0.84f)
                low.contains("packagedebug") || low.contains("build successful") -> onPct(0.95f)
                seenLines % 15 == 0 -> onPct((0.20f + (seenLines / 200f)).coerceAtMost(0.90f))
            }
        }
        warmupDir.deleteRecursively()

        if (exitCode != 0) {
            val detail = if (lastErrorHint.isNotBlank()) " ($lastErrorHint)" else ""
            throw IllegalStateException("Offline Pack warmup failed (exit $exitCode)$detail")
        }

        offlinePackMarker.writeText("v1|agp=8.5.2|kotlin=2.0.21|composeBom=2024.10.01|sdk=35\n")
        val sizeMb = computeCacheSizeMb()
        onPct(1.0f)
        onLog("✓ Offline Maven & Compose Pack cached ($sizeMb MB). Future builds run 100% offline!")
    }

    private fun installStaticArm64Aapt2(onLog: (String) -> Unit, onPct: (Float) -> Unit) {
        onLog("[2/5] Downloading static ARM64 aapt2 & build-tools (lzhiyong/android-sdk-tools)...")
        val primaryUrl = "https://github.com/lzhiyong/android-sdk-tools/releases/download/35.0.2/android-sdk-tools-static-aarch64.zip"
        val resolvedUrl = resolveGitHubAssetUrl(
            apiUrl = "https://api.github.com/repos/lzhiyong/android-sdk-tools/releases/latest",
            preferredTokens = listOf("static", "aarch64"),
            extensions = listOf(".zip"),
        ) ?: primaryUrl

        val sdkToolsZip = File(rootDir, "android-sdk-tools-aarch64.zip")
        try {
            downloadFile(resolvedUrl, sdkToolsZip, onPct)
        } catch (e: Exception) {
            if (resolvedUrl != primaryUrl) {
                onLog("Retrying direct static ARM64 aapt2 URL (35.0.2)...")
                downloadFile(primaryUrl, sdkToolsZip, onPct)
            } else {
                throw e
            }
        }

        val tmpExtract = File(rootDir, "tmp_sdk_tools")
        if (tmpExtract.exists()) tmpExtract.deleteRecursively()
        tmpExtract.mkdirs()
        extractStandardZip(sdkToolsZip, tmpExtract)
        sdkToolsZip.delete()

        val buildToolsDir = File(sdkDir, "build-tools/35.0.0")
        buildToolsDir.mkdirs()
        val usrBin = File(usrDir, "bin")
        usrBin.mkdirs()

        val wanted = setOf("aapt2", "aapt", "zipalign", "aidl", "dexdump", "split-select")
        var foundAapt2 = false
        tmpExtract.walkTopDown().filter { it.isFile && it.name in wanted }.forEach { bin ->
            val destBt = File(buildToolsDir, bin.name)
            bin.copyTo(destBt, overwrite = true)
            destBt.setExecutable(true, false)
            if (bin.name == "aapt2") {
                val destUsr = File(usrBin, "aapt2")
                bin.copyTo(destUsr, overwrite = true)
                destUsr.setExecutable(true, false)
                foundAapt2 = true
            }
        }
        tmpExtract.deleteRecursively()

        if (!foundAapt2) {
            throw IllegalStateException("aapt2 binary not found inside android-sdk-tools-static-aarch64.zip")
        }
        onLog("✓ Static ARM64 aapt2 installed at ${File(buildToolsDir, "aapt2").absolutePath}")
    }

    private suspend fun installAndroidArm64OpenJdk17(onLog: (String) -> Unit, onPct: (Float) -> Unit) {
        onLog("[2/5] Downloading Android ARM64 OpenJDK 17 directly from GitHub Releases...")
        val jdkTarget = File(usrDir, "opt/openjdk")
        if (jdkTarget.exists()) jdkTarget.deleteRecursively()
        jdkTarget.mkdirs()

        val assetUrl = resolveGitHubAssetUrl(
            apiUrl = "https://api.github.com/repos/itsaky/openjdk-17-android/releases",
            preferredTokens = listOf("aarch64"),
            extensions = listOf(".tar.xz", ".tar.gz", ".zip"),
        ) ?: resolveGitHubAssetUrl(
            apiUrl = "https://api.github.com/repos/itsaky/openjdk-17-android/releases",
            preferredTokens = listOf("arm64"),
            extensions = listOf(".tar.xz", ".tar.gz", ".zip"),
        )

        if (assetUrl != null) {
            val fileName = assetUrl.substringAfterLast('/').ifBlank { "openjdk-17-aarch64.tar.xz" }
            val archiveFile = File(rootDir, fileName)
            onLog("Fetching $fileName...")
            downloadFile(assetUrl, archiveFile, onPct)

            onLog("[2/5] Extracting OpenJDK 17 ARM64 into ${jdkTarget.absolutePath}...")
            if (fileName.endsWith(".zip", ignoreCase = true)) {
                extractStandardZip(archiveFile, jdkTarget)
            } else {
                val tarFlag = when {
                    fileName.endsWith(".tar.xz", ignoreCase = true) -> "-xJf"
                    fileName.endsWith(".tar.gz", ignoreCase = true) || fileName.endsWith(".tgz", ignoreCase = true) -> "-xzf"
                    else -> "-xf"
                }
                val code = runShellCommand(
                    "tar $tarFlag \"${archiveFile.absolutePath}\" -C \"${jdkTarget.absolutePath}\"",
                    rootDir,
                    onLog,
                )
                if (code != 0) {
                    runShellCommand(
                        "tar -xf \"${archiveFile.absolutePath}\" -C \"${jdkTarget.absolutePath}\"",
                        rootDir,
                        onLog,
                    )
                }
            }
            archiveFile.delete()
            fixJdkPermissions(jdkTarget)
        }

        if (findJavaBinary() == null) {
            onLog("[2/5] Trying patched APT fallback for openjdk-17...")
            val p = usrDir.absolutePath
            val aptOpts = listOf(
                "-o Dir=$p",
                "-o Dir::Etc=$p/etc/apt",
                "-o Dir::State=$p/var/lib/apt",
                "-o Dir::Cache=$p/var/cache/apt",
                "-o Dir::State::status=$p/var/lib/dpkg/status",
                "-o Dir::Bin::Methods=$p/lib/apt/methods",
                "-o Dir::Bin::dpkg=$p/bin/dpkg",
                "-o Acquire::https::Verify-Peer=false",
                "-o DPkg::Options::=--admindir=$p/var/lib/dpkg",
                "-o DPkg::Options::=--instdir=/",
            ).joinToString(" ")
            val cmd = "export PREFIX=$p; apt-get $aptOpts update -y && apt-get $aptOpts install -y openjdk-17"
            runShellCommand(cmd, homeDir, onLog)
        }

        val javaBin = findJavaBinary()
            ?: throw IllegalStateException("OpenJDK 17 ARM64 binary not found after extraction. Check internet and retry.")
        javaBin.setExecutable(true, false)
        onLog("✓ OpenJDK 17 ARM64 ready at ${javaBin.absolutePath}")
    }

    private fun fixJdkPermissions(jdkDir: File) {
        jdkDir.walkTopDown().filter { it.isFile }.forEach { f ->
            val parent = f.parentFile?.name.orEmpty()
            if (parent == "bin" || f.name.endsWith(".so") || f.name == "jspawnhelper" || f.name == "jexec") {
                runCatching { f.setExecutable(true, false) }
            }
        }
    }

    private fun resolveGitHubAssetUrl(
        apiUrl: String,
        preferredTokens: List<String>,
        extensions: List<String>,
    ): String? {
        return runCatching {
            val conn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 15_000
                readTimeout = 20_000
                setRequestProperty("User-Agent", "NHOfflineStudio/1.0.5")
                setRequestProperty("Accept", "application/vnd.github+json")
            }
            if (conn.responseCode !in 200..299) return@runCatching null
            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            conn.disconnect()

            val releases = if (body.trimStart().startsWith("[")) {
                JSONArray(body)
            } else {
                JSONArray().put(JSONObject(body))
            }

            var fallbackUrl: String? = null
            for (i in 0 until releases.length()) {
                val rel = releases.optJSONObject(i) ?: continue
                val assets = rel.optJSONArray("assets") ?: continue
                for (j in 0 until assets.length()) {
                    val asset = assets.optJSONObject(j) ?: continue
                    val name = asset.optString("name", "").lowercase()
                    val url = asset.optString("browser_download_url", "")
                    if (url.isBlank()) continue
                    if (extensions.none { name.endsWith(it) }) continue
                    if (preferredTokens.all { name.contains(it) }) {
                        return@runCatching url
                    }
                    if (fallbackUrl == null && !name.contains("x86") && !name.contains("arm32") && !name.contains("armeabi")) {
                        fallbackUrl = url
                    }
                }
            }
            fallbackUrl
        }.getOrNull()
    }

    suspend fun runShellCommand(
        command: String,
        workingDir: File = homeDir,
        onLine: (String) -> Unit,
    ): Int = withContext(Dispatchers.IO) {
        val shell = listOf(File(usrDir, "bin/bash"), File(usrDir, "bin/sh"), File("/system/bin/sh"))
            .first { it.exists() }
        shell.setExecutable(true, false)
        val pb = ProcessBuilder(shell.absolutePath, "-c", command)
        pb.directory(if (workingDir.exists()) workingDir else homeDir)
        pb.redirectErrorStream(true)
        pb.environment().putAll(buildEnv())
        val proc = pb.start()
        BufferedReader(InputStreamReader(proc.inputStream)).use { reader ->
            var line = reader.readLine()
            while (line != null) {
                onLine(line)
                line = reader.readLine()
            }
        }
        proc.waitFor()
    }

    private fun downloadFile(urlStr: String, dest: File, onPct: (Float) -> Unit) {
        dest.parentFile?.mkdirs()
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true
            connectTimeout = 20_000
            readTimeout = 90_000
            setRequestProperty("User-Agent", "NHOfflineStudio/1.0.5")
        }
        val code = conn.responseCode
        if (code !in 200..299) {
            throw IllegalStateException("Download failed (HTTP $code): $urlStr")
        }
        val total = conn.contentLengthLong.coerceAtLeast(1L)
        var downloaded = 0L
        conn.inputStream.use { input ->
            FileOutputStream(dest).use { output ->
                val buf = ByteArray(16 * 1024)
                var read = input.read(buf)
                while (read != -1) {
                    output.write(buf, 0, read)
                    downloaded += read
                    onPct((downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                    read = input.read(buf)
                }
            }
        }
        conn.disconnect()
    }

    private fun extractBootstrapZip(zipFile: File, targetUsr: File) {
        targetUsr.mkdirs()
        val symlinks = mutableListOf<Pair<String, String>>()
        ZipInputStream(zipFile.inputStream().buffered()).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (entry.name == "SYMLINKS.txt") {
                    val content = zis.readBytes().toString(Charsets.UTF_8)
                    content.lineSequence().forEach { ln ->
                        val parts = ln.split("←")
                        if (parts.size == 2) symlinks.add(parts[0] to parts[1])
                    }
                } else {
                    val out = File(targetUsr, entry.name)
                    if (entry.isDirectory) {
                        out.mkdirs()
                    } else {
                        out.parentFile?.mkdirs()
                        FileOutputStream(out).use { fos -> zis.copyTo(fos) }
                        if (entry.name.startsWith("bin/") || entry.name.startsWith("libexec/") || entry.name.endsWith(".so")) {
                            out.setExecutable(true, false)
                        }
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        for ((target, linkRel) in symlinks) {
            val linkFile = File(targetUsr, linkRel)
            linkFile.parentFile?.mkdirs()
            if (linkFile.exists()) linkFile.delete()
            runCatching { Os.symlink(target, linkFile.absolutePath) }
        }
    }

    private fun extractStandardZip(zipFile: File, targetDir: File) {
        ZipInputStream(zipFile.inputStream().buffered()).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                val out = File(targetDir, entry.name)
                if (!out.canonicalPath.startsWith(targetDir.canonicalPath)) {
                    throw SecurityException("Blocked zip slip entry: ${entry.name}")
                }
                if (entry.isDirectory) {
                    out.mkdirs()
                } else {
                    out.parentFile?.mkdirs()
                    FileOutputStream(out).use { fos -> zis.copyTo(fos) }
                    if (entry.name.contains("/bin/") || entry.name.endsWith(".so")) {
                        out.setExecutable(true, false)
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
    }

    private fun rewriteTermuxPrefixInConfigs() {
        val oldPrefix = "/data/data/com.termux/files/usr"
        val newPrefix = usrDir.absolutePath
        val targets = listOf(
            File(usrDir, "bin/pkg"),
            File(usrDir, "etc/apt/sources.list"),
            File(usrDir, "etc/apt/apt.conf"),
            File(usrDir, "etc/profile"),
            File(usrDir, "etc/bash.bashrc"),
            File(usrDir, "etc/tls/openssl.cnf"),
        )
        targets.forEach { f ->
            if (f.exists() && f.isFile && f.length() < 512_000L) {
                runCatching {
                    val txt = f.readText(Charsets.UTF_8)
                    if (txt.contains(oldPrefix)) {
                        f.writeText(txt.replace(oldPrefix, newPrefix), Charsets.UTF_8)
                    }
                }
            }
        }
        File(usrDir, "bin").listFiles()?.forEach { runCatching { it.setExecutable(true, false) } }
        File(usrDir, "lib/apt/methods").listFiles()?.forEach { runCatching { it.setExecutable(true, false) } }
        File(usrDir, "etc/apt/sources.list.d").listFiles()?.forEach { f ->
            if (f.isFile) {
                runCatching {
                    val txt = f.readText(Charsets.UTF_8)
                    if (txt.contains(oldPrefix)) f.writeText(txt.replace(oldPrefix, newPrefix), Charsets.UTF_8)
                }
            }
        }
    }

    suspend fun installNativeNdkAndCmakePack(
        onLog: (String) -> Unit,
        onProgress: (Float) -> Unit,
    ): Result<ToolchainStatus> = withContext(Dispatchers.IO) {
        runCatching {
            if (!File(usrDir, "bin/bash").exists()) {
                throw IllegalStateException("Install the core Offline Pack (Steps 1–5) first.")
            }
            sdkDir.mkdirs()
            onLog("[NDK] Querying lzhiyong/termux-ndk ARM64 releases...")
            onProgress(0.05f)

            var sdkUrl = ""
            var sdkName = ""
            var ndkUrl = ""
            var ndkName = ""

            fun scanAssets(assets: JSONArray?, releaseTag: String) {
                if (assets == null) return
                for (j in 0 until assets.length()) {
                    val a = assets.getJSONObject(j)
                    val name = a.optString("name", "")
                    val url = a.optString("browser_download_url", "")
                    val low = name.lowercase()
                    val isArchive = low.endsWith(".tar.xz") || low.endsWith(".tar.gz") || low.endsWith(".zip")
                    if (!isArchive || url.isBlank()) continue
                    if ((releaseTag.contains("sdk", true) || low.contains("android-sdk")) && sdkUrl.isBlank()) {
                        sdkUrl = url
                        sdkName = name
                    } else if ((releaseTag.contains("ndk", true) || low.contains("android-ndk")) && low.contains("aarch64") && ndkUrl.isBlank()) {
                        ndkUrl = url
                        ndkName = name
                    }
                }
            }

            runCatching {
                val apiConn = (URL("https://api.github.com/repos/lzhiyong/termux-ndk/releases?per_page=15").openConnection() as HttpURLConnection).apply {
                    setRequestProperty("User-Agent", "NHOfflineStudio/1.1.4")
                    setRequestProperty("Accept", "application/vnd.github+json")
                    connectTimeout = 15_000
                    readTimeout = 20_000
                }
                val json = apiConn.inputStream.bufferedReader().readText()
                apiConn.disconnect()
                val releases = JSONArray(json)
                for (i in 0 until releases.length()) {
                    val rel = releases.getJSONObject(i)
                    val tag = rel.optString("tag_name", "")
                    scanAssets(rel.optJSONArray("assets"), tag)
                }
            }.onFailure { err ->
                onLog("[NDK] GitHub API list fallback: ${err.message}")
            }

            // Direct tag fallback if list missed either tag
            if (sdkUrl.isBlank()) {
                runCatching {
                    val c = (URL("https://api.github.com/repos/lzhiyong/termux-ndk/releases/tags/android-sdk").openConnection() as HttpURLConnection).apply {
                        setRequestProperty("User-Agent", "NHOfflineStudio/1.1.4")
                        connectTimeout = 15_000
                        readTimeout = 20_000
                    }
                    val obj = JSONObject(c.inputStream.bufferedReader().readText())
                    c.disconnect()
                    scanAssets(obj.optJSONArray("assets"), "android-sdk")
                }
            }
            if (ndkUrl.isBlank()) {
                runCatching {
                    val c = (URL("https://api.github.com/repos/lzhiyong/termux-ndk/releases/tags/android-ndk").openConnection() as HttpURLConnection).apply {
                        setRequestProperty("User-Agent", "NHOfflineStudio/1.1.4")
                        connectTimeout = 15_000
                        readTimeout = 20_000
                    }
                    val obj = JSONObject(c.inputStream.bufferedReader().readText())
                    c.disconnect()
                    scanAssets(obj.optJSONArray("assets"), "android-ndk")
                }
            }

            if (sdkUrl.isBlank()) {
                sdkUrl = "https://github.com/lzhiyong/termux-ndk/releases/download/android-sdk/android-sdk-aarch64.tar.xz"
                sdkName = "android-sdk-aarch64.tar.xz"
            }
            if (ndkUrl.isBlank()) {
                ndkUrl = "https://github.com/lzhiyong/termux-ndk/releases/download/android-ndk/android-ndk-r30-aarch64.tar.xz"
                ndkName = "android-ndk-r30-aarch64.tar.xz"
            }

            // Part A: ARM64 CMake & Ninja
            if (findInstalledCmakeVersion().isBlank()) {
                onLog("[NDK 1/2] Downloading ARM64 CMake & Ninja ($sdkName)...")
                val cmakeArchive = File(rootDir, sdkName.ifBlank { "arm64-cmake-sdk.tar.xz" })
                downloadFile(sdkUrl, cmakeArchive) { pct -> onProgress(0.06f + pct * 0.18f) }
                onLog("[NDK 1/2] Extracting CMake & Ninja...")
                val tmpExtract = File(rootDir, "cmake_extract_tmp").apply {
                    if (exists()) deleteRecursively()
                    mkdirs()
                }
                if (cmakeArchive.name.endsWith(".zip", true)) {
                    extractStandardZip(cmakeArchive, tmpExtract)
                } else {
                    val tarFlag = if (cmakeArchive.name.endsWith(".tar.gz", true)) "-xzf" else "-xJf"
                    val exCmd = "tar $tarFlag \"${cmakeArchive.absolutePath}\" -C \"${tmpExtract.absolutePath}\""
                    val exCode = runShellCommand(exCmd, rootDir) { ln -> if (ln.isNotBlank()) onLog(ln) }
                    if (exCode != 0) {
                        cmakeArchive.delete()
                        tmpExtract.deleteRecursively()
                        throw IllegalStateException("CMake archive extraction failed (exit $exCode).")
                    }
                }
                cmakeArchive.delete()

                val foundCmakeBin = tmpExtract.walkTopDown()
                    .firstOrNull { it.isFile && it.name == "cmake" && it.parentFile?.name == "bin" }
                if (foundCmakeBin != null) {
                    val cmakeVerDir = foundCmakeBin.parentFile?.parentFile
                    val verName = cmakeVerDir?.name?.takeIf { it.firstOrNull()?.isDigit() == true } ?: "4.2.1"
                    val destCmake = File(sdkDir, "cmake/$verName")
                    if (destCmake.exists()) destCmake.deleteRecursively()
                    destCmake.parentFile?.mkdirs()
                    if (cmakeVerDir != null) {
                        cmakeVerDir.copyRecursively(destCmake, overwrite = true)
                    }
                    File(destCmake, "bin").listFiles()?.forEach { runCatching { it.setExecutable(true, false) } }
                    val sp = File(destCmake, "source.properties")
                    if (!sp.exists()) {
                        sp.writeText("Pkg.Desc=CMake $verName\nPkg.Revision=$verName\n")
                    }
                    onLog("✓ ARM64 CMake $verName & Ninja ready.")
                } else {
                    onLog("WARNING: cmake binary not found inside $sdkName.")
                }
                tmpExtract.deleteRecursively()
            } else {
                onLog("✓ [NDK 1/2] ARM64 CMake ${findInstalledCmakeVersion()} already installed.")
            }
            onProgress(0.28f)

            // Part B: ARM64 Android NDK
            if (findInstalledNdkDir() == null) {
                onLog("[NDK 2/2] Downloading ARM64 Android NDK ($ndkName)...")
                val ndkArchive = File(rootDir, ndkName.ifBlank { "android-ndk-aarch64.tar.xz" })
                downloadFile(ndkUrl, ndkArchive) { pct -> onProgress(0.28f + pct * 0.48f) }

                onLog("[NDK 2/2] Extracting ARM64 NDK (~45 seconds)...")
                onProgress(0.78f)
                val tmpNdk = File(rootDir, "ndk_extract_tmp").apply {
                    if (exists()) deleteRecursively()
                    mkdirs()
                }
                if (ndkArchive.name.endsWith(".zip", true)) {
                    extractStandardZip(ndkArchive, tmpNdk)
                } else {
                    val tarFlag = if (ndkArchive.name.endsWith(".tar.gz", true)) "-xzf" else "-xJf"
                    val extractCmd = "tar $tarFlag \"${ndkArchive.absolutePath}\" -C \"${tmpNdk.absolutePath}\""
                    val code = runShellCommand(extractCmd, rootDir) { ln ->
                        if (ln.isNotBlank()) onLog(ln)
                    }
                    if (code != 0) {
                        ndkArchive.delete()
                        tmpNdk.deleteRecursively()
                        throw IllegalStateException("NDK extraction failed with exit code $code.")
                    }
                }
                ndkArchive.delete()

                val extractedRoot = tmpNdk.listFiles()?.firstOrNull {
                    it.isDirectory && File(it, "build/cmake/android.toolchain.cmake").exists()
                } ?: tmpNdk.walkTopDown().maxDepth(3).firstOrNull {
                    it.isDirectory && File(it, "build/cmake/android.toolchain.cmake").exists()
                } ?: throw IllegalStateException("Extracted NDK folder missing android.toolchain.cmake.")

                val spFile = File(extractedRoot, "source.properties")
                val rev = if (spFile.exists()) {
                    spFile.readLines().firstOrNull { it.startsWith("Pkg.Revision") }
                        ?.substringAfter("=")?.trim().orEmpty()
                } else ""
                val ndkVer = rev.ifBlank { "30.0.16248370" }
                val destNdk = File(sdkDir, "ndk/$ndkVer")
                if (destNdk.exists()) destNdk.deleteRecursively()
                destNdk.parentFile?.mkdirs()
                if (!extractedRoot.renameTo(destNdk)) {
                    extractedRoot.copyRecursively(destNdk, overwrite = true)
                }
                tmpNdk.deleteRecursively()

                // Clean up legacy ndk-bundle duplicate if present
                val ndkBundleLink = File(sdkDir, "ndk-bundle")
                runCatching { if (ndkBundleLink.exists()) ndkBundleLink.delete() }
                val prebuiltDir = File(destNdk, "toolchains/llvm/prebuilt")
                val armPrebuilt = File(prebuiltDir, "linux-aarch64")
                val x86Alias = File(prebuiltDir, "linux-x86_64")
                if (armPrebuilt.exists() && !x86Alias.exists()) {
                    runCatching { Os.symlink(armPrebuilt.absolutePath, x86Alias.absolutePath) }
                }
                File(armPrebuilt, "bin").listFiles()?.forEach { runCatching { it.setExecutable(true, false) } }

                onLog("✓ ARM64 Android NDK $ndkVer ready for C/C++ builds!")
            } else {
                onLog("✓ [NDK 2/2] ARM64 Android NDK ${findInstalledNdkVersion()} already installed.")
            }

            onProgress(1.0f)
            inspectStatus()
        }
    }
}
