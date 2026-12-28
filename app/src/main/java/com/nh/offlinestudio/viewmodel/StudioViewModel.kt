package com.nh.offlinestudio.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nh.offlinestudio.runtime.BuildForegroundService
import com.nh.offlinestudio.runtime.BuildLiveState
import com.nh.offlinestudio.runtime.LocalProjectInfo
import com.nh.offlinestudio.runtime.OfflineBuildResult
import com.nh.offlinestudio.runtime.OfflineToolchainManager
import com.nh.offlinestudio.runtime.ProjectZipBuildEngine
import com.nh.offlinestudio.runtime.ReleaseKeystoreConfig
import com.nh.offlinestudio.runtime.ReleaseKeystoreStore
import com.nh.offlinestudio.runtime.ToolchainStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader

data class OpenEditorTab(
    val filePath: String,
    val title: String,
    val content: String,
    val isModified: Boolean = false,
)

data class StudioUiState(
    val isDarkTheme: Boolean = false,
    val selectedTab: Int = 0,
    val toolchain: ToolchainStatus = ToolchainStatus(),
    val isToolchainLoaded: Boolean = false,
    val showStartupAnimation: Boolean = true,
    val isInstallingToolchain: Boolean = false,
    val installProgress: Float = 0f,
    val isInstallingNdk: Boolean = false,
    val ndkInstallProgress: Float = 0f,
    val installLogs: List<String> = emptyList(),

    val projects: List<LocalProjectInfo> = emptyList(),
    val activeProject: LocalProjectInfo? = null,

    val isBuilding: Boolean = false,
    val buildStage: Int = -1,
    val buildProgress: Float = 0f,
    val activeBuildTask: String = "",
    val completedTaskCount: Int = 0,
    val offlineMode: Boolean = false,
    val autoAlignOfflineVersions: Boolean = true,
    val releaseMode: Boolean = false,
    val releaseKeystore: ReleaseKeystoreConfig = ReleaseKeystoreConfig(),
    val buildLogs: List<String> = emptyList(),
    val lastBuildResult: OfflineBuildResult? = null,

    val projectFiles: List<File> = emptyList(),
    val openTabs: List<OpenEditorTab> = emptyList(),
    val activeTabIndex: Int = 0,

    val logcatLines: List<String> = emptyList(),
    val terminalLines: List<String> = listOf("NH Android Studio Bionic Shell ready. Type `java -version` or `gradle -v`."),
    val isRunningTerminal: Boolean = false,
    val snackbarMessage: String? = null,
)

class StudioViewModel(application: Application) : AndroidViewModel(application) {

    val toolchainManager = OfflineToolchainManager(application)
    val buildEngine = ProjectZipBuildEngine(application, toolchainManager)
    private val keystoreStore = ReleaseKeystoreStore(application)

    private val _uiState = MutableStateFlow(StudioUiState())
    val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

    private var lastCompletionToken = 0L

    init {
        refreshAll()
        observeBackgroundBuild()
    }

    private fun observeBackgroundBuild() {
        viewModelScope.launch {
            BuildLiveState.state.collect { snap ->
                _uiState.update { st ->
                    val finishedNow = snap.completionToken > 0L && snap.completionToken != lastCompletionToken && !snap.isBuilding
                    val res = snap.lastBuildResult
                    if (finishedNow) {
                        lastCompletionToken = snap.completionToken
                        if (res?.success == true) {
                            viewModelScope.launch(Dispatchers.IO) {
                                val updatedList = buildEngine.listProjects()
                                val updatedActive = st.activeProject?.let { cur ->
                                    updatedList.firstOrNull { it.dirPath == cur.dirPath } ?: cur.copy(isOfflineReady = true)
                                }
                                _uiState.update { inner ->
                                    inner.copy(
                                        projects = updatedList,
                                        activeProject = updatedActive,
                                        offlineMode = true,
                                    )
                                }
                            }
                        }
                    }
                    st.copy(
                        isBuilding = snap.isBuilding,
                        buildStage = if (snap.buildStage >= 0) snap.buildStage else st.buildStage,
                        buildProgress = if (snap.isBuilding || snap.lastBuildResult != null) snap.buildProgress else st.buildProgress,
                        activeBuildTask = snap.activeTaskName.ifBlank { st.activeBuildTask },
                        completedTaskCount = if (snap.isBuilding || snap.lastBuildResult != null) snap.completedTaskCount else st.completedTaskCount,
                        buildLogs = if (snap.buildLogs.isNotEmpty()) snap.buildLogs else st.buildLogs,
                        lastBuildResult = snap.lastBuildResult ?: st.lastBuildResult,
                        snackbarMessage = if (finishedNow && res != null) {
                            if (res.success) {
                                "APK Built in ${"%.1f".format(res.durationSec)}s! Offline Mode auto-enabled."
                            } else {
                                res.errorSummary
                            }
                        } else st.snackbarMessage,
                    )
                }
            }
        }
    }

