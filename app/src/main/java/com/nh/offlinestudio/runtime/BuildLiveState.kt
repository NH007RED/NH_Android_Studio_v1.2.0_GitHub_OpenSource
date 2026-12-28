package com.nh.offlinestudio.runtime

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class BuildFlowEvent(
    val id: Long,
    val stage: Int,
    val label: String,
    val detail: String,
    val isFile: Boolean,
    val elapsedSec: Float,
)

data class LiveBuildSnapshot(
    val isBuilding: Boolean = false,
    val projectName: String = "",
    val projectDirPath: String = "",
    val isRelease: Boolean = false,
    val offlineMode: Boolean = false,
    val buildStage: Int = -1,
    val buildProgress: Float = 0f,
    val activeTaskName: String = "",
    val activeFileName: String = "",
    val completedTaskCount: Int = 0,
    val elapsedSec: Float = 0f,
    val buildLogs: List<String> = emptyList(),
    val flowEvents: List<BuildFlowEvent> = emptyList(),
    val lastBuildResult: OfflineBuildResult? = null,
    val completionToken: Long = 0L,
)

object BuildLiveState {
    private val _state = MutableStateFlow(LiveBuildSnapshot())
    val state: StateFlow<LiveBuildSnapshot> = _state.asStateFlow()

    private val fileNameRegex = Regex("([A-Za-z0-9_.-]+\\.(?:kt|java|xml|c|cpp|h|so|dex|apk|gradle\\.kts|gradle|properties|jks|jar))")
    private val taskRegex = Regex("^>\\s*Task\\s+(:[A-Za-z0-9:_\\-\\[\\].]+)")

    @Volatile
    private var eventSeq = 0L

    fun startBuild(
        projectName: String,
        projectDirPath: String,
        isRelease: Boolean,
        offlineMode: Boolean,
    ) {
        val initialLog = "Building $projectName (${if (isRelease) "Release" else "Debug"}${if (offlineMode) " • Offline" else " • Sync"})..."
        _state.value = LiveBuildSnapshot(
            isBuilding = true,
            projectName = projectName,
            projectDirPath = projectDirPath,
            isRelease = isRelease,
            offlineMode = offlineMode,
            buildStage = 0,
            buildProgress = 0.05f,
            activeTaskName = "Auto-patching ARM64",
            activeFileName = "local.properties",
            completedTaskCount = 0,
            elapsedSec = 0f,
            buildLogs = listOf(initialLog),
            flowEvents = listOf(
                BuildFlowEvent(
                    id = ++eventSeq,
                    stage = 0,
                    label = "ZIP → ARM64 Patch",
                    detail = "local.properties & build.gradle",
                    isFile = false,
                    elapsedSec = 0f,
                )
            ),
            lastBuildResult = null,
        )
    }

    fun updateStage(stage: Int, progress: Float, elapsedSec: Float) {
        _state.update {
            it.copy(
                buildStage = stage,
                buildProgress = progress.coerceIn(0f, 1f),
                elapsedSec = elapsedSec,
            )
        }
    }

    fun updateTask(taskName: String, completedCount: Int, elapsedSec: Float) {
        _state.update { st ->
            val evt = BuildFlowEvent(
                id = ++eventSeq,
                stage = st.buildStage.coerceIn(0, 4),
                label = taskName,
                detail = st.activeFileName.ifBlank { stageLabel(st.buildStage) },
                isFile = false,
                elapsedSec = elapsedSec,
            )
            st.copy(
                activeTaskName = taskName,
                completedTaskCount = completedCount,
                elapsedSec = elapsedSec,
                flowEvents = (st.flowEvents + evt).takeLast(24),
            )
        }
    }

    fun appendLog(line: String, elapsedSec: Float) {
        val parsedTask = taskRegex.find(line)?.groupValues?.getOrNull(1)
        val parsedFile = fileNameRegex.find(line)?.groupValues?.getOrNull(1)
        _state.update { st ->
            val nextFile = parsedFile ?: st.activeFileName
            val nextTask = parsedTask ?: st.activeTaskName
            val updatedEvents = if (parsedFile != null && parsedFile != st.activeFileName) {
                val evt = BuildFlowEvent(
                    id = ++eventSeq,
                    stage = st.buildStage.coerceIn(0, 4),
                    label = parsedFile,
                    detail = nextTask.ifBlank { stageLabel(st.buildStage) },
                    isFile = true,
                    elapsedSec = elapsedSec,
                )
                (st.flowEvents + evt).takeLast(24)
            } else {
                st.flowEvents
            }
            st.copy(
                activeFileName = nextFile,
                activeTaskName = nextTask,
                elapsedSec = elapsedSec,
                buildLogs = (st.buildLogs + line).takeLast(400),
                flowEvents = updatedEvents,
            )
        }
    }

    fun finishBuild(result: OfflineBuildResult) {
        _state.update { st ->
            val finalFile = if (result.success) result.apkFile?.name ?: "app.apk" else st.activeFileName
            val evt = BuildFlowEvent(
                id = ++eventSeq,
                stage = if (result.success) 4 else st.buildStage.coerceIn(0, 4),
                label = if (result.success) finalFile else "BUILD FAILED",
                detail = if (result.success) "Signed APK Ready" else result.errorSummary.take(64),
                isFile = result.success,
                elapsedSec = result.durationSec,
            )
            st.copy(
                isBuilding = false,
                buildStage = if (result.success) 4 else st.buildStage,
                buildProgress = if (result.success) 1f else st.buildProgress,
                activeFileName = finalFile,
                elapsedSec = result.durationSec,
                lastBuildResult = result,
                flowEvents = (st.flowEvents + evt).takeLast(24),
                completionToken = System.currentTimeMillis(),
            )
        }
    }

    fun clearIfIdle() {
        if (!_state.value.isBuilding) {
            _state.update { it.copy(lastBuildResult = null, buildLogs = emptyList(), flowEvents = emptyList(), buildProgress = 0f, buildStage = -1) }
        }
    }

    fun stageLabel(stage: Int): String = when (stage) {
        0 -> "ZIP • ARM64 Patch"
        1 -> "Kotlin & Compose"
        2 -> "AAPT2 Resources"
        3 -> "D8 Dex Engine"
        4 -> "Package & Sign APK"
        else -> "Engine Ready"
    }
}
