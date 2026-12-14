package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowBackIosNew
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.SecretFinding
import com.example.data.db.ProjectEntity
import com.example.data.db.ProjectFileEntity
import com.example.ui.components.MonoBadge
import com.example.ui.components.OledCard
import com.example.ui.components.WorkspaceTopBar
import com.example.ui.theme.AccentEmerald
import com.example.ui.theme.AccentIndigo
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.OledBlack
import com.example.ui.theme.OledBorder
import com.example.ui.theme.OledSurface
import com.example.ui.theme.OledSurfaceElevated
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun ProjectsScreen(
    projects: List<ProjectEntity>,
    selectedProject: ProjectEntity?,
    projectFiles: List<ProjectFileEntity>,
    scanFindings: List<SecretFinding>,
    onHomeClick: () -> Unit,
    onSelectProject: (ProjectEntity?) -> Unit,
    onCreateProject: (String, String, String) -> Unit,
    onAddFile: (Long, String) -> Unit,
    onSaveFile: (ProjectFileEntity, String) -> Unit,
    onScanSecrets: (ProjectEntity) -> Unit,
    onCreateSnapshot: (ProjectEntity) -> Unit
) {
    BackHandler {
        if (selectedProject != null) onSelectProject(null) else onHomeClick()
    }

    var showCreateDialog by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(OledBlack)
    ) {
        if (selectedProject == null) {
            Column(modifier = Modifier.fillMaxSize()) {
                WorkspaceTopBar(
                    title = "Projects",
                    subtitle = "${projects.size} local repositories • Secret-leak scanner armed",
                    accent = AccentIndigo,
                    onHomeClick = onHomeClick
                )

                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.navigationBars),
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(projects, key = { it.id }) { proj ->
                        OledCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectProject(proj) }
                                .testTag("project_card_${proj.id}"),
                            borderColor = AccentIndigo.copy(alpha = 0.35f)
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = proj.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = TextPrimary
                                    )
                                    MonoBadge(proj.branch, AccentIndigo)
                                }
                                Text(
                                    text = proj.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    MonoBadge(proj.language, AccentEmerald)
                                    Text(
                                        text = proj.lastCommitMsg,
                                        fontFamily = JetBrainsMono,
                                        fontSize = 10.sp,
                                        color = TextSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            FloatingActionButton(
                onClick = { showCreateDialog = true },
                containerColor = AccentIndigo,
                contentColor = TextPrimary,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(16.dp)
                    .testTag("add_project_fab")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Create project")
            }
        } else {
            IsolatedProjectEditor(
                project = selectedProject,
                files = projectFiles,
                scanFindings = scanFindings,
                onBackToRepos = { onSelectProject(null) },
                onHomeClick = onHomeClick,
                onAddFile = { path -> onAddFile(selectedProject.id, path) },
                onSaveFile = onSaveFile,
                onScanSecrets = { onScanSecrets(selectedProject) },
                onSnapshot = { onCreateSnapshot(selectedProject) }
            )
        }
    }

    if (showCreateDialog) {
        var name by remember { mutableStateOf("") }
        var lang by remember { mutableStateOf("Kotlin / Compose") }
        var desc by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            containerColor = OledSurfaceElevated,
            title = { Text("New Local Project", color = TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Repo name") }, singleLine = true)
                    OutlinedTextField(value = lang, onValueChange = { lang = it }, label = { Text("Language stack") }, singleLine = true)
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description") })
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (name.isNotBlank()) {
                            onCreateProject(name, lang, desc)
                            showCreateDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentIndigo)
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun IsolatedProjectEditor(
    project: ProjectEntity,
    files: List<ProjectFileEntity>,
    scanFindings: List<SecretFinding>,
    onBackToRepos: () -> Unit,
    onHomeClick: () -> Unit,
    onAddFile: (String) -> Unit,
    onSaveFile: (ProjectFileEntity, String) -> Unit,
    onScanSecrets: () -> Unit,
    onSnapshot: () -> Unit
) {
    var activeFile by remember(files) { mutableStateOf(files.firstOrNull()) }
    var editorText by remember(activeFile?.id) { mutableStateOf(activeFile?.content.orEmpty()) }
    var showAddFile by remember { mutableStateOf(false) }

    LaunchedEffect(activeFile?.id) {
        editorText = activeFile?.content.orEmpty()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(OledBlack)
            .windowInsetsPadding(WindowInsets.navigationBars)
    ) {
        WorkspaceTopBar(
            title = project.name,
            subtitle = "Isolated • ${project.branch} • ${files.size} file(s)",
            accent = AccentIndigo,
            onHomeClick = onHomeClick,
            trailing = {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(OledSurfaceElevated)
                        .border(1.dp, OledBorder, RoundedCornerShape(10.dp))
                        .clickable(onClick = onBackToRepos)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.ArrowBackIosNew, contentDescription = "All repos", tint = TextPrimary, modifier = Modifier.size(12.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Repos", fontFamily = JetBrainsMono, fontSize = 10.sp, color = TextPrimary)
                }
            }
        )

        // File tabs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            files.forEach { file ->
                val selected = file.id == activeFile?.id
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selected) AccentIndigo.copy(alpha = 0.2f) else OledSurface)
                        .border(1.dp, if (selected) AccentIndigo else OledBorder, RoundedCornerShape(8.dp))
                        .clickable { activeFile = file }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(Icons.Rounded.Code, contentDescription = null, tint = if (selected) AccentIndigo else TextSecondary, modifier = Modifier.size(13.dp))
                    Text(file.path, fontFamily = JetBrainsMono, fontSize = 11.sp, color = if (selected) TextPrimary else TextSecondary)
                }
            }
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(OledSurfaceElevated)
                    .border(1.dp, AccentIndigo.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                    .clickable { showAddFile = true }
                    .padding(horizontal = 10.dp, vertical = 6.dp)
                    .testTag("project_add_file_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Add file", tint = AccentIndigo, modifier = Modifier.size(13.dp))
                Text("File", fontFamily = JetBrainsMono, fontSize = 11.sp, color = AccentIndigo)
            }
        }

        // AST Symbol jump bar
        if (!activeFile?.astSymbols.isNullOrBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF07070D))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MonoBadge("AST", AccentIndigo)
                Text(
                    text = activeFile?.astSymbols.orEmpty(),
                    fontFamily = JetBrainsMono,
                    fontSize = 10.sp,
                    color = TextSecondary
                )
            }
        }

        // JetBrains Mono Editor
        OutlinedTextField(
            value = editorText,
            onValueChange = { editorText = it },
            textStyle = TextStyle(
                fontFamily = JetBrainsMono,
                fontSize = 12.sp,
                lineHeight = 18.sp,
                color = TextPrimary
            ),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = AccentIndigo,
                unfocusedBorderColor = OledBorder,
                focusedContainerColor = Color(0xFF050508),
                unfocusedContainerColor = Color(0xFF050508)
            ),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .testTag("project_code_editor")
        )

        if (scanFindings.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(StatusDanger.copy(alpha = 0.12f))
                    .border(1.dp, StatusDanger.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text("SECRET-LEAK GUARD FINDINGS", fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold, fontSize = 10.sp, color = StatusDanger)
                scanFindings.forEach { finding ->
                    Text(
                        text = "${finding.filePath}:${finding.line} [${finding.rule}] ${finding.snippet}",
                        fontFamily = JetBrainsMono,
                        fontSize = 10.sp,
                        color = TextPrimary
                    )
                }
            }
        }

        // Action Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { activeFile?.let { onSaveFile(it, editorText) } },
                colors = ButtonDefaults.buttonColors(containerColor = AccentIndigo),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f).height(46.dp).testTag("project_save_button")
            ) {
                Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(5.dp))
                Text("Save", fontSize = 12.sp)
            }
            OutlinedButton(
                onClick = onScanSecrets,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f).height(46.dp).testTag("project_scan_button")
            ) {
                Icon(Icons.Rounded.Security, contentDescription = null, tint = AccentEmerald, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(5.dp))
                Text("Scan", fontSize = 12.sp, color = AccentEmerald)
            }
            OutlinedButton(
                onClick = onSnapshot,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f).height(46.dp).testTag("project_snapshot_button")
            ) {
                Icon(Icons.Rounded.Shield, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(5.dp))
                Text("Snap", fontSize = 12.sp, color = TextPrimary)
            }
        }
    }

    if (showAddFile) {
        var filePath by remember { mutableStateOf("src/helper.kt") }
        AlertDialog(
            onDismissRequest = { showAddFile = false },
            containerColor = OledSurfaceElevated,
            title = { Text("New File in ${project.name}", color = TextPrimary) },
            text = {
                OutlinedTextField(
                    value = filePath,
                    onValueChange = { filePath = it },
                    label = { Text("Relative file path") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (filePath.isNotBlank()) {
                            onAddFile(filePath)
                            showAddFile = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentIndigo)
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showAddFile = false }) { Text("Cancel") }
            }
        )
    }
}
