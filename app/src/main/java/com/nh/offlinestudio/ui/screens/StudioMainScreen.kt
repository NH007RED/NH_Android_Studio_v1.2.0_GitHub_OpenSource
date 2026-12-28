package com.nh.offlinestudio.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nh.offlinestudio.ui.theme.LocalStudioPalette
import com.nh.offlinestudio.viewmodel.StudioViewModel

@Composable
fun StudioMainScreen(viewModel: StudioViewModel) {
    val state by viewModel.uiState.collectAsState()
    val pal = LocalStudioPalette.current
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.snackbarMessage) {
        val msg = state.snackbarMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearMessage()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
    Scaffold(
        containerColor = pal.bgPrimary,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            NavigationBar(
                containerColor = pal.bgCard,
                tonalElevation = 0.dp,
            ) {
                val items = listOf(
                    Triple("Setup", Icons.Rounded.VerifiedUser, 0),
                    Triple("Build", Icons.Rounded.Build, 1),
                    Triple("Editor", Icons.Rounded.Code, 2),
                    Triple("Projects", Icons.Rounded.Folder, 3),
                )
                items.forEach { (label, icon, idx) ->
                    val selected = state.selectedTab == idx
                    NavigationBarItem(
                        selected = selected,
                        onClick = { viewModel.selectTab(idx) },
                        icon = { Icon(icon, contentDescription = label) },
                        label = { Text(label) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = pal.primaryButtonFg,
                            selectedTextColor = pal.textPrimary,
                            indicatorColor = pal.primaryButtonBg,
                            unselectedIconColor = pal.textSecondary,
                            unselectedTextColor = pal.textSecondary,
                        ),
                    )
                }
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(pal.bgPrimary)
                .padding(innerPadding)
        ) {
            when (state.selectedTab) {
                0 -> OfflineSetupScreen(
                    state = state,
                    onRefresh = { viewModel.refreshAll() },
                    onInstallToolchain = { viewModel.installToolchain() },
                    onInstallNdkPack = { viewModel.installNdkPack() },
                    onShowMessage = { viewModel.showMessage(it) },
                    onLaunchStudio = { viewModel.selectTab(1) },
                )
                1 -> OfflineBuildScreen(
                    state = state,
                    onPickZip = { uri, autoBuild -> viewModel.importZipAndSelect(uri, autoBuild) },
                    onStartBuild = { viewModel.startOfflineBuild() },
                    onCancelBuild = { viewModel.cancelOfflineBuild() },
                    onToggleOfflineMode = { viewModel.setOfflineMode(it) },
                    onToggleAutoAlign = { viewModel.setAutoAlignOfflineVersions(it) },
                    onToggleReleaseMode = { viewModel.setReleaseMode(it) },
                    onPickReleaseKeystore = { viewModel.importReleaseKeystore(it) },
                    onSaveReleaseKeystore = { alias, storePass, keyPass ->
                        viewModel.saveReleaseKeystore(alias, storePass, keyPass)
                    },
                    onClearReleaseKeystore = { viewModel.clearReleaseKeystore() },
                    onShowMessage = { viewModel.showMessage(it) },
                    onInstallApk = { viewModel.buildEngine.installApk(it) },
                    onShareApk = { viewModel.buildEngine.shareApk(it) },
                )
                2 -> CodeEditorScreen(
                    state = state,
                    onOpenFile = { viewModel.openFileInEditor(it) },
                    onSelectTab = { viewModel.selectEditorTab(it) },
                    onUpdateText = { viewModel.updateActiveEditorText(it) },
                    onSave = { viewModel.saveAllOpenTabs() },
                    onBuildApk = { viewModel.startOfflineBuild() },
                )
                3 -> ProjectsToolsScreen(
                    state = state,
                    onSelectProject = { p, tab -> viewModel.selectProject(p, tab) },
                    onCreateProject = { n, pkg -> viewModel.createNewProject(n, pkg) },
                    onRefreshLogcat = { viewModel.refreshLogcat() },
                    onRunTerminal = { viewModel.runTerminalCommand(it) },
                    onToggleTheme = { viewModel.toggleDarkTheme() },
                )
            }
        }
    }
    AnimatedVisibility(
        visible = state.showStartupAnimation,
        exit = fadeOut(),
    ) {
        StartupMotionScreen(
            toolchain = state.toolchain,
            isStatusLoaded = state.isToolchainLoaded,
            onFinished = { viewModel.dismissStartupAnimation() },
        )
    }
    }
}
