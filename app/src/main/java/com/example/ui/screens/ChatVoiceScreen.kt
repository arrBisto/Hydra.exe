package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.db.ChatMessageEntity
import com.example.ui.components.FirebaseNoticeBanner
import com.example.ui.components.MonoBadge
import com.example.ui.components.OledCard
import com.example.ui.components.WorkspaceTopBar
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
fun ChatVoiceScreen(
    messages: List<ChatMessageEntity>,
    isGenerating: Boolean,
    streamingReply: String,
    chatError: String?,
    taskStage: String?,
    isSpeaking: Boolean,
    isListening: Boolean,
    partialTranscript: String,
    soundLevel: Float,
    voiceError: String?,
    openTalkEnabled: Boolean,
    voiceProfile: String,
    isLiveAiConnected: Boolean,
    onHomeClick: () -> Unit,
    onSendPrompt: (String) -> Unit,
    onDismissError: () -> Unit,
    onDismissVoiceError: () -> Unit,
    onStartVoiceInput: () -> Unit,
    onStopVoiceInput: () -> Unit,
    onToggleOpenTalk: () -> Unit,
    onSpeakMessage: (String) -> Unit,
    onStopSpeaking: () -> Unit,
    onClearChat: () -> Unit,
    onAttachMedia: (String) -> Unit
) {
    BackHandler(onBack = onHomeClick)

    val context = LocalContext.current
    var draft by remember { mutableStateOf("") }
    var localVoiceNotice by remember { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()

    val totalItems = messages.size + if (streamingReply.isNotBlank()) 1 else 0
    LaunchedEffect(totalItems, streamingReply.length / 80) {
        if (totalItems > 0) listState.animateScrollToItem(totalItems - 1)
    }

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onAttachMedia("Attached media: ${uri.lastPathSegment ?: "image"}")
        }
    }

    val speechLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
            if (!spoken.isNullOrBlank()) {
                onSendPrompt(spoken)
            } else {
                localVoiceNotice = "No speech was captured. Check your microphone and try again."
            }
        }
    }

    val launchSpeechCapture: () -> Unit = {
        localVoiceNotice = null
        if (SpeechRecognizer.isRecognitionAvailable(context)) {
            onStartVoiceInput()
        } else {
            // Fallback to system recognizer dialog if no background RecognitionService is exposed
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to Hydra.exe")
            }
            try {
                speechLauncher.launch(intent)
            } catch (_: Exception) {
                localVoiceNotice = "No speech recognition service found on this device. Install or enable Google Speech Services in Android Settings."
            }
        }
    }

    val micPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchSpeechCapture()
        } else {
            localVoiceNotice = "Microphone permission was denied. Enable it in Android Settings to use voice input."
        }
    }

    val activeError = chatError ?: voiceError ?: localVoiceNotice

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(OledBlack)
    ) {
        WorkspaceTopBar(
            title = "Chat & Voice",
            subtitle = "Voice: $voiceProfile • ${if (openTalkEnabled) "AUTO-SPEAK ON" else "AUTO-SPEAK OFF"}",
            accent = AccentCyan,
            onHomeClick = onHomeClick,
            trailing = {
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    IconButton(
                        onClick = onToggleOpenTalk,
                        modifier = Modifier.testTag("auto_speak_toggle")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = if (openTalkEnabled) "Disable auto-speak replies" else "Enable auto-speak replies",
                            tint = if (openTalkEnabled) AccentEmerald else TextSecondary
                        )
                    }
                    if (isSpeaking || isListening) {
                        IconButton(
                            onClick = {
                                if (isListening) onStopVoiceInput()
                                if (isSpeaking) onStopSpeaking()
                            },
                            modifier = Modifier.testTag("barge_in_stop_button")
                        ) {
                            Icon(Icons.Rounded.Stop, contentDescription = "Stop voice", tint = StatusDanger)
                        }
                    }
                    IconButton(
                        onClick = onClearChat,
                        modifier = Modifier.testTag("clear_chat_button")
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Clear conversation", tint = TextSecondary)
                    }
                }
            }
        )

        if (!isLiveAiConnected) {
            FirebaseNoticeBanner(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
        }

        if (isGenerating || !taskStage.isNullOrBlank()) {
            Column(modifier = Modifier.fillMaxWidth()) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp),
                    color = AccentCyan,
                    trackColor = OledSurface
                )
                if (!taskStage.isNullOrBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF06161B))
                            .padding(horizontal = 12.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MonoBadge("TASK STEP", AccentCyan)
                        Text(
                            text = taskStage,
                            fontFamily = JetBrainsMono,
                            fontSize = 10.sp,
                            color = TextPrimary
                        )
                    }
                }
            }
        }

        if (!activeError.isNullOrBlank()) {
            OledCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .testTag("chat_error_card"),
                borderColor = StatusDanger.copy(alpha = 0.65f),
                backgroundColor = Color(0xFF1A090C)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = "Error",
                        tint = StatusDanger,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = activeError,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            onDismissError()
                            onDismissVoiceError()
                            localVoiceNotice = null
                        },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Dismiss error",
                            tint = TextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(messages, key = { it.id }) { msg ->
                ChatMessageBubble(
                    message = msg,
                    onSpeak = { onSpeakMessage(msg.content) }
                )
            }
            if (streamingReply.isNotBlank()) {
                item(key = "streaming_assistant_bubble") {
                    OledCard(
                        modifier = Modifier
                            .fillMaxWidth(0.98f)
                            .testTag("chat_streaming_bubble"),
                        borderColor = AccentCyan.copy(alpha = 0.55f),
                        backgroundColor = OledSurface
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Gemini",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = AccentCyan
                                )
                                MonoBadge("LIVE", AccentEmerald)
                            }
                            Text(
                                text = streamingReply,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary
                            )
                        }
                    }
                }
            }
        }

        // Live Listening Indicator with real mic RMS level meter
        AnimatedVisibility(visible = isListening) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF071B16))
                    .border(1.dp, AccentEmerald.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .testTag("chat_listening_bar"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    listOf(0.55f, 0.85f, 1.0f, 0.75f, 0.45f).forEach { factor ->
                        val barDp = (6f + soundLevel * 18f * factor).dp
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height(barDp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(AccentEmerald)
                        )
                    }
                }
                Text(
                    text = "${(soundLevel * 100).toInt()}%",
                    fontFamily = JetBrainsMono,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    color = AccentEmerald
                )
                Text(
                    text = partialTranscript.ifBlank { "Listening… speak into your mic" },
                    fontFamily = JetBrainsMono,
                    fontSize = 11.sp,
                    color = TextPrimary,
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(StatusDanger.copy(alpha = 0.2f))
                        .border(1.dp, StatusDanger.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
                        .clickable(onClick = onStopVoiceInput)
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text("STOP", fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold, fontSize = 10.sp, color = StatusDanger)
                }
            }
        }

        // Quick slash/mention bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf("/status", "/gotchas", "/diff", "/compact", "@chief", "@coder").forEach { chip ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(OledSurface)
                        .border(1.dp, AccentCyan.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                        .clickable { draft = "$chip " }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = chip,
                        fontFamily = JetBrainsMono,
                        fontSize = 11.sp,
                        color = AccentCyan
                    )
                }
            }
        }

        // Input Dock
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(OledBlack)
                .border(1.dp, OledBorder)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .imePadding()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(OledSurfaceElevated)
                    .border(1.dp, OledBorder, RoundedCornerShape(12.dp))
                    .clickable {
                        photoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    }
                    .testTag("chat_attach_button"),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Attach media", tint = TextPrimary, modifier = Modifier.size(20.dp))
            }

            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                placeholder = {
                    Text("Message, /slash, or @bot...", fontSize = 13.sp, color = TextSecondary)
                },
                maxLines = 3,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = AccentCyan,
                    unfocusedBorderColor = OledBorder,
                    focusedContainerColor = OledSurface,
                    unfocusedContainerColor = OledSurface,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("chat_message_input")
            )

            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (isListening) AccentEmerald else OledSurfaceElevated)
                    .border(
                        1.dp,
                        if (isListening) AccentEmerald else AccentCyan.copy(alpha = 0.55f),
                        RoundedCornerShape(12.dp)
                    )
                    .clickable {
                        if (isListening) {
                            onStopVoiceInput()
                        } else {
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) {
                                launchSpeechCapture()
                            } else {
                                micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        }
                    }
                    .testTag("chat_voice_toggle"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isListening) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                    contentDescription = if (isListening) "Stop listening" else "Start voice input",
                    tint = if (isListening) OledBlack else AccentCyan,
                    modifier = Modifier.size(20.dp)
                )
            }

            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (draft.isNotBlank() && !isGenerating) AccentCyan else OledSurfaceElevated)
                    .clickable {
                        if (draft.isNotBlank() && !isGenerating) {
                            val prompt = draft
                            draft = ""
                            onSendPrompt(prompt)
                        }
                    }
                    .testTag("chat_send_button"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Send,
                    contentDescription = "Send message",
                    tint = if (draft.isNotBlank() && !isGenerating) OledBlack else TextSecondary,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }
}

