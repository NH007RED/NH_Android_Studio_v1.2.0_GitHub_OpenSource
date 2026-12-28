package com.nh.offlinestudio.runtime

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipInputStream

data class LocalProjectInfo(
    val name: String,
    val dirPath: String,
    val packageName: String,
    val kotlinFileCount: Int,
    val hasGradle: Boolean,
    val lastModified: Long,
    val isOfflineReady: Boolean = false,
)

data class OfflineBuildResult(
    val success: Boolean,
    val apkFile: File?,
    val durationSec: Float,
    val errorSummary: String = "",
)

class ProjectZipBuildEngine(
    private val context: Context,
    private val toolchain: OfflineToolchainManager,
) {

    fun listProjects(): List<LocalProjectInfo> {
        val dir = toolchain.projectsDir
        if (!dir.exists()) return emptyList()
        return dir.listFiles()
            ?.filter { it.isDirectory && !it.name.startsWith(".") }
            ?.sortedByDescending { it.lastModified() }
            ?.map { inspectProject(it) }
            ?: emptyList()
    }

    fun inspectProject(projectDir: File): LocalProjectInfo {
        val ktCount = projectDir.walkTopDown()
            .filter { it.isFile && (it.extension == "kt" || it.extension == "java") }
            .count()
        val hasGradle = File(projectDir, "settings.gradle.kts").exists() ||
            File(projectDir, "settings.gradle").exists() ||
            File(projectDir, "build.gradle.kts").exists() ||
            File(projectDir, "build.gradle").exists()
        val appGradle = listOf(File(projectDir, "app/build.gradle.kts"), File(projectDir, "app/build.gradle"))
            .firstOrNull { it.exists() }
        val pkg = appGradle?.readText()?.let { txt ->
            Regex("applicationId\\s*=?\\s*\"([^\"]+)\"").find(txt)?.groupValues?.getOrNull(1)
                ?: Regex("namespace\\s*=?\\s*\"([^\"]+)\"").find(txt)?.groupValues?.getOrNull(1)
        } ?: "com.nh.app"
        val offlineReady = File(projectDir, OFFLINE_READY_MARKER).exists()

        return LocalProjectInfo(
            name = projectDir.name,
            dirPath = projectDir.absolutePath,
            packageName = pkg,
            kotlinFileCount = ktCount,
            hasGradle = hasGradle,
            lastModified = projectDir.lastModified(),
            isOfflineReady = offlineReady,
        )
    }

    suspend fun importProjectZip(
        zipUri: Uri,
        onLog: (String) -> Unit,
    ): Result<LocalProjectInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val rawName = queryDisplayName(zipUri).removeSuffix(".zip").ifBlank { "ImportedProject" }
            val safeName = rawName.replace(Regex("[^A-Za-z0-9._-]"), "_")
            val destDir = File(toolchain.projectsDir, safeName)
            if (destDir.exists()) destDir.deleteRecursively()
            destDir.mkdirs()

            onLog("Extracting $rawName.zip into ${destDir.absolutePath}...")
            var count = 0
            context.contentResolver.openInputStream(zipUri)?.use { input ->
                ZipInputStream(input.buffered()).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        val out = File(destDir, entry.name)
                        if (!out.canonicalPath.startsWith(destDir.canonicalPath)) {
                            throw SecurityException("Unsafe zip path: ${entry.name}")
                        }
                        if (entry.isDirectory) {
                            out.mkdirs()
                        } else {
                            out.parentFile?.mkdirs()
                            FileOutputStream(out).use { fos -> zis.copyTo(fos) }
                            count++
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
            } ?: throw IllegalStateException("Could not open selected ZIP file.")

            val topChildren = destDir.listFiles()?.filter { it.name != "__MACOSX" } ?: emptyList()
            if (topChildren.size == 1 && topChildren.first().isDirectory &&
                !File(destDir, "settings.gradle.kts").exists() && !File(destDir, "settings.gradle").exists()
            ) {
                val nested = topChildren.first()
                nested.listFiles()?.forEach { child ->
                    child.renameTo(File(destDir, child.name))
                }
                nested.delete()
            }

            File(destDir, ".gradle").takeIf { it.exists() }?.deleteRecursively()
            File(destDir, OFFLINE_READY_MARKER).takeIf { it.exists() }?.delete()
            onLog("✓ Extracted $count files cleanly.")
            inspectProject(destDir)
        }
    }

    fun patchProjectForOfflineArm64(projectDir: File, autoAlignOfflineVersions: Boolean, onLog: (String) -> Unit) {
        val localProps = File(projectDir, "local.properties")
        val propsSb = StringBuilder()
        propsSb.append("sdk.dir=${toolchain.sdkDir.absolutePath}\n")
        val cmakeVer = toolchain.findInstalledCmakeVersion()
        if (cmakeVer.isNotBlank()) {
            val cmakeDir = File(toolchain.sdkDir, "cmake/$cmakeVer")
            if (cmakeDir.exists()) {
                propsSb.append("cmake.dir=${cmakeDir.absolutePath}\n")
                val cmake322 = File(toolchain.sdkDir, "cmake/3.22.1")
                if (!cmake322.exists() && cmakeVer != "3.22.1") {
                    runCatching { android.system.Os.symlink(cmakeDir.absolutePath, cmake322.absolutePath) }
                }
            }
        }
        val ndkBundle = File(toolchain.sdkDir, "ndk-bundle")
        if (ndkBundle.exists() && toolchain.findInstalledNdkDir() != null) {
            runCatching { ndkBundle.delete() }
        }
        localProps.writeText(propsSb.toString())

        val gpFile = File(projectDir, "gradle.properties")
        val existingLines = if (gpFile.exists()) gpFile.readLines() else emptyList()
        val filtered = existingLines.filterNot { ln ->
            ln.startsWith("android.aapt2FromMavenOverride=") ||
                ln.startsWith("org.gradle.jvmargs=") ||
                ln.startsWith("org.gradle.daemon=") ||
                ln.startsWith("org.gradle.workers.max=") ||
                ln.startsWith("android.suppressUnsupportedCompileSdk=") ||
                ln.startsWith("android.builder.sdkDownload=") ||
                ln.startsWith("org.gradle.java.installations.")
        }.toMutableList()

        val aapt2 = toolchain.findAapt2Binary()?.absolutePath.orEmpty()
        if (aapt2.isNotBlank()) {
            filtered.add("android.aapt2FromMavenOverride=$aapt2")
        }
        val homePath = toolchain.homeDir.absolutePath
        val tmpPath = File(toolchain.usrDir, "tmp").apply { mkdirs() }.absolutePath
        File(toolchain.homeDir, ".android").mkdirs()
        toolchain.ensureSdkMetadata()
        // Ensure SDK metadata files exist for AGP 8.x
        val p35Props = File(toolchain.sdkDir, "platforms/android-35/source.properties")
        if (p35Props.parentFile?.exists() == true && !p35Props.exists()) {
            p35Props.writeText("Pkg.Desc=Android SDK Platform 35\nPkg.Revision=1\nAndroidVersion.ApiLevel=35\n")
        }
        val bt35Props = File(toolchain.sdkDir, "build-tools/35.0.0/source.properties")
        if (bt35Props.parentFile?.exists() == true && !bt35Props.exists()) {
            bt35Props.writeText("Pkg.Desc=Android SDK Build-Tools 35.0.0\nPkg.Revision=35.0.0\n")
        }
        filtered.add("org.gradle.jvmargs=-Xmx1536m -XX:MaxMetaspaceSize=512m -Dfile.encoding=UTF-8 -Duser.home=$homePath -Djava.io.tmpdir=$tmpPath")
        filtered.add("org.gradle.daemon=false")
        val javaHomePath = toolchain.findJavaBinary()?.parentFile?.parentFile?.absolutePath.orEmpty()
        filtered.add("org.gradle.workers.max=2")
        filtered.add("android.suppressUnsupportedCompileSdk=35")
        filtered.add("android.builder.sdkDownload=false")
        filtered.add("org.gradle.java.installations.auto-download=false")
        filtered.add("org.gradle.java.installations.auto-detect=false")
        if (javaHomePath.isNotBlank()) {
            filtered.add("org.gradle.java.installations.paths=$javaHomePath")
        }
        gpFile.writeText(filtered.joinToString("\n") + "\n")
        if (autoAlignOfflineVersions) {
            alignProjectVersionsToOfflineCache(projectDir, onLog)
        }
        onLog("✓ Auto-patched local.properties & ARM64 aapt2 / heap limits.")
    }

    private fun alignProjectVersionsToOfflineCache(projectDir: File, onLog: (String) -> Unit) {
        var aligned = false
        val agpRegex = Regex("id\\(\"com\\.android\\.application\"\\)\\s+version\\s+\"[^\"]+\"")
        val ktRegex = Regex("id\\(\"org\\.jetbrains\\.kotlin\\.android\"\\)\\s+version\\s+\"[^\"]+\"")
        val cmpRegex = Regex("id\\(\"org\\.jetbrains\\.kotlin\\.plugin\\.compose\"\\)\\s+version\\s+\"[^\"]+\"")
        val sdkEqRegex = Regex("compileSdk\\s*=\\s*\\d+")
        val sdkSpRegex = Regex("compileSdk\\s+\\d+")
        val ndkVer = toolchain.findInstalledNdkVersion()
        val cmakeVer = toolchain.findInstalledCmakeVersion()

        listOf(File(projectDir, "build.gradle.kts"), File(projectDir, "build.gradle")).forEach { f ->
            if (f.exists()) {
                var txt = f.readText(Charsets.UTF_8)
                val orig = txt
                txt = txt.replace(agpRegex, "id(\"com.android.application\") version \"8.5.2\"")
                txt = txt.replace(ktRegex, "id(\"org.jetbrains.kotlin.android\") version \"2.0.21\"")
                txt = txt.replace(cmpRegex, "id(\"org.jetbrains.kotlin.plugin.compose\") version \"2.0.21\"")
                if (txt != orig) {
                    f.writeText(txt, Charsets.UTF_8)
                    aligned = true
                }
            }
        }
        listOf(File(projectDir, "app/build.gradle.kts"), File(projectDir, "app/build.gradle")).forEach { f ->
            if (f.exists()) {
                var txt = f.readText(Charsets.UTF_8)
                val orig = txt
                txt = txt.replace(sdkEqRegex, "compileSdk = 35")
                txt = txt.replace(sdkSpRegex, "compileSdk 35")
                txt = txt.replace("JavaVersion.VERSION_21", "JavaVersion.VERSION_17")
                txt = txt.replace("jvmTarget = \"21\"", "jvmTarget = \"17\"")
                txt = txt.replace(Regex("jvmToolchain\\(\\d+\\)"), "jvmToolchain(17)")
                if (!txt.contains("buildToolsVersion")) {
                    if (txt.contains("compileSdk = 35")) {
                        txt = txt.replaceFirst("compileSdk = 35", "compileSdk = 35\n    buildToolsVersion = \"35.0.0\"")
                    } else if (txt.contains("compileSdk 35")) {
                        txt = txt.replaceFirst("compileSdk 35", "compileSdk 35\n    buildToolsVersion \"35.0.0\"")
                    }
                }
                if (txt.contains("externalNativeBuild") && ndkVer.isNotBlank()) {
                    if (txt.contains("ndkVersion")) {
                        txt = txt.replace(Regex("ndkVersion\\s*=?\\s*\"[^\"]+\""), "ndkVersion = \"$ndkVer\"")
                    } else if (txt.contains("compileSdk = 35")) {
                        txt = txt.replaceFirst("compileSdk = 35", "compileSdk = 35\n    ndkVersion = \"$ndkVer\"")
                    }
                    if (cmakeVer.isNotBlank() && txt.contains("cmake")) {
                        val verRegex = Regex("(cmake\\s*\\{[^}]*version\\s*=?\\s*)\"[^\"]+\"")
                        if (verRegex.containsMatchIn(txt)) {
                            txt = txt.replace(verRegex, "$1\"$cmakeVer\"")
                        } else {
                            val isKts = f.name.endsWith(".kts")
                            val verLine = if (isKts) "version = \"$cmakeVer\"" else "version \"$cmakeVer\""
                            txt = txt.replaceFirst(Regex("(cmake\\s*\\{)"), "$1\n            $verLine")
                        }
                    }
                    onLog("✓ Auto-aligned Native C/C++ NDK ($ndkVer) & CMake ($cmakeVer).")
                }
                if (txt != orig) {
                    f.writeText(txt, Charsets.UTF_8)
                    aligned = true
                }
            }
        }
        val toml = File(projectDir, "gradle/libs.versions.toml")
        if (toml.exists()) {
            var txt = toml.readText(Charsets.UTF_8)
            val orig = txt
            txt = txt.replace(Regex("agp\\s*=\\s*\"[^\"]+\""), "agp = \"8.5.2\"")
            txt = txt.replace(Regex("kotlin\\s*=\\s*\"[^\"]+\""), "kotlin = \"2.0.21\"")
            if (txt != orig) {
                toml.writeText(txt, Charsets.UTF_8)
                aligned = true
            }
        }
        if (aligned) {
            onLog("✓ Auto-aligned AGP 8.5.2 / Kotlin 2.0.21 / SDK 35 to offline cache.")
        }
    }

    private fun projectUsesNativeCpp(projectDir: File): Boolean {
        return listOf(File(projectDir, "app/build.gradle.kts"), File(projectDir, "app/build.gradle"))
            .filter { it.exists() }
            .any { it.readText(Charsets.UTF_8).contains("externalNativeBuild") }
    }

    fun applyReleaseKeystoreToProject(
        projectDir: File,
        config: ReleaseKeystoreConfig,
        onLog: (String) -> Unit = {},
    ): Boolean {
        if (!config.isConfigured) return false
        return runCatching {
            val srcKs = File(config.filePath)
            if (!srcKs.exists()) return false
            val signingDir = File(projectDir, "app/signing").apply { mkdirs() }
            val safeKsName = config.fileName.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "release.jks" }
            val destKs = File(signingDir, safeKsName)
            srcKs.copyTo(destKs, overwrite = true)

            val effKeyPass = config.effectiveKeyPassword
            File(projectDir, "keystore.properties").writeText(
                "storeFile=signing/$safeKsName\n" +
                    "keyAlias=${config.keyAlias}\n" +
                    "storePassword=${config.storePassword}\n" +
                    "keyPassword=$effKeyPass\n",
                Charsets.UTF_8,
            )

            fun esc(v: String) = v.replace("\\", "\\\\").replace("\"", "\\\"").replace("$", "\\$")
            val ktsFile = File(projectDir, "app/build.gradle.kts")
            val groovyFile = File(projectDir, "app/build.gradle")

            if (ktsFile.exists()) {
                var g = ktsFile.readText(Charsets.UTF_8)
                val block = """
    signingConfigs {
        create("release") {
            storeFile = file("signing/${esc(safeKsName)}")
            storePassword = "${esc(config.storePassword)}"
            keyAlias = "${esc(config.keyAlias)}"
            keyPassword = "${esc(effKeyPass)}"
        }
    }
""".trimEnd()
                if (!g.contains("signingConfigs")) {
                    val btIdx = g.indexOf("buildTypes")
                    if (btIdx > 0) {
                        g = g.substring(0, btIdx) + block + "\n\n    " + g.substring(btIdx)
                    }
                }
                if (g.contains("buildTypes") && !g.contains("signingConfig =")) {
                    g = g.replaceFirst(
                        Regex("(release\\s*\\{)"),
                        "$1\n            signingConfig = signingConfigs.getByName(\"release\")",
                    )
                }
                ktsFile.writeText(g, Charsets.UTF_8)
            } else if (groovyFile.exists()) {
                var g = groovyFile.readText(Charsets.UTF_8)
                val block = """
    signingConfigs {
        release {
            storeFile file("signing/${esc(safeKsName)}")
            storePassword "${esc(config.storePassword)}"
            keyAlias "${esc(config.keyAlias)}"
            keyPassword "${esc(effKeyPass)}"
        }
    }
""".trimEnd()
                if (!g.contains("signingConfigs")) {
                    val btIdx = g.indexOf("buildTypes")
                    if (btIdx > 0) {
                        g = g.substring(0, btIdx) + block + "\n\n    " + g.substring(btIdx)
                    }
                }
                if (g.contains("buildTypes") && !g.contains("signingConfig ")) {
                    g = g.replaceFirst(
                        Regex("(release\\s*\\{)"),
                        "$1\n            signingConfig signingConfigs.release",
                    )
                }
                groovyFile.writeText(g, Charsets.UTF_8)
            }
            onLog("✓ Release keystore, alias & passwords injected into ${projectDir.name}/app/signing/$safeKsName & build.gradle.")
            true
        }.getOrDefault(false)
    }

    private fun shellSingleQuote(value: String): String {
        return "'" + value.replace("'", "'\"'\"'") + "'"
    }

    suspend fun runOfflineGradleBuild(
        projectDir: File,
        isRelease: Boolean,
        offlineMode: Boolean,
        autoAlignOfflineVersions: Boolean = true,
        releaseKeystore: ReleaseKeystoreConfig? = null,
        onStage: (Int, Float) -> Unit,
        onTask: (String, Int) -> Unit = { _, _ -> },
        onLog: (String) -> Unit,
    ): OfflineBuildResult = withContext(Dispatchers.IO) {
        val startMs = System.currentTimeMillis()
        var status = toolchain.inspectStatus()
        val hasCoreMod = File(toolchain.sdkDir, "platforms/android-35/core-for-system-modules.jar").exists()
        if (!hasCoreMod && toolchain.findJavaBinary() != null && toolchain.findAapt2Binary() != null && status.gradleReady) {
            runCatching {
                onLog("Upgrading Android SDK Platform 35 to include core-for-system-modules.jar...")
                toolchain.ensureFullPlatform35(onLog)
                status = toolchain.inspectStatus()
            }.onFailure { err ->
                onLog("WARNING: Could not auto-download official Platform 35: ${err.message}")
            }
        }
        if (!status.jdkAndSdkReady || !status.gradleReady) {
            return@withContext OfflineBuildResult(
                success = false,
                apkFile = null,
                durationSec = 0f,
                errorSummary = "Offline toolchain incomplete. Tap Install Full Offline Pack in Setup once.",
            )
        }

        if (projectUsesNativeCpp(projectDir) && !status.ndkReady) {
            return@withContext OfflineBuildResult(
                success = false,
                apkFile = null,
                durationSec = 0f,
                errorSummary = "This project uses C/C++ (NDK/CMake). Open Setup tab and install the Optional C/C++ NDK & CMake Pack once.",
            )
        }

        onStage(0, 0.12f)
        patchProjectForOfflineArm64(projectDir, autoAlignOfflineVersions, onLog)

        val task = if (isRelease) ":app:assembleRelease" else ":app:assembleDebug"
        val offlineFlag = if (offlineMode) "--offline" else ""
        val gradleBin = toolchain.findGradleBinary()?.absolutePath ?: "gradle"

        val signingArgs = if (isRelease && releaseKeystore != null && releaseKeystore.isConfigured) {
            applyReleaseKeystoreToProject(projectDir, releaseKeystore, onLog)
            onLog("✓ Release signing enabled: ${releaseKeystore.fileName} (alias: ${releaseKeystore.keyAlias})")
            listOf(
                "-Pandroid.injected.signing.store.file=${shellSingleQuote(releaseKeystore.filePath)}",
                "-Pandroid.injected.signing.store.password=${shellSingleQuote(releaseKeystore.storePassword)}",
                "-Pandroid.injected.signing.key.alias=${shellSingleQuote(releaseKeystore.keyAlias)}",
                "-Pandroid.injected.signing.key.password=${shellSingleQuote(releaseKeystore.effectiveKeyPassword)}",
            ).joinToString(" ")
        } else {
            ""
        }

        val cmd = listOf("\"$gradleBin\"", task, offlineFlag, signingArgs, "--no-daemon --console=plain --stacktrace")
            .filter { it.isNotBlank() }
            .joinToString(" ")
        val displayCmd = "\"$gradleBin\" $task $offlineFlag ${if (signingArgs.isNotBlank()) "[signed-release] " else ""}--no-daemon --console=plain --stacktrace"
        onLog("Running: $displayCmd")
        onStage(1, 0.28f)

        var lastError = ""
        var stackFramesShown = 0
        var taskCount = 0
        val exitCode = toolchain.runShellCommand(cmd, projectDir) { line ->
            val trimmed = line.trimStart()
            if (trimmed.startsWith("> Task ")) {
                taskCount++
                val taskName = trimmed.removePrefix("> Task ").substringBefore(" ").trim()
                onTask(taskName, taskCount)
            }
            val isStackFrame = trimmed.startsWith("at ") || trimmed.startsWith("... ")
            if (trimmed.startsWith("Caused by:")) {
                stackFramesShown = 0
                onLog(line)
                lastError = trimmed.take(180)
            } else if (isStackFrame) {
                if (stackFramesShown < 3 && (trimmed.contains("com.android.build") || trimmed.contains("org.gradle.api") || trimmed.contains("org.jetbrains.kotlin"))) {
                    stackFramesShown++
                    onLog("  $trimmed")
                }
            } else {
                onLog(line)
            }
            val low = line.lowercase()
            when {
                low.contains("compile") && (low.contains("kotlin") || low.contains("cmake") || low.contains("ndk")) -> onStage(1, 0.45f)
                low.contains("process") && low.contains("resources") -> onStage(2, 0.62f)
                low.contains("dex") || low.contains("merge") -> onStage(3, 0.78f)
                low.contains("package") || low.contains("assemble") -> onStage(4, 0.92f)
                low.contains("error:") || low.contains("failure:") || low.contains("caused by:") -> {
                    lastError = line.take(180)
                }
            }
        }

        val elapsed = (System.currentTimeMillis() - startMs) / 1000f
        if (exitCode == 0) {
            val variant = if (isRelease) "release" else "debug"
            val apkDir = File(projectDir, "app/build/outputs/apk/$variant")
            val apkFiles = apkDir.listFiles()?.filter { it.extension == "apk" }.orEmpty()
            val apk = apkFiles.firstOrNull { !it.name.contains("unsigned", ignoreCase = true) }
                ?: apkFiles.firstOrNull()
            if (apk != null) {
                runCatching { File(projectDir, OFFLINE_READY_MARKER).writeText("ok\n") }
            }
            onStage(4, 1.0f)
            OfflineBuildResult(success = apk != null, apkFile = apk, durationSec = elapsed)
        } else {
            OfflineBuildResult(
                success = false,
                apkFile = null,
                durationSec = elapsed,
                errorSummary = lastError.ifBlank { "Gradle exited with code $exitCode. Check console log." },
            )
        }
    }

    fun createStarterProject(appName: String, packageName: String): LocalProjectInfo {
        val safeName = appName.replace(Regex("[^A-Za-z0-9._-]"), "").ifBlank { "MyOfflineApp" }
        val pkg = packageName.trim().ifBlank { "com.nh.${safeName.lowercase()}" }
        val pkgPath = pkg.replace('.', '/')
        val root = File(toolchain.projectsDir, safeName)
        root.mkdirs()

        File(root, "settings.gradle.kts").writeText(
            """
            pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
            dependencyResolutionManagement {
                repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
                repositories { google(); mavenCentral() }
            }
            rootProject.name = "$safeName"
            include(":app")
            """.trimIndent()
        )
        File(root, "build.gradle.kts").writeText(
            """
            plugins {
                id("com.android.application") version "8.5.2" apply false
                id("org.jetbrains.kotlin.android") version "2.0.21" apply false
                id("org.jetbrains.kotlin.plugin.compose") version "2.0.21" apply false
            }
            """.trimIndent()
        )
        val appDir = File(root, "app")
        appDir.mkdirs()
        File(appDir, "build.gradle.kts").writeText(
            """
            plugins {
                id("com.android.application")
                id("org.jetbrains.kotlin.android")
                id("org.jetbrains.kotlin.plugin.compose")
            }
            android {
                namespace = "$pkg"
                compileSdk = 35
                defaultConfig {
                    applicationId = "$pkg"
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
                buildFeatures { compose = true }
            }
            dependencies {
                val composeBom = platform("androidx.compose:compose-bom:2024.10.01")
                implementation(composeBom)
                implementation("androidx.core:core-ktx:1.13.1")
                implementation("androidx.activity:activity-compose:1.9.3")
                implementation("androidx.compose.ui:ui")
                implementation("androidx.compose.material3:material3")
            }
            """.trimIndent()
        )
        val manifestDir = File(appDir, "src/main")
        manifestDir.mkdirs()
        File(manifestDir, "AndroidManifest.xml").writeText(
            """
            <?xml version="1.0" encoding="utf-8"?>
            <manifest xmlns:android="http://schemas.android.com/apk/res/android">
                <application android:label="$appName">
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
        val codeDir = File(appDir, "src/main/java/$pkgPath")
        codeDir.mkdirs()
        File(codeDir, "MainActivity.kt").writeText(
            """
            package $pkg

            import android.os.Bundle
            import androidx.activity.ComponentActivity
            import androidx.activity.compose.setContent
            import androidx.compose.foundation.layout.*
            import androidx.compose.material3.*
            import androidx.compose.runtime.*
            import androidx.compose.ui.Alignment
            import androidx.compose.ui.Modifier
            import androidx.compose.ui.unit.dp

            class MainActivity : ComponentActivity() {
                override fun onCreate(savedInstanceState: Bundle?) {
                    super.onCreate(savedInstanceState)
                    setContent {
                        MaterialTheme {
                            var count by remember { mutableIntStateOf(0) }
                            Surface(modifier = Modifier.fillMaxSize()) {
                                Column(
                                    modifier = Modifier.fillMaxSize().padding(24.dp),
                                    verticalArrangement = Arrangement.Center,
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Text("$appName", style = MaterialTheme.typography.headlineMedium)
                                    Spacer(Modifier.height(12.dp))
                                    Text("Built 100% Offline on NH Studio", style = MaterialTheme.typography.bodyMedium)
                                    Spacer(Modifier.height(20.dp))
                                    Button(onClick = { count++ }) {
                                        Text("Tapped ${'$'}count times")
                                    }
                                }
                            }
                        }
                    }
                }
            }
            """.trimIndent()
        )
        return inspectProject(root)
    }

    fun installApk(apkFile: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun shareApk(apkFile: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/vnd.android.package-archive"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "Share Built APK").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    private fun queryDisplayName(uri: Uri): String {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) {
                return cursor.getString(idx) ?: "project.zip"
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "project.zip"
    }

    companion object {
        const val OFFLINE_READY_MARKER = ".nh_offline_ready"
    }
}
