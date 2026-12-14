package com.example.ui.screens

import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.example.core.NativeLibStatus
import com.example.data.db.TerminalLogEntity
import com.example.ui.KaliArchiveStatus
import com.example.ui.components.MonoBadge
import com.example.ui.components.OledCard
import com.example.ui.components.WorkspaceTopBar
import com.example.ui.theme.AccentAmber
import com.example.ui.theme.AccentCyan
import com.example.ui.theme.AccentEmerald
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.OledBlack
import com.example.ui.theme.OledBorder
import com.example.ui.theme.OledSurface
import com.example.ui.theme.OledSurfaceElevated
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.Locale

@Composable
fun SandboxTerminalScreen(
    logs: List<TerminalLogEntity>,
    quarantineMode: Boolean,
    kaliArchive: KaliArchiveStatus?,
    nativeLibChecks: List<NativeLibStatus>,
    nativeLibDirPath: String,
    onHomeClick: () -> Unit,
    onSetQuarantineMode: (Boolean) -> Unit,
    onExecuteCommand: (String) -> Unit,
    onInspectArchive: (Uri) -> Unit,
    onRefreshNativeChecks: () -> Unit
) {
    BackHandler(onBack = onHomeClick)

    // 0 = Workspace, 1 = Quarantine, 2 = Kali Rootfs
    var selectedTab by remember { mutableIntStateOf(if (quarantineMode) 1 else 0) }
    var cmd by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    val accent = when (selectedTab) {
        1 -> AccentAmber
        2 -> AccentCyan
        else -> AccentEmerald
    }

    LaunchedEffect(selectedTab) {
        if (selectedTab == 0) onSetQuarantineMode(false)
        if (selectedTab == 1) onSetQuarantineMode(true)
    }

    LaunchedEffect(logs.size, selectedTab) {
        if (selectedTab != 2 && logs.isNotEmpty()) {
            listState.animateScrollToItem(logs.lastIndex)
        }
    }

    val archivePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onInspectArchive(uri)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(OledBlack)
    ) {
        WorkspaceTopBar(
            title = when (selectedTab) {
                1 -> "Quarantine Console"
                2 -> "Kali Rootfs Status"
                else -> "Kali / Shell"
            },
            subtitle = when (selectedTab) {
                1 -> "Isolated tmp workspace • No secrets • Air-gapped"
                2 -> "Not bundled in APK • Offline archive verifier"
                else -> "App-private POSIX built-ins • Path-locked"
            },
            accent = accent,
            onHomeClick = onHomeClick
        )

        // 3-Tab Switcher
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(OledSurface)
                .border(1.dp, OledBorder)
                .padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                Triple(0, "Workspace", AccentEmerald),
                Triple(1, "Quarantine", AccentAmber),
                Triple(2, "Kali Rootfs", AccentCyan)
            ).forEach { (idx, label, tabColor) ->
                val active = selectedTab == idx
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (active) tabColor.copy(alpha = 0.18f) else OledBlack)
                        .border(1.dp, if (active) tabColor else OledBorder, RoundedCornerShape(10.dp))
                        .clickable { selectedTab = idx }
                        .padding(vertical = 8.dp)
                        .testTag("terminal_tab_$idx"),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = when (idx) {
                            1 -> Icons.Rounded.Lock
                            2 -> Icons.Rounded.FolderZip
                            else -> Icons.Rounded.Terminal
                        },
                        contentDescription = null,
                        tint = if (active) tabColor else TextSecondary,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = label,
                        fontFamily = JetBrainsMono,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                        fontSize = 10.sp,
                        color = if (active) tabColor else TextSecondary
                    )
                }
            }
        }

        if (selectedTab == 2) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OledCard(borderColor = AccentAmber.copy(alpha = 0.5f)) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = "Kali download notice",
                            tint = AccentAmber,
                            modifier = Modifier.size(20.dp)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text(
                                text = "Kali Linux Is NOT Auto-Downloaded",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary
                            )
                            Text(
                                text = "The Bootstrap Wizard does not download Kali Linux or execute external rootfs binaries. To stay self-contained and Play-policy compliant, this APK ships with the app-private built-in console instead of bundling proot or downloading external executables.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                }

                OledCard(borderColor = AccentCyan.copy(alpha = 0.4f)) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Native Library Probe (jniLibs)", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(OledSurfaceElevated)
                                    .border(1.dp, OledBorder, RoundedCornerShape(8.dp))
                                    .clickable(onClick = onRefreshNativeChecks)
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = "Refresh native library check", tint = AccentCyan, modifier = Modifier.size(12.dp))
                                Text("Recheck", fontFamily = JetBrainsMono, fontSize = 9.sp, color = AccentCyan)
                            }
                        }
                        Text(
                            text = "Android SELinux (API 29+) blocks executing .so files downloaded at runtime. These binaries must be compiled into jniLibs/arm64-v8a/ before signing the APK.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        StatusRow("Target ABI", Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a")
                        nativeLibChecks.forEach { lib ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(lib.fileName, fontFamily = JetBrainsMono, fontSize = 11.sp, color = TextPrimary)
                                    Text(lib.role, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                }
                                MonoBadge(
                                    if (lib.bundled) "BUNDLED" else "MISSING",
                                    if (lib.bundled) AccentEmerald else AccentAmber
                                )
                            }
                        }
                        Text(
                            text = "Dir: $nativeLibDirPath",
                            fontFamily = JetBrainsMono,
                            fontSize = 9.sp,
                            color = TextSecondary
                        )
                    }
                }

                OledCard(borderColor = OledBorder) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Inspect Offline Rootfs Archive", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                        Text(
                            text = "Select a local .tar.xz or .tar.gz archive via Android Storage Access Framework to verify its file size and SHA-256 checksum. Files are read-only verified and never executed.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        Button(
                            onClick = { archivePicker.launch(arrayOf("application/x-xz", "application/gzip", "application/x-tar", "application/octet-stream", "*/*")) },
                            colors = ButtonDefaults.buttonColors(containerColor = AccentCyan, contentColor = OledBlack),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                                .testTag("kali_inspect_archive_button")
                        ) {
                            Icon(Icons.Rounded.VerifiedUser, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Verify Offline Archive (SHA-256)", fontSize = 12.sp)
                        }

                        if (kaliArchive != null) {
                            val mb = kaliArchive.sizeBytes / (1024f * 1024f)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(OledSurfaceElevated)
                                    .border(1.dp, AccentEmerald.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text("VERIFIED (READ-ONLY)", fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold, fontSize = 10.sp, color = AccentEmerald)
                                Text("File: ${kaliArchive.fileName}", fontFamily = JetBrainsMono, fontSize = 10.sp, color = TextPrimary)
                                Text("Size: ${String.format(Locale.US, "%.2f MB", mb)}", fontFamily = JetBrainsMono, fontSize = 10.sp, color = TextSecondary)
                                Text("SHA-256: ${kaliArchive.sha256Short}", fontFamily = JetBrainsMono, fontSize = 10.sp, color = AccentCyan)
                            }
                        }
                    }
                }
            }
        } else {
            val filteredLogs = logs.filter { it.quarantined == (selectedTab == 1) }

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(Color(0xFF030504)),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (filteredLogs.isEmpty()) {
                    item {
                        Text(
                            text = if (selectedTab == 1) {
                                "Quarantine sandbox ready (network & vault secrets disabled). Type 'help' to list built-ins."
                            } else {
                                "Workspace sandbox ready. Type 'help' to list built-ins."
                            },
                            fontFamily = JetBrainsMono,
                            fontSize = 11.sp,
                            color = TextSecondary
                        )
                    }
                }
                items(filteredLogs, key = { it.id }) { entry ->
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = if (entry.quarantined) "quarantine$ " else "hydra$ ",
                                fontFamily = JetBrainsMono,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = if (entry.quarantined) AccentAmber else AccentEmerald
                            )
                            Text(
                                text = entry.command,
                                fontFamily = JetBrainsMono,
                                fontSize = 12.sp,
                                color = TextPrimary
                            )
                            if (entry.exitCode != 0) {
                                MonoBadge("EXIT ${entry.exitCode}", StatusDanger)
                            }
                        }
                        if (entry.output.isNotBlank()) {
                            Text(
                                text = entry.output,
                                fontFamily = JetBrainsMono,
                                fontSize = 11.sp,
                                lineHeight = 16.sp,
                                color = if (entry.exitCode == 0) TextSecondary else StatusDanger.copy(alpha = 0.9f)
                            )
                        }
                    }
                }
            }

            // Quick command chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("help", "ls", "mem", "uname", "date", "cat README.txt", "scan README.txt", "clear").forEach { quick ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(OledSurface)
                            .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                            .clickable { onExecuteCommand(quick) }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(quick, fontFamily = JetBrainsMono, fontSize = 10.sp, color = accent)
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(OledBlack)
                    .border(1.dp, OledBorder)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .imePadding()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = cmd,
                    onValueChange = { cmd = it },
                    placeholder = {
                        Text("Type sandbox command (help, ls, mem)...", fontFamily = JetBrainsMono, fontSize = 11.sp, color = TextSecondary)
                    },
                    singleLine = true,
                    textStyle = TextStyle(fontFamily = JetBrainsMono, fontSize = 12.sp, color = TextPrimary),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = accent,
                        unfocusedBorderColor = OledBorder,
                        focusedContainerColor = OledSurface,
                        unfocusedContainerColor = OledSurface
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("terminal_command_input")
                )
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(46.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(accent)
                        .clickable {
                            if (cmd.isNotBlank()) {
                                val toRun = cmd
                                cmd = ""
                                onExecuteCommand(toRun)
                            }
                        }
                        .testTag("terminal_run_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Execute command", tint = OledBlack, modifier = Modifier.size(19.dp))
                }
            }
        }
    }
}

@Composable
private fun StatusRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        Text(value, fontFamily = JetBrainsMono, fontSize = 10.sp, color = TextPrimary)
    }
}