@Composable
private fun ChatMessageBubble(
    message: ChatMessageEntity,
    onSpeak: () -> Unit
) {
    val isUser = message.role == "user"
    var showTrace by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
    ) {
        OledCard(
            modifier = Modifier.fillMaxWidth(if (isUser) 0.88f else 0.98f),
            borderColor = if (isUser) AccentCyan.copy(alpha = 0.5f) else OledBorder,
            backgroundColor = if (isUser) Color(0xFF06161B) else OledSurface
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = message.senderName,
                            style = MaterialTheme.typography.titleSmall,
                            color = if (isUser) AccentCyan else TextPrimary
                        )
                        if (!isUser && message.isSampleNotice) {
                            MonoBadge("SAMPLE", AccentCyan)
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "${message.tokenCount} tok",
                            fontFamily = JetBrainsMono,
                            fontSize = 10.sp,
                            color = TextSecondary
                        )
                        if (!isUser) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                                contentDescription = "Read aloud",
                                tint = AccentCyan,
                                modifier = Modifier
                                    .size(18.dp)
                                    .clickable(onClick = onSpeak)
                            )
                        }
                    }
                }

                if (message.thinkingTrace.isNotBlank()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF050508))
                            .border(1.dp, OledBorder, RoundedCornerShape(8.dp))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showTrace = !showTrace }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Thinking Trace",
                                fontFamily = JetBrainsMono,
                                fontSize = 10.sp,
                                color = TextSecondary
                            )
                            Icon(
                                imageVector = if (showTrace) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = "Toggle thinking trace",
                                tint = TextSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        AnimatedVisibility(visible = showTrace) {
                            Text(
                                text = message.thinkingTrace,
                                fontFamily = JetBrainsMono,
                                fontSize = 10.sp,
                                color = TextSecondary,
                                modifier = Modifier.padding(start = 10.dp, end = 10.dp, bottom = 8.dp)
                            )
                        }
                    }
                }

                Text(
                    text = message.content,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary
                )

                if (message.diffPreview.isNotBlank()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF05070A))
                            .border(1.dp, OledBorder, RoundedCornerShape(8.dp))
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "DIFF PREVIEW",
                            fontFamily = JetBrainsMono,
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.sp,
                            color = AccentEmerald
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        message.diffPreview.lines().forEach { line ->
                            val lineColor = when {
                                line.startsWith("+") && !line.startsWith("+++") -> AccentEmerald
                                line.startsWith("-") && !line.startsWith("---") -> StatusDanger
                                line.startsWith("@@") -> AccentCyan
                                else -> TextSecondary
                            }
                            Text(
                                text = line,
                                fontFamily = JetBrainsMono,
                                fontSize = 10.sp,
                                color = lineColor
                            )
                        }
                    }
                }
            }
        }
    }
}
