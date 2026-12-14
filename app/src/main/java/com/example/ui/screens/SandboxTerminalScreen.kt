package com.example.ui.screens

import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material.icons.rounded.Terminal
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
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.KaliProfile
import com.example.core.KaliWizardState
import com.example.core.LoopBreakerState
import com.example.core.NativeLibStatus
import com.example.data.db.TerminalLogEntity
import com.example.ui.KaliArchiveStatus
import com.example.ui.components.MonoBadge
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

@Composable
fun SandboxTerminalScreen(
    logs: List<TerminalLogEntity>,
    quarantineMode: Boolean,
    kaliArchive: KaliArchiveStatus?,
    kaliWizardState: KaliWizardState,
    nativeLibChecks: List<NativeLibStatus>,
    nativeLibDirPath: String,
    loopBreakerState: LoopBreakerState = LoopBreakerState(),
    onHomeClick: () -> Unit,
    onSetQuarantineMode: (Boolean) -> Unit,
    onExecuteCommand: (String) -> Unit,
    onResetLoopBreaker: () -> Unit = {},
    onSelectKaliProfile: (KaliProfile) -> Unit,
    onStartKaliDownload: (KaliProfile) -> Unit,
    onCancelKaliWizard: () -> Unit,
    onRemoveKaliRootfs: () -> Unit,
    onInspectArchive: (Uri) -> Unit,
    onExtractLocalArchive: (Uri) -> Unit,
    onRefreshNativeChecks: () -> Unit
) {
    BackHandler(onBack = onHomeClick)

    // 0 = Workspace, 1 = Quarantine, 2 = Kali Rootfs
    var selectedTab by remember { mutableIntStateOf(if (quarantineMode) 1 else 0) }
    var cmdField by remember { mutableStateOf(TextFieldValue("")) }
    var historyIndex by remember { mutableIntStateOf(-1) }
    var showArrowPad by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    val inputFocusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(OledBlack)
            .navigationBarsPadding()
            .imePadding()
    ) {
        WorkspaceTopBar(
            title = when (selectedTab) {
                1 -> "Quarantine Console"
                2 -> "Kali Rootfs Wizard"
                else -> "Kali / Shell"
            },
            subtitle = when (selectedTab) {
                1 -> "Isolated tmp workspace • No secrets • Air-gapped"
                2 -> "HTTPS download • SHA-256 verify • .tar.xz extract"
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
            KaliRootfsTabContent(
                modifier = Modifier.weight(1f),
                wizardState = kaliWizardState,
                kaliArchive = kaliArchive,
                nativeLibChecks = nativeLibChecks,
                nativeLibDirPath = nativeLibDirPath,
                onSelectProfile = onSelectKaliProfile,
                onStartDownload = onStartKaliDownload,
                onCancelWizard = onCancelKaliWizard,
                onRemoveRootfs = onRemoveKaliRootfs,
                onInspectArchive = onInspectArchive,
                onExtractLocalArchive = onExtractLocalArchive,
                onRefreshNativeChecks = onRefreshNativeChecks
            )
        } else {
            val filteredLogs = logs.filter { it.quarantined == (selectedTab == 1) }
            val commandHistory = remember(filteredLogs) {
                filteredLogs.map { it.command }.distinct().reversed()
            }

            fun runCurrentCommand() {
                val toRun = cmdField.text.trim()
                if (toRun.isNotEmpty()) {
                    cmdField = TextFieldValue("")
                    historyIndex = -1
                    onExecuteCommand(toRun)
                }
            }

            fun insertAtCursor(snippet: String) {
                val text = cmdField.text
                val start = cmdField.selection.start.coerceIn(0, text.length)
                val end = cmdField.selection.end.coerceIn(start, text.length)
                val updated = text.substring(0, start) + snippet + text.substring(end)
                val newCursor = (start + snippet.length).coerceIn(0, updated.length)
                cmdField = TextFieldValue(updated, TextRange(newCursor))
                inputFocusRequester.requestFocus()
            }

            fun moveCursor(delta: Int) {
                val target = (cmdField.selection.end + delta).coerceIn(0, cmdField.text.length)
                cmdField = cmdField.copy(selection = TextRange(target))
                inputFocusRequester.requestFocus()
            }

            fun recallHistory(step: Int) {
                if (commandHistory.isEmpty()) return
                val nextIndex = (historyIndex + step).coerceIn(-1, commandHistory.lastIndex)
                historyIndex = nextIndex
                cmdField = if (nextIndex < 0) {
                    TextFieldValue("")
                } else {
                    val item = commandHistory[nextIndex]
                    TextFieldValue(item, TextRange(item.length))
                }
                inputFocusRequester.requestFocus()
            }

            fun tabComplete() {
                val candidates = listOf(
                    "help", "ls", "pwd", "cat", "touch", "write", "echo", "mkdir",
                    "mem", "uname", "date", "whoami", "scan", "rea", "inspect",
                    "calc", "uds", "brain-logs", "seccomp-status", "clear", "README.txt"
                )
                val text = cmdField.text
                val cursor = cmdField.selection.end.coerceIn(0, text.length)
                val tokenStart = text.lastIndexOf(' ', (cursor - 1).coerceAtLeast(0))
                    .let { if (it == -1) 0 else it + 1 }
                val prefix = text.substring(tokenStart, cursor)
                if (prefix.isEmpty()) {
                    insertAtCursor("  ")
                    return
                }
                val match = candidates.firstOrNull {
                    it.startsWith(prefix, ignoreCase = true) && !it.equals(prefix, ignoreCase = true)
                }
                if (match != null) {
                    val updated = text.substring(0, tokenStart) + match + text.substring(cursor)
                    val newCursor = tokenStart + match.length
                    cmdField = TextFieldValue(updated, TextRange(newCursor))
                } else {
                    insertAtCursor("  ")
                }
            }

            // Terminal output area with floating collapsible D-pad toggle on the left just above halfway
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(Color(0xFF030504))
            ) {
                SelectionContainer(modifier = Modifier.fillMaxSize()) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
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
                                    modifier = Modifier.clickable {
                                        cmdField = TextFieldValue(entry.command, TextRange(entry.command.length))
                                        historyIndex = -1
                                        inputFocusRequester.requestFocus()
                                        keyboardController?.show()
                                    },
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
                }

                // Floating Left-Side Arrow Pad Toggle (just above halfway)
                Row(
                    modifier = Modifier
                        .align(BiasAlignment(horizontalBias = -1f, verticalBias = -0.25f))
                        .padding(start = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (showArrowPad) accent.copy(alpha = 0.24f) else OledSurfaceElevated.copy(alpha = 0.88f)
                            )
                            .border(
                                width = 1.dp,
                                color = if (showArrowPad) accent else accent.copy(alpha = 0.5f),
                                shape = RoundedCornerShape(12.dp)
                            )
                            .clickable { showArrowPad = !showArrowPad }
                            .testTag("terminal_arrow_pad_toggle"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (showArrowPad) Icons.Rounded.Close else Icons.Rounded.OpenWith,
                            contentDescription = if (showArrowPad) "Close arrow pad" else "Open arrow pad",
                            tint = accent,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    AnimatedVisibility(
                        visible = showArrowPad,
                        enter = fadeIn() + expandHorizontally(),
                        exit = fadeOut() + shrinkHorizontally()
                    ) {
                        Column(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(OledSurfaceElevated.copy(alpha = 0.94f))
                                .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
                                .padding(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ArrowPadButton(
                                icon = Icons.Rounded.KeyboardArrowUp,
                                contentDescription = "Previous command",
                                accent = accent,
                                tag = "terminal_arrow_up",
                                onClick = { recallHistory(1) }
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ArrowPadButton(
                                    icon = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                    contentDescription = "Cursor left",
                                    accent = accent,
                                    tag = "terminal_arrow_left",
                                    onClick = { moveCursor(-1) }
                                )
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(OledBlack)
                                        .border(1.dp, OledBorder, RoundedCornerShape(8.dp))
                                        .clickable { showArrowPad = false }
                                        .testTag("terminal_arrow_center_close"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "OK",
                                        fontFamily = JetBrainsMono,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = TextSecondary
                                    )
                                }
                                ArrowPadButton(
                                    icon = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = "Cursor right",
                                    accent = accent,
                                    tag = "terminal_arrow_right",
                                    onClick = { moveCursor(1) }
                                )
                            }
                            ArrowPadButton(
                                icon = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = "Next command",
                                accent = accent,
                                tag = "terminal_arrow_down",
                                onClick = { recallHistory(-1) }
                            )
                        }
                    }
                }
            }

            if (loopBreakerState.tripped) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF230C0F))
                        .border(1.dp, StatusDanger.copy(alpha = 0.7f))
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                        .testTag("terminal_loop_breaker_banner"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = loopBreakerState.checkpointNote.ifBlank { "Loop Breaker tripped after 3 failures." },
                        fontFamily = JetBrainsMono,
                        fontSize = 10.sp,
                        color = StatusDanger,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(StatusDanger.copy(alpha = 0.2f))
                            .border(1.dp, StatusDanger, RoundedCornerShape(6.dp))
                            .clickable(onClick = onResetLoopBreaker)
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                            .testTag("terminal_loop_breaker_reset")
                    ) {
                        Text("RESET", fontFamily = JetBrainsMono, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = StatusDanger)
                    }
                }
            }

            // Text shortcut chips above the input box (matching ChatVoiceScreen style)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(OledBlack)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TerminalShortcutChip("ls", accent) {
                    historyIndex = -1
                    onExecuteCommand("ls")
                }
                TerminalShortcutChip("help", accent) {
                    historyIndex = -1
                    onExecuteCommand("help")
                }
                TerminalShortcutChip("Ctrl+C", StatusDanger) {
                    cmdField = TextFieldValue("")
                    historyIndex = -1
                }
                TerminalShortcutChip("TAB", accent) { tabComplete() }
                TerminalShortcutChip("pwd", accent) {
                    historyIndex = -1
                    onExecuteCommand("pwd")
                }
                TerminalShortcutChip("mem", accent) {
                    historyIndex = -1
                    onExecuteCommand("mem")
                }
                TerminalShortcutChip("uds", AccentCyan) {
                    historyIndex = -1
                    onExecuteCommand("uds")
                }
                TerminalShortcutChip("brain-logs", AccentCyan) {
                    historyIndex = -1
                    onExecuteCommand("brain-logs")
                }
                TerminalShortcutChip("seccomp-status", accent) {
                    historyIndex = -1
                    onExecuteCommand("seccomp-status")
                }
                TerminalShortcutChip("uname", accent) {
                    historyIndex = -1
                    onExecuteCommand("uname")
                }
                TerminalShortcutChip("Ctrl+L", AccentCyan) {
                    historyIndex = -1
                    onExecuteCommand("clear")
                }
                TerminalShortcutChip("PASTE", AccentCyan) {
                    val clip = clipboard.getText()?.text.orEmpty()
                    if (clip.isNotEmpty()) insertAtCursor(clip)
                }
                listOf("cat ", "rea ", "calc ", "scan ", "echo ", "touch ", "mkdir ").forEach { prefix ->
                    TerminalShortcutChip(prefix.trim(), accent) { insertAtCursor(prefix) }
                }
                TerminalShortcutChip("HOME", TextSecondary) {
                    cmdField = cmdField.copy(selection = TextRange(0))
                    inputFocusRequester.requestFocus()
                }
                TerminalShortcutChip("END", TextSecondary) {
                    cmdField = cmdField.copy(selection = TextRange(cmdField.text.length))
                    inputFocusRequester.requestFocus()
                }
                listOf("/", "-", "--", "~", "|", "&&", ">", ">>").forEach { sym ->
                    TerminalShortcutChip(sym, TextSecondary) { insertAtCursor(sym) }
                }
                TerminalShortcutChip("clear", StatusDanger) {
                    historyIndex = -1
                    onExecuteCommand("clear")
                }
            }

            // Standard Input Dock with normal Android keyboard
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(OledBlack)
                    .border(1.dp, OledBorder)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = cmdField,
                    onValueChange = {
                        cmdField = it
                        historyIndex = -1
                    },
                    placeholder = {
                        Text(
                            "Type command (help, ls, rea <file>)...",
                            fontFamily = JetBrainsMono,
                            fontSize = 11.sp,
                            color = TextSecondary
                        )
                    },
                    singleLine = true,
                    textStyle = TextStyle(fontFamily = JetBrainsMono, fontSize = 12.sp, color = TextPrimary),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Text,
                        autoCorrectEnabled = false,
                        imeAction = ImeAction.Send
                    ),
                    keyboardActions = KeyboardActions(onSend = { runCurrentCommand() }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = accent,
                        unfocusedBorderColor = OledBorder,
                        focusedContainerColor = OledSurface,
                        unfocusedContainerColor = OledSurface,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        cursorColor = accent
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(inputFocusRequester)
                        .testTag("terminal_command_input")
                )
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(46.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(accent)
                        .clickable { runCurrentCommand() }
                        .testTag("terminal_run_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.Send,
                        contentDescription = "Execute command",
                        tint = OledBlack,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun TerminalShortcutChip(
    label: String,
    accent: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(OledSurface)
            .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag("terminal_shortcut_${label.lowercase().replace("+", "_")}")
    ) {
        Text(
            text = label,
            fontFamily = JetBrainsMono,
            fontSize = 11.sp,
            color = accent
        )
    }
}

@Composable
private fun ArrowPadButton(
    icon: ImageVector,
    contentDescription: String,
    accent: Color,
    tag: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(OledBlack)
            .border(1.dp, accent.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = TextPrimary,
            modifier = Modifier.size(22.dp)
        )
    }
}