    fun dismissStartupAnimation() {
        _uiState.update { st ->
            st.copy(
                showStartupAnimation = false,
                selectedTab = if (st.toolchain.allReady) 1 else 0,
            )
        }
    }

    fun toggleDarkTheme() {
        _uiState.update { it.copy(isDarkTheme = !it.isDarkTheme) }
    }

    fun selectTab(index: Int) {
        _uiState.update { it.copy(selectedTab = index) }
        if (index == 3) refreshLogcat()
    }

    fun clearMessage() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    fun showMessage(message: String) {
        _uiState.update { it.copy(snackbarMessage = message) }
    }

    fun setOfflineMode(enabled: Boolean) {
        _uiState.update { it.copy(offlineMode = enabled) }
    }

    fun setAutoAlignOfflineVersions(enabled: Boolean) {
        _uiState.update { it.copy(autoAlignOfflineVersions = enabled) }
    }

    fun setReleaseMode(release: Boolean) {
        _uiState.update { it.copy(releaseMode = release) }
    }

    fun importReleaseKeystore(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val res = keystoreStore.importKeystoreUri(uri)
            res.onSuccess { (name, path) ->
                val updated = _uiState.value.releaseKeystore.copy(
                    fileName = name,
                    filePath = path,
                )
                keystoreStore.save(updated)
                _uiState.update {
                    it.copy(
                        releaseKeystore = updated,
                        snackbarMessage = "Keystore selected: $name",
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(snackbarMessage = err.message ?: "Could not load keystore file")
                }
            }
        }
    }

    fun saveReleaseKeystore(keyAlias: String, storePassword: String, keyPassword: String) {
        val current = _uiState.value.releaseKeystore
        val updated = current.copy(
            keyAlias = keyAlias.trim(),
            storePassword = storePassword,
            keyPassword = keyPassword,
        )
        keystoreStore.save(updated)
        val activeProj = _uiState.value.activeProject
        val injected = if (updated.isConfigured && activeProj != null) {
            buildEngine.applyReleaseKeystoreToProject(File(activeProj.dirPath), updated)
        } else false
        _uiState.update {
            it.copy(
                releaseKeystore = updated,
                snackbarMessage = when {
                    updated.isConfigured && injected -> "Keystore & passwords added to ${activeProj?.name}!"
                    updated.isConfigured -> "Release keystore saved (${updated.fileName})"
                    else -> "Release details saved. Pick a .jks file if not selected."
                },
            )
        }
    }

    fun clearReleaseKeystore() {
        keystoreStore.clear()
        _uiState.update {
            it.copy(
                releaseKeystore = ReleaseKeystoreConfig(),
                snackbarMessage = "Release keystore removed.",
            )
        }
    }

    fun refreshAll() {
        viewModelScope.launch(Dispatchers.IO) {
            val status = toolchainManager.inspectStatus()
            val list = buildEngine.listProjects()
            val savedKeystore = keystoreStore.load()
            val currentActive = _uiState.value.activeProject?.let { cur ->
                list.firstOrNull { it.dirPath == cur.dirPath }
            } ?: list.firstOrNull()

            _uiState.update {
                it.copy(
                    toolchain = status,
                    isToolchainLoaded = true,
                    projects = list,
                    activeProject = currentActive,
                    offlineMode = currentActive?.isOfflineReady ?: false,
                    releaseKeystore = savedKeystore,
                )
            }
            if (currentActive != null) loadProjectFiles(File(currentActive.dirPath))
        }
    }

