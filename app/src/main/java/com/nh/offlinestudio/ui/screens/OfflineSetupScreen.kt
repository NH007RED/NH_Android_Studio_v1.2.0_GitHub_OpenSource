package com.nh.offlinestudio.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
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
import com.nh.offlinestudio.runtime.ErrorDiagnosticsHelper
import com.nh.offlinestudio.ui.components.NhStudioLogo
import com.nh.offlinestudio.ui.theme.LocalStudioPalette
import com.nh.offlinestudio.viewmodel.StudioUiState

@Composable
fun OfflineSetupScreen(
    state: StudioUiState,
    onRefresh: () -> Unit,
    onInstallToolchain: () -> Unit,
    onInstallNdkPack: () -> Unit,
    onShowMessage: (String) -> Unit,
    onLaunchStudio: () -> Unit,
) {
    val pal = LocalStudioPalette.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val tc = state.toolchain

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(14.dp))
        NhStudioLogo(isDark = pal.isDark, size = 96.dp)
        Spacer(Modifier.height(10.dp))

        Text(
            text = "Offline Setup",
            style = MaterialTheme.typography.headlineSmall,
            color = pal.textPrimary,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "${tc.completedSteps} of 5 steps ready • Native ARM64 Offline Builder",
            style = MaterialTheme.typography.bodyMedium,
            color = pal.textSecondary,
        )
        Spacer(Modifier.height(16.dp))

        SetupStepCard(
            stepNum = 1,
            title = "Storage Access",
            subtitle = if (tc.storageReady) "${tc.workspaceDir} access granted" else "Grant All Files access for ZIP projects",
            done = tc.storageReady,
            actionLabel = if (!tc.storageReady) "Grant" else null,
            onAction = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val i = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                        data = Uri.parse("package:${context.packageName}")
                    }
                    runCatching { context.startActivity(i) }
                }
            },
        )
        Spacer(Modifier.height(10.dp))

        SetupStepCard(
            stepNum = 2,
            title = "Linux Runtime (ARM64)",
            subtitle = if (tc.linuxReady) "Native Bionic shell & tools ready" else "Installs native Android ARM64 Linux tools",
            done = tc.linuxReady,
        )
        Spacer(Modifier.height(10.dp))

        SetupStepCard(
            stepNum = 3,
            title = "OpenJDK 17 + SDK 35 + AAPT2",
            subtitle = if (tc.jdkAndSdkReady) "ARM64 OpenJDK 17 & native AAPT2 verified" else "Downloads OpenJDK 17, android-35.jar & ARM64 AAPT2",
            done = tc.jdkAndSdkReady,
        )
        Spacer(Modifier.height(10.dp))

        SetupStepCard(
            stepNum = 4,
            title = "Gradle 8.7 Offline Engine",
            subtitle = if (tc.gradleReady) "Gradle 8.7 & ARM64 AAPT2 override ready" else "Installs Gradle 8.7 for local ZIP-to-APK builds",
            done = tc.gradleReady,
        )
        Spacer(Modifier.height(10.dp))

        SetupStepCard(
            stepNum = 5,
            title = "Offline Maven & Compose Pack",
            subtitle = if (tc.offlinePackReady) {
                "Pre-cached (${tc.offlineCacheMb} MB) • 100% offline APK builds ready"
            } else {
                "One-time resumable pack (~1 GB): AGP, Kotlin & Compose stack"
            },
            done = tc.offlinePackReady,
        )

        Spacer(Modifier.height(12.dp))

        // Optional Step 6: C/C++ Native NDK & CMake Pack
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = pal.bgCard,
            border = BorderStroke(
                1.dp,
                if (tc.ndkReady) pal.statusGreen.copy(alpha = 0.45f) else pal.borderSubtle,
            ),
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(if (tc.ndkReady) pal.statusGreen else pal.bgSurface),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (tc.ndkReady) Icons.Rounded.Check else Icons.Rounded.Memory,
                            contentDescription = null,
                            tint = if (tc.ndkReady) pal.bgCard else pal.textPrimary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Optional: C/C++ NDK & CMake",
                            color = pal.textPrimary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.5.sp,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = if (tc.ndkReady) {
                                "NDK ${tc.ndkVersion} • CMake ${tc.cmakeVersion} ready"
                            } else {
                                "For JNI / C++ / CMake native .so projects (~275 MB)"
                            },
                            color = pal.textSecondary,
                            fontSize = 12.sp,
                        )
                    }
                    if (!tc.ndkReady) {
                        Spacer(Modifier.width(8.dp))
                        FilledTonalButton(
                            onClick = onInstallNdkPack,
                            enabled = tc.linuxReady && !state.isInstallingNdk && !state.isInstallingToolchain,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = pal.primaryButtonBg,
                                contentColor = pal.primaryButtonFg,
                            ),
                        ) {
                            Text(
                                text = if (state.isInstallingNdk) "..." else "Install",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
                if (state.isInstallingNdk) {
                    Spacer(Modifier.height(10.dp))
                    LinearProgressIndicator(
                        progress = { state.ndkInstallProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = pal.primaryButtonBg,
                        trackColor = pal.bgSurface,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Installing ARM64 NDK & CMake... ${(state.ndkInstallProgress * 100).toInt()}%",
                        color = pal.textSecondary,
                        fontSize = 11.5.sp,
                    )
                }
            }
        }

        if (state.isInstallingToolchain) {
            Spacer(Modifier.height(16.dp))
            LinearProgressIndicator(
                progress = { state.installProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp)),
                color = pal.primaryButtonBg,
                trackColor = pal.bgSurface,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Installing Offline Studio Pack... ${(state.installProgress * 100).toInt()}%",
                color = pal.textSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
            )
        }

        if (state.installLogs.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Setup Console", color = pal.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = {
                        clipboard.setText(AnnotatedString(state.installLogs.joinToString("\n")))
                        onShowMessage("Setup log copied.")
                    }) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp), tint = pal.textSecondary)
                        Spacer(Modifier.width(4.dp))
                        Text("Copy", color = pal.textSecondary, fontSize = 12.sp)
                    }
                    TextButton(onClick = {
                        val report = ErrorDiagnosticsHelper.buildToolErrorReport(
                            toolchain = tc,
                            logs = state.installLogs,
                            sourceLabel = "Setup / Toolchain Installer",
                        )
                        ErrorDiagnosticsHelper.copyAndOpenTelegramSupport(context, report)
                        onShowMessage("Tool error log copied! Paste & send in @NHBoxChat")
                    }) {
                        Icon(Icons.Rounded.Send, contentDescription = null, modifier = Modifier.size(14.dp), tint = pal.textPrimary)
                        Spacer(Modifier.width(4.dp))
                        Text("Send @NHBoxChat", color = pal.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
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
                    state.installLogs.takeLast(25).forEach { ln ->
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

        Spacer(Modifier.height(18.dp))

        if (!tc.allReady) {
            Button(
                onClick = onInstallToolchain,
                enabled = !state.isInstallingToolchain && !state.isInstallingNdk,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = pal.primaryButtonBg,
                    contentColor = pal.primaryButtonFg,
                ),
            ) {
                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (state.isInstallingToolchain) "Installing Full Offline Pack..." else "Install Full Offline Pack (1-Tap)",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp,
                )
            }
            Spacer(Modifier.height(10.dp))
        }

        Button(
            onClick = onLaunchStudio,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (tc.allReady) pal.primaryButtonBg else pal.bgSurface,
                contentColor = if (tc.allReady) pal.primaryButtonFg else pal.textPrimary,
            ),
        ) {
            Text(
                text = "Launch NH Android Studio →",
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp,
            )
        }

        Spacer(Modifier.height(10.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TextButton(onClick = onRefresh) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp), tint = pal.textSecondary)
                Spacer(Modifier.width(6.dp))
                Text("Refresh Status", color = pal.textSecondary, fontWeight = FontWeight.Medium)
            }
            TextButton(onClick = {
                val report = ErrorDiagnosticsHelper.buildToolErrorReport(
                    toolchain = tc,
                    logs = state.installLogs,
                    sourceLabel = "Setup Status Check",
                )
                ErrorDiagnosticsHelper.copyAndOpenTelegramSupport(context, report)
                onShowMessage("Tool report copied! Paste & send in @NHBoxChat")
            }) {
                Icon(Icons.Rounded.Send, contentDescription = null, modifier = Modifier.size(15.dp), tint = pal.textPrimary)
                Spacer(Modifier.width(5.dp))
                Text("Report Bug (@NHBoxChat)", color = pal.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp)
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun SetupStepCard(
    stepNum: Int,
    title: String,
    subtitle: String,
    done: Boolean,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val pal = LocalStudioPalette.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = pal.bgCard,
        border = BorderStroke(1.dp, if (done) pal.statusGreen.copy(alpha = 0.45f) else pal.borderSubtle),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(if (done) pal.statusGreen else pal.bgSurface),
                contentAlignment = Alignment.Center,
            ) {
                if (done) {
                    Icon(Icons.Rounded.Check, contentDescription = null, tint = pal.bgCard, modifier = Modifier.size(17.dp))
                } else {
                    Text("$stepNum", color = pal.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, color = pal.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                Spacer(Modifier.height(2.dp))
                Text(subtitle, color = pal.textSecondary, fontSize = 12.5.sp)
            }
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.width(8.dp))
                FilledTonalButton(
                    onClick = onAction,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = pal.primaryButtonBg,
                        contentColor = pal.primaryButtonFg,
                    ),
                ) {
                    Text(actionLabel, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
