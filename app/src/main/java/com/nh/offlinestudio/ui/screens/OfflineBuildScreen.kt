package com.nh.offlinestudio.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nh.offlinestudio.runtime.BuildLiveState
import com.nh.offlinestudio.runtime.ErrorDiagnosticsHelper
import com.nh.offlinestudio.ui.components.BuildPipelineMotionCanvas
import com.nh.offlinestudio.ui.components.ReleaseKeystoreDialog
import com.nh.offlinestudio.ui.theme.LocalStudioPalette
import com.nh.offlinestudio.viewmodel.StudioUiState
import java.io.File

@Composable
fun OfflineBuildScreen(
    state: StudioUiState,
    onPickZip: (Uri, Boolean) -> Unit,
    onStartBuild: () -> Unit,
    onCancelBuild: () -> Unit,
    onToggleOfflineMode: (Boolean) -> Unit,
    onToggleAutoAlign: (Boolean) -> Unit,
    onToggleReleaseMode: (Boolean) -> Unit,
    onPickReleaseKeystore: (Uri) -> Unit,
    onSaveReleaseKeystore: (String, String, String) -> Unit,
    onClearReleaseKeystore: () -> Unit,
    onShowMessage: (String) -> Unit,
    onInstallApk: (File) -> Unit,
    onShareApk: (File) -> Unit,
) {
    val pal = LocalStudioPalette.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var showKeystoreDialog by remember { mutableStateOf(false) }
    var showFullScreenVisualizer by remember { mutableStateOf(false) }
    val liveSnapshot by BuildLiveState.state.collectAsState()

    val zipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onPickZip(uri, true)
    }

    if (showFullScreenVisualizer) {
        FullScreenBuildVisualizer(
            snapshot = liveSnapshot,
            fallbackProjectName = state.activeProject?.name.orEmpty(),
            onDismiss = { showFullScreenVisualizer = false },
            onCancelBuild = onCancelBuild,
            onInstallApk = onInstallApk,
            onShareApk = onShareApk,
        )
    }

    if (showKeystoreDialog) {
        ReleaseKeystoreDialog(
            initialConfig = state.releaseKeystore,
            onPickKeystoreUri = onPickReleaseKeystore,
            onSave = { alias, storePass, keyPass ->
                onSaveReleaseKeystore(alias, storePass, keyPass)
                showKeystoreDialog = false
            },
            onRemove = {
                onClearReleaseKeystore()
                showKeystoreDialog = false
            },
            onDismiss = { showKeystoreDialog = false },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 14.dp),
    ) {
        Text(
            text = "Offline Build",
            style = MaterialTheme.typography.headlineSmall,
            color = pal.textPrimary,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Select any Android Studio .zip to auto-patch & compile locally.",
            style = MaterialTheme.typography.bodyMedium,
            color = pal.textSecondary,
        )
        Spacer(Modifier.height(14.dp))

        // Select Project ZIP Hero Card
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = pal.bgCard,
            border = BorderStroke(1.dp, pal.borderSubtle),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(pal.bgSurface),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.FolderZip, contentDescription = null, tint = pal.textPrimary)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = state.activeProject?.name ?: "No Project Selected",
                                color = pal.textPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                            )
                            val proj = state.activeProject
                            if (proj != null) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (proj.isOfflineReady) pal.statusGreenBg else pal.bgSurface,
                                ) {
                                    Text(
                                        text = if (proj.isOfflineReady) "Offline Ready" else "New • Sync",
                                        color = if (proj.isOfflineReady) pal.statusGreen else pal.textSecondary,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                }
                            }
                        }
                        Text(
                            text = state.activeProject?.let { "${it.packageName} • ${it.kotlinFileCount} source files" }
                                ?: "Pick a project .zip or create one in Projects tab",
                            color = pal.textSecondary,
                            fontSize = 12.5.sp,
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { zipLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) },
                        enabled = !state.isBuilding,
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = pal.primaryButtonBg,
                            contentColor = pal.primaryButtonFg,
                        ),
                    ) {
                        Icon(Icons.Rounded.FolderZip, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Select ZIP & Build", fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp)
                    }
                    OutlinedButton(
                        onClick = onStartBuild,
                        enabled = !state.isBuilding && state.activeProject != null,
                        modifier = Modifier.height(46.dp),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, pal.borderSubtle),
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = pal.textPrimary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Rebuild", color = pal.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp)
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // Variant, Smart Auto-Offline, Auto-Align & Release Keystore Card
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = pal.bgCard,
            border = BorderStroke(1.dp, pal.borderSubtle),
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("100% Offline Mode (--offline)", color = pal.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Text(
                            text = if (state.offlineMode) {
                                "Auto-ON for cached project • builds with zero internet"
                            } else {
                                "Auto-OFF for new project • 1st build caches libs, then auto-ON"
                            },
                            color = pal.textSecondary,
                            fontSize = 11.5.sp,
                        )
                    }
                    Switch(
                        checked = state.offlineMode,
                        onCheckedChange = onToggleOfflineMode,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = pal.primaryButtonFg,
                            checkedTrackColor = pal.primaryButtonBg,
                        ),
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Auto-Align to Offline Cache", color = pal.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Text("Maps ZIP AGP / Kotlin / SDK / NDK versions to local cache", color = pal.textSecondary, fontSize = 11.5.sp)
                    }
                    Switch(
                        checked = state.autoAlignOfflineVersions,
                        onCheckedChange = onToggleAutoAlign,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = pal.primaryButtonFg,
                            checkedTrackColor = pal.primaryButtonBg,
                        ),
                    )
                }
                Spacer(Modifier.height(10.dp))
                // Debug | Release Segmented Control
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(pal.bgSurface)
                        .padding(3.dp),
                ) {
                    listOf("Debug APK" to false, "Release APK" to true).forEach { (label, isRel) ->
                        val selected = state.releaseMode == isRel
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) pal.bgCard else pal.bgSurface)
                                .clickable { onToggleReleaseMode(isRel) }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = label,
                                color = if (selected) pal.textPrimary else pal.textSecondary,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 13.sp,
                            )
                        }
                    }
                }

                // Release Keystore Details Row (expands cleanly when Release APK is selected)
                androidx.compose.animation.AnimatedVisibility(visible = state.releaseMode) {
                    Column {
                        Spacer(Modifier.height(10.dp))
                        val ks = state.releaseKeystore
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { showKeystoreDialog = true },
                            shape = RoundedCornerShape(12.dp),
                            color = if (ks.isConfigured) pal.statusGreenBg else pal.bgSurface,
                            border = BorderStroke(
                                1.dp,
                                if (ks.isConfigured) pal.statusGreen.copy(alpha = 0.45f) else pal.borderSubtle,
                            ),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(if (ks.isConfigured) pal.statusGreen else pal.primaryButtonBg),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Key,
                                        contentDescription = null,
                                        tint = pal.bgCard,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (ks.isConfigured) "Keystore OK • ${ks.fileName}" else "Release Keystore Details",
                                        color = pal.textPrimary,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                    )
                                    Text(
                                        text = if (ks.isConfigured) {
                                            "Alias: ${ks.keyAlias} • Tap to edit or remove"
                                        } else {
                                            "Tap to select .jks, alias & password for signed APK"
                                        },
                                        color = pal.textSecondary,
                                        fontSize = 11.5.sp,
                                    )
                                }
                                Text(
                                    text = if (ks.isConfigured) "Edit" else "Setup",
                                    color = if (ks.isConfigured) pal.statusGreen else pal.textPrimary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        // Build Steps Progress Card with Animated Motion Graphics Pipeline
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = pal.bgCard,
            border = BorderStroke(1.dp, pal.borderSubtle),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Build Steps", color = pal.textPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text("${(state.buildProgress * 100).toInt()}%", color = pal.textPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }

                Spacer(Modifier.height(12.dp))

                // Motion Graphics Animated Build Pipeline
                BuildPipelineMotionCanvas(
                    isBuilding = state.isBuilding,
                    buildStage = state.buildStage,
                    buildProgress = state.buildProgress,
                    lastBuildResult = state.lastBuildResult,
                    isRelease = state.releaseMode,
                    offlineMode = state.offlineMode,
                    projectName = state.activeProject?.name.orEmpty(),
                    activeTaskName = state.activeBuildTask,
                    completedTaskCount = state.completedTaskCount,
                    totalFileCount = state.activeProject?.kotlinFileCount ?: 0,
                    modifier = Modifier.clickable { showFullScreenVisualizer = true },
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Tap motion card for Full-Screen Live Visualizer ↗",
                    color = pal.textSecondary,
                    fontSize = 10.5.sp,
                    modifier = Modifier
                        .align(Alignment.End)
                        .clickable { showFullScreenVisualizer = true },
                )

                Spacer(Modifier.height(12.dp))

                val stages = listOf(
                    "Extract & Auto-Patch ARM64 AAPT2",
                    "Kotlin & Compose Compile",
                    "AAPT2 Resource Packaging",
                    "D8 Dex Compilation",
                    if (state.releaseMode && state.releaseKeystore.isConfigured) "Package & Sign Release APK" else "Package & Sign APK",
                )
                stages.forEachIndexed { idx, label ->
                    val done = state.lastBuildResult?.success == true || state.buildStage > idx
                    val active = state.isBuilding && state.buildStage == idx
                    Row(
                        modifier = Modifier.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        done -> pal.statusGreen
                                        active -> pal.primaryButtonBg
                                        else -> pal.bgSurface
                                    }
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (done) {
                                Icon(Icons.Rounded.Check, contentDescription = null, tint = pal.bgCard, modifier = Modifier.size(13.dp))
                            } else if (active) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(pal.bgCard),
                                )
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = label,
                            color = if (done || active) pal.textPrimary else pal.textSecondary,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                            fontSize = 13.5.sp,
                        )
                    }
                }

                val res = state.lastBuildResult
                if (res != null) {
                    Spacer(Modifier.height(14.dp))
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = if (res.success) pal.statusGreenBg else pal.errorRedBg,
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = if (res.success) "✓ Build Successful in ${"%.1f".format(res.durationSec)}s" else "✕ Build Failed",
                                color = if (res.success) pal.statusGreen else pal.errorRed,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                            )
                            if (res.success && res.apkFile != null) {
                                val sizeMb = res.apkFile.length() / (1024.0 * 1024.0)
                                Text(
                                    text = "${res.apkFile.name} (${"%.2f".format(sizeMb)} MB)",
                                    color = pal.textPrimary,
                                    fontSize = 12.5.sp,
                                )
                            } else if (res.errorSummary.isNotBlank()) {
                                Text(res.errorSummary, color = pal.errorRed, fontSize = 12.sp)
                            }
                        }
                    }

                    if (!res.success) {
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    val aiPrompt = ErrorDiagnosticsHelper.buildAccurateAiErrorPrompt(
                                        project = state.activeProject,
                                        isRelease = state.releaseMode,
                                        offlineMode = state.offlineMode,
                                        errorSummary = res.errorSummary,
                                        logs = state.buildLogs,
                                    )
                                    ErrorDiagnosticsHelper.copyToClipboard(context, "Accurate AI Error Log", aiPrompt)
                                    onShowMessage("Accurate error log copied! Paste into any AI to fix.")
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = pal.primaryButtonBg,
                                    contentColor = pal.primaryButtonFg,
                                ),
                            ) {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Copy for AI", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            }
                            OutlinedButton(
                                onClick = {
                                    val aiPrompt = ErrorDiagnosticsHelper.buildAccurateAiErrorPrompt(
                                        project = state.activeProject,
                                        isRelease = state.releaseMode,
                                        offlineMode = state.offlineMode,
                                        errorSummary = res.errorSummary,
                                        logs = state.buildLogs,
                                    )
                                    ErrorDiagnosticsHelper.shareAiErrorPrompt(context, aiPrompt)
                                },
                                modifier = Modifier.height(44.dp),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, pal.borderSubtle),
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = null, tint = pal.textPrimary, modifier = Modifier.size(16.dp))
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        OutlinedButton(
                            onClick = {
                                val report = ErrorDiagnosticsHelper.buildToolErrorReport(
                                    toolchain = state.toolchain,
                                    logs = state.buildLogs,
                                    sourceLabel = "Build Engine (${state.activeProject?.name ?: "Project"})",
                                )
                                ErrorDiagnosticsHelper.copyAndOpenTelegramSupport(context, report)
                                onShowMessage("Tool error log copied! Paste & send in @NHBoxChat")
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(40.dp),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, pal.borderSubtle),
                        ) {
                            Icon(Icons.Rounded.Send, contentDescription = null, tint = pal.textPrimary, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Report Tool Error → @NHBoxChat", color = pal.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp)
                        }
                    }

                    if (res.success && res.apkFile != null) {
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { onInstallApk(res.apkFile) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = pal.primaryButtonBg,
                                    contentColor = pal.primaryButtonFg,
                                ),
                            ) {
                                Icon(Icons.Rounded.Android, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Install APK", fontWeight = FontWeight.SemiBold)
                            }
                            OutlinedButton(
                                onClick = { onShareApk(res.apkFile) },
                                modifier = Modifier.height(48.dp),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, pal.borderSubtle),
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = null, tint = pal.textPrimary, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }

        // Console Output Log
        if (state.buildLogs.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Gradle Console", color = pal.textPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = {
                        val aiPrompt = ErrorDiagnosticsHelper.buildAccurateAiErrorPrompt(
                            project = state.activeProject,
                            isRelease = state.releaseMode,
                            offlineMode = state.offlineMode,
                            errorSummary = state.lastBuildResult?.errorSummary.orEmpty(),
                            logs = state.buildLogs,
                        )
                        ErrorDiagnosticsHelper.copyToClipboard(context, "Accurate AI Error Log", aiPrompt)
                        onShowMessage("Accurate AI error log copied!")
                    }) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(14.dp), tint = pal.textPrimary)
                        Spacer(Modifier.width(4.dp))
                        Text("Copy AI", color = pal.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                    TextButton(onClick = {
                        clipboard.setText(AnnotatedString(state.buildLogs.joinToString("\n")))
                        onShowMessage("Full Gradle log copied.")
                    }) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp), tint = pal.textSecondary)
                        Spacer(Modifier.width(4.dp))
                        Text("Copy All", color = pal.textSecondary, fontSize = 12.sp)
                    }
                }
            }
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = pal.bgCard,
                border = BorderStroke(1.dp, pal.borderSubtle),
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    state.buildLogs.takeLast(35).forEach { ln ->
                        Text(
                            text = ln,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                            color = pal.textSecondary,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}
