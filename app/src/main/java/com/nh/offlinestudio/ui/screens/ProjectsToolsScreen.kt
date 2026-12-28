package com.nh.offlinestudio.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nh.offlinestudio.runtime.LocalProjectInfo
import com.nh.offlinestudio.ui.theme.LocalStudioPalette
import com.nh.offlinestudio.viewmodel.StudioUiState

@Composable
fun ProjectsToolsScreen(
    state: StudioUiState,
    onSelectProject: (LocalProjectInfo, Int) -> Unit,
    onCreateProject: (String, String) -> Unit,
    onRefreshLogcat: () -> Unit,
    onRunTerminal: (String) -> Unit,
    onToggleTheme: () -> Unit,
) {
    val pal = LocalStudioPalette.current
    var subTab by remember { mutableIntStateOf(0) } // 0=Projects, 1=Logcat, 2=Terminal
    var showNewDialog by remember { mutableStateOf(false) }
    var termInput by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 18.dp, vertical = 14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "NH Offline Studio",
                style = MaterialTheme.typography.headlineSmall,
                color = pal.textPrimary,
                fontWeight = FontWeight.Bold,
            )
            IconButton(onClick = onToggleTheme) {
                Icon(
                    imageVector = if (state.isDarkTheme) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                    contentDescription = "Toggle Theme",
                    tint = pal.textPrimary,
                )
            }
        }
        Spacer(Modifier.height(10.dp))

        // Segmented Pill: Projects | Logcat | Terminal
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(pal.bgSurface)
                .padding(3.dp),
        ) {
            listOf("Projects", "Logcat", "Terminal").forEachIndexed { idx, label ->
                val sel = subTab == idx
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (sel) pal.primaryButtonBg else pal.bgSurface)
                        .clickable {
                            subTab = idx
                            if (idx == 1) onRefreshLogcat()
                        }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        color = if (sel) pal.primaryButtonFg else pal.textSecondary,
                        fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                        fontSize = 13.sp,
                    )
                }
            }
        }
        Spacer(Modifier.height(14.dp))

        when (subTab) {
            0 -> {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (state.projects.isEmpty()) {
                        item {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                color = pal.bgCard,
                                border = BorderStroke(1.dp, pal.borderSubtle),
                            ) {
                                Column(modifier = Modifier.padding(20.dp)) {
                                    Text("No local projects yet", color = pal.textPrimary, fontWeight = FontWeight.Bold)
                                    Spacer(Modifier.height(4.dp))
                                    Text("Tap + New Project below or import any Android Studio .zip in the Build tab.", color = pal.textSecondary, fontSize = 13.sp)
                                }
                            }
                        }
                    } else {
                        items(state.projects) { proj ->
                            val isActive = state.activeProject?.dirPath == proj.dirPath
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectProject(proj, 2) },
                                shape = RoundedCornerShape(16.dp),
                                color = pal.bgCard,
                                border = BorderStroke(1.dp, if (isActive) pal.primaryButtonBg else pal.borderSubtle),
                            ) {
                                Row(
                                    modifier = Modifier.padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(proj.name, color = pal.textPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                        Spacer(Modifier.height(2.dp))
                                        Text("${proj.packageName} • ${proj.kotlinFileCount} files", color = pal.textSecondary, fontSize = 12.5.sp)
                                    }
                                    FilledTonalButton(
                                        onClick = { onSelectProject(proj, 1) },
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        colors = ButtonDefaults.filledTonalButtonColors(
                                            containerColor = pal.primaryButtonBg,
                                            contentColor = pal.primaryButtonFg,
                                        ),
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Build", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = { showNewDialog = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = pal.primaryButtonBg,
                        contentColor = pal.primaryButtonFg,
                    ),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("New Offline Project", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                }
            }

            1 -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Device Logcat (Last 120 lines)", color = pal.textSecondary, fontSize = 12.5.sp)
                    IconButton(onClick = onRefreshLogcat) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh", tint = pal.textPrimary)
                    }
                }
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = pal.bgCard,
                    border = BorderStroke(1.dp, pal.borderSubtle),
                ) {
                    LazyColumn(modifier = Modifier.padding(12.dp)) {
                        items(state.logcatLines) { ln ->
                            Text(ln, fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = pal.textSecondary)
                        }
                    }
                }
            }

            2 -> {
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = pal.bgCard,
                    border = BorderStroke(1.dp, pal.borderSubtle),
                ) {
                    LazyColumn(modifier = Modifier.padding(12.dp)) {
                        items(state.terminalLines) { ln ->
                            Text(
                                text = ln,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                color = if (ln.startsWith("$ ")) pal.textPrimary else pal.textSecondary,
                                fontWeight = if (ln.startsWith("$ ")) FontWeight.Bold else FontWeight.Normal,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = termInput,
                        onValueChange = { termInput = it },
                        placeholder = { Text("java -version, gradle -v, ls...", fontSize = 13.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            if (termInput.isNotBlank()) {
                                onRunTerminal(termInput)
                                termInput = ""
                            }
                        },
                        enabled = !state.isRunningTerminal,
                        modifier = Modifier.height(52.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = pal.primaryButtonBg,
                            contentColor = pal.primaryButtonFg,
                        ),
                    ) {
                        Icon(Icons.Rounded.Send, contentDescription = "Run", modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }

    if (showNewDialog) {
        var name by remember { mutableStateOf("MyOfflineApp") }
        var pkg by remember { mutableStateOf("com.nh.myofflineapp") }
        AlertDialog(
            onDismissRequest = { showNewDialog = false },
            containerColor = pal.bgCard,
            title = { Text("New Offline Compose App", color = pal.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("App Name") }, singleLine = true)
                    OutlinedTextField(value = pkg, onValueChange = { pkg = it }, label = { Text("Package Name") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onCreateProject(name, pkg)
                        showNewDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = pal.primaryButtonBg,
                        contentColor = pal.primaryButtonFg,
                    ),
                ) {
                    Text("Create")
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewDialog = false }) {
                    Text("Cancel", color = pal.textSecondary)
                }
            },
        )
    }
}