    fun installToolchain() {
        if (_uiState.value.isInstallingToolchain || _uiState.value.isInstallingNdk) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isInstallingToolchain = true,
                    installProgress = 0.04f,
                    installLogs = listOf("Starting NH Offline Studio ARM64 toolchain setup..."),
                )
            }
            val result = toolchainManager.installFullOfflineToolchain(
                onLog = { ln ->
                    _uiState.update { st -> st.copy(installLogs = (st.installLogs + ln).takeLast(120)) }
                },
                onProgress = { pct ->
                    _uiState.update { it.copy(installProgress = pct) }
                },
            )
            result.onSuccess { status ->
                _uiState.update {
                    it.copy(
                        isInstallingToolchain = false,
                        installProgress = if (status.allReady) 1f else it.installProgress,
                        toolchain = status,
                        snackbarMessage = if (status.allReady) {
                            "Offline toolchain ready!"
                        } else {
                            "${status.completedSteps} of 5 steps ready. Grant Storage if pending."
                        },
                    )
                }
            }.onFailure { err ->
                val latestStatus = withContext(Dispatchers.IO) { toolchainManager.inspectStatus() }
                _uiState.update { st ->
                    st.copy(
                        isInstallingToolchain = false,
                        toolchain = latestStatus,
                        installLogs = (st.installLogs + "ERROR: ${err.message}").takeLast(120),
                        snackbarMessage = err.message ?: "Toolchain setup failed",
                    )
                }
            }
        }
    }

    fun installNdkPack() {
        if (_uiState.value.isInstallingNdk || _uiState.value.isInstallingToolchain) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isInstallingNdk = true,
                    ndkInstallProgress = 0.03f,
                    installLogs = listOf("Starting Optional ARM64 C/C++ NDK & CMake Pack install..."),
                )
            }
            val result = toolchainManager.installNativeNdkAndCmakePack(
                onLog = { ln ->
                    _uiState.update { st -> st.copy(installLogs = (st.installLogs + ln).takeLast(120)) }
                },
                onProgress = { pct ->
                    _uiState.update { it.copy(ndkInstallProgress = pct) }
                },
            )
            result.onSuccess { status ->
                _uiState.update {
                    it.copy(
                        isInstallingNdk = false,
                        ndkInstallProgress = 1f,
                        toolchain = status,
                        snackbarMessage = if (status.ndkReady) {
                            "C/C++ NDK (${status.ndkVersion}) & CMake (${status.cmakeVersion}) ready!"
                        } else {
                            "NDK install finished with warnings. Check Setup Console."
                        },
                    )
                }
            }.onFailure { err ->
                val latestStatus = withContext(Dispatchers.IO) { toolchainManager.inspectStatus() }
                _uiState.update { st ->
                    st.copy(
                        isInstallingNdk = false,
                        toolchain = latestStatus,
                        installLogs = (st.installLogs + "ERROR: ${err.message}").takeLast(120),
                        snackbarMessage = err.message ?: "NDK/CMake install failed",
                    )
                }
            }
        }
    }

    fun importZipAndSelect(uri: Uri, startBuildImmediately: Boolean = false) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    selectedTab = 1,
                    offlineMode = false,
                    buildLogs = listOf("Importing new Android Studio ZIP (Auto-Sync enabled for 1st build)..."),
                    lastBuildResult = null,
                )
            }
            val res = buildEngine.importProjectZip(uri) { ln ->
                _uiState.update { st -> st.copy(buildLogs = (st.buildLogs + ln).takeLast(300)) }
            }
            res.onSuccess { proj ->
                val list = withContext(Dispatchers.IO) { buildEngine.listProjects() }
                _uiState.update {
                    it.copy(
                        projects = list,
                        activeProject = proj,
                        offlineMode = proj.isOfflineReady,
                        snackbarMessage = "Imported ${proj.name} • Auto-Sync ON for 1st build",
                    )
                }
                loadProjectFiles(File(proj.dirPath))
                if (startBuildImmediately) startOfflineBuild()
            }.onFailure { err ->
                _uiState.update { st ->
                    st.copy(
                        buildLogs = (st.buildLogs + "ERROR: ${err.message}").takeLast(300),
                        snackbarMessage = err.message ?: "ZIP import failed",
                    )
                }
            }
        }
    }

    fun selectProject(project: LocalProjectInfo, jumpToTab: Int? = null) {
        _uiState.update {
            it.copy(
                activeProject = project,
                offlineMode = project.isOfflineReady,
                selectedTab = jumpToTab ?: it.selectedTab,
                openTabs = emptyList(),
                activeTabIndex = 0,
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            loadProjectFiles(File(project.dirPath))
        }
    }

    fun createNewProject(name: String, packageName: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val created = buildEngine.createStarterProject(name, packageName)
            val list = buildEngine.listProjects()
            _uiState.update {
                it.copy(
                    projects = list,
                    activeProject = created,
                    offlineMode = created.isOfflineReady,
                    selectedTab = 2,
                    snackbarMessage = "Created ${created.name}",
                )
            }
            loadProjectFiles(File(created.dirPath))
        }
    }

    fun startOfflineBuild() {
        val proj = _uiState.value.activeProject ?: run {
            _uiState.update { it.copy(snackbarMessage = "Select or import a project ZIP first.") }
            return
        }
        if (_uiState.value.isBuilding) return
        saveAllOpenTabs()
        _uiState.update { it.copy(selectedTab = 1) }
        BuildForegroundService.startBuild(
            context = getApplication(),
            projectDirPath = proj.dirPath,
            projectName = proj.name,
            isRelease = _uiState.value.releaseMode,
            offlineMode = _uiState.value.offlineMode,
            autoAlign = _uiState.value.autoAlignOfflineVersions,
        )
    }

    fun cancelOfflineBuild() {
        BuildForegroundService.cancelBuild(getApplication())
    }

    private fun loadProjectFiles(projectDir: File) {
        val skipped = setOf(".git", ".gradle", "build", ".idea")
        val files = projectDir.walkTopDown()
            .onEnter { it.name !in skipped }
            .filter { it.isFile && it.length() < 250_000L }
            .sortedBy { it.path }
            .take(120)
            .toList()
        _uiState.update { it.copy(projectFiles = files) }
        val mainFile = files.firstOrNull { it.name == "MainActivity.kt" }
            ?: files.firstOrNull { it.extension == "kt" }
            ?: files.firstOrNull { it.name == "build.gradle.kts" }
        if (mainFile != null) openFileInEditor(mainFile)
    }

    fun openFileInEditor(file: File) {
        viewModelScope.launch(Dispatchers.IO) {
            val existingIdx = _uiState.value.openTabs.indexOfFirst { it.filePath == file.absolutePath }
            if (existingIdx >= 0) {
                _uiState.update { it.copy(activeTabIndex = existingIdx) }
                return@launch
            }
            val text = runCatching { file.readText(Charsets.UTF_8) }.getOrDefault("")
            val tab = OpenEditorTab(filePath = file.absolutePath, title = file.name, content = text)
            _uiState.update { st ->
                val updated = st.openTabs + tab
                st.copy(openTabs = updated, activeTabIndex = updated.lastIndex)
            }
        }
    }

    fun selectEditorTab(idx: Int) {
        _uiState.update { it.copy(activeTabIndex = idx.coerceIn(0, (it.openTabs.size - 1).coerceAtLeast(0))) }
    }

    fun updateActiveEditorText(newText: String) {
        _uiState.update { st ->
            val idx = st.activeTabIndex
            if (idx !in st.openTabs.indices) return@update st
            val updated = st.openTabs.toMutableList()
            updated[idx] = updated[idx].copy(content = newText, isModified = true)
            st.copy(openTabs = updated)
        }
    }

    fun saveAllOpenTabs() {
        val tabs = _uiState.value.openTabs
        if (tabs.none { it.isModified }) return
        viewModelScope.launch(Dispatchers.IO) {
            val saved = tabs.map { tab ->
                if (tab.isModified) {
                    runCatching { File(tab.filePath).writeText(tab.content, Charsets.UTF_8) }
                    tab.copy(isModified = false)
                } else tab
            }
            _uiState.update { it.copy(openTabs = saved, snackbarMessage = "Saved files.") }
        }
    }

    fun refreshLogcat() {
        viewModelScope.launch(Dispatchers.IO) {
            val out = mutableListOf<String>()
            runCatching {
                val proc = ProcessBuilder("logcat", "-d", "-t", "120", "*:I").redirectErrorStream(true).start()
                BufferedReader(InputStreamReader(proc.inputStream)).use { br ->
                    var ln = br.readLine()
                    while (ln != null) {
                        out.add(ln)
                        ln = br.readLine()
                    }
                }
            }
            _uiState.update { it.copy(logcatLines = if (out.isEmpty()) listOf("No recent logcat entries.") else out) }
        }
    }

    fun runTerminalCommand(cmd: String) {
        val clean = cmd.trim()
        if (clean.isBlank() || _uiState.value.isRunningTerminal) return
        viewModelScope.launch {
            _uiState.update { st ->
                st.copy(
                    isRunningTerminal = true,
                    terminalLines = (st.terminalLines + "$ $clean").takeLast(250),
                )
            }
            val workDir = _uiState.value.activeProject?.let { File(it.dirPath) } ?: toolchainManager.homeDir
            val code = toolchainManager.runShellCommand(clean, workDir) { line ->
                _uiState.update { st -> st.copy(terminalLines = (st.terminalLines + line).takeLast(250)) }
            }
            _uiState.update { st ->
                st.copy(
                    isRunningTerminal = false,
                    terminalLines = (st.terminalLines + "[exit $code]").takeLast(250),
                )
            }
        }
    }
}
