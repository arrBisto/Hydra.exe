package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.core.HydraSettings
import com.example.core.ScannedAvatar
import com.example.ui.components.FilamentAvatarStage
import com.example.ui.components.MonoBadge
import com.example.ui.components.WorkspaceTopBar
import com.example.ui.theme.AccentCyan
import com.example.ui.theme.AccentEmerald
import com.example.ui.theme.AccentMagenta
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.OledBlack
import com.example.ui.theme.OledBorder
import com.example.ui.theme.OledSurface
import com.example.ui.theme.OledSurfaceElevated
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun AvatarStageScreen(
    avatars: List<ScannedAvatar>,
    folderLabel: String,
    selectedAvatarUri: String,
    selectedAvatarName: String,
    crashNotice: String?,
    lastReplyText: String,
    chatError: String?,
    isGenerating: Boolean,
    isSpeaking: Boolean,
    isListening: Boolean,
    partialTranscript: String,
    lipLevel: Float,
    toneName: String,
    voiceProfile: String,
    activeTtsLabel: String = "Device Neural",
    settings: HydraSettings = HydraSettings(),
    onHomeClick: () -> Unit,
    onScanAvatarFolder: (Uri) -> Unit,
    onPickSingleAvatar: (Uri) -> Unit,
    onSelectAvatar: (ScannedAvatar) -> Unit,
    onAvatarLoadStarted: () -> Unit,
    onAvatarLoadFinished: (String?) -> Unit,
    onDismissCrashNotice: () -> Unit,
    onSendAvatarPrompt: (String) -> Unit,
    onRetryLast: () -> Unit = {},
    onStartVoiceInput: () -> Unit,
    onStopVoiceInput: () -> Unit,
    onStopSpeaking: () -> Unit,
    onSpeakLastReply: () -> Unit,
    onCycleTone: () -> Unit,
    onCycleReasoningMode: () -> Unit = {},
    onUpdateSettings: ((HydraSettings) -> HydraSettings) -> Unit = {}
) {
    BackHandler(onBack = onHomeClick)

    val context = LocalContext.current
    var draft by remember { mutableStateOf("") }

    val folderPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri -> if (uri != null) onScanAvatarFolder(uri) }

    val filePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) onPickSingleAvatar(uri) }

    val micPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) onStartVoiceInput()
    }

    val activeUri = remember(selectedAvatarUri) {
        selectedAvatarUri.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(OledBlack)
    ) {
        WorkspaceTopBar(
            title = "Avatar Stage",
            subtitle = "$activeTtsLabel • $folderLabel",
            accent = AccentMagenta,
            onHomeClick = onHomeClick,
            trailing = {
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    IconButton(
                        onClick = { folderPicker.launch(null) },
                        modifier = Modifier.testTag("avatar_folder_picker_button")
                    ) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = "Pick 3D models folder", tint = AccentCyan)
                    }
                    IconButton(
                        onClick = { filePicker.launch(arrayOf("*/*")) },
                        modifier = Modifier.testTag("avatar_file_picker_button")
                    ) {
                        Icon(Icons.Rounded.InsertDriveFile, contentDescription = "Pick single GLB/VRM file", tint = AccentMagenta)
                    }
                }
            }
        )

        if (!crashNotice.isNullOrBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF1F1606))
                    .border(1.dp, StatusWarning.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
                    .clickable(onClick = onDismissCrashNotice)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.Warning, contentDescription = null, tint = StatusWarning, modifier = Modifier.size(16.dp))
                Text(
                    text = crashNotice,
                    fontFamily = JetBrainsMono,
                    fontSize = 10.sp,
                    color = TextPrimary,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Quick tone, speed, hands-free & model selector chips row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(AccentEmerald.copy(alpha = 0.14f))
                    .border(1.dp, AccentEmerald.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                    .clickable(onClick = onCycleTone)
                    .padding(horizontal = 10.dp, vertical = 6.dp)
                    .testTag("avatar_tone_chip")
            ) {
                Text("Tone: $toneName", fontFamily = JetBrainsMono, fontSize = 10.sp, color = AccentEmerald)
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(AccentCyan.copy(alpha = 0.14f))
                    .border(1.dp, AccentCyan.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                    .clickable(onClick = onCycleReasoningMode)
                    .padding(horizontal = 10.dp, vertical = 6.dp)
                    .testTag("avatar_mode_chip")
            ) {
                Text("Mode: ${settings.reasoningMode}", fontFamily = JetBrainsMono, fontSize = 10.sp, color = AccentCyan)
            }

            val handsFreeOn = settings.autoResumeListening
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (handsFreeOn) AccentMagenta.copy(alpha = 0.22f) else OledSurface)
                    .border(1.dp, if (handsFreeOn) AccentMagenta else OledBorder, RoundedCornerShape(8.dp))
                    .clickable { onUpdateSettings { it.copy(autoResumeListening = !it.autoResumeListening) } }
                    .padding(horizontal = 10.dp, vertical = 6.dp)
                    .testTag("avatar_handsfree_chip")
            ) {
                Text(
                    if (handsFreeOn) "Hands-Free: ON" else "Hands-Free: OFF",
                    fontFamily = JetBrainsMono,
                    fontSize = 10.sp,
                    color = if (handsFreeOn) AccentMagenta else TextSecondary
                )
            }

            if (avatars.isEmpty()) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(OledSurface)
                        .border(1.dp, AccentCyan.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                        .clickable { folderPicker.launch(null) }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .testTag("avatar_link_folder_chip")
                ) {
                    Text("+ Link 3D Models Folder", fontFamily = JetBrainsMono, fontSize = 10.sp, color = AccentCyan)
                }
            } else {
                avatars.forEach { av ->
                    val selected = av.uriString == selectedAvatarUri
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (selected) AccentMagenta.copy(alpha = 0.24f) else OledSurface)
                            .border(1.dp, if (selected) AccentMagenta else OledBorder, RoundedCornerShape(8.dp))
                            .clickable { onSelectAvatar(av) }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "${av.format} • ${av.displayLabel.substringBeforeLast(".").take(16)}",
                            fontFamily = JetBrainsMono,
                            fontSize = 10.sp,
                            color = if (selected) AccentMagenta else TextSecondary
                        )
                    }
                }
            }
        }

        // Main 3D / Hologram Stage
        FilamentAvatarStage(
            modelUri = activeUri,
            modelName = selectedAvatarName.ifBlank { "Avatar" },
            isSpeaking = isSpeaking,
            isListening = isListening,
            lipLevel = lipLevel,
            toneName = toneName,
            onLoadStarted = onAvatarLoadStarted,
            onLoadFinished = onAvatarLoadFinished,
            fallbackStyle = settings.avatarFallbackStyle,
            onFallbackStyleChanged = { style -> onUpdateSettings { it.copy(avatarFallbackStyle = style) } },
            scanlinesEnabled = settings.avatarScanlinesEnabled,
            lipSyncIntensity = settings.avatarLipSyncIntensity,
            breathingEnabled = settings.avatarBreathingEnabled,
            eyeGlowEnabled = settings.avatarEyeGlowEnabled,
            showEqualizer = settings.avatarShowEqualizer,
            reduceMotion = settings.reduceMotionEnabled,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp)
        )

        // Live Subtitle Card with Retry & Replay actions
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(OledSurface)
                .border(
                    1.dp,
                    when {
                        !chatError.isNullOrBlank() -> StatusDanger.copy(alpha = 0.65f)
                        isSpeaking -> AccentMagenta.copy(alpha = 0.55f)
                        else -> OledBorder
                    },
                    RoundedCornerShape(12.dp)
                )
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                MonoBadge(
                    text = when {
                        !chatError.isNullOrBlank() -> "RETRY AVAILABLE"
                        isListening -> "HEARING YOU"
                        isGenerating -> "THINKING"
                        isSpeaking -> "SPEAKING"
                        else -> "READY • $voiceProfile"
                    },
                    accent = when {
                        !chatError.isNullOrBlank() -> StatusDanger
                        isListening -> AccentEmerald
                        isSpeaking -> AccentMagenta
                        else -> AccentCyan
                    }
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (!chatError.isNullOrBlank() && !isGenerating) {
                        Icon(
                            Icons.Rounded.Refresh,
                            contentDescription = "Retry last message",
                            tint = StatusWarning,
                            modifier = Modifier
                                .size(20.dp)
                                .clickable(onClick = onRetryLast)
                                .testTag("avatar_retry_button")
                        )
                    }
                    if (isSpeaking) {
                        Icon(
                            Icons.Rounded.Stop,
                            contentDescription = "Stop speaking",
                            tint = StatusDanger,
                            modifier = Modifier
                                .size(20.dp)
                                .clickable(onClick = onStopSpeaking)
                        )
                    } else if (lastReplyText.isNotBlank()) {
                        Icon(
                            Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = "Replay reply aloud",
                            tint = AccentCyan,
                            modifier = Modifier
                                .size(20.dp)
                                .clickable(onClick = onSpeakLastReply)
                        )
                    }
                }
            }
            Text(
                text = when {
                    !chatError.isNullOrBlank() -> chatError
                    isListening && partialTranscript.isNotBlank() -> "\"$partialTranscript\""
                    lastReplyText.isNotBlank() -> lastReplyText
                    else -> "Tap the mic or type below to talk to your model. Pinch the hologram to zoom in on details."
                },
                style = MaterialTheme.typography.bodySmall,
                fontSize = (12f * settings.chatFontScale).sp,
                color = if (!chatError.isNullOrBlank()) StatusWarning else TextPrimary,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }

        // Bottom Talk & Prompt Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(OledBlack)
                .border(1.dp, OledBorder)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .imePadding()
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(if (isListening) AccentEmerald else AccentMagenta.copy(alpha = 0.22f))
                    .border(1.5.dp, if (isListening) AccentEmerald else AccentMagenta, CircleShape)
                    .clickable {
                        if (isListening) {
                            onStopVoiceInput()
                        } else {
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) {
                                onStartVoiceInput()
                            } else {
                                micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        }
                    }
                    .testTag("avatar_mic_button"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isListening) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                    contentDescription = if (isListening) "Stop listening" else "Talk to avatar",
                    tint = if (isListening) OledBlack else AccentMagenta,
                    modifier = Modifier.size(22.dp)
                )
            }

            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                placeholder = { Text("Say something to your model...", fontSize = 13.sp, color = TextSecondary) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = AccentMagenta,
                    unfocusedBorderColor = OledBorder,
                    focusedContainerColor = OledSurface,
                    unfocusedContainerColor = OledSurface,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("avatar_prompt_input")
            )

            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(46.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (draft.isNotBlank() && !isGenerating) AccentCyan else OledSurfaceElevated)
                    .clickable {
                        if (draft.isNotBlank() && !isGenerating) {
                            val prompt = draft
                            draft = ""
                            onSendAvatarPrompt(prompt)
                        }
                    }
                    .testTag("avatar_send_button"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.Send,
                    contentDescription = "Send message to avatar",
                    tint = if (draft.isNotBlank() && !isGenerating) OledBlack else TextSecondary,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }
}
