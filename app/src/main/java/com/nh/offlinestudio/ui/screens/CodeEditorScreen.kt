package com.nh.offlinestudio.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nh.offlinestudio.ui.theme.LocalStudioPalette
import com.nh.offlinestudio.viewmodel.StudioUiState
import java.io.File

@Composable
fun CodeEditorScreen(
    state: StudioUiState,
    onOpenFile: (File) -> Unit,
    onSelectTab: (Int) -> Unit,
    onUpdateText: (String) -> Unit,
    onSave: () -> Unit,
    onBuildApk: () -> Unit,
) {
    val pal = LocalStudioPalette.current
    var showFiles by remember { mutableStateOf(false) }
    val activeTab = state.openTabs.getOrNull(state.activeTabIndex)

    Column(modifier = Modifier.fillMaxSize()) {
        // Top Header Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { showFiles = !showFiles }) {
                Icon(Icons.Rounded.FolderOpen, contentDescription = "Files", tint = pal.textPrimary)
            }
            Text(
                text = activeTab?.title ?: (state.activeProject?.name ?: "Code Editor"),
                color = pal.textPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                modifier = Modifier.weight(1f),
                maxLines = 1,
            )
            IconButton(onClick = onSave) {
                Icon(Icons.Rounded.Save, contentDescription = "Save", tint = pal.textPrimary)
            }
            Spacer(Modifier.width(4.dp))
            Button(
                onClick = onBuildApk,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = pal.primaryButtonBg,
                    contentColor = pal.primaryButtonFg,
                ),
            ) {
                Text("Build APK", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            }
        }

        // Open Tabs Strip
        if (state.openTabs.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                state.openTabs.forEachIndexed { idx, tab ->
                    val selected = idx == state.activeTabIndex
                    Surface(
                        modifier = Modifier.clickable { onSelectTab(idx) },
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) pal.primaryButtonBg else pal.bgSurface,
                    ) {
                        Text(
                            text = if (tab.isModified) "${tab.title} •" else tab.title,
                            color = if (selected) pal.primaryButtonFg else pal.textSecondary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        }

        // Collapsible Project File List
        if (showFiles) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 210.dp)
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                shape = RoundedCornerShape(14.dp),
                color = pal.bgCard,
                border = BorderStroke(1.dp, pal.borderSubtle),
            ) {
                if (state.projectFiles.isEmpty()) {
                    Box(modifier = Modifier.padding(16.dp)) {
                        Text("No files loaded. Import a ZIP or create a project first.", color = pal.textSecondary, fontSize = 13.sp)
                    }
                } else {
                    LazyColumn(modifier = Modifier.padding(8.dp)) {
                        items(state.projectFiles) { f ->
                            val rel = state.activeProject?.dirPath?.let { f.absolutePath.removePrefix(it).removePrefix("/") } ?: f.name
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        onOpenFile(f)
                                        showFiles = false
                                    }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Rounded.Description, contentDescription = null, tint = pal.textSecondary, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(rel, color = pal.textPrimary, fontSize = 12.5.sp, fontFamily = FontFamily.Monospace)
                            }
                        }
                    }
                }
            }
        }

        // Main Code Editor Area
        Surface(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp),
            shape = RoundedCornerShape(16.dp),
            color = pal.bgCard,
            border = BorderStroke(1.dp, pal.borderSubtle),
        ) {
            if (activeTab == null) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Select a project ZIP or tap the folder icon to open a file.", color = pal.textSecondary, fontSize = 14.sp)
                }
            } else {
                BasicTextField(
                    value = activeTab.content,
                    onValueChange = onUpdateText,
                    textStyle = TextStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp,
                        lineHeight = 20.sp,
                        color = pal.textPrimary,
                    ),
                    cursorBrush = SolidColor(pal.textPrimary),
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp),
                )
            }
        }

        // Quick Kotlin Symbol Strip
        val symbols = listOf("val ", "fun ", "{ ", "}", "(", ")", "Modifier", " -> ", " = ", "\"\"")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            symbols.forEach { sym ->
                Surface(
                    modifier = Modifier.clickable {
                        if (activeTab != null) onUpdateText(activeTab.content + sym)
                    },
                    shape = RoundedCornerShape(8.dp),
                    color = pal.bgSurface,
                    border = BorderStroke(1.dp, pal.borderSubtle),
                ) {
                    Text(
                        text = sym.trim(),
                        color = pal.textPrimary,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
}
